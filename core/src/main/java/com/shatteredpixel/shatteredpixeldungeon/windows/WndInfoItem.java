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

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.ShatteredPixelDungeon;
import com.shatteredpixel.shatteredpixeldungeon.items.Heap;
import com.shatteredpixel.shatteredpixeldungeon.items.Item;
import com.shatteredpixel.shatteredpixeldungeon.items.potions.Potion;
import com.shatteredpixel.shatteredpixeldungeon.items.rings.Ring;
import com.shatteredpixel.shatteredpixeldungeon.items.scrolls.Scroll;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.scenes.PixelScene;
import com.shatteredpixel.shatteredpixeldungeon.ui.ItemJournalButton;
import com.shatteredpixel.shatteredpixeldungeon.utils.StreamingUI;
import com.shatteredpixel.shatteredpixeldungeon.ui.ItemSlot;
import com.shatteredpixel.shatteredpixeldungeon.ui.RenderedTextBlock;
import com.shatteredpixel.shatteredpixeldungeon.ui.Window;

public class WndInfoItem extends Window {

	public Item item;

	private static final float GAP	= 2;

	private static final int WIDTH_MIN = 120;
	private static final int WIDTH_MAX = 220;

	//only one WndInfoItem can appear at a time
	private static WndInfoItem INSTANCE;

	/** Used by streaming/overlay to detect if an item inspect/use window is open. */
	public static boolean isOpen() {
		return INSTANCE != null && INSTANCE.parent != null;
	}

	/** Active window for layout streaming; game thread only. */
	public static WndInfoItem activeInstance() {
		return INSTANCE;
	}

	/** Top edge of the popup chrome in UI/screen pixels (game thread only). */
	public int streamTop() {
		if (camera == null) return 0;
		return (int) Math.floor(camera.y / camera.zoom + camera.scroll.y);
	}

	/** Bottom edge of the popup chrome in UI/screen pixels (game thread only). */
	public int streamBottom() {
		if (camera == null) return 0;
		return (int) Math.ceil(streamTop() + camera.screenHeight() / camera.zoom);
	}

	public WndInfoItem( Heap heap ) {

		super();

		replaceInstance();
		INSTANCE = this;
		StreamingUI.notifyUIState();

		if (heap.type == Heap.Type.HEAP) {
			fillFields( heap.peek() );

		} else {
			fillFields( heap );

		}
	}
	
	public WndInfoItem( Item item ) {
		super();

		replaceInstance();
		INSTANCE = this;
		StreamingUI.notifyUIState();
		
		fillFields( item );
	}

	/** Hide prior popup without sending a streaming "closed" event (new window follows immediately). */
	private static void replaceInstance() {
		if ( INSTANCE != null ) {
			WndInfoItem old = INSTANCE;
			INSTANCE = null;
			old.hide();
		}
	}

	@Override
	public void offset( int xOffset, int yOffset ) {
		super.offset( xOffset, yOffset );
		if ( INSTANCE == this ) {
			StreamingUI.notifyItemInfoLayout();
		}
	}

	@Override
	public void hide() {
		if ( INSTANCE == this ) {
			INSTANCE = null;
			StreamingUI.notifyItemInfoLayout();
			StreamingUI.notifyUIState();
		}
		super.hide();
	}

	private void fillFields(Heap heap ) {
		
		IconTitle titlebar = new IconTitle( heap );
		titlebar.color( TITLE_COLOR );
		
		RenderedTextBlock txtInfo = PixelScene.renderTextBlock( heap.info(), 6 );

		layoutFields(titlebar, txtInfo);
	}
	
	private void fillFields( Item item ) {

		this.item = item;

		int color = TITLE_COLOR;
		if (item.levelKnown && item.level() > 0) {
			color = ItemSlot.UPGRADED;
		} else if (item.levelKnown && item.level() < 0) {
			color = ItemSlot.DEGRADED;
		}

		IconTitle titlebar = new IconTitle( item );
		titlebar.color( color );
		
		RenderedTextBlock txtInfo = PixelScene.renderTextBlock( item.info(), 6 );
		
		layoutFields(titlebar, txtInfo);
	}

	private void layoutFields(IconTitle title, RenderedTextBlock info){
		int width = WIDTH_MIN;

		info.maxWidth(width);

		//window can go out of the screen on landscape, so widen it as appropriate
		while (PixelScene.landscape()
				&& info.height() > 100
				&& width < WIDTH_MAX){
			width += 20;
			info.maxWidth(width);
		}

		if (ShatteredPixelDungeon.scene() instanceof GameScene &&
				(Dungeon.hero.belongings.contains(item)
						|| (item instanceof Potion && !((Potion) item).isAnonymouse())
						|| (item instanceof Scroll && !((Scroll) item).isAnonymouse())
						|| (item instanceof Ring && !((Ring) item).isAnonymouse()))){
			ItemJournalButton journalBtn = new ItemJournalButton(item, this);
			journalBtn.setPos(width-journalBtn.width(), 0);
			add(journalBtn);

			title.setRect( 0, 0, width-journalBtn.width(), 0 );
		} else {
			title.setRect( 0, 0, width, 0 );
		}
		add( title );

		info.setPos(title.left(), title.bottom() + GAP);
		add( info );

		resize( width, (int)(info.bottom() + 2) );
		StreamingUI.notifyItemInfoLayout();
	}
}
