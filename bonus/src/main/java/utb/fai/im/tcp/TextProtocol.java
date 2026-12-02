package utb.fai.im.tcp;

import java.util.List;

import utb.fai.im.chat.ChatEvent;
import utb.fai.im.chat.ChatEvent.Groups;
import utb.fai.im.chat.ChatEvent.Message;
import utb.fai.im.chat.ChatEvent.Notice;
import utb.fai.im.chat.ChatEvent.Online;
import utb.fai.im.chat.ChatEvent.Presence;
import utb.fai.im.chat.ChatEvent.Renamed;
import utb.fai.im.chat.ChatEvent.Welcome;
import utb.fai.im.chat.ChatService;

final class TextProtocol {

	private TextProtocol() {
	}

	static List<String> linesFor(ChatEvent event) {
		if (event instanceof Message message)
			return List.of("[" + message.from() + "] >> " + message.text());
		if (event instanceof Notice notice)
			return List.of(noticeText(notice));
		if (event instanceof Welcome welcome)
			return List.of("Hello " + welcome.name() + "! You can chat now.", "Commands: " + ChatService.COMMANDS);
		if (event instanceof Renamed renamed)
			return List.of("Your name is now " + renamed.name() + ".");
		if (event instanceof Groups groups)
			return List.of(String.join(",", groups.rooms()));
		if (event instanceof Online online)
			return List.of(String.join(",", online.names()));
		if (event instanceof Presence presence)
			return List.of(presenceText(presence));
		return List.of();
	}

	private static String noticeText(Notice notice) {
		String value = notice.value();
		return switch (notice.code()) {
			case CONNECTED -> "Welcome to the IM server! Enter your name (without spaces):";
			case ENTER_NAME -> "Enter your name:";
			case NAME_REQUIRED -> "Enter your name first:";
			case NAME_HAS_SPACES -> "The name must not contain spaces.";
			case NAME_HAS_SPACES_RETRY -> "The name must not contain spaces. Enter your name:";
			case NAME_TAKEN -> "The name " + value + " is already taken.";
			case NAME_TAKEN_RETRY -> "The name " + value + " is already taken. Enter another name:";
			case NOT_IN_ANY_ROOM -> "You are not in any room, use #join <room>.";
			case JOINED_ROOM -> "You joined the room " + value + ".";
			case ALREADY_IN_ROOM -> "You are already in the room " + value + ".";
			case LEFT_ROOM -> "You left the room " + value + ".";
			case NOT_IN_ROOM -> "You are not in the room " + value + ".";
			case USER_NOT_CONNECTED -> "User " + value + " is not connected.";
			case USAGE -> "Usage: " + value;
			case UNKNOWN_COMMAND -> "Unknown command " + value + ". Commands: " + ChatService.COMMANDS;
			case SERVER_FULL -> "Server is full, try again later.";
		};
	}

	private static String presenceText(Presence presence) {
		return switch (presence.change()) {
			case JOINED -> "* " + presence.name() + " joined the chat";
			case LEFT -> "* " + presence.name() + " left the chat";
			case RENAMED -> "* " + presence.name() + " is now " + presence.newName();
		};
	}
}
