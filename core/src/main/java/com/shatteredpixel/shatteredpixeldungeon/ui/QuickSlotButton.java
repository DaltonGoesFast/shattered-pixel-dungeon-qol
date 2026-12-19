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

package com.shatteredpixel.shatteredpixeldungeon.ui;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.QuickSlot;
import com.shatteredpixel.shatteredpixeldungeon.SPDAction;
import com.shatteredpixel.shatteredpixeldungeon.SPDSettings;
import com.shatteredpixel.shatteredpixeldungeon.Statistics;
import com.shatteredpixel.shatteredpixeldungeon.actors.Actor;
import com.shatteredpixel.shatteredpixeldungeon.actors.Char;
import com.shatteredpixel.shatteredpixeldungeon.items.Item;
import com.shatteredpixel.shatteredpixeldungeon.items.Waterskin;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.scenes.PixelScene;
import com.shatteredpixel.shatteredpixeldungeon.sprites.CharSprite;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndBag;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndKeyBindings;
import com.watabou.input.GameAction;
import com.watabou.noosa.Image;
import com.watabou.utils.BArray;
import com.watabou.utils.PathFinder;

public class QuickSlotButton extends Button {

	/** Which set of 6 slots is visible (0 or 1) when quickslot swapper is off. Ignored while the second quickslot bar is hidden. */
	public static int activeSet = 0;

	/**
	 * When {@link SPDSettings#quickSwapper()} is on: the 12 slots are split into disjoint pages of {@link #pageSize}
	 * (auto: triplets on narrow toolbars, six-slot banks on wide ones; otherwise the fixed quickslot count).
	 */
	public static final int QUICKSWAPPER_PAGE_SIZE = 3;
	public static int pageSize = QuickSlot.SLOTS_PER_SET;
	public static int quickSlotPage = 0;

	/** Slots the toolbar may show. The second bank stays stored in {@link QuickSlot} either way. */
	public static int visibleSlotCount() {
		return SPDSettings.secondQuickslotBar() ? QuickSlot.SIZE : QuickSlot.SLOTS_PER_SET;
	}

	public static int pageCount() {
		return (visibleSlotCount() + pageSize - 1) / pageSize;
	}

	public static void advanceQuickSwapperPage() {
		quickSlotPage = (quickSlotPage + 1) % pageCount();
	}

	private static QuickSlotButton[] instance = new QuickSlotButton[QuickSlot.SLOTS_PER_SET];
	/** Display slot index 0-5; actual storage index is getActualSlot(slotNum). */
	private int slotNum;

	private ItemSlot slot;

	private Image crossB;
	private Image crossM;

	public static int targetingSlot = -1; // actual slot index 0-11 for getItem(targetingSlot)
	public static Char lastTarget = null;

	/** Actual quickslot storage index (0-11) for the given toolbar slot index (0-5). */
	public static int getActualSlot(int displaySlot) {
		if (SPDSettings.quickSwapper()) {
			int page = quickSlotPage % pageCount();
			// hidden buttons past the end of a short last page must still map to a real slot
			return Math.min((displaySlot % pageSize) + page * pageSize, visibleSlotCount() - 1);
		}
		int set = SPDSettings.secondQuickslotBar() ? activeSet : 0;
		return displaySlot + set * QuickSlot.SLOTS_PER_SET;
	}

	public QuickSlotButton( int slotNum ) {
		super();
		this.slotNum = slotNum;
		item( select( slotNum ) );

		instance[slotNum] = this;
	}

	@Override
	public void destroy() {
		super.destroy();

		reset();
	}

	public static void reset() {
		instance = new QuickSlotButton[QuickSlot.SLOTS_PER_SET];
		activeSet = 0;
		quickSlotPage = 0;
		lastTarget = null;
		targetingSlot = -1;
	}
	
	@Override
	protected void createChildren() {
		super.createChildren();
		
		slot = new ItemSlot() {
			{
				showThrownAugment = true;
			}

			@Override
			protected void onClick() {
				if (!Dungeon.hero.isAlive() || !Dungeon.hero.ready){
					return;
				}
				if (targetingSlot == getActualSlot(slotNum) && lastTarget != null) {
					int cell = autoAim(lastTarget, select(slotNum));

					if (cell != -1){
						GameScene.handleCell(cell);
					} else {
						//couldn't auto-aim, just target the position and hope for the best.
						GameScene.handleCell( lastTarget.pos );
					}
				} else {
					Item item = select(slotNum);
					if (Dungeon.hero.belongings.contains(item) && !GameScene.cancel()) {
						GameScene.centerNextWndOnInvPane();
						item.execute(Dungeon.hero);
						if (item.usesTargeting) {
							useTargeting();
						}
					}
				}
			}

			@Override
			protected void onRightClick() {
				QuickSlotButton.this.onLongClick();
			}

			@Override
			protected void onMiddleClick() {
				onClick();
			}

			@Override
			public GameAction keyAction() {
				return QuickSlotButton.this.keyAction();
			}
			@Override
			public GameAction secondaryTooltipAction(){
				return QuickSlotButton.this.secondaryTooltipAction();
			}
			@Override
			protected boolean onLongClick() {
				return QuickSlotButton.this.onLongClick();
			}
			@Override
			protected void onPointerDown() {
				sprite.lightness( 0.7f );
			}
			@Override
			protected void onPointerUp() {
				sprite.resetColor();
			}

			@Override
			protected String hoverText() {
				if (item == null){
					return Messages.titleCase(Messages.get(WndKeyBindings.class, "quickslot_" + (slotNum+1)));
				} else {
					return super.hoverText();
				}
			}
		};
		slot.showExtraInfo( false );
		add( slot );
		
		crossB = Icons.TARGET.get();
		crossB.hardlight(0xFFD400); //slightly golden yellow
		crossB.visible = false;
		add( crossB );
		
		crossM = new Image();
		crossM.copy( crossB );
	}
	
