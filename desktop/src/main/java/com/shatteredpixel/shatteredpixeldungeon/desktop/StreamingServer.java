/*
 * Pixel Dungeon
 * Copyright (C) 2012-2015 Oleg Dolya
 *
 * Shattered Pixel Dungeon
 * Copyright (C) 2014-2025 Evan Debenham
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 */

package com.shatteredpixel.shatteredpixeldungeon.desktop;

import com.badlogic.gdx.Gdx;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongService;
import com.shatteredpixel.shatteredpixeldungeon.utils.GameStateSnapshot;
import com.watabou.noosa.Game;
import com.watabou.utils.Random;

import org.java_websocket.server.WebSocketServer;

import java.net.InetSocketAddress;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * WebSocket server for streaming game state to OBS, Streamer.bot, and custom clients.
 */
public class StreamingServer extends WebSocketServer {

	private static final int DEFAULT_PORT = 5001;

	private static final Gson GSON = new Gson();
	private final AtomicReference<String> lastPayload = new AtomicReference<>("{}");

	public StreamingServer(int port) {
		super(new InetSocketAddress("127.0.0.1", port));
		setConnectionLostTimeout(30);
	}

	public static int defaultPort() {
		return DEFAULT_PORT;
	}

	public void setLastPayload(String json) {
		if (json != null) lastPayload.set(json);
	}

	public void broadcastPayload() {
		String json = lastPayload.get();
		if (json != null && !json.isEmpty()) broadcast(json);
	}

	/** Broadcast a streaming event (hero_died, boss_slain) to all connected clients. */
	public void broadcastEvent(String type, Map<String, Object> extra) {
		JsonObject obj = new JsonObject();
		obj.addProperty("type", type);
		obj.addProperty("source", "shattered-pixel-dungeon");
		if (extra != null) {
			for (Map.Entry<String, Object> e : extra.entrySet()) {
				Object v = e.getValue();
				if (v instanceof Number) obj.addProperty(e.getKey(), (Number) v);
				else if (v instanceof Boolean) obj.addProperty(e.getKey(), (Boolean) v);
				else if (v instanceof String) obj.addProperty(e.getKey(), (String) v);
			}
		}
		broadcast(obj.toString());
	}

	/** Immediate item info bounds for OBS inventory crop (nested under {@code item_info}). */
	public void broadcastUILayout( Map<String, Object> itemInfo ) {
		JsonObject obj = new JsonObject();
		obj.addProperty( "type", "ui_layout" );
		obj.addProperty( "source", "shattered-pixel-dungeon" );
		if ( itemInfo != null ) {
			obj.add( "item_info", GSON.toJsonTree( itemInfo ) );
		}
		broadcast( obj.toString() );
	}

	/** Immediate scene + open_windows for OBS visibility (no geometry). */
	public void broadcastUIState( String scene, List<String> openWindows ) {
		broadcast( uiStateJson( scene, openWindows ) );
	}

	static String uiStateJson( String scene, List<String> openWindows ) {
		JsonObject obj = new JsonObject();
		obj.addProperty( "type", "ui_state" );
		obj.addProperty( "source", "shattered-pixel-dungeon" );
		obj.addProperty( "scene", scene != null ? scene : "unknown" );
		obj.add( "open_windows", GSON.toJsonTree(
				openWindows != null ? openWindows : Collections.emptyList() ) );
		return obj.toString();
	}

	/** Echo chatter name on command results so read-only clients (e.g. Godot) don’t rely only on UDP pairing. */
	private void addChatter(JsonObject resp, String chatter) {
		if (chatter != null && !chatter.isEmpty()) {
			resp.addProperty("username", chatter);
		}
	}

	private void safeSend(org.java_websocket.WebSocket conn, String text) {
		if (conn != null && conn.isOpen() && text != null && !text.isEmpty()) {
			try {
				conn.send(text);
			} catch (Throwable ignored) {
			}
		}
	}

