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

import com.google.gson.Gson;
import com.shatteredpixel.shatteredpixeldungeon.SPDSettings;

import org.java_websocket.drafts.Draft_6455;
import org.java_websocket.extensions.IExtension;

import java.net.URI;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Shared JSON DTOs, constants, and stream-safe username validation for Play Along Mode.
 */
public final class PlayAlongProtocol {

	public static final int PROTOCOL_VERSION = 2;
	/**
	 * Player → host cap, in characters. The relay closes a player socket with
	 * 1009 when an incoming player frame exceeds this many bytes. Client sends
	 * must stay under it; one oversized frame is a disconnect, not a drop.
	 */
	public static final int MAX_PACKET_LENGTH = 4096;
	/**
	 * Largest host → player text we produce (world snapshot or one chat batch).
	 * The relay allows 8 MiB on the host link. Staying under this keeps a busy
	 * floor from filling that link or the client's parser.
	 */
	public static final int MAX_HOST_FRAME_CHARS = 48 * 1024;
	/** Client ignores inbound text above this instead of parsing it. */
	public static final int MAX_CLIENT_INBOUND_CHARS = 256 * 1024;
	/**
	 * java-websocket inbound frame cap, in bytes. The library default is
	 * unbounded and will buffer a frame that declares a gigantic length.
	 * 1 MiB closes that frame with 1009. Snapshots stay under
	 * {@link #MAX_HOST_FRAME_CHARS}.
	 */
	public static final int MAX_WEBSOCKET_FRAME_BYTES = 1024 * 1024;
	/** Tombstones kept in memory and on the wire. Older deaths fall off. */
	public static final int MAX_WIRE_TOMBSTONES = 40;
	/** Chat mirrors queued on the host before the oldest are dropped. */
	public static final int MAX_QUEUED_CHAT = 160;
	/** Chat mirrors packed into one host → player frame per broadcast tick. */
	public static final int MAX_CHAT_BATCH = 24;
	public static final long RECONNECT_GRACE_MS = 30_000L;
	public static final long CLIENT_RECONNECT_GRACE_MS = 120_000L;

	/**
	 * Which disconnect copy to show. Network blocking is only for a socket
	 * that never opened. A session that was up and then closed is a desync,
	 * and the close code belongs in the message.
	 */
	public enum CloseCopy {
		NETWORK_BLOCKED,
		NETWORK_LOST,
		DESYNC,
		DESYNC_FINAL
	}

	/**
	 * When false, Join-with-room-code UI is hidden everywhere. The default
	 * title-screen Play Along drop-in is unchanged.
	 */
	public static final boolean ROOM_CODES_ENABLED = true;

	/** Lobby clients should poll {@link #relayRoomsUrl()} on this interval. */
	public static final long ROOMS_POLL_INTERVAL_MS = 12_000L;

	public static final Gson GSON = new Gson();

	private static final Pattern USERNAME_PATTERN = Pattern.compile("^[a-zA-Z0-9_ ]{3,16}$");

	private static final List<String> RESERVED_HOST_NAMES = Arrays.asList(
			"host", "streamer",
			"official", "admin", "moderator", "mod", "staff", "system", "server",
			"playalong", "spd"
	);

	/** Public lobby row from relay {@code GET /rooms}. */
	public static class RoomListing {
		public String code = "";
		public boolean official = false;
		public int players = 0;
		public String displayName = "";
		public String version = "";
		public int protocolVersion = 0;
		public int hostDepth = 0;
		public boolean inDungeon = false;
		public int challenges = 0;
		public int modifiers = 0;
	}

	// Mirrors Lastest UI/hero_name_blocklist.txt for client/cross-platform stream safety.
	private static final List<String> NAME_BLOCKLIST = Arrays.asList(
			"nigger", "nigga", "faggot", "retard", "rape", "hitler", "nazi",
			"pedo", "paedo", "fuck", "shit", "cunt", "asshole", "bitch",
			"whore", "slut", "dick", "cock", "pussy", "porn", "sex",
			"kill yourself", "kys"
	);

	private PlayAlongProtocol() {}

