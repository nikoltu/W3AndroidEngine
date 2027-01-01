package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.SimpleScene;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxSequence;

/** The time a script is told a model cinematic takes is the time its picture takes. */
class ModelCinematicTimelineTest {
	private static final float FRAME = 0.01f;

	private static ModelCinematic cinematic(final long[]... intervals) throws IOException {
		final MdlxModel parsed = new MdlxModel();
		for (int i = 0; i < intervals.length; i++) {
			final MdlxSequence sequence = new MdlxSequence();
			sequence.name = "Shot 0" + (i + 1) + "0";
			sequence.interval = intervals[i];
			parsed.sequences.add(sequence);
		}
		parsed.globalSequences.add(90000L);
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(viewer, "textureMappers", new HashMap<>());
		final MdxModel model = new MdxModel(null, viewer, ".mdx", null, "made.mdx");
		model.load(parsed);
		model.ok = true;
		final SimpleScene scene = TestObjects.allocate(SimpleScene.class);
		final Camera camera = new Camera();
		camera.viewport(new Rectangle(0, 0, 800, 600));
		TestObjects.set(scene, "camera", camera);
		TestObjects.set(scene, "allInstances", new ArrayList<>());
		return ModelCinematic.playOnScene(scene, model);
	}

	/** Seconds until the last shot has played, and the start of each shot, as the picture shows them. */
	private static float played(final ModelCinematic cinematic, final java.util.List<Float> starts) {
		final MdxComplexInstance instance = (MdxComplexInstance) TestObjects.get(cinematic, "instance");
		int shot = -1;
		int frames = 0;
		while (true) {
			TestObjects.call(cinematic, "advance", new Class<?>[0]);
			if (cinematic.isDone()) {
				return frames * FRAME;
			}
			if (instance.sequence != shot) {
				shot = instance.sequence;
				starts.add(frames * FRAME);
			}
			TestObjects.call(instance, "advanceSequenceClock", new Class<?>[] { float.class }, FRAME);
			frames++;
		}
	}

	/** The sound runs on over the shots: a picture that loses what overruns each of them falls behind it. */
	@Test
	void slowFramesDoNotAddUpOverTheShots() throws IOException {
		final long[][] intervals = new long[10][];
		for (int i = 0; i < intervals.length; i++) {
			intervals[i] = new long[] { i * 2000, (i * 2000) + 1000 };
		}
		final ModelCinematic cinematic = cinematic(intervals);
		final MdxComplexInstance instance = (MdxComplexInstance) TestObjects.get(cinematic, "instance");
		float sinceStart = 0;
		for (int i = 0; i < 100; i++) {
			TestObjects.call(cinematic, "advance", new Class<?>[0]);
			if (cinematic.isDone()) {
				break;
			}
			TestObjects.call(instance, "advanceSequenceClock", new Class<?>[] { float.class }, 0.3f);
			if ((Boolean) TestObjects.get(cinematic, "started")) {
				sinceStart += 0.3f;
			}
		}
		assertEquals(10, sinceStart, 0.35f);
	}

	@Test
	void theLongFramesAfterLoadingPassBeforePictureAndSoundBegin() throws IOException {
		final ModelCinematic cinematic = cinematic(new long[] { 1000, 30000 });
		final MdxComplexInstance instance = (MdxComplexInstance) TestObjects.get(cinematic, "instance");
		for (final float frame : new float[] { 0.01f, 5f }) {
			TestObjects.call(cinematic, "advance", new Class<?>[0]);
			TestObjects.call(instance, "advanceSequenceClock", new Class<?>[] { float.class }, frame);
		}
		TestObjects.call(cinematic, "advance", new Class<?>[0]);
		assertEquals(Boolean.TRUE, TestObjects.get(cinematic, "started"));
		assertEquals(1000, instance.frame);
	}

	private static void assertToldAsPlayed(final float seconds, final long[]... intervals) throws IOException {
		final ModelCinematic cinematic = cinematic(intervals);
		final java.util.List<Float> starts = new ArrayList<>();
		assertEquals(seconds, played(cinematic, starts), 0.1f, "the picture");
		assertEquals(intervals.length, starts.size());
		final ModelCinematic.Timeline timeline = cinematic.getTimeline();
		assertEquals(seconds, timeline.getRemainingSeconds(0), 0.001f);
		for (int i = 0; i < starts.size(); i++) {
			assertEquals(i + 1, timeline
					.getCurrentShot((int) ((starts.get(i) + 0.2f) / WarsmashConstants.SIMULATION_STEP_TIME)));
		}
		assertEquals(0, timeline.getCurrentShot((int) Math.ceil(seconds / WarsmashConstants.SIMULATION_STEP_TIME)));
	}

	@Test
	void shotsWithoutAGapBetweenThem() throws IOException {
		assertToldAsPlayed(9, new long[] { 0, 4000 }, new long[] { 4000, 9000 });
	}

	@Test
	void whatLiesBetweenTheShotsIsNotCounted() throws IOException {
		assertToldAsPlayed(69, new long[] { 0, 30000 }, new long[] { 50000, 70000 }, new long[] { 90000, 109000 });
	}

	@Test
	void shotsThatShareFramesAreCountedAsTheyPlay() throws IOException {
		assertToldAsPlayed(16, new long[] { 0, 6000 }, new long[] { 3000, 9000 }, new long[] { 5000, 9000 });
		assertToldAsPlayed(9, new long[] { 5000, 9000 }, new long[] { 0, 5000 });
	}
}