	@Override
	protected void layout() {
		super.layout();
		
		slot.fill( this );
		
		crossB.x = x + (width - crossB.width) / 2;
		crossB.y = y + (height - crossB.height) / 2;
		PixelScene.align(crossB);
	}

	public void alpha( float value ){
		slot.alpha(value);
	}

	@Override
	public void update() {
		super.update();
		if (targetingSlot != -1 && lastTarget != null && lastTarget.sprite != null){
			crossM.point(lastTarget.sprite.center(crossM));
		}
	}

	@Override
	public GameAction keyAction() {
		if (slotNum >= 0 && slotNum < SPDAction.QUICKSLOT_ACTIONS.length)
			return SPDAction.QUICKSLOT_ACTIONS[slotNum];
		return super.keyAction();
	}

	@Override
	public GameAction secondaryTooltipAction() {
		return SPDAction.QUICKSLOT_SELECTOR;
	}

	@Override
	protected String hoverText() {
		if (slot.item == null){
			return Messages.titleCase(Messages.get(WndKeyBindings.class, "quickslot_" + (slotNum+1)));
		} else {
			return super.hoverText();
		}
	}
	
	@Override
	protected void onClick() {
		if (Dungeon.hero.ready && !GameScene.cancel()) {
			GameScene.selectItem(itemSelector);
		}
	}

	@Override
	protected void onRightClick() {
		onClick();
	}

	@Override
	protected void onMiddleClick() {
		onClick();
	}

	@Override
	protected boolean onLongClick() {
		onClick();
		return true;
	}

	private WndBag.ItemSelector itemSelector = new WndBag.ItemSelector() {

		@Override
		public String textPrompt() {
			return Messages.get(QuickSlotButton.class, "select_item");
		}

		@Override
		public boolean itemSelectable(Item item) {
			return item.defaultAction() != null;
		}

		@Override
		public void onSelect(Item item) {
			if (item != null) {
				set( slotNum , item );
			}
		}
	};

	public static int lastVisible = QuickSlot.SLOTS_PER_SET;

	public static void set(Item item){
		for (int i = 0; i < lastVisible; i++) {
			if (select(i) == null || select(i) == item) {
				set(i, item);
				return;
			}
		}
		set(0, item);
	}

	public static void set(int displaySlot, Item item){
		Dungeon.quickslot.setSlot( getActualSlot(displaySlot) , item );
		Item.updateQuickslot();

		//Remember if the player adds the waterskin as one of their first actions.
		if (Statistics.duration + Actor.now() <= 10){
			boolean containsWaterskin = false;
			for (int s = 0; s < QuickSlot.SIZE; s++) {
				if (Dungeon.quickslot.getItem(s) instanceof Waterskin) {
					containsWaterskin = true;
					break;
				}
			}
			if (containsWaterskin) SPDSettings.quickslotWaterskin(true);
		}
	}

	private static Item select(int displaySlot){
		return Dungeon.quickslot.getItem( getActualSlot(displaySlot) );
	}
	
	public void item( Item item ) {
		slot.item( item );
		enableSlot();
	}

	public void enable( boolean value ) {
		active = value;
		if (value) {
			enableSlot();
		} else {
			slot.enable( false );
		}
	}
	
	private void enableSlot() {
		int actual = getActualSlot(slotNum);
		slot.enable(Dungeon.quickslot.isNonePlaceholder( actual )
				&& (!Dungeon.hero.belongings.lostInventory() || Dungeon.quickslot.getItem(actual).keptThroughLostInventory()));
	}

	public void slotMargins( int left, int top, int right, int bottom){
		slot.setMargins(left, top, right, bottom);
	}

	/** Uses targeting for a visible toolbar slot index (0-5). */
	public static void useTargeting(int displaySlot){
		if (displaySlot >= 0 && displaySlot < instance.length && instance[displaySlot] != null) {
			instance[displaySlot].useTargeting();
		}
	}

