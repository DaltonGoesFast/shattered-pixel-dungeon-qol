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

import com.shatteredpixel.shatteredpixeldungeon.SPDAction;
import com.shatteredpixel.shatteredpixeldungeon.SPDSettings;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.scenes.PixelScene;
import com.shatteredpixel.shatteredpixeldungeon.scenes.TileCursor;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndBag;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndTabbed;
import com.watabou.input.KeyBindings;
import com.watabou.noosa.Camera;
import com.watabou.noosa.ColorBlock;
import com.watabou.noosa.Group;

/**
 * Compact context-sensitive key/button hint pill rendered on {@link PixelScene#uiCamera}
 * (or {@link Camera#main}) when navigating with keyboard or native controller.
 */
public class ControlHintBar {

	private static ColorBlock bg;
	private static RenderedTextBlock text;
	private static String lastText = null;
	private static boolean visible = false;
	private static boolean placeAtTop = false;

	public static void reset() {
		if (text != null) {
			text.destroy();
			text = null;
		}
		if (bg != null) {
			bg.destroy();
			bg = null;
		}
		lastText = null;
		visible = false;
	}

	public static void update(PixelScene scene) {
		if (scene == null || !SPDSettings.controlHints()
				|| InputMode.lastDevice == InputMode.Device.MOUSE
				|| !InputMode.isFocusNavigationActive()
				|| KeyBindings.bindingKey
				|| HudEditMode.isEditing()) {
			visible = false;
			return;
		}

		String hint = buildHint(scene);
		if (hint == null || hint.isEmpty()) {
			visible = false;
			return;
		}

		ensureVisuals();
		if (!hint.equals(lastText)) {
			lastText = hint;
			text.text(hint);
		}
		visible = true;
	}

	private static String buildHint(PixelScene scene) {
		String confirm = InputMode.hintLabel(SPDAction.CONFIRM);
		String back = InputMode.hintLabel(SPDAction.BACK);
		String sec = InputMode.hintLabel(SPDAction.SECONDARY);
		String tab = InputMode.lastDevice == InputMode.Device.CONTROLLER
				? InputMode.hintLabel(SPDAction.TAB_PREV) + "/" + InputMode.hintLabel(SPDAction.TAB_NEXT)
				: InputMode.hintLabel(SPDAction.CYCLE);

		if (scene instanceof GameScene && !GameScene.showingWindow()) {
			InventoryPane inv = ((GameScene) scene).inventoryPane();
			if (inv != null && inv.visible && (inv.isSelecting() || inv.isKbFocused())) {
				placeAtTop = true;
				UiFocusManager.FocusTarget ft = UiFocusManager.currentFocused();
				String itemPart = (ft != null && ft.label != null && !ft.label.isEmpty())
						? ft.label + "  |  " : "";
				return itemPart + "[" + confirm + "] Select  [" + sec + "] Menu  [" + tab + "] Bags  [" + back + "] Back";
			}

			TileCursor tc = GameScene.tileCursor();
			if (tc != null && tc.isActive()) {
				placeAtTop = true;
				String examineKey = InputMode.hintLabel(SPDAction.EXAMINE);
				if (tc.mode() == TileCursor.Mode.AIM) {
					String inspectKey = InputMode.lastDevice == InputMode.Device.CONTROLLER ? sec : examineKey;
					return "[Move] Aim  [" + tab + "] Target  [" + confirm + "] Fire  [" + inspectKey + "] Inspect  [" + back + "] Cancel";
				} else if (tc.mode() == TileCursor.Mode.EXAMINE) {
					return "[Move] Cursor  [" + tab + "] Next  [" + confirm + "] Examine  [" + back + "] Cancel";
				} else if (InputMode.lastDevice == InputMode.Device.CONTROLLER) {
					return "[Move] Cursor  [" + confirm + "] Act  [" + tab + "] Next  [" + sec + "] Menu  [" + back + "] Cancel";
				} else {
					return "[Move] Cursor  [" + confirm + "] Act  [" + examineKey + "] Examine  [" + sec + "] Menu  [" + back + "] Cancel";
				}
			}

			// Keep open dungeon HUD completely clean
			return null;
		}

		Group scope = UiFocusManager.activeScope();
		if (scope == null || scope instanceof RadialMenu) {
			return null;
		}

		placeAtTop = false;

		UiFocusManager.FocusTarget ft = UiFocusManager.currentFocused();
		if (ft != null && ft.slider != null) {
			if (UiFocusManager.isSliderGrabbed()) {
				return "[Left/Right] Adjust  [" + confirm + "/" + back + "] Done";
			}
			return "[" + confirm + "] Adjust  [-/+] Step  [" + back + "] Back";
		}

		if (scope instanceof WndBag) {
			String itemPart = (ft != null && ft.label != null && !ft.label.isEmpty())
					? ft.label + "  |  " : "";
			return itemPart + "[" + confirm + "] Select  [" + sec + "] Menu  [" + tab + "] Bags  [" + back + "] Close";
		}

		if (scope instanceof WndTabbed) {
			return "[Move] Nav  [" + confirm + "] Select  [" + tab + "] Tabs  [" + back + "] Close";
		}

		return "[Move] Nav  [" + confirm + "] Select  [" + back + "] Back";
	}

	public static void draw(PixelScene scene) {
		if (!visible || text == null || bg == null) return;

		Camera cam = (PixelScene.uiCamera != null && PixelScene.uiCamera.visible)
				? PixelScene.uiCamera : Camera.main;
		if (cam == null) return;

		text.maxWidth(Math.max(100, (int) (cam.width - 12)));
		float w = text.width() + 8;
		float h = text.height() + 4;
		float bx = Math.round((cam.width - w) / 2f);
		float by = placeAtTop ? 2f : (cam.height - h - 2f);

		bg.camera = cam;
		bg.x = bx;
		bg.y = by;
		bg.size(w, h);
		bg.draw();

		text.camera = cam;
		text.setPos(bx + 4f, by + 2f);
		PixelScene.align(text);
		text.draw();
	}

	private static void ensureVisuals() {
		if (bg == null) {
			bg = new ColorBlock(1, 1, 0xBB111111);
		}
		if (text == null) {
			text = PixelScene.renderTextBlock(6);
			text.hardlight(0xEEEEEE);
		}
	}
}
