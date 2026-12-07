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

import com.badlogic.gdx.Input;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.SPDAction;
import com.shatteredpixel.shatteredpixeldungeon.SPDSettings;
import com.shatteredpixel.shatteredpixeldungeon.actors.Actor;
import com.shatteredpixel.shatteredpixeldungeon.actors.Char;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Mob;
import com.shatteredpixel.shatteredpixeldungeon.items.Heap;
import com.shatteredpixel.shatteredpixeldungeon.items.Item;
import com.shatteredpixel.shatteredpixeldungeon.items.spells.TargetedSpell;
import com.shatteredpixel.shatteredpixeldungeon.items.wands.Wand;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.melee.MagesStaff;
import com.shatteredpixel.shatteredpixeldungeon.levels.Terrain;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.Trap;
import com.shatteredpixel.shatteredpixeldungeon.mechanics.Ballistica;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.plants.Plant;
import com.shatteredpixel.shatteredpixeldungeon.tiles.DungeonTilemap;
import com.shatteredpixel.shatteredpixeldungeon.ui.InputMode;
import com.shatteredpixel.shatteredpixeldungeon.ui.InventoryPane;
import com.shatteredpixel.shatteredpixeldungeon.ui.QuickSlotButton;
import com.shatteredpixel.shatteredpixeldungeon.ui.Toolbar;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndInfoCell;
import com.watabou.input.ControllerHandler;
import com.watabou.input.GameAction;
import com.watabou.input.KeyBindings;
import com.watabou.input.KeyEvent;
import com.watabou.input.PointerEvent;
import com.watabou.noosa.Camera;
import com.watabou.noosa.ColorBlock;
import com.watabou.noosa.Game;
import com.watabou.noosa.Group;
import com.watabou.utils.Point;
import com.watabou.utils.PointF;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Locale;

/**
 * World-space tile cursor for keyboard-only and native controller aiming, examining,
 * target cycling, and free-look / walk-to-tile navigation.
 */
public class TileCursor extends Group {

	public enum Mode {
		NONE,
		AIM,
		EXAMINE,
		FREE_LOOK
	}

	private static final int COLOR_AIM       = 0xFFFF5533;
	private static final int COLOR_EXAMINE   = 0xFF44DDFF;
	private static final int COLOR_FREE_LOOK = 0xFFFFFF88;

	private Mode mode = Mode.NONE;
	private CellSelector.Listener activeListener = null;
	private int cell = -1;
	private Char autoAimChar = null;
	private boolean manuallyMoved = false;
	private int cycleIndex = -1;

	private final ColorBlock[] borders = new ColorBlock[4];
	private final ArrayList<ColorBlock> trajectoryDots = new ArrayList<>();
	private float pulseTime = 0f;

	// Directional hold-repeat state (keyboard + controller stick)
	private GameAction heldDir1 = SPDAction.NONE;
	private GameAction heldDir2 = SPDAction.NONE;
	private GameAction stickDir = SPDAction.NONE;
	private float repeatTimer = 0f;
	private boolean repeatArmed = false;

	public TileCursor() {
		super();
		for (int i = 0; i < 4; i++) {
			borders[i] = new ColorBlock(1, 1, COLOR_AIM);
			borders[i].visible = false;
			add(borders[i]);
		}
		visible = false;
	}

	@Override
	public Camera camera() {
		return Camera.main;
	}

	public boolean isActive() {
		return mode != Mode.NONE && cell != -1 && Dungeon.level != null;
	}

	public Mode mode() {
		return mode;
	}

	public int cell() {
		return cell;
	}

	public void deactivate() {
		mode = Mode.NONE;
		activeListener = null;
		cell = -1;
		autoAimChar = null;
		manuallyMoved = false;
		cycleIndex = -1;
		clearHold();
		visible = false;
		for (ColorBlock b : borders) b.visible = false;
		hideTrajectory();
	}

