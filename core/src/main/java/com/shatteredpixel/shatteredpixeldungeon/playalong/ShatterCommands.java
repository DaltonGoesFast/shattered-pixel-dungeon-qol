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
 * along with this program. If not, see <http://www.gnu.org/licenses/>
 */

package com.shatteredpixel.shatteredpixeldungeon.playalong;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.ShatteredPixelDungeon;
import com.shatteredpixel.shatteredpixeldungeon.Statistics;
import com.shatteredpixel.shatteredpixeldungeon.actors.Actor;
import com.shatteredpixel.shatteredpixeldungeon.actors.Char;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Buff;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.ChampionEnemy;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.ChatSpawned;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.ShatterSoul;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.ShatterSpawned;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Mob;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.MobSpawner;
import com.shatteredpixel.shatteredpixeldungeon.desktop.StreamingCommandHandler;
import com.shatteredpixel.shatteredpixeldungeon.items.Item;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol.ChatCommandPayload;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.sprites.CharSprite;
import com.shatteredpixel.shatteredpixeldungeon.sprites.ItemSpriteSheet;
import com.shatteredpixel.shatteredpixeldungeon.ui.InventoryPane;
import com.shatteredpixel.shatteredpixeldungeon.utils.GLog;
import com.watabou.utils.Bundle;
import com.watabou.utils.PathFinder;
import com.watabou.utils.Random;
import com.watabou.utils.Reflection;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Opt-in Play Along PvP: kill charges spent from the in-game deck hit every other racer.
 * Only for community rooms outside the reserved stream room.
 */
public final class ShatterCommands {

	public static final String CMD_TRAP = "trap";
	public static final String CMD_DEBUFF = "debuff";
	public static final String CMD_SABOTAGE = "sabotage";
	public static final String CMD_SOUL = "soul";
	public static final String CMD_SPAWN = "spawn";
	public static final String CMD_GAS = "gas";
	public static final String CMD_SPITE = "spite";
	public static final String CMD_BOMB = "bomb";
	public static final String CMD_CURSE = "curse";
	public static final String CMD_CHAMPION = "champion";

	private static final String[] ORDERED_CMDS = {
			CMD_TRAP, CMD_DEBUFF, CMD_SABOTAGE, CMD_SOUL,
			CMD_SPAWN, CMD_GAS, CMD_SPITE, CMD_BOMB,
			CMD_CURSE, CMD_CHAMPION
	};

	private static final Map<String, Integer> COSTS = new LinkedHashMap<>();
	static {
		COSTS.put(CMD_TRAP, 3);
		COSTS.put(CMD_DEBUFF, 3);
		COSTS.put(CMD_SABOTAGE, 4);
		COSTS.put(CMD_SOUL, 2);
		COSTS.put(CMD_SPAWN, 4);
		COSTS.put(CMD_GAS, 5);
		COSTS.put(CMD_SPITE, 3);
		COSTS.put(CMD_BOMB, 5);
		COSTS.put(CMD_CURSE, 12);
		COSTS.put(CMD_CHAMPION, 8);
	}

	private static final String BUNDLE_CHARGES = "shatter_charges";
	private static final String BUNDLE_ENABLED = "shatter_enabled";
	private static final String BUNDLE_GRACE = "shatter_grace_depth";
	private static final String BUNDLE_PENDING_GRACE = "shatter_pending_grace";

	/** Host-run room flag. Clients mirror this from SessionInfo. */
	private static boolean roomEnabled = false;
	private static int charges = 0;
	/** Depth the joiner is immune on. -1 = no grace. */
	private static int graceDepth = -1;
	private static boolean pendingJoinGrace = false;

	private static final int SPAWN_RADIUS = 4;

	@SuppressWarnings("unchecked")
	private static final Class<? extends ChampionEnemy>[] CHAMPION_TYPES = new Class[]{
			ChampionEnemy.Blazing.class, ChampionEnemy.Projecting.class, ChampionEnemy.AntiMagic.class,
			ChampionEnemy.Giant.class, ChampionEnemy.Blessed.class, ChampionEnemy.Growing.class
	};

	private ShatterCommands() {}

	public static void reset() {
		roomEnabled = false;
		charges = 0;
		graceDepth = -1;
		pendingJoinGrace = false;
		refreshUi();
	}

