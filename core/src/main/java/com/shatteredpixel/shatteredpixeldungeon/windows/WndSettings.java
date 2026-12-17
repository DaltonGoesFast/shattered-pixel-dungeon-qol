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

package com.shatteredpixel.shatteredpixeldungeon.windows;

import com.shatteredpixel.shatteredpixeldungeon.Assets;
import com.shatteredpixel.shatteredpixeldungeon.Chrome;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.SPDAction;
import com.shatteredpixel.shatteredpixeldungeon.SPDSettings;
import com.shatteredpixel.shatteredpixeldungeon.ShatteredPixelDungeon;
import com.shatteredpixel.shatteredpixeldungeon.messages.ArabicUtils;
import com.shatteredpixel.shatteredpixeldungeon.messages.Languages;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.scenes.PixelScene;
import com.shatteredpixel.shatteredpixeldungeon.scenes.TitleScene;
import com.shatteredpixel.shatteredpixeldungeon.scenes.WelcomeScene;
import com.shatteredpixel.shatteredpixeldungeon.services.news.News;
import com.shatteredpixel.shatteredpixeldungeon.services.updates.AvailableUpdateData;
import com.shatteredpixel.shatteredpixeldungeon.services.updates.UpdateService;
import com.shatteredpixel.shatteredpixeldungeon.services.updates.Updates;
import com.shatteredpixel.shatteredpixeldungeon.sprites.CharSprite;
import com.shatteredpixel.shatteredpixeldungeon.ui.BuffIndicator;
import com.shatteredpixel.shatteredpixeldungeon.ui.CheckBox;
import com.shatteredpixel.shatteredpixeldungeon.ui.GameLog;
import com.shatteredpixel.shatteredpixeldungeon.ui.IconButton;
import com.shatteredpixel.shatteredpixeldungeon.ui.Icons;
import com.shatteredpixel.shatteredpixeldungeon.ui.InventoryPane;
import com.shatteredpixel.shatteredpixeldungeon.ui.QuickSlotButton;
import com.shatteredpixel.shatteredpixeldungeon.ui.OptionSlider;
import com.shatteredpixel.shatteredpixeldungeon.ui.HudLayout;
import com.shatteredpixel.shatteredpixeldungeon.ui.RedButton;
import com.shatteredpixel.shatteredpixeldungeon.ui.RenderedTextBlock;
import com.shatteredpixel.shatteredpixeldungeon.ui.ScrollPane;
import com.shatteredpixel.shatteredpixeldungeon.ui.Toolbar;
import com.shatteredpixel.shatteredpixeldungeon.ui.Window;
import com.shatteredpixel.shatteredpixeldungeon.utils.PlayerDebugActions;
import com.shatteredpixel.shatteredpixeldungeon.utils.TalentAutoPlan;
import com.watabou.input.ControllerHandler;
import com.watabou.input.KeyBindings;
import com.watabou.noosa.Camera;
import com.watabou.noosa.ColorBlock;
import com.watabou.noosa.Game;
import com.watabou.noosa.Gizmo;
import com.watabou.noosa.Group;
import com.watabou.noosa.Image;
import com.watabou.noosa.PointerArea;
import com.watabou.noosa.NoosaScript;
import com.watabou.noosa.audio.Sample;
import com.watabou.noosa.ui.Component;
import com.watabou.utils.Callback;
import com.watabou.utils.DeviceCompat;
import com.watabou.utils.Random;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Locale;

public class WndSettings extends WndTabbed {

	private static final int WIDTH_P	    = 122;
	private static final int WIDTH_L	    = 223;

	private static final int SLIDER_HEIGHT	= 21;
	private static final int BTN_HEIGHT	    = 16;
	private static final int INFO_WIDTH     = 16;
	private static final float GAP          = 1;

	private static IconButton makeInfoButton(final String desc) {
		return new IconButton(Icons.get(Icons.INFO)) {
			@Override
			protected void onClick() {
				super.onClick();
				ShatteredPixelDungeon.scene().addToFront(new WndMessage(desc));
			}
		};
	}

	private static void placeWithInfo(Component control, IconButton info, float x, float y, float w) {
		if (info != null) {
			control.setRect(x, y, w - INFO_WIDTH, BTN_HEIGHT);
			info.setRect(control.right(), y, INFO_WIDTH, BTN_HEIGHT);
		} else {
			control.setRect(x, y, w, BTN_HEIGHT);
		}
	}

	private QoLTab      qol;
	private VanillaTab  vanilla;
	private InputTab    input;
	private DataTab     data;
	private AdvancedTab advanced;
	private LangsTab    langs;

	public static int last_index = 0;

	public WndSettings() {
		super();

		float height;

		int width = PixelScene.landscape() ? WIDTH_L : WIDTH_P;

		qol = new QoLTab();
		qol.setSize(width, 0);
		height = qol.height();
		add( qol );

		add( new IconTab(Icons.getSettings(Icons.SETTINGS_QOL)){
			@Override
			protected void select(boolean value) {
				super.select(value);
				showTab(qol, value);
				if (value) last_index = 0;
			}
		});

		vanilla = new VanillaTab();
		vanilla.setSize(width, 0);
		height = Math.max(height, vanilla.height());
		add( vanilla );

		add( new IconTab(Icons.get(Icons.PREFS)){
			@Override
			protected void select(boolean value) {
				super.select(value);
				showTab(vanilla, value);
				if (value) last_index = 1;
			}
		});

		input = new InputTab();
		input.setSize(width, 0);
		height = Math.max(height, input.height());

		final boolean inputShown = DeviceCompat.hasHardKeyboard() || ControllerHandler.controllersSupported();
		if (inputShown) {
			add( input );
			Image icon;
			if (ControllerHandler.controllerActive || !DeviceCompat.hasHardKeyboard()){
				icon = Icons.get(Icons.CONTROLLER);
			} else {
				icon = Icons.get(Icons.KEYBOARD);
			}
			add(new IconTab(icon) {
				@Override
				protected void select(boolean value) {
					super.select(value);
					showTab(input, value);
					if (value) last_index = 2;
				}
			});
		}

		data = new DataTab();
		data.setSize(width, 0);
		height = Math.max(height, data.height());
		add( data );

		add( new IconTab(Icons.get(Icons.DATA)){
			@Override
			protected void select(boolean value) {
				super.select(value);
				showTab(data, value);
				if (value) last_index = 3;
			}
		});

		advanced = new AdvancedTab();
		advanced.setSize(width, 0);
		height = Math.max(height, advanced.height());
		add( advanced );

		add( new IconTab(Icons.getSettings(Icons.SETTINGS_ADVANCED)){
			@Override
			protected void select(boolean value) {
				super.select(value);
				showTab(advanced, value);
				if (value) last_index = 4;
			}
		});

		langs = new LangsTab();
		langs.setSize(width, 0);
		height = Math.max(height, langs.height());
		add( langs );

		IconTab langsTab = new IconTab(Icons.get(Icons.LANGS)){
			@Override
			protected void select(boolean value) {
				super.select(value);
				showTab(langs, value);
				if (value) last_index = 5;
			}

			@Override
			protected void createChildren() {
				super.createChildren();
				switch(Messages.lang().status()){
					case X_UNFINISH:
						icon.hardlight(1.5f, 0, 0);
						break;
					case __UNREVIEW:
						icon.hardlight(1.5f, 0.75f, 0f);
						break;
					case O_COMPLETE:
						break;
				}
			}

		};
		add( langsTab );

		int maxBody = (int)(PixelScene.uiCamera.height - chrome.marginVer() - tabHeight() - 8);
		boolean scroll = maxBody > 48 && height > maxBody;
		if (scroll) height = maxBody;

		resize(width, (int)Math.ceil(height));

		// Size the window first. Laying a scroll camera out before it is on screen
		// gives Android a negative glScissor at max UI scale and the process dies.
		if (scroll) {
			fitToScreen(qol, width, maxBody);
			fitToScreen(vanilla, width, maxBody);
			fitToScreen(input, width, maxBody);
			fitToScreen(data, width, maxBody);
			fitToScreen(advanced, width, maxBody);
			fitToScreen(langs, width, maxBody);
		}

		layoutTabs();

		int index = last_index;
		if (!inputShown && index >= 3){
			//input tab isn't visible, so stored indexes after it shift left
			index--;
		}
		if (index < 0 || index >= tabs.size()){
			index = 0;
		}
		select(index);

	}

	@Override
	public void hide() {
		super.hide();
		//resets generators because there's no need to retain chars for languages not selected
		ShatteredPixelDungeon.seamlessResetScene(new Game.SceneChangeCallback() {
			@Override
			public void beforeCreate() {
				Game.platform.resetGenerators();
			}
			@Override
			public void afterCreate() {
				//do nothing
			}
		});
	}

	/** Hides the scroll pane too, so a closed page does not keep eating drags. */
	private static void showTab(Component tab, boolean value) {
		tab.visible = tab.active = value;
		if (tab.parent instanceof ScrollPane) {
			tab.parent.visible = tab.parent.active = value;
		}
	}

	/** Keeps the tab row on screen. Pages taller than the phone scroll inside the window. */
	private void fitToScreen(Component tab, int width, int maxBody) {
		if (tab.parent == null || tab.height() <= maxBody) return;
		boolean wasVisible = tab.visible;
		remove(tab);
		ScrollPane pane = new ScrollPane(tab) {
			@Override
			protected void createChildren() {
				super.createChildren();
				controller.blockLevel = PointerArea.NEVER_BLOCK;
			}
		};
		add(pane);
		pane.setSize(width, maxBody);
		bindScrollCamera(tab, tab.camera);
		showTab(tab, wasVisible);
	}

	private static void bindScrollCamera(Gizmo g, Camera cam) {
		if (g == null || cam == null) return;
		g.camera = cam;
		if (g instanceof Group) {
			for (Gizmo child : ((Group) g).membersArray()) {
				bindScrollCamera(child, cam);
			}
		}
	}

	/** Display, interface, and audio. Each section's height is its bottom edge in camera space. */
	private static class VanillaTab extends Component {

		RenderedTextBlock title;
		ColorBlock sep1;
		DisplayTab display;
		UITab ui;
		AudioTab audio;

		@Override
		protected void createChildren() {
			title = PixelScene.renderTextBlock(Messages.get(this, "title"), 9);
			title.hardlight(TITLE_COLOR);
			add(title);

			sep1 = new ColorBlock(1, 1, 0xFF000000);
			add(sep1);

			display = new DisplayTab();
			add(display);
			ui = new UITab();
			add(ui);
			audio = new AudioTab();
			add(audio);
		}

		@Override
		protected void layout() {
			title.setPos((width - title.width())/2, y + GAP);
			sep1.size(width, 1);
			sep1.y = title.bottom() + 3*GAP;

			display.setSize(width, 1);
			display.setPos(0, sep1.y + 1);
			ui.setSize(width, 1);
			ui.setPos(0, display.height());
			audio.setSize(width, 1);
			audio.setPos(0, ui.height());
			height = audio.height();
		}
	}

	private static class DisplayTab extends Component {

		RenderedTextBlock title;
		ColorBlock sep1;
		CheckBox chkFullscreen;
		CheckBox chkLandscape;
		ColorBlock sep2;
		OptionSlider optBrightness;
		OptionSlider optVisGrid;
		OptionSlider optFollowIntensity;
		OptionSlider optScreenShake;

