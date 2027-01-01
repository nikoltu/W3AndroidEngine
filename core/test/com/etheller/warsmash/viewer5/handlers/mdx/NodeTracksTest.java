package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Quaternion;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.hiveworkshop.rms.parsers.mdlx.InterpolationType;
import com.hiveworkshop.rms.parsers.mdlx.MdlxBone;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxSequence;
import com.hiveworkshop.rms.parsers.mdlx.timeline.MdlxFloatArrayTimeline;

/** The timelines of a model's nodes laid out together for a sequence give what each of them gives by itself. */
class NodeTracksTest {
	private static final int LENGTH = 1000;
	private static final int SEQUENCES = 3;
	private static final int GLOBAL_LENGTH = 700;
	private static final int NODES = 12;
	private static final String[] NAMES = { "KGTR", "KGRT", "KGSC" };

	private static MdlxFloatArrayTimeline timeline(final Random random, final int kind) {
		final int size = kind == NodeTracks.ROTATION ? 4 : 3;
		final MdlxFloatArrayTimeline timeline = new MdlxFloatArrayTimeline(size);
		timeline.name = War3ID.fromString(NAMES[kind]);
		timeline.interpolationType = InterpolationType.values()[random.nextInt(4)];
		final boolean global = random.nextInt(4) == 0;
		timeline.globalSequenceId = global ? 0 : -1;
		final int keys = 1 + random.nextInt(40);
		timeline.frames = new long[keys];
		for (int i = 0; i < keys; i++) {
			// some keys fall on one frame, some lie past the end of the global sequence
			timeline.frames[i] = random.nextInt(global ? GLOBAL_LENGTH + 100 : LENGTH * SEQUENCES);
		}
		if (random.nextInt(8) != 0) {
			Arrays.sort(timeline.frames);
		}
		timeline.values = keys(random, keys, size);
		if (timeline.interpolationType.tangential()) {
			timeline.inTans = keys(random, keys, size);
			timeline.outTans = keys(random, keys, size);
		}
		return timeline;
	}

	private static float[][] keys(final Random random, final int count, final int size) {
		final float[][] keys = new float[count][];
		for (int i = 0; i < count; i++) {
			keys[i] = new float[size];
			for (int k = 0; k < size; k++) {
				keys[i][k] = (random.nextFloat() * 4) - 2;
			}
			if ((size == 4) && (i > 0) && (random.nextInt(3) == 0)) {
				// hardly another turn than the last
				keys[i] = keys[i - 1].clone();
				keys[i][0] += 1e-4f;
			}
			if (size == 4) {
				final Quaternion turn = new Quaternion(keys[i][0], keys[i][1], keys[i][2], keys[i][3]).nor();
				keys[i] = new float[] { turn.x, turn.y, turn.z, turn.w };
			}
		}
		return keys;
	}

	private static MdxModel model(final Random random) throws IOException {
		final MdlxModel parsed = new MdlxModel();
		for (int i = 0; i < SEQUENCES; i++) {
			final MdlxSequence sequence = new MdlxSequence();
			sequence.name = "Stand " + i;
			sequence.interval = new long[] { i * LENGTH, ((i + 1) * LENGTH) - 1 };
			parsed.sequences.add(sequence);
		}
		parsed.globalSequences.add((long) GLOBAL_LENGTH);
		for (int i = 0; i < NODES; i++) {
			final MdlxBone bone = new MdlxBone();
			bone.name = "Bone" + i;
			bone.objectId = i;
			bone.parentId = i - 1;
			for (int kind = 0; kind < NAMES.length; kind++) {
				if (random.nextBoolean()) {
					bone.timelines.add(timeline(random, kind));
				}
			}
			parsed.bones.add(bone);
			parsed.pivotPoints.add(new float[3]);
		}
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(viewer, "textureMappers", new HashMap<>());
		final MdxModel model = new MdxModel(null, viewer, ".mdx", null, "made.mdx");
		model.load(parsed);
		return model;
	}

	@Test
	void theyGiveWhatEachTimelineGives() throws IOException {
		int read = 0;
		int left = 0;
		for (int seed = 0; seed < 200; seed++) {
			final Random random = new Random(seed);
			final MdxModel model = model(random);
			for (int sequence = 0; sequence < SEQUENCES; sequence++) {
				final NodeTracks tracks = model.sequenceMotion(sequence).tracks;
				for (int step = 0; step < 60; step++) {
					final int frame = (sequence * LENGTH) + random.nextInt(LENGTH + 40) - 20;
					final int counter = random.nextInt(100000);
					for (int i = 0; i < NODES; i++) {
						final GenericObject node = model.sortedGenericObjects.get(i);
						for (int kind = 0; kind < NAMES.length; kind++) {
							final boolean moves = (node.variants.of(sequence) & (1 << kind)) != 0;
							final float[] actual = new float[4];
							final boolean kept = tracks.read(i, kind, frame, counter, actual);
							assertTrue(moves || !kept);
							if (moves && !kept) {
								// a global sequence shorter than its first key, which has no tangents there
								left++;
							}
							else if (moves) {
								final float[] expected = new float[4];
								if (kind == NodeTracks.TRANSLATION) {
									node.getTranslation(expected, sequence, frame, counter);
								}
								else if (kind == NodeTracks.ROTATION) {
									node.getRotation(expected, sequence, frame, counter);
								}
								else {
									node.getScale(expected, sequence, frame, counter);
								}
								assertArrayEquals(expected, actual, "seed " + seed + " node " + i + " kind " + kind
										+ " sequence " + sequence + " frame " + frame + " counter " + counter);
								read++;
							}
						}
					}
				}
			}
		}
		assertTrue(read > 100000, "read " + read);
		assertTrue(left < (read / 100), "left " + left + " of " + read);
	}

	/** The keys of what moves are kept once, not again by each timeline. */
	@Test
	void aPlayedModelDoesNotKeepItsKeysTwice() throws IOException {
		final MdxModel model = model(new Random(3));
		final MdxComplexInstance instance = new MdxComplexInstance(model);
		model.ok = true;
		instance.load();
		instance.setSequence(0);
		instance.updateAnimations(0.1f);
		instance.updateAnimations(0.1f);
		int moving = 0;
		for (final GenericObject node : model.sortedGenericObjects) {
			for (int kind = 0; kind < NAMES.length; kind++) {
				final Sd<?> timeline = node.findTimeline(War3ID.fromString(NAMES[kind]));
				if ((timeline != null) && timeline.isVariant(0)) {
					moving++;
					assertFalse(TestObjects.get(timeline.sequences, "played") != null, "node " + node.index);
				}
			}
		}
		assertTrue(moving > 5, "moving " + moving);
	}
}
