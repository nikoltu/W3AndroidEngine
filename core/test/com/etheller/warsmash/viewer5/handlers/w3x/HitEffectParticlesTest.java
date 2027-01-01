package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderAttackInstant;

/** The effect of a hit ends with its animation, the sparks it made then fly on for as long as they last. */
class HitEffectParticlesTest extends WorldFrameRig {
	@Test
	void theSparksOfAHitAreNotCutShort() {
		final MdxComplexInstance hit = (MdxComplexInstance) this.map.units.get(0).instance.model.addInstance();
		hit.setLocation(0, 0, 0);
		hit.setScene(this.map.worldScene);
		final RenderAttackInstant effect = new RenderAttackInstant(hit, this.map, 0);
		this.map.projectiles.add(effect);
		for (int i = 0; (i < 300) && this.map.projectiles.contains(effect); i++) {
			frame();
		}
		assertFalse(this.map.projectiles.contains(effect));
		assertSame(this.map.worldScene, hit.scene);
		assertTrue(hit.hasParticlesAlive());
		for (int i = 0; i < 60; i++) {
			frame();
		}
		assertNull(hit.scene);
	}
}