	/**
	 * New dungeon for a joining client: keep room flag and join-grace pending,
	 * clear charges (fresh race).
	 */
	public static void onClientDungeonInit() {
		charges = 0;
		graceDepth = -1;
		refreshUi();
		// pendingJoinGrace and roomEnabled kept from startClientRun
	}

	public static void store(Bundle bundle) {
		bundle.put(BUNDLE_CHARGES, charges);
		bundle.put(BUNDLE_ENABLED, roomEnabled);
		bundle.put(BUNDLE_GRACE, graceDepth);
		bundle.put(BUNDLE_PENDING_GRACE, pendingJoinGrace);
	}

	public static void restore(Bundle bundle) {
		charges = bundle.contains(BUNDLE_CHARGES) ? bundle.getInt(BUNDLE_CHARGES) : 0;
		roomEnabled = bundle.contains(BUNDLE_ENABLED) && bundle.getBoolean(BUNDLE_ENABLED);
		graceDepth = bundle.contains(BUNDLE_GRACE) ? bundle.getInt(BUNDLE_GRACE) : -1;
		pendingJoinGrace = bundle.contains(BUNDLE_PENDING_GRACE) && bundle.getBoolean(BUNDLE_PENDING_GRACE);
		clampCharges();
		refreshUi();
	}

	/** Cap from deepest floor: Sewers 6 … Halls 18 (50% above the old 4…12 ladder). */
	public static int capForDeepestFloor(int deepestFloor) {
		int floor = Math.max(1, deepestFloor);
		return 6 + 3 * Math.min(4, (floor - 1) / 5);
	}

	public static int cap() {
		return capForDeepestFloor(Statistics.deepestFloor);
	}

	/** Sewers 1, prison 2, caves 3, city 4, halls 5. */
	public static int trapCountForDepth(int depth) {
		int floor = Math.max(1, depth);
		int zone = Math.min(4, (floor - 1) / 5);
		return 1 + zone;
	}

	public static int charges() {
		return charges;
	}

	public static boolean roomEnabled() {
		return roomEnabled;
	}

	public static void setRoomEnabled(boolean enabled) {
		if (PlayAlongService.streamFeaturesVisible() || PlayAlongService.hostHoldsStreamRoom()) {
			roomEnabled = false;
			refreshUi();
			return;
		}
		roomEnabled = enabled;
		refreshUi();
	}

	/** Apply a remote session flag (clients). Reserved stream sessions force false. */
	public static void syncRoomEnabledFromSession(boolean enabled) {
		if (PlayAlongService.streamFeaturesVisible()) {
			roomEnabled = false;
			refreshUi();
			return;
		}
		roomEnabled = enabled;
		refreshUi();
	}

	/**
	 * Shatter follows the room being played. {@link PlayAlongService#streamFeaturesVisible()}
	 * is that check. A local stream relay can stay up while this player is a guest
	 * in someone else's lobby, and must not block earning or casts.
	 */
	public static boolean isActiveHere() {
		return roomEnabled
				&& !PlayAlongService.streamFeaturesVisible()
				&& PlayAlongService.isActive();
	}

	public static boolean inJoinGrace() {
		return graceBlocks(graceDepth, pendingJoinGrace, PlayAlongService.isHosting(),
				Dungeon.depth, PlayAlongService.getHostDepth(),
				PlayAlongService.getDepthCountsSnapshot());
	}

	/**
	 * Floor-1 grace is a catch-up shield. Drop it once a lobby snapshot shows
	 * every living racer is still on floor 1, so the opening of a race is not
	 * host-only. A later join keeps grace when anyone has already gone deeper.
	 */
	public static void waiveGraceIfLobbyOnFloor1() {
		if (PlayAlongService.isHosting()) return;
		if (!shouldWaiveFloor1Grace(graceDepth, Dungeon.depth, PlayAlongService.getAliveCount(),
				PlayAlongService.getHostDepth(), PlayAlongService.getDepthCountsSnapshot())) {
			return;
		}
		graceDepth = -1;
		pendingJoinGrace = false;
	}

