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
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroClass;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.LobbyPlayerState;
import com.shatteredpixel.shatteredpixeldungeon.scenes.PixelScene;
import com.shatteredpixel.shatteredpixeldungeon.ui.Icons;
import com.shatteredpixel.shatteredpixeldungeon.ui.RenderedTextBlock;
import com.shatteredpixel.shatteredpixeldungeon.ui.ScrollPane;
import com.shatteredpixel.shatteredpixeldungeon.ui.Window;
import com.shatteredpixel.shatteredpixeldungeon.windows.IconTitle;
import com.watabou.noosa.ui.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Read-only breakdown of one lobby player's Mode, Challenge, and Pact votes.
 */
public class WndLobbyPlayerVotes extends Window {

	private static final int WIDTH = 132;
	private static final int GAP = 2;
	private static final int COLOR_FOR = 0x55FF55;
	private static final int COLOR_AGAINST = 0xFF6666;
	private static final int COLOR_MUTED = 0xAAAAAA;

	public WndLobbyPlayerVotes(LobbyPlayerState player, boolean votingEnabled) {
		super();

		LobbyPlayerState p = player != null ? player : new LobbyPlayerState();
		HeroClass heroClass = parseHeroClass(p.heroClass);
		String rawName = (p.username != null && !p.username.trim().isEmpty())
				? p.username.trim()
				: heroClass.title();
		String titleText = p.isHost ? "* " + rawName : rawName;

		IconTitle title = new IconTitle(Icons.get(heroClass), titleText);
		title.setRect(0, 0, WIDTH, 0);
		add(title);

		float y = title.bottom() + GAP;

		String roleText = Messages.get(this, p.isHost ? "host_badge" : "client_badge");
		String readyText = Messages.get(this, p.ready ? "ready" : "not_ready");
		RenderedTextBlock statusLine = PixelScene.renderTextBlock(
				Messages.get(this, "status_line", roleText, readyText), 6);
		statusLine.hardlight(p.ready ? COLOR_FOR : COLOR_MUTED);
		statusLine.maxWidth(WIDTH);
		statusLine.setPos(0, y);
		PixelScene.align(statusLine);
		add(statusLine);
		y = statusLine.bottom() + GAP;

		if (!votingEnabled) {
			RenderedTextBlock note = PixelScene.renderTextBlock(
					Messages.get(this, "voting_disabled_note"), 6);
			note.hardlight(0xFFCC66);
			note.maxWidth(WIDTH);
			note.setPos(0, y);
			PixelScene.align(note);
			add(note);
			y = note.bottom() + GAP;
		}

		float listTop = y + 1;
		Component content = new Component();
		ScrollPane pane = new ScrollPane(content);
		add(pane);

		float pos = populateVotes(content, p);
		content.setSize(WIDTH, Math.max(pos, 1));

		int maxListH = Math.max(40, (int) (PixelScene.uiCamera.height - chrome.marginVer() - listTop - 12));
		int listH = Math.min(maxListH, Math.max(24, (int) Math.ceil(pos)));

		resize(WIDTH, (int) Math.ceil(listTop + listH));
		pane.setRect(0, listTop, WIDTH, listH);
		pane.scrollTo(0, 0);
	}

	private float populateVotes(Component content, LobbyPlayerState p) {
		List<VoteEntry> modeEntries = collectModeEntries(p);
		List<VoteEntry> chalEntries = collectChallengeEntries(p);
		List<VoteEntry> pactEntries = collectPactEntries(p);

		float pos = 0;
		if (modeEntries.isEmpty() && chalEntries.isEmpty() && pactEntries.isEmpty()) {
			RenderedTextBlock empty = PixelScene.renderTextBlock(Messages.get(this, "all_neutral"), 7);
			empty.hardlight(COLOR_MUTED);
			empty.setPos((WIDTH - empty.width()) / 2f, 6);
			PixelScene.align(empty);
			content.add(empty);
			return empty.bottom() + 6;
		}

		pos = appendSection(content, pos, Messages.get(this, "section_mode"), modeEntries);
		pos = appendSection(content, pos, Messages.get(this, "section_challenges"), chalEntries);
		pos = appendSection(content, pos, Messages.get(this, "section_pacts"), pactEntries);
		return pos + 2;
	}

