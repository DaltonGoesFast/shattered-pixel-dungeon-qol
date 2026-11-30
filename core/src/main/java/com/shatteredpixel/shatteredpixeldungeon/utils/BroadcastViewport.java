/*
 * Copyright (C) Shattered Pixel Dungeon QoL mod
 */

package com.shatteredpixel.shatteredpixeldungeon.utils;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.shatteredpixel.shatteredpixeldungeon.SPDSettings;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.scenes.PixelScene;
import com.shatteredpixel.shatteredpixeldungeon.ui.Window;
import com.watabou.glwrap.Blending;
import com.watabou.noosa.Camera;
import com.watabou.noosa.Game;
import com.watabou.noosa.Gizmo;
import com.watabou.noosa.NoosaScript;
import com.watabou.utils.DeviceCompat;

import java.util.ArrayList;

/**
 * In-process portrait broadcast viewport: renders the live {@link GameScene} into a
 * 1080×1920 FBO with play-cam center and zoom-out coverage, then presents via {@link Presenter}.
 */
public final class BroadcastViewport {

	public static final int WIDTH = 1080;
	public static final int HEIGHT = 1920;
	public static final String WINDOW_TITLE = "SPD Broadcast";

	/** Extra coverage so play frustum sits inside portrait (5%). */
	private static final float COVERAGE_MARGIN = 1.05f;

	public interface Presenter {
		void open( int width, int height );
		void close();
		boolean isOpen();
		void present( Texture colorBuffer, int width, int height );
	}

	private static Presenter presenter;
	private static FrameBuffer fbo;
	private static boolean active;
	private static boolean forcePortrait;

	private static Camera broadcastUiCamera;
	private static BroadcastHud hud;
	private static BroadcastWindowMirrors mirrors;

	// saved play Camera.main state
	private static float savedZoom, savedScrollX, savedScrollY, savedOffsetX, savedOffsetY;
	private static int savedMainW, savedMainH, savedMainX, savedMainY;
	private static boolean savedMainFS;

	private static final ArrayList<Gizmo> hiddenUi = new ArrayList<>();
	private static final ArrayList<Boolean> hiddenUiWasVisible = new ArrayList<>();
	private static final ArrayList<WindowCamState> windowCams = new ArrayList<>();

	private static final class WindowCamState {
		Camera cam;
		int x, y;
		float scrollX, scrollY;
	}

	private BroadcastViewport() {}

	public static void setPresenter( Presenter p ) {
		presenter = p;
	}

	public static boolean forcePortraitMetrics() {
		return forcePortrait;
	}

	public static boolean isActive() {
		return active;
	}

	public static Camera uiCamera() {
		return broadcastUiCamera;
	}

	/** Apply Advanced settings toggle immediately (open or tear down). */
	public static void applyEnabledFromSettings() {
		if (!DeviceCompat.isDesktop()) {
			return;
		}
		if (SPDSettings.broadcastViewportEnabled()) {
			enable();
		} else {
			disable();
		}
	}

	public static void enable() {
		if (!DeviceCompat.isDesktop() || active) return;
		if (presenter == null) return;
		try {
			ensureFbo();
			ensureUi();
			presenter.open( WIDTH, HEIGHT );
			active = presenter.isOpen();
			if (!active) {
				disposeFbo();
			}
		} catch (Throwable t) {
			Gdx.app.error( "BroadcastViewport", "Failed to enable", t );
			disable();
		}
	}

	public static void disable() {
		active = false;
		forcePortrait = false;
		if (presenter != null) {
			try {
				presenter.close();
			} catch (Throwable ignored) {}
		}
		if (hud != null) {
			hud.destroy();
			hud = null;
		}
		if (mirrors != null) {
			mirrors.destroy();
			mirrors = null;
		}
		if (broadcastUiCamera != null) {
			Camera.remove( broadcastUiCamera );
			broadcastUiCamera.destroy();
			broadcastUiCamera = null;
		}
		disposeFbo();
	}

	public static void onSceneChanged() {
		if (!active) return;
		if (hud != null) {
			hud.destroy();
			hud = null;
		}
		if (mirrors != null) {
			mirrors.clear();
		}
		if (Game.scene() instanceof GameScene) {
			ensureUi();
		}
	}

