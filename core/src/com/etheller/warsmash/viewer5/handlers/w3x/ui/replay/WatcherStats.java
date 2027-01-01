package com.etheller.warsmash.viewer5.handlers.w3x.ui.replay;

import java.util.Arrays;

/**
 * What the watcher's panels show of every player: resources, heroes and what is in work. Plain values only, nothing
 * here refers to a live simulation object. The rows and entries are made once and used again, so what is beyond a
 * count is stale.
 */
public final class WatcherStats {
	/** The players that were in the game at its start, in slot order, those who have left included. */
	public int playerCount;
	public PlayerRow[] players = new PlayerRow[0];

	/** Makes room for one more row at the end and returns it as it was left; the caller sets all of it. */
	PlayerRow addPlayer() {
		if (this.playerCount == this.players.length) {
			this.players = Arrays.copyOf(this.players, Math.max(4, this.playerCount * 2));
			for (int i = this.playerCount; i < this.players.length; i++) {
				this.players[i] = new PlayerRow();
			}
		}
		return this.players[this.playerCount++];
	}

	void copyFrom(final WatcherStats other) {
		this.playerCount = 0;
		for (int i = 0; i < other.playerCount; i++) {
			addPlayer().copyFrom(other.players[i]);
		}
	}

	public static final class PlayerRow {
		public int playerIndex = -1;
		public String name;
		/** Player color index. */
		public int color;
		public int team;
		/** Id of the race the player plays, 0 for none known. */
		public int raceId;
		public boolean computer;
		public int gold;
		public int lumber;
		public int foodUsed;
		public int foodCap;
		/** 0 none, 1 low, 2 high. */
		public int upkeepLevel;
		/** In the last minute of the game; -1 for a computer player, which gives no commands. */
		public int actionsPerMinute;
		public int heroCount;
		/** In the order of the hero bar. */
		public HeroRow[] heroes = new HeroRow[0];
		public int productionCount;
		/** Newest last. */
		public ProductionEntry[] production = new ProductionEntry[0];
		/** The reader's: how many entries, from the first on, are those of the read before. */
		int knownProduction;

		HeroRow addHero() {
			if (this.heroCount == this.heroes.length) {
				this.heroes = Arrays.copyOf(this.heroes, Math.max(4, this.heroCount * 2));
				for (int i = this.heroCount; i < this.heroes.length; i++) {
					this.heroes[i] = new HeroRow();
				}
			}
			return this.heroes[this.heroCount++];
		}

		ProductionEntry addProduction() {
			if (this.productionCount == this.production.length) {
				this.production = Arrays.copyOf(this.production, Math.max(8, this.productionCount * 2));
				for (int i = this.productionCount; i < this.production.length; i++) {
					this.production[i] = new ProductionEntry();
				}
			}
			return this.production[this.productionCount++];
		}

		private void copyFrom(final PlayerRow other) {
			this.playerIndex = other.playerIndex;
			this.name = other.name;
			this.color = other.color;
			this.team = other.team;
			this.raceId = other.raceId;
			this.computer = other.computer;
			this.gold = other.gold;
			this.lumber = other.lumber;
			this.foodUsed = other.foodUsed;
			this.foodCap = other.foodCap;
			this.upkeepLevel = other.upkeepLevel;
			this.actionsPerMinute = other.actionsPerMinute;
			this.heroCount = 0;
			for (int i = 0; i < other.heroCount; i++) {
				addHero().copyFrom(other.heroes[i]);
			}
			this.productionCount = 0;
			for (int i = 0; i < other.productionCount; i++) {
				addProduction().copyFrom(other.production[i]);
			}
		}
	}

	public static final class HeroRow {
		public int handle;
		public int typeId;
		public int level;
		/** 0..1. */
		public float life;
		/** 0..1. */
		public float mana;
		/** Also while it is being revived. */
		public boolean dead;
		/** It is in the queue of a building that brings it back. */
		public boolean reviving;
		/** 0..1, 0 while it waits behind another item of the queue. */
		public float reviveProgress;

		private void copyFrom(final HeroRow other) {
			this.handle = other.handle;
			this.typeId = other.typeId;
			this.level = other.level;
			this.life = other.life;
			this.mana = other.mana;
			this.dead = other.dead;
			this.reviving = other.reviving;
			this.reviveProgress = other.reviveProgress;
		}
	}

	/** Everything of one type that is in work in producers of one type. */
	public static final class ProductionEntry {
		public static final int TRAINING = 0;
		public static final int CONSTRUCTION = 1;
		public static final int RESEARCH = 2;
		/** A building on its way to its higher tier. */
		public static final int UPGRADE = 3;
		public static final int HERO_REVIVAL = 4;

		/** One of the constants above. */
		public int kind;
		/** Rawcode of the unit, the building, the next tier, the revived hero's type or the researched upgrade. */
		public int typeId;
		/** Of a research: how many levels of it the player has already, which is the place of its icon. */
		public int level;
		/** Unit type of the producer; the building itself for one under construction. */
		public int producerTypeId;
		/** Handle of the producer that is furthest. */
		public int producerHandle;
		public int count;
		/** 0..1, the highest of those in the entry. */
		public float progress;
		/** Seconds worked on the one that is furthest, which orders entries first seen together. */
		float elapsed;

		private void copyFrom(final ProductionEntry other) {
			this.kind = other.kind;
			this.typeId = other.typeId;
			this.level = other.level;
			this.producerTypeId = other.producerTypeId;
			this.producerHandle = other.producerHandle;
			this.count = other.count;
			this.progress = other.progress;
			this.elapsed = other.elapsed;
		}
	}
}
