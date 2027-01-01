package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.template;

import java.util.Arrays;
import java.util.Set;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/**
 * The units of an aura in the order its last look met them. Most stand where they stood, so the next look meets them in
 * the same order and need not ask the group for each. Whoever takes a unit out of the group calls {@link #forget}, so
 * one that is in here is in the group; a group of another size than after the last look is asked anew too.
 */
final class AuraMembersMet {
	/** How many units that went away since the last look are passed over to find the next one. */
	private static final int SKIPPED = 3;

	private CUnit[] last = new CUnit[16];
	private CUnit[] now = new CUnit[16];
	private int lastCount;
	private int nowCount;
	private int next;
	private boolean forgotten;
	private int lastGroupSize;

	void beginLook(final int groupSize) {
		if (groupSize != this.lastGroupSize) {
			forget();
		}
		this.next = 0;
		this.nowCount = 0;
		this.forgotten = false;
	}

	/** Whether the unit is known to be in the group; if not, it may be in it all the same. */
	boolean isNext(final CUnit unit) {
		for (int i = this.next, end = Math.min(this.lastCount, this.next + 1 + SKIPPED); i < end; i++) {
			if (this.last[i] == unit) {
				this.next = i + 1;
				return true;
			}
		}
		return false;
	}

	void met(final CUnit unit) {
		if (this.nowCount == this.now.length) {
			this.now = Arrays.copyOf(this.now, this.nowCount * 2);
		}
		this.now[this.nowCount++] = unit;
	}

	void endLook(final int groupSize) {
		this.lastGroupSize = groupSize;
		final CUnit[] before = this.last;
		Arrays.fill(before, 0, this.lastCount, null);
		this.last = this.now;
		this.lastCount = this.nowCount;
		this.now = before;
		this.nowCount = 0;
		if (this.forgotten) {
			// One that was met may have left in the events of a later one.
			forget();
		}
	}

	/** Whether the last look met all of the group, and none left it since: then {@link #get} gives each of them once. */
	boolean isWhole(final int groupSize) {
		return (this.lastCount == groupSize) && (this.lastGroupSize == groupSize);
	}

	CUnit get(final int index) {
		return this.last[index];
	}

	/** The group in its own order, in an array that is lent between two looks and until {@link #giveBack}. */
	CUnit[] lend(final Set<CUnit> group) {
		this.now = group.toArray(this.now);
		return this.now;
	}

	void giveBack(final int count) {
		Arrays.fill(this.now, 0, count, null);
	}

	/** A unit left the group. */
	void forget() {
		Arrays.fill(this.last, 0, this.lastCount, null);
		this.lastCount = 0;
		this.forgotten = true;
	}
}
