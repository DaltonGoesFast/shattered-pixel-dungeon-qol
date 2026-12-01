/*
 * Pixel Dungeon
 * Copyright (C) 2012-2015 Oleg Dolya
 *
 * Shattered Pixel Dungeon
 * Copyright (C) 2014-2025 Evan Debenham
 *
 * This program is free software; you can redistribute it and/or modify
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

package com.shatteredpixel.shatteredpixeldungeon.desktop;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.shatteredpixel.shatteredpixeldungeon.Assets;
import com.shatteredpixel.shatteredpixeldungeon.Badges;
import com.shatteredpixel.shatteredpixeldungeon.Challenges;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.PactRoster;
import com.shatteredpixel.shatteredpixeldungeon.Statistics;
import com.shatteredpixel.shatteredpixeldungeon.ShatteredPixelDungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Actor;
import com.shatteredpixel.shatteredpixeldungeon.actors.Char;
import com.shatteredpixel.shatteredpixeldungeon.actors.blobs.Blob;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Albino;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Bat;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Bee;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Brute;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Crab;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.DM100;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Elemental;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Eye;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Ghoul;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Gnoll;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Golem;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Guard;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Mob;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.MobSpawner;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Monk;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Necromancer;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Rat;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Scorpio;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Shaman;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Skeleton;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Slime;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Snake;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Spinner;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Succubus;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Swarm;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Thief;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Warlock;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Adrenaline;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Barrier;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Blindness;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Buff;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Corruption;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.ChampionEnemy;
import com.shatteredpixel.shatteredpixeldungeon.ui.ActionIndicator;
import com.shatteredpixel.shatteredpixeldungeon.ui.BuffIndicator;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.ChatClassKitCurse;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.ChatSpawned;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Cripple;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Daze;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Haste;
import com.shatteredpixel.shatteredpixeldungeon.actors.blobs.WaterOfHealth;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Degrade;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Fury;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Healing;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Hunger;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Hex;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Invisibility;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Levitation;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.MindVision;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Paralysis;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Recharging;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Roots;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Slow;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.SpawnScaled;
import com.shatteredpixel.shatteredpixeldungeon.utils.SpawnScaleConfig;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Vulnerable;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Weakness;
import com.shatteredpixel.shatteredpixeldungeon.items.Dewdrop;
import com.shatteredpixel.shatteredpixeldungeon.items.EquipableItem;
import com.shatteredpixel.shatteredpixeldungeon.items.Gold;
import com.shatteredpixel.shatteredpixeldungeon.items.bags.MagicalHolster;
import com.shatteredpixel.shatteredpixeldungeon.items.bags.PotionBandolier;
import com.shatteredpixel.shatteredpixeldungeon.items.bags.ScrollHolder;
import com.shatteredpixel.shatteredpixeldungeon.items.bags.VelvetPouch;
import com.shatteredpixel.shatteredpixeldungeon.items.Item;
import com.shatteredpixel.shatteredpixeldungeon.items.KindOfWeapon;
import com.shatteredpixel.shatteredpixeldungeon.items.armor.Armor;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.Weapon;
import com.shatteredpixel.shatteredpixeldungeon.items.trinkets.ChaoticCenser;
import com.shatteredpixel.shatteredpixeldungeon.items.wands.CursedWand;
import com.shatteredpixel.shatteredpixeldungeon.items.wands.Wand;
import com.shatteredpixel.shatteredpixeldungeon.items.wands.WandOfMagicMissile;
import com.shatteredpixel.shatteredpixeldungeon.items.wands.WandOfWarding;
import com.shatteredpixel.shatteredpixeldungeon.mechanics.Ballistica;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.missiles.MissileWeapon;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Talent;
import com.shatteredpixel.shatteredpixeldungeon.effects.CellEmitter;
import com.shatteredpixel.shatteredpixeldungeon.effects.FloatingText;
import com.shatteredpixel.shatteredpixeldungeon.effects.Speck;
import com.shatteredpixel.shatteredpixeldungeon.effects.particles.ShaftParticle;
import com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfHealing;
import com.shatteredpixel.shatteredpixeldungeon.scenes.InterlevelScene;
import com.shatteredpixel.shatteredpixeldungeon.items.trinkets.VialOfBlood;
import com.shatteredpixel.shatteredpixeldungeon.sprites.CharSprite;
import com.shatteredpixel.shatteredpixeldungeon.items.Generator;
import com.shatteredpixel.shatteredpixeldungeon.items.rings.RingOfWealth;
import com.shatteredpixel.shatteredpixeldungeon.items.scrolls.Scroll;
import com.shatteredpixel.shatteredpixeldungeon.items.scrolls.ScrollOfIdentify;
import com.shatteredpixel.shatteredpixeldungeon.items.scrolls.ScrollOfMagicMapping;
import com.shatteredpixel.shatteredpixeldungeon.items.scrolls.ScrollOfTeleportation;
import com.shatteredpixel.shatteredpixeldungeon.effects.SpellSprite;
import com.shatteredpixel.shatteredpixeldungeon.items.scrolls.ScrollOfRemoveCurse;
import com.shatteredpixel.shatteredpixeldungeon.items.scrolls.ScrollOfTransmutation;
import com.shatteredpixel.shatteredpixeldungeon.items.scrolls.exotic.ExoticScroll;
import com.shatteredpixel.shatteredpixeldungeon.items.bombs.ArcaneBomb;
import com.shatteredpixel.shatteredpixeldungeon.items.bombs.Bomb;
import com.shatteredpixel.shatteredpixeldungeon.items.bombs.Firebomb;
import com.shatteredpixel.shatteredpixeldungeon.items.bombs.FlashBangBomb;
import com.shatteredpixel.shatteredpixeldungeon.items.bombs.FrostBomb;
import com.shatteredpixel.shatteredpixeldungeon.items.bombs.HolyBomb;
import com.shatteredpixel.shatteredpixeldungeon.items.bombs.Noisemaker;
import com.shatteredpixel.shatteredpixeldungeon.items.bombs.RegrowthBomb;
import com.shatteredpixel.shatteredpixeldungeon.items.bombs.ShrapnelBomb;
import com.shatteredpixel.shatteredpixeldungeon.items.bombs.SmokeBomb;
import com.shatteredpixel.shatteredpixeldungeon.items.bombs.WoollyBomb;
import com.shatteredpixel.shatteredpixeldungeon.levels.Level;
import com.shatteredpixel.shatteredpixeldungeon.levels.Terrain;
import com.shatteredpixel.shatteredpixeldungeon.plants.Plant;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.AlarmTrap;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.BlazingTrap;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.BurningTrap;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.ChillingTrap;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.ConfusionTrap;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.CorrosionTrap;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.CursingTrap;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.DisarmingTrap;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.DisintegrationTrap;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.DistortionTrap;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.ExplosiveTrap;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.FlashingTrap;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.FlockTrap;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.FrostTrap;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.GatewayTrap;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.GeyserTrap;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.GnollRockfallTrap;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.GrimTrap;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.GuardianTrap;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.GrippingTrap;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.OozeTrap;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.PitfallTrap;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.PoisonDartTrap;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.RockfallTrap;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.ShockingTrap;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.StormTrap;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.SummoningTrap;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.TeleportationTrap;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.TenguDartTrap;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.ToxicTrap;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.Trap;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.WarpingTrap;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.WeakeningTrap;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.WornDartTrap;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongProtocol;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.utils.DebugItemResolver;
import com.shatteredpixel.shatteredpixeldungeon.utils.GLog;
import com.shatteredpixel.shatteredpixeldungeon.utils.PlayerDebugActions;
import com.watabou.noosa.Game;
import com.watabou.utils.BArray;
import com.watabou.utils.Bundlable;
import com.watabou.utils.Bundle;
import com.watabou.utils.Callback;
import com.watabou.utils.PathFinder;
import com.watabou.noosa.audio.Sample;
import com.watabou.utils.Random;
import com.watabou.utils.Reflection;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;

/**
 * Handles spawn commands received via the streaming WebSocket (e.g. from chat).
 * Phase 2: full monster list. Monsters from later areas are scaled down when spawned early.
 */
public final class StreamingCommandHandler {

	private static final float SPAWN_DELAY = 0f;  // 0 = spawn immediately (was 2f)
	private static final int SPAWN_RADIUS = 4;  // tiles away from hero (1–4)

	public static volatile String lastRolledClass = null;
	public static volatile String lastSecondaryClass = null;
	public static volatile boolean lastPositiveOnly = false;
	public static volatile String lastBundleJson = null;
	public static volatile String lastCurseSlot = null;

	public static void clearLastRoll() {
		lastRolledClass = null;
		lastSecondaryClass = null;
		lastPositiveOnly = false;
		lastBundleJson = null;
		lastCurseSlot = null;
	}

	/** Class name for a chat-weighted bomb roll (no spawn). Used by Shatter Commands. */
	public static String rollBombClassName() {
		int idx = Random.chances(CHAT_BOMB_WEIGHTS);
		return CHAT_BOMB_CLASSES[idx].getName();
	}

	/** Class name for a Chaotic Censer +3 gas roll (no spawn). */
	public static String rollGasClassName() {
		return ChaoticCenser.rollGasClassForChat().getName();
	}

	/** Class name for a non-blacklisted chat trap (no spawn). */
	public static String rollTrapClassName() {
		ArrayList<Class<? extends Trap>> allowed = new ArrayList<>();
		for (Class<? extends Trap> c : CHAT_TRAP_POOL) {
			if (!TRAP_BLACKLIST.contains(c)) allowed.add(c);
		}
		if (allowed.isEmpty()) return null;
		return Random.element(allowed).getName();
	}

	/** Class name for a chat debuff roll (no apply). */
	public static String rollDebuffClassName() {
		return Random.element(CHAT_DEBUFFS).getName();
	}

	@SuppressWarnings("unchecked")
	private static <T> Class<? extends T> resolveClass(String className, Class<T> expectedSuper) {
		if (className == null || className.isEmpty()) return null;
		try {
			Class<?> cls = Reflection.forName(className);
			if (cls != null && expectedSuper.isAssignableFrom(cls)) {
				return (Class<? extends T>) cls;
			}
		} catch (Throwable ignored) {
		}
		return null;
	}

	/** Earliest depth each monster appears — see {@link PactRoster#nativeDepthForChatName}. */
	private static Integer nativeDepthForChat(String monsterName) {
		return PactRoster.nativeDepthForChatName(monsterName);
	}

	/**
	 * Whether chat-spawn HP/damage/armor ({@link SpawnScaled}) should be reduced at the current depth.
	 * Scales whenever the hero is above the mob's natural first floor (e.g. bat on prison 6–10, brute on prison 10).
	 */
	private static boolean shouldApplyChatSpawnStatScaling(Integer nativeDepth) {
		return nativeDepth != null && Dungeon.depth < nativeDepth;
	}

