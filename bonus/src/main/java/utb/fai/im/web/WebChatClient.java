package utb.fai.im.web;

import java.io.IOException;

import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import tools.jackson.databind.ObjectWriter;
import utb.fai.im.chat.ChatClient;
import utb.fai.im.chat.ChatEvent;

public class WebChatClient extends ChatClient {

	private final WebSocketSession session;
	private final ObjectWriter eventWriter;

	WebChatClient(WebSocketSession session, ObjectWriter eventWriter) {
		this.session = session;
		this.eventWriter = eventWriter;
	}

	@Override
	public String getTransport() {
		return "web";
	}

	@Override
	public void send(ChatEvent event) {
		try {
			session.sendMessage(new TextMessage(eventWriter.writeValueAsString(event)));
		} catch (IOException | RuntimeException e) {
			disconnect();
		}
	}

	@Override
	public void disconnect() {
		close(CloseStatus.SESSION_NOT_RELIABLE);
	}

	void close(CloseStatus status) {
		try {
			if (session.isOpen())
				session.close(status);
		} catch (IOException ignored) {
		}
	}
}