		@Override
		protected void createChildren() {
			title = PixelScene.renderTextBlock(Messages.get(this, "title"), 9);
			title.hardlight(TITLE_COLOR);
			add(title);

			sep1 = new ColorBlock(1, 1, 0xFF000000);
			add(sep1);

			String fullscreenText = Messages.get(this, "fullscreen");
			if (DeviceCompat.isAndroid()){
				fullscreenText = Messages.get(this, "hide_navigation");
			} else if (DeviceCompat.isiOS()){
				fullscreenText = Messages.get(this, "hide_gesture");
			}
			chkFullscreen = new CheckBox( fullscreenText ) {
				@Override
				protected void onClick() {
					super.onClick();
					SPDSettings.fullscreen(checked());
				}
			};
			if (Game.platform.supportsFullScreen()){
				chkFullscreen.checked(SPDSettings.fullscreen());
			} else {
				chkFullscreen.checked(true);
				chkFullscreen.enable(false);
			}
			add(chkFullscreen);

			if (DeviceCompat.isAndroid()) {
				chkLandscape = new CheckBox(Messages.get(this, "landscape")) {
					@Override
					protected void onClick() {
						super.onClick();
						SPDSettings.landscape(checked());
					}
				};
				chkLandscape.checked(SPDSettings.landscape());
				add(chkLandscape);
			}

			sep2 = new ColorBlock(1, 1, 0xFF000000);
			add(sep2);

			optBrightness = new OptionSlider(Messages.get(this, "brightness"),
					Messages.get(this, "dark"), Messages.get(this, "bright"), -2, 2) {
				@Override
				protected void onChange() {
					SPDSettings.brightness(getSelectedValue());
					// 0.8/0.91/1/1.11/1.25
					NoosaScript.brightness(1f/(1f-getSelectedValue()/10f));
					GameScene.updateFog();
				}
			};
			optBrightness.setSelectedValue(SPDSettings.brightness());
			add(optBrightness);

			optVisGrid = new OptionSlider(Messages.get(this, "visual_grid"),
					Messages.get(this, "off"), Messages.get(this, "high"), -1, 2) {
				@Override
				protected void onChange() {
					SPDSettings.visualGrid(getSelectedValue());
				}
			};
			optVisGrid.setSelectedValue(SPDSettings.visualGrid());
			add(optVisGrid);

			optFollowIntensity = new OptionSlider(Messages.get(this, "camera_follow"),
					Messages.get(this, "low"), Messages.get(this, "high"), 1, 4) {
				@Override
				protected void onChange() {
					SPDSettings.cameraFollow(getSelectedValue());
				}
			};
			optFollowIntensity.setSelectedValue(SPDSettings.cameraFollow());
			add(optFollowIntensity);

			optScreenShake = new OptionSlider(Messages.get(this, "screenshake"),
					Messages.get(this, "off"), Messages.get(this, "high"), 0, 4) {
				@Override
				protected void onChange() {
					SPDSettings.screenShake(getSelectedValue());
				}
			};
			optScreenShake.setSelectedValue(SPDSettings.screenShake());
			add(optScreenShake);

		}

		@Override
		protected void layout() {

			float bottom = y;

			title.setPos((width - title.width())/2, bottom + GAP);
			sep1.size(width, 1);
			sep1.y = title.bottom() + 3*GAP;

			bottom = sep1.y + 1;

			chkFullscreen.setRect(0, bottom + GAP, width, BTN_HEIGHT);
			bottom = chkFullscreen.bottom();

			if (chkLandscape != null) {
				chkLandscape.setRect(0, bottom + GAP, width, BTN_HEIGHT);
				bottom = chkLandscape.bottom();
			}

			sep2.size(width, 1);
			sep2.y = bottom + GAP;
			bottom = sep2.y + 1;

			if (width > 200){
				optBrightness.setRect(0, bottom + GAP, width/2-GAP/2, SLIDER_HEIGHT);
				optVisGrid.setRect(optBrightness.right() + GAP, optBrightness.top(), width/2-GAP/2, SLIDER_HEIGHT);

				optFollowIntensity.setRect(0, optVisGrid.bottom() + GAP, width/2-GAP/2, SLIDER_HEIGHT);
				optScreenShake.setRect(optFollowIntensity.right() + GAP, optFollowIntensity.top(), width/2-GAP/2, SLIDER_HEIGHT);
			} else {
				optBrightness.setRect(0, bottom + GAP, width, SLIDER_HEIGHT);
				optVisGrid.setRect(0, optBrightness.bottom() + GAP, width, SLIDER_HEIGHT);

				optFollowIntensity.setRect(0, optVisGrid.bottom() + GAP, width, SLIDER_HEIGHT);
				optScreenShake.setRect(0, optFollowIntensity.bottom() + GAP, width, SLIDER_HEIGHT);
			}

			height = Math.max( optFollowIntensity.bottom(), optScreenShake.bottom() );
		}

	}

	private static class UITab extends Component {

		RenderedTextBlock title;

		ColorBlock sep1;
		OptionSlider optUIMode;
		OptionSlider optUIScale;
		RedButton btnToolbarSettings;
		CheckBox chkFlipTags;
		ColorBlock sep2;
		CheckBox chkFont;
		CheckBox chkVibrate;

		@Override
		protected void createChildren() {
			title = PixelScene.renderTextBlock(Messages.get(this, "title"), 9);
			title.hardlight(TITLE_COLOR);
			add(title);

			sep1 = new ColorBlock(1, 1, 0xFF000000);
			add(sep1);

			//add slider for UI size only if device has enough space to support it
			float wMin = Game.width / PixelScene.MIN_WIDTH_FULL;
			float hMin = Game.height / PixelScene.MIN_HEIGHT_FULL;
			if (Math.min(wMin, hMin) >= 2*Game.density){
				optUIMode = new OptionSlider(
						Messages.get(this, "ui_mode"),
						Messages.get(this, "mobile"),
						Messages.get(this, "full"),
						0,
						2
				) {
					@Override
					protected void onChange() {
						SPDSettings.interfaceSize(getSelectedValue());
						ShatteredPixelDungeon.seamlessResetScene();
					}
				};
				optUIMode.setSelectedValue(SPDSettings.interfaceSize());
				add(optUIMode);
			}

			if ((int)Math.ceil(2* Game.density) < PixelScene.maxDefaultZoom) {
				optUIScale = new OptionSlider(Messages.get(this, "scale"),
						(int)Math.ceil(2* Game.density)+ "X",
						PixelScene.maxDefaultZoom + "X",
						(int)Math.ceil(2* Game.density),
						PixelScene.maxDefaultZoom ) {
					@Override
					protected void onChange() {
						if (getSelectedValue() != SPDSettings.scale()) {
							SPDSettings.scale(getSelectedValue());
							ShatteredPixelDungeon.seamlessResetScene();
						}
					}
				};
				optUIScale.setSelectedValue(PixelScene.defaultZoom);
				add(optUIScale);
			}

			if (SPDSettings.interfaceSize() == 0) {
				btnToolbarSettings = new RedButton(Messages.get(this, "toolbar_settings"), 9){
					@Override
					protected void onClick() {
						ShatteredPixelDungeon.scene().addToFront(new Window(){

							RenderedTextBlock barDesc;
							RedButton btnSplit; RedButton btnGrouped; RedButton btnCentered;
							CheckBox chkQuickSwapper;
							RenderedTextBlock swapperDesc;
							CheckBox chkFlipToolbar;
							CheckBox chkFlipTags;

							{
								barDesc = PixelScene.renderTextBlock(Messages.get(WndSettings.UITab.this, "mode"), 9);
								add(barDesc);

								btnSplit = new RedButton(Messages.get(WndSettings.UITab.this, "split")) {
									@Override
									protected void onClick() {
										textColor(TITLE_COLOR);
										btnGrouped.textColor(WHITE);
										btnCentered.textColor(WHITE);
										SPDSettings.toolbarMode(Toolbar.Mode.SPLIT.name());
										Toolbar.updateLayout();
									}
								};
								if (SPDSettings.toolbarMode().equals(Toolbar.Mode.SPLIT.name())) {
									btnSplit.textColor(TITLE_COLOR);
								}
								add(btnSplit);

								btnGrouped = new RedButton(Messages.get(WndSettings.UITab.this, "group")) {
									@Override
									protected void onClick() {
										btnSplit.textColor(WHITE);
										textColor(TITLE_COLOR);
										btnCentered.textColor(WHITE);
										SPDSettings.toolbarMode(Toolbar.Mode.GROUP.name());
										Toolbar.updateLayout();
									}
								};
								if (SPDSettings.toolbarMode().equals(Toolbar.Mode.GROUP.name())) {
									btnGrouped.textColor(TITLE_COLOR);
								}
								add(btnGrouped);

								btnCentered = new RedButton(Messages.get(WndSettings.UITab.this, "center")) {
									@Override
									protected void onClick() {
										btnSplit.textColor(WHITE);
										btnGrouped.textColor(WHITE);
										textColor(TITLE_COLOR);
										SPDSettings.toolbarMode(Toolbar.Mode.CENTER.name());
										Toolbar.updateLayout();
									}
								};
								if (SPDSettings.toolbarMode().equals(Toolbar.Mode.CENTER.name())) {
									btnCentered.textColor(TITLE_COLOR);
								}
								add(btnCentered);

								chkQuickSwapper = new CheckBox(Messages.get(WndSettings.UITab.this, "quickslot_swapper")) {
									@Override
									protected void onClick() {
										super.onClick();
										SPDSettings.quickSwapper(checked());
										Toolbar.updateLayout();
									}
								};
								chkQuickSwapper.checked(SPDSettings.quickSwapper());

								add(chkQuickSwapper);

								swapperDesc = PixelScene.renderTextBlock(Messages.get(WndSettings.UITab.this, "swapper_desc"), 5);
								swapperDesc.hardlight(0x888888);
								add(swapperDesc);

								chkFlipToolbar = new CheckBox(Messages.get(WndSettings.UITab.this, "flip_toolbar")) {
									@Override
									protected void onClick() {
										super.onClick();
										SPDSettings.flipToolbar(checked());
										Toolbar.updateLayout();
									}
								};
								chkFlipToolbar.checked(SPDSettings.flipToolbar());
								add(chkFlipToolbar);

								chkFlipTags = new CheckBox(Messages.get(WndSettings.UITab.this, "flip_indicators")){
									@Override
									protected void onClick() {
										super.onClick();
										SPDSettings.flipTags(checked());
										GameScene.layoutTags();
									}
								};
								chkFlipTags.checked(SPDSettings.flipTags());
								add(chkFlipTags);

								//layout
								resize(WIDTH_P, 0);

								barDesc.setPos((width - barDesc.width()) / 2f, GAP);
								PixelScene.align(barDesc);

								int btnWidth = (int) (width - 2 * GAP) / 3;
								btnSplit.setRect(0, barDesc.bottom() + GAP, btnWidth, BTN_HEIGHT-2);
								btnGrouped.setRect(btnSplit.right() + GAP, btnSplit.top(), btnWidth, BTN_HEIGHT-2);
								btnCentered.setRect(btnGrouped.right() + GAP, btnSplit.top(), btnWidth, BTN_HEIGHT-2);

								chkQuickSwapper.setRect(0, btnGrouped.bottom() + GAP, width, BTN_HEIGHT);

								swapperDesc.maxWidth(width);
								swapperDesc.setPos(0, chkQuickSwapper.bottom() + 1);

								if (width > 200) {
									chkFlipToolbar.setRect(0, swapperDesc.bottom() + GAP, width / 2 - 1, BTN_HEIGHT);
									chkFlipTags.setRect(chkFlipToolbar.right() + GAP, chkFlipToolbar.top(), width / 2 - 1, BTN_HEIGHT);
								} else {
									chkFlipToolbar.setRect(0, swapperDesc.bottom() + GAP, width, BTN_HEIGHT);
									chkFlipTags.setRect(0, chkFlipToolbar.bottom() + GAP, width, BTN_HEIGHT);
								}

								resize(WIDTH_P, (int)chkFlipTags.bottom());

							}
						});
					}
				};
				add(btnToolbarSettings);

			} else {

				chkFlipTags = new CheckBox(Messages.get(this, "flip_indicators")) {
					@Override
					protected void onClick() {
						super.onClick();
						SPDSettings.flipTags(checked());
						GameScene.layoutTags();
					}
				};
				chkFlipTags.checked(SPDSettings.flipTags());
				add(chkFlipTags);

			}

			sep2 = new ColorBlock(1, 1, 0xFF000000);
			add(sep2);

			chkFont = new CheckBox(Messages.get(this, "system_font")){
				@Override
				protected void onClick() {
					super.onClick();
					ShatteredPixelDungeon.seamlessResetScene(new Game.SceneChangeCallback() {
						@Override
						public void beforeCreate() {
							SPDSettings.systemFont(checked());
						}

						@Override
						public void afterCreate() {
							//do nothing
						}
					});
				}
			};
			chkFont.checked(SPDSettings.systemFont());
			add(chkFont);

			chkVibrate = new CheckBox(Messages.get(this, "vibration")){
				@Override
				protected void onClick() {
					super.onClick();
					SPDSettings.vibration(checked());
					if (checked()){
						Game.vibrate(250);
					}
				}
			};
			chkVibrate.enable(Game.platform.supportsVibration());
			if (chkVibrate.active) {
				chkVibrate.checked(SPDSettings.vibration());
			}
			add(chkVibrate);
		}

