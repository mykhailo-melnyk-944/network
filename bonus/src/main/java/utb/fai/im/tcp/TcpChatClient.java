package utb.fai.im.tcp;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import utb.fai.im.chat.ChatClient;
import utb.fai.im.chat.ChatEvent;
import utb.fai.im.chat.ChatService;

public class TcpChatClient extends ChatClient {

	private static final Logger log = LoggerFactory.getLogger(TcpChatClient.class);
	private static final int OUTPUT_QUEUE_CAPACITY = 100;
	private static final long OUTPUT_POLL_MILLIS = 200;

	private final Socket socket;
	private final ChatService chatService;
	private final Consumer<TcpChatClient> onFinished;
	private final String address;
	private final BlockingQueue<String> outputLines = new ArrayBlockingQueue<>(OUTPUT_QUEUE_CAPACITY);
	private volatile boolean outputFinished;

	TcpChatClient(Socket socket, ChatService chatService, Consumer<TcpChatClient> onFinished) {
		this.socket = socket;
		this.chatService = chatService;
		this.onFinished = onFinished;
		this.address = String.valueOf(socket.getRemoteSocketAddress());
	}

	void start(Executor executor) {
		executor.execute(this::writeLines);
		executor.execute(this::readLines);
	}

	@Override
	public String getTransport() {
		return "tcp";
	}

	@Override
	public void send(ChatEvent event) {
		for (String line : TextProtocol.linesFor(event))
			if (!outputLines.offer(line))
				log.warn("Output queue of TCP client {} is full, dropping a line", address);
	}

	@Override
	public void disconnect() {
		try {
			socket.close();
		} catch (IOException ignored) {
		}
	}

	private void readLines() {
		log.info("TCP client {} connected", address);
		try {
			BufferedReader reader = new BufferedReader(
					new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
			if (chatService.connect(this)) {
				String line;
				while ((line = reader.readLine()) != null)
					chatService.handleLine(this, line);
			}
		} catch (IOException ignored) {
		} finally {
			chatService.disconnect(this);
			outputFinished = true;
			onFinished.accept(this);
			log.info("TCP client {} disconnected", address);
		}
	}

	private void writeLines() {
		try {
			Writer writer = new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8);
			while (!outputFinished || !outputLines.isEmpty()) {
				String line = outputLines.poll(OUTPUT_POLL_MILLIS, TimeUnit.MILLISECONDS);
				if (line != null) {
					writer.write(line + "\r\n");
					writer.flush();
				}
			}
		} catch (IOException | InterruptedException ignored) {
		} finally {
			disconnect();
		}
	}
}
