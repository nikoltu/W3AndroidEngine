package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;

/** Where a worker stands that has walked up to its site, and where the building it starts puts it. */
class WorkerAtItsSiteTest extends BuildingTestWorld {
	private static final int PEASANT_SPEED = 190;
	/** How far from the middle of the site the worker stood before the building was there. */
	private double stood;

	private void footprint(final int cells, final int rim) {
		final int[] pixels = new int[cells * cells];
		for (int y = rim; y < (cells - rim); y++) {
			Arrays.fill(pixels, (y * cells) + rim, ((y + 1) * cells) - rim, 0xFFFF00FF);
		}
		TestObjects.set(this.types.get(LODGE), "buildingPathingPixelMap", new ArgbImage(cells, cells, pixels));
	}

	private CUnit start(final float fromX, final float fromY, final float x, final float y) throws IOException {
		makeGame();
		prepare();
		final CUnit worker = create(Race.HUMAN.worker, OWNER, fromX, fromY);
		worker.setSpeed(PEASANT_SPEED);
		assertTrue(worker.order(this.game, LODGE.getValue(), new AbilityPointTarget(x, y)));
		for (int i = 0; (i < (20 * SECOND)) && this.told.isEmpty(); i++) {
			this.stood = Math.hypot(worker.getX() - x, worker.getY() - y);
			run(1);
		}
		assertEquals("construct_start " + LODGE, this.told.get(0));
		return worker;
	}

	@Test
	void aWorkerStopsBetween94And100FromTheMiddleOfItsSite() throws IOException {
		for (int i = 0; i < 24; i++) {
			final double angle = (i * Math.PI) / 12;
			final double way = 400 + (7.3 * i);
			start((float) (SITE_X + (way * Math.cos(angle))),
					(float) (SITE_Y + (way * Math.sin(angle))), SITE_X, SITE_Y);
			assertTrue((this.stood >= 94) && (this.stood <= 100), "from " + way + " away it stood at " + this.stood);
		}
	}

	@Test
	void aWorkerFromTheWestIsPutDownWhereItWasMeasured() throws IOException {
		footprint(12, 2);
		assertPutDown(752, 944, start(500, 900, 896, 896));
		footprint(10, 0);
		assertPutDown(752, 944, start(500, 900, 928, 864));
	}

	private static void assertPutDown(final float x, final float y, final CUnit worker) {
		assertEquals(x + ", " + y, worker.getX() + ", " + worker.getY());
	}
}