		@Override
		protected void layout() {
			title.setPos((width - title.width())/2, y + GAP);
			sep1.size(width, 1);
			sep1.y = title.bottom() + 3*GAP;

			height = sep1.y + 1;

			if (optUIMode != null && optUIScale != null && width > 200){
				optUIMode.setRect(0, height + GAP, width/2-1, SLIDER_HEIGHT);
				optUIScale.setRect(width/2+1, height + GAP, width/2-1, SLIDER_HEIGHT);
				height = optUIScale.bottom();
			} else {
				if (optUIMode != null) {
					optUIMode.setRect(0, height + GAP, width, SLIDER_HEIGHT);
					height = optUIMode.bottom();
				}

				if (optUIScale != null) {
					optUIScale.setRect(0, height + GAP, width, SLIDER_HEIGHT);
					height = optUIScale.bottom();
				}
			}

			if (btnToolbarSettings != null) {
				btnToolbarSettings.setRect(0, height + GAP, width, BTN_HEIGHT);
				height = btnToolbarSettings.bottom();
			} else {
				chkFlipTags.setRect(0, height + GAP, width, BTN_HEIGHT);
				height = chkFlipTags.bottom();
			}

			sep2.size(width, 1);
			sep2.y = height + GAP;

			if (width > 200) {
				chkFont.setRect(0, sep2.y + 1 + GAP, width/2-1, BTN_HEIGHT);
				chkVibrate.setRect(chkFont.right()+2, chkFont.top(), width/2-1, BTN_HEIGHT);
				height = chkVibrate.bottom();

			} else {
				chkFont.setRect(0, sep2.y + 1 + GAP, width, BTN_HEIGHT);
				chkVibrate.setRect(0, chkFont.bottom() + GAP, width, BTN_HEIGHT);
				height = chkVibrate.bottom();
			}
		}

	}

	private static class InputTab extends Component{

		RenderedTextBlock title;
		ColorBlock sep1;

		RedButton btnKeyBindings;
		RedButton btnControllerBindings;

		ColorBlock sep2;

		CheckBox chkKeyboardNav;
		CheckBox chkAimTrajectory;
		IconButton infoAimTrajectory;
		CheckBox chkControlHints;
		CheckBox chkSwapConfirmCancel;

		ColorBlock sep3;

		OptionSlider optControllerMode;
		OptionSlider optControlSens;
		OptionSlider optHoldMoveSens;
		OptionSlider optControllerDeadzone;
		OptionSlider optUiRepeatSpeed;

		private static String controllerModeTitle(int mode) {
			String base = Messages.get(InputTab.class, "controller_mode");
			if (mode == 0) return base + ": Native";
			if (mode == 1) return base + ": Hybrid";
			return base + ": Classic";
		}

		@Override
		protected void createChildren() {
			title = PixelScene.renderTextBlock(Messages.get(this, "title"), 9);
			title.hardlight(TITLE_COLOR);
			add(title);

			sep1 = new ColorBlock(1, 1, 0xFF000000);
			add(sep1);

			if (DeviceCompat.hasHardKeyboard()){

				btnKeyBindings = new RedButton(Messages.get(this, "key_bindings")){
					@Override
					protected void onClick() {
						super.onClick();
						ShatteredPixelDungeon.scene().addToFront(new WndKeyBindings(false));
					}
				};

				add(btnKeyBindings);
			}

			if (ControllerHandler.controllersSupported()){
				btnControllerBindings = new RedButton(Messages.get(this, "controller_bindings")){
					@Override
					protected void onClick() {
						super.onClick();
						ShatteredPixelDungeon.scene().addToFront(new WndKeyBindings(true));
					}
				};

				add(btnControllerBindings);
			}

			sep2 = new ColorBlock(1, 1, 0xFF000000);
			add(sep2);

			chkKeyboardNav = new CheckBox(Messages.get(this, "keyboard_nav")) {
				@Override
				protected void onClick() {
					super.onClick();
					SPDSettings.keyboardNav(checked());
				}
			};
			chkKeyboardNav.checked(SPDSettings.keyboardNav());
			add(chkKeyboardNav);

			chkAimTrajectory = new CheckBox(Messages.get(this, "aim_trajectory")) {
				@Override
				protected void onClick() {
					super.onClick();
					SPDSettings.aimTrajectoryPreview(checked());
				}
			};
			chkAimTrajectory.checked(SPDSettings.aimTrajectoryPreview());
			add(chkAimTrajectory);

			infoAimTrajectory = makeInfoButton(Messages.get(this, "aim_trajectory_desc"));
			add(infoAimTrajectory);

			chkControlHints = new CheckBox(Messages.get(this, "control_hints")) {
				@Override
				protected void onClick() {
					super.onClick();
					SPDSettings.controlHints(checked());
				}
			};
			chkControlHints.checked(SPDSettings.controlHints());
			add(chkControlHints);

			chkSwapConfirmCancel = new CheckBox(Messages.get(this, "swap_confirm_cancel")) {
				@Override
				protected void onClick() {
					super.onClick();
					SPDSettings.swapConfirmCancel(checked());
				}
			};
			chkSwapConfirmCancel.checked(SPDSettings.swapConfirmCancel());
			add(chkSwapConfirmCancel);

			sep3 = new ColorBlock(1, 1, 0xFF000000);
			add(sep3);

			optControllerMode = new OptionSlider(
					controllerModeTitle(SPDSettings.controllerMode()),
					Messages.get(this, "mode_native"),
					Messages.get(this, "mode_classic"),
					0,
					2
			) {
				@Override
				protected void onChange() {
					int mode = getSelectedValue();
					SPDSettings.controllerMode(mode);
					setTitle(controllerModeTitle(mode));
					if (mode != 2) {
						ControllerHandler.setControllerPointer(false);
					}
				}
			};
			optControllerMode.setSelectedValue(SPDSettings.controllerMode());
			add(optControllerMode);

			optControlSens = new OptionSlider(
					Messages.get(this, "controller_sensitivity"),
					"1",
					"10",
					1,
					10
			) {
				@Override
				protected void onChange() {
					SPDSettings.controllerPointerSensitivity(getSelectedValue());
				}
			};
			optControlSens.setSelectedValue(SPDSettings.controllerPointerSensitivity());
			add(optControlSens);

			optHoldMoveSens = new OptionSlider(
					Messages.get(this, "movement_sensitivity"),
					Messages.get(this, "off"),
					Messages.get(this, "high"),
					0,
					4
			) {
				@Override
				protected void onChange() {
					SPDSettings.movementHoldSensitivity(getSelectedValue());
				}
			};
			optHoldMoveSens.setSelectedValue(SPDSettings.movementHoldSensitivity());
			add(optHoldMoveSens);

			optControllerDeadzone = new OptionSlider(
					Messages.get(this, "controller_deadzone"),
					Messages.get(this, "low"),
					Messages.get(this, "high"),
					1,
					5
			) {
				@Override
				protected void onChange() {
					SPDSettings.controllerDeadzone(getSelectedValue());
				}
			};
			optControllerDeadzone.setSelectedValue(SPDSettings.controllerDeadzone());
			add(optControllerDeadzone);

			optUiRepeatSpeed = new OptionSlider(
					Messages.get(this, "ui_repeat_speed"),
					Messages.get(this, "slow"),
					Messages.get(this, "fast"),
					1,
					5
			) {
				@Override
				protected void onChange() {
					SPDSettings.uiRepeatSpeed(getSelectedValue());
				}
			};
			optUiRepeatSpeed.setSelectedValue(SPDSettings.uiRepeatSpeed());
			add(optUiRepeatSpeed);
		}

		@Override
		protected void layout() {
			title.setPos((width - title.width())/2, y + GAP);
			sep1.size(width, 1);
			sep1.y = title.bottom() + 3*GAP;

			height = sep1.y+1;

			if (width > 200 && btnKeyBindings != null && btnControllerBindings != null){
				btnKeyBindings.setRect(0, height + GAP, width/2-1, BTN_HEIGHT);
				btnControllerBindings.setRect(width/2+1, height + GAP, width/2-1, BTN_HEIGHT);
				height = btnControllerBindings.bottom();
			} else {
				if (btnKeyBindings != null) {
					btnKeyBindings.setRect(0, height + GAP, width, BTN_HEIGHT);
					height = btnKeyBindings.bottom();
				}

				if (btnControllerBindings != null) {
					btnControllerBindings.setRect(0, height + GAP, width, BTN_HEIGHT);
					height = btnControllerBindings.bottom();
				}
			}

			sep2.size(width, 1);
			sep2.y = height + GAP;
			height = sep2.y + 1;

			if (width > 200) {
				chkKeyboardNav.setRect(0, height + GAP, width/2 - 1, BTN_HEIGHT);
				placeWithInfo(chkAimTrajectory, infoAimTrajectory, width/2 + 1, chkKeyboardNav.top(), width/2 - 1);
				chkControlHints.setRect(0, chkKeyboardNav.bottom() + GAP, width/2 - 1, BTN_HEIGHT);
				chkSwapConfirmCancel.setRect(width/2 + 1, chkControlHints.top(), width/2 - 1, BTN_HEIGHT);
				height = chkSwapConfirmCancel.bottom();
			} else {
				chkKeyboardNav.setRect(0, height + GAP, width, BTN_HEIGHT);
				placeWithInfo(chkAimTrajectory, infoAimTrajectory, 0, chkKeyboardNav.bottom() + GAP, width);
				chkControlHints.setRect(0, chkAimTrajectory.bottom() + GAP, width, BTN_HEIGHT);
				chkSwapConfirmCancel.setRect(0, chkControlHints.bottom() + GAP, width, BTN_HEIGHT);
				height = chkSwapConfirmCancel.bottom();
			}

			sep3.size(width, 1);
			sep3.y = height + GAP;
			height = sep3.y + 1;

			optControllerMode.setRect(0, height + GAP, width, SLIDER_HEIGHT);
			height = optControllerMode.bottom();

			if (width > 200){
				optControlSens.setRect(0, height + GAP, width/2-1, SLIDER_HEIGHT);
				optHoldMoveSens.setRect(width/2 + 1, optControlSens.top(), width/2 -1, SLIDER_HEIGHT);
				optControllerDeadzone.setRect(0, optControlSens.bottom() + GAP, width/2 - 1, SLIDER_HEIGHT);
				optUiRepeatSpeed.setRect(width/2 + 1, optControllerDeadzone.top(), width/2 - 1, SLIDER_HEIGHT);
				height = optUiRepeatSpeed.bottom();
			} else {
				optControlSens.setRect(0, height + GAP, width, SLIDER_HEIGHT);
				optHoldMoveSens.setRect(0, optControlSens.bottom() + GAP, width, SLIDER_HEIGHT);
				optControllerDeadzone.setRect(0, optHoldMoveSens.bottom() + GAP, width, SLIDER_HEIGHT);
				optUiRepeatSpeed.setRect(0, optControllerDeadzone.bottom() + GAP, width, SLIDER_HEIGHT);
				height = optUiRepeatSpeed.bottom();
			}

		}
	}

	private static class DataTab extends Component{

