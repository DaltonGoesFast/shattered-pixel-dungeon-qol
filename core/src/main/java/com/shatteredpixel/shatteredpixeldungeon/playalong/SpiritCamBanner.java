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

package com.shatteredpixel.shatteredpixeldungeon.playalong;

import com.shatteredpixel.shatteredpixeldungeon.Chrome;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.GhostState;
import com.shatteredpixel.shatteredpixeldungeon.scenes.PixelScene;
import com.shatteredpixel.shatteredpixeldungeon.ui.IconButton;
import com.shatteredpixel.shatteredpixeldungeon.ui.Icons;
import com.shatteredpixel.shatteredpixeldungeon.ui.RenderedTextBlock;
import com.watabou.noosa.NinePatch;
import com.watabou.noosa.ui.Component;

/**
 * Top-of-screen Spirit Cam HUD: watched player info + follow/target control.
 */
public class SpiritCamBanner extends Component {

	private NinePatch bg;
	private RenderedTextBlock label;
	private IconButton btnFollow;
	private String lastText = "";
	private boolean lastLocked = true;

	@Override
	protected void createChildren() {
		bg = Chrome.get(Chrome.Type.TOAST_TR);
		add(bg);

		label = PixelScene.renderTextBlock(7);
		add(label);

		btnFollow = new IconButton(Icons.TARGET.get()) {
			@Override
			protected void onClick() {
				PlayAlongService.resumeSpectateFollow();
			}
		};
		add(btnFollow);
	}

	@Override
	protected void layout() {
		bg.x = x;
		bg.y = y;
		bg.size(width, height);

		// Target button on the left so the banner can sit clear of the top-right menu.
		btnFollow.setRect(x + 2, y + (height - 16) / 2f, 16, 16);
		label.maxWidth((int) Math.max(40, width - 24));
		label.setPos(btnFollow.right() + 4, y + (height - label.height()) / 2f);
		PixelScene.align(label);
	}

	@Override
	public void update() {
		super.update();
		if (!PlayAlongService.isSpectating()) {
			visible = active = false;
			return;
		}
		visible = active = true;

		GhostState g = PlayAlongService.getWatchedGhost();
		String text;
		boolean host = false;
		if (g == null) {
			text = "Spirit Cam — waiting…";
		} else {
			host = g.isHost;
			String cls = g.heroClass != null && !g.heroClass.isEmpty()
					? g.heroClass.substring(0, 1) + g.heroClass.substring(1).toLowerCase()
					: "";
			int hp = Math.round(g.hpPct * 100f);
			String name = g.username != null ? g.username : "?";
			if (host) name = "* " + name;
			text = name + "  ·  " + cls + "  ·  " + hp + "%  ·  D" + g.depth;
		}
		if (!text.equals(lastText)) {
			lastText = text;
			label.text(text);
			if (host) label.hardlight(0xFFD740);
			else label.hardlight(0x88DDFF);
			layout();
		}

		boolean locked = PlayAlongService.isSpectateFollowLocked();
		if (locked != lastLocked) {
			lastLocked = locked;
			btnFollow.icon().alpha(locked ? 1f : 0.45f);
			btnFollow.enable(true);
		}
	}

	public static float preferredHeight() {
		return 20f;
	}
}
