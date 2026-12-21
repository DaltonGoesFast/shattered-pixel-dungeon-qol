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

import com.shatteredpixel.shatteredpixeldungeon.Assets;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.GamesInProgress;
import com.shatteredpixel.shatteredpixeldungeon.Modifiers;
import com.shatteredpixel.shatteredpixeldungeon.SPDSettings;
import com.shatteredpixel.shatteredpixeldungeon.ShatteredPixelDungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroClass;
import com.shatteredpixel.shatteredpixeldungeon.desktop.StreamingCommandHandler;
import com.shatteredpixel.shatteredpixeldungeon.items.Heap;
import com.shatteredpixel.shatteredpixeldungeon.journal.Journal;
import com.shatteredpixel.shatteredpixeldungeon.levels.Terrain;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.ChatCommandPayload;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.GhostState;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.LobbyPlayerState;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.LobbyState;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.RoomListing;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.SessionInfo;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.StreamEconomyState;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.TombstoneState;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.WipeEvent;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.WireMessage;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.scenes.InterlevelScene;
import com.shatteredpixel.shatteredpixeldungeon.scenes.TitleScene;
import com.shatteredpixel.shatteredpixeldungeon.tiles.DungeonTilemap;
import com.shatteredpixel.shatteredpixeldungeon.ui.ActionIndicator;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndTextInput;
import com.shatteredpixel.shatteredpixeldungeon.utils.DungeonSeed;
import com.shatteredpixel.shatteredpixeldungeon.utils.GLog;
import com.shatteredpixel.shatteredpixeldungeon.utils.StreamingEvents;
import com.watabou.noosa.Camera;
import com.watabou.noosa.Game;
import com.watabou.noosa.audio.Sample;
import com.watabou.utils.DeviceCompat;
import com.watabou.utils.PointF;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Central coordinator for Play Along Mode across Host (Desktop) and Client (Desktop & Android).
 */
public final class PlayAlongService {

	public enum Role {
		NONE,
		HOST,
		CLIENT,
		SPECTATOR,
		LOBBY_HOST,
		LOBBY_CLIENT
	}

	/**
	 * Fatal doom when the host dies, so client deaths record in Rankings.
	 * This class is used for the reserved stream room. Other rooms use {@link CommunityWipeDoom}.
	 */
	public static class HostWipeDoom implements Hero.Doom {
		public final int hostDepth;
		public final String hostCause;
		public final int victims;
		/** Name captured when the wipe was built, so the log stays correct after disconnect. */
		public final String hostLabel;

		public HostWipeDoom() {
			this(1, "Unknown", 0, "the host");
		}

		public HostWipeDoom(int hostDepth, String hostCause, int victims, String hostLabel) {
			this.hostDepth = hostDepth;
			this.hostCause = hostCause;
			this.victims = victims;
			this.hostLabel = (hostLabel == null || hostLabel.trim().isEmpty())
					? "the host" : hostLabel.trim();
		}

		@Override
		public void onDeath() {
			Dungeon.fail(this);
			GLog.n("☠ SOUL PACT BROKEN! Slain by %s's demise on Depth %d (%s). %d players wiped!",
					hostLabel, hostDepth, hostCause, victims);
		}
	}

	/**
	 * Same wipe as {@link HostWipeDoom}, for community / non-stream rooms.
	 */
	public static class CommunityWipeDoom extends HostWipeDoom {
		public CommunityWipeDoom() {
			super(1, "Unknown", 0, "the host");
		}

		public CommunityWipeDoom(int hostDepth, String hostCause, int victims, String hostLabel) {
			super(hostDepth, hostCause, victims, hostLabel);
		}
	}

	public enum HostTargetMode {
		STREAM_CONFIGURED,
		LOBBY_PRIVATE,
		LOBBY_PUBLIC
	}

	private static volatile Role role = Role.NONE;
	private static volatile HostTargetMode hostTargetMode = HostTargetMode.STREAM_CONFIGURED;
	private static volatile String lobbyPublicRoomName = "";
	private static volatile SessionInfo liveSessionInfo = null;
	private static volatile boolean statusPolling = false;
	private static volatile long lastPollTimeMs = 0L;

	private static PlayAlongServer hostServer = null;
	private static volatile PlayAlongRelayHost relayHost = null;
	private static PlayAlongClient client = null;

	/** Address the current viewer session should use (relay room or direct host:port). */
	private static volatile String clientServerAddress = null;
	/** Address the latest title-screen live check actually reached. */
	private static volatile String discoveredAddress = null;
	private static volatile String lastAnnouncedRoom = null;
	private static volatile long lastMetaPublishMs = 0L;
	private static volatile boolean relayDownAnnounced = false;
	private static volatile boolean connectHintShown = false;
	/** One desync line per outage. Cleared when a rejoin is acknowledged. */
	private static volatile boolean desyncHintShown = false;
	private static volatile boolean chatDrainQueued = false;
	private static final int MAX_PENDING_CHAT = 64;
	private static final int CHAT_APPLY_PER_FRAME = 4;

	private static volatile SessionInfo activeClientSession = null;
	private static volatile boolean clientJoinPending = false;
	private static volatile String clientUsername = "";
	private static volatile String localUserId = UUID.randomUUID().toString();
	private static volatile long runStartMs = 0L;

	private static final ConcurrentMap<String, GhostState> remoteGhosts = new ConcurrentHashMap<>();
	private static volatile GhostState hostGhost = null;
	private static final CopyOnWriteArrayList<TombstoneState> tombstones = new CopyOnWriteArrayList<>();
	private static final Map<Integer, Integer> depthCounts = new ConcurrentHashMap<>();

	private static volatile int hostDepth = 1;
	private static volatile boolean hostAscendingLive = false;
	private static volatile int hostBranch = 0;
	private static volatile int hostPos = 0;
	private static volatile int aliveCount = 0;
	private static volatile int lastWipeCount = -1;
	private static volatile String lastWipeSummary = "";
	private static volatile boolean wipeTriggeredOnClient = false;
	private static volatile boolean hostRunLaunchedFromLobby = false;
	private static volatile boolean returnToLobbyAfterGameOver = false;
	private static volatile HeroClass hostDeathHeroClass = null;
	private static volatile HostWipeDoom pendingWipeOnScene = null;
	private static volatile boolean localVictorySent = false;
	private static volatile boolean localDeathSent = false;
	private static volatile String pendingHostNotice = null;
	private static volatile boolean clientHasJoinedOnce = false;
	private static volatile int pendingKillExp = 0;
	private static volatile int lastKillExpDepth = -1;

	private static volatile StreamEconomyState cachedEconomy = null;
	private static final ConcurrentMap<String, PlayAlongClient.WireMessageCallback> pendingStreamRequests = new ConcurrentHashMap<>();
	private static final CopyOnWriteArrayList<ChatCommandPayload> pendingChatCommands = new CopyOnWriteArrayList<>();
	private static volatile boolean sessionMigrationPromptOpen = false;
	private static volatile boolean sessionMigrationHandled = false;
	private static volatile SessionInfo pendingTitleJoinSession = null;

	public interface EconomyCallback {
		void onResult(StreamEconomyState state);
	}

	private static long lastMoveSendMs = 0L;
	private static long lastVisionPublishMs = 0L;
	private static int lastVisionDepth = Integer.MIN_VALUE;
	private static int lastVisionBranch = Integer.MIN_VALUE;

	/** Spirit Cam: who we are watching ({@link PlayAlongVision#HOST_USER_ID} or a racer id). */
	private static volatile String watchUserId = PlayAlongVision.HOST_USER_ID;
	/** Spirit Cam: camera locked onto the watched ghost. */
	private static volatile boolean spectateFollowLocked = true;

	private static volatile boolean roomChatEnabled = false;
	private static volatile boolean hostChatOverriddenThisSession = false;
	private static volatile long lastLocalChatSendMs = 0L;

	private static volatile LobbyState currentLobbyState = null;
	private static final AtomicLong lobbyStateVersion = new AtomicLong(0L);
	private static volatile HeroClass localLobbyHeroClass = HeroClass.WARRIOR;
	private static volatile boolean localLobbyReady = false;
	private static volatile int localLobbyModeFor = 0;
	private static volatile int localLobbyModeAgainst = 0;
	private static volatile int localLobbyChalFor = 0;
	private static volatile int localLobbyChalAgainst = 0;
	private static volatile int localLobbyModFor = 0;
	private static volatile int localLobbyModAgainst = 0;
	private static volatile SessionInfo pendingHostLaunch = null;

	private PlayAlongService() {}

	public static Role getRole() {
		return role;
	}

	public static boolean isActive() {
		return role == Role.HOST || role == Role.CLIENT || role == Role.SPECTATOR;
	}

	public static boolean isHosting() {
		return role == Role.HOST;
	}

	public static boolean isClient() {
		return role == Role.CLIENT;
	}

	public static boolean isInLobby() {
		return role == Role.LOBBY_HOST || role == Role.LOBBY_CLIENT;
	}

	public static boolean isLobbyHost() {
		return role == Role.LOBBY_HOST;
	}

	public static boolean isLobbyClient() {
		return role == Role.LOBBY_CLIENT;
	}

	public static LobbyState getCurrentLobbyState() {
		return currentLobbyState;
	}

	public static long getLobbyStateVersion() {
		return lobbyStateVersion.get();
	}

	public static HeroClass getLocalLobbyHeroClass() {
		return localLobbyHeroClass != null ? localLobbyHeroClass : HeroClass.WARRIOR;
	}

	public static String getLocalLobbyUsername() {
		if (role == Role.LOBBY_HOST || role == Role.HOST) {
			return hostDisplayNameForSession();
		}
		if (clientUsername != null && !clientUsername.isEmpty()) {
			return clientUsername;
		}
		String shortId = Integer.toHexString(Math.abs(localUserId.hashCode()) % 0xFFF);
		String saved = SPDSettings.playAlongUsername();
		if (saved != null && !saved.trim().isEmpty()) {
			return PlayAlongProtocol.sanitizeUsername(saved, shortId);
		}
		return PlayAlongProtocol.sanitizeUsername(null, shortId);
	}

	public static boolean isHostLaunchingFromLobby() {
		return pendingHostLaunch != null;
	}

	public static void applyHostLobbySeedToDungeon() {
		SessionInfo s = pendingHostLaunch;
		if (s == null) return;
		Dungeon.seed = s.seed;
		Dungeon.customSeedText = s.customSeedText != null ? s.customSeedText : "";
	}

	public static void applyHostLobbyRulesToDungeon() {
		SessionInfo s = pendingHostLaunch;
		if (s == null) return;
		Dungeon.seed = s.seed;
		Dungeon.customSeedText = s.customSeedText != null ? s.customSeedText : "";
		Dungeon.challenges = s.challenges;
		Dungeon.modifiers = s.modifiers;
		Dungeon.playAlongSessionId = s.sessionId != null ? s.sessionId : "";
	}

	/** Stable id for this install/process. Catch-up kit rolls seed from this plus the session id. */
	public static String getLocalUserId() {
		return localUserId;
	}

	public static boolean isSpectating() {
		return role == Role.SPECTATOR;
	}

	public static String getWatchUserId() {
		return watchUserId == null || watchUserId.isEmpty()
				? PlayAlongVision.HOST_USER_ID
				: watchUserId;
	}

	public static boolean isSpectateFollowLocked() {
		return spectateFollowLocked;
	}

	public static void setSpectateFollowLocked(boolean locked) {
		spectateFollowLocked = locked;
	}

	public static void unlockSpectateFollow() {
		if (role == Role.SPECTATOR) {
			spectateFollowLocked = false;
		}
	}

	public static GhostState getWatchedGhost() {
		String id = getWatchUserId();
		if (PlayAlongVision.HOST_USER_ID.equals(id)) {
			return hostGhost;
		}
		return remoteGhosts.get(id);
	}

	/** True when this ghost is the Spirit Cam follow target. */
	public static boolean isWatchTarget(GhostState g) {
		if (g == null || g.userId == null) return false;
		return getWatchUserId().equals(g.userId);
	}

	public static boolean isClientJoining() {
		return clientJoinPending && activeClientSession != null;
	}

	public static SessionInfo getClientSession() {
		return activeClientSession;
	}

	public static SessionInfo getLiveSession() {
		return liveSessionInfo;
	}

	public static int getHostDepth() {
		return hostDepth;
	}

	/** Host is currently climbing out. Updated from the session snapshot and from world state. */
	public static boolean isHostAscending() {
		return hostAscendingLive;
	}

	public static void noteHostAscent(boolean amuletObtained, boolean ascending, int highestAscent) {
		hostAscendingLive = ascending;
		SessionInfo session = activeClientSession;
		if (session == null) return;
		session.amuletObtained = amuletObtained;
		session.ascending = ascending;
		session.highestAscent = highestAscent;
	}

	public static int getHostBranch() {
		return hostBranch;
	}

	public static int getHostPos() {
		return hostPos;
	}

	public static int getAliveCount() {
		return aliveCount;
	}

	public static int getLastWipeCount() {
		return lastWipeCount;
	}

	public static String getLastWipeSummary() {
		return lastWipeSummary;
	}

	public static boolean isHostAliveForSpectate() {
		return activeClientSession != null && activeClientSession.active && !wipeTriggeredOnClient;
	}

	public static boolean isLocalHostServerRunning() {
		return hostServer != null;
	}

	public static boolean isStreamServerLive() {
		SessionInfo info = liveSessionInfo;
		return info != null && info.inDungeon;
	}

	public static boolean isPlayAlongRunLive() {
		SessionInfo info = liveSessionInfo;
		return info != null && info.active;
	}

	public static StreamEconomyState getCachedEconomy() {
		return cachedEconomy;
	}

	private static String effectiveAddress() {
		// The machine that is hosting talks to its own server for stream commands.
		if (canHostPlayAlong() && hostServer != null
				&& role != Role.CLIENT && role != Role.SPECTATOR && role != Role.LOBBY_CLIENT && !clientJoinPending) {
			return "127.0.0.1:" + SPDSettings.playAlongPort();
		}
		if (clientServerAddress != null && !clientServerAddress.isEmpty()
				&& (role == Role.CLIENT || role == Role.SPECTATOR || role == Role.LOBBY_CLIENT || clientJoinPending)) {
			return clientServerAddress;
		}
		if (discoveredAddress != null && !discoveredAddress.isEmpty()) {
			return discoveredAddress;
		}
		// Public drop-in. Direct host:port is only used when a live check fell back to it.
		return PlayAlongProtocol.defaultStreamJoinAddress();
	}

	/** Address captured for the join window that is about to open. */
	public static String peekJoinAddress() {
		if (clientServerAddress != null && !clientServerAddress.isEmpty()) return clientServerAddress;
		if (discoveredAddress != null && !discoveredAddress.isEmpty()) return discoveredAddress;
		return PlayAlongProtocol.defaultStreamJoinAddress();
	}

	public static void useJoinAddress(String address) {
		if (address != null && !address.isEmpty()) {
			clientServerAddress = address;
		}
	}

	/** Title-screen drop-in. Uses whichever server the live check reached. */
	public static void armDiscoveredJoin() {
		if (discoveredAddress != null && !discoveredAddress.isEmpty()) {
			clientServerAddress = discoveredAddress;
		} else {
			clientServerAddress = PlayAlongProtocol.defaultStreamJoinAddress();
		}
	}

	public static String relayRoomCode() {
		PlayAlongRelayHost host = relayHost;
		return host == null ? null : host.roomCode();
	}

	public static boolean relayRoomIsPublic() {
		return PlayAlongProtocol.isPublicJoinTarget(relayRoomCode());
	}

	/**
	 * Host-authoritative stream economy. True only when this process holds the
	 * reserved default stream room via the relay — not based on client claims.
	 */
	public static boolean hostHoldsStreamRoom() {
		return PlayAlongProtocol.isReservedRoom(relayRoomCode());
	}

	/** UX helper: stream commands / points UI only for reserved stream sessions. */
	public static boolean streamFeaturesVisible() {
		if (role == Role.HOST || role == Role.LOBBY_HOST) {
			return hostHoldsStreamRoom();
		}
		String join = clientServerAddress;
		if (join == null || join.isEmpty()) join = discoveredAddress;
		if (join == null || join.isEmpty()) join = peekJoinAddress();
		return isDefaultStreamJoinAddress(join);
	}

