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

import com.badlogic.gdx.Input;
import com.shatteredpixel.shatteredpixeldungeon.Chrome;
import com.shatteredpixel.shatteredpixeldungeon.SPDAction;
import com.shatteredpixel.shatteredpixeldungeon.ShatteredPixelDungeon;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.ui.StyledButton;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndTextInput;
import com.watabou.input.GameAction;
import com.watabou.input.KeyEvent;

/**
 * Compact HUD tag button and hotkey trigger for sending Play Along room text chat.
 */
public class PlayAlongChatButton extends StyledButton {

	private static WndTextInput activeCompose = null;

	public PlayAlongChatButton() {
		super(Chrome.Type.TAG, "CHAT", 6);
		textColor(PlayAlongChat.LOG_COLOR);
		setSize(Math.max(34, reqWidth() + 6), 14);
		visible = false;
	}

	@Override
	public GameAction keyAction() {
		return PlayAlongService.canSendTextChat() ? SPDAction.PLAY_ALONG_CHAT : null;
	}

	@Override
	protected String hoverText() {
		return Messages.get(PlayAlongChatButton.class, "hover");
	}

	@Override
	public void update() {
		boolean show = PlayAlongService.canSendTextChat();
		if (!show && visible) {
			killTooltip();
		}
		visible = show;
		super.update();
	}

	@Override
	protected void onClick() {
		super.onClick();
		openCompose();
	}

	public static void openCompose() {
		if (!PlayAlongService.canSendTextChat() || ShatteredPixelDungeon.scene() == null) {
			return;
		}
		if (activeCompose != null && activeCompose.parent != null) {
			return;
		}
		WndTextInput wnd = new WndTextInput(
				Messages.get(PlayAlongChatButton.class, "title"),
				null,
				"",
				PlayAlongChat.MAX_MESSAGE_LENGTH,
				false,
				Messages.get(PlayAlongChatButton.class, "send"),
				Messages.get(PlayAlongChatButton.class, "cancel")
		) {
			@Override
			public boolean onSignal(KeyEvent event) {
				// Backspace is bound to SPDAction.BACK, so only dismiss on Escape or Android Back.
				if (event.pressed && (event.code == Input.Keys.ESCAPE || event.code == Input.Keys.BACK)) {
					hide();
					return true;
				}
				return true;
			}

			@Override
			public void onSelect(boolean positive, String text) {
				if (positive) {
					PlayAlongService.sendRoomChat(text);
				}
			}

			@Override
			public void destroy() {
				if (activeCompose == this) {
					activeCompose = null;
				}
				super.destroy();
			}
		};
		activeCompose = wnd;
		ShatteredPixelDungeon.scene().addToFront(wnd);
	}
}
