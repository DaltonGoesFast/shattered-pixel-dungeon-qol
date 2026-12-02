package com.shatteredpixel.shatteredpixeldungeon.ui;

import com.badlogic.gdx.Input;
import com.shatteredpixel.shatteredpixeldungeon.SPDAction;
import com.watabou.input.ControllerHandler;
import com.watabou.input.GameAction;
import com.watabou.utils.Point;

import org.junit.Test;

import java.util.LinkedHashMap;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

public class InputBindingsAndStickTest {

	@Test
	public void keyboardDefaultsMapEnterToConfirmAndPreserveLootOnC() {
		LinkedHashMap<Integer, GameAction> defs = SPDAction.getDefaults();
		assertEquals(SPDAction.CONFIRM, defs.get(Input.Keys.ENTER));
		assertEquals(SPDAction.CONFIRM, defs.get(Input.Keys.NUMPAD_ENTER));
		assertEquals(SPDAction.TAG_LOOT, defs.get(Input.Keys.C));
		assertEquals(SPDAction.SECONDARY, defs.get(Input.Keys.M));
		assertEquals(SPDAction.CURSOR_MODE, defs.get(Input.Keys.V));
	}

	@Test
	public void controllerDefaultsOfferModernAndClassicPresets() {
		LinkedHashMap<Integer, GameAction> modern = SPDAction.getControllerDefaults();
		assertEquals(SPDAction.CONFIRM, modern.get(Input.Keys.BUTTON_A));
		assertEquals(SPDAction.BACK, modern.get(Input.Keys.BUTTON_B));
		assertEquals(SPDAction.INVENTORY, modern.get(Input.Keys.BUTTON_Y));
		assertEquals(SPDAction.N, modern.get(Input.Keys.DPAD_UP + ControllerHandler.DPAD_KEY_OFFSET));

		LinkedHashMap<Integer, GameAction> classic = SPDAction.getClassicControllerDefaults();
		assertEquals(GameAction.LEFT_CLICK, classic.get(Input.Keys.BUTTON_R2));
		assertEquals(GameAction.RIGHT_CLICK, classic.get(Input.Keys.BUTTON_L2));
		assertEquals(SPDAction.TAG_ATTACK, classic.get(Input.Keys.BUTTON_A));
	}

	@Test
	public void directionFromActionCoversAllEightDirections() {
		assertEquals(new Point(0, -1), InputMode.directionFromAction(SPDAction.N));
		assertEquals(new Point(1, -1), InputMode.directionFromAction(SPDAction.NE));
		assertEquals(new Point(1, 0), InputMode.directionFromAction(SPDAction.E));
		assertEquals(new Point(1, 1), InputMode.directionFromAction(SPDAction.SE));
		assertEquals(new Point(0, 1), InputMode.directionFromAction(SPDAction.S));
		assertEquals(new Point(-1, 1), InputMode.directionFromAction(SPDAction.SW));
		assertEquals(new Point(-1, 0), InputMode.directionFromAction(SPDAction.W));
		assertEquals(new Point(-1, -1), InputMode.directionFromAction(SPDAction.NW));
		assertEquals(new Point(0, 0), InputMode.directionFromAction(SPDAction.NONE));
	}

	@Test
	public void controllerButtonLabelsMatchFamilies() {
		ControllerHandler.ControllerType prev = ControllerHandler.lastUsedType;
		try {
			ControllerHandler.lastUsedType = ControllerHandler.ControllerType.PLAYSTATION;
			assertEquals("Cross", ControllerHandler.customButtonName(Input.Keys.BUTTON_A));
			assertEquals("Circle", ControllerHandler.customButtonName(Input.Keys.BUTTON_B));

			ControllerHandler.lastUsedType = ControllerHandler.ControllerType.NINTENDO;
			assertEquals("B", ControllerHandler.customButtonName(Input.Keys.BUTTON_A));
			assertEquals("A", ControllerHandler.customButtonName(Input.Keys.BUTTON_B));

			ControllerHandler.lastUsedType = ControllerHandler.ControllerType.XBOX;
			assertEquals("LB", ControllerHandler.customButtonName(Input.Keys.BUTTON_L1));
			assertNotNull(ControllerHandler.customButtonName(Input.Keys.DPAD_UP + ControllerHandler.DPAD_KEY_OFFSET));
		} finally {
			ControllerHandler.lastUsedType = prev;
		}
	}
}
