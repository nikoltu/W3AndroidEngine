package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.EmittedObjectUpdater;
import com.etheller.warsmash.viewer5.SkeletalNode;
import com.etheller.warsmash.viewer5.Texture;
import com.etheller.warsmash.viewer5.WorldScene;
import com.etheller.warsmash.viewer5.handlers.blp.BlpTexture;
import com.etheller.warsmash.viewer5.handlers.mdx.pkb.PkbRibbons;
import com.etheller.warsmash.viewer5.handlers.mdx.pkb.PkbStrands;
import com.hiveworkshop.rms.parsers.mdlx.MdlxParticleEmitter2.HeadOrTail;

/** The bands that the points of a Reforged effect are put into, as they are born, move and die. */
class RibbonStrandEmitterTest {
	private static final float FRAME = 1 / 60f;
	private static final float ENDLESS = Float.POSITIVE_INFINITY;
	/** Of a point in a band. */
	private static final int VALUES = 13;

	private final MdxComplexInstance instance = TestObjects.allocate(MdxComplexInstance.class);
	private final EmittedObjectUpdater updater = new EmittedObjectUpdater();
	private final float[] matrix = new float[SkeletalNode.MATRIX_STRIDE];
	private final MdxNode node = new MdxNode(this.matrix, 0, new float[SkeletalNode.EXTRA_STRIDE], 0);
	private RibbonStrandEmitter emitter;

	private void make(final PkbStrands strands, final float parents) {
		final WorldScene scene = TestObjects.allocate(WorldScene.class);
		TestObjects.set(scene, "emitterObjectUpdater", this.updater);
		this.instance.scene = scene;
		this.instance.sequence = -1;
		this.instance.allowParticleSpawn = true;
		this.node.pivot = new Vector3();
		this.instance.nodes = new MdxNode[] { this.node };
		final ParticleEmitter2Object object = TestObjects.allocate(ParticleEmitter2Object.class);
		TestObjects.set(object, "timelineIds", new int[0]);
		object.strands = strands;
		object.lifeSpan = 0.5f;
		object.emissionRate = parents;
		object.headOrTail = HeadOrTail.HEAD;
		final ParticleLook.Course size = new ParticleLook.Course(new float[][] { { 3, 3 }, { 1, 1 } }, 1, 1);
		final ParticleLook.Course color = new ParticleLook.Course(new float[][] { { 1, 0.5f, 0.25f } }, 1, 1);
		final ParticleLook.Course alpha = new ParticleLook.Course(new float[][] { { 1 }, { 0 } }, 1, 1);
		object.look = new ParticleLook(size, color, alpha);
		object.tint = new float[] { 1, 1, 1, 1 };
		this.emitter = new RibbonStrandEmitter(this.instance, object);
	}

	private void frame(final float x, final boolean shown) {
		frame(x, FRAME, shown);
	}

	private void frame(final float x, final float dt, final boolean shown) {
		this.matrix[Matrix4.M03] = x;
		this.emitter.update(dt, shown);
		this.updater.update(dt);
		this.emitter.fillBands();
	}

	@SuppressWarnings("unchecked")
	private List<RibbonBand> bands() {
		return (List<RibbonBand>) TestObjects.get(this.instance, "bands");
	}

	private static float value(final RibbonBand band, final int point, final int which) {
		return ((float[]) TestObjects.get(band, "points"))[(point * VALUES) + which];
	}

	@Test
	void aMovingModelDrawsOneBandAsLongAsItsPointsLive() {
		make(PkbRibbons.of(ENDLESS, 60, false, 10, false, 0), 1);
		for (int i = 0; i <= 120; i++) {
			frame(i * 6, true);
		}
		assertEquals(1, bands().size());
		final RibbonBand band = bands().get(0);
		assertEquals(30, band.size(), 1);
		final int last = band.size() - 1;
		assertEquals(720, value(band, last, 0), 1e-2f, "the youngest is at the model");
		assertEquals(714, value(band, last - 1, 0), 1e-2f);
		// it rises, gets thinner and fainter, and goes on in the texture
		final float age = value(band, 0, 2) / 10;
		assertEquals(1, age, 0.07f);
		assertEquals(2 * (3 - (2 * age)), value(band, 0, 3), 1e-3f);
		assertEquals(0.5f, value(band, 0, 5), 1e-6f);
		assertEquals(1 - age, value(band, 0, 7), 1e-3f);
		assertEquals(age, value(band, 0, 8), 1e-3f);
	}

