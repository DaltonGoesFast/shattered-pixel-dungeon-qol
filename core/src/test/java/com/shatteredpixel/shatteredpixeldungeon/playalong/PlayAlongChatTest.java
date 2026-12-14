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

import com.badlogic.gdx.Input;
import com.shatteredpixel.shatteredpixeldungeon.SPDAction;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.GhostState;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.SessionInfo;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.TombstoneState;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.WireMessage;
import com.shatteredpixel.shatteredpixeldungeon.utils.GLog;
import com.shatteredpixel.shatteredpixeldungeon.utils.StreamingEvents;
import com.watabou.input.GameAction;
import com.watabou.utils.Bundle;
import com.watabou.utils.Signal;

import org.junit.Test;

import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class PlayAlongChatTest {

	@Test
	public void sanitizeMessageNormalizesWhitespaceAndLength() {
		assertEquals("", PlayAlongChat.sanitizeMessage(null));
		assertEquals("", PlayAlongChat.sanitizeMessage("   \r\n\t\u0007  "));
		assertEquals("hello world!", PlayAlongChat.sanitizeMessage("  hello\r\n\tworld!\u0001  "));

		StringBuilder longInput = new StringBuilder();
		for (int i = 0; i < 220; i++) {
			longInput.append((char) ('a' + (i % 26)));
		}
		String sanitized = PlayAlongChat.sanitizeMessage(longInput.toString());
		assertEquals(PlayAlongChat.MAX_MESSAGE_LENGTH, sanitized.length());
		assertEquals(longInput.substring(0, PlayAlongChat.MAX_MESSAGE_LENGTH), sanitized);
	}

	@Test
	public void formatForLogFormatsHostRacerAndFallbacks() {
		assertEquals("[Chat] * HostUser: gg everyone",
				PlayAlongChat.formatForLog("HostUser", true, "  gg\neveryone  "));
		assertEquals("[Chat] Racer1: watch out",
				PlayAlongChat.formatForLog("Racer1", false, "watch out"));
		assertEquals("[Chat] * Host: hi",
				PlayAlongChat.formatForLog(" \t ", true, "hi"));
		assertEquals("[Chat] Player: hi",
				PlayAlongChat.formatForLog(null, false, "hi"));
		assertEquals("", PlayAlongChat.formatForLog("Racer1", false, "   \n "));
	}

	@Test
	public void cooldownEnforcesTwoSecondWindow() {
		assertTrue(PlayAlongChat.allowSend(0L, 1000L));
		assertEquals(0L, PlayAlongChat.cooldownRemainingMs(0L, 1000L));

		assertFalse(PlayAlongChat.allowSend(1000L, 1000L));
		assertEquals(2000L, PlayAlongChat.cooldownRemainingMs(1000L, 1000L));

		assertFalse(PlayAlongChat.allowSend(1000L, 2999L));
		assertEquals(1L, PlayAlongChat.cooldownRemainingMs(1000L, 2999L));

		assertTrue(PlayAlongChat.allowSend(1000L, 3000L));
		assertEquals(0L, PlayAlongChat.cooldownRemainingMs(1000L, 3000L));
	}

	@Test
	public void defaultEnabledDiffersForStreamVsCommunityRooms() {
		assertTrue(PlayAlongChat.defaultEnabledForRoom(false));
		assertFalse(PlayAlongChat.defaultEnabledForRoom(true));
	}

	@Test
	public void streamRoomForChatChecksLiveRoomAndRelayFlag() {
		PlayAlongConfig.ignoreRuntimeFilesForTest = true;
		try {
			// Live relay room code overrides saved relay settings.
			assertFalse(PlayAlongChat.isStreamRoomForChat(true, "K7MQ", "dalton"));
			assertFalse(PlayAlongChat.isStreamRoomForChat(true, "freddy", "dalton"));
			assertTrue(PlayAlongChat.isStreamRoomForChat(true, "dalton", null));
			assertTrue(PlayAlongChat.isStreamRoomForChat(false, "dalton", null));

			// Direct hosting (relay off, no live room code) is never treated as the stream room.
			assertFalse(PlayAlongChat.isStreamRoomForChat(false, null, "dalton"));
			assertFalse(PlayAlongChat.isStreamRoomForChat(false, "", "dalton"));

			// Before a relay room code arrives, configured reserved room counts only when relay is enabled.
			assertTrue(PlayAlongChat.isStreamRoomForChat(true, null, "dalton"));
			assertFalse(PlayAlongChat.isStreamRoomForChat(true, null, null));
			assertFalse(PlayAlongChat.isStreamRoomForChat(true, null, "freddy"));
		} finally {
			PlayAlongConfig.ignoreRuntimeFilesForTest = false;
		}
	}

	@Test
	public void mergeBindingsPreservesCustomBindingOnTAndDefaultsOtherwise() {
		Bundle firstWithCustomT = new Bundle();
		firstWithCustomT.put(SPDAction.EXAMINE.name(), Input.Keys.T);
		LinkedHashMap<Integer, GameAction> customMerged = SPDAction.mergeBindings(
				firstWithCustomT, new Bundle(), new Bundle(), SPDAction.getDefaults(), false);
		assertEquals(SPDAction.EXAMINE, customMerged.get(Input.Keys.T));

		LinkedHashMap<Integer, GameAction> defaultMerged = SPDAction.mergeBindings(
				new Bundle(), new Bundle(), new Bundle(), SPDAction.getDefaults(), false);
		assertEquals(SPDAction.PLAY_ALONG_CHAT, defaultMerged.get(Input.Keys.T));
	}

	@Test
	public void glogChatDispatchesWithoutStreamingEvents() {
		StreamingEvents.drainLogs();
		List<String> received = new ArrayList<>();
		Signal.Listener<String> listener = text -> {
			received.add(text);
			return false;
		};
		GLog.update.add(listener);
		try {
			GLog.chat("[Chat] Alice: hi");
			assertEquals(1, received.size());
			assertEquals(GLog.CHAT + "[Chat] Alice: hi", received.get(0));
			assertTrue(StreamingEvents.drainLogs().isEmpty());
		} finally {
			GLog.update.remove(listener);
			StreamingEvents.drainLogs();
		}
	}

	@Test
	public void maxLengthChatWireFrameFitsProtocolCaps() {
		StringBuilder text = new StringBuilder();
		for (int i = 0; i < PlayAlongChat.MAX_MESSAGE_LENGTH; i++) {
			text.append('x');
		}
		WireMessage msg = new WireMessage();
		msg.type = "room_chat";
		msg.sessionId = "01234567-89ab-cdef-0123-456789abcdef";
		msg.userId = "01234567-89ab-cdef-0123-456789abcdef";
		msg.username = "Adventurer_1234";
		msg.fromHost = true;
		msg.message = text.toString();

		String json = PlayAlongProtocol.GSON.toJson(msg);
		assertTrue("room_chat json length " + json.length(),
				json.length() <= PlayAlongProtocol.MAX_PACKET_LENGTH);
		assertTrue(json.length() <= PlayAlongProtocol.MAX_HOST_FRAME_CHARS);
	}

	@Test
	public void loopbackServerRelaysChatForRacersSpectatorsAndHostWithRateLimitAndToggle() throws Exception {
		int port;
		try (ServerSocket ss = new ServerSocket(0)) {
			port = ss.getLocalPort();
		}

		BlockingQueue<String> hostReceived = new LinkedBlockingQueue<>();
		PlayAlongServer server = new PlayAlongServer("127.0.0.1", port, new PlayAlongServer.HostCallbacks() {
			@Override
			public void onWorldStateUpdated(List<GhostState> ghosts, List<TombstoneState> tombstones, int aliveCount) {}

			@Override
			public void onChatterDied(String username, int depth, String cause) {}

			@Override
			public void onChatterWon(String username, long durationMs) {}

			@Override
			public void onChatterBossSlain(String username, int depth, int awardedPts) {}

			@Override
			public void onRoomChatReceived(String username, boolean fromHost, String message) {
				hostReceived.add((fromHost ? "*" : "") + username + ":" + message);
			}
		});

		BlockingQueue<WireMessage> aliceChats = new LinkedBlockingQueue<>();
		BlockingQueue<WireMessage> bobChats = new LinkedBlockingQueue<>();
		BlockingQueue<WireMessage> aliceStates = new LinkedBlockingQueue<>();
		CountDownLatch aliceJoined = new CountDownLatch(1);
		CountDownLatch bobJoined = new CountDownLatch(1);
		CountDownLatch bobDiedNotice = new CountDownLatch(1);

		PlayAlongClient alice = new PlayAlongClient(new RecordingClientListener(aliceJoined, bobDiedNotice, aliceChats, aliceStates));
		PlayAlongClient bob = new PlayAlongClient(new RecordingClientListener(bobJoined, null, bobChats, new LinkedBlockingQueue<>()));

		try {
			server.start();
			Thread.sleep(150);

			SessionInfo session = new SessionInfo();
			session.active = true;
			session.sessionId = "chat-test-session";
			session.version = "";
			session.hostDisplayName = "HostPlayer";
			session.textChatEnabled = true;

			GhostState hostGhost = new GhostState();
			hostGhost.userId = PlayAlongVision.HOST_USER_ID;
			hostGhost.username = "HostPlayer";
			hostGhost.isHost = true;
			server.startSession(session, hostGhost);

			String addr = "127.0.0.1:" + port;
			alice.connect(addr, "user-alice", "Alice", "", "WARRIOR", 1, "", session.sessionId, 1, 0, 10, false);
			bob.connect(addr, "user-bob", "BobSpec", "", "MAGE", 1, "", session.sessionId, 1, 0, 12, false);

			assertTrue("Alice should join", aliceJoined.await(5, TimeUnit.SECONDS));
			assertTrue("Bob should join", bobJoined.await(5, TimeUnit.SECONDS));

			// Transition Bob into dead/spectator state on the server.
			WireMessage died = new WireMessage();
			died.type = "player_died";
			died.depth = 1;
			died.branch = 0;
			died.pos = 12;
			died.cause = "Rat";
			bob.send(died);
			assertTrue("Bob should become dead/spectator", bobDiedNotice.await(5, TimeUnit.SECONDS));

			// Living racer sends a message with spoofed username and fromHost=true; server must overwrite both.
			WireMessage spoofed = new WireMessage();
			spoofed.type = "room_chat";
			spoofed.username = "HostPlayer";
			spoofed.fromHost = true;
			spoofed.message = "  hello\nfrom alice  ";
			alice.send(spoofed);

			// Immediate second message from Alice within 2s cooldown must be dropped by server.
			WireMessage spam = new WireMessage();
			spam.type = "room_chat";
			spam.message = "spam burst";
			alice.send(spam);

			WireMessage aliceGot = aliceChats.poll(5, TimeUnit.SECONDS);
			WireMessage bobGot = bobChats.poll(5, TimeUnit.SECONDS);
			String hostGot = hostReceived.poll(5, TimeUnit.SECONDS);
			assertNotNull(aliceGot);
			assertNotNull(bobGot);
			assertEquals("Alice", aliceGot.username);
			assertFalse(aliceGot.fromHost);
			assertEquals("hello from alice", aliceGot.message);
			assertEquals("Alice", bobGot.username);
			assertEquals("hello from alice", bobGot.message);
			assertEquals("Alice:hello from alice", hostGot);

			// Spectator Bob can also send chat.
			WireMessage specMsg = new WireMessage();
			specMsg.type = "room_chat";
			specMsg.message = "spectator cheer";
			bob.send(specMsg);

			WireMessage aliceSawSpec = aliceChats.poll(5, TimeUnit.SECONDS);
			WireMessage bobSawSpec = bobChats.poll(5, TimeUnit.SECONDS);
			String hostSawSpec = hostReceived.poll(5, TimeUnit.SECONDS);
			assertNotNull(aliceSawSpec);
			assertNotNull(bobSawSpec);
			assertEquals("BobSpec", aliceSawSpec.username);
			assertFalse(aliceSawSpec.fromHost);
			assertEquals("spectator cheer", aliceSawSpec.message);
			assertEquals("BobSpec:spectator cheer", hostSawSpec);

			// Spam burst from Alice should not have arrived.
			assertNull(aliceChats.poll(250, TimeUnit.MILLISECONDS));

			// Host sends chat.
			assertTrue(server.broadcastHostChat("HostPlayer", "glhf!"));
			assertFalse(server.broadcastHostChat("HostPlayer", "too fast"));
			WireMessage aliceSawHost = aliceChats.poll(5, TimeUnit.SECONDS);
			String hostSawSelf = hostReceived.poll(5, TimeUnit.SECONDS);
			assertNotNull(aliceSawHost);
			assertEquals("HostPlayer", aliceSawHost.username);
			assertTrue(aliceSawHost.fromHost);
			assertEquals("glhf!", aliceSawHost.message);
			assertEquals("*HostPlayer:glhf!", hostSawSelf);

			// Host disables text chat; clients receive chat_state and subsequent client chat is dropped.
			server.setTextChatEnabled(false);
			WireMessage stateOff = aliceStates.poll(5, TimeUnit.SECONDS);
			assertNotNull(stateOff);
			assertNotNull(stateOff.session);
			assertFalse(stateOff.session.textChatEnabled);

			Thread.sleep(2100);
			WireMessage whileOff = new WireMessage();
			whileOff.type = "room_chat";
			whileOff.message = "should be dropped";
			alice.send(whileOff);
			assertNull(aliceChats.poll(300, TimeUnit.MILLISECONDS));
			assertNull(hostReceived.poll(100, TimeUnit.MILLISECONDS));
		} finally {
			alice.close();
			bob.close();
			server.stopServer();
		}
	}

	private static final class RecordingClientListener implements PlayAlongClient.ClientListener {
		private final CountDownLatch joined;
		private final CountDownLatch diedNotice;
		private final BlockingQueue<WireMessage> chats;
		private final BlockingQueue<WireMessage> states;

		RecordingClientListener(CountDownLatch joined, CountDownLatch diedNotice,
		                        BlockingQueue<WireMessage> chats, BlockingQueue<WireMessage> states) {
			this.joined = joined;
			this.diedNotice = diedNotice;
			this.chats = chats;
			this.states = states;
		}

		@Override public void onJoinAck(WireMessage msg) { joined.countDown(); }
		@Override public void onJoinError(String error) {}
		@Override public void onWorldState(WireMessage msg) {}
		@Override public void onVisionState(WireMessage msg) {}
		@Override public void onSessionChanged(SessionInfo session) {}
		@Override public void onHostAnkhPopped(WireMessage msg) {}
		@Override public void onHostDied(WireMessage msg) {}
		@Override public void onPlayerDiedNotice(WireMessage msg) { if (diedNotice != null) diedNotice.countDown(); }
		@Override public void onPlayerWonNotice(WireMessage msg) {}
		@Override public void onMilestoneRewardNotice(WireMessage msg) {}
		@Override public void onKillExpRewardNotice(WireMessage msg) {}
		@Override public void onStreamMessage(WireMessage msg) {}
		@Override public void onChatCommand(WireMessage msg) {}
		@Override public void onShatterCast(WireMessage msg) {}
		@Override public void onShatterState(WireMessage msg) {}
		@Override public void onRoomChat(WireMessage msg) { chats.add(msg); }
		@Override public void onChatState(WireMessage msg) { states.add(msg); }
		@Override public void onConnectionLost(boolean permanentlyFailed, int closeCode, String closeReason, boolean everOpened) {}
	}
}