	public void onCellSelectorChanged(CellSelector.Listener listener, boolean isDefault) {
		if (listener == null || isDefault) {
			if (mode == Mode.AIM || mode == Mode.EXAMINE) {
				deactivate();
				if (Dungeon.hero != null && Dungeon.hero.sprite != null && Camera.main != null) {
					Camera.main.panTo(Dungeon.hero.sprite.center(), 10f);
				}
			}
			return;
		}

		if (Dungeon.level == null || Dungeon.hero == null || !InputMode.isFocusNavigationActive()) {
			deactivate();
			return;
		}

		activeListener = listener;
		boolean examining = Toolbar.getInstance() != null && Toolbar.getInstance().examining;
		mode = examining ? Mode.EXAMINE : Mode.AIM;
		manuallyMoved = false;
		autoAimChar = null;
		cycleIndex = -1;
		clearHold();

		if (mode == Mode.AIM) {
			Char target = findInitialAimTarget();
			if (target != null) {
				cell = target.pos;
				autoAimChar = target;
				QuickSlotButton.target(target);
			} else {
				cell = Dungeon.hero.pos;
			}
		} else {
			cell = Dungeon.hero.pos;
		}

		visible = true;
		updateVisuals();
		panToCursor();
		updateSubtitle();
	}

	public void toggleFreeLook() {
		if (Dungeon.hero == null || !Dungeon.hero.ready || Dungeon.level == null) return;
		if (mode == Mode.AIM || mode == Mode.EXAMINE) return;

		if (mode == Mode.FREE_LOOK) {
			deactivate();
			GameScene.updatePromptSubtitle(null);
			if (Dungeon.hero.sprite != null && Camera.main != null) {
				Camera.main.panTo(Dungeon.hero.sprite.center(), 10f);
			}
			return;
		}

		if (!InputMode.isFocusNavigationActive()) {
			return;
		}

		mode = Mode.FREE_LOOK;
		cell = Dungeon.hero.pos;
		autoAimChar = null;
		manuallyMoved = false;
		cycleIndex = -1;
		clearHold();
		visible = true;
		updateVisuals();
		panToCursor();
		GameScene.promptExternal(Messages.get(TileCursor.class, "free_look_prompt"));
		updateSubtitle();
	}

	private Char findInitialAimTarget() {
		Char last = QuickSlotButton.lastTarget;
		if (last != null
				&& Actor.chars().contains(last)
				&& last.isAlive()
				&& last.alignment != Char.Alignment.ALLY
				&& Dungeon.level.heroFOV[last.pos]) {
			return last;
		}
		ArrayList<Mob> enemies = visibleEnemiesSorted();
		return enemies.isEmpty() ? null : enemies.get(0);
	}

	private ArrayList<Mob> visibleEnemiesSorted() {
		ArrayList<Mob> list = new ArrayList<>();
		if (Dungeon.hero == null) return list;
		int count = Dungeon.hero.visibleEnemies();
		for (int i = 0; i < count; i++) {
			Mob m = Dungeon.hero.visibleEnemy(i);
			if (m != null && m.isAlive()) {
				list.add(m);
			}
		}
		list.sort(Comparator.comparingInt(m -> Dungeon.level.distance(Dungeon.hero.pos, m.pos)));
		return list;
	}

	private ArrayList<Integer> visiblePoisSorted() {
		ArrayList<Integer> pois = new ArrayList<>();
		if (Dungeon.level == null || Dungeon.hero == null) return pois;

		for (Mob m : visibleEnemiesSorted()) {
			if (!pois.contains(m.pos)) pois.add(m.pos);
		}
		for (Heap h : Dungeon.level.heaps.valueList()) {
			if (h.seen && !pois.contains(h.pos)) {
				pois.add(h.pos);
			}
		}
		for (Trap t : Dungeon.level.traps.valueList()) {
			if (t.visible && Dungeon.level.heroFOV[t.pos] && !pois.contains(t.pos)) {
				pois.add(t.pos);
			}
		}
		for (Plant p : Dungeon.level.plants.valueList()) {
			if (Dungeon.level.heroFOV[p.pos] && !pois.contains(p.pos)) {
				pois.add(p.pos);
			}
		}
		int len = Dungeon.level.length();
		for (int c = 0; c < len; c++) {
			if (!Dungeon.level.heroFOV[c]) continue;
			int t = Dungeon.level.map[c];
			if (t == Terrain.ENTRANCE || t == Terrain.EXIT || t == Terrain.LOCKED_EXIT
					|| t == Terrain.UNLOCKED_EXIT || t == Terrain.ALCHEMY
					|| t == Terrain.WELL || t == Terrain.STATUE_SP) {
				if (!pois.contains(c)) pois.add(c);
			}
		}
		pois.sort(Comparator.comparingInt(c -> Dungeon.level.distance(Dungeon.hero.pos, c)));
		if (!pois.contains(Dungeon.hero.pos)) {
			pois.add(Dungeon.hero.pos);
		}
		return pois;
	}