	/** True when this hero should ignore Shatter casts and the deck should lock. */
	static boolean graceBlocks(int graceDepth, boolean pendingJoinGrace, boolean hosting,
	                            int localDepth, int hostDepth, Map<Integer, Integer> aliveClientDepths) {
		if (hosting) return false;
		if (!pendingJoinGrace && graceDepth < 0) return false;
		if (!(graceDepth > 0 && localDepth == graceDepth)) return false;
		return !allLivingOnFloor1(localDepth, hostDepth, aliveClientDepths);
	}

	/**
	 * @param aliveCount living clients from the latest world snapshot; 0 means none yet
	 */
	static boolean shouldWaiveFloor1Grace(int graceDepth, int localDepth, int aliveCount,
	                                       int hostDepth, Map<Integer, Integer> aliveClientDepths) {
		if (graceDepth != 1 || localDepth != 1) return false;
		if (aliveCount <= 0) return false;
		return allLivingOnFloor1(localDepth, hostDepth, aliveClientDepths);
	}

	static boolean allLivingOnFloor1(int localDepth, int hostDepth, Map<Integer, Integer> aliveClientDepths) {
		if (localDepth != 1) return false;
		if (hostDepth > 1) return false;
		if (aliveClientDepths == null) return true;
		for (Map.Entry<Integer, Integer> e : aliveClientDepths.entrySet()) {
			Integer depth = e.getKey();
			Integer count = e.getValue();
			if (depth != null && depth > 1 && count != null && count > 0) return false;
		}
		return true;
	}

	public static void beginClientJoinGrace() {
		if (PlayAlongService.isHosting()) {
			pendingJoinGrace = false;
			graceDepth = -1;
			return;
		}
		pendingJoinGrace = true;
		graceDepth = -1;
	}

	/** Call when the hero is on a floor after join / load. */
	public static void noteDepth(int depth) {
		if (pendingJoinGrace && depth > 0 && !PlayAlongService.isHosting()) {
			graceDepth = depth;
			pendingJoinGrace = false;
			waiveGraceIfLobbyOnFloor1();
			refreshUi();
			return;
		}
		if (graceDepth > 0 && depth != graceDepth) {
			graceDepth = -1;
			refreshUi();
		}
	}

	private static void clampCharges() {
		charges = Math.max(0, Math.min(charges, cap()));
	}

	public static void awardKillCharge(Object cause, Mob mob) {
		awardKillCharge(cause, mob, mob != null && mob.EXP > 0);
	}

	public static void awardKillCharge(Object cause, Mob mob, boolean naturalExpMob) {
		boolean active = isActiveHere();
		boolean heroAlive = Dungeon.hero != null && Dungeon.hero.isAlive();
		boolean isEnemy = mob != null && mob.alignment == Char.Alignment.ENEMY;
		boolean shatterSpawned = mob != null && mob.buff(ShatterSpawned.class) != null;
		boolean chatSpawned = mob != null && mob.buff(ChatSpawned.class) != null;
		if (!shouldAwardKillCharge(active, heroAlive, isEnemy, naturalExpMob,
				shatterSpawned, chatSpawned, charges, cap())) {
			return;
		}
		charges++;
		if (Dungeon.hero != null && Dungeon.hero.sprite != null) {
			Dungeon.hero.sprite.showStatus(0x44FF66, "+1 energy");
		}
		refreshUi();
	}

	static boolean shouldAwardKillCharge(boolean active, boolean heroAlive, boolean isEnemy,
	                                     boolean naturalExpMob, boolean shatterSpawned,
	                                     boolean chatSpawned, int currentCharges, int currentCap) {
		if (!active || !heroAlive || !isEnemy) return false;
		if (!naturalExpMob) return false;
		if (shatterSpawned || chatSpawned) return false;
		return currentCharges < currentCap;
	}

	private static void refreshUi() {
		try {
			if (Dungeon.quickslot != null) {
				Item.updateQuickslot();
			}
			InventoryPane.refresh();
		} catch (Throwable ignored) {
		}
	}

	public static int costOf(String cmd) {
		Integer c = COSTS.get(cmd);
		return c != null ? c : Integer.MAX_VALUE;
	}

	public static String[] orderedCommands() {
		return ORDERED_CMDS.clone();
	}