		RenderedTextBlock title;
		ColorBlock sep1;
		CheckBox chkNews;
		CheckBox chkUpdates;
		RedButton btnCheckNow;
		CheckBox chkBetas;
		CheckBox chkWifi;
		RedButton btnBackupRestore;
		RenderedTextBlock hdrPlayAlong;
		RedButton btnJoinRoomCode;
		CheckBox chkPlayAlongHost;
		CheckBox chkPlayAlongRoomChat;
		RedButton btnPlayAlongRoom;
		RedButton btnPlayAlongSetup;
		OptionSlider optPlayAlongGhostOpacity;
		CheckBox chkPlayAlongSharedChat;
		ColorBlock sepGameData;
		RenderedTextBlock hdrGameData;
		String lastPlayAlongStatusLabel = "";

		@Override
		protected void createChildren() {
			title = PixelScene.renderTextBlock(Messages.get(this, "title"), 9);
			title.hardlight(TITLE_COLOR);
			add(title);

			sep1 = new ColorBlock(1, 1, 0xFF000000);
			add(sep1);

			chkNews = new CheckBox(Messages.get(this, "news")){
				@Override
				protected void onClick() {
					super.onClick();
					SPDSettings.news(checked());
					News.clearArticles();
				}
			};
			chkNews.checked(SPDSettings.news());
			add(chkNews);

			if (Updates.supportsUpdates() && Updates.supportsUpdatePrompts()) {
				chkUpdates = new CheckBox(Messages.get(this, "updates")) {
					@Override
					protected void onClick() {
						super.onClick();
						SPDSettings.updates(checked());
						// Turning this on can be the launch's single check, if the title
						// screen skipped it because the setting was off.
						if (checked()) Updates.checkForUpdate();
					}
				};
				chkUpdates.checked(SPDSettings.updates());
				add(chkUpdates);

				btnCheckNow = new RedButton(Messages.get(this, "check_now"), 9) {
					@Override
					protected void onClick() {
						enable(false);
						text(Messages.get(DataTab.this, "checking"));
						Updates.checkForUpdate(true, new UpdateService.UpdateResultCallback() {
							@Override
							public void onUpdateAvailable(AvailableUpdateData update) {
								Game.runOnRenderThread(() -> {
									text(Messages.get(DataTab.this, "check_now"));
									enable(true);
									ShatteredPixelDungeon.scene().addToFront(new WndMessage(
											Messages.get(DataTab.this, "update_found",
													update.versionName != null ? update.versionName : "")));
								});
							}

							@Override
							public void onNoUpdateFound() {
								Game.runOnRenderThread(() -> {
									text(Messages.get(DataTab.this, "check_now"));
									enable(true);
									ShatteredPixelDungeon.scene().addToFront(
											new WndMessage(Messages.get(DataTab.this, "up_to_date")));
								});
							}

							@Override
							public void onConnectionFailed() {
								Game.runOnRenderThread(() -> {
									text(Messages.get(DataTab.this, "check_now"));
									enable(true);
									ShatteredPixelDungeon.scene().addToFront(
											new WndMessage(Messages.get(DataTab.this, "check_failed")));
								});
							}
						});
					}
				};
				add(btnCheckNow);

				if (Updates.supportsBetaChannel()){
					chkBetas = new CheckBox(Messages.get(this, "betas")) {
						@Override
						protected void onClick() {
							super.onClick();
							SPDSettings.betas(checked());
						}
					};
					chkBetas.checked(SPDSettings.betas());
					add(chkBetas);
				}
			}

			if (!DeviceCompat.isDesktop()){
				chkWifi = new CheckBox(Messages.get(this, "wifi")){
					@Override
					protected void onClick() {
						super.onClick();
						SPDSettings.WiFi(checked());
					}
				};
				chkWifi.checked(SPDSettings.WiFi());
				add(chkWifi);
			}

			hdrPlayAlong = PixelScene.renderTextBlock(Messages.get(this, "playalong_section"), 8);
			hdrPlayAlong.hardlight(TITLE_COLOR);
			add(hdrPlayAlong);

			if (com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.ROOM_CODES_ENABLED) {
				btnJoinRoomCode = new RedButton(Messages.get(this, "playalong_join_code"), 8) {
					@Override
					protected void onClick() {
						com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongService.promptRoomCodeJoin();
					}
				};
				add(btnJoinRoomCode);
			}

			if (DeviceCompat.isDesktop() || DeviceCompat.isAndroid()) {
				chkPlayAlongHost = new CheckBox(Messages.get(this, "playalong_host")) {
					@Override
					protected void onClick() {
						super.onClick();
						SPDSettings.playAlongHostEnabled(checked());
						if (checked() && DeviceCompat.isAndroid()) {
							SPDSettings.playAlongRelayHost(true);
						}
						com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongService.onHostSettingChanged(checked());
						refreshPlayAlongRoomChatCheckbox();
						refreshPlayAlongStatus();
					}
				};
				chkPlayAlongHost.checked(SPDSettings.playAlongHostEnabled());
				add(chkPlayAlongHost);

				chkPlayAlongRoomChat = new CheckBox(Messages.get(this, "playalong_room_chat")) {
					@Override
					protected void onClick() {
						super.onClick();
						boolean streamRoom = com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongService.isConfiguredStreamRoom();
						SPDSettings.playAlongRoomChatEnabled(streamRoom, checked());
						if (com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongService.isHosting()) {
							com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongService.setRoomChatEnabled(checked());
						}
					}
				};
				refreshPlayAlongRoomChatCheckbox();
				add(chkPlayAlongRoomChat);

				btnPlayAlongRoom = new RedButton(playAlongStatusLabel(), 8) {
					@Override
					protected void onClick() {
						if (!SPDSettings.playAlongHostEnabled()) {
							ShatteredPixelDungeon.scene().addToFront(new WndMessage(
									Messages.get(DataTab.this, "playalong_room_body_host_off")));
							return;
						}
						String code = com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongService.relayRoomCode();
						String body;
						if (code == null || code.isEmpty()) {
							body = Messages.get(DataTab.this, "playalong_room_body_wait");
						} else {
							String url = com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.relayJoinAddress(code);
							try {
								if (com.badlogic.gdx.Gdx.app != null && com.badlogic.gdx.Gdx.app.getClipboard() != null) {
									com.badlogic.gdx.Gdx.app.getClipboard().setContents(url);
								}
							} catch (Exception ignored) {
							}
							if (com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.isReservedRoom(code)) {
								body = Messages.get(DataTab.this, "playalong_room_body_public", url);
							} else if (com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.isPublicRoomName(code)) {
								body = Messages.get(DataTab.this, "playalong_room_body_named", code, url);
							} else {
								body = Messages.get(DataTab.this, "playalong_room_body_code", code, url);
							}
						}
						ShatteredPixelDungeon.scene().addToFront(new WndMessage(body));
					}
				};
				add(btnPlayAlongRoom);
				lastPlayAlongStatusLabel = btnPlayAlongRoom.text();

				btnPlayAlongSetup = new RedButton(Messages.get(this, "playalong_setup"), 8) {
					@Override
					protected void onClick() {
						ShatteredPixelDungeon.scene().addToFront(new WndPlayAlongSetup());
					}
				};
				add(btnPlayAlongSetup);
			}

			optPlayAlongGhostOpacity = new OptionSlider(Messages.get(this, "play_along_ghost_opacity"),
					Messages.get(this, "play_along_ghost_opacity_min"),
					Messages.get(this, "play_along_ghost_opacity_max"), 1, 10) {
				@Override
				protected void onChange() {
					SPDSettings.playAlongGhostOpacity(getSelectedValue());
				}
			};
			optPlayAlongGhostOpacity.setSelectedValue(SPDSettings.playAlongGhostOpacity());
			add(optPlayAlongGhostOpacity);

			if (DeviceCompat.isDesktop()) {
				chkPlayAlongSharedChat = new CheckBox(Messages.get(this, "playalong_shared_chat")) {
					@Override
					protected void onClick() {
						super.onClick();
						SPDSettings.playAlongSharedChat(checked());
					}
				};
				chkPlayAlongSharedChat.checked(SPDSettings.playAlongSharedChat());
				add(chkPlayAlongSharedChat);
			}

			sepGameData = new ColorBlock(1, 1, 0xFF000000);
			add(sepGameData);

			hdrGameData = PixelScene.renderTextBlock(Messages.get(this, "game_data"), 8);
			hdrGameData.hardlight(TITLE_COLOR);
			add(hdrGameData);

			// Android needs SAF backup; desktop gets the same UI as a free win (iOS has sync)
			if (DeviceCompat.isAndroid() || DeviceCompat.isDesktop()) {
				btnBackupRestore = new RedButton( Messages.get(this, "backup") ){
					@Override
					protected void onClick() {
						if (ShatteredPixelDungeon.scene() instanceof GameScene) {
							GameScene.show(new WndError(Messages.get(WndSettings.DataTab.this, "backup_main_menu")));
						} else {
							ShatteredPixelDungeon.scene().addToFront(new WndAndroidLocalBackupRestore());
						}
					}
				};
				add(btnBackupRestore);
			}
		}

		@Override
		public void update() {
			super.update();
			refreshPlayAlongStatus();
		}

		@Override
		protected void layout() {
			title.setPos((width - title.width())/2, y + GAP);
			sep1.size(width, 1);
			sep1.y = title.bottom() + 3*GAP;

			float pos = sep1.y + 1;

			hdrPlayAlong.maxWidth((int)width);
			hdrPlayAlong.setPos(0, pos + GAP);
			pos = hdrPlayAlong.bottom();

			if (btnJoinRoomCode != null) {
				btnJoinRoomCode.setRect(0, pos + GAP, width, BTN_HEIGHT);
				pos = btnJoinRoomCode.bottom();
			}

			optPlayAlongGhostOpacity.setRect(0, pos + GAP, width, SLIDER_HEIGHT);
			pos = optPlayAlongGhostOpacity.bottom();

			if (chkPlayAlongHost != null){
				chkPlayAlongHost.setRect(0, pos + GAP, width, BTN_HEIGHT);
				pos = chkPlayAlongHost.bottom();
			}

			if (btnPlayAlongRoom != null) {
				btnPlayAlongRoom.setRect(0, pos + GAP, width, BTN_HEIGHT);
				pos = btnPlayAlongRoom.bottom();
			}

			if (chkPlayAlongRoomChat != null) {
				chkPlayAlongRoomChat.setRect(0, pos + GAP, width, BTN_HEIGHT);
				pos = chkPlayAlongRoomChat.bottom();
			}

			if (chkPlayAlongSharedChat != null){
				chkPlayAlongSharedChat.setRect(0, pos + GAP, width, BTN_HEIGHT);
				pos = chkPlayAlongSharedChat.bottom();
			}

			if (btnPlayAlongSetup != null) {
				btnPlayAlongSetup.setRect(0, pos + GAP, width, BTN_HEIGHT);
				pos = btnPlayAlongSetup.bottom();
			}

			sepGameData.size(width, 1);
			sepGameData.y = pos + GAP;
			pos = sepGameData.y + 1;

			hdrGameData.maxWidth((int)width);
			hdrGameData.setPos(0, pos + GAP);
			pos = hdrGameData.bottom();

			if (width > 200 && chkUpdates != null){
				chkNews.setRect(0, pos + GAP, width/2-1, BTN_HEIGHT);
				chkUpdates.setRect(chkNews.right() + GAP, chkNews.top(), width/2-1, BTN_HEIGHT);
				pos = chkUpdates.bottom();
			} else {
				chkNews.setRect(0, pos + GAP, width, BTN_HEIGHT);
				pos = chkNews.bottom();
				if (chkUpdates != null) {
					chkUpdates.setRect(0, chkNews.bottom() + GAP, width, BTN_HEIGHT);
					pos = chkUpdates.bottom();
				}
			}

			if (btnCheckNow != null){
				btnCheckNow.setRect(0, pos + GAP, width, BTN_HEIGHT);
				pos = btnCheckNow.bottom();
			}

			if (chkBetas != null){
				chkBetas.setRect(0, pos + GAP, width, BTN_HEIGHT);
				pos = chkBetas.bottom();
			}

			if (chkWifi != null){
				chkWifi.setRect(0, pos + GAP, width, BTN_HEIGHT);
				pos = chkWifi.bottom();
			}

			if (btnBackupRestore != null){
				btnBackupRestore.setRect(0, pos + GAP, width, BTN_HEIGHT);
				pos = btnBackupRestore.bottom();
			}

			height = pos;
		}