	public boolean onKeyEvent(KeyEvent event) {
		if (!isActive() || Dungeon.level == null || Dungeon.hero == null) return false;

		GameAction action = InputMode.resolveAction(event);

		// Handle directional hold/release
		Point dir = InputMode.navigationDirection(event);
		if (!dir.isZero()) {
			GameAction dirAction = !InputMode.directionFromAction(action).isZero() ? action : directionActionFor(dir);
			if (event.pressed) {
				if (heldDir1 == SPDAction.NONE) {
					heldDir1 = dirAction;
					stepCombinedHeld();
					armRepeat();
				} else if (heldDir2 == SPDAction.NONE && heldDir2 != dirAction && heldDir1 != dirAction) {
					heldDir2 = dirAction;
					stepCombinedHeld();
					armRepeat();
				}
			} else {
				if (heldDir1 == dirAction) {
					heldDir1 = heldDir2;
					heldDir2 = SPDAction.NONE;
				} else if (heldDir2 == dirAction) {
					heldDir2 = SPDAction.NONE;
				}
				if (heldDir1 == SPDAction.NONE) {
					repeatArmed = false;
				}
			}
			return true;
		}

		// Handle press-to-trigger actions on release (matches SPD Button semantics) or press cleanly
		if (event.pressed) {
			// Swallow confirm/secondary/cycle/examine/back presses so underlying CellSelector/MenuPane doesn't double-fire
			if (InputMode.isConfirmAction(event, true)
					|| InputMode.isBackAction(event)
					|| InputMode.isSecondaryAction(event)
					|| InputMode.isTabNext(event)
					|| InputMode.isTabPrev(event)
					|| action == SPDAction.EXAMINE
					|| action == SPDAction.SEARCH
					|| InputMode.isCursorModeAction(event)) {
				return true;
			}
			return false;
		}

		if (InputMode.isBackAction(event) || (mode == Mode.FREE_LOOK && InputMode.isCursorModeAction(event))) {
			if (mode == Mode.FREE_LOOK) {
				toggleFreeLook();
			} else {
				deactivate();
				GameScene.cancel();
			}
			return true;
		}

		if (InputMode.isConfirmAction(event, true)) {
			confirmSelection();
			return true;
		}

		if (InputMode.isTabNext(event)) {
			cycleTarget(+1);
			return true;
		}
		if (InputMode.isTabPrev(event)) {
			cycleTarget(-1);
			return true;
		}

		// Vanilla double-tap E searches. The cursor starts on the hero, so a second E
		// before any move is that search, not an inspect of the hero.
		if (action == SPDAction.SEARCH
				|| (action == SPDAction.EXAMINE && mode == Mode.EXAMINE
					&& !manuallyMoved && cell == Dungeon.hero.pos)) {
			if (Toolbar.getInstance() != null) {
				Toolbar.getInstance().searchSecretDoors();
			}
			return true;
		}

		if (action == SPDAction.EXAMINE || (mode == Mode.AIM && InputMode.isSecondaryAction(event))) {
			// Inspect current tile without canceling active aiming!
			GameScene.examineCell(cell);
			return true;
		}

		if (mode == Mode.FREE_LOOK && InputMode.isSecondaryAction(event)) {
			int target = cell;
			deactivate();
			GameScene.updatePromptSubtitle(null);
			moveHoverToCell(target);
			GameScene.triggerDefaultRightClick(target);
			return true;
		}

		return false;
	}

