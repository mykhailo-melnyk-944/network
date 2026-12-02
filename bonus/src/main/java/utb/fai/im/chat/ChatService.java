package utb.fai.im.chat;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import utb.fai.im.ServerSettings;
import utb.fai.im.chat.ChatEvent.Groups;
import utb.fai.im.chat.ChatEvent.Message;
import utb.fai.im.chat.ChatEvent.Notice;
import utb.fai.im.chat.ChatEvent.Online;
import utb.fai.im.chat.ChatEvent.Presence;
import utb.fai.im.chat.ChatEvent.Renamed;
import utb.fai.im.chat.ChatEvent.Rooms;
import utb.fai.im.chat.ChatEvent.Sent;
import utb.fai.im.chat.ChatEvent.User;
import utb.fai.im.chat.ChatEvent.Users;
import utb.fai.im.chat.ChatEvent.Welcome;

@Service
public class ChatService {

	public static final String DEFAULT_ROOM = "public";
	public static final String COMMANDS = "#setMyName <name>, #sendPrivate <name> <message>, #join <room>, #leave <room>, #groups, #users";

	private static final Logger log = LoggerFactory.getLogger(ChatService.class);

	private final Set<ChatClient> clients = ConcurrentHashMap.newKeySet();
	private final ConcurrentHashMap<String, ChatClient> clientsByName = new ConcurrentHashMap<>();
	private final Object connectionLock = new Object();
	private final Object usersLock = new Object();
	private final int maxClients;
	private long usersVersion;

	public ChatService(ServerSettings settings) {
		this.maxClients = settings.getMaxClients();
	}

	public boolean connect(ChatClient client) {
		boolean accepted;
		synchronized (connectionLock) {
			accepted = clients.size() < maxClients;
			if (accepted) {
				client.join(DEFAULT_ROOM);
				clients.add(client);
			}
		}
		if (!accepted) {
			client.send(new Notice(NoticeCode.SERVER_FULL, null));
			return false;
		}
		client.send(new Notice(NoticeCode.CONNECTED, null));
		client.send(new Rooms(client.getRooms()));
		client.send(currentUsers());
		return true;
	}

	public void disconnect(ChatClient client) {
		if (!clients.remove(client))
			return;
		String name = client.getName();
		if (name == null)
			return;
		clientsByName.remove(name, client);
		broadcast(new Presence(PresenceChange.LEFT, name, null), client);
		publishUsers();
		log.info("{} left the chat", name);
	}

	public void handleLine(ChatClient client, String rawLine) {
		if (!clients.contains(client))
			return;
		String line = sanitize(rawLine);
		if (line.isEmpty()) {
			if (!client.hasName())
				client.send(new Notice(NoticeCode.ENTER_NAME, null));
		} else if (line.startsWith("#")) {
			executeCommand(client, line);
		} else if (!client.hasName()) {
			changeName(client, line);
		} else {
			sendToRooms(client, line);
		}
	}

	private void executeCommand(ChatClient client, String line) {
		String[] parts = line.split("\\s+", 2);
		String command = parts[0];
		String argument = parts.length > 1 ? parts[1] : "";
		switch (command) {
			case "#setMyName" -> setMyName(client, argument);
			case "#sendPrivate" -> sendPrivate(client, argument);
			case "#join" -> joinRoom(client, argument);
			case "#leave" -> leaveRoom(client, argument);
			case "#groups" -> client.send(new Groups(client.getRooms()));
			case "#users" -> client.send(new Online(onlineNames()));
			default -> client.send(new Notice(NoticeCode.UNKNOWN_COMMAND, command));
		}
	}

	private void setMyName(ChatClient client, String newName) {
		if (newName.isEmpty())
			client.send(new Notice(NoticeCode.USAGE, "#setMyName <name>"));
		else
			changeName(client, newName);
	}