	/** Called each frame after the main window has been drawn. */
	public static void renderAfterMain() {
		if (!DeviceCompat.isDesktop()) return;
		if (SPDSettings.broadcastViewportEnabled() != active) {
			applyEnabledFromSettings();
		}
		if (!active || presenter == null || !presenter.isOpen()) return;
		if (!(Game.scene() instanceof GameScene)) {
			// still present last frame / black
			presentBlack();
			return;
		}

		ensureFbo();
		ensureUi();

		GameScene gs = (GameScene) Game.scene();
		int ow = Game.width;
		int oh = Game.height;

		fbo.begin();
		Gdx.gl.glClearColor( 0, 0, 0, 1 );
		Gdx.gl.glClear( GL20.GL_COLOR_BUFFER_BIT );
		Gdx.gl.glViewport( 0, 0, WIDTH, HEIGHT );

		Game.width = WIDTH;
		Game.height = HEIGHT;
		Camera.setProjectionSurface( WIDTH, HEIGHT );
		NoosaScript.get().resetCamera();
		forcePortrait = true;
		Camera savedUiCam = PixelScene.uiCamera;
		if (broadcastUiCamera != null) {
			PixelScene.uiCamera = broadcastUiCamera;
		}

		try {
			applyBroadcastWorldCamera();
			hidePlayUi( gs );
			repositionWindowCameras( gs );

			if (broadcastUiCamera != null) {
				broadcastUiCamera.update();
			}
			Camera.main.update();

			gs.draw();

			if (hud != null) {
				hud.syncAndLayout( broadcastUiCamera );
				hud.draw();
			}
		} catch (Throwable t) {
			Gdx.app.error( "BroadcastViewport", "Broadcast pass failed", t );
		} finally {
			restoreWindowCameras();
			restorePlayUi();
			restorePlayWorldCamera();
			PixelScene.uiCamera = savedUiCam;
			forcePortrait = false;
			Game.width = ow;
			Game.height = oh;
			Camera.setProjectionSurface( ow, oh );
			NoosaScript.get().resetCamera();
			fbo.end();
			Gdx.gl.glViewport( 0, 0, ow, oh );
			Blending.useDefault();
		}

		try {
			presenter.present( fbo.getColorBufferTexture(), WIDTH, HEIGHT );
		} catch (Throwable t) {
			Gdx.app.error( "BroadcastViewport", "Present failed", t );
		}
	}

	private static void presentBlack() {
		if (fbo == null || presenter == null) return;
		fbo.begin();
		Gdx.gl.glClearColor( 0, 0, 0, 1 );
		Gdx.gl.glClear( GL20.GL_COLOR_BUFFER_BIT );
		fbo.end();
		presenter.present( fbo.getColorBufferTexture(), WIDTH, HEIGHT );
	}

	private static void ensureFbo() {
		if (fbo != null) return;
		fbo = new FrameBuffer( Pixmap.Format.RGBA8888, WIDTH, HEIGHT, false );
	}

	private static void disposeFbo() {
		if (fbo != null) {
			fbo.dispose();
			fbo = null;
		}
	}

	private static void ensureUi() {
		if (!(Game.scene() instanceof GameScene)) return;
		if (broadcastUiCamera == null) {
			float uiZoom = Math.min( WIDTH / (float)PixelScene.MIN_WIDTH_P, HEIGHT / (float)PixelScene.MIN_HEIGHT_P );
			uiZoom = Math.max( 2f, (float)Math.floor( uiZoom ) );
			int uw = (int)Math.ceil( WIDTH / uiZoom );
			int uh = (int)Math.ceil( HEIGHT / uiZoom );
			broadcastUiCamera = new Camera( 0, 0, uw, uh, uiZoom );
			broadcastUiCamera.fullScreen = true;
			Camera.add( broadcastUiCamera );
		}
		if (hud == null) {
			forcePortrait = true;
			try {
				hud = new BroadcastHud();
			} finally {
				forcePortrait = false;
			}
		}
		if (mirrors == null) {
			mirrors = new BroadcastWindowMirrors();
		}
	}

