package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Particles of a layer that are born together, or one after the other for some time. */
final class PkbBurst {
	/** Bursts nearer to each other than so many seconds are a stream. */
	private static final float STREAM_GAP = 0.2f;
	/** As are single particles that come evenly, when they are so many. */
	private static final int EVEN_BURSTS = 4;
	private static final float MOST_OF_EVEN_BURST = 2;
	/** The emitter has keys for each in each sequence. */
	private static final int MOST = 32;
	/** Seconds, and how many of them, in which parents without end are counted. */
	private static final float PARENT_STEP = 0.25f;
	private static final int PARENT_STEPS = 32;

	private static final int STEPS_AT_START = 30;

	/** Seconds after the start of the effect. */
	final float time;
	/** Seconds, infinite when it goes on as long as the effect; 0 for those that are born together. */
	final float duration;
	/** How many, or how many a second when there is a duration. */
	final float amount;

	PkbBurst(final float time, final float duration, final float amount) {
		this.time = time;
		this.duration = duration;
		this.amount = amount;
	}

	boolean isStream() {
		return this.duration > 0;
	}

	float getEnd() {
		return this.time + this.duration;
	}

	PkbBurst times(final float factor) {
		return new PkbBurst(this.time, this.duration, this.amount * factor);
	}

	private float getTotal() {
		return isStream() ? this.amount * this.duration : this.amount;
	}

	/** How many of them are alive at a time when each lives so long. */
	private float countAlive(final float at, final float lifetime) {
		if (isStream()) {
			return this.amount * Math.max(Math.min(at, getEnd()) - Math.max(at - lifetime, this.time), 0);
		}
		return (this.time <= at) && (this.time > (at - lifetime)) ? this.amount : 0;
	}

	/** The most that are ever alive together. */
	static float mostAlive(final List<PkbBurst> bursts, final float lifetime) {
		float most = 0;
		for (final PkbBurst last : bursts) {
			final float at = last.time + Math.min(last.duration, lifetime);
			float alive = 0;
			for (final PkbBurst burst : bursts) {
				alive += burst.countAlive(at, lifetime);
			}
			most = Math.max(most, alive);
		}
		return most;
	}

	/**
	 * Makes streams of the bursts that follow each other closely.
	 *
	 * @param bursts  in the order of their times
	 * @param watched the time until which they are known
	 * @param end     until when a stream goes on that has not stopped by then
	 */
	static List<PkbBurst> gather(final List<PkbBurst> bursts, final float watched, final float end) {
		final List<PkbBurst> gathered = new ArrayList<>();
		if (comeEvenly(bursts)) {
			gathered.add(stream(bursts, watched, end));
			return gathered;
		}
		int first = 0;
		for (int i = 1; i <= bursts.size(); i++) {
			if ((i < bursts.size()) && ((bursts.get(i).time - bursts.get(i - 1).time) < STREAM_GAP)) {
				continue;
			}
			final List<PkbBurst> close = bursts.subList(first, i);
			if ((bursts.get(i - 1).time - bursts.get(first).time) >= STREAM_GAP) {
				gathered.add(stream(close, watched, end));
			}
			else {
				gathered.add(new PkbBurst(bursts.get(first).time, 0, total(close)));
			}
			first = i;
		}
		return gathered;
	}

	private static boolean comeEvenly(final List<PkbBurst> bursts) {
		if ((bursts.size() < EVEN_BURSTS) || (total(bursts) > (MOST_OF_EVEN_BURST * bursts.size()))) {
			return false;
		}
		float least = Float.POSITIVE_INFINITY;
		float greatest = 0;
		for (int i = 1; i < bursts.size(); i++) {
			final float gap = bursts.get(i).time - bursts.get(i - 1).time;
			least = Math.min(least, gap);
			greatest = Math.max(greatest, gap);
		}
		return (greatest - least) < (STREAM_GAP / 2);
	}

	private static float total(final List<PkbBurst> bursts) {
		float total = 0;
		for (final PkbBurst burst : bursts) {
			total += burst.getTotal();
		}
		return total;
	}

	private static PkbBurst stream(final List<PkbBurst> bursts, final float watched, final float end) {
		final float start = bursts.get(0).time;
		final float last = bursts.get(bursts.size() - 1).time;
		final float gap = (last - start) / (bursts.size() - 1);
		final float duration = (last - start) + gap;
		final boolean goesOn = (last + Math.max(2 * gap, STREAM_GAP / 2)) >= watched;
		return new PkbBurst(start, goesOn ? end - start : duration, total(bursts) / duration);
	}

