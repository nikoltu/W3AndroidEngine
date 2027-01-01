package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.blp.BlpTexture;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.Terrain;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;

/** A unit that goes aboard a transport leaves the selection, and comes out again without its circle. */
class LeftSelectionCircleTest {
	@Test
	void aUnitThatLeftTheSelectionHasNoCircleToShowAgain() {
		final float[] centerOffset = { -4096, -4096 };
		final SplatModel circles = new SplatModel(null, TestObjects.allocate(BlpTexture.class), new ArrayList<>(),
				centerOffset, new ArrayList<>(), true, false, false, false);
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		viewer.terrain = TestObjects.allocate(Terrain.class);
		TestObjects.set(viewer.terrain, "centerOffset", centerOffset);
		final RenderUnit aboard = TestObjects.allocate(RenderUnit.class);
		final RenderUnit left = TestObjects.allocate(RenderUnit.class);
		aboard.assignSelectionCircle(circles.add(0, 0, 100, 100, 5, centerOffset));
		left.assignSelectionCircle(circles.add(200, 0, 300, 100, 5, centerOffset));
		TestObjects.set(viewer, "selected", new ArrayList<>(List.of(aboard, left)));
		MapViewerSelection.doUnselectUnit(viewer, aboard);
		assertNull(aboard.getSelectionCircle());
		assertEquals(1, ((List<?>) TestObjects.get(circles, "locations")).size());
	}
}