	private float appendSection(Component content, float pos, String header, List<VoteEntry> entries) {
		if (entries.isEmpty()) return pos;
		if (pos > 0) pos += 3;

		RenderedTextBlock hdr = PixelScene.renderTextBlock(header, 7);
		hdr.hardlight(TITLE_COLOR);
		hdr.setPos(0, pos);
		PixelScene.align(hdr);
		content.add(hdr);
		pos = hdr.bottom() + 1;

		for (VoteEntry entry : entries) {
			String prefix = entry.isFor ? "+ " : "- ";
			RenderedTextBlock row = PixelScene.renderTextBlock(prefix + entry.label, 6);
			row.hardlight(entry.isFor ? COLOR_FOR : COLOR_AGAINST);
			row.maxWidth(WIDTH - 4);
			row.setPos(2, pos);
			PixelScene.align(row);
			content.add(row);
			pos = row.bottom() + 1;
		}
		return pos;
	}

	private List<VoteEntry> collectModeEntries(LobbyPlayerState p) {
		List<VoteEntry> out = new ArrayList<>();
		int mFor = PlayAlongLobbyVotes.sanitizeForMask(p.modeForMask, PlayAlongLobbyVotes.MODE_ALL_MASK);
		int mAgainst = PlayAlongLobbyVotes.sanitizeAgainstMask(
				p.modeForMask, p.modeAgainstMask, PlayAlongLobbyVotes.MODE_ALL_MASK);

		addBitEntry(out, mFor, mAgainst, PlayAlongLobbyVotes.MODE_STANDARD_BIT,
				Messages.get(this, "mode_standard"));
		addBitEntry(out, mFor, mAgainst, PlayAlongLobbyVotes.MODE_SHATTER_BIT,
				Messages.get(this, "mode_shatter"));
		return out;
	}

	private List<VoteEntry> collectChallengeEntries(LobbyPlayerState p) {
		List<VoteEntry> out = new ArrayList<>();
		int allowed = PlayAlongLobbyVotes.allowedChallengeMask();
		int cFor = PlayAlongLobbyVotes.sanitizeForMask(p.challengeForMask, allowed);
		int cAgainst = PlayAlongLobbyVotes.sanitizeAgainstMask(p.challengeForMask, p.challengeAgainstMask, allowed);

		for (int i = 0; i < Challenges.MASKS.length; i++) {
			int bit = Challenges.MASKS[i];
			String name = Messages.titleCase(Messages.get(Challenges.class, Challenges.NAME_IDS[i]));
			addBitEntry(out, cFor, cAgainst, bit, name);
		}
		return out;
	}

	private List<VoteEntry> collectPactEntries(LobbyPlayerState p) {
		List<VoteEntry> out = new ArrayList<>();
		int allowed = PlayAlongLobbyVotes.allowedModifierMask();
		int mFor = PlayAlongLobbyVotes.sanitizeForMask(p.modifierForMask, allowed);
		int mAgainst = PlayAlongLobbyVotes.sanitizeAgainstMask(p.modifierForMask, p.modifierAgainstMask, allowed);

		int[][] groups = { Modifiers.HERO_PACTS, Modifiers.FOES_PACTS, Modifiers.SPOILS_PACTS };
		for (int[] group : groups) {
			for (int bit : group) {
				if (!Modifiers.isImplemented(bit)) continue;
				String id = Modifiers.idForMask(bit);
				if (id == null) continue;
				String name = Messages.titleCase(Messages.get(Modifiers.class, id));
				addBitEntry(out, mFor, mAgainst, bit, name);
			}
		}
		return out;
	}

	private static void addBitEntry(List<VoteEntry> out, int forMask, int againstMask, int bit, String label) {
		if ((forMask & bit) != 0) {
			out.add(new VoteEntry(true, label));
		} else if ((againstMask & bit) != 0) {
			out.add(new VoteEntry(false, label));
		}
	}

	private static HeroClass parseHeroClass(String raw) {
		if (raw != null && !raw.trim().isEmpty()) {
			try {
				return HeroClass.valueOf(raw.trim().toUpperCase(Locale.ROOT));
			} catch (IllegalArgumentException ignored) {
			}
		}
		return HeroClass.WARRIOR;
	}

	private static final class VoteEntry {
		final boolean isFor;
		final String label;

		VoteEntry(boolean isFor, String label) {
			this.isFor = isFor;
			this.label = label;
		}
	}
}
