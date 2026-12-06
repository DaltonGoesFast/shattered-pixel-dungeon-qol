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

/**
 * Pure formatting, sanitization, and rate-limit helpers for Play Along room text chat.
 */
public final class PlayAlongChat {

	public static final int MAX_MESSAGE_LENGTH = 160;
	public static final long COOLDOWN_MS = 2_000L;
	public static final int LOG_COLOR = 0x88DDFF;

	private PlayAlongChat() {}

	/**
	 * Strips control characters, collapses whitespace to single spaces, trims,
	 * and caps the message at {@link #MAX_MESSAGE_LENGTH} characters.
	 */
	public static String sanitizeMessage(String raw) {
		if (raw == null) return "";
		StringBuilder sb = new StringBuilder(Math.min(raw.length(), MAX_MESSAGE_LENGTH * 2));
		boolean prevSpace = true;
		for (int i = 0; i < raw.length(); i++) {
			char c = raw.charAt(i);
			if (c < 0x20 || c == 0x7F || Character.isWhitespace(c)) {
				if (!prevSpace) {
					sb.append(' ');
					prevSpace = true;
				}
			} else {
				sb.append(c);
				prevSpace = false;
			}
		}
		String collapsed = sb.toString().trim();
		if (collapsed.length() > MAX_MESSAGE_LENGTH) {
			collapsed = collapsed.substring(0, MAX_MESSAGE_LENGTH).trim();
		}
		return collapsed;
	}

	/**
	 * Formats a sanitized room chat message for the Game Log.
	 * Returns empty string when the message has no visible text.
	 */
	public static String formatForLog(String username, boolean fromHost, String message) {
		String clean = sanitizeMessage(message);
		if (clean.isEmpty()) return "";
		String name = sanitizeSenderName(username, fromHost);
		return fromHost
				? "[Chat] * " + name + ": " + clean
				: "[Chat] " + name + ": " + clean;
	}

	private static String sanitizeSenderName(String username, boolean fromHost) {
		String fallback = fromHost ? "Host" : "Player";
		if (username == null) return fallback;
		StringBuilder sb = new StringBuilder(username.length());
		for (int i = 0; i < username.length(); i++) {
			char c = username.charAt(i);
			if (c >= 0x20 && c != 0x7F) {
				sb.append(c);
			}
		}
		String trimmed = sb.toString().trim();
		return trimmed.isEmpty() ? fallback : trimmed;
	}

	/**
	 * Returns remaining cooldown in milliseconds, or 0 when sending is allowed.
	 */
	public static long cooldownRemainingMs(long lastSentMs, long nowMs) {
		if (lastSentMs <= 0L || nowMs < lastSentMs) {
			return 0L;
		}
		long elapsed = nowMs - lastSentMs;
		return elapsed >= COOLDOWN_MS ? 0L : (COOLDOWN_MS - elapsed);
	}

	public static boolean allowSend(long lastSentMs, long nowMs) {
		return cooldownRemainingMs(lastSentMs, nowMs) == 0L;
	}

	/** Community and private rooms enable text chat by default; Dalton's stream room does not. */
	public static boolean defaultEnabledForRoom(boolean isStreamRoom) {
		return !isStreamRoom;
	}

	/**
	 * Determines whether the host's current or configured session is Dalton's reserved stream room.
	 * Once a live relay room is open, its actual code takes precedence over saved relay settings.
	 * Direct (non-relay) hosting is never the reserved stream room.
	 */
	public static boolean isStreamRoomForChat(boolean relayHostEnabled, String liveRoomCode, String configuredRelayRoom) {
		if (liveRoomCode != null && !liveRoomCode.trim().isEmpty()) {
			return PlayAlongProtocol.isReservedRoom(liveRoomCode.trim());
		}
		if (!relayHostEnabled) {
			return false;
		}
		return PlayAlongProtocol.isReservedRoom(configuredRelayRoom);
	}
}