		private void refreshPlayAlongRoomChatCheckbox() {
			if (chkPlayAlongRoomChat == null) return;
			boolean hosting = com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongService.isHosting();
			chkPlayAlongRoomChat.checked(hosting
					? com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongService.isRoomChatEnabled()
					: SPDSettings.playAlongRoomChatEnabled(
							com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongService.isConfiguredStreamRoom()));
		}

		private void refreshPlayAlongStatus() {
			if (btnPlayAlongRoom == null) return;
			String label = playAlongStatusLabel();
			if (!label.equals(lastPlayAlongStatusLabel)) {
				lastPlayAlongStatusLabel = label;
				btnPlayAlongRoom.text(label);
			}
		}

		private String playAlongStatusLabel() {
			if (!SPDSettings.playAlongHostEnabled()) {
				return Messages.get(this, "playalong_status_host_off");
			}
			if (!SPDSettings.playAlongRelayHost()) {
				return Messages.get(this, "playalong_status_off");
			}
			String code = com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongService.relayRoomCode();
			if (code == null || code.isEmpty()) {
				return Messages.get(this, "playalong_status_wait");
			}
			if (com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongService.relayRoomIsPublic()) {
				return Messages.get(this, "playalong_status_public", code);
			}
			return Messages.get(this, "playalong_status_code", code);
		}

		private String playAlongTokenLabel() {
			String state = SPDSettings.playAlongRelayTokenConfigured()
					? Messages.get(this, "playalong_token_set")
					: Messages.get(this, "playalong_token_unset");
			return Messages.get(this, "playalong_token", state);
		}

		private String playAlongRoomNameLabel() {
			String name = SPDSettings.playAlongRelayRoomName();
			if (name.isEmpty()) {
				name = Messages.get(this, "playalong_room_name_unset");
			}
			return Messages.get(this, "playalong_room_name", name);
		}

		private String playAlongDefaultRoomLabel() {
			return Messages.get(this, "playalong_default_room", SPDSettings.playAlongDefaultRoom());
		}

		private class WndPlayAlongSetup extends Window {

			private RedButton btnRoomName;
			private RedButton btnDefaultRoom;
			private RedButton btnToken;
			private RedButton btnRelayUrl;
			private RedButton btnDirect;

			private WndPlayAlongSetup() {
				super();

				int w = WIDTH_P;

				RenderedTextBlock title = PixelScene.renderTextBlock(Messages.get(DataTab.this, "playalong_setup_title"), 9);
				title.hardlight(TITLE_COLOR);
				add(title);

				RenderedTextBlock body = PixelScene.renderTextBlock(Messages.get(DataTab.this, "playalong_setup_body"), 6);
				body.maxWidth(w);
				body.hardlight(0x888888);
				add(body);

				CheckBox chkRelay = new CheckBox(Messages.get(DataTab.this, "playalong_relay")) {
					@Override
					protected void onClick() {
						super.onClick();
						SPDSettings.playAlongRelayHost(checked());
						com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongService.onRelaySettingChanged(checked());
						refreshPlayAlongRoomChatCheckbox();
						refreshPlayAlongStatus();
					}
				};
				chkRelay.checked(SPDSettings.playAlongRelayHost());
				add(chkRelay);

				btnRoomName = new RedButton(playAlongRoomNameLabel(), 8) {
					@Override
					protected void onClick() {
						ShatteredPixelDungeon.scene().addToFront(new WndTextInput(
								Messages.get(DataTab.this, "playalong_room_name_title"),
								Messages.get(DataTab.this, "playalong_room_name_prompt"),
								SPDSettings.playAlongRelayRoomName(),
								24,
								false,
								"Save",
								"Clear") {
							@Override
							public void onSelect(boolean positive, String text) {
								if (positive) {
									String next = text == null ? "" : text.trim();
									if (!next.isEmpty()
											&& com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol
											.normalizeHostRoomName(next).isEmpty()) {
										ShatteredPixelDungeon.scene().addToFront(new WndMessage(
												Messages.get(DataTab.this, "playalong_room_name_bad")));
										return;
									}
									SPDSettings.playAlongRelayRoomName(next);
								} else {
									SPDSettings.playAlongRelayRoomName("");
								}
								btnRoomName.text(playAlongRoomNameLabel());
								com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongService.onRelayEndpointChanged();
								refreshPlayAlongRoomChatCheckbox();
								refreshPlayAlongStatus();
							}
						});
					}
				};
				add(btnRoomName);

				btnDefaultRoom = new RedButton(playAlongDefaultRoomLabel(), 8) {
					@Override
					protected void onClick() {
						ShatteredPixelDungeon.scene().addToFront(new WndTextInput(
								Messages.get(DataTab.this, "playalong_default_room_title"),
								Messages.get(DataTab.this, "playalong_default_room_prompt"),
								SPDSettings.playAlongDefaultRoom(),
								24,
								false,
								"Save",
								"Reset Default") {
							@Override
							public void onSelect(boolean positive, String text) {
								if (positive) {
									String next = text == null ? "" : text.trim();
									if (!next.isEmpty()
											&& com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongConfig
											.normalizeRoomSlug(next).isEmpty()) {
										ShatteredPixelDungeon.scene().addToFront(new WndMessage(
												Messages.get(DataTab.this, "playalong_default_room_bad")));
										return;
									}
									SPDSettings.playAlongDefaultRoom(next);
								} else {
									SPDSettings.playAlongDefaultRoom("");
								}
								btnDefaultRoom.text(playAlongDefaultRoomLabel());
								com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongService.onRelayEndpointChanged();
								com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongService.pollLiveStatus(true);
								refreshPlayAlongRoomChatCheckbox();
								refreshPlayAlongStatus();
							}
						});
					}
				};
				add(btnDefaultRoom);

				btnToken = new RedButton(playAlongTokenLabel(), 8) {
					@Override
					protected void onClick() {
						ShatteredPixelDungeon.scene().addToFront(new WndTextInput(
								Messages.get(DataTab.this, "playalong_token_title"),
								Messages.get(DataTab.this, "playalong_token_prompt"),
								SPDSettings.playAlongRelayToken(),
								80,
								false,
								"Save",
								"Clear") {
							@Override
							public void onSelect(boolean positive, String text) {
								if (positive) {
									SPDSettings.playAlongRelayToken(text);
								} else {
									SPDSettings.playAlongRelayToken("");
								}
								btnToken.text(playAlongTokenLabel());
								com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongService.onRelayEndpointChanged();
								refreshPlayAlongRoomChatCheckbox();
								refreshPlayAlongStatus();
							}
						});
					}
				};
				add(btnToken);

				btnRelayUrl = new RedButton(Messages.get(DataTab.this, "playalong_relay_url", SPDSettings.playAlongRelayUrl()), 8) {
					@Override
					protected void onClick() {
						ShatteredPixelDungeon.scene().addToFront(new WndTextInput(
								Messages.get(DataTab.this, "playalong_relay_url_title"),
								Messages.get(DataTab.this, "playalong_relay_url_prompt"),
								SPDSettings.playAlongRelayUrl(),
								120,
								false,
								"Save",
								"Reset Default") {
							@Override
							public void onSelect(boolean positive, String text) {
								String next = positive ? (text == null ? "" : text.trim()) : "";
								if (!next.isEmpty() && !SPDSettings.playAlongRelayUrlIsWebSocket(next)) {
									ShatteredPixelDungeon.scene().addToFront(new WndMessage(
											Messages.get(DataTab.this, "playalong_relay_url_bad")));
									return;
								}
								SPDSettings.playAlongRelayUrl(next);
								btnRelayUrl.text(Messages.get(DataTab.this, "playalong_relay_url", SPDSettings.playAlongRelayUrl()));
								com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongService.onRelayEndpointChanged();
								refreshPlayAlongStatus();
							}
						});
					}
				};
				add(btnRelayUrl);

				btnDirect = new RedButton(Messages.get(DataTab.this, "playalong_direct", SPDSettings.playAlongAddress()), 8) {
					@Override
					protected void onClick() {
						ShatteredPixelDungeon.scene().addToFront(new WndTextInput(
								Messages.get(DataTab.this, "playalong_direct_title"),
								Messages.get(DataTab.this, "playalong_direct_prompt"),
								SPDSettings.playAlongAddress(),
								64,
								false,
								"Save",
								"Reset Default") {
							@Override
							public void onSelect(boolean positive, String text) {
								if (positive) {
									SPDSettings.playAlongAddress(text);
								} else {
									SPDSettings.playAlongAddress(SPDSettings.DEFAULT_PLAY_ALONG_ADDRESS);
								}
								btnDirect.text(Messages.get(DataTab.this, "playalong_direct", SPDSettings.playAlongAddress()));
								com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongService.pollLiveStatus(true);
							}
						});
					}
				};
				add(btnDirect);

				title.setPos((w - title.width()) / 2f, GAP);
				PixelScene.align(title);
				body.setPos(0, title.bottom() + GAP);
				float pos = body.bottom();
				chkRelay.setRect(0, pos + GAP, w, BTN_HEIGHT);
				pos = chkRelay.bottom();
				btnRoomName.setRect(0, pos + GAP, w, BTN_HEIGHT);
				pos = btnRoomName.bottom();
				btnDefaultRoom.setRect(0, pos + GAP, w, BTN_HEIGHT);
				pos = btnDefaultRoom.bottom();
				btnToken.setRect(0, pos + GAP, w, BTN_HEIGHT);
				pos = btnToken.bottom();
				btnRelayUrl.setRect(0, pos + GAP, w, BTN_HEIGHT);
				pos = btnRelayUrl.bottom();
				btnDirect.setRect(0, pos + GAP, w, BTN_HEIGHT);
				resize(w, (int) Math.ceil(btnDirect.bottom() + GAP));
			}
		}
	}

	private static class QoLTab extends Component {

		RenderedTextBlock title;
		ColorBlock sep1;
		RenderedTextBlock hdrHud;
		RenderedTextBlock hdrQuickslots;
		RenderedTextBlock hdrCombat;
		OptionSlider optAndroidEdgeZoom;
		CheckBox chkTileIndicator;
		IconButton infoTileIndicator;
		CheckBox chkFlipStatusPane;
		IconButton infoFlipStatusPane;
		RedButton btnResetHudLayout;
		IconButton infoResetHudLayout;
		OptionSlider optQuickslotsShown;
		CheckBox chkSecondQuickslotBar;
		IconButton infoSecondQuickslotBar;
		CheckBox chkShowQuickslotSwapButton;
		IconButton infoShowQuickslotSwapButton;
		CheckBox chkEquippedAbilityTabs;
		IconButton infoEquippedAbilityTabs;
		CheckBox chkCenterOnCycleNoEnemies;
		IconButton infoCenterOnCycleNoEnemies;
		CheckBox chkBossBarAllEnemies;
		IconButton infoBossBarAllEnemies;
		CheckBox chkBuffIconCounts;
		IconButton infoBuffIconCounts;
		CheckBox chkAugmentIcons;
		IconButton infoAugmentIcons;
		CheckBox chkAutoTalentPlan;
		IconButton infoAutoTalentPlan;

