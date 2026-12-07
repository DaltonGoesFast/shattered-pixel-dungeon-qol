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
 */

package com.shatteredpixel.shatteredpixeldungeon.playalong;

import com.shatteredpixel.shatteredpixeldungeon.Challenges;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Buff;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroClass;
import com.shatteredpixel.shatteredpixeldungeon.items.Ankh;
import com.shatteredpixel.shatteredpixeldungeon.items.Amulet;
import com.shatteredpixel.shatteredpixeldungeon.items.BrokenSeal;
import com.shatteredpixel.shatteredpixeldungeon.items.Generator;
import com.shatteredpixel.shatteredpixeldungeon.items.Honeypot;
import com.shatteredpixel.shatteredpixeldungeon.items.Item;
import com.shatteredpixel.shatteredpixeldungeon.items.KindofMisc;
import com.shatteredpixel.shatteredpixeldungeon.items.KingsCrown;
import com.shatteredpixel.shatteredpixeldungeon.items.TengusMask;
import com.shatteredpixel.shatteredpixeldungeon.items.Waterskin;
import com.shatteredpixel.shatteredpixeldungeon.items.armor.Armor;
import com.shatteredpixel.shatteredpixeldungeon.items.armor.ClothArmor;
import com.shatteredpixel.shatteredpixeldungeon.items.armor.LeatherArmor;
import com.shatteredpixel.shatteredpixeldungeon.items.armor.MailArmor;
import com.shatteredpixel.shatteredpixeldungeon.items.armor.PlateArmor;
import com.shatteredpixel.shatteredpixeldungeon.items.armor.ScaleArmor;
import com.shatteredpixel.shatteredpixeldungeon.items.artifacts.Artifact;
import com.shatteredpixel.shatteredpixeldungeon.items.artifacts.CloakOfShadows;
import com.shatteredpixel.shatteredpixeldungeon.items.artifacts.HolyTome;
import com.shatteredpixel.shatteredpixeldungeon.items.bags.Bag;
import com.shatteredpixel.shatteredpixeldungeon.items.bombs.Bomb;
import com.shatteredpixel.shatteredpixeldungeon.items.food.Food;
import com.shatteredpixel.shatteredpixeldungeon.items.keys.Key;
import com.shatteredpixel.shatteredpixeldungeon.items.potions.Potion;
import com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfStrength;
import com.shatteredpixel.shatteredpixeldungeon.items.potions.brews.Brew;
import com.shatteredpixel.shatteredpixeldungeon.items.potions.elixirs.Elixir;
import com.shatteredpixel.shatteredpixeldungeon.items.potions.elixirs.ElixirOfMight;
import com.shatteredpixel.shatteredpixeldungeon.items.potions.exotic.ExoticPotion;
import com.shatteredpixel.shatteredpixeldungeon.items.potions.exotic.PotionOfMastery;
import com.shatteredpixel.shatteredpixeldungeon.items.quest.Pickaxe;
import com.shatteredpixel.shatteredpixeldungeon.items.rings.Ring;
import com.shatteredpixel.shatteredpixeldungeon.items.scrolls.Scroll;
import com.shatteredpixel.shatteredpixeldungeon.items.scrolls.ScrollOfUpgrade;
import com.shatteredpixel.shatteredpixeldungeon.items.scrolls.exotic.ExoticScroll;
import com.shatteredpixel.shatteredpixeldungeon.items.scrolls.exotic.ScrollOfEnchantment;
import com.shatteredpixel.shatteredpixeldungeon.items.spells.MagicalInfusion;
import com.shatteredpixel.shatteredpixeldungeon.items.spells.Spell;
import com.shatteredpixel.shatteredpixeldungeon.items.stones.Runestone;
import com.shatteredpixel.shatteredpixeldungeon.items.stones.StoneOfEnchantment;
import com.shatteredpixel.shatteredpixeldungeon.items.trinkets.Trinket;
import com.shatteredpixel.shatteredpixeldungeon.items.trinkets.TrinketCatalyst;
import com.shatteredpixel.shatteredpixeldungeon.items.wands.Wand;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.SpiritBow;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.Weapon;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.melee.MagesStaff;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.melee.MeleeWeapon;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.missiles.MissileWeapon;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.missiles.darts.Dart;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.missiles.darts.TippedDart;
import com.shatteredpixel.shatteredpixeldungeon.plants.Plant;
import com.watabou.utils.Random;
import com.watabou.utils.Reflection;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

/**
 * Scrambles a category-only host kit onto a Play Along catch-up racer.
 * Gear keeps tier and upgrade; potions, scrolls, and seeds keep quantity with a new type.
 */
public final class PlayAlongCatchupKit {

	private PlayAlongCatchupKit() {}

	public static final class CatchupKit {
		public int level = 1;
		public int str = 10;
		public int gold = 0;
		/** Elixir of Might HTBoost.left. 0 means none. */
		public int mightLeft = 0;

		public GearSpec armor;
		public ArrayList<GearSpec> gear = new ArrayList<>();
		public ArrayList<StackSpec> stacks = new ArrayList<>();

		/** -1 when the host does not have this class item. */
		public int staffLevel = -1;
		public boolean staffEnchanted;
		public boolean staffCurseInfusion;
		public boolean staffMastery;
		public int cloakLevel = -1;
		public int tomeLevel = -1;
		public int sealLevel = -1;
		public boolean hasBow;
		public boolean bowEnchanted;
		public boolean bowCurseInfusion;

