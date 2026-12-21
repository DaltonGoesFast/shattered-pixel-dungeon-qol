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

package com.shatteredpixel.shatteredpixeldungeon.ui.changelist;

import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.scenes.ChangesScene;
import com.shatteredpixel.shatteredpixeldungeon.sprites.CharSprite;
import com.shatteredpixel.shatteredpixeldungeon.ui.Icons;
import com.shatteredpixel.shatteredpixeldungeon.ui.Window;

import java.util.ArrayList;

public class Mod_Changes {

	public static void addAllChanges( ArrayList<ChangeInfo> changeInfos ){
		addOverview(changeInfos);
		add_v4_0_4_QoL_46(changeInfos);
		add_v4_0_4_QoL_45(changeInfos);
		add_v4_0_3_QoL_44(changeInfos);
		add_v4_0_3_QoL_43(changeInfos);
		add_v4_0_3_QoL_42(changeInfos);
		add_v4_0_3_QoL_41(changeInfos);
		add_v4_0_3_QoL_40(changeInfos);
		add_v4_0_3_QoL_39(changeInfos);
		add_v4_0_3_QoL_38(changeInfos);
		add_v4_0_3_QoL_37(changeInfos);
		add_v4_0_3_QoL_36(changeInfos);
		add_v4_0_3_QoL_35(changeInfos);
		add_v4_0_3_QoL_34(changeInfos);
		add_v4_0_3_QoL_33(changeInfos);
		add_v4_0_3_QoL_32(changeInfos);
		add_v4_0_3_QoL_31(changeInfos);
		add_v4_0_3_QoL_30(changeInfos);
		add_v4_0_3_QoL_29(changeInfos);
		add_v4_0_3_QoL_28(changeInfos);
		add_v4_0_3_QoL_27(changeInfos);
		add_v4_0_3_QoL_26(changeInfos);
		add_v4_0_3_QoL_25(changeInfos);
		add_v4_0_3_QoL_24(changeInfos);
		add_v4_0_2_QoL_23(changeInfos);
		add_v4_0_2_QoL_22(changeInfos);
		add_v4_0_2_QoL_19(changeInfos);
		add_v4_0_2_QoL_18(changeInfos);
		add_v4_0_2_QoL_17(changeInfos);
		add_v4_0_2_QoL_16(changeInfos);
		add_v4_0_2_QoL_15(changeInfos);
		add_v4_0_2_QoL_14(changeInfos);
		add_v4_0_2_QoL_13(changeInfos);
		add_v4_0_2_QoL_12(changeInfos);
		add_Chimera_T1_Draft(changeInfos);
		add_v4_0_2_QoL_10(changeInfos);
		add_v4_0_2_QoL_8(changeInfos);
		add_v4_0_0_QoL_7(changeInfos);
		add_v4_0_0_QoL_6(changeInfos);
		add_v4_0_0_QoL_5(changeInfos);
		add_v4_0_0(changeInfos);
	}