	private static void broadcastChatMirror(String cmd, String username, String monster,
	                                        int amount, String slot, int tier, long rngSeed) {
		PlayAlongProtocol.ChatCommandPayload p = new PlayAlongProtocol.ChatCommandPayload();
		p.command = cmd;
		p.username = username;
		p.monster = monster;
		p.amount = amount;
		p.slot = slot;
		p.tier = tier;
		p.rngSeed = rngSeed;
		p.rolledClass = StreamingCommandHandler.lastRolledClass;
		p.secondaryClass = StreamingCommandHandler.lastSecondaryClass;
		p.positiveOnly = StreamingCommandHandler.lastPositiveOnly;
		// Item bundles are only needed to mirror a wealth drop. Attaching a
		// stale bundle to every bomb or spawn inflates the frame.
		if ("ring_of_wealth".equals(cmd)) {
			p.bundleJson = StreamingCommandHandler.lastBundleJson;
		}
		PlayAlongService.broadcastHostChatCommand(p);
	}

	@Override
	public void onOpen(org.java_websocket.WebSocket conn, org.java_websocket.handshake.ClientHandshake handshake) {
		// Send a fresh snapshot from the game thread so new clients get current run, not stale lastPayload
		if (Gdx.app != null) {
			Gdx.app.postRunnable(() -> {
				try {
					Map<String, Object> snapshot = GameStateSnapshot.build();
					String json = GSON.toJson(snapshot);
					safeSend(conn, json);
					safeSend(conn, uiStateJson(
							GameStateSnapshot.currentSceneId(),
							GameStateSnapshot.currentOpenWindows() ) );
				} catch (Throwable t) {
					safeSend(conn, lastPayload.get());
				}
			});
		} else {
			safeSend(conn, lastPayload.get());
		}
	}

	@Override
	public void onClose(org.java_websocket.WebSocket conn, int code, String reason, boolean remote) {}

	private static String optString(JsonObject obj, String key) {
		if (obj == null || key == null || !obj.has(key)) return null;
		JsonElement el = obj.get(key);
		if (el == null || el.isJsonNull() || !el.isJsonPrimitive()) return null;
		return el.getAsString();
	}

	private static int optInt(JsonObject obj, String key, int def) {
		if (obj == null || key == null || !obj.has(key)) return def;
		JsonElement el = obj.get(key);
		if (el == null || el.isJsonNull()) return def;
		try {
			return el.getAsInt();
		} catch (Exception ignored) {
			return def;
		}
	}

	private static float optFloat(JsonObject obj, String key, float def) {
		if (obj == null || key == null || !obj.has(key)) return def;
		JsonElement el = obj.get(key);
		if (el == null || el.isJsonNull()) return def;
		try {
			return el.getAsFloat();
		} catch (Exception ignored) {
			return def;
		}
	}

	private static boolean optBoolean(JsonObject obj, String key, boolean def) {
		if (obj == null || key == null || !obj.has(key)) return def;
		JsonElement el = obj.get(key);
		if (el == null || el.isJsonNull()) return def;
		try {
			return el.getAsBoolean();
		} catch (Exception ignored) {
			return def;
		}
	}

	private void postGameRunnable(Runnable task) {
		if (Gdx.app != null) {
			Gdx.app.postRunnable(task);
		} else {
			task.run();
		}
	}

	private void sendResult(String resultType, String requestId, boolean success,
	                        String error, String chatter, Consumer<JsonObject> detailFiller) {
		JsonObject resp = new JsonObject();
		resp.addProperty("type", resultType);
		if (requestId != null && !requestId.isEmpty()) {
			resp.addProperty("request_id", requestId);
		}
		resp.addProperty("success", success);
		if (success) {
			if (detailFiller != null) {
				detailFiller.accept(resp);
			}
		} else {
			resp.addProperty("error", (error != null && !error.isEmpty()) ? error : "Unknown error");
		}
		addChatter(resp, chatter);
		broadcast(resp.toString());
	}

	private void runErrPrefixedCommand(String cmd, String resultType, String detailKey,
	                                   String requestId, String usernameFinal, Supplier<String> action) {
		postGameRunnable(() -> {
			StreamingCommandHandler.clearLastRoll();
			long rngSeed = Random.Long();
			String result;
			Random.pushGenerator(rngSeed);
			try {
				result = action.get();
			} catch (Throwable t) {
				String msg = t.getMessage();
				result = "ERR:" + ((msg != null && !msg.isEmpty()) ? msg : "Unknown error");
			} finally {
				Random.popGenerator();
			}
			boolean ok = (result != null && !result.startsWith("ERR:"));
			if (ok) {
				broadcastChatMirror(cmd, usernameFinal, null, 0, null, -1, rngSeed);
			}
			String detail = ok ? result : null;
			String err = (result != null && result.startsWith("ERR:"))
					? result.substring(4)
					: (ok ? null : "Unknown error");
			sendResult(resultType, requestId, ok, err, usernameFinal, resp -> {
				if (detailKey != null && detail != null) {
					resp.addProperty(detailKey, detail);
				}
			});
		});
	}