		public boolean hasContent() {
			return armor != null
					|| (gear != null && !gear.isEmpty())
					|| (stacks != null && !stacks.isEmpty())
					|| staffLevel >= 0
					|| cloakLevel >= 0
					|| tomeLevel >= 0
					|| sealLevel >= 0
					|| hasBow
					|| gold > 0
					|| level > 1
					|| str > 10;
		}
	}

	public static final class GearSpec {
		/** armor, melee, missile, ring, wand, artifact, trinket */
		public String kind = "";
		public int tier;
		/** Item.trueLevel(), not the displayed level that includes infusion. */
		public int upgrade;
		public int quantity = 1;
		public boolean enchanted;
		public boolean curseInfusion;
		public boolean mastery;
		public int resin;
		public int charges = -1;
		public boolean second;
	}

	public static final class StackSpec {
		/**
		 * potion, exotic_potion, scroll, exotic_scroll, seed, stone, tipped_dart,
		 * or copy (exact class in {@link #type}).
		 */
		public String kind = "";
		public int quantity = 1;
		/** Fully-qualified class name when kind is copy. */
		public String type = "";
	}

	/** Categories that are left behind or never copied into the kit. */
	public static boolean skipItem(Item item) {
		if (item == null) return true;
		if (skipClass(item.getClass())) return true;
		// Quest / unique one-offs that are not trinkets or bags
		if (item.unique
				&& !(item instanceof Trinket)
				&& !(item instanceof Ankh)
				&& !(item instanceof Food)
				&& !(item instanceof Bomb)
				&& !(item instanceof Spell)
				&& !(item instanceof Dart)
				&& !(item instanceof Honeypot)
				&& !(item instanceof Honeypot.ShatteredPot)) {
			return true;
		}
		return false;
	}

	/** Type-level skip list. Safe to call from unit tests without constructing items. */
	public static boolean skipClass(Class<?> cls) {
		if (cls == null) return true;
		if (Bag.class.isAssignableFrom(cls)) return true;
		if (Waterskin.class.isAssignableFrom(cls)) return true;
		if (Key.class.isAssignableFrom(cls)) return true;
		if (Amulet.class.isAssignableFrom(cls)) return true;
		if (TengusMask.class.isAssignableFrom(cls) || KingsCrown.class.isAssignableFrom(cls)) return true;
		if (Pickaxe.class.isAssignableFrom(cls)) return true;
		if (MagesStaff.class.isAssignableFrom(cls) || SpiritBow.class.isAssignableFrom(cls)) return true;
		if (CloakOfShadows.class.isAssignableFrom(cls) || HolyTome.class.isAssignableFrom(cls)) return true;
		if (BrokenSeal.class.isAssignableFrom(cls)) return true;
		if (ScrollOfUpgrade.class.isAssignableFrom(cls) || ScrollOfEnchantment.class.isAssignableFrom(cls)) return true;
		if (PotionOfStrength.class.isAssignableFrom(cls) || PotionOfMastery.class.isAssignableFrom(cls)) return true;
		if (MagicalInfusion.class.isAssignableFrom(cls)) return true;
		if (StoneOfEnchantment.class.isAssignableFrom(cls)) return true;
		if (ElixirOfMight.class.isAssignableFrom(cls)) return true;
		if (TrinketCatalyst.class.isAssignableFrom(cls)) return true;
		return false;
	}

	/** Share of the potion/scroll catalog that should be known at this spawn floor. */
	public static float identifyShare(int spawnFloor) {
		return Math.max(0f, Math.min(1f, (spawnFloor - 1) / 15f));
	}

	public static int catalogKnownCount(int catalogSize, int spawnFloor) {
		if (catalogSize <= 0) return 0;
		return Math.round(catalogSize * identifyShare(spawnFloor));
	}

