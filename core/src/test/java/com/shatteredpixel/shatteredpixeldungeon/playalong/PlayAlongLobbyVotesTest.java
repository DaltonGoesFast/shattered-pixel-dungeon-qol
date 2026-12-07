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
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongLobbyVotes.ResolvedLobbyRules;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.LobbyPlayerState;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PlayAlongLobbyVotesTest {

	private static int challengeIndex(int mask) {
		for (int i = 0; i < Challenges.MASKS.length; i++) {
			if (Challenges.MASKS[i] == mask) return i;
		}
		throw new AssertionError("Missing challenge mask: " + mask);
	}

	private static int modifierIndex(int mask) {
		for (int i = 0; i < Modifiers.MASKS.length; i++) {
			if (Modifiers.MASKS[i] == mask) return i;
		}
		throw new AssertionError("Missing modifier mask: " + mask);
	}

	private static LobbyPlayerState player(String id, boolean isHost, boolean ready) {
		LobbyPlayerState p = new LobbyPlayerState();
		p.userId = id;
		p.username = id;
		p.isHost = isHost;
		p.ready = ready;
		return p;
	}

	@Test
	public void triStateRulesIgnoreNeutralsAndHostBreaksTies() {
		LobbyPlayerState host = player("host", true, true);
		host.challengeForMask = Challenges.NO_FOOD | Challenges.DARKNESS;
		host.modifierForMask = Modifiers.HONOR | Modifiers.GLASS;

		LobbyPlayerState p2 = player("p2", false, true);
		p2.challengeAgainstMask = Challenges.DARKNESS | Challenges.NO_ARMOR;
		p2.modifierAgainstMask = Modifiers.GLASS | Modifiers.FRAILTY;

		LobbyPlayerState p3 = player("p3", false, false);
		LobbyPlayerState p4 = player("p4", false, false);

		ResolvedLobbyRules rules = PlayAlongLobbyVotes.resolve(
				Arrays.asList(host, p2, p3, p4), true, true);

		// NO_FOOD: 1 for, 0 against, 3 neutral -> ON
		// DARKNESS: 1 for (host), 1 against -> ON (host breaks the tie)
		// NO_ARMOR: 0 for, 1 against -> OFF
		assertEquals(Challenges.NO_FOOD | Challenges.DARKNESS, rules.challenges);
		assertEquals(1, rules.challengeFor[challengeIndex(Challenges.NO_FOOD)]);
		assertEquals(0, rules.challengeAgainst[challengeIndex(Challenges.NO_FOOD)]);
		assertEquals(1, rules.challengeFor[challengeIndex(Challenges.DARKNESS)]);
		assertEquals(1, rules.challengeAgainst[challengeIndex(Challenges.DARKNESS)]);
		assertEquals(0, rules.challengeFor[challengeIndex(Challenges.NO_ARMOR)]);
		assertEquals(1, rules.challengeAgainst[challengeIndex(Challenges.NO_ARMOR)]);

		// HONOR: 1 for, 0 against -> ON
		// GLASS: 1 for (host), 1 against -> ON (host breaks the tie)
		// FRAILTY: 0 for, 1 against -> OFF
		assertEquals(Modifiers.HONOR | Modifiers.GLASS, rules.modifiers);
		assertEquals(1, rules.modifierFor[modifierIndex(Modifiers.HONOR)]);
		assertEquals(0, rules.modifierAgainst[modifierIndex(Modifiers.HONOR)]);
		assertEquals(1, rules.modifierFor[modifierIndex(Modifiers.GLASS)]);
		assertEquals(1, rules.modifierAgainst[modifierIndex(Modifiers.GLASS)]);
	}

	@Test
	public void hostAgainstOrNeutralLeavesATieOff() {
		LobbyPlayerState host = player("host", true, true);
		host.challengeAgainstMask = Challenges.DARKNESS;
		host.modifierForMask = 0;

		LobbyPlayerState forDark = player("for-dark", false, true);
		forDark.challengeForMask = Challenges.DARKNESS;
		forDark.modifierForMask = Modifiers.HONOR;

		LobbyPlayerState againstHonor = player("against-honor", false, true);
		againstHonor.modifierAgainstMask = Modifiers.HONOR;

		ResolvedLobbyRules rules = PlayAlongLobbyVotes.resolve(
				Arrays.asList(host, forDark, againstHonor), true, true);

		// DARKNESS is 1-1 and the host voted against, so it stays off.
		// HONOR is 1-1 and the host is neutral, so it stays off.
		assertEquals(0, rules.challenges);
		assertEquals(0, rules.modifiers);
	}

	@Test
	public void overlapAndDisallowedBitSanitization() {
		int allowedChal = PlayAlongLobbyVotes.allowedChallengeMask();
		int allowedMod = PlayAlongLobbyVotes.allowedModifierMask();

		// Bit in both for and against becomes FOR only; disallowed high bit stripped.
		int badChalBit = 1 << 30;
		int badModBit = 1 << 30;
		assertEquals(Challenges.NO_FOOD,
				PlayAlongLobbyVotes.sanitizeForMask(Challenges.NO_FOOD | badChalBit, allowedChal));
		assertEquals(Challenges.DARKNESS,
				PlayAlongLobbyVotes.sanitizeAgainstMask(
						Challenges.NO_FOOD,
						Challenges.NO_FOOD | Challenges.DARKNESS | badChalBit,
						allowedChal));

		LobbyPlayerState host = player("host", true, true);
		host.modeForMask = PlayAlongLobbyVotes.MODE_SHATTER_BIT | 0x80;
		host.modeAgainstMask = PlayAlongLobbyVotes.MODE_SHATTER_BIT | 0x40;
		host.challengeForMask = Challenges.CHAMPION_ENEMIES | badChalBit;
		host.challengeAgainstMask = Challenges.CHAMPION_ENEMIES | badChalBit;
		host.modifierForMask = Modifiers.CHIMERA | badModBit;
		host.modifierAgainstMask = Modifiers.CHIMERA | badModBit;

		ResolvedLobbyRules rules = PlayAlongLobbyVotes.resolve(
				Collections.singletonList(host), true, true);

		assertTrue(rules.shatterEnabled);
		assertEquals(1, rules.modeShatterFor);
		assertEquals(0, rules.modeShatterAgainst);
		assertEquals(Challenges.CHAMPION_ENEMIES, rules.challenges);
		assertEquals(1, rules.challengeFor[challengeIndex(Challenges.CHAMPION_ENEMIES)]);
		assertEquals(0, rules.challengeAgainst[challengeIndex(Challenges.CHAMPION_ENEMIES)]);
		assertEquals(Modifiers.CHIMERA, rules.modifiers);
		assertEquals(1, rules.modifierFor[modifierIndex(Modifiers.CHIMERA)]);
		assertEquals(0, rules.modifierAgainst[modifierIndex(Modifiers.CHIMERA)]);
		assertEquals(allowedMod & rules.modifiers, rules.modifiers);
	}

	@Test
	public void modeVotingTiesBreakToHostThenStandard() {
		// Overall tie (1 net Standard, 1 net Shatter) -> Host prefers Shatter
		LobbyPlayerState host = player("host", true, true);
		host.modeForMask = PlayAlongLobbyVotes.MODE_SHATTER_BIT;
		LobbyPlayerState p2 = player("p2", false, true);
		p2.modeForMask = PlayAlongLobbyVotes.MODE_STANDARD_BIT;

		ResolvedLobbyRules hostShatterTie = PlayAlongLobbyVotes.resolve(
				Arrays.asList(host, p2), true, true);
		assertTrue(hostShatterTie.shatterEnabled);

		// Overall tie -> Host neutral -> defaults to Standard (false)
		host.modeForMask = 0;
		host.modeAgainstMask = 0;
		p2.modeForMask = PlayAlongLobbyVotes.MODE_SHATTER_BIT;
		LobbyPlayerState p3 = player("p3", false, true);
		p3.modeForMask = PlayAlongLobbyVotes.MODE_STANDARD_BIT;

		ResolvedLobbyRules neutralHostTie = PlayAlongLobbyVotes.resolve(
				Arrays.asList(host, p2, p3), true, true);
		assertFalse(neutralHostTie.shatterEnabled);

		// Overall tie -> Host votes against Standard (netStd = -1 < netShatter = 0) -> Shatter
		host.modeForMask = 0;
		host.modeAgainstMask = PlayAlongLobbyVotes.MODE_STANDARD_BIT;
		p2.modeForMask = PlayAlongLobbyVotes.MODE_STANDARD_BIT;
		p3.modeForMask = 0;

		ResolvedLobbyRules hostAgainstStdTie = PlayAlongLobbyVotes.resolve(
				Arrays.asList(host, p2, p3), true, true);
		assertEquals(1, hostAgainstStdTie.modeStandardFor);
		assertEquals(1, hostAgainstStdTie.modeStandardAgainst);
		assertTrue(hostAgainstStdTie.shatterEnabled);
	}

	@Test
	public void modeTieHostNetPreferenceAndShatterAllowedFalse() {
		// Overall netStd == 0, netShatter == 0; Host voted against Standard -> hostNetShatter (0) > hostNetStd (-1) => true
		LobbyPlayerState host = player("host", true, true);
		host.modeAgainstMask = PlayAlongLobbyVotes.MODE_STANDARD_BIT;
		LobbyPlayerState p2 = player("p2", false, true);
		p2.modeForMask = PlayAlongLobbyVotes.MODE_STANDARD_BIT;

		ResolvedLobbyRules tieHostAntiStd = PlayAlongLobbyVotes.resolve(
				Arrays.asList(host, p2), true, true);
		assertTrue(tieHostAntiStd.shatterEnabled);

		// shatterAllowed == false forces Standard even when all vote Shatter, while preserving tallies
		host.modeForMask = PlayAlongLobbyVotes.MODE_SHATTER_BIT;
		host.modeAgainstMask = 0;
		p2.modeForMask = PlayAlongLobbyVotes.MODE_SHATTER_BIT;

		ResolvedLobbyRules blocked = PlayAlongLobbyVotes.resolve(
				Arrays.asList(host, p2), true, false);
		assertFalse(blocked.shatterEnabled);
		assertEquals(2, blocked.modeShatterFor);
	}

	@Test
	public void votingDisabledUsesHostChoicesAndStillTallies() {
		LobbyPlayerState host = player("host", true, true);
		host.modeForMask = PlayAlongLobbyVotes.MODE_SHATTER_BIT;
		host.challengeForMask = Challenges.STRONGER_BOSSES;
		host.modifierForMask = Modifiers.EVOLUTION;

		LobbyPlayerState p2 = player("p2", false, true);
		p2.modeForMask = PlayAlongLobbyVotes.MODE_STANDARD_BIT;
		p2.modeAgainstMask = PlayAlongLobbyVotes.MODE_SHATTER_BIT;
		p2.challengeForMask = Challenges.NO_SCROLLS;
		p2.challengeAgainstMask = Challenges.STRONGER_BOSSES;
		p2.modifierForMask = Modifiers.DEVOTION;
		p2.modifierAgainstMask = Modifiers.EVOLUTION;

		LobbyPlayerState p3 = player("p3", false, true);
		p3.challengeAgainstMask = Challenges.STRONGER_BOSSES;
		p3.modifierAgainstMask = Modifiers.EVOLUTION;

		ResolvedLobbyRules rules = PlayAlongLobbyVotes.resolve(
				Arrays.asList(p2, host, p3), false, true);

		assertTrue(rules.shatterEnabled);
		assertEquals(Challenges.STRONGER_BOSSES, rules.challenges);
		assertEquals(Modifiers.EVOLUTION, rules.modifiers);
		// Tallies are still computed across all players
		assertEquals(1, rules.modeShatterFor);
		assertEquals(1, rules.modeShatterAgainst);
		assertEquals(1, rules.challengeFor[challengeIndex(Challenges.STRONGER_BOSSES)]);
		assertEquals(2, rules.challengeAgainst[challengeIndex(Challenges.STRONGER_BOSSES)]);
		assertEquals(1, rules.modifierFor[modifierIndex(Modifiers.EVOLUTION)]);
		assertEquals(2, rules.modifierAgainst[modifierIndex(Modifiers.EVOLUTION)]);

		// With shatterAllowed = false and votingEnabled = false, shatterEnabled must stay false
		ResolvedLobbyRules blocked = PlayAlongLobbyVotes.resolve(
				Arrays.asList(host, p2), false, false);
		assertFalse(blocked.shatterEnabled);
		assertEquals(Challenges.STRONGER_BOSSES, blocked.challenges);
	}

	@Test
	public void nullAndEmptyInputsAndCanAutoStart() {
		ResolvedLobbyRules empty = PlayAlongLobbyVotes.resolve(null, true, true);
		assertFalse(empty.shatterEnabled);
		assertEquals(0, empty.challenges);
		assertEquals(0, empty.modifiers);

		ResolvedLobbyRules withNullPlayer = PlayAlongLobbyVotes.resolve(
				Collections.<LobbyPlayerState>singletonList(null), false, true);
		assertFalse(withNullPlayer.shatterEnabled);
		assertEquals(0, withNullPlayer.challenges);

		assertFalse(PlayAlongLobbyVotes.canAutoStart(null));
		assertFalse(PlayAlongLobbyVotes.canAutoStart(new ArrayList<LobbyPlayerState>()));
		assertFalse(PlayAlongLobbyVotes.canAutoStart(
				Collections.singletonList(player("host", true, true))));
		assertFalse(PlayAlongLobbyVotes.canAutoStart(
				Arrays.asList(player("host", true, true), player("p2", false, false))));
		assertFalse(PlayAlongLobbyVotes.canAutoStart(
				Arrays.asList(player("host", true, true), null)));
		assertTrue(PlayAlongLobbyVotes.canAutoStart(
				Arrays.asList(player("host", true, true), player("p2", false, true))));
	}
}
