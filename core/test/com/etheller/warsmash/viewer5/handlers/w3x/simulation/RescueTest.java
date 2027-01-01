package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;

/** Who may be rescued is, as soon as a unit of the rescuer comes near; the steps of all other games do not look. */
class RescueTest extends SimulationTestWorld {
	private static final int PRISONERS = 2;

	private CUnit prisoner() {
		final CUnit prisoner = create(GNOLL, PRISONERS, HALL_X, HALL_Y);
		run(2);
		return prisoner;
	}

	private void come() {
		create(GNOLL, OWNER, HALL_X + 90, HALL_Y);
		run(3);
	}

	private static boolean isRescued(final CUnit prisoner) {
		return prisoner.rescue.lastRescueTick > 0;
	}

	private boolean isLookedFor() {
		return (Boolean) TestObjects.get(this.game, "rescuableUnits");
	}

	@Test
	void nobodyIsRescuedWhereNobodyMayBe() {
		final CUnit prisoner = prisoner();
		come();
		assertFalse(isRescued(prisoner));
		assertFalse(isLookedFor());
	}

	@Test
	void aUnitAScriptMakesRescuableIsRescued() {
		final CUnit prisoner = prisoner();
		run(20);
		prisoner.setRescuable(this.game, OWNER, true);
		come();
		assertTrue(isRescued(prisoner));
	}

	@Test
	void aUnitOfAPlayerToBeRescuedIsRescued() {
		final CUnit prisoner = prisoner();
		this.game.getPlayer(PRISONERS).setController(CMapControl.RESCUABLE);
		this.game.getPlayer(PRISONERS).setAlliance(OWNER, CAllianceType.RESCUABLE, true);
		come();
		assertTrue(isRescued(prisoner));
	}

	@Test
	void aLoadedGameGoesOnLooking() throws Exception {
		final int prisoner = prisoner().getHandleId();
		this.game.getUnit(prisoner).setRescuable(this.game, OWNER, true);
		saveAndLoad();
		come();
		assertTrue(isRescued(this.game.getUnit(prisoner)));
		assertEquals(PRISONERS, this.game.getUnit(prisoner).getPlayerIndex());
	}
}