	public static CatchupKit snapshot(Hero hero) {
		if (hero == null || hero.belongings == null) return null;
		CatchupKit kit = new CatchupKit();
		kit.level = Math.max(1, hero.lvl);
		kit.str = Math.max(10, hero.STR);
		kit.gold = Math.max(0, Dungeon.gold);
		ElixirOfMight.HTBoost boost = hero.buff(ElixirOfMight.HTBoost.class);
		if (boost != null) {
			kit.mightLeft = readMightLeft(boost);
		}

		snapshotClassItems(hero, kit);

		for (Item item : hero.belongings) {
			if (skipItem(item)) continue;
			if (item instanceof Armor) {
				if (kit.armor == null && item == hero.belongings.armor) {
					kit.armor = armorSpec((Armor) item);
				} else if (!(item == hero.belongings.armor)) {
					// Loose armor in the bag: treat as gear copy via armor kind
					GearSpec loose = armorSpec((Armor) item);
					GearSpec asGear = new GearSpec();
					asGear.kind = "armor";
					asGear.tier = loose.tier;
					asGear.upgrade = loose.upgrade;
					asGear.enchanted = loose.enchanted;
					asGear.curseInfusion = loose.curseInfusion;
					asGear.mastery = loose.mastery;
					kit.gear.add(asGear);
				}
				continue;
			}
			if (item instanceof MeleeWeapon) {
				kit.gear.add(meleeSpec((MeleeWeapon) item, item == hero.belongings.secondWep));
				continue;
			}
			if (item instanceof MissileWeapon && !(item instanceof Dart && item.getClass() == Dart.class)) {
				if (item instanceof TippedDart) {
					StackSpec stack = new StackSpec();
					stack.kind = "tipped_dart";
					stack.quantity = Math.max(1, item.quantity());
					kit.stacks.add(stack);
				} else if (item instanceof Dart) {
					addCopy(kit, item);
				} else {
					kit.gear.add(missileSpec((MissileWeapon) item));
				}
				continue;
			}
			if (item instanceof Dart) {
				addCopy(kit, item);
				continue;
			}
			if (item instanceof Ring) {
				kit.gear.add(ringSpec((Ring) item));
				continue;
			}
			if (item instanceof Wand) {
				kit.gear.add(wandSpec((Wand) item));
				continue;
			}
			if (item instanceof Artifact) {
				kit.gear.add(artifactSpec((Artifact) item));
				continue;
			}
			if (item instanceof Trinket) {
				kit.gear.add(trinketSpec((Trinket) item));
				continue;
			}
			if (item instanceof Potion && !(item instanceof Elixir || item instanceof Brew)) {
				StackSpec stack = new StackSpec();
				stack.kind = item instanceof ExoticPotion ? "exotic_potion" : "potion";
				stack.quantity = Math.max(1, item.quantity());
				kit.stacks.add(stack);
				continue;
			}
			if (item instanceof Scroll) {
				StackSpec stack = new StackSpec();
				stack.kind = item instanceof ExoticScroll ? "exotic_scroll" : "scroll";
				stack.quantity = Math.max(1, item.quantity());
				kit.stacks.add(stack);
				continue;
			}
			if (item instanceof Plant.Seed) {
				StackSpec stack = new StackSpec();
				stack.kind = "seed";
				stack.quantity = Math.max(1, item.quantity());
				kit.stacks.add(stack);
				continue;
			}
			if (item instanceof Runestone) {
				StackSpec stack = new StackSpec();
				stack.kind = "stone";
				stack.quantity = Math.max(1, item.quantity());
				kit.stacks.add(stack);
				continue;
			}
			if (item instanceof Food
					|| item instanceof Ankh
					|| item instanceof Bomb
					|| item instanceof Honeypot
					|| item instanceof Honeypot.ShatteredPot
					|| item instanceof Spell
					|| item instanceof Elixir
					|| item instanceof Brew) {
				addCopy(kit, item);
			}
			// Liquid metal, resin piles, energy, torches, styli are intentionally omitted.
		}
		return kit;
	}

	private static int readMightLeft(ElixirOfMight.HTBoost boost) {
		// HTBoost.left is private; recover from iconFadePercent: (5-left)/5
		float fade = boost.iconFadePercent();
		int left = Math.round(5f - fade * 5f);
		return Math.max(0, Math.min(5, left));
	}

	private static void snapshotClassItems(Hero hero, CatchupKit kit) {
		if (hero.belongings.weapon instanceof MagesStaff) {
			MagesStaff staff = (MagesStaff) hero.belongings.weapon;
			kit.staffLevel = Math.max(0, staff.trueLevel());
			kit.staffEnchanted = staff.enchantment != null && !staff.enchantment.curse();
			kit.staffCurseInfusion = staff.curseInfusionBonus;
			kit.staffMastery = staff.masteryPotionBonus;
		}
		SpiritBow bow = hero.belongings.getItem(SpiritBow.class);
		if (bow != null) {
			kit.hasBow = true;
			kit.bowEnchanted = bow.enchantment != null && !bow.enchantment.curse();
			kit.bowCurseInfusion = bow.curseInfusionBonus;
		}
		if (hero.belongings.artifact instanceof CloakOfShadows) {
			kit.cloakLevel = Math.max(0, hero.belongings.artifact.trueLevel());
		} else if (hero.belongings.misc instanceof CloakOfShadows) {
			kit.cloakLevel = Math.max(0, ((Artifact) hero.belongings.misc).trueLevel());
		}
		if (hero.belongings.artifact instanceof HolyTome) {
			kit.tomeLevel = Math.max(0, hero.belongings.artifact.trueLevel());
		} else if (hero.belongings.misc instanceof HolyTome) {
			kit.tomeLevel = Math.max(0, ((Artifact) hero.belongings.misc).trueLevel());
		}
		if (hero.belongings.armor != null && hero.belongings.armor.checkSeal() != null) {
			kit.sealLevel = Math.max(0, hero.belongings.armor.checkSeal().trueLevel());
		} else {
			BrokenSeal loose = hero.belongings.getItem(BrokenSeal.class);
			if (loose != null) kit.sealLevel = Math.max(0, loose.trueLevel());
		}
	}

	private static GearSpec armorSpec(Armor armor) {
		GearSpec spec = new GearSpec();
		spec.kind = "armor";
		spec.tier = Math.max(1, Math.min(5, armor.tier));
		int level = armor.trueLevel();
		BrokenSeal seal = armor.checkSeal();
		if (seal != null && seal.trueLevel() > 0) {
			level = Math.max(0, level - 1);
		}
		spec.upgrade = level;
		spec.enchanted = armor.glyph != null && !armor.glyph.curse();
		spec.curseInfusion = armor.curseInfusionBonus;
		spec.mastery = armor.masteryPotionBonus;
		return spec;
	}

