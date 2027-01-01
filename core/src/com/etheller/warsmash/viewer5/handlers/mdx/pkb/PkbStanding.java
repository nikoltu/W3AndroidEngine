package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import java.util.ArrayList;
import java.util.List;

/** What an endless particle is drawn with from the start of the effect until it stays, and after the effect stops. */
final class PkbStanding {
	/** Seconds between two looks at it. */
	static final float STEP = 1 / 30f;
	/** What does not change for so many looks stays. */
	private static final int STEADY = 30;
	/** Longer than that nothing is followed; the longest sequences take about as much. */
	static final int MOST = 300;
	/** Looks at the end of what never stays, of which the mean is taken for what it stays at. */
	private static final int MEANT = 60;
	private static final float ALLOWED_CHANGE = 0.01f;

	private final List<PkbValue[]> start = new ArrayList<>();
	private final List<PkbValue[]> stop = new ArrayList<>();
	private int startLength;
	private int stopLength;
	boolean goesOn;

	/** Takes what it is drawn with at the next look; false when it has been the same for long enough. */
	boolean addToStart(final PkbValue size, final PkbValue color) {
		final PkbValue[] look = { copy(size), copy(color) };
		if ((this.start.size() == 1) && isNoNumber(this.start.get(0))) {
			// such as a division by the time, which is 0 then
			this.start.set(0, look);
		}
		this.start.add(look);
		if (differ(look, this.start.get(this.startLength))) {
			this.startLength = this.start.size() - 1;
		}
		return (this.start.size() - this.startLength) <= STEADY;
	}

	/** To be told when it has been followed long enough without coming to stay. */
	void endStart() {
		if (this.start.size() < MOST) {
			return;
		}
		this.goesOn = true;
		this.startLength = this.start.size() - 1;
		final PkbValue[] last = this.start.get(this.startLength);
		for (int i = 0; i < last.length; i++) {
			for (int lane = 0; (last[i] != null) && (lane < last[i].getLaneCount()); lane++) {
				float sum = 0;
				for (int back = 0; back < MEANT; back++) {
					sum += this.start.get(this.startLength - back)[i].getFloat(lane);
				}
				last[i].setFloat(lane, sum / MEANT);
			}
		}
	}

	/** The same after the effect was stopped; false when the particle is gone or stays, which the engine ends at once. */
	boolean addToStop(final PkbValue size, final PkbValue color) {
		final PkbValue[] look = { copy(size), copy(color) };
		this.stop.add(look);
		if (!isSeen(look)) {
			// one that is gone at the first look does not fade
			this.stopLength = this.stop.size() == 1 ? 0 : this.stop.size();
			return false;
		}
		return (this.stop.size() < STEADY) || differ(look, this.stop.get(this.stop.size() - STEADY));
	}

	boolean isEverSeen() {
		for (final PkbValue[] look : this.start) {
			if (isSeen(look)) {
				return true;
			}
		}
		return false;
	}

	/** What it is drawn with, the size first, at a share of the start and the stop together. */
	PkbValue[] at(final float share) {
		final int place = Math.round(share * (this.startLength + this.stopLength));
		return place <= this.startLength ? this.start.get(Math.min(place, this.start.size() - 1))
				: this.stop.get(Math.min(place - this.startLength, this.stop.size()) - 1);
	}

	/** One of another particle, for which the same number of looks is taken. */
	PkbStanding another() {
		final PkbStanding another = new PkbStanding();
		another.startLength = this.startLength;
		another.stopLength = this.stopLength;
		return another;
	}

	boolean lacksStart() {
		return this.start.size() <= this.startLength;
	}

	boolean lacksStop() {
		return this.stop.size() < this.stopLength;
	}

	void addOfAnother(final PkbValue size, final PkbValue color, final boolean stopped) {
		(stopped ? this.stop : this.start).add(new PkbValue[] { copy(size), copy(color) });
	}

	/** Not later than the last of the places for which the look is kept, that it does not stay on its way out. */
	float getStartSeconds() {
		final int length = this.startLength + this.stopLength;
		return length == 0 ? 0
				: (((this.startLength * PkbTable.STEPS) / length) / (float) PkbTable.STEPS) * length * STEP;
	}

	float getStopSeconds() {
		return this.stopLength == 0 ? 0 : ((this.startLength + this.stopLength) * STEP) - getStartSeconds();
	}

	private static PkbValue copy(final PkbValue value) {
		return value == null ? null : new PkbValue().set(value);
	}

	private static boolean isNoNumber(final PkbValue[] look) {
		for (final PkbValue value : look) {
			for (int lane = 0; (value != null) && (lane < value.getLaneCount()); lane++) {
				if (Float.isNaN(value.getFloat(lane)) || Float.isInfinite(value.getFloat(lane))) {
					return true;
				}
			}
		}
		return false;
	}

	private static boolean isSeen(final PkbValue[] look) {
		return ((look[0] == null) || (Math.max(PkbTable.lanes(look[0], 0, 2)[0], PkbTable.lanes(look[0], 0, 2)[1]) > 0))
				&& ((look[1] == null) || (PkbTable.lanes(look[1], 3, 1)[0] > 0));
	}

	private static boolean differ(final PkbValue[] a, final PkbValue[] b) {
		for (int i = 0; i < a.length; i++) {
			for (int lane = 0; (a[i] != null) && (lane < a[i].getLaneCount()); lane++) {
				final float first = a[i].getFloat(lane);
				final float second = b[i].getFloat(lane);
				if (Math.abs(first - second) > (ALLOWED_CHANGE * Math.max(Math.abs(first), Math.abs(second)))) {
					return true;
				}
			}
		}
		return false;
	}
}
