package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.MeleeUI;

/** The red and green square under a building being placed leaves nothing in the graphics memory. */
class PlacementSquareBuffersTest extends WorldFrameRig {
	private final Set<Integer> buffers = new HashSet<>();
	private int name;

	@Override
	NoDrawing driver() {
		return new NoDrawing() {
			@Override
			public int glGenBuffer() {
				PlacementSquareBuffersTest.this.buffers.add(++PlacementSquareBuffersTest.this.name);
				return PlacementSquareBuffersTest.this.name;
			}

			@Override
			public void glDeleteBuffer(final int buffer) {
				PlacementSquareBuffersTest.this.buffers.remove(buffer);
			}
		};
	}

	@Test
	void theSquareTakenOffTheGroundFreesItsBuffers() {
		final MeleeUI ui = TestObjects.allocate(MeleeUI.class);
		TestObjects.set(ui, "war3MapViewer", this.map);
		final Set<Integer> before = new HashSet<>(this.buffers);
		final SplatModel square = new SplatModel(Gdx.gl30, null, new ArrayList<>(), this.map.terrain.centerOffset,
				new ArrayList<>(), true, false, true, false);
		TestObjects.set(ui, "cursorModelUnderneathPathingRedGreenSplatModel", square);
		TestObjects.set(ui, "placementCursor", square.add(0, 0, 200, 200, 10, this.map.terrain.centerOffset));
		this.map.terrain.addSplatBatchModel((String) TestObjects.get(ui, "BUILDING_PATHING_PREVIEW_KEY"), square);
		square.prepare(Gdx.gl30);
		assertFalse(before.equals(this.buffers));
		TestObjects.call(ui, "releaseBuildingPathingPreview", new Class<?>[0]);
		assertEquals(before, this.buffers);
		assertTrue(TestObjects.get(ui, "placementCursor") == null);
	}
}
