package utb.fai.im.web;

import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import tools.jackson.databind.ObjectWriter;
import tools.jackson.databind.json.JsonMapper;
import utb.fai.im.chat.ChatEvent;
import utb.fai.im.chat.ChatService;

@Component
public class ChatWebSocketHandler extends TextWebSocketHandler {

	private static final String CLIENT_ATTRIBUTE = WebChatClient.class.getName();
	private static final int SEND_TIME_LIMIT_MILLIS = 10_000;
	private static final int SEND_BUFFER_SIZE_LIMIT = 512 * 1024;

	private final ChatService chatService;
	private final ObjectWriter eventWriter;

	public ChatWebSocketHandler(ChatService chatService, JsonMapper jsonMapper) {
		this.chatService = chatService;
		this.eventWriter = jsonMapper.writerFor(ChatEvent.class);
	}

	@Override
	public void afterConnectionEstablished(WebSocketSession session) {
		WebSocketSession concurrentSession = new ConcurrentWebSocketSessionDecorator(
				session, SEND_TIME_LIMIT_MILLIS, SEND_BUFFER_SIZE_LIMIT);
		WebChatClient client = new WebChatClient(concurrentSession, eventWriter);
		session.getAttributes().put(CLIENT_ATTRIBUTE, client);
		if (!chatService.connect(client))
			client.close(CloseStatus.SERVICE_OVERLOAD);
	}

	@Override
	protected void handleTextMessage(WebSocketSession session, TextMessage message) {
		WebChatClient client = clientOf(session);
		message.getPayload().lines().forEach(line -> chatService.handleLine(client, line));
	}

	@Override
	public void handleTransportError(WebSocketSession session, Throwable exception) {
		clientOf(session).disconnect();
	}

	@Override
	public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
		chatService.disconnect(clientOf(session));
	}

	private static WebChatClient clientOf(WebSocketSession session) {
		return (WebChatClient) session.getAttributes().get(CLIENT_ATTRIBUTE);
	}
}