	private static void add_v4_0_3_QoL_31( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.3-QoL-31", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "new"), false, null);
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.ENTER), "Play Along Catch-up Kits",
				"**-** Late drop-ins get geared kits: +1…+4 weapon/armor, wand, supplies, and deeper-zone trinkets\n" +
				"**-** City and Halls wear a full set (artifacts + rings); class cloak/tome keep their level curve\n" +
				"**-** Catch-up rows retuned (higher level/STR, fewer SoU early, stronger late tiers)"));

		changes.addButton( new ChangeButton(Icons.get(Icons.RANKINGS), "Shatter Grace and Caps",
				"**-** Floor-1 join grace drops when every living racer is still on floor 1 (opening race is fair)\n" +
				"**-** Charge cap raised 50% (6 in Sewers → 18 in Halls)"));

		changes.addButton( new ChangeButton(Icons.get(Icons.JOURNAL), "Journal Fill",
				"**-** Fresh installs and wiped journals get a one-time full catalog / bestiary / documents fill"));
	}

	private static void add_v4_0_3_QoL_33( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.3-QoL-33", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "new"), false, null);
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.DISPLAY), "Portrait Broadcast Window",
				"**-** Settings → Data → **Portrait broadcast window (OBS)** opens a second 1080×1920 window\n" +
				"**-** Window Capture that window; the play window stays landscape\n" +
				"**-** Broadcast shows mobile status and toolbar, centered on the play camera\n" +
				"**-** Closing the broadcast window turns the setting off"));

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "changes"), false, null);
		changes.hardlight(CharSprite.WARNING);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.COMPASS), "Spirit Cam",
				"**-** Follow button sits on the left so it stays clear of the top-right menu\n" +
				"**-** Spectators keep a sight cone around the watched player"));
	}

	private static void add_v4_0_3_QoL_40( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.3-QoL-40", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "new"), false, null);
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.ENTER), "Play Along Pre-run Lobby",
				"**-** Hosting opens a lobby to pick a hero and vote on mode, challenges, and pacts\n" +
				"**-** For beats Against. A tie follows the host's For vote, and stays off otherwise\n" +
				"**-** The host can turn voting off and set the rules alone\n" +
				"**-** Two or more ready players start a countdown. Opening a new lobby ends the live run"));

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "changes"), false, null);
		changes.hardlight(CharSprite.WARNING);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.PREFS), "Keyboard Search",
				"**-** Double-tap **E** searches for secret doors again when the examine cursor is still on the hero\n" +
				"**-** Move the cursor first and **E** inspects that tile\n" +
				"**-** **F6** searches without opening the cursor (Settings → Key Bindings → Search for Secrets)"));

		changes.addButton( new ChangeButton(Icons.get(Icons.PREFS), "Focus Highlight",
				"**-** Keyboard focus is a thin outline on the control\n" +
				"**-** It no longer grows into a yellow box on the map after opening several windows"));
	}

	private static void add_v4_0_4_QoL_46( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.4-QoL-46", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "changes"), false, null);
		changes.hardlight(CharSprite.WARNING);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.ENTER), "Android Play Along Fix",
				"**-** Fixed a crash on older Android versions when hosting or joining Play Along rooms\n" +
				"**-** Replaced Java 8+ concurrent map methods in Play Along networking with Android-safe calls"));

		changes.addButton( new ChangeButton(Icons.get(Icons.DISPLAY), "Stream Stack & Chat Overlay",
				"**-** Added native TikTok Live bridge and built-in OBS chat overlays in Stream Hub 2.0\n" +
				"**-** Added YouTube Jewels and Super Sticker paid notices plus new Companion sound effects"));
	}

	private static void add_v4_0_4_QoL_45( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.4-QoL-45", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "changes"), false, null);
		changes.hardlight(CharSprite.WARNING);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.CHANGES), "Shattered v4.0.4 Merge",
				"**-** Merged upstream Shattered Pixel Dungeon **v4.0.4** bug fixes and polish\n" +
				"**-** Ground potions, scrolls, and rings now show the Item Journal / Note button while keeping QoL inventory renaming\n" +
				"**-** Integrated desktop and Android crash handlers pointing to **#daltons-mod-spd** on Discord"));
	}

	private static void add_v4_0_3_QoL_44( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.3-QoL-44", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "new"), false, null);
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.ENTER), "Play Along Voting Lobby",
				"**-** Separated voting lobby rooms from the reserved stream room\n" +
				"**-** Added **Host Voting Lobby** option while already hosting a stream room\n" +
				"**-** New runs and dailies automatically target the stream host room"));

		changes.addButton( new ChangeButton(Icons.get(Icons.DISPLAY), "Companion Settings v2",
				"**-** Added tabbed Settings Window v2 in Godot Companion with per-element layer ordering"));
	}

	private static void add_v4_0_3_QoL_43( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.3-QoL-43", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "new"), false, null);
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.ENTER), "Shatter Bag",
				"**-** Added a dedicated free **Shatter Bag** holding quickslottable Shatter Command tokens\n" +
				"**-** Improved Play Along lobby, catch-up kit, and ascent handling"));

		changes.addButton( new ChangeButton(Icons.get(Icons.PREFS), "QoL Setting Descriptions",
				"**-** Added in-game descriptions for QoL settings toggles and Aim Trajectory Preview"));
	}

	private static void add_v4_0_3_QoL_42( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.3-QoL-42", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "new"), false, null);
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.DISPLAY), "Stream Ecosystem 2.0",
				"**-** Unified Hub-and-Spoke Stream Hub 2.0 replacing legacy file/UDP bridges with WebSockets\n" +
				"**-** Configurable Play Along relay URL, reserved room, and direct address while keeping the public relay working out of the box"));
	}

	private static void add_v4_0_3_QoL_41( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.3-QoL-41", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "changes"), false, null);
		changes.hardlight(CharSprite.WARNING);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.TARGET), "Aim Preview",
				"**-** Zap and throw previews no longer stop on an enemy outside your vision\n" +
				"**-** The reticle stays on the last tile you can see"));

		changes.addButton( new ChangeButton(Icons.get(Icons.ENTER), "Play Along Room Stays Open",
				"**-** A hosted room stays joinable by name and room code while you are still hosting\n" +
				"**-** Players can leave and new players can join without you opening a new lobby\n" +
				"**-** The room closes when you stop hosting\n" +
				"**-** When the host dies in a community run, everyone returns to that same lobby"));
	}

	private static void add_v4_0_3_QoL_39( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.3-QoL-39", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "changes"), false, null);
		changes.hardlight(CharSprite.WARNING);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.PREFS), "Settings Crash",
				"**-** Settings no longer crashes at maximum UI scale\n" +
				"**-** Long pages still scroll, with the tab row kept on screen"));
	}

	private static void add_v4_0_3_QoL_38( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.3-QoL-38", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "changes"), false, null);
		changes.hardlight(CharSprite.WARNING);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.PREFS), "Settings Scroll",
				"**-** Settings pages that are taller than the screen scroll\n" +
				"**-** The tab row stays on screen so phones can switch pages"));
	}

	private static void add_v4_0_3_QoL_37( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.3-QoL-37", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "changes"), false, null);
		changes.hardlight(CharSprite.WARNING);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.PREFS), "Inventory Focus",
				"**-** Item menus close when the bag refreshes or keyboard nav leaves the pane\n" +
				"**-** Keyboard focus lands on item menus opened from the inventory\n" +
				"**-** Focus rings stay a thin outline on the highlighted control"));
	}

	private static void add_v4_0_3_QoL_36( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.3-QoL-36", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "new"), false, null);
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.TARGET), "Aim Trajectory",
				"**-** Mouse aiming draws the same reticle and throw path as the keyboard tile cursor\n" +
				"**-** The Input setting is labeled **Aim Trajectory Preview (keyboard & mouse)**\n" +
				"**-** The keyboard cursor still owns the preview while it is aiming"));

		changes.addButton( new ChangeButton(Icons.get(Icons.TARGET), "Ability Tabs",
				"**-** Equipped abilities remember the last enemy, same as a hotbar slot\n" +
				"**-** A second click on the tab confirms that target\n" +
				"**-** Passive artifacts with no use action stay off the tab"));

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "changes"), false, null);
		changes.hardlight(CharSprite.WARNING);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.PREFS), "Settings Layout",
				"**-** Display, interface, and audio live on a **Vanilla Settings** tab\n" +
				"**-** Quality of Life is grouped into HUD, quickslots, and combat\n" +
				"**-** Play Along room name, password, and relay sit behind **Setup**"));

		changes.addButton( new ChangeButton(Icons.get(Icons.PREFS), "Fixes",
				"**-** Keyboard menu focus rings stay on the highlighted control\n" +
				"**-** Companion monthly earnings text uses the smooth HUD font"));
	}

	private static void add_v4_0_3_QoL_35( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.3-QoL-35", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "new"), false, null);
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.CONTROLLER), "Keyboard and Controller",
				"**-** Opt-in keyboard menu navigation and native / hybrid controller modes\n" +
				"**-** Mouse play and Classic controller stay the defaults until you turn a mode on\n" +
				"**-** Tile cursor aims, examines, and free-looks without a mouse when navigation is active"));

		changes.addButton( new ChangeButton(Icons.get(Icons.ENTER), "Play Along Room Chat",
				"**-** Room messages show as cyan **[Chat]** lines in the Game Log\n" +
				"**-** Hosts, racers, and Spirit Cam spectators use the HUD **CHAT** tag or **T** on a fresh install\n" +
				"**-** Text chat defaults off in Dalton's stream room and on in community / private rooms"));

		changes.addButton( new ChangeButton(Icons.get(Icons.GOLD), "Donor Points and Earnings",
				"**-** 1 cent or 1 Twitch bit awards **10** donor points (configurable)\n" +
				"**-** Saved gift-sub amounts that are still 500 / 1,000 / 2,500 scale with that ratio\n" +
				"**-** Summon costs stay the same, so a dollar buys more commands\n" +
				"**-** Companion monthly earnings goal widget tracks YouTube and Twitch donations"));

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "changes"), false, null);
		changes.hardlight(CharSprite.WARNING);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.PREFS), "Binding Safety",
				"**-** New default keys no longer overwrite a custom bind already on that key\n" +
				"**-** Room chat stays out of the streaming game-log relay"));
	}

	private static void add_v4_0_3_QoL_34( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.3-QoL-34", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "new"), false, null);
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.RANKINGS), "Shatter Pressure",
				"**-** Curse costs **12** charges, so a prison bank can no longer afford it (caves cap)\n" +
				"**-** Trap places 1 trap in the sewers, then +1 per zone, on the nearest open tiles\n" +
				"**-** **Spite** (3) drops a zone's worth of spite-pact bombs. **Bomb** stays one bomb\n" +
				"**-** **Soul** (2) raises a soul wraith from your next natural kill\n" +
				"**-** Spawn sends **2** hunting enemies; Champion stays one\n" +
				"**-** Monsters sent by another racer wear a white champion aura\n" +
				"**-** Hex and Degrade are no longer buttons. Debuff can roll either of them"));

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "changes"), false, null);
		changes.hardlight(CharSprite.WARNING);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.PREFS), "Fixes",
				"**-** Hero remains only keep items that opt into bones\n" +
				"**-** Cursed wand effects still resolve when the hero sprite is gone"));
	}

	private static void add_v4_0_3_QoL_32( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.3-QoL-32", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "new"), false, null);
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.COMPASS), "Spirit Cam vision",
				"**-** Spectators see the followed player's explored tiles and current sight (no more full magic-map)\n" +
				"**-** Switch watch target with Tab, ghost click, or the Roster list; follow them between floors\n" +
				"**-** Pan/zoom freely, then press the target button to lock the camera again\n" +
				"**-** Spectate HUD hides your inventory/status and shows who you are watching"));

		changes.addButton( new ChangeButton(Icons.get(Icons.BACKPACK), "Scrambled Catch-up Kits",
				"**-** Late drop-ins get a scrambled copy of the host's kit\n" +
				"**-** Same tiers, upgrades, and stack sizes; potions, scrolls, and seeds roll a new type"));

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "changes"), false, null);
		changes.hardlight(CharSprite.WARNING);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.RANKINGS), "Shatter as a Guest",
				"**-** Shatter stays available in a community room even if your own Dalton relay is still running"));
	}

	private static void add_v4_0_3_QoL_30( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.3-QoL-30", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "new"), false, null);
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.ENTER), "Play Along Lobby Clarity",
				"**-** Lobby leads with **Join a game** and **Host a game**\n" +
				"**-** Hosting shows your code / public name before hero select (copy, pick a hero, stop)\n" +
				"**-** Public rooms no longer ask for a secret up front (saved claim password; change in Advanced)\n" +
				"**-** Offline DaltonGoesFast opens the same lobby; community join screens use the host's name"));

		changes.addButton( new ChangeButton(Icons.get(Icons.RANKINGS), "Shatter Commands",
				"**-** Opt-in PvP for community Play Along rooms (not DaltonGoesFast)\n" +
				"**-** Host turns Shatter on from the in-game deck; kill charges unlock Trap, Debuff, Spawn, Gas, Bomb, Hex, Degrade, Curse, Champion\n" +
				"**-** One press hits every other living racer immediately; caster is spared\n" +
				"**-** Charge cap grows with deepest floor (4 in Sewers → 12 in Halls); Shatter-spawned mobs do not refund charges"));
	}

	private static void add_v4_0_3_QoL_29( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.3-QoL-29", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "new"), false, null);
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.ENTER), "Empty Room Timeout",
				"**-** Community rooms close 30 seconds after the last joiner leaves\n" +
				"**-** Timer starts only after someone has joined at least once (hero select is safe)\n" +
				"**-** Host must claim a new room afterward; Dalton's reserved room is unchanged"));
	}

	private static void add_v4_0_3_QoL_28( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.3-QoL-28", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "new"), false, null);
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.ENTER), "Host Display Name",
				"**-** Set your public display name from the Play Along lobby (Android + desktop)\n" +
				"**-** One-tap use of a linked stream username when available\n" +
				"**-** Name shows in the room browser and on the join screen"));

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "changes"), false, null);
		changes.hardlight(CharSprite.WARNING);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.PREFS), "Lobby & Join Polish",
				"**-** Fixed misplaced public-room list on Android and desktop\n" +
				"**-** Community join screens no longer say Dalton / stream-link / YouTube"));
	}

	private static void add_v4_0_3_QoL_27( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.3-QoL-27", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "new"), false, null);
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.DATA), "Desktop Backup & Restore",
				"**-** Settings → Data → **Backup & Restore** now works on desktop (folder picker)\n" +
				"**-** Same portable `backup.dat` as Android: rankings, badges, and journal\n" +
				"**-** Android↔desktop backups are interchangeable"));
	}

	private static void add_v4_0_3_QoL_26( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.3-QoL-26", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "new"), false, null);
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.ENTER), "Host UX Polish",
				"**-** **Host a room** opens a short wizard: private code (default) or public name + secret\n" +
				"**-** After claim, jump straight into hero select; reopen Play Along while hosting for code / copy / stop\n" +
				"**-** Android confirms that leaving the app drops the room"));

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "changes"), false, null);
		changes.hardlight(CharSprite.WARNING);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.RANKINGS), "Community LIVE Strip",
				"**-** In non-dalton rooms, the LIVE strip opens a roster-only panel (name, class, depth, hero level)\n" +
				"**-** Spawn / Chaos / Help / Comm / points stay on Dalton stream sessions only"));
	}

	private static void add_v4_0_3_QoL_25( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.3-QoL-25", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "new"), false, null);
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.ENTER), "Public Play Along",
				"**-** Title-screen **Play Along** button opens a community lobby (browse public rooms, join by code, host)\n" +
				"**-** Public rooms appear in the relay server browser; private rooms stay code-only\n" +
				"**-** Desktop and Android can host through the outbound relay (Android: keep the game open)\n" +
				"**-** DaltonGoesFast stream drop-in is unchanged"));

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "changes"), false, null);
		changes.hardlight(CharSprite.WARNING);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.PREFS), "Stream Features Stay on Dalton",
				"**-** Points, chat-command mirrors, and Stream Commands only work when the host holds the reserved **dalton** room\n" +
				"**-** Community rooms keep ghosts / catch-up / world sync without stream economy"));
	}

	private static void add_v4_0_3_QoL_24( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.3-QoL-24", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "new"), false, null);
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.SHPX), "Upstream 4.0.3",
				"**-** Base game updated to official Shattered Pixel Dungeon **v4.0.3**\n" +
				"**-** Includes Evan's balance tweaks, vault/shop/teleport fixes, Arabic support, and Android local backup"));

		changes.addButton( new ChangeButton(Icons.get(Icons.CHALLENGE_COLOR), "Play Along Catch-up",
				"**-** Late drop-ins get the bags a normal run would already own by host depth\n" +
				"**-** Tengu's Mask and the King's Crown go in the backpack for the player to use\n" +
				"**-** Joining during the host's Amulet ascent starts on that floor in ascent mode"));

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "changes"), false, null);
		changes.hardlight(CharSprite.WARNING);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.PREFS), "Play Along Stability",
				"**-** Chat mirrors batch under bomb/enemy spam so the shared host link stays up\n" +
				"**-** World snapshots keep the newest tombstones and refuse oversized frames\n" +
				"**-** Disconnect after a live session shows a desync message with close code"));
	}

	private static void add_v4_0_2_QoL_23( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.2-QoL-23", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "changes"), false, null);
		changes.hardlight(CharSprite.WARNING);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.PREFS), "Room Codes Hidden",
				"**-** Join-with-room-code UI is hidden for now (Settings, title offline menu, Play Along lobby)\n" +
				"**-** Dalton's title-screen Play Along drop-in is unchanged\n" +
				"**-** Desktop host / relay / Advanced settings still available for streaming"));
	}

	private static void add_v4_0_2_QoL_22( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.2-QoL-22", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "new"), false, null);
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.CHALLENGE_COLOR), "Play Along Room-Code Relay",
				"**-** Hosts dial out to a public relay — no Playit or port forward required\n" +
				"**-** Dalton's viewers join from the title-screen button (`dalton` room)\n" +
				"**-** Other hosts get a short private room code, or claim a **custom public name** with a host secret\n" +
				"**-** Joiners can paste a code, name, or full `wss://…/join/…` URL"));

		changes.addButton( new ChangeButton(Icons.get(Icons.CHALLENGE_COLOR), "Play Along Catch-up",
				"**-** Late drop-in racers can buy catch-up kits (configured in Lastest UI points)\n" +
				"**-** Kits scale with host depth so you can rejoin a mid-run race"));

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "changes"), false, null);
		changes.hardlight(CharSprite.WARNING);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.PREFS), "Connectivity Settings",
				"**-** Play Along settings grouped into Join / Host / Display\n" +
				"**-** Host secret, room name, relay URL, and Playit fallback sit under **Advanced…**\n" +
				"**-** Live status line refreshes while settings are open; tap copies the join URL"));
	}

	private static void add_v4_0_2_QoL_19( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.2-QoL-19", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "new"), false, null);
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.CHALLENGE_COLOR), "Play Along Kill EXP Donor Rewards",
				"**-** Linked Play Along racers earn **donor points** from kill EXP (configurable pts-per-EXP in the points dashboard)\n" +
				"**-** EXP banks per floor and cashes out when you **change depth** (including ascend) or **win** — pending floor EXP is lost on death or disconnect\n" +
				"**-** Kill rewards use their own toggle (independent of milestone boss/victory rewards)"));

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "changes"), false, null);
		changes.hardlight(CharSprite.WARNING);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.CHALLENGE_COLOR), "Play Along Session Persistence",
				"**-** Play Along sessions persist across saves and reloads with improved reconnection handling\n" +
				"**-** Bestiary progression thresholds tuned"));
	}

	private static void add_v4_0_2_QoL_18( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.2-QoL-18", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "changes"), false, null);
		changes.hardlight(CharSprite.WARNING);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.CHALLENGE_COLOR), "Stream Deck & Play Along Polish",
				"**-** **Accurate Live Run Status:** The title screen live indicator and Join dialog now accurately reflect live in-dungeon status and floor transitions\n" +
				"**-** **Ring of Wealth Command Fix:** Resolved command key matching so **!row** / **!ring_of_wealth** costs and disabled states sync properly in the Command Deck\n" +
				"**-** **Dynamic Cost Indicators:** Unloaded economy costs show dynamic placeholders (`...` / `?`) and stay disabled until synced\n" +
				"**-** **Bestiary EXP Multiplier & Reset:** Configurable summon EXP multipliers and one-click Bestiary progress reset in the points dashboard"));
	}

	private static void add_v4_0_2_QoL_17( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.2-QoL-17", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "new"), false, null);
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.CHALLENGE_COLOR), "Shared Chat Commands in Play Along",
				"**-** All Shatter the Streamer chat commands (**!spawn**, **!champion**, **!bomb**, **!trap**, **!plant**, **!gas**, **!buff**, **!debuff**, **!scroll**, **!wand**, **!curse**, **!row**, **!corruptally**, **!heal**, **!gold**, **!dew**, **!bee**, **!ward**, **!cleanse**, **!sabotage**, **!transmute**, **!hex**, **!degrade**) can now mirror from the host to all active Play Along racers on Desktop and Android\n" +
				"**-** **Shared RNG & Local Depth Scaling:** Everyone gets the exact same rolled subtype, Champion title, trap, bomb, scroll, cursed wand effect, Ring of Wealth loot, and corrupted ally — with monsters automatically stat-scaled to each player's current floor depth\n" +
				"**-** **Self-Exclusion & Floor Queueing:** Commands you trigger yourself skip your own hero (so you can't self-farm or self-sabotage), and commands arriving during floor transitions queue until the floor finishes loading\n" +
				"**-** **Host Toggle:** Hosts can toggle chat command mirroring on/off live from the **Roster** tab, **Hero Select**, or **Settings → Data** (defaults to ON)"));
	}

	private static void add_v4_0_2_QoL_16( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.2-QoL-16", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "changes"), false, null);
		changes.hardlight(CharSprite.WARNING);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.CHALLENGE_COLOR), "Stream Command Deck UI & Monster Spawner",
				"**-** Monster spawning now has a dedicated **Spawn** landing tab with a 4-column in-game monster sprite grid\n" +
				"**-** Two-button **Normal (!spawn)** vs **Champion (2x)** mode switcher with fiery champion tinting\n" +
				"**-** Hold (or right-click) any monster tile to inspect its full sprite, command cost, and bestiary description\n" +
				"**-** Upgraded the **Comm.** Bestiary **!summon** list to a 4-column sprite grid and added in-game item icons to **Chaos** and **Help** commands"));
	}

	private static void add_v4_0_2_QoL_15( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.2-QoL-15", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "new"), false, null);
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.ENTER), "Stream Command Deck & !link",
				"**-** Link your game client once with **!link <code>** in Twitch or YouTube chat to spend stream points in-game\n" +
				"**-** Open the **Stream Command Deck** (**Help**, **Chaos**, **Comm.**, **Roster**) anytime Dalton's stream server is online — from the title screen, Play Along runs, Spirit Cam, or your own solo runs\n" +
				"**-** Live depth-scaled monster & champion (2x) costs, free promos, and Spending On/Off sync"));

		changes.addButton( new ChangeButton(Icons.get(Icons.GOLD), "Play Along milestone rewards",
				"**-** Linked players earn stream chat points for slaying bosses (**Goo**, **Tengu**, **DM-300**, **Dwarf King**, **Yog-Dzewa**) during hosted Play Along runs\n" +
				"**-** Claiming the **Amulet of Yendor** in a hosted Play Along run awards bonus donor points"));
	}

	private static void add_v4_0_2_QoL_14( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.2-QoL-14", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "changes"), false, null);
		changes.hardlight(CharSprite.WARNING);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.COMPASS), "Spirit Cam improvements",
				"**-** Spirit Cam now automatically follows the host between floors\n" +
				"**-** Camera smoothly tracks the host ghost as they move\n" +
				"**-** Every spectated floor is automatically magic-mapped with secrets revealed"));
	}

	private static void add_v4_0_2_QoL_13( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.2-QoL-13", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "changes"), false, null);
		changes.hardlight(CharSprite.WARNING);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.WARNING), "Play Along hotfix",
				"**-** Fix desktop crash when right-clicking a Play Along spectral tombstone"));
	}

	private static void add_v4_0_2_QoL_12( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.2-QoL-12", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "new"), false, null);
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.ENTER), "Play Along Mode (Soul Pact)",
				"**-** Join live stream runs from the pulsing **DaltonGoesFast [LIVE]** button on Desktop or Android\n" +
				"**-** Shared seed, challenges, and pacts in an isolated save slot (slot 99) so personal saves stay untouched\n" +
				"**-** See Dalton and fellow players as live floor ghosts with spectral tombstones and **Spirit Cam** spectator mode\n" +
				"**-** **Soul Pact:** if the host dies for real, every connected player dies with them (spared when a Blessed Ankh pops)"));

		changes.addButton( new ChangeButton(Icons.getSettings(Icons.SETTINGS_QOL), "Mod Changes guide & ability tabs",
				"**-** New in-game **Mod Changes** guide scene linked from the title screen\n" +
				"**-** **Equipped Ability Tabs** on the inventory pane with optional keybinds (Desktop / Settings → QoL)\n" +
				"**-** Desktop crash dialog now includes **Copy Log** and a quick **Discord** report button"));

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "changes"), false, null);
		changes.hardlight(CharSprite.WARNING);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.TALENT), "Chimera pact updates",
				"**-** Opening T1 draft now offers 4 choices per slot from all classes including native, plus a **Random** draft button\n" +
				"**-** Tengu's mask and the King's crown now offer 3 distinct class choices (at most one from your own class)"));

		changes.addButton( new ChangeButton(Icons.get(Icons.PACTS), "Pact & HUD polish",
				"**-** **Command + Forbidden Runes** keeps Magical Infusion out of Command\n" +
				"**-** **Grave** avoids dropping duplicate chalices on an unblessed Ankh revive"));
	}

	private static void add_Chimera_T1_Draft( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("Chimera Draft", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "new"), false, null);
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.TALENT), "Chimera opening draft",
				"**-** Chimera no longer hard-rolls your four opening talents\n" +
				"**-** On first load, draft each T1 slot from other-class offers (no duplicates across slots)\n" +
				"**-** Tier 2–3 talents, subclass pairs, and armor ability pairs stay random surprises\n" +
				"**-** Confirm to begin; back out via the menu if the board is unusable"));
	}

	private static void addOverview( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("SPD-QoL", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "mod"), false, null);
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.getSettings(Icons.SETTINGS_QOL), "What this mod adds",
				"This is a community QoL build of Shattered Pixel Dungeon. Official Shattered notes stay on the **v4.X** tab.\n" +
				"\n" +
				"**-** **Pacts** — optional run rules on hero select. They are not challenges and do not change challenge score or Champion badges.\n" +
				"**-** **Quality of Life** — Settings → Quality of Life for quickslots, buff numbers, target HP bar, auto-talents, and more.\n" +
				"**-** **Updates** — the title Update button can install a newer APK on Android, or open the Windows download in your browser."));

		changes.addButton( new ChangeButton(Icons.get(Icons.PACTS), "Pacts at a glance",
				"Pacts are available on hero select. Mix them freely, or roll a random set. Command, Rebirth, and Legacy stay off on daily and custom-seed runs.\n" +
				"\n" +
				"**Hero:** Death, Frailty, Glass, Devotion, Crimson, Grave, Chimera\n" +
				"**Foes:** Honor, Evolution, Dissonance, Kin, Swarms, Spite, Soul\n" +
				"**Spoils:** Command, Enigma, Metamorphosis, Sacrifice, Rebirth, Legacy, Guild"));
	}

	private static void add_v4_0_2_QoL_10( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.2-QoL-10", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "new"), false, null);
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.CHANGES), "In-game updates",
				"**-** Title **Changes** becomes flashing **Update** when a newer GitHub release exists\n" +
				"**-** On Android, **Install** downloads the APK and opens the system installer\n" +
				"**-** On Windows, **Download update** opens the release zip or jar in your browser\n" +
				"**-** Settings → Data → **Check now** forces a recheck, including on mobile data"));

		changes.addButton( new ChangeButton(Icons.getSettings(Icons.SETTINGS_QOL), "Mod Changes guide",
				"**-** Title **Mod Changes** opens the in-game feature guide\n" +
				"**-** Change History still has a **QoL** tab for these version notes\n" +
				"**-** Official Shattered patch notes stay under **v4.X** and older tabs"));

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "changes"), false, null);
		changes.hardlight(CharSprite.WARNING);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.PACTS), "Pact and loop tweaks",
				"**-** **Evolution** keeps growing after a Legacy loop, starting from the 50% cap\n" +
				"**-** **Chimera** hides unreached class choices and keeps each offer to one class\n" +
				"**-** A looped Halls sprint win can pay donor points"));

		changes.addButton( new ChangeButton(ChangeIcons.V081_MISC, Messages.get(ChangesScene.class, "misc"),
				"**-** Assigning an item to a quickslot works with tap or long-press inside the scrolling strip\n" +
				"**-** Stream telemetry and post-production tooling for the live build"));
	}

	private static void add_v4_0_2_QoL_8( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.2-QoL-8", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "changes"), false, null);
		changes.hardlight(CharSprite.WARNING);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.PACTS), "Pact tweaks",
				"**-** **Grave** — shades swing your carried weapon at that weapon's reach and speed. Their hits identify it. A heavy weapon is slower and less accurate in their hands. A melee click at that reach calls a ready shade, the same as a wand zap or a shot.\n" +
				"**-** **Guild** — the prison shop stocks fewer low-tier weapons and more mid- and high-tier ones. Other shops keep a normal mix of unidentified potions and scrolls.\n" +
				"**-** **Sacrifice** — the trinket catalyst stays in its locked chest.\n" +
				"**-** **Enigma** — the Scroll of Debug stays in the bag.\n" +
				"**-** **Crimson** — a thrown potion of healing that hits a living enemy logs that it sears and poisons them."));

		changes.addButton( new ChangeButton(ChangeIcons.V081_MISC, Messages.get(ChangesScene.class, "misc"),
				"**-** Pact runs have their own rankings board\n" +
				"**-** Continue screen has a second page of save slots\n" +
				"**-** **Show second quickslot bar** in Settings → Quality of Life\n" +
				"**-** On phones, a quickslot row that does not fit scrolls with a drag\n" +
				"**-** Pact window title, tabs, and hero-select show how many pacts are on\n" +
				"**-** Settings **Debug** tab; Scroll of Debug only appears in a debug run"));

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "bugfixes"), false, null);
		changes.hardlight(CharSprite.NEGATIVE);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(ChangeIcons.V061_BUGFIX, Messages.get(ChangesScene.class, "bugfixes"),
				"**-** Floor 1 no longer drops a spawn's experience when the entrance room is rejected"));
	}

	private static void add_v4_0_0_QoL_7( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.0-QoL-7", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "new"), false, null);
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.PACTS), "New and expanded pacts",
				"**-** **Crimson** — a strike that draws blood restores you. Ordinary healing does not. A thrown potion of healing bursts on an enemy, damages them, and poisons them.\n" +
				"**-** **Grave** — your hands do not strike. Shades swing the weapon you carry. Up to four can be out. A chalice can call the next one early.\n" +
				"**-** **Guild** — each shop keeps one trade and pays more when you sell that trade back.\n" +
				"**-** **Chimera** — class talent slots are replaced with talents from other classes. Subclass and armor-ability picks can grant that class's signature item."));

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "changes"), false, null);
		changes.hardlight(CharSprite.WARNING);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(ChangeIcons.V081_MISC, Messages.get(ChangesScene.class, "misc"),
				"**-** **Show turn counts on small buff icons** — on by default\n" +
				"**-** **Modded banners and death sound** — Settings → Advanced, off by default\n" +
				"**-** Flip status pane keeps portrait, bars, and level readable on desktop\n" +
				"**-** Title **DaltonGoesFast** opens the YouTube channel"));
	}

	private static void add_v4_0_0_QoL_6( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.0-QoL-6", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "changes"), false, null);
		changes.hardlight(CharSprite.WARNING);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.PACTS), "Pact edge cases",
				"**-** **Command + On Diet** — food stays out of Command\n" +
				"**-** **Command + Forbidden Runes** — upgrade scrolls still cap at 8; Magical Infusion stays out of Command\n" +
				"**-** **Honor** — Gnoll Exile shows its champion affix while still passive\n" +
				"**-** **Sacrifice + Cracked Spyglass** — spyglass items stay hidden on the floor\n" +
				"**-** **Command** now covers statue weapons, armored-statue armor, hermit crab shells, gnoll exile loot, and similar rare prizes\n" +
				"**-** **Metamorphosis** — remade floor-1 armor starts in the bag\n" +
				"**-** **Rebirth** — the next run logs the gift after Metamorphosis"));

		changes.addButton( new ChangeButton(ChangeIcons.V081_MISC, Messages.get(ChangesScene.class, "misc"),
				"**-** **Quickslots shown** — Auto, or a fixed count from 1 to 6\n" +
				"**-** **Debug mode** — Settings → Debug. Debug runs earn no badges, rankings, or daily scores"));
	}

	private static void add_v4_0_0_QoL_5( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.0-QoL-5", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "changes"), false, null);
		changes.hardlight(CharSprite.WARNING);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.PACTS), "Pact refinements",
				"**-** **Command** — choose before the item leaves the ground or shop. Confirm spends the turn or gold; Cancel leaves it.\n" +
				"**-** **Spite** — hostile deaths leave lit bombs around the corpse. Stronger foes leave more.\n" +
				"**-** **Soul** — a hostile death releases a wraith that closes in before it strikes.\n" +
				"**-** **Sacrifice** — loose treasure on regular floors is carried by monsters. Locked, secret, and puzzle rewards stay put."));
	}

	private static void add_v4_0_0( ArrayList<ChangeInfo> changeInfos ) {
		ChangeInfo changes = new ChangeInfo("4.0.0", true, "");
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes = new ChangeInfo(Messages.get(ChangesScene.class, "new"), false, null);
		changes.hardlight(Window.TITLE_COLOR);
		changeInfos.add(changes);

		changes.addButton( new ChangeButton(Icons.get(Icons.PACTS), "Pacts",
				"Optional run rules, separate from challenges. Pick them on hero select.\n" +
				"\n" +
				"**-** Honor, Glass, Frailty, Death, Devotion\n" +
				"**-** Spite, Soul, Kin, Dissonance, Evolution, Swarms\n" +
				"**-** Metamorphosis, Sacrifice, Command, Rebirth, Legacy, Enigma\n" +
				"\n" +
				"Command, Rebirth, and Legacy are unavailable on daily and custom-seed runs."));

		changes.addButton( new ChangeButton(Icons.getSettings(Icons.SETTINGS_QOL), "Quality of Life",
				"**-** Optional hero and equipment rename\n" +
				"**-** Augment icons on equipped weapons and armor, and on thrown weapons in the quickslot\n" +
				"**-** Settings split into Quality of Life and Advanced tabs\n" +
				"**-** Alternate tilesets deprecated and default to Never\n" +
				"**-** Scroll of Stasis and Scroll of Time Freeze removed"));
	}
}
