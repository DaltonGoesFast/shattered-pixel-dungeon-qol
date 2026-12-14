/*
 * Shattered Pixel Dungeon
 * Copyright (C) 2014-2026 Evan Debenham
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.shatteredpixel.shatteredpixeldungeon.playalong;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.GamesInProgress;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroClass;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.GhostState;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.LobbyState;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.SessionInfo;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.TombstoneState;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.WireMessage;

import org.junit.After;
import org.junit.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PlayAlongHostDeathLobbyTest {

	private PlayAlongServer server;
	private final List<PlayAlongClient> clients = new ArrayList<>();

	@After
	public void tearDown() throws Exception {
		for (PlayAlongClient c : clients) {
			if (c != null) {
				try {
					c.close();
				} catch (Exception ignored) {
				}
			}
		}
		clients.clear();
		PlayAlongService.disconnect();
		setStaticField("hostServer", null);
		if (server != null) {
			try {
				server.stopServer();
			} catch (Exception ignored) {
			}
			server = null;
		}
		Dungeon.hero = null;
		GamesInProgress.selectedClass = null;
	}

	private static void setStaticField(String name, Object value) throws Exception {
		Field f = PlayAlongService.class.getDeclaredField(name);
		f.setAccessible(true);
		f.set(null, value);
	}

	private static class NoOpClientListener implements PlayAlongClient.ClientListener {
		@Override public void onJoinAck(WireMessage msg) {}
		@Override public void onJoinError(String error) {}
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
		@Override public void onConnectionLost(boolean permanentlyFailed, int closeCode, String closeReason, boolean everOpened) {}
	}

	@Test
	public void communityHostDeathDefersLobbyReopenUntilGameOverDismissed() throws Exception {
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
		live.sessionId = "community-run-1";
		live.hostDisplayName = "HostPlayer";
		live.version = "";
		server.startSession(live, null);

		CountDownLatch joinAck = new CountDownLatch(1);
		CountDownLatch returnToLobby = new CountDownLatch(1);
		CountDownLatch hostDied = new CountDownLatch(1);
		PlayAlongClient client = new PlayAlongClient(new NoOpClientListener() {
			@Override public void onJoinAck(WireMessage msg) { joinAck.countDown(); }
			@Override public void onReturnToLobby(WireMessage msg) { returnToLobby.countDown(); }
			@Override public void onHostDied(WireMessage msg) { hostDied.countDown(); }
		});
		clients.add(client);
		client.connect(addr, "uid-racer", "Racer", "", "MAGE", 1, "", live.sessionId, 1, 0, 8, false);
		assertTrue(joinAck.await(5, TimeUnit.SECONDS));

		setStaticField("hostServer", server);
		setStaticField("role", PlayAlongService.Role.HOST);
		GamesInProgress.selectedClass = HeroClass.ROGUE;
		Dungeon.depth = 4;

		// Host dies: Game Over should be shown first, so lobby must NOT reopen yet
		// and connected racers must stay in the active run (no wipe, no return_to_lobby).
		PlayAlongService.onHeroReallyDied("Rat");

		assertTrue(PlayAlongService.hostDeathReturnsToLobby());
		assertEquals(PlayAlongService.Role.HOST, PlayAlongService.getRole());
		assertFalse(server.isLobbyOpen());
		assertTrue(server.getActiveSession() != null && server.getActiveSession().active);
		assertFalse("Racer should stay in run while host views Game Over",
				returnToLobby.await(250, TimeUnit.MILLISECONDS));
		assertEquals(1, hostDied.getCount());

		// Host dismisses/exits Game Over -> lobby reopens and recalls racers.
		PlayAlongService.reopenLobbyAfterHostDeath();

		assertFalse(PlayAlongService.hostDeathReturnsToLobby());
		assertEquals(PlayAlongService.Role.LOBBY_HOST, PlayAlongService.getRole());
		assertEquals(HeroClass.ROGUE, PlayAlongService.getLocalLobbyHeroClass());
		assertTrue(server.isLobbyOpen());
		assertTrue("Racer should be recalled to lobby when host returns",
				returnToLobby.await(5, TimeUnit.SECONDS));

		// Racer can immediately rejoin the reopened lobby.
		CountDownLatch rejoinAck = new CountDownLatch(1);
		PlayAlongClient rejoined = new PlayAlongClient(new NoOpClientListener() {
			@Override public void onJoinAck(WireMessage msg) { rejoinAck.countDown(); }
		});
		clients.add(rejoined);
		rejoined.connectLobby(addr, "uid-racer", "Racer", "", "MAGE", "");
		assertTrue(rejoinAck.await(5, TimeUnit.SECONDS));
	}
}
