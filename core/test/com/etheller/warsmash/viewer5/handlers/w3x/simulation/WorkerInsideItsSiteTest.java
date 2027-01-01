package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

/** A Peon or Wisp in the building it raises. */
class WorkerInsideItsSiteTest extends BuildingTestWorld {
	@Test
	void aWorkerInsideHasThePositionOfTheBuilding() throws IOException {
		for (final Race race : new Race[] { Race.ORC, Race.NIGHT_ELF }) {
			makeGame();
			prepare();
			final CUnit worker = create(race.worker, OWNER, SITE_X - 400, SITE_Y - 30);
			final CUnit site = startSite(race, worker);
			final float facingInside = worker.getFacing();
			run(SECOND);
			assertTrue(worker.isHidden(), race.toString());
			assertEquals(facingInside, worker.getFacing(), race.toString());
			assertEquals(site.getX(), worker.getX(), race.toString());
			assertEquals(site.getY(), worker.getY(), race.toString());
			if (race == Race.ORC) {
				run((BUILD_TIME + 1) * SECOND);
				assertFalse(worker.isHidden());
				assertEquals("2448.0 2416.0", worker.getX() + " " + worker.getY());
			}
		}
	}
}
