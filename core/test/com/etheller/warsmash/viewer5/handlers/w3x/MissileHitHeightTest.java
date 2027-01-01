package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CProjectile;

/** A missile meets its target where the target has gone, also when that is up a slope. */
class MissileHitHeightTest extends WorldFrameRig {
	private static final float SPEED = 900;
	private static final float OVER_GROUND = 60;

	private static final class Arrow extends CProjectile {
		private Arrow(final CUnit source, final CUnit target) {
			super(-1000, 0, SPEED, target, true, source);
		}

		@Override
		protected boolean turnsEveryStep() {
			return true;
		}

		private boolean fly(final float way) {
			this.x = Math.min(this.x + way, getTargetX());
			return this.x == getTargetX();
		}

		@Override
		protected void onHitTarget(final CSimulation game) {
		}
	}

	/** Flat up to the middle of the map, from there on a slope. */
	private static float heightAt(final float x) {
		return Math.max(0, x) / 4;
	}

	private void layASlope() {
		final float[] heights = (float[]) TestObjects.get(this.map.terrain, "groundCornerHeights");
		for (int i = 0; i < heights.length; i++) {
			heights[i] = heightAt(((i % 65) * 128) - 4096) / 128;
		}
	}

	private static void put(final Walker unit, final float x) {
		TestObjects.set(unit, "atX", x);
		TestObjects.set(unit, "atY", 0f);
	}

	private float heightOfHit(final boolean ownImpactHeight, final int picturesASecond) {
		final Walker target = this.units.get(1);
		put(target, -100);
		final Arrow arrow = new Arrow(this.units.get(0), target);
		final MdxComplexInstance model = (MdxComplexInstance) this.missileModel().addInstance();
		model.setScene(this.map.worldScene);
		final RenderProjectile shown = new RenderProjectile(arrow, model, OVER_GROUND, 0, this.map);
		if (ownImpactHeight) {
			shown.setImpactZ(this.map, OVER_GROUND);
		}
		float x = -100;
		boolean there = false;
		while (!there) {
			x += 500f / picturesASecond;
			put(target, x);
			there = arrow.fly(SPEED / picturesASecond);
			shown.updateAnimations(this.map, 1f / picturesASecond);
		}
		assertEquals(x, model.localLocation.x, 1);
		return model.localLocation.z - heightAt(x);
	}

	private MdxModel missileModel() {
		return (MdxModel) this.map.units.get(0).instance.model;
	}

	@Test
	void aTargetThatRunsUpASlopeIsHitWhereItIs() {
		layASlope();
		for (final int picturesASecond : new int[] { 30, 120 }) {
			assertEquals(0, heightOfHit(false, picturesASecond), 4);
			assertEquals(OVER_GROUND, heightOfHit(true, picturesASecond), 4);
		}
	}
}
