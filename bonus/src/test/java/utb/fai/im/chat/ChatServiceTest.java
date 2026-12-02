package utb.fai.im.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

import utb.fai.im.ServerSettings;
import utb.fai.im.chat.ChatEvent.Groups;
import utb.fai.im.chat.ChatEvent.Message;
import utb.fai.im.chat.ChatEvent.Notice;
import utb.fai.im.chat.ChatEvent.Online;
import utb.fai.im.chat.ChatEvent.Presence;
import utb.fai.im.chat.ChatEvent.Renamed;
import utb.fai.im.chat.ChatEvent.Sent;
import utb.fai.im.chat.ChatEvent.Welcome;

class ChatServiceTest {

	private static final int MAX_CLIENTS = 3;

	private ChatService chatService;

	@BeforeEach
	void createChatService() {
		chatService = new ChatService(new ServerSettings(new DefaultApplicationArguments(), 0, MAX_CLIENTS));
	}

	@Test
	void firstLineBecomesTheNameAndOthersAreNotified() {
		RecordingClient alice = signedIn("Alice");
		RecordingClient bob = new RecordingClient();
		chatService.connect(bob);

		chatService.handleLine(bob, "Bob");

		assertThat(bob.events).contains(new Welcome("Bob"));
		assertThat(alice.events).contains(new Presence(PresenceChange.JOINED, "Bob", null));
	}

	@Test
	void nameAlreadyInUseIsRejected() {
		signedIn("Alice");
		RecordingClient newcomer = new RecordingClient();
		chatService.connect(newcomer);

		chatService.handleLine(newcomer, "Alice");

		assertThat(newcomer.events).contains(new Notice(NoticeCode.NAME_TAKEN_RETRY, "Alice"));
		assertThat(newcomer.hasName()).isFalse();
	}

	@Test
	void nameWithSpacesIsRejected() {
		RecordingClient newcomer = new RecordingClient();
		chatService.connect(newcomer);

		chatService.handleLine(newcomer, "Alice Smith");

		assertThat(newcomer.events).contains(new Notice(NoticeCode.NAME_HAS_SPACES_RETRY, null));
		assertThat(newcomer.hasName()).isFalse();
	}

	@Test
	void renameIsAnnouncedAndFreesTheOldName() {
		RecordingClient alice = signedIn("Alice");
		RecordingClient bob = signedIn("Bob");

		chatService.handleLine(alice, "#setMyName Alicia");
		chatService.handleLine(bob, "#setMyName Alice");

		assertThat(alice.events).contains(new Renamed("Alicia"));
		assertThat(bob.events).contains(new Presence(PresenceChange.RENAMED, "Alice", "Alicia"), new Renamed("Alice"));
	}

	@Test
	void renameToNameInUseKeepsTheOldName() {
		RecordingClient alice = signedIn("Alice");
		signedIn("Bob");
		alice.events.clear();

		chatService.handleLine(alice, "#setMyName Bob");

		assertThat(alice.events).containsExactly(new Notice(NoticeCode.NAME_TAKEN, "Bob"));
		assertThat(alice.getName()).isEqualTo("Alice");
	}

	@Test
	void messagesReachOnlyClientsSharingARoomWithTheSender() {
		RecordingClient alice = signedIn("Alice");
		RecordingClient bob = signedIn("Bob");
		RecordingClient carol = signedIn("Carol");
		chatService.handleLine(alice, "#join MyGroup1");
		chatService.handleLine(bob, "#join MyGroup1");
		chatService.handleLine(alice, "#leave public");
		chatService.handleLine(bob, "#leave public");

		chatService.handleLine(alice, "This is private message");

		assertThat(bob.messages()).containsExactly(new Message("Alice", "This is private message", false));
		assertThat(carol.messages()).isEmpty();
		assertThat(alice.events).contains(new Sent("This is private message", null, 1));
	}