	public static String titleOf(String cmd) {
		if (cmd == null) return "?";
		switch (cmd) {
			case CMD_TRAP: return "Trap";
			case CMD_DEBUFF: return "Debuff";
			case CMD_SABOTAGE: return "Sabotage";
			case CMD_SOUL: return "Soul";
			case CMD_SPAWN: return "Spawn";
			case CMD_GAS: return "Gas";
			case CMD_SPITE: return "Spite";
			case CMD_BOMB: return "Bomb";
			case CMD_CURSE: return "Curse";
			case CMD_CHAMPION: return "Champion";
			default: return cmd;
		}
	}

	public static String descriptionOf(String cmd) {
		if (cmd == null) return "";
		switch (cmd) {
			case CMD_TRAP:
				return "Triggers hidden dungeon traps around every other racer (trap count scales with their chapter).";
			case CMD_DEBUFF:
				return "Inflicts a random combat debuff onto every other racer.";
			case CMD_SABOTAGE:
				return "Triggers a disruptive sabotage effect on every other racer.";
			case CMD_SOUL:
				return "Binds each racer's next kill so a hostile soul wraith rises from it.";
			case CMD_SPAWN:
				return "Shatters 2 hostile floor enemies right next to every other racer.";
			case CMD_GAS:
				return "Releases a cloud of noxious or chaotic gas around every other racer.";
			case CMD_SPITE:
				return "Scatters spite bombs around every other racer.";
			case CMD_BOMB:
				return "Drops a lit random bomb right next to every other racer.";
			case CMD_CURSE:
				return "Curses a random piece of equipped gear on every other racer (requires Caves cap or deeper).";
			case CMD_CHAMPION:
				return "Shatters a buffed Champion enemy next to every other racer.";
			default:
				return "Casts a Shatter command onto every other living racer.";
		}
	}

	public static int iconOf(String cmd) {
		if (cmd == null) return ItemSpriteSheet.DUST;
		switch (cmd) {
			case CMD_TRAP: return ItemSpriteSheet.RECLAIM_TRAP;
			case CMD_DEBUFF: return ItemSpriteSheet.POTION_JADE;
			case CMD_SABOTAGE: return ItemSpriteSheet.SHRAPNEL_BOMB;
			case CMD_SOUL: return ItemSpriteSheet.TOMB;
			case CMD_SPAWN: return ItemSpriteSheet.DUST;
			case CMD_GAS: return ItemSpriteSheet.BREW_CAUSTIC;
			case CMD_SPITE: return ItemSpriteSheet.FIRE_BOMB;
			case CMD_BOMB: return ItemSpriteSheet.BOMB;
			case CMD_CURSE: return ItemSpriteSheet.CURSE_INFUSE;
			case CMD_CHAMPION: return ItemSpriteSheet.STONE_ENCHANT;
			default: return ItemSpriteSheet.DUST;
		}
	}

	public static boolean canAfford(String cmd) {
		int cost = costOf(cmd);
		return cost <= cap() && charges >= cost && isActiveHere();
	}

	/**
	 * Host or client presses a Shatter button. Spends charges locally, then relays.
	 * @return null on success, otherwise a short error for the deck status line
	 */
	public static String cast(String cmd) {
		if (cmd == null || !COSTS.containsKey(cmd)) return "Unknown command";
		if (PlayAlongService.streamFeaturesVisible()) {
			return "Shatter is off in stream rooms";
		}
		if (!roomEnabled) return "Shatter Commands are off";
		if (!PlayAlongService.isActive()) return "Not in a Play Along room";
		if (Dungeon.hero == null || !Dungeon.hero.isAlive()) return "Hero is dead";
		if (!(ShatteredPixelDungeon.scene() instanceof GameScene)) return "Not in the dungeon";

		int cost = costOf(cmd);
		if (cost > cap()) return "Need a deeper floor for that";
		if (charges < cost) return "Not enough charges";

		ChatCommandPayload payload = buildPayload(cmd);
		if (payload == null) return "Could not prepare cast";

		charges -= cost;
		PlayAlongService.relayShatterCast(payload);
		GLog.i("Shatter: sent %s (%d energy left)", titleOf(cmd), charges);
		refreshUi();
		return null;
	}

