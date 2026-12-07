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

import com.shatteredpixel.shatteredpixeldungeon.Challenges;
import com.shatteredpixel.shatteredpixeldungeon.Modifiers;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.GhostState;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.LobbyPlayerState;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.LobbyState;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.SessionInfo;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.TombstoneState;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.WireMessage;

import org.junit.After;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class PlayAlongLobbyServerTest {

	private PlayAlongServer server;
	private final List<PlayAlongClient> clients = new ArrayList<>();

	@After
	public void tearDown() {
		for (PlayAlongClient c : clients) {
			if (c != null) {
				try {
					c.close();
				} catch (Exception ignored) {
				}
			}
		}
		clients.clear();
		if (server != null) {
			try {
				server.stopServer();
			} catch (Exception ignored) {
			}
			server = null;
		}
	}

	private interface Condition {
		boolean met();
	}

	private static void awaitCondition(Condition cond, long timeoutMs, String desc) throws Exception {
		long deadline = System.currentTimeMillis() + timeoutMs;
		while (System.currentTimeMillis() < deadline) {
			if (cond.met()) return;
			Thread.sleep(25);
		}
		assertTrue("Timed out waiting for: " + desc, cond.met());
	}

	private static LobbyPlayerState findPlayer(LobbyState state, String userId) {
		if (state == null || state.players == null) return null;
		for (LobbyPlayerState p : state.players) {
			if (p != null && userId.equals(p.userId)) return p;
		}
		return null;
	}

	private static class TestClientAdapter implements PlayAlongClient.ClientListener {
		final CountDownLatch joinAckLatch = new CountDownLatch(1);
		final CountDownLatch lobbyStartLatch = new CountDownLatch(1);
		final AtomicReference<LobbyState> latestLobby = new AtomicReference<>();
		final AtomicReference<SessionInfo> launchedSession = new AtomicReference<>();
		final AtomicReference<SessionInfo> changedSession = new AtomicReference<>();
		final CountDownLatch sessionChangedLatch = new CountDownLatch(1);
		final AtomicReference<String> joinError = new AtomicReference<>();

		@Override
		public void onJoinAck(WireMessage msg) {
			joinAckLatch.countDown();
		}

		@Override
		public void onJoinError(String error) {
			joinError.set(error);
		}

		@Override
		public void onLobbyState(WireMessage msg) {
			if (msg != null && msg.lobby != null) {
				latestLobby.set(msg.lobby);
			}
		}

		@Override
		public void onLobbyStart(WireMessage msg) {
			if (msg != null && msg.session != null) {
				launchedSession.set(msg.session);
			}
			lobbyStartLatch.countDown();
		}

		@Override public void onWorldState(WireMessage msg) {}
		@Override public void onVisionState(WireMessage msg) {}
		@Override public void onSessionChanged(SessionInfo session) {
			changedSession.set(session);
			sessionChangedLatch.countDown();
		}
		@Override public void onHostAnkhPopped(WireMessage msg) {}
		@Override public void onHostDied(WireMessage msg) {}
		final CountDownLatch returnToLobbyLatch = new CountDownLatch(1);
		@Override public void onReturnToLobby(WireMessage msg) {
			returnToLobbyLatch.countDown();
		}
		@Override public void onPlayerDiedNotice(WireMessage msg) {}
		@Override public void onPlayerWonNotice(WireMessage msg) {}
		@Override public void onMilestoneRewardNotice(WireMessage msg) {}
		@Override public void onKillExpRewardNotice(WireMessage msg) {}
		@Override public void onStreamMessage(WireMessage msg) {}
		@Override public void onChatCommand(WireMessage msg) {}
		@Override public void onShatterCast(WireMessage msg) {}
		@Override public void onShatterState(WireMessage msg) {}
		@Override public void onConnectionLost(boolean permanentlyFailed, int closeCode, String closeReason, boolean everOpened) {}
	}

	@Test
	public void lobbyFlowVotingToggleAndLaunchHandoff() throws Exception {
		CountDownLatch serverStarted = new CountDownLatch(1);
		AtomicReference<LobbyState> hostLatestLobby = new AtomicReference<>();

		server = new PlayAlongServer("127.0.0.1", 0, new PlayAlongServer.HostCallbacks() {
			@Override public void onWorldStateUpdated(List<GhostState> ghosts, List<TombstoneState> tombstones, int aliveCount) {}
			@Override public void onChatterDied(String username, int depth, String cause) {}
			@Override public void onChatterWon(String username, long durationMs) {}
			@Override public void onChatterBossSlain(String username, int depth, int awardedPts) {}

			@Override
			public void onLobbyStateUpdated(LobbyState state) {
				hostLatestLobby.set(state);
			}
		}) {
			@Override
			public void onStart() {
				super.onStart();
				serverStarted.countDown();
			}
		};
		server.start();
		assertTrue("Server failed to start", serverStarted.await(5, TimeUnit.SECONDS));
		int port = server.getPort();
		assertTrue("Expected bound ephemeral port > 0", port > 0);
		String addr = "127.0.0.1:" + port;

		LobbyPlayerState hostInit = new LobbyPlayerState();
		hostInit.userId = PlayAlongVision.HOST_USER_ID;
		hostInit.username = "HostPlayer";
		hostInit.heroClass = "WARRIOR";
		hostInit.isHost = true;
		hostInit.ready = false;
		server.openLobby(hostInit, true, true);
		server.setLobbyRoomCode("ABCD");
		assertTrue(server.isLobbyOpen());

		// 1. status_ping reports open lobby
		CountDownLatch pingLatch = new CountDownLatch(1);
		AtomicReference<SessionInfo> pingRef = new AtomicReference<>();
		PlayAlongClient.pingStatus(addr, info -> {
			pingRef.set(info);
			pingLatch.countDown();
		});
		assertTrue("status_ping timed out", pingLatch.await(4, TimeUnit.SECONDS));
		SessionInfo pingInfo = pingRef.get();
		assertNotNull(pingInfo);
		assertTrue(pingInfo.lobbyOpen);
		assertTrue(pingInfo.serverOnline);
		assertFalse(pingInfo.active);
		assertEquals(1, pingInfo.activePlayers);

		// 2. Two clients join lobby
		TestClientAdapter l1 = new TestClientAdapter();
		TestClientAdapter l2 = new TestClientAdapter();
		PlayAlongClient c1 = new PlayAlongClient(l1);
		PlayAlongClient c2 = new PlayAlongClient(l2);
		clients.add(c1);
		clients.add(c2);

		c1.connectLobby(addr, "uid-1", "PlayerOne", "", "WARRIOR", "");
		c2.connectLobby(addr, "uid-2", "PlayerTwo", "", "HUNTRESS", "");

		assertTrue("Client 1 join_ack", l1.joinAckLatch.await(5, TimeUnit.SECONDS));
		assertTrue("Client 2 join_ack", l2.joinAckLatch.await(5, TimeUnit.SECONDS));

		awaitCondition(() -> {
			LobbyState s1 = l1.latestLobby.get();
			LobbyState s2 = l2.latestLobby.get();
			return s1 != null && s1.players.size() == 3
					&& s2 != null && s2.players.size() == 3;
		}, 4000, "both clients see 3 lobby players");

		// 3. lobby_update (hero + ready)
		c1.sendLobbyUpdate("MAGE", "MageOne", true);
		c2.sendLobbyUpdate("ROGUE", "RogueTwo", false);

		awaitCondition(() -> {
			LobbyPlayerState p1 = findPlayer(l2.latestLobby.get(), "uid-1");
			LobbyPlayerState p2 = findPlayer(l1.latestLobby.get(), "uid-2");
			return p1 != null && "MAGE".equals(p1.heroClass) && "MageOne".equals(p1.username) && p1.ready
					&& p2 != null && "ROGUE".equals(p2.heroClass) && "RogueTwo".equals(p2.username) && !p2.ready;
		}, 4000, "lobby_update propagated to peers");

		// 4. Tri-state lobby_vote
		c1.sendLobbyVote(
				PlayAlongLobbyVotes.MODE_SHATTER_BIT, 0,
				Challenges.NO_FOOD | Challenges.DARKNESS, 0,
				Modifiers.HONOR, 0);
		c2.sendLobbyVote(
				0, 0,
				0, Challenges.DARKNESS,
				0, Modifiers.HONOR);

		awaitCondition(() -> {
			LobbyState s = l1.latestLobby.get();
			return s != null
					&& s.winningShatter
					&& s.winningChallenges == Challenges.NO_FOOD
					&& s.winningModifiers == 0;
		}, 4000, "tri-state votes resolved on clients");

		// 5. Host toggles voting OFF then back ON
		server.updateHostLobby("HostPlayer", "WARRIOR", false,
				0, 0,
				Challenges.SWARM_INTELLIGENCE, 0,
				Modifiers.GLASS, 0);
		server.setLobbyVotingEnabled(false);

		awaitCondition(() -> {
			LobbyState s = l1.latestLobby.get();
			return s != null
					&& !s.votingEnabled
					&& !s.winningShatter
					&& s.winningChallenges == Challenges.SWARM_INTELLIGENCE
					&& s.winningModifiers == Modifiers.GLASS;
		}, 4000, "voting disabled follows host rules");

		server.setLobbyVotingEnabled(true);
		awaitCondition(() -> {
			LobbyState s = l2.latestLobby.get();
			return s != null
					&& s.votingEnabled
					&& s.winningShatter
					&& s.winningChallenges == (Challenges.NO_FOOD | Challenges.SWARM_INTELLIGENCE)
					&& s.winningModifiers == Modifiers.GLASS;
		}, 4000, "voting re-enabled resolves combined votes");

		// 6. beginSessionFromLobby -> lobby_start received by both clients
		SessionInfo launch = new SessionInfo();
		launch.active = true;
		launch.inDungeon = false;
		launch.sessionId = "lobby-launch-sid-123";
		launch.version = "";
		launch.seed = 987654321L;
		launch.challenges = Challenges.NO_FOOD | Challenges.SWARM_INTELLIGENCE;
		launch.modifiers = Modifiers.GLASS;
		launch.shatterEnabled = true;
		launch.hostClass = "WARRIOR";
		launch.hostDisplayName = "HostPlayer";
		launch.textChatEnabled = true;

		server.beginSessionFromLobby(launch);
		assertFalse(server.isLobbyOpen());

		assertTrue("c1 lobby_start", l1.lobbyStartLatch.await(4, TimeUnit.SECONDS));
		assertTrue("c2 lobby_start", l2.lobbyStartLatch.await(4, TimeUnit.SECONDS));

		SessionInfo s1 = l1.launchedSession.get();
		SessionInfo s2 = l2.launchedSession.get();
		assertNotNull(s1);
		assertNotNull(s2);
		assertEquals(launch.sessionId, s1.sessionId);
		assertEquals(launch.seed, s1.seed);
		assertEquals(launch.challenges, s1.challenges);
		assertEquals(launch.modifiers, s1.modifiers);
		assertEquals(launch.shatterEnabled, s1.shatterEnabled);

		assertEquals(launch.sessionId, s2.sessionId);
		assertEquals(launch.seed, s2.seed);
		assertEquals(launch.challenges, s2.challenges);
		assertEquals(launch.modifiers, s2.modifiers);
		assertEquals(launch.shatterEnabled, s2.shatterEnabled);

		// 7. Immediate post-start join succeeds with join_ack and attachHostToActiveSession keeps racers
		TestClientAdapter runListener1 = new TestClientAdapter();
		TestClientAdapter runListener2 = new TestClientAdapter();
		PlayAlongClient runClient1 = new PlayAlongClient(runListener1);
		PlayAlongClient runClient2 = new PlayAlongClient(runListener2);
		clients.add(runClient1);
		clients.add(runClient2);

		runClient1.connect(addr, "uid-1", "MageOne", "", "MAGE", 1, "", launch.sessionId, 1, 0, 10, false);
		runClient2.connect(addr, "uid-2", "RogueTwo", "", "ROGUE", 1, "", launch.sessionId, 1, 0, 12, false);

		assertTrue("post-start join_ack 1", runListener1.joinAckLatch.await(5, TimeUnit.SECONDS));
		assertTrue("post-start join_ack 2", runListener2.joinAckLatch.await(5, TimeUnit.SECONDS));

		GhostState hg = new GhostState();
		hg.userId = PlayAlongVision.HOST_USER_ID;
		hg.username = "HostPlayer";
		hg.heroClass = "WARRIOR";
		hg.depth = 1;
		hg.pos = 15;
		hg.isHost = true;
		server.attachHostToActiveSession(hg, 20, 20, "WARRIOR");

		assertEquals(2, server.countAliveClients());
	}

	@Test
	public void autoStartAbortsIfPlayerUnreadiesOrJoinsOrLeaves() throws Exception {
		CountDownLatch serverStarted = new CountDownLatch(1);
		AtomicReference<CountDownLatch> countdownLatchRef = new AtomicReference<>(new CountDownLatch(1));

		server = new PlayAlongServer("127.0.0.1", 0, new PlayAlongServer.HostCallbacks() {
			@Override public void onWorldStateUpdated(List<GhostState> ghosts, List<TombstoneState> tombstones, int aliveCount) {}
			@Override public void onChatterDied(String username, int depth, String cause) {}
			@Override public void onChatterWon(String username, long durationMs) {}
			@Override public void onChatterBossSlain(String username, int depth, int awardedPts) {}

			@Override
			public void onLobbyCountdownFinished() {
				CountDownLatch latch = countdownLatchRef.get();
				if (latch != null) latch.countDown();
			}
		}) {
			@Override
			public void onStart() {
				super.onStart();
				serverStarted.countDown();
			}
		};
		server.start();
		assertTrue("Server failed to start", serverStarted.await(5, TimeUnit.SECONDS));
		String addr = "127.0.0.1:" + server.getPort();

		LobbyPlayerState hostInit = new LobbyPlayerState();
		hostInit.userId = PlayAlongVision.HOST_USER_ID;
		hostInit.username = "HostPlayer";
		hostInit.heroClass = "WARRIOR";
		hostInit.isHost = true;
		hostInit.ready = true;
		server.openLobby(hostInit, true, true);
		server.updateHostLobby("HostPlayer", "WARRIOR", true,
				0, 0, Challenges.NO_FOOD, 0, Modifiers.HONOR, 0);

		TestClientAdapter l1 = new TestClientAdapter();
		PlayAlongClient c1 = new PlayAlongClient(l1);
		clients.add(c1);
		c1.connectLobby(addr, "uid-1", "PlayerOne", "", "WARRIOR", "");
		assertTrue("Client 1 join_ack", l1.joinAckLatch.await(5, TimeUnit.SECONDS));

		// Cannot auto-start while Client 1 is unready.
		SessionInfo aborted = new SessionInfo();
		aborted.active = true;
		aborted.sessionId = "aborted-1";
		aborted.seed = 111L;
		assertFalse(server.tryBeginSessionFromLobby(aborted, true));
		assertTrue(server.isLobbyOpen());

		// Ready Client 1 -> wait for 5s countdown to fire, then unready before host launches.
		c1.sendLobbyUpdate("WARRIOR", "PlayerOne", true);
		assertTrue("Countdown did not fire", countdownLatchRef.get().await(8, TimeUnit.SECONDS));

		c1.sendLobbyUpdate("WARRIOR", "PlayerOne", false);
		awaitCondition(() -> {
			LobbyPlayerState p1 = findPlayer(l1.latestLobby.get(), "uid-1");
			return p1 != null && !p1.ready;
		}, 4000, "Client 1 unready reflected");

		assertFalse("Auto-start must abort after unready", server.tryBeginSessionFromLobby(aborted, true));
		assertTrue(server.isLobbyOpen());
		assertEquals(1, l1.lobbyStartLatch.getCount());

		// Ready Client 1 again -> wait for countdown, then have a 3rd player join and leave.
		CountDownLatch secondCountdown = new CountDownLatch(1);
		countdownLatchRef.set(secondCountdown);
		c1.sendLobbyUpdate("WARRIOR", "PlayerOne", true);
		assertTrue("Second countdown did not fire", secondCountdown.await(8, TimeUnit.SECONDS));

		TestClientAdapter l2 = new TestClientAdapter();
		PlayAlongClient c2 = new PlayAlongClient(l2);
		clients.add(c2);
		c2.connectLobby(addr, "uid-2", "LateJoiner", "", "ROGUE", "");
		assertTrue("Client 2 join_ack", l2.joinAckLatch.await(5, TimeUnit.SECONDS));

		assertFalse("Auto-start must abort when new player joins", server.tryBeginSessionFromLobby(aborted, true));
		assertTrue(server.isLobbyOpen());

		// Even if Client 2 disconnects right away, departure resets fired state and requires fresh countdown.
		c2.close();
		awaitCondition(() -> {
			LobbyState s = l1.latestLobby.get();
			return s != null && s.players.size() == 2;
		}, 4000, "Client 2 departure reflected");
		assertFalse("Auto-start must abort after departure resets countdown", server.tryBeginSessionFromLobby(aborted, true));
		assertTrue(server.isLobbyOpen());

		// Host force-start (Start Run button) still launches even when not all are ready, resolving latest rules.
		c1.sendLobbyUpdate("WARRIOR", "PlayerOne", false);
		awaitCondition(() -> {
			LobbyPlayerState p1 = findPlayer(l1.latestLobby.get(), "uid-1");
			return p1 != null && !p1.ready;
		}, 4000, "Client 1 unready before force start");

		SessionInfo forced = new SessionInfo();
		forced.active = true;
		forced.sessionId = "forced-run-1";
		forced.seed = 222L;
		assertTrue("Host force-start must succeed", server.tryBeginSessionFromLobby(forced, false));
		assertFalse(server.isLobbyOpen());
		assertEquals(Challenges.NO_FOOD, forced.challenges);
		assertEquals(Modifiers.HONOR, forced.modifiers);
		assertTrue("Client 1 receives lobby_start", l1.lobbyStartLatch.await(4, TimeUnit.SECONDS));
	}

	@Test
	public void lateLobbyReconnectAfterRunStartsReceivesLobbyStart() throws Exception {
		CountDownLatch serverStarted = new CountDownLatch(1);
		server = new PlayAlongServer("127.0.0.1", 0, new PlayAlongServer.HostCallbacks() {
			@Override public void onWorldStateUpdated(List<GhostState> ghosts, List<TombstoneState> tombstones, int aliveCount) {}
			@Override public void onChatterDied(String username, int depth, String cause) {}
			@Override public void onChatterWon(String username, long durationMs) {}
			@Override public void onChatterBossSlain(String username, int depth, int awardedPts) {}
		}) {
			@Override
			public void onStart() {
				super.onStart();
				serverStarted.countDown();
			}
		};
		server.start();
		assertTrue("Server failed to start", serverStarted.await(5, TimeUnit.SECONDS));
		String addr = "127.0.0.1:" + server.getPort();

		LobbyPlayerState hostInit = new LobbyPlayerState();
		hostInit.userId = PlayAlongVision.HOST_USER_ID;
		hostInit.username = "HostPlayer";
		hostInit.heroClass = "WARRIOR";
		hostInit.isHost = true;
		server.openLobby(hostInit, true, true);
		server.updateHostLobby("HostPlayer", "WARRIOR", false,
				PlayAlongLobbyVotes.MODE_SHATTER_BIT, 0,
				Challenges.DARKNESS, 0,
				Modifiers.GLASS, 0);

		SessionInfo launch = new SessionInfo();
		launch.active = true;
		launch.inDungeon = false;
		launch.sessionId = "active-run-sid";
		launch.version = "";
		launch.seed = 555666777L;
		launch.hostClass = "WARRIOR";
		launch.hostDisplayName = "HostPlayer";
		assertTrue(server.tryBeginSessionFromLobby(launch, false));
		assertFalse(server.isLobbyOpen());

		// Simulate a phone reconnecting with lobby_join after the host already launched the run.
		TestClientAdapter reconnecting = new TestClientAdapter();
		PlayAlongClient phoneClient = new PlayAlongClient(reconnecting);
		clients.add(phoneClient);
		phoneClient.connectLobby(addr, "uid-phone", "PhoneUser", "", "HUNTRESS", "");

		assertTrue("Late lobby_join must receive lobby_start", reconnecting.lobbyStartLatch.await(5, TimeUnit.SECONDS));
		assertEquals(null, reconnecting.joinError.get());
		SessionInfo received = reconnecting.launchedSession.get();
		assertNotNull(received);
		assertEquals(launch.sessionId, received.sessionId);
		assertEquals(launch.seed, received.seed);
		assertEquals(Challenges.DARKNESS, received.challenges);
		assertEquals(Modifiers.GLASS, received.modifiers);
		assertTrue(received.shatterEnabled);

		// Phone can now immediately join the active run with standard join.
		TestClientAdapter runListener = new TestClientAdapter();
		PlayAlongClient runClient = new PlayAlongClient(runListener);
		clients.add(runClient);
		runClient.connect(addr, "uid-phone", "PhoneUser", "", "HUNTRESS", 1, "", received.sessionId, 1, 0, 5, false);
		assertTrue("Phone joins active run", runListener.joinAckLatch.await(5, TimeUnit.SECONDS));

		// When the session ends and no lobby is open, lobby_join still fails with join_error.
		server.endSession();
		TestClientAdapter closedListener = new TestClientAdapter();
		PlayAlongClient closedClient = new PlayAlongClient(closedListener);
		clients.add(closedClient);
		closedClient.connectLobby(addr, "uid-late", "TooLate", "", "WARRIOR", "");
		awaitCondition(() -> closedListener.joinError.get() != null, 4000, "closed server returns join_error");
		assertEquals(1, closedListener.lobbyStartLatch.getCount());
	}

	@Test
	public void openLobbyEndsLiveRunAndTellsRacers() throws Exception {
		CountDownLatch serverStarted = new CountDownLatch(1);
		server = new PlayAlongServer("127.0.0.1", 0, new PlayAlongServer.HostCallbacks() {
			@Override public void onWorldStateUpdated(List<GhostState> ghosts, List<TombstoneState> tombstones, int aliveCount) {}
			@Override public void onChatterDied(String username, int depth, String cause) {}
			@Override public void onChatterWon(String username, long durationMs) {}
			@Override public void onChatterBossSlain(String username, int depth, int awardedPts) {}
			@Override public void onLobbyStateUpdated(LobbyState state) {}
		}) {
			@Override
			public void onStart() {
				super.onStart();
				serverStarted.countDown();
			}
		};
		server.start();
		assertTrue(serverStarted.await(5, TimeUnit.SECONDS));
		String addr = "127.0.0.1:" + server.getPort();

		SessionInfo live = new SessionInfo();
		live.active = true;
		live.sessionId = "live-run";
		live.hostDisplayName = "HostPlayer";
		live.version = "";
		server.startSession(live, null);

		TestClientAdapter racer = new TestClientAdapter();
		PlayAlongClient client = new PlayAlongClient(racer);
		clients.add(client);
		client.connect(addr, "uid-racer", "Racer", "", "MAGE", 1, "", live.sessionId, 1, 0, 8, false);
		assertTrue(racer.joinAckLatch.await(5, TimeUnit.SECONDS));

		LobbyPlayerState hostInit = new LobbyPlayerState();
		hostInit.userId = PlayAlongVision.HOST_USER_ID;
		hostInit.username = "HostPlayer";
		hostInit.heroClass = "WARRIOR";
		hostInit.isHost = true;
		server.openLobby(hostInit, true, true);

		assertTrue(racer.sessionChangedLatch.await(5, TimeUnit.SECONDS));
		SessionInfo ended = racer.changedSession.get();
		assertNotNull(ended);
		assertFalse(ended.active);
		assertEquals("live-run", ended.sessionId);
		assertTrue(server.isLobbyOpen());
		assertFalse(server.getActiveSession() != null && server.getActiveSession().active);
	}

	@Test
	public void hostDeathRecallsRacersToTheSameLobby() throws Exception {
		CountDownLatch serverStarted = new CountDownLatch(1);
		server = new PlayAlongServer("127.0.0.1", 0, new PlayAlongServer.HostCallbacks() {
			@Override public void onWorldStateUpdated(List<GhostState> ghosts, List<TombstoneState> tombstones, int aliveCount) {}
			@Override public void onChatterDied(String username, int depth, String cause) {}
			@Override public void onChatterWon(String username, long durationMs) {}
			@Override public void onChatterBossSlain(String username, int depth, int awardedPts) {}
			@Override public void onLobbyStateUpdated(LobbyState state) {}
		}) {
			@Override
			public void onStart() {
				super.onStart();
				serverStarted.countDown();
			}
		};
		server.start();
		assertTrue(serverStarted.await(5, TimeUnit.SECONDS));
		String addr = "127.0.0.1:" + server.getPort();

		SessionInfo live = new SessionInfo();
		live.active = true;
		live.sessionId = "live-run";
		live.hostDisplayName = "HostPlayer";
		live.version = "";
		server.startSession(live, null);

		TestClientAdapter racer = new TestClientAdapter();
		PlayAlongClient client = new PlayAlongClient(racer);
		clients.add(client);
		client.connect(addr, "uid-racer", "Racer", "", "MAGE", 1, "", live.sessionId, 1, 0, 8, false);
		assertTrue(racer.joinAckLatch.await(5, TimeUnit.SECONDS));

		LobbyPlayerState hostInit = new LobbyPlayerState();
		hostInit.userId = PlayAlongVision.HOST_USER_ID;
		hostInit.username = "HostPlayer";
		hostInit.heroClass = "WARRIOR";
		hostInit.isHost = true;
		server.openLobby(hostInit, true, true, true);

		assertTrue(racer.returnToLobbyLatch.await(5, TimeUnit.SECONDS));
		assertEquals(1, racer.sessionChangedLatch.getCount());
		assertTrue(server.isLobbyOpen());

		TestClientAdapter rejoined = new TestClientAdapter();
		PlayAlongClient again = new PlayAlongClient(rejoined);
		clients.add(again);
		again.connectLobby(addr, "uid-racer", "Racer", "", "MAGE", "");
		assertTrue(rejoined.joinAckLatch.await(5, TimeUnit.SECONDS));
		assertTrue(server.isLobbyOpen());
	}
}