	private static GameAction directionActionFor(Point dir) {
		if (dir.x == 0 && dir.y < 0)  return SPDAction.N;
		if (dir.x > 0 && dir.y < 0)   return SPDAction.NE;
		if (dir.x > 0 && dir.y == 0)  return SPDAction.E;
		if (dir.x > 0 && dir.y > 0)   return SPDAction.SE;
		if (dir.x == 0 && dir.y > 0)  return SPDAction.S;
		if (dir.x < 0 && dir.y > 0)   return SPDAction.SW;
		if (dir.x < 0 && dir.y == 0)  return SPDAction.W;
		if (dir.x < 0 && dir.y < 0)   return SPDAction.NW;
		return SPDAction.NONE;
	}

	private int resolvedTargetCell(Item item) {
		int targetCell = cell;
		if (mode == Mode.AIM && !manuallyMoved && autoAimChar != null) {
			int aimed = item != null
					? QuickSlotButton.autoAim(autoAimChar, item)
					: QuickSlotButton.autoAim(autoAimChar);
			if (aimed != -1) {
				targetCell = aimed;
			}
		}
		return targetCell;
	}

	private void confirmSelection() {
		Item item = resolveTargetingItem();
		int targetCell = resolvedTargetCell(item);
		Mode prevMode = mode;
		deactivate();
		if (prevMode == Mode.FREE_LOOK) {
			GameScene.updatePromptSubtitle(null);
		}
		GameScene.handleCell(targetCell);
	}

	private void cycleTarget(int delta) {
		if (mode == Mode.AIM) {
			ArrayList<Mob> enemies = visibleEnemiesSorted();
			if (enemies.isEmpty()) return;
			if (cycleIndex < 0 && autoAimChar instanceof Mob) {
				cycleIndex = enemies.indexOf(autoAimChar);
			}
			cycleIndex = (cycleIndex + delta + enemies.size()) % enemies.size();
			Mob target = enemies.get(cycleIndex);
			cell = target.pos;
			autoAimChar = target;
			manuallyMoved = false;
			QuickSlotButton.target(target);
		} else {
			ArrayList<Integer> pois = visiblePoisSorted();
			if (pois.isEmpty()) return;
			if (cycleIndex < 0) {
				cycleIndex = pois.indexOf(cell);
			}
			cycleIndex = (cycleIndex + delta + pois.size()) % pois.size();
			cell = pois.get(cycleIndex);
			autoAimChar = null;
		}
		updateVisuals();
		panToCursor();
		updateSubtitle();
	}

	private void stepCombinedHeld() {
		Point d = new Point();
		d.offset(InputMode.directionFromAction(heldDir1));
		d.offset(InputMode.directionFromAction(heldDir2));
		int dx = Integer.compare(d.x, 0);
		int dy = Integer.compare(d.y, 0);
		if (dx != 0 || dy != 0) {
			stepCursor(dx, dy);
		}
	}

	private void stepCursor(int dx, int dy) {
		if (Dungeon.level == null) return;
		int w = Dungeon.level.width();
		int h = Dungeon.level.height();
		int cx = (cell % w) + dx;
		int cy = (cell / w) + dy;
		cx = Math.max(0, Math.min(w - 1, cx));
		cy = Math.max(0, Math.min(h - 1, cy));
		int next = cy * w + cx;
		if (next != cell) {
			cell = next;
			manuallyMoved = true;
			autoAimChar = null;
			cycleIndex = -1;
			updateVisuals();
			panToCursor();
			updateSubtitle();
		}
	}

	private void armRepeat() {
		repeatArmed = true;
		repeatTimer = InputMode.uiRepeatInitialDelay();
	}

	private void clearHold() {
		heldDir1 = heldDir2 = stickDir = SPDAction.NONE;
		repeatArmed = false;
		repeatTimer = 0f;
	}

	private void moveHoverToCell(int targetCell) {
		if (Camera.main == null) return;
		PointF world = DungeonTilemap.tileCenterToWorld(targetCell);
		Point screen = Camera.main.cameraToScreen(world.x, world.y);
		PointerEvent.setHoverPos(new PointF(screen.x, screen.y));
	}