	private static GearSpec meleeSpec(MeleeWeapon weapon, boolean second) {
		GearSpec spec = new GearSpec();
		spec.kind = "melee";
		spec.tier = Math.max(1, Math.min(5, weapon.tier));
		spec.upgrade = weapon.trueLevel();
		spec.quantity = Math.max(1, weapon.quantity());
		spec.enchanted = weapon.enchantment != null && !weapon.enchantment.curse();
		spec.curseInfusion = weapon.curseInfusionBonus;
		spec.mastery = weapon.masteryPotionBonus;
		spec.second = second;
		return spec;
	}

	private static GearSpec missileSpec(MissileWeapon weapon) {
		GearSpec spec = new GearSpec();
		spec.kind = "missile";
		spec.tier = Math.max(1, Math.min(5, weapon.tier));
		spec.upgrade = weapon.trueLevel();
		spec.quantity = Math.max(1, weapon.quantity());
		spec.enchanted = weapon.enchantment != null && !weapon.enchantment.curse();
		spec.curseInfusion = weapon.curseInfusionBonus;
		spec.mastery = weapon.masteryPotionBonus;
		return spec;
	}

	private static GearSpec ringSpec(Ring ring) {
		GearSpec spec = new GearSpec();
		spec.kind = "ring";
		spec.upgrade = ring.trueLevel();
		return spec;
	}

	private static GearSpec wandSpec(Wand wand) {
		GearSpec spec = new GearSpec();
		spec.kind = "wand";
		spec.upgrade = wand.trueLevel();
		spec.curseInfusion = wand.curseInfusionBonus;
		spec.resin = Math.max(0, wand.resinBonus);
		spec.charges = Math.max(0, wand.curCharges);
		return spec;
	}

	private static GearSpec artifactSpec(Artifact artifact) {
		GearSpec spec = new GearSpec();
		spec.kind = "artifact";
		spec.upgrade = artifact.trueLevel();
		return spec;
	}

	private static GearSpec trinketSpec(Trinket trinket) {
		GearSpec spec = new GearSpec();
		spec.kind = "trinket";
		spec.upgrade = trinket.trueLevel();
		return spec;
	}

	private static void addCopy(CatchupKit kit, Item item) {
		StackSpec stack = new StackSpec();
		stack.kind = "copy";
		stack.quantity = Math.max(1, item.quantity());
		stack.type = item.getClass().getName();
		kit.stacks.add(stack);
	}

	/**
	 * Applies a scrambled kit. Caller ensures bags are not yet granted; this method
	 * grants bags, scrambled gear, consumables, identification, and mastery items.
	 */
	public static void apply(Hero hero, CatchupKit kit, String boss, int spawnFloor, int bagDepth, long rngSeed) {
		if (hero == null || kit == null) return;
		Random.pushGenerator(rngSeed);
		try {
			applyStats(hero, kit);
			raiseClassItems(hero, kit);
			clearReplaceable(hero);
			PlayAlongCatchup.ensureBags(hero.belongings.backpack, bagDepth);
			ArrayList<Class<? extends Potion>> bagPotions = new ArrayList<>();
			ArrayList<Class<? extends Scroll>> bagScrolls = new ArrayList<>();
			giveArmor(hero, kit.armor, kit.sealLevel);
			giveGear(hero, kit.gear);
			giveStacks(hero, kit.stacks, bagPotions, bagScrolls);
			Dungeon.gold = Math.max(0, kit.gold);
			identifyCatalog(spawnFloor, bagPotions, bagScrolls);
			PlayAlongCatchup.giveMasteryItems(hero, boss,
					kit.armor != null ? kit.armor.tier : 1);
			PlayAlongCatchup.tuckIntoBags(hero.belongings.backpack);
			hero.updateHT(true);
			hero.HP = hero.HT;
		} finally {
			Random.popGenerator();
		}
	}

	private static void applyStats(Hero hero, CatchupKit kit) {
		hero.setLevelForDebug(Math.max(1, kit.level));
		hero.STR = Math.max(10, Math.min(20, kit.str));
		ElixirOfMight.HTBoost existing = hero.buff(ElixirOfMight.HTBoost.class);
		if (existing != null) {
			existing.detach();
		}
		if (kit.mightLeft > 0) {
			ElixirOfMight.HTBoost boost = Buff.affect(hero, ElixirOfMight.HTBoost.class);
			boost.reset();
			// Tick down from 5 to the snapshotted remaining duration without level-up side effects.
			for (int i = 5; i > kit.mightLeft; i--) {
				boost.onLevelUp();
			}
		}
		hero.updateHT(false);
		hero.HP = hero.HT;
	}

	private static void raiseClassItems(Hero hero, CatchupKit kit) {
		if (hero.belongings.weapon instanceof MagesStaff && kit.staffLevel >= 0) {
			MagesStaff staff = (MagesStaff) hero.belongings.weapon;
			while (staff.trueLevel() < kit.staffLevel) {
				staff.upgrade(false);
			}
			staff.cursed = false;
			staff.curseInfusionBonus = kit.staffCurseInfusion;
			staff.masteryPotionBonus = kit.staffMastery;
			if (kit.staffEnchanted) {
				enchantWeapon(staff);
			} else {
				staff.enchantment = null;
			}
			rerollStaffWand(staff);
			staff.identify();
		}
		if (kit.hasBow) {
			SpiritBow bow = hero.belongings.getItem(SpiritBow.class);
			if (bow != null) {
				bow.cursed = false;
				bow.curseInfusionBonus = kit.bowCurseInfusion;
				if (kit.bowEnchanted) enchantWeapon(bow);
				else bow.enchantment = null;
				bow.identify();
			}
		}
		raiseArtifact(hero, CloakOfShadows.class, kit.cloakLevel);
		raiseArtifact(hero, HolyTome.class, kit.tomeLevel);
	}