	@Test
	void privateMessageReachesOnlyTheRecipient() {
		RecordingClient alice = signedIn("Alice");
		RecordingClient bob = signedIn("Bob");
		RecordingClient carol = signedIn("Carol");

		chatService.handleLine(bob, "#sendPrivate Carol This is a private message");

		assertThat(carol.messages()).containsExactly(new Message("Bob", "This is a private message", true));
		assertThat(alice.messages()).isEmpty();
		assertThat(bob.messages()).isEmpty();
		assertThat(bob.events).contains(new Sent("This is a private message", "Carol", 1));
	}

	@Test
	void privateMessageToUnknownUserIsReported() {
		RecordingClient alice = signedIn("Alice");

		chatService.handleLine(alice, "#sendPrivate Nobody hello");

		assertThat(alice.events).contains(new Notice(NoticeCode.USER_NOT_CONNECTED, "Nobody"));
	}

	@Test
	void groupsListsRoomsInTheOrderOfJoining() {
		RecordingClient alice = signedIn("Alice");
		chatService.handleLine(alice, "#join MyGroup1");
		alice.events.clear();

		chatService.handleLine(alice, "#groups");

		assertThat(alice.events).containsExactly(new Groups(List.of("public", "MyGroup1")));
	}

	@Test
	void usersCommandListsNamedClients() {
		RecordingClient alice = signedIn("Alice");
		signedIn("bob");
		alice.events.clear();

		chatService.handleLine(alice, "#users");

		assertThat(alice.events).containsExactly(new Online(List.of("Alice", "bob")));
	}

	@Test
	void messageWithoutAnyRoomIsRefused() {
		RecordingClient alice = signedIn("Alice");
		RecordingClient bob = signedIn("Bob");
		chatService.handleLine(alice, "#leave public");

		chatService.handleLine(alice, "Anybody here?");

		assertThat(alice.events).contains(new Notice(NoticeCode.NOT_IN_ANY_ROOM, null));
		assertThat(bob.messages()).isEmpty();
	}

	@Test
	void disconnectFreesTheNameAndNotifiesOthers() {
		RecordingClient alice = signedIn("Alice");
		RecordingClient bob = signedIn("Bob");

		chatService.disconnect(alice);
		RecordingClient newcomer = new RecordingClient();
		chatService.connect(newcomer);
		chatService.handleLine(newcomer, "Alice");

		assertThat(bob.events).contains(new Presence(PresenceChange.LEFT, "Alice", null));
		assertThat(newcomer.events).contains(new Welcome("Alice"));
	}

	@Test
	void clientsOverTheLimitAreRefused() {
		for (int i = 0; i < MAX_CLIENTS; i++)
			signedIn("User" + i);
		RecordingClient extra = new RecordingClient();

		boolean accepted = chatService.connect(extra);

		assertThat(accepted).isFalse();
		assertThat(extra.events).containsExactly(new Notice(NoticeCode.SERVER_FULL, null));
	}

	@Test
	void unknownCommandIsReported() {
		RecordingClient alice = signedIn("Alice");

		chatService.handleLine(alice, "#dance now");

		assertThat(alice.events).contains(new Notice(NoticeCode.UNKNOWN_COMMAND, "#dance"));
	}

	@Test
	void sanitizeAppliesBackspacesAndRemovesControlCharacters() {
		assertThat(ChatService.sanitize("Dax\bve\u0007 \r")).isEqualTo("Dave");
	}

	private RecordingClient signedIn(String name) {
		RecordingClient client = new RecordingClient();
		chatService.connect(client);
		chatService.handleLine(client, name);
		return client;
	}

	private static final class RecordingClient extends ChatClient {

		private final List<ChatEvent> events = new CopyOnWriteArrayList<>();

		@Override
		public String getTransport() {
			return "test";
		}

		@Override
		public void send(ChatEvent event) {
			events.add(event);
		}

		@Override
		public void disconnect() {
		}

		List<Message> messages() {
			return events.stream().filter(Message.class::isInstance).map(Message.class::cast).toList();
		}
	}
}
