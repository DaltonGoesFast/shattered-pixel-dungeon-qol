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
 */

package com.shatteredpixel.shatteredpixeldungeon.playalong;

import org.junit.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ShatterCommandsTest {

	@Test
	public void capGrowsByChapter() {
		assertEquals(6, ShatterCommands.capForDeepestFloor(1));
		assertEquals(6, ShatterCommands.capForDeepestFloor(5));
		assertEquals(9, ShatterCommands.capForDeepestFloor(6));
		assertEquals(9, ShatterCommands.capForDeepestFloor(10));
		assertEquals(12, ShatterCommands.capForDeepestFloor(11));
		assertEquals(12, ShatterCommands.capForDeepestFloor(15));
		assertEquals(15, ShatterCommands.capForDeepestFloor(16));
		assertEquals(15, ShatterCommands.capForDeepestFloor(20));
		assertEquals(18, ShatterCommands.capForDeepestFloor(21));
		assertEquals(18, ShatterCommands.capForDeepestFloor(26));
	}

	@Test
	public void costsMatchDesign() {
		assertEquals(3, ShatterCommands.costOf(ShatterCommands.CMD_TRAP));
		assertEquals(3, ShatterCommands.costOf(ShatterCommands.CMD_DEBUFF));
		assertEquals(4, ShatterCommands.costOf(ShatterCommands.CMD_SABOTAGE));
		assertEquals(2, ShatterCommands.costOf(ShatterCommands.CMD_SOUL));
		assertEquals(4, ShatterCommands.costOf(ShatterCommands.CMD_SPAWN));
		assertEquals(5, ShatterCommands.costOf(ShatterCommands.CMD_GAS));
		assertEquals(3, ShatterCommands.costOf(ShatterCommands.CMD_SPITE));
		assertEquals(5, ShatterCommands.costOf(ShatterCommands.CMD_BOMB));
		assertEquals(12, ShatterCommands.costOf(ShatterCommands.CMD_CURSE));
		assertEquals(8, ShatterCommands.costOf(ShatterCommands.CMD_CHAMPION));
	}

	@Test
	public void trapCountGrowsByZone() {
		assertEquals(1, ShatterCommands.trapCountForDepth(1));
		assertEquals(1, ShatterCommands.trapCountForDepth(5));
		assertEquals(2, ShatterCommands.trapCountForDepth(6));
		assertEquals(2, ShatterCommands.trapCountForDepth(10));
		assertEquals(3, ShatterCommands.trapCountForDepth(11));
		assertEquals(4, ShatterCommands.trapCountForDepth(16));
		assertEquals(5, ShatterCommands.trapCountForDepth(21));
		assertEquals(5, ShatterCommands.trapCountForDepth(26));
	}

	@Test
	public void spiteCountClimbsWithDepth() {
		int sewers = com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Mob.spiteBombBase(8, 1);
		int halls = com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Mob.spiteBombBase(100, 21);
		assertEquals(2, sewers);
		assertTrue(halls > sewers);
	}

	@Test
	public void curseNeedsCavesCap() {
		assertTrue(ShatterCommands.costOf(ShatterCommands.CMD_CURSE)
				<= ShatterCommands.capForDeepestFloor(11));
		assertFalse(ShatterCommands.costOf(ShatterCommands.CMD_CURSE)
				<= ShatterCommands.capForDeepestFloor(10));
	}

	@Test
	public void floor1GraceDoesNotBlockAFullLobby() {
		Map<Integer, Integer> allOnOne = depths(1, 3);
		assertFalse(ShatterCommands.graceBlocks(1, false, false, 1, 1, allOnOne));
		assertFalse(ShatterCommands.graceBlocks(1, false, false, 1, 1, null));
		assertTrue(ShatterCommands.shouldWaiveFloor1Grace(1, 1, 3, 1, allOnOne));
	}

	@Test
	public void floor1GraceStaysWhenAnyoneIsDeeper() {
		Map<Integer, Integer> peerDeep = depths(1, 1, 6, 1);
		assertTrue(ShatterCommands.graceBlocks(1, false, false, 1, 1, peerDeep));
		assertTrue(ShatterCommands.graceBlocks(1, false, false, 1, 8, depths(1, 2)));
		assertFalse(ShatterCommands.shouldWaiveFloor1Grace(1, 1, 2, 1, peerDeep));
		assertFalse(ShatterCommands.shouldWaiveFloor1Grace(1, 1, 0, 1, depths(1, 2)));
		assertTrue(ShatterCommands.graceBlocks(6, false, false, 6, 10, depths(6, 1)));
		assertFalse(ShatterCommands.graceBlocks(1, false, true, 1, 4, peerDeep));
	}

	private static Map<Integer, Integer> depths(int... pairs) {
		Map<Integer, Integer> map = new LinkedHashMap<>();
		for (int i = 0; i + 1 < pairs.length; i += 2) {
			map.put(pairs[i], pairs[i + 1]);
		}
		return map;
	}
}
