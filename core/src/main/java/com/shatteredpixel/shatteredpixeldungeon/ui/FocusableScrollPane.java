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

package com.shatteredpixel.shatteredpixeldungeon.ui;

import java.util.List;

/**
 * Implemented by custom ScrollPane subclasses whose items are hit-tested manually in
 * {@link ScrollPane#onClick(float, float)} rather than being {@link Button} children.
 */
public interface FocusableScrollPane {

	List<ScrollFocusItem> collectFocusItems();

	class ScrollFocusItem {
		public final ScrollPane pane;
		public final float x;
		public final float y;
		public final float w;
		public final float h;
		public final boolean enabled;
		public final String label;
		public final Runnable onConfirm;
		public final Runnable onSecondary;
		public final Object identity;

		public ScrollFocusItem(ScrollPane pane, float x, float y, float w, float h,
				boolean enabled, String label, Runnable onConfirm, Runnable onSecondary, Object identity) {
			this.pane = pane;
			this.x = x;
			this.y = y;
			this.w = w;
			this.h = h;
			this.enabled = enabled;
			this.label = label;
			this.onConfirm = onConfirm;
			this.onSecondary = onSecondary;
			this.identity = identity;
		}
	}
}
