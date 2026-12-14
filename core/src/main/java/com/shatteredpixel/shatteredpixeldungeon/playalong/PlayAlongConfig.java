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

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * Resolves Play Along configuration (relay URL, default room, auth token, direct address,
 * and Hub URL) from SPDSettings, environment variables, and repo-relative runtime config
 * ({@code runtime/data/secrets.env} and {@code runtime/data/config.json}) with neutral defaults.
 */
public final class PlayAlongConfig {

	public static final String DEFAULT_RELAY_URL = "wss://playalong.playpd.net";
	public static final String DEFAULT_RESERVED_ROOM = "dalton";
	public static final String DEFAULT_DIRECT_ADDRESS = "spdqol.playit.plus:47974";
	public static final String DEFAULT_HUB_URL = "http://127.0.0.1:5000";

	/** Package-private test hook to prevent local runtime/data files from leaking into unit tests. */
	static boolean ignoreRuntimeFilesForTest = false;

	private PlayAlongConfig() {}

	public static String resolveRelayUrl(String savedSetting) {
		return resolveRelayUrl(savedSetting, System::getenv, loadSecretsEnv(), loadRuntimeConfigJson());
	}

	static String resolveRelayUrl(String savedSetting,
	                              Function<String, String> envLookup,
	                              Map<String, String> secrets,
	                              JsonObject configJson) {
		String saved = trimOrEmpty(savedSetting);
		if (!saved.isEmpty()) {
			return stripTrailingSlashes(saved);
		}
		String fromConfig = firstNonEmpty(envLookup, secrets, configJson, "play_along_relay_url",
				"PLAY_ALONG_RELAY_URL", "PLAYALONG_RELAY_URL");
		if (!fromConfig.isEmpty()) {
			return stripTrailingSlashes(fromConfig);
		}
		String host = firstNonEmpty(envLookup, secrets, configJson, "play_along_host",
				"PLAY_ALONG_HOST", "PLAYALONG_RELAY_HOST");
		String port = firstNonEmpty(envLookup, secrets, configJson, "play_along_port",
				"PLAY_ALONG_PORT", "PLAYALONG_RELAY_PORT");
		if (!host.isEmpty() || !port.isEmpty()) {
			String h = host.isEmpty() ? "127.0.0.1" : host;
			String p = port.isEmpty() ? "8765" : port;
			return "ws://" + h + ":" + p;
		}
		return DEFAULT_RELAY_URL;
	}

	public static String resolveDefaultRoom(String savedSetting) {
		return resolveDefaultRoom(savedSetting, System::getenv, loadSecretsEnv(), loadRuntimeConfigJson());
	}

	static String resolveDefaultRoom(String savedSetting,
	                                 Function<String, String> envLookup,
	                                 Map<String, String> secrets,
	                                 JsonObject configJson) {
		String saved = normalizeRoomSlug(savedSetting);
		if (!saved.isEmpty()) {
			return saved;
		}
		String fromConfig = firstNonEmpty(envLookup, secrets, configJson, "play_along_default_room",
				"PLAY_ALONG_DEFAULT_ROOM", "PLAY_ALONG_RESERVED_ROOM", "PLAYALONG_RESERVED_ROOM");
		if (fromConfig.isEmpty() && configJson != null && configJson.has("play_along_reserved_room")) {
			fromConfig = optJsonString(configJson, "play_along_reserved_room");
		}
		String normalized = normalizeRoomSlug(fromConfig);
		return normalized.isEmpty() ? DEFAULT_RESERVED_ROOM : normalized;
	}

	public static String resolveRelayToken(String savedSetting) {
		return resolveRelayToken(savedSetting, System::getenv, loadSecretsEnv(), loadRuntimeConfigJson());
	}

	static String resolveRelayToken(String savedSetting,
	                                Function<String, String> envLookup,
	                                Map<String, String> secrets,
	                                JsonObject configJson) {
		String saved = trimOrEmpty(savedSetting);
		if (!saved.isEmpty()) {
			return saved;
		}
		return firstNonEmpty(envLookup, secrets, configJson, "play_along_token",
				"PLAY_ALONG_TOKEN", "PLAYALONG_TOKEN", "PLAYALONG_HOST_TOKEN", "PLAY_ALONG_RELAY_TOKEN");
	}

	public static String resolveDirectAddress(String savedSetting) {
		return resolveDirectAddress(savedSetting, System::getenv, loadSecretsEnv(), loadRuntimeConfigJson());
	}

	static String resolveDirectAddress(String savedSetting,
	                                   Function<String, String> envLookup,
	                                   Map<String, String> secrets,
	                                   JsonObject configJson) {
		String saved = trimOrEmpty(savedSetting);
		if (!saved.isEmpty()) {
			return saved;
		}
		String fromConfig = firstNonEmpty(envLookup, secrets, configJson, "play_along_address",
				"PLAY_ALONG_ADDRESS", "PLAYALONG_ADDRESS");
		return fromConfig.isEmpty() ? DEFAULT_DIRECT_ADDRESS : fromConfig;
	}

	public static String resolveHostName(String savedUsername) {
		return resolveHostName(savedUsername, System::getenv, loadSecretsEnv(), loadRuntimeConfigJson());
	}

	static String resolveHostName(String savedUsername,
	                              Function<String, String> envLookup,
	                              Map<String, String> secrets,
	                              JsonObject configJson) {
		String saved = trimOrEmpty(savedUsername);
		if (!saved.isEmpty()) {
			return saved;
		}
		String fromConfig = firstNonEmpty(envLookup, secrets, configJson, "play_along_host_name",
				"PLAY_ALONG_HOST_NAME", "PLAYALONG_HOST_NAME");
		return fromConfig.isEmpty() ? "Host" : fromConfig;
	}