		@Override
		protected void createChildren() {
			title = PixelScene.renderTextBlock(Messages.get(this, "title"), 9);
			title.hardlight(TITLE_COLOR);
			add(title);

			sep1 = new ColorBlock(1, 1, 0xFF000000);
			add(sep1);

			hdrHud = sectionHeader("section_hud");
			hdrQuickslots = sectionHeader("section_quickslots");
			hdrCombat = sectionHeader("section_combat");

			if (DeviceCompat.isAndroid()) {
				optAndroidEdgeZoom = new OptionSlider(
						Messages.get(DisplayTab.class, "edge_zoom_gesture"),
						Messages.get(DisplayTab.class, "edge_zoom_off"),
						Messages.get(DisplayTab.class, "edge_zoom_right"),
						0, 2) {
					@Override
					protected void onChange() {
						SPDSettings.androidEdgeZoomSide(getSelectedValue());
					}
				};
				optAndroidEdgeZoom.setSelectedValue(SPDSettings.androidEdgeZoomSide());
				add(optAndroidEdgeZoom);
			}

			chkTileIndicator = new CheckBox(Messages.get(this, "tile_hover")) {
				@Override
				protected void onClick() {
					super.onClick();
					SPDSettings.tileIndicator(checked());
				}
			};
			chkTileIndicator.checked(SPDSettings.tileIndicator());
			add(chkTileIndicator);
			infoTileIndicator = makeInfoButton(Messages.get(this, "tile_hover_desc"));
			add(infoTileIndicator);

			if (HudLayout.isActive()) {
				chkFlipStatusPane = new CheckBox(Messages.get(this, "flip_status")) {
					@Override
					protected void onClick() {
						super.onClick();
						SPDSettings.flipStatusPane(checked());
						GameScene.layoutHud();
					}
				};
				chkFlipStatusPane.checked(SPDSettings.flipStatusPane());
				add(chkFlipStatusPane);
				infoFlipStatusPane = makeInfoButton(Messages.get(this, "flip_status_desc"));
				add(infoFlipStatusPane);

				btnResetHudLayout = new RedButton(Messages.get(UITab.class, "reset_hud_layout"), 9) {
					@Override
					protected void onClick() {
						HudLayout.reset();
					}
				};
				add(btnResetHudLayout);
				infoResetHudLayout = makeInfoButton(Messages.get(UITab.class, "reset_hud_layout_desc"));
				add(infoResetHudLayout);
			}

			optQuickslotsShown = new OptionSlider(
					Messages.get(this, "quickslots_shown"),
					Messages.get(this, "quickslots_auto"),
					"6",
					0, 6) {
				@Override
				protected void onChange() {
					SPDSettings.quickslotsShown(getSelectedValue());
					Toolbar.updateLayout();
				}
			};
			optQuickslotsShown.setSelectedValue(SPDSettings.quickslotsShown());
			add(optQuickslotsShown);

			chkSecondQuickslotBar = new CheckBox(Messages.get(this, "second_bar")) {
				@Override
				protected void onClick() {
					super.onClick();
					SPDSettings.secondQuickslotBar(checked());
					Toolbar.updateLayout();
					QuickSlotButton.refresh();
				}
			};
			chkSecondQuickslotBar.checked(SPDSettings.secondQuickslotBar());
			add(chkSecondQuickslotBar);
			infoSecondQuickslotBar = makeInfoButton(Messages.get(this, "second_bar_desc"));
			add(infoSecondQuickslotBar);

			chkShowQuickslotSwapButton = new CheckBox(Messages.get(this, "swap_button")) {
				@Override
				protected void onClick() {
					super.onClick();
					SPDSettings.showQuickslotSwapButton(checked());
					Toolbar.updateLayout();
				}
			};
			chkShowQuickslotSwapButton.checked(SPDSettings.showQuickslotSwapButton());
			add(chkShowQuickslotSwapButton);
			infoShowQuickslotSwapButton = makeInfoButton(Messages.get(this, "swap_button_desc"));
			add(infoShowQuickslotSwapButton);

			chkEquippedAbilityTabs = new CheckBox(Messages.get(this, "ability_tabs")) {
				@Override
				protected void onClick() {
					super.onClick();
					SPDSettings.equippedAbilityTabs(checked());
					InventoryPane.refresh();
				}
			};
			chkEquippedAbilityTabs.checked(SPDSettings.equippedAbilityTabs());
			add(chkEquippedAbilityTabs);
			infoEquippedAbilityTabs = makeInfoButton(Messages.get(this, "ability_tabs_desc"));
			add(infoEquippedAbilityTabs);

			chkCenterOnCycleNoEnemies = new CheckBox(Messages.get(this, "center_clear")) {
				@Override
				protected void onClick() {
					super.onClick();
					SPDSettings.centerOnCycleNoEnemies(checked());
				}
			};
			chkCenterOnCycleNoEnemies.checked(SPDSettings.centerOnCycleNoEnemies());
			add(chkCenterOnCycleNoEnemies);
			infoCenterOnCycleNoEnemies = makeInfoButton(Messages.get(this, "center_clear_desc"));
			add(infoCenterOnCycleNoEnemies);

			chkBossBarAllEnemies = new CheckBox(Messages.get(this, "target_bar")) {
				@Override
				protected void onClick() {
					super.onClick();
					SPDSettings.bossBarAllEnemies(checked());
				}
			};
			chkBossBarAllEnemies.checked(SPDSettings.bossBarAllEnemies());
			add(chkBossBarAllEnemies);
			infoBossBarAllEnemies = makeInfoButton(Messages.get(this, "target_bar_desc"));
			add(infoBossBarAllEnemies);

			chkBuffIconCounts = new CheckBox(Messages.get(this, "buff_counts")) {
				@Override
				protected void onClick() {
					super.onClick();
					SPDSettings.buffIconCounts(checked());
					BuffIndicator.refreshHero();
					BuffIndicator.refreshBoss();
				}
			};
			chkBuffIconCounts.checked(SPDSettings.buffIconCounts());
			add(chkBuffIconCounts);
			infoBuffIconCounts = makeInfoButton(Messages.get(this, "buff_counts_desc"));
			add(infoBuffIconCounts);

			chkAugmentIcons = new CheckBox(Messages.get(this, "augment_icons")) {
				@Override
				protected void onClick() {
					super.onClick();
					SPDSettings.augmentIcons(checked());
					if (Dungeon.hero != null) {
						InventoryPane.refresh();
						QuickSlotButton.refresh();
					}
				}
			};
			chkAugmentIcons.checked(SPDSettings.augmentIcons());
			add(chkAugmentIcons);
			infoAugmentIcons = makeInfoButton(Messages.get(this, "augment_icons_desc"));
			add(infoAugmentIcons);

			chkAutoTalentPlan = new CheckBox(Messages.get(this, "auto_talents")) {
				@Override
				protected void onClick() {
					super.onClick();
					SPDSettings.autoTalentPlan(checked());
					if (checked() && Dungeon.hero != null && Dungeon.hero.isAlive()) {
						TalentAutoPlan.tryApply( Dungeon.hero );
					}
				}
			};
			chkAutoTalentPlan.checked(SPDSettings.autoTalentPlan());
			add(chkAutoTalentPlan);
			infoAutoTalentPlan = makeInfoButton(Messages.get(this, "auto_talents_desc"));
			add(infoAutoTalentPlan);
		}

		private RenderedTextBlock sectionHeader(String key) {
			RenderedTextBlock hdr = PixelScene.renderTextBlock(Messages.get(this, key), 8);
			hdr.hardlight(TITLE_COLOR);
			add(hdr);
			return hdr;
		}

		private float placeHeader(RenderedTextBlock hdr, float pos) {
			hdr.maxWidth((int)width);
			hdr.setPos(0, pos + GAP);
			return hdr.bottom();
		}

		/** Two toggles per row on a wide window. A missing partner stays full width. */
		private float placePair(float pos, Component left, IconButton leftInfo, Component right, IconButton rightInfo) {
			if (width > 200 && left != null && right != null) {
				float col = (width - GAP) / 2f;
				placeWithInfo(left, leftInfo, 0, pos + GAP, col);
				float rightX = col + GAP;
				placeWithInfo(right, rightInfo, rightX, left.top(), width - rightX);
				return left.bottom();
			}
			if (left != null) {
				placeWithInfo(left, leftInfo, 0, pos + GAP, width);
				pos = left.bottom();
			}
			if (right != null) {
				placeWithInfo(right, rightInfo, 0, pos + GAP, width);
				pos = right.bottom();
			}
			return pos;
		}

		@Override
		protected void layout() {
			title.setPos((width - title.width())/2, y + GAP);
			sep1.size(width, 1);
			sep1.y = title.bottom() + 3*GAP;

			float pos = placeHeader(hdrHud, sep1.y + 1);

			if (optAndroidEdgeZoom != null) {
				optAndroidEdgeZoom.setRect(0, pos + GAP, width, SLIDER_HEIGHT);
				pos = optAndroidEdgeZoom.bottom();
			}

			pos = placePair(pos, chkTileIndicator, infoTileIndicator, chkFlipStatusPane, infoFlipStatusPane);
			if (btnResetHudLayout != null) {
				placeWithInfo(btnResetHudLayout, infoResetHudLayout, 0, pos + GAP, width);
				pos = btnResetHudLayout.bottom();
			}

			pos = placeHeader(hdrQuickslots, pos);
			optQuickslotsShown.setRect(0, pos + GAP, width, SLIDER_HEIGHT);
			pos = optQuickslotsShown.bottom();
			pos = placePair(pos, chkSecondQuickslotBar, infoSecondQuickslotBar, chkShowQuickslotSwapButton, infoShowQuickslotSwapButton);

			pos = placeHeader(hdrCombat, pos);
			pos = placePair(pos, chkEquippedAbilityTabs, infoEquippedAbilityTabs, chkCenterOnCycleNoEnemies, infoCenterOnCycleNoEnemies);
			pos = placePair(pos, chkBossBarAllEnemies, infoBossBarAllEnemies, chkBuffIconCounts, infoBuffIconCounts);
			pos = placePair(pos, chkAugmentIcons, infoAugmentIcons, chkAutoTalentPlan, infoAutoTalentPlan);
			height = pos;
		}
	}

	private static class AdvancedTab extends Component {

		RenderedTextBlock title;
		ColorBlock sep1;
		OptionSlider optAltTilesetChance;
		RenderedTextBlock altDeprecated;
		CheckBox chkModdedBanners;
		ColorBlock sepStreaming;
		CheckBox chkStreaming;
		OptionSlider optStreamingPort;
		CheckBox chkObsChromaMasks;
		CheckBox chkTransparentVoid;
		CheckBox chkBroadcastViewport;
		CheckBox chkTrainingExport;
		DebugTab debugSection;

