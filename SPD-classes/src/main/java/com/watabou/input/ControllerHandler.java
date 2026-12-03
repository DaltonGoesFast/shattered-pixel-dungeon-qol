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

package com.watabou.input;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.controllers.Controller;
import com.badlogic.gdx.controllers.ControllerListener;
import com.badlogic.gdx.controllers.ControllerMapping;
import com.badlogic.gdx.controllers.Controllers;
import com.watabou.noosa.Game;
import com.watabou.noosa.ui.Cursor;
import com.watabou.utils.PointF;

import java.util.HashSet;

public class ControllerHandler implements ControllerListener {

	public enum ControllerType {
		XBOX,
		PLAYSTATION,
		NINTENDO,
		STEAM_DECK,
		OTHER
	}

	public static ControllerType lastUsedType = ControllerType.OTHER;
	public static boolean controllerActive = false;

	/** Optional hook notified whenever a controller button, trigger, or significant stick input occurs. */
	public static Runnable onControllerActivity;

	private static void notifyControllerActivity() {
		controllerActive = true;
		if (onControllerActivity != null) {
			onControllerActivity.run();
		}
	}

	//sufficiently large number so that it'll never collide with touch pointers (which start at 0)
	//19 is the max to avoid array overflow when interacting with some libGDX graphics objects
	public static final int CONTROLLER_POINTER_ID = 19;

	private static void setControllerType(Controller controller){
		if (controller == null || controller.getName() == null){
			lastUsedType = ControllerType.OTHER;
			return;
		}
		String name = controller.getName().toLowerCase();
		if (name.contains("xbox") || name.contains("xinput")){
			lastUsedType = ControllerType.XBOX;
		} else if (name.contains("ps") || name.contains("dualsense") || name.contains("dualshock")
				|| name.contains("sony") || name.contains("wireless controller")){
			lastUsedType = ControllerType.PLAYSTATION;
		} else if (name.contains("nintendo") || name.contains("switch") || name.contains("pro controller")
				|| name.contains("joy-con")){
			lastUsedType = ControllerType.NINTENDO;
		} else if (name.contains("steam") || name.contains("valve")){
			lastUsedType = ControllerType.STEAM_DECK;
		} else {
			lastUsedType = ControllerType.OTHER;
		}
	}

	private static boolean initialized = false;
	private static boolean failedInit = false;

	public static boolean controllersSupported() {
		if (failedInit) {
			return false;
		} else if (initialized){
			return true;
		} else {
			try {
				//we do this to call Controllers.initialize(), which can fail in certain cases
				// e.g. missing natives on very old 32-bit desktop platforms
				Controllers.getCurrent();
				initialized = true;
				return true;
			} catch (Exception e){
				Game.reportException(e);
				failedInit = true;
				return false;
			}
		}
	}

	public static boolean vibrationSupported(){
		try {
			//library can throw a NPE here is controller was disconnected during sleep
			return isControllerConnected() && Controllers.getCurrent().canVibrate();
		} catch (Exception e){
			return false;
		}
	}

	public static void vibrate( int millis ){
		if (vibrationSupported()) {
			Controllers.getCurrent().startVibration(millis, 1f);
		}
	}

	public static boolean isControllerConnected(){
		return controllersSupported() && Controllers.getCurrent() != null;
	}

	@Override
	public void connected(Controller controller) {
		releaseAllHeldInputs();
		notifyControllerActivity();
		setControllerType(controller);
	}

	@Override
	public void disconnected(Controller controller) {
		releaseAllHeldInputs();
	}

	public void releaseAllHeldInputs() {
		leftStickPosition.set(0, 0);
		rightStickPosition.set(0, 0);
		HashSet<Integer> toRelease = new HashSet<>(heldButtonKeys);
		if (l2AxisPressed) toRelease.add(Input.Keys.BUTTON_L2);
		if (r2AxisPressed) toRelease.add(Input.Keys.BUTTON_R2);
		heldButtonKeys.clear();
		l2AxisPressed = false;
		r2AxisPressed = false;
		l2RestNeg = false;
		r2RestNeg = false;
		L2Trigger = Float.NaN;
		R2Trigger = Float.NaN;
		for (int code : toRelease) {
			KeyEvent.addKeyEvent(new KeyEvent(code, false));
		}
	}

