/*
 * Copyright (C) Shattered Pixel Dungeon QoL mod
 */

package com.shatteredpixel.shatteredpixeldungeon.desktop;

import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.Files;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Window;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3WindowAdapter;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3WindowConfiguration;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.shatteredpixel.shatteredpixeldungeon.SPDSettings;
import com.shatteredpixel.shatteredpixeldungeon.utils.BroadcastViewport;

/**
 * Second OS window that presents the portrait broadcast FBO for OBS Window Capture.
 * Read-only: closing the window turns the Advanced setting off.
 */
public class BroadcastPresenter implements BroadcastViewport.Presenter {

	private Lwjgl3Window window;
	private BroadcastWindowApp app;
	private volatile Texture latest;
	private volatile int texW, texH;
	private boolean open;

	@Override
	public void open( int width, int height ) {
		if (open) return;
		if (!(Gdx.app instanceof Lwjgl3Application)) return;

		Lwjgl3WindowConfiguration config = new Lwjgl3WindowConfiguration();
		config.setTitle( BroadcastViewport.WINDOW_TITLE );
		config.setWindowedMode( width, height );
		config.setResizable( false );
		config.setInitialBackgroundColor( Color.BLACK );
		config.useVsync( false );
		// Must set Internal icons — empty config falls back to Absolute paths and crashes.
		config.setWindowIcon( Files.FileType.Internal,
				"icons/icon_16.png", "icons/icon_32.png", "icons/icon_48.png",
				"icons/icon_64.png", "icons/icon_128.png", "icons/icon_256.png" );
		config.setWindowListener( new Lwjgl3WindowAdapter() {
			@Override
			public boolean closeRequested() {
				SPDSettings.broadcastViewportEnabled( false );
				Gdx.app.postRunnable( BroadcastViewport::applyEnabledFromSettings );
				return false;
			}
		} );

		app = new BroadcastWindowApp();
		window = ((Lwjgl3Application) Gdx.app).newWindow( app, config );
		open = window != null;
	}

	@Override
	public void close() {
		open = false;
		latest = null;
		if (window != null) {
			try {
				window.closeWindow();
			} catch (Throwable ignored) {}
			window = null;
		}
		app = null;
	}

	@Override
	public boolean isOpen() {
		return open && window != null;
	}

	@Override
	public void present( Texture colorBuffer, int width, int height ) {
		latest = colorBuffer;
		texW = width;
		texH = height;
	}

	private class BroadcastWindowApp implements ApplicationListener {
		private SpriteBatch batch;

		@Override
		public void create() {
			batch = new SpriteBatch();
		}

		@Override
		public void resize( int width, int height ) {}

		@Override
		public void render() {
			Gdx.gl.glClearColor( 0, 0, 0, 1 );
			Gdx.gl.glClear( GL20.GL_COLOR_BUFFER_BIT );
			Texture tex = latest;
			if (tex == null || batch == null) return;
			int w = Gdx.graphics.getWidth();
			int h = Gdx.graphics.getHeight();
			batch.getProjectionMatrix().setToOrtho2D( 0, 0, w, h );
			batch.begin();
			// FBO color texture is upside-down in OpenGL
			batch.draw( tex, 0, 0, w, h, 0, 0, texW > 0 ? texW : tex.getWidth(), texH > 0 ? texH : tex.getHeight(), false, true );
			batch.end();
		}

		@Override
		public void pause() {}

		@Override
		public void resume() {}

		@Override
		public void dispose() {
			if (batch != null) {
				batch.dispose();
				batch = null;
			}
		}
	}
}