	public static class SessionInfo {
		public boolean active;
		public boolean serverOnline = false;
		public boolean inDungeon = false;
		public String sessionId = "";
		public String version = "";
		public long seed;
		public String customSeedText = "";
		public int challenges;
		public int modifiers;
		public String hostClass = "WARRIOR";
		/** Public-facing host name for join UI / community rooms. */
		public String hostDisplayName = "";
		public int hostDepth = 1;
		public int hostPos = 0;
		public int hostHp = 20;
		public int hostHt = 20;
		public int activePlayers = 0;
		/** Host has the Amulet of Yendor. */
		public boolean amuletObtained = false;
		/** Host is climbing back out (AscensionChallenge is on). */
		public boolean ascending = false;
		/** Shallowest floor reached since the climb started. 0 while still descending. */
		public int highestAscent = 0;
		/** Host catch-up settings. Empty boss means the host has not killed a region boss yet. */
		public boolean catchupEnabled = false;
		public String catchupBoss = "";
		public int catchupEpoch = 0;
		public String catchupConfig = "";
		/**
		 * Category-only copy of the host kit for catch-up racers. Tiers, upgrades, and
		 * stack sizes only — no item class names for gear. Null when the host has no hero.
		 */
		public PlayAlongCatchupKit.CatchupKit catchupKit;
		/** Shatter Commands room flag. Always false for reserved stream rooms. */
		public boolean shatterEnabled = false;
		/** Room text chat flag. Host-toggleable; default ON for community rooms, OFF for the reserved stream room. */
		public boolean textChatEnabled = false;
		/** True while the room is in its pre-run voting lobby before dungeon start. */
		public boolean lobbyOpen = false;
	}

	public static class LobbyPlayerState {
		public String userId = "";
		public String username = "";
		public String heroClass = "WARRIOR";
		public boolean isHost = false;
		public boolean ready = false;
		public int modeForMask = 0;
		public int modeAgainstMask = 0;
		public int challengeForMask = 0;
		public int challengeAgainstMask = 0;
		public int modifierForMask = 0;
		public int modifierAgainstMask = 0;
	}

	public static class LobbyState {
		public String roomCode = "";
		public String hostDisplayName = "";
		public boolean votingEnabled = true;
		public boolean shatterAllowed = true;
		public int countdownSec = -1;
		public boolean winningShatter = false;
		public int winningChallenges = 0;
		public int winningModifiers = 0;
		public List<LobbyPlayerState> players = new ArrayList<>();
	}

	public static class StreamEconomyState {
		public boolean serverOnline = true;
		public boolean inDungeon = false;
		public boolean playAlongActive = false;
		public int hostDepth = 1;
		public int hostHp = 0;
		public int hostHt = 0;
		public boolean spendDisabled = false;
		public boolean doublePointsActive = false;
		public int doublePointsSecLeft = 0;
		public float deathCostMult = 1f;
		public float bankRatioManual = 0.10f;
		public boolean linked = false;
		public String linkedUsername = "";
		public String linkedPlatform = "";
		public int chatPts = 0;
		public int donorPts = 0;
		public int totalPts = 0;
		public int chatCap = 300;
		public boolean fardUsed = false;
		public int summonCooldownSec = 0;
		public int bestiaryLevel = 1;
		public String bestiaryZone = "Sewers";
		public int bestiaryXp = 0;
		public int bestiaryThreshold = 1000;
		public List<String> bestiaryUnlocked = new ArrayList<>();
		public Map<String, Integer> costs = new LinkedHashMap<>();
		public Map<String, Integer> monsterCosts = new LinkedHashMap<>();
		public Map<String, Integer> championCosts = new LinkedHashMap<>();
		public List<String> freeKeys = new ArrayList<>();
		public List<String> disabledCommands = new ArrayList<>();
	}

	public static class GhostState {
		public String userId = "";
		public String username = "";
		public String heroClass = "WARRIOR";
		public int heroLvl = 1;
		public int armorTier = 0;
		public int depth = 1;
		public int branch = 0;
		public int pos = 0;
		public boolean facingLeft = false;
		public float hpPct = 1f;
		public String action = "IDLE"; // IDLE, MOVE, ATTACK, OPERATE, DEAD
		public boolean isHost = false;
		public boolean catchup = false;
		public long lastUpdateMs = 0L;
	}