	private boolean isKeyHeld(int keyCode) {
		if (heldButtonKeys.contains(keyCode)) return true;
		if (keyCode == Input.Keys.BUTTON_L2 && l2AxisPressed) return true;
		if (keyCode == Input.Keys.BUTTON_R2 && r2AxisPressed) return true;
		return false;
	}

	@Override
	public boolean buttonDown(Controller controller, int buttonCode) {
		setControllerType(controller);
		notifyControllerActivity();
		int keyCode = buttonToKey(controller, buttonCode);
		if (keyCode != Input.Keys.UNKNOWN){
			boolean wasHeld = isKeyHeld(keyCode);
			heldButtonKeys.add(keyCode);
			if (!wasHeld) {
				KeyEvent.addKeyEvent(new KeyEvent(keyCode, true));
			}
			return true;
		}
		return false;
	}

	@Override
	public boolean buttonUp(Controller controller, int buttonCode) {
		setControllerType(controller);
		notifyControllerActivity();
		int keyCode = buttonToKey(controller, buttonCode);
		if (keyCode != Input.Keys.UNKNOWN){
			boolean wasHeld = isKeyHeld(keyCode);
			heldButtonKeys.remove(keyCode);
			if (wasHeld && !isKeyHeld(keyCode)) {
				KeyEvent.addKeyEvent(new KeyEvent(keyCode, false));
			}
			return true;
		}
		return false;
	}

	public static PointF leftStickPosition = new PointF();
	public static PointF rightStickPosition = new PointF();

	private final HashSet<Integer> heldButtonKeys = new HashSet<>();

	private float L2Trigger = Float.NaN;
	private float R2Trigger = Float.NaN;
	private boolean l2AxisPressed = false;
	private boolean r2AxisPressed = false;
	private boolean l2RestNeg = false;
	private boolean r2RestNeg = false;

	public boolean processTriggerAxis(boolean isL2, float value) {
		float prev = isL2 ? L2Trigger : R2Trigger;
		if (prev == value) {
			return false;
		}
		boolean pressed;
		boolean restNeg;
		int keyCode;
		if (isL2) {
			L2Trigger = value;
			if (value <= -0.75f) l2RestNeg = true;
			restNeg = l2RestNeg;
			pressed = l2AxisPressed;
			keyCode = Input.Keys.BUTTON_L2;
		} else {
			R2Trigger = value;
			if (value <= -0.75f) r2RestNeg = true;
			restNeg = r2RestNeg;
			pressed = r2AxisPressed;
			keyCode = Input.Keys.BUTTON_R2;
		}

		float norm = restNeg ? (value + 1f) * 0.5f : value;
		boolean nextPressed = pressed;
		if (!pressed && norm >= 0.55f) {
			nextPressed = true;
		} else if (pressed && norm <= 0.35f) {
			nextPressed = false;
		}
		if (nextPressed == pressed) {
			return false;
		}

		boolean wasHeld = isKeyHeld(keyCode);
		if (isL2) l2AxisPressed = nextPressed;
		else r2AxisPressed = nextPressed;
		boolean nowHeld = isKeyHeld(keyCode);

		if (nowHeld != wasHeld) {
			KeyEvent.addKeyEvent(new KeyEvent(keyCode, nowHeld));
		}
		notifyControllerActivity();
		return true;
	}

	@Override
	public boolean axisMoved(Controller controller, int axisCode, float value) {
		setControllerType(controller);
		ControllerMapping mapping = controller.getMapping();
		if (mapping.axisRightX == axisCode) {
			rightStickPosition.x = value;
			if (Math.abs(value) >= 0.25f) notifyControllerActivity();
		} else if (mapping.axisRightY == axisCode) {
			rightStickPosition.y = value;
			if (Math.abs(value) >= 0.25f) notifyControllerActivity();
		} else if (mapping.axisLeftX == axisCode) {
			leftStickPosition.x = value;
			if (Math.abs(value) >= 0.25f) notifyControllerActivity();
		} else if (mapping.axisLeftY == axisCode) {
			leftStickPosition.y = value;
			if (Math.abs(value) >= 0.25f) notifyControllerActivity();

		//L2 and R2 triggers on Desktop (handles both [0, 1] and [-1, 1] resting ranges with hysteresis)
		} else if (axisCode == 4 && Gdx.app != null && Gdx.app.getType() == Application.ApplicationType.Desktop) {
			processTriggerAxis(true, value);

		} else if (axisCode == 5 && Gdx.app != null && Gdx.app.getType() == Application.ApplicationType.Desktop) {
			processTriggerAxis(false, value);
		}
		return true;
	}

