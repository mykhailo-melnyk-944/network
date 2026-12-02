package utb.fai.im;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import utb.fai.im.tcp.TcpChatServer;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "im.tcp-port=0")
class TcpAndWebChatIntegrationTest {

	private static final long TIMEOUT_SECONDS = 5;

	@Autowired
	private TcpChatServer tcpChatServer;

	@Autowired
	private Environment environment;

	@Autowired
	private JsonMapper jsonMapper;

	@Test
	void puttyAndBrowserClientsShareOneChat() throws Exception {
		try (Socket socket = new Socket("localhost", tcpChatServer.getPort())) {
			socket.setSoTimeout((int) TimeUnit.SECONDS.toMillis(TIMEOUT_SECONDS));
			BufferedReader puttyInput = new BufferedReader(
					new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
			Writer puttyOutput = new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8);

			awaitLine(puttyInput, "Welcome to the IM server! Enter your name (without spaces):");
			sendLine(puttyOutput, "Alice");
			awaitLine(puttyInput, "Hello Alice! You can chat now.");

			BlockingQueue<JsonNode> browserEvents = new LinkedBlockingQueue<>();
			WebSocketSession browser = connectBrowser(browserEvents);
			browser.sendMessage(new TextMessage("#setMyName Bob"));
			assertThat(awaitEvent(browserEvents, "welcome").get("name").asString()).isEqualTo("Bob");
			awaitLine(puttyInput, "* Bob joined the chat");

			browser.sendMessage(new TextMessage("Hello from the browser"));
			awaitLine(puttyInput, "[Bob] >> Hello from the browser");

			sendLine(puttyOutput, "Hello from PuTTY");
			JsonNode publicMessage = awaitEvent(browserEvents, "message");
			assertThat(publicMessage.get("from").asString()).isEqualTo("Alice");
			assertThat(publicMessage.get("text").asString()).isEqualTo("Hello from PuTTY");
			assertThat(publicMessage.get("privateMessage").asBoolean()).isFalse();

			sendLine(puttyOutput, "#sendPrivate Bob Just for you");
			JsonNode privateMessage = awaitEvent(browserEvents, "message");
			assertThat(privateMessage.get("text").asString()).isEqualTo("Just for you");
			assertThat(privateMessage.get("privateMessage").asBoolean()).isTrue();

			browser.close();
			awaitLine(puttyInput, "* Bob left the chat");
		}
	}

	private WebSocketSession connectBrowser(BlockingQueue<JsonNode> events) throws Exception {
		int httpPort = environment.getRequiredProperty("local.server.port", Integer.class);
		URI chatUri = new URI("ws", null, "localhost", httpPort, "/chat", null, null);
		TextWebSocketHandler handler = new TextWebSocketHandler() {
			@Override
			protected void handleTextMessage(WebSocketSession session, TextMessage message) {
				events.add(jsonMapper.readTree(message.getPayload()));
			}
		};
		return new StandardWebSocketClient().execute(handler, null, chatUri).get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
	}

	private static JsonNode awaitEvent(BlockingQueue<JsonNode> events, String type) throws InterruptedException {
		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(TIMEOUT_SECONDS);
		while (System.nanoTime() < deadline) {
			JsonNode event = events.poll(100, TimeUnit.MILLISECONDS);
			if (event != null && type.equals(event.get("type").asString()))
				return event;
		}
		throw new AssertionError("The browser did not receive an event of type " + type);
	}

	private static void awaitLine(BufferedReader reader, String expectedLine) throws IOException {
		String line;
		while ((line = reader.readLine()) != null)
			if (line.equals(expectedLine))
				return;
		throw new AssertionError("The connection was closed before the line: " + expectedLine);
	}

	private static void sendLine(Writer writer, String line) throws IOException {
		writer.write(line + "\r\n");
		writer.flush();
	}
}
