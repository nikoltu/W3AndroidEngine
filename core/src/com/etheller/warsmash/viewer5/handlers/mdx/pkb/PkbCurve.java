package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

/** A curve sampler of an effect layer: values over time, with tangents or straight between the keys. */
public final class PkbCurve {
	private final float[] times;
	private final float[] values;
	private final float[] tangents;
	private final int componentCount;

	private PkbCurve(final float[] times, final float[] values, final float[] tangents, final int componentCount) {
		this.times = times;
		this.values = values;
		this.tangents = tangents;
		this.componentCount = componentCount;
	}

	/**
	 * @param times     the times of the keys, ascending
	 * @param values    the values, all components of a key together
	 * @param tangents  per key the arriving and the leaving tangent; null or too few when the curve has none
	 * @param valueType the number of components as the file tells it; when it is not 1 to 4 the lengths tell it
	 * @return null when the curve has no key or not a value for each
	 */
	public static PkbCurve of(final float[] times, final float[] values, final float[] tangents, final int valueType) {
		if (times.length == 0) {
			return null;
		}
		final int componentCount = (valueType >= 1) && (valueType <= PkbValue.LANES) ? valueType
				: values.length / times.length;
		if ((componentCount == 0) || (values.length < (componentCount * times.length))) {
			return null;
		}
		final boolean curved = (tangents != null) && (tangents.length >= (2 * values.length));
		return new PkbCurve(times, values, curved ? tangents : null, componentCount);
	}

	int getComponentCount() {
		return this.componentCount;
	}

	int getKeyCount() {
		return this.times.length;
	}

	float getTime(final int key) {
		return this.times[key];
	}

	/** Writes the value at a time into the lanes of the result, as many as both have. */
	public void sample(final float time, final PkbValue result) {
		final int laneCount = Math.min(this.componentCount, result.getLaneCount());
		final int last = this.times.length - 1;
		if (!(time > this.times[0])) {
			copyKey(0, laneCount, result);
			return;
		}
		if (time >= this.times[last]) {
			copyKey(last, laneCount, result);
			return;
		}
		int next = 1;
		while (this.times[next] <= time) {
			next++;
		}
		final int previous = next - 1;
		final float u = (time - this.times[previous]) / (this.times[next] - this.times[previous]);
		for (int i = 0; i < laneCount; i++) {
			final float from = this.values[(previous * this.componentCount) + i];
			final float to = this.values[(next * this.componentCount) + i];
			if (this.tangents == null) {
				result.setFloat(i, from + ((to - from) * u));
			}
			else {
				final float leaving = this.tangents[(((2 * previous) + 1) * this.componentCount) + i];
				final float arriving = this.tangents[(2 * next * this.componentCount) + i];
				final float u2 = u * u;
				final float u3 = u2 * u;
				result.setFloat(i, (((2 * u3) - (3 * u2) + 1) * from) + ((u3 - (2 * u2) + u) * leaving)
						+ (((3 * u2) - (2 * u3)) * to) + ((u3 - u2) * arriving));
			}
		}
	}

	private void copyKey(final int key, final int laneCount, final PkbValue result) {
		for (int i = 0; i < laneCount; i++) {
			result.setFloat(i, this.values[(key * this.componentCount) + i]);
		}
	}
}