	/** Spirit Cam fog snapshot for one player. Kept out of world_state. */
	public static class VisionState {
		public String userId = "";
		public int depth = 1;
		public int branch = 0;
		public int length = 0;
		/** Base64 bitfield of visited cells. */
		public String visitedBits = "";
		/** Base64 bitfield of mapped cells. */
		public String mappedBits = "";
		/** Currently lit cells (heroFOV). */
		public int[] fov = new int[0];
		public long seq = 0L;
	}

	public static class TombstoneState {
		public String userId = "";
		public String username = "";
		public String heroClass = "WARRIOR";
		public int depth = 1;
		public int branch = 0;
		public int pos = 0;
		public String cause = "";
	}

	public static class WipeEvent {
		public String sessionId = "";
		public int hostDepth = 1;
		public String hostCause = "Unknown";
		public int victims = 0;
		public String victimNames = "";
		public long timestampMs = 0L;
	}

	public static class ChatCommandPayload {
		public String command;
		public String username;
		public String monster;
		public int amount;
		public String slot;
		public int tier = -1;
		public long rngSeed;
		public String rolledClass;
		public String secondaryClass;
		public boolean positiveOnly;
		public String bundleJson;
	}

	public static class WireMessage {
		public String type;
		public int protocolVersion = PROTOCOL_VERSION;
		public String sessionId;
		public String modVersion;
		public String userId;
		public String username;
		public String heroClass;
		public int heroLvl = 1;
		public int armorTier;
		public int depth;
		public int branch;
		public int pos;
		public boolean facingLeft;
		public float hpPct;
		public String action;
		public String cause;
		public String error;
		public long durationMs;
		public int victims;
		public String victimNames;
		public int activePlayers;
		public SessionInfo session;
		public GhostState hostGhost;
		public List<GhostState> ghosts = new ArrayList<>();
		public List<TombstoneState> tombstones = new ArrayList<>();
		public Map<Integer, Integer> depthCounts = new LinkedHashMap<>();

		// Stream command deck, account linking & milestone rewards
		public String clientToken;
		public String rawCommand;
		public String requestId;
		public String linkCode;
		public int linkExpiresSec;
		public boolean commandOk;
		public String message;
		public boolean fromHost;
		public int pointsBalance;
		public int pointsAwarded;
		public String rewardKind;
		public int killExp;
		public boolean catchup;
		public boolean amuletObtained;
		public boolean ascending;
		public int highestAscent;
		public StreamEconomyState economy;
		public ChatCommandPayload chatCommand;
		/** Several chat mirrors packed into one frame during a burst. */
		public List<ChatCommandPayload> chatCommands;

		/** Spirit Cam: full vision snapshot host → spectators. */
		public VisionState vision;
		/** Spirit Cam: spectator → host, who they want to watch ({@code host} or a userId). */
		public String watchUserId;
		/** Spirit Cam: racer → host chunk. */
		public boolean visionReset;
		public String visitedBits;
		public String mappedBits;
		public int[] fov;
		public int length;

		/** Pre-run voting lobby snapshot and client vote/ready updates. */
		public LobbyState lobby;
		public boolean ready;
		public int modeForMask;
		public int modeAgainstMask;
		public int challengeForMask;
		public int challengeAgainstMask;
		public int modifierForMask;
		public int modifierAgainstMask;
	}

	/**
	 * Enforces regex {@code ^[a-zA-Z0-9_ ]{3,16}$}, blocks host impersonation,
	 * and censors blocklisted substrings to {@code Adventurer_<suffix>}.
	 */
	public static String sanitizeUsername(String raw, String fallbackSuffix) {
		String suffix = (fallbackSuffix == null || fallbackSuffix.isEmpty()) ? "01" : fallbackSuffix;
		if (suffix.length() > 4) suffix = suffix.substring(0, 4);
		String fallback = "Adventurer_" + suffix;

		if (raw == null) return fallback;
		String trimmed = raw.trim().replaceAll("\\s+", " ");
		if (!USERNAME_PATTERN.matcher(trimmed).matches()) {
			return fallback;
		}
		String lower = trimmed.toLowerCase(Locale.ROOT);
		String collapsed = lower.replace(" ", "").replace("_", "");
		for (String reserved : RESERVED_HOST_NAMES) {
			if (collapsed.equals(reserved) || lower.equals(reserved)) {
				return fallback;
			}
		}
		for (String bad : NAME_BLOCKLIST) {
			String badCollapsed = bad.replace(" ", "");
			if (lower.contains(bad) || collapsed.contains(badCollapsed)) {
				return fallback;
			}
		}
		return trimmed;
	}