	private void panToCursor() {
		if (Camera.main == null || cell == -1) return;
		PointF world = DungeonTilemap.tileCenterToWorld(cell);
		Point scr = Camera.main.cameraToScreen(world.x, world.y);
		float marginX = Game.width * 0.22f;
		float marginY = Game.height * 0.22f;
		if (scr.x < marginX || scr.x > Game.width - marginX
				|| scr.y < marginY || scr.y > Game.height - marginY) {
			Camera.main.panTo(world, 12f);
		}
	}

	private void updateSubtitle() {
		if (!isActive()) return;
		GameScene.updatePromptSubtitle(describeCell(cell));
	}

	public static String describeCell(int c) {
		if (Dungeon.level == null || !Dungeon.level.insideMap(c)) return null;
		if (!Dungeon.level.visited[c] && !Dungeon.level.mapped[c]) {
			return Messages.get(TileCursor.class, "unexplored");
		}

		Char ch = Actor.findChar(c);
		if (ch != null && ch != Dungeon.hero && (Dungeon.level.heroFOV[c] || Char.hasProp(ch, Char.Property.OBJECT))) {
			if (ch instanceof Mob) {
				Mob m = (Mob) ch;
				return Messages.titleCase(m.name()) + " (" + m.HP + "/" + m.HT + ")";
			}
			return Messages.titleCase(ch.name());
		}

		Heap heap = Dungeon.level.heaps.get(c);
		if (heap != null && heap.seen) {
			return Messages.titleCase(heap.title());
		}

		Plant plant = Dungeon.level.plants.get(c);
		if (plant != null) {
			return Messages.titleCase(plant.name());
		}

		Trap trap = Dungeon.level.traps.get(c);
		if (trap != null && trap.visible) {
			return Messages.titleCase(trap.name());
		}

		if (c == Dungeon.hero.pos) {
			return Dungeon.hero.className().toUpperCase(Locale.ENGLISH);
		}

		return WndInfoCell.cellName(c);
	}

	@Override
	public void update() {
		super.update();
		if (!isActive()) return;

		pulseTime += Game.elapsed;
		float alpha = 0.72f + 0.28f * (float) Math.sin(pulseTime * 7f);
		for (ColorBlock b : borders) {
			b.alpha(alpha);
		}

		// Do not step cursor while a modal window or menu is covering the game
		if (GameScene.showingWindow()) {
			clearHold();
			return;
		}

		// Controller left stick cursor movement
		if (InputMode.isNativeController() && ControllerHandler.isControllerConnected()) {
			GameAction newStick = InputMode.directionFromStick(
					ControllerHandler.leftStickPosition.x,
					ControllerHandler.leftStickPosition.y,
					InputMode.isDiagonalLockHeld());
			if (newStick != stickDir) {
				stickDir = newStick;
				if (stickDir != SPDAction.NONE) {
					Point d = InputMode.directionFromAction(stickDir);
					stepCursor(d.x, d.y);
					armRepeat();
				} else if (heldDir1 == SPDAction.NONE) {
					repeatArmed = false;
				}
			}
		}

		if (repeatArmed) {
			repeatTimer -= Game.elapsed;
			if (repeatTimer <= 0f) {
				repeatTimer = InputMode.uiRepeatInterval();
				if (stickDir != SPDAction.NONE) {
					Point d = InputMode.directionFromAction(stickDir);
					stepCursor(d.x, d.y);
				} else if (heldDir1 != SPDAction.NONE) {
					stepCombinedHeld();
				} else {
					repeatArmed = false;
				}
			}
		}
	}

	private void updateVisuals() {
		if (!isActive()) {
			visible = false;
			return;
		}

		int color;
		switch (mode) {
			case AIM:       color = COLOR_AIM; break;
			case EXAMINE:   color = COLOR_EXAMINE; break;
			case FREE_LOOK: default: color = COLOR_FREE_LOOK; break;
		}

		PointF tl = DungeonTilemap.tileToWorld(cell);
		float s = DungeonTilemap.SIZE;
		float t = 1.5f;

		// Top, bottom, left, right border bars around the 16x16 tile
		borders[0].x = tl.x;         borders[0].y = tl.y;         borders[0].size(s, t);
		borders[1].x = tl.x;         borders[1].y = tl.y + s - t; borders[1].size(s, t);
		borders[2].x = tl.x;         borders[2].y = tl.y;         borders[2].size(t, s);
		borders[3].x = tl.x + s - t; borders[3].y = tl.y;         borders[3].size(t, s);

		for (ColorBlock b : borders) {
			b.color(color);
			b.visible = true;
		}

		updateTrajectory();
	}

