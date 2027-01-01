package com.etheller.warsmash.viewer5.handlers.w3x.rendersim;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.SplatModel;
import com.etheller.warsmash.viewer5.handlers.w3x.SplatModel.SplatMover;

/** An item a script makes and hands to a hero within one step never lay on the ground, so its shadow is not seen there. */
class NewItemShadowTest {
	private final RenderItem item = TestObjects.allocate(RenderItem.class);
	private final SplatMover shadow = TestObjects.allocate(SplatMover.class);

	NewItemShadowTest() {
		final SplatModel model = TestObjects.allocate(SplatModel.class);
		TestObjects.set(model, "released", true);
		TestObjects.set(this.shadow, "splatModel", model);
	}

	@Test
	void theShadowOfANewItemWaitsForItsFirstState() {
		this.item.layShadow(this.shadow);
		assertEquals(true, TestObjects.get(this.shadow, "hidden"));
	}

	@Test
	void anItemSeenOnTheGroundKeepsItsShadow() {
		TestObjects.set(this.item, "stateApplied", true);
		this.item.layShadow(this.shadow);
		assertEquals(false, TestObjects.get(this.shadow, "hidden"));
	}
}