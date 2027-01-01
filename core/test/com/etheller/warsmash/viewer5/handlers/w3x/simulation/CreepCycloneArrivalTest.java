package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.AreaSpellGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilitySpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.units.CAbilityCyclone;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** A creep on guard casts Cyclone at an enemy it takes notice of, before anybody is hit. */
class CreepCycloneArrivalTest extends SimulationTestWorld {
	private static final War3ID MAGI = War3ID.fromString("nomg");
	private static final War3ID QUEEN = War3ID.fromString("nhrq");
	private static final War3ID FOOTMAN = War3ID.fromString("hfoo");
	private static final float CAMP = 4096;
	/** Creeps look for enemies every half second, so the step in which one starts to look moves the cast by as much. */
	private static final int LOOK_STEPS = SECOND / 2;

	private int spellOrder = OrderIds.cyclone;
	private CUnit caster;
	private CUnit footman;
	private int castTick;
	private double castDistance;

	/** Notes when and how far away the enemy was when the cast began. */
	private final class Spell extends CAbilityCyclone {
		private Spell(final int handleId) {
			super(handleId, War3ID.fromString("ACcy"));
		}

		@Override
		public int getBaseOrderId() {
			return CreepCycloneArrivalTest.this.spellOrder;
		}

		@Override
		public boolean canBeginCast(final CSimulation simulation, final CUnit unit, final AbilityTarget target) {
			if (CreepCycloneArrivalTest.this.castTick < 0) {
				CreepCycloneArrivalTest.this.castTick = simulation.getGameTurnTick();
				CreepCycloneArrivalTest.this.castDistance = distance();
			}
			return super.canBeginCast(simulation, unit, target);
		}
	}

	@Override
	void addAbilities(final CSimulation simulation, final CUnit unit, final War3ID typeId) {
		if (typeId.equals(MAGI) || typeId.equals(QUEEN)) {
			final CAbilitySpellBase spell = new Spell(simulation.getHandleIdAllocator().createHandleId());
			spell.populate(AreaSpellGame.table("[Aaaa]\ntargs1=ground,organic\nAnimnames=spell\nDataA1=1\nBuffID1=Bcyc,Bcy2\n"
					+ "Dur1=20\nHeroDur1=6\nRng1=500\nCool1=8\n").get("Aaaa"), 1);
			unit.add(simulation, spell);
		}
	}

	private double distance() {
		return Math.hypot(this.footman.getX() - this.caster.getX(), this.footman.getY() - this.caster.getY());
	}

	private void begin(final War3ID creep) throws IOException {
		TestObjects.set(type(MAGI, false, 3, 500, 300), "castPoint", 0.5f);
		TestObjects.set(type(QUEEN, false, 5, 500, 450), "castPoint", 0.5f);
		TestObjects.set(type(FOOTMAN, false, 2, 500, 90), "speed", 270);
		makeGame();
		TestObjects.set(this.game.getGameplayConstants(), "creepCallForHelp", 600f);
		TestObjects.set(this.game.getGameplayConstants(), "callForHelp", 600f);
		TestObjects.set(this.game.getGameplayConstants(), "grantNormalXp", new int[20]);
		setDay(true);
		this.castTick = -1;
		this.caster = create(creep, CREEPS, CAMP, CAMP);
	}

	/** Seconds until the cast begins, or -1 when the first hit falls before it. */
	private double castBeforeAnyHit() {
		final int start = this.game.getGameTurnTick();
		for (int i = 0; i < (20 * SECOND); i++) {
			run(1);
			if (this.castTick >= 0) {
				assertEquals(this.footman.getMaximumLife(), this.footman.getLife());
				assertEquals(this.caster.getMaximumLife(), this.caster.getLife());
				return (this.castTick - start) / (double) SECOND;
			}
			if ((this.footman.getLife() < this.footman.getMaximumLife())
					|| (this.caster.getLife() < this.caster.getMaximumLife())) {
				return -1;
			}
		}
		return -1;
	}

	private double walkUp(final War3ID creep, final int orderId, final float from, final int waited) throws IOException {
		begin(creep);
		run(waited);
		this.footman = create(FOOTMAN, OWNER, CAMP + from, CAMP);
		run(2);
		this.footman.order(this.game, orderId,
				orderId == OrderIds.attack ? this.caster : new AbilityPointTarget(CAMP, CAMP));
		return castBeforeAnyHit();
	}

	@Test
	void aWalkerIsCastAtOnceItIsNoticed() throws IOException {
		for (final War3ID creep : new War3ID[] { MAGI, QUEEN }) {
			for (int phase = 0; phase < LOOK_STEPS; phase++) {
				final double seconds = walkUp(creep, OrderIds.move, 1400, (2 * SECOND) + phase);
				final String message = creep + " phase " + phase + ": " + seconds + " s, " + this.castDistance;
				assertTrue((seconds >= 3.4) && (seconds <= 4.1), message);
				assertTrue((this.castDistance >= 340) && (this.castDistance <= 500), message);
			}
		}
	}

	@Test
	void anAttackerIsCastAtBeforeTheFirstHit() throws IOException {
		for (final War3ID creep : new War3ID[] { MAGI, QUEEN }) {
			for (int phase = 0; phase < LOOK_STEPS; phase++) {
				assertTrue(walkUp(creep, OrderIds.attack, 800, (2 * SECOND) + phase) > 0, creep + " phase " + phase);
				assertTrue((this.castDistance >= 340) && (this.castDistance <= 540), creep + " " + this.castDistance);
			}
		}
	}

	@Test
	void anEnemyMadeNearbyIsCastAtWithinASecond() throws IOException {
		for (int phase = 0; phase < LOOK_STEPS; phase++) {
			begin(MAGI);
			run((2 * SECOND) + phase);
			this.footman = create(FOOTMAN, OWNER, CAMP + 350, CAMP);
			final double seconds = castBeforeAnyHit();
			assertTrue((seconds >= 0) && (seconds <= 1), "phase " + phase + ": " + seconds + " s");
		}
	}

	@Test
	void theSpellsThatAnswerAHitStillWaitForOne() throws IOException {
		for (final int order : new int[] { OrderIds.chainlightning, OrderIds.purge, OrderIds.sleep }) {
			this.spellOrder = order;
			assertEquals(-1, walkUp(MAGI, OrderIds.move, 1400, 2 * SECOND), "order " + order);
			assertEquals(-1, walkUp(MAGI, OrderIds.attack, 800, 2 * SECOND), "order " + order);
		}
	}
}
