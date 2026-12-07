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

import com.badlogic.gdx.Input;
import com.shatteredpixel.shatteredpixeldungeon.Assets;
import com.shatteredpixel.shatteredpixeldungeon.SPDAction;
import com.shatteredpixel.shatteredpixeldungeon.SPDSettings;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.scenes.PixelScene;
import com.shatteredpixel.shatteredpixeldungeon.scenes.TileCursor;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndBag;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndTabbed;
import com.watabou.input.ControllerHandler;
import com.watabou.input.GameAction;
import com.watabou.input.KeyBindings;
import com.watabou.input.KeyEvent;
import com.watabou.input.PointerEvent;
import com.watabou.noosa.Camera;
import com.watabou.noosa.ColorBlock;
import com.watabou.noosa.Game;
import com.watabou.noosa.Gizmo;
import com.watabou.noosa.Group;
import com.watabou.noosa.Scene;
import com.watabou.noosa.TextInput;
import com.watabou.noosa.audio.Sample;
import com.watabou.noosa.ui.Component;
import com.watabou.utils.Point;
import com.watabou.utils.PointF;

import java.util.ArrayList;
import java.util.List;

/**
 * Spatial 2D focus navigation engine for all menus, windows, scroll lists,
 * sliders, tabs, and the full-UI inventory pane across keyboard and controller.
 */
public class UiFocusManager {

	private static final int COLOR_FOCUS = 0xFFFFCC44;
	private static final int COLOR_GRAB  = 0xFF44EEFF;

	private static Object currentTargetIdentity = null;
	private static Group currentScope = null;
	private static boolean sliderGrabbed = false;
	private static boolean needsRefocus = true;

	private static ScrollPane trackedScrollPane = null;
	private static float lastScrollX = Float.NaN;
	private static float lastScrollY = Float.NaN;
	private static float lastFocusedLeft = Float.NaN;
	private static float lastFocusedTop = Float.NaN;
	private static boolean scrollDirty = false;

	private static final ArrayList<FocusTarget> targets = new ArrayList<>();
	private static FocusTarget focused = null;

	// Hold-repeat state for keyboard & controller stick
	private static GameAction heldDir1 = SPDAction.NONE;
	private static GameAction heldDir2 = SPDAction.NONE;
	private static GameAction stickDir = SPDAction.NONE;
	private static float repeatTimer = 0f;
	private static boolean repeatArmed = false;

	private static final RingBar[] ringBars = new RingBar[4];
	private static float pulseTime = 0f;

	static {
		KeyEvent.setPreListener(UiFocusManager::onPreKeyEvent);
	}

	public static void requestRefocus() {
		needsRefocus = true;
	}

	public static void clearFocus() {
		currentScope = null;
		currentTargetIdentity = null;
		focused = null;
		sliderGrabbed = false;
		needsRefocus = true;
		resetTracking();
		clearHold();
	}

	private static void resetTracking() {
		trackedScrollPane = null;
		lastScrollX = Float.NaN;
		lastScrollY = Float.NaN;
		lastFocusedLeft = Float.NaN;
		lastFocusedTop = Float.NaN;
		scrollDirty = false;
	}

	public static FocusTarget currentFocused() {
		return focused;
	}

	public static boolean isSliderGrabbed() {
		return sliderGrabbed;
	}

	public static Group activeScope() {
		Scene s = Game.scene();
		if (!(s instanceof PixelScene)) return null;
		return resolveActiveScope((PixelScene) s);
	}

	private static boolean shouldYieldAll() {
		if (KeyBindings.bindingKey) return true;
		if (HudEditMode.isEditing()) return true;
		if (ControllerHandler.controllerPointerActive() && InputMode.isPointerAllowed()) return true;
		return false;
	}

	private static boolean isNavAllowedForCurrentDevice() {
		return InputMode.isFocusNavigationActive();
	}

