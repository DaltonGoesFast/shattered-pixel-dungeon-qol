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

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.levels.Level;
import com.shatteredpixel.shatteredpixeldungeon.levels.Terrain;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.VisionState;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.WireMessage;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.watabou.noosa.Game;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;

/**
 * Packs and applies Play Along Spirit Cam vision masks.
 * Visited/mapped travel as base64 bitfields; current sight as cell indices.
 */
public final class PlayAlongVision {

	public static final String HOST_USER_ID = "host";

	private PlayAlongVision() {}

	public static String packBits(boolean[] arr) {
		if (arr == null || arr.length == 0) return "";
		byte[] bytes = new byte[(arr.length + 7) / 8];
		for (int i = 0; i < arr.length; i++) {
			if (arr[i]) {
				bytes[i >>> 3] |= (byte) (1 << (i & 7));
			}
		}
		return Base64.getEncoder().withoutPadding().encodeToString(bytes);
	}

	public static boolean[] unpackBits(String b64, int length) {
		boolean[] out = new boolean[Math.max(0, length)];
		if (b64 == null || b64.isEmpty() || length <= 0) return out;
		byte[] bytes;
		try {
			bytes = Base64.getDecoder().decode(b64);
		} catch (IllegalArgumentException e) {
			return out;
		}
		int max = Math.min(length, bytes.length * 8);
		for (int i = 0; i < max; i++) {
			out[i] = ((bytes[i >>> 3] >> (i & 7)) & 1) != 0;
		}
		return out;
	}

	public static int[] collectTrue(boolean[] arr) {
		if (arr == null) return new int[0];
		List<Integer> cells = new ArrayList<>();
		for (int i = 0; i < arr.length; i++) {
			if (arr[i]) cells.add(i);
		}
		int[] out = new int[cells.size()];
		for (int i = 0; i < cells.size(); i++) out[i] = cells.get(i);
		return out;
	}

	public static VisionState captureFromLevel(String userId, Level level) {
		VisionState vs = new VisionState();
		vs.userId = userId == null ? "" : userId;
		if (level == null) return vs;
		vs.depth = Dungeon.depth;
		vs.branch = Dungeon.branch;
		vs.length = level.length();
		vs.visitedBits = packBits(level.visited);
		vs.mappedBits = packBits(level.mapped);
		vs.fov = collectTrue(level.heroFOV);
		vs.seq = System.currentTimeMillis();
		return vs;
	}

	public static WireMessage buildVisionStateMessage(VisionState vs) {
		WireMessage msg = new WireMessage();
		msg.type = "vision_state";
		msg.vision = vs;
		return msg;
	}

	public static WireMessage buildVisionChunk(String userId, Level level, boolean reset) {
		WireMessage msg = new WireMessage();
		msg.type = "vision_chunk";
		msg.userId = userId;
		msg.visionReset = reset;
		if (level == null) return msg;
		msg.depth = Dungeon.depth;
		msg.branch = Dungeon.branch;
		msg.length = level.length();
		msg.visitedBits = packBits(level.visited);
		msg.mappedBits = packBits(level.mapped);
		msg.fov = collectTrue(level.heroFOV);
		return msg;
	}

	/** Shrink FOV then drop mapped, then visited, until the JSON fits the player packet cap. */
	public static String fitVisionChunkJson(WireMessage msg) {
		if (msg == null) return null;
		String json = PlayAlongProtocol.GSON.toJson(msg);
		if (json.length() <= PlayAlongProtocol.MAX_PACKET_LENGTH) return json;
		if (msg.fov != null && msg.fov.length > 64) {
			msg.fov = Arrays.copyOf(msg.fov, 64);
			json = PlayAlongProtocol.GSON.toJson(msg);
			if (json.length() <= PlayAlongProtocol.MAX_PACKET_LENGTH) return json;
		}
		msg.fov = new int[0];
		json = PlayAlongProtocol.GSON.toJson(msg);
		if (json.length() <= PlayAlongProtocol.MAX_PACKET_LENGTH) return json;
		msg.mappedBits = "";
		json = PlayAlongProtocol.GSON.toJson(msg);
		if (json.length() <= PlayAlongProtocol.MAX_PACKET_LENGTH) return json;
		msg.visitedBits = "";
		json = PlayAlongProtocol.GSON.toJson(msg);
		if (json.length() <= PlayAlongProtocol.MAX_PACKET_LENGTH) return json;
		return null;
	}

	public static String fitVisionStateJson(WireMessage msg) {
		if (msg == null || msg.vision == null) return null;
		VisionState vs = msg.vision;
		String json = PlayAlongProtocol.GSON.toJson(msg);
		if (json.length() <= PlayAlongProtocol.MAX_HOST_FRAME_CHARS) return json;
		if (vs.fov != null && vs.fov.length > 128) {
			vs.fov = Arrays.copyOf(vs.fov, 128);
			json = PlayAlongProtocol.GSON.toJson(msg);
			if (json.length() <= PlayAlongProtocol.MAX_HOST_FRAME_CHARS) return json;
		}
		vs.fov = new int[0];
		json = PlayAlongProtocol.GSON.toJson(msg);
		if (json.length() <= PlayAlongProtocol.MAX_HOST_FRAME_CHARS) return json;
		return null;
	}

