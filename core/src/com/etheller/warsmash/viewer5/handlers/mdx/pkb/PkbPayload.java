package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import java.util.HashMap;
import java.util.Map;

/** What a layer sends with one of its events to the layers that the event starts. */
public final class PkbPayload {
	private static final float NEAR = 1e-3f;

	private final Map<String, PkbValue> values = new HashMap<>();
	private int count;
	private boolean incomplete;

	/** How many children the event starts. */
	public int getCount() {
		return this.count;
	}

	void setCount(final int count) {
		this.count = count;
	}

	void setIncomplete() {
		this.incomplete = true;
	}

	/** Whether something was sent of which the name is not known. */
	boolean isIncomplete() {
		return this.incomplete;
	}

	/** The value sent under a name, or null. */
	public PkbValue get(final String name) {
		return this.values.get(name);
	}

	/** Whether another one has the same values, however many children it starts. */
	boolean isSame(final PkbPayload other) {
		if ((other == null) || !this.values.keySet().equals(other.values.keySet())) {
			return false;
		}
		for (final Map.Entry<String, PkbValue> entry : this.values.entrySet()) {
			final PkbValue mine = entry.getValue();
			final PkbValue others = other.values.get(entry.getKey());
			if ((mine.getBank() != others.getBank()) || (mine.isUnknown() != others.isUnknown())) {
				return false;
			}
			for (int i = 0; i < mine.getLaneCount(); i++) {
				if (mine.getBits(i) != others.getBits(i)) {
					return false;
				}
			}
		}
		return true;
	}

	/** Whether the values of another one are as good as these, but for what the steps of time make of them. */
	boolean isNear(final PkbPayload other) {
		if (!this.values.keySet().equals(other.values.keySet())) {
			return false;
		}
		for (final Map.Entry<String, PkbValue> entry : this.values.entrySet()) {
			final PkbValue mine = entry.getValue();
			final PkbValue others = other.values.get(entry.getKey());
			if ((mine.getBank() != others.getBank()) || (mine.isUnknown() != others.isUnknown())) {
				return false;
			}
			for (int i = 0; i < mine.getLaneCount(); i++) {
				if (mine.getBits(i) == others.getBits(i)) {
					continue;
				}
				final float value = mine.getFloat(i);
				if (PkbValue.holdsInts(mine.getBank())
						|| !(Math.abs(value - others.getFloat(i)) <= (NEAR * Math.max(1, Math.abs(value))))) {
					return false;
				}
			}
		}
		return true;
	}

	void put(final String name, final PkbValue value) {
		this.values.put(name, value);
	}
}
