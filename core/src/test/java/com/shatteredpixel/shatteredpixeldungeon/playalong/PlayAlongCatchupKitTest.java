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

import com.shatteredpixel.shatteredpixeldungeon.items.Amulet;
import com.shatteredpixel.shatteredpixeldungeon.items.Ankh;
import com.shatteredpixel.shatteredpixeldungeon.items.BrokenSeal;
import com.shatteredpixel.shatteredpixeldungeon.items.Waterskin;
import com.shatteredpixel.shatteredpixeldungeon.items.armor.PlateArmor;
import com.shatteredpixel.shatteredpixeldungeon.items.artifacts.CloakOfShadows;
import com.shatteredpixel.shatteredpixeldungeon.items.bags.VelvetPouch;
import com.shatteredpixel.shatteredpixeldungeon.items.food.Food;
import com.shatteredpixel.shatteredpixeldungeon.items.food.Pasty;
import com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfHealing;
import com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfStrength;
import com.shatteredpixel.shatteredpixeldungeon.items.potions.elixirs.ElixirOfMight;
import com.shatteredpixel.shatteredpixeldungeon.items.potions.exotic.PotionOfMastery;
import com.shatteredpixel.shatteredpixeldungeon.items.quest.Pickaxe;
import com.shatteredpixel.shatteredpixeldungeon.items.scrolls.ScrollOfIdentify;
import com.shatteredpixel.shatteredpixeldungeon.items.scrolls.ScrollOfUpgrade;
import com.shatteredpixel.shatteredpixeldungeon.items.scrolls.exotic.ScrollOfEnchantment;
import com.shatteredpixel.shatteredpixeldungeon.items.spells.MagicalInfusion;
import com.shatteredpixel.shatteredpixeldungeon.items.stones.StoneOfEnchantment;
import com.shatteredpixel.shatteredpixeldungeon.items.trinkets.RatSkull;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.melee.Longsword;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.melee.MagesStaff;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.SpiritBow;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongCatchupKit.CatchupKit;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongCatchupKit.StackSpec;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.GhostState;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.TombstoneState;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

public class PlayAlongCatchupKitTest {

	@Test
	public void skipListCoversUniquesAndUpgradeLikeItems() {
		// Class checks avoid constructing items that need asset/message handlers in unit tests.
		assertTrue(PlayAlongCatchupKit.skipClass(ScrollOfUpgrade.class));
		assertTrue(PlayAlongCatchupKit.skipClass(PotionOfStrength.class));
		assertTrue(PlayAlongCatchupKit.skipClass(ScrollOfEnchantment.class));
		assertTrue(PlayAlongCatchupKit.skipClass(PotionOfMastery.class));
		assertTrue(PlayAlongCatchupKit.skipClass(MagicalInfusion.class));
		assertTrue(PlayAlongCatchupKit.skipClass(StoneOfEnchantment.class));
		assertTrue(PlayAlongCatchupKit.skipClass(ElixirOfMight.class));
		assertTrue(PlayAlongCatchupKit.skipClass(Amulet.class));
		assertTrue(PlayAlongCatchupKit.skipClass(Pickaxe.class));
		assertTrue(PlayAlongCatchupKit.skipClass(VelvetPouch.class));
		assertTrue(PlayAlongCatchupKit.skipClass(Waterskin.class));
		assertTrue(PlayAlongCatchupKit.skipClass(MagesStaff.class));
		assertTrue(PlayAlongCatchupKit.skipClass(SpiritBow.class));
		assertTrue(PlayAlongCatchupKit.skipClass(CloakOfShadows.class));
		assertTrue(PlayAlongCatchupKit.skipClass(BrokenSeal.class));

		assertFalse(PlayAlongCatchupKit.skipClass(PotionOfHealing.class));
		assertFalse(PlayAlongCatchupKit.skipClass(ScrollOfIdentify.class));
		assertFalse(PlayAlongCatchupKit.skipClass(Longsword.class));
		assertFalse(PlayAlongCatchupKit.skipClass(PlateArmor.class));
		assertFalse(PlayAlongCatchupKit.skipClass(Food.class));
		assertFalse(PlayAlongCatchupKit.skipClass(Pasty.class));
		assertFalse(PlayAlongCatchupKit.skipClass(Ankh.class));
		assertFalse(PlayAlongCatchupKit.skipClass(RatSkull.class));
	}

