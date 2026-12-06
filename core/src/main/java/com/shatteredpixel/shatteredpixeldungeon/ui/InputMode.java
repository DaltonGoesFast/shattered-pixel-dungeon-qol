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

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.shatteredpixel.shatteredpixeldungeon.SPDAction;
import com.shatteredpixel.shatteredpixeldungeon.SPDSettings;
import com.watabou.input.ControllerHandler;
import com.watabou.input.GameAction;
import com.watabou.input.InputHandler;
import com.watabou.input.KeyBindings;
import com.watabou.input.KeyEvent;
import com.watabou.utils.Point;

/**
 * Tracks the active input device (mouse, keyboard, controller) and normalizes
 * confirm, back, secondary, tab, and analog stick semantics across both input methods.
 */
public class InputMode {

	public enum Device {
		MOUSE,
		KEYBOARD,
		CONTROLLER
	}

	public static Device lastDevice = Device.MOUSE;
	private static boolean hybridPointerEnabled = false;
	private static boolean initialized = false;

	public static boolean isKeyboardNavFallbackKey(int keyCode) {
		return keyCode == Input.Keys.M
				|| keyCode == Input.Keys.V
				|| keyCode == Input.Keys.NUMPAD_ENTER;
	}

	public static void init() {
		if (initialized) return;
		initialized = true;
		InputHandler.onMouseActivity = () -> {
			lastDevice = Device.MOUSE;
			hybridPointerEnabled = false;
		};
		InputHandler.onKeyboardActivity = () -> {
			lastDevice = Device.KEYBOARD;
			hybridPointerEnabled = false;
		};
		ControllerHandler.onControllerActivity = () -> {
			lastDevice = Device.CONTROLLER;
		};
		KeyBindings.setExtraBoundKeyFilter(keyCode -> SPDSettings.keyboardNav() && isKeyboardNavFallbackKey(keyCode));
	}

	public static boolean isFocusNavigationActive() {
		if (lastDevice == Device.CONTROLLER) {
			return isNativeController() && !isHybridPointerActive();
		}
		if (lastDevice == Device.KEYBOARD) {
			return SPDSettings.keyboardNav();
		}
		return false;
	}

	public static boolean isNativeController() {
		return SPDSettings.controllerMode() != 2;
	}

	public static boolean isHybridMode() {
		return SPDSettings.controllerMode() == 1;
	}

	public static boolean isHybridPointerActive() {
		return isHybridMode() && hybridPointerEnabled;
	}

	public static boolean isPointerAllowed() {
		return SPDSettings.controllerMode() == 2 || isHybridPointerActive();
	}

	public static void toggleHybridPointer() {
		if (!isHybridMode()) return;
		hybridPointerEnabled = !hybridPointerEnabled;
		ControllerHandler.setControllerPointer(hybridPointerEnabled);
	}