	/** Room-code alphabet shared with relay/playalong_relay.py. No 0/O/1/I. */
	public static final String RELAY_ROOM_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

	public static URI buildWebSocketUri(String address) {
		String addr = (address == null || address.trim().isEmpty())
				? SPDSettings.playAlongAddress()
				: address.trim();
		if (addr.startsWith("ws://") || addr.startsWith("wss://")) {
			return URI.create(addr);
		}
		if (!addr.contains(":")) {
			addr = addr + ":" + SPDSettings.DEFAULT_PLAY_ALONG_PORT;
		}
		return URI.create("ws://" + addr);
	}

	/** Custom public room slug shared with relay/playalong_relay.py. */
	private static final java.util.regex.Pattern PUBLIC_ROOM_NAME =
			java.util.regex.Pattern.compile("^[a-z][a-z0-9_-]{2,23}$");

	/**
	 * Parse a join field: room code, public name, default reserved room, or a full
	 * {@code ws(s)://…/join/…} URL. Empty when the text is not a join target.
	 */
	public static String parseJoinInput(String raw) {
		if (raw == null) return "";
		String s = raw.trim().replace(" ", "");
		if (s.isEmpty()) return "";
		String lowerFull = s.toLowerCase(Locale.ROOT);
		int mark = lowerFull.indexOf("/join/");
		if (mark >= 0) {
			s = s.substring(mark + "/join/".length());
			int cut = s.indexOf('?');
			if (cut >= 0) s = s.substring(0, cut);
			cut = s.indexOf('#');
			if (cut >= 0) s = s.substring(0, cut);
			cut = s.indexOf('/');
			if (cut >= 0) s = s.substring(0, cut);
		}
		if (s.isEmpty()) return "";
		String defRoom = SPDSettings.playAlongDefaultRoom();
		if (!defRoom.isEmpty() && s.equalsIgnoreCase(defRoom)) {
			return defRoom;
		}
		String lower = s.toLowerCase(Locale.ROOT);
		if (isPublicRoomName(lower)) {
			return lower;
		}
		String code = s.replace("-", "").toUpperCase(Locale.ROOT);
		if (isPrivateRoomCode(code)) {
			return code;
		}
		return "";
	}

	/** Default reserved room, a public name, or a 4–5 character room code. */
	public static String normalizeRoomCode(String raw) {
		return parseJoinInput(raw);
	}

	public static boolean isReservedRoom(String room) {
		String defRoom = SPDSettings.playAlongDefaultRoom();
		return room != null && !defRoom.isEmpty() && room.equalsIgnoreCase(defRoom);
	}

	public static boolean isPrivateRoomCode(String room) {
		if (room == null) return false;
		String s = room.trim().toUpperCase(Locale.ROOT);
		if (s.length() < 4 || s.length() > 5) return false;
		for (int i = 0; i < s.length(); i++) {
			if (RELAY_ROOM_ALPHABET.indexOf(s.charAt(i)) < 0) return false;
		}
		return true;
	}

	/** Custom public slug (not the reserved default room / blocked lookalikes). */
	public static boolean isPublicRoomName(String room) {
		if (room == null) return false;
		String s = room.trim().toLowerCase(Locale.ROOT);
		if (isReservedRoom(s)) return false;
		if (isBlockedPublicRoomName(s)) return false;
		return PUBLIC_ROOM_NAME.matcher(s).matches();
	}

	/** Matches relay blocked public slugs. */
	public static boolean isBlockedPublicRoomName(String room) {
		if (room == null || room.isEmpty()) return true;
		String lower = room.trim().toLowerCase(Locale.ROOT);
		String collapsed = lower.replaceAll("[^a-z0-9]", "");
		for (String reserved : RESERVED_HOST_NAMES) {
			if (lower.equals(reserved) || collapsed.equals(reserved.replace("_", ""))) {
				return true;
			}
		}
		return false;
	}