	private static boolean onPreKeyEvent(KeyEvent event) {
		if (KeyBindings.bindingKey || HudEditMode.isEditing()) return false;

		// In Hybrid controller mode, allow R3 to toggle pointer mode anywhere and ensure A/RT left-click & X/LT right-click work even with untouched Classic bindings
		if (InputMode.isHybridMode() && ControllerHandler.icControllerKey(event.code)) {
			if (event.code == Input.Keys.BUTTON_THUMBR || KeyBindings.getActionForKey(event) == SPDAction.CURSOR_MODE) {
				if (!event.pressed) {
					InputMode.toggleHybridPointer();
				}
				return true;
			}
			if (InputMode.isHybridPointerActive() && ControllerHandler.controllerPointerActive()) {
				GameAction raw = KeyBindings.getActionForKey(event);
				if (raw == GameAction.LEFT_CLICK || raw == GameAction.RIGHT_CLICK || raw == GameAction.MIDDLE_CLICK) {
					return false;
				}
				if (event.code == Input.Keys.BUTTON_R2 || event.code == Input.Keys.BUTTON_A || raw == SPDAction.CONFIRM) {
					if (Game.inputHandler != null) {
						Game.inputHandler.emulateTouch(ControllerHandler.CONTROLLER_POINTER_ID, PointerEvent.LEFT, event.pressed);
					}
					return true;
				}
				if (event.code == Input.Keys.BUTTON_L2 || event.code == Input.Keys.BUTTON_X || raw == SPDAction.SECONDARY) {
					if (Game.inputHandler != null) {
						Game.inputHandler.emulateTouch(ControllerHandler.CONTROLLER_POINTER_ID, PointerEvent.RIGHT, event.pressed);
					}
					return true;
				}
			}
		}

		if (shouldYieldAll() || !isNavAllowedForCurrentDevice()) return false;

		// Preserve desktop Right-Alt + Enter fullscreen shortcut
		if (event.code == Input.Keys.ENTER && InputMode.isAltHeld()) {
			return false;
		}
		if (event.code == Input.Keys.ALT_RIGHT) {
			return false;
		}

		// Yield typing to focused TextInput, except Escape which unfocuses it back to button nav
		if (TextInput.hasActiveTextInput() && TextInput.hasKeyboardFocus()
				&& KeyEvent.isKeyboardKey(event.code)) {
			if (event.code == Input.Keys.ESCAPE) {
				if (!event.pressed) {
					unfocusAllTextInputs();
					requestRefocus();
				}
				return true;
			}
			return false;
		}

		Scene s = Game.scene();
		if (!(s instanceof PixelScene)) return false;
		PixelScene scene = (PixelScene) s;

		// Check TileCursor in GameScene when no Window / RightClickMenu / InventoryPane covers it
		if (scene instanceof GameScene && !GameScene.showingWindow() && findRightClickMenu(scene) == null) {
			InventoryPane inv = ((GameScene) scene).inventoryPane();
			boolean invActive = inv != null && inv.visible && (inv.isSelecting() || inv.isKbFocused());
			if (!invActive) {
				TileCursor cursor = GameScene.tileCursor();
				if (cursor != null && cursor.isActive()) {
					return cursor.onKeyEvent(event);
				}
				return false;
			}
		}

		Group scope = resolveActiveScope(scene);
		if (scope == null || scope instanceof RadialMenu) {
			return false;
		}

		if (scope != currentScope || needsRefocus || scrollDirty || !isFocusedStillValid() || targets.isEmpty()) {
			if (scope != currentScope) {
				onScopeChanged(scope);
			}
			refreshTargets(scope);
			needsRefocus = false;
			scrollDirty = false;
		}

		GameAction action = InputMode.resolveAction(event);

		// Allow InventoryPane bag switching / closing shortcuts directly
		if (scope instanceof InventoryPane) {
			InventoryPane inv = (InventoryPane) scope;
			if (action == SPDAction.INVENTORY && !inv.isSelecting()) {
				if (!event.pressed) {
					inv.setKbFocused(false);
					clearFocus();
				}
				return true;
			}
			if (action == SPDAction.BAG_1 || action == SPDAction.BAG_2 || action == SPDAction.BAG_3
					|| action == SPDAction.BAG_4 || action == SPDAction.BAG_5) {
				if (!event.pressed) {
					requestRefocus();
				}
				return false; // Let BagButton handle it
			}
		}

		// Directional navigation
		Point dir = InputMode.navigationDirection(event);
		if (!dir.isZero()) {
			GameAction dirAction = !InputMode.directionFromAction(action).isZero() ? action : directionActionFor(dir);
			if (event.pressed) {
				if (heldDir1 == SPDAction.NONE) {
					heldDir1 = dirAction;
					handleDirection(dir.x, dir.y, scope);
					armRepeat();
				} else if (heldDir2 == SPDAction.NONE && heldDir1 != dirAction) {
					heldDir2 = dirAction;
					Point combined = combinedHeldDir();
					if (!combined.isZero()) {
						handleDirection(combined.x, combined.y, scope);
						armRepeat();
					}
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

		// Slider step with ZOOM_IN / ZOOM_OUT (+/- or LT/RT)
		if (focused != null && focused.slider != null
				&& (action == SPDAction.ZOOM_IN || action == SPDAction.ZOOM_OUT)) {
			if (!event.pressed) {
				focused.slider.stepValue(action == SPDAction.ZOOM_IN ? +1 : -1);
			}
			return true;
		}

		// Read-only / scrollable pane paging with ZOOM_IN / ZOOM_OUT
		if ((action == SPDAction.ZOOM_IN || action == SPDAction.ZOOM_OUT) && findScrollablePane(scope) != null) {
			ScrollPane sp = findScrollablePane(scope);
			if (sp != null && sp.canScrollVertically()) {
				if (!event.pressed) {
					float step = sp.height() * 0.65f * (action == SPDAction.ZOOM_IN ? 1f : -1f);
					sp.scrollByContent(step);
				}
				return true;
			}
		}

		// Tab / bag cycling
		if (InputMode.isTabNext(event) || InputMode.isTabPrev(event)) {
			int delta = InputMode.isTabNext(event) ? +1 : -1;
			if (scope instanceof WndTabbed) {
				if (!event.pressed) {
					((WndTabbed) scope).cycleTab(delta);
				}
				return true;
			} else if (scope instanceof InventoryPane) {
				if (!event.pressed) {
					((InventoryPane) scope).cycleBag(delta);
					requestRefocus();
				}
				return true;
			} else if (focused != null && focused.slider != null) {
				if (!event.pressed) {
					focused.slider.stepValue(delta);
				}
				return true;
			}
		}

		// Confirm
		if (InputMode.isConfirmAction(event, true)) {
			if (!event.pressed) {
				triggerConfirm(scope);
			}
			return true;
		}

		// Secondary (context menu / long click / quickslot assign)
		if (InputMode.isSecondaryAction(event)) {
			if (!event.pressed) {
				triggerSecondary();
			}
			return true;
		}

		// Back
		if (InputMode.isBackAction(event)) {
			if (!event.pressed) {
				triggerBack(scene, scope);
			}
			return true;
		}

		// Block unrelated gameplay hotkeys (Z, Q, 1-6, etc.) from leaking while InventoryPane is active
		if (scope instanceof InventoryPane) {
			return true;
		}

		return false;
	}

	private static void unfocusAllTextInputs() {
		Scene s = Game.scene();
		if (s == null) return;
		unfocusInGroup(s);
	}

	private static void unfocusInGroup(Group g) {
		if (g == null) return;
		for (Gizmo child : g.membersArray()) {
			if (child instanceof TextInput) {
				((TextInput) child).unfocusInput();
			} else if (child instanceof Group) {
				unfocusInGroup((Group) child);
			}
		}
	}

	private static void handleDirection(int dx, int dy, Group scope) {
		if (sliderGrabbed && focused != null && focused.slider != null) {
			if (dx != 0) {
				focused.slider.stepValue(dx > 0 ? +1 : -1);
			}
			return;
		}

		if (targets.isEmpty()) {
			ScrollPane sp = findScrollablePane(scope);
			if (sp != null && dy != 0) {
				sp.scrollByContent(dy * 24f);
			}
			return;
		}

		if (focused == null) {
			selectInitialTarget(scope);
			return;
		}

		FocusTarget next = findBestNeighbor(focused, dx, dy);
		if (next != null) {
			setFocused(next);
		} else if (dy != 0 && focused.scrollItem != null && focused.scrollItem.pane != null) {
			focused.scrollItem.pane.scrollByContent(dy * 24f);
		} else if (dy != 0 && targets.size() > 1 && isVerticalList(targets)) {
			// Wrap cleanly on single-column vertical menus (e.g., WndOptions, RightClickMenu, WndGame)
			setFocused(dy > 0 ? targets.get(0) : targets.get(targets.size() - 1));
		} else if (dy != 0) {
			ScrollPane sp = findScrollablePane(scope);
			if (sp != null && sp.canScrollVertically()) {
				sp.scrollByContent(dy * 24f);
			}
		}
	}

	private static boolean isVerticalList(ArrayList<FocusTarget> list) {
		float firstX = list.get(0).cx();
		for (int i = 1; i < list.size(); i++) {
			if (Math.abs(list.get(i).cx() - firstX) > 12f) {
				return false;
			}
		}
		return true;
	}

	private static FocusTarget findBestNeighbor(FocusTarget cur, int dx, int dy) {
		float cx = cur.cx();
		float cy = cur.cy();
		float len = (float) Math.sqrt(dx * dx + dy * dy);
		float ndx = dx / len;
		float ndy = dy / len;

		FocusTarget best = null;
		float bestScore = Float.POSITIVE_INFINITY;

		for (FocusTarget cand : targets) {
			if (cand == cur || !cand.enabled) continue;
			float vx = cand.cx() - cx;
			float vy = cand.cy() - cy;

			// Primary projection along direction
			float along = vx * ndx + vy * ndy;
			if (along <= 1.5f) continue;

			// Perpendicular distance
			float perp = Math.abs(vx * (-ndy) + vy * ndx);

			// Reward overlapping projection along perpendicular axis (aligned grid rows/cols)
			boolean overlaps = false;
			if (dx != 0 && dy == 0) {
				overlaps = cand.y < cur.y + cur.h - 1f && cand.y + cand.h > cur.y + 1f;
			} else if (dy != 0 && dx == 0) {
				overlaps = cand.x < cur.x + cur.w - 1f && cand.x + cand.w > cur.x + 1f;
			}

			float score = along + perp * (overlaps ? 0.6f : 2.6f);
			if (score < bestScore) {
				bestScore = score;
				best = cand;
			}
		}
		return best;
	}

	private static void triggerConfirm(Group scope) {
		if (focused == null || !focused.enabled) {
			selectInitialTarget(scope);
			if (focused == null || !focused.enabled) return;
		}
		if (focused.slider != null) {
			sliderGrabbed = !sliderGrabbed;
			Sample.INSTANCE.play(Assets.Sounds.CLICK);
		} else if (focused.button != null) {
			focused.button.triggerClick();
			requestRefocus();
		} else if (focused.scrollItem != null && focused.scrollItem.onConfirm != null) {
			focused.scrollItem.onConfirm.run();
			requestRefocus();
		} else if (focused.textInput != null) {
			focused.textInput.focusInput();
		}
	}

	private static void triggerSecondary() {
		if (focused == null || !focused.enabled) return;
		if (focused.button != null) {
			Scene s = Game.scene();
			RightClickMenu before = s != null ? findRightClickMenu(s) : null;
			focused.button.triggerRightClick();
			RightClickMenu after = s != null ? findRightClickMenu(s) : null;
			if (after == null || after == before) {
				focused.button.triggerLongClick();
			}
			requestRefocus();
		} else if (focused.scrollItem != null && focused.scrollItem.onSecondary != null) {
			focused.scrollItem.onSecondary.run();
			requestRefocus();
		}
	}

	private static void triggerBack(PixelScene scene, Group scope) {
		if (sliderGrabbed) {
			sliderGrabbed = false;
			Sample.INSTANCE.play(Assets.Sounds.CLICK);
			return;
		}
		if (scope instanceof RightClickMenu) {
			((RightClickMenu) scope).closeMenu();
			requestRefocus();
			return;
		}
		// Nested item menus live under InventoryPane; close them before leaving the pane.
		if (scope instanceof InventoryPane) {
			RightClickMenu nested = findRightClickMenu(scope);
			if (nested != null) {
				nested.closeMenu();
				requestRefocus();
				return;
			}
			InventoryPane inv = (InventoryPane) scope;
			if (inv.isSelecting()) {
				inv.cancelSelectorFromFocus();
			} else {
				inv.setKbFocused(false);
			}
			clearFocus();
			return;
		}
		if (scope instanceof Window) {
			((Window) scope).onBackPressed();
			requestRefocus();
			return;
		}
		if (scope == scene) {
			scene.invokeBackPressed();
			requestRefocus();
		}
	}

	public static void update(PixelScene scene) {
		if (scene == null) return;
		pulseTime += Game.elapsed;

		if (shouldYieldAll() || !isNavAllowedForCurrentDevice()) {
			if (currentScope != null) {
				clearFocus();
			}
			return;
		}

		Group scope = resolveActiveScope(scene);
		if (scope == null || scope instanceof RadialMenu) {
			if (currentScope != null) {
				clearFocus();
			}
			return;
		}

		if (scope != currentScope || needsRefocus || !isFocusedStillValid()) {
			if (scope != currentScope) {
				onScopeChanged(scope);
			}
			refreshTargets(scope);
			needsRefocus = false;
			scrollDirty = false;
		} else {
			if (trackedScrollPane != null && trackedScrollPane.contentCamera() != null) {
				float sx = trackedScrollPane.contentCamera().scroll.x;
				float sy = trackedScrollPane.contentCamera().scroll.y;
				if (sx != lastScrollX || sy != lastScrollY) {
					lastScrollX = sx;
					lastScrollY = sy;
					scrollDirty = true;
					if (focused != null) {
						refreshCoordinatesOnly(focused);
						updateTrackedFocusedPos();
					}
				}
			} else if (focused != null && focused.component != null) {
				float lx = focused.component.left();
				float ty = focused.component.top();
				if (lx != lastFocusedLeft || ty != lastFocusedTop) {
					refreshCoordinatesOnly(focused);
					updateTrackedFocusedPos();
				}
			}
		}

		// Controller stick nav & scroll inside UI scopes
		if (InputMode.isNativeController() && ControllerHandler.isControllerConnected()) {
			GameAction newStick = InputMode.directionFromStick(
					ControllerHandler.leftStickPosition.x,
					ControllerHandler.leftStickPosition.y,
					false);
			if (newStick != stickDir) {
				stickDir = newStick;
				if (stickDir != SPDAction.NONE) {
					if (scrollDirty || needsRefocus || targets.isEmpty()) {
						refreshTargets(scope);
						needsRefocus = false;
						scrollDirty = false;
					}
					Point d = InputMode.directionFromAction(stickDir);
					handleDirection(d.x, d.y, scope);
					armRepeat();
				} else if (heldDir1 == SPDAction.NONE) {
					repeatArmed = false;
				}
			}

			float rsy = ControllerHandler.rightStickPosition.y;
			if (Math.abs(rsy) >= InputMode.stickDeadzone()) {
				ScrollPane sp = trackedScrollPane != null ? trackedScrollPane : findScrollablePane(scope);
				if (sp != null && sp.canScrollVertically()) {
					sp.scrollByContent(rsy * 140f * Game.elapsed);
				}
			}
		}

		if (repeatArmed) {
			repeatTimer -= Game.elapsed;
			if (repeatTimer <= 0f) {
				repeatTimer = InputMode.uiRepeatInterval();
				if (stickDir != SPDAction.NONE) {
					if (scrollDirty || needsRefocus || targets.isEmpty()) {
						refreshTargets(scope);
						needsRefocus = false;
						scrollDirty = false;
					}
					Point d = InputMode.directionFromAction(stickDir);
					handleDirection(d.x, d.y, scope);
				} else if (heldDir1 != SPDAction.NONE) {
					if (scrollDirty || needsRefocus || targets.isEmpty()) {
						refreshTargets(scope);
						needsRefocus = false;
						scrollDirty = false;
					}
					Point combined = combinedHeldDir();
					if (!combined.isZero()) {
						handleDirection(combined.x, combined.y, scope);
					}
				} else {
					repeatArmed = false;
				}
			}
		}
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

	private static Point combinedHeldDir() {
		Point p = new Point();
		p.offset(InputMode.directionFromAction(heldDir1));
		p.offset(InputMode.directionFromAction(heldDir2));
		return new Point(Integer.compare(p.x, 0), Integer.compare(p.y, 0));
	}

	private static void armRepeat() {
		repeatArmed = true;
		repeatTimer = InputMode.uiRepeatInitialDelay();
	}

	private static void clearHold() {
		heldDir1 = heldDir2 = stickDir = SPDAction.NONE;
		repeatArmed = false;
		repeatTimer = 0f;
	}

	public static void draw(PixelScene scene) {
		if (scene == null || focused == null) return;
		if (InputMode.lastDevice == InputMode.Device.MOUSE) return;
		if (!isNavAllowedForCurrentDevice()) return;
		if (shouldYieldAll()) return;

		Group scope = resolveActiveScope(scene);
		if (scope == null || scope instanceof RadialMenu) return;

		Camera ui = PixelScene.uiCamera;
		if (ui == null) return;

		// Always outline in uiCamera space. Drawing a window-sized rect with the
		// dungeon camera is what left the large yellow boxes on the map.
		float localW, localH;
		Camera src;
		float sx, sy;
		if (focused.component != null) {
			src = componentCamera(focused.component);
			sx = focused.component.left();
			sy = focused.component.top();
			localW = focused.component.width();
			localH = focused.component.height();
		} else if (focused.scrollItem != null && focused.scrollItem.pane != null) {
			src = focused.scrollItem.pane.contentCamera();
			sx = focused.scrollItem.x;
			sy = focused.scrollItem.y;
			localW = focused.scrollItem.w;
			localH = focused.scrollItem.h;
		} else {
			src = ui;
			sx = focused.x;
			sy = focused.y;
			localW = focused.w;
			localH = focused.h;
		}

		RectBox box = projectRect(src, ui, sx, sy, localW, localH);
		if (box == null || !outlineIsThinControl(localW, localH, box.w, box.h)) return;
		if (box.x > ui.width || box.y > ui.height || box.x + box.w < 0 || box.y + box.h < 0) return;

		ensureRingBars();
		int color = sliderGrabbed ? COLOR_GRAB : COLOR_FOCUS;
		float alpha = 0.55f + 0.20f * (float) Math.sin(pulseTime * 7f);
		float t = 1f;
		float rx = box.x;
		float ry = box.y;
		float rw = box.w;
		float rh = box.h;

		ringBars[0].place(rx - 1, ry - 1, rw + 2, t);
		ringBars[1].place(rx - 1, ry + rh - t, rw + 2, t);
		ringBars[2].place(rx - 1, ry - 1, t, rh + 2);
		ringBars[3].place(rx + rw - t, ry - 1, t, rh + 2);

		for (RingBar bar : ringBars) {
			bar.camera = ui;
			bar.color(color);
			bar.alpha(alpha);
			bar.draw();
		}
	}

	/** True when both the control and its uiCamera projection are a normal widget, not a panel or a bad camera mix. */
	static boolean outlineIsThinControl(float localW, float localH, float projW, float projH) {
		if (localW < 4f || localH < 4f || projW < 4f || projH < 4f) return false;
		if (localW > 280f || localH > 80f || projW > 280f || projH > 80f) return false;
		float rw = projW / localW;
		float rh = projH / localH;
		return rw >= 0.5f && rw <= 2.5f && rh >= 0.5f && rh <= 2.5f;
	}

	private static void ensureRingBars() {
		if (ringBars[0] == null) {
			for (int i = 0; i < 4; i++) {
				ringBars[i] = new RingBar();
			}
		}
	}

	/** 1x1 mesh; scale is the bar size. Prevents a ColorBlock from filling its target. */
	private static final class RingBar extends ColorBlock {
		RingBar() {
			super(1f, 1f, COLOR_FOCUS);
			width = 1f;
			height = 1f;
			updateVertices();
			origin.set(0, 0);
		}

		void place(float x, float y, float w, float h) {
			this.x = x;
			this.y = y;
			width = 1f;
			height = 1f;
			updateVertices();
			scale.set(Math.max(1f, w), Math.max(1f, h));
		}
	}

	private static Camera drawCamera() {
		if (PixelScene.uiCamera != null && PixelScene.uiCamera.visible) {
			return PixelScene.uiCamera;
		}
		return Camera.main;
	}

	private static void onScopeChanged(Group newScope) {
		currentScope = newScope;
		currentTargetIdentity = null;
		focused = null;
		sliderGrabbed = false;
		needsRefocus = true;
		resetTracking();
		clearHold();
	}

	private static boolean isFocusedStillValid() {
		if (focused == null) {
			return targets.isEmpty();
		}
		if (focused.button != null) {
			return focused.button.exists && focused.button.visible && focused.button.active && focused.button.isFocusable();
		}
		if (focused.slider != null) {
			return focused.slider.exists && focused.slider.visible && focused.slider.active && focused.slider.isFocusable();
		}
		if (focused.textInput != null) {
			return focused.textInput.exists && focused.textInput.visible && focused.textInput.active;
		}
		if (focused.scrollItem != null) {
			return focused.scrollItem.pane != null && focused.scrollItem.pane.exists
					&& focused.scrollItem.pane.visible && focused.scrollItem.pane.active;
		}
		return true;
	}

	private static void updateTrackedFocusedPos() {
		if (focused != null && focused.component != null) {
			lastFocusedLeft = focused.component.left();
			lastFocusedTop = focused.component.top();
		} else {
			lastFocusedLeft = Float.NaN;
			lastFocusedTop = Float.NaN;
		}
	}

	private static Group resolveActiveScope(PixelScene scene) {
		// Menus are often nested under InventoryPane / windows — search deep.
		RightClickMenu topMenu = findRightClickMenu(scene);
		if (topMenu != null) return topMenu;

		Window topWin = findTopWindow(scene);
		if (topWin != null) {
			RightClickMenu winMenu = findRightClickMenu(topWin);
			if (winMenu != null) return winMenu;
			return topWin;
		}

		if (scene instanceof GameScene) {
			InventoryPane inv = ((GameScene) scene).inventoryPane();
			if (inv != null && inv.visible) {
				RightClickMenu invMenu = findRightClickMenu(inv);
				if (invMenu != null) return invMenu;
				if (inv.isSelecting() || inv.isKbFocused()) {
					return inv;
				}
			}
			return null;
		}

		return scene;
	}

	private static Window findTopWindow(Group root) {
		if (root == null) return null;
		Gizmo[] arr = root.membersArray();
		for (int i = arr.length - 1; i >= 0; i--) {
			Gizmo g = arr[i];
			if (g instanceof Window && g.visible && g.active && g.exists) {
				return (Window) g;
			}
		}
		return null;
	}

	private static RightClickMenu findRightClickMenu(Group root) {
		return findRightClickMenuDeep(root, 0);
	}

	private static RightClickMenu findRightClickMenuDeep(Group root, int depth) {
		if (root == null || depth > 12) return null;
		Gizmo[] arr = root.membersArray();
		for (int i = arr.length - 1; i >= 0; i--) {
			Gizmo g = arr[i];
			if (g == null || !g.visible || !g.active || !g.exists) continue;
			if (g instanceof RightClickMenu) {
				return (RightClickMenu) g;
			}
			if (g instanceof Group) {
				RightClickMenu found = findRightClickMenuDeep((Group) g, depth + 1);
				if (found != null) return found;
			}
		}
		return null;
	}

	private static void refreshTargets(Group scope) {
		targets.clear();
		collectFromGroup(scope, null);
		deduplicateTargets();

		FocusTarget matched = null;
		if (currentTargetIdentity != null) {
			for (FocusTarget t : targets) {
				if (t.identity == currentTargetIdentity || currentTargetIdentity.equals(t.identity)) {
					matched = t;
					break;
				}
			}
		}
		if (matched != null && matched.enabled) {
			focused = matched;
		} else {
			selectInitialTarget(scope);
		}

		trackedScrollPane = findScrollablePane(scope);
		if (trackedScrollPane != null && trackedScrollPane.contentCamera() != null) {
			lastScrollX = trackedScrollPane.contentCamera().scroll.x;
			lastScrollY = trackedScrollPane.contentCamera().scroll.y;
		} else {
			lastScrollX = Float.NaN;
			lastScrollY = Float.NaN;
		}
		updateTrackedFocusedPos();
	}

	private static void selectInitialTarget(Group scope) {
		Object preferred = null;
		if (scope instanceof Window) {
			preferred = ((Window) scope).defaultFocusTarget();
		} else if (scope instanceof PixelScene) {
			preferred = ((PixelScene) scope).defaultFocusTarget();
		} else if (scope instanceof InventoryPane) {
			preferred = ((InventoryPane) scope).defaultFocusTarget();
		}

		if (preferred != null) {
			for (FocusTarget t : targets) {
				if (t.enabled && (t.identity == preferred || preferred.equals(t.identity))) {
					setFocused(t);
					return;
				}
			}
		}

		// Otherwise pick first enabled target (preferring non-tab controls when inside WndTabbed)
		for (FocusTarget t : targets) {
			if (t.enabled && !WndTabbed.isTabButton(t.button)) {
				setFocused(t);
				return;
			}
		}
		for (FocusTarget t : targets) {
			if (t.enabled) {
				setFocused(t);
				return;
			}
		}
		focused = null;
		currentTargetIdentity = null;
	}

	private static void setFocused(FocusTarget target) {
		focused = target;
		currentTargetIdentity = target != null ? target.identity : null;
		sliderGrabbed = false;
		if (target != null && target.scrollItem != null && target.scrollItem.pane != null) {
			target.scrollItem.pane.scrollToVisible(target.scrollItem.y, target.scrollItem.y + target.scrollItem.h, 8f);
			refreshCoordinatesOnly(target);
		} else if (target != null && target.enclosingScrollPane != null && target.button != null) {
			target.enclosingScrollPane.scrollToVisible(target.button.top(), target.button.bottom(), 8f);
			refreshCoordinatesOnly(target);
		} else if (target != null && target.enclosingScrollPane != null && target.slider != null) {
			target.enclosingScrollPane.scrollToVisible(target.slider.top(), target.slider.bottom(), 8f);
			refreshCoordinatesOnly(target);
		}
		updateTrackedFocusedPos();
	}

	private static void refreshCoordinatesOnly(FocusTarget t) {
		Camera targetCam = drawCamera();
		if (targetCam == null) return;
		if (t.scrollItem != null) {
			RectBox box = projectRect(t.scrollItem.pane.contentCamera(), targetCam,
					t.scrollItem.x, t.scrollItem.y, t.scrollItem.w, t.scrollItem.h);
			if (box != null) {
				t.x = box.x; t.y = box.y; t.w = box.w; t.h = box.h;
			}
		} else if (t.component != null) {
			Camera srcCam = componentCamera(t.component);
			RectBox box = projectRect(srcCam, targetCam,
					t.component.left(), t.component.top(), t.component.width(), t.component.height());
			if (box != null) {
				t.x = box.x; t.y = box.y; t.w = box.w; t.h = box.h;
			}
		}
	}

	private static void collectFromGroup(Group g, ScrollPane enclosingScroll) {
		if (g == null || !g.visible || !g.active || !g.exists) return;

		Camera targetCam = drawCamera();
		if (targetCam == null) return;

		if (g instanceof FocusableScrollPane) {
			ScrollPane sp = (ScrollPane) g;
			RectBox clip = projectRect(sp.camera(), targetCam, sp.left(), sp.top(), sp.width(), sp.height());
			List<FocusableScrollPane.ScrollFocusItem> items = ((FocusableScrollPane) g).collectFocusItems();
			if (items != null) {
				for (FocusableScrollPane.ScrollFocusItem item : items) {
					RectBox box = projectRect(sp.contentCamera(), targetCam, item.x, item.y, item.w, item.h);
					if (box != null) {
						FocusTarget t = new FocusTarget();
						t.scrollItem = item;
						t.identity = item.identity;
						t.enabled = item.enabled;
						t.label = item.label;
						t.x = box.x; t.y = box.y; t.w = box.w; t.h = box.h;
						t.clip = clip;
						targets.add(t);
					}
				}
			}
			return;
		}

		ScrollPane nextScroll = enclosingScroll;
		RectBox scrollClip = null;
		if (g instanceof ScrollPane) {
			nextScroll = (ScrollPane) g;
			scrollClip = projectRect(nextScroll.camera(), targetCam,
					nextScroll.left(), nextScroll.top(), nextScroll.width(), nextScroll.height());
		}

		for (Gizmo child : g.membersArray()) {
			if (child == null || !child.visible || !child.active || !child.exists) continue;
			if (child instanceof Button) {
				Button b = (Button) child;
				if (b.isFocusable()) {
					RectBox box = projectRect(componentCamera(b), targetCam, b.left(), b.top(), b.width(), b.height());
					if (box != null) {
						FocusTarget t = new FocusTarget();
						t.button = b;
						t.component = b;
						t.identity = b;
						t.enabled = true;
						t.label = b.focusHoverText();
						t.x = box.x; t.y = box.y; t.w = box.w; t.h = box.h;
						t.enclosingScrollPane = enclosingScroll;
						if (enclosingScroll != null) {
							t.clip = projectRect(enclosingScroll.camera(), targetCam,
									enclosingScroll.left(), enclosingScroll.top(),
									enclosingScroll.width(), enclosingScroll.height());
						}
						targets.add(t);
					}
				}
				// Recurse inside composite buttons (e.g. QuickSlotButton -> ItemSlot)
				collectFromGroup(b, nextScroll);
			} else if (child instanceof OptionSlider) {
				OptionSlider sl = (OptionSlider) child;
				if (sl.isFocusable()) {
					RectBox box = projectRect(componentCamera(sl), targetCam, sl.left(), sl.top(), sl.width(), sl.height());
					if (box != null) {
						FocusTarget t = new FocusTarget();
						t.slider = sl;
						t.component = sl;
						t.identity = sl;
						t.enabled = true;
						t.x = box.x; t.y = box.y; t.w = box.w; t.h = box.h;
						t.enclosingScrollPane = enclosingScroll;
						targets.add(t);
					}
				}
			} else if (child instanceof TextInput) {
				TextInput ti = (TextInput) child;
				RectBox box = projectRect(componentCamera(ti), targetCam, ti.left(), ti.top(), ti.width(), ti.height());
				if (box != null) {
					FocusTarget t = new FocusTarget();
					t.textInput = ti;
					t.component = ti;
					t.identity = ti;
					t.enabled = true;
					t.x = box.x; t.y = box.y; t.w = box.w; t.h = box.h;
					t.enclosingScrollPane = enclosingScroll;
					targets.add(t);
				}
			} else if (child instanceof Group) {
				collectFromGroup((Group) child, nextScroll);
			}
		}
	}

	private static void deduplicateTargets() {
		// Remove outer wrapper button when an inner child button occupies the exact same bounds
		for (int i = targets.size() - 1; i >= 0; i--) {
			FocusTarget outer = targets.get(i);
			if (outer.button == null) continue;
			for (int j = i + 1; j < targets.size(); j++) {
				FocusTarget inner = targets.get(j);
				if (inner.button != null
						&& Math.abs(outer.x - inner.x) < 2f
						&& Math.abs(outer.y - inner.y) < 2f
						&& Math.abs(outer.w - inner.w) < 2f
						&& Math.abs(outer.h - inner.h) < 2f) {
					targets.remove(i);
					break;
				}
			}
		}
	}

	private static ScrollPane findScrollablePane(Group root) {
		if (root == null || !root.visible || !root.active) return null;
		if (root instanceof ScrollPane) {
			return (ScrollPane) root;
		}
		for (Gizmo child : root.membersArray()) {
			if (child instanceof Group && child.visible && child.active) {
				ScrollPane found = findScrollablePane((Group) child);
				if (found != null) return found;
			}
		}
		return null;
	}

	private static Camera componentCamera(Component c) {
		// Gizmo.camera() caches the first camera it sees. A button reparented onto
		// a window can keep Camera.main and paint its highlight across the dungeon.
		for (Group p = c.parent; p != null; p = p.parent) {
			if (p.camera != null) return p.camera;
		}
		if (c.camera != null) return c.camera;
		return drawCamera();
	}

	private static RectBox projectRect(Camera src, Camera dst, float x, float y, float w, float h) {
		if (src == null || dst == null || w <= 0 || h <= 0) return null;
		if (src == dst || (src.zoom == dst.zoom && src.x == dst.x && src.y == dst.y
				&& src.scroll.x == dst.scroll.x && src.scroll.y == dst.scroll.y)) {
			return new RectBox(x, y, w, h);
		}
		// Use float screen space — Camera.cameraToScreen truncates to int and can
		// inflate tiny widgets when zoom differs between Window and uiCamera.
		float scrTLX = (x - src.scroll.x) * src.zoom + src.x;
		float scrTLY = (y - src.scroll.y) * src.zoom + src.y;
		float scrBRX = (x + w - src.scroll.x) * src.zoom + src.x;
		float scrBRY = (y + h - src.scroll.y) * src.zoom + src.y;
		float dstTLX = (scrTLX - dst.x) / dst.zoom + dst.scroll.x;
		float dstTLY = (scrTLY - dst.y) / dst.zoom + dst.scroll.y;
		float dstBRX = (scrBRX - dst.x) / dst.zoom + dst.scroll.x;
		float dstBRY = (scrBRY - dst.y) / dst.zoom + dst.scroll.y;
		return new RectBox(dstTLX, dstTLY, dstBRX - dstTLX, dstBRY - dstTLY);
	}

	public static class RectBox {
		public float x, y, w, h;
		public RectBox(float x, float y, float w, float h) {
			this.x = x; this.y = y; this.w = w; this.h = h;
		}
	}

	public static class FocusTarget {
		public Button button;
		public OptionSlider slider;
		public TextInput textInput;
		public Component component;
		public FocusableScrollPane.ScrollFocusItem scrollItem;
		public ScrollPane enclosingScrollPane;
		public RectBox clip;
		public Object identity;
		public boolean enabled;
		public String label;
		public float x, y, w, h;

		public float cx() { return x + w / 2f; }
		public float cy() { return y + h / 2f; }
	}
}
