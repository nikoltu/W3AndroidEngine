package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Random;
import java.util.concurrent.atomic.AtomicReferenceArray;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.RenderMathUtils;
import com.etheller.warsmash.util.War3ID;
import com.hiveworkshop.rms.parsers.mdlx.InterpolationType;
import com.hiveworkshop.rms.parsers.mdlx.timeline.MdlxFloatArrayTimeline;

/** A sequence that uses the keys of its timeline plays as one with keys of its own. */
class SdSequenceRunsTest {
	private static final int LENGTH = 60;

	@Test
	void sharedKeysPlayAsOwnOnes() {
		final Random random = new Random(9);
		int ownKeys = 0;
		int sharedKeys = 0;
		for (int round = 0; round < 3000; round++) {
			final MdxModel model = new MdxModel(null, null, ".mdx", null, "made.mdx");
			final MdlxFloatArrayTimeline timeline = timeline(random);
			final int sequences = 1 + random.nextInt(4);
			final int[] starts = new int[sequences];
			final int[] ends = new int[sequences];
			for (int i = 0; i < sequences; i++) {
				starts[i] = random.nextInt(LENGTH);
				ends[i] = starts[i] + random.nextInt(LENGTH - starts[i]);
			}
			final boolean global = (random.nextInt(4) == 0) && inOrder(timeline.frames);
			if (global) {
				starts[0] = 0;
			}
			final VectorSd sd = new VectorSd(model, timeline);
			final int before = model.keyStore().put(new int[0]);
			final SdSequence<float[]> shared = new SdSequence<>(sd, starts, ends, timeline, global,
					SdArrayDescriptor.FLOAT_ARRAY, SdSequence.sharedKeys(model, timeline));
			final int own = model.keyStore().put(new int[0]) - before - bytes(timeline);
			if (own == 0) {
				sharedKeys++;
			}
			else {
				ownKeys++;
			}
			final SdSequence<float[]> apart = new SdSequence<>(sd, starts, ends, timeline, global,
					SdArrayDescriptor.FLOAT_ARRAY, null);
			for (int i = 0; i < sequences; i++) {
				assertEquals(apart.isConstant(i), shared.isConstant(i));
				for (int frame = -1; frame <= LENGTH; frame++) {
					final float[] expected = new float[3];
					final float[] actual = new float[3];
					assertEquals(apart.getValue(sd, expected, i, frame), shared.getValue(sd, actual, i, frame));
					assertArrayEquals(expected, actual, 0f);
				}
			}
		}
		assertTrue((sharedKeys > 1000) && (ownKeys > 100), sharedKeys + " and " + ownKeys);
	}

	private static MdxModel model(final int[] starts, final int[] ends) {
		final MdxModel model = new MdxModel(null, null, ".mdx", null, "made.mdx");
		TestObjects.set(model, "sequenceIntervals", new int[][] { starts, ends });
		return model;
	}

	@Test
	void aTimelineWithoutTheKeysNoSequenceShowsPlaysTheSame() {
		final Random random = new Random(5);
		int smaller = 0;
		for (int round = 0; round < 3000; round++) {
			final MdlxFloatArrayTimeline timeline = timeline(random);
			timeline.globalSequenceId = -1;
			final int sequences = 1 + random.nextInt(4);
			final int[] starts = new int[sequences];
			final int[] ends = new int[sequences];
			for (int i = 0; i < sequences; i++) {
				starts[i] = random.nextInt(LENGTH);
				ends[i] = starts[i] + random.nextInt(LENGTH - starts[i]);
			}
			final MdxModel model = model(starts, ends);
			final VectorSd sd = new VectorSd(model, timeline);
			if (model.keyStore().put(new int[0]) < bytes(timeline)) {
				smaller++;
			}
			final SdSequence<float[]> whole = new SdSequence<>(sd, starts, ends, timeline, false,
					SdArrayDescriptor.FLOAT_ARRAY, null);
			for (int i = 0; i < sequences; i++) {
				assertEquals(whole.isConstant(i), sd.sequences.isConstant(i));
				assertEquals(whole.hasKeys(i), sd.sequences.hasKeys(i));
				for (int frame = -1; frame <= LENGTH; frame++) {
					final float[] expected = new float[3];
					final float[] actual = new float[3];
					assertEquals(whole.getValue(sd, expected, i, frame), sd.sequences.getValue(sd, actual, i, frame));
					assertArrayEquals(expected, actual, 0f);
				}
			}
		}
		assertTrue(smaller > 1000, String.valueOf(smaller));
	}

