package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.units.CBuffPhaseShift;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABBuffSlow;

/** Spells that color a unit or let it fade leave in any order, each takes only its own part, and the script's color is back. */
class ColorsOfSpellsTest {
	private static final float[] OF_THE_SCRIPT = { 0.5f, 1, 0.25f, 0.75f };

	private enum Spell {
		SLOW, OTHER_SLOW, ETHEREAL, FADED, MORE_FADED, PHASED
	}

	private final BuilderBench bench = new BuilderBench();
	private final CUnit unit = this.bench.unit(100, 100);
	private final Object[] held = new Object[Spell.values().length];
	private int id = 800;

	private void begin(final Spell spell) {
		switch (spell) {
		case SLOW:
		case OTHER_SLOW:
			// two of the same strength would be one
			final float part = spell == Spell.SLOW ? 0.1f : 0.2f;
			final ABBuffSlow slow = new ABBuffSlow(this.id++, War3ID.fromString(spell == Spell.SLOW ? "Bfro" : "Bslo"),
					this.bench.store, null, this.unit, 5, part, part, false);
			this.unit.add(this.bench.game, slow);
			this.held[spell.ordinal()] = slow;
			break;
		case ETHEREAL:
			final StateModBuff state = new StateModBuff(StateModBuffType.ETHEREAL, 1);
			this.unit.addStateModBuff(state);
			this.unit.computeUnitState(this.bench.game, StateModBuffType.ETHEREAL);
			this.held[spell.ordinal()] = state;
			break;
		case PHASED:
			final CBuffPhaseShift phased = new CBuffPhaseShift(this.id++, War3ID.fromString("Bpsh"), 5);
			this.unit.add(this.bench.game, phased);
			this.held[spell.ordinal()] = phased;
			break;
		default:
			this.bench.game.holdUnitAlpha(this.unit, spell == Spell.FADED ? 0.5f : 0.25f);
			break;
		}
	}

	private void end(final Spell spell) {
		switch (spell) {
		case SLOW:
		case OTHER_SLOW:
			this.unit.remove(this.bench.game, (ABBuffSlow) this.held[spell.ordinal()]);
			break;
		case ETHEREAL:
			this.unit.removeStateModBuff((StateModBuff) this.held[spell.ordinal()]);
			this.unit.computeUnitState(this.bench.game, StateModBuffType.ETHEREAL);
			break;
		case PHASED:
			this.unit.remove(this.bench.game, (CBuffPhaseShift) this.held[spell.ordinal()]);
			break;
		default:
			this.bench.game.releaseUnitAlpha(this.unit, spell == Spell.FADED ? 0.5f : 0.25f);
			break;
		}
	}

	private static float[] expected(final List<Spell> active) {
		final boolean slowed = active.contains(Spell.SLOW) || active.contains(Spell.OTHER_SLOW);
		final float[] color = slowed ? new float[] { 0.6f, 0.6f, 1, OF_THE_SCRIPT[3] } : OF_THE_SCRIPT.clone();
		if (active.contains(Spell.ETHEREAL)) {
			color[0] *= RenderUnit.ETHEREAL.r;
			color[1] *= RenderUnit.ETHEREAL.g;
			color[2] *= RenderUnit.ETHEREAL.b;
			color[3] *= RenderUnit.ETHEREAL.a;
		}
		color[3] *= active.contains(Spell.FADED) ? 0.5f : 1;
		color[3] *= active.contains(Spell.MORE_FADED) ? 0.25f : 1;
		color[3] *= active.contains(Spell.PHASED) ? 0 : 1;
		return color;
	}

	private static List<List<Spell>> ordersOf(final List<Spell> spells) {
		if (spells.isEmpty()) {
			return Arrays.asList(new ArrayList<>());
		}
		final List<List<Spell>> orders = new ArrayList<>();
		for (final Spell first : spells) {
			final List<Spell> rest = new ArrayList<>(spells);
			rest.remove(first);
			for (final List<Spell> order : ordersOf(rest)) {
				order.add(0, first);
				orders.add(order);
			}
		}
		return orders;
	}

	private void check(final List<Spell> begun, final List<Spell> ended, final List<Spell> active) {
		assertArrayEquals(expected(active), this.unit.getShownVertexColor(), 0.0001f,
				() -> "begun " + begun + ", ended " + ended + ", left " + active);
	}

	@Test
	void threeSpellsBeginAndEndInEveryOrder() {
		this.bench.game.setUnitScriptColor(this.unit, OF_THE_SCRIPT[0], OF_THE_SCRIPT[1], OF_THE_SCRIPT[2],
				OF_THE_SCRIPT[3]);
		int stories = 0;
		final Spell[] all = Spell.values();
		for (int a = 0; a < all.length; a++) {
			for (int b = a + 1; b < all.length; b++) {
				for (int c = b + 1; c < all.length; c++) {
					final List<List<Spell>> orders = ordersOf(Arrays.asList(all[a], all[b], all[c]));
					for (final List<Spell> begun : orders) {
						for (final List<Spell> ended : orders) {
							final List<Spell> active = new ArrayList<>();
							for (final Spell spell : begun) {
								begin(spell);
								active.add(spell);
								check(begun, ended, active);
							}
							for (final Spell spell : ended) {
								end(spell);
								active.remove(spell);
								check(begun, ended, active);
							}
							stories++;
						}
					}
				}
			}
		}
		assertEquals(720, stories);
	}
}