	@Test
	public void identifyShareReachesFullCatalogInTheMetros() {
		assertEquals(0f, PlayAlongCatchupKit.identifyShare(1), 0.0001f);
		assertEquals(5f / 15f, PlayAlongCatchupKit.identifyShare(6), 0.0001f);
		assertEquals(10f / 15f, PlayAlongCatchupKit.identifyShare(11), 0.0001f);
		assertEquals(1f, PlayAlongCatchupKit.identifyShare(16), 0.0001f);
		assertEquals(1f, PlayAlongCatchupKit.identifyShare(21), 0.0001f);

		assertEquals(0, PlayAlongCatchupKit.catalogKnownCount(12, 1));
		assertEquals(4, PlayAlongCatchupKit.catalogKnownCount(12, 6));
		assertEquals(8, PlayAlongCatchupKit.catalogKnownCount(12, 11));
		assertEquals(12, PlayAlongCatchupKit.catalogKnownCount(12, 16));
	}

	@Test
	public void armorForTierMatchesHostTier() {
		assertEquals(1, PlayAlongCatchupKit.armorFor(1).tier);
		assertEquals(3, PlayAlongCatchupKit.armorFor(3).tier);
		assertEquals(5, PlayAlongCatchupKit.armorFor(5).tier);
		assertEquals(5, PlayAlongCatchupKit.armorFor(99).tier);
	}

	@Test
	public void stackSpecsPreserveQuantityAndKind() {
		StackSpec potions = new StackSpec();
		potions.kind = "potion";
		potions.quantity = 4;
		StackSpec scrolls = new StackSpec();
		scrolls.kind = "scroll";
		scrolls.quantity = 2;
		StackSpec food = new StackSpec();
		food.kind = "copy";
		food.type = Pasty.class.getName();
		food.quantity = 3;

		CatchupKit kit = new CatchupKit();
		kit.stacks.add(potions);
		kit.stacks.add(scrolls);
		kit.stacks.add(food);
		assertEquals(4, kit.stacks.get(0).quantity);
		assertEquals("potion", kit.stacks.get(0).kind);
		assertEquals(2, kit.stacks.get(1).quantity);
		assertEquals(Pasty.class.getName(), kit.stacks.get(2).type);
		assertTrue(kit.hasContent());
	}

	@Test
	public void scrambleSeedsDifferPerUser() {
		long a = PlayAlongCatchupKit.scrambleSeed("session-1", "user-a");
		long b = PlayAlongCatchupKit.scrambleSeed("session-1", "user-b");
		long c = PlayAlongCatchupKit.scrambleSeed("session-1", "user-a");
		assertNotEquals(a, b);
		assertEquals(a, c);
	}

	@Test
	public void catchupKitHasContentWhenStatsCopied() {
		CatchupKit empty = new CatchupKit();
		assertFalse(empty.hasContent());

		CatchupKit leveled = new CatchupKit();
		leveled.level = 20;
		leveled.str = 18;
		assertTrue(leveled.hasContent());
	}

	@Test
	public void describeOfferMentionsScramble() {
		String text = PlayAlongCatchup.describeOffer("dm300");
		assertTrue(text.contains("scrambled"));
		assertTrue(text.contains("floor 16"));
	}

	@Test
	public void scrambleSeedsDifferPerAttempt() {
		long base = PlayAlongCatchupKit.scrambleSeed("session-1", "user-a");
		long attempt0 = PlayAlongCatchupKit.scrambleSeed("session-1", "user-a", 0);
		long attempt1 = PlayAlongCatchupKit.scrambleSeed("session-1", "user-a", 1);
		long attempt2 = PlayAlongCatchupKit.scrambleSeed("session-1", "user-a", 2);
		long attempt3 = PlayAlongCatchupKit.scrambleSeed("session-1", "user-a", 3);
		assertEquals(base, attempt0);
		assertNotEquals(attempt0, attempt1);
		assertNotEquals(attempt0, attempt2);
		assertNotEquals(attempt0, attempt3);
		assertNotEquals(attempt1, attempt2);
		assertNotEquals(attempt1, attempt3);
		assertNotEquals(attempt2, attempt3);
	}

	@Test
	public void defaultConfigAllowsRejoinDropIns() {
		assertFalse(PlayAlongCatchup.Config.defaults().oncePerSession);
	}