	private static void applyChatSpawnStatScaling(Mob mob, Class<? extends Mob> mobClass, Integer nativeDepth) {
		if (!shouldApplyChatSpawnStatScaling(nativeDepth)) return;
		boolean scorpio = Scorpio.class.isAssignableFrom(mobClass);
		float minScale = SpawnScaleConfig.hpMinFor(nativeDepth, scorpio);
		float scale = Math.max(minScale, (float) Dungeon.depth / nativeDepth) * SpawnScaleConfig.overallPower;
		scale = Math.max(0.01f, scale);

		float damageFactor;
		if (Dungeon.depth <= 5) {
			damageFactor = Math.max(
					SpawnScaleConfig.sewersDmgFloorFor(nativeDepth),
					scale * SpawnScaleConfig.sewersDmgMultFor(nativeDepth));
		} else {
			damageFactor = Math.max(SpawnScaleConfig.prisonPlusDmgFloor, scale);
		}
		float drFactor = Math.max(
				SpawnScaleConfig.drFloor,
				scale * SpawnScaleConfig.drMultFor(nativeDepth));

		int newHT = Math.max(1, Math.round(mob.HT * scale));
		int newHP = Math.max(1, Math.round(mob.HP * scale));
		mob.HT = newHT;
		mob.HP = newHP;
		SpawnScaled.affect(mob, scale, damageFactor, drFactor);
	}

	/** Cross-chapter spawn-in paralysis from live {@link SpawnScaleConfig} (chapter gap). */
	private static void applyChatSpawnParalysis(Mob mob, Integer nativeDepth) {
		if (!SpawnScaleConfig.paralysisEnabled || nativeDepth == null) return;
		int nativeRegion = (nativeDepth - 1) / 5;  // 0=sewers … 4=halls
		int currentRegion = (Dungeon.depth - 1) / 5;
		int gap = nativeRegion - currentRegion;
		if (gap < 1) return;
		int turns = SpawnScaleConfig.paralysisTurnsForGap(gap);
		if (turns > 0) {
			Buff.detach(mob, Paralysis.class);
			// Pass turns-1: FlavourBuff.visualcooldown adds +1 for display, so we subtract to match
			float duration = Math.max(1f, turns - 1f);
			Buff.affect(mob, Paralysis.class, duration);
		}
	}

	/** Apply live spawn-scale knobs from points-config. Returns null on success. */
	public static String handleSpawnScaleConfig(com.google.gson.JsonObject obj) {
		if (obj == null) return "Missing config";
		com.google.gson.JsonObject cfg = obj;
		if (obj.has("spawn_scale") && obj.get("spawn_scale").isJsonObject()) {
			cfg = obj.getAsJsonObject("spawn_scale");
		}
		try {
			if (cfg.has("overall_power")) SpawnScaleConfig.overallPower = clampFloat(cfg.get("overall_power").getAsFloat(), 0.25f, 3f);
			if (cfg.has("early_hp_min")) SpawnScaleConfig.earlyHpMin = clampFloat(cfg.get("early_hp_min").getAsFloat(), 0.05f, 1f);
			if (cfg.has("late_hp_min")) SpawnScaleConfig.lateHpMin = clampFloat(cfg.get("late_hp_min").getAsFloat(), 0.05f, 1f);
			if (cfg.has("scorpio_hp_min")) SpawnScaleConfig.scorpioHpMin = clampFloat(cfg.get("scorpio_hp_min").getAsFloat(), 0.05f, 1f);
			if (cfg.has("early_sewers_dmg_mult")) SpawnScaleConfig.earlySewersDmgMult = clampFloat(cfg.get("early_sewers_dmg_mult").getAsFloat(), 0.05f, 3f);
			if (cfg.has("late_sewers_dmg_mult")) SpawnScaleConfig.lateSewersDmgMult = clampFloat(cfg.get("late_sewers_dmg_mult").getAsFloat(), 0.05f, 3f);
			if (cfg.has("early_sewers_dmg_floor")) SpawnScaleConfig.earlySewersDmgFloor = clampFloat(cfg.get("early_sewers_dmg_floor").getAsFloat(), 0.01f, 1f);
			if (cfg.has("late_sewers_dmg_floor")) SpawnScaleConfig.lateSewersDmgFloor = clampFloat(cfg.get("late_sewers_dmg_floor").getAsFloat(), 0.01f, 1f);
			if (cfg.has("prison_plus_dmg_floor")) SpawnScaleConfig.prisonPlusDmgFloor = clampFloat(cfg.get("prison_plus_dmg_floor").getAsFloat(), 0.01f, 1f);
			if (cfg.has("early_dr_mult")) SpawnScaleConfig.earlyDrMult = clampFloat(cfg.get("early_dr_mult").getAsFloat(), 0.05f, 2f);
			if (cfg.has("late_dr_mult")) SpawnScaleConfig.lateDrMult = clampFloat(cfg.get("late_dr_mult").getAsFloat(), 0.05f, 2f);
			if (cfg.has("dr_floor")) SpawnScaleConfig.drFloor = clampFloat(cfg.get("dr_floor").getAsFloat(), 0.01f, 1f);
			if (cfg.has("min_one_damage_vs_hero")) SpawnScaleConfig.minOneDamageVsHero = cfg.get("min_one_damage_vs_hero").getAsBoolean();
			if (cfg.has("sewers_one_damage_cap")) SpawnScaleConfig.sewersOneDamageCap = cfg.get("sewers_one_damage_cap").getAsBoolean();
			if (cfg.has("eye_gaze_hero_ht_frac")) SpawnScaleConfig.eyeGazeHeroHtFrac = clampFloat(cfg.get("eye_gaze_hero_ht_frac").getAsFloat(), 0.1f, 2f);
			if (cfg.has("paralysis_enabled")) SpawnScaleConfig.paralysisEnabled = cfg.get("paralysis_enabled").getAsBoolean();
			if (cfg.has("paralysis_turns_gap_1")) SpawnScaleConfig.paralysisTurnsGap1 = clampInt(cfg.get("paralysis_turns_gap_1").getAsInt(), 0, 6);
			if (cfg.has("paralysis_turns_gap_2")) SpawnScaleConfig.paralysisTurnsGap2 = clampInt(cfg.get("paralysis_turns_gap_2").getAsInt(), 0, 6);
			if (cfg.has("paralysis_turns_gap_3")) SpawnScaleConfig.paralysisTurnsGap3 = clampInt(cfg.get("paralysis_turns_gap_3").getAsInt(), 0, 6);
			if (cfg.has("paralysis_turns_gap_4")) SpawnScaleConfig.paralysisTurnsGap4 = clampInt(cfg.get("paralysis_turns_gap_4").getAsInt(), 0, 6);
			if (cfg.has("xp_sewers")) SpawnScaleConfig.xpSewers = clampInt(cfg.get("xp_sewers").getAsInt(), 0, 30);
			if (cfg.has("xp_prison")) SpawnScaleConfig.xpPrison = clampInt(cfg.get("xp_prison").getAsInt(), 0, 30);
			if (cfg.has("xp_caves")) SpawnScaleConfig.xpCaves = clampInt(cfg.get("xp_caves").getAsInt(), 0, 30);
			if (cfg.has("xp_city")) SpawnScaleConfig.xpCity = clampInt(cfg.get("xp_city").getAsInt(), 0, 30);
			if (cfg.has("xp_halls")) SpawnScaleConfig.xpHalls = clampInt(cfg.get("xp_halls").getAsInt(), 0, 30);
			return null;
		} catch (Throwable t) {
			return (t.getMessage() != null) ? t.getMessage() : "Invalid spawn_scale_config";
		}
	}

	private static float clampFloat(float v, float lo, float hi) {
		return Math.max(lo, Math.min(hi, v));
	}

	private static int clampInt(int v, int lo, int hi) {
		return Math.max(lo, Math.min(hi, v));
	}

	/** Called from main thread via Gdx.app.postRunnable. Returns null on success, error message on failure. */
	public static String handleSpawn(String monsterName, String username) {
		return handleSpawn(monsterName, username, null);
	}

	public static String handleSpawn(String monsterName, String username, String forcedMobClassName) {
		if (Dungeon.hero == null || Dungeon.level == null)
			return "Not in an active run (title/menu)";
		if (!(ShatteredPixelDungeon.scene() instanceof GameScene))
			return "Not in an active run (title/menu)";
		if (!Dungeon.hero.isAlive())
			return "Hero is dead";

		Class<? extends Mob> mobClass = resolveClass(forcedMobClassName, Mob.class);
		if (mobClass == null) {
			mobClass = "elemental".equals(monsterName)
					? Elemental.random()
					: "shaman".equals(monsterName)
					? Shaman.random()
					: mobClassForName(monsterName);
		}
		if (mobClass == null)
			return "Unknown monster";

		Mob mob = Reflection.newInstance(mobClass);
		if (mob == null)
			return "Failed to create monster";

		Buff.affect(mob, ChatSpawned.class);

		Integer nativeDepth = nativeDepthForChat(monsterName);
		applyChatSpawnParalysis(mob, nativeDepth);
		applyChatSpawnStatScaling(mob, mobClass, nativeDepth);

		int heroPos = Dungeon.hero.pos;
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
			if (Char.hasProp(mob, Char.Property.LARGE) && !Dungeon.level.openSpace[p]) continue;
			candidates.add(p);
		}
		if (candidates.isEmpty())
			return "No space to spawn (hero surrounded or no valid tiles)";

		int cell = Random.element(candidates);
		if (mob.state != mob.PASSIVE) {
			mob.state = mob.WANDERING;
		}
		mob.pos = cell;
		GameScene.add(mob, SPAWN_DELAY);
		ScrollOfTeleportation.appear(mob, cell);
		Dungeon.level.occupyCell(mob);