	public static String resolveHubUrl() {
		return resolveHubUrl(System::getenv, loadSecretsEnv(), loadRuntimeConfigJson());
	}

	static String resolveHubUrl(Function<String, String> envLookup,
	                            Map<String, String> secrets,
	                            JsonObject configJson) {
		String env = firstNonEmpty(envLookup, secrets, configJson, "hub_url",
				"SPD_HUB_URL", "HUB_URL");
		if (!env.isEmpty()) {
			return stripTrailingSlashes(env);
		}
		if (configJson != null) {
			String host = optJsonString(configJson, "host");
			int port = optJsonInt(configJson, "port", 5000);
			if (!host.isEmpty()) {
				return "http://" + host + ":" + port;
			}
		}
		return DEFAULT_HUB_URL;
	}

	static Map<String, String> parseEnvText(List<String> lines) {
		if (lines == null || lines.isEmpty()) {
			return Collections.emptyMap();
		}
		Map<String, String> out = new LinkedHashMap<>();
		for (String rawLine : lines) {
			if (rawLine == null) continue;
			String line = rawLine.trim();
			if (line.isEmpty() || line.startsWith("#")) continue;
			if (line.startsWith("export ")) {
				line = line.substring(7).trim();
			}
			int eq = line.indexOf('=');
			if (eq <= 0) continue;
			String key = line.substring(0, eq).trim();
			String val = line.substring(eq + 1).trim();
			if (key.isEmpty()) continue;
			if (val.length() >= 2 && ((val.startsWith("\"") && val.endsWith("\""))
					|| (val.startsWith("'") && val.endsWith("'")))) {
				val = val.substring(1, val.length() - 1);
			}
			out.put(key, val);
		}
		return out;
	}

	private static Map<String, String> loadSecretsEnv() {
		if (ignoreRuntimeFilesForTest) return Collections.emptyMap();
		File f = findRuntimeDataFile("secrets.env");
		if (f == null) return Collections.emptyMap();
		try {
			return parseEnvText(Files.readAllLines(f.toPath(), StandardCharsets.UTF_8));
		} catch (Throwable ignored) {
			return Collections.emptyMap();
		}
	}

	private static JsonObject loadRuntimeConfigJson() {
		if (ignoreRuntimeFilesForTest) return null;
		File f = findRuntimeDataFile("config.json");
		if (f == null) return null;
		try {
			String raw = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
			JsonElement el = JsonParser.parseString(raw);
			return el != null && el.isJsonObject() ? el.getAsJsonObject() : null;
		} catch (Throwable ignored) {
			return null;
		}
	}

	private static File findRuntimeDataFile(String filename) {
		try {
			if ("secrets.env".equals(filename)) {
				String secretsOverride = System.getenv("PLAY_ALONG_SECRETS_FILE");
				if (secretsOverride != null && !secretsOverride.trim().isEmpty()) {
					File f = new File(secretsOverride.trim());
					if (f.isFile()) return f;
				}
			}
			String dataDirOverride = System.getenv("HUB_DATA_DIR");
			if (dataDirOverride != null && !dataDirOverride.trim().isEmpty()) {
				File f = new File(dataDirOverride.trim(), filename);
				if (f.isFile()) return f;
			}
			File cursor = new File(System.getProperty("user.dir", "."));
			for (int i = 0; i < 4 && cursor != null; i++) {
				File candidate = new File(new File(cursor, "runtime"), "data" + File.separator + filename);
				if (candidate.isFile()) return candidate;
				cursor = cursor.getParentFile();
			}
		} catch (Throwable ignored) {
		}
		return null;
	}

	private static String firstNonEmpty(Function<String, String> envLookup,
	                                    Map<String, String> secrets,
	                                    JsonObject configJson,
	                                    String jsonKey,
	                                    String... envKeys) {
		if (envLookup != null && envKeys != null) {
			for (String k : envKeys) {
				String v = trimOrEmpty(envLookup.apply(k));
				if (!v.isEmpty()) return v;
			}
		}
		if (secrets != null && envKeys != null) {
			for (String k : envKeys) {
				String v = trimOrEmpty(secrets.get(k));
				if (!v.isEmpty()) return v;
			}
		}
		if (configJson != null && jsonKey != null && !jsonKey.isEmpty()) {
			String v = optJsonString(configJson, jsonKey);
			if (!v.isEmpty()) return v;
		}
		return "";
	}

	private static String optJsonString(JsonObject obj, String key) {
		if (obj == null || key == null || !obj.has(key)) return "";
		JsonElement el = obj.get(key);
		if (el == null || el.isJsonNull() || !el.isJsonPrimitive()) return "";
		return trimOrEmpty(el.getAsString());
	}

	private static int optJsonInt(JsonObject obj, String key, int def) {
		if (obj == null || key == null || !obj.has(key)) return def;
		JsonElement el = obj.get(key);
		if (el == null || el.isJsonNull()) return def;
		try {
			return el.getAsInt();
		} catch (Exception ignored) {
			return def;
		}
	}

	public static String normalizeRoomSlug(String raw) {
		String s = trimOrEmpty(raw).toLowerCase(Locale.ROOT);
		if (s.isEmpty()) return "";
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			boolean ok = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '-';
			if (!ok) return "";
		}
		if (s.length() < 3 || s.length() > 24) return "";
		char first = s.charAt(0);
		if (first < 'a' || first > 'z') return "";
		return s;
	}

	private static String stripTrailingSlashes(String s) {
		String out = s;
		while (out.endsWith("/")) {
			out = out.substring(0, out.length() - 1);
		}
		return out;
	}

	private static String trimOrEmpty(String s) {
		return s == null ? "" : s.trim();
	}
}