	private static void raiseArtifact(Hero hero, Class<? extends Artifact> type, int level) {
		if (level < 0) return;
		Artifact artifact = null;
		if (type.isInstance(hero.belongings.artifact)) artifact = hero.belongings.artifact;
		else if (type.isInstance(hero.belongings.misc)) artifact = (Artifact) hero.belongings.misc;
		else artifact = hero.belongings.getItem(type);
		if (artifact == null) return;
		artifact.raiseForDropIn(level);
		artifact.cursed = false;
		artifact.identify();
	}

	private static void rerollStaffWand(MagesStaff staff) {
		Wand n;
		Class<? extends Wand> current = staff.wandClass();
		do {
			n = (Wand) Reflection.newInstance(
					Generator.Category.WAND.classes[Random.Int(Generator.Category.WAND.classes.length)]);
		} while (n == null || Challenges.isItemBlocked(n) || (current != null && n.getClass() == current));
		n.level(0);
		n.cursed = false;
		n.identify();
		staff.imbueWand(n, null);
	}

	private static void clearReplaceable(Hero hero) {
		// Unequip non-class misc gear so scrambled rings/artifacts can fill slots.
		if (hero.belongings.ring != null) {
			hero.belongings.ring = null;
		}
		if (hero.belongings.misc != null
				&& !(hero.belongings.misc instanceof CloakOfShadows)
				&& !(hero.belongings.misc instanceof HolyTome)) {
			hero.belongings.misc = null;
		}
		if (hero.belongings.artifact != null
				&& !(hero.belongings.artifact instanceof CloakOfShadows)
				&& !(hero.belongings.artifact instanceof HolyTome)) {
			hero.belongings.artifact = null;
		}
		if (hero.belongings.secondWep != null) {
			hero.belongings.secondWep = null;
		}
		if (hero.belongings.weapon != null
				&& !(hero.belongings.weapon instanceof MagesStaff)) {
			hero.belongings.weapon = null;
		}

		Bag pack = hero.belongings.backpack;
		if (pack == null) return;
		for (Item item : new ArrayList<>(pack.items)) {
			if (item instanceof Bag || item instanceof Waterskin || item instanceof SpiritBow) continue;
			if (item instanceof CloakOfShadows || item instanceof HolyTome) continue;
			pack.items.remove(item);
		}
		// Also clear nested bag contents that came from the starter kit.
		for (Item item : new ArrayList<>(pack.items)) {
			if (item instanceof Bag) {
				Bag bag = (Bag) item;
				for (Item nested : new ArrayList<>(bag.items)) {
					if (nested instanceof Waterskin || nested instanceof SpiritBow) continue;
					bag.items.remove(nested);
				}
			}
		}
	}

	private static void giveArmor(Hero hero, GearSpec spec, int sealLevel) {
		if (spec == null) return;
		Armor armor = armorFor(spec.tier);
		if (armor == null) return;
		BrokenSeal seal = null;
		if (hero.belongings.armor != null) {
			seal = hero.belongings.armor.detachSeal();
		}
		armor.level(Math.max(0, spec.upgrade));
		armor.cursed = false;
		armor.augment = Armor.Augment.NONE;
		armor.curseInfusionBonus = spec.curseInfusion;
		armor.masteryPotionBonus = spec.mastery;
		armor.glyphHardened = false;
		if (spec.enchanted) {
			Armor.Glyph glyph;
			do {
				glyph = Armor.Glyph.random();
			} while (glyph != null && glyph.curse());
			armor.inscribe(glyph);
		} else {
			armor.inscribe(null);
		}
		armor.identify();
		hero.belongings.armor = armor;
		armor.activate(hero);
		if (hero.heroClass == HeroClass.WARRIOR) {
			if (seal == null) seal = new BrokenSeal();
			if (sealLevel >= 0) {
				seal.level(0);
				while (seal.trueLevel() < sealLevel) {
					seal.upgrade();
				}
			}
			armor.affixSeal(seal);
		}
	}