	private static ChatCommandPayload buildPayload(String cmd) {
		ChatCommandPayload p = new ChatCommandPayload();
		p.command = cmd;
		p.username = localCasterName();
		p.rngSeed = Random.Long();
		p.amount = 0;
		p.tier = -1;

		switch (cmd) {
			case CMD_GAS:
				p.rolledClass = StreamingCommandHandler.rollGasClassName();
				break;
			case CMD_BOMB:
				p.rolledClass = StreamingCommandHandler.rollBombClassName();
				break;
			case CMD_TRAP:
				p.rolledClass = StreamingCommandHandler.rollTrapClassName();
				break;
			case CMD_DEBUFF:
				p.rolledClass = StreamingCommandHandler.rollShatterDebuffClassName();
				break;
			case CMD_CHAMPION:
				p.rolledClass = Random.element(CHAMPION_TYPES).getName();
				break;
			case CMD_SPAWN:
			case CMD_SOUL:
			case CMD_SPITE:
			case CMD_CURSE:
			case CMD_SABOTAGE:
				break;
			default:
				return null;
		}
		return p;
	}

	private static String localCasterName() {
		if (PlayAlongService.isClient()) {
			String n = PlayAlongService.clientUsername();
			if (n != null && !n.isEmpty()) return n;
		}
		String host = PlayAlongService.hostDisplayNameForSession();
		return host != null && !host.isEmpty() ? host : "Host";
	}

	/** Apply an incoming cast on this hero (never the caster). */
	public static void applyIncoming(ChatCommandPayload p) {
		if (p == null || p.command == null) return;
		if (!isActiveHere()) return;
		if (Dungeon.hero == null || Dungeon.level == null) return;
		if (!(ShatteredPixelDungeon.scene() instanceof GameScene)) return;
		if (!Dungeon.hero.isAlive()) return;
		if (inJoinGrace()) return;

		String me = normalize(localCasterName());
		String them = normalize(p.username);
		if (!them.isEmpty() && them.equals(me)) return;

		if (p.rngSeed != 0L) Random.pushGenerator(p.rngSeed);
		try {
			switch (p.command) {
				case CMD_GAS:
					StreamingCommandHandler.handleSpawnGas(p.username, p.rolledClass);
					break;
				case CMD_BOMB:
					StreamingCommandHandler.handleSpawnBomb(p.username, p.rolledClass);
					break;
				case CMD_SPITE:
					scatterSpite(p.username);
					break;
				case CMD_TRAP:
					StreamingCommandHandler.handleSpawnTrap(p.username, null,
							trapCountForDepth(Dungeon.depth), true);
					break;
				case CMD_SOUL:
					markSoul(p.username);
					break;
				case CMD_DEBUFF:
					StreamingCommandHandler.handleShatterDebuff(p.username, p.rolledClass);
					break;
				case CMD_CURSE:
					StreamingCommandHandler.curseEquippedRandom(p.username, 0);
					break;
				case CMD_SABOTAGE:
					StreamingCommandHandler.handleChatSabotage(p.username, p.rolledClass);
					break;
				case CMD_SPAWN:
					spawnFloorHostiles(p.username, null, 2);
					break;
				case CMD_CHAMPION:
					spawnFloorHostiles(p.username, p.rolledClass, 1);
					break;
			}
		} finally {
			if (p.rngSeed != 0L) Random.popGenerator();
		}
	}

	private static String normalize(String raw) {
		if (raw == null) return "";
		String s = raw.trim();
		while (s.startsWith("@")) s = s.substring(1).trim();
		return s.toLowerCase(Locale.ROOT);
	}

