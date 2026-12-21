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

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.Statistics;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongLobbyVotes.ResolvedLobbyRules;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.GhostState;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.LobbyPlayerState;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.LobbyState;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.SessionInfo;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.StreamEconomyState;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.TombstoneState;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.WipeEvent;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.ChatCommandPayload;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.WireMessage;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.scenes.InterlevelScene;
import com.watabou.noosa.Game;

import org.java_websocket.WebSocket;
import org.java_websocket.handshake.ClientHandshake;
import org.java_websocket.server.WebSocketServer;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Host-authoritative WebSocket server for Play Along Mode (listens on 0.0.0.0:port on desktop for optional direct LAN / port-forward connections).
 */
public class PlayAlongServer extends WebSocketServer {

	public interface HostCallbacks {
		void onWorldStateUpdated(List<GhostState> ghosts, List<TombstoneState> tombstones, int aliveCount);
		void onChatterDied(String username, int depth, String cause);
		void onChatterWon(String username, long durationMs);
		void onChatterBossSlain(String username, int depth, int awardedPts);
		default void onRoomChatReceived(String username, boolean fromHost, String message) {}
		default void onLobbyStateUpdated(LobbyState state) {}
		default void onLobbyCountdownFinished() {}
	}

	private static final int MAX_CLIENTS = 100;
	/** Raised so vision_chunk can share the window with player_state. */
	private static final int RATE_LIMIT_PER_SEC = 20;
	private static final long BOOT_REJOIN_GRACE_MS = 90_000L;
	private static final String OVERLAY_API_BASE = PlayAlongConfig.resolveHubUrl();

	private static class ClientRecord {
		String userId;
		String username;
		String clientToken = "";
		WebSocket conn;
		GhostState ghost;
		boolean alive = true;
		boolean won = false;
		final Set<Integer> claimedBossDepths = new HashSet<>();
		long disconnectedAtMs = 0L;
		long rateWindowStartMs = 0L;
		int rateCount = 0;
		long lastTextChatMs = 0L;
		final PlayAlongVision.VisionCache vision = new PlayAlongVision.VisionCache();
		/**
		 * Who this client is watching for Spirit Cam.
		 * Null/empty = not watching (living racers). Spectators set via watch_target.
		 */
		String watchUserId = null;
	}

	private static class LobbyRecord {
		String userId;
		String clientToken = "";
		WebSocket conn;
		LobbyPlayerState state;
		long rateWindowStartMs = 0L;
		int rateCount = 0;
	}

	private final HostCallbacks callbacks;
	private final ConcurrentMap<String, ClientRecord> clientsByUserId = new ConcurrentHashMap<>();
	private final ConcurrentMap<WebSocket, ClientRecord> connToClient = new ConcurrentHashMap<>();
	private final ConcurrentMap<String, LobbyRecord> lobbyByUserId = new ConcurrentHashMap<>();
	private final ConcurrentMap<WebSocket, LobbyRecord> connToLobby = new ConcurrentHashMap<>();
	private final ConcurrentMap<WebSocket, long[]> anonRateLimits = new ConcurrentHashMap<>();
	private final CopyOnWriteArrayList<TombstoneState> tombstones = new CopyOnWriteArrayList<>();

	private volatile boolean lobbyOpen = false;
	private volatile boolean lobbyVotingEnabled = true;
	private volatile boolean lobbyShatterAllowed = true;
	private volatile String lobbyRoomCode = "";
	private volatile LobbyPlayerState hostLobbyState;
	private volatile long lobbyCountdownEndsAtMs = 0L;
	private volatile int lastBroadcastCountdownSec = -1;
	private volatile boolean lobbyCountdownFired = false;
	private volatile boolean lobbyDirty = false;

	private volatile SessionInfo activeSession;
	private volatile GhostState hostGhost;
	private final PlayAlongVision.VisionCache hostVision = new PlayAlongVision.VisionCache();
	private volatile WipeEvent lastWipeEvent;
	private volatile boolean dirty = false;
	private volatile boolean visionDirty = false;
	private volatile long lastHostTextChatMs = 0L;
	/**
	 * Chat mirrors (bombs, spawns, …) queued so a raid becomes one frame per
	 * broadcast tick instead of one frame per command per player. The tick
	 * flushes this queue without also sending a world snapshot.
	 */
	private final ArrayDeque<ChatCommandPayload> chatQueue = new ArrayDeque<>();
	private final long serverStartedAtMs = System.currentTimeMillis();
	private volatile boolean sessionExplicitlyEnded = false;

	private ScheduledExecutorService ticker;
	private ExecutorService httpPool;

	public PlayAlongServer(int port, HostCallbacks callbacks) {
		// Android hosts only dial out via the relay; bind loopback so nothing
		// listens on the public interface. Desktop keeps 0.0.0.0 for optional direct LAN hosting.
		this(com.watabou.utils.DeviceCompat.isAndroid() ? "127.0.0.1" : "0.0.0.0",
				port, callbacks);
	}

	public PlayAlongServer(String bindHost, int port, HostCallbacks callbacks) {
		super(new InetSocketAddress(bindHost == null || bindHost.isEmpty() ? "0.0.0.0" : bindHost, port),
				Collections.singletonList(PlayAlongProtocol.websocketDraft()));
		this.callbacks = callbacks;
		setReuseAddr(true);
		setConnectionLostTimeout(30);
	}

	@Override
	public void onStart() {
		ticker = Executors.newSingleThreadScheduledExecutor(r -> {
			Thread t = new Thread(r, "PlayAlongBroadcast");
			t.setDaemon(true);
			return t;
		});
		ticker.scheduleAtFixedRate(this::tickBroadcast, 200, 200, TimeUnit.MILLISECONDS);
		httpPool = Executors.newFixedThreadPool(4, r -> {
			Thread t = new Thread(r, "PlayAlongHttpBridge");
			t.setDaemon(true);
			return t;
		});
	}