	/** A model as an exporter writes it: a key of place, turn and size every other frame for each bone. */
	@Test
	void keysThatRepeatAValueAreNotKept() {
		final int sequences = 20;
		final int keysEach = 40;
		final int[] starts = new int[sequences];
		final int[] ends = new int[sequences];
		for (int i = 0; i < sequences; i++) {
			starts[i] = i * 3000;
			ends[i] = starts[i] + ((keysEach - 1) * 66);
		}
		final MdxModel model = model(starts, ends);
		final Random random = new Random(2);
		int whole = 0;
		for (int bone = 0; bone < 60; bone++) {
			final MdlxFloatArrayTimeline place = counting(sequences * keysEach);
			for (int key = 0; key < place.frames.length; key++) {
				place.frames[key] = starts[key / keysEach] + ((key % keysEach) * 66);
				// the bone keeps its length, but in one sequence of ten
				place.values[key] = ((key / keysEach) % 10) == 0 ? key(random) : new float[] { bone, 1, 2 };
			}
			new VectorSd(model, place);
			whole += bytes(place);
		}
		final int kept = model.keyStore().put(new int[0]);
		assertTrue((kept * 5L) < whole, kept + " of " + whole + " bytes");
	}

	private static MdlxFloatArrayTimeline counting(final int keys) {
		final MdlxFloatArrayTimeline timeline = new MdlxFloatArrayTimeline(3);
		timeline.name = War3ID.fromString("KGTR");
		timeline.interpolationType = InterpolationType.LINEAR;
		timeline.globalSequenceId = -1;
		timeline.frames = new long[keys];
		timeline.values = new float[keys][];
		for (int i = 0; i < keys; i++) {
			timeline.frames[i] = i;
			timeline.values[i] = new float[] { i, 0, 0 };
		}
		return timeline;
	}

	private static SdSequence<float[]> sequences(final MdxModel model, final VectorSd sd,
			final MdlxFloatArrayTimeline timeline, final int... starts) {
		final int[] ends = new int[starts.length];
		for (int i = 0; i < starts.length; i++) {
			ends[i] = (i == (starts.length - 1) ? timeline.frames.length : starts[i + 1]) - 1;
		}
		return new SdSequence<>(sd, starts, ends, timeline, false, SdArrayDescriptor.FLOAT_ARRAY,
				SdSequence.sharedKeys(model, timeline));
	}

	/** Where the keys of a sequence are takes two bytes a number, unless a timeline has more keys than that counts. */
	@Test
	void theRunsAreNarrowAndVeryLongTimelinesStillPlay() {
		final MdxModel model = new MdxModel(null, null, ".mdx", null, "made.mdx");
		final MdlxFloatArrayTimeline usual = counting(300);
		final VectorSd usualSd = new VectorSd(model, usual);
		assertTrue(TestObjects.get(sequences(model, usualSd, usual, 0, 100, 200), "runs") instanceof char[]);

		final float[] value = new float[3];
		// a first key past 65535, and a count that does not fit with its flag
		for (final int[] starts : new int[][] { { 0, 100, 69000 }, { 0, 100, 30000 } }) {
			final MdlxFloatArrayTimeline timeline = counting(70000);
			final VectorSd sd = new VectorSd(model, timeline);
			final SdSequence<float[]> sequences = sequences(model, sd, timeline, starts);
			for (int i = 0; i < starts.length; i++) {
				assertTrue(!sequences.isConstant(i) && sequences.hasKeys(i));
				sequences.getValue(sd, value, i, starts[i] + 7);
				assertEquals(starts[i] + 7, value[0], 0.01f);
			}
			sequences.getValue(sd, value, 2, 69990);
			assertEquals(69990, value[0], 0.01f);
		}
	}