	/**
	 * When particles are born of others that are born themselves.
	 *
	 * @param started what each parent starts, from its own birth on
	 * @return null when their number grows without end
	 */
	static List<PkbBurst> combine(final List<PkbBurst> parents, final List<PkbBurst> started) {
		final List<PkbBurst> bursts = new ArrayList<>();
		final List<PkbBurst> streams = new ArrayList<>();
		for (final PkbBurst parent : parents) {
			for (final PkbBurst start : started) {
				final float time = parent.time + start.time;
				if (parent.isStream() && start.isStream()) {
					if (Float.isInfinite(start.duration)) {
						return null;
					}
					// as many as there are when some parents are at their start and others at their end
					streams.add(new PkbBurst(time + (start.duration / 2), parent.duration,
							parent.amount * start.getTotal()));
				}
				else if (parent.isStream() || start.isStream()) {
					streams.add(new PkbBurst(time, Math.max(parent.duration, start.duration),
							parent.amount * start.amount));
				}
				else {
					bursts.add(new PkbBurst(time, 0, parent.amount * start.amount));
				}
			}
		}
		bursts.sort(Comparator.comparingDouble(burst -> burst.time));
		if (!bursts.isEmpty()) {
			streams.addAll(gather(bursts, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY));
		}
		streams.sort(Comparator.comparingDouble(burst -> burst.time));
		return streams.size() > MOST ? asOneStream(streams) : streams;
	}

	/**
	 * Like {@link #combine} for parents that keep coming, never die and never stop to start others: more and more are
	 * born until so many are alive, or until no effect is shown any longer.
	 */
	static List<PkbBurst> combineUntil(final List<PkbBurst> parents, final List<PkbBurst> started, final float lifetime,
			final float mostAlive) {
		final List<PkbBurst> bounded = new ArrayList<>();
		for (final PkbBurst parent : parents) {
			if (!parent.isStream()) {
				bounded.add(parent);
				continue;
			}
			for (int i = 0; (i < PARENT_STEPS) && ((i * PARENT_STEP) < parent.duration); i++) {
				bounded.add(new PkbBurst(parent.time + (i * PARENT_STEP), 0,
						parent.amount * Math.min(PARENT_STEP, parent.duration - (i * PARENT_STEP))));
			}
		}
		final List<PkbBurst> all = combine(bounded, started);
		final List<PkbBurst> kept = new ArrayList<>();
		for (final PkbBurst burst : all) {
			kept.add(burst);
			final float alive = mostAlive(kept, lifetime);
			if (alive > mostAlive) {
				kept.remove(kept.size() - 1);
				final float before = mostAlive(kept, lifetime);
				kept.add(burst.times(((mostAlive - before) / (alive - before))));
				break;
			}
		}
		return kept;
	}

	/**
	 * Like {@link #combineUntil} for particles that never die either, which are all there from the start: as many as are
	 * born in the first second, at least one.
	 */
	static List<PkbBurst> combineAtStart(final List<PkbBurst> parents, final List<PkbBurst> started, final float most) {
		float first = Float.POSITIVE_INFINITY;
		for (final PkbBurst parent : parents) {
			for (final PkbBurst start : started) {
				first = Math.min(first, parent.time + start.time);
			}
		}
		float count = 0;
		for (final PkbBurst parent : parents) {
			final float seconds = Math.min(parent.duration, 1);
			final int steps = parent.isStream() ? STEPS_AT_START : 1;
			for (int i = 0; i < steps; i++) {
				final float age = (first + 1) - parent.time - (((i + 0.5f) / steps) * seconds);
				for (final PkbBurst start : started) {
					count += (parent.isStream() ? (parent.amount * seconds) / steps : parent.amount)
							* start.countAlive(age, Float.POSITIVE_INFINITY);
				}
			}
		}
		return Collections.singletonList(new PkbBurst(first, 0, Math.max(1, Math.min(count, most))));
	}

	private static List<PkbBurst> asOneStream(final List<PkbBurst> bursts) {
		final float start = bursts.get(0).time;
		float end = start;
		float endlessAmount = 0;
		float total = 0;
		for (final PkbBurst burst : bursts) {
			if (Float.isInfinite(burst.duration)) {
				endlessAmount += burst.amount;
			}
			else {
				total += burst.getTotal();
				end = Math.max(end, burst.getEnd());
			}
		}
		if (endlessAmount > 0) {
			return Collections.singletonList(new PkbBurst(start, Float.POSITIVE_INFINITY, endlessAmount));
		}
		return Collections.singletonList(new PkbBurst(start, end - start, total / (end - start)));
	}
}