	private void runStreamerDebugCommand(String requestId, String usernameFinal, Supplier<String> action) {
		postGameRunnable(() -> {
			String result;
			try {
				result = action.get();
			} catch (Throwable t) {
				String msg = t.getMessage();
				result = "ERR:" + ((msg != null && !msg.isEmpty()) ? msg : "Unknown error");
			}
			boolean ok = (result != null && !result.startsWith("ERR:"));
			String detail = ok ? result : null;
			String err = (result != null && result.startsWith("ERR:"))
					? result.substring(4)
					: (ok ? null : "Unknown error");
			sendResult("streamer_debug_result", requestId, ok, err, usernameFinal, resp -> {
				if (detail != null) {
					resp.addProperty("detail", detail);
				}
			});
		});
	}

	@Override
	public void onMessage(org.java_websocket.WebSocket conn, String message) {
		handleCommandMessage(message);
	}

	void handleCommandMessage(String message) {
		try {
			JsonObject obj = JsonParser.parseString(message).getAsJsonObject();
			if (obj == null) return;
			String cmd = optString(obj, "command");
			String requestId = optString(obj, "request_id");
			String username = optString(obj, "username");
			String usernameFinal = (username != null && !username.isEmpty()) ? username.trim() : null;

			if ("ping".equals(cmd)) {
				String ver = Game.version != null ? Game.version : "unknown";
				String fullVer = ver.contains("-QoL") ? ver : "QoL-" + ver;
				sendResult("ping_result", requestId, true, null, usernameFinal,
						resp -> resp.addProperty("version", fullVer));
			} else if ("play_along_catchup_config".equals(cmd)) {
				if (!obj.has("play_along_catchup") || !obj.get("play_along_catchup").isJsonObject()) {
					sendResult("catchup_result", requestId, false, "Missing play_along_catchup object", null, null);
					return;
				}
				final String raw = obj.get("play_along_catchup").toString();
				postGameRunnable(() -> {
					String err = null;
					try {
						com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongCatchup.applyConfigJson(raw);
					} catch (Throwable t) {
						err = (t.getMessage() != null) ? t.getMessage() : "Invalid play_along_catchup";
					}
					sendResult("catchup_result", requestId, err == null, err, null,
							resp -> resp.addProperty("message", "catch-up config live"));
				});
			} else if ("catchup_describe".equals(cmd)) {
				postGameRunnable(() -> {
					try {
						String text = com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongCatchup.describeForCommand();
						sendResult("catchup_result", requestId, true, null, null,
								resp -> resp.addProperty("message", text != null ? text : ""));
					} catch (Throwable t) {
						String err = (t.getMessage() != null) ? t.getMessage() : "Failed to describe catch-up";
						sendResult("catchup_result", requestId, false, err, null, null);
					}
				});
			} else if ("catchup_catalog".equals(cmd)) {
				postGameRunnable(() -> {
					try {
						List<String> names = com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongCatchupItems.knownNames();
						JsonArray arr = new JsonArray();
						if (names != null) {
							for (String name : names) arr.add(name);
						}
						sendResult("catchup_catalog_result", requestId, true, null, null,
								resp -> resp.add("names", arr));
					} catch (Throwable t) {
						String err = (t.getMessage() != null) ? t.getMessage() : "Failed to load catch-up catalog";
						sendResult("catchup_catalog_result", requestId, false, err, null, null);
					}
				});
			} else if ("catchup_validate".equals(cmd)) {
				String itemsRaw = optString(obj, "items");
				final String items = itemsRaw != null ? itemsRaw : "";
				final boolean allowArtifacts = optBoolean(obj, "allow_artifacts", false);
				postGameRunnable(() -> {
					try {
						List<com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongCatchupItems.Parsed> parsed =
								com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongCatchupItems.parse(items, allowArtifacts);
						JsonArray unknown = new JsonArray();
						JsonArray capped = new JsonArray();
						for (com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongCatchupItems.Parsed p : parsed) {
							if (p.skipped && "unknown item".equals(p.reason)) unknown.add(p.token);
							else if ("capped".equals(p.reason)) capped.add(p.token);
						}
						sendResult("catchup_validate_result", requestId, true, null, null, resp -> {
							resp.add("unknown", unknown);
							resp.add("capped", capped);
						});
					} catch (Throwable t) {
						String err = (t.getMessage() != null) ? t.getMessage() : "Failed to validate catch-up items";
						sendResult("catchup_validate_result", requestId, false, err, null, null);
					}
				});
			} else if ("spawn_scale_config".equals(cmd)) {
				postGameRunnable(() -> {
					String err = null;
					try {
						err = StreamingCommandHandler.handleSpawnScaleConfig(obj);
					} catch (Throwable t) {
						err = (t.getMessage() != null) ? t.getMessage() : "Unknown error";
					}
					boolean ok = (err == null);
					if (ok) {
						PlayAlongProtocol.ChatCommandPayload p = new PlayAlongProtocol.ChatCommandPayload();
						p.command = "spawn_scale_config";
						p.bundleJson = obj.toString();
						PlayAlongService.broadcastHostChatCommand(p);
					}
					sendResult("spawn_scale_config_result", requestId, ok, err, null, null);
				});
			} else if ("spawn".equals(cmd)) {
				String monster = optString(obj, "monster");
				String monsterFinal = monster != null ? monster.trim().toLowerCase() : "";
				if (monsterFinal.isEmpty()) {
					sendResult("spawn_result", requestId, false, "Missing monster", usernameFinal, null);
					return;
				}
				postGameRunnable(() -> {
					StreamingCommandHandler.clearLastRoll();
					long rngSeed = Random.Long();
					String err = null;
					Random.pushGenerator(rngSeed);
					try {
						err = StreamingCommandHandler.handleSpawn(monsterFinal, usernameFinal);
					} catch (Throwable t) {
						err = (t.getMessage() != null) ? t.getMessage() : "Unknown error";
					} finally {
						Random.popGenerator();
					}
					boolean ok = (err == null);
					if (ok) {
						broadcastChatMirror("spawn", usernameFinal, monsterFinal, 0, null, -1, rngSeed);
					}
					sendResult("spawn_result", requestId, ok, err, usernameFinal,
							resp -> resp.addProperty("monster", monsterFinal));
				});
			} else if ("champion".equals(cmd)) {
				String monster = optString(obj, "monster");
				String monsterFinal = monster != null ? monster.trim().toLowerCase() : "";
				if (monsterFinal.isEmpty()) {
					sendResult("champion_result", requestId, false, "Missing monster", usernameFinal, null);
					return;
				}
				postGameRunnable(() -> {
					StreamingCommandHandler.clearLastRoll();
					long rngSeed = Random.Long();
					String err = null;
					Random.pushGenerator(rngSeed);
					try {
						err = StreamingCommandHandler.handleSpawnChampion(monsterFinal, usernameFinal);
					} catch (Throwable t) {
						err = (t.getMessage() != null) ? t.getMessage() : "Unknown error";
					} finally {
						Random.popGenerator();
					}
					boolean ok = (err == null);
					if (ok) {
						broadcastChatMirror("champion", usernameFinal, monsterFinal, 0, null, -1, rngSeed);
					}
					sendResult("champion_result", requestId, ok, err, usernameFinal,
							resp -> resp.addProperty("monster", monsterFinal));
				});
			} else if ("gold".equals(cmd)) {
				int amount = 5;
				if (obj.has("amount") && !obj.get("amount").isJsonNull()) {
					try {
						amount = obj.get("amount").getAsInt();
					} catch (Exception e) {
						sendResult("gold_result", requestId, false, "Invalid amount", usernameFinal, null);
						return;
					}
				}
				final int amountFinal = amount;
				postGameRunnable(() -> {
					StreamingCommandHandler.clearLastRoll();
					long rngSeed = Random.Long();
					String err = null;
					if (amountFinal < 1 || amountFinal > 100) {
						err = "Amount must be 1-100";
					} else {
						Random.pushGenerator(rngSeed);
						try {
							err = StreamingCommandHandler.handleDropGold(amountFinal, usernameFinal);
						} catch (Throwable t) {
							err = (t.getMessage() != null) ? t.getMessage() : "Unknown error";
						} finally {
							Random.popGenerator();
						}
					}
					boolean ok = (err == null);
					if (ok) {
						broadcastChatMirror("gold", usernameFinal, null, amountFinal, null, -1, rngSeed);
					}
					sendResult("gold_result", requestId, ok, err, usernameFinal, null);
				});
			} else if ("gas".equals(cmd)) {
				runErrPrefixedCommand("gas", "gas_result", "gas_name", requestId, usernameFinal,
						() -> StreamingCommandHandler.handleSpawnGas(usernameFinal));
			} else if ("curse".equals(cmd)) {
				String slot = optString(obj, "slot");
				String slotFinal = (slot != null) ? slot.trim().toLowerCase() : "";
				final int classKitDurationFinal = optInt(obj, "class_kit_curse_duration_turns", 100);
				postGameRunnable(() -> {
					StreamingCommandHandler.clearLastRoll();
					long rngSeed = Random.Long();
					boolean wasRandom = slotFinal.isEmpty();
					StreamingCommandHandler.CurseStreamResult result = null;
					String unexpectedErr = null;
					Random.pushGenerator(rngSeed);
					try {
						result = wasRandom
								? StreamingCommandHandler.curseEquippedRandom(usernameFinal, classKitDurationFinal)
								: StreamingCommandHandler.curseEquipped(slotFinal, usernameFinal, classKitDurationFinal);
					} catch (Throwable t) {
						unexpectedErr = (t.getMessage() != null) ? t.getMessage() : "Unknown error";
					} finally {
						Random.popGenerator();
					}
					boolean ok = (unexpectedErr == null && result != null && result.errorMessage == null);
					if (ok) {
						PlayAlongProtocol.ChatCommandPayload p = new PlayAlongProtocol.ChatCommandPayload();
						p.command = "curse";
						p.username = usernameFinal;
						p.amount = classKitDurationFinal;
						p.slot = !wasRandom ? slotFinal : StreamingCommandHandler.lastCurseSlot;
						p.rolledClass = wasRandom ? "random" : null;
						p.rngSeed = rngSeed;
						PlayAlongService.broadcastHostChatCommand(p);
					}
					final StreamingCommandHandler.CurseStreamResult finalResult = result;
					String err = unexpectedErr != null ? unexpectedErr
							: (result != null ? result.errorMessage : "Unknown error");
					sendResult("curse_result", requestId, ok, err, usernameFinal, resp -> {
						if (finalResult.itemName != null) {
							resp.addProperty("item_name", finalResult.itemName);
						}
						resp.addProperty("temporary", finalResult.temporary);
						resp.addProperty("duration_turns", finalResult.durationTurns);
					});
				});
			} else if ("scroll".equals(cmd)) {
				runErrPrefixedCommand("scroll", "scroll_result", "scroll_name", requestId, usernameFinal,
						() -> StreamingCommandHandler.handleRandomScroll(usernameFinal));
			} else if ("wand".equals(cmd)) {
				int tier = optInt(obj, "tier", -1);
				if (tier < 0 || tier > 3) tier = -1;
				final int tierFinal = tier;
				postGameRunnable(() -> {
					StreamingCommandHandler.clearLastRoll();
					long rngSeed = Random.Long();
					Random.pushGenerator(rngSeed);
					try {
						StreamingCommandHandler.handleCursedWand(usernameFinal, tierFinal, null, null, rngSeed,
								(ok, effectName, rarity, err) -> {
									if (ok) {
										broadcastChatMirror("wand", usernameFinal, null, 0, null, tierFinal, rngSeed);
									}
									sendResult("wand_result", requestId, ok, err, usernameFinal, resp -> {
										if (effectName != null) resp.addProperty("effect_name", effectName);
										resp.addProperty("rarity", rarity);
									});
								});
					} catch (Throwable t) {
						String err = (t.getMessage() != null) ? t.getMessage() : "Unknown error";
						sendResult("wand_result", requestId, false, err, usernameFinal, null);
					} finally {
						Random.popGenerator();
					}
				});
			} else if ("buff".equals(cmd)) {
				runErrPrefixedCommand("buff", "buff_result", "buff_name", requestId, usernameFinal,
						() -> StreamingCommandHandler.handleChatBuff(usernameFinal));
			} else if ("debuff".equals(cmd)) {
				runErrPrefixedCommand("debuff", "debuff_result", "debuff_name", requestId, usernameFinal,
						() -> StreamingCommandHandler.handleChatDebuff(usernameFinal));
			} else if ("trap".equals(cmd)) {
				runErrPrefixedCommand("trap", "trap_result", "trap_name", requestId, usernameFinal,
						() -> StreamingCommandHandler.handleSpawnTrap(usernameFinal));
			} else if ("plant".equals(cmd)) {
				runErrPrefixedCommand("plant", "plant_result", "plant_name", requestId, usernameFinal,
						() -> StreamingCommandHandler.handlePlantRandom(usernameFinal));
			} else if ("bomb".equals(cmd)) {
				runErrPrefixedCommand("bomb", "bomb_result", "bomb_name", requestId, usernameFinal,
						() -> StreamingCommandHandler.handleSpawnBomb(usernameFinal));
			} else if ("transmute".equals(cmd)) {
				postGameRunnable(() -> {
					StreamingCommandHandler.clearLastRoll();
					long rngSeed = Random.Long();
					StreamingCommandHandler.TransmuteStreamResult tr = null;
					String unexpectedErr = null;
					Random.pushGenerator(rngSeed);
					try {
						tr = StreamingCommandHandler.transmuteForStream(usernameFinal);
					} catch (Throwable t) {
						unexpectedErr = (t.getMessage() != null) ? t.getMessage() : "Unknown error";
					} finally {
						Random.popGenerator();
					}
					boolean ok = (unexpectedErr == null && tr != null && tr.errorMessage == null);
					if (ok) {
						broadcastChatMirror("transmute", usernameFinal, null, 0, null, -1, rngSeed);
					}
					final StreamingCommandHandler.TransmuteStreamResult finalTr = tr;
					String err = unexpectedErr != null ? unexpectedErr
							: (tr != null ? tr.errorMessage : "Unknown error");
					sendResult("transmute_result", requestId, ok, err, usernameFinal, resp -> {
						if (finalTr.resultName != null) resp.addProperty("item_name", finalTr.resultName);
						if (finalTr.originalName != null) resp.addProperty("original_item_name", finalTr.originalName);
					});
				});
			} else if ("summon_bee".equals(cmd)) {
				runErrPrefixedCommand("summon_bee", "summon_bee_result", "ally_name", requestId, usernameFinal,
						() -> StreamingCommandHandler.handleSummonBee(usernameFinal));
			} else if ("ward".equals(cmd)) {
				runErrPrefixedCommand("ward", "ward_result", "ward_name", requestId, usernameFinal,
						() -> StreamingCommandHandler.handleSpawnWard(usernameFinal));
			} else if ("heal".equals(cmd)) {
				runErrPrefixedCommand("heal", "heal_result", "buff_name", requestId, usernameFinal,
						() -> StreamingCommandHandler.handleChatHeal(usernameFinal));
			} else if ("cleanse".equals(cmd)) {
				runErrPrefixedCommand("cleanse", "cleanse_result", "buff_name", requestId, usernameFinal,
						() -> StreamingCommandHandler.handleChatCleanse(usernameFinal));
			} else if ("dew".equals(cmd)) {
				runErrPrefixedCommand("dew", "dew_result", "item_name", requestId, usernameFinal,
						() -> StreamingCommandHandler.handleChatDew(usernameFinal));
			} else if ("corrupt_ally".equals(cmd)) {
				runErrPrefixedCommand("corrupt_ally", "corrupt_ally_result", "mob_name", requestId, usernameFinal,
						() -> StreamingCommandHandler.handleChatCorruptAlly(usernameFinal));
			} else if ("hex".equals(cmd)) {
				runErrPrefixedCommand("hex", "hex_result", "debuff_name", requestId, usernameFinal,
						() -> StreamingCommandHandler.handleChatHex(usernameFinal));
			} else if ("degrade".equals(cmd)) {
				runErrPrefixedCommand("degrade", "degrade_result", "debuff_name", requestId, usernameFinal,
						() -> StreamingCommandHandler.handleChatDegrade(usernameFinal));
			} else if ("sabotage".equals(cmd)) {
				runErrPrefixedCommand("sabotage", "sabotage_result", "buff_name", requestId, usernameFinal,
						() -> StreamingCommandHandler.handleChatSabotage(usernameFinal));
			} else if ("ring_of_wealth".equals(cmd)) {
				runErrPrefixedCommand("ring_of_wealth", "ring_of_wealth_result", "detail", requestId, usernameFinal,
						() -> StreamingCommandHandler.handleRingOfWealthDrop(usernameFinal));
			} else if ("streamer_search_items".equals(cmd)) {
				final String queryFinal = optString(obj, "query");
				final int limitFinal = optInt(obj, "limit", 12);
				runStreamerDebugCommand(requestId, usernameFinal,
						() -> StreamingCommandHandler.handleStreamerSearchItems(queryFinal, limitFinal));
			} else if ("streamer_apply_buff".equals(cmd)) {
				final String buffNameFinal = optString(obj, "buff");
				final float durationFinal = optFloat(obj, "duration", 0f);
				runStreamerDebugCommand(requestId, usernameFinal,
						() -> StreamingCommandHandler.handleStreamerApplyBuff(buffNameFinal, durationFinal, usernameFinal));
			} else if ("streamer_apply_debuff".equals(cmd)) {
				final String debuffNameFinal = optString(obj, "debuff");
				final float durationFinal = optFloat(obj, "duration", 0f);
				runStreamerDebugCommand(requestId, usernameFinal,
						() -> StreamingCommandHandler.handleStreamerApplyDebuff(debuffNameFinal, durationFinal, usernameFinal));
			} else if ("streamer_set_hero_level".equals(cmd)) {
				final int levelFinal = optInt(obj, "level", 1);
				runStreamerDebugCommand(requestId, usernameFinal,
						() -> StreamingCommandHandler.handleStreamerSetHeroLevel(levelFinal, usernameFinal));
			} else if ("streamer_goto_floor".equals(cmd)) {
				final int depthFinal = optInt(obj, "depth", 1);
				runStreamerDebugCommand(requestId, usernameFinal,
						() -> StreamingCommandHandler.handleStreamerGotoFloor(depthFinal, usernameFinal));
			} else if ("streamer_give_item".equals(cmd)) {
				final String itemNameFinal = optString(obj, "item");
				final int quantityFinal = optInt(obj, "quantity", 1);
				final int levelFinal = optInt(obj, "level", 0);
				runStreamerDebugCommand(requestId, usernameFinal,
						() -> StreamingCommandHandler.handleStreamerGiveItem(
								itemNameFinal, quantityFinal, levelFinal, usernameFinal));
			} else if ("set_hero_name".equals(cmd)) {
				String name = optString(obj, "name");
				final String nameFinal = name != null ? name : "";
				postGameRunnable(() -> {
					String result;
					try {
						result = StreamingCommandHandler.handleSetHeroName(nameFinal);
					} catch (Throwable t) {
						String msg = t.getMessage();
						result = "ERR:" + ((msg != null && !msg.isEmpty()) ? msg : "Unknown error");
					}
					boolean ok = (result != null && !result.startsWith("ERR:"));
					String applied = ok ? result : null;
					String err = (result != null && result.startsWith("ERR:"))
							? result.substring(4)
							: (ok ? null : "Unknown error");
					sendResult("set_hero_name_result", requestId, ok, err, null, resp -> {
						if (applied != null) resp.addProperty("name", applied);
					});
				});
			} else if (cmd != null && cmd.startsWith("streamer_")) {
				final String cmdFinal = cmd;
				runStreamerDebugCommand(requestId, usernameFinal,
						() -> StreamingCommandHandler.handleStreamerDebug(cmdFinal, usernameFinal));
			} else if (cmd != null && !cmd.isEmpty() && requestId != null && !requestId.isEmpty()) {
				sendResult(cmd + "_result", requestId, false, "Unknown command: " + cmd, usernameFinal, null);
			}
		} catch (Exception ignored) {}
	}

	@Override
	public void onError(org.java_websocket.WebSocket conn, Exception ex) {
		if (ex != null) System.err.println("[StreamingServer] " + ex.getMessage());
	}

	@Override
	public void onStart() {}
}