		@Override
		protected void createChildren() {
			title = PixelScene.renderTextBlock(Messages.get(this, "title"), 9);
			title.hardlight(TITLE_COLOR);
			add(title);

			sep1 = new ColorBlock(1, 1, 0xFF000000);
			add(sep1);

			optAltTilesetChance = new OptionSlider(
					Messages.get(DisplayTab.class, "alt_tileset_chance"),
					Messages.get(DisplayTab.class, "alt_tilesets_min"),
					Messages.get(DisplayTab.class, "alt_tilesets_max"),
					0, 10) {
				@Override
				protected void onChange() {
					SPDSettings.altTilesetChance(getSelectedValue() * 10);
					if (ShatteredPixelDungeon.scene() instanceof GameScene) {
						ShatteredPixelDungeon.seamlessResetScene();
					}
				}
			};
			int altStep = Math.round(SPDSettings.altTilesetChance() / 10f);
			optAltTilesetChance.setSelectedValue(Math.max(0, Math.min(10, altStep)));
			add(optAltTilesetChance);

			altDeprecated = PixelScene.renderTextBlock(Messages.get(this, "alt_tileset_deprecated"), 6);
			altDeprecated.hardlight(0x888888);
			add(altDeprecated);

			chkModdedBanners = new CheckBox(Messages.get(this, "modded_banners")) {
				@Override
				protected void onClick() {
					super.onClick();
					SPDSettings.moddedBanners(checked());
					if (ShatteredPixelDungeon.scene() instanceof TitleScene
							|| ShatteredPixelDungeon.scene() instanceof WelcomeScene) {
						ShatteredPixelDungeon.seamlessResetScene();
					}
				}
			};
			chkModdedBanners.checked(SPDSettings.moddedBanners());
			add(chkModdedBanners);

			if (DeviceCompat.isDesktop()) {
				sepStreaming = new ColorBlock(1, 1, 0xFF000000);
				add(sepStreaming);
				chkStreaming = new CheckBox(Messages.get(DataTab.class, "streaming_enable")) {
					@Override
					protected void onClick() {
						super.onClick();
						SPDSettings.streamingEnabled(checked());
						if (checked()) {
							com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongService.ensureHostServerStarted();
						}
					}
				};
				chkStreaming.checked(SPDSettings.streamingEnabled());
				add(chkStreaming);
				optStreamingPort = new OptionSlider(Messages.get(DataTab.class, "streaming_port"), "5000", "5010", 5000, 5010) {
					@Override
					protected void onChange() {
						SPDSettings.streamingPort(getSelectedValue());
					}
				};
				optStreamingPort.setSelectedValue(SPDSettings.streamingPort());
				add(optStreamingPort);
				chkObsChromaMasks = new CheckBox(Messages.get(DataTab.class, "obs_chroma_masks")) {
					@Override
					protected void onClick() {
						super.onClick();
						SPDSettings.obsChromaMasks(checked());
					}
				};
				chkObsChromaMasks.checked(SPDSettings.obsChromaMasks());
				add(chkObsChromaMasks);
				chkTransparentVoid = new CheckBox(Messages.get(DataTab.class, "transparent_void")) {
					@Override
					protected void onClick() {
						super.onClick();
						SPDSettings.transparentVoidEnabled(checked());
					}
				};
				chkTransparentVoid.checked(SPDSettings.transparentVoidEnabled());
				add(chkTransparentVoid);
				chkBroadcastViewport = new CheckBox(Messages.get(DataTab.class, "broadcast_viewport")) {
					@Override
					protected void onClick() {
						super.onClick();
						SPDSettings.broadcastViewportEnabled(checked());
						com.shatteredpixel.shatteredpixeldungeon.utils.BroadcastViewport.applyEnabledFromSettings();
					}
				};
				chkBroadcastViewport.checked(SPDSettings.broadcastViewportEnabled());
				add(chkBroadcastViewport);
				chkTrainingExport = new CheckBox(Messages.get(DataTab.class, "training_export_enable")) {
					@Override
					protected void onClick() {
						super.onClick();
						SPDSettings.trainingExportEnabled(checked());
					}
				};
				chkTrainingExport.checked(SPDSettings.trainingExportEnabled());
				add(chkTrainingExport);
			}

			debugSection = new DebugTab();
			add(debugSection);
		}

		@Override
		protected void layout() {
			title.setPos((width - title.width())/2, y + GAP);
			sep1.size(width, 1);
			sep1.y = title.bottom() + 3*GAP;

			float pos = sep1.y + 1;
			optAltTilesetChance.setRect(0, pos + GAP, width, SLIDER_HEIGHT);
			pos = optAltTilesetChance.bottom();

			altDeprecated.maxWidth((int)width);
			altDeprecated.setPos(0, pos + GAP);
			pos = altDeprecated.bottom();

			chkModdedBanners.setRect(0, pos + GAP, width, BTN_HEIGHT);
			pos = chkModdedBanners.bottom();

			if (chkStreaming != null) {
				sepStreaming.size(width, 1);
				sepStreaming.y = pos + GAP;
				pos = sepStreaming.y + 1;
				chkStreaming.setRect(0, pos + GAP, width, BTN_HEIGHT);
				pos = chkStreaming.bottom();
				optStreamingPort.setRect(0, pos + GAP, width, SLIDER_HEIGHT);
				pos = optStreamingPort.bottom();
				chkObsChromaMasks.setRect(0, pos + GAP, width, BTN_HEIGHT);
				pos = chkObsChromaMasks.bottom();
				chkTransparentVoid.setRect(0, pos + GAP, width, BTN_HEIGHT);
				pos = chkTransparentVoid.bottom();
				chkBroadcastViewport.setRect(0, pos + GAP, width, BTN_HEIGHT);
				pos = chkBroadcastViewport.bottom();
				chkTrainingExport.setRect(0, pos + GAP, width, BTN_HEIGHT);
				pos = chkTrainingExport.bottom();
			}

			// DebugTab.height is the bottom edge in camera space, because its children
			// are laid out from this.y rather than in local coordinates.
			debugSection.setSize(width, 1);
			debugSection.setPos(0, pos + GAP);
			height = debugSection.height();
		}
	}

	private static class DebugTab extends Component {

		RenderedTextBlock title;
		ColorBlock sep1;
		CheckBox chkDebug;
		RenderedTextBlock restartNote;
		ColorBlock sep2;
		RenderedTextBlock actionsNote;
		//assigned in createChildren, which Component's constructor calls before field initializers run
		ArrayList<RedButton> actions;
		RenderedTextBlock status;

		private static boolean actionsAvailable(){
			return ShatteredPixelDungeon.debugSession && Dungeon.debugRun
					&& PlayerDebugActions.precheck() == null;
		}

		@Override
		protected void createChildren() {
			actions = new ArrayList<>();

			title = PixelScene.renderTextBlock(Messages.get(this, "title"), 9);
			title.hardlight(TITLE_COLOR);
			add(title);

			sep1 = new ColorBlock(1, 1, 0xFF000000);
			add(sep1);

			chkDebug = new CheckBox(Messages.get(this, "enable")) {
				@Override
				protected void onClick() {
					super.onClick();
					SPDSettings.playerDebug(checked());
				}
			};
			chkDebug.checked(SPDSettings.playerDebug());
			add(chkDebug);

			restartNote = PixelScene.renderTextBlock(Messages.get(this,
					ShatteredPixelDungeon.debugSession ? "restart_note_on" : "restart_note_off"), 6);
			restartNote.hardlight(0x888888);
			add(restartNote);

			if (!ShatteredPixelDungeon.debugSession) return;

			sep2 = new ColorBlock(1, 1, 0xFF000000);
			add(sep2);

			if (!actionsAvailable()) {
				actionsNote = PixelScene.renderTextBlock(Messages.get(this, "actions_need_run"), 6);
				add(actionsNote);
				return;
			}

			addAction("heal", new Callback() { public void call() { report(PlayerDebugActions.healAll()); } });
			addAction("identify", new Callback() { public void call() { report(PlayerDebugActions.identifyAll()); } });
			addAction("bags", new Callback() { public void call() { report(PlayerDebugActions.giveBags()); } });
			addAction("reveal", new Callback() { public void call() { report(PlayerDebugActions.revealMap()); } });
			addAction("stairs_up", new Callback() { public void call() { report(PlayerDebugActions.gotoStairs(false)); } });
			addAction("stairs_down", new Callback() { public void call() { report(PlayerDebugActions.gotoStairs(true)); } });
			addAction("give_item", new Callback() { public void call() {
				ShatteredPixelDungeon.scene().addToFront(new WndPlayerDebugGiveItem());
			} });
			addAction("debug_scroll", new Callback() { public void call() { report(PlayerDebugActions.giveScrollOfDebug()); } });
			addAction("set_level", new Callback() { public void call() {
				ShatteredPixelDungeon.scene().addToFront(WndPlayerDebugValue.heroLevel());
			} });
			addAction("goto_floor", new Callback() { public void call() {
				ShatteredPixelDungeon.scene().addToFront(WndPlayerDebugValue.floor());
			} });

			status = PixelScene.renderTextBlock(6);
			add(status);
		}

		private void addAction(String key, final Callback onClick){
			RedButton btn = new RedButton(Messages.get(this, key), 7){
				@Override
				protected void onClick() {
					super.onClick();
					onClick.call();
				}
			};
			actions.add(btn);
			add(btn);
		}

		private void report(String result){
			if (status == null) return;
			if (PlayerDebugActions.isError(result)) {
				status.text(result.substring(4));
				status.hardlight(CharSprite.NEGATIVE);
			} else {
				status.text(result);
				status.hardlight(CharSprite.POSITIVE);
			}
			layout();
		}

		@Override
		protected void layout() {
			title.setPos((width - title.width())/2, y + GAP);
			sep1.size(width, 1);
			sep1.y = title.bottom() + 3*GAP;

			float pos = sep1.y + 1;
			chkDebug.setRect(0, pos + GAP, width, BTN_HEIGHT);
			pos = chkDebug.bottom();

			restartNote.maxWidth((int)width);
			restartNote.setPos(0, pos + GAP);
			pos = restartNote.bottom();

			if (sep2 != null) {
				sep2.size(width, 1);
				sep2.y = pos + 2*GAP;
				pos = sep2.y + 1;
			}

			if (actionsNote != null) {
				actionsNote.maxWidth((int)width);
				actionsNote.setPos(0, pos + GAP);
				pos = actionsNote.bottom();
			}

			if (!actions.isEmpty()) {
				int cols = width > 150 ? 3 : 2;
				float btnW = (width - (cols - 1)) / cols;
				for (int i = 0; i < actions.size(); i++) {
					int col = i % cols;
					if (col == 0) pos += GAP;
					actions.get(i).setRect(col * (btnW + 1), pos, btnW, BTN_HEIGHT);
					if (col == cols - 1 || i == actions.size() - 1) pos = actions.get(i).bottom();
				}

				status.maxWidth((int)width);
				status.setPos(0, pos + GAP);
				//room for a two-line result so the window does not need to grow
				pos = Math.max(status.bottom(), pos + GAP + 16);
			}

			height = pos;
		}
	}

	private static class AudioTab extends Component {

		RenderedTextBlock title;
		ColorBlock sep1;
		OptionSlider optMusic;
		CheckBox chkMusicMute;
		ColorBlock sep2;
		OptionSlider optSFX;
		CheckBox chkMuteSFX;
		ColorBlock sep3;
		CheckBox chkIgnoreSilent;
		CheckBox chkMusicBG;

		@Override
		protected void createChildren() {
			title = PixelScene.renderTextBlock(Messages.get(this, "title"), 9);
			title.hardlight(TITLE_COLOR);
			add(title);

			sep1 = new ColorBlock(1, 1, 0xFF000000);
			add(sep1);

			optMusic = new OptionSlider(Messages.get(this, "music_vol"), "0", "10", 0, 10) {
				@Override
				protected void onChange() {
					SPDSettings.musicVol(getSelectedValue());
				}
			};
			optMusic.setSelectedValue(SPDSettings.musicVol());
			add(optMusic);

			chkMusicMute = new CheckBox(Messages.get(this, "music_mute")){
				@Override
				protected void onClick() {
					super.onClick();
					SPDSettings.music(!checked());
				}
			};
			chkMusicMute.checked(!SPDSettings.music());
			add(chkMusicMute);

			sep2 = new ColorBlock(1, 1, 0xFF000000);
			add(sep2);

			optSFX = new OptionSlider(Messages.get(this, "sfx_vol"), "0", "10", 0, 10) {
				@Override
				protected void onChange() {
					SPDSettings.SFXVol(getSelectedValue());
					if (Random.Int(100) == 0){
						Sample.INSTANCE.play(Assets.Sounds.MIMIC);
					} else {
						Sample.INSTANCE.play(Random.oneOf(Assets.Sounds.GOLD,
								Assets.Sounds.HIT,
								Assets.Sounds.ITEM,
								Assets.Sounds.SHATTER,
								Assets.Sounds.EVOKE,
								Assets.Sounds.SECRET));
					}
				}
			};
			optSFX.setSelectedValue(SPDSettings.SFXVol());
			add(optSFX);

			chkMuteSFX = new CheckBox( Messages.get(this, "sfx_mute") ) {
				@Override
				protected void onClick() {
					super.onClick();
					SPDSettings.soundFx(!checked());
					Sample.INSTANCE.play( Assets.Sounds.CLICK );
				}
			};
			chkMuteSFX.checked(!SPDSettings.soundFx());
			add( chkMuteSFX );

			if (DeviceCompat.isiOS()){

				sep3 = new ColorBlock(1, 1, 0xFF000000);
				add(sep3);

				chkIgnoreSilent = new CheckBox( Messages.get(this, "ignore_silent") ){
					@Override
					protected void onClick() {
						super.onClick();
						SPDSettings.ignoreSilentMode(checked());
					}
				};
				chkIgnoreSilent.checked(SPDSettings.ignoreSilentMode());
				add(chkIgnoreSilent);

			} else if (DeviceCompat.isDesktop()){

				sep3 = new ColorBlock(1, 1, 0xFF000000);
				add(sep3);

				chkMusicBG = new CheckBox( Messages.get(this, "music_bg") ){
					@Override
					protected void onClick() {
						super.onClick();
						SPDSettings.playMusicInBackground(checked());
					}
				};
				chkMusicBG.checked(SPDSettings.playMusicInBackground());
				add(chkMusicBG);
			}
		}