	private static void spawnFloorHostiles(String username, String forcedChampClassName, int count) {
		Hero hero = Dungeon.hero;
		if (hero == null || Dungeon.level == null) return;

		ArrayList<Class<? extends Mob>> rotation = MobSpawner.getMobRotation(Dungeon.depth);
		if (rotation == null || rotation.isEmpty()) return;

		int heroPos = hero.pos;
		boolean[] spawnPassable = new boolean[Dungeon.level.length()];
		for (int i = 0; i < spawnPassable.length; i++) {
			spawnPassable[i] = Dungeon.level.passable[i] || Dungeon.level.avoid[i];
		}
		PathFinder.buildDistanceMap(heroPos, spawnPassable, SPAWN_RADIUS);

		ArrayList<Integer> candidates = new ArrayList<>();
		for (int p = 0; p < Dungeon.level.length(); p++) {
			int d = PathFinder.distance[p];
			if (d < 1 || d > SPAWN_RADIUS) continue;
			if (Actor.findChar(p) != null) continue;
			if (!Dungeon.level.passable[p] && !Dungeon.level.avoid[p]) continue;
			candidates.add(p);
		}
		if (candidates.isEmpty()) return;

		boolean champion = forcedChampClassName != null && !forcedChampClassName.isEmpty();
		ArrayList<String> labels = new ArrayList<>();
		int want = Math.max(1, count);
		for (int n = 0; n < want && !candidates.isEmpty(); n++) {
			Class<? extends Mob> mobClass = Random.element(rotation);
			Mob mob = Reflection.newInstance(mobClass);
			if (mob == null) continue;

			ArrayList<Integer> pool = candidates;
			if (Char.hasProp(mob, Char.Property.LARGE)) {
				pool = new ArrayList<>();
				for (int cell : candidates) {
					if (Dungeon.level.openSpace[cell]) pool.add(cell);
				}
				if (pool.isEmpty()) continue;
			}

			Buff.affect(mob, ShatterSpawned.class);
			if (champion) {
				Class<? extends ChampionEnemy> champClass = null;
				Class<?> raw = Reflection.forName(forcedChampClassName);
				if (raw != null && ChampionEnemy.class.isAssignableFrom(raw)) {
					@SuppressWarnings("unchecked")
					Class<? extends ChampionEnemy> cast = (Class<? extends ChampionEnemy>) raw;
					champClass = cast;
				}
				if (champClass == null) {
					champClass = Random.element(CHAMPION_TYPES);
				}
				Buff.affect(mob, champClass);
			}

			int cell = takeClosestCell(pool, heroPos);
			candidates.remove(Integer.valueOf(cell));
			mob.pos = cell;
			GameScene.add(mob, 0f);
			Dungeon.level.occupyCell(mob);
			mob.aggro(hero);

			labels.add(champion ? "champion " + mob.name() : mob.name());
		}
		if (labels.isEmpty()) return;

		String chatter = (username != null && !username.isEmpty()) ? username : "Racer";
		if (labels.size() == 1) {
			GLog.w("%s shattered a %s next to you!", chatter, labels.get(0));
		} else {
			GLog.w("%s shattered %s next to you!", chatter, joinLabels(labels));
		}
	}

	private static int takeClosestCell(ArrayList<Integer> candidates, int heroPos) {
		int best = Integer.MAX_VALUE;
		for (int c : candidates) {
			int d = Dungeon.level.distance(heroPos, c);
			if (d < best) best = d;
		}
		ArrayList<Integer> closest = new ArrayList<>();
		for (int c : candidates) {
			if (Dungeon.level.distance(heroPos, c) == best) closest.add(c);
		}
		int cell = Random.element(closest);
		candidates.remove(Integer.valueOf(cell));
		return cell;
	}

	private static String joinLabels(ArrayList<String> labels) {
		StringBuilder names = new StringBuilder();
		for (int i = 0; i < labels.size(); i++) {
			if (i > 0) names.append(i == labels.size() - 1 ? " and " : ", ");
			names.append(labels.get(i));
		}
		return names.toString();
	}

	private static void scatterSpite(String username) {
		Hero hero = Dungeon.hero;
		if (hero == null || Dungeon.level == null) return;
		int count = Mob.zoneSpiteBombCount();
		int placed = Mob.scatterSpiteBombs(hero.pos, count);
		String chatter = (username != null && !username.isEmpty()) ? username : "Racer";
		GLog.w("%s scattered %d spite bombs around you!", chatter, placed);
	}

	private static void markSoul(String username) {
		if (Dungeon.hero == null) return;
		Buff.affect(Dungeon.hero, ShatterSoul.class);
		String chatter = (username != null && !username.isEmpty()) ? username : "Racer";
		GLog.w("%s bound your next kill. A soul wraith will rise from it.", chatter);
	}

	public static boolean hostCanToggle() {
		return PlayAlongService.isHosting()
				&& !PlayAlongService.hostHoldsStreamRoom()
				&& !PlayAlongService.streamFeaturesVisible();
	}
}
