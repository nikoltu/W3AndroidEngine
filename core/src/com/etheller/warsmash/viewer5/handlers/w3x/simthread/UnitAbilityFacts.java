package com.etheller.warsmash.viewer5.handlers.w3x.simthread;

import java.util.Arrays;
import java.util.List;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityEntangledMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityGoldMinable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityOverlayedMine;

/**
 * What the frames need to know of the units' abilities, kept from one frame to the next: going through the abilities of
 * every unit, each an object of its own somewhere in memory, takes longer than any other part of its row. The units are
 * asked for in the order of their handles, so those of the frame before are found by going along.
 */
final class UnitAbilityFacts {
	private CUnit[] units = new CUnit[64];
	private int[] handles = new int[64];
	private int[] changes = new int[64];
	private CAbilityHero[] heroes = new CAbilityHero[64];
	private byte[] mines = new byte[64];
	private int count;

	private CUnit[] nextUnits = new CUnit[64];
	private int[] nextHandles = new int[64];
	private int[] nextChanges = new int[64];
	private CAbilityHero[] nextHeroes = new CAbilityHero[64];
	private byte[] nextMines = new byte[64];
	private int nextCount;
	private int at;

	/** Begins a frame with at most so many units. */
	void begin(final int total) {
		if (this.nextUnits.length < total) {
			final int capacity = Math.max(total, this.nextUnits.length * 2);
			this.nextUnits = new CUnit[capacity];
			this.nextHandles = new int[capacity];
			this.nextChanges = new int[capacity];
			this.nextHeroes = new CAbilityHero[capacity];
			this.nextMines = new byte[capacity];
		}
		this.nextCount = 0;
		this.at = 0;
	}

	/** The next unit of the frame; {@link #hero} and {@link #mine} then answer for it. */
	void next(final CUnit unit) {
		final int handle = unit.getHandleId();
		final int change = unit.getAbilityChanges();
		while ((this.at < this.count) && (this.handles[this.at] < handle)) {
			this.at++;
		}
		final int row = this.nextCount++;
		this.nextUnits[row] = unit;
		this.nextHandles[row] = handle;
		this.nextChanges[row] = change;
		if ((this.at < this.count) && (this.units[this.at] == unit) && (this.changes[this.at] == change)) {
			this.nextHeroes[row] = this.heroes[this.at];
			this.nextMines[row] = this.mines[this.at];
		}
		else {
			this.nextHeroes[row] = unit.getHeroData();
			this.nextMines[row] = mineOf(unit.getAbilities());
		}
	}

	CAbilityHero hero() {
		return this.nextHeroes[this.nextCount - 1];
	}

	/** Which gold mine the abilities make of the unit: 1 one of its own, 2 entangled, 3 another laid over one, 0 none. */
	int mine() {
		return this.nextMines[this.nextCount - 1];
	}

	/** Ends the frame; its units are the ones the next is compared with. */
	void end() {
		final CUnit[] oldUnits = this.units;
		final int[] oldHandles = this.handles;
		final int[] oldChanges = this.changes;
		final CAbilityHero[] oldHeroes = this.heroes;
		final byte[] oldMines = this.mines;
		Arrays.fill(oldUnits, 0, this.count, null);
		Arrays.fill(oldHeroes, 0, this.count, null);
		this.units = this.nextUnits;
		this.handles = this.nextHandles;
		this.changes = this.nextChanges;
		this.heroes = this.nextHeroes;
		this.mines = this.nextMines;
		this.count = this.nextCount;
		this.nextUnits = oldUnits;
		this.nextHandles = oldHandles;
		this.nextChanges = oldChanges;
		this.nextHeroes = oldHeroes;
		this.nextMines = oldMines;
	}

	private static byte mineOf(final List<CAbility> abilities) {
		CAbility overlayed = null;
		for (int i = 0, n = abilities.size(); i < n; i++) {
			final CAbility ability = abilities.get(i);
			if (CAbilityGoldMinable.isGoldMinable(ability)) {
				return 1;
			}
			if ((overlayed == null) && (ability instanceof CAbilityOverlayedMine)) {
				overlayed = ability;
			}
		}
		if (overlayed == null) {
			return 0;
		}
		return (byte) (overlayed instanceof CAbilityEntangledMine ? 2 : 3);
	}
}
