/*
 * Copyright (C) Shattered Pixel Dungeon QoL mod
 */

package com.shatteredpixel.shatteredpixeldungeon.utils;

import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndBag;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndInfoItem;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndJournal;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndQuickBag;
import com.watabou.noosa.Camera;
import com.watabou.noosa.Gizmo;

/**
 * Stream-critical windows are mirrored by repositioning their live cameras onto the
 * portrait FBO during the broadcast pass (see {@link BroadcastViewport}).
 */
public class BroadcastWindowMirrors {

	public void clear() {}

	public void destroy() {
		clear();
	}

	public void sync( GameScene gs, Camera uiCam ) {}

	public void draw() {}

	public static boolean isBroadcastWindow( Gizmo g ) {
		return g instanceof WndInfoItem
				|| g instanceof WndBag
				|| g instanceof WndQuickBag
				|| g instanceof WndJournal;
	}
}