	private static void giveGear(Hero hero, ArrayList<GearSpec> gear) {
		if (gear == null) return;
		boolean weaponSlotTaken = hero.belongings.weapon instanceof MagesStaff;

		for (GearSpec spec : gear) {
			if (spec == null || spec.kind == null) continue;
			String kind = spec.kind.toLowerCase(Locale.ROOT);
			switch (kind) {
				case "melee": {
					MeleeWeapon weapon = randomMelee(spec.tier);
					if (weapon == null) break;
					prepareWeapon(weapon, spec);
					if (spec.second && hero.belongings.secondWep == null
							&& hero.heroClass == HeroClass.DUELIST) {
						hero.belongings.secondWep = weapon;
						weapon.activate(hero);
					} else if (!weaponSlotTaken) {
						hero.belongings.weapon = weapon;
						weapon.activate(hero);
						weaponSlotTaken = true;
					} else {
						weapon.collect();
					}
					break;
				}
				case "missile": {
					MissileWeapon missile = randomMissile(spec.tier);
					if (missile == null) break;
					prepareWeapon(missile, spec);
					missile.quantity(Math.max(1, spec.quantity));
					missile.collect();
					break;
				}
				case "ring": {
					Ring ring = randomRing();
					if (ring == null) break;
					ring.level(Math.max(0, spec.upgrade));
					ring.cursed = false;
					ring.identify();
					wearMisc(hero, ring);
					break;
				}
				case "wand": {
					Wand wand = randomWand();
					if (wand == null) break;
					wand.level(Math.max(0, spec.upgrade));
					wand.cursed = false;
					wand.curseInfusionBonus = spec.curseInfusion;
					wand.resinBonus = Math.max(0, spec.resin);
					wand.updateLevel();
					if (spec.charges >= 0) wand.curCharges = Math.min(spec.charges, wand.maxCharges);
					else wand.curCharges = wand.maxCharges;
					wand.identify();
					wand.collect();
					break;
				}
				case "artifact": {
					Artifact artifact = randomArtifact(hero);
					if (artifact == null) break;
					artifact.cursed = false;
					artifact.raiseForDropIn(Math.max(0, spec.upgrade));
					artifact.identify();
					wearMisc(hero, artifact);
					break;
				}
				case "trinket": {
					Trinket trinket = randomTrinket();
					if (trinket == null) break;
					trinket.level(Math.max(0, Math.min(3, spec.upgrade)));
					trinket.cursed = false;
					trinket.identify();
					trinket.collect();
					break;
				}
				case "armor": {
					Armor armor = armorFor(spec.tier);
					if (armor == null) break;
					armor.level(Math.max(0, spec.upgrade));
					armor.cursed = false;
					armor.augment = Armor.Augment.NONE;
					armor.curseInfusionBonus = spec.curseInfusion;
					armor.masteryPotionBonus = spec.mastery;
					if (spec.enchanted) {
						Armor.Glyph glyph;
						do {
							glyph = Armor.Glyph.random();
						} while (glyph != null && glyph.curse());
						armor.inscribe(glyph);
					} else {
						armor.inscribe(null);
					}
					armor.identify();
					armor.collect();
					break;
				}
				default:
					break;
			}
		}
	}

	private static void prepareWeapon(Weapon weapon, GearSpec spec) {
		weapon.level(Math.max(0, spec.upgrade));
		weapon.cursed = false;
		weapon.augment = Weapon.Augment.NONE;
		weapon.curseInfusionBonus = spec.curseInfusion;
		weapon.masteryPotionBonus = spec.mastery;
		weapon.enchantHardened = false;
		if (spec.enchanted) enchantWeapon(weapon);
		else weapon.enchantment = null;
		weapon.identify();
	}

	private static void enchantWeapon(Weapon weapon) {
		Weapon.Enchantment ench;
		do {
			ench = Weapon.Enchantment.random();
		} while (ench != null && ench.curse());
		weapon.enchant(ench);
	}

	private static void giveStacks(Hero hero,
			ArrayList<StackSpec> stacks,
			ArrayList<Class<? extends Potion>> bagPotions,
			ArrayList<Class<? extends Scroll>> bagScrolls) {
		if (stacks == null) return;
		for (StackSpec stack : stacks) {
			if (stack == null || stack.kind == null) continue;
			int qty = Math.max(1, stack.quantity);
			String kind = stack.kind.toLowerCase(Locale.ROOT);
			Item item = null;
			switch (kind) {
				case "potion":
					item = randomPotion(false);
					if (item != null) bagPotions.add(((Potion) item).getClass());
					break;
				case "exotic_potion":
					item = randomPotion(true);
					if (item instanceof ExoticPotion) {
						Class<? extends Potion> reg = ExoticPotion.exoToReg.get(item.getClass());
						if (reg != null) bagPotions.add(reg);
					}
					break;
				case "scroll":
					item = randomScroll(false);
					if (item != null) bagScrolls.add(((Scroll) item).getClass());
					break;
				case "exotic_scroll":
					item = randomScroll(true);
					if (item instanceof ExoticScroll) {
						Class<? extends Scroll> reg = ExoticScroll.exoToReg.get(item.getClass());
						if (reg != null) bagScrolls.add(reg);
					}
					break;
				case "seed":
					item = randomFrom(Generator.Category.SEED);
					break;
				case "stone":
					item = randomStone();
					break;
				case "tipped_dart":
					item = TippedDart.randomTipped(1);
					break;
				case "copy":
					item = copyOf(stack.type);
					break;
				default:
					break;
			}
			if (item == null) continue;
			if (item.stackable && qty > 1) item.quantity(qty);
			item.identify();
			item.collect();
		}
	}

	private static Item copyOf(String typeName) {
		if (typeName == null || typeName.isEmpty()) return null;
		try {
			Class<?> cls = Class.forName(typeName);
			if (!Item.class.isAssignableFrom(cls)) return null;
			Item item = (Item) Reflection.newInstance(cls);
			if (item == null) return null;
			if (skipItem(item) && !(item instanceof Food) && !(item instanceof Ankh)
					&& !(item instanceof Bomb) && !(item instanceof Spell)
					&& !(item instanceof Dart) && !(item instanceof Honeypot)
					&& !(item instanceof Honeypot.ShatteredPot)
					&& !(item instanceof Elixir) && !(item instanceof Brew)) {
				return null;
			}
			return item;
		} catch (Throwable t) {
			return null;
		}
	}

	static void identifyCatalog(int spawnFloor,
			List<Class<? extends Potion>> bagPotions,
			List<Class<? extends Scroll>> bagScrolls) {
		identifyPotions(spawnFloor, bagPotions);
		identifyScrolls(spawnFloor, bagScrolls);
	}

