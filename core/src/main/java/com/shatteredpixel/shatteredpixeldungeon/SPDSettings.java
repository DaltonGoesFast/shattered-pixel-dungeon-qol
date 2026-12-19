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

package com.shatteredpixel.shatteredpixeldungeon;

import com.shatteredpixel.shatteredpixeldungeon.messages.Languages;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.scenes.PixelScene;
import com.shatteredpixel.shatteredpixeldungeon.ui.HudRegion;
import com.watabou.noosa.Game;
import com.watabou.noosa.audio.Music;
import com.watabou.noosa.audio.Sample;
import com.watabou.utils.DeviceCompat;
import com.watabou.utils.GameMath;
import com.watabou.utils.GameSettings;
import com.watabou.utils.Point;

import java.util.Locale;
import java.util.UUID;

public class SPDSettings extends GameSettings {
	
	//Version info
	
	public static final String KEY_VERSION      = "version";
	
	public static void version( int value)  {
		put( KEY_VERSION, value );
	}
	
	public static int version() {
		return getInt( KEY_VERSION, 0 );
	}

	/** Set after journal.dat has been filled. The file flag is what actually gates the fill. */
	public static final String KEY_JOURNAL_FULL_GRANT = "journal_full_grant";

	public static void journalFullGrant( boolean value ) {
		put( KEY_JOURNAL_FULL_GRANT, value );
	}

	public static boolean journalFullGrant() {
		return getBoolean( KEY_JOURNAL_FULL_GRANT, false );
	}
	
	//Display
	
	public static final String KEY_FULLSCREEN	= "fullscreen"; //used to hide navbars on mobile
	public static final String KEY_LANDSCAPE	= "force_landscape";
	public static final String KEY_ZOOM			= "zoom";
	/** 0 = off, 1 = left screen edge, 2 = right. Android one-finger vertical drag zoom while playing. */
	public static final String KEY_ANDROID_EDGE_ZOOM_SIDE = "android_edge_zoom_side";
	public static final String KEY_BRIGHTNESS	= "brightness";
	public static final String KEY_GRID 	    = "visual_grid";
	public static final String KEY_TILE_INDICATOR = "tile_indicator";
	public static final String KEY_CAMERA_FOLLOW= "camera_follow";
	public static final String KEY_SCREEN_SHAKE = "screen_shake";
	
	public static void fullscreen( boolean value ) {
		put( KEY_FULLSCREEN, value );
		
		ShatteredPixelDungeon.updateSystemUI();
	}
	
	public static boolean fullscreen() {
		return getBoolean( KEY_FULLSCREEN, true );
	}

	public static void landscape( boolean value ){
		put( KEY_LANDSCAPE, value );
		((ShatteredPixelDungeon)ShatteredPixelDungeon.instance).updateDisplaySize();
	}

	public static boolean landscape(){
		return getBoolean(KEY_LANDSCAPE, false);
	}
	
	public static void zoom( int value ) {
		put( KEY_ZOOM, value );
	}
	
	public static int zoom() {
		return getInt( KEY_ZOOM, 0 );
	}

	public static void androidEdgeZoomSide( int value ) {
		put( KEY_ANDROID_EDGE_ZOOM_SIDE, value );
	}

	public static int androidEdgeZoomSide() {
		return getInt( KEY_ANDROID_EDGE_ZOOM_SIDE, 0, 0, 2 );
	}
	
	public static void brightness( int value ) {
		put( KEY_BRIGHTNESS, value );
		GameScene.updateFog();
	}
	
	public static int brightness() {
		return getInt( KEY_BRIGHTNESS, 0, -2, 2 );
	}
	
	public static void visualGrid( int value ){
		put( KEY_GRID, value );
		GameScene.updateMap();
	}
	
	public static int visualGrid() {
		return getInt( KEY_GRID, 0, -1, 2 );
	}

	public static void tileIndicator( boolean value ) {
		put( KEY_TILE_INDICATOR, value );
	}

	public static boolean tileIndicator() {
		return getBoolean( KEY_TILE_INDICATOR, true );
	}

	public static void cameraFollow( int value ){
		put( KEY_CAMERA_FOLLOW, value );
	}

	public static int cameraFollow() {
		return getInt( KEY_CAMERA_FOLLOW, 4, 1, 4 );
	}

	public static void screenShake( int value ){
		put( KEY_SCREEN_SHAKE, value );
	}

	public static int screenShake() {
		return getInt( KEY_SCREEN_SHAKE, 2, 0, 4 );
	}

	/** Off uses vanilla title/death banners and the vanilla death sound. */
	public static final String KEY_MODDED_BANNERS = "modded_banners";

	public static void moddedBanners( boolean value ) {
		put( KEY_MODDED_BANNERS, value );
	}

	public static boolean moddedBanners() {
		return getBoolean( KEY_MODDED_BANNERS, false );
	}

	/** 0–100: chance each region uses {@code 01-}prefixed tiles at run start; 0 = never (default), 100 = always. Deprecated. */
	public static final String KEY_ALT_TILESET_CHANCE = "alt_tileset_chance";