	public void stopServer() {
		if (lobbyOpen) {
			closeLobby("Server stopped");
		}
		if (ticker != null) {
			ticker.shutdownNow();
			ticker = null;
		}
		if (httpPool != null) {
			httpPool.shutdownNow();
			httpPool = null;
		}
		try {
			stop(1000);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	public SessionInfo getActiveSession() {
		return activeSession;
	}

	private void closeAllSessionClients(int code, String reason) {
		List<WebSocket> conns = new ArrayList<>(connToClient.keySet());
		for (WebSocket conn : conns) {
			if (conn != null && conn.isOpen()) {
				try {
					conn.close(code, reason);
				} catch (Exception ignored) {
				}
			}
		}
	}

	public synchronized void startSession(SessionInfo session, GhostState initialHost) {
		if (this.lobbyOpen) {
			closeLobby("Run started");
		}
		if (this.activeSession != null && (session == null || this.activeSession.sessionId == null
				|| !this.activeSession.sessionId.equals(session.sessionId))) {
			broadcastSessionChanged(session);
			closeAllSessionClients(1000, "New Play Along session started");
		}
		this.activeSession = session;
		this.hostGhost = initialHost;
		this.lastWipeEvent = null;
		this.sessionExplicitlyEnded = false;
		this.clientsByUserId.clear();
		this.connToClient.clear();
		this.tombstones.clear();
		this.hostVision.reset(0, 0, 0);
		synchronized (chatQueue) {
			chatQueue.clear();
		}
		this.dirty = true;
		this.visionDirty = false;
		this.lastHostTextChatMs = 0L;
	}

	/** Tell connected racers the host moved to a different save / new run before sockets close. */
	private void broadcastSessionChanged(SessionInfo newSession) {
		if (newSession == null) return;
		WireMessage msg = new WireMessage();
		msg.type = "session_changed";
		msg.sessionId = newSession.sessionId;
		msg.session = newSession;
		sendToSessionClients(PlayAlongProtocol.GSON.toJson(msg));
	}

	public synchronized WireMessage resumeSession(GhostState currentHost, int hp, int ht, String heroClass) {
		if (this.activeSession == null || !this.activeSession.active) {
			return null;
		}
		this.sessionExplicitlyEnded = false;
		this.hostGhost = currentHost;
		if (currentHost != null) {
			this.activeSession.hostDepth = currentHost.depth;
			this.activeSession.hostPos = currentHost.pos;
		}
		this.activeSession.hostHp = hp;
		this.activeSession.hostHt = ht;
		if (heroClass != null && !heroClass.isEmpty()) {
			this.activeSession.hostClass = heroClass;
		}
		this.dirty = true;
		return buildWorldStateMessage();
	}

	public synchronized void endSession() {
		if (this.lobbyOpen) {
			closeLobby("Lobby closed");
		}
		this.sessionExplicitlyEnded = true;
		if (this.activeSession != null) {
			this.activeSession.active = false;
		}
		closeAllSessionClients(1000, "Play Along session ended");
		this.clientsByUserId.clear();
		this.connToClient.clear();
		this.tombstones.clear();
		this.hostVision.reset(0, 0, 0);
		synchronized (chatQueue) {
			chatQueue.clear();
		}
		this.dirty = false;
		this.visionDirty = false;
		this.lastHostTextChatMs = 0L;
	}

	// ---- Pre-Run Voting Lobby ----

	public boolean isLobbyOpen() {
		return lobbyOpen;
	}

	public void openLobby(LobbyPlayerState initialHost, boolean votingEnabled, boolean shatterAllowed) {
		openLobby(initialHost, votingEnabled, shatterAllowed, false);
	}

	/**
	 * @param recallRacers when true, racers are told to rejoin this same lobby
	 *                     instead of being dropped on the title screen
	 */
	public void openLobby(LobbyPlayerState initialHost, boolean votingEnabled, boolean shatterAllowed,
	                      boolean recallRacers) {
		LobbyState snapshot;
		List<WebSocket> endedRacers = null;
		String endedJson = null;
		synchronized (this) {
			if (activeSession != null || !connToClient.isEmpty()) {
				if (activeSession == null) {
					activeSession = new SessionInfo();
				}
				activeSession.active = false;
				WireMessage notice = new WireMessage();
				notice.type = recallRacers ? "return_to_lobby" : "session_changed";
				notice.session = activeSession;
				notice.message = recallRacers
						? "Host died. Back to the lobby."
						: "Play Along session ended";
				endedJson = PlayAlongProtocol.GSON.toJson(notice);
				endedRacers = new ArrayList<>(connToClient.keySet());
				sessionExplicitlyEnded = true;
				clientsByUserId.clear();
				connToClient.clear();
				tombstones.clear();
				hostGhost = null;
				hostVision.reset(0, 0, 0);
				synchronized (chatQueue) {
					chatQueue.clear();
				}
				dirty = false;
				visionDirty = false;
				lastHostTextChatMs = 0L;
			}
			if (!connToLobby.isEmpty()) {
				List<WebSocket> stale = new ArrayList<>(connToLobby.keySet());
				for (WebSocket c : stale) {
					if (c != null && c.isOpen()) {
						try {
							c.close(1000, "Lobby reopened");
						} catch (Exception ignored) {
						}
					}
				}
			}
			lobbyByUserId.clear();
			connToLobby.clear();
			activeSession = null;
			lastWipeEvent = null;
			sessionExplicitlyEnded = false;

			lobbyOpen = true;
			lobbyVotingEnabled = votingEnabled;
			lobbyShatterAllowed = shatterAllowed;
			lobbyCountdownEndsAtMs = 0L;
			lastBroadcastCountdownSec = -1;
			lobbyCountdownFired = false;

			LobbyPlayerState host = new LobbyPlayerState();
			host.userId = (initialHost != null && initialHost.userId != null && !initialHost.userId.trim().isEmpty())
					? initialHost.userId.trim()
					: PlayAlongVision.HOST_USER_ID;
			String rawHostName = (initialHost != null && initialHost.username != null)
					? initialHost.username.trim()
					: "";
			host.username = rawHostName.isEmpty() ? safeHostDisplayName() : trimHostName(rawHostName);
			host.heroClass = safeHeroClass(initialHost != null ? initialHost.heroClass : "WARRIOR");
			host.isHost = true;
			host.ready = initialHost != null && initialHost.ready;
			if (initialHost != null) {
				applySanitizedVotes(host,
						initialHost.modeForMask, initialHost.modeAgainstMask,
						initialHost.challengeForMask, initialHost.challengeAgainstMask,
						initialHost.modifierForMask, initialHost.modifierAgainstMask);
			}
			hostLobbyState = host;
			lobbyDirty = true;
			snapshot = buildLobbyStateLocked(System.currentTimeMillis(), collectLobbyPlayersLocked());
		}
		if (endedJson != null && endedRacers != null) {
			String closeReason = recallRacers ? "Return to lobby" : "Play Along session ended";
			for (WebSocket conn : endedRacers) {
				safeSend(conn, endedJson);
				if (conn != null && conn.isOpen()) {
					try {
						conn.close(1000, closeReason);
					} catch (Exception ignored) {
					}
				}
			}
		}
		if (callbacks != null) {
			callbacks.onLobbyStateUpdated(snapshot);
		}
	}

	public void closeLobby(String reason) {
		List<WebSocket> conns;
		synchronized (this) {
			if (!lobbyOpen && connToLobby.isEmpty() && lobbyByUserId.isEmpty() && hostLobbyState == null) {
				return;
			}
			lobbyOpen = false;
			lobbyCountdownEndsAtMs = 0L;
			lastBroadcastCountdownSec = -1;
			lobbyCountdownFired = false;
			lobbyDirty = false;
			hostLobbyState = null;
			conns = new ArrayList<>(connToLobby.keySet());
			connToLobby.clear();
			lobbyByUserId.clear();
		}
		if (!conns.isEmpty()) {
			WireMessage closed = new WireMessage();
			closed.type = "lobby_closed";
			closed.message = reason != null ? reason : "Lobby closed";
			closed.error = closed.message;
			String json = PlayAlongProtocol.GSON.toJson(closed);
			for (WebSocket conn : conns) {
				safeSend(conn, json);
				if (conn != null && conn.isOpen()) {
					try {
						conn.close(1000, closed.message);
					} catch (Exception ignored) {
					}
				}
			}
		}
	}

	public void updateHostLobby(String displayName, String heroClass, boolean ready,
	                            int modeFor, int modeAgainst,
	                            int chalFor, int chalAgainst,
	                            int modFor, int modAgainst) {
		LobbyState snapshot = null;
		synchronized (this) {
			if (!lobbyOpen || hostLobbyState == null) return;
			if (displayName != null && !displayName.trim().isEmpty()) {
				hostLobbyState.username = trimHostName(displayName);
			}
			if (heroClass != null) {
				hostLobbyState.heroClass = safeHeroClass(heroClass);
			}
			hostLobbyState.ready = ready;
			applySanitizedVotes(hostLobbyState, modeFor, modeAgainst, chalFor, chalAgainst, modFor, modAgainst);
			evaluateLobbyCountdownLocked(System.currentTimeMillis());
			lobbyDirty = true;
			snapshot = buildLobbyStateLocked(System.currentTimeMillis(), collectLobbyPlayersLocked());
		}
		if (snapshot != null && callbacks != null) {
			callbacks.onLobbyStateUpdated(snapshot);
		}
	}

	public void setLobbyVotingEnabled(boolean enabled) {
		LobbyState snapshot = null;
		synchronized (this) {
			this.lobbyVotingEnabled = enabled;
			if (lobbyOpen) {
				this.lobbyDirty = true;
				snapshot = buildLobbyStateLocked(System.currentTimeMillis(), collectLobbyPlayersLocked());
			}
		}
		if (snapshot != null && callbacks != null) {
			callbacks.onLobbyStateUpdated(snapshot);
		}
	}

	public void setLobbyRoomCode(String code) {
		LobbyState snapshot = null;
		synchronized (this) {
			this.lobbyRoomCode = code != null ? code.trim() : "";
			if (PlayAlongProtocol.isReservedRoom(this.lobbyRoomCode)) {
				this.lobbyShatterAllowed = false;
			}
			if (lobbyOpen) {
				this.lobbyDirty = true;
				snapshot = buildLobbyStateLocked(System.currentTimeMillis(), collectLobbyPlayersLocked());
			}
		}
		if (snapshot != null && callbacks != null) {
			callbacks.onLobbyStateUpdated(snapshot);
		}
	}

	public synchronized LobbyState getLobbyStateSnapshot() {
		if (!lobbyOpen) return null;
		return buildLobbyStateLocked(System.currentTimeMillis(), collectLobbyPlayersLocked());
	}

	public synchronized ResolvedLobbyRules getResolvedLobbyRules() {
		return PlayAlongLobbyVotes.resolve(collectLobbyPlayersLocked(), lobbyVotingEnabled, lobbyShatterAllowed);
	}

	public void beginSessionFromLobby(SessionInfo launchInfo) {
		beginSessionFromLobbyInternal(launchInfo, false, false);
	}

	/**
	 * Atomically closes the lobby and begins {@code launchInfo}, resolving the latest
	 * winning rules under the server lock. When {@code requireAllReady} is true (auto-start),
	 * aborts cleanly and returns {@code false} if the countdown was cancelled or any player
	 * is no longer ready.
	 */
	public boolean tryBeginSessionFromLobby(SessionInfo launchInfo, boolean requireAllReady) {
		return beginSessionFromLobbyInternal(launchInfo, requireAllReady, true);
	}

	private boolean beginSessionFromLobbyInternal(SessionInfo launchInfo, boolean requireAllReady,
	                                              boolean resolveLatestRules) {
		if (launchInfo == null) return false;
		List<WebSocket> lobbyConns;
		synchronized (this) {
			if (resolveLatestRules) {
				if (!lobbyOpen) return false;
				List<LobbyPlayerState> players = collectLobbyPlayersLocked();
				if (requireAllReady && (!lobbyCountdownFired || !PlayAlongLobbyVotes.canAutoStart(players))) {
					return false;
				}
				ResolvedLobbyRules rules = PlayAlongLobbyVotes.resolve(
						players, lobbyVotingEnabled, lobbyShatterAllowed);
				launchInfo.challenges = rules.challenges;
				launchInfo.modifiers = rules.modifiers;
				launchInfo.shatterEnabled = rules.shatterEnabled;
			}

			lobbyOpen = false;
			lobbyCountdownEndsAtMs = 0L;
			lastBroadcastCountdownSec = -1;
			lobbyCountdownFired = false;
			lobbyDirty = false;
			hostLobbyState = null;

			activeSession = launchInfo;
			lastWipeEvent = null;
			sessionExplicitlyEnded = false;
			hostGhost = null;
			clientsByUserId.clear();
			connToClient.clear();
			tombstones.clear();
			hostVision.reset(0, 0, 0);
			synchronized (chatQueue) {
				chatQueue.clear();
			}
			dirty = false;
			visionDirty = false;
			lastHostTextChatMs = 0L;

			lobbyConns = new ArrayList<>(connToLobby.keySet());
			connToLobby.clear();
			lobbyByUserId.clear();
		}

		if (!lobbyConns.isEmpty()) {
			WireMessage startMsg = new WireMessage();
			startMsg.type = "lobby_start";
			startMsg.sessionId = launchInfo.sessionId;
			startMsg.session = launchInfo;
			String json = PlayAlongProtocol.GSON.toJson(startMsg);
			for (WebSocket conn : lobbyConns) {
				safeSend(conn, json);
			}
		}
		return true;
	}

	public synchronized void attachHostToActiveSession(GhostState hg, int hp, int ht, String heroClass) {
		if (activeSession == null) return;
		this.sessionExplicitlyEnded = false;
		this.hostGhost = hg;
		this.activeSession.inDungeon = true;
		if (hg != null) {
			this.activeSession.hostDepth = hg.depth;
			this.activeSession.hostPos = hg.pos;
		}
		this.activeSession.hostHp = hp;
		this.activeSession.hostHt = ht;
		if (heroClass != null && !heroClass.isEmpty()) {
			this.activeSession.hostClass = safeHeroClass(heroClass);
		}
		this.dirty = true;
	}

	private static String trimHostName(String raw) {
		if (raw == null) return "Host";
		String s = raw.trim().replaceAll("\\s+", " ");
		if (s.length() > 16) s = s.substring(0, 16).trim();
		return s.isEmpty() ? "Host" : s;
	}

	private String safeLobbyHostName() {
		LobbyPlayerState host = hostLobbyState;
		if (host != null && host.username != null && !host.username.isEmpty()) {
			return host.username;
		}
		return safeHostDisplayName();
	}

	private static void applySanitizedVotes(LobbyPlayerState target,
	                                        int modeFor, int modeAgainst,
	                                        int chalFor, int chalAgainst,
	                                        int modFor, int modAgainst) {
		target.modeForMask = PlayAlongLobbyVotes.sanitizeForMask(modeFor, PlayAlongLobbyVotes.MODE_ALL_MASK);
		target.modeAgainstMask = PlayAlongLobbyVotes.sanitizeAgainstMask(modeFor, modeAgainst, PlayAlongLobbyVotes.MODE_ALL_MASK);
		int allowedC = PlayAlongLobbyVotes.allowedChallengeMask();
		target.challengeForMask = PlayAlongLobbyVotes.sanitizeForMask(chalFor, allowedC);
		target.challengeAgainstMask = PlayAlongLobbyVotes.sanitizeAgainstMask(chalFor, chalAgainst, allowedC);
		int allowedM = PlayAlongLobbyVotes.allowedModifierMask();
		target.modifierForMask = PlayAlongLobbyVotes.sanitizeForMask(modFor, allowedM);
		target.modifierAgainstMask = PlayAlongLobbyVotes.sanitizeAgainstMask(modFor, modAgainst, allowedM);
	}

	private List<LobbyPlayerState> collectLobbyPlayersLocked() {
		List<LobbyPlayerState> list = new ArrayList<>();
		if (hostLobbyState != null) {
			list.add(copyLobbyPlayer(hostLobbyState));
		}
		for (LobbyRecord rec : lobbyByUserId.values()) {
			if (rec != null && rec.state != null) {
				list.add(copyLobbyPlayer(rec.state));
			}
		}
		return list;
	}

	private static LobbyPlayerState copyLobbyPlayer(LobbyPlayerState src) {
		LobbyPlayerState p = new LobbyPlayerState();
		p.userId = src.userId;
		p.username = src.username;
		p.heroClass = src.heroClass;
		p.isHost = src.isHost;
		p.ready = src.ready;
		p.modeForMask = src.modeForMask;
		p.modeAgainstMask = src.modeAgainstMask;
		p.challengeForMask = src.challengeForMask;
		p.challengeAgainstMask = src.challengeAgainstMask;
		p.modifierForMask = src.modifierForMask;
		p.modifierAgainstMask = src.modifierAgainstMask;
		return p;
	}

	private static LobbyState copyLobbyState(LobbyState src) {
		LobbyState dst = new LobbyState();
		dst.roomCode = src.roomCode;
		dst.hostDisplayName = src.hostDisplayName;
		dst.votingEnabled = src.votingEnabled;
		dst.shatterAllowed = src.shatterAllowed;
		dst.countdownSec = src.countdownSec;
		dst.winningShatter = src.winningShatter;
		dst.winningChallenges = src.winningChallenges;
		dst.winningModifiers = src.winningModifiers;
		if (src.players != null) {
			for (LobbyPlayerState p : src.players) {
				if (p != null) dst.players.add(copyLobbyPlayer(p));
			}
		}
		return dst;
	}

	private int computeCountdownSecLocked(long now) {
		if (lobbyCountdownEndsAtMs <= 0L) return -1;
		long rem = lobbyCountdownEndsAtMs - now;
		if (rem <= 0L) return 0;
		return (int) ((rem + 999L) / 1000L);
	}

	private void evaluateLobbyCountdownLocked(long now) {
		if (!lobbyOpen) {
			lobbyCountdownEndsAtMs = 0L;
			lastBroadcastCountdownSec = -1;
			lobbyCountdownFired = false;
			return;
		}
		List<LobbyPlayerState> players = collectLobbyPlayersLocked();
		if (PlayAlongLobbyVotes.canAutoStart(players)) {
			if (lobbyCountdownEndsAtMs <= 0L) {
				lobbyCountdownEndsAtMs = now + 5_000L;
				lobbyCountdownFired = false;
			}
		} else {
			lobbyCountdownEndsAtMs = 0L;
			lastBroadcastCountdownSec = -1;
			lobbyCountdownFired = false;
		}
	}

	private LobbyState buildLobbyStateLocked(long now, List<LobbyPlayerState> players) {
		LobbyState state = new LobbyState();
		state.roomCode = lobbyRoomCode != null ? lobbyRoomCode : "";
		state.hostDisplayName = safeLobbyHostName();
		state.votingEnabled = lobbyVotingEnabled;
		state.shatterAllowed = lobbyShatterAllowed;
		state.countdownSec = computeCountdownSecLocked(now);
		state.players = players;
		ResolvedLobbyRules rules = PlayAlongLobbyVotes.resolve(players, lobbyVotingEnabled, lobbyShatterAllowed);
		state.winningShatter = rules.shatterEnabled;
		state.winningChallenges = rules.challenges;
		state.winningModifiers = rules.modifiers;
		return state;
	}

	private void sendToLobbyClients(String json) {
		if (json == null) return;
		for (WebSocket conn : connToLobby.keySet()) {
			safeSend(conn, json);
		}
	}

	public void updateHostState(GhostState ghost) {
		this.hostGhost = ghost;
		if (activeSession != null && ghost != null) {
			activeSession.hostDepth = ghost.depth;
			activeSession.hostPos = ghost.pos;
		}
		this.dirty = true;
	}

	public void updateHostVitals(int hp, int ht) {
		if (activeSession != null) {
			activeSession.hostHp = hp;
			activeSession.hostHt = ht;
		}
		if (hostGhost != null && ht > 0) {
			hostGhost.hpPct = Math.max(0f, Math.min(1f, (float) hp / ht));
		}
		this.dirty = true;
	}

	/** Host dungeon vision for Spirit Cam. Built locally — never uploaded. */
	public void updateHostVision(PlayAlongVision.VisionCache snapshot) {
		if (snapshot == null || snapshot.length <= 0) return;
		hostVision.reset(snapshot.depth, snapshot.branch, snapshot.length);
		System.arraycopy(snapshot.visited, 0, hostVision.visited, 0, snapshot.length);
		System.arraycopy(snapshot.mapped, 0, hostVision.mapped, 0, snapshot.length);
		System.arraycopy(snapshot.fov, 0, hostVision.fov, 0, snapshot.length);
		hostVision.seq = snapshot.seq;
		hostVision.dirty = true;
		visionDirty = true;
	}

	public void broadcastHostAnkhPopped() {
		SessionInfo session = activeSession;
		if (session == null || !session.active) return;

		WireMessage msg = new WireMessage();
		msg.type = "host_ankh_popped";
		msg.sessionId = session.sessionId;
		msg.activePlayers = countAliveClients();
		sendToSessionClients(PlayAlongProtocol.GSON.toJson(msg));
	}

	private static String normalizeChatUsername(String raw) {
		if (raw == null) return "";
		String s = raw.trim();
		while (s.startsWith("@")) {
			s = s.substring(1).trim();
		}
		return s.toLowerCase(Locale.ROOT);
	}

	public void broadcastChatCommand(PlayAlongProtocol.ChatCommandPayload payload) {
		SessionInfo session = activeSession;
		if (session == null || !session.active || payload == null) return;

		boolean isConfig = "spawn_scale_config".equals(payload.command);
		if (!isConfig && !PlayAlongService.hostHoldsStreamRoom()) {
			return;
		}
		if (!isConfig) {
			enqueueChatCommand(payload);
			return;
		}

		WireMessage msg = new WireMessage();
		msg.type = "chat_command";
		msg.sessionId = session.sessionId;
		msg.chatCommand = payload;
		String json = PlayAlongProtocol.GSON.toJson(msg);

		String senderNorm = normalizeChatUsername(payload.username);
		String senderSanitized = senderNorm.isEmpty()
				? ""
				: PlayAlongProtocol.sanitizeUsername(senderNorm, "01").toLowerCase(Locale.ROOT);

		for (Map.Entry<WebSocket, ClientRecord> entry : connToClient.entrySet()) {
			WebSocket conn = entry.getKey();
			ClientRecord rec = entry.getValue();
			if (rec == null || (!isConfig && !rec.alive)) continue;
			if (!isConfig && !senderNorm.isEmpty()) {
				String recNorm = normalizeChatUsername(rec.username);
				if (recNorm.equals(senderNorm)
						|| (!senderSanitized.isEmpty() && recNorm.equals(senderSanitized))) {
					continue;
				}
			}
			safeSend(conn, json);
		}
	}

	public synchronized WipeEvent triggerHostWipe(int hostDepth, String hostCause) {
		SessionInfo session = activeSession;
		WipeEvent wipe = new WipeEvent();
		wipe.sessionId = session != null ? session.sessionId : "";
		wipe.hostDepth = hostDepth;
		wipe.hostCause = (hostCause == null || hostCause.isEmpty()) ? "Unknown" : hostCause;
		wipe.timestampMs = System.currentTimeMillis();

		List<String> names = new ArrayList<>();
		int victims = 0;
		for (ClientRecord rec : clientsByUserId.values()) {
			if (rec.alive) {
				victims++;
				names.add(rec.username);
				rec.alive = false;
				if (rec.ghost != null) rec.ghost.action = "DEAD";
			}
		}
		wipe.victims = victims;
		if (!names.isEmpty()) {
			int cap = Math.min(names.size(), 6);
			StringBuilder sb = new StringBuilder();
			for (int i = 0; i < cap; i++) {
				if (i > 0) sb.append(", ");
				sb.append(names.get(i));
			}
			if (names.size() > cap) {
				sb.append(" +").append(names.size() - cap).append(" more");
			}
			wipe.victimNames = sb.toString();
		}

		this.lastWipeEvent = wipe;
		PlayAlongCatchup.onHostWipe();
		if (session != null) {
			session.active = false;
			session.activePlayers = 0;
		}

		WireMessage msg = new WireMessage();
		msg.type = "host_died";
		msg.sessionId = wipe.sessionId;
		msg.depth = wipe.hostDepth;
		msg.cause = wipe.hostCause;
		msg.victims = wipe.victims;
		msg.victimNames = wipe.victimNames;
		sendToSessionClients(PlayAlongProtocol.GSON.toJson(msg));

		return wipe;
	}

	public int countAliveClients() {
		int count = 0;
		for (ClientRecord rec : clientsByUserId.values()) {
			if (rec.alive) count++;
		}
		return count;
	}

	@Override
	public void onOpen(WebSocket conn, ClientHandshake handshake) {
		if (getConnections().size() > MAX_CLIENTS) {
			conn.close(1008, "Lobby full");
		}
	}

	@Override
	public void onClose(WebSocket conn, int code, String reason, boolean remote) {
		anonRateLimits.remove(conn);
		ClientRecord rec = connToClient.remove(conn);
		if (rec != null && rec.conn == conn) {
			rec.conn = null;
			rec.disconnectedAtMs = System.currentTimeMillis();
			dirty = true;
		}
		cleanupLobbyConnection(conn);
	}

	@Override
	public void onError(WebSocket conn, Exception ex) {
		if (conn != null) {
			anonRateLimits.remove(conn);
			ClientRecord rec = connToClient.remove(conn);
			if (rec != null && rec.conn == conn) {
				rec.conn = null;
				rec.disconnectedAtMs = System.currentTimeMillis();
			}
			cleanupLobbyConnection(conn);
		}
	}

	private void cleanupLobbyConnection(WebSocket conn) {
		LobbyState snapshot = null;
		synchronized (this) {
			LobbyRecord lrec = connToLobby.remove(conn);
			if (lrec != null && lrec.conn == conn) {
				lobbyByUserId.remove(lrec.userId, lrec);
				if (lobbyOpen) {
					// A departure invalidates any in-flight countdown fire and restarts if >=2 ready remain.
					lobbyCountdownEndsAtMs = 0L;
					lastBroadcastCountdownSec = -1;
					lobbyCountdownFired = false;
					evaluateLobbyCountdownLocked(System.currentTimeMillis());
					lobbyDirty = true;
					snapshot = buildLobbyStateLocked(System.currentTimeMillis(), collectLobbyPlayersLocked());
				}
			}
		}
		if (snapshot != null && callbacks != null) {
			callbacks.onLobbyStateUpdated(snapshot);
		}
	}

	@Override
	public void onMessage(WebSocket conn, String message) {
		if (message == null || message.length() > PlayAlongProtocol.MAX_PACKET_LENGTH) {
			conn.close(1009, "Message too large");
			return;
		}
		if (!allowRate(conn)) {
			return;
		}

		WireMessage msg;
		try {
			msg = PlayAlongProtocol.GSON.fromJson(message, WireMessage.class);
		} catch (Exception e) {
			return;
		}
		if (msg == null || msg.type == null) return;

		switch (msg.type) {
			case "status_ping":
				handleStatusPing(conn);
				break;
			case "lobby_join":
				handleLobbyJoin(conn, msg);
				break;
			case "lobby_update":
				handleLobbyUpdate(conn, msg);
				break;
			case "lobby_vote":
				handleLobbyVote(conn, msg);
				break;
			case "join":
			case "rejoin":
				handleJoin(conn, msg, "rejoin".equals(msg.type));
				break;
			case "player_state":
				handlePlayerState(conn, msg);
				break;
			case "vision_chunk":
				handleVisionChunk(conn, msg);
				break;
			case "watch_target":
				handleWatchTarget(conn, msg);
				break;
			case "player_died":
				handlePlayerDied(conn, msg);
				break;
			case "player_won":
				handlePlayerWon(conn, msg);
				break;
			case "player_boss_slain":
				handlePlayerBossSlain(conn, msg);
				break;
			case "player_kill_exp_batch":
				handlePlayerKillExpBatch(conn, msg);
				break;
			case "stream_state_req":
				handleStreamStateRequest(conn, msg);
				break;
			case "stream_link_req":
				handleStreamLinkRequest(conn, msg);
				break;
			case "stream_cmd_req":
				handleStreamCommandRequest(conn, msg);
				break;
			case "shatter_cast":
				handleShatterCast(conn, msg);
				break;
			case "room_chat":
				handleRoomChat(conn, msg);
				break;
			default:
				// Strict host authority: ignore any unauthorized or host-only packet types from clients.
				break;
		}
	}

	private void handleShatterCast(WebSocket conn, WireMessage msg) {
		if (PlayAlongService.hostHoldsStreamRoom()) return;
		SessionInfo session = activeSession;
		if (session == null || !session.active || !ShatterCommands.roomEnabled()) return;
		ClientRecord sender = connToClient.get(conn);
		if (sender == null || !sender.alive) return;
		ChatCommandPayload payload = msg.chatCommand;
		if (payload == null || payload.command == null) return;
		if (payload.username == null || payload.username.isEmpty()) {
			payload.username = sender.username;
		}
		broadcastShatterCast(payload, sender.username);
		Game.runOnRenderThread(() -> ShatterCommands.applyIncoming(payload));
	}

	/**
	 * Relay a Shatter cast to every living racer except {@code excludeUsername}.
	 * Reserved stream rooms drop these.
	 */
	public void broadcastShatterCast(ChatCommandPayload payload, String excludeUsername) {
		if (PlayAlongService.hostHoldsStreamRoom()) return;
		SessionInfo session = activeSession;
		if (session == null || !session.active || payload == null) return;
		if (!ShatterCommands.roomEnabled()) return;

		WireMessage msg = new WireMessage();
		msg.type = "shatter_cast";
		msg.sessionId = session.sessionId;
		msg.chatCommand = payload;
		String json = PlayAlongProtocol.GSON.toJson(msg);

		String excludeNorm = normalizeChatUsername(excludeUsername);
		String excludeSanitized = excludeNorm.isEmpty()
				? ""
				: PlayAlongProtocol.sanitizeUsername(excludeNorm, "01").toLowerCase(Locale.ROOT);

		for (Map.Entry<WebSocket, ClientRecord> entry : connToClient.entrySet()) {
			WebSocket conn = entry.getKey();
			ClientRecord rec = entry.getValue();
			if (rec == null || !rec.alive) continue;
			if (!excludeNorm.isEmpty()) {
				String recNorm = normalizeChatUsername(rec.username);
				if (recNorm.equals(excludeNorm)
						|| (!excludeSanitized.isEmpty() && recNorm.equals(excludeSanitized))) {
					continue;
				}
			}
			safeSend(conn, json);
		}
	}

	public void broadcastShatterState() {
		if (PlayAlongService.hostHoldsStreamRoom()) return;
		SessionInfo session = activeSession;
		if (session == null || !session.active) return;
		session.shatterEnabled = ShatterCommands.roomEnabled();
		WireMessage msg = new WireMessage();
		msg.type = "shatter_state";
		msg.sessionId = session.sessionId;
		msg.session = snapshotSessionInfo();
		sendToSessionClients(PlayAlongProtocol.GSON.toJson(msg));
	}

	private void handleRoomChat(WebSocket conn, WireMessage msg) {
		SessionInfo session = activeSession;
		if (session == null || !session.active || !session.textChatEnabled) return;
		ClientRecord sender = connToClient.get(conn);
		if (sender == null) return;
		String text = PlayAlongChat.sanitizeMessage(msg.message);
		if (text.isEmpty()) return;

		long now = System.currentTimeMillis();
		synchronized (sender) {
			if (!PlayAlongChat.allowSend(sender.lastTextChatMs, now)) {
				return;
			}
			sender.lastTextChatMs = now;
		}
		broadcastRoomChatInternal(session, sender.userId, sender.username, false, text);
	}

	public synchronized boolean broadcastHostChat(String hostDisplayName, String rawMessage) {
		SessionInfo session = activeSession;
		if (session == null || !session.active || !session.textChatEnabled) return false;
		String text = PlayAlongChat.sanitizeMessage(rawMessage);
		if (text.isEmpty()) return false;

		long now = System.currentTimeMillis();
		if (!PlayAlongChat.allowSend(lastHostTextChatMs, now)) {
			return false;
		}
		lastHostTextChatMs = now;
		broadcastRoomChatInternal(session, PlayAlongVision.HOST_USER_ID, hostDisplayName, true, text);
		return true;
	}

	private void broadcastRoomChatInternal(SessionInfo session, String userId, String username,
	                                       boolean fromHost, String text) {
		WireMessage out = new WireMessage();
		out.type = "room_chat";
		out.sessionId = session.sessionId;
		out.userId = userId;
		out.username = username;
		out.fromHost = fromHost;
		out.message = text;
		sendToSessionClients(PlayAlongProtocol.GSON.toJson(out));
		if (callbacks != null) {
			callbacks.onRoomChatReceived(username, fromHost, text);
		}
	}

	public synchronized void setTextChatEnabled(boolean enabled) {
		SessionInfo session = activeSession;
		if (session == null || !session.active) return;
		session.textChatEnabled = enabled;
		WireMessage msg = new WireMessage();
		msg.type = "chat_state";
		msg.sessionId = session.sessionId;
		msg.session = snapshotSessionInfo();
		sendToSessionClients(PlayAlongProtocol.GSON.toJson(msg));
	}

	private boolean allowRate(WebSocket conn) {
		long now = System.currentTimeMillis();
		ClientRecord rec = connToClient.get(conn);
		if (rec != null) {
			if (now - rec.rateWindowStartMs >= 1000L) {
				rec.rateWindowStartMs = now;
				rec.rateCount = 1;
				return true;
			}
			rec.rateCount++;
			return rec.rateCount <= RATE_LIMIT_PER_SEC;
		}
		LobbyRecord lrec = connToLobby.get(conn);
		if (lrec != null) {
			if (now - lrec.rateWindowStartMs >= 1000L) {
				lrec.rateWindowStartMs = now;
				lrec.rateCount = 1;
				return true;
			}
			lrec.rateCount++;
			return lrec.rateCount <= RATE_LIMIT_PER_SEC;
		}
		long[] bucket = anonRateLimits.computeIfAbsent(conn, k -> new long[]{now, 0});
		if (now - bucket[0] >= 1000L) {
			bucket[0] = now;
			bucket[1] = 1;
			return true;
		}
		bucket[1]++;
		return bucket[1] <= RATE_LIMIT_PER_SEC;
	}

	private void handleStatusPing(WebSocket conn) {
		WireMessage pong = new WireMessage();
		pong.type = "status_pong";
		SessionInfo snap = snapshotSessionInfo();
		pong.session = snap;
		conn.send(PlayAlongProtocol.GSON.toJson(pong));
	}

	private void handleLobbyJoin(WebSocket conn, WireMessage msg) {
		LobbyState snapshot = null;
		String ackJson = null;
		String lobbyJson = null;
		String lateStartJson = null;
		synchronized (this) {
			String hostName = safeLobbyHostName();
			if (!lobbyOpen) {
				SessionInfo session = activeSession;
				if (session != null && session.active) {
					String localVer = (session.version != null && !session.version.isEmpty())
							? session.version
							: (Game.version != null ? Game.version : "");
					if (msg.modVersion != null && !msg.modVersion.isEmpty()
							&& !localVer.isEmpty() && !msg.modVersion.equals(localVer)) {
						sendJoinError(conn, "Version mismatch: " + hostName + " is running " + localVer + ". Please update to play along.");
						return;
					}
					if (clientsByUserId.size() >= MAX_CLIENTS
							&& (msg.userId == null || !clientsByUserId.containsKey(msg.userId))) {
						sendJoinError(conn, "Play Along lobby is full (" + MAX_CLIENTS + " players).");
						return;
					}
					WireMessage startMsg = new WireMessage();
					startMsg.type = "lobby_start";
					startMsg.sessionId = session.sessionId;
					startMsg.session = snapshotSessionInfo();
					lateStartJson = PlayAlongProtocol.GSON.toJson(startMsg);
				} else {
					sendJoinError(conn, hostName + " does not have an open lobby.");
					return;
				}
			}
			if (lateStartJson == null) {
				String localVer = Game.version != null ? Game.version : "";
				if (msg.modVersion != null && !msg.modVersion.isEmpty()
						&& !localVer.isEmpty() && !msg.modVersion.equals(localVer)) {
					sendJoinError(conn, "Version mismatch: " + hostName + " is running " + localVer + ". Please update to play along.");
					return;
				}
				String reqUid = (msg.userId != null && !msg.userId.trim().isEmpty())
						? msg.userId.trim()
						: ("u_" + Integer.toHexString(conn.hashCode()));
				if (reqUid.length() > 36) reqUid = reqUid.substring(0, 36);

				if (lobbyByUserId.size() >= MAX_CLIENTS && !lobbyByUserId.containsKey(reqUid)) {
					sendJoinError(conn, "Play Along lobby is full (" + MAX_CLIENTS + " players).");
					return;
				}

				String shortSuffix = Integer.toHexString(Math.abs(reqUid.hashCode()) % 0xFFF);
				String safeName = PlayAlongProtocol.sanitizeUsername(msg.username, shortSuffix);
				String safeHero = safeHeroClass(msg.heroClass);
				String cToken = msg.clientToken != null ? msg.clientToken.trim() : "";

				LobbyRecord rec = lobbyByUserId.get(reqUid);
				if (rec == null) {
					rec = new LobbyRecord();
					rec.userId = reqUid;
					rec.clientToken = cToken;
					rec.state = new LobbyPlayerState();
					rec.state.userId = reqUid;
					rec.state.isHost = false;
					lobbyByUserId.put(reqUid, rec);
				} else {
					if (rec.conn != null && rec.conn != conn) {
						connToLobby.remove(rec.conn);
					}
					if (!cToken.isEmpty()) {
						rec.clientToken = cToken;
					}
				}
				rec.state.username = safeName;
				rec.state.heroClass = safeHero;
				rec.state.ready = false;
				rec.conn = conn;
				connToLobby.put(conn, rec);
				anonRateLimits.remove(conn);

				// Any joiner cancels active countdown and starts unready.
				lobbyCountdownEndsAtMs = 0L;
				lastBroadcastCountdownSec = -1;
				lobbyCountdownFired = false;
				lobbyDirty = true;

				WireMessage ack = new WireMessage();
				ack.type = "join_ack";
				ack.userId = rec.state.userId;
				ack.username = rec.state.username;
				ack.session = snapshotSessionInfo();
				ackJson = PlayAlongProtocol.GSON.toJson(ack);

				snapshot = buildLobbyStateLocked(System.currentTimeMillis(), collectLobbyPlayersLocked());
				WireMessage lm = new WireMessage();
				lm.type = "lobby_state";
				lm.lobby = copyLobbyState(snapshot);
				lobbyJson = PlayAlongProtocol.fitLobbyStateJson(lm);
			}
		}
		if (lateStartJson != null) {
			safeSend(conn, lateStartJson);
			return;
		}
		safeSend(conn, ackJson);
		if (lobbyJson != null) {
			safeSend(conn, lobbyJson);
		}
		if (callbacks != null) {
			callbacks.onLobbyStateUpdated(snapshot);
		}
	}

	private void handleLobbyUpdate(WebSocket conn, WireMessage msg) {
		LobbyState snapshot = null;
		synchronized (this) {
			if (!lobbyOpen) return;
			LobbyRecord rec = connToLobby.get(conn);
			if (rec == null || rec.state == null) return;
			if (msg.heroClass != null) {
				rec.state.heroClass = safeHeroClass(msg.heroClass);
			}
			if (msg.username != null && !msg.username.trim().isEmpty()) {
				String shortSuffix = Integer.toHexString(Math.abs(rec.userId.hashCode()) % 0xFFF);
				rec.state.username = PlayAlongProtocol.sanitizeUsername(msg.username, shortSuffix);
			}
			rec.state.ready = msg.ready;
			evaluateLobbyCountdownLocked(System.currentTimeMillis());
			lobbyDirty = true;
			snapshot = buildLobbyStateLocked(System.currentTimeMillis(), collectLobbyPlayersLocked());
		}
		if (snapshot != null && callbacks != null) {
			callbacks.onLobbyStateUpdated(snapshot);
		}
	}

	private void handleLobbyVote(WebSocket conn, WireMessage msg) {
		LobbyState snapshot = null;
		synchronized (this) {
			if (!lobbyOpen) return;
			LobbyRecord rec = connToLobby.get(conn);
			if (rec == null || rec.state == null) return;
			applySanitizedVotes(rec.state,
					msg.modeForMask, msg.modeAgainstMask,
					msg.challengeForMask, msg.challengeAgainstMask,
					msg.modifierForMask, msg.modifierAgainstMask);
			lobbyDirty = true;
			snapshot = buildLobbyStateLocked(System.currentTimeMillis(), collectLobbyPlayersLocked());
		}
		if (snapshot != null && callbacks != null) {
			callbacks.onLobbyStateUpdated(snapshot);
		}
	}

	private synchronized void handleJoin(WebSocket conn, WireMessage msg, boolean isRejoin) {
		WipeEvent wipe = lastWipeEvent;
		if (isRejoin && wipe != null && msg.sessionId != null && msg.sessionId.equals(wipe.sessionId)) {
			WireMessage deadMsg = new WireMessage();
			deadMsg.type = "host_died";
			deadMsg.sessionId = wipe.sessionId;
			deadMsg.depth = wipe.hostDepth;
			deadMsg.cause = wipe.hostCause;
			deadMsg.victims = wipe.victims;
			deadMsg.victimNames = wipe.victimNames;
			conn.send(PlayAlongProtocol.GSON.toJson(deadMsg));
			return;
		}

		SessionInfo session = activeSession;
		String hostName = (session != null && session.hostDisplayName != null && !session.hostDisplayName.isEmpty())
				? session.hostDisplayName
				: safeHostDisplayName();
		if (session == null || !session.active) {
			if (isRejoin && session == null && !sessionExplicitlyEnded
					&& (System.currentTimeMillis() - serverStartedAtMs) < BOOT_REJOIN_GRACE_MS) {
				conn.close(1013, "Host is loading save");
				return;
			}
			sendJoinError(conn, hostName + " is not currently hosting a Play Along run.");
			return;
		}
		if (isRejoin && msg.sessionId != null && !msg.sessionId.isEmpty()
				&& session.sessionId != null && !session.sessionId.isEmpty()
				&& !msg.sessionId.equals(session.sessionId)) {
			sendJoinError(conn, hostName + " started a different Play Along run! Return to title to join.");
			return;
		}
		if (msg.modVersion != null && !msg.modVersion.isEmpty()
				&& !session.version.isEmpty() && !msg.modVersion.equals(session.version)) {
			sendJoinError(conn, "Version mismatch: " + hostName + " is running " + session.version + ". Please update to play along.");
			return;
		}
		if (clientsByUserId.size() >= MAX_CLIENTS && (msg.userId == null || !clientsByUserId.containsKey(msg.userId))) {
			sendJoinError(conn, "Play Along lobby is full (" + MAX_CLIENTS + " players).");
			return;
		}

		String userId = (msg.userId != null && !msg.userId.trim().isEmpty())
				? msg.userId.trim()
				: ("u_" + Integer.toHexString(conn.hashCode()));
		if (userId.length() > 36) userId = userId.substring(0, 36);

		String shortSuffix = Integer.toHexString(Math.abs(userId.hashCode()) % 0xFFF);
		String safeName = PlayAlongProtocol.sanitizeUsername(msg.username, shortSuffix);
		String cToken = msg.clientToken != null ? msg.clientToken.trim() : "";

		ClientRecord rec = clientsByUserId.get(userId);
		if (rec == null) {
			boolean rejoinedAsDead = isRejoin && "DEAD".equalsIgnoreCase(msg.action);
			rec = new ClientRecord();
			rec.userId = userId;
			rec.username = safeName;
			rec.clientToken = cToken;
			rec.alive = !rejoinedAsDead;
			rec.ghost = new GhostState();
			rec.ghost.userId = userId;
			rec.ghost.username = safeName;
			rec.ghost.heroClass = safeHeroClass(msg.heroClass);
			rec.ghost.heroLvl = Math.max(1, Math.min(30, msg.heroLvl > 0 ? msg.heroLvl : 1));
			rec.ghost.armorTier = Math.max(0, Math.min(6, msg.armorTier));
			rec.ghost.depth = Math.max(1, msg.depth);
			rec.ghost.branch = msg.branch;
			rec.ghost.pos = msg.pos;
			rec.ghost.hpPct = rejoinedAsDead ? 0f : 1f;
			rec.ghost.action = rejoinedAsDead ? "DEAD" : "IDLE";
			rec.ghost.isHost = false;
			rec.ghost.lastUpdateMs = System.currentTimeMillis();
			clientsByUserId.put(userId, rec);
		} else {
			if (rec.conn != null && rec.conn != conn) {
				connToClient.remove(rec.conn);
			}
			rec.disconnectedAtMs = 0L;
			if (!cToken.isEmpty()) {
				rec.clientToken = cToken;
			}
			if (!isRejoin) {
				rec.username = safeName;
				rec.ghost.username = safeName;
				rec.ghost.heroClass = safeHeroClass(msg.heroClass);
				rec.ghost.heroLvl = Math.max(1, Math.min(30, msg.heroLvl > 0 ? msg.heroLvl : 1));
				rec.alive = true;
				rec.won = false;
				rec.claimedBossDepths.clear();
			} else if (rec.ghost != null && rec.alive) {
				if (msg.depth > 0) rec.ghost.depth = Math.max(1, Math.min(50, msg.depth));
				rec.ghost.branch = Math.max(0, Math.min(10, msg.branch));
				rec.ghost.pos = Math.max(0, msg.pos);
				if (msg.heroLvl > 0) {
					rec.ghost.heroLvl = Math.max(1, Math.min(30, msg.heroLvl));
				}
				rec.ghost.lastUpdateMs = System.currentTimeMillis();
			}
		}
		rec.conn = conn;
		connToClient.put(conn, rec);
		anonRateLimits.remove(conn);

		WireMessage ack = new WireMessage();
		ack.type = "join_ack";
		ack.userId = rec.userId;
		ack.username = rec.username;
		ack.session = snapshotSessionInfo();
		conn.send(PlayAlongProtocol.GSON.toJson(ack));

		conn.send(PlayAlongProtocol.GSON.toJson(buildWorldStateMessage()));
		dirty = true;

		if (!rec.clientToken.isEmpty()) {
			final ClientRecord recFinal = rec;
			final String tokenFinal = rec.clientToken;
			submitHttp(() -> syncLinkedUsernameForJoin(recFinal, tokenFinal, shortSuffix));
		}
	}

	private void sendJoinError(WebSocket conn, String err) {
		WireMessage msg = new WireMessage();
		msg.type = "join_error";
		msg.error = err;
		conn.send(PlayAlongProtocol.GSON.toJson(msg));
	}

	private void handlePlayerState(WebSocket conn, WireMessage msg) {
		ClientRecord rec = connToClient.get(conn);
		if (rec == null || !rec.alive || rec.ghost == null) return;

		rec.ghost.heroClass = safeHeroClass(msg.heroClass != null ? msg.heroClass : rec.ghost.heroClass);
		if (msg.heroLvl > 0) {
			rec.ghost.heroLvl = Math.max(1, Math.min(30, msg.heroLvl));
		}
		rec.ghost.armorTier = Math.max(0, Math.min(6, msg.armorTier));
		rec.ghost.depth = Math.max(1, Math.min(50, msg.depth));
		rec.ghost.branch = Math.max(0, Math.min(10, msg.branch));
		rec.ghost.pos = Math.max(0, msg.pos);
		rec.ghost.facingLeft = msg.facingLeft;
		rec.ghost.hpPct = Math.max(0f, Math.min(1f, msg.hpPct));
		rec.ghost.action = safeAction(msg.action);
		rec.ghost.catchup = msg.catchup;
		rec.ghost.lastUpdateMs = System.currentTimeMillis();
		dirty = true;
	}

	private void handleVisionChunk(WebSocket conn, WireMessage msg) {
		ClientRecord rec = connToClient.get(conn);
		if (rec == null || !rec.alive) return;
		PlayAlongVision.mergeChunkIntoCache(rec.vision, msg);
		visionDirty = true;
	}

	private void handleWatchTarget(WebSocket conn, WireMessage msg) {
		ClientRecord rec = connToClient.get(conn);
		if (rec == null) return;
		String target = msg.watchUserId;
		if (target == null || target.trim().isEmpty()) {
			target = PlayAlongVision.HOST_USER_ID;
		} else {
			target = target.trim();
		}
		if (!PlayAlongVision.HOST_USER_ID.equals(target) && !clientsByUserId.containsKey(target)) {
			target = PlayAlongVision.HOST_USER_ID;
		}
		rec.watchUserId = target;
		sendVisionToWatcher(rec, target);
	}

	private void sendVisionToWatcher(ClientRecord watcher, String targetId) {
		if (watcher == null || watcher.conn == null || !watcher.conn.isOpen()) return;
		PlayAlongProtocol.VisionState vs = visionForTarget(targetId);
		if (vs == null || vs.length <= 0) return;
		WireMessage out = PlayAlongVision.buildVisionStateMessage(vs);
		String json = PlayAlongVision.fitVisionStateJson(out);
		if (json != null) safeSend(watcher.conn, json);
	}

	private PlayAlongProtocol.VisionState visionForTarget(String targetId) {
		if (targetId == null || PlayAlongVision.HOST_USER_ID.equals(targetId)) {
			if (hostVision.length <= 0) return null;
			return PlayAlongVision.toVisionState(PlayAlongVision.HOST_USER_ID, hostVision);
		}
		ClientRecord target = clientsByUserId.get(targetId);
		if (target == null || target.vision.length <= 0) return null;
		return PlayAlongVision.toVisionState(targetId, target.vision);
	}

	private void handlePlayerDied(WebSocket conn, WireMessage msg) {
		ClientRecord rec = connToClient.get(conn);
		if (rec == null || !rec.alive) return;

		rec.alive = false;
		if (rec.ghost != null) {
			rec.ghost.action = "DEAD";
			rec.ghost.hpPct = 0f;
			rec.ghost.lastUpdateMs = System.currentTimeMillis();
		}

		TombstoneState tomb = new TombstoneState();
		tomb.userId = rec.userId;
		tomb.username = rec.username;
		tomb.heroClass = rec.ghost != null ? rec.ghost.heroClass : "WARRIOR";
		tomb.depth = Math.max(1, msg.depth);
		tomb.branch = Math.max(0, msg.branch);
		tomb.pos = Math.max(0, msg.pos);
		tomb.cause = (msg.cause != null && msg.cause.length() <= 64) ? msg.cause.trim() : "Perished";
		tombstones.add(tomb);
		while (tombstones.size() > PlayAlongProtocol.MAX_WIRE_TOMBSTONES) {
			tombstones.remove(0);
		}

		WireMessage notice = new WireMessage();
		notice.type = "player_died_notice";
		notice.username = rec.username;
		notice.depth = tomb.depth;
		notice.cause = tomb.cause;
		sendToSessionClients(PlayAlongProtocol.GSON.toJson(notice));

		if (callbacks != null) {
			callbacks.onChatterDied(rec.username, tomb.depth, tomb.cause);
		}
		dirty = true;
	}

	private void handlePlayerWon(WebSocket conn, WireMessage msg) {
		ClientRecord rec = connToClient.get(conn);
		if (rec == null || rec.won) return;

		rec.won = true;
		WireMessage notice = new WireMessage();
		notice.type = "player_won_notice";
		notice.username = rec.username;
		notice.durationMs = Math.max(0L, msg.durationMs);
		sendToSessionClients(PlayAlongProtocol.GSON.toJson(notice));

		if (callbacks != null) {
			callbacks.onChatterWon(rec.username, notice.durationMs);
		}
		SessionInfo session = activeSession;
		if (session != null && session.active) {
			String token = (msg.clientToken != null && !msg.clientToken.trim().isEmpty())
					? msg.clientToken.trim() : rec.clientToken;
			triggerMilestoneRewardAsync(conn, rec, session.sessionId, token, "victory", 0);
		}
		dirty = true;
	}

	private void handlePlayerBossSlain(WebSocket conn, WireMessage msg) {
		ClientRecord rec = connToClient.get(conn);
		SessionInfo session = activeSession;
		if (rec == null || !rec.alive || session == null || !session.active) return;

		int depth = msg.depth;
		if (depth != 5 && depth != 10 && depth != 15 && depth != 20 && depth != 25) return;

		synchronized (rec.claimedBossDepths) {
			if (rec.claimedBossDepths.contains(depth)) return;
			rec.claimedBossDepths.add(depth);
		}

		if (!PlayAlongService.hostHoldsStreamRoom()) return;
		String token = (msg.clientToken != null && !msg.clientToken.trim().isEmpty())
				? msg.clientToken.trim() : rec.clientToken;
		triggerMilestoneRewardAsync(conn, rec, session.sessionId, token, "boss_" + depth, depth);
	}

	private void handlePlayerKillExpBatch(WebSocket conn, WireMessage msg) {
		ClientRecord rec = connToClient.get(conn);
		SessionInfo session = activeSession;
		if (rec == null || session == null || !session.active) return;
		if (!PlayAlongService.hostHoldsStreamRoom()) return;

		int exp = msg.killExp;
		if (exp <= 0) return;

		String token = (msg.clientToken != null && !msg.clientToken.trim().isEmpty())
				? msg.clientToken.trim() : rec.clientToken;
		if (token == null || token.isEmpty()) return;

		final int depth = Math.max(0, msg.depth);
		final int expFinal = exp;
		final String sessionId = session.sessionId;
		final String uname = rec.username != null ? rec.username : "";
		submitHttp(() -> {
			try {
				JsonObject body = new JsonObject();
				body.addProperty("sessionId", sessionId != null ? sessionId : "");
				body.addProperty("token", token);
				body.addProperty("username", uname);
				body.addProperty("exp", expFinal);
				body.addProperty("depth", depth);
				JsonObject res = httpPostJson(OVERLAY_API_BASE + "/api/playalong/kill-exp-reward", body);
				if (res == null || !res.has("ok") || !res.get("ok").getAsBoolean()) return;

				int awarded = res.has("awarded") ? res.get("awarded").getAsInt() : 0;
				if (awarded <= 0) return;

				String awardUname = res.has("username") ? res.get("username").getAsString() : uname;
				int bal = res.has("pts") ? res.get("pts").getAsInt() : 0;
				int reportedExp = res.has("exp") ? res.get("exp").getAsInt() : expFinal;

				WireMessage notice = new WireMessage();
				notice.type = "kill_exp_reward_notice";
				notice.username = awardUname;
				notice.message = "Kill EXP";
				notice.pointsAwarded = awarded;
				notice.rewardKind = "donor";
				notice.pointsBalance = bal;
				notice.depth = depth;
				notice.killExp = reportedExp;
				safeSend(conn, PlayAlongProtocol.GSON.toJson(notice));
			} catch (Exception ignored) {
			}
		});
	}

	private void tickBroadcast() {
		try {
			long now = System.currentTimeMillis();
			boolean removed = false;
			Iterator<Map.Entry<String, ClientRecord>> it = clientsByUserId.entrySet().iterator();
			while (it.hasNext()) {
				ClientRecord rec = it.next().getValue();
				if (rec.conn == null && rec.disconnectedAtMs > 0
						&& (now - rec.disconnectedAtMs) > PlayAlongProtocol.RECONNECT_GRACE_MS) {
					it.remove();
					removed = true;
				}
			}

			if (lobbyOpen) {
				LobbyState lobbyNotify = null;
				String lobbyJson = null;
				boolean countdownFinished = false;
				synchronized (this) {
					if (lobbyOpen) {
						List<LobbyPlayerState> players = collectLobbyPlayersLocked();
						boolean canStart = PlayAlongLobbyVotes.canAutoStart(players);
						if (canStart) {
							if (lobbyCountdownEndsAtMs <= 0L) {
								lobbyCountdownEndsAtMs = now + 5_000L;
								lobbyCountdownFired = false;
							}
						} else if (lobbyCountdownEndsAtMs > 0L) {
							lobbyCountdownEndsAtMs = 0L;
							lastBroadcastCountdownSec = -1;
							lobbyCountdownFired = false;
							lobbyDirty = true;
						}

						int sec = computeCountdownSecLocked(now);
						if (lobbyDirty || sec != lastBroadcastCountdownSec) {
							lobbyDirty = false;
							lastBroadcastCountdownSec = sec;
							LobbyState state = buildLobbyStateLocked(now, players);
							lobbyNotify = state;
							if (!connToLobby.isEmpty()) {
								WireMessage lm = new WireMessage();
								lm.type = "lobby_state";
								lm.lobby = copyLobbyState(state);
								lobbyJson = PlayAlongProtocol.fitLobbyStateJson(lm);
							}
						}

						if (lobbyCountdownEndsAtMs > 0L && now >= lobbyCountdownEndsAtMs && !lobbyCountdownFired) {
							lobbyCountdownFired = true;
							countdownFinished = true;
						}
					}
				}
				if (lobbyJson != null) {
					sendToLobbyClients(lobbyJson);
				}
				if (lobbyNotify != null && callbacks != null) {
					callbacks.onLobbyStateUpdated(lobbyNotify);
				}
				if (countdownFinished && callbacks != null) {
					callbacks.onLobbyCountdownFinished();
				}
			}

			boolean chatPending;
			synchronized (chatQueue) {
				chatPending = !chatQueue.isEmpty();
			}
			// Chat is flushed on this timer by itself. A raid must not also push
			// a full world snapshot five times a second when ghosts have not moved.
			boolean worldDirty = dirty;
			boolean needVision = visionDirty;
			if (!worldDirty && !removed && !chatPending && !needVision) return;
			dirty = false;
			visionDirty = false;

			SessionInfo session = activeSession;
			if (session == null || !session.active) {
				synchronized (chatQueue) {
					chatQueue.clear();
				}
				return;
			}

			List<ChatCommandPayload> batch;
			synchronized (chatQueue) {
				batch = PlayAlongProtocol.takeChatBatch(chatQueue, session.sessionId,
						PlayAlongProtocol.MAX_CHAT_BATCH, PlayAlongProtocol.MAX_HOST_FRAME_CHARS);
			}
			if (!batch.isEmpty()) {
				sendToAliveClients(PlayAlongProtocol.chatBatchJson(session.sessionId, batch));
			}

			if (needVision) {
				broadcastWatchedVision();
			}

			if (!worldDirty && !removed) return;

			WireMessage world = buildWorldStateMessage();
			session.activePlayers = world.activePlayers;
			String worldJson = PlayAlongProtocol.fitWorldStateJson(world);

			if (worldJson != null && !connToClient.isEmpty()) {
				sendToSessionClients(worldJson);
			}
			if (callbacks != null) {
				callbacks.onWorldStateUpdated(world.ghosts, world.tombstones, world.activePlayers);
			}
		} catch (Exception ignored) {
		}
	}

	/** Push vision_state only for targets someone is watching. */
	private void broadcastWatchedVision() {
		Set<String> watched = new HashSet<>();
		for (ClientRecord rec : clientsByUserId.values()) {
			if (rec != null && rec.watchUserId != null && !rec.watchUserId.isEmpty()) {
				watched.add(rec.watchUserId);
			}
		}
		if (watched.isEmpty()) return;

		Map<String, String> jsonByTarget = new LinkedHashMap<>();
		for (String targetId : watched) {
			PlayAlongProtocol.VisionState vs = visionForTarget(targetId);
			if (vs == null || vs.length <= 0) continue;
			WireMessage out = PlayAlongVision.buildVisionStateMessage(vs);
			String json = PlayAlongVision.fitVisionStateJson(out);
			if (json != null) jsonByTarget.put(targetId, json);
			if (PlayAlongVision.HOST_USER_ID.equals(targetId)) {
				hostVision.dirty = false;
			} else {
				ClientRecord t = clientsByUserId.get(targetId);
				if (t != null) t.vision.dirty = false;
			}
		}

		for (ClientRecord watcher : clientsByUserId.values()) {
			if (watcher == null || watcher.conn == null || !watcher.conn.isOpen()) continue;
			String json = jsonByTarget.get(watcher.watchUserId);
			if (json != null) safeSend(watcher.conn, json);
		}
	}

	private WireMessage buildWorldStateMessage() {
		WireMessage world = new WireMessage();
		world.type = "world_state";
		world.sessionId = activeSession != null ? activeSession.sessionId : "";
		world.hostGhost = hostGhost;

		List<GhostState> ghosts = new ArrayList<>();
		Map<Integer, Integer> depths = new LinkedHashMap<>();
		int alive = 0;
		for (ClientRecord rec : clientsByUserId.values()) {
			if (rec.alive && rec.ghost != null) {
				alive++;
				ghosts.add(rec.ghost);
				depths.put(rec.ghost.depth, depths.getOrDefault(rec.ghost.depth, 0) + 1);
			}
		}
		world.ghosts = ghosts;
		world.tombstones = PlayAlongProtocol.tail(tombstones, PlayAlongProtocol.MAX_WIRE_TOMBSTONES);
		world.depthCounts = depths;
		world.activePlayers = alive;
		try {
			world.amuletObtained = Statistics.amuletObtained;
			world.highestAscent = Statistics.highestAscent;
			world.ascending = Dungeon.hero != null
					&& Dungeon.hero.buff(com.shatteredpixel.shatteredpixeldungeon.actors.buffs.AscensionChallenge.class) != null;
		} catch (Throwable ignored) {
		}
		return world;
	}

	private SessionInfo snapshotSessionInfo() {
		SessionInfo src = activeSession;
		SessionInfo copy = new SessionInfo();
		boolean heroInDungeon = false;
		try {
			heroInDungeon = Dungeon.hero != null
					&& Dungeon.level != null
					&& Dungeon.hero.isAlive()
					&& (Game.scene() instanceof GameScene || Game.scene() instanceof InterlevelScene);
		} catch (Throwable ignored) {
		}
		copy.lobbyOpen = lobbyOpen;
		copy.inDungeon = heroInDungeon;
		copy.serverOnline = (src != null && src.active) || heroInDungeon || lobbyOpen;
		if (lobbyOpen && (src == null || !src.active)) {
			copy.active = false;
			copy.inDungeon = false;
			copy.version = Game.version != null ? Game.version : "";
			copy.hostDisplayName = safeLobbyHostName();
			copy.activePlayers = 1 + lobbyByUserId.size();
			ResolvedLobbyRules rules = getResolvedLobbyRules();
			copy.challenges = rules.challenges;
			copy.modifiers = rules.modifiers;
			copy.shatterEnabled = rules.shatterEnabled;
			return copy;
		}
		if (src == null || !src.active) {
			copy.active = false;
			copy.version = Game.version != null ? Game.version : "";
			if (heroInDungeon && Dungeon.hero != null) {
				copy.hostDepth = Dungeon.depth;
				copy.hostPos = Dungeon.hero.pos;
				copy.hostHp = Dungeon.hero.HP;
				copy.hostHt = Dungeon.hero.HT;
				if (Dungeon.hero.heroClass != null) {
					copy.hostClass = Dungeon.hero.heroClass.name();
				}
				copy.hostDisplayName = safeHostDisplayName();
			}
			return copy;
		}
		copy.active = src.active;
		copy.sessionId = src.sessionId;
		copy.version = src.version;
		copy.seed = src.seed;
		copy.customSeedText = src.customSeedText;
		copy.challenges = src.challenges;
		copy.modifiers = src.modifiers;
		copy.hostClass = src.hostClass;
		copy.hostDisplayName = (src.hostDisplayName != null && !src.hostDisplayName.isEmpty())
				? src.hostDisplayName
				: safeHostDisplayName();
		copy.hostDepth = src.hostDepth;
		copy.hostPos = src.hostPos;
		copy.hostHp = src.hostHp;
		copy.hostHt = src.hostHt;
		copy.activePlayers = countAliveClients();
		PlayAlongCatchup.fillSession(copy);
		stampAscent(copy);
		copy.shatterEnabled = !PlayAlongService.hostHoldsStreamRoom()
				&& (src.inDungeon ? ShatterCommands.roomEnabled() : src.shatterEnabled);
		copy.textChatEnabled = src.textChatEnabled;
		return copy;
	}

	private static String safeHostDisplayName() {
		try {
			String name = PlayAlongService.hostDisplayNameForSession();
			return (name != null && !name.trim().isEmpty()) ? name.trim() : "Host";
		} catch (Throwable ignored) {
			return "Host";
		}
	}

	/** Live climb state. Joiners read this off the status snapshot, not a stale session copy. */
	private static void stampAscent(SessionInfo copy) {
		if (copy == null) return;
		try {
			copy.amuletObtained = Statistics.amuletObtained;
			copy.highestAscent = Statistics.highestAscent;
			copy.ascending = Dungeon.hero != null
					&& Dungeon.hero.buff(com.shatteredpixel.shatteredpixeldungeon.actors.buffs.AscensionChallenge.class) != null;
		} catch (Throwable ignored) {
		}
	}

	private void handleStreamStateRequest(final WebSocket conn, WireMessage msg) {
		final String token = msg.clientToken != null ? msg.clientToken.trim() : "";
		final String reqId = msg.requestId;
		submitHttp(() -> {
			SessionInfo snap = snapshotSessionInfo();
			StreamEconomyState eco = PlayAlongService.hostHoldsStreamRoom()
					? fetchEconomyStateFromOverlay(token, snap)
					: disabledEconomy(snap);
			WireMessage resp = new WireMessage();
			resp.type = "stream_state_resp";
			resp.requestId = reqId;
			resp.economy = eco;
			safeSend(conn, PlayAlongProtocol.GSON.toJson(resp));
		});
	}

	private void handleStreamLinkRequest(final WebSocket conn, WireMessage msg) {
		final String token = msg.clientToken != null ? msg.clientToken.trim() : "";
		final String reqId = msg.requestId;
		submitHttp(() -> {
			SessionInfo snap = snapshotSessionInfo();
			WireMessage resp = new WireMessage();
			resp.type = "stream_link_resp";
			resp.requestId = reqId;
			if (!PlayAlongService.hostHoldsStreamRoom()) {
				resp.commandOk = false;
				resp.message = "Stream features are only available in the host's stream room.";
				resp.economy = disabledEconomy(snap);
				safeSend(conn, PlayAlongProtocol.GSON.toJson(resp));
				return;
			}
			try {
				JsonObject body = new JsonObject();
				body.addProperty("token", token);
				JsonObject res = httpPostJson(OVERLAY_API_BASE + "/api/playalong/link-request", body);
				if (res != null && res.has("ok") && res.get("ok").getAsBoolean()) {
					resp.commandOk = true;
					resp.linkCode = res.has("code") ? res.get("code").getAsString() : "";
					resp.linkExpiresSec = res.has("expires_in") ? res.get("expires_in").getAsInt() : 300;
				} else {
					resp.commandOk = false;
					resp.message = (res != null && res.has("error"))
							? res.get("error").getAsString()
							: "Overlay server unavailable.";
				}
			} catch (Exception e) {
				resp.commandOk = false;
				resp.message = "Overlay server unavailable (" + e.getMessage() + ")";
			}
			resp.economy = fetchEconomyStateFromOverlay(token, snap);
			safeSend(conn, PlayAlongProtocol.GSON.toJson(resp));
		});
	}

	private void handleStreamCommandRequest(final WebSocket conn, WireMessage msg) {
		final String token = msg.clientToken != null ? msg.clientToken.trim() : "";
		final String rawCmd = msg.rawCommand != null ? msg.rawCommand.trim() : "";
		final String reqId = msg.requestId;
		submitHttp(() -> {
			SessionInfo snap = snapshotSessionInfo();
			WireMessage resp = new WireMessage();
			resp.type = "stream_cmd_resp";
			resp.requestId = reqId;
			if (!PlayAlongService.hostHoldsStreamRoom()) {
				resp.commandOk = false;
				resp.message = "Stream features are only available in the host's stream room.";
				resp.economy = disabledEconomy(snap);
				safeSend(conn, PlayAlongProtocol.GSON.toJson(resp));
				return;
			}
			try {
				JsonObject body = new JsonObject();
				body.addProperty("token", token);
				body.addProperty("rawMessage", rawCmd);
				JsonObject res = httpPostJson(OVERLAY_API_BASE + "/api/playalong/client-command", body);
				if (res != null) {
					resp.commandOk = res.has("ok") && res.get("ok").getAsBoolean();
					if (res.has("message") && !res.get("message").isJsonNull()) {
						resp.message = res.get("message").getAsString();
					}
					if (res.has("pts") && !res.get("pts").isJsonNull()) {
						resp.pointsBalance = res.get("pts").getAsInt();
					}
					if (res.has("state") && res.get("state").isJsonObject()) {
						resp.economy = parseEconomyState(res.getAsJsonObject("state"), snap);
					}
				} else {
					resp.commandOk = false;
					resp.message = "Overlay server offline.";
				}
			} catch (Exception e) {
				resp.commandOk = false;
				resp.message = "Overlay server offline.";
			}
			if (resp.economy == null) {
				resp.economy = fetchEconomyStateFromOverlay(token, snap);
			}
			safeSend(conn, PlayAlongProtocol.GSON.toJson(resp));
		});
	}

	private void triggerMilestoneRewardAsync(final WebSocket conn, final ClientRecord rec,
	                                         final String sessionId, final String token,
	                                         final String milestone, final int bossDepth) {
		if (token == null || token.isEmpty()) return;
		if (!PlayAlongService.hostHoldsStreamRoom()) return;
		submitHttp(() -> {
			try {
				JsonObject body = new JsonObject();
				body.addProperty("sessionId", sessionId != null ? sessionId : "");
				body.addProperty("token", token);
				body.addProperty("username", rec.username != null ? rec.username : "");
				body.addProperty("milestone", milestone);
				JsonObject res = httpPostJson(OVERLAY_API_BASE + "/api/playalong/milestone-reward", body);
				if (res == null || !res.has("ok") || !res.get("ok").getAsBoolean()) return;

				int awarded = res.has("awarded") ? res.get("awarded").getAsInt() : 0;
				if (awarded <= 0) return;

				String uname = res.has("username") ? res.get("username").getAsString() : rec.username;
				String label = res.has("label") ? res.get("label").getAsString() : milestone;
				String kind = res.has("kind") ? res.get("kind").getAsString() : "chat";
				int bal = res.has("pts") ? res.get("pts").getAsInt() : 0;

				WireMessage notice = new WireMessage();
				notice.type = "milestone_reward_notice";
				notice.username = uname;
				notice.message = label;
				notice.pointsAwarded = awarded;
				notice.rewardKind = kind;
				notice.pointsBalance = bal;
				notice.depth = bossDepth;
				safeSend(conn, PlayAlongProtocol.GSON.toJson(notice));

				if (bossDepth > 0 && callbacks != null) {
					callbacks.onChatterBossSlain(uname, bossDepth, awarded);
				}
			} catch (Exception ignored) {
			}
		});
	}

	private void syncLinkedUsernameForJoin(ClientRecord rec, String token, String shortSuffix) {
		if (!PlayAlongService.hostHoldsStreamRoom()) return;
		try {
			StreamEconomyState eco = fetchEconomyStateFromOverlay(token, snapshotSessionInfo());
			if (eco != null && eco.linked && eco.linkedUsername != null && !eco.linkedUsername.trim().isEmpty()) {
				String verified = PlayAlongProtocol.sanitizeUsername(eco.linkedUsername, shortSuffix);
				rec.username = verified;
				if (rec.ghost != null) {
					rec.ghost.username = verified;
				}
				dirty = true;
			}
		} catch (Exception ignored) {
		}
	}

	private static StreamEconomyState disabledEconomy(SessionInfo snap) {
		StreamEconomyState eco = new StreamEconomyState();
		eco.serverOnline = false;
		eco.spendDisabled = true;
		if (snap != null) {
			eco.inDungeon = snap.inDungeon;
			eco.playAlongActive = snap.active;
			eco.hostDepth = snap.hostDepth;
			eco.hostHp = snap.hostHp;
			eco.hostHt = snap.hostHt;
		}
		return eco;
	}

	private StreamEconomyState fetchEconomyStateFromOverlay(String token, SessionInfo snap) {
		try {
			String enc = URLEncoder.encode(token != null ? token : "", "UTF-8");
			String url = OVERLAY_API_BASE + "/api/playalong/client-state?token=" + enc
					+ (snap.inDungeon ? ("&depth=" + snap.hostDepth) : "");
			JsonObject json = httpGetJson(url);
			if (json != null) {
				return parseEconomyState(json, snap);
			}
		} catch (Exception ignored) {
		}
		StreamEconomyState fallback = new StreamEconomyState();
		fallback.serverOnline = snap.serverOnline;
		fallback.inDungeon = snap.inDungeon;
		fallback.playAlongActive = snap.active;
		fallback.hostDepth = snap.hostDepth;
		fallback.hostHp = snap.hostHp;
		fallback.hostHt = snap.hostHt;
		return fallback;
	}

	private static StreamEconomyState parseEconomyState(JsonObject json, SessionInfo snap) {
		StreamEconomyState eco = new StreamEconomyState();
		eco.serverOnline = snap.serverOnline;
		eco.inDungeon = snap.inDungeon;
		eco.playAlongActive = snap.active;
		eco.hostDepth = snap.hostDepth;
		eco.hostHp = snap.hostHp;
		eco.hostHt = snap.hostHt;

		eco.spendDisabled = getBool(json, "spend_disabled", false);
		eco.doublePointsActive = getBool(json, "double_points_active", false);
		eco.doublePointsSecLeft = getInt(json, "double_points_sec_left", 0);
		eco.deathCostMult = getFloat(json, "death_cost_mult", 1f);
		eco.bankRatioManual = getFloat(json, "bank_ratio_manual", 0.10f);

		if (json.has("costs") && json.get("costs").isJsonObject()) {
			readIntMap(json.getAsJsonObject("costs"), eco.costs);
		}
		if (json.has("monster_costs") && json.get("monster_costs").isJsonObject()) {
			readIntMap(json.getAsJsonObject("monster_costs"), eco.monsterCosts);
		}
		if (json.has("champion_costs") && json.get("champion_costs").isJsonObject()) {
			readIntMap(json.getAsJsonObject("champion_costs"), eco.championCosts);
		}
		if (json.has("free_keys") && json.get("free_keys").isJsonArray()) {
			readStringList(json.getAsJsonArray("free_keys"), eco.freeKeys);
		}
		if (json.has("disabled_commands") && json.get("disabled_commands").isJsonArray()) {
			readStringList(json.getAsJsonArray("disabled_commands"), eco.disabledCommands);
		}
		if (json.has("bestiary") && json.get("bestiary").isJsonObject()) {
			JsonObject b = json.getAsJsonObject("bestiary");
			eco.bestiaryLevel = getInt(b, "level", 1);
			eco.bestiaryZone = getStr(b, "zone", "Sewers");
			eco.bestiaryXp = getInt(b, "bar_xp", 0);
			eco.bestiaryThreshold = getInt(b, "bar_threshold", 1000);
			if (b.has("unlocked_monsters") && b.get("unlocked_monsters").isJsonArray()) {
				readStringList(b.getAsJsonArray("unlocked_monsters"), eco.bestiaryUnlocked);
			}
		}
		if (json.has("user") && json.get("user").isJsonObject()) {
			JsonObject u = json.getAsJsonObject("user");
			eco.linked = getBool(u, "linked", false);
			eco.linkedUsername = getStr(u, "username", "");
			eco.linkedPlatform = getStr(u, "platform", "");
			eco.chatPts = getInt(u, "chat_pts", 0);
			eco.donorPts = getInt(u, "donor_pts", 0);
			eco.totalPts = getInt(u, "total_pts", 0);
			eco.chatCap = getInt(u, "chat_cap", 300);
			eco.fardUsed = getBool(u, "fard_used", false);
			eco.summonCooldownSec = getInt(u, "summon_cooldown_sec", 0);
		}
		return eco;
	}

	private static void readIntMap(JsonObject obj, Map<String, Integer> out) {
		for (Map.Entry<String, JsonElement> e : obj.entrySet()) {
			try {
				out.put(e.getKey(), e.getValue().getAsInt());
			} catch (Exception ignored) {
			}
		}
	}

	private static void readStringList(JsonArray arr, List<String> out) {
		for (JsonElement el : arr) {
			if (el != null && !el.isJsonNull()) {
				out.add(el.getAsString());
			}
		}
	}

	private static boolean getBool(JsonObject o, String k, boolean def) {
		return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsBoolean() : def;
	}

	private static int getInt(JsonObject o, String k, int def) {
		return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsInt() : def;
	}

	private static float getFloat(JsonObject o, String k, float def) {
		return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsFloat() : def;
	}

	private static String getStr(JsonObject o, String k, String def) {
		return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : def;
	}

	private void submitHttp(Runnable task) {
		ExecutorService pool = httpPool;
		if (pool != null && !pool.isShutdown()) {
			try {
				pool.submit(task);
			} catch (Exception ignored) {
			}
		}
	}

	private static JsonObject httpGetJson(String urlStr) throws Exception {
		HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
		conn.setRequestMethod("GET");
		conn.setConnectTimeout(1500);
		conn.setReadTimeout(2500);
		return readJsonResponse(conn);
	}

	private static JsonObject httpPostJson(String urlStr, JsonObject payload) throws Exception {
		HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
		conn.setRequestMethod("POST");
		conn.setDoOutput(true);
		conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
		conn.setConnectTimeout(1500);
		conn.setReadTimeout(12000);
		byte[] bytes = payload.toString().getBytes(StandardCharsets.UTF_8);
		try (OutputStream os = conn.getOutputStream()) {
			os.write(bytes);
		}
		return readJsonResponse(conn);
	}

	private static JsonObject readJsonResponse(HttpURLConnection conn) throws Exception {
		int code = conn.getResponseCode();
		InputStream is = (code >= 200 && code < 400) ? conn.getInputStream() : conn.getErrorStream();
		if (is == null) return null;
		StringBuilder sb = new StringBuilder();
		try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
			String line;
			while ((line = br.readLine()) != null) {
				sb.append(line);
			}
		} finally {
			conn.disconnect();
		}
		String raw = sb.toString().trim();
		if (raw.isEmpty()) return null;
		JsonElement el = JsonParser.parseString(raw);
		return el != null && el.isJsonObject() ? el.getAsJsonObject() : null;
	}

	private static void safeSend(WebSocket conn, String json) {
		if (conn != null && conn.isOpen() && json != null) {
			try {
				conn.send(json);
			} catch (Exception ignored) {
			}
		}
	}

	private void enqueueChatCommand(ChatCommandPayload payload) {
		if (payload.bundleJson != null && payload.bundleJson.length() > 12_000) {
			payload.bundleJson = payload.bundleJson.substring(0, 12_000);
		}
		synchronized (chatQueue) {
			while (chatQueue.size() >= PlayAlongProtocol.MAX_QUEUED_CHAT) {
				chatQueue.removeFirst();
			}
			chatQueue.addLast(payload);
		}
	}

	private void sendToAliveClients(String json) {
		for (Map.Entry<WebSocket, ClientRecord> entry : connToClient.entrySet()) {
			ClientRecord rec = entry.getValue();
			if (rec == null || !rec.alive) continue;
			safeSend(entry.getKey(), json);
		}
	}

	private void sendToSessionClients(String json) {
		for (WebSocket conn : connToClient.keySet()) {
			if (conn != null && conn.isOpen()) {
				try {
					conn.send(json);
				} catch (Exception ignored) {
				}
			}
		}
	}

	private static String safeHeroClass(String raw) {
		if (raw == null) return "WARRIOR";
		switch (raw.toUpperCase()) {
			case "WARRIOR":
			case "MAGE":
			case "ROGUE":
			case "HUNTRESS":
			case "DUELIST":
			case "CLERIC":
				return raw.toUpperCase();
			default:
				return "WARRIOR";
		}
	}

	private static String safeAction(String raw) {
		if (raw == null) return "IDLE";
		switch (raw.toUpperCase()) {
			case "IDLE":
			case "MOVE":
			case "ATTACK":
			case "OPERATE":
			case "DEAD":
				return raw.toUpperCase();
			default:
				return "IDLE";
		}
	}
}