	private static void identifyPotions(int spawnFloor, List<Class<? extends Potion>> prefer) {
		Class<?>[] classes = Generator.Category.POTION.classes;
		if (classes == null || classes.length == 0) return;
		int need = catalogKnownCount(classes.length, spawnFloor);
		if (need <= 0) return;
		ArrayList<Class<? extends Potion>> order = new ArrayList<>();
		HashSet<Class<? extends Potion>> seen = new HashSet<>();
		if (prefer != null) {
			for (Class<? extends Potion> type : prefer) {
				Class<? extends Potion> reg = regularPotion(type);
				if (reg != null && seen.add(reg)) order.add(reg);
			}
		}
		ArrayList<Class<? extends Potion>> rest = new ArrayList<>();
		for (Class<?> cls : classes) {
			if (cls == null || !Potion.class.isAssignableFrom(cls)) continue;
			@SuppressWarnings("unchecked")
			Class<? extends Potion> type = (Class<? extends Potion>) cls;
			if (seen.add(type)) rest.add(type);
		}
		Collections.shuffle(rest, new java.util.Random(Random.Long()));
		order.addAll(rest);
		for (int i = 0; i < need && i < order.size(); i++) {
			Potion p = Reflection.newInstance(order.get(i));
			if (p != null) p.setKnown();
		}
	}

	private static void identifyScrolls(int spawnFloor, List<Class<? extends Scroll>> prefer) {
		Class<?>[] classes = Generator.Category.SCROLL.classes;
		if (classes == null || classes.length == 0) return;
		int need = catalogKnownCount(classes.length, spawnFloor);
		if (need <= 0) return;
		ArrayList<Class<? extends Scroll>> order = new ArrayList<>();
		HashSet<Class<? extends Scroll>> seen = new HashSet<>();
		if (prefer != null) {
			for (Class<? extends Scroll> type : prefer) {
				Class<? extends Scroll> reg = regularScroll(type);
				if (reg != null && seen.add(reg)) order.add(reg);
			}
		}
		ArrayList<Class<? extends Scroll>> rest = new ArrayList<>();
		for (Class<?> cls : classes) {
			if (cls == null || !Scroll.class.isAssignableFrom(cls)) continue;
			@SuppressWarnings("unchecked")
			Class<? extends Scroll> type = (Class<? extends Scroll>) cls;
			if (seen.add(type)) rest.add(type);
		}
		Collections.shuffle(rest, new java.util.Random(Random.Long()));
		order.addAll(rest);
		for (int i = 0; i < need && i < order.size(); i++) {
			Scroll s = Reflection.newInstance(order.get(i));
			if (s != null) s.setKnown();
		}
	}

	@SuppressWarnings("unchecked")
	private static Class<? extends Potion> regularPotion(Class<? extends Potion> type) {
		if (type == null) return null;
		if (ExoticPotion.exoToReg.containsKey(type)) {
			return ExoticPotion.exoToReg.get(type);
		}
		return type;
	}

	@SuppressWarnings("unchecked")
	private static Class<? extends Scroll> regularScroll(Class<? extends Scroll> type) {
		if (type == null) return null;
		if (ExoticScroll.exoToReg.containsKey(type)) {
			return ExoticScroll.exoToReg.get(type);
		}
		return type;
	}

	private static Potion randomPotion(boolean exotic) {
		Class<?>[] classes = Generator.Category.POTION.classes;
		if (classes == null || classes.length == 0) return null;
		for (int tries = 0; tries < 40; tries++) {
			Class<?> cls = classes[Random.Int(classes.length)];
			if (cls == null || cls == PotionOfStrength.class) continue;
			if (!Potion.class.isAssignableFrom(cls)) continue;
			if (exotic) {
				Class<? extends ExoticPotion> exo = ExoticPotion.regToExo.get(cls);
				if (exo == null || exo == PotionOfMastery.class) continue;
				Potion p = Reflection.newInstance(exo);
				if (p != null && !Challenges.isItemBlocked(p)) return p;
			} else {
				Potion p = (Potion) Reflection.newInstance(cls);
				if (p != null && !Challenges.isItemBlocked(p)) return p;
			}
		}
		return null;
	}

	private static Scroll randomScroll(boolean exotic) {
		Class<?>[] classes = Generator.Category.SCROLL.classes;
		if (classes == null || classes.length == 0) return null;
		for (int tries = 0; tries < 40; tries++) {
			Class<?> cls = classes[Random.Int(classes.length)];
			if (cls == null || cls == ScrollOfUpgrade.class) continue;
			if (!Scroll.class.isAssignableFrom(cls)) continue;
			if (exotic) {
				Class<? extends ExoticScroll> exo = ExoticScroll.regToExo.get(cls);
				if (exo == null || exo == ScrollOfEnchantment.class) continue;
				Scroll s = Reflection.newInstance(exo);
				if (s != null && !Challenges.isItemBlocked(s)) return s;
			} else {
				Scroll s = (Scroll) Reflection.newInstance(cls);
				if (s != null && !Challenges.isItemBlocked(s)) return s;
			}
		}
		return null;
	}

	private static Item randomFrom(Generator.Category cat) {
		if (cat == null || cat.classes == null || cat.classes.length == 0) return null;
		for (int tries = 0; tries < 40; tries++) {
			Class<?> cls = cat.classes[Random.Int(cat.classes.length)];
			if (cls == null || !Item.class.isAssignableFrom(cls)) continue;
			Item item = (Item) Reflection.newInstance(cls);
			if (item != null && !Challenges.isItemBlocked(item)) return item;
		}
		return null;
	}