	/**
	 * Zoom out enough that the portrait frustum covers the play frustum (same center),
	 * plus {@link #COVERAGE_MARGIN}.
	 */
	private static void applyBroadcastWorldCamera() {
		Camera play = Camera.main;
		if (play == null) return;

		savedZoom = play.zoom;
		savedScrollX = play.scroll.x;
		savedScrollY = play.scroll.y;
		savedOffsetX = play.centerOffset.x;
		savedOffsetY = play.centerOffset.y;
		savedMainW = play.width;
		savedMainH = play.height;
		savedMainX = play.x;
		savedMainY = play.y;
		savedMainFS = play.fullScreen;

		float playWorldW = play.width;
		float playWorldH = play.height;
		float cx = play.scroll.x + play.width / 2f;
		float cy = play.scroll.y + play.height / 2f;

		float needW = playWorldW * COVERAGE_MARGIN;
		float needH = playWorldH * COVERAGE_MARGIN;
		float zoomForW = WIDTH / needW;
		float zoomForH = HEIGHT / needH;
		float broadcastZoom = Math.min( zoomForW, zoomForH );
		if (broadcastZoom > savedZoom) {
			broadcastZoom = savedZoom;
		}
		broadcastZoom = Math.max( 1f, broadcastZoom );

		int bw = (int)Math.ceil( WIDTH / broadcastZoom );
		int bh = (int)Math.ceil( HEIGHT / broadcastZoom );
		play.fullScreen = true;
		play.x = 0;
		play.y = 0;
		play.zoom = broadcastZoom;
		play.resize( bw, bh );
		play.scroll.set( cx - bw / 2f, cy - bh / 2f );
		play.centerOffset.set( 0, 0 );
	}

	private static void restorePlayWorldCamera() {
		Camera play = Camera.main;
		if (play == null) return;
		play.fullScreen = savedMainFS;
		play.x = savedMainX;
		play.y = savedMainY;
		play.zoom = savedZoom;
		play.resize( savedMainW, savedMainH );
		play.scroll.set( savedScrollX, savedScrollY );
		play.centerOffset.set( savedOffsetX, savedOffsetY );
		play.update();
	}

	private static void hidePlayUi( GameScene gs ) {
		hiddenUi.clear();
		hiddenUiWasVisible.clear();
		Camera ui = PixelScene.uiCamera;
		for (int i = 0; i < gs.length; i++) {
			Gizmo g = gs.memberAt( i );
			if (g == null || !g.exists) continue;
			// Keep stream-critical windows visible; hide the rest of the play HUD.
			if (BroadcastWindowMirrors.isBroadcastWindow( g )) continue;
			boolean hide = false;
			if (g instanceof Window) hide = true;
			else if (g.camera == ui) hide = true;
			else if (g instanceof com.shatteredpixel.shatteredpixeldungeon.ui.StatusPane) hide = true;
			else if (g instanceof com.shatteredpixel.shatteredpixeldungeon.ui.Toolbar) hide = true;
			else if (g instanceof com.shatteredpixel.shatteredpixeldungeon.ui.MenuPane) hide = true;
			else if (g instanceof com.shatteredpixel.shatteredpixeldungeon.ui.InventoryPane) hide = true;
			else if (g instanceof com.shatteredpixel.shatteredpixeldungeon.ui.GameLog) hide = true;
			if (hide) {
				hiddenUi.add( g );
				hiddenUiWasVisible.add( g.visible );
				g.visible = false;
			}
		}
	}

	private static void restorePlayUi() {
		for (int i = 0; i < hiddenUi.size(); i++) {
			hiddenUi.get( i ).visible = hiddenUiWasVisible.get( i );
		}
		hiddenUi.clear();
		hiddenUiWasVisible.clear();
	}

	private static void repositionWindowCameras( GameScene gs ) {
		windowCams.clear();
		if (gs == null) return;
		for (int i = 0; i < gs.length; i++) {
			Gizmo g = gs.memberAt( i );
			if (!(g instanceof Window) || !BroadcastWindowMirrors.isBroadcastWindow( g )) continue;
			Window w = (Window) g;
			Camera cam = w.camera;
			if (cam == null) continue;
			WindowCamState s = new WindowCamState();
			s.cam = cam;
			s.x = cam.x;
			s.y = cam.y;
			s.scrollX = cam.scroll.x;
			s.scrollY = cam.scroll.y;
			windowCams.add( s );
			float sw = cam.screenWidth();
			float sh = cam.screenHeight();
			cam.x = Math.round( (WIDTH - sw) / 2f );
			cam.y = Math.round( (HEIGHT - sh) / 2f );
			cam.update();
		}
		// Window blockers use uiCamera — point uiCamera at broadcast metrics for correct overlay
		if (PixelScene.uiCamera != null && broadcastUiCamera != null) {
			// blockers already sized to old uiCamera; broadcast draw uses window cams primarily
		}
	}

	private static void restoreWindowCameras() {
		for (WindowCamState s : windowCams) {
			if (s.cam == null) continue;
			s.cam.x = s.x;
			s.cam.y = s.y;
			s.cam.scroll.set( s.scrollX, s.scrollY );
			s.cam.update();
		}
		windowCams.clear();
	}
}