	/** Legacy boolean; migrated once into {@link #KEY_ALT_TILESET_CHANCE}. */
	private static final String LEGACY_FORCE_ALT_TILESETS = "force_alt_tilesets";

	private static boolean legacyAltTilesetPrefsChecked = false;

	private static void migrateLegacyAltTilesetPrefsIfNeeded() {
		if (legacyAltTilesetPrefsChecked) return;
		legacyAltTilesetPrefsChecked = true;
		if (!contains(KEY_ALT_TILESET_CHANCE) && contains(LEGACY_FORCE_ALT_TILESETS)) {
			put(KEY_ALT_TILESET_CHANCE, getBoolean(LEGACY_FORCE_ALT_TILESETS, false) ? 100 : 0);
		}
	}

	public static void altTilesetChance( int percent ) {
		put(KEY_ALT_TILESET_CHANCE, Math.max(0, Math.min(100, percent)));
	}

	public static int altTilesetChance() {
		migrateLegacyAltTilesetPrefsIfNeeded();
		return getInt(KEY_ALT_TILESET_CHANCE, 0, 0, 100);
	}

	/**
	 * Whether “big” alt tilesets ({@code 01-} environment sheets) apply for this region,
	 * combining the per-run {@link com.shatteredpixel.shatteredpixeldungeon.Statistics} roll with the user slider.
	 */
	public static boolean useAltTileset( boolean statisticsSaysAlt ) {
		int p = altTilesetChance();
		if (p >= 100) return true;
		if (p <= 0) return false;
		return statisticsSaysAlt;
	}
	
	//Interface

	public static final String KEY_UI_SIZE 	    = "full_ui";
	public static final String KEY_SCALE		= "scale";
	public static final String KEY_QUICK_SWAP	= "quickslot_swapper";
	public static final String KEY_SHOW_QUICKSLOT_SWAP_BUTTON = "show_quickslot_swap_button";
	public static final String KEY_QUICKSLOTS_SHOWN = "quickslots_shown";
	public static final String KEY_SECOND_QUICKSLOT_BAR = "second_quickslot_bar";
	public static final String KEY_EQUIPPED_ABILITY_TABS = "equipped_ability_tabs";
	public static final String KEY_FLIPTOOLBAR	= "flipped_ui";
	public static final String KEY_FLIPTAGS 	= "flip_tags";
	public static final String KEY_FLIPSTATUSPANE = "flip_status_pane";
	public static final String KEY_CENTER_ON_CYCLE_NO_ENEMIES = "center_on_cycle_no_enemies";
	public static final String KEY_BOSS_BAR_ALL_ENEMIES = "boss_bar_all_enemies";
	public static final String KEY_BUFF_ICON_COUNTS = "buff_icon_counts";
	public static final String KEY_AUGMENT_ICONS = "augment_icons";
	public static final String KEY_BARMODE		= "toolbar_mode";
	public static final String KEY_SLOTWATERSKIN= "quickslot_waterskin";
	public static final String KEY_SYSTEMFONT	= "system_font";
	public static final String KEY_VIBRATION    = "vibration";

	public static final String KEY_GAMES_SORT    = "games_sort";

	//0 = mobile, 1 = mixed (large without inventory in main UI), 2 = large
	public static void interfaceSize( int value ){
		put( KEY_UI_SIZE, value );
	}

	public static int interfaceSize(){
		// Portrait broadcast FBO pass needs mobile chrome metrics without changing the saved setting.
		if (com.shatteredpixel.shatteredpixeldungeon.utils.BroadcastViewport.forcePortraitMetrics()) {
			return 0;
		}
		int size = getInt( KEY_UI_SIZE, DeviceCompat.isDesktop() ? 2 : 0 );
		if (size > 0){
			//force mobile UI if there is not enough space for full UI
			float wMin = Game.width / PixelScene.MIN_WIDTH_FULL;
			float hMin = Game.height / PixelScene.MIN_HEIGHT_FULL;
			if (Math.min(wMin, hMin) < 2*Game.density){
				size = 0;
			}
		}
		return size;
	}

	public static void scale( int value ) {
		put( KEY_SCALE, value );
	}

	public static int scale() {
		return getInt( KEY_SCALE, 0 );
	}
	
	public static void quickSwapper(boolean value ){ put( KEY_QUICK_SWAP, value ); }
	
	public static boolean quickSwapper(){ return getBoolean( KEY_QUICK_SWAP, true); }

	public static void showQuickslotSwapButton( boolean value ) {
		put( KEY_SHOW_QUICKSLOT_SWAP_BUTTON, value );
	}

	/** On-screen swap chip while quickslot swapper is on; desktop defaults off (use hotkey). */
	public static boolean showQuickslotSwapButton() {
		return getBoolean( KEY_SHOW_QUICKSLOT_SWAP_BUTTON, !DeviceCompat.isDesktop() );
	}

	public static void quickslotsShown( int value ) {
		put( KEY_QUICKSLOTS_SHOWN, value );
	}