	public static boolean isShiftHeld() {
		return Gdx.input != null && (Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT)
				|| Gdx.input.isKeyPressed(Input.Keys.SHIFT_RIGHT));
	}

	public static boolean isAltHeld() {
		return Gdx.input != null && (Gdx.input.isKeyPressed(Input.Keys.ALT_LEFT)
				|| Gdx.input.isKeyPressed(Input.Keys.ALT_RIGHT));
	}

	public static boolean isDiagonalLockHeld() {
		return KeyBindings.isKeyboardActionHeld(SPDAction.DIAGONAL_LOCK)
				|| (Gdx.input != null && Gdx.input.isKeyPressed(Input.Keys.ALT_LEFT));
	}

	public static GameAction resolveAction(KeyEvent event) {
		GameAction action = KeyBindings.getActionForKey(event);
		if (ControllerHandler.icControllerKey(event.code) && SPDSettings.swapConfirmCancel()) {
			if (event.code == Input.Keys.BUTTON_A) {
				// Physical right/bottom swap: if A was bound to CONFIRM, B becomes CONFIRM and A becomes BACK.
				if (action == SPDAction.CONFIRM) return SPDAction.BACK;
				if (action == SPDAction.BACK) return SPDAction.CONFIRM;
			} else if (event.code == Input.Keys.BUTTON_B) {
				if (action == SPDAction.BACK) return SPDAction.CONFIRM;
				if (action == SPDAction.CONFIRM) return SPDAction.BACK;
			}
		}
		return action;
	}

	public static boolean isConfirmAction(KeyEvent event, boolean allowSpace) {
		GameAction action = resolveAction(event);
		if (action == SPDAction.CONFIRM) {
			return !isShiftHeld();
		}
		if ((event.code == Input.Keys.ENTER || event.code == Input.Keys.NUMPAD_ENTER)
				&& (action == SPDAction.TAG_LOOT || action == SPDAction.NONE)) {
			return !isShiftHeld();
		}
		if (ControllerHandler.icControllerKey(event.code) && isNativeController()
				&& KeyBindings.getFirstKeyForAction(SPDAction.CONFIRM, true) == 0) {
			int confirmBtn = SPDSettings.swapConfirmCancel() ? Input.Keys.BUTTON_B : Input.Keys.BUTTON_A;
			if (event.code == confirmBtn) return true;
		}
		if (allowSpace && action == SPDAction.WAIT_OR_PICKUP && event.code == Input.Keys.SPACE) {
			return true;
		}
		return false;
	}

	public static boolean isBackAction(KeyEvent event) {
		GameAction action = resolveAction(event);
		if (action == SPDAction.BACK) {
			return true;
		}
		if (ControllerHandler.icControllerKey(event.code) && isNativeController()
				&& action != SPDAction.CONFIRM) {
			int backBtn = SPDSettings.swapConfirmCancel() ? Input.Keys.BUTTON_A : Input.Keys.BUTTON_B;
			if (event.code == backBtn) return true;
		}
		return false;
	}

	public static boolean isSecondaryAction(KeyEvent event) {
		GameAction action = resolveAction(event);
		if (action == SPDAction.SECONDARY) {
			return true;
		}
		if (event.code == Input.Keys.M && action == SPDAction.NONE) {
			return true;
		}
		if (action == SPDAction.CONFIRM && isShiftHeld()) {
			return true;
		}
		if (isShiftHeld() && (event.code == Input.Keys.ENTER || event.code == Input.Keys.NUMPAD_ENTER)
				&& (action == SPDAction.TAG_LOOT || action == SPDAction.NONE)) {
			return true;
		}
		if (ControllerHandler.icControllerKey(event.code)
				&& (event.code == Input.Keys.BUTTON_X || action == GameAction.RIGHT_CLICK)) {
			return true;
		}
		return false;
	}

	public static boolean isCursorModeAction(KeyEvent event) {
		GameAction action = resolveAction(event);
		if (action == SPDAction.CURSOR_MODE) {
			return true;
		}
		if (event.code == Input.Keys.V && action == SPDAction.NONE) {
			return true;
		}
		if (ControllerHandler.icControllerKey(event.code) && isNativeController()
				&& event.code == Input.Keys.BUTTON_THUMBR) {
			return true;
		}
		return false;
	}

	public static Point navigationDirection(KeyEvent event) {
		Point dir = directionFromAction(resolveAction(event));
		if (!dir.isZero()) {
			return dir;
		}
		if (ControllerHandler.icControllerKey(event.code)) {
			if (event.code == Input.Keys.DPAD_UP + ControllerHandler.DPAD_KEY_OFFSET)    return new Point( 0, -1);
			if (event.code == Input.Keys.DPAD_DOWN + ControllerHandler.DPAD_KEY_OFFSET)  return new Point( 0, +1);
			if (event.code == Input.Keys.DPAD_LEFT + ControllerHandler.DPAD_KEY_OFFSET)  return new Point(-1,  0);
			if (event.code == Input.Keys.DPAD_RIGHT + ControllerHandler.DPAD_KEY_OFFSET) return new Point(+1,  0);
		}
		return new Point();
	}

	public static boolean isTabPrev(KeyEvent event) {
		GameAction action = resolveAction(event);
		if (action == SPDAction.TAB_PREV) return true;
		if (action == SPDAction.CYCLE && isShiftHeld()) return true;
		if (ControllerHandler.icControllerKey(event.code) && event.code == Input.Keys.BUTTON_L1) {
			return true;
		}
		return false;
	}

	public static boolean isTabNext(KeyEvent event) {
		GameAction action = resolveAction(event);
		if (action == SPDAction.TAB_NEXT) return true;
		if (action == SPDAction.CYCLE && !isShiftHeld()) return true;
		if (ControllerHandler.icControllerKey(event.code) && event.code == Input.Keys.BUTTON_R1) {
			return true;
		}
		return false;
	}

	public static Point directionFromAction(GameAction action) {
		if (action == SPDAction.N)  return new Point( 0, -1);
		if (action == SPDAction.NE) return new Point(+1, -1);
		if (action == SPDAction.E)  return new Point(+1,  0);
		if (action == SPDAction.SE) return new Point(+1, +1);
		if (action == SPDAction.S)  return new Point( 0, +1);
		if (action == SPDAction.SW) return new Point(-1, +1);
		if (action == SPDAction.W)  return new Point(-1,  0);
		if (action == SPDAction.NW) return new Point(-1, -1);
		return new Point();
	}

	public static float stickDeadzone() {
		return 0.15f + SPDSettings.controllerDeadzone() * 0.05f;
	}

	public static GameAction directionFromStick(float x, float y, boolean diagonalLock) {
		float mag = (float) Math.sqrt(x * x + y * y);
		if (mag < stickDeadzone()) {
			return SPDAction.NONE;
		}
		double deg = Math.toDegrees(Math.atan2(y, x));
		if (deg < 0) deg += 360.0;

		if (diagonalLock) {
			if (deg >= 0 && deg < 90)   return SPDAction.SE;
			if (deg >= 90 && deg < 180) return SPDAction.SW;
			if (deg >= 180 && deg < 270)return SPDAction.NW;
			return SPDAction.NE;
		}

		// 8 sectors centered at 0 (E), 45 (SE), 90 (S), 135 (SW), 180 (W), 225 (NW), 270 (N), 315 (NE)
		int sector = (int) Math.floor((deg + 22.5) / 45.0) % 8;
		switch (sector) {
			case 0: return SPDAction.E;
			case 1: return SPDAction.SE;
			case 2: return SPDAction.S;
			case 3: return SPDAction.SW;
			case 4: return SPDAction.W;
			case 5: return SPDAction.NW;
			case 6: return SPDAction.N;
			case 7: return SPDAction.NE;
			default: return SPDAction.NONE;
		}
	}

	public static float uiRepeatInitialDelay() {
		// 1 (slowest) .. 5 (fastest)
		switch (SPDSettings.uiRepeatSpeed()) {
			case 1:  return 0.42f;
			case 2:  return 0.34f;
			case 3: default: return 0.26f;
			case 4:  return 0.20f;
			case 5:  return 0.15f;
		}
	}

	public static float uiRepeatInterval() {
		switch (SPDSettings.uiRepeatSpeed()) {
			case 1:  return 0.14f;
			case 2:  return 0.11f;
			case 3: default: return 0.085f;
			case 4:  return 0.065f;
			case 5:  return 0.045f;
		}
	}

	public static String hintLabel(GameAction action) {
		boolean ctrl = lastDevice == Device.CONTROLLER;
		int key = KeyBindings.getFirstKeyForAction(action, ctrl);
		if (ctrl && SPDSettings.swapConfirmCancel()) {
			if (action == SPDAction.CONFIRM) key = Input.Keys.BUTTON_B;
			else if (action == SPDAction.BACK) key = Input.Keys.BUTTON_A;
		}
		if (key != 0) {
			return KeyBindings.getKeyName(key);
		}
		if (ctrl) {
			if (action == SPDAction.CONFIRM)   return KeyBindings.getKeyName(SPDSettings.swapConfirmCancel() ? Input.Keys.BUTTON_B : Input.Keys.BUTTON_A);
			if (action == SPDAction.BACK)      return KeyBindings.getKeyName(SPDSettings.swapConfirmCancel() ? Input.Keys.BUTTON_A : Input.Keys.BUTTON_B);
			if (action == SPDAction.SECONDARY) return KeyBindings.getKeyName(Input.Keys.BUTTON_X);
			if (action == SPDAction.TAB_PREV)  return KeyBindings.getKeyName(Input.Keys.BUTTON_L1);
			if (action == SPDAction.TAB_NEXT)  return KeyBindings.getKeyName(Input.Keys.BUTTON_R1);
		}
		if (action == SPDAction.CONFIRM) return "Enter";
		if (action == SPDAction.BACK)    return "Esc";
		if (action == SPDAction.SECONDARY) return "M";
		return "";
	}
}