	/**
	 * True when {@code room} is a valid public slug whose collapsed form matches
	 * or contains the configured default reserved room (e.g. {@code dalton_lobby}).
	 * Hosting these requires the reserved stream secret on the relay.
	 */
	public static boolean isReservedRoomLookalike(String room) {
		if (room == null || room.trim().isEmpty()) return false;
		String s = room.trim().toLowerCase(Locale.ROOT);
		if (isReservedRoom(s) || isBlockedPublicRoomName(s) || !PUBLIC_ROOM_NAME.matcher(s).matches()) {
			return false;
		}
		String defRoom = SPDSettings.playAlongDefaultRoom();
		if (defRoom == null || defRoom.isEmpty() || isBlockedPublicRoomName(defRoom)) return false;
		String reservedCollapsed = defRoom.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
		String collapsed = s.replaceAll("[^a-z0-9]", "");
		return !reservedCollapsed.isEmpty()
				&& (collapsed.equals(reservedCollapsed)
				|| (reservedCollapsed.length() >= 4 && collapsed.contains(reservedCollapsed)));
	}

	/**
	 * True when {@code room} can be hosted as a community voting lobby public slug.
	 * Exact reserved room and generic blocked slugs are never allowed; reserved
	 * lookalikes (e.g. {@code dalton_lobby}) require {@code hasHostSecret}.
	 */
	public static boolean isAllowedPublicLobbyName(String room, boolean hasHostSecret) {
		if (room == null) return false;
		String s = room.trim().toLowerCase(Locale.ROOT);
		if (s.isEmpty() || isReservedRoom(s) || isBlockedPublicRoomName(s)
				|| !PUBLIC_ROOM_NAME.matcher(s).matches()) {
			return false;
		}
		if (isReservedRoomLookalike(s)) {
			return hasHostSecret;
		}
		return true;
	}

	/** True when a lobby row matches this client's protocol / game version. */
	public static boolean roomListingCompatible(RoomListing room, String localVersion) {
		if (room == null) return false;
		if (room.protocolVersion > 0 && room.protocolVersion != PROTOCOL_VERSION) {
			return false;
		}
		if (room.version != null && !room.version.isEmpty()
				&& localVersion != null && !localVersion.isEmpty()
				&& !room.version.equals(localVersion)) {
			return false;
		}
		return true;
	}

	/** Reserved or custom public name — not a private random code. */
	public static boolean isPublicJoinTarget(String room) {
		return isReservedRoom(room) || isPublicRoomName(room);
	}

	/**
	 * Normalize a host-configured public room name. Empty when invalid.
	 * Accepts the configured default reserved room or a custom slug.
	 */
	public static String normalizeHostRoomName(String raw) {
		if (raw == null) return "";
		String s = raw.trim().toLowerCase(Locale.ROOT);
		if (s.isEmpty()) return "";
		String defRoom = SPDSettings.playAlongDefaultRoom();
		if (!defRoom.isEmpty() && s.equalsIgnoreCase(defRoom)) {
			return defRoom;
		}
		return isPublicRoomName(s) ? s : "";
	}

	public static String relayBase() {
		String base = SPDSettings.playAlongRelayUrl();
		while (base.endsWith("/")) {
			base = base.substring(0, base.length() - 1);
		}
		return base;
	}

	/** Public drop-in URL for the configured default stream room. */
	public static String defaultStreamJoinAddress() {
		return relayJoinAddress(SPDSettings.playAlongDefaultRoom());
	}

	/**
	 * HTTP URL for {@code GET /rooms}. Converts {@code wss://} → {@code https://}
	 * and {@code ws://} → {@code http://}.
	 */
	public static String relayRoomsUrl() {
		String base = relayBase();
		if (base.startsWith("wss://")) {
			base = "https://" + base.substring("wss://".length());
		} else if (base.startsWith("ws://")) {
			base = "http://" + base.substring("ws://".length());
		}
		return base + "/rooms";
	}

	public static String relayJoinAddress(String room) {
		return relayBase() + "/join/" + room;
	}

	/** {@code null} asks the relay for a random room code. */
	public static String relayHostAddress(String reservedRoomOrNull) {
		if (reservedRoomOrNull == null || reservedRoomOrNull.isEmpty()) {
			return relayBase() + "/host";
		}
		return relayBase() + "/host/" + reservedRoomOrNull;
	}

	/** Shared inbound frame cap for every Play Along socket. */
	public static Draft_6455 websocketDraft() {
		return new Draft_6455(Collections.<IExtension>emptyList(), MAX_WEBSOCKET_FRAME_BYTES);
	}