	/** 0 = auto (width-based), 1-6 = fixed number of toolbar quickslot buttons. */
	public static int quickslotsShown() {
		return getInt( KEY_QUICKSLOTS_SHOWN, 0, 0, 6 );
	}

	public static void secondQuickslotBar( boolean value ) {
		put( KEY_SECOND_QUICKSLOT_BAR, value );
	}

	/** Extra quickslot bank (slots 7-12). Off hides it; assignments in those slots are kept. */
	public static boolean secondQuickslotBar() {
		return getBoolean( KEY_SECOND_QUICKSLOT_BAR, true );
	}

	public static void equippedAbilityTabs( boolean value ) {
		put( KEY_EQUIPPED_ABILITY_TABS, value );
	}

	public static boolean equippedAbilityTabs() {
		return getBoolean( KEY_EQUIPPED_ABILITY_TABS, true );
	}
	
	public static void flipToolbar( boolean value) {
		put(KEY_FLIPTOOLBAR, value );
	}
	
	public static boolean flipToolbar(){ return getBoolean(KEY_FLIPTOOLBAR, false); }
	
	public static void flipTags( boolean value) {
		put(KEY_FLIPTAGS, value );
	}
	
	public static boolean flipTags(){ return getBoolean(KEY_FLIPTAGS, false); }

	public static void augmentIcons( boolean value ) {
		put( KEY_AUGMENT_ICONS, value );
	}

	public static boolean augmentIcons(){ return getBoolean(KEY_AUGMENT_ICONS, true); }

	public static void flipStatusPane( boolean value ) {
		put( KEY_FLIPSTATUSPANE, value );
	}

	public static boolean flipStatusPane(){ return getBoolean( KEY_FLIPSTATUSPANE, false ); }

	// Per-region HUD layout (desktop full UI); offsets in tenths of a pixel, scale in percent (100 = 1.0)
	private static String hudKey( HudRegion r, String suffix ) {
		return "hud_" + r.name().toLowerCase() + "_" + suffix;
	}

	public static void hudOffsetX( HudRegion r, float value ) {
		put( hudKey( r, "ox" ), Math.round( value * 10 ) );
	}

	public static float hudOffsetX( HudRegion r ) {
		return getInt( hudKey( r, "ox" ), 0 ) / 10f;
	}

	public static void hudOffsetY( HudRegion r, float value ) {
		put( hudKey( r, "oy" ), Math.round( value * 10 ) );
	}

	public static float hudOffsetY( HudRegion r ) {
		return getInt( hudKey( r, "oy" ), 0 ) / 10f;
	}

	public static void hudScale( HudRegion r, float value ) {
		put( hudKey( r, "scale" ), Math.round( value * 100 ) );
	}

	public static float hudScale( HudRegion r ) {
		int pct = getInt( hudKey( r, "scale" ), 100 );
		return GameMath.gate( 75, pct, 150 ) / 100f;
	}

	public static void resetHudLayout() {
		for ( HudRegion r : HudRegion.values() ) {
			hudOffsetX( r, 0 );
			hudOffsetY( r, 0 );
			hudScale( r, 1f );
		}
	}

	public static void centerOnCycleNoEnemies( boolean value ) {
		put( KEY_CENTER_ON_CYCLE_NO_ENEMIES, value );
	}

	public static boolean centerOnCycleNoEnemies() {
		return getBoolean( KEY_CENTER_ON_CYCLE_NO_ENEMIES, false );
	}

	public static void bossBarAllEnemies( boolean value ) {
		put( KEY_BOSS_BAR_ALL_ENEMIES, value );
	}

	public static boolean bossBarAllEnemies() {
		return getBoolean( KEY_BOSS_BAR_ALL_ENEMIES, true );
	}

	public static void buffIconCounts( boolean value ) {
		put( KEY_BUFF_ICON_COUNTS, value );
	}

	/** Half-size turn counts on the 7px buff icons (mobile status bar and boss bar). */
	public static boolean buffIconCounts() {
		return getBoolean( KEY_BUFF_ICON_COUNTS, true );
	}
	
	public static void toolbarMode( String value ) {
		put( KEY_BARMODE, value );
	}
	
	public static String toolbarMode() {
		return getString(KEY_BARMODE, PixelScene.landscape() ? "GROUP" : "SPLIT");
	}

	public static void quickslotWaterskin( boolean value ){
		put( KEY_SLOTWATERSKIN, value);
	}

	public static boolean quickslotWaterskin(){
		return getBoolean( KEY_SLOTWATERSKIN, true );
	}

	public static void systemFont(boolean value){
		put(KEY_SYSTEMFONT, value);
	}

	public static boolean systemFont(){
		return getBoolean(KEY_SYSTEMFONT, Languages.requiresSmoothFont(language()));
	}

	public static void vibration(boolean value){
		put(KEY_VIBRATION, value);
	}

	public static boolean vibration(){
		return getBoolean(KEY_VIBRATION, true);
	}

	public static String gamesInProgressSort(){
		return getString(KEY_GAMES_SORT, "level");
	}

