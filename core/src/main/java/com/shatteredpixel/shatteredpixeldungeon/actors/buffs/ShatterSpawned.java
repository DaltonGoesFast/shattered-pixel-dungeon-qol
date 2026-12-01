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
 * along with this program. If not, see <http://www.gnu.org/licenses/>
 */

package com.shatteredpixel.shatteredpixeldungeon.actors.buffs;

import com.shatteredpixel.shatteredpixeldungeon.ui.BuffIndicator;

/**
 * Marks a mob placed by Shatter Commands Spawn / Champion.
 * Their deaths award no Shatter charges. Unlike {@link ChatSpawned}, this does not change XP.
 */
public class ShatterSpawned extends Buff {

	{
		type = buffType.NEUTRAL;
		announced = false;
		revivePersists = true;
	}

	/** White champion aura, same ray treatment as a chat-spawned mob. */
	private static final int AURA_COLOR = 0xFFFFFF;
	private static final int AURA_RAYS = 5;

	@Override
	public int icon() {
		return BuffIndicator.NONE;
	}

	@Override
	public void fx(boolean on) {
		if (target.sprite == null) return;
		if (on) target.sprite.aura(AURA_COLOR, AURA_RAYS);
		else target.sprite.clearAura(AURA_COLOR);
	}
}
