package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityGenericDoNothing;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorApproachEnemy;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;

/** A Shade that an older game saved on its way to an enemy it had found by itself stands still after the load. */
class IdleGhostSavedTest extends SimulationTestWorld {
	private static final War3ID SHADE = War3ID.fromString("ushd");
	private static final War3ID GHOST = War3ID.fromString("Agho");
	private static final War3ID OTHER = War3ID.fromString("hpea");

	@Override
	void addAbilities(final CSimulation simulation, final CUnit unit, final War3ID typeId) {
		if (typeId.equals(SHADE)) {
			unit.add(simulation, new CAbilityGenericDoNothing(GHOST, GHOST,
					simulation.getHandleIdAllocator().createId()));
		}
	}

	private static CBehaviorApproachEnemy walkOf(final CUnit unit) {
		return assertInstanceOf(CBehaviorApproachEnemy.class,
				((CBehaviorMove) unit.getCurrentBehavior()).getRangedBehavior());
	}

	@Test
	void itStopsAfterALoad() throws IOException {
		TestObjects.set(type(SHADE, false, 1, 0, 0), "attacksEnabled", 0);
		TestObjects.set(type(OTHER, false, 1, 0, 0), "attacksEnabled", 0);
		final CUnit made = create(SHADE, OWNER, 1000, 1000);
		final CUnit enemy = create(OTHER, OWNER + 1, 1450, 1000);
		run(2);
		final CBehaviorApproachEnemy walk = new CBehaviorApproachEnemy(made);
		walk.reset(this.game, enemy);
		made.beginBehavior(this.game, made.getMoveBehavior().reset(enemy, walk, false), true);
		assertSame(enemy, walkOf(made).getTarget());
		saveAndLoad();
		final CUnit shade = this.game.getUnit(made.getHandleId());
		run(100);
		assertSame(shade.getStopBehavior(), shade.getCurrentBehavior());
		assertEquals(1000, shade.getX(), 16);
	}
}