	public static void gamesInProgressSort(String value){
		put(KEY_GAMES_SORT, value);
	}

	//Game State
	
	public static final String KEY_LAST_CLASS	= "last_class";
	public static final String KEY_CHALLENGES	= "challenges";
	public static final String KEY_MODIFIERS	= "modifiers";
	public static final String KEY_CUSTOM_SEED	= "custom_seed";
	public static final String KEY_LAST_DAILY	= "last_daily";
	public static final String KEY_INTRO		= "intro";

	public static final String KEY_SUPPORT_NAGGED= "support_nagged";
	public static final String KEY_VICTORY_NAGGED= "victory_nagged";
	public static final String KEY_VAULT_INJURE_WARNS = "vault_injure_warns";
	
	public static void intro( boolean value ) {
		put( KEY_INTRO, value );
	}
	
	public static boolean intro() {
		return getBoolean( KEY_INTRO, true );
	}
	
	public static void lastClass( int value ) {
		put( KEY_LAST_CLASS, value );
	}
	
	public static int lastClass() {
		return getInt( KEY_LAST_CLASS, 0, 0, 3 );
	}
	
	public static void challenges( int value ) {
		put( KEY_CHALLENGES, value );
	}
	
	public static int challenges() {
		return getInt( KEY_CHALLENGES, 0, 0, Challenges.MAX_VALUE );
	}

	public static void modifiers( int value ) {
		put( KEY_MODIFIERS, value );
	}

	public static int modifiers() {
		return getInt( KEY_MODIFIERS, 0, 0, Modifiers.MAX_VALUE );
	}

	public static void customSeed( String value ){
		put( KEY_CUSTOM_SEED, value );
	}

	public static String customSeed() {
		return getString( KEY_CUSTOM_SEED, "", 20);
	}

	public static void lastDaily( long value ){
		put( KEY_LAST_DAILY, value );
	}

	public static long lastDaily() {
		return getLong( KEY_LAST_DAILY, 0);
	}

	public static void supportNagged( boolean value ) {
		put( KEY_SUPPORT_NAGGED, value );
	}

	public static boolean supportNagged() {
		return getBoolean(KEY_SUPPORT_NAGGED, false);
	}

	public static void victoryNagged( boolean value ) {
		put( KEY_VICTORY_NAGGED, value );
	}

	public static boolean victoryNagged() {
		return getBoolean(KEY_VICTORY_NAGGED, false);
	}

	public static void vaultInjureWarns( int value ) {
		put( KEY_VAULT_INJURE_WARNS, value );
	}

	public static int vaultInjureWarns() {
		return getInt(KEY_VAULT_INJURE_WARNS, 0);
	}

	//Input

	public static final String KEY_CONTROLLER_SENS     = "controller_sens";
	public static final String KEY_MOVE_SENS           = "move_sens";
	public static final String KEY_KEYBOARD_NAV        = "keyboard_nav";
	public static final String KEY_AIM_TRAJECTORY      = "aim_trajectory";
	public static final String KEY_CONTROLLER_MODE     = "controller_mode";
	public static final String KEY_CONTROLLER_DEADZONE = "controller_deadzone";
	public static final String KEY_UI_REPEAT_SPEED     = "ui_repeat_speed";
	public static final String KEY_SWAP_CONFIRM_CANCEL = "swap_confirm_cancel";
	public static final String KEY_CONTROL_HINTS       = "control_hints";

	public static void controllerPointerSensitivity( int value ){
		put( KEY_CONTROLLER_SENS, value );
	}

	public static int controllerPointerSensitivity(){
		return getInt(KEY_CONTROLLER_SENS, 5, 1, 10);
	}

	public static void movementHoldSensitivity( int value ){
		put( KEY_MOVE_SENS, value );
	}

	public static int movementHoldSensitivity(){
		return getInt(KEY_MOVE_SENS, 3, 0, 4);
	}

	public static void keyboardNav( boolean value ){
		put( KEY_KEYBOARD_NAV, value );
	}

	public static boolean keyboardNav(){
		return getBoolean(KEY_KEYBOARD_NAV, false);
	}

	public static void aimTrajectoryPreview( boolean value ){
		put( KEY_AIM_TRAJECTORY, value );
	}

	public static boolean aimTrajectoryPreview(){
		return getBoolean(KEY_AIM_TRAJECTORY, true);
	}

	/** 0 = Native Focus, 1 = Hybrid, 2 = Classic Pointer. */
	public static void controllerMode( int value ){
		put( KEY_CONTROLLER_MODE, value );
	}

	public static int controllerMode(){
		return getInt(KEY_CONTROLLER_MODE, 2, 0, 2);
	}

	public static void controllerDeadzone( int value ){
		put( KEY_CONTROLLER_DEADZONE, value );
	}

	public static int controllerDeadzone(){
		return getInt(KEY_CONTROLLER_DEADZONE, 3, 1, 5);
	}

	public static void uiRepeatSpeed( int value ){
		put( KEY_UI_REPEAT_SPEED, value );
	}