		lastRolledClass = mobClass.getName();
		String chatter = (username != null && !username.isEmpty()) ? username : "Chat";
		GLog.p(Messages.get(StreamingCommandHandler.class, "chat_spawned"), chatter, monsterName);
		return null;
	}

	@SuppressWarnings("unchecked")
	private static final Class<? extends ChampionEnemy>[] CHAMPION_TYPES = new Class[]{
			ChampionEnemy.Blazing.class, ChampionEnemy.Projecting.class, ChampionEnemy.AntiMagic.class,
			ChampionEnemy.Giant.class, ChampionEnemy.Blessed.class, ChampionEnemy.Growing.class
	};

	/** Spawn a champion version of the given monster. Same placement/scaling as handleSpawn; cost is 2× base (handled by overlay). */
	public static String handleSpawnChampion(String monsterName, String username) {
		return handleSpawnChampion(monsterName, username, null, null);
	}

	public static String handleSpawnChampion(String monsterName, String username,
	                                         String forcedMobClassName, String forcedChampClassName) {
		if (Dungeon.hero == null || Dungeon.level == null)
			return "Not in an active run (title/menu)";
		if (!(ShatteredPixelDungeon.scene() instanceof GameScene))
			return "Not in an active run (title/menu)";
		if (!Dungeon.hero.isAlive())
			return "Hero is dead";

		Class<? extends Mob> mobClass = resolveClass(forcedMobClassName, Mob.class);
		if (mobClass == null) {
			mobClass = "elemental".equals(monsterName)
					? Elemental.random()
					: "shaman".equals(monsterName)
					? Shaman.random()
					: mobClassForName(monsterName);
		}
		if (mobClass == null)
			return "Unknown monster";

		Mob mob = Reflection.newInstance(mobClass);
		if (mob == null)
			return "Failed to create monster";

		Class<? extends ChampionEnemy> champClass = resolveClass(forcedChampClassName, ChampionEnemy.class);
		if (champClass == null) {
			champClass = Random.element(CHAMPION_TYPES);
		}

		Buff.affect(mob, ChatSpawned.class);
		Buff.affect(mob, champClass);

		Integer nativeDepth = nativeDepthForChat(monsterName);
		applyChatSpawnParalysis(mob, nativeDepth);
		applyChatSpawnStatScaling(mob, mobClass, nativeDepth);

		int heroPos = Dungeon.hero.pos;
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
			if (Char.hasProp(mob, Char.Property.LARGE) && !Dungeon.level.openSpace[p]) continue;
			candidates.add(p);
		}
		if (candidates.isEmpty())
			return "No space to spawn (hero surrounded or no valid tiles)";

		int cell = Random.element(candidates);
		if (mob.state != mob.PASSIVE) {
			mob.state = mob.WANDERING;
		}
		mob.pos = cell;
		GameScene.add(mob, SPAWN_DELAY);
		ScrollOfTeleportation.appear(mob, cell);
		Dungeon.level.occupyCell(mob);

		lastRolledClass = mobClass.getName();
		lastSecondaryClass = champClass.getName();
		String chatter = (username != null && !username.isEmpty()) ? username : "Chat";
		GLog.p(Messages.get(StreamingCommandHandler.class, "chat_champion_spawned"), chatter, monsterName);
		return null;
	}

	/** Drop gold near the hero. Returns null on success, error message on failure. */
	public static String handleDropGold(int amount, String username) {
		if (Dungeon.hero == null || Dungeon.level == null)
			return "Not in an active run (title/menu)";
		if (!(ShatteredPixelDungeon.scene() instanceof GameScene))
			return "Not in an active run (title/menu)";
		if (!Dungeon.hero.isAlive())
			return "Hero is dead";
		if (amount < 1 || amount > 100)
			return "Invalid amount";

		int heroPos = Dungeon.hero.pos;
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
		if (candidates.isEmpty())
			return "No space to drop gold (hero surrounded)";

		int cell = Random.element(candidates);
		Dungeon.level.drop(new Gold(amount), cell).sprite.drop();

		String chatter = (username != null && !username.isEmpty()) ? username : "Chat";
		GLog.h(Messages.get(StreamingCommandHandler.class, "chat_gold_dropped"), chatter, amount);
		return null;
	}

	/** Virtual Ring of Wealth upgrade level by chapter (stream command). */
	private static int wealthRingLevelForDepth(int depth) {
		if (depth <= 5) return 1;
		if (depth <= 10) return 3;
		if (depth <= 15) return 5;
		if (depth <= 20) return 7;
		return 10;
	}

	/**
	 * Ring of Wealth–style bonus loot for chat: simulates a kill roll from a random current-biome mob,
	 * uses forced ring tier by depth; guarantees at least one consumable-style item if the main pass yields nothing.
	 * Returns comma-separated item titles on success, or ERR:... on failure.
	 */
	public static String handleRingOfWealthDrop(String username) {
		return handleRingOfWealthDrop(username, null);
	}

	public static String handleRingOfWealthDrop(String username, String forcedBundleJson) {
		if (Dungeon.hero == null || Dungeon.level == null)
			return "ERR:Not in an active run (title/menu)";
		if (!(ShatteredPixelDungeon.scene() instanceof GameScene))
			return "ERR:Not in an active run (title/menu)";
		if (!Dungeon.hero.isAlive())
			return "ERR:Hero is dead";

		int heroPos = Dungeon.hero.pos;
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
		if (candidates.isEmpty())
			return "ERR:No space to drop loot (hero surrounded)";

		int cell = Random.element(candidates);

		ArrayList<Item> toDrop = new ArrayList<>();
		boolean usedForced = false;
		if (forcedBundleJson != null && !forcedBundleJson.isEmpty()) {
			try {
				Bundle bundle = Bundle.read(new ByteArrayInputStream(forcedBundleJson.getBytes(StandardCharsets.UTF_8)));
				Collection<Bundlable> items = bundle.getCollection("items");
				if (items != null) {
					for (Bundlable b : items) {
						if (b instanceof Item) {
							toDrop.add((Item) b);
						}
					}
				}
				usedForced = !toDrop.isEmpty();
			} catch (Exception ignored) {
			}
		}

		if (!usedForced) {
			ArrayList<Class<? extends Mob>> rotation = MobSpawner.getMobRotation(Dungeon.depth);
			if (rotation == null || rotation.isEmpty())
				return "ERR:No mob rotation for this depth";

			Class<? extends Mob> mobClass = Random.element(rotation);
			Mob sample = Reflection.newInstance(mobClass);
			if (sample == null)
				return "ERR:Failed to sample mob";

			int rolls = 1;
			if (Char.hasProp(sample, Char.Property.BOSS)) rolls = 15;
			else if (Char.hasProp(sample, Char.Property.MINIBOSS)) rolls = 5;

			int wealthLvl = wealthRingLevelForDepth(Dungeon.depth);
			ArrayList<Item> bonus = RingOfWealth.tryForBonusDrop(Dungeon.hero, rolls, wealthLvl);

			if (bonus != null) {
				toDrop.addAll(bonus);
			}
			if (toDrop.isEmpty()) {
				Item i;
				do {
					i = RingOfWealth.genConsumableDrop(wealthLvl - 1);
				} while (Challenges.isItemBlocked(i));
				toDrop.add(i);
			}

			try {
				Bundle outBundle = new Bundle();
				outBundle.put("items", toDrop);
				lastBundleJson = outBundle.toString();
			} catch (Exception ignored) {
			}
		}

		StringBuilder titles = new StringBuilder();
		for (Item it : toDrop) {
			Dungeon.level.drop(it, cell).sprite.drop();
			if (titles.length() > 0) titles.append(", ");
			titles.append(it.title());
		}
		RingOfWealth.showFlareForBonusDrop(Dungeon.hero.sprite);

		String chatter = (username != null && !username.isEmpty()) ? username : "Chat";
		GLog.p(Messages.get(StreamingCommandHandler.class, "chat_ring_of_wealth"), chatter, titles.toString());
		return titles.toString();
	}

	// All traps that can be chosen for chat spawn. Remove classes from TRAP_BLACKLIST to allow them.
	// Full list (33): Alarm, Blazing, Burning, Chilling, Confusion, Corrosion, Cursing, Disarming,
	// Disintegration, Distortion, Explosive, Flashing, Flock, Frost, Gateway, Geyser, GnollRockfall,
	// Grim, Guardian, Gripping, Ooze, Pitfall, PoisonDart, Rockfall, Shocking, Storm, Summoning,
	// Teleportation, TenguDart, Toxic, Warping, Weakening, WornDart.
	@SuppressWarnings("unchecked")
	private static final Class<? extends Trap>[] CHAT_TRAP_POOL = new Class[]{
			AlarmTrap.class, BlazingTrap.class, BurningTrap.class, ChillingTrap.class, ConfusionTrap.class,
			CorrosionTrap.class, CursingTrap.class, DisarmingTrap.class, DisintegrationTrap.class, DistortionTrap.class,
			ExplosiveTrap.class, FlashingTrap.class, FlockTrap.class, FrostTrap.class, GatewayTrap.class,
			GeyserTrap.class, GnollRockfallTrap.class, GrimTrap.class, GuardianTrap.class, GrippingTrap.class,
			OozeTrap.class, PitfallTrap.class, PoisonDartTrap.class, RockfallTrap.class, ShockingTrap.class,
			StormTrap.class, SummoningTrap.class, TeleportationTrap.class, TenguDartTrap.class, ToxicTrap.class,
			WarpingTrap.class, WeakeningTrap.class, WornDartTrap.class
	};

	/** Default blacklist: instant death, drop to next depth, or very high damage. Add/remove as desired. */
	private static final HashSet<Class<? extends Trap>> TRAP_BLACKLIST = new HashSet<>();
	static {
		TRAP_BLACKLIST.add(GrimTrap.class);           // instant death
		TRAP_BLACKLIST.add(DisintegrationTrap.class); // instant death
		TRAP_BLACKLIST.add(PitfallTrap.class);       // drop to next depth
		TRAP_BLACKLIST.add(ExplosiveTrap.class);     // high damage
		TRAP_BLACKLIST.add(RockfallTrap.class);      // AOE damage
		TRAP_BLACKLIST.add(GnollRockfallTrap.class);// AOE damage
	}

	/** Spawn a random (non-blacklisted) trap near the hero, same placement logic as gold. Returns trap name on success, error message on failure. */
	public static String handleSpawnTrap(String username) {
		return handleSpawnTrap(username, null);
	}

	public static String handleSpawnTrap(String username, String forcedTrapClassName) {
		return handleSpawnTrap(username, forcedTrapClassName, 1, false);
	}

	/**
	 * @param count how many traps to place
	 * @param cluster when true, fill the nearest open tiles instead of a random tile in the radius
	 */
	public static String handleSpawnTrap(String username, String forcedTrapClassName, int count, boolean cluster) {
		if (Dungeon.hero == null || Dungeon.level == null)
			return "ERR:Not in an active run (title/menu)";
		if (!(ShatteredPixelDungeon.scene() instanceof GameScene))
			return "ERR:Not in an active run (title/menu)";
		if (!Dungeon.hero.isAlive())
			return "ERR:Hero is dead";

		ArrayList<Class<? extends Trap>> allowed = new ArrayList<>();
		for (Class<? extends Trap> c : CHAT_TRAP_POOL) {
			if (!TRAP_BLACKLIST.contains(c)) allowed.add(c);
		}
		if (allowed.isEmpty())
			return "ERR:All traps are blacklisted";

		int heroPos = Dungeon.hero.pos;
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
			if (Dungeon.level.traps.get(p) != null) continue;
			candidates.add(p);
		}
		if (candidates.isEmpty())
			return "ERR:No space to place trap (hero surrounded or no valid tiles)";

		int want = Math.max(1, count);
		StringBuilder names = new StringBuilder();
		Class<? extends Trap> lastClass = null;
		int placed = 0;
		while (placed < want && !candidates.isEmpty()) {
			int cell = cluster ? takeClosestCell(candidates, heroPos) : Random.element(candidates);
			if (!cluster) candidates.remove(Integer.valueOf(cell));

			Class<? extends Trap> trapClass = resolveClass(forcedTrapClassName, Trap.class);
			if (trapClass == null || TRAP_BLACKLIST.contains(trapClass)) {
				trapClass = Random.element(allowed);
			}
			Trap trap = Reflection.newInstance(trapClass);
			if (trap == null) break;
			trap.reveal();

			Level.set(cell, Terrain.TRAP);
			Dungeon.level.setTrap(trap, cell);

			lastClass = trapClass;
			if (names.length() > 0) names.append(", ");
			names.append(trap.name());
			placed++;
		}
		if (placed == 0 || lastClass == null)
			return "ERR:No space to place trap (hero surrounded or no valid tiles)";

		lastRolledClass = lastClass.getName();
		String chatter = (username != null && !username.isEmpty()) ? username : "Chat";
		if (placed == 1) {
			GLog.w(Messages.get(StreamingCommandHandler.class, "chat_trap"), chatter, names.toString());
		} else {
			GLog.w(Messages.get(StreamingCommandHandler.class, "chat_traps"), chatter, names.toString());
		}
		return names.toString();
	}

	/** Plant a random seed near the hero. Only works when Barren Land is OFF. Returns plant/seed name on success, ERR:... on failure. */
	public static String handlePlantRandom(String username) {
		return handlePlantRandom(username, null);
	}

	public static String handlePlantRandom(String username, String forcedSeedClassName) {
		if (Dungeon.hero == null || Dungeon.level == null)
			return "ERR:Not in an active run (title/menu)";
		if (!(ShatteredPixelDungeon.scene() instanceof GameScene))
			return "ERR:Not in an active run (title/menu)";
		if (!Dungeon.hero.isAlive())
			return "ERR:Hero is dead";
		if (Dungeon.isChallenged(Challenges.NO_HERBALISM))
			return "ERR:Barren Land is enabled";

		int heroPos = Dungeon.hero.pos;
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
			if (Dungeon.level.pit[p]) continue;
			int terr = Dungeon.level.map[p];
			// Keep to "ground" tiles that Level.plant can convert to GRASS if needed.
			if (terr == Terrain.GRASS || terr == Terrain.HIGH_GRASS || terr == Terrain.FURROWED_GRASS
					|| terr == Terrain.EMPTY || terr == Terrain.EMBERS || terr == Terrain.EMPTY_DECO) {
				candidates.add(p);
			}
		}
		if (candidates.isEmpty())
			return "ERR:No space to plant (need nearby ground tiles)";

		int cell = Random.element(candidates);
		Class<? extends Plant.Seed> seedClass = resolveClass(forcedSeedClassName, Plant.Seed.class);
		Plant.Seed seed = (seedClass != null) ? Reflection.newInstance(seedClass) : null;
		if (seed == null) {
			seed = (Plant.Seed) Generator.randomUsingDefaults(Generator.Category.SEED);
		}
		if (seed == null)
			return "ERR:Failed to choose a seed";

		Dungeon.level.plant(seed, cell);

		lastRolledClass = seed.getClass().getName();
		String seedName = seed.name();
		String chatter = (username != null && !username.isEmpty()) ? username : "Chat";
		GLog.p(Messages.get(StreamingCommandHandler.class, "chat_plant"), chatter, seedName);
		return seedName;
	}

	/** Weighted chat bomb pool (profile "B" + Noisemaker = Arcane weight, Woolly = rare tier, Regrowth = 1). */
	@SuppressWarnings("unchecked")
	private static final Class<? extends Bomb>[] CHAT_BOMB_CLASSES = new Class[]{
			Bomb.class, FrostBomb.class, Firebomb.class, HolyBomb.class, SmokeBomb.class, WoollyBomb.class,
			FlashBangBomb.class, ArcaneBomb.class, Noisemaker.class, ShrapnelBomb.class, RegrowthBomb.class
	};
	private static final float[] CHAT_BOMB_WEIGHTS = new float[]{
			28, 18, 16, 12, 8, 4, 4, 4, 4, 2, 1
	};

	/** Spawn a weighted random lit bomb near the hero. Returns bomb name on success, ERR:... on failure. */
	public static String handleSpawnBomb(String username) {
		return handleSpawnBomb(username, null);
	}

	public static String handleSpawnBomb(String username, String forcedBombClassName) {
		return handleSpawnBomb(username, forcedBombClassName, 1, false);
	}

	/**
	 * @param count how many lit bombs to drop
	 * @param cluster when true, fill the nearest open tiles. A bomb's blast is 1 tile, so a distant drop is a free sidestep.
	 */
	public static String handleSpawnBomb(String username, String forcedBombClassName, int count, boolean cluster) {
		if (Dungeon.hero == null || Dungeon.level == null)
			return "ERR:Not in an active run (title/menu)";
		if (!(ShatteredPixelDungeon.scene() instanceof GameScene))
			return "ERR:Not in an active run (title/menu)";
		if (!Dungeon.hero.isAlive())
			return "ERR:Hero is dead";

		int heroPos = Dungeon.hero.pos;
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
			if (Dungeon.level.pit[p]) continue;
			candidates.add(p);
		}
		if (candidates.isEmpty())
			return "ERR:No space to drop bomb (hero surrounded or no valid tiles)";

		int want = Math.max(1, count);
		StringBuilder names = new StringBuilder();
		Class<? extends Bomb> lastClass = null;
		int placed = 0;
		while (placed < want && !candidates.isEmpty()) {
			int cell = cluster ? takeClosestCell(candidates, heroPos) : Random.element(candidates);
			if (!cluster) candidates.remove(Integer.valueOf(cell));

			Class<? extends Bomb> bombClass = resolveClass(forcedBombClassName, Bomb.class);
			if (bombClass == null) {
				int idx = Random.chances(CHAT_BOMB_WEIGHTS);
				bombClass = CHAT_BOMB_CLASSES[idx];
			}
			Bomb bomb = Reflection.newInstance(bombClass);
			if (bomb == null) break;

			// Light fuse before drop so ItemSprite.link → view(heap) reads glowing() with fuse set (same order as Bomb.onThrow).
			bomb.startFuseAfterDrop(cell);
			Dungeon.level.drop(bomb, cell).sprite.drop();

			lastClass = bombClass;
			if (names.length() > 0) names.append(", ");
			names.append(bomb.name());
			placed++;
		}
		if (placed == 0 || lastClass == null)
			return "ERR:Failed to create bomb";

		lastRolledClass = lastClass.getName();
		String chatter = (username != null && !username.isEmpty()) ? username : "Chat";
		if (placed == 1) {
			GLog.w(Messages.get(StreamingCommandHandler.class, "chat_bomb"), chatter, names.toString());
		} else {
			GLog.w(Messages.get(StreamingCommandHandler.class, "chat_bombs"), chatter, names.toString());
		}
		return names.toString();
	}

	/** Remove and return a random cell tied for closest to {@code heroPos}. */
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

	/** Result of a chat transmute for WebSocket clients (includes original item name). */
	public static final class TransmuteStreamResult {
		public String errorMessage;
		public String originalName;
		public String resultName;
	}

	/**
	 * Transmute a random transmutable item (bag or equipped).
	 * On failure {@link #errorMessage} is set (without an {@code ERR:} prefix).
	 */
	public static TransmuteStreamResult transmuteForStream(String username) {
		TransmuteStreamResult out = new TransmuteStreamResult();
		if (Dungeon.hero == null || Dungeon.level == null) {
			out.errorMessage = "Not in an active run (title/menu)";
			return out;
		}
		if (!(ShatteredPixelDungeon.scene() instanceof GameScene)) {
			out.errorMessage = "Not in an active run (title/menu)";
			return out;
		}
		if (!Dungeon.hero.isAlive()) {
			out.errorMessage = "Hero is dead";
			return out;
		}

		ScrollOfTransmutation.TransmuteResult tr = ScrollOfTransmutation.transmuteOneRandom(Dungeon.hero);
		if (tr == null) {
			out.errorMessage = "No transmutable item (need at least one weapon, armor, ring, artifact, potion, scroll, wand, seed, runestone, or trinket)";
			return out;
		}

		out.resultName = tr.result.name();
		out.originalName = tr.originalName;
		String chatter = (username != null && !username.isEmpty()) ? username : "Chat";
		GLog.p(Messages.get(StreamingCommandHandler.class, "chat_transmuted"), chatter, out.originalName, out.resultName);
		return out;
	}

	/** Transmute a random transmutable item (bag or equipped). Returns new item name on success, error on failure. */
	public static String handleTransmute(String username) {
		TransmuteStreamResult r = transmuteForStream(username);
		if (r.errorMessage != null)
			return "ERR:" + r.errorMessage;
		return r.resultName;
	}

	/** Summon an allied bee next to the hero (lasts 150 turns). Returns "Bee" on success, error on failure. */
	public static String handleSummonBee(String username) {
		if (Dungeon.hero == null || Dungeon.level == null)
			return "ERR:Not in an active run (title/menu)";
		if (!(ShatteredPixelDungeon.scene() instanceof GameScene))
			return "ERR:Not in an active run (title/menu)";
		if (!Dungeon.hero.isAlive())
			return "ERR:Hero is dead";

		if (!Bee.spawnAllyForChat(Dungeon.hero, 150))
			return "ERR:No space for bee (hero surrounded)";

		String chatter = (username != null && !username.isEmpty()) ? username : "Chat";
		GLog.p(Messages.get(StreamingCommandHandler.class, "chat_summoned_bee"), chatter);
		return "Bee";
	}

	/** Ward level by region: sewers +0, prison +3, caves +5, city +7, halls +8. Maps to wand buffedLvl (1 + upgrade). */
	private static int wardWandLevelForDepth(int depth) {
		if (depth <= 5) return 1;   // sewers: +0
		if (depth <= 10) return 4;  // prison: +3
		if (depth <= 15) return 6;   // caves: +5
		if (depth <= 20) return 8;  // city: +7
		return 9;                    // halls: +8
	}

	/** Spawn a ward near the hero (or upgrade existing ward if same tile). Level scales with depth. Returns "Ward" on success, error on failure. */
	public static String handleSpawnWard(String username) {
		if (Dungeon.hero == null || Dungeon.level == null)
			return "ERR:Not in an active run (title/menu)";
		if (!(ShatteredPixelDungeon.scene() instanceof GameScene))
			return "ERR:Not in an active run (title/menu)";
		if (!Dungeon.hero.isAlive())
			return "ERR:Hero is dead";

		int wandLevel = wardWandLevelForDepth(Dungeon.depth);
		int heroPos = Dungeon.hero.pos;
		boolean[] spawnPassable = new boolean[Dungeon.level.length()];
		for (int i = 0; i < spawnPassable.length; i++) {
			spawnPassable[i] = Dungeon.level.passable[i] || Dungeon.level.avoid[i];
		}
		PathFinder.buildDistanceMap(heroPos, spawnPassable, SPAWN_RADIUS);

		// Candidates: passable tiles 1–4 from hero, OR tiles with an existing Ward (for upgrade)
		ArrayList<Integer> candidates = new ArrayList<>();
		for (int p = 0; p < Dungeon.level.length(); p++) {
			int d = PathFinder.distance[p];
			if (d < 1 || d > SPAWN_RADIUS) continue;
			Char ch = Actor.findChar(p);
			if (ch != null && !(ch instanceof WandOfWarding.Ward)) continue;
			if (!Dungeon.level.passable[p] && !Dungeon.level.avoid[p]) continue;
			candidates.add(p);
		}
		if (candidates.isEmpty())
			return "ERR:No space to spawn ward (hero surrounded)";

		int cell = Random.element(candidates);
		Char existing = Actor.findChar(cell);
		String chatter = (username != null && !username.isEmpty()) ? username : "Chat";

		if (existing instanceof WandOfWarding.Ward) {
			WandOfWarding.Ward ward = (WandOfWarding.Ward) existing;
			ward.upgrade(wandLevel);
			ward.sprite.emitter().burst(com.shatteredpixel.shatteredpixeldungeon.effects.MagicMissile.WardParticle.UP, ward.tier);
			GLog.p(Messages.get(StreamingCommandHandler.class, "chat_ward_upgraded"), chatter);
			return "Ward";
		}

		WandOfWarding.spawnWardForChat(cell, wandLevel);
		GLog.p(Messages.get(StreamingCommandHandler.class, "chat_summoned_ward"), chatter);
		return "Ward";
	}

	public static final class CurseStreamResult {
		public String errorMessage;
		public String itemName;
		public boolean temporary;
		public int durationTurns;
	}

	private static final int DEFAULT_CLASS_KIT_CURSE_TURNS = 100;

	/** Curse an equipped item in the given slot. Returns result with item name on success. */
	public static CurseStreamResult curseEquipped(String slot, String username, int classKitDurationTurns) {
		CurseStreamResult out = new CurseStreamResult();
		if (Dungeon.hero == null || Dungeon.level == null) {
			out.errorMessage = "Not in an active run (title/menu)";
			return out;
		}
		if (!(ShatteredPixelDungeon.scene() instanceof GameScene)) {
			out.errorMessage = "Not in an active run (title/menu)";
			return out;
		}
		if (!Dungeon.hero.isAlive()) {
			out.errorMessage = "Hero is dead";
			return out;
		}

		Item item = null;
		String slotName = null;
		if (slot == null) {
			out.errorMessage = "Missing slot";
			return out;
		}
		switch (slot.toLowerCase()) {
			case "weapon":
				KindOfWeapon wep = Dungeon.hero.belongings.weapon();
				if (wep instanceof Weapon && !(wep instanceof MissileWeapon))
					item = (Item) wep;
				slotName = "weapon";
				break;
			case "armor":
				item = Dungeon.hero.belongings.armor();
				slotName = "armor";
				break;
			case "ring":
				item = Dungeon.hero.belongings.ring();
				slotName = "ring";
				break;
			case "artifact":
				item = Dungeon.hero.belongings.artifact();
				slotName = "artifact";
				break;
			case "misc":
				item = Dungeon.hero.belongings.misc();
				slotName = "misc";
				break;
			default:
				out.errorMessage = "Invalid slot";
				return out;
		}

		if (item == null) {
			out.errorMessage = "No item in " + slotName + " slot";
			return out;
		}
		if (item.cursed && item.cursedKnown) {
			out.errorMessage = "Item in " + slotName + " is already cursed";
			return out;
		}

		int duration = Math.max(1, classKitDurationTurns > 0 ? classKitDurationTurns : DEFAULT_CLASS_KIT_CURSE_TURNS);
		boolean temporary = ChatClassKitCurse.isClassKitItem(item);

		if (temporary) {
			ChatClassKitCurse.apply(Dungeon.hero, item, slotName, duration);
		} else {
			if (item instanceof Weapon) {
				((Weapon) item).saveEnchantmentBeforeChatCurse();
			}
			if (item instanceof Armor) {
				((Armor) item).saveGlyphBeforeChatCurse();
			}
			item.cursed = item.cursedKnown = true;
			if (item instanceof Weapon) {
				Weapon w = (Weapon) item;
				w.enchant(Weapon.Enchantment.randomCurse());
			}
			if (item instanceof Armor) {
				Armor a = (Armor) item;
				a.inscribe(Armor.Glyph.randomCurse());
			}
		}

		EquipableItem.equipCursed(Dungeon.hero);
		String chatter = (username != null && !username.isEmpty()) ? username : "Chat";
		String itemName = item.name();
		if (temporary) {
			GLog.n(Messages.get(StreamingCommandHandler.class, "chat_curse_temporary"), chatter, itemName, duration);
		} else {
			GLog.n(Messages.get(StreamingCommandHandler.class, "chat_curse"), chatter, slotName);
		}

		out.itemName = itemName;
		out.temporary = temporary;
		out.durationTurns = temporary ? duration : 0;
		lastCurseSlot = slotName;
		return out;
	}

	/** Curse a random eligible equipped item (tries each slot once, shuffled). */
	public static CurseStreamResult curseEquippedRandom(String username, int classKitDurationTurns) {
		ArrayList<String> slots = new ArrayList<>();
		slots.add("weapon");
		slots.add("armor");
		slots.add("ring");
		slots.add("artifact");
		slots.add("misc");
		Collections.shuffle(slots);
		for (String slot : slots) {
			CurseStreamResult result = curseEquipped(slot, username, classKitDurationTurns);
			if (result.errorMessage == null)
				return result;
		}
		CurseStreamResult fail = new CurseStreamResult();
		fail.errorMessage = "No curseable equipped item (all slots empty or already cursed)";
		return fail;
	}

	/** Spawn random gas (Chaotic Censer at level +3). Returns gas name on success, error message on failure. */
	public static String handleSpawnGas(String username) {
		return handleSpawnGas(username, null);
	}

	@SuppressWarnings("unchecked")
	public static String handleSpawnGas(String username, String forcedGasClassName) {
		if (Dungeon.hero == null || Dungeon.level == null)
			return "ERR:Not in an active run (title/menu)";
		if (!(ShatteredPixelDungeon.scene() instanceof GameScene))
			return "ERR:Not in an active run (title/menu)";
		if (!Dungeon.hero.isAlive())
			return "ERR:Hero is dead";

		Class<? extends Blob> forcedGas = resolveClass(forcedGasClassName, Blob.class);
		Class<? extends Blob>[] outGas = new Class[1];
		String gasName = ChaoticCenser.spawnGasForChat(forcedGas, outGas);
		if (gasName == null)
			return "ERR:No valid cell to spawn gas (need visible tiles 2-6 from hero)";

		if (outGas[0] != null) {
			lastRolledClass = outGas[0].getName();
		}
		String chatter = (username != null && !username.isEmpty()) ? username : "Chat";
		GLog.w(Messages.get(StreamingCommandHandler.class, "chat_gas"), chatter, Messages.titleCase(gasName));
		return gasName;
	}

	/** Cursed wand effect classes excluded from chat (AbortRetryFail, Explosion, FireBall, ForestFire). */
	private static final HashSet<Class<? extends CursedWand.CursedEffect>> WAND_EXCLUDED = new HashSet<>();
	static {
		WAND_EXCLUDED.add(CursedWand.AbortRetryFail.class);
		WAND_EXCLUDED.add(CursedWand.Explosion.class);
		WAND_EXCLUDED.add(CursedWand.FireBall.class);
		WAND_EXCLUDED.add(CursedWand.ForestFire.class);
	}

	/** Callback for async cursed wand result. */
	public interface CursedWandResultCallback {
		void onResult(boolean success, String effectName, int rarity, String error);
	}

	/** Trigger a cursed wand effect (excluding AbortRetryFail, Explosion, FireBall, ForestFire). Async.
	 * @param tier -1 for random, 0=common, 1=uncommon, 2=rare, 3=very_rare */
	public static void handleCursedWand(String username, int tier, CursedWandResultCallback callback) {
		handleCursedWand(username, tier, null, null, 0L, callback);
	}

	public static void handleCursedWand(String username, int tier, String forcedEffectClassName,
	                                    Boolean forcedPositiveOnly, long rngSeed, CursedWandResultCallback callback) {
		if (Dungeon.hero == null || Dungeon.level == null) {
			callback.onResult(false, null, 0, "Not in an active run (title/menu)");
			return;
		}
		if (!(ShatteredPixelDungeon.scene() instanceof GameScene)) {
			callback.onResult(false, null, 0, "Not in an active run (title/menu)");
			return;
		}
		if (!Dungeon.hero.isAlive()) {
			callback.onResult(false, null, 0, "Hero is dead");
			return;
		}

		// Find target cell 2-6 tiles from hero (like gas)
		PathFinder.buildDistanceMap(Dungeon.hero.pos, BArray.not(Dungeon.level.solid, null), 6);
		ArrayList<Integer> candidates = new ArrayList<>();
		for (int i = 0; i < Dungeon.level.length(); i++) {
			if (Dungeon.level.heroFOV[i] && PathFinder.distance[i] != Integer.MAX_VALUE) {
				if (PathFinder.distance[i] >= 2 && PathFinder.distance[i] <= 6) {
					candidates.add(i);
				}
			}
		}
		if (candidates.isEmpty()) {
			callback.onResult(false, null, 0, "No valid target cell (need visible tiles 2-6 from hero)");
			return;
		}

		int targetCell = Random.element(candidates);
		Wand wand = new WandOfMagicMissile();
		wand.level(Dungeon.scalingDepth() / 5);
		Ballistica bolt = new Ballistica(Dungeon.hero.pos, targetCell, Ballistica.MAGIC_BOLT);
		boolean positiveOnly = (forcedPositiveOnly != null)
				? forcedPositiveOnly
				: (Random.Float() < com.shatteredpixel.shatteredpixeldungeon.items.trinkets.WondrousResin.positiveCurseEffectChance());

		int[] outRarity = new int[1];
		CursedWand.CursedEffect effect = null;
		Class<? extends CursedWand.CursedEffect> forcedEffectCls = resolveClass(forcedEffectClassName, CursedWand.CursedEffect.class);
		if (forcedEffectCls != null && !WAND_EXCLUDED.contains(forcedEffectCls)) {
			CursedWand.CursedEffect candidate = Reflection.newInstance(forcedEffectCls);
			if (candidate != null && candidate.valid(wand, Dungeon.hero, bolt, positiveOnly)) {
				effect = candidate;
				outRarity[0] = Math.max(0, tier);
			}
		}
		if (effect == null) {
			effect = CursedWand.randomValidEffectExcluding(
					wand, Dungeon.hero, bolt, positiveOnly, WAND_EXCLUDED, outRarity, tier);
		}

		final CursedWand.CursedEffect chosenEffect = effect;
		final String effectName = chosenEffect.getClass().getSimpleName();
		final String effectClassName = chosenEffect.getClass().getName();
		final boolean posOnlyFinal = positiveOnly;
		final int rarity = outRarity[0];

		Callback apply = new Callback() {
			@Override
			public void call() {
				if (rngSeed != 0L) Random.pushGenerator(rngSeed);
				try {
					chosenEffect.effect(wand, Dungeon.hero, bolt, posOnlyFinal);
				} finally {
					if (rngSeed != 0L) Random.popGenerator();
				}
				String chatter = (username != null && !username.isEmpty()) ? username : "Chat";
				GLog.w(Messages.get(StreamingCommandHandler.class, "chat_wand"), chatter, effectName);
				Dungeon.hero.spend(-1f);
				Talent.onArtifactUsed(Dungeon.hero);
				lastRolledClass = effectClassName;
				lastSecondaryClass = null;
				lastPositiveOnly = posOnlyFinal;
				lastBundleJson = null;
				callback.onResult(true, effectName, rarity, null);
			}
		};
		// Level transitions destroy the hero sprite before the next one is linked.
		if (Dungeon.hero.sprite == null || Dungeon.hero.sprite.parent == null) {
			apply.call();
		} else {
			chosenEffect.FX(wand, Dungeon.hero, bolt, apply);
		}
	}

	/** Use a random scroll like +10 Unstable Spellbook. Returns scroll name on success, error message on failure. */
	public static String handleRandomScroll(String username) {
		return handleRandomScroll(username, null);
	}

	public static String handleRandomScroll(String username, String forcedScrollClassName) {
		if (Dungeon.hero == null || Dungeon.level == null)
			return "ERR:Not in an active run (title/menu)";
		if (!(ShatteredPixelDungeon.scene() instanceof GameScene))
			return "ERR:Not in an active run (title/menu)";
		if (!Dungeon.hero.isAlive())
			return "ERR:Hero is dead";
		if (Dungeon.hero.buff(com.shatteredpixel.shatteredpixeldungeon.actors.buffs.MagicImmune.class) != null)
			return "ERR:Magic immune";
		if (Dungeon.hero.buff(com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Blindness.class) != null)
			return "ERR:Blinded";

		Class<? extends Scroll> forcedScrollCls = resolveClass(forcedScrollClassName, Scroll.class);
		Scroll scroll = (forcedScrollCls != null) ? Reflection.newInstance(forcedScrollCls) : null;
		if (scroll == null) {
			do {
				scroll = (Scroll) Generator.randomUsingDefaults(Generator.Category.SCROLL);
			} while (scroll == null
					|| ((scroll instanceof ScrollOfIdentify || scroll instanceof ScrollOfRemoveCurse
							|| scroll instanceof ScrollOfMagicMapping) && Random.Int(2) == 0)
					|| (scroll instanceof ScrollOfTransmutation));

			// 50% chance for exotic version (like +10 spellbook empowered option)
			if (ExoticScroll.regToExo.containsKey(scroll.getClass()) && Random.Int(2) == 0) {
				scroll = (Scroll) Reflection.newInstance(ExoticScroll.regToExo.get(scroll.getClass()));
			}
		}

		scroll.anonymize();
		scroll.talentChance = 0;
		Scroll.chatScrollNoKill = true;
		try {
			scroll.execute(Dungeon.hero, Scroll.AC_READ);
		} finally {
			Scroll.chatScrollNoKill = false;
		}
		Dungeon.hero.spend(-1f);  // Chat scroll: no turn cost
		Talent.onArtifactUsed(Dungeon.hero);

		lastRolledClass = scroll.getClass().getName();
		String scrollName = scroll.trueName();
		String chatter = (username != null && !username.isEmpty()) ? username : "Chat";
		GLog.p(Messages.get(StreamingCommandHandler.class, "chat_scroll"), chatter, scrollName);
		return scrollName;
	}

	/** Buffs for chat !buff (random choice). Excludes Paralysis, Burning, Poison, Awareness. */
	private static final Class<? extends Buff>[] CHAT_BUFFS = new Class[]{
			Haste.class, Adrenaline.class, Invisibility.class, Levitation.class,
			Barrier.class, Healing.class, Recharging.class, MindVision.class
	};

	/** Debuffs for chat !debuff (random choice). Excludes Paralysis, Burning, Poison. */
	private static final Class<? extends Buff>[] CHAT_DEBUFFS = new Class[]{
			Blindness.class, Weakness.class, Slow.class, Cripple.class,
			Roots.class, Daze.class, Vulnerable.class
	};

	/** Shatter Debuff also rolls Hex and Degrade, which are not their own buttons. */
	public static String rollShatterDebuffClassName() {
		ArrayList<Class<? extends Buff>> pool = new ArrayList<>(java.util.Arrays.asList(CHAT_DEBUFFS));
		pool.add(Hex.class);
		pool.add(Degrade.class);
		return Random.element(pool).getName();
	}

	/** Apply a Shatter debuff roll, including Hex and Degrade. */
	public static String handleShatterDebuff(String username, String forcedClassName) {
		Class<? extends Buff> debuffClass = resolveClass(forcedClassName, Buff.class);
		if (debuffClass == Hex.class) return handleChatHex(username);
		if (debuffClass == Degrade.class) return handleChatDegrade(username);
		return handleChatDebuff(username, forcedClassName);
	}

	/** Apply a random buff to the hero. Returns buff name on success, ERR:... on failure. */
	public static String handleChatBuff(String username) {
		return handleChatBuff(username, null);
	}

	public static String handleChatBuff(String username, String forcedBuffClassName) {
		if (Dungeon.hero == null || Dungeon.level == null)
			return "ERR:Not in an active run (title/menu)";
		if (!(ShatteredPixelDungeon.scene() instanceof GameScene))
			return "ERR:Not in an active run (title/menu)";
		if (!Dungeon.hero.isAlive())
			return "ERR:Hero is dead";

		Class<? extends Buff> buffClass = resolveClass(forcedBuffClassName, Buff.class);
		if (buffClass == null || !java.util.Arrays.asList(CHAT_BUFFS).contains(buffClass)) {
			buffClass = Random.element(CHAT_BUFFS);
		}
		String buffName = Messages.titleCase(buffClass.getSimpleName());

		if (buffClass == Healing.class) {
			int totalHeal = Math.max(1, Math.round(Dungeon.hero.HT * 0.1f));
			int perTick = Math.max(1, totalHeal / 10);
			Healing h = Buff.affect(Dungeon.hero, Healing.class);
			h.setHeal(totalHeal, 0, perTick);
		} else if (buffClass == Barrier.class) {
			int shield = Math.max(1, Math.round(Dungeon.hero.HT * 0.1f));
			Barrier b = Buff.affect(Dungeon.hero, Barrier.class);
			b.setShield(shield);
		} else if (buffClass == Haste.class) {
			Buff.affect(Dungeon.hero, Haste.class, Haste.DURATION);
		} else if (buffClass == Adrenaline.class) {
			Buff.affect(Dungeon.hero, Adrenaline.class, Adrenaline.DURATION);
		} else if (buffClass == Invisibility.class) {
			Buff.affect(Dungeon.hero, Invisibility.class, Invisibility.DURATION);
		} else if (buffClass == Levitation.class) {
			Buff.affect(Dungeon.hero, Levitation.class, Levitation.DURATION);
		} else if (buffClass == Recharging.class) {
			Buff.affect(Dungeon.hero, Recharging.class, 8f);
		} else if (buffClass == MindVision.class) {
			Buff.affect(Dungeon.hero, MindVision.class, MindVision.DURATION);
		}

		lastRolledClass = buffClass.getName();
		String chatter = (username != null && !username.isEmpty()) ? username : "Chat";
		GLog.p(Messages.get(StreamingCommandHandler.class, "chat_buff"), chatter, buffName);
		return buffName;
	}

	/** Apply a random debuff to the hero. Returns debuff name on success, ERR:... on failure. */
	public static String handleChatDebuff(String username) {
		return handleChatDebuff(username, null);
	}

	public static String handleChatDebuff(String username, String forcedDebuffClassName) {
		if (Dungeon.hero == null || Dungeon.level == null)
			return "ERR:Not in an active run (title/menu)";
		if (!(ShatteredPixelDungeon.scene() instanceof GameScene))
			return "ERR:Not in an active run (title/menu)";
		if (!Dungeon.hero.isAlive())
			return "ERR:Hero is dead";

		Class<? extends Buff> debuffClass = resolveClass(forcedDebuffClassName, Buff.class);
		if (debuffClass == null
				|| !java.util.Arrays.asList(CHAT_DEBUFFS).contains(debuffClass)
				|| (debuffClass == Roots.class && Dungeon.hero.flying)) {
			ArrayList<Class<? extends Buff>> pool = new ArrayList<>(java.util.Arrays.asList(CHAT_DEBUFFS));
			do {
				if (pool.isEmpty())
					return "ERR:No debuff could be applied (e.g. Roots fails when flying)";
				debuffClass = Random.element(pool);
				pool.remove(debuffClass);
			} while (debuffClass == Roots.class && Dungeon.hero.flying);
		}

		String debuffName = Messages.titleCase(debuffClass.getSimpleName());

		if (debuffClass == Blindness.class) {
			Buff.affect(Dungeon.hero, Blindness.class, Blindness.DURATION);
		} else if (debuffClass == Weakness.class) {
			Buff.affect(Dungeon.hero, Weakness.class, Weakness.DURATION);
		} else if (debuffClass == Slow.class) {
			Buff.affect(Dungeon.hero, Slow.class, Slow.DURATION);
		} else if (debuffClass == Cripple.class) {
			Buff.affect(Dungeon.hero, Cripple.class, Cripple.DURATION);
		} else if (debuffClass == Roots.class) {
			Buff.affect(Dungeon.hero, Roots.class, Roots.DURATION);
		} else if (debuffClass == Daze.class) {
			Buff.affect(Dungeon.hero, Daze.class, Daze.DURATION);
		} else if (debuffClass == Vulnerable.class) {
			Buff.affect(Dungeon.hero, Vulnerable.class, Vulnerable.DURATION);
		}

		lastRolledClass = debuffClass.getName();
		String chatter = (username != null && !username.isEmpty()) ? username : "Chat";
		GLog.n(Messages.get(StreamingCommandHandler.class, "chat_debuff"), chatter, debuffName);
		return debuffName;
	}

	/** Chat command: heal hero ~15% HP. Returns null on success, ERR:... on failure. */
	public static String handleChatHeal(String username) {
		if (Dungeon.hero == null || Dungeon.level == null)
			return "ERR:Not in an active run (title/menu)";
		if (!(ShatteredPixelDungeon.scene() instanceof GameScene))
			return "ERR:Not in an active run (title/menu)";
		if (!Dungeon.hero.isAlive())
			return "ERR:Hero is dead";

		int totalHeal = Math.max(1, Math.round(Dungeon.hero.HT * 0.15f));
		int perTick = Math.max(1, totalHeal / 10);
		Healing h = Buff.affect(Dungeon.hero, Healing.class);
		h.setHeal(totalHeal, 0, perTick);

		String chatter = (username != null && !username.isEmpty()) ? username : "Chat";
		GLog.p(Messages.get(StreamingCommandHandler.class, "chat_buff"), chatter, "Healing");
		return "Healing";
	}

	/**
	 * Streamer apply: set hero customName quietly (no GLog).
	 * Returns the applied name on success, ERR:... on failure.
	 */
	public static String handleSetHeroName(String name) {
		if (Dungeon.hero == null || Dungeon.level == null)
			return "ERR:Not in an active run (title/menu)";
		if (!(ShatteredPixelDungeon.scene() instanceof GameScene))
			return "ERR:Not in an active run (title/menu)";
		if (!Dungeon.hero.isAlive())
			return "ERR:Hero is dead";

		String cleaned = name != null ? name.trim() : "";
		cleaned = cleaned.replace("\n", "").replace("\r", "");
		if (cleaned.isEmpty())
			return "ERR:Empty name";
		if (cleaned.length() > 20)
			cleaned = cleaned.substring(0, 20);

		Dungeon.hero.customName = cleaned;
		return cleaned;
	}

	/** Chat command: remove one random negative buff. Returns buff name on success, ERR:... on failure. */
	public static String handleChatCleanse(String username) {
		return handleChatCleanse(username, null);
	}

	public static String handleChatCleanse(String username, String preferredBuffClassName) {
		if (Dungeon.hero == null || Dungeon.level == null)
			return "ERR:Not in an active run (title/menu)";
		if (!(ShatteredPixelDungeon.scene() instanceof GameScene))
			return "ERR:Not in an active run (title/menu)";
		if (!Dungeon.hero.isAlive())
			return "ERR:Hero is dead";

		ArrayList<Buff> negatives = new ArrayList<>();
		Buff preferred = null;
		for (Buff b : Dungeon.hero.buffs()) {
			if (b.type == Buff.buffType.NEGATIVE) {
				negatives.add(b);
				if (preferred == null && preferredBuffClassName != null
						&& b.getClass().getName().equals(preferredBuffClassName)) {
					preferred = b;
				}
			}
		}
		if (negatives.isEmpty())
			return "ERR:No debuff to remove";

		Buff toRemove = (preferred != null) ? preferred : Random.element(negatives);
		lastRolledClass = toRemove.getClass().getName();
		String buffName = Messages.titleCase(toRemove.getClass().getSimpleName());
		toRemove.detach();

		String chatter = (username != null && !username.isEmpty()) ? username : "Chat";
		GLog.p(Messages.get(StreamingCommandHandler.class, "chat_cleanse"), chatter, buffName);
		return buffName;
	}

	/** Chat command: drop dewdrop near hero. Returns "Dewdrop" on success, ERR:... on failure. */
	public static String handleChatDew(String username) {
		if (Dungeon.hero == null || Dungeon.level == null)
			return "ERR:Not in an active run (title/menu)";
		if (!(ShatteredPixelDungeon.scene() instanceof GameScene))
			return "ERR:Not in an active run (title/menu)";
		if (!Dungeon.hero.isAlive())
			return "ERR:Hero is dead";

		int heroPos = Dungeon.hero.pos;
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
		if (candidates.isEmpty())
			return "ERR:No space to drop dewdrop (hero surrounded)";

		int cell = Random.element(candidates);
		Dungeon.level.drop(new Dewdrop(), cell, true).sprite.drop();

		String chatter = (username != null && !username.isEmpty()) ? username : "Chat";
		GLog.h(Messages.get(StreamingCommandHandler.class, "chat_dew"), chatter);
		return "Dewdrop";
	}

	/** Chat command: summon a corrupted (allied) enemy from the current biome. Boss floors allowed. Returns mob name on success, ERR:... on failure. */
	public static String handleChatCorruptAlly(String username) {
		return handleChatCorruptAlly(username, null);
	}

	public static String handleChatCorruptAlly(String username, String forcedMobClassName) {
		if (Dungeon.hero == null || Dungeon.level == null)
			return "ERR:Not in an active run (title/menu)";
		if (!(ShatteredPixelDungeon.scene() instanceof GameScene))
			return "ERR:Not in an active run (title/menu)";
		if (!Dungeon.hero.isAlive())
			return "ERR:Hero is dead";

		Class<? extends Mob> mobClass = resolveClass(forcedMobClassName, Mob.class);
		if (mobClass == null) {
			ArrayList<Class<? extends Mob>> rotation = MobSpawner.getMobRotation(Dungeon.depth);
			ArrayList<Class<? extends Mob>> corruptible = new ArrayList<>();
			for (Class<? extends Mob> cl : rotation) {
				Mob test = Reflection.newInstance(cl);
				if (test != null && !test.isImmune(Corruption.class))
					corruptible.add(cl);
			}
			if (corruptible.isEmpty())
				return "ERR:No corruptible mob in this biome";

			mobClass = Random.element(corruptible);
		}
		Mob mob = Reflection.newInstance(mobClass);
		if (mob == null)
			return "ERR:Failed to create mob";

		Buff.affect(mob, ChatSpawned.class);

		Integer nativeDepth = PactRoster.nativeDepth(mobClass);
		applyChatSpawnStatScaling(mob, mobClass, nativeDepth);

		int heroPos = Dungeon.hero.pos;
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
			if (Char.hasProp(mob, Char.Property.LARGE) && !Dungeon.level.openSpace[p]) continue;
			candidates.add(p);
		}
		if (candidates.isEmpty())
			return "ERR:No space to spawn (hero surrounded or no valid tiles)";

		int cell = Random.element(candidates);
		if (mob.state != mob.PASSIVE) {
			mob.state = mob.WANDERING;
		}
		mob.pos = cell;
		GameScene.add(mob, SPAWN_DELAY);
		ScrollOfTeleportation.appear(mob, cell);
		Dungeon.level.occupyCell(mob);

		Corruption.corruptionHeal(mob);
		Buff.affect(mob, Corruption.class);

		lastRolledClass = mobClass.getName();
		String mobName = mob.name();
		String chatter = (username != null && !username.isEmpty()) ? username : "Chat";
		GLog.p(Messages.get(StreamingCommandHandler.class, "chat_corrupt_ally"), chatter, mobName);
		return mobName;
	}

	/** Chat command: apply Hex debuff. Returns "Hex" on success, ERR:... on failure. */
	public static String handleChatHex(String username) {
		if (Dungeon.hero == null || Dungeon.level == null)
			return "ERR:Not in an active run (title/menu)";
		if (!(ShatteredPixelDungeon.scene() instanceof GameScene))
			return "ERR:Not in an active run (title/menu)";
		if (!Dungeon.hero.isAlive())
			return "ERR:Hero is dead";

		Buff.affect(Dungeon.hero, Hex.class, Hex.DURATION);

		String chatter = (username != null && !username.isEmpty()) ? username : "Chat";
		GLog.n(Messages.get(StreamingCommandHandler.class, "chat_hex"), chatter);
		return "Hex";
	}

	/** Chat command: apply Degrade debuff. Returns "Degrade" on success, ERR:... on failure. */
	public static String handleChatDegrade(String username) {
		if (Dungeon.hero == null || Dungeon.level == null)
			return "ERR:Not in an active run (title/menu)";
		if (!(ShatteredPixelDungeon.scene() instanceof GameScene))
			return "ERR:Not in an active run (title/menu)";
		if (!Dungeon.hero.isAlive())
			return "ERR:Hero is dead";

		Buff.affect(Dungeon.hero, Degrade.class, Degrade.DURATION);

		String chatter = (username != null && !username.isEmpty()) ? username : "Chat";
		GLog.n(Messages.get(StreamingCommandHandler.class, "chat_degrade"), chatter);
		return "Degrade";
	}

	/** Subclass/core mechanics that !sabotage must not strip (e.g. monk energy, combo, duelist charges). */
	private static boolean isSabotageProtected(Buff b) {
		if (b.revivePersists) return true;
		if (b instanceof ActionIndicator.Action) return true;
		if (b instanceof Fury) return true;
		return false;
	}

	/** Chat command: remove one random positive buff. Returns buff name on success, ERR:... on failure. */
	public static String handleChatSabotage(String username) {
		return handleChatSabotage(username, null);
	}

	public static String handleChatSabotage(String username, String preferredBuffClassName) {
		if (Dungeon.hero == null || Dungeon.level == null)
			return "ERR:Not in an active run (title/menu)";
		if (!(ShatteredPixelDungeon.scene() instanceof GameScene))
			return "ERR:Not in an active run (title/menu)";
		if (!Dungeon.hero.isAlive())
			return "ERR:Hero is dead";

		ArrayList<Buff> positives = new ArrayList<>();
		Buff preferred = null;
		for (Buff b : Dungeon.hero.buffs()) {
			if (b.type == Buff.buffType.POSITIVE
					&& b.icon() != BuffIndicator.NONE
					&& !isSabotageProtected(b)) {
				positives.add(b);
				if (preferred == null && preferredBuffClassName != null
						&& b.getClass().getName().equals(preferredBuffClassName)) {
					preferred = b;
				}
			}
		}
		if (positives.isEmpty())
			return "ERR:No visible buff to remove";

		Buff toRemove = (preferred != null) ? preferred : Random.element(positives);
		lastRolledClass = toRemove.getClass().getName();
		String buffName = Messages.titleCase(toRemove.getClass().getSimpleName());
		toRemove.detach();

		String chatter = (username != null && !username.isEmpty()) ? username : "Chat";
		GLog.n(Messages.get(StreamingCommandHandler.class, "chat_sabotage"), chatter, buffName);
		return buffName;
	}

	/**
	 * Executes a chat command mirrored from the Play Along host, using shared RNG and forced roll outcomes.
	 */
	public static void executeMirroredChatCommand(PlayAlongProtocol.ChatCommandPayload p) {
		if (p == null || p.command == null) return;
		if ("spawn_scale_config".equals(p.command)) {
			if (p.bundleJson != null && !p.bundleJson.isEmpty()) {
				try {
					JsonObject obj = JsonParser.parseString(p.bundleJson).getAsJsonObject();
					handleSpawnScaleConfig(obj);
				} catch (Throwable ignored) {
				}
			}
			return;
		}
		if (Dungeon.hero == null || Dungeon.level == null) return;
		if (!(ShatteredPixelDungeon.scene() instanceof GameScene)) return;
		if (!Dungeon.hero.isAlive()) return;

		if (p.rngSeed != 0L) Random.pushGenerator(p.rngSeed);
		try {
			switch (p.command) {
				case "spawn":
					handleSpawn(p.monster, p.username, p.rolledClass);
					break;
				case "champion":
					handleSpawnChampion(p.monster, p.username, p.rolledClass, p.secondaryClass);
					break;
				case "gold":
					handleDropGold(p.amount, p.username);
					break;
				case "gas":
					handleSpawnGas(p.username, p.rolledClass);
					break;
				case "curse":
					if (p.slot != null && !p.slot.isEmpty()) {
						CurseStreamResult r = curseEquipped(p.slot, p.username, p.amount);
						if (r.errorMessage != null && "random".equals(p.rolledClass)) {
							curseEquippedRandom(p.username, p.amount);
						}
					} else {
						curseEquippedRandom(p.username, p.amount);
					}
					break;
				case "scroll":
					handleRandomScroll(p.username, p.rolledClass);
					break;
				case "wand":
					handleCursedWand(p.username, p.tier, p.rolledClass, p.positiveOnly, p.rngSeed,
							(ok, effectName, rarity, err) -> {});
					break;
				case "buff":
					handleChatBuff(p.username, p.rolledClass);
					break;
				case "debuff":
					handleChatDebuff(p.username, p.rolledClass);
					break;
				case "trap":
					handleSpawnTrap(p.username, p.rolledClass);
					break;
				case "plant":
					handlePlantRandom(p.username, p.rolledClass);
					break;
				case "bomb":
					handleSpawnBomb(p.username, p.rolledClass);
					break;
				case "transmute":
					transmuteForStream(p.username);
					break;
				case "summon_bee":
					handleSummonBee(p.username);
					break;
				case "ward":
					handleSpawnWard(p.username);
					break;
				case "heal":
					handleChatHeal(p.username);
					break;
				case "cleanse":
					handleChatCleanse(p.username, p.rolledClass);
					break;
				case "dew":
					handleChatDew(p.username);
					break;
				case "corrupt_ally":
					handleChatCorruptAlly(p.username, p.rolledClass);
					break;
				case "hex":
					handleChatHex(p.username);
					break;
				case "degrade":
					handleChatDegrade(p.username);
					break;
				case "sabotage":
					handleChatSabotage(p.username, p.rolledClass);
					break;
				case "ring_of_wealth":
					handleRingOfWealthDrop(p.username, p.bundleJson);
					break;
			}
		} finally {
			if (p.rngSeed != 0L) Random.popGenerator();
		}
	}

	/** Dispatch streamer-only WebSocket commands ({@code streamer_*}). */
	public static String handleStreamerDebug(String command, String username) {
		if (command == null) return "ERR:Missing command";
		switch (command) {
			case "streamer_heal_all": return handleStreamerHealAll(username);
			case "streamer_identify_all": return handleStreamerIdentifyAll(username);
			case "streamer_reveal_map": return handleStreamerRevealMap(username);
			case "streamer_goto_stairs_down": return handleStreamerGotoStairs(username, true);
			case "streamer_goto_stairs_up": return handleStreamerGotoStairs(username, false);
			case "streamer_give_bags": return handleStreamerGiveBags(username);
			case "streamer_catchup_test": return com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongCatchup.debugReport();
			default:
				if (command.startsWith("streamer_catchup_apply_")) {
					return com.shatteredpixel.shatteredpixeldungeon.playalong.PlayAlongCatchup.debugApply(
							command.substring("streamer_catchup_apply_".length()));
				}
				return "ERR:Unknown streamer command: " + command;
		}
	}

	/** Streamer debug: search items + buffs (no run required). Returns matches separated by |. */
	public static String handleStreamerSearchItems(String query, int limit) {
		if (query == null || query.trim().isEmpty())
			return "ERR:Enter a search term";
		limit = Math.max(1, Math.min(limit, 25));
		ArrayList<String> labels = new ArrayList<>();
		for (String s : DebugItemResolver.suggestLabels(query, limit)) {
			labels.add("[item] " + s);
		}
		int remaining = limit - labels.size();
		if (remaining > 0) {
			for (String s : StreamerBuffResolver.suggestLabelsAny(query, remaining)) {
				labels.add("[buff/debuff] " + s);
			}
		}
		if (labels.isEmpty())
			return "ERR:No matches for: " + query.trim();
		return labels.size() + " match(es): " + String.join("|", labels);
	}

	/** Apply a named buff to the hero. duration &lt;= 0 uses each buff's default length. */
	public static String handleStreamerApplyBuff(String buffName, float duration, String username) {
		String err = streamerDebugPrecheck();
		if (err != null) return err;
		if (buffName == null || buffName.trim().isEmpty())
			return "ERR:No buff name";

		Class<? extends Buff> buffClass = StreamerBuffResolver.resolveBuff(buffName);
		if (buffClass == null)
			return "ERR:" + StreamerBuffResolver.unknownBuffMessage(buffName);
		if (StreamerBuffResolver.isDebuff(buffClass))
			return "ERR:" + buffName + " is a debuff; use: debuff " + buffClass.getSimpleName();

		String applied = applyStreamerBuffClass(buffClass, duration);
		GLog.p(Messages.get(StreamingCommandHandler.class, "streamer_buff"), applied);
		if (duration > 0)
			return applied + " (" + (int) duration + " turns)";
		return applied;
	}

	/** Apply a named debuff to the hero. duration &lt;= 0 uses each debuff's default length. */
	public static String handleStreamerApplyDebuff(String debuffName, float duration, String username) {
		String err = streamerDebugPrecheck();
		if (err != null) return err;
		if (debuffName == null || debuffName.trim().isEmpty())
			return "ERR:No debuff name";

		Class<? extends Buff> debuffClass = StreamerBuffResolver.resolveDebuff(debuffName);
		if (debuffClass == null)
			return "ERR:" + StreamerBuffResolver.unknownDebuffMessage(debuffName);
		if (!StreamerBuffResolver.isDebuff(debuffClass))
			return "ERR:" + debuffName + " is a buff; use: buff " + debuffClass.getSimpleName();

		if (debuffClass == Roots.class && Dungeon.hero.flying)
			return "ERR:Roots cannot be applied while flying";

		String applied = applyStreamerDebuffClass(debuffClass, duration);
		GLog.n(Messages.get(StreamingCommandHandler.class, "streamer_debuff"), applied);
		if (duration > 0)
			return applied + " (" + (int) duration + " turns)";
		return applied;
	}

	private static String applyStreamerBuffClass(Class<? extends Buff> buffClass, float duration) {
		Hero hero = Dungeon.hero;
		float d = duration > 0 ? duration : -1f;

		if (buffClass == Healing.class) {
			int totalHeal = Math.max(1, Math.round(hero.HT * 0.1f));
			int perTick = Math.max(1, totalHeal / 10);
			Healing h = Buff.affect(hero, Healing.class);
			h.setHeal(totalHeal, 0, perTick);
		} else if (buffClass == Barrier.class) {
			int shield = Math.max(1, Math.round(hero.HT * 0.1f));
			Barrier b = Buff.affect(hero, Barrier.class);
			b.setShield(shield);
		} else if (buffClass == Haste.class) {
			Buff.affect(hero, Haste.class, d > 0 ? d : Haste.DURATION);
		} else if (buffClass == Adrenaline.class) {
			Buff.affect(hero, Adrenaline.class, d > 0 ? d : Adrenaline.DURATION);
		} else if (buffClass == Invisibility.class) {
			Buff.affect(hero, Invisibility.class, d > 0 ? d : Invisibility.DURATION);
		} else if (buffClass == Levitation.class) {
			Buff.affect(hero, Levitation.class, d > 0 ? d : Levitation.DURATION);
		} else if (buffClass == Recharging.class) {
			Buff.affect(hero, Recharging.class, d > 0 ? d : 8f);
		} else if (buffClass == MindVision.class) {
			Buff.affect(hero, MindVision.class, d > 0 ? d : MindVision.DURATION);
		}
		return Messages.titleCase(buffClass.getSimpleName());
	}

	private static String applyStreamerDebuffClass(Class<? extends Buff> debuffClass, float duration) {
		Hero hero = Dungeon.hero;
		float d = duration > 0 ? duration : -1f;

		if (debuffClass == Blindness.class) {
			Buff.affect(hero, Blindness.class, d > 0 ? d : Blindness.DURATION);
		} else if (debuffClass == Weakness.class) {
			Buff.affect(hero, Weakness.class, d > 0 ? d : Weakness.DURATION);
		} else if (debuffClass == Slow.class) {
			Buff.affect(hero, Slow.class, d > 0 ? d : Slow.DURATION);
		} else if (debuffClass == Cripple.class) {
			Buff.affect(hero, Cripple.class, d > 0 ? d : Cripple.DURATION);
		} else if (debuffClass == Roots.class) {
			Buff.affect(hero, Roots.class, d > 0 ? d : Roots.DURATION);
		} else if (debuffClass == Daze.class) {
			Buff.affect(hero, Daze.class, d > 0 ? d : Daze.DURATION);
		} else if (debuffClass == Vulnerable.class) {
			Buff.affect(hero, Vulnerable.class, d > 0 ? d : Vulnerable.DURATION);
		} else if (debuffClass == Hex.class) {
			Buff.affect(hero, Hex.class, d > 0 ? d : Hex.DURATION);
		} else if (debuffClass == Degrade.class) {
			Buff.affect(hero, Degrade.class, d > 0 ? d : Degrade.DURATION);
		}
		return Messages.titleCase(debuffClass.getSimpleName());
	}

	/** Streamer debug: give item by display or class name. */
	public static String handleStreamerGiveItem(String itemName, int quantity, int level, String username) {
		return PlayerDebugActions.giveItem(itemName, quantity, level);
	}

	/** Streamer debug: give any shop bags the hero does not already have. */
	public static String handleStreamerGiveBags(String username) {
		return PlayerDebugActions.giveBags();
	}

	private static String streamerDebugPrecheck() {
		return PlayerDebugActions.precheck();
	}

	/**
	 * Streamer debug: full heal like a well of healing — removes all debuffs,
	 * cleanses curses on equipped and inventory gear, satisfies hunger, heals to full.
	 */
	public static String handleStreamerHealAll(String username) {
		return PlayerDebugActions.healAll();
	}

	/** Streamer debug: identify all items in inventory and equipment. */
	public static String handleStreamerIdentifyAll(String username) {
		return PlayerDebugActions.identifyAll();
	}

	/** Streamer debug: magic mapping for the current floor (like scroll of magic mapping). */
	public static String handleStreamerRevealMap(String username) {
		return PlayerDebugActions.revealMap();
	}

	/** Streamer debug: teleport to floor exit (down) or entrance (up). */
	public static String handleStreamerGotoStairs(String username, boolean stairsDown) {
		return PlayerDebugActions.gotoStairs(stairsDown);
	}

	/** Streamer debug: set hero level (1–30). */
	public static String handleStreamerSetHeroLevel(int level, String username) {
		return PlayerDebugActions.setHeroLevel(level);
	}

	/** Streamer debug: warp to a dungeon floor (1–26, branch 0). */
	public static String handleStreamerGotoFloor(int depth, String username) {
		return PlayerDebugActions.gotoFloor(depth);
	}

	/** Phase 2: full monster list. Returns null for unknown. */
	private static Class<? extends Mob> mobClassForName(String name) {
		if (name == null) return null;
		switch (name) {
			case "rat":       return Rat.class;
			case "albino":    return Albino.class;
			case "snake":     return Snake.class;
			case "gnoll":     return Gnoll.class;
			case "crab":      return Crab.class;
			case "slime":     return Slime.class;
			case "swarm":     return Swarm.class;
			case "thief":     return Thief.class;
			case "skeleton":  return Skeleton.class;
			case "bat":       return Bat.class;
			case "brute":     return Brute.class;
			case "shaman":    return Shaman.class;
			case "spinner":   return Spinner.class;
			case "dm100":     return DM100.class;
			case "guard":     return Guard.class;
			case "necromancer": return Necromancer.class;
			case "ghoul":     return Ghoul.class;
			case "warlock":   return Warlock.class;
			case "monk":      return Monk.class;
			case "golem":     return Golem.class;
			case "succubus":  return Succubus.class;
			case "eye":       return Eye.class;
			case "scorpio":   return Scorpio.class;
			default:         return null;
		}
	}
}
