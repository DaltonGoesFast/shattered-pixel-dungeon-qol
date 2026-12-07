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

package com.shatteredpixel.shatteredpixeldungeon.scenes;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.SPDSettings;
import com.shatteredpixel.shatteredpixeldungeon.actors.Actor;
import com.shatteredpixel.shatteredpixeldungeon.actors.Char;
import com.shatteredpixel.shatteredpixeldungeon.items.Item;
import com.shatteredpixel.shatteredpixeldungeon.mechanics.Ballistica;
import com.shatteredpixel.shatteredpixeldungeon.tiles.DungeonTilemap;
import com.shatteredpixel.shatteredpixeldungeon.ui.InventoryPane;
import com.shatteredpixel.shatteredpixeldungeon.ui.QuickSlotButton;
import com.watabou.input.PointerEvent;
import com.watabou.noosa.Camera;
import com.watabou.noosa.ColorBlock;
import com.watabou.noosa.Group;
import com.watabou.utils.PointF;

import java.util.ArrayList;

/**
 * Mouse / pointer version of {@link TileCursor}'s aim reticle + throw path.
 * Gated by {@link SPDSettings#aimTrajectoryPreview()}. Skips when the keyboard
 * tile cursor is already aiming so the two never double-draw.
 */
public class AimTrajectoryPreview extends Group {

	private static final int COLOR_BORDER = 0xFFFFFF88;

	private final ColorBlock[] borders = new ColorBlock[4];
	private final ArrayList<ColorBlock> dots = new ArrayList<>();
	private float pulseTime = 0f;

	public AimTrajectoryPreview() {
		for (int i = 0; i < 4; i++) {
			borders[i] = new ColorBlock(1, 1, COLOR_BORDER);
			borders[i].visible = false;
			add(borders[i]);
		}
		visible = false;
	}

	@Override
	public Camera camera() {
		return Camera.main;
	}

	@Override
	public void update() {
		super.update();
		pulseTime += com.watabou.noosa.Game.elapsed;

		if (!SPDSettings.aimTrajectoryPreview()
				|| Dungeon.hero == null
				|| Dungeon.level == null
				|| GameScene.showingWindow()) {
			hideAll();
			return;
		}

		// Keyboard TileCursor AIM already draws the same visuals.
		TileCursor tc = GameScene.tileCursor();
		if (tc != null && tc.isActive() && tc.mode() == TileCursor.Mode.AIM) {
			hideAll();
			return;
		}

		if (!GameScene.isCellTargeting() && QuickSlotButton.getTargetingItem() == null
				&& InventoryPane.getTargetingItem() == null) {
			hideAll();
			return;
		}

		int cell = hoverCell();
		if (cell < 0 || !Dungeon.level.insideMap(cell) || cell == Dungeon.hero.pos) {
			hideAll();
			return;
		}

		Item item = resolveItem();
		int targetCell = cell;
		Char ch = Actor.findChar(cell);
		if (ch != null && ch.alignment != Char.Alignment.ALLY && Dungeon.level.heroFOV[ch.pos]) {
			int aimed = item != null ? QuickSlotButton.autoAim(ch, item) : QuickSlotButton.autoAim(ch);
			if (aimed != -1) {
				targetCell = aimed;
			}
		}

		int props = TileCursor.trajectoryCollisionProperties(item, targetCell);
		int maxDist = TileCursor.trajectoryMaxDistance(item);
		Ballistica shot = Ballistica.preview(Dungeon.hero.pos, targetCell, props);
		int reticle = TileCursor.visibleAimCell(targetCell, shot);

		visible = true;
		float alpha = 0.72f + 0.28f * (float) Math.sin(pulseTime * 7f);
		layoutBorder(reticle, alpha);
		layoutTrajectory(shot, maxDist);
	}

	private Item resolveItem() {
		Item item = QuickSlotButton.getTargetingItem();
		if (item != null) return item;
		item = InventoryPane.getTargetingItem();
		if (item != null) return item;
		return Item.curItem();
	}

	private int hoverCell() {
		PointF hover = PointerEvent.currentHoverPos();
		if (hover == null || Camera.main == null) {
			Char last = QuickSlotButton.lastTarget;
			if (last != null && last.isAlive() && Dungeon.level.heroFOV[last.pos]) {
				return last.pos;
			}
			return -1;
		}
		CellSelector sel = GameScene.cellSelectorInstance();
		if (sel != null && sel.target instanceof DungeonTilemap) {
			return ((DungeonTilemap) sel.target).screenToTile((int) hover.x, (int) hover.y, true);
		}
		// Fallback without wall-assist if selector isn't ready
		PointF p = Camera.main.screenToCamera((int) hover.x, (int) hover.y);
		int x = (int) (p.x / DungeonTilemap.SIZE);
		int y = (int) (p.y / DungeonTilemap.SIZE);
		if (x < 0 || y < 0 || x >= Dungeon.level.width() || y >= Dungeon.level.height()) {
			return -1;
		}
		return x + y * Dungeon.level.width();
	}

	private void layoutBorder(int cell, float alpha) {
		PointF tl = DungeonTilemap.tileToWorld(cell);
		float s = DungeonTilemap.SIZE;
		float t = 1.5f;
		borders[0].x = tl.x;         borders[0].y = tl.y;         borders[0].size(s, t);
		borders[1].x = tl.x;         borders[1].y = tl.y + s - t; borders[1].size(s, t);
		borders[2].x = tl.x;         borders[2].y = tl.y;         borders[2].size(t, s);
		borders[3].x = tl.x + s - t; borders[3].y = tl.y;         borders[3].size(t, s);
		for (ColorBlock b : borders) {
			b.color(COLOR_BORDER);
			b.alpha(alpha);
			b.visible = true;
		}
	}

	private void layoutTrajectory(Ballistica b, int maxDist) {
		for (ColorBlock dot : dots) {
			dot.visible = false;
		}
		int count = Math.min(Math.min(b.dist, b.path.size() - 1), maxDist);
		int dotIdx = 0;
		for (int i = 1; i <= count; i++) {
			int pathCell = b.path.get(i);
			if (!Dungeon.level.visited[pathCell] && !Dungeon.level.mapped[pathCell]) {
				continue;
			}
			ColorBlock dot;
			if (dotIdx < dots.size()) {
				dot = dots.get(dotIdx);
			} else {
				dot = new ColorBlock(3, 3, 0xAAFFDD44);
				dots.add(dot);
				addToBack(dot);
			}
			dotIdx++;
			PointF c = DungeonTilemap.tileCenterToWorld(pathCell);
			boolean isCollision = (i == count);
			dot.size(isCollision ? 4 : 2.5f, isCollision ? 4 : 2.5f);
			dot.x = c.x - dot.width() / 2f;
			dot.y = c.y - dot.height() / 2f;
			dot.color(isCollision ? 0xDDFF4433 : 0xAAFFDD44);
			dot.visible = true;
		}
	}

	private void hideAll() {
		visible = false;
		for (ColorBlock b : borders) {
			b.visible = false;
		}
		for (ColorBlock dot : dots) {
			dot.visible = false;
		}
	}
}