	//we use a separate variable as Gdx.input.isCursorCatched only works on desktop
	private static boolean controllerPointerActive = false;
	private static PointF controllerPointerPos;

	public static void setControllerPointer( boolean active ){
		if (active) controllerActive = true;
		if (controllerPointerActive == active) return;
		controllerPointerActive = active;
		if (active){
			Gdx.input.setCursorCatched(true);
			controllerPointerPos = new PointF(PointerEvent.currentHoverPos());
		} else if (!Cursor.isCursorCaptured()) {
			Gdx.input.setCursorCatched(false);
			Gdx.input.setCursorPosition((int)controllerPointerPos.x, (int)controllerPointerPos.y);
		}
	}

	public static boolean controllerPointerActive(){
		return controllerPointerActive && !Cursor.isCursorCaptured();
	}

	public static PointF getControllerPointerPos(){
		return controllerPointerPos.clone();
	}

	public static void updateControllerPointer(PointF pos, boolean sendEvent){
		controllerPointerPos.set(pos);
		if (sendEvent) {
			controllerActive = true;
			PointerEvent.addPointerEvent(new PointerEvent((int) controllerPointerPos.x, (int) controllerPointerPos.y, 10_000, PointerEvent.Type.HOVER, PointerEvent.NONE));
		} else {
			PointerEvent.setHoverPos(pos);
		}
	}

	//we add 1000 to make the DPAD keys distinct from Keys.UP, Keys.DOWN, etc..
	public static int DPAD_KEY_OFFSET = 1000;

	//converts controller button codes to keyEvent codes
	public static int buttonToKey(Controller controller, int btnCode){
		ControllerMapping mapping = controller.getMapping();
		if (btnCode == mapping.buttonA)         return Input.Keys.BUTTON_A;
		if (btnCode == mapping.buttonB)         return Input.Keys.BUTTON_B;
		//C button?
		if (btnCode == mapping.buttonX)         return Input.Keys.BUTTON_X;
		if (btnCode == mapping.buttonY)         return Input.Keys.BUTTON_Y;
		if (btnCode == mapping.buttonBack)      return Input.Keys.BUTTON_SELECT;
		if (btnCode == mapping.buttonStart)     return Input.Keys.BUTTON_START;

		if (btnCode == mapping.buttonL1)        return Input.Keys.BUTTON_L1;
		if (btnCode == mapping.buttonL2)        return Input.Keys.BUTTON_L2;
		if (btnCode == mapping.buttonR1)        return Input.Keys.BUTTON_R1;
		if (btnCode == mapping.buttonR2)        return Input.Keys.BUTTON_R2;

		if (btnCode == mapping.buttonDpadUp)    return Input.Keys.DPAD_UP       + DPAD_KEY_OFFSET;
		if (btnCode == mapping.buttonDpadDown)  return Input.Keys.DPAD_DOWN     + DPAD_KEY_OFFSET;
		if (btnCode == mapping.buttonDpadLeft)  return Input.Keys.DPAD_LEFT     + DPAD_KEY_OFFSET;
		if (btnCode == mapping.buttonDpadRight) return Input.Keys.DPAD_RIGHT    + DPAD_KEY_OFFSET;

		if (btnCode == mapping.buttonLeftStick) return Input.Keys.BUTTON_THUMBL;
		if (btnCode == mapping.buttonRightStick)return Input.Keys.BUTTON_THUMBR;

		return Input.Keys.UNKNOWN;
	}