	@Test
	public void attemptCounterIncrementsAndResetsAcrossSessionOrEpoch() {
		assertEquals(0, PlayAlongCatchup.parseAttemptCount("", "session-1", 0));
		assertEquals(0, PlayAlongCatchup.parseAttemptCount("malformed", "session-1", 0));
		assertEquals(0, PlayAlongCatchup.parseAttemptCount("session-1#0:-3", "session-1", 0));

		String first = PlayAlongCatchup.formatAttemptEntry("session-1", 0, 1);
		assertEquals(1, PlayAlongCatchup.parseAttemptCount(first, "session-1", 0));

		String second = PlayAlongCatchup.formatAttemptEntry("session-1", 0, 2);
		assertEquals(2, PlayAlongCatchup.parseAttemptCount(second, "session-1", 0));

		assertEquals(0, PlayAlongCatchup.parseAttemptCount(second, "session-2", 0));
		assertEquals(0, PlayAlongCatchup.parseAttemptCount(second, "session-1", 1));
	}

	@Test
	public void grantCheckRespectsOncePerSessionLockAcrossDeaths() {
		PlayAlongCatchup.Config defaultCfg = PlayAlongCatchup.Config.defaults();
		assertFalse(defaultCfg.oncePerSession);
		// With default config, even with a stored grant from an earlier drop-in, dying and
		// rejoining at a higher boss is allowed and rolls a new attempt.
		assertTrue(PlayAlongCatchup.canPrepareOffer(defaultCfg, "goo", "", "session-1", 0));
		assertTrue(PlayAlongCatchup.canPrepareOffer(defaultCfg, "dm300", "session-1#0", "session-1", 0));
		assertTrue(PlayAlongCatchup.canPrepareOffer(defaultCfg, "king", "session-1#0", "session-1", 0));

		// When once_per_session is explicitly checked, dying keeps the grant locked to stop rerolls
		// until a host wipe increments the epoch or clears the grant.
		PlayAlongCatchup.Config lockedCfg = PlayAlongCatchup.Config.defaults();
		lockedCfg.oncePerSession = true;
		assertTrue(PlayAlongCatchup.canPrepareOffer(lockedCfg, "goo", "", "session-1", 0));
		assertFalse(PlayAlongCatchup.canPrepareOffer(lockedCfg, "goo", "session-1#0", "session-1", 0));
		assertFalse(PlayAlongCatchup.canPrepareOffer(lockedCfg, "dm300", "session-1#0", "session-1", 0));
		assertTrue(PlayAlongCatchup.canPrepareOffer(lockedCfg, "dm300", "session-1#0", "session-1", 1));
		assertTrue(PlayAlongCatchup.canPrepareOffer(lockedCfg, "dm300", "", "session-1", 0));
	}

	@Test
	public void deathAndFreshRejoinClearsGravesAndResetsGhost() {
		PlayAlongServer.ClientRecord rec = new PlayAlongServer.ClientRecord();
		rec.userId = "user-1";
		rec.username = "Alice";
		rec.alive = true;
		rec.ghost = new GhostState();
		PlayAlongServer.resetGhostForFreshJoin(
				rec.ghost, "user-1", "Alice", "MAGE", 12, 3, 11, 0, 42, 100L);

		List<TombstoneState> tombs = new ArrayList<>();
		TombstoneState otherGrave = new TombstoneState();
		otherGrave.userId = "user-2";
		otherGrave.username = "Bob";
		otherGrave.depth = 7;
		tombs.add(otherGrave);

		// Simulate client death on depth 11.
		TombstoneState aliceGrave = PlayAlongServer.recordClientDeath(
				rec, tombs, 11, 0, 42, "Brute", 200L);
		assertFalse(rec.alive);
		assertEquals("DEAD", rec.ghost.action);
		assertEquals(0f, rec.ghost.hpPct, 0.0001f);
		assertEquals(2, tombs.size());
		assertEquals("user-1", aliceGrave.userId);

		// Simulate fresh rejoin as a new class on depth 16: ghost resets to alive/IDLE and graves clear.
		rec.alive = true;
		rec.won = false;
		PlayAlongServer.resetGhostForFreshJoin(
				rec.ghost, "user-1", "Alice", "ROGUE", 1, 0, 16, 0, 10, 300L);
		PlayAlongServer.clearTombstonesFor(tombs, "user-1");

		assertTrue(rec.alive);
		assertEquals("IDLE", rec.ghost.action);
		assertEquals(1f, rec.ghost.hpPct, 0.0001f);
		assertEquals("ROGUE", rec.ghost.heroClass);
		assertEquals(16, rec.ghost.depth);
		assertEquals(10, rec.ghost.pos);
		assertEquals(1, tombs.size());
		assertEquals("user-2", tombs.get(0).userId);
	}
}
