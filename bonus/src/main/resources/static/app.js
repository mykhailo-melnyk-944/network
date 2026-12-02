const DEFAULT_ROOM = 'public';
const INITIAL_RECONNECT_DELAY_MS = 1000;
const MAX_RECONNECT_DELAY_MS = 15000;

const NOTICE_TEXTS = {
	CONNECTED: () => 'Spojení se serverem bylo navázáno.',
	ENTER_NAME: () => 'Zadejte své jméno.',
	NAME_REQUIRED: () => 'Nejdříve zadejte své jméno.',
	NAME_HAS_SPACES: () => 'Jméno nesmí obsahovat mezery.',
	NAME_HAS_SPACES_RETRY: () => 'Jméno nesmí obsahovat mezery.',
	NAME_TAKEN: (value) => `Jméno ${value} už používá někdo jiný.`,
	NAME_TAKEN_RETRY: (value) => `Jméno ${value} už používá někdo jiný. Zvolte prosím jiné.`,
	NOT_IN_ANY_ROOM: () => 'Nejste v žádné místnosti. Vstupte do některé, nebo pošlete soukromou zprávu.',
	JOINED_ROOM: (value) => `Vstoupili jste do místnosti ${value}.`,
	ALREADY_IN_ROOM: (value) => `V místnosti ${value} už jste.`,
	LEFT_ROOM: (value) => `Opustili jste místnost ${value}.`,
	NOT_IN_ROOM: (value) => `V místnosti ${value} nejste.`,
	USER_NOT_CONNECTED: (value) => `Uživatel ${value} není připojen.`,
	USAGE: (value) => `Použití: ${value}`,
	UNKNOWN_COMMAND: (value) => `Neznámý příkaz ${value}. Dostupné příkazy: #setMyName, #sendPrivate, #join, #leave, #groups, #users.`,
	SERVER_FULL: () => 'Server je plný, zkuste to prosím později.',
};

const INFO_NOTICES = new Set(['JOINED_ROOM', 'LEFT_ROOM']);
const HIDDEN_NOTICES = new Set(['CONNECTED', 'ENTER_NAME']);
const LOGIN_NOTICES = new Set(['NAME_HAS_SPACES_RETRY', 'NAME_TAKEN_RETRY', 'NAME_REQUIRED', 'SERVER_FULL']);
const RENAME_NOTICES = new Set(['NAME_HAS_SPACES', 'NAME_TAKEN']);

const PRESENCE_TEXTS = {
	JOINED: (event) => `${event.name} je nyní online.`,
	LEFT: (event) => `${event.name} už není online.`,
	RENAMED: (event) => `${event.name} nyní vystupuje pod jménem ${event.newName}.`,
};

const timeFormat = new Intl.DateTimeFormat('cs-CZ', { hour: '2-digit', minute: '2-digit' });

const elements = Object.fromEntries([
	'menuButton', 'connection', 'connectionText', 'account', 'renameButton', 'accountAvatar', 'currentName',
	'logoutButton', 'loginView', 'loginForm', 'nameInput', 'loginError', 'loginButton', 'chatView', 'sidebarBackdrop',
	'roomList', 'noRoomsHint', 'joinForm', 'roomInput', 'groupsButton', 'userList', 'userCount', 'messages',
	'composer', 'targetLabel', 'cancelPrivateButton', 'messageInput', 'renameDialog', 'renameForm', 'renameInput',
	'renameError', 'renameCancelButton',
].map((id) => [id, document.getElementById(id)]));

const state = {
	socket: null,
	signedIn: false,
	ownName: null,
	requestedName: null,
	rooms: [],
	users: [],
	usersVersion: -1,
	privateRecipient: null,
	leavingOnPurpose: false,
	reconnectDelay: INITIAL_RECONNECT_DELAY_MS,
	reconnectTimer: null,
	roomsToRestore: null,
	silentNotices: new Set(),
};

