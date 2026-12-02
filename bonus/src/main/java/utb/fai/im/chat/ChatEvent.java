package utb.fai.im.chat;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.JsonTypeName;

@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
public sealed interface ChatEvent {

	@JsonTypeName("welcome")
	record Welcome(String name) implements ChatEvent {
	}

	@JsonTypeName("renamed")
	record Renamed(String name) implements ChatEvent {
	}

	@JsonTypeName("message")
	record Message(String from, String text, boolean privateMessage) implements ChatEvent {
	}

	@JsonTypeName("sent")
	record Sent(String text, String to, int recipients) implements ChatEvent {
	}

	@JsonTypeName("notice")
	record Notice(NoticeCode code, String value) implements ChatEvent {
	}

	@JsonTypeName("groups")
	record Groups(List<String> rooms) implements ChatEvent {
	}

	@JsonTypeName("online")
	record Online(List<String> names) implements ChatEvent {
	}

	@JsonTypeName("presence")
	record Presence(PresenceChange change, String name, String newName) implements ChatEvent {
	}

	@JsonTypeName("rooms")
	record Rooms(List<String> rooms) implements ChatEvent {
	}

	@JsonTypeName("users")
	record Users(long version, List<User> users) implements ChatEvent {
	}

	record User(String name, String transport, List<String> rooms) {
	}
}
