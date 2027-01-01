package com.etheller.warsmash.viewer5.handlers.mdx;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.etheller.warsmash.util.War3ID;
import com.hiveworkshop.rms.parsers.mdlx.timeline.MdlxTimeline;

public abstract class Sd<TYPE> {
	public MdxModel model;
	public int interpolationType;
	public War3ID name;
	public TYPE defval;
	/** The keys in each sequence of the model, or in the one global sequence the timeline runs on. */
	public SdSequence<TYPE> sequences;
	private boolean global;

	public static final Map<War3ID, Integer> forcedInterpMap = new HashMap<>();

	static {
		forcedInterpMap.put(War3ID.fromString("KLAV"), 0);
		forcedInterpMap.put(War3ID.fromString("KATV"), 0);
		forcedInterpMap.put(War3ID.fromString("KPEV"), 0);
		forcedInterpMap.put(War3ID.fromString("KP2V"), 0);
		forcedInterpMap.put(War3ID.fromString("KRVS"), 0);
	}

	public static final Map<War3ID, float[]> defVals = new HashMap<>();

	static {
		// LAYS
		defVals.put(War3ID.fromString("KMTF"), new float[] { 0 });
		defVals.put(War3ID.fromString("KMTA"), new float[] { 1 });
		// TXAN
		defVals.put(War3ID.fromString("KTAT"), new float[] { 0, 0, 0 });
		defVals.put(War3ID.fromString("KTAR"), new float[] { 0, 0, 0, 1 });
		defVals.put(War3ID.fromString("KTAS"), new float[] { 1, 1, 1 });
		// GEOA
		defVals.put(War3ID.fromString("KGAO"), new float[] { 1 });
		defVals.put(War3ID.fromString("KGAC"), new float[] { 0, 0, 0 });
		// LITE
		defVals.put(War3ID.fromString("KLAS"), new float[] { 0 });
		defVals.put(War3ID.fromString("KLAE"), new float[] { 0 });
		defVals.put(War3ID.fromString("KLAC"), new float[] { 0, 0, 0 });
		defVals.put(War3ID.fromString("KLAI"), new float[] { 0 });
		defVals.put(War3ID.fromString("KLBI"), new float[] { 0 });
		defVals.put(War3ID.fromString("KLBC"), new float[] { 0, 0, 0 });
		defVals.put(War3ID.fromString("KLAV"), new float[] { 1 });
		// ATCH
		defVals.put(War3ID.fromString("KATV"), new float[] { 1 });
		// PREM
		defVals.put(War3ID.fromString("KPEE"), new float[] { 0 });
		defVals.put(War3ID.fromString("KPEG"), new float[] { 0 });
		defVals.put(War3ID.fromString("KPLN"), new float[] { 0 });
		defVals.put(War3ID.fromString("KPLT"), new float[] { 0 });
		defVals.put(War3ID.fromString("KPEL"), new float[] { 0 });
		defVals.put(War3ID.fromString("KPES"), new float[] { 0 });
		defVals.put(War3ID.fromString("KPEV"), new float[] { 1 });
		// PRE2
		defVals.put(War3ID.fromString("KP2S"), new float[] { 0 });
		defVals.put(War3ID.fromString("KP2R"), new float[] { 0 });
		defVals.put(War3ID.fromString("KP2L"), new float[] { 0 });
		defVals.put(War3ID.fromString("KP2G"), new float[] { 0 });
		defVals.put(War3ID.fromString("KP2E"), new float[] { 0 });
		defVals.put(War3ID.fromString("KP2N"), new float[] { 0 });
		defVals.put(War3ID.fromString("KP2W"), new float[] { 0 });
		defVals.put(War3ID.fromString("KP2V"), new float[] { 1 });
		// RIBB
		defVals.put(War3ID.fromString("KRHA"), new float[] { 0 });
		defVals.put(War3ID.fromString("KRHB"), new float[] { 0 });
		defVals.put(War3ID.fromString("KRAL"), new float[] { 1 });
		defVals.put(War3ID.fromString("KRCO"), new float[] { 0, 0, 0 });
		defVals.put(War3ID.fromString("KRTX"), new float[] { 0 });
		defVals.put(War3ID.fromString("KRVS"), new float[] { 1 });
		// CAMS
		defVals.put(War3ID.fromString("KCTR"), new float[] { 0, 0, 0 });
		defVals.put(War3ID.fromString("KTTR"), new float[] { 0, 0, 0 });
		defVals.put(War3ID.fromString("KCRL"), new float[] { 0 });
		// NODE
		defVals.put(War3ID.fromString("KGTR"), new float[] { 0, 0, 0 });
		defVals.put(War3ID.fromString("KGRT"), new float[] { 0, 0, 0, 1 });
		defVals.put(War3ID.fromString("KGSC"), new float[] { 1, 1, 1 });

	}