	public static int uiRepeatSpeed(){
		return getInt(KEY_UI_REPEAT_SPEED, 3, 1, 5);
	}

	public static void swapConfirmCancel( boolean value ){
		put( KEY_SWAP_CONFIRM_CANCEL, value );
	}

	public static boolean swapConfirmCancel(){
		return getBoolean(KEY_SWAP_CONFIRM_CANCEL, false);
	}

	public static void controlHints( boolean value ){
		put( KEY_CONTROL_HINTS, value );
	}

	public static boolean controlHints(){
		return getBoolean(KEY_CONTROL_HINTS, true);
	}

	//Connectivity

	public static final String KEY_NEWS     = "news";
	public static final String KEY_UPDATES	= "updates";
	public static final String KEY_BETAS	= "betas";
	public static final String KEY_WIFI     = "wifi";

	public static final String KEY_NEWS_LAST_READ = "news_last_read";

	public static void news(boolean value){
		put(KEY_NEWS, value);
	}

	public static boolean newsDefault = true;

	public static boolean news(){
		return getBoolean(KEY_NEWS, newsDefault);
	}

	public static void updates(boolean value){
		put(KEY_UPDATES, value);
	}

	public static boolean updates(){
		return getBoolean(KEY_UPDATES, true);
	}

	public static void betas(boolean value){
		put(KEY_BETAS, value);
	}

	public static boolean betas(){
		return getBoolean(KEY_BETAS, Game.version.contains("BETA") || Game.version.contains("RC"));
	}

	public static void WiFi(boolean value){
		put(KEY_WIFI, value);
	}

	public static boolean WiFi(){
		return getBoolean(KEY_WIFI, true);
	}

	public static void newsLastRead(long lastRead){
		put(KEY_NEWS_LAST_READ, lastRead);
	}

	public static long newsLastRead(){
		return getLong(KEY_NEWS_LAST_READ, 0);
	}

	//Audio
	
	public static final String KEY_MUSIC		= "music";
	public static final String KEY_MUSIC_VOL    = "music_vol";
	public static final String KEY_SOUND_FX		= "soundfx";
	public static final String KEY_SFX_VOL      = "sfx_vol";
	public static final String KEY_IGNORE_SILENT= "ignore_silent";
	public static final String KEY_MUSIC_BG     = "music_bg";
	
	public static void music( boolean value ) {
		Music.INSTANCE.enable( value );
		put( KEY_MUSIC, value );
	}
	
	public static boolean music() {
		return getBoolean( KEY_MUSIC, true );
	}
	
	public static void musicVol( int value ){
		Music.INSTANCE.volume(value*value/100f);
		put( KEY_MUSIC_VOL, value );
	}
	
	public static int musicVol(){
		return getInt( KEY_MUSIC_VOL, 10, 0, 10 );
	}
	
	public static void soundFx( boolean value ) {
		Sample.INSTANCE.enable( value );
		put( KEY_SOUND_FX, value );
	}
	
	public static boolean soundFx() {
		return getBoolean( KEY_SOUND_FX, true );
	}
	
	public static void SFXVol( int value ) {
		Sample.INSTANCE.volume(value*value/100f);
		put( KEY_SFX_VOL, value );
	}
	
	public static int SFXVol() {
		return getInt( KEY_SFX_VOL, 10, 0, 10 );
	}

	public static void ignoreSilentMode( boolean value ){
		put( KEY_IGNORE_SILENT, value);
		Game.platform.setHonorSilentSwitch(!value);
	}

	public static boolean ignoreSilentMode(){
		return getBoolean( KEY_IGNORE_SILENT, false);
	}

	public static void playMusicInBackground( boolean value ){
		put( KEY_MUSIC_BG, value);
	}

	public static boolean playMusicInBackground(){
		return getBoolean( KEY_MUSIC_BG, true);
	}
	
	//Languages
	
	public static final String KEY_LANG         = "language";
	
	public static void language(Languages lang) {
		put( KEY_LANG, lang.code());
	}
	
	public static Languages language() {
		String code = getString(KEY_LANG, null);
		if (code == null){
			return Languages.matchLocale(Locale.getDefault());
		} else {
			return Languages.matchCode(code);
		}
	}

	//Window management (desktop only atm)
	
	public static final String KEY_WINDOW_WIDTH     = "window_width";
	public static final String KEY_WINDOW_HEIGHT    = "window_height";
	public static final String KEY_WINDOW_MAXIMIZED = "window_maximized";
	public static final String KEY_FULLSCREEN_MONITOR = "fullscreen_monitor";

	public static void windowResolution( Point p ){
		put(KEY_WINDOW_WIDTH, p.x);
		put(KEY_WINDOW_HEIGHT, p.y);
	}
	
	public static Point windowResolution(){
		return new Point(
				getInt( KEY_WINDOW_WIDTH, 800, 720, Integer.MAX_VALUE ),
				getInt( KEY_WINDOW_HEIGHT, 600, 400, Integer.MAX_VALUE )
		);
	}
	
	public static void windowMaximized( boolean value ){
		put( KEY_WINDOW_MAXIMIZED, value );
	}
	