const eventHandlers = {
	welcome: (event) => onWelcome(event.name),
	renamed: (event) => onRenamed(event.name),
	message: (event) => appendChatMessage({
		author: event.from,
		text: event.text,
		isOwn: false,
		isPrivate: event.privateMessage,
	}),
	sent: (event) => appendChatMessage({
		author: state.ownName,
		text: event.text,
		isOwn: true,
		isPrivate: Boolean(event.to),
		recipient: event.to,
		recipients: event.recipients,
	}),
	notice: (event) => onNotice(event.code, event.value),
	groups: (event) => appendSystemMessage(
		event.rooms.length ? `Vaše místnosti: ${event.rooms.join(', ')}` : 'Nejste v žádné místnosti.', 'info'),
	online: (event) => appendSystemMessage(`Online: ${event.names.join(', ')}`, 'info'),
	presence: (event) => onPresence(event),
	rooms: (event) => onRooms(event.rooms),
	users: (event) => onUsers(event),
};

function socketUrl() {
	const url = new URL('chat', window.location.href);
	url.protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
	return url.href;
}

function connect() {
	clearTimeout(state.reconnectTimer);
	state.leavingOnPurpose = false;
	state.signedIn = false;
	state.usersVersion = -1;
	setConnectionState('connecting', 'Připojování…');
	const socket = new WebSocket(socketUrl());
	state.socket = socket;
	socket.addEventListener('open', () => {
		if (state.socket !== socket) return;
		state.reconnectDelay = INITIAL_RECONNECT_DELAY_MS;
		setConnectionState('connected', 'Připojeno');
		socket.send(`#setMyName ${state.requestedName}`);
	});
	socket.addEventListener('message', (message) => {
		if (state.socket === socket) handleEvent(JSON.parse(message.data));
	});
	socket.addEventListener('close', () => {
		if (state.socket === socket) handleClose();
	});
}

function isConnected() {
	return state.socket !== null && state.socket.readyState === WebSocket.OPEN;
}

function sendLine(line) {
	if (!isConnected()) {
		appendSystemMessage('Nejste připojeni k serveru, zpráva nebyla odeslána.', 'error');
		return false;
	}
	state.socket.send(line);
	return true;
}

function handleEvent(event) {
	eventHandlers[event.type]?.(event);
}

function handleClose() {
	const wasSignedIn = state.signedIn;
	state.socket = null;
	state.signedIn = false;
	if (state.leavingOnPurpose) return;
	if (!elements.chatView.hidden) {
		if (wasSignedIn) {
			state.roomsToRestore = [...state.rooms];
			appendSystemMessage('Spojení se serverem bylo přerušeno. Zkouším se znovu připojit…', 'error');
		}
		scheduleReconnect();
		return;
	}
	setConnectionState('disconnected', 'Odpojeno');
	elements.loginButton.disabled = false;
	if (!elements.loginError.textContent) {
		elements.loginError.textContent = 'Nepodařilo se připojit k serveru. Zkuste to prosím znovu.';
	}
}

function scheduleReconnect() {
	const delay = state.reconnectDelay;
	state.reconnectDelay = Math.min(delay * 2, MAX_RECONNECT_DELAY_MS);
	setConnectionState('disconnected', `Odpojeno – nový pokus za ${Math.round(delay / 1000)} s`);
	state.reconnectTimer = setTimeout(connect, delay);
}

function onWelcome(name) {
	const restoring = state.roomsToRestore !== null;
	state.signedIn = true;
	state.ownName = name;
	state.requestedName = name;
	updateAccount();
	showChat();
	if (restoring) {
		restoreRooms();
		appendSystemMessage('Spojení bylo obnoveno.', 'info');
	} else {
		appendSystemMessage(`Vítejte, ${name}! Jste v místnosti ${DEFAULT_ROOM}.`, 'info');
	}
	elements.messageInput.focus();
}

function restoreRooms() {
	const rooms = state.roomsToRestore;
	state.roomsToRestore = null;
	rooms.filter((room) => room !== DEFAULT_ROOM).forEach((room) => {
		state.silentNotices.add(`JOINED_ROOM:${room}`);
		sendLine(`#join ${room}`);
	});
	if (!rooms.includes(DEFAULT_ROOM)) {
		state.silentNotices.add(`LEFT_ROOM:${DEFAULT_ROOM}`);
		sendLine(`#leave ${DEFAULT_ROOM}`);
	}
}