	private static boolean isDefaultStreamJoinAddress(String addr) {
		if (addr == null || addr.isEmpty()) return false;
		String lower = addr.toLowerCase(Locale.ROOT);
		int mark = lower.indexOf("/join/");
		if (mark >= 0) {
			String room = addr.substring(mark + "/join/".length());
			int cut = room.indexOf('?');
			if (cut >= 0) room = room.substring(0, cut);
			cut = room.indexOf('/');
			if (cut >= 0) room = room.substring(0, cut);
			return PlayAlongProtocol.isReservedRoom(room);
		}
		String defRoom = SPDSettings.playAlongDefaultRoom();
		return !defRoom.isEmpty() && lower.contains("/join/" + defRoom.toLowerCase(Locale.ROOT));
	}

	public static String hostConnectionSummary() {
		String direct = SPDSettings.playAlongAddress();
		if (!canHostPlayAlong() || !SPDSettings.playAlongRelayHost()) {
			return Messages.get(PlayAlongService.class, "roster_off", direct);
		}
		String code = relayRoomCode();
		if (code == null || code.isEmpty()) {
			return Messages.get(PlayAlongService.class, "roster_wait", direct);
		}
		if (PlayAlongProtocol.isReservedRoom(code)) {
			return Messages.get(PlayAlongService.class, "roster_public", code, direct);
		}
		if (PlayAlongProtocol.isPublicRoomName(code)) {
			return Messages.get(PlayAlongService.class, "roster_named", code, direct);
		}
		return Messages.get(PlayAlongService.class, "roster_code", code, direct);
	}

	public static List<GhostState> getGhostsForFloor(int depth, int branch) {
		List<GhostState> list = new ArrayList<>();
		if (role != Role.HOST) {
			GhostState hg = hostGhost;
			if (hg != null && hg.depth == depth && hg.branch == branch) {
				list.add(hg);
			}
		}
		for (GhostState g : remoteGhosts.values()) {
			if (g != null && g.depth == depth && g.branch == branch) {
				if (role == Role.CLIENT && g.userId != null && g.userId.equals(localUserId)) {
					continue;
				}
				list.add(g);
			}
		}
		return list;
	}

	public static List<GhostState> getAllRosterGhosts() {
		List<GhostState> list = new ArrayList<>();
		if (hostGhost != null) list.add(hostGhost);
		list.addAll(remoteGhosts.values());
		return list;
	}

	public static List<TombstoneState> getTombstonesForFloor(int depth, int branch) {
		List<TombstoneState> list = new ArrayList<>();
		for (TombstoneState t : tombstones) {
			if (t.depth == depth && t.branch == branch) {
				list.add(t);
			}
		}
		return list;
	}

	public static TombstoneState getTombstoneAt(int depth, int branch, int cell) {
		for (TombstoneState t : tombstones) {
			if (t.depth == depth && t.branch == branch && t.pos == cell) {
				return t;
			}
		}
		return null;
	}

	public static Map<Integer, Integer> getDepthCountsSnapshot() {
		return new LinkedHashMap<>(depthCounts);
	}

	/** Desktop or Android may host; Android is foreground/outbound-relay only. */
	public static boolean canHostPlayAlong() {
		return DeviceCompat.isDesktop() || DeviceCompat.isAndroid();
	}

	// ---- Host Server Lifecycle (Desktop + Android) ----

	public static synchronized void ensureHostServerStarted() {
		if (!canHostPlayAlong()) return;
		if (hostServer != null) {
			if (SPDSettings.playAlongRelayHost()) startRelay();
			return;
		}
		int port = SPDSettings.playAlongPort();
		PlayAlongServer srv = new PlayAlongServer(port, new PlayAlongServer.HostCallbacks() {
			@Override
			public void onWorldStateUpdated(List<GhostState> ghosts, List<TombstoneState> tombs, int alive) {
				applyWorldStateSnapshot(null, ghosts, tombs, alive, null);
			}

			@Override
			public void onChatterDied(String username, int depth, String cause) {
				Game.runOnRenderThread(() -> GLog.n("☠ @%s perished on Depth %d (%s)", username, depth, cause));
			}

			@Override
			public void onChatterWon(String username, long durationMs) {
				Game.runOnRenderThread(() -> {
					GLog.p("🏆 @%s escaped with the Amulet of Yendor!", username);
					Sample.INSTANCE.play(Assets.Sounds.LEVELUP);
				});
				Map<String, Object> fields = new LinkedHashMap<>();
				fields.put("username", username);
				fields.put("duration_ms", durationMs);
				StreamingEvents.notifyTyped("playalong_victory", fields);
			}

			@Override
			public void onChatterBossSlain(String username, int depth, int awardedPts) {
				Game.runOnRenderThread(() -> GLog.p(
						"⚔ @%s defeated the Depth %d boss in Play Along (+%d pts)!",
						username, depth, awardedPts));
			}

			@Override
			public void onRoomChatReceived(String username, boolean fromHost, String message) {
				displayRoomChat(username, fromHost, message);
			}

			@Override
			public void onLobbyStateUpdated(LobbyState state) {
				if (role == Role.LOBBY_HOST) {
					currentLobbyState = state;
					lobbyStateVersion.incrementAndGet();
					publishRelayMeta(false);
				}
			}

			@Override
			public void onLobbyCountdownFinished() {
				Game.runOnRenderThread(() -> {
					if (role == Role.LOBBY_HOST) {
						launchHostRunFromLobby(true);
					}
				});
			}
		});
		try {
			srv.start();
			hostServer = srv;
			System.out.println("[PlayAlong] Host WebSocket server started on 0.0.0.0:" + port);
		} catch (Exception e) {
			System.err.println("[PlayAlong] Failed to start host server on port " + port + ": " + e.getMessage());
		}
		if (hostServer != null && SPDSettings.playAlongRelayHost()) {
			startRelay();
		}
	}

	public static synchronized void stopHostServer() {
		if (hostServer != null) {
			hostServer.endSession();
		}
		stopRelay();
		if (hostServer != null) {
			hostServer.stopServer();
			hostServer = null;
		}
	}

	public static synchronized void onRelaySettingChanged(boolean enabled) {
		if (!canHostPlayAlong()) return;
		if (enabled) {
			ensureHostServerStarted();
		} else {
			stopRelay();
		}
	}

	/** Relay URL, default room, or auth token changed. Re-dial so the new values apply. */
	public static synchronized void onRelayEndpointChanged() {
		if (!canHostPlayAlong()) return;
		boolean restart = SPDSettings.playAlongRelayHost() && hostServer != null;
		stopRelay();
		if (restart) startRelay();
	}

	/**
	 * Android hosting is foreground-only. Pause drops the relay room into the
	 * reclaim window; resume redials if hosting is still enabled.
	 */
	public static synchronized void onAndroidLifecyclePause() {
		if (!DeviceCompat.isAndroid()) return;
		stopRelay();
	}

	public static synchronized void onAndroidLifecycleResume() {
		if (!DeviceCompat.isAndroid()) return;
		if (SPDSettings.playAlongHostEnabled() && SPDSettings.playAlongRelayHost()) {
			ensureHostServerStarted();
		}
		if (role == Role.LOBBY_CLIENT && client != null) {
			client.reconnectIfNeeded(1, 0, 0);
		}
	}

	private static void runOnRenderThreadSafe(com.watabou.utils.Callback task) {
		if (task == null) return;
		if (com.badlogic.gdx.Gdx.app != null) {
			Game.runOnRenderThread(task);
		}
	}

	private static void startRelay() {
		if (relayHost != null || hostServer == null || !SPDSettings.playAlongRelayHost()) return;
		final PlayAlongServer server = hostServer;
		PlayAlongRelayHost host = new PlayAlongRelayHost(server, new PlayAlongRelayHost.Listener() {
			@Override
			public void onRoomReady(String code) {
				relayDownAnnounced = false;
				runOnRenderThreadSafe(() -> announceRoom(code));
			}

			@Override
			public void onRelayDown() {
				runOnRenderThreadSafe(() -> announceRelayDown());
			}

			@Override
			public void onRelayDenied() {
				runOnRenderThreadSafe(() -> {
					lastAnnouncedRoom = null;
					GLog.w(Messages.get(PlayAlongService.class, "relay_denied"));
					System.out.println("[PlayAlong] Reserved room token was rejected.");
				});
			}

			@Override
			public void onRelayEmptyTimeout() {
				runOnRenderThreadSafe(() -> {
					lastAnnouncedRoom = null;
					SPDSettings.playAlongHostEnabled(false);
					onHostSettingChanged(false);
					PlayAlongRelayHost dying = relayHost;
					relayHost = null;
					if (dying != null) {
						try {
							dying.stop();
						} catch (Exception ignored) {
						}
					}
					GLog.w(Messages.get(PlayAlongService.class, "host_empty_timeout"));
					System.out.println("[PlayAlong] Room closed: empty for too long. Host again to claim a new room.");
				});
			}
		});
		relayHost = host;
		if (activeRelayPublicNameMissingSecret()) {
			System.out.println("[PlayAlong] Public room name needs a host secret.");
			GLog.w(Messages.get(PlayAlongService.class, "room_name_needs_secret"));
		}
		String publicRoom = activeRelayHostRoomOrNull();
		System.out.println("[PlayAlong] Dialing relay "
				+ (publicRoom == null
				? PlayAlongProtocol.relayHostAddress(null)
				: PlayAlongProtocol.relayHostAddress(publicRoom))
				+ (publicRoom == null ? " (private room code)" : " (public room " + publicRoom + ")"));
		host.start();
	}

	private static void stopRelay() {
		PlayAlongRelayHost host = relayHost;
		relayHost = null;
		lastAnnouncedRoom = null;
		if (host != null) host.stop();
	}

	private static void announceRoom(String code) {
		if (code == null || code.isEmpty() || code.equals(lastAnnouncedRoom)) return;
		lastAnnouncedRoom = code;
		if (PlayAlongProtocol.isReservedRoom(code)) {
			GLog.p(Messages.get(PlayAlongService.class, "room_ready_public", code));
			System.out.println("[PlayAlong] Public relay room '" + code + "' is live.");
		} else if (PlayAlongProtocol.isPublicRoomName(code)) {
			GLog.p(Messages.get(PlayAlongService.class, "room_ready_named", code));
			System.out.println("[PlayAlong] Public relay room '" + code + "' is live.");
		} else {
			GLog.p(Messages.get(PlayAlongService.class, "room_ready", code));
			System.out.println("[PlayAlong] Relay room code " + code
					+ ". Share it from the Play Along lobby, or host a public name for the browser.");
		}
		publishRelayMeta(true);
		if (role == Role.LOBBY_HOST && hostServer != null && hostServer.isLobbyOpen()) {
			hostServer.setLobbyRoomCode(code);
		}
		if (!hostChatOverriddenThisSession && role == Role.HOST && hostServer != null) {
			boolean target = SPDSettings.playAlongRoomChatEnabled(PlayAlongProtocol.isReservedRoom(code));
			if (target != roomChatEnabled) {
				roomChatEnabled = target;
				hostServer.setTextChatEnabled(target);
			}
		}
	}

	private static void announceRelayDown() {
		lastAnnouncedRoom = null;
		if (relayDownAnnounced) return;
		relayDownAnnounced = true;
		GLog.w(Messages.get(PlayAlongService.class, "relay_down"));
		System.out.println("[PlayAlong] Relay unavailable. Direct host:port still works.");
	}

	/**
	 * Publish lobby listing fields to the relay. Only public/named/reserved rooms
	 * appear in {@code GET /rooms}; private codes are never listed.
	 */
	public static void publishRelayMeta() {
		publishRelayMeta(false);
	}

	/** Browser / join-facing host label (never empty). */
	public static String clientUsername() {
		return clientUsername != null ? clientUsername : "";
	}

	public static String hostDisplayNameForSession() {
		String configured = SPDSettings.playAlongUsername();
		if (configured != null && !configured.trim().isEmpty()) {
			return PlayAlongProtocol.sanitizeUsername(configured, "01");
		}
		if (SPDSettings.playAlongRelayTokenConfigured()
				|| hostHoldsStreamRoom()
				|| PlayAlongProtocol.isReservedRoom(activeRelayHostRoomOrNull())
				|| PlayAlongProtocol.isReservedRoom(relayRoomCode())) {
			return PlayAlongProtocol.sanitizeUsername(PlayAlongConfig.resolveHostName(null), "01");
		}
		return "Host";
	}

	/**
	 * Player-facing host name. Uses the session's display name or configured host name,
	 * falling back to {@code the host} when none was sent.
	 */
	public static String sessionHostLabel() {
		SessionInfo session = activeClientSession != null ? activeClientSession : liveSessionInfo;
		return sessionHostLabel(session);
	}

	public static String sessionHostLabel(SessionInfo session) {
		if (role == Role.HOST) {
			String own = hostDisplayNameForSession();
			return (own == null || own.trim().isEmpty()) ? "the host" : own.trim();
		}
		if (session != null && session.hostDisplayName != null && !session.hostDisplayName.trim().isEmpty()) {
			return session.hostDisplayName.trim();
		}
		if (streamFeaturesVisible()) {
			return PlayAlongConfig.resolveHostName(null);
		}
		return "the host";
	}

	private static HostWipeDoom wipeDoom(int depth, String cause, int victims) {
		String label = sessionHostLabel();
		if (streamFeaturesVisible()) {
			return new HostWipeDoom(depth, cause, victims, label);
		}
		return new CommunityWipeDoom(depth, cause, victims, label);
	}

	/** Persist display name, refresh relay meta + live session field when hosting. */
	public static void setHostDisplayName(String raw) {
		String safe = PlayAlongProtocol.sanitizeUsername(raw, "01");
		SPDSettings.playAlongUsername(safe);
		publishRelayMeta(true);
		if (hostServer != null) {
			SessionInfo info = hostServer.getActiveSession();
			if (info != null) {
				info.hostDisplayName = hostDisplayNameForSession();
			}
		}
	}

	public interface LinkedUsernameCallback {
		void accept(String linkedUsernameOrNull);
	}

	/**
	 * Resolve Twitch/YouTube linked name via the stream control path
	 * (not the local host socket). Callback always on the render thread.
	 */
	public static void requestLinkedUsername(LinkedUsernameCallback callback) {
		if (callback == null) return;
		StreamEconomyState cached = cachedEconomy;
		if (cached != null && cached.linked && cached.linkedUsername != null
				&& !cached.linkedUsername.trim().isEmpty()) {
			String linked = PlayAlongProtocol.sanitizeUsername(cached.linkedUsername, "01");
			Game.runOnRenderThread(() -> callback.accept(linked));
			return;
		}
		WireMessage req = new WireMessage();
		req.type = "stream_state_req";
		req.requestId = UUID.randomUUID().toString();
		req.clientToken = SPDSettings.streamClientToken();
		PlayAlongClient.sendControlRequest(PlayAlongProtocol.defaultStreamJoinAddress(), req, 4000, msg -> {
			StreamEconomyState eco = (msg != null) ? msg.economy : null;
			if (eco != null) applyEconomyUpdate(eco);
			String linked = null;
			if (eco != null && eco.linked && eco.linkedUsername != null
					&& !eco.linkedUsername.trim().isEmpty()) {
				linked = PlayAlongProtocol.sanitizeUsername(eco.linkedUsername, "01");
			}
			final String out = linked;
			Game.runOnRenderThread(() -> callback.accept(out));
		});
	}

	public static void publishRelayMeta(boolean force) {
		PlayAlongRelayHost host = relayHost;
		if (host == null || !host.isUp()) return;
		long now = System.currentTimeMillis();
		if (!force && now - lastMetaPublishMs < 5_000L) return;
		lastMetaPublishMs = now;
		Map<String, Object> meta = new LinkedHashMap<>();
		String display = hostDisplayNameForSession();
		meta.put("displayName", display);
		meta.put("version", Game.version == null ? "" : Game.version);
		meta.put("protocolVersion", PlayAlongProtocol.PROTOCOL_VERSION);
		boolean inDungeon = Dungeon.hero != null && Dungeon.level != null;
		meta.put("inDungeon", inDungeon);
		if (inDungeon) {
			meta.put("hostDepth", Dungeon.depth);
			meta.put("challenges", Dungeon.challenges);
			meta.put("modifiers", Dungeon.modifiers);
		} else if (hostServer != null && hostServer.isLobbyOpen()) {
			LobbyState lobbyState = hostServer.getLobbyStateSnapshot();
			meta.put("inDungeon", false);
			meta.put("hostDepth", 0);
			if (lobbyState != null) {
				int count = lobbyState.players != null ? lobbyState.players.size() : 1;
				meta.put("activePlayers", count);
				meta.put("players", count);
				meta.put("challenges", lobbyState.winningChallenges);
				meta.put("modifiers", lobbyState.winningModifiers);
			}
		} else if (hostServer != null) {
			SessionInfo info = hostServer.getActiveSession();
			if (info != null) {
				meta.put("hostDepth", info.hostDepth);
				meta.put("inDungeon", info.inDungeon);
				meta.put("challenges", info.challenges);
				meta.put("modifiers", info.modifiers);
			}
		}
		host.sendMeta(meta);
	}