	private static Runestone randomStone() {
		for (int tries = 0; tries < 40; tries++) {
			Item item = randomFrom(Generator.Category.STONE);
			if (item instanceof StoneOfEnchantment) continue;
			if (item instanceof Runestone) return (Runestone) item;
		}
		return null;
	}

	private static MeleeWeapon randomMelee(int tier) {
		int t = Math.max(1, Math.min(5, tier));
		Generator.Category cat = Generator.wepTiers[t - 1];
		if (cat.classes == null || cat.classes.length == 0) return null;
		for (int tries = 0; tries < 40; tries++) {
			Class<?> cls = cat.classes[Random.Int(cat.classes.length)];
			if (cls == null || !MeleeWeapon.class.isAssignableFrom(cls)) continue;
			MeleeWeapon w = (MeleeWeapon) Reflection.newInstance(cls);
			if (w != null && !Challenges.isItemBlocked(w)) return w;
		}
		return null;
	}

	private static MissileWeapon randomMissile(int tier) {
		int t = Math.max(1, Math.min(5, tier));
		Generator.Category cat = Generator.misTiers[t - 1];
		if (cat.classes == null || cat.classes.length == 0) return null;
		for (int tries = 0; tries < 40; tries++) {
			Class<?> cls = cat.classes[Random.Int(cat.classes.length)];
			if (cls == null || !MissileWeapon.class.isAssignableFrom(cls)) continue;
			if (cls == Dart.class) continue;
			MissileWeapon w = (MissileWeapon) Reflection.newInstance(cls);
			if (w != null && !Challenges.isItemBlocked(w)) return w;
		}
		return null;
	}

	private static Ring randomRing() {
		Item item = randomFrom(Generator.Category.RING);
		return item instanceof Ring ? (Ring) item : null;
	}

	private static Wand randomWand() {
		Item item = randomFrom(Generator.Category.WAND);
		return item instanceof Wand ? (Wand) item : null;
	}

	private static Artifact randomArtifact(Hero hero) {
		HashSet<Class<? extends Item>> owned = new HashSet<>();
		if (hero.belongings.artifact != null) owned.add(hero.belongings.artifact.getClass());
		if (hero.belongings.misc instanceof Artifact) owned.add(hero.belongings.misc.getClass());
		Class<?>[] classes = Generator.Category.ARTIFACT.classes;
		float[] probs = Generator.Category.ARTIFACT.defaultProbs;
		if (classes == null) return null;
		ArrayList<Class<?>> open = new ArrayList<>();
		for (int i = 0; i < classes.length; i++) {
			if (classes[i] == null || !Artifact.class.isAssignableFrom(classes[i])) continue;
			if (probs != null && i < probs.length && probs[i] <= 0f) continue;
			if (owned.contains(classes[i])) continue;
			open.add(classes[i]);
		}
		if (open.isEmpty()) return null;
		return (Artifact) Reflection.newInstance(open.get(Random.Int(open.size())));
	}

	private static Trinket randomTrinket() {
		Item item = randomFrom(Generator.Category.TRINKET);
		return item instanceof Trinket ? (Trinket) item : null;
	}

	private static void wearMisc(Hero hero, KindofMisc item) {
		if (item instanceof Artifact) {
			if (hero.belongings.artifact == null) {
				hero.belongings.artifact = (Artifact) item;
				item.activate(hero);
				return;
			}
			if (hero.belongings.misc == null) {
				hero.belongings.misc = (Artifact) item;
				item.activate(hero);
				return;
			}
			item.collect();
			return;
		}
		if (item instanceof Ring) {
			if (hero.belongings.ring == null) {
				hero.belongings.ring = (Ring) item;
				item.activate(hero);
				return;
			}
			if (hero.belongings.misc == null) {
				hero.belongings.misc = (Ring) item;
				item.activate(hero);
				return;
			}
			item.collect();
		}
	}

	static Armor armorFor(int tier) {
		switch (Math.max(1, Math.min(5, tier))) {
			case 1: return new ClothArmor();
			case 2: return new LeatherArmor();
			case 3: return new MailArmor();
			case 4: return new ScaleArmor();
			default: return new PlateArmor();
		}
	}

	/** Mixes session and user ids into a stable per-racer scramble seed. */
	public static long scrambleSeed(String sessionId, String userId) {
		return scrambleSeed(sessionId, userId, 0);
	}

	/** Mixes session, user id, and drop-in attempt into a scramble seed so each attempt rolls a new kit. */
	public static long scrambleSeed(String sessionId, String userId, int attempt) {
		String a = sessionId == null ? "" : sessionId;
		String b = userId == null ? "" : userId;
		long seed = 0x9E3779B97F4A7C15L;
		seed ^= a.hashCode() * 0xC2B2AE3D27D4EB4FL;
		seed ^= b.hashCode() * 0x165667B19E3779F9L;
		seed ^= (long) (a + "#" + b).hashCode() << 32;
		if (attempt != 0) {
			long mix = attempt * 0x9E3779B97F4A7C15L;
			mix ^= mix >>> 30;
			mix *= 0xBF58476D1CE4E5B9L;
			mix ^= mix >>> 27;
			mix *= 0x94D049BB133111EBL;
			mix ^= mix >>> 31;
			seed ^= mix;
		}
		return seed;
	}
}
