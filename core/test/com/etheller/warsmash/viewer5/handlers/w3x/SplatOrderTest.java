package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.Terrain;

/** Marks on the ground lie over each other in one order, whenever each of them came. */
class SplatOrderTest extends WorldFrameRig {
	private List<?> order() {
		return (List<?>) TestObjects.get(this.map.terrain, "uberSplatModelsList");
	}

	@Test
	void theGroundOfANewBuildingLiesUnderTheShadowsThatWereThereBefore() {
		final Terrain ground = this.map.terrain;
		order().clear();
		ground.addUnitShadowSplat("blob.blp", 0, 0, 100, 100, 3, new float[4], false);
		final SplatModel.SplatMover first = ground.addUberSplat("town.blp", 0, 0, 1, 100, false, false, false, false);
		final SplatModel shadows = ground.getSplatModel("blob.blp");
		final SplatModel town = ground.getSplatModel("town.blp");
		assertEquals(Arrays.asList(town, shadows), order());

		// the last building of the kind goes and another mark comes: a new building of it is no higher than before
		first.destroy(Gdx.gl30, ground.centerOffset);
		ground.addUberSplat("farm.blp", 0, 0, 1, 100, false, false, false, false);
		ground.addUberSplat("town.blp", 0, 0, 1, 100, false, false, false, false);
		assertEquals(Arrays.asList(town, ground.getSplatModel("farm.blp"), shadows), order());
	}
}