	public static boolean icControllerKey(int keyCode){
		if (keyCode == 0){
			return true;
		}

		if (keyCode >= Input.Keys.BUTTON_A
				&& keyCode <= Input.Keys.BUTTON_MODE){
			return true;
		}

		if (keyCode >= Input.Keys.DPAD_UP+DPAD_KEY_OFFSET
				&& keyCode <= Input.Keys.DPAD_RIGHT+DPAD_KEY_OFFSET){
			return true;
		}

		return false;
	}

	public static String customButtonName(int keyCode){
		if (lastUsedType == ControllerType.PLAYSTATION){
			if (keyCode == Input.Keys.BUTTON_A)           return "Cross";
			else if (keyCode == Input.Keys.BUTTON_B)      return "Circle";
			else if (keyCode == Input.Keys.BUTTON_X)      return "Square";
			else if (keyCode == Input.Keys.BUTTON_Y)      return "Triangle";
			else if (keyCode == Input.Keys.BUTTON_L1)     return "L1";
			else if (keyCode == Input.Keys.BUTTON_L2)     return "L2";
			else if (keyCode == Input.Keys.BUTTON_R1)     return "R1";
			else if (keyCode == Input.Keys.BUTTON_R2)     return "R2";
			else if (keyCode == Input.Keys.BUTTON_SELECT) return "Share";
			else if (keyCode == Input.Keys.BUTTON_START)  return "Options";
			else if (keyCode == Input.Keys.BUTTON_THUMBL) return "L3";
			else if (keyCode == Input.Keys.BUTTON_THUMBR) return "R3";
		} else if (lastUsedType == ControllerType.XBOX || lastUsedType == ControllerType.STEAM_DECK){
			if (keyCode == Input.Keys.BUTTON_A)           return "A";
			else if (keyCode == Input.Keys.BUTTON_B)      return "B";
			else if (keyCode == Input.Keys.BUTTON_X)      return "X";
			else if (keyCode == Input.Keys.BUTTON_Y)      return "Y";
			else if (keyCode == Input.Keys.BUTTON_L1)     return "LB";
			else if (keyCode == Input.Keys.BUTTON_L2)     return "LT";
			else if (keyCode == Input.Keys.BUTTON_R1)     return "RB";
			else if (keyCode == Input.Keys.BUTTON_R2)     return "RT";
			else if (keyCode == Input.Keys.BUTTON_SELECT) return "View";
			else if (keyCode == Input.Keys.BUTTON_START)  return "Menu";
			else if (keyCode == Input.Keys.BUTTON_THUMBL) return "LS";
			else if (keyCode == Input.Keys.BUTTON_THUMBR) return "RS";
		} else if (lastUsedType == ControllerType.NINTENDO){
			if (keyCode == Input.Keys.BUTTON_A)           return "B";
			else if (keyCode == Input.Keys.BUTTON_B)      return "A";
			else if (keyCode == Input.Keys.BUTTON_X)      return "Y";
			else if (keyCode == Input.Keys.BUTTON_Y)      return "X";
			else if (keyCode == Input.Keys.BUTTON_L1)     return "L";
			else if (keyCode == Input.Keys.BUTTON_L2)     return "ZL";
			else if (keyCode == Input.Keys.BUTTON_R1)     return "R";
			else if (keyCode == Input.Keys.BUTTON_R2)     return "ZR";
			else if (keyCode == Input.Keys.BUTTON_SELECT) return "-";
			else if (keyCode == Input.Keys.BUTTON_START)  return "+";
			else if (keyCode == Input.Keys.BUTTON_THUMBL) return "L3";
			else if (keyCode == Input.Keys.BUTTON_THUMBR) return "R3";
		}

		if (keyCode == Input.Keys.DPAD_UP + DPAD_KEY_OFFSET){
			return "D-Pad Up";
		} else if (keyCode == Input.Keys.DPAD_DOWN + DPAD_KEY_OFFSET){
			return "D-Pad Down";
		} else if (keyCode == Input.Keys.DPAD_LEFT + DPAD_KEY_OFFSET){
			return "D-Pad Left";
		} else if (keyCode == Input.Keys.DPAD_RIGHT + DPAD_KEY_OFFSET){
			return "D-Pad Right";
		}

		return null;
	}
}
