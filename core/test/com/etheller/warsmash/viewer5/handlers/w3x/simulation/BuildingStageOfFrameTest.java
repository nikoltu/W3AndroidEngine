package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrameWriter;

/** How far up a building is that goes up, as the frames of the game's own thread tell it. */
class BuildingStageOfFrameTest {
	private final StepBenchWorld world = new StepBenchWorld();
	private final SimFrameWriter writer = new SimFrameWriter(null, 0);

	BuildingStageOfFrameTest() throws IOException {
	}

	private float shown(final CUnit unit) {
		final SimFrame frame = new SimFrame();
		this.writer.write(this.world.game, frame);
		return frame.units.constructRatio[frame.units.indexOf(unit.getHandleId(), unit.getCreationSerial())];
	}

	@Test
	void oneMadeByAnItemGoesUpInTheTimeOfTheItem() {
		final CUnit hall = this.world.unit(StepBenchWorld.HALL, 0, 3000, 3000);
		TestObjects.set(hall.getUnitType(), "buildTime", 60);
		hall.production.constructing = true;
		hall.production.constructionProgress = 15;
		assertEquals(0.25f, shown(hall), 1e-6f);
		hall.setBuildTimeOverride(20);
		assertEquals(0.75f, shown(hall), 1e-6f);
	}
}
