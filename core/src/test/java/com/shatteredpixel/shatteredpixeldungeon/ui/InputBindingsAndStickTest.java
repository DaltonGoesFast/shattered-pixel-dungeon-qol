package com.shatteredpixel.shatteredpixeldungeon.ui;

import com.badlogic.gdx.Input;
import com.shatteredpixel.shatteredpixeldungeon.SPDAction;
import com.shatteredpixel.shatteredpixeldungeon.items.wands.WandOfBlastWave;
import com.shatteredpixel.shatteredpixeldungeon.items.wands.WandOfDisintegration;
import com.shatteredpixel.shatteredpixeldungeon.items.wands.WandOfMagicMissile;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.melee.MagesStaff;
import com.shatteredpixel.shatteredpixeldungeon.mechanics.Ballistica;
import com.shatteredpixel.shatteredpixeldungeon.scenes.TileCursor;
import com.watabou.input.ControllerHandler;
import com.watabou.input.GameAction;
import com.watabou.input.InputHandler;
import com.watabou.input.KeyBindings;
import com.watabou.input.KeyEvent;
import com.watabou.utils.Point;
import com.watabou.utils.Signal;

import org.junit.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.LinkedHashMap;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class InputBindingsAndStickTest {

	@Test
	public void keyboardDefaultsPreserveLootOnEnterAndStillConfirmMenus() {
		LinkedHashMap<Integer, GameAction> defs = SPDAction.getDefaults();
		assertEquals(SPDAction.TAG_LOOT, defs.get(Input.Keys.ENTER));
		assertEquals(SPDAction.TAG_LOOT, defs.get(Input.Keys.C));
		assertEquals(SPDAction.SEARCH, defs.get(Input.Keys.F6));
		assertNull(defs.get(Input.Keys.M));
		assertNull(defs.get(Input.Keys.V));

		LinkedHashMap<Integer, GameAction> prev = KeyBindings.getAllBindings();
		try {
			KeyBindings.setAllBindings(defs);
			assertTrue(InputMode.isConfirmAction(new KeyEvent(Input.Keys.ENTER, false), true));
			assertTrue(InputMode.isConfirmAction(new KeyEvent(Input.Keys.NUMPAD_ENTER, false), true));
			assertTrue(InputMode.isSecondaryAction(new KeyEvent(Input.Keys.M, false)));
			assertFalse(InputMode.isConfirmAction(new KeyEvent(Input.Keys.C, false), true));
		} finally {
			KeyBindings.setAllBindings(prev);
		}
	}

	@Test
	public void classicControllerDpadStillNavigatesMenus() {
		LinkedHashMap<Integer, GameAction> prevCtrl = KeyBindings.getAllControllerBindings();
		try {
			KeyBindings.setAllControllerBindings(SPDAction.getClassicControllerDefaults());
			assertEquals(new Point(0, -1), InputMode.navigationDirection(
					new KeyEvent(Input.Keys.DPAD_UP + ControllerHandler.DPAD_KEY_OFFSET, true)));
			assertEquals(new Point(0, 1), InputMode.navigationDirection(
					new KeyEvent(Input.Keys.DPAD_DOWN + ControllerHandler.DPAD_KEY_OFFSET, true)));
			assertEquals(new Point(-1, 0), InputMode.navigationDirection(
					new KeyEvent(Input.Keys.DPAD_LEFT + ControllerHandler.DPAD_KEY_OFFSET, true)));
			assertEquals(new Point(1, 0), InputMode.navigationDirection(
					new KeyEvent(Input.Keys.DPAD_RIGHT + ControllerHandler.DPAD_KEY_OFFSET, true)));
		} finally {
			KeyBindings.setAllControllerBindings(prevCtrl);
		}
	}

	@Test
	public void controllerDefaultsPreserveClassicAndExposeModernPreset() {
		LinkedHashMap<Integer, GameAction> defaults = SPDAction.getControllerDefaults();
		LinkedHashMap<Integer, GameAction> classic = SPDAction.getClassicControllerDefaults();
		assertEquals(classic, defaults);
		assertEquals(GameAction.LEFT_CLICK, classic.get(Input.Keys.BUTTON_R2));
		assertEquals(GameAction.RIGHT_CLICK, classic.get(Input.Keys.BUTTON_L2));
		assertEquals(SPDAction.TAG_ATTACK, classic.get(Input.Keys.BUTTON_A));

		LinkedHashMap<Integer, GameAction> modern = SPDAction.getModernControllerDefaults();
		assertEquals(SPDAction.CONFIRM, modern.get(Input.Keys.BUTTON_A));
		assertEquals(SPDAction.BACK, modern.get(Input.Keys.BUTTON_B));
		assertEquals(SPDAction.INVENTORY, modern.get(Input.Keys.BUTTON_Y));
		assertEquals(SPDAction.N, modern.get(Input.Keys.DPAD_UP + ControllerHandler.DPAD_KEY_OFFSET));
	}

	@Test
	public void controllerTriggerHysteresisAndDisconnectReset() {
		LinkedHashMap<Integer, GameAction> prevCtrl = KeyBindings.getAllControllerBindings();
		KeyBindings.setAllControllerBindings(new LinkedHashMap<>());
		KeyEvent.processKeyEvents(); // drain any pre-existing events

		ArrayList<KeyEvent> observed = new ArrayList<>();
		Signal.Listener<KeyEvent> listener = event -> {
			observed.add(event);
			return false;
		};
		KeyEvent.addKeyListener(listener);
		try {
			ControllerHandler handler = new ControllerHandler();
			// Simulate [-1, 1] trigger resting at -1 and pulled to +1
			handler.processTriggerAxis(true, -1.0f);
			handler.processTriggerAxis(true, 1.0f);
			KeyEvent.processKeyEvents();
			assertEquals(1, observed.size());
			assertEquals(Input.Keys.BUTTON_L2, observed.get(0).code);
			assertTrue(observed.get(0).pressed);
			observed.clear();

			// Simulate disconnect while held -> must release BUTTON_L2 and reset rest-range state
			handler.releaseAllHeldInputs();
			KeyEvent.processKeyEvents();
			assertEquals(1, observed.size());
			assertEquals(Input.Keys.BUTTON_L2, observed.get(0).code);
			assertFalse(observed.get(0).pressed);
			observed.clear();

			// Simulate reconnecting a [0, 1] trigger at rest (0.0f) -> must NOT stick or press
			assertFalse(handler.processTriggerAxis(true, 0.0f));
			KeyEvent.processKeyEvents();
			assertTrue(observed.isEmpty());

			// Re-verify negative-rest noise (-0.6f) does NOT falsely latch [-1, 1] calibration
			assertFalse(handler.processTriggerAxis(true, -0.6f));
			assertFalse(handler.processTriggerAxis(true, 0.0f));
			KeyEvent.processKeyEvents();
			assertTrue(observed.isEmpty());
		} finally {
			KeyEvent.removeKeyListener(listener);
			KeyBindings.setAllControllerBindings(prevCtrl);
			KeyEvent.processKeyEvents();
		}
	}

	@Test
	public void trajectoryCollisionPropertiesMatchesWandTypes() {
		assertEquals(Ballistica.PROJECTILE, TileCursor.trajectoryCollisionProperties(null, 10));
		assertEquals(Ballistica.MAGIC_BOLT, TileCursor.trajectoryCollisionProperties(new WandOfMagicMissile(), 10));
		assertEquals(Ballistica.WONT_STOP, TileCursor.trajectoryCollisionProperties(new WandOfDisintegration(), 10));
		assertEquals(Ballistica.PROJECTILE, TileCursor.trajectoryCollisionProperties(new WandOfBlastWave(), 10));
		assertEquals(Ballistica.WONT_STOP, TileCursor.trajectoryCollisionProperties(new MagesStaff(new WandOfDisintegration()), 10));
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

	@Test
	public void inputHandlerGateDropsFallbackKeysWhenNavOffAndPassesThemWhenNavOn() {
		Input stubInput = (Input) Proxy.newProxyInstance(
				Input.class.getClassLoader(),
				new Class<?>[]{Input.class},
				(proxy, method, args) -> {
					Class<?> ret = method.getReturnType();
					if (ret == boolean.class) return false;
					if (ret == int.class) return 0;
					if (ret == float.class) return 0f;
					if (ret == long.class) return 0L;
					return null;
				});
		InputHandler handler = new InputHandler(stubInput);
		LinkedHashMap<Integer, GameAction> prevBindings = KeyBindings.getAllBindings();
		KeyBindings.setAllBindings(SPDAction.getDefaults());
		KeyEvent.processKeyEvents();

		ArrayList<KeyEvent> observed = new ArrayList<>();
		Signal.Listener<KeyEvent> listener = event -> {
			observed.add(event);
			return false;
		};
		KeyEvent.addKeyListener(listener);
		try {
			// When keyboard nav is off (no extra bound filter), unbound M/V/NUMPAD_ENTER must be dropped
			KeyBindings.setExtraBoundKeyFilter(null);
			assertFalse(handler.keyDown(Input.Keys.M));
			assertFalse(handler.keyUp(Input.Keys.M));
			assertFalse(handler.keyDown(Input.Keys.V));
			assertFalse(handler.keyUp(Input.Keys.V));
			assertFalse(handler.keyDown(Input.Keys.NUMPAD_ENTER));
			assertFalse(handler.keyUp(Input.Keys.NUMPAD_ENTER));
			KeyEvent.processKeyEvents();
			assertTrue(observed.isEmpty());

			// When keyboard nav filter is active, M/V/NUMPAD_ENTER pass InputHandler and resolve cleanly
			KeyBindings.setExtraBoundKeyFilter(InputMode::isKeyboardNavFallbackKey);
			assertTrue(handler.keyDown(Input.Keys.M));
			assertTrue(handler.keyUp(Input.Keys.M));
			assertTrue(handler.keyDown(Input.Keys.V));
			assertTrue(handler.keyUp(Input.Keys.V));
			assertTrue(handler.keyDown(Input.Keys.NUMPAD_ENTER));
			assertTrue(handler.keyUp(Input.Keys.NUMPAD_ENTER));
			KeyEvent.processKeyEvents();
			assertEquals(6, observed.size());
			assertTrue(InputMode.isSecondaryAction(observed.get(1)));
			assertTrue(InputMode.isCursorModeAction(observed.get(3)));
			assertTrue(InputMode.isConfirmAction(observed.get(5), true));

			// Custom user binding on M takes precedence over secondary fallback
			observed.clear();
			LinkedHashMap<Integer, GameAction> custom = SPDAction.getDefaults();
			custom.put(Input.Keys.M, SPDAction.REST);
			KeyBindings.setAllBindings(custom);
			assertTrue(handler.keyUp(Input.Keys.M));
			KeyEvent.processKeyEvents();
			assertEquals(1, observed.size());
			assertFalse(InputMode.isSecondaryAction(observed.get(0)));
		} finally {
			KeyBindings.setExtraBoundKeyFilter(null);
			KeyEvent.removeKeyListener(listener);
			KeyBindings.setAllBindings(prevBindings);
			KeyEvent.processKeyEvents();
		}
	}
}
