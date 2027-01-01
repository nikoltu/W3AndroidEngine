package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfSystemProperty;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** The units of a computer player that stand together and are sent to one far place, each by its own order. */
@DisabledIfSystemProperty(named = "warsmash.path.twostage", matches = "true")
class CompanionWayTest {
	private static final int COMPUTER = 0;
	private static final int PERSON = 1;
	private static final int UNITS = 12;
	private static final float X = 2500;
	private static final float Y = 6900;
	private static final float GOAL_X = 7000;

	private AIPlayersWorld world;

	@BeforeEach
	void setUp() throws Exception {
		this.world = AIPlayersWorld.withScripts(
				"function main takes nothing returns nothing\ncall StopGathering()\nendfunction\n", null);
		for (final CUnit unit : new ArrayList<>(this.world.game.getUnitsIncludingNew())) {
			this.world.game.removeUnit(unit);
		}
		this.world.game.update();
	}

	private List<CUnit> sent(final int player, final float goalStep) {
		final List<CUnit> units = new ArrayList<>();
		for (int i = 0; i < UNITS; i++) {
			units.add(this.world.game.createUnit(War3ID.fromString("aFoo"), player, X + ((i % 8) * 70),
					Y + ((i / 8) * 70), 0));
		}
		this.world.game.update();
		for (int i = 0; i < UNITS; i++) {
			units.get(i).order(this.world.game, OrderIds.attack,
					new AbilityPointTarget(GOAL_X, Y + ((i % 2) * goalStep)));
		}
		return units;
	}

	private int searchesInTheFirstSteps(final int player) {
		for (int i = 0; i < 5; i++) {
			this.world.game.update();
		}
		final Object[] searches = (Object[]) TestObjects.get(this.world.game, "pathfindingProcessors");
		return (Integer) TestObjects.get(searches[player], "pathfindJobId");
	}

	private void assertAllWalk(final List<CUnit> units) {
		for (int i = 0; i < 100; i++) {
			this.world.game.update();
		}
		for (final CUnit unit : units) {
			assertTrue(unit.isDead() || (unit.getX() > (X + 300)), "on its way: " + unit.getX());
		}
	}

	@Test
	void theyNeedOneSearch() {
		final List<CUnit> units = sent(COMPUTER, 0);
		assertEquals(1, searchesInTheFirstSteps(COMPUTER));
		assertAllWalk(units);
	}

	@Test
	void placesCloseTogetherNeedNoSearchEach() {
		final List<CUnit> units = sent(COMPUTER, 200);
		assertEquals(1, searchesInTheFirstSteps(COMPUTER));
		assertAllWalk(units);
		for (int i = 0; i < UNITS; i++) {
			assertEquals(Y + ((i % 2) * 200),
					units.get(i).getCurrentOrder().getTarget(this.world.game).getY());
		}
	}

	@Test
	void theOthersGoOnWhenTheOneThatSearchesDies() {
		final List<CUnit> units = sent(COMPUTER, 0);
		units.get(0).setLife(this.world.game, 0);
		this.world.game.update();
		units.get(1).setLife(this.world.game, 0);
		assertAllWalk(units);
	}

	@Test
	void theUnitsOfAPersonSearchEachForItself() {
		sent(PERSON, 0);
		assertTrue(searchesInTheFirstSteps(PERSON) >= UNITS);
	}
}
