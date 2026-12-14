/*
 * Copyright (C) Shattered Pixel Dungeon QoL mod
 */

package com.shatteredpixel.shatteredpixeldungeon.utils;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.ui.Button;
import com.shatteredpixel.shatteredpixeldungeon.ui.StatusPane;
import com.shatteredpixel.shatteredpixeldungeon.ui.Toolbar;
import com.watabou.input.PointerEvent;
import com.watabou.noosa.Camera;
import com.watabou.noosa.Gizmo;
import com.watabou.noosa.Group;
import com.watabou.noosa.PointerArea;

/**
 * Display-only mobile StatusPane + Toolbar for the portrait broadcast FBO.
 * Not added to {@link com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene}; drawn only
 * during the broadcast pass. Pointer hit-testing walks the play scene, so this is inert.
 */
public class BroadcastHud extends Group {

	private StatusPane status;
	private Toolbar toolbar;

	public BroadcastHud() {
		Toolbar playToolbar = Toolbar.getInstance();
		// compact (mobile) status pane
		status = new StatusPane( false );
		status.camera = null; // use this group's camera
		add( status );

		toolbar = new Toolbar();
		toolbar.camera = null;
		add( toolbar );
		// restore play toolbar singleton
		Toolbar.setInstance( playToolbar );

		active = false; // do not update via scene; we sync explicitly
		disarmInput( this );
	}

	public void syncAndLayout( Camera uiCam ) {
		if (uiCam == null) return;
		camera = uiCam;
		status.camera = uiCam;
		toolbar.camera = uiCam;

		boolean show = Dungeon.hero != null && Dungeon.level != null;
		status.visible = show;
		toolbar.visible = show;
		if (!show) return;

		status.active = false;
		toolbar.active = false;

		float w = uiCam.width;
		float h = uiCam.height;
		status.setRect( 0, 0, w, 0 );
		float th = toolbar.height();
		toolbar.setRect( 0, h - th, w, th );

		status.update();
		// Toolbar.update expects to be the play instance for some static paths; call carefully
		Toolbar play = Toolbar.getInstance();
		Toolbar.setInstance( toolbar );
		try {
			toolbar.update();
		} finally {
			Toolbar.setInstance( play );
		}
		disarmInput( this );
	}

	private static void disarmInput( Group group ) {
		for (Gizmo g : group.membersArray()) {
			if (g == null) continue;
			g.active = false;
			if (g instanceof Button) {
				((Button) g).disarmInput();
			}
			if (g instanceof PointerArea) {
				((PointerArea) g).blockLevel = PointerArea.NEVER_BLOCK;
				PointerEvent.removePointerListener( (PointerArea) g );
			}
			if (g instanceof Group) {
				disarmInput( (Group) g );
			}
		}
	}

	@Override
	public synchronized void destroy() {
		Toolbar play = Toolbar.getInstance();
		super.destroy();
		status = null;
		toolbar = null;
		// if destroy cleared instance because toolbar.destroy set it null when instance==toolbar
		if (Toolbar.getInstance() == null && play != null) {
			Toolbar.setInstance( play );
		}
	}
}