	public static boolean windowMaximized(){
		return getBoolean( KEY_WINDOW_MAXIMIZED, false );
	}

	public static void fulLScreenMonitor( int value ){
		put( KEY_FULLSCREEN_MONITOR, value);
	}

	public static int fulLScreenMonitor(){
		return getInt( KEY_FULLSCREEN_MONITOR, 0 );
	}

	//WebSocket streaming (desktop only; for OBS, Streamer.bot, etc.)
	public static final String KEY_STREAMING_ENABLED = "streaming_enabled";
	public static final String KEY_STREAMING_PORT    = "streaming_port";
	public static final String KEY_OBS_CHROMA_MASKS  = "obs_chroma_masks";
	/** Near-black #0c0c0c so OBS color key can spare true #000000 game pixels. */
	public static final int OBS_CHROMA_MASK_COLOR = 0xFF0C0C0C;
	/** Transparent undiscovered dungeon void for OBS composite (desktop; requires restart). */
	public static final String KEY_TRANSPARENT_VOID  = "transparent_void";

	public static void streamingEnabled( boolean value ) {
		put( KEY_STREAMING_ENABLED, value );
	}

	public static boolean streamingEnabled() {
		return getBoolean( KEY_STREAMING_ENABLED, false );
	}

	public static void streamingPort( int value ) {
		put( KEY_STREAMING_PORT, value );
	}

	public static int streamingPort() {
		return getInt( KEY_STREAMING_PORT, 5001, 5000, 5010 );
	}

	public static void obsChromaMasks( boolean value ) {
		put( KEY_OBS_CHROMA_MASKS, value );
	}

	public static boolean obsChromaMasks() {
		return getBoolean( KEY_OBS_CHROMA_MASKS, false );
	}

	public static void transparentVoidEnabled( boolean value ) {
		put( KEY_TRANSPARENT_VOID, value );
	}

	public static boolean transparentVoidEnabled() {
		return getBoolean( KEY_TRANSPARENT_VOID, false );
	}

	/** Portrait broadcast viewport (desktop second window for OBS). Default off. */
	public static final String KEY_BROADCAST_VIEWPORT = "broadcast_viewport";

	public static void broadcastViewportEnabled( boolean value ) {
		put( KEY_BROADCAST_VIEWPORT, value );
	}

	public static boolean broadcastViewportEnabled() {
		return getBoolean( KEY_BROADCAST_VIEWPORT, false );
	}

	public static final String KEY_AUTO_TALENT_PLAN = "auto_talent_plan";

	public static void autoTalentPlan( boolean value ) {
		put( KEY_AUTO_TALENT_PLAN, value );
	}

	public static boolean autoTalentPlan() {
		return getBoolean( KEY_AUTO_TALENT_PLAN, false );
	}

	/** Desktop-only: write gameplay training datasets for offline ML (requires restart). */
	public static final String KEY_TRAINING_EXPORT_ENABLED = "training_export_enabled";

	public static void trainingExportEnabled( boolean value ) {
		put( KEY_TRAINING_EXPORT_ENABLED, value );
	}

	public static boolean trainingExportEnabled() {
		return getBoolean( KEY_TRAINING_EXPORT_ENABLED, false );
	}

	public static final String KEY_PLAYER_DEBUG = "player_debug";

	//read into ShatteredPixelDungeon.debugSession once per process
	public static void playerDebug( boolean value ) {
		put( KEY_PLAYER_DEBUG, value );
	}

	public static boolean playerDebug() {
		return getBoolean( KEY_PLAYER_DEBUG, false );
	}

	//Play Along Mode
	public static final String DEFAULT_PLAY_ALONG_ADDRESS =
			com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongConfig.DEFAULT_DIRECT_ADDRESS;
	public static final int DEFAULT_PLAY_ALONG_PORT = 5005;

	public static final String KEY_PLAY_ALONG_ADDRESS = "play_along_address";
	public static final String KEY_PLAY_ALONG_PORT = "play_along_port";
	public static final String KEY_PLAY_ALONG_HOST_ENABLED = "play_along_host_enabled";
	public static final String KEY_PLAY_ALONG_SHARED_CHAT = "play_along_shared_chat";
	public static final String KEY_PLAY_ALONG_ROOM_CHAT = "play_along_room_chat";
	public static final String KEY_PLAY_ALONG_STREAM_CHAT = "play_along_stream_chat";
	public static final String KEY_PLAY_ALONG_USERNAME = "play_along_username";
	public static final String KEY_PLAY_ALONG_ARCHIVES = "play_along_archives";
	public static final String KEY_PLAY_ALONG_GHOST_OPACITY = "play_along_ghost_opacity";
	public static final String KEY_STREAM_CLIENT_TOKEN = "stream_client_token";

	private static String safeGetString( String key, String defValue ) {
		try {
			return getString( key, defValue );
		} catch (Throwable ignored) {
			return defValue;
		}
	}

