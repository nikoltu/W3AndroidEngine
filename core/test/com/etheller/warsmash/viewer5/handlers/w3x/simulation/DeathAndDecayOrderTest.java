package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.AreaSpellGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.lich.CAbilityDeathAndDecay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** A Death and Decay cast by an order hurts a unit in the area within a second of its effect, then every second. */
class DeathAndDecayOrderTest extends SimulationTestWorld {
	private static final War3ID LICH = War3ID.fromString("Ulic");
	private static final War3ID FOOTMAN = War3ID.fromString("hfoo");
	private static final int DURATION = 35;

	private int effectTick;

	private final class Spell extends CAbilityDeathAndDecay {
		private Spell(final int handleId) {
			super(handleId, War3ID.fromString("AUdd"));
		}

		@Override
		public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
			DeathAndDecayOrderTest.this.effectTick = simulation.getGameTurnTick();
			return super.doEffect(simulation, caster, target);
		}
	}

	@Override
	void addAbilities(final CSimulation simulation, final CUnit unit, final War3ID typeId) {
		if (typeId.equals(LICH)) {
			final CAbilityDeathAndDecay spell = new Spell(simulation.getHandleIdAllocator().createHandleId());
			spell.populate(AreaSpellGame.table("[Aaaa]\ntargs1=ground\nAnimnames=spell\nDataA1=0.02\nDataB1=0.5\n"
					+ "Area1=300\nDur1=" + DURATION + "\nRng1=1000\n").get("Aaaa"), 1);
			unit.add(simulation, spell);
		}
	}

	private void assertRhythm(final int seed, final float casterX) throws Exception {
		type(LICH, false, 1, 0, 0);
		TestObjects.set(this.types.get(LICH), "castPoint", 0.5f);
		TestObjects.set(this.types.get(LICH), "castBackswingPoint", 2.17f);
		type(FOOTMAN, false, 2, 500, 90);
		makeGame();
		TestObjects.set(this.game, "seededRandom", new Random(seed * 1000003L * 7919));
		final CUnit lich = create(LICH, OWNER, casterX, 2560);
		final CUnit footman = create(FOOTMAN, OWNER + 1, 3000, 2560);
		footman.setPaused(true, this.game);
		run(SECOND);
		this.effectTick = -1;
		assertTrue(lich.order(this.game, OrderIds.deathanddecay, new AbilityPointTarget(3000, 2560)));
		final List<Integer> hits = new ArrayList<>();
		float life = footman.getLife();
		for (int i = 0; i < ((DURATION + 10) * SECOND); i++) {
			final int tick = this.game.getGameTurnTick();
			run(1);
			if (footman.getLife() < life) {
				hits.add(tick);
			}
			life = footman.getLife();
		}
		assertTrue(this.effectTick >= 0, "no effect");
		final int first = hits.get(0) - this.effectTick;
		assertTrue((first >= 0) && (first <= SECOND), "seed " + seed + " first after " + first + " steps");
		for (int i = 1; i < hits.size(); i++) {
			assertEquals(SECOND, hits.get(i) - hits.get(i - 1));
		}
		assertEquals(DURATION, hits.size(), "seed " + seed);
	}

	@Test
	void theFirstHitComesWithinASecondOfTheEffect() throws Exception {
		for (int seed = 0; seed < 20; seed++) {
			assertRhythm(seed, 2400);
		}
	}

	@Test
	void alsoAfterAWalkIntoRange() throws Exception {
		for (int seed = 0; seed < 5; seed++) {
			assertRhythm(seed, 1200);
		}
	}
}