	/** The longest way from a point to the next one of the same band. */
	private float longestPart() {
		float longest = 0;
		for (final RibbonBand band : bands()) {
			for (int i = 1; i < band.size(); i++) {
				longest = Math.max(longest, Math.abs(value(band, i, 0) - value(band, i - 1, 0)));
			}
		}
		return longest;
	}

	private int pointsDrawn() {
		int count = 0;
		for (final RibbonBand band : bands()) {
			count += band.size();
		}
		return count;
	}

	@Test
	void noRibbonLeadsToWhereTheModelIsPut() {
		for (final float parentLife : new float[] { ENDLESS, 1.5f }) {
			make(PkbRibbons.of(parentLife, 60, false, 0, false, 0), 1);
			for (int i = 0; i < 90; i++) {
				frame(i * 6, true);
			}
			for (int i = 0; i < 10; i++) {
				frame(5000 + (i * 6), true);
				assertTrue(longestPart() < 13, "" + longestPart());
			}
			assertTrue(pointsDrawn() > 20, "the old ones fade where they are");
			assertTrue(bands().stream().anyMatch(band -> (band.size() > 5) && (value(band, 0, 0) >= 5000)));
			bands().clear();
		}
	}

	@Test
	void noRibbonLeadsOverTheTimeInWhichTheModelWasNotSeen() {
		make(PkbRibbons.of(ENDLESS, 60, false, 0, false, 0), 1);
		for (int i = 0; i < 60; i++) {
			frame(i * 6, true);
		}
		for (int i = 0; i < 12; i++) {
			this.updater.update(FRAME);
		}
		for (int i = 72; i < 80; i++) {
			frame(i * 6, true);
			assertTrue(longestPart() < 13, "" + longestPart());
		}
		assertTrue(bands().stream().anyMatch(band -> (band.size() > 5) && (value(band, 0, 0) >= 420)));
	}

	@Test
	void aPausedGameLeavesTheRibbonsAsTheyAre() {
		make(PkbRibbons.of(ENDLESS, 60, false, 10, false, 0), 1);
		for (int i = 0; i < 60; i++) {
			frame(i * 6, true);
		}
		final RibbonBand band = bands().get(0);
		final int size = band.size();
		final float[] before = ((float[]) TestObjects.get(band, "points")).clone();
		for (int i = 0; i < 300; i++) {
			frame(59 * 6, 0, true);
		}
		assertEquals(size, band.size());
		assertArrayEquals(before, (float[]) TestObjects.get(band, "points"));
		frame(60 * 6, true);
		assertEquals(size, band.size(), 1);
		assertTrue(longestPart() < 13);
	}

	@Test
	void atAnotherGameSpeedTheRibbonIsTheSame() {
		for (final int speed : new int[] { 1, 2, 4 }) {
			make(PkbRibbons.of(ENDLESS, 60, false, 0, false, 0), 1);
			for (int i = 0; i <= (120 / speed); i++) {
				frame(i * 6 * speed, FRAME * speed, true);
			}
			final RibbonBand band = bands().get(0);
			assertEquals(30, band.size(), speed + 1);
			assertEquals(720, value(band, band.size() - 1, 0), 1e-2f);
			assertEquals(6, longestPart(), 1e-2f);
			bands().clear();
		}
	}

	@Test
	void aModelUsedAgainForAnotherPlayerHasThatOnesTexture() {
		make(PkbRibbons.of(ENDLESS, 60, false, 0, false, 0), 1);
		this.emitter.emitterObject.replaceableId = 1;
		this.instance.replaceableTextures = new Texture[WarsmashConstants.REPLACEABLE_TEXTURE_LIMIT];
		final Texture first = TestObjects.allocate(BlpTexture.class);
		final Texture second = TestObjects.allocate(BlpTexture.class);
		this.instance.replaceableTextures[1] = first;
		frame(0, true);
		frame(6, true);
		frame(12, true);
		assertSame(first, bands().get(0).texture);
		this.instance.replaceableTextures[1] = second;
		frame(18, true);
		assertEquals(1, bands().size());
		assertSame(second, bands().get(0).texture);
	}

