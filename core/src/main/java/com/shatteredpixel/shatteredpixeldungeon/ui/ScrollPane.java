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

import com.shatteredpixel.shatteredpixeldungeon.SPDAction;
import com.shatteredpixel.shatteredpixeldungeon.scenes.PixelScene;
import com.watabou.input.GameAction;
import com.watabou.input.KeyBindings;
import com.watabou.input.KeyEvent;
import com.watabou.input.PointerEvent;
import com.watabou.input.ScrollEvent;
import com.watabou.noosa.Camera;
import com.watabou.noosa.ColorBlock;
import com.watabou.noosa.Game;
import com.watabou.noosa.ScrollArea;
import com.watabou.noosa.ui.Component;
import com.watabou.utils.GameMath;
import com.watabou.utils.Point;
import com.watabou.utils.PointF;
import com.watabou.utils.Signal;

public class ScrollPane extends Component {

	protected static final int THUMB_COLOR		= 0xFF7b8073;
	protected static final float THUMB_ALPHA	= 0.5f;

	protected PointerController controller;
	protected Signal.Listener<KeyEvent> keyListener;
	protected Component content;
	protected ColorBlock thumb;

	private float keyScroll = 0;

	public ScrollPane( Component content ) {
		super();

		this.content = content;
		addToBack( content );

		width = content.width();
		height = content.height();

		content.camera = new Camera( 0, 0, 1, 1, PixelScene.defaultZoom );
		Camera.add( content.camera );

		KeyEvent.addKeyListener(keyListener = new Signal.Listener<KeyEvent>() {
			@Override
			public boolean onSignal(KeyEvent keyEvent) {
				if (!captureZoomKeys()) return false;
				GameAction action = KeyBindings.getActionForKey(keyEvent);
				if (action == SPDAction.ZOOM_IN){
					if (keyEvent.pressed){
						keyScroll += 1;
					} else {
						keyScroll -= 1;
					}
					keyScroll = GameMath.gate(-1f, keyScroll, +1f);
					return true;
				} else if (action == SPDAction.ZOOM_OUT){
					if (keyEvent.pressed){
						keyScroll -= 1;
					} else {
						keyScroll += 1;
					}
					keyScroll = GameMath.gate(-1f, keyScroll, +1f);
					return true;
				}
				return false;
			}
		});
	}

	@Override
	public void destroy() {
		super.destroy();
		Camera.remove( content.camera );
		KeyEvent.removeKeyListener(keyListener);
	}

	public void scrollTo( float x, float y ) {
		content.camera.scroll.set( x, y );
		clampCameraScroll();
	}

	/** Finger movement in screen pixels. Positive dx moves the content with the pointer. */
	public void scrollBy( float screenDx, float screenDy ) {
		Camera c = content.camera;
		if (c == null || c.zoom == 0) return;
		c.scroll.x -= screenDx / c.zoom;
		c.scroll.y -= screenDy / c.zoom;
		clampCameraScroll();
	}

	/** Zoom keys scroll a pane that has them. HUD strips override this and return false. */
	protected boolean captureZoomKeys() {
		return true;
	}

	/** Mouse-wheel scrolls vertically unless a strip overrides this. */
	protected boolean scrollOnWheelX() {
		return false;
	}

	public Camera contentCamera() {
		return content.camera;
	}

	public boolean canScrollVertically() {
		return content.height() > height + 1f;
	}

	public void scrollToVisible(float itemTop, float itemBottom, float padding) {
		Camera c = content.camera;
		if (c == null) return;
		float viewTop = c.scroll.y;
		float viewBottom = viewTop + height;
		if (itemTop - padding < viewTop) {
			scrollTo(c.scroll.x, itemTop - padding);
		} else if (itemBottom + padding > viewBottom) {
			scrollTo(c.scroll.x, itemBottom + padding - height);
		}
	}

	public void scrollByContent(float dy) {
		Camera c = content.camera;
		if (c == null) return;
		scrollTo(c.scroll.x, c.scroll.y + dy);
	}

	private void clampCameraScroll() {
		Camera c = content.camera;
		float maxX = content.width() - width;
		float maxY = content.height() - height;
		if (maxX < 0) maxX = 0;
		if (maxY < 0) maxY = 0;
		c.scroll.x = GameMath.gate(0, c.scroll.x, maxX);
		c.scroll.y = GameMath.gate(0, c.scroll.y, maxY);
		if (thumb != null && content.height() > 0) {
			thumb.y = y + height * c.scroll.y / content.height();
		}
	}

	@Override
	public synchronized void update() {
		super.update();
		if (keyScroll != 0){
			scrollTo(content.camera.scroll.x, content.camera.scroll.y + (keyScroll * 150 * Game.elapsed));
		}
	}

	@Override
	protected void createChildren() {
		controller = new PointerController();
		add( controller );

		thumb = new ColorBlock( 1, 1, THUMB_COLOR );
		thumb.am = THUMB_ALPHA;
		add( thumb );
	}

	@Override
	protected void layout() {

		content.setPos( 0, 0 );
		controller.x = x;
		controller.y = y;
		controller.width = width;
		controller.height = height;

		Point p = camera().cameraToScreen( x, y );
		Camera cs = content.camera;
		cs.x = p.x;
		cs.y = p.y;
		cs.resize( (int)width, (int)height );

		thumb.visible = height < content.height();
		if (thumb.visible) {
			thumb.scale.set( 2, height * height / content.height() );
			thumb.x = right() - thumb.width();
			thumb.y = y + height * content.camera.scroll.y / content.height();
		}
	}

	public Component content() {
		return content;
	}

	//TODO might be nice to have pointer down and up here too!
	// this would allow sub-elements to behave more like real buttons
	public void onClick( float x, float y ) {
	}

	public class PointerController extends ScrollArea {

		private float dragThreshold;

		public PointerController() {
			super( 0, 0, 0, 0 );
			dragThreshold = PixelScene.defaultZoom * 8;
		}
		
		@Override
		protected void onScroll(ScrollEvent event) {
			PointF newPt = new PointF(lastPos);
			float delta = event.amount * content.camera.zoom * 10;
			if (scrollOnWheelX()) {
				newPt.x -= delta;
			} else {
				newPt.y -= delta;
			}
			scroll(newPt);
			dragging = false;
		}

		@Override
		protected void onPointerUp( PointerEvent event ) {
			if (event == curEvent && dragging) {
				dragging = false;
				thumb.am = THUMB_ALPHA;
				curEvent = null; //cancel here so onClick is skipped
			}
		}

		@Override
		protected void onClick(PointerEvent event) {
			PointF p = content.camera.screenToCamera((int) event.current.x, (int) event.current.y);
			ScrollPane.this.onClick(p.x, p.y);
		}

		private boolean dragging = false;
		private PointF lastPos = new PointF();

		@Override
		protected void onDrag( PointerEvent event ) {
			if (dragging) {

				scroll(event.current);

			} else if (PointF.distance( event.current, event.start ) > dragThreshold) {

				dragging = true;
				lastPos.set( event.current );
				thumb.am = 1;

			}
		}
		
		private void scroll( PointF current ){
			
			Camera c = content.camera;
			
			c.shift( PointF.diff( lastPos, current ).invScale( c.zoom ) );
			clampCameraScroll();
			
			lastPos.set( current );
			
		}
		
	}
}
