/*
 * Pixel Dungeon
 * Copyright (C) 2012-2015 Oleg Dolya
 *
 * Shattered Pixel Dungeon
 * Copyright (C) 2014-2026 Evan Debenham
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>
 */

package com.shatteredpixel.shatteredpixeldungeon.playalong;

import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.SessionInfo;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.WireMessage;

import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;

import java.net.URI;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Cross-platform WebSocket client for Play Along Mode (Desktop & Android).
 */
public class PlayAlongClient {

	public interface StatusCallback {
		void onResult(SessionInfo info);
	}

	public interface WireMessageCallback {
		void onResult(WireMessage msg);
	}

	public interface ClientListener {
		void onJoinAck(WireMessage msg);
		void onJoinError(String error);
		void onWorldState(WireMessage msg);
		void onVisionState(WireMessage msg);
		void onSessionChanged(SessionInfo session);
		void onHostAnkhPopped(WireMessage msg);
		void onHostDied(WireMessage msg);
		void onPlayerDiedNotice(WireMessage msg);
		void onPlayerWonNotice(WireMessage msg);
		void onMilestoneRewardNotice(WireMessage msg);
		void onKillExpRewardNotice(WireMessage msg);
		void onStreamMessage(WireMessage msg);
		void onChatCommand(WireMessage msg);
		void onShatterCast(WireMessage msg);
		void onShatterState(WireMessage msg);
		default void onRoomChat(WireMessage msg) {}
		default void onChatState(WireMessage msg) {}
		default void onLobbyState(WireMessage msg) {}
		default void onLobbyStart(WireMessage msg) {}
		default void onLobbyClosed(WireMessage msg) {}
		default void onReturnToLobby(WireMessage msg) {}
		/**
		 * @param everOpened false when the socket never completed open (connect
		 *                   failed). True after any successful open this session,
		 *                   including a later drop.
		 */
		void onConnectionLost(boolean permanentlyFailed, int closeCode, String closeReason, boolean everOpened);
	}

	private static final int PING_TIMEOUT_MS = 1600;

	private final ClientListener listener;
	private volatile WebSocketClient socket;
	private volatile boolean intentionalClose = false;
	private volatile boolean lobbyMode = false;
	private volatile boolean reconnecting = false;
	private volatile long disconnectedSinceMs = 0L;
	/** True after any socket in this connect() attempt reached onOpen. */
	private volatile boolean everOpened = false;
	private volatile int lastCloseCode = -1;
	private volatile String lastCloseReason = "";

	private volatile String lastAddress;
	private volatile String lastUserId;
	private volatile String lastUsername;
	private volatile String lastClientToken;
	private volatile String lastHeroClass;
	private volatile int lastHeroLvl = 1;
	private volatile String lastModVersion;
	private volatile String lastSessionId;
	private volatile int lastDepth = 1;
	private volatile int lastBranch = 0;
	private volatile int lastPos = 0;
	private volatile String lastAction = "IDLE";

	public PlayAlongClient(ClientListener listener) {
		this.listener = listener;
	}

	public void setSpectating(boolean spectating) {
		this.lastAction = spectating ? "DEAD" : "IDLE";
	}