	public static synchronized String streamClientToken() {
		String tok = safeGetString( KEY_STREAM_CLIENT_TOKEN, "" );
		if (tok == null || tok.trim().isEmpty()) {
			tok = UUID.randomUUID().toString();
			put( KEY_STREAM_CLIENT_TOKEN, tok );
		}
		return tok.trim();
	}

	public static void playAlongAddress( String value ) {
		String trimmed = value == null ? "" : value.trim();
		if (trimmed.isEmpty() || DEFAULT_PLAY_ALONG_ADDRESS.equals(trimmed)) {
			put( KEY_PLAY_ALONG_ADDRESS, "" );
		} else {
			put( KEY_PLAY_ALONG_ADDRESS, trimmed );
		}
	}

	public static String playAlongAddress() {
		String s = safeGetString( KEY_PLAY_ALONG_ADDRESS, "" );
		String trimmed = s == null ? "" : s.trim();
		return com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongConfig
				.resolveDirectAddress( trimmed );
	}

	public static void playAlongPort( int value ) {
		put( KEY_PLAY_ALONG_PORT, Math.max(5002, Math.min(5020, value)) );
	}

	public static int playAlongPort() {
		return getInt( KEY_PLAY_ALONG_PORT, DEFAULT_PLAY_ALONG_PORT, 5002, 5020 );
	}

	public static void playAlongHostEnabled( boolean value ) {
		put( KEY_PLAY_ALONG_HOST_ENABLED, value );
	}

	public static boolean playAlongHostEnabled() {
		return getBoolean( KEY_PLAY_ALONG_HOST_ENABLED, false );
	}

	public static void playAlongSharedChat( boolean value ) {
		put( KEY_PLAY_ALONG_SHARED_CHAT, value );
	}

	public static boolean playAlongSharedChat() {
		return getBoolean( KEY_PLAY_ALONG_SHARED_CHAT, true );
	}

	public static void playAlongRoomChatEnabled( boolean isStreamRoom, boolean value ) {
		put( isStreamRoom ? KEY_PLAY_ALONG_STREAM_CHAT : KEY_PLAY_ALONG_ROOM_CHAT, value );
	}

	public static boolean playAlongRoomChatEnabled( boolean isStreamRoom ) {
		return getBoolean(
				isStreamRoom ? KEY_PLAY_ALONG_STREAM_CHAT : KEY_PLAY_ALONG_ROOM_CHAT,
				com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongChat.defaultEnabledForRoom(isStreamRoom)
		);
	}

	public static void playAlongUsername( String value ) {
		put( KEY_PLAY_ALONG_USERNAME, value == null ? "" : value.trim() );
	}

	public static String playAlongUsername() {
		String s = safeGetString( KEY_PLAY_ALONG_USERNAME, "" );
		return s == null ? "" : s.trim();
	}

	public static void playAlongArchivesJson( String value ) {
		put( KEY_PLAY_ALONG_ARCHIVES, value == null ? "" : value );
	}

	public static String playAlongArchivesJson() {
		String s = safeGetString( KEY_PLAY_ALONG_ARCHIVES, "" );
		return s == null ? "" : s;
	}

	/** 1–10: tenths of default Play Along ghost opacity (1 = 10%, 10 = 100% / current look). */
	public static void playAlongGhostOpacity( int tenths ) {
		put( KEY_PLAY_ALONG_GHOST_OPACITY, Math.max(1, Math.min(10, tenths)) );
	}

	public static int playAlongGhostOpacity() {
		return getInt( KEY_PLAY_ALONG_GHOST_OPACITY, 10, 1, 10 );
	}

	public static float playAlongGhostOpacityScale() {
		return playAlongGhostOpacity() / 10f;
	}

	/**
	 * Default Play Along relay base URL ({@code ws://127.0.0.1:8765}).
	 * Override via Settings or {@code PLAY_ALONG_RELAY_URL}.
	 */
	public static final String DEFAULT_PLAY_ALONG_RELAY_URL =
			com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongConfig.DEFAULT_RELAY_URL;

	/** Default reserved stream room claimed by the host token ({@code official}). */
	public static final String DEFAULT_PLAY_ALONG_RELAY_ROOM =
			com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongConfig.DEFAULT_RESERVED_ROOM;

	public static final String KEY_PLAY_ALONG_RELAY_URL = "play_along_relay_url";
	public static final String KEY_PLAY_ALONG_DEFAULT_ROOM = "play_along_default_room";
	public static final String KEY_PLAY_ALONG_RELAY_HOST = "play_along_relay_host";
	public static final String KEY_PLAY_ALONG_RELAY_TOKEN = "play_along_relay_token";
	public static final String KEY_PLAY_ALONG_RELAY_ROOM_NAME = "play_along_relay_room_name";
	public static final String KEY_PLAY_ALONG_LAST_ROOM = "play_along_last_room";
	public static final String KEY_PLAY_ALONG_LOBBY_ROOM_NAME = "play_along_lobby_room_name";