	@Test
	void forTheWayNoneComeWhileTheModelStands() {
		make(PkbRibbons.of(ENDLESS, 0.5f, true, 0, false, 0), 1);
		for (int i = 0; i < 60; i++) {
			frame(0, true);
		}
		assertEquals(0, this.emitter.alive);
		assertNull(bands());
		for (int i = 1; i <= 10; i++) {
			frame(i * 6, true);
		}
		assertEquals(30, bands().get(0).size());
	}

	@Test
	void pointsThatFollowMoveWithTheModel() {
		make(PkbRibbons.of(ENDLESS, 60, false, 0, true, 5, 25), 1);
		for (int i = 0; i <= 10; i++) {
			frame(i * 6, true);
		}
		assertEquals(65, value(bands().get(0), 0, 0), 0.5f);
		assertEquals(65 + (20 * (11 * FRAME) / 2), value(bands().get(0), bands().get(0).size() - 1, 0), 0.5f);
	}

	@Test
	void eachParentHasItsOwnBandWhileItLives() {
		make(PkbRibbons.of(0.25f, 60, false, 0, false, 0), 4);
		for (int i = 0; i < 300; i++) {
			frame(i, true);
		}
		int drawn = 0;
		for (final RibbonBand band : bands()) {
			drawn += band.size() > 0 ? 1 : 0;
		}
		assertTrue((drawn == 2) || (drawn == 3) || (drawn == 4), "drawn " + drawn);
		assertTrue(bands().size() <= 5, "they are used again: " + bands().size());
	}

	@Test
	void pointsThatStartTogetherAreOneRibbonAtOnce() {
		make(PkbRibbons.ofOneStart(50), 1);
		int most = 0;
		for (int i = 0; i < 61; i++) {
			frame(100, true);
			for (final RibbonBand band : bands() == null ? java.util.Collections.<RibbonBand>emptyList() : bands()) {
				if (band.size() > 0) {
					assertEquals(50, band.size());
					final float size = value(band, 1, 3);
					assertEquals(149, value(band, 49, 0), 1e-3f);
					assertEquals(49 * size, value(band, 49, 3), 1e-2f);
					most = Math.max(most, band.size());
				}
			}
		}
		assertEquals(50, most);
	}

	@Test
	void afterTheStopNoMoreComeAndTheRestFades() {
		make(PkbRibbons.of(ENDLESS, 60, false, 0, false, 0), 2);
		for (int i = 0; i < 60; i++) {
			frame(i, true);
		}
		assertEquals(2, bands().size());
		final int before = this.emitter.alive;
		for (int i = 0; i < 15; i++) {
			frame(60 + i, false);
		}
		assertEquals(before / 2, this.emitter.alive, 2);
		for (int i = 0; i < 20; i++) {
			frame(75 + i, false);
		}
		assertEquals(0, this.emitter.alive);
		assertEquals(0, bands().get(0).size());
		this.emitter.renew();
		assertEquals(0, bands().size());
	}

	@Test
	void aRibbonWithTooManyPointsIsAsLongWithFewer() {
		make(PkbRibbons.of(ENDLESS, 100, true, 0, false, 0), 1);
		for (int i = 0; i <= 120; i++) {
			frame(i * 6, true);
		}
		final RibbonBand band = bands().get(0);
		assertTrue((band.size() > 200) && (band.size() <= 256), "" + band.size());
		assertEquals(720 - (29 * 6), value(band, 0, 0), 12);
	}

	@Test
	void aFrameAllocatesNothing() {
		make(PkbRibbons.of(ENDLESS, 60, false, 10, false, 0, 1, 3), 2);
		final float[] x = { 0 };
		final Runnable frame = () -> frame(x[0]++, true);
		for (int i = 0; i < 400; i++) {
			frame.run();
		}
		assertEquals(0, AllocatedBytes.perRun(frame));
		assertTrue(bands().stream().anyMatch(band -> band.size() > 20));
	}
}