	public static CloseCopy closeCopy(boolean everOpened, boolean permanent) {
		if (!everOpened) {
			return permanent ? CloseCopy.NETWORK_LOST : CloseCopy.NETWORK_BLOCKED;
		}
		return permanent ? CloseCopy.DESYNC_FINAL : CloseCopy.DESYNC;
	}

	/** {@code ": reason"} or empty. Newlines stripped, length capped. */
	public static String closeSuffix(String reason) {
		if (reason == null) return "";
		String s = reason.replace('\n', ' ').replace('\r', ' ').trim();
		if (s.length() > 80) s = s.substring(0, 80).trim();
		if (s.isEmpty()) return "";
		return ": " + s;
	}

	public static <T> List<T> tail(List<T> items, int max) {
		if (items == null || items.isEmpty() || max <= 0) return new ArrayList<>();
		if (items.size() <= max) return new ArrayList<>(items);
		return new ArrayList<>(items.subList(items.size() - max, items.size()));
	}

	/**
	 * Pull a chat batch off {@code queue}. The JSON we would send is kept at
	 * or under {@code maxChars} unless a single command is already larger.
	 */
	public static List<ChatCommandPayload> takeChatBatch(ArrayDeque<ChatCommandPayload> queue,
	                                                     String sessionId, int maxCount, int maxChars) {
		List<ChatCommandPayload> batch = new ArrayList<>();
		if (queue == null || maxCount <= 0) return batch;
		while (!queue.isEmpty() && batch.size() < maxCount) {
			batch.add(queue.peekFirst());
			if (batch.size() > 1 && chatBatchJson(sessionId, batch).length() > maxChars) {
				batch.remove(batch.size() - 1);
				break;
			}
			queue.removeFirst();
			if (chatBatchJson(sessionId, batch).length() > maxChars) break;
		}
		return batch;
	}

	public static String chatBatchJson(String sessionId, List<ChatCommandPayload> batch) {
		WireMessage msg = new WireMessage();
		msg.type = "chat_command_batch";
		msg.sessionId = sessionId == null ? "" : sessionId;
		msg.chatCommands = batch;
		return GSON.toJson(msg);
	}

	/**
	 * Serialize a world snapshot, dropping oldest tombstones and then extra
	 * ghosts until it fits {@link #MAX_HOST_FRAME_CHARS}. Null when even a
	 * minimal snapshot does not fit — the caller skips the send.
	 */
	public static String fitWorldStateJson(WireMessage world) {
		if (world == null) return null;
		if (world.tombstones != null && world.tombstones.size() > MAX_WIRE_TOMBSTONES) {
			world.tombstones = tail(world.tombstones, MAX_WIRE_TOMBSTONES);
		}
		String json = GSON.toJson(world);
		while (json.length() > MAX_HOST_FRAME_CHARS
				&& world.tombstones != null && !world.tombstones.isEmpty()) {
			world.tombstones.remove(0);
			json = GSON.toJson(world);
		}
		while (json.length() > MAX_HOST_FRAME_CHARS
				&& world.ghosts != null && world.ghosts.size() > 1) {
			world.ghosts.remove(world.ghosts.size() - 1);
			json = GSON.toJson(world);
		}
		if (json.length() > MAX_HOST_FRAME_CHARS) return null;
		return json;
	}

	/**
	 * Serialize a lobby state snapshot, dropping tail non-host players until it fits
	 * {@link #MAX_HOST_FRAME_CHARS}. Returns {@code null} if {@code msg == null} or even
	 * a minimal snapshot exceeds {@link #MAX_HOST_FRAME_CHARS}.
	 */
	public static String fitLobbyStateJson(WireMessage msg) {
		if (msg == null) return null;
		String json = GSON.toJson(msg);
		while (json.length() > MAX_HOST_FRAME_CHARS
				&& msg.lobby != null && msg.lobby.players != null) {
			int dropIndex = -1;
			for (int i = msg.lobby.players.size() - 1; i >= 0; i--) {
				LobbyPlayerState p = msg.lobby.players.get(i);
				if (p == null || !p.isHost) {
					dropIndex = i;
					break;
				}
			}
			if (dropIndex < 0) break;
			msg.lobby.players.remove(dropIndex);
			json = GSON.toJson(msg);
		}
		if (json.length() > MAX_HOST_FRAME_CHARS) return null;
		return json;
	}
}