	public static void playAlongRelayUrl( String value ) {
		String trimmed = value == null ? "" : value.trim();
		while (trimmed.endsWith("/")) {
			trimmed = trimmed.substring(0, trimmed.length() - 1);
		}
		if (trimmed.isEmpty() || DEFAULT_PLAY_ALONG_RELAY_URL.equals(trimmed)) {
			put( KEY_PLAY_ALONG_RELAY_URL, "" );
		} else {
			put( KEY_PLAY_ALONG_RELAY_URL, trimmed );
		}
	}

	public static String playAlongRelayUrl() {
		String s = safeGetString( KEY_PLAY_ALONG_RELAY_URL, "" );
		return com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongConfig
				.resolveRelayUrl( s );
	}

	public static void playAlongDefaultRoom( String value ) {
		String normalized = com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongConfig
				.normalizeRoomSlug( value );
		if (normalized.isEmpty() || DEFAULT_PLAY_ALONG_RELAY_ROOM.equals(normalized)) {
			put( KEY_PLAY_ALONG_DEFAULT_ROOM, "" );
		} else {
			put( KEY_PLAY_ALONG_DEFAULT_ROOM, normalized );
		}
	}

	public static String playAlongDefaultRoom() {
		String s = safeGetString( KEY_PLAY_ALONG_DEFAULT_ROOM, "" );
		return com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongConfig
				.resolveDefaultRoom( s );
	}

	public static boolean playAlongRelayUrlIsWebSocket( String value ) {
		if (value == null) return false;
		String trimmed = value.trim();
		return trimmed.startsWith("ws://") || trimmed.startsWith("wss://");
	}

	/** When on, the desktop host also dials the relay. Direct host:port stays available. */
	public static void playAlongRelayHost( boolean value ) {
		put( KEY_PLAY_ALONG_RELAY_HOST, value );
	}

	public static boolean playAlongRelayHost() {
		return getBoolean( KEY_PLAY_ALONG_RELAY_HOST, true );
	}

	public static void playAlongRelayToken( String value ) {
		put( KEY_PLAY_ALONG_RELAY_TOKEN, value == null ? "" : value.trim() );
	}

	/**
	 * Secret that claims a public room ({@link #playAlongDefaultRoom()} or a
	 * custom name). Empty with no room name means a private room code.
	 * Settings win; otherwise {@code PLAY_ALONG_TOKEN} / {@code PLAYALONG_HOST_TOKEN}
	 * from env or {@code runtime/data/secrets.env}.
	 */
	public static String playAlongRelayToken() {
		String s = safeGetString( KEY_PLAY_ALONG_RELAY_TOKEN, "" );
		return com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongConfig
				.resolveRelayToken( s );
	}

	public static boolean playAlongRelayTokenConfigured() {
		return !playAlongRelayToken().isEmpty();
	}

	public static void playAlongRelayRoomName( String value ) {
		String normalized = com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol
				.normalizeHostRoomName(value);
		put( KEY_PLAY_ALONG_RELAY_ROOM_NAME, normalized );
	}

	/**
	 * Host public room name. Empty + secret → {@link #playAlongDefaultRoom()};
	 * empty + no secret → private code; custom slug requires a secret.
	 */
	public static String playAlongRelayRoomName() {
		String s = safeGetString( KEY_PLAY_ALONG_RELAY_ROOM_NAME, "" );
		return com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol
				.normalizeHostRoomName(s);
	}

	/**
	 * Room path segment for {@code /host/<name>}, or {@code null} for a random
	 * private code. Returns null when a custom name is set without a secret.
	 */
	public static String playAlongRelayHostRoomOrNull() {
		String name = playAlongRelayRoomName();
		String token = playAlongRelayToken();
		if (!name.isEmpty()) {
			return token.isEmpty() ? null : name;
		}
		if (!token.isEmpty()) {
			return playAlongDefaultRoom();
		}
		return null;
	}

	/** True when the host set a public room name but no secret. */
	public static boolean playAlongRelayPublicNameMissingSecret() {
		return !playAlongRelayRoomName().isEmpty() && playAlongRelayToken().isEmpty();
	}

	public static void playAlongLastRoom( String value ) {
		put( KEY_PLAY_ALONG_LAST_ROOM, value == null ? "" : value.trim() );
	}

	public static String playAlongLastRoom() {
		String s = safeGetString( KEY_PLAY_ALONG_LAST_ROOM, "" );
		return s == null ? "" : s.trim();
	}

	/** Preferred public room slug for Play Along voting lobbies (separate from stream room). */
	public static void playAlongLobbyRoomName( String value ) {
		String normalized = com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol
				.normalizeHostRoomName(value);
		if (com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.isReservedRoom(normalized)) {
			normalized = "";
		}
		put( KEY_PLAY_ALONG_LOBBY_ROOM_NAME, normalized );
	}

	public static String playAlongLobbyRoomName() {
		String s = safeGetString( KEY_PLAY_ALONG_LOBBY_ROOM_NAME, "" );
		String normalized = com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol
				.normalizeHostRoomName(s);
		if (com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.isReservedRoom(normalized)) {
			return "";
		}
		return normalized;
	}
}