	public static void pingStatus(final String address, final StatusCallback callback) {
		Thread t = new Thread(() -> {
			SessionInfo result = null;
			WebSocketClient pingSocket = null;
			try {
				URI uri = PlayAlongProtocol.buildWebSocketUri(address);
				CountDownLatch latch = new CountDownLatch(1);
				AtomicReference<SessionInfo> ref = new AtomicReference<>();

				pingSocket = new WebSocketClient(uri, PlayAlongProtocol.websocketDraft()) {
					@Override
					public void onOpen(ServerHandshake handshakedata) {
						WireMessage ping = new WireMessage();
						ping.type = "status_ping";
						send(PlayAlongProtocol.GSON.toJson(ping));
					}

					@Override
					public void onMessage(String message) {
						try {
							WireMessage msg = PlayAlongProtocol.GSON.fromJson(message, WireMessage.class);
							if (msg != null && "status_pong".equals(msg.type)) {
								ref.set(msg.session);
								latch.countDown();
							}
						} catch (Exception ignored) {
						}
					}

					@Override
					public void onClose(int code, String reason, boolean remote) {
						latch.countDown();
					}

					@Override
					public void onError(Exception ex) {
						latch.countDown();
					}
				};
				pingSocket.setConnectionLostTimeout(0);
				if (pingSocket.connectBlocking(PING_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
					latch.await(PING_TIMEOUT_MS, TimeUnit.MILLISECONDS);
					result = ref.get();
				}
			} catch (Exception ignored) {
			} finally {
				if (pingSocket != null) {
					try {
						pingSocket.close();
					} catch (Exception ignored) {
					}
				}
			}
			if (callback != null) {
				callback.onResult(result);
			}
		}, "PlayAlongStatusPing");
		t.setDaemon(true);
		t.start();
	}

	public static void sendControlRequest(final String address, final WireMessage req,
	                                      final int timeoutMs, final WireMessageCallback callback) {
		Thread t = new Thread(() -> {
			WireMessage result = null;
			WebSocketClient ws = null;
			try {
				URI uri = PlayAlongProtocol.buildWebSocketUri(address);
				CountDownLatch latch = new CountDownLatch(1);
				AtomicReference<WireMessage> ref = new AtomicReference<>();
				final String reqJson = PlayAlongProtocol.GSON.toJson(req);
				final String expectedReqId = req.requestId;

				ws = new WebSocketClient(uri, PlayAlongProtocol.websocketDraft()) {
					@Override
					public void onOpen(ServerHandshake handshakedata) {
						send(reqJson);
					}

					@Override
					public void onMessage(String message) {
						try {
							WireMessage msg = PlayAlongProtocol.GSON.fromJson(message, WireMessage.class);
							if (msg != null && msg.type != null
									&& ("stream_state_resp".equals(msg.type)
									|| "stream_link_resp".equals(msg.type)
									|| "stream_cmd_resp".equals(msg.type))) {
								if (expectedReqId == null || msg.requestId == null || expectedReqId.equals(msg.requestId)) {
									ref.set(msg);
									latch.countDown();
								}
							}
						} catch (Exception ignored) {
						}
					}

					@Override
					public void onClose(int code, String reason, boolean remote) {
						latch.countDown();
					}

					@Override
					public void onError(Exception ex) {
						latch.countDown();
					}
				};
				ws.setConnectionLostTimeout(0);
				if (ws.connectBlocking(Math.min(3000, timeoutMs), TimeUnit.MILLISECONDS)) {
					latch.await(timeoutMs, TimeUnit.MILLISECONDS);
					result = ref.get();
				}
			} catch (Exception ignored) {
			} finally {
				if (ws != null) {
					try {
						ws.close();
					} catch (Exception ignored) {
					}
				}
			}
			if (callback != null) {
				callback.onResult(result);
			}
		}, "PlayAlongControlReq");
		t.setDaemon(true);
		t.start();
	}

	public synchronized void connect(String address, String userId, String username,
	                                 String clientToken, String heroClass, String modVersion, String sessionId,
	                                 int depth, int branch, int pos, boolean isRejoin) {
		connect(address, userId, username, clientToken, heroClass, 1, modVersion, sessionId,
				depth, branch, pos, isRejoin);
	}

	public synchronized void connect(String address, String userId, String username,
	                                 String clientToken, String heroClass, int heroLvl, String modVersion,
	                                 String sessionId, int depth, int branch, int pos, boolean isRejoin) {
		closeInternal();
		this.intentionalClose = false;
		this.lobbyMode = false;
		this.disconnectedSinceMs = 0L;
		this.everOpened = false;
		this.lastCloseCode = -1;
		this.lastCloseReason = "";
		this.lastAddress = address;
		this.lastUserId = userId;
		this.lastUsername = username;
		this.lastClientToken = clientToken;
		this.lastHeroClass = heroClass;
		this.lastHeroLvl = Math.max(1, heroLvl);
		this.lastModVersion = modVersion;
		this.lastSessionId = sessionId;
		this.lastDepth = depth;
		this.lastBranch = branch;
		this.lastPos = pos;
		this.lastAction = "IDLE";

		openSocket(isRejoin);
	}

	public synchronized void connectLobby(String address, String userId, String username,
	                                      String clientToken, String heroClass, String modVersion) {
		closeInternal();
		this.intentionalClose = false;
		this.lobbyMode = true;
		this.disconnectedSinceMs = 0L;
		this.everOpened = false;
		this.lastCloseCode = -1;
		this.lastCloseReason = "";
		this.lastAddress = address;
		this.lastUserId = userId;
		this.lastUsername = username;
		this.lastClientToken = clientToken;
		this.lastHeroClass = heroClass;
		this.lastHeroLvl = 1;
		this.lastModVersion = modVersion;
		this.lastSessionId = null;
		this.lastDepth = 1;
		this.lastBranch = 0;
		this.lastPos = 0;
		this.lastAction = "IDLE";

		openSocket(false);
	}

	public void sendLobbyUpdate(String heroClass, String username, boolean ready) {
		if (heroClass != null) this.lastHeroClass = heroClass;
		if (username != null) this.lastUsername = username;
		WireMessage msg = new WireMessage();
		msg.type = "lobby_update";
		msg.heroClass = heroClass;
		msg.username = username;
		msg.ready = ready;
		send(msg);
	}

	public void sendLobbyVote(int modeFor, int modeAgainst, int chalFor, int chalAgainst, int modFor, int modAgainst) {
		WireMessage msg = new WireMessage();
		msg.type = "lobby_vote";
		msg.modeForMask = modeFor;
		msg.modeAgainstMask = modeAgainst;
		msg.challengeForMask = chalFor;
		msg.challengeAgainstMask = chalAgainst;
		msg.modifierForMask = modFor;
		msg.modifierAgainstMask = modAgainst;
		send(msg);
	}

	public synchronized void reconnectIfNeeded(int depth, int branch, int pos) {
		if (intentionalClose || lastAddress == null) return;
		this.lastDepth = depth;
		this.lastBranch = branch;
		this.lastPos = pos;
		WebSocketClient cur = socket;
		if (cur != null && cur.isOpen()) return;
		openSocket(true);
	}

	private void openSocket(final boolean isRejoin) {
		try {
			URI uri = PlayAlongProtocol.buildWebSocketUri(lastAddress);
			final AtomicBoolean opened = new AtomicBoolean(false);
			WebSocketClient ws = new WebSocketClient(uri, PlayAlongProtocol.websocketDraft()) {
				@Override
				public void onOpen(ServerHandshake handshakedata) {
					opened.set(true);
					everOpened = true;
					reconnecting = false;

					WireMessage join = new WireMessage();
					if (lobbyMode) {
						join.type = "lobby_join";
						join.userId = lastUserId;
						join.username = lastUsername;
						join.clientToken = lastClientToken;
						join.heroClass = lastHeroClass;
						join.modVersion = lastModVersion;
					} else {
						join.type = isRejoin ? "rejoin" : "join";
						join.sessionId = lastSessionId;
						join.userId = lastUserId;
						join.username = lastUsername;
						join.clientToken = lastClientToken;
						join.heroClass = lastHeroClass;
						join.heroLvl = lastHeroLvl;
						join.modVersion = lastModVersion;
						join.depth = lastDepth;
						join.branch = lastBranch;
						join.pos = lastPos;
						join.action = lastAction;
					}
					send(PlayAlongProtocol.GSON.toJson(join));
				}

				@Override
				public void onMessage(String message) {
					if (message == null || message.length() > PlayAlongProtocol.MAX_CLIENT_INBOUND_CHARS) return;
					try {
						WireMessage msg = PlayAlongProtocol.GSON.fromJson(message, WireMessage.class);
						if (msg == null || msg.type == null || listener == null) return;
						switch (msg.type) {
							case "join_ack":
								disconnectedSinceMs = 0L;
								listener.onJoinAck(msg);
								break;
							case "join_error":
								intentionalClose = true;
								listener.onJoinError(msg.error);
								close();
								break;
							case "world_state":
								listener.onWorldState(msg);
								break;
							case "vision_state":
								listener.onVisionState(msg);
								break;
							case "session_changed":
								intentionalClose = true;
								listener.onSessionChanged(msg.session != null ? msg.session : null);
								break;
							case "host_ankh_popped":
								listener.onHostAnkhPopped(msg);
								break;
							case "host_died":
								intentionalClose = true;
								listener.onHostDied(msg);
								break;
							case "player_died_notice":
								listener.onPlayerDiedNotice(msg);
								break;
							case "player_won_notice":
								listener.onPlayerWonNotice(msg);
								break;
							case "milestone_reward_notice":
								listener.onMilestoneRewardNotice(msg);
								break;
							case "kill_exp_reward_notice":
								listener.onKillExpRewardNotice(msg);
								break;
							case "stream_state_resp":
							case "stream_link_resp":
							case "stream_cmd_resp":
								listener.onStreamMessage(msg);
								break;
							case "chat_command":
							case "chat_command_batch":
								listener.onChatCommand(msg);
								break;
							case "shatter_cast":
								listener.onShatterCast(msg);
								break;
							case "shatter_state":
								listener.onShatterState(msg);
								break;
							case "room_chat":
								listener.onRoomChat(msg);
								break;
							case "chat_state":
								listener.onChatState(msg);
								break;
							case "lobby_state":
								listener.onLobbyState(msg);
								break;
							case "lobby_start":
								intentionalClose = true;
								listener.onLobbyStart(msg);
								break;
							case "lobby_closed":
								intentionalClose = true;
								listener.onLobbyClosed(msg);
								break;
							case "return_to_lobby":
								intentionalClose = true;
								listener.onReturnToLobby(msg);
								break;
						}
					} catch (Exception ignored) {
					}
				}

				@Override
				public void onClose(int code, String reason, boolean remote) {
					lastCloseCode = code;
					lastCloseReason = reason == null ? "" : reason;
					if (intentionalClose) return;
					if (reason != null && reason.contains("Return to lobby")) {
						intentionalClose = true;
						listener.onReturnToLobby(null);
						return;
					}
					if (reason != null && reason.contains("Play Along session ended")) {
						intentionalClose = true;
						SessionInfo ended = new SessionInfo();
						ended.active = false;
						listener.onSessionChanged(ended);
						return;
					}
					if (reason != null && reason.contains("New Play Along session")) {
						intentionalClose = true;
						// Message may have been missed; service will status-ping for the new session.
						listener.onSessionChanged(null);
						return;
					}
					scheduleReconnect();
				}

				@Override
				public void onError(Exception ex) {
					if (!opened.get() && !intentionalClose) {
						scheduleReconnect();
					}
				}
			};
			ws.setConnectionLostTimeout(20);
			this.socket = ws;
			ws.connect();
		} catch (Exception e) {
			scheduleReconnect();
		}
	}

	private void scheduleReconnect() {
		if (intentionalClose || reconnecting) return;
		reconnecting = true;
		if (disconnectedSinceMs == 0L) {
			disconnectedSinceMs = System.currentTimeMillis();
		}
		Thread t = new Thread(() -> {
			try {
				Thread.sleep(3000);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				reconnecting = false;
				return;
			}
			reconnecting = false;
			if (intentionalClose) return;
			long elapsed = System.currentTimeMillis() - disconnectedSinceMs;
			boolean opened = everOpened;
			int code = lastCloseCode;
			String reason = lastCloseReason;
			if (elapsed > PlayAlongProtocol.CLIENT_RECONNECT_GRACE_MS) {
				intentionalClose = true;
				if (listener != null) listener.onConnectionLost(true, code, reason, opened);
				return;
			}
			if (listener != null) listener.onConnectionLost(false, code, reason, opened);
			openSocket(true);
		}, "PlayAlongReconnect");
		t.setDaemon(true);
		t.start();
	}

	public void send(WireMessage msg) {
		if (msg != null && "player_state".equals(msg.type)) {
			if (msg.depth > 0) this.lastDepth = msg.depth;
			this.lastBranch = msg.branch;
			this.lastPos = msg.pos;
			if (msg.action != null && !msg.action.isEmpty()) {
				this.lastAction = msg.action;
			}
		} else if (msg != null && "player_died".equals(msg.type)) {
			this.lastAction = "DEAD";
		}
		WebSocketClient ws = socket;
		if (ws != null && ws.isOpen()) {
			try {
				String json;
				if ("vision_chunk".equals(msg.type)) {
					json = PlayAlongVision.fitVisionChunkJson(msg);
				} else {
					json = PlayAlongProtocol.GSON.toJson(msg);
				}
				// The relay and the host both close the player with 1009 above this.
				if (json != null && json.length() <= PlayAlongProtocol.MAX_PACKET_LENGTH) {
					ws.send(json);
				}
			} catch (Exception ignored) {
			}
		}
	}

	public boolean isConnected() {
		WebSocketClient ws = socket;
		return ws != null && ws.isOpen();
	}

	public synchronized void close() {
		this.intentionalClose = true;
		closeInternal();
	}

	private void closeInternal() {
		WebSocketClient ws = this.socket;
		this.socket = null;
		if (ws != null) {
			try {
				ws.close();
			} catch (Exception ignored) {
			}
		}
	}
}