	/** Uses targeting for a quickslot storage index (0-11), e.g. from {@link QuickSlot#getSlot(Item)}. */
	public static void useTargetingForStorageSlot(int actualSlot){
		if (actualSlot < 0) {
			return;
		}
		for (int i = 0; i < lastVisible && i < instance.length; i++) {
			if (instance[i] != null && getActualSlot(i) == actualSlot) {
				instance[i].useTargeting();
				return;
			}
		}
		beginTargeting(actualSlot, null);
	}

	private void useTargeting() {
		beginTargeting(getActualSlot(slotNum), this);
	}

	private static void beginTargeting(int actualSlot, QuickSlotButton btn) {

		if (lastTarget != null &&
				Actor.chars().contains( lastTarget ) &&
				lastTarget.isAlive() &&
				lastTarget.alignment != Char.Alignment.ALLY &&
				Dungeon.level.heroFOV[lastTarget.pos]) {

			targetingSlot = actualSlot;
			CharSprite sprite = lastTarget.sprite;

			if (sprite.parent != null) {
				Image cross = btn != null ? btn.crossM : anyCrossM();
				if (cross != null) {
					sprite.parent.addToFront(cross);
					cross.point(sprite.center(cross));
				}
			}

			if (btn != null) {
				btn.crossB.point(btn.slot.sprite.center(btn.crossB));
				btn.crossB.visible = true;
			}

		} else {

			lastTarget = null;
			targetingSlot = -1;

		}

	}

	private static Image anyCrossM() {
		for (QuickSlotButton b : instance) {
			if (b != null) {
				return b.crossM;
			}
		}
		return null;
	}

	public static int autoAim(Char target){
		//will use generic projectile logic if no item is specified
		return autoAim(target, new Item());
	}

	//FIXME: this is currently very expensive, should either optimize ballistica or this, or both
	public static int autoAim(Char target, Item item){
		if (Dungeon.hero == null || target == null){
			return -1;
		}

		//first try to directly target
		if (item.targetingPos(Dungeon.hero, target.pos) == target.pos) {
			return target.pos;
		}

		//Otherwise pick nearby tiles to try and 'angle' the shot, auto-aim basically.
		PathFinder.buildDistanceMap( target.pos, BArray.not( new boolean[Dungeon.level.length()], null ), 2 );
		for (int i = 0; i < PathFinder.distance.length; i++) {
			if (PathFinder.distance[i] < Integer.MAX_VALUE
					&& item.targetingPos(Dungeon.hero, i) == target.pos)
				return i;
		}

		//couldn't find a cell, give up.
		return -1;
	}

	public static void refresh() {
		for (int i = 0; i < instance.length; i++) {
			if (instance[i] != null) {
				instance[i].item(select(i));
				instance[i].enable(instance[i].active);
			}
		}
		if (Toolbar.SWAP_INSTANCE != null){
			Toolbar.SWAP_INSTANCE.updateVisuals();
		}
		//Remember if the player removes the waterskin as one of their first actions.
		if (Statistics.duration + Actor.now() <= 10){
			boolean containsWaterskin = false;
			for (int s = 0; s < QuickSlot.SIZE; s++) {
				if (Dungeon.quickslot.getItem(s) instanceof Waterskin) {
					containsWaterskin = true;
					break;
				}
			}
			if (!containsWaterskin) SPDSettings.quickslotWaterskin(false);
		}
	}
	
	public static void target( Char target ) {
		if (target != null
				&& target.alignment != Char.Alignment.ALLY
				&& !Char.hasProp(target, Char.Property.OBJECT)) {
			lastTarget = target;
			
			TargetHealthIndicator.instance.target( target );
			InventoryPane.lastTarget = target;
		}
	}
	
	public static Item getTargetingItem() {
		return targetingSlot != -1 ? Dungeon.quickslot.getItem(targetingSlot) : null;
	}

	public static void cancel() {
		if (targetingSlot != -1) {
			for (QuickSlotButton btn : instance) {
				btn.crossB.visible = false;
				btn.crossM.remove();
				targetingSlot = -1;
			}
		}
	}

	/**
	 * A drag on this slot scrolls the mobile strip. A still tap or long-press still
	 * uses or assigns, including an empty slot, whose click is this button rather
	 * than the item button inside it.
	 */
	public void setScrollPassthrough( boolean on ) {
		super.setScrollPassthrough( on );
		slot.setScrollPassthrough( on );
	}

	/**
	 * Sit this button, then its item button, above the quickslot strip's scroll listener.
	 * The item button stays in front so a filled slot uses or long-presses the item.
	 * An empty slot's item button is disabled, so the assign click lands here.
	 */
	public void prioritizeForScroll() {
		givePointerPriority();
		slot.givePointerPriority();
	}
}
