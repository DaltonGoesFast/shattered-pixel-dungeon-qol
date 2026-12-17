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

import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.items.Item;
import com.shatteredpixel.shatteredpixeldungeon.sprites.ItemSprite;
import com.shatteredpixel.shatteredpixeldungeon.utils.GLog;
import com.watabou.utils.Bundle;

import java.util.ArrayList;

/**
 * Quickslottable Shatter Command token stored inside {@link ShatterBag}.
 * Casting consumes 0 turns and spends Green Energy to hit all other living racers.
 */
public class ShatterCommandItem extends Item {

	public static final String AC_CAST = "CAST";

	private static final String BUNDLE_CMD = "shatter_cmd";
	private static final ItemSprite.Glowing AFFORDABLE_GLOW = new ItemSprite.Glowing(0x44FF66, 0.8f);

	private String commandId = ShatterCommands.CMD_TRAP;

	public ShatterCommandItem() {
		this(ShatterCommands.CMD_TRAP);
	}

	public ShatterCommandItem(String commandId) {
		this.commandId = (commandId != null && !commandId.isEmpty())
				? commandId : ShatterCommands.CMD_TRAP;
		this.image = ShatterCommands.iconOf(this.commandId);
		this.defaultAction = AC_CAST;
		this.unique = true;
		this.bones = false;
	}

	public String commandId() {
		return commandId;
	}

	public boolean isCastableNow() {
		return ShatterCommands.canAfford(commandId) && !ShatterCommands.inJoinGrace();
	}

	@Override
	public boolean keptThroughLostInventory() {
		return true;
	}

	@Override
	public boolean isUpgradable() {
		return false;
	}

	@Override
	public boolean isIdentified() {
		return true;
	}

	@Override
	public int value() {
		return 0;
	}

	@Override
	public ArrayList<String> actions(Hero hero) {
		ArrayList<String> actions = new ArrayList<>();
		actions.add(AC_CAST);
		return actions;
	}

	@Override
	public String actionName(String action, Hero hero) {
		if (AC_CAST.equals(action)) {
			return "Cast (" + ShatterCommands.costOf(commandId) + ")";
		}
		return super.actionName(action, hero);
	}

	@Override
	public void execute(Hero hero, String action) {
		if (!AC_CAST.equals(action)) {
			return;
		}
		// 0-turn instant cast: never call hero.spend(...)
		if (ShatterCommands.inJoinGrace()) {
			GLog.w("Join grace active — descend a floor to start casting Shatter.");
			updateQuickslot();
			return;
		}
		String err = ShatterCommands.cast(commandId);
		if (err != null) {
			GLog.w(err);
		}
		updateQuickslot();
	}

	@Override
	public String status() {
		return Integer.toString(ShatterCommands.costOf(commandId));
	}

	@Override
	public ItemSprite.Glowing glowing() {
		return isCastableNow() ? AFFORDABLE_GLOW : null;
	}

	@Override
	public String name() {
		return "Shatter: " + ShatterCommands.titleOf(commandId);
	}

	@Override
	public String desc() {
		int cost = ShatterCommands.costOf(commandId);
		StringBuilder sb = new StringBuilder();
		sb.append(ShatterCommands.descriptionOf(commandId));
		sb.append("\n\nCost: ").append(cost).append(" Green Energy");
		sb.append(" (you have ").append(ShatterCommands.charges())
				.append("/").append(ShatterCommands.cap()).append(").");
		if (!ShatterCommands.isActiveHere()) {
			sb.append("\n\nShatter Commands are currently OFF.");
		} else if (ShatterCommands.inJoinGrace()) {
			sb.append("\n\nLocked during join grace — descend a floor first.");
		} else if (cost > ShatterCommands.cap()) {
			sb.append("\n\nRequires a deeper chapter (cap ").append(cost).append("+).");
		}
		sb.append("\n\nTip: Long-press to pin this command to a quickslot for 0-turn instant casting.");
		return sb.toString();
	}

	@Override
	public boolean isSimilar(Item item) {
		return item instanceof ShatterCommandItem
				&& commandId.equals(((ShatterCommandItem) item).commandId);
	}

	@Override
	public void storeInBundle(Bundle bundle) {
		super.storeInBundle(bundle);
		bundle.put(BUNDLE_CMD, commandId);
	}

	@Override
	public void restoreFromBundle(Bundle bundle) {
		super.restoreFromBundle(bundle);
		if (bundle.contains(BUNDLE_CMD)) {
			String loaded = bundle.getString(BUNDLE_CMD);
			if (loaded != null && !loaded.isEmpty()) {
				commandId = loaded;
			}
		}
		image = ShatterCommands.iconOf(commandId);
		defaultAction = AC_CAST;
		unique = true;
		bones = false;
	}
}