	/** A rotation between keys without tangents needs the angle of one pair of keys, not of two. */
	@Test
	void aLinearRotationKeepsOneSetupForEachPairOfKeys() throws Exception {
		final Random random = new Random(4);
		for (final InterpolationType type : new InterpolationType[] { InterpolationType.LINEAR, InterpolationType.HERMITE }) {
			final int keys = 6;
			final MdlxFloatArrayTimeline timeline = new MdlxFloatArrayTimeline(4);
			timeline.name = War3ID.fromString("KGRT");
			timeline.interpolationType = type;
			timeline.globalSequenceId = -1;
			timeline.frames = new long[keys];
			timeline.values = new float[keys][];
			timeline.inTans = new float[keys][];
			timeline.outTans = new float[keys][];
			for (int i = 0; i < keys; i++) {
				timeline.frames[i] = i * 10;
				timeline.values[i] = rotation(random);
				timeline.inTans[i] = rotation(random);
				timeline.outTans[i] = rotation(random);
			}
			final MdxModel model = new MdxModel(null, null, ".mdx", null, "made.mdx");
			final QuaternionSd sd = new QuaternionSd(model, timeline);
			final SdSequence<float[]> sequence = new SdSequence<>(sd, new int[] { 0 }, new int[] { 50 }, timeline, false,
					SdArrayDescriptor.FLOAT_ARRAY, SdSequence.sharedKeys(model, timeline));
			for (int frame = 0; frame < 50; frame++) {
				final float[] actual = new float[4];
				sequence.getValue(sd, actual, 0, frame);
				final int key = frame / 10;
				final float t = (frame % 10) / 10f;
				final float[] expected = new float[4];
				sd.interpolate(expected, timeline.values, timeline.inTans, timeline.outTans, key, key + 1, t);
				assertArrayEquals(expected, actual, 0f);
			}
			final Field field = SdSequence.class.getDeclaredField("slerpSetups");
			field.setAccessible(true);
			final float[] setups = (float[]) ((AtomicReferenceArray<?>) field.get(sequence)).get(0);
			assertEquals(keys * RenderMathUtils.SLERP_SETUP_SIZE * (type == InterpolationType.LINEAR ? 1 : 2),
					setups.length);
		}
	}

	private static float[] rotation(final Random random) {
		final float[] rotation = new float[4];
		float square = 0;
		for (int i = 0; i < 4; i++) {
			rotation[i] = random.nextFloat() - 0.5f;
			square += rotation[i] * rotation[i];
		}
		for (int i = 0; i < 4; i++) {
			rotation[i] /= (float) Math.sqrt(square);
		}
		return rotation;
	}

	private static boolean inOrder(final long[] frames) {
		for (int i = 1; i < frames.length; i++) {
			if (frames[i] < frames[i - 1]) {
				return false;
			}
		}
		return true;
	}

	private static int bytes(final MdlxFloatArrayTimeline timeline) {
		return timeline.frames.length * 4 * (1 + (3 * (timeline.interpolationType.tangential() ? 3 : 1)));
	}

	/** Keys mostly in the order of their time, some of them alike. */
	private static MdlxFloatArrayTimeline timeline(final Random random) {
		final MdlxFloatArrayTimeline timeline = new MdlxFloatArrayTimeline(3);
		timeline.name = War3ID.fromString("KGTR");
		timeline.interpolationType = InterpolationType.values()[random.nextInt(4)];
		final int keys = 1 + random.nextInt(8);
		timeline.frames = new long[keys];
		timeline.values = new float[keys][];
		if (timeline.interpolationType.tangential()) {
			timeline.inTans = new float[keys][];
			timeline.outTans = new float[keys][];
		}
		for (int i = 0; i < keys; i++) {
			timeline.frames[i] = random.nextInt(LENGTH);
		}
		if (random.nextInt(5) != 0) {
			Arrays.sort(timeline.frames);
		}
		for (int i = 0; i < keys; i++) {
			timeline.values[i] = key(random);
			if (timeline.interpolationType.tangential()) {
				timeline.inTans[i] = key(random);
				timeline.outTans[i] = key(random);
			}
		}
		return timeline;
	}

	private static float[] key(final Random random) {
		return new float[] { random.nextInt(2), 0, 1 };
	}
}