function onRenamed(name) {
	const changed = name !== state.ownName;
	state.ownName = name;
	state.requestedName = name;
	updateAccount();
	renderUsers();
	if (elements.renameDialog.open) elements.renameDialog.close();
	if (changed) appendSystemMessage(`Vaše jméno je nyní ${name}.`, 'info');
}

function onNotice(code, value) {
	if (state.silentNotices.delete(`${code}:${value}`)) return;
	const describe = NOTICE_TEXTS[code];
	const text = describe ? describe(value) : code;
	if (!state.signedIn) {
		if (LOGIN_NOTICES.has(code)) showLogin(text);
		return;
	}
	if (RENAME_NOTICES.has(code) && elements.renameDialog.open) {
		elements.renameError.textContent = text;
		return;
	}
	if (HIDDEN_NOTICES.has(code)) return;
	appendSystemMessage(text, INFO_NOTICES.has(code) ? 'info' : 'error');
}

function onPresence(event) {
	const describe = PRESENCE_TEXTS[event.change];
	if (describe) appendSystemMessage(describe(event), 'presence');
	if (state.privateRecipient !== event.name) return;
	if (event.change === 'RENAMED') setPrivateRecipient(event.newName);
	if (event.change === 'LEFT') setPrivateRecipient(null);
}

function onRooms(rooms) {
	state.rooms = rooms;
	renderRooms();
	renderUsers();
	renderComposerTarget();
}

function onUsers(event) {
	if (event.version < state.usersVersion) return;
	state.usersVersion = event.version;
	state.users = event.users;
	renderUsers();
}

function setConnectionState(connectionState, text) {
	elements.connection.dataset.state = connectionState;
	elements.connectionText.textContent = text;
	elements.connection.title = text;
}

function showLogin(errorText = '') {
	clearTimeout(state.reconnectTimer);
	closeSidebar();
	elements.chatView.hidden = true;
	elements.account.hidden = true;
	elements.menuButton.hidden = true;
	elements.loginView.hidden = false;
	elements.loginError.textContent = errorText;
	elements.loginButton.disabled = false;
	if (!elements.nameInput.value && state.requestedName) elements.nameInput.value = state.requestedName;
	elements.nameInput.focus();
}

function showChat() {
	elements.loginView.hidden = true;
	elements.chatView.hidden = false;
	elements.account.hidden = false;
	elements.menuButton.hidden = false;
}

function resetSession() {
	state.ownName = null;
	state.rooms = [];
	state.users = [];
	state.usersVersion = -1;
	state.privateRecipient = null;
	state.roomsToRestore = null;
	state.silentNotices.clear();
	state.reconnectDelay = INITIAL_RECONNECT_DELAY_MS;
	elements.messages.replaceChildren();
	renderRooms();
	renderUsers();
	renderComposerTarget();
}

function logout() {
	state.leavingOnPurpose = true;
	clearTimeout(state.reconnectTimer);
	const socket = state.socket;
	state.socket = null;
	state.signedIn = false;
	if (socket) socket.close(1000, 'logout');
	resetSession();
	setConnectionState('idle', 'Nepřipojeno');
	showLogin();
}

function validateName(name) {
	if (!name) return 'Zadejte jméno.';
	if (/\s/.test(name)) return 'Jméno nesmí obsahovat mezery.';
	return '';
}

function updateAccount() {
	elements.currentName.textContent = state.ownName;
	elements.accountAvatar.textContent = initialOf(state.ownName);
	elements.accountAvatar.style.setProperty('--hue', String(hueFor(state.ownName)));
}

function renderRooms() {
	elements.roomList.replaceChildren(...state.rooms.map(createRoomItem));
	elements.noRoomsHint.hidden = state.rooms.length > 0;
}

