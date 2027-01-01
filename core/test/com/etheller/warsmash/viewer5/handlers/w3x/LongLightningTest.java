package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.WorldScene;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.lightning.LightningEffectModel;
import com.etheller.warsmash.viewer5.handlers.w3x.lightning.LightningEffectModelHandler;
import com.etheller.warsmash.viewer5.handlers.w3x.lightning.LightningEffectNode;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentLightningMovable;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;

/** A lightning is seen wherever a part of it is in the picture, also when its two ends are not. */
class LongLightningTest extends WorldFrameRig {
	private WorldScene world;

	@BeforeEach
	void aWorld() {
		this.world = this.map.addWorldScene();
		TestObjects.set(this.map, "worldScene", this.world);
		this.world.setGridBounds(-9000, -9000, 18000, 18000);
		this.world.camera.viewport(new Rectangle(0, 0, 800, 600));
		this.world.camera.ortho(-500, 500, -500, 500, -3000, 3000);
		this.world.camera.setLocation(new Vector3(0, 0, 0));
		final LightningEffectModel model = new LightningEffectModel(new LightningEffectModelHandler(), this.map,
				".lightning", null, "made", "BOLT", "", 100, 20, new float[] { 1, 1, 1, 1 }, 0.01f, 1, 2, 0);
		TestObjects.set(model, "textureLoaded", true);
		model.loadData(null, null);
		model.bounds.fromExtents(new float[] { -20, -20, -20 }, new float[] { 20, 20, 20 }, 20);
		final Map<String, LightningEffectModel> types = new HashMap<>();
		types.put("BOLT", model);
		TestObjects.set(this.map, "lightningTypeToModel", types);
	}

	private SimulationRenderComponentLightningMovable bolt(final float x1, final float y1, final float x2,
			final float y2) {
		return MapViewerEffects.createLightning(this.map, "BOLT", x1, y1, 0, x2, y2, 0, true);
	}

	private int seen() {
		this.map.frame++;
		this.world.update(1 / 60f);
		return this.world.visibleInstances;
	}

	@Test
	void oneWithBothEndsOutOfThePictureIsSeenBetweenThem() {
		final SimulationRenderComponentLightningMovable bolt = bolt(-6000, 10, 6000, 20);
		assertEquals(2, seen());
		assertEquals(2, seen());
		bolt.move(-6000, 800, 6000, 900);
		assertEquals(0, seen());
		bolt.move(-6000, -3000, 6000, 3000);
		assertEquals(2, seen());
		bolt.remove();
		assertEquals(0, seen());
		assertTrue(((List<?>) TestObjects.get(this.world, "spanning")).isEmpty());
	}

	private MdxComplexInstance carrier() throws Exception {
		final MdlxModel file = new MdlxModel();
		file.getSequences().add(sequence("Stand", 0));
		final MdxComplexInstance carrier = (MdxComplexInstance) build(file).addInstance();
		carrier.setScene(this.world);
		return carrier;
	}

	@Test
	void oneBetweenTwoUnitsThatWalkOutOfThePictureIsSeen() throws Exception {
		bolt(0, 0, 0, 0);
		final LightningEffectNode one = this.map.getLightnings().get(0).getSource();
		final LightningEffectNode other = (LightningEffectNode) one.getOtherEnd();
		final MdxComplexInstance left = carrier();
		final MdxComplexInstance right = carrier();
		one.setParent(left);
		other.setParent(right);
		for (int i = 0; i < 5; i++) {
			left.setLocation(-6000 - i, 10, 0);
			right.setLocation(6000 + i, 20, 0);
			assertEquals(2, seen());
		}
		left.hide();
		right.hide();
		assertEquals(0, seen());
	}

	@Test
	void oneWithBothEndsInTheBlackMaskIsNot() {
		bolt(-6000, 10, 6000, 20);
		final boolean[] explored = new boolean[1];
		this.world.fogFilter = new WorldScene.FogFilter() {
			@Override
			public boolean isVisible(final float x, final float y) {
				return false;
			}

			@Override
			public boolean isExplored(final float x, final float y) {
				return explored[0] && (x > 0);
			}
		};
		assertEquals(0, seen());
		explored[0] = true;
		assertEquals(1, seen());
	}
}