	public interface RoomsCallback {
		void accept(List<RoomListing> rooms);
	}

	/** Background fetch of {@code GET /rooms}. Callback always on the render thread. */
	public static void fetchPublicRooms(RoomsCallback callback) {
		if (callback == null) return;
		Thread t = new Thread(() -> {
			List<RoomListing> rooms = fetchPublicRoomsSync();
			Game.runOnRenderThread(() -> callback.accept(rooms));
		}, "PlayAlongRooms");
		t.setDaemon(true);
		t.start();
	}

	private static List<RoomListing> fetchPublicRoomsSync() {
		HttpURLConnection conn = null;
		try {
			URL url = new URL(PlayAlongProtocol.relayRoomsUrl());
			conn = (HttpURLConnection) url.openConnection();
			conn.setConnectTimeout(4000);
			conn.setReadTimeout(4000);
			conn.setRequestMethod("GET");
			conn.setRequestProperty("Accept", "application/json");
			int code = conn.getResponseCode();
			if (code != 200) return new ArrayList<>();
			StringBuilder sb = new StringBuilder();
			try (BufferedReader reader = new BufferedReader(
					new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
				String line;
				while ((line = reader.readLine()) != null) {
					sb.append(line);
				}
			}
			RoomListing[] parsed = PlayAlongProtocol.GSON.fromJson(sb.toString(), RoomListing[].class);
			if (parsed == null) return new ArrayList<>();
			return new ArrayList<>(Arrays.asList(parsed));
		} catch (Exception e) {
			return new ArrayList<>();
		} finally {
			if (conn != null) conn.disconnect();
		}
	}

	/** Enable relay hosting from the community lobby (desktop + Android). */
	public static void enableCommunityHostFromLobby() {
		startHostFromLobby(true, null);
	}

	public static boolean isLobbyHostTargetActive() {
		return hostTargetMode == HostTargetMode.LOBBY_PRIVATE
				|| hostTargetMode == HostTargetMode.LOBBY_PUBLIC;
	}

	/**
	 * Active relay room target for this process. When hosting a Play Along voting
	 * lobby, this uses the lobby's private/public target without mutating the
	 * Character Selection stream room setting.
	 */
	public static String activeRelayHostRoomOrNull() {
		HostTargetMode mode = hostTargetMode;
		if (mode == HostTargetMode.LOBBY_PRIVATE) {
			return null;
		}
		if (mode == HostTargetMode.LOBBY_PUBLIC) {
			String name = lobbyPublicRoomName;
			String token = SPDSettings.playAlongRelayToken();
			return (name != null && !name.isEmpty() && !token.isEmpty()) ? name : null;
		}
		return SPDSettings.playAlongRelayHostRoomOrNull();
	}

	public static boolean activeRelayPublicNameMissingSecret() {
		HostTargetMode mode = hostTargetMode;
		if (mode == HostTargetMode.LOBBY_PRIVATE) {
			return false;
		}
		if (mode == HostTargetMode.LOBBY_PUBLIC) {
			String name = lobbyPublicRoomName;
			return name == null || name.isEmpty() || SPDSettings.playAlongRelayToken().isEmpty();
		}
		return SPDSettings.playAlongRelayPublicNameMissingSecret();
	}

	/**
	 * Return hosting target to the configured stream room (Character Selection).
	 * Redials the relay if currently connected to a separate voting lobby room.
	 */
	public static synchronized void activateStreamHostTarget() {
		boolean wasLobby = isLobbyHostTargetActive();
		hostTargetMode = HostTargetMode.STREAM_CONFIGURED;
		lobbyPublicRoomName = "";
		if (wasLobby && canHostPlayAlong() && SPDSettings.playAlongHostEnabled()
				&& SPDSettings.playAlongRelayHost() && hostServer != null) {
			lastAnnouncedRoom = null;
			onRelayEndpointChanged();
		}
	}

	static boolean configureLobbyHostTarget(boolean privateRoom, String publicNameOrNull) {
		if (privateRoom) {
			hostTargetMode = HostTargetMode.LOBBY_PRIVATE;
			lobbyPublicRoomName = "";
			return true;
		}
		String name = PlayAlongProtocol.normalizeHostRoomName(publicNameOrNull);
		if (!PlayAlongProtocol.isAllowedPublicLobbyName(name, SPDSettings.playAlongRelayTokenConfigured())) {
			return false;
		}
		if (SPDSettings.playAlongRelayToken().isEmpty()) {
			SPDSettings.playAlongRelayToken(generateHostSecret());
		}
		SPDSettings.playAlongLobbyRoomName(name);
		hostTargetMode = HostTargetMode.LOBBY_PUBLIC;
		lobbyPublicRoomName = name;
		return true;
	}

	/**
	 * Claim a private or public relay room for a voting lobby without overwriting
	 * the Character Selection stream room setting.
	 * @param privateRoom true requests a random private room code from the relay
	 * @param publicNameOrNull normalized public slug when not private
	 */
	public static void startHostFromLobby(boolean privateRoom, String publicNameOrNull) {
		if (!canHostPlayAlong()) {
			GLog.w(Messages.get(PlayAlongService.class, "host_desktop_only"));
			return;
		}
		if (!configureLobbyHostTarget(privateRoom, publicNameOrNull)) {
			GLog.w(Messages.get(PlayAlongService.class, "host_public_name_bad"));
			return;
		}
		SPDSettings.playAlongHostEnabled(true);
		SPDSettings.playAlongRelayHost(true);
		lastAnnouncedRoom = null;
		ensureHostServerStarted();
		onRelayEndpointChanged();
		onHostSettingChanged(true);
		GLog.p(Messages.get(PlayAlongService.class, "host_lobby_starting"));
	}

	/** Claim password for public room names. Joiners never type this. */
	private static String generateHostSecret() {
		final String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
		SecureRandom rng = new SecureRandom();
		StringBuilder sb = new StringBuilder(24);
		for (int i = 0; i < 24; i++) {
			sb.append(alphabet.charAt(rng.nextInt(alphabet.length())));
		}
		return sb.toString();
	}

	/** Stop hosting from the lobby panel. */
	public static void stopCommunityHostFromLobby() {
		hostTargetMode = HostTargetMode.STREAM_CONFIGURED;
		lobbyPublicRoomName = "";
		SPDSettings.playAlongHostEnabled(false);
		onHostSettingChanged(false);
		stopRelay();
		GLog.w(Messages.get(PlayAlongService.class, "host_lobby_stopped"));
	}

	/** Copy the current relay join URL (or wait message) to the clipboard. */
	public static void copyCurrentHostJoinLink() {
		String code = relayRoomCode();
		if (code == null || code.isEmpty()) {
			GLog.w(Messages.get(PlayAlongService.class, "host_lobby_copy_wait"));
			return;
		}
		String url = PlayAlongProtocol.relayJoinAddress(code);
		try {
			if (com.badlogic.gdx.Gdx.app != null && com.badlogic.gdx.Gdx.app.getClipboard() != null) {
				com.badlogic.gdx.Gdx.app.getClipboard().setContents(url);
			}
		} catch (Exception ignored) {
		}
		GLog.p(Messages.get(PlayAlongService.class, "code_copied", url));
	}

	// ---- Pre-Run Voting Lobby ----

	public static void enterHostLobby() {
		if (!canHostPlayAlong()) {
			GLog.w(Messages.get(PlayAlongService.class, "host_desktop_only"));
			return;
		}
		if (role == Role.CLIENT || role == Role.SPECTATOR || role == Role.LOBBY_CLIENT) {
			disconnect();
		}
		SPDSettings.playAlongHostEnabled(true);
		ensureHostServerStarted();
		if (hostServer == null) return;

		localLobbyHeroClass = (GamesInProgress.selectedClass != null)
				? GamesInProgress.selectedClass
				: HeroClass.WARRIOR;
		localLobbyReady = false;
		localLobbyModeFor = 0;
		localLobbyModeAgainst = 0;
		localLobbyChalFor = 0;
		localLobbyChalAgainst = 0;
		localLobbyModFor = 0;
		localLobbyModAgainst = 0;
		pendingHostLaunch = null;
		hostRunLaunchedFromLobby = false;
		returnToLobbyAfterGameOver = false;
		hostDeathHeroClass = null;

		LobbyPlayerState initialHost = new LobbyPlayerState();
		initialHost.userId = PlayAlongVision.HOST_USER_ID;
		initialHost.username = hostDisplayNameForSession();
		initialHost.heroClass = localLobbyHeroClass.name();
		initialHost.isHost = true;
		initialHost.ready = false;

		role = Role.LOBBY_HOST;
		boolean shatterAllowed = canHostPlayAlong() && !hostHoldsStreamRoom() && !isConfiguredStreamRoom();
		hostServer.openLobby(initialHost, true, shatterAllowed);
		String code = relayRoomCode();
		if (code != null && !code.isEmpty()) {
			hostServer.setLobbyRoomCode(code);
		}
		currentLobbyState = hostServer.getLobbyStateSnapshot();
		lobbyStateVersion.incrementAndGet();
		publishRelayMeta(true);
		Game.switchScene(PlayAlongLobbyScene.class);
	}

	/**
	 * True after a Play Along host dies when dismissing/exiting the Game Over screen
	 * should reopen the lobby instead of returning to the Title screen.
	 */
	public static boolean hostDeathReturnsToLobby() {
		return returnToLobbyAfterGameOver && role == Role.HOST && hostServer != null;
	}

	/**
	 * Reopens the Play Along lobby (recalling racers) and switches to {@link PlayAlongLobbyScene}
	 * once the host finishes inspecting the Game Over screen.
	 */
	public static void returnToLobbyAfterHostDeath() {
		if (!hostDeathReturnsToLobby()) {
			returnToLobbyAfterGameOver = false;
			hostRunLaunchedFromLobby = false;
			hostDeathHeroClass = null;
			Game.switchScene(TitleScene.class);
			return;
		}
		reopenLobbyAfterHostDeath();
		publishRelayMeta(true);
		GLog.w(Messages.get(PlayAlongService.class, "return_to_lobby"));
		Game.switchScene(PlayAlongLobbyScene.class);
	}

	public static void showLobbyAfterHostDeath() {
		returnToLobbyAfterHostDeath();
	}

	static void reopenLobbyAfterHostDeath() {
		HeroClass fallbackClass = hostDeathHeroClass != null
				? hostDeathHeroClass
				: ((Dungeon.hero != null && Dungeon.hero.heroClass != null)
						? Dungeon.hero.heroClass
						: ((GamesInProgress.selectedClass != null) ? GamesInProgress.selectedClass : HeroClass.WARRIOR));
		localLobbyHeroClass = fallbackClass;
		localLobbyReady = false;
		localLobbyModeFor = 0;
		localLobbyModeAgainst = 0;
		localLobbyChalFor = 0;
		localLobbyChalAgainst = 0;
		localLobbyModFor = 0;
		localLobbyModAgainst = 0;
		pendingHostLaunch = null;
		hostRunLaunchedFromLobby = false;
		returnToLobbyAfterGameOver = false;
		hostDeathHeroClass = null;

		LobbyPlayerState initialHost = new LobbyPlayerState();
		initialHost.userId = PlayAlongVision.HOST_USER_ID;
		initialHost.username = hostDisplayNameForSession();
		initialHost.heroClass = localLobbyHeroClass.name();
		initialHost.isHost = true;
		initialHost.ready = false;

		boolean shatterAllowed = canHostPlayAlong() && !hostHoldsStreamRoom() && !isConfiguredStreamRoom();
		hostServer.openLobby(initialHost, true, shatterAllowed, true);
		String code = relayRoomCode();
		if (code != null && !code.isEmpty()) {
			hostServer.setLobbyRoomCode(code);
		}
		currentLobbyState = hostServer.getLobbyStateSnapshot();
		lobbyStateVersion.incrementAndGet();
		role = Role.LOBBY_HOST;
		lastWipeCount = -1;
		lastWipeSummary = "";
		resetRuntimeCollections();
	}

	public static void enterClientLobby(String joinUrl, SessionInfo info) {
		final String shortId = Integer.toHexString(Math.abs(localUserId.hashCode()) % 0xFFF);
		String saved = SPDSettings.playAlongUsername();
		if (saved != null && !saved.trim().isEmpty()) {
			beginClientLobbyConnection(joinUrl, info, PlayAlongProtocol.sanitizeUsername(saved, shortId));
			return;
		}
		StreamEconomyState eco = cachedEconomy;
		if (eco != null && eco.linked && eco.linkedUsername != null && !eco.linkedUsername.trim().isEmpty()) {
			String linked = PlayAlongProtocol.sanitizeUsername(eco.linkedUsername, shortId);
			SPDSettings.playAlongUsername(linked);
			beginClientLobbyConnection(joinUrl, info, linked);
			return;
		}
		if (Game.scene() != null) {
			Game.scene().addToFront(new WndTextInput(
					Messages.get(WndPlayAlongJoin.class, "display_title"),
					Messages.get(WndPlayAlongJoin.class, "display_prompt"),
					"",
					16,
					false,
					Messages.get(WndPlayAlongJoin.class, "ok"),
					Messages.get(WndPlayAlongJoin.class, "cancel")) {
				@Override
				public void onSelect(boolean positive, String text) {
					if (!positive) return;
					String safe = PlayAlongProtocol.sanitizeUsername(text, shortId);
					SPDSettings.playAlongUsername(safe);
					beginClientLobbyConnection(joinUrl, info, safe);
				}
			});
			return;
		}
		String fallback = PlayAlongProtocol.sanitizeUsername(null, shortId);
		SPDSettings.playAlongUsername(fallback);
		beginClientLobbyConnection(joinUrl, info, fallback);
	}

	private static void beginClientLobbyConnection(String joinUrl, SessionInfo info, String safeName) {
		disconnect();
		clientServerAddress = (joinUrl != null && !joinUrl.isEmpty()) ? joinUrl : effectiveAddress();
		localLobbyHeroClass = HeroClass.WARRIOR;
		localLobbyReady = false;
		localLobbyModeFor = 0;
		localLobbyModeAgainst = 0;
		localLobbyChalFor = 0;
		localLobbyChalAgainst = 0;
		localLobbyModFor = 0;
		localLobbyModAgainst = 0;
		clientUsername = safeName;
		connectHintShown = false;
		role = Role.LOBBY_CLIENT;

		LobbyState initial = new LobbyState();
		if (info != null) {
			initial.hostDisplayName = info.hostDisplayName != null ? info.hostDisplayName : "";
			initial.winningShatter = info.shatterEnabled;
			initial.winningChallenges = info.challenges;
			initial.winningModifiers = info.modifiers;
		}
		String parsedRoom = PlayAlongProtocol.parseJoinInput(clientServerAddress);
		if (parsedRoom != null) {
			initial.roomCode = parsedRoom;
		}
		currentLobbyState = initial;
		lobbyStateVersion.incrementAndGet();

		client = new PlayAlongClient(new LobbyClientListener());
		String ver = Game.version != null ? Game.version : "";
		client.connectLobby(clientServerAddress, localUserId, clientUsername,
				SPDSettings.streamClientToken(), localLobbyHeroClass.name(), ver);
		Game.switchScene(PlayAlongLobbyScene.class);
	}

	public static void leaveLobbyToTitle(boolean stopHosting) {
		if (role == Role.LOBBY_HOST) {
			if (hostServer != null) {
				hostServer.closeLobby("Host left the lobby");
			}
			if (stopHosting) {
				hostTargetMode = HostTargetMode.STREAM_CONFIGURED;
				lobbyPublicRoomName = "";
				SPDSettings.playAlongHostEnabled(false);
				onHostSettingChanged(false);
				stopRelay();
			}
			role = Role.NONE;
			pendingHostLaunch = null;
			currentLobbyState = null;
			lobbyStateVersion.incrementAndGet();
			Game.switchScene(TitleScene.class);
			return;
		}
		disconnect();
		Game.switchScene(TitleScene.class);
	}

	public static void setLocalLobbyHero(HeroClass heroClass) {
		if (heroClass == null) return;
		localLobbyHeroClass = heroClass;
		if (role == Role.LOBBY_HOST) {
			syncHostLobbyToServer();
		} else if (role == Role.LOBBY_CLIENT && client != null) {
			client.sendLobbyUpdate(localLobbyHeroClass.name(), getLocalLobbyUsername(), localLobbyReady);
		}
	}

	public static void setLocalLobbyReady(boolean ready) {
		localLobbyReady = ready;
		if (role == Role.LOBBY_HOST) {
			syncHostLobbyToServer();
		} else if (role == Role.LOBBY_CLIENT && client != null) {
			client.sendLobbyUpdate(getLocalLobbyHeroClass().name(), getLocalLobbyUsername(), localLobbyReady);
		}
	}

	public static void setLocalLobbyVotes(int modeFor, int modeAgainst,
	                                      int chalFor, int chalAgainst,
	                                      int modFor, int modAgainst) {
		localLobbyModeFor = PlayAlongLobbyVotes.sanitizeForMask(modeFor, PlayAlongLobbyVotes.MODE_ALL_MASK);
		localLobbyModeAgainst = PlayAlongLobbyVotes.sanitizeAgainstMask(
				localLobbyModeFor, modeAgainst, PlayAlongLobbyVotes.MODE_ALL_MASK);
		int allowedC = PlayAlongLobbyVotes.allowedChallengeMask();
		localLobbyChalFor = PlayAlongLobbyVotes.sanitizeForMask(chalFor, allowedC);
		localLobbyChalAgainst = PlayAlongLobbyVotes.sanitizeAgainstMask(localLobbyChalFor, chalAgainst, allowedC);
		int allowedM = PlayAlongLobbyVotes.allowedModifierMask();
		localLobbyModFor = PlayAlongLobbyVotes.sanitizeForMask(modFor, allowedM);
		localLobbyModAgainst = PlayAlongLobbyVotes.sanitizeAgainstMask(localLobbyModFor, modAgainst, allowedM);

		if (role == Role.LOBBY_HOST) {
			syncHostLobbyToServer();
		} else if (role == Role.LOBBY_CLIENT && client != null) {
			client.sendLobbyVote(
					localLobbyModeFor, localLobbyModeAgainst,
					localLobbyChalFor, localLobbyChalAgainst,
					localLobbyModFor, localLobbyModAgainst);
		}
	}

	public static void setLobbyVotingEnabled(boolean enabled) {
		if (role == Role.LOBBY_HOST && hostServer != null) {
			hostServer.setLobbyVotingEnabled(enabled);
		}
	}

	public static void setLocalLobbyDisplayName(String rawName) {
		if (role == Role.LOBBY_HOST) {
			setHostDisplayName(rawName);
			syncHostLobbyToServer();
			return;
		}
		String shortId = Integer.toHexString(Math.abs(localUserId.hashCode()) % 0xFFF);
		String safe = PlayAlongProtocol.sanitizeUsername(rawName, shortId);
		SPDSettings.playAlongUsername(safe);
		clientUsername = safe;
		if (role == Role.LOBBY_CLIENT && client != null) {
			client.sendLobbyUpdate(getLocalLobbyHeroClass().name(), clientUsername, localLobbyReady);
		}
	}

	private static void syncHostLobbyToServer() {
		if (role == Role.LOBBY_HOST && hostServer != null && hostServer.isLobbyOpen()) {
			hostServer.updateHostLobby(
					hostDisplayNameForSession(),
					getLocalLobbyHeroClass().name(),
					localLobbyReady,
					localLobbyModeFor, localLobbyModeAgainst,
					localLobbyChalFor, localLobbyChalAgainst,
					localLobbyModFor, localLobbyModAgainst);
		}
	}

	public static boolean launchHostRunFromLobby() {
		return launchHostRunFromLobby(false);
	}

	private static boolean launchHostRunFromLobby(boolean requireAllReady) {
		if (role != Role.LOBBY_HOST || hostServer == null || !hostServer.isLobbyOpen()) {
			return false;
		}
		int slot = GamesInProgress.firstEmpty();
		if (slot == -1) {
			return false;
		}
		SessionInfo launchInfo = new SessionInfo();
		launchInfo.active = true;
		launchInfo.inDungeon = false;
		launchInfo.sessionId = UUID.randomUUID().toString();
		launchInfo.version = Game.version != null ? Game.version : "";
		launchInfo.seed = DungeonSeed.randomSeed();
		launchInfo.customSeedText = "";
		launchInfo.hostClass = getLocalLobbyHeroClass().name();
		launchInfo.hostDisplayName = hostDisplayNameForSession();
		launchInfo.textChatEnabled = SPDSettings.playAlongRoomChatEnabled(isConfiguredStreamRoom());
		launchInfo.lobbyOpen = false;

		if (!hostServer.tryBeginSessionFromLobby(launchInfo, requireAllReady)) {
			return false;
		}
		pendingHostLaunch = launchInfo;
		hostRunLaunchedFromLobby = true;
		returnToLobbyAfterGameOver = false;
		hostDeathHeroClass = null;
		role = Role.HOST;
		currentLobbyState = null;
		lobbyStateVersion.incrementAndGet();

		Journal.loadGlobal();
		GamesInProgress.curSlot = slot;
		GamesInProgress.selectedClass = getLocalLobbyHeroClass();
		GamesInProgress.randomizedClass = false;
		GamesInProgress.pendingHeroName = null;

		Dungeon.hero = null;
		Dungeon.daily = Dungeon.dailyReplay = false;
		applyHostLobbySeedToDungeon();
		ActionIndicator.clearAction();
		InterlevelScene.mode = InterlevelScene.Mode.DESCEND;
		Game.switchScene(InterlevelScene.class);
		return true;
	}

	private static class LobbyClientListener implements PlayAlongClient.ClientListener {
		@Override
		public void onJoinAck(WireMessage msg) {
			if (msg != null && msg.username != null && !msg.username.isEmpty()) {
				clientUsername = msg.username;
			}
		}

		@Override
		public void onJoinError(String error) {
			final String err = (error != null && !error.isEmpty()) ? error : "Could not join lobby.";
			Game.runOnRenderThread(() -> {
				GLog.n(err);
				if (role == Role.LOBBY_CLIENT) {
					disconnect();
					Game.switchScene(TitleScene.class);
				}
			});
		}

		@Override
		public void onLobbyState(WireMessage msg) {
			if (msg == null || msg.lobby == null) return;
			currentLobbyState = msg.lobby;
			if (msg.lobby.players != null) {
				for (LobbyPlayerState p : msg.lobby.players) {
					if (p != null && localUserId.equals(p.userId)) {
						localLobbyReady = p.ready;
						break;
					}
				}
			}
			lobbyStateVersion.incrementAndGet();
		}

		@Override
		public void onLobbyStart(WireMessage msg) {
			Game.runOnRenderThread(() -> {
				if (role != Role.LOBBY_CLIENT) return;
				SessionInfo launch = msg != null ? msg.session : null;
				if (launch != null && launch.active) {
					startClientRun(launch, getLocalLobbyHeroClass(), getLocalLobbyUsername());
				} else {
					disconnect();
					Game.switchScene(TitleScene.class);
					GLog.w(Messages.get(PlayAlongService.class, "lobby_closed"));
				}
			});
		}

		@Override
		public void onLobbyClosed(WireMessage msg) {
			Game.runOnRenderThread(() -> {
				if (role != Role.LOBBY_CLIENT) return;
				disconnect();
				Game.switchScene(TitleScene.class);
				String reason = (msg != null && msg.message != null && !msg.message.trim().isEmpty())
						? msg.message
						: Messages.get(PlayAlongService.class, "lobby_closed");
				GLog.w(reason);
			});
		}

		@Override
		public void onConnectionLost(boolean permanentlyFailed, int closeCode, String closeReason, boolean everOpened) {
			if (role != Role.LOBBY_CLIENT) return;
			if (permanentlyFailed) {
				final int code = closeCode;
				final String reason = closeReason;
				final boolean opened = everOpened;
				Game.runOnRenderThread(() -> {
					if (role != Role.LOBBY_CLIENT) return;
					GLog.w(connectionFailureMessage(true, opened, code, reason));
					disconnect();
					Game.switchScene(TitleScene.class);
				});
			} else if (!connectHintShown) {
				connectHintShown = true;
				final int code = closeCode;
				final String reason = closeReason;
				final boolean opened = everOpened;
				Game.runOnRenderThread(() -> GLog.w(connectionFailureMessage(false, opened, code, reason)));
			}
		}

		@Override public void onWorldState(WireMessage msg) {}
		@Override public void onVisionState(WireMessage msg) {}
		@Override public void onSessionChanged(SessionInfo session) {}
		@Override public void onHostAnkhPopped(WireMessage msg) {}
		@Override public void onHostDied(WireMessage msg) {}
		@Override public void onPlayerDiedNotice(WireMessage msg) {}
		@Override public void onPlayerWonNotice(WireMessage msg) {}
		@Override public void onMilestoneRewardNotice(WireMessage msg) {}
		@Override public void onKillExpRewardNotice(WireMessage msg) {}
		@Override public void onStreamMessage(WireMessage msg) {}
		@Override public void onChatCommand(WireMessage msg) {}
		@Override public void onShatterCast(WireMessage msg) {}
		@Override public void onShatterState(WireMessage msg) {}
	}

	/** Join a listed or typed room after a successful status ping. */
	public static void openJoinLobbyForRoom(String roomCode) {
		if (roomCode == null || roomCode.isEmpty()) return;
		SPDSettings.playAlongLastRoom(roomCode);
		final String url = PlayAlongProtocol.relayJoinAddress(roomCode);
		PlayAlongClient.pingStatus(url, info -> Game.runOnRenderThread(() -> {
			if (info == null || (!info.lobbyOpen && !info.active && !info.inDungeon)) {
				GLog.w(Messages.get(PlayAlongService.class, "code_offline"));
				return;
			}
			clientServerAddress = url;
			discoveredAddress = url;
			liveSessionInfo = info;
			if (info.lobbyOpen && !info.inDungeon && !info.active) {
				enterClientLobby(url, info);
			} else if (Game.scene() != null) {
				Game.scene().addToFront(new WndPlayAlongJoin(info));
			}
		}));
	}

	// ---- Title Screen Live Status Polling ----

	public static void pollLiveStatus(boolean force) {
		long now = System.currentTimeMillis();
		if (!force && (statusPolling || (now - lastPollTimeMs < 6000L))) return;
		statusPolling = true;
		lastPollTimeMs = now;
		// The host's own title button watches the local server. Everyone else
		// queries the public relay room (no automatic direct host:port fallback).
		if (canHostPlayAlong() && hostServer != null) {
			PlayAlongClient.pingStatus("127.0.0.1:" + SPDSettings.playAlongPort(), info -> {
				statusPolling = false;
				// Parked quit-to-title sessions stay active for reconnect, but are not
				// "LIVE" for the title button — only advertise when actually in dungeon.
				if (info != null && info.inDungeon) {
					applyPolledSession(info, null, false);
				} else {
					applyPolledSession(null, null, false);
				}
			});
			return;
		}
		final String relay = PlayAlongProtocol.defaultStreamJoinAddress();
		PlayAlongClient.pingStatus(relay, info -> {
			statusPolling = false;
			if (info != null && (info.active || info.inDungeon)) {
				applyPolledSession(info, relay, true);
			} else {
				applyPolledSession(null, null, true);
			}
		});
	}

	private static void applyPolledSession(SessionInfo info, String address, boolean updateDiscovery) {
		if (info != null && (info.active || info.inDungeon)) {
			liveSessionInfo = info;
			if (updateDiscovery && address != null) {
				discoveredAddress = address;
			}
			if (role == Role.NONE && info.inDungeon) {
				hostDepth = info.hostDepth;
				hostPos = info.hostPos;
			}
		} else {
			liveSessionInfo = null;
			if (updateDiscovery && role == Role.NONE) {
				discoveredAddress = null;
			}
		}
	}

	// ---- Starting & Joining Runs ----

	public static void onHostRunStarted() {
		PlayAlongCatchup.onNewHostRun();
		ShatterCommands.reset();
		SessionInfo launch = pendingHostLaunch;
		pendingHostLaunch = null;
		if (launch != null && role == Role.HOST && hostServer != null) {
			resetRuntimeCollections();
			lastWipeCount = -1;
			lastWipeSummary = "";
			Dungeon.playAlongSessionId = launch.sessionId != null ? launch.sessionId : "";
			ShatterCommands.setRoomEnabled(launch.shatterEnabled);
			roomChatEnabled = launch.textChatEnabled;
			hostChatOverriddenThisSession = false;

			GhostState hg = buildLocalGhostState("IDLE", Dungeon.hero != null ? Dungeon.hero.pos : 0, true);
			hostGhost = hg;
			hostDepth = Dungeon.depth;
			hostBranch = Dungeon.branch;
			hostPos = Dungeon.hero != null ? Dungeon.hero.pos : 0;
			hostServer.attachHostToActiveSession(
					hg,
					Dungeon.hero != null ? Dungeon.hero.HP : 20,
					Dungeon.hero != null ? Dungeon.hero.HT : 20,
					Dungeon.hero != null && Dungeon.hero.heroClass != null ? Dungeon.hero.heroClass.name() : "WARRIOR");
			publishRelayMeta(true);
			return;
		}
		startOrResumeHostSession(false, false, false);
	}

	public static boolean isConfiguredStreamRoom() {
		return PlayAlongChat.isStreamRoomForChat(
				SPDSettings.playAlongRelayHost(),
				relayRoomCode(),
				activeRelayHostRoomOrNull());
	}

	public static boolean isRoomChatEnabled() {
		return isActive() && roomChatEnabled;
	}

	public static boolean canSendTextChat() {
		return isActive() && roomChatEnabled;
	}

	public static void setRoomChatEnabled(boolean enabled) {
		SPDSettings.playAlongRoomChatEnabled(isConfiguredStreamRoom(), enabled);
		if (role != Role.HOST) return;
		roomChatEnabled = enabled;
		hostChatOverriddenThisSession = true;
		if (hostServer != null) {
			hostServer.setTextChatEnabled(enabled);
		}
		Game.runOnRenderThread(() -> {
			GLog.newLine();
			GLog.i(enabled ? "Room text chat is ON." : "Room text chat is OFF.");
			GLog.newLine();
		});
	}

	public static boolean sendRoomChat(String rawText) {
		if (!canSendTextChat()) {
			Game.runOnRenderThread(() -> {
				GLog.newLine();
				GLog.w("Room text chat is currently off.");
				GLog.newLine();
			});
			return false;
		}
		String clean = PlayAlongChat.sanitizeMessage(rawText);
		if (clean.isEmpty()) return false;

		long now = System.currentTimeMillis();
		if (!PlayAlongChat.allowSend(lastLocalChatSendMs, now)) {
			Game.runOnRenderThread(() -> {
				GLog.newLine();
				GLog.w("Slow down! Wait a moment before chatting again.");
				GLog.newLine();
			});
			return false;
		}

		if (role == Role.HOST && hostServer != null) {
			if (hostServer.broadcastHostChat(hostDisplayNameForSession(), clean)) {
				lastLocalChatSendMs = now;
				return true;
			}
			return false;
		}

		if ((role == Role.CLIENT || role == Role.SPECTATOR) && client != null) {
			if (!client.isConnected()) {
				Game.runOnRenderThread(() -> {
					GLog.newLine();
					GLog.w("Not connected to Play Along room.");
					GLog.newLine();
				});
				return false;
			}
			lastLocalChatSendMs = now;
			WireMessage msg = new WireMessage();
			msg.type = "room_chat";
			msg.message = clean;
			client.send(msg);
			return true;
		}
		return false;
	}

	private static void displayRoomChat(String username, boolean fromHost, String message) {
		String formatted = PlayAlongChat.formatForLog(username, fromHost, message);
		if (formatted.isEmpty()) return;
		Game.runOnRenderThread(() -> {
			GLog.newLine();
			GLog.chat(formatted);
			GLog.newLine();
		});
	}

	/** Host toggles Shatter Commands for this community room. */
	public static void setShatterEnabled(boolean enabled) {
		if (!ShatterCommands.hostCanToggle()) return;
		ShatterCommands.setRoomEnabled(enabled);
		if (hostServer != null) {
			SessionInfo s = hostServer.getActiveSession();
			if (s != null) s.shatterEnabled = ShatterCommands.roomEnabled();
			hostServer.broadcastShatterState();
		}
		syncShatterBag();
	}

	/** Keep the local hero's Shatter Bag in sync with Shatter mode state. */
	public static void syncShatterBag() {
		if (Dungeon.hero == null) return;
		Game.runOnRenderThread(() -> {
			if (Dungeon.hero != null) {
				ShatterBag.syncWithHero(Dungeon.hero);
			}
		});
	}

	/**
	 * After a local Shatter press: host broadcasts to clients; client sends to host for relay.
	 * Caster already spent charges and does not apply locally.
	 */
	public static void relayShatterCast(ChatCommandPayload payload) {
		if (payload == null) return;
		if (streamFeaturesVisible()) return;
		if (!ShatterCommands.roomEnabled()) return;
		if (role == Role.HOST && hostServer != null) {
			hostServer.broadcastShatterCast(payload, payload.username);
			return;
		}
		if (role == Role.CLIENT && client != null) {
			WireMessage msg = new WireMessage();
			msg.type = "shatter_cast";
			msg.chatCommand = payload;
			msg.username = payload.username;
			client.send(msg);
		}
	}

	public static void onHostRunLoaded() {
		startOrResumeHostSession(true, true, true);
	}

	public static void onQuitToTitle() {
		if (role == Role.HOST && hostServer != null) {
			boolean runStillAlive = Dungeon.hero != null
					&& (Dungeon.hero.isAlive() || com.shatteredpixel.shatteredpixeldungeon.windows.WndResurrect.instance != null);
			if (runStillAlive) {
				role = Role.NONE;
				pendingHostNotice = null;
				System.out.println("[PlayAlong] Host saved & quit to title — keeping Play Along session alive.");
				return;
			}
		}
		disconnect();
	}

	public static void onHostSettingChanged(boolean enabled) {
		if (!canHostPlayAlong()) return;
		if (enabled) {
			ensureHostServerStarted();
			if (role == Role.NONE && !isClientJoining()
					&& Game.scene() instanceof GameScene
					&& Dungeon.hero != null && Dungeon.hero.isAlive()) {
				startOrResumeHostSession(true, true, false);
				String notice = pendingHostNotice;
				pendingHostNotice = null;
				if (notice != null) {
					GLog.p(notice);
				}
			}
		} else {
			endHostSessionIfRunning();
		}
	}

	public static void onHostSaveDeleted(String deletedSessionId) {
		if (!canHostPlayAlong() || hostServer == null
				|| deletedSessionId == null || deletedSessionId.trim().isEmpty()) {
			return;
		}
		SessionInfo existing = hostServer.getActiveSession();
		if (existing != null && existing.active && deletedSessionId.trim().equals(existing.sessionId)) {
			endHostSessionIfRunning();
		}
	}

	private static void startOrResumeHostSession(boolean allowResumeExisting, boolean isLoadedSave,
	                                             boolean persistIdIfNew) {
		if (!canHostPlayAlong() || isClientJoining()
				|| role == Role.CLIENT || role == Role.SPECTATOR) {
			return;
		}
		if (!SPDSettings.playAlongHostEnabled()) {
			endHostSessionIfRunning();
			if (!isLoadedSave) {
				Dungeon.playAlongSessionId = "";
			}
			return;
		}
		if (Dungeon.hero == null) return;

		ensureHostServerStarted();
		if (hostServer == null) return;

		String savedSid = Dungeon.playAlongSessionId != null ? Dungeon.playAlongSessionId.trim() : "";

		if (allowResumeExisting && !savedSid.isEmpty()) {
			SessionInfo existing = hostServer.getActiveSession();
			if (existing != null && existing.active && savedSid.equals(existing.sessionId)) {
				role = Role.HOST;
				lastWipeCount = -1;
				lastWipeSummary = "";

				GhostState hg = buildLocalGhostState("IDLE", Dungeon.hero.pos, true);
				hostGhost = hg;
				hostDepth = Dungeon.depth;
				hostBranch = Dungeon.branch;
				hostPos = Dungeon.hero.pos;

				WireMessage world = hostServer.resumeSession(
						hg,
						Dungeon.hero.HP,
						Dungeon.hero.HT,
						Dungeon.hero.heroClass != null ? Dungeon.hero.heroClass.name() : "WARRIOR");
				if (world != null) {
					roomChatEnabled = existing.textChatEnabled;
					applyWorldStateSnapshot(hg, world.ghosts, world.tombstones, world.activePlayers, world.depthCounts);
					pendingHostNotice = world.activePlayers > 0
							? ("Play Along resumed (" + world.activePlayers
							+ (world.activePlayers == 1 ? " racer" : " racers") + " still connected)!")
							: "Play Along lobby resumed!";
					System.out.println("[PlayAlong] Resumed Play Along session " + savedSid
							+ " (activePlayers=" + world.activePlayers + ")");
					return;
				}
			}
		}

		resetRuntimeCollections();
		hostRunLaunchedFromLobby = false;
		returnToLobbyAfterGameOver = false;
		hostDeathHeroClass = null;
		role = Role.HOST;
		lastWipeCount = -1;
		lastWipeSummary = "";

		boolean stampedNewId = false;
		String sessionId;
		if (isLoadedSave && !savedSid.isEmpty()) {
			sessionId = savedSid;
		} else {
			sessionId = UUID.randomUUID().toString();
			Dungeon.playAlongSessionId = sessionId;
			stampedNewId = isLoadedSave;
		}

		SessionInfo info = new SessionInfo();
		info.active = true;
		info.sessionId = sessionId;
		info.version = Game.version != null ? Game.version : "";
		info.seed = Dungeon.seed;
		info.customSeedText = Dungeon.customSeedText != null ? Dungeon.customSeedText : "";
		info.challenges = Dungeon.challenges;
		info.modifiers = Dungeon.modifiers;
		info.hostClass = Dungeon.hero.heroClass != null ? Dungeon.hero.heroClass.name() : "WARRIOR";
		info.hostDisplayName = hostDisplayNameForSession();
		info.hostDepth = Dungeon.depth;
		info.hostPos = Dungeon.hero.pos;
		info.hostHp = Dungeon.hero.HP;
		info.hostHt = Dungeon.hero.HT;
		info.shatterEnabled = !hostHoldsStreamRoom() && ShatterCommands.roomEnabled();
		boolean chatDefault = SPDSettings.playAlongRoomChatEnabled(isConfiguredStreamRoom());
		roomChatEnabled = chatDefault;
		hostChatOverriddenThisSession = false;
		info.textChatEnabled = chatDefault;

		GhostState hg = buildLocalGhostState("IDLE", Dungeon.hero.pos, true);
		hostGhost = hg;
		hostDepth = Dungeon.depth;
		hostBranch = Dungeon.branch;
		hostPos = Dungeon.hero.pos;
		hostServer.startSession(info, hg);

		if (persistIdIfNew && stampedNewId
				&& GamesInProgress.curSlot > 0 && GamesInProgress.curSlot != GamesInProgress.PLAY_ALONG_SLOT) {
			try {
				Dungeon.saveGame(GamesInProgress.curSlot);
			} catch (Throwable ignored) {
			}
		}

		if (isLoadedSave) {
			pendingHostNotice = !savedSid.isEmpty()
					? "Play Along lobby restored for this save (racers can reconnect)!"
					: "Play Along lobby is now LIVE for this run!";
			System.out.println("[PlayAlong] " + (!savedSid.isEmpty() ? "Restored" : "Started")
					+ " Play Along session " + sessionId + " on save load.");
		}
	}

	private static void endHostSessionIfRunning() {
		if (hostServer != null) {
			SessionInfo existing = hostServer.getActiveSession();
			if (existing != null && existing.active) {
				hostServer.endSession();
			}
		}
		if (role == Role.HOST) {
			role = Role.NONE;
		}
		pendingHostNotice = null;
		hostRunLaunchedFromLobby = false;
		returnToLobbyAfterGameOver = false;
		hostDeathHeroClass = null;
		lastWipeCount = -1;
		lastWipeSummary = "";
		resetRuntimeCollections();
	}

	/** Fetch live session metadata from a Play Along host before spawning or resuming. */
	public static void fetchFreshSession(String address, PlayAlongClient.StatusCallback callback) {
		String target = address;
		if (target == null || target.isEmpty()) target = discoveredAddress;
		if (target == null || target.isEmpty()) target = PlayAlongProtocol.defaultStreamJoinAddress();
		PlayAlongClient.pingStatus(target, callback);
	}

	public static int spectatorSpawnDepth() {
		if (role != Role.SPECTATOR) return 0;
		return Math.max(1, hostDepth);
	}

	public static void startClientRun(SessionInfo session, HeroClass heroClass, String rawUsername) {
		if (session == null || !session.active) return;
		if (PlayAlongCatchup.isDropInLocked(session)) {
			GLog.w("Host has the Amulet — drop-in is closed (Spectate only).");
			return;
		}

		// Joining from the title screen never passes through HeroSelectScene or StartScene,
		// which are the only places that used to load journal.dat. Load it before the new
		// run can record a sighting and save over the file.
		Journal.loadGlobal();

		String joinAddr = clientServerAddress;
		if (joinAddr == null || joinAddr.isEmpty()) joinAddr = discoveredAddress;
		if (joinAddr == null || joinAddr.isEmpty()) joinAddr = PlayAlongProtocol.defaultStreamJoinAddress();

		parkCurrentClientProgress();
		disconnect();
		clientServerAddress = joinAddr;
		resetRuntimeCollections();

		String shortId = Integer.toHexString(Math.abs(localUserId.hashCode()) % 0xFFF);
		String safeName = PlayAlongProtocol.sanitizeUsername(rawUsername, shortId);
		SPDSettings.playAlongUsername(safeName);
		SPDSettings.intro(false);

		role = Role.CLIENT;
		activeClientSession = session;
		clientJoinPending = true;
		clientUsername = safeName;
		wipeTriggeredOnClient = false;
		localVictorySent = false;
		localDeathSent = false;
		clientHasJoinedOnce = false;
		sessionMigrationHandled = true;
		discardPendingKillExp();
		runStartMs = System.currentTimeMillis();
		hostDepth = session.hostDepth;
		hostPos = session.hostPos;
		noteHostAscent(session.amuletObtained, session.ascending, session.highestAscent);
		ShatterCommands.syncRoomEnabledFromSession(session.shatterEnabled);
		roomChatEnabled = session.textChatEnabled;
		ShatterCommands.beginClientJoinGrace();

		int slot = PlayAlongArchives.allocateForNewRun(session.sessionId);
		GamesInProgress.selectedClass = heroClass;
		GamesInProgress.randomizedClass = false;
		GamesInProgress.pendingHeroName = safeName;
		GamesInProgress.curSlot = slot;
		Dungeon.deleteGame(slot, true);
		PlayAlongArchives.remember(session.sessionId, slot);
		PlayAlongCatchup.prepareNewRacer(session);

		Dungeon.hero = null;
		Dungeon.daily = Dungeon.dailyReplay = false;
		Dungeon.seed = session.seed;
		Dungeon.customSeedText = (session.customSeedText != null) ? session.customSeedText : "";
		Dungeon.playAlongSessionId = session.sessionId != null ? session.sessionId : "";
		ActionIndicator.clearAction();

		connectClient(session, heroClass.name(), safeName, false);

		InterlevelScene.mode = InterlevelScene.Mode.DESCEND;
		Game.switchScene(InterlevelScene.class);
	}

	/** Enter Spirit Cam directly on the host's floor without overwriting any archived racer save. */
	public static void startSpectatorRun(SessionInfo session) {
		if (session == null || !session.active) return;

		Journal.loadGlobal();

		String joinAddr = clientServerAddress;
		if (joinAddr == null || joinAddr.isEmpty()) joinAddr = discoveredAddress;
		if (joinAddr == null || joinAddr.isEmpty()) joinAddr = PlayAlongProtocol.defaultStreamJoinAddress();

		parkCurrentClientProgress();
		disconnect();
		clientServerAddress = joinAddr;
		resetRuntimeCollections();

		String shortId = Integer.toHexString(Math.abs(localUserId.hashCode()) % 0xFFF);
		String safeName = PlayAlongProtocol.sanitizeUsername(SPDSettings.playAlongUsername(), shortId);
		SPDSettings.intro(false);

		role = Role.SPECTATOR;
		activeClientSession = session;
		clientJoinPending = false;
		clientUsername = safeName;
		wipeTriggeredOnClient = false;
		localVictorySent = false;
		localDeathSent = false;
		clientHasJoinedOnce = false;
		sessionMigrationHandled = true;
		watchUserId = PlayAlongVision.HOST_USER_ID;
		spectateFollowLocked = true;
		discardPendingKillExp();
		runStartMs = System.currentTimeMillis();
		hostDepth = Math.max(1, session.hostDepth);
		hostBranch = 0;
		hostPos = Math.max(0, session.hostPos);
		noteHostAscent(session.amuletObtained, session.ascending, session.highestAscent);
		ShatterCommands.syncRoomEnabledFromSession(false);
		roomChatEnabled = session.textChatEnabled;

		int slot = GamesInProgress.PLAY_ALONG_SPECTATE_SLOT;
		GamesInProgress.selectedClass = HeroClass.WARRIOR;
		GamesInProgress.randomizedClass = false;
		GamesInProgress.pendingHeroName = safeName;
		GamesInProgress.curSlot = slot;
		Dungeon.deleteGame(slot, true);
		PlayAlongCatchup.clearPending();

		Dungeon.hero = null;
		Dungeon.daily = Dungeon.dailyReplay = false;
		Dungeon.seed = session.seed;
		Dungeon.customSeedText = (session.customSeedText != null) ? session.customSeedText : "";
		Dungeon.playAlongSessionId = session.sessionId != null ? session.sessionId : "";
		ActionIndicator.clearAction();

		connectClientAt(session, HeroClass.WARRIOR.name(), safeName, false,
				hostDepth, 0, hostPos);
		if (client != null) {
			client.setSpectating(true);
		}

		InterlevelScene.mode = InterlevelScene.Mode.DESCEND;
		Game.switchScene(InterlevelScene.class);
	}

	/** Resume a parked Play Along save for the host's current sessionId. */
	public static void continueClientRun(SessionInfo session) {
		if (session == null || !session.active) return;
		Journal.loadGlobal();
		int slot = PlayAlongArchives.findSlot(session.sessionId);
		if (slot <= 0 || !GamesInProgress.gameExists(slot)) {
			GLog.w("No saved Play Along race for this run — pick a class to join.");
			beginJoinAfterMigration(session);
			return;
		}

		parkCurrentClientProgress();
		if (client != null) {
			client.close();
			client = null;
		}
		resetRuntimeCollections();

		GamesInProgress.Info info = GamesInProgress.check(slot);
		String safeName = SPDSettings.playAlongUsername();
		if (safeName == null || safeName.isEmpty()) {
			safeName = "Chatter";
		}
		String heroClassName = (info != null && info.heroClass != null)
				? info.heroClass.name() : HeroClass.WARRIOR.name();

		role = Role.CLIENT;
		activeClientSession = session;
		clientJoinPending = false;
		clientUsername = safeName;
		wipeTriggeredOnClient = false;
		localVictorySent = false;
		localDeathSent = false;
		clientHasJoinedOnce = false;
		sessionMigrationHandled = true;
		discardPendingKillExp();
		runStartMs = System.currentTimeMillis();
		hostDepth = session.hostDepth;
		hostPos = session.hostPos;
		noteHostAscent(session.amuletObtained, session.ascending, session.highestAscent);
		ShatterCommands.syncRoomEnabledFromSession(session.shatterEnabled);
		roomChatEnabled = session.textChatEnabled;
		if (clientServerAddress == null || clientServerAddress.isEmpty()) {
			clientServerAddress = discoveredAddress != null && !discoveredAddress.isEmpty()
					? discoveredAddress
					: PlayAlongProtocol.defaultStreamJoinAddress();
		}

		GamesInProgress.curSlot = slot;
		PlayAlongArchives.touch(session.sessionId);
		PlayAlongCatchup.clearPending();
		ActionIndicator.clearAction();

		int depth = info != null ? Math.max(1, info.depth) : 1;
		connectClientAt(session, heroClassName, safeName, true, depth, 0, 0);

		GLog.p("Resuming your Play Along race on %s's save!", sessionHostLabel());
		InterlevelScene.mode = InterlevelScene.Mode.CONTINUE;
		Game.switchScene(InterlevelScene.class);
	}

	public static void clearSessionMigrationPrompt() {
		sessionMigrationPromptOpen = false;
	}

	/** Decline following the host: disconnect and return to title (progress stays archived). */
	public static void declineSessionMigration() {
		sessionMigrationHandled = true;
		sessionMigrationPromptOpen = false;
		pendingTitleJoinSession = null;
		parkCurrentClientProgress();
		disconnect();
		Game.switchScene(TitleScene.class);
		GLog.w("Left Play Along. Rejoin from the title screen when ready.");
	}

	/** Leave the stale race and open class select on the title screen. */
	public static void beginJoinAfterMigration(SessionInfo session) {
		sessionMigrationHandled = true;
		sessionMigrationPromptOpen = false;
		parkCurrentClientProgress();
		if (client != null) {
			client.close();
			client = null;
		}
		role = Role.NONE;
		clientJoinPending = false;
		activeClientSession = null;
		resetRuntimeCollections();
		pendingTitleJoinSession = session;
		liveSessionInfo = session;
		Game.switchScene(TitleScene.class);
	}

	/** Called from TitleScene after a forced Join migration. */
	public static void consumePendingTitleJoin() {
		SessionInfo pending = pendingTitleJoinSession;
		pendingTitleJoinSession = null;
		if (pending == null || !pending.active) return;
		if (Game.scene() != null) {
			Game.scene().addToFront(new WndPlayAlongJoin(pending));
		}
	}

	private static void parkCurrentClientProgress() {
		if (role != Role.CLIENT && role != Role.SPECTATOR) return;
		SessionInfo cur = activeClientSession;
		if (cur == null || cur.sessionId == null || cur.sessionId.trim().isEmpty()) return;
		int slot = GamesInProgress.curSlot;
		if (!GamesInProgress.isPlayAlongSlot(slot)) return;
		try {
			if (Dungeon.hero != null && Dungeon.level != null
					&& (Dungeon.hero.isAlive()
					|| com.shatteredpixel.shatteredpixeldungeon.windows.WndResurrect.instance != null)) {
				Dungeon.playAlongSessionId = cur.sessionId.trim();
				Dungeon.saveAll();
			}
		} catch (Throwable ignored) {
		}
		PlayAlongArchives.remember(cur.sessionId.trim(), slot);
	}

	private static void handleHostSessionChanged(SessionInfo newSession) {
		Game.runOnRenderThread(() -> {
			if (sessionMigrationPromptOpen) return;
			if (newSession != null && !newSession.active && sessionMigrationHandled) return;

			boolean inPlayAlong = role == Role.CLIENT || role == Role.SPECTATOR
					|| (GamesInProgress.isPlayAlongSlot(GamesInProgress.curSlot)
					&& Dungeon.hero != null
					&& Game.scene() instanceof GameScene);
			if (!inPlayAlong) return;

			parkCurrentClientProgress();
			if (client != null) {
				client.close();
				client = null;
			}

			if (newSession != null && newSession.active) {
				sessionMigrationHandled = false;
				promptSessionMigration(newSession);
				return;
			}
			if (newSession != null && !newSession.active) {
				sessionMigrationHandled = true;
				sessionMigrationPromptOpen = false;
				pendingTitleJoinSession = null;
				disconnect();
				Game.switchScene(TitleScene.class);
				GLog.w(sessionHostLabel(newSession) + " ended the run.");
				return;
			}
			sessionMigrationHandled = false;

			// Close reason / join_error fallback: discover the live session via status ping.
			PlayAlongClient.pingStatus(effectiveAddress(), info -> Game.runOnRenderThread(() -> {
				if (info != null && info.active) {
					promptSessionMigration(info);
				} else {
					declineSessionMigration();
				}
			}));
		});
	}

	private static void promptSessionMigration(SessionInfo session) {
		if (session == null || !session.active) {
			declineSessionMigration();
			return;
		}
		if (sessionMigrationPromptOpen) return;
		sessionMigrationPromptOpen = true;
		liveSessionInfo = session;

		String sid = session.sessionId != null ? session.sessionId.trim() : "";
		boolean canResume = PlayAlongArchives.hasArchive(sid);
		String host = sessionHostLabel(session);
		GLog.w(canResume
				? host + " switched saves — Resume or Leave?"
				: host + " started a new run — Join or Leave?");
		if (Game.scene() != null) {
			Game.scene().addToFront(new WndPlayAlongSessionSwitch(session, canResume));
		} else {
			sessionMigrationPromptOpen = false;
			declineSessionMigration();
		}
	}

	public static void clearClientJoinPending() {
		clientJoinPending = false;
	}

	public static void applyClientRulesToDungeon() {
		SessionInfo s = activeClientSession;
		if (s == null) return;
		Dungeon.seed = s.seed;
		Dungeon.customSeedText = (s.customSeedText != null) ? s.customSeedText : "";
		Dungeon.challenges = s.challenges;
		Dungeon.modifiers = s.modifiers;
		Dungeon.playAlongSessionId = s.sessionId != null ? s.sessionId : "";
		if (GamesInProgress.isPlayAlongSlot(GamesInProgress.curSlot) && s.sessionId != null) {
			PlayAlongArchives.remember(s.sessionId, GamesInProgress.curSlot);
		}
	}

	private static void connectClient(SessionInfo session, String heroClass, String username, boolean isRejoin) {
		connectClientAt(session, heroClass, username, isRejoin,
				Dungeon.depth, Dungeon.branch, Dungeon.hero != null ? Dungeon.hero.pos : 0);
	}

	private static void connectClientAt(SessionInfo session, String heroClass, String username,
	                                    boolean isRejoin, int depth, int branch, int pos) {
		connectHintShown = false;
		if (clientServerAddress == null || clientServerAddress.isEmpty()) {
			clientServerAddress = discoveredAddress != null && !discoveredAddress.isEmpty()
					? discoveredAddress
					: PlayAlongProtocol.defaultStreamJoinAddress();
		}
		client = new PlayAlongClient(new PlayAlongClient.ClientListener() {
			@Override
			public void onJoinAck(WireMessage msg) {
				if (msg.username != null && !msg.username.isEmpty()) {
					clientUsername = msg.username;
				}
				if (msg.session != null) {
					activeClientSession = msg.session;
					noteHostAscent(msg.session.amuletObtained, msg.session.ascending, msg.session.highestAscent);
					ShatterCommands.syncRoomEnabledFromSession(msg.session.shatterEnabled);
					roomChatEnabled = msg.session.textChatEnabled;
					syncShatterBag();
				}
				final boolean wasReconnect = clientHasJoinedOnce;
				clientHasJoinedOnce = true;
				desyncHintShown = false;
				Game.runOnRenderThread(() -> {
					String host = sessionHostLabel();
					if (wasReconnect) {
						GLog.p("Reconnected to %s's Play Along run as %s!", host, clientUsername);
						if (Dungeon.hero != null && Dungeon.level != null && (role == Role.CLIENT || role == Role.SPECTATOR)) {
							sendClientState(role == Role.SPECTATOR ? "DEAD" : "IDLE", Dungeon.hero.pos);
						}
					} else {
						GLog.p("Joined %s's Play Along run as %s!", host, clientUsername);
					}
				});
			}

			@Override
			public void onJoinError(String error) {
				final String err = error != null ? error : "Could not join Play Along run.";
				Game.runOnRenderThread(() -> {
					if (err.contains("different Play Along")) {
						handleHostSessionChanged(null);
						return;
					}
					GLog.n(err);
					disconnect();
				});
			}

			@Override
			public void onWorldState(WireMessage msg) {
				noteHostAscent(msg.amuletObtained, msg.ascending, msg.highestAscent);
				applyWorldStateSnapshot(msg.hostGhost, msg.ghosts, msg.tombstones, msg.activePlayers, msg.depthCounts);
			}

			@Override
			public void onVisionState(WireMessage msg) {
				if (role != Role.SPECTATOR || msg == null || msg.vision == null) return;
				PlayAlongProtocol.VisionState vs = msg.vision;
				if (vs.userId != null && !vs.userId.isEmpty()
						&& !vs.userId.equals(getWatchUserId())) {
					return;
				}
				Game.runOnRenderThread(() -> PlayAlongVision.applyVisionState(vs));
			}

			@Override
			public void onSessionChanged(SessionInfo session) {
				handleHostSessionChanged(session);
			}

			@Override
			public void onHostAnkhPopped(WireMessage msg) {
				Game.runOnRenderThread(() -> {
					Sample.INSTANCE.play(Assets.Sounds.TELEPORT);
					GameScene.flash(0x60FFFF40);
					if (streamFeaturesVisible()) {
						GLog.w("✨ " + sessionHostLabel().toUpperCase(Locale.ROOT) + " POPPED AN ANKH! (Run still alive — keep going!)");
					} else {
						GLog.w("✨ %s popped an ankh! (Run still alive — keep going!)", sessionHostLabel());
					}
				});
			}

			@Override
			public void onHostDied(WireMessage msg) {
				PlayAlongCatchup.onClientWiped();
				triggerHostWipeOnClient(msg.depth, msg.cause, msg.victims);
			}

			@Override
			public void onReturnToLobby(WireMessage msg) {
				Game.runOnRenderThread(() -> {
					if (role != Role.CLIENT && role != Role.SPECTATOR) return;
					String url = clientServerAddress;
					if (url == null || url.isEmpty()) url = discoveredAddress;
					if (url == null || url.isEmpty()) url = peekJoinAddress();
					String name = clientUsername;
					if (name == null || name.trim().isEmpty()) {
						name = SPDSettings.playAlongUsername();
					}
					if (name == null || name.trim().isEmpty()) name = "Player";
					GLog.w(Messages.get(PlayAlongService.class, "return_to_lobby"));
					beginClientLobbyConnection(url, null, name);
				});
			}

			@Override
			public void onPlayerDiedNotice(WireMessage msg) {
				Game.runOnRenderThread(() -> GLog.n("☠ @%s perished on Depth %d (%s)",
						msg.username, msg.depth, msg.cause != null ? msg.cause : "slain"));
			}

			@Override
			public void onPlayerWonNotice(WireMessage msg) {
				Game.runOnRenderThread(() -> {
					Sample.INSTANCE.play(Assets.Sounds.LEVELUP);
					GLog.p("🏆 @%s secured the Amulet of Yendor!", msg.username);
				});
			}

			@Override
			public void onMilestoneRewardNotice(WireMessage msg) {
				if (msg == null || msg.pointsAwarded <= 0) return;
				Game.runOnRenderThread(() -> {
					Sample.INSTANCE.play(Assets.Sounds.LEVELUP);
					String kindLabel = "donor".equalsIgnoreCase(msg.rewardKind) ? "Donor" : "Chat";
					GLog.p("✨ Play Along Reward: +%d %s pts (%s)! Balance: %d pts",
							msg.pointsAwarded,
							kindLabel,
							msg.message != null ? msg.message : "Milestone",
							msg.pointsBalance);
				});
			}

			@Override
			public void onKillExpRewardNotice(WireMessage msg) {
				if (msg == null || msg.pointsAwarded <= 0) return;
				Game.runOnRenderThread(() -> {
					Sample.INSTANCE.play(Assets.Sounds.LEVELUP);
					GLog.p("✨ Kill EXP Reward: +%d Donor pts (D%d, %d EXP)! Balance: %d pts",
							msg.pointsAwarded,
							msg.depth,
							msg.killExp,
							msg.pointsBalance);
				});
			}

			@Override
			public void onStreamMessage(WireMessage msg) {
				if (msg == null) return;
				if (msg.economy != null) {
					applyEconomyUpdate(msg.economy);
				}
				if (msg.requestId != null) {
					PlayAlongClient.WireMessageCallback cb = pendingStreamRequests.remove(msg.requestId);
					if (cb != null) {
						cb.onResult(msg);
					}
				}
			}

			@Override
			public void onChatCommand(WireMessage msg) {
				if (msg == null) return;
				final List<ChatCommandPayload> incoming = new ArrayList<>();
				if (msg.chatCommands != null) {
					for (ChatCommandPayload c : msg.chatCommands) {
						if (c != null) incoming.add(c);
					}
				}
				if (msg.chatCommand != null) incoming.add(msg.chatCommand);
				if (incoming.isEmpty()) return;
				Game.runOnRenderThread(() -> enqueueMirroredChat(incoming));
			}

			@Override
			public void onShatterCast(WireMessage msg) {
				if (msg == null || msg.chatCommand == null) return;
				final ChatCommandPayload payload = msg.chatCommand;
				Game.runOnRenderThread(() -> ShatterCommands.applyIncoming(payload));
			}

			@Override
			public void onShatterState(WireMessage msg) {
				if (msg == null) return;
				Game.runOnRenderThread(() -> {
					boolean enabled = msg.session != null && msg.session.shatterEnabled;
					ShatterCommands.syncRoomEnabledFromSession(enabled);
					if (activeClientSession != null) {
						activeClientSession.shatterEnabled = enabled;
					}
					if (enabled) {
						GLog.i("Shatter Commands are ON for this room.");
					} else {
						GLog.i("Shatter Commands are OFF for this room.");
					}
					syncShatterBag();
				});
			}

			@Override
			public void onRoomChat(WireMessage msg) {
				if (msg == null) return;
				displayRoomChat(msg.username, msg.fromHost, msg.message);
			}

			@Override
			public void onChatState(WireMessage msg) {
				if (msg == null) return;
				Game.runOnRenderThread(() -> {
					boolean enabled = msg.session != null && msg.session.textChatEnabled;
					roomChatEnabled = enabled;
					if (activeClientSession != null) {
						activeClientSession.textChatEnabled = enabled;
					}
					GLog.newLine();
					GLog.i(enabled ? "Room text chat is ON." : "Room text chat is OFF.");
					GLog.newLine();
				});
			}

			@Override
			public void onConnectionLost(boolean permanentlyFailed, int closeCode, String closeReason, boolean everOpened) {
				PlayAlongProtocol.CloseCopy copy = PlayAlongProtocol.closeCopy(everOpened, permanentlyFailed);
				if (copy == PlayAlongProtocol.CloseCopy.NETWORK_BLOCKED
						|| copy == PlayAlongProtocol.CloseCopy.NETWORK_LOST) {
					if (permanentlyFailed || !connectHintShown) {
						connectHintShown = true;
						final boolean permanent = permanentlyFailed;
						Game.runOnRenderThread(() -> GLog.w(connectionFailureMessage(permanent, false, closeCode, closeReason)));
					}
					return;
				}
				if (permanentlyFailed || !desyncHintShown) {
					desyncHintShown = true;
					final boolean permanent = permanentlyFailed;
					final int code = closeCode;
					final String reason = closeReason;
					Game.runOnRenderThread(() -> GLog.w(connectionFailureMessage(permanent, true, code, reason)));
				}
			}
		});

		String ver = Game.version != null ? Game.version : "";
		int heroLvl = Dungeon.hero != null ? Math.max(1, Dungeon.hero.lvl) : 1;
		client.connect(effectiveAddress(), localUserId, username, SPDSettings.streamClientToken(),
				heroClass, heroLvl, ver, session.sessionId, depth, branch, pos, isRejoin);
	}

	// ---- In-Game Hooks ----

	public static void onSceneCreated() {
		if (role == Role.NONE || Dungeon.hero == null) return;
		HostWipeDoom pending = pendingWipeOnScene;
		if (pending != null && Dungeon.level != null) {
			pendingWipeOnScene = null;
			executeClientWipe(pending);
			return;
		}
		if (role == Role.SPECTATOR) {
			clearLocalVisionMasks();
			sendWatchTarget();
			if (isHostAliveForSpectate()) {
				GhostState watched = getWatchedGhost();
				int targetDepth = watched != null ? watched.depth : hostDepth;
				int targetBranch = watched != null ? watched.branch : hostBranch;
				if (Dungeon.depth != targetDepth || Dungeon.branch != targetBranch) {
					followWatchedFloor();
					return;
				}
			}
		}

		if (role == Role.HOST && hostServer != null) {
			String notice = pendingHostNotice;
			pendingHostNotice = null;
			if (notice != null) {
				GLog.p(notice);
			}
			GhostState hg = buildLocalGhostState("IDLE", Dungeon.hero.pos, true);
			hostGhost = hg;
			hostDepth = Dungeon.depth;
			hostBranch = Dungeon.branch;
			hostPos = Dungeon.hero.pos;
			hostServer.updateHostState(hg);
			hostServer.updateHostVitals(Dungeon.hero.HP, Dungeon.hero.HT);
			publishLocalVision(true);
			publishRelayMeta();
		} else if ((role == Role.CLIENT || role == Role.SPECTATOR) && client != null) {
			if (role == Role.CLIENT) {
				maybeFlushKillExpOnDepthChange();
				publishLocalVision(true);
			}
			sendClientState(role == Role.SPECTATOR ? "DEAD" : "IDLE", Dungeon.hero.pos);
			if (role == Role.CLIENT && Dungeon.level != null && Dungeon.hero.isAlive()
					&& (Game.scene() instanceof GameScene) && !pendingChatCommands.isEmpty()) {
				scheduleChatDrain();
			}
		}
	}

	public static void onHeroMoved(int from, int to) {
		if (role == Role.NONE || Dungeon.hero == null) return;
		if (role == Role.HOST && hostServer != null) {
			GhostState hg = buildLocalGhostState("MOVE", to, true);
			hg.facingLeft = (to % Dungeon.level.width()) < (from % Dungeon.level.width());
			hostGhost = hg;
			hostDepth = Dungeon.depth;
			hostBranch = Dungeon.branch;
			hostPos = to;
			hostServer.updateHostState(hg);
			hostServer.updateHostVitals(Dungeon.hero.HP, Dungeon.hero.HT);
			publishLocalVision(false);
		} else if (role == Role.CLIENT && client != null) {
			long now = System.currentTimeMillis();
			if (now - lastMoveSendMs >= 60L) {
				lastMoveSendMs = now;
				sendClientState("MOVE", to);
			}
			publishLocalVision(false);
		}
	}

	public static void onHeroAttacked(int targetPos) {
		if (role == Role.NONE || Dungeon.hero == null || Dungeon.level == null) return;
		boolean left = (targetPos % Dungeon.level.width()) < (Dungeon.hero.pos % Dungeon.level.width());
		if (role == Role.HOST && hostServer != null) {
			GhostState hg = buildLocalGhostState("ATTACK", Dungeon.hero.pos, true);
			hg.facingLeft = left;
			hostServer.updateHostState(hg);
			hostServer.updateHostVitals(Dungeon.hero.HP, Dungeon.hero.HT);
		} else if (role == Role.CLIENT && client != null) {
			WireMessage msg = buildClientStateMsg("ATTACK", Dungeon.hero.pos);
			msg.facingLeft = left;
			client.send(msg);
		}
	}

	public static void onHeroAnkhPopped() {
		if (role == Role.HOST && hostServer != null) {
			hostServer.broadcastHostAnkhPopped();
			Map<String, Object> fields = new LinkedHashMap<>();
			fields.put("active_players", hostServer.countAliveClients());
			fields.put("depth", Dungeon.depth);
			StreamingEvents.notifyTyped("playalong_ankh", fields);
		}
	}

	public static void onHeroReallyDied(Object cause) {
		if (role == Role.HOST && hostServer != null && !hostHoldsStreamRoom()) {
			int victims = hostServer.countAliveClients();
			Map<String, Object> fields = new LinkedHashMap<>();
			fields.put("victims", victims);
			fields.put("depth", Dungeon.depth);
			fields.put("victim_names", "");
			StreamingEvents.notifyTyped("playalong_wipe", fields);
			if (Dungeon.hero != null) {
				GhostState deadHost = buildLocalGhostState("DEAD", Dungeon.hero.pos, true);
				deadHost.hpPct = 0f;
				hostGhost = deadHost;
				hostServer.updateHostState(deadHost);
				hostServer.updateHostVitals(0, Dungeon.hero.HT);
			}
			hostDeathHeroClass = (Dungeon.hero != null && Dungeon.hero.heroClass != null)
					? Dungeon.hero.heroClass
					: ((GamesInProgress.selectedClass != null) ? GamesInProgress.selectedClass : HeroClass.WARRIOR);
			returnToLobbyAfterGameOver = true;
			return;
		}
		if (role == Role.HOST && hostServer != null) {
			String causeStr = cause != null ? cause.getClass().getSimpleName() : "Unknown";
			WipeEvent wipe = hostServer.triggerHostWipe(Dungeon.depth, causeStr);
			lastWipeCount = wipe.victims;
			lastWipeSummary = wipe.victimNames;

			Map<String, Object> fields = new LinkedHashMap<>();
			fields.put("victims", wipe.victims);
			fields.put("depth", wipe.hostDepth);
			fields.put("victim_names", wipe.victimNames);
			StreamingEvents.notifyTyped("playalong_wipe", fields);
			if (hostRunLaunchedFromLobby) {
				hostDeathHeroClass = (Dungeon.hero != null && Dungeon.hero.heroClass != null)
						? Dungeon.hero.heroClass
						: ((GamesInProgress.selectedClass != null) ? GamesInProgress.selectedClass : HeroClass.WARRIOR);
				returnToLobbyAfterGameOver = true;
			}
		} else if (role == Role.CLIENT) {
			discardPendingKillExp();
			if (client != null && !(cause instanceof HostWipeDoom) && !localDeathSent) {
				localDeathSent = true;
				WireMessage msg = new WireMessage();
				msg.type = "player_died";
				msg.depth = Dungeon.depth;
				msg.branch = Dungeon.branch;
				msg.pos = Dungeon.hero != null ? Dungeon.hero.pos : 0;
				msg.cause = cause != null ? cause.getClass().getSimpleName() : "Perished";
				client.send(msg);
			}
		}
	}

	public static void onKillExp(int exp) {
		if (role != Role.CLIENT || exp <= 0) return;
		if (PlayAlongCatchup.blocksKillExpReward()) return;
		if (lastKillExpDepth < 0) {
			lastKillExpDepth = Dungeon.depth;
		}
		pendingKillExp += exp;
	}

	private static void maybeFlushKillExpOnDepthChange() {
		int cur = Dungeon.depth;
		PlayAlongCatchup.noteDepth(cur);
		if (lastKillExpDepth < 0) {
			lastKillExpDepth = cur;
			return;
		}
		if (cur == lastKillExpDepth) return;
		flushPendingKillExp(lastKillExpDepth);
		lastKillExpDepth = cur;
	}

	private static void flushPendingKillExp(int cashedDepth) {
		int exp = pendingKillExp;
		pendingKillExp = 0;
		if (exp <= 0 || role != Role.CLIENT || client == null) return;
		WireMessage msg = new WireMessage();
		msg.type = "player_kill_exp_batch";
		msg.killExp = exp;
		msg.depth = cashedDepth;
		msg.clientToken = SPDSettings.streamClientToken();
		client.send(msg);
	}

	private static void discardPendingKillExp() {
		pendingKillExp = 0;
		lastKillExpDepth = -1;
	}

	public static void onBossSlain(int depth) {
		if (role != Role.CLIENT) {
			PlayAlongCatchup.noteBossSlain(depth);
		}
		if (role == Role.CLIENT && client != null) {
			WireMessage msg = new WireMessage();
			msg.type = "player_boss_slain";
			msg.depth = depth;
			msg.clientToken = SPDSettings.streamClientToken();
			client.send(msg);
		}
	}

	public static void broadcastHostChatCommand(ChatCommandPayload payload) {
		if (payload == null) return;
		boolean isConfig = "spawn_scale_config".equals(payload.command);
		if (!isConfig && !SPDSettings.playAlongSharedChat()) {
			return;
		}
		// Chat mirrors (and stream economy) only while this host holds the reserved stream room.
		if (!isConfig && !hostHoldsStreamRoom()) {
			return;
		}
		if (role == Role.HOST && hostServer != null) {
			hostServer.broadcastChatCommand(payload);
		}
	}

	private static String normalizeChatUsername(String raw) {
		if (raw == null) return "";
		String s = raw.trim();
		while (s.startsWith("@")) {
			s = s.substring(1).trim();
		}
		return s.toLowerCase(Locale.ROOT);
	}

	public static void onAmuletObtained() {
		if (role == Role.CLIENT && client != null && !localVictorySent) {
			localVictorySent = true;
			int cashedDepth = lastKillExpDepth > 0 ? lastKillExpDepth : Dungeon.depth;
			flushPendingKillExp(cashedDepth);
			WireMessage msg = new WireMessage();
			msg.type = "player_won";
			msg.durationMs = Math.max(0L, System.currentTimeMillis() - runStartMs);
			msg.clientToken = SPDSettings.streamClientToken();
			client.send(msg);
		}
	}

	// ---- Always-On Stream Command & Economy Requests ----

	public static void requestStreamEconomy(final EconomyCallback callback) {
		WireMessage req = new WireMessage();
		req.type = "stream_state_req";
		req.requestId = UUID.randomUUID().toString();
		req.clientToken = SPDSettings.streamClientToken();
		dispatchStreamControlRequest(req, 4000, msg -> {
			StreamEconomyState eco = (msg != null && msg.economy != null) ? msg.economy : null;
			if (eco != null) {
				applyEconomyUpdate(eco);
			}
			if (callback != null) {
				callback.onResult(eco);
			}
		});
	}

	public static void requestStreamLinkCode(final PlayAlongClient.WireMessageCallback callback) {
		WireMessage req = new WireMessage();
		req.type = "stream_link_req";
		req.requestId = UUID.randomUUID().toString();
		req.clientToken = SPDSettings.streamClientToken();
		dispatchStreamControlRequest(req, 4500, msg -> {
			if (msg != null && msg.economy != null) {
				applyEconomyUpdate(msg.economy);
			}
			if (callback != null) {
				callback.onResult(msg);
			}
		});
	}

	public static void sendStreamCommand(final String rawCommand, final PlayAlongClient.WireMessageCallback callback) {
		WireMessage req = new WireMessage();
		req.type = "stream_cmd_req";
		req.requestId = UUID.randomUUID().toString();
		req.clientToken = SPDSettings.streamClientToken();
		req.rawCommand = rawCommand != null ? rawCommand.trim() : "";
		dispatchStreamControlRequest(req, 13000, msg -> {
			if (msg != null && msg.economy != null) {
				applyEconomyUpdate(msg.economy);
			}
			if (callback != null) {
				callback.onResult(msg);
			}
		});
	}

	private static void dispatchStreamControlRequest(final WireMessage req, final int timeoutMs,
	                                                 final PlayAlongClient.WireMessageCallback callback) {
		PlayAlongClient active = client;
		if ((role == Role.CLIENT || role == Role.SPECTATOR) && active != null && active.isConnected()) {
			final String reqId = req.requestId;
			pendingStreamRequests.put(reqId, callback);
			active.send(req);
			Thread timeoutWatch = new Thread(() -> {
				try {
					Thread.sleep(timeoutMs);
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
					return;
				}
				PlayAlongClient.WireMessageCallback timedOut = pendingStreamRequests.remove(reqId);
				if (timedOut != null) {
					timedOut.onResult(null);
				}
			}, "PlayAlongReqTimeout");
			timeoutWatch.setDaemon(true);
			timeoutWatch.start();
			return;
		}
		PlayAlongClient.sendControlRequest(effectiveAddress(), req, timeoutMs, callback);
	}

	private static void applyEconomyUpdate(StreamEconomyState eco) {
		if (eco == null) return;
		cachedEconomy = eco;
		if (role == Role.NONE && eco.inDungeon) {
			hostDepth = eco.hostDepth;
		}
		if (eco.linked && eco.linkedUsername != null && !eco.linkedUsername.trim().isEmpty()) {
			String uname = eco.linkedUsername.trim();
			if (SPDSettings.playAlongUsername().isEmpty()) {
				SPDSettings.playAlongUsername(PlayAlongProtocol.sanitizeUsername(uname, "01"));
			}
		}
	}

	public static void onAppPause() {
		// Socket stays managed by Java-WebSocket; nothing special required on pause.
	}

	public static void onAppResume() {
		if ((role == Role.CLIENT || role == Role.SPECTATOR) && client != null) {
			client.reconnectIfNeeded(Dungeon.depth, Dungeon.branch, Dungeon.hero != null ? Dungeon.hero.pos : 0);
		}
	}

	public static void magicMapCurrentFloor() {
		if (Dungeon.level == null) return;
		int length = Dungeon.level.length();
		int[] map = Dungeon.level.map;
		boolean[] mapped = Dungeon.level.mapped;
		boolean[] visited = Dungeon.level.visited;
		boolean[] discoverable = Dungeon.level.discoverable;

		for (int i = 0; i < length; i++) {
			int terr = map[i];
			if (discoverable[i]) {
				mapped[i] = true;
				visited[i] = true;
				if ((Terrain.flags[terr] & Terrain.SECRET) != 0) {
					Dungeon.level.discover(i);
					if (Game.scene() instanceof GameScene) {
						GameScene.discoverTile(i, terr);
					}
				}
			}
		}
		if (Dungeon.level.heaps != null) {
			for (Heap h : Dungeon.level.heaps.valueList()) {
				if (h != null) h.seen = true;
			}
		}
		if (Game.scene() instanceof GameScene) {
			GameScene.updateFog();
		}
	}

	public static void enterSpiritCam() {
		if (role != Role.CLIENT || !isHostAliveForSpectate()) return;
		role = Role.SPECTATOR;
		watchUserId = PlayAlongVision.HOST_USER_ID;
		spectateFollowLocked = true;
		if (client != null) {
			client.setSpectating(true);
		}
		clearLocalVisionMasks();
		sendWatchTarget();
		if (Dungeon.depth != hostDepth || Dungeon.branch != hostBranch) {
			followWatchedFloor();
		} else {
			ShatteredPixelDungeon.seamlessResetScene();
		}
	}

	/** Reset fog, then light a cone around the watched ghost (remote vision may refine later). */
	public static void clearLocalVisionMasks() {
		if (Dungeon.level == null) return;
		java.util.Arrays.fill(Dungeon.level.visited, false);
		java.util.Arrays.fill(Dungeon.level.mapped, false);
		java.util.Arrays.fill(Dungeon.level.heroFOV, false);
		Dungeon.observe();
	}

	public static void followHostFloor() {
		followWatchedFloor();
	}

	public static void followWatchedFloor() {
		if (role != Role.SPECTATOR || !isHostAliveForSpectate()) return;
		if (!(Game.scene() instanceof GameScene)) return;
		GhostState watched = getWatchedGhost();
		int depth = watched != null ? watched.depth : hostDepth;
		int branch = watched != null ? watched.branch : hostBranch;
		int pos = watched != null ? watched.pos : hostPos;
		InterlevelScene.mode = InterlevelScene.Mode.RETURN;
		InterlevelScene.returnDepth = Math.max(1, depth);
		InterlevelScene.returnBranch = Math.max(0, branch);
		InterlevelScene.returnPos = Math.max(0, pos);
		InterlevelScene.debugGenerateSkipped = true;
		Game.switchScene(InterlevelScene.class);
	}

	public static void checkSpectatorFloorFollow() {
		if (role != Role.SPECTATOR || !isHostAliveForSpectate()) return;
		if (!(Game.scene() instanceof GameScene)) return;
		GhostState watched = getWatchedGhost();
		int depth = watched != null ? watched.depth : hostDepth;
		int branch = watched != null ? watched.branch : hostBranch;
		if (Dungeon.depth != depth || Dungeon.branch != branch) {
			followWatchedFloor();
		}
	}

	public static void setWatchTarget(String userId) {
		if (role != Role.SPECTATOR) return;
		String id = (userId == null || userId.isEmpty())
				? PlayAlongVision.HOST_USER_ID
				: userId;
		boolean changed = !id.equals(watchUserId);
		watchUserId = id;
		spectateFollowLocked = true;
		if (changed) {
			clearLocalVisionMasks();
		}
		sendWatchTarget();
		checkSpectatorFloorFollow();
		resumeSpectateFollow();
	}

	public static void cycleWatchTarget(boolean reverse) {
		if (role != Role.SPECTATOR) return;
		List<GhostState> roster = getAllRosterGhosts();
		if (roster.isEmpty()) return;
		String current = getWatchUserId();
		int idx = 0;
		for (int i = 0; i < roster.size(); i++) {
			GhostState g = roster.get(i);
			if (g != null && current.equals(g.userId)) {
				idx = i;
				break;
			}
		}
		int next = reverse
				? (idx - 1 + roster.size()) % roster.size()
				: (idx + 1) % roster.size();
		GhostState pick = roster.get(next);
		if (pick != null && pick.userId != null) {
			setWatchTarget(pick.userId);
		}
	}

	public static void resumeSpectateFollow() {
		if (role != Role.SPECTATOR) return;
		spectateFollowLocked = true;
		GhostState watched = getWatchedGhost();
		if (watched == null || Dungeon.level == null || Camera.main == null) return;
		if (watched.depth != Dungeon.depth || watched.branch != Dungeon.branch) {
			followWatchedFloor();
			return;
		}
		if (Game.scene() instanceof GameScene) {
			PlayAlongGhostLayer layer = ((GameScene) Game.scene()).playAlongGhostLayer();
			if (layer != null) {
				GhostSprite sprite = layer.spriteFor(getWatchUserId());
				if (sprite != null && sprite.body() != null) {
					Camera.main.panFollow(sprite.body(), 5f);
					return;
				}
			}
		}
		PointF center = DungeonTilemap.tileToWorld(
				Math.max(0, Math.min(Dungeon.level.length() - 1, watched.pos)));
		center.x += DungeonTilemap.SIZE / 2f;
		center.y += DungeonTilemap.SIZE / 2f;
		Camera.main.panTo(center, 5f);
	}

	private static void sendWatchTarget() {
		if (role != Role.SPECTATOR || client == null) return;
		WireMessage msg = new WireMessage();
		msg.type = "watch_target";
		msg.watchUserId = getWatchUserId();
		client.send(msg);
	}

	/**
	 * Publish local explored/sight masks for Spirit Cam.
	 * Host updates the in-process cache; racers send vision_chunk.
	 */
	public static void publishLocalVision(boolean force) {
		if (Dungeon.level == null || Dungeon.hero == null) return;
		if (role != Role.HOST && role != Role.CLIENT) return;
		if (role == Role.CLIENT && !Dungeon.hero.isAlive()) return;

		long now = System.currentTimeMillis();
		boolean floorChanged = Dungeon.depth != lastVisionDepth || Dungeon.branch != lastVisionBranch;
		if (!force && !floorChanged && (now - lastVisionPublishMs) < 200L) return;
		lastVisionPublishMs = now;
		boolean reset = floorChanged || force;
		lastVisionDepth = Dungeon.depth;
		lastVisionBranch = Dungeon.branch;

		if (role == Role.HOST && hostServer != null) {
			PlayAlongVision.VisionCache cache = new PlayAlongVision.VisionCache();
			cache.copyFromLevel(Dungeon.level);
			hostServer.updateHostVision(cache);
		} else if (role == Role.CLIENT && client != null) {
			WireMessage chunk = PlayAlongVision.buildVisionChunk(localUserId, Dungeon.level, reset);
			client.send(chunk);
		}
	}

	/** Other hosts' rooms. The default stream room uses the title-screen button instead. */
	public static void promptRoomCodeJoin() {
		if (!PlayAlongProtocol.ROOM_CODES_ENABLED) return;
		if (Game.scene() == null) return;
		String initial = SPDSettings.playAlongLastRoom();
		try {
			if (com.badlogic.gdx.Gdx.app != null && com.badlogic.gdx.Gdx.app.getClipboard() != null
					&& com.badlogic.gdx.Gdx.app.getClipboard().hasContents()) {
				String clip = com.badlogic.gdx.Gdx.app.getClipboard().getContents();
				String fromClip = PlayAlongProtocol.parseJoinInput(clip);
				if (!fromClip.isEmpty()) {
					initial = clip.trim();
				}
			}
		} catch (Exception ignored) {
		}
		Game.scene().addToFront(new WndTextInput(
				Messages.get(PlayAlongService.class, "code_title"),
				Messages.get(PlayAlongService.class, "code_prompt"),
				initial == null ? "" : initial,
				120,
				false,
				Messages.get(PlayAlongService.class, "code_ok"),
				Messages.get(PlayAlongService.class, "code_cancel")) {
			@Override
			public void onSelect(boolean positive, String text) {
				if (!positive) return;
				final String code = PlayAlongProtocol.parseJoinInput(text);
				if (code.isEmpty()) {
					GLog.w(Messages.get(PlayAlongService.class, "code_invalid"));
					return;
				}
				SPDSettings.playAlongLastRoom(code);
				final String url = PlayAlongProtocol.relayJoinAddress(code);
				PlayAlongClient.pingStatus(url, info -> Game.runOnRenderThread(() -> {
					if (info == null || (!info.lobbyOpen && !info.active && !info.inDungeon)) {
						GLog.w(Messages.get(PlayAlongService.class, "code_offline"));
						return;
					}
					clientServerAddress = url;
					discoveredAddress = url;
					liveSessionInfo = info;
					if (info.lobbyOpen && !info.inDungeon && !info.active) {
						enterClientLobby(url, info);
					} else if (Game.scene() != null) {
						Game.scene().addToFront(new WndPlayAlongJoin(info));
					}
				}));
			}
		});
	}

	private static String connectionFailureMessage(boolean permanent, boolean everOpened, int code, String reason) {
		String addr = clientServerAddress == null ? "" : clientServerAddress;
		int mark = addr.indexOf("/join/");
		boolean privateRoom = false;
		if (mark >= 0) {
			String room = addr.substring(mark + "/join/".length());
			int cut = room.indexOf('?');
			if (cut >= 0) room = room.substring(0, cut);
			cut = room.indexOf('/');
			if (cut >= 0) room = room.substring(0, cut);
			privateRoom = !PlayAlongProtocol.isReservedRoom(room);
		}
		PlayAlongProtocol.CloseCopy copy = PlayAlongProtocol.closeCopy(everOpened, permanent);
		String suffix = PlayAlongProtocol.closeSuffix(reason);
		switch (copy) {
			case NETWORK_BLOCKED:
				return Messages.get(PlayAlongService.class, privateRoom ? "connect_blocked_room" : "connect_blocked");
			case NETWORK_LOST:
				return Messages.get(PlayAlongService.class, privateRoom ? "connect_lost_room" : "connect_lost");
			case DESYNC:
				return Messages.get(PlayAlongService.class,
						privateRoom ? "connect_desync_room" : "connect_desync", code, suffix);
			case DESYNC_FINAL:
			default:
				return Messages.get(PlayAlongService.class,
						privateRoom ? "connect_desync_final_room" : "connect_desync_final", code, suffix);
		}
	}

	/** Queue mirrored bombs/spawns and apply a few per frame so a raid cannot freeze the client. */
	private static void enqueueMirroredChat(List<ChatCommandPayload> incoming) {
		if (incoming == null) return;
		boolean gameplay = false;
		for (ChatCommandPayload p : incoming) {
			if (p == null || p.command == null) continue;
			if ("catchup".equals(p.command)) {
				GLog.i(PlayAlongCatchup.describeForCommand());
				continue;
			}
			// Spawn scaling used to apply immediately, including after death.
			// It must not sit behind a raid queue or get cleared with it.
			if ("spawn_scale_config".equals(p.command)) {
				StreamingCommandHandler.executeMirroredChatCommand(p);
				continue;
			}
			if (!acceptMirroredChat(p)) continue;
			// Hero null means the run is still loading. Keep the command until
			// the scene exists. Drop it only once a dead hero is actually here.
			if (Dungeon.hero != null && !Dungeon.hero.isAlive()) continue;
			while (pendingChatCommands.size() >= MAX_PENDING_CHAT) {
				pendingChatCommands.remove(0);
			}
			pendingChatCommands.add(p);
			gameplay = true;
		}
		if (gameplay && Dungeon.hero != null && Dungeon.level != null && Game.scene() instanceof GameScene) {
			scheduleChatDrain();
		}
	}

	private static boolean acceptMirroredChat(ChatCommandPayload p) {
		if ("spawn_scale_config".equals(p.command)) return true;
		if (role != Role.CLIENT) return false;
		String sender = normalizeChatUsername(p.username);
		if (!sender.isEmpty()) {
			if (sender.equals(normalizeChatUsername(clientUsername))
					|| sender.equals(normalizeChatUsername(SPDSettings.playAlongUsername()))) {
				return false;
			}
			StreamEconomyState eco = cachedEconomy;
			if (eco != null && eco.linked
					&& sender.equals(normalizeChatUsername(eco.linkedUsername))) {
				return false;
			}
		}
		return true;
	}

	private static void scheduleChatDrain() {
		if (chatDrainQueued || pendingChatCommands.isEmpty()) return;
		chatDrainQueued = true;
		Game.runOnRenderThread(() -> {
			chatDrainQueued = false;
			int budget = CHAT_APPLY_PER_FRAME;
			while (budget > 0 && !pendingChatCommands.isEmpty()) {
				ChatCommandPayload p = pendingChatCommands.remove(0);
				if ("spawn_scale_config".equals(p.command)) {
					StreamingCommandHandler.executeMirroredChatCommand(p);
					budget--;
					continue;
				}
				if (role != Role.CLIENT || Dungeon.hero == null || Dungeon.level == null
						|| !(Game.scene() instanceof GameScene)) {
					pendingChatCommands.add(0, p);
					return;
				}
				if (!Dungeon.hero.isAlive()) {
					applyQueuedConfigAndDropRest();
					return;
				}
				StreamingCommandHandler.executeMirroredChatCommand(p);
				budget--;
			}
			if (!pendingChatCommands.isEmpty()) scheduleChatDrain();
		});
	}

	/** A death mid-raid drops bombs and spawns. Spawn-scale config still applies. */
	private static void applyQueuedConfigAndDropRest() {
		List<ChatCommandPayload> config = new ArrayList<>();
		for (ChatCommandPayload queued : pendingChatCommands) {
			if (queued != null && "spawn_scale_config".equals(queued.command)) {
				config.add(queued);
			}
		}
		pendingChatCommands.clear();
		for (ChatCommandPayload queued : config) {
			StreamingCommandHandler.executeMirroredChatCommand(queued);
		}
	}

	public static void disconnect() {
		discardPendingKillExp();
		pendingHostLaunch = null;
		if (role == Role.LOBBY_HOST && hostServer != null) {
			hostServer.closeLobby("Host disconnected");
		}
		if (role == Role.HOST && hostServer != null) {
			hostServer.endSession();
		}
		if (client != null) {
			client.close();
			client = null;
		}
		role = Role.NONE;
		currentLobbyState = null;
		lobbyStateVersion.incrementAndGet();
		clientJoinPending = false;
		clientHasJoinedOnce = false;
		clientServerAddress = null;
		connectHintShown = false;
		desyncHintShown = false;
		chatDrainQueued = false;
		activeClientSession = null;
		wipeTriggeredOnClient = false;
		hostRunLaunchedFromLobby = false;
		returnToLobbyAfterGameOver = false;
		hostDeathHeroClass = null;
		pendingWipeOnScene = null;
		pendingHostNotice = null;
		lastWipeCount = -1;
		lastWipeSummary = "";
		resetRuntimeCollections();
	}

	private static void triggerHostWipeOnClient(int hDepth, String hCause, int victims) {
		if (wipeTriggeredOnClient) return;
		wipeTriggeredOnClient = true;
		if (activeClientSession != null) {
			activeClientSession.active = false;
		}
		final String causeStr = (hCause == null || hCause.isEmpty()) ? "Unknown" : hCause;
		final HostWipeDoom doom = wipeDoom(hDepth, causeStr, victims);

		Game.runOnRenderThread(() -> {
			if (Dungeon.hero == null || Dungeon.level == null) {
				pendingWipeOnScene = doom;
				return;
			}
			executeClientWipe(doom);
		});
	}

	private static void executeClientWipe(HostWipeDoom doom) {
		if (Dungeon.hero == null || Dungeon.level == null) return;
		if (!Dungeon.hero.isAlive()) {
			GameScene.flash(0x88FF0000);
			Sample.INSTANCE.play(SPDSettings.moddedBanners() ? Assets.Sounds.DEATH_MOD : Assets.Sounds.DEATH);
			GLog.n("☠ SOUL PACT BROKEN! %s died on Depth %d (%s). %d players wiped!",
					doom.hostLabel, doom.hostDepth, doom.hostCause, doom.victims);
			return;
		}
		Dungeon.hero.HP = 0;
		if (Dungeon.hero.sprite != null) {
			Dungeon.hero.sprite.die();
		}
		com.shatteredpixel.shatteredpixeldungeon.actors.Actor.fixTime();
		GameScene.flash(0x88FF0000);
		Hero.reallyDie(doom);
	}

	private static void applyWorldStateSnapshot(GhostState newHostGhost, List<GhostState> ghosts,
	                                            List<TombstoneState> tombs, int alive,
	                                            Map<Integer, Integer> depths) {
		if (newHostGhost != null) {
			hostGhost = newHostGhost;
			hostDepth = newHostGhost.depth;
			hostBranch = newHostGhost.branch;
			hostPos = newHostGhost.pos;
		}
		if (ghosts != null) {
			remoteGhosts.clear();
			for (GhostState g : ghosts) {
				if (g != null && g.userId != null) {
					remoteGhosts.put(g.userId, g);
				}
			}
		}
		if (tombs != null) {
			tombstones.clear();
			tombstones.addAll(tombs);
		}
		if (depths != null) {
			depthCounts.clear();
			depthCounts.putAll(depths);
		} else if (ghosts != null) {
			depthCounts.clear();
			for (GhostState g : ghosts) {
				if (g != null) {
					Integer prev = depthCounts.get(g.depth);
					depthCounts.put(g.depth, (prev == null ? 0 : prev) + 1);
				}
			}
		}
		aliveCount = alive;
		ShatterCommands.waiveGraceIfLobbyOnFloor1();
		if (role == Role.SPECTATOR && isHostAliveForSpectate()) {
			Game.runOnRenderThread(PlayAlongService::checkSpectatorFloorFollow);
		}
	}

	private static void resetRuntimeCollections() {
		remoteGhosts.clear();
		hostGhost = null;
		hostAscendingLive = false;
		tombstones.clear();
		depthCounts.clear();
		pendingChatCommands.clear();
		aliveCount = 0;
		pendingKillExp = 0;
		lastKillExpDepth = -1;
		watchUserId = PlayAlongVision.HOST_USER_ID;
		spectateFollowLocked = true;
		lastVisionDepth = Integer.MIN_VALUE;
		lastVisionBranch = Integer.MIN_VALUE;
		roomChatEnabled = false;
		hostChatOverriddenThisSession = false;
		lastLocalChatSendMs = 0L;
	}

	private static void sendClientState(String action, int pos) {
		if (client == null) return;
		client.send(buildClientStateMsg(action, pos));
	}

	private static WireMessage buildClientStateMsg(String action, int pos) {
		WireMessage msg = new WireMessage();
		msg.type = "player_state";
		msg.userId = localUserId;
		msg.heroClass = Dungeon.hero != null ? Dungeon.hero.heroClass.name() : "WARRIOR";
		msg.heroLvl = Dungeon.hero != null ? Math.max(1, Dungeon.hero.lvl) : 1;
		msg.armorTier = Dungeon.hero != null ? Dungeon.hero.tier() : 0;
		msg.depth = Dungeon.depth;
		msg.branch = Dungeon.branch;
		msg.pos = pos;
		msg.hpPct = (Dungeon.hero != null && Dungeon.hero.HT > 0)
				? Math.max(0f, Math.min(1f, (float) Dungeon.hero.HP / Dungeon.hero.HT))
				: 0f;
		msg.action = action;
		msg.catchup = PlayAlongCatchup.isCatchupHero();
		if (Dungeon.hero != null && Dungeon.hero.sprite != null) {
			msg.facingLeft = Dungeon.hero.sprite.flipHorizontal;
		}
		return msg;
	}

	private static GhostState buildLocalGhostState(String action, int pos, boolean isHost) {
		GhostState g = new GhostState();
		g.userId = isHost ? "host" : localUserId;
		g.username = isHost ? hostDisplayNameForSession() : clientUsername;
		g.heroClass = Dungeon.hero != null ? Dungeon.hero.heroClass.name() : "WARRIOR";
		g.heroLvl = Dungeon.hero != null ? Math.max(1, Dungeon.hero.lvl) : 1;
		g.armorTier = Dungeon.hero != null ? Dungeon.hero.tier() : 0;
		g.depth = Dungeon.depth;
		g.branch = Dungeon.branch;
		g.pos = pos;
		g.facingLeft = Dungeon.hero != null && Dungeon.hero.sprite != null && Dungeon.hero.sprite.flipHorizontal;
		g.hpPct = (Dungeon.hero != null && Dungeon.hero.HT > 0)
				? Math.max(0f, Math.min(1f, (float) Dungeon.hero.HP / Dungeon.hero.HT))
				: 1f;
		g.action = action;
		g.isHost = isHost;
		g.catchup = !isHost && PlayAlongCatchup.isCatchupHero();
		g.lastUpdateMs = System.currentTimeMillis();
		return g;
	}
}