	private void hideTrajectory() {
		for (ColorBlock dot : trajectoryDots) {
			dot.visible = false;
		}
	}

	private Item resolveTargetingItem() {
		Item item = QuickSlotButton.getTargetingItem();
		if (item != null) return item;
		item = InventoryPane.getTargetingItem();
		if (item != null) return item;
		Item cur = Item.curItem();
		if ((activeListener == Wand.zapper() && cur instanceof Wand)
				|| (activeListener == TargetedSpell.targeter() && cur instanceof TargetedSpell)) {
			return cur;
		}
		return null;
	}

	public static int trajectoryCollisionProperties(Item item, int targetCell) {
		if (item instanceof MagesStaff) {
			Wand w = ((MagesStaff) item).wand();
			if (w != null) {
				if (item.cursed && item.cursedKnown) return Ballistica.MAGIC_BOLT;
				return w.previewCollisionProperties(targetCell);
			}
			return Ballistica.PROJECTILE;
		}
		if (item instanceof Wand) {
			return ((Wand) item).previewCollisionProperties(targetCell);
		}
		if (item instanceof TargetedSpell) {
			return ((TargetedSpell) item).collisionProperties();
		}
		return Ballistica.PROJECTILE;
	}

	/**
	 * Where the aim reticle should sit. A character outside the hero's vision
	 * does not get the bracket; it stays on the last tile the hero can see along the shot.
	 */
	public static int visibleAimCell(int aimCell, Ballistica shot) {
		if (Dungeon.level == null || Dungeon.hero == null || shot == null) return aimCell;
		Char occ = Actor.findChar(aimCell);
		if (occ == null || occ == Dungeon.hero || Dungeon.level.heroFOV[aimCell]) {
			return aimCell;
		}
		int fallback = Dungeon.hero.pos;
		int count = Math.min(shot.dist, shot.path.size() - 1);
		for (int i = 1; i <= count; i++) {
			int c = shot.path.get(i);
			if (c >= 0 && c < Dungeon.level.heroFOV.length && Dungeon.level.heroFOV[c]) {
				fallback = c;
			}
		}
		return fallback;
	}

	public static int trajectoryMaxDistance(Item item) {
		if (item instanceof MagesStaff) {
			Wand w = ((MagesStaff) item).wand();
			return w != null ? w.previewMaxDistance() : Integer.MAX_VALUE;
		}
		if (item instanceof Wand) {
			return ((Wand) item).previewMaxDistance();
		}
		return Integer.MAX_VALUE;
	}

	private void updateTrajectory() {
		hideTrajectory();
		if (mode != Mode.AIM || !SPDSettings.aimTrajectoryPreview()
				|| Dungeon.hero == null || cell == Dungeon.hero.pos) {
			return;
		}

		Item item = resolveTargetingItem();
		int targetCell = resolvedTargetCell(item);

		int props = trajectoryCollisionProperties(item, targetCell);
		int maxDist = trajectoryMaxDistance(item);
		Ballistica b = Ballistica.preview(Dungeon.hero.pos, targetCell, props);
		int count = Math.min(Math.min(b.dist, b.path.size() - 1), maxDist);
		int dotIdx = 0;
		for (int i = 1; i <= count; i++) {
			int pathCell = b.path.get(i);
			if (Dungeon.level != null && !Dungeon.level.visited[pathCell] && !Dungeon.level.mapped[pathCell]) {
				continue;
			}
			ColorBlock dot;
			if (dotIdx < trajectoryDots.size()) {
				dot = trajectoryDots.get(dotIdx);
			} else {
				dot = new ColorBlock(3, 3, 0xAAFFDD44);
				trajectoryDots.add(dot);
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
}