		@Override
		protected void layout() {
			title.setPos((width - title.width())/2, y + GAP);
			sep1.size(width, 1);
			sep1.y = title.bottom() + 3*GAP;

			if (width > 200) {
				optMusic.setRect(0, sep1.y + 1 + GAP, width/2-1, SLIDER_HEIGHT);
				chkMusicMute.setRect(0, optMusic.bottom() + GAP, width/2-1, BTN_HEIGHT);

				sep2.size(width, 1);
				sep2.y = sep1.y; //just have them overlap

				optSFX.setRect(optMusic.right()+2, sep2.y + 1 + GAP, width/2-1, SLIDER_HEIGHT);
				chkMuteSFX.setRect(chkMusicMute.right()+2, optSFX.bottom() + GAP, width/2-1, BTN_HEIGHT);

			} else {
				optMusic.setRect(0, sep1.y + 1 + GAP, width, SLIDER_HEIGHT);
				chkMusicMute.setRect(0, optMusic.bottom() + GAP, width, BTN_HEIGHT);

				sep2.size(width, 1);
				sep2.y = chkMusicMute.bottom() + GAP;

				optSFX.setRect(0, sep2.y + 1 + GAP, width, SLIDER_HEIGHT);
				chkMuteSFX.setRect(0, optSFX.bottom() + GAP, width, BTN_HEIGHT);
			}

			height = chkMuteSFX.bottom();

			if (chkIgnoreSilent != null){
				sep3.size(width, 1);
				sep3.y = chkMuteSFX.bottom() + GAP;

				chkIgnoreSilent.setRect(0, sep3.y + 1 + GAP, width, BTN_HEIGHT);
				height = chkIgnoreSilent.bottom();
			} else if (chkMusicBG != null){
				sep3.size(width, 1);
				sep3.y = chkMuteSFX.bottom() + GAP;

				chkMusicBG.setRect(0, sep3.y + 1 + GAP, width, BTN_HEIGHT);
				height = chkMusicBG.bottom();
			}
		}

	}

	private static class LangsTab extends Component{

		final static int COLS_P = 3;
		final static int COLS_L = 6;

		final static int BTN_HEIGHT = 11;

		RenderedTextBlock title;
		ColorBlock sep1;
		RenderedTextBlock txtLangInfo;
		ColorBlock sep2;
		RedButton[] lanBtns;
		ColorBlock sep3;
		RenderedTextBlock txtTranifex;
		RedButton btnCredits;

		@Override
		protected void createChildren() {
			title = PixelScene.renderTextBlock(Messages.get(this, "title"), 9);
			title.hardlight(TITLE_COLOR);
			add(title);

			sep1 = new ColorBlock(1, 1, 0xFF000000);
			add(sep1);

			final ArrayList<Languages> langs = new ArrayList<>(Arrays.asList(Languages.values()));

			Languages nativeLang = Languages.matchLocale(Locale.getDefault());
			langs.remove(nativeLang);
			//move the native language to the top.
			langs.add(0, nativeLang);

			final Languages currLang = Messages.lang();

			txtLangInfo = PixelScene.renderTextBlock(6);
			String info = "_" + Messages.titleCase(currLang.nativeName()) + "_ - ";
			if (currLang == Languages.ENGLISH) info += "This is the source language, written by the developer.";
			else if (currLang.status() == Languages.Status.O_COMPLETE) info += Messages.get(this, "completed");
			else if (currLang.status() == Languages.Status.__UNREVIEW) info += Messages.get(this, "unreviewed");
			else if (currLang.status() == Languages.Status.X_UNFINISH) info += Messages.get(this, "unfinished");
			txtLangInfo.text(info);

			if (currLang.status() == Languages.Status.__UNREVIEW) txtLangInfo.setHightlighting(true, CharSprite.WARNING);
			else if (currLang.status() == Languages.Status.X_UNFINISH) txtLangInfo.setHightlighting(true, CharSprite.NEGATIVE);
			add(txtLangInfo);

			sep2 = new ColorBlock(1, 1, 0xFF000000);
			add(sep2);

			lanBtns = new RedButton[langs.size()];
			for (int i = 0; i < langs.size(); i++){
				final int langIndex = i;
				RedButton btn = new RedButton(Messages.titleCase(langs.get(i).nativeName()), 6){
					@Override
					protected void onClick() {
						super.onClick();
						Messages.setup(langs.get(langIndex));
						ShatteredPixelDungeon.seamlessResetScene(new Game.SceneChangeCallback() {
							@Override
							public void beforeCreate() {
								SPDSettings.language(langs.get(langIndex));
								GameLog.wipe();
								Game.platform.resetGenerators();
							}
							@Override
							public void afterCreate() {
								if (langs.get(langIndex) == Languages.ARABIC){
									ShatteredPixelDungeon.runOnRenderThread(new Callback() {
										@Override
										public void call() {
											ShatteredPixelDungeon.scene().addToFront(new WndArabicWarn());
										}
									});
								}
							}
						});
					}
				};
				if (currLang == langs.get(i)){
					btn.textColor(TITLE_COLOR);
				} else {
					switch (langs.get(i).status()) {
						case X_UNFINISH:
							btn.textColor(0x888888);
							break;
						case __UNREVIEW:
							btn.textColor(0xBBBBBB);
							break;
						case O_COMPLETE:
							break;
					}
				}
				lanBtns[i] = btn;
				add(btn);
			}

			sep3 = new ColorBlock(1, 1, 0xFF000000);
			add(sep3);

			txtTranifex = PixelScene.renderTextBlock(5);
			txtTranifex.text(Messages.get(this, "transifex"));
			add(txtTranifex);

			if (currLang != Languages.ENGLISH) {
				String credText = Messages.titleCase(Messages.get(this, "credits"));
				btnCredits = new RedButton(credText, credText.length() > 9 ? 6 : 9) {
					@Override
					protected void onClick() {
						super.onClick();
						String[] reviewers = currLang.reviewers();
						String[] translators = currLang.translators();

						int totalCredits = 2*reviewers.length + translators.length;
						int totalTokens = 2*totalCredits; //for spaces

						//additional space for titles, and newline chars
						if (reviewers.length > 0) totalTokens+=6;
						totalTokens +=4;

						String[] entries = new String[totalTokens];
						int index = 0;
						if (reviewers.length > 0){
							entries[0] = "_";
							entries[1] = Messages.titleCase(Messages.get(LangsTab.this, "reviewers"));
							entries[2] = "_";
							entries[3] = "\n";
							index = 4;
							for (int i = 0; i < reviewers.length; i++){
								entries[index] = reviewers[i];
								if (i < reviewers.length-1) entries[index] += ", ";
								entries[index+1] = " ";
								index += 2;
							}
							entries[index] = "\n";
							entries[index+1] = "\n";
							index += 2;
						}

						entries[index] = "_";
						entries[index+1] = Messages.titleCase(Messages.get(LangsTab.this, "translators"));
						entries[index+2] = "_";
						entries[index+3] = "\n";
						index += 4;

						//reviewers are also shown as translators
						for (int i = 0; i < reviewers.length; i++){
							entries[index] = reviewers[i];
							if (i < reviewers.length-1 || translators.length > 0) entries[index] += ", ";
							entries[index+1] = " ";
							index += 2;
						}

						for (int i = 0; i < translators.length; i++){
							entries[index] = translators[i];
							if (i < translators.length-1) entries[index] += ", ";
							entries[index+1] = " ";
							index += 2;
						}

						Window credits = new Window(0, 0, Chrome.get(Chrome.Type.TOAST));

						int w = PixelScene.landscape() ? 120 : 80;
						if (totalCredits >= 25) w *= 1.5f;

						RenderedTextBlock title = PixelScene.renderTextBlock(9);
						title.text(Messages.titleCase(Messages.get(LangsTab.this, "credits")), w);
						title.hardlight(TITLE_COLOR);
						title.setPos((w - title.width()) / 2, 0);
						credits.add(title);

						RenderedTextBlock text = PixelScene.renderTextBlock(7);
						text.maxWidth(w);
						if (currLang == Languages.ARABIC){
							for (int i = 0; i < entries.length; i++){
								entries[i] = ArabicUtils.convertTextBlockForDisplay(entries[i]);
							}
							text.rightToLeft = true;
						}

						text.tokens(entries);

						text.setPos(0, title.bottom() + 4);
						credits.add(text);

						credits.resize(w, (int) text.bottom() + 2);
						ShatteredPixelDungeon.scene().addToFront(credits);
					}
				};
				add(btnCredits);
			}

		}

		@Override
		protected void layout() {
			title.setPos((width - title.width())/2, y + GAP);
			sep1.size(width, 1);
			sep1.y = title.bottom() + 3*GAP;

			txtLangInfo.setPos(0, sep1.y + 1 + GAP);
			txtLangInfo.maxWidth((int)width);

			y = txtLangInfo.bottom() + 2*GAP;
			int x = 0;

			sep2.size(width, 1);
			sep2.y = y;
			y += 2;

			int cols = PixelScene.landscape() ? COLS_L : COLS_P;
			int btnWidth = (int)Math.floor((width - (cols-1)) / cols);
			for (RedButton btn : lanBtns){
				btn.setRect(x, y, btnWidth, BTN_HEIGHT);
				btn.setPos(x, y);
				x += btnWidth+1;
				if (x + btnWidth > width){
					x = 0;
					y += BTN_HEIGHT+1;
				}
			}
			if (x > 0){
				y += BTN_HEIGHT+1;
			}

			sep3.size(width, 1);
			sep3.y = y;
			y += 2;

			if (btnCredits != null){
				btnCredits.setSize(btnCredits.reqWidth() + 2, 16);
				btnCredits.setPos(width - btnCredits.width(), y);

				txtTranifex.setPos(0, y);
				txtTranifex.maxWidth((int)btnCredits.left());

				height = Math.max(btnCredits.bottom(), txtTranifex.bottom());
			} else {
				txtTranifex.setPos(0, y);
				txtTranifex.maxWidth((int)width);

				height = txtTranifex.bottom();
			}

		}
	}

	public static class WndArabicWarn extends WndTitledMessage{

		public WndArabicWarn() {
			super(Icons.INFO.get(), "دعم تجريبي للغة العربية!", "تدعم لعبة Shattered Pixel Dungeon الآن اللغة العربية! نظرًا لأن اللغة العربية لغة تُكتب من اليمين إلى اليسار، فقد كانت هناك حاجة إلى بعض وظائف عرض النصوص الجديدة لجعلها تعمل. يجب أن يعمل كل شيء في الغالب، ولكن يُرجى إبلاغي إذا واجهت أي مشاكل! يمكنك تغيير اللغة مرة أخرى إلى الإنجليزية في قائمة الإعدادات");

			RenderedTextBlock text = PixelScene.renderTextBlock( 6 );
			text.text("_Experimental Arabic Support!_\n\nShattered Pixel Dungeon now supports Arabic! Because Arabic is a right-to-left language, some new text-rendering functionality was needed. Things should work for the most part, but please let me know if you encounter issues! You can switch the language back to English in the settings menu.", width);
			text.setPos( 0, height + 2*GAP );
			add( text );

			resize(width, (int) text.bottom());
		}
	}
}