function createRoomItem(room) {
	const item = createElement('li', 'room');
	const name = createElement('span', 'room-name', room);
	name.title = room;
	const leaveButton = createElement('button', 'leave-button', '×');
	leaveButton.type = 'button';
	leaveButton.title = `Opustit místnost ${room}`;
	leaveButton.setAttribute('aria-label', `Opustit místnost ${room}`);
	leaveButton.addEventListener('click', () => sendLine(`#leave ${room}`));
	item.append(name, leaveButton);
	return item;
}

function renderUsers() {
	const ownRooms = new Set(state.rooms);
	elements.userCount.textContent = String(state.users.length);
	elements.userList.replaceChildren(...state.users.map((user) => createUserItem(user, ownRooms)));
}

function createUserItem(user, ownRooms) {
	const isSelf = user.name === state.ownName;
	const sharesRoom = user.rooms.some((room) => ownRooms.has(room));
	const button = createElement('button', 'user');
	button.type = 'button';
	button.disabled = isSelf;
	button.title = describeUser(user, isSelf, sharesRoom);
	button.classList.toggle('outside-rooms', !isSelf && !sharesRoom);
	button.classList.toggle('selected', user.name === state.privateRecipient);
	button.append(createAvatar(user.name), createElement('span', 'user-name', user.name));
	if (isSelf) button.append(createElement('span', 'tag self', 'vy'));
	button.append(createElement('span', 'tag', user.transport === 'tcp' ? 'TCP' : 'web'));
	button.addEventListener('click', () => {
		setPrivateRecipient(user.name);
		closeSidebar();
		elements.messageInput.focus();
	});
	const item = document.createElement('li');
	item.append(button);
	return item;
}

function describeUser(user, isSelf, sharesRoom) {
	if (isSelf) return 'To jste vy.';
	const rooms = user.rooms.length ? `Místnosti: ${user.rooms.join(', ')}.` : 'Není v žádné místnosti.';
	return sharesRoom
		? `${rooms} Kliknutím pošlete soukromou zprávu.`
		: `${rooms} Vaše zprávy do místností neuvidí, kliknutím pošlete soukromou zprávu.`;
}

function setPrivateRecipient(name) {
	state.privateRecipient = name;
	renderComposerTarget();
	renderUsers();
}

function renderComposerTarget() {
	const recipient = state.privateRecipient;
	elements.composer.classList.toggle('private', Boolean(recipient));
	elements.cancelPrivateButton.hidden = !recipient;
	if (recipient) {
		elements.targetLabel.textContent = `Soukromá zpráva pro ${recipient}`;
		elements.messageInput.placeholder = `Soukromá zpráva pro ${recipient}…`;
		return;
	}
	elements.targetLabel.textContent = state.rooms.length
		? `Zpráva do místností: ${state.rooms.join(', ')}`
		: 'Nejste v žádné místnosti – zprávu můžete poslat jen soukromě.';
	elements.messageInput.placeholder = 'Napište zprávu nebo příkaz…';
}

function appendChatMessage({ author, text, isOwn, isPrivate, recipient, recipients }) {
	const item = createElement('li', 'message');
	item.classList.toggle('own', isOwn);
	item.classList.toggle('private', isPrivate);
	const meta = createElement('div', 'message-meta');
	meta.append(isOwn ? createElement('span', 'message-author', 'Vy') : createReplyButton(author));
	if (isPrivate) meta.append(createElement('span', 'private-badge', isOwn ? `soukromě pro ${recipient}` : 'soukromě'));
	meta.append(createElement('time', 'message-time', timeFormat.format(new Date())));
	const bubble = createElement('div', 'bubble');
	bubble.append(meta, createElement('p', 'message-text', text));
	if (isOwn && !isPrivate && recipients === 0) {
		bubble.append(createElement('p', 'message-note', 'Ve vašich místnostech teď nikdo další není.'));
	}
	item.append(createAvatar(author), bubble);
	appendToLog(item);
}

