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

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.items.Item;
import com.shatteredpixel.shatteredpixeldungeon.items.bags.Bag;
import com.shatteredpixel.shatteredpixeldungeon.sprites.ItemSprite;
import com.shatteredpixel.shatteredpixeldungeon.sprites.ItemSpriteSheet;
import com.shatteredpixel.shatteredpixeldungeon.ui.InventoryPane;
import com.shatteredpixel.shatteredpixeldungeon.utils.GLog;
import com.watabou.utils.Bundle;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/**
 * Dedicated free bag tab holding all 10 {@link ShatterCommandItem}s for instant quickslot pinning.
 */
public class ShatterBag extends Bag {

	private static final ItemSprite.Glowing BAG_GLOW = new ItemSprite.Glowing(0x44FF66, 0.9f);

	{
		image = ItemSpriteSheet.POUCH;
		defaultAction = AC_OPEN;
		unique = true;
		bones = false;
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
	public int capacity() {
		return ShatterCommands.orderedCommands().length;
	}

	@Override
	public boolean canHold(Item item) {
		return item instanceof ShatterCommandItem && super.canHold(item);
	}

	@Override
	public ArrayList<String> actions(Hero hero) {
		ArrayList<String> actions = new ArrayList<>();
		if (!items.isEmpty()) {
			actions.add(AC_OPEN);
		}
		return actions;
	}

	@Override
	public void execute(Hero hero, String action) {
		if (AC_OPEN.equals(action) && !ShatterCommands.isActiveHere()) {
			GLog.w("Shatter Commands are off.");
			return;
		}
		super.execute(hero, action);
	}

	@Override
	public ItemSprite.Glowing glowing() {
		return ShatterCommands.isActiveHere() ? BAG_GLOW : null;
	}

	@Override
	public String name() {
		return "Shatter Bag";
	}

	@Override
	public String desc() {
		return "Holds all Shatter Commands fueled by Green Energy ("
				+ ShatterCommands.charges() + "/" + ShatterCommands.cap()
				+ ").\n\nTap any command here to inspect its effect and cost, or long-press to pin it to a quickslot for 0-turn instant casting.";
	}

	/** Ensure all 10 Shatter commands exist in canonical order without breaking existing quickslot bindings. */
	public void ensurePopulated() {
		Map<String, ShatterCommandItem> existing = new HashMap<>();
		for (Item item : items) {
			if (item instanceof ShatterCommandItem) {
				ShatterCommandItem cmd = (ShatterCommandItem) item;
				existing.putIfAbsent(cmd.commandId(), cmd);
			}
		}
		ArrayList<Item> ordered = new ArrayList<>();
		for (String cmdId : ShatterCommands.orderedCommands()) {
			ShatterCommandItem token = existing.get(cmdId);
			if (token == null) {
				token = new ShatterCommandItem(cmdId);
			}
			ordered.add(token);
		}
		items.clear();
		items.addAll(ordered);
	}

	@Override
	public void restoreFromBundle(Bundle bundle) {
		super.restoreFromBundle(bundle);
		ensurePopulated();
	}

	/**
	 * Ensure the hero owns a populated Shatter Bag whenever Shatter Mode is active.
	 * When Shatter is toggled off mid-run, the bag remains parked (taking 0 backpack slots)
	 * so quickslotted commands stay bound (rendered dimmed) until Shatter turns back on.
	 */
	public static void syncWithHero(Hero hero) {
		if (hero == null || hero.belongings == null || hero.belongings.backpack == null) {
			return;
		}
		ShatterBag existing = null;
		for (Item item : hero.belongings.backpack.items) {
			if (item instanceof ShatterBag) {
				existing = (ShatterBag) item;
				break;
			}
		}
		if (ShatterCommands.isActiveHere()) {
			if (existing == null) {
				existing = new ShatterBag();
				existing.ensurePopulated();
				existing.owner = hero;
				hero.belongings.backpack.items.add(existing);
			} else {
				existing.owner = hero;
				existing.ensurePopulated();
			}
		}
		try {
			if (Dungeon.quickslot != null) {
				Item.updateQuickslot();
			}
			InventoryPane.refresh();
		} catch (Throwable ignored) {
		}
	}
}