	public static void applyVisionState(VisionState vs) {
		if (vs == null || Dungeon.level == null) return;
		if (vs.length > 0 && vs.length != Dungeon.level.length()) return;
		if (vs.depth > 0 && (vs.depth != Dungeon.depth || vs.branch != Dungeon.branch)) return;

		Level level = Dungeon.level;
		int len = level.length();

		boolean[] visited = unpackBits(vs.visitedBits, len);
		boolean[] mapped = unpackBits(vs.mappedBits, len);
		boolean[] fov = new boolean[len];
		if (vs.fov != null) {
			for (int cell : vs.fov) {
				if (cell >= 0 && cell < len) fov[cell] = true;
			}
		}

		System.arraycopy(visited, 0, level.visited, 0, len);
		System.arraycopy(mapped, 0, level.mapped, 0, len);
		System.arraycopy(fov, 0, level.heroFOV, 0, len);

		discoverSeenSecrets(level, visited, mapped, fov);

		if (Game.scene() instanceof GameScene) {
			GameScene.updateFog();
		}
		// Keep a live cone around the ghost even after a full remote snapshot.
		Dungeon.observe();
	}

	private static void discoverSeenSecrets(Level level, boolean[] visited, boolean[] mapped, boolean[] fov) {
		int[] map = level.map;
		for (int i = 0; i < level.length(); i++) {
			if (!visited[i] && !mapped[i] && !fov[i]) continue;
			int terr = map[i];
			if ((Terrain.flags[terr] & Terrain.SECRET) != 0) {
				level.discover(i);
				if (Game.scene() instanceof GameScene) {
					GameScene.discoverTile(i, terr);
				}
			}
		}
		if (level.heaps != null) {
			for (com.shatteredpixel.shatteredpixeldungeon.items.Heap h : level.heaps.valueList()) {
				if (h != null && h.pos >= 0 && h.pos < level.length()
						&& (visited[h.pos] || mapped[h.pos] || fov[h.pos])) {
					h.seen = true;
				}
			}
		}
	}

	/** Merge an inbound vision_chunk into a mutable cache held by the host. */
	public static void mergeChunkIntoCache(VisionCache cache, WireMessage msg) {
		if (cache == null || msg == null) return;
		int length = msg.length > 0 ? msg.length : cache.length;
		if (length <= 0) return;

		if (msg.visionReset || cache.length != length
				|| cache.depth != msg.depth || cache.branch != msg.branch) {
			cache.reset(msg.depth, msg.branch, length);
		}

		if (msg.visitedBits != null && !msg.visitedBits.isEmpty()) {
			boolean[] visited = unpackBits(msg.visitedBits, length);
			System.arraycopy(visited, 0, cache.visited, 0, length);
		}
		if (msg.mappedBits != null && !msg.mappedBits.isEmpty()) {
			boolean[] mapped = unpackBits(msg.mappedBits, length);
			System.arraycopy(mapped, 0, cache.mapped, 0, length);
		}
		if (msg.fov != null) {
			Arrays.fill(cache.fov, false);
			for (int cell : msg.fov) {
				if (cell >= 0 && cell < length) cache.fov[cell] = true;
			}
		}
		cache.seq = System.currentTimeMillis();
		cache.dirty = true;
	}

	public static VisionState toVisionState(String userId, VisionCache cache) {
		VisionState vs = new VisionState();
		vs.userId = userId == null ? "" : userId;
		if (cache == null || cache.length <= 0) return vs;
		vs.depth = cache.depth;
		vs.branch = cache.branch;
		vs.length = cache.length;
		vs.visitedBits = packBits(cache.visited);
		vs.mappedBits = packBits(cache.mapped);
		vs.fov = collectTrue(cache.fov);
		vs.seq = cache.seq;
		return vs;
	}

	public static final class VisionCache {
		public int depth;
		public int branch;
		public int length;
		public boolean[] visited = new boolean[0];
		public boolean[] mapped = new boolean[0];
		public boolean[] fov = new boolean[0];
		public long seq;
		public boolean dirty;

		public void reset(int depth, int branch, int length) {
			this.depth = depth;
			this.branch = branch;
			this.length = Math.max(0, length);
			this.visited = new boolean[this.length];
			this.mapped = new boolean[this.length];
			this.fov = new boolean[this.length];
			this.seq = System.currentTimeMillis();
			this.dirty = true;
		}

		public void copyFromLevel(Level level) {
			if (level == null) return;
			reset(Dungeon.depth, Dungeon.branch, level.length());
			System.arraycopy(level.visited, 0, visited, 0, length);
			System.arraycopy(level.mapped, 0, mapped, 0, length);
			System.arraycopy(level.heroFOV, 0, fov, 0, length);
			seq = System.currentTimeMillis();
			dirty = true;
		}
	}
}
