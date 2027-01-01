package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

/** How many particles or children one call of a run asked for. */
public final class PkbEmission {
	public enum Kind {
		/** A steady stream; the rate is what counts, the count is what falls into this run. */
		GENERATE,
		/** Some or none at once. */
		TRIGGER,
		/** The times of an event stream that fell into the span asked for. */
		EVENT_STREAM
	}

	public final Kind kind;
	/** The running number of the generate or trigger call in its run, from 1; 0 for an event stream. */
	public final int key;
	public final int count;
	/** Per second; 0 for an event stream and for a run that took no time. */
	public final float rate;
	/** Whether the numbers rest on a value of a parent that could not be resolved. */
	public final boolean unknown;

	PkbEmission(final Kind kind, final int key, final int count, final float rate, final boolean unknown) {
		this.kind = kind;
		this.key = key;
		this.count = count;
		this.rate = rate;
		this.unknown = unknown;
	}
}
