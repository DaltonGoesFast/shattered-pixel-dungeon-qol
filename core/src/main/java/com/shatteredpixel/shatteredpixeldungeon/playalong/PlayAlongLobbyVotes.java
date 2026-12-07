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
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.LobbyPlayerState;

import java.util.List;

/**
 * Pure-Java tri-state lobby vote tallying and rule resolution for Play Along Mode.
 */
public final class PlayAlongLobbyVotes {

	public static final int MODE_STANDARD_BIT = 1;
	public static final int MODE_SHATTER_BIT = 2;
	public static final int MODE_ALL_MASK = MODE_STANDARD_BIT | MODE_SHATTER_BIT;

	private PlayAlongLobbyVotes() {}

	public static int allowedChallengeMask() {
		int mask = 0;
		for (int m : Challenges.MASKS) {
			mask |= m;
		}
		return mask;
	}

	public static int allowedModifierMask() {
		int mask = 0;
		for (int m : Modifiers.IMPLEMENTED_MASKS) {
			mask |= m;
		}
		return mask;
	}

	public static int sanitizeForMask(int forMask, int allowedMask) {
		return forMask & allowedMask;
	}

	public static int sanitizeAgainstMask(int forMask, int againstMask, int allowedMask) {
		return againstMask & allowedMask & ~sanitizeForMask(forMask, allowedMask);
	}

	public static class ResolvedLobbyRules {
		public boolean shatterEnabled;
		public int challenges;
		public int modifiers;
		public int modeStandardFor;
		public int modeStandardAgainst;
		public int modeShatterFor;
		public int modeShatterAgainst;
		public int[] challengeFor = new int[Challenges.MASKS.length];
		public int[] challengeAgainst = new int[Challenges.MASKS.length];
		public int[] modifierFor = new int[Modifiers.MASKS.length];
		public int[] modifierAgainst = new int[Modifiers.MASKS.length];
	}

	public static ResolvedLobbyRules resolve(List<LobbyPlayerState> players,
	                                           boolean votingEnabled,
	                                           boolean shatterAllowed) {
		ResolvedLobbyRules res = new ResolvedLobbyRules();
		int allowedChallenges = allowedChallengeMask();
		int allowedModifiers = allowedModifierMask();

		LobbyPlayerState host = null;
		if (players != null) {
			for (LobbyPlayerState p : players) {
				if (p == null) continue;
				if (host == null && p.isHost) {
					host = p;
				}

				int mFor = sanitizeForMask(p.modeForMask, MODE_ALL_MASK);
				int mAgainst = sanitizeAgainstMask(p.modeForMask, p.modeAgainstMask, MODE_ALL_MASK);
				if ((mFor & MODE_STANDARD_BIT) != 0) res.modeStandardFor++;
				if ((mAgainst & MODE_STANDARD_BIT) != 0) res.modeStandardAgainst++;
				if ((mFor & MODE_SHATTER_BIT) != 0) res.modeShatterFor++;
				if ((mAgainst & MODE_SHATTER_BIT) != 0) res.modeShatterAgainst++;

				int cFor = sanitizeForMask(p.challengeForMask, allowedChallenges);
				int cAgainst = sanitizeAgainstMask(p.challengeForMask, p.challengeAgainstMask, allowedChallenges);
				for (int i = 0; i < Challenges.MASKS.length; i++) {
					int bit = Challenges.MASKS[i];
					if ((cFor & bit) != 0) res.challengeFor[i]++;
					if ((cAgainst & bit) != 0) res.challengeAgainst[i]++;
				}

				int modFor = sanitizeForMask(p.modifierForMask, allowedModifiers);
				int modAgainst = sanitizeAgainstMask(p.modifierForMask, p.modifierAgainstMask, allowedModifiers);
				for (int i = 0; i < Modifiers.MASKS.length; i++) {
					int bit = Modifiers.MASKS[i];
					if ((modFor & bit) != 0) res.modifierFor[i]++;
					if ((modAgainst & bit) != 0) res.modifierAgainst[i]++;
				}
			}
		}

		if (!votingEnabled) {
			if (host != null) {
				res.challenges = sanitizeForMask(host.challengeForMask, allowedChallenges);
				res.modifiers = sanitizeForMask(host.modifierForMask, allowedModifiers);
				res.shatterEnabled = shatterAllowed
						&& (sanitizeForMask(host.modeForMask, MODE_ALL_MASK) & MODE_SHATTER_BIT) != 0;
			}
			return res;
		}

		int hostChalFor = host == null ? 0
				: sanitizeForMask(host.challengeForMask, allowedChallenges);
		int hostModFor = host == null ? 0
				: sanitizeForMask(host.modifierForMask, allowedModifiers);

		for (int i = 0; i < Challenges.MASKS.length; i++) {
			int bit = Challenges.MASKS[i];
			if ((bit & allowedChallenges) != 0
					&& winsBallot(res.challengeFor[i], res.challengeAgainst[i], (hostChalFor & bit) != 0)) {
				res.challenges |= bit;
			}
		}

		for (int i = 0; i < Modifiers.MASKS.length; i++) {
			int bit = Modifiers.MASKS[i];
			if ((bit & allowedModifiers) != 0
					&& winsBallot(res.modifierFor[i], res.modifierAgainst[i], (hostModFor & bit) != 0)) {
				res.modifiers |= bit;
			}
		}

		if (!shatterAllowed) {
			res.shatterEnabled = false;
		} else {
			int netStd = res.modeStandardFor - res.modeStandardAgainst;
			int netShatter = res.modeShatterFor - res.modeShatterAgainst;
			if (netShatter > netStd) {
				res.shatterEnabled = true;
			} else if (netStd > netShatter) {
				res.shatterEnabled = false;
			} else if (host != null) {
				int hmFor = sanitizeForMask(host.modeForMask, MODE_ALL_MASK);
				int hmAgainst = sanitizeAgainstMask(host.modeForMask, host.modeAgainstMask, MODE_ALL_MASK);
				int hostNetStd = ((hmFor & MODE_STANDARD_BIT) != 0 ? 1 : 0)
						- ((hmAgainst & MODE_STANDARD_BIT) != 0 ? 1 : 0);
				int hostNetShatter = ((hmFor & MODE_SHATTER_BIT) != 0 ? 1 : 0)
						- ((hmAgainst & MODE_SHATTER_BIT) != 0 ? 1 : 0);
				res.shatterEnabled = hostNetShatter > hostNetStd;
			} else {
				res.shatterEnabled = false;
			}
		}

		return res;
	}

	/** For wins outright. A tie follows the host's For vote, and stays off if the host did not vote For. */
	private static boolean winsBallot(int forCount, int againstCount, boolean hostVotedFor) {
		if (forCount > againstCount) return true;
		if (againstCount > forCount) return false;
		return hostVotedFor;
	}

	public static boolean canAutoStart(List<LobbyPlayerState> players) {
		if (players == null || players.size() < 2) return false;
		for (LobbyPlayerState p : players) {
			if (p == null || !p.ready) return false;
		}
		return true;
	}
}
