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

import com.badlogic.gdx.Preferences;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.shatteredpixel.shatteredpixeldungeon.SPDSettings;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class PlayAlongConfigTest {

	private MapPrefs prefs;

	@Before
	public void setUp() {
		PlayAlongConfig.ignoreRuntimeFilesForTest = true;
		prefs = new MapPrefs();
		SPDSettings.set(prefs);
	}

	@After
	public void tearDown() {
		PlayAlongService.activateStreamHostTarget();
		SPDSettings.set(null);
		PlayAlongConfig.ignoreRuntimeFilesForTest = false;
	}

	@Test
	public void publicDefaultsAllowViewerOutOfTheBoxConnection() {
		assertEquals("wss://playalong.playpd.net",
				PlayAlongConfig.resolveRelayUrl("", k -> null, Collections.emptyMap(), null));
		assertEquals("dalton",
				PlayAlongConfig.resolveDefaultRoom("", k -> null, Collections.emptyMap(), null));
		assertEquals("",
				PlayAlongConfig.resolveRelayToken("", k -> null, Collections.emptyMap(), null));
		assertEquals("127.0.0.1:5005",
				PlayAlongConfig.resolveDirectAddress("", k -> null, Collections.emptyMap(), null));
		assertEquals("Host",
				PlayAlongConfig.resolveHostName("", k -> null, Collections.emptyMap(), null));
		assertEquals("http://127.0.0.1:5000",
				PlayAlongConfig.resolveHubUrl(k -> null, Collections.emptyMap(), null));
	}

	@Test
	public void precedenceFollowsSettingEnvSecretsConfigDefault() {
		Map<String, String> env = new HashMap<>();
		env.put("PLAY_ALONG_RELAY_URL", "wss://env-relay.example.com/");
		env.put("PLAY_ALONG_RESERVED_ROOM", "envroom");
		env.put("PLAY_ALONG_TOKEN", "env-token");
		env.put("PLAY_ALONG_ADDRESS", "env.example.com:5006");

		Map<String, String> secrets = new HashMap<>();
		secrets.put("PLAY_ALONG_RELAY_URL", "ws://secrets.example.com:8765");
		secrets.put("PLAY_ALONG_RESERVED_ROOM", "secretsroom");
		secrets.put("PLAY_ALONG_TOKEN", "secrets-token");

		JsonObject cfg = JsonParser.parseString(
				"{\"play_along_relay_url\":\"ws://cfg:8765\",\"play_along_default_room\":\"cfgroom\","
						+ "\"play_along_address\":\"cfg:5005\",\"host\":\"127.0.0.1\",\"port\":5050}"
		).getAsJsonObject();

		// Saved settings override env/secrets/config
		assertEquals("wss://saved.example.com",
				PlayAlongConfig.resolveRelayUrl("wss://saved.example.com/", env::get, secrets, cfg));
		assertEquals("savedroom",
				PlayAlongConfig.resolveDefaultRoom("SavedRoom", env::get, secrets, cfg));
		assertEquals("saved-token",
				PlayAlongConfig.resolveRelayToken("saved-token", env::get, secrets, cfg));

		// Env overrides secrets/config
		assertEquals("wss://env-relay.example.com",
				PlayAlongConfig.resolveRelayUrl("", env::get, secrets, cfg));
		assertEquals("envroom",
				PlayAlongConfig.resolveDefaultRoom("", env::get, secrets, cfg));
		assertEquals("env-token",
				PlayAlongConfig.resolveRelayToken("", env::get, secrets, cfg));
		assertEquals("env.example.com:5006",
				PlayAlongConfig.resolveDirectAddress("", env::get, secrets, cfg));

		// Secrets override config
		assertEquals("ws://secrets.example.com:8765",
				PlayAlongConfig.resolveRelayUrl("", k -> null, secrets, cfg));
		assertEquals("secretsroom",
				PlayAlongConfig.resolveDefaultRoom("", k -> null, secrets, cfg));
		assertEquals("secrets-token",
				PlayAlongConfig.resolveRelayToken("", k -> null, secrets, cfg));

		// Config overrides defaults
		assertEquals("ws://cfg:8765",
				PlayAlongConfig.resolveRelayUrl("", k -> null, Collections.emptyMap(), cfg));
		assertEquals("cfgroom",
				PlayAlongConfig.resolveDefaultRoom("", k -> null, Collections.emptyMap(), cfg));
		assertEquals("cfg:5005",
				PlayAlongConfig.resolveDirectAddress("", k -> null, Collections.emptyMap(), cfg));
		assertEquals("http://127.0.0.1:5050",
				PlayAlongConfig.resolveHubUrl(k -> null, Collections.emptyMap(), cfg));
	}

	@Test
	public void hostAndPortEnvBuildRelayUrlWhenFullUrlOmitted() {
		Map<String, String> env = new HashMap<>();
		env.put("PLAY_ALONG_HOST", "10.0.0.5");
		env.put("PLAY_ALONG_PORT", "9001");
		assertEquals("ws://10.0.0.5:9001",
				PlayAlongConfig.resolveRelayUrl("", env::get, Collections.emptyMap(), null));
	}

	@Test
	public void parseEnvTextStripsQuotesCommentsAndExport() {
		Map<String, String> parsed = PlayAlongConfig.parseEnvText(Arrays.asList(
				"# comment",
				"PLAY_ALONG_TOKEN=\"secret-123\"",
				"export PLAY_ALONG_RESERVED_ROOM='stream_one'",
				"EMPTY_VAL=",
				"BADLINE"
		));
		assertEquals("secret-123", parsed.get("PLAY_ALONG_TOKEN"));
		assertEquals("stream_one", parsed.get("PLAY_ALONG_RESERVED_ROOM"));
		assertEquals("", parsed.get("EMPTY_VAL"));
		assertFalse(parsed.containsKey("BADLINE"));
	}

	@Test
	public void spdSettingsAndProtocolRespectConfiguredRoomRelayAndToken() {
		assertEquals("wss://playalong.playpd.net", SPDSettings.playAlongRelayUrl());
		assertEquals("dalton", SPDSettings.playAlongDefaultRoom());
		assertEquals("wss://playalong.playpd.net/join/dalton", PlayAlongProtocol.defaultStreamJoinAddress());
		assertTrue(PlayAlongProtocol.isReservedRoom("dalton"));
		assertFalse(PlayAlongProtocol.isPublicRoomName("dalton"));

		SPDSettings.playAlongRelayUrl("wss://relay.example.org/");
		SPDSettings.playAlongDefaultRoom("custom_live");
		SPDSettings.playAlongRelayToken("tok-abc");

		assertEquals("wss://relay.example.org", PlayAlongProtocol.relayBase());
		assertEquals("https://relay.example.org/rooms", PlayAlongProtocol.relayRoomsUrl());
		assertEquals("wss://relay.example.org/join/custom_live", PlayAlongProtocol.defaultStreamJoinAddress());
		assertTrue(PlayAlongProtocol.isReservedRoom("custom_live"));
		assertFalse(PlayAlongProtocol.isReservedRoom("dalton"));
		assertFalse(PlayAlongProtocol.isPublicRoomName("custom_live"));
		assertEquals("custom_live", SPDSettings.playAlongRelayHostRoomOrNull());
		assertEquals("custom_live", PlayAlongProtocol.parseJoinInput("wss://relay.example.org/join/custom_live"));

		// Direct address setting overrides default and clears when reset to empty
		SPDSettings.playAlongAddress("play.example.com:5006");
		assertEquals("play.example.com:5006", SPDSettings.playAlongAddress());
		SPDSettings.playAlongAddress("");
		assertEquals("127.0.0.1:5005", SPDSettings.playAlongAddress());

		// Clearing token falls back to private room code when public room name is unset
		SPDSettings.playAlongRelayToken("");
		assertNull(SPDSettings.playAlongRelayHostRoomOrNull());
	}

	@Test
	public void lookalikePublicLobbySlugsRequireSecretAndNeverAllowExactReservedOrBlocked() {
		assertEquals("dalton", SPDSettings.playAlongDefaultRoom());

		assertFalse(PlayAlongProtocol.isReservedRoomLookalike("dalton"));
		assertFalse(PlayAlongProtocol.isReservedRoomLookalike("admin"));
		assertFalse(PlayAlongProtocol.isReservedRoomLookalike("official"));
		assertTrue(PlayAlongProtocol.isReservedRoomLookalike("dalton_lobby"));
		assertTrue(PlayAlongProtocol.isReservedRoomLookalike("dalton2"));
		assertFalse(PlayAlongProtocol.isReservedRoomLookalike("freddy"));

		assertFalse(PlayAlongProtocol.isAllowedPublicLobbyName("dalton", true));
		assertFalse(PlayAlongProtocol.isAllowedPublicLobbyName("dalton", false));
		assertFalse(PlayAlongProtocol.isAllowedPublicLobbyName("admin", true));
		assertFalse(PlayAlongProtocol.isAllowedPublicLobbyName("official", true));
		assertFalse(PlayAlongProtocol.isAllowedPublicLobbyName("dalton_lobby", false));
		assertTrue(PlayAlongProtocol.isAllowedPublicLobbyName("dalton_lobby", true));
		assertTrue(PlayAlongProtocol.isAllowedPublicLobbyName("dalton2", true));
		assertTrue(PlayAlongProtocol.isAllowedPublicLobbyName("freddy", false));
	}

	@Test
	public void votingLobbyTargetsDoNotOverwriteStreamRoomSettingAndSupportPrivateCodesWithToken() {
		SPDSettings.playAlongRelayToken("secret-dalton-key");
		assertEquals("dalton", SPDSettings.playAlongRelayHostRoomOrNull());
		assertEquals("dalton", PlayAlongService.activeRelayHostRoomOrNull());

		// Private voting lobby must use a random private code even when token is configured,
		// and must leave the Character Selection stream room ('dalton') intact.
		assertTrue(PlayAlongService.configureLobbyHostTarget(true, null));
		assertTrue(PlayAlongService.isLobbyHostTargetActive());
		assertNull(PlayAlongService.activeRelayHostRoomOrNull());
		assertFalse(PlayAlongService.activeRelayPublicNameMissingSecret());
		assertEquals("dalton", SPDSettings.playAlongRelayHostRoomOrNull());
		assertEquals("", SPDSettings.playAlongRelayRoomName());

		// Public voting lobby with a dalton_* slug works with token, saves to lobby room pref,
		// and leaves SPDSettings.playAlongRelayHostRoomOrNull() untouched.
		assertTrue(PlayAlongService.configureLobbyHostTarget(false, "dalton_lobby"));
		assertTrue(PlayAlongService.isLobbyHostTargetActive());
		assertEquals("dalton_lobby", PlayAlongService.activeRelayHostRoomOrNull());
		assertEquals("dalton_lobby", SPDSettings.playAlongLobbyRoomName());
		assertEquals("dalton", SPDSettings.playAlongRelayHostRoomOrNull());

		// Attempting to claim exact 'dalton' or generic 'admin' for a voting lobby is rejected.
		assertFalse(PlayAlongService.configureLobbyHostTarget(false, "dalton"));
		assertFalse(PlayAlongService.configureLobbyHostTarget(false, "admin"));

		// Returning to Character Selection restores 'dalton'.
		PlayAlongService.activateStreamHostTarget();
		assertFalse(PlayAlongService.isLobbyHostTargetActive());
		assertEquals("dalton", PlayAlongService.activeRelayHostRoomOrNull());

		// Display name Dalton stays valid when configured in any lobby.
		SPDSettings.playAlongUsername("Dalton");
		assertEquals("Dalton", PlayAlongService.hostDisplayNameForSession());
	}

	private static final class MapPrefs implements Preferences {
		private final Map<String, Object> data = new HashMap<>();

		@Override public Preferences putBoolean(String key, boolean val) { data.put(key, val); return this; }
		@Override public Preferences putInteger(String key, int val) { data.put(key, val); return this; }
		@Override public Preferences putLong(String key, long val) { data.put(key, val); return this; }
		@Override public Preferences putFloat(String key, float val) { data.put(key, val); return this; }
		@Override public Preferences putString(String key, String val) { data.put(key, val); return this; }
		@Override public Preferences put(Map<String, ?> vals) { data.putAll(vals); return this; }
		@Override public boolean getBoolean(String key) { return getBoolean(key, false); }
		@Override public int getInteger(String key) { return getInteger(key, 0); }
		@Override public long getLong(String key) { return getLong(key, 0L); }
		@Override public float getFloat(String key) { return getFloat(key, 0f); }
		@Override public String getString(String key) { return getString(key, ""); }
		@Override public boolean getBoolean(String key, boolean defValue) {
			Object v = data.get(key);
			return v instanceof Boolean ? (Boolean) v : defValue;
		}
		@Override public int getInteger(String key, int defValue) {
			Object v = data.get(key);
			return v instanceof Number ? ((Number) v).intValue() : defValue;
		}
		@Override public long getLong(String key, long defValue) {
			Object v = data.get(key);
			return v instanceof Number ? ((Number) v).longValue() : defValue;
		}
		@Override public float getFloat(String key, float defValue) {
			Object v = data.get(key);
			return v instanceof Number ? ((Number) v).floatValue() : defValue;
		}
		@Override public String getString(String key, String defValue) {
			Object v = data.get(key);
			return v instanceof String ? (String) v : defValue;
		}
		@Override public Map<String, ?> get() { return Collections.unmodifiableMap(data); }
		@Override public boolean contains(String key) { return data.containsKey(key); }
		@Override public void clear() { data.clear(); }
		@Override public void remove(String key) { data.remove(key); }
		@Override public void flush() {}
	}
}