function createReplyButton(author) {
	const button = createElement('button', 'message-author', author);
	button.type = 'button';
	button.title = `Odpovědět soukromě: ${author}`;
	button.addEventListener('click', () => {
		setPrivateRecipient(author);
		elements.messageInput.focus();
	});
	return button;
}

function appendSystemMessage(text, kind) {
	appendToLog(createElement('li', `system ${kind}`, text));
}

function appendToLog(item) {
	const list = elements.messages;
	const nearBottom = list.scrollHeight - list.scrollTop - list.clientHeight < 120;
	list.append(item);
	if (nearBottom || item.classList.contains('own')) list.scrollTop = list.scrollHeight;
}

function createElement(tagName, className, text) {
	const element = document.createElement(tagName);
	if (className) element.className = className;
	if (text !== undefined) element.textContent = text;
	return element;
}

function createAvatar(name) {
	const avatar = createElement('span', 'avatar', initialOf(name));
	avatar.style.setProperty('--hue', String(hueFor(name)));
	avatar.setAttribute('aria-hidden', 'true');
	return avatar;
}

function initialOf(name) {
	return name ? Array.from(name)[0].toUpperCase() : '?';
}

function hueFor(name) {
	let hue = 0;
	for (const character of name ?? '') hue = (hue * 31 + character.codePointAt(0)) % 360;
	return hue;
}

function openSidebar() {
	elements.chatView.classList.add('sidebar-open');
	elements.menuButton.setAttribute('aria-expanded', 'true');
}

function closeSidebar() {
	elements.chatView.classList.remove('sidebar-open');
	elements.menuButton.setAttribute('aria-expanded', 'false');
}

elements.loginForm.addEventListener('submit', (event) => {
	event.preventDefault();
	const name = elements.nameInput.value.trim();
	const problem = validateName(name);
	elements.loginError.textContent = problem;
	if (problem) return;
	state.requestedName = name;
	elements.loginButton.disabled = true;
	if (isConnected() && !state.signedIn) sendLine(`#setMyName ${name}`);
	else connect();
});

elements.composer.addEventListener('submit', (event) => {
	event.preventDefault();
	const text = elements.messageInput.value.trim();
	if (!text) return;
	const line = text.startsWith('#') || !state.privateRecipient
		? text
		: `#sendPrivate ${state.privateRecipient} ${text}`;
	if (sendLine(line)) elements.messageInput.value = '';
});

elements.messageInput.addEventListener('keydown', (event) => {
	if (event.key === 'Escape' && state.privateRecipient) setPrivateRecipient(null);
});

elements.cancelPrivateButton.addEventListener('click', () => {
	setPrivateRecipient(null);
	elements.messageInput.focus();
});

elements.joinForm.addEventListener('submit', (event) => {
	event.preventDefault();
	const room = elements.roomInput.value.trim();
	if (!room) {
		elements.roomInput.focus();
		return;
	}
	if (sendLine(`#join ${room}`)) elements.roomInput.value = '';
});

elements.groupsButton.addEventListener('click', () => sendLine('#groups'));

elements.renameButton.addEventListener('click', () => {
	elements.renameInput.value = state.ownName ?? '';
	elements.renameError.textContent = '';
	elements.renameDialog.showModal();
	elements.renameInput.select();
});

elements.renameCancelButton.addEventListener('click', () => elements.renameDialog.close());

elements.renameForm.addEventListener('submit', (event) => {
	event.preventDefault();
	const name = elements.renameInput.value.trim();
	const problem = validateName(name);
	elements.renameError.textContent = problem;
	if (problem) return;
	if (name === state.ownName) {
		elements.renameDialog.close();
		return;
	}
	sendLine(`#setMyName ${name}`);
});

elements.logoutButton.addEventListener('click', logout);

elements.menuButton.addEventListener('click', () => {
	if (elements.chatView.classList.contains('sidebar-open')) closeSidebar();
	else openSidebar();
});

elements.sidebarBackdrop.addEventListener('click', closeSidebar);

window.matchMedia('(max-width: 760px)').addEventListener('change', closeSidebar);

renderRooms();
renderUsers();
renderComposerTarget();
elements.nameInput.focus();
