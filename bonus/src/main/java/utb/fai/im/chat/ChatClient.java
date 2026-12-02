package utb.fai.im.chat;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;

public abstract class ChatClient {

	private final Set<String> rooms = new CopyOnWriteArraySet<>();
	private volatile String name;

	public abstract String getTransport();

	public abstract void send(ChatEvent event);

	public abstract void disconnect();

	public String getName() {
		return name;
	}

	public boolean hasName() {
		return name != null;
	}

	public List<String> getRooms() {
		return List.copyOf(rooms);
	}

	void setName(String name) {
		this.name = name;
	}

	boolean join(String room) {
		return rooms.add(room);
	}

	boolean leave(String room) {
		return rooms.remove(room);
	}

	boolean isInAnyRoom() {
		return !rooms.isEmpty();
	}

	boolean sharesRoomWith(ChatClient other) {
		return other.rooms.stream().anyMatch(rooms::contains);
	}
}
