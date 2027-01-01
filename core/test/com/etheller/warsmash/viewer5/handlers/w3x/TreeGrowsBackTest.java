package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxSequence;

/** A tree in sight shakes when it is hit, falls once and lies, grows back through its birth and stands again. */
class TreeGrowsBackTest extends WorldFrameRig {
	private static final int STAND = 0;
	private static final int HIT = 1;
	private static final int FALL = 2;
	private static final int GROWTH = 3;

	private CDestructable tree;
	private RenderDestructable shown;

	@BeforeEach
	void aTreeInSight() {
		final CPlayerFogOfWar fog = this.map.simulation.getPlayer(0).getFogOfWar();
		fog.revealAll();
		TestObjects.set(this.map, "observerFogOfWar", fog);
		if (this.map.getDynamicShadowManager() == null) {
			TestObjects.set(this.map, "dynamicShadowManager", TestObjects.allocate(DynamicShadowManager.class));
		}
		this.tree = TestObjects.allocate(CDestructable.class);
		TestObjects.set(this.tree, "life", 50f);
		TestObjects.set(this.tree, "maxLifeOverride", 50f);
	}

	private void show(final String... names) throws Exception {
		final MdlxModel file = new MdlxModel();
		for (int i = 0; i < names.length; i++) {
			final MdlxSequence sequence = sequence(names[i], i * 2000);
			sequence.flags = names[i].equals("Stand") ? 0 : 1;
			file.getSequences().add(sequence);
		}
		final MdxModel model = build(file);
		this.shown = new RenderDestructable(this.map, model, model, new Element("LTlt", new DataTable(null)),
				new float[] { 100, 100, 0 }, new float[] { 1, 1, 1 }, 0, 1, 0, 0, 50, null, null, false, true, this.tree,
				0);
		this.shown.getInstance().loadNow();
		this.shown.updateAnimations(this.map);
	}

	private void life(final float life) {
		TestObjects.set(this.tree, "life", life);
		this.shown.updateAnimations(this.map);
	}

	private void toTheEnd() {
		this.shown.getInstance().sequenceEnded = true;
		this.shown.updateAnimations(this.map);
	}

	private void assertShown(final int sequence) {
		assertEquals(sequence, this.shown.getInstance().sequence);
	}

	@Test
	void itFallsOnceAndGrowsBack() throws Exception {
		show("Stand", "Stand Hit", "Death", "Birth");
		assertShown(STAND);
		life(30);
		assertShown(HIT);
		life(0);
		assertShown(FALL);
		toTheEnd();
		assertShown(FALL);
		life(50);
		assertShown(GROWTH);
		this.shown.updateAnimations(this.map);
		assertShown(GROWTH);
		toTheEnd();
		assertShown(STAND);
	}

	@Test
	void oneWithoutAGrowthStandsAgain() throws Exception {
		show("Stand", "Stand Hit", "Death");
		life(0);
		toTheEnd();
		assertShown(FALL);
		life(50);
		toTheEnd();
		assertShown(STAND);
	}
}
