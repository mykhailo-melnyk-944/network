package utb.fai.im.tcp;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

import utb.fai.im.ServerSettings;
import utb.fai.im.chat.ChatService;

@Component
public class TcpChatServer implements SmartLifecycle {

	private static final Logger log = LoggerFactory.getLogger(TcpChatServer.class);

	private final ChatService chatService;
	private final int configuredPort;
	private final Set<TcpChatClient> clients = ConcurrentHashMap.newKeySet();
	private ExecutorService executor;
	private volatile ServerSocket serverSocket;
	private volatile boolean running;

	public TcpChatServer(ChatService chatService, ServerSettings settings) {
		this.chatService = chatService;
		this.configuredPort = settings.getTcpPort();
	}

	@Override
	public void start() {
		try {
			serverSocket = new ServerSocket(configuredPort);
		} catch (IOException e) {
			throw new IllegalStateException("Cannot listen for TCP clients on port " + configuredPort, e);
		}
		executor = Executors.newCachedThreadPool();
		running = true;
		executor.execute(this::acceptClients);
		log.info("TCP chat server is listening on port {}", getPort());
	}

	@Override
	public void stop() {
		running = false;
		try {
			serverSocket.close();
		} catch (IOException ignored) {
		}
		clients.forEach(TcpChatClient::disconnect);
		executor.shutdownNow();
	}

	@Override
	public boolean isRunning() {
		return running;
	}

	public int getPort() {
		return serverSocket.getLocalPort();
	}

	private void acceptClients() {
		while (running) {
			try {
				serve(serverSocket.accept());
			} catch (IOException e) {
				if (running)
					log.warn("Failed to accept a TCP client: {}", e.getMessage());
			}
		}
	}

	private void serve(Socket socket) {
		TcpChatClient client = new TcpChatClient(socket, chatService, clients::remove);
		try {
			socket.setKeepAlive(true);
			socket.setTcpNoDelay(true);
		} catch (SocketException e) {
			client.disconnect();
			return;
		}
		clients.add(client);
		client.start(executor);
	}
}
