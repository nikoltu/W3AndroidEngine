package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.util.RenderMathUtils;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;

/** A shadow lies in the picture whether or not what casts it stands there, and nothing else is asked to cast one. */
class ShadowsBesideTest extends WorldFrameRig {
	private static final int HOUSES = 150;
	private static final float HALF = 128;
	private static final float HIGH = 400;

	private final List<MdxComplexInstance> houses = new ArrayList<>();
	private final Random random = new Random(7);

	@BeforeEach
	void aVillage() throws Exception {
		this.map.units.clear();
		this.map.widgets.clear();
		this.map.projectiles.clear();
		this.map.worldScene.clear();
		final MdlxModel file = new MdlxModel();
		file.getSequences().add(sequence("Stand", 0));
		file.getExtent().setMin(new float[] { -HALF, -HALF, 0 });
		file.getExtent().setMax(new float[] { HALF, HALF, HIGH });
		final com.hiveworkshop.rms.parsers.mdlx.MdlxBone bone = new com.hiveworkshop.rms.parsers.mdlx.MdlxBone();
		bone.setName("Bone");
		bone.setObjectId(0);
		file.getBones().add(bone);
		file.getPivotPoints().add(new float[3]);
		final MdxModel house = build(file);
		for (int i = 0; i < HOUSES; i++) {
			final MdxComplexInstance instance = (MdxComplexInstance) house.addInstance();
			instance.setLocation((this.random.nextFloat() * 6000) - 3000, (this.random.nextFloat() * 6000) - 3000, 0);
			instance.setScene(this.map.worldScene);
			instance.groundShadow = true;
			this.houses.add(instance);
		}
		final DynamicShadowManager shadows = this.map.dynamicShadowManager;
		shadows.setModelShadows(true);
		shadows.setSceneShadows(true);
		shadows.setSunLight(new Vector3(-1.05f, -0.45f, 1).nor(), 0.5f);
		look(0);
	}

	/** As from the game's camera, turned about the vertical. */
	private void look(final float degrees) {
		final Camera camera = this.map.worldScene.camera;
		camera.perspective((float) Math.toRadians(70), 800f / 600, 16, 5000);
		final double turn = Math.toRadians(degrees);
		final double down = Math.toRadians(56);
		final float back = (float) (1650 * Math.cos(down));
		camera.moveToAndFace(new Vector3((float) (-Math.sin(turn) * back), (float) (-Math.cos(turn) * back),
				(float) (1650 * Math.sin(down))), new Vector3(), new Vector3(0, 0, 1));
	}

	private boolean isShadowSeen(final MdxComplexInstance house) {
		final Camera camera = this.map.worldScene.camera;
		for (int i = 0; i < (9 * 9 * 9); i++) {
			final float up = ((i / 81) * HIGH) / 8;
			final float x = ((house.localLocation.x - HALF) + (((i % 9) * HALF) / 4)) + (1.05f * up);
			final float y = ((house.localLocation.y - HALF) + ((((i / 9) % 9) * HALF) / 4)) + (0.45f * up);
			if (RenderMathUtils.testSphere(camera.planes, x, y, 0, 0, -1) == -1) {
				return true;
			}
		}
		return false;
	}

	private void pass() {
		this.map.update();
		this.map.render();
	}

	private Set<MdxComplexInstance> cast() {
		pass();
		return new HashSet<>(this.map.dynamicShadowManager.getDrawnCasters());
	}

	@Test
	void whatStandsBesideThePictureLaysItsShadowIntoIt() {
		int beside = 0;
		int seen = 0;
		int more = 0;
		for (int turn = 0; turn < 360; turn += 20) {
			look(turn);
			final Set<MdxComplexInstance> cast = cast();
			final Set<Object> drawn = new HashSet<>(this.map.worldScene.instances);
			for (final MdxComplexInstance house : this.houses) {
				if (isShadowSeen(house)) {
					assertTrue(cast.contains(house), "turned " + turn + ", at " + house.localLocation);
					seen++;
					if (!drawn.contains(house)) {
						beside++;
					}
				}
				else if (cast.contains(house)) {
					more++;
				}
			}
		}
		assertTrue(beside > 10, beside + " of " + seen);
		assertTrue(more < (seen / 8), more + " beyond " + seen);
	}

	@Test
	void whatIsBehindTheCameraCastsNothing() {
		for (final MdxComplexInstance house : this.houses) {
			house.setLocation(0, -2600, 0);
			house.rendered = true;
		}
		assertEquals(0, cast().size());
		this.map.worldScene.instances.addAll(this.houses);
		this.map.dynamicShadowManager.renderUnitShadowMask(this.map.webGL, this.map.worldScene, this.map.terrain);
		assertEquals(0, this.map.dynamicShadowManager.getDrawnCasters().size());
	}

	@Test
	void withoutSuchShadowsNobodyIsLookedFor() {
		pass();
		assertFalse(this.map.worldScene.castersBeside.isEmpty());
		this.map.dynamicShadowManager.setModelShadows(false);
		pass();
		assertTrue(this.map.worldScene.castersBeside.isEmpty());
	}

	@Test
	void aFrameAllocatesNothingForThem() {
		assertEquals(0, AllocatedBytes.perRun(() -> this.map.worldScene.update(0)));
	}
}