	@SuppressWarnings("unchecked")
	public Sd(final MdxModel model, final MdlxTimeline<TYPE> allKeys, final SdArrayDescriptor<TYPE> arrayDescriptor) {
		final List<Long> globalSequences = model.getGlobalSequences();
		final int globalSequenceId = allKeys.getGlobalSequenceId();
		final Integer forcedInterp = forcedInterpMap.get(allKeys.getName());

		this.model = model;
		this.name = allKeys.getName();
		this.defval = convertDefaultValue(defVals.get(allKeys.getName()));

		// Allow to force an interpolation type.
		// The game seems to do this with visibility tracks, where the type is
		// forced to None.
		// It came up as a bug report by a user who used the wrong interpolation
		// type.
		this.interpolationType = forcedInterp != null ? forcedInterp : allKeys.getInterpolationType().ordinal();

		// A track naming a global sequence the model does not have plays on the normal sequences.
		if ((globalSequenceId >= 0) && (globalSequenceId < globalSequences.size())) {
			this.global = true;
			final int[] starts = new int[1];
			final int[] ends = { (int) globalSequences.get(globalSequenceId).longValue() };
			final MdlxTimeline<TYPE> timeline = SdSequence.neededKeys(allKeys, starts, ends, true);
			this.sequences = new SdSequence<TYPE>(this, starts, ends, timeline, true, arrayDescriptor,
					SdSequence.sharedKeys(model, timeline));
		}
		else {
			final int[][] intervals = model.sequenceIntervals();
			final MdlxTimeline<TYPE> timeline = SdSequence.neededKeys(allKeys, intervals[0], intervals[1], false);
			this.sequences = new SdSequence<TYPE>(this, intervals[0], intervals[1], timeline, false, arrayDescriptor,
					SdSequence.sharedKeys(model, timeline));
		}
	}

	public int getValue(final TYPE out, final int sequence, final int frame, final int counter) {
		if (this.global) {
			final long end = this.sequences.getEnd(0);
			return this.sequences.getValue(this, out, 0, end == 0 ? 0 : counter % end);
		}
		else if ((sequence != -1) && (this.sequences.size() > sequence)) {
			return this.sequences.getValue(this, out, sequence, frame);
		}
		else {
			this.copy(out, this.defval);

			return -1;
		}
	}

	boolean isGlobal() {
		return this.global;
	}

	/** The keys of the sequence, null when they are not floats of this many each or lack the tangents asked for. */
	SdSequence.Run run(final int sequence, final int stride) {
		return this.sequences.run(this.global ? 0 : sequence, stride, this.interpolationType);
	}

	public boolean isVariant(final int sequence) {
		return !this.sequences.isConstant(this.global ? 0 : sequence);
	}

	boolean hasKeys(final int sequence) {
		return this.sequences.hasKeys(this.global ? 0 : sequence);
	}

	protected abstract TYPE convertDefaultValue(float[] defaultValue);

	protected abstract void copy(TYPE out, TYPE value);

	protected abstract void interpolate(TYPE out, TYPE[] values, TYPE[] inTans, TYPE[] outTans, int start, int end,
			float t);
}
