package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

/** A unit that stops fading out before it is invisible looks as it did before. */
class BrokenOffFadeTest extends WorldFrameRig {
	private static final class Fade extends CTimer {
		@Override
		public void onFire(final CSimulation simulation) {
		}
	}

	@Test
	void aUnitWhoseFadeIsBrokenOffIsSolidAgain() {
		final RenderUnit unit = this.map.units.get(0);
		unit.setVertexColoring(this.map, 1, 1, 1, 0.8f);
		final Fade fade = new Fade();
		fade.setTimeoutTime(2);
		TestObjects.set(fade, "scheduleTime", -1.0);
		TestObjects.set(fade, "segmentTime", 2f);
		unit.getSimulationUnit().setFadeTimer(fade);
		TestObjects.set(fade, "running", true);
		this.map.update();
		assertTrue(unit.instance.vertexColor[3] < 0.79f);
		TestObjects.set(fade, "running", false);
		this.map.update();
		assertEquals(0.8f, unit.instance.vertexColor[3]);
	}
}