	private void changeName(ChatClient client, String newName) {
		boolean firstName = !client.hasName();
		if (newName.chars().anyMatch(Character::isWhitespace)) {
			client.send(new Notice(firstName ? NoticeCode.NAME_HAS_SPACES_RETRY : NoticeCode.NAME_HAS_SPACES, null));
			return;
		}
		ChatClient owner = clientsByName.putIfAbsent(newName, client);
		if (owner != null && owner != client) {
			client.send(new Notice(firstName ? NoticeCode.NAME_TAKEN_RETRY : NoticeCode.NAME_TAKEN, newName));
			return;
		}
		if (!clients.contains(client)) {
			clientsByName.remove(newName, client);
			return;
		}
		String oldName = client.getName();
		if (newName.equals(oldName)) {
			client.send(new Renamed(newName));
			return;
		}
		client.setName(newName);
		if (firstName) {
			client.send(new Welcome(newName));
			broadcast(new Presence(PresenceChange.JOINED, newName, null), client);
			log.info("{} joined the chat via {}", newName, client.getTransport());
		} else {
			clientsByName.remove(oldName, client);
			client.send(new Renamed(newName));
			broadcast(new Presence(PresenceChange.RENAMED, oldName, newName), client);
			log.info("{} is now {}", oldName, newName);
		}
		publishUsers();
	}

	private void sendToRooms(ChatClient sender, String text) {
		if (!sender.isInAnyRoom()) {
			sender.send(new Notice(NoticeCode.NOT_IN_ANY_ROOM, null));
			return;
		}
		Message message = new Message(sender.getName(), text, false);
		int recipients = 0;
		for (ChatClient client : clients) {
			if (client != sender && client.sharesRoomWith(sender)) {
				client.send(message);
				recipients++;
			}
		}
		sender.send(new Sent(text, null, recipients));
		log.info("[{}] >> {}   (rooms: {})", sender.getName(), text, String.join(",", sender.getRooms()));
	}

	private void sendPrivate(ChatClient sender, String argument) {
		if (!sender.hasName()) {
			sender.send(new Notice(NoticeCode.NAME_REQUIRED, null));
			return;
		}
		String[] parts = argument.split("\\s+", 2);
		if (parts.length < 2) {
			sender.send(new Notice(NoticeCode.USAGE, "#sendPrivate <name> <message>"));
			return;
		}
		String recipientName = parts[0];
		String text = parts[1];
		ChatClient recipient = clientsByName.get(recipientName);
		if (recipient == null) {
			sender.send(new Notice(NoticeCode.USER_NOT_CONNECTED, recipientName));
			return;
		}
		recipient.send(new Message(sender.getName(), text, true));
		sender.send(new Sent(text, recipientName, 1));
		log.info("[{}] >> {}   (private to {})", sender.getName(), text, recipientName);
	}

	private void joinRoom(ChatClient client, String room) {
		if (room.isEmpty())
			client.send(new Notice(NoticeCode.USAGE, "#join <room>"));
		else if (!client.join(room))
			client.send(new Notice(NoticeCode.ALREADY_IN_ROOM, room));
		else
			roomsChanged(client, new Notice(NoticeCode.JOINED_ROOM, room));
	}

	private void leaveRoom(ChatClient client, String room) {
		if (room.isEmpty())
			client.send(new Notice(NoticeCode.USAGE, "#leave <room>"));
		else if (!client.leave(room))
			client.send(new Notice(NoticeCode.NOT_IN_ROOM, room));
		else
			roomsChanged(client, new Notice(NoticeCode.LEFT_ROOM, room));
	}

	private void roomsChanged(ChatClient client, Notice confirmation) {
		client.send(confirmation);
		client.send(new Rooms(client.getRooms()));
		if (client.hasName())
			publishUsers();
	}

	private void broadcast(ChatEvent event, ChatClient excluded) {
		for (ChatClient client : clients)
			if (client != excluded)
				client.send(event);
	}

	private void publishUsers() {
		Users users;
		synchronized (usersLock) {
			usersVersion++;
			users = new Users(usersVersion, namedUsers());
		}
		for (ChatClient client : clients)
			client.send(users);
	}

	private Users currentUsers() {
		synchronized (usersLock) {
			return new Users(usersVersion, namedUsers());
		}
	}

	private List<User> namedUsers() {
		return clients.stream()
				.filter(ChatClient::hasName)
				.map(client -> new User(client.getName(), client.getTransport(), client.getRooms()))
				.sorted(Comparator.comparing(User::name, String.CASE_INSENSITIVE_ORDER))
				.toList();
	}

	private List<String> onlineNames() {
		return namedUsers().stream().map(User::name).toList();
	}

	static String sanitize(String line) {
		StringBuilder text = new StringBuilder(line.length());
		for (char character : line.toCharArray()) {
			if (character == '\b' || character == 127) {
				if (!text.isEmpty())
					text.setLength(text.length() - 1);
			} else if (!Character.isISOControl(character)) {
				text.append(character);
			}
		}
		return text.toString().strip();
	}
}
