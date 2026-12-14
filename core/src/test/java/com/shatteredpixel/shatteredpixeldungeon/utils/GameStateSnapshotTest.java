/*
 * Shattered Pixel Dungeon
 * Copyright (C) 2014-2026 Evan Debenham
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.shatteredpixel.shatteredpixeldungeon.utils;

import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongLobbyScene;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.scenes.HeroSelectScene;
import com.shatteredpixel.shatteredpixeldungeon.scenes.RankingsScene;
import com.shatteredpixel.shatteredpixeldungeon.scenes.StartScene;
import com.shatteredpixel.shatteredpixeldungeon.scenes.TitleScene;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class GameStateSnapshotTest {

	@Test
	public void playAlongLobbySceneMapsToCanonicalSceneId() {
		assertEquals("play_along_lobby", GameStateSnapshot.sceneToId(new PlayAlongLobbyScene()));
	}

	@Test
	public void coreScenesKeepExpectedSceneIds() {
		assertEquals("unknown", GameStateSnapshot.sceneToId(null));
		assertEquals("title", GameStateSnapshot.sceneToId(new TitleScene()));
		assertEquals("start", GameStateSnapshot.sceneToId(new StartScene()));
		assertEquals("hero_select", GameStateSnapshot.sceneToId(new HeroSelectScene()));
		assertEquals("game", GameStateSnapshot.sceneToId(new GameScene()));
		assertEquals("rankings", GameStateSnapshot.sceneToId(new RankingsScene()));
	}
}
