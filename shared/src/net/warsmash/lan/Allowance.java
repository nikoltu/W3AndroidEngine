package net.warsmash.lan;

import net.warsmash.lan.transport.LanLoop;

/** Lets so many of something through at once, and so many a second after that. For one thread. */
public final class Allowance {
	private final int most;
	private final int perSecond;
	private long thousandths;
	private long filledAt;

	public Allowance(final int most, final int perSecond) {
		this.most = most;
		this.perSecond = perSecond;
		this.thousandths = most * 1000L;
		this.filledAt = LanLoop.nowMs();
	}

	public boolean take() {
		return take(LanLoop.nowMs());
	}

	/** As {@link #take()}, for one whose loop has a clock of its own. */
	public boolean take(final long now) {
		this.thousandths = Math.min(this.most * 1000L, this.thousandths + Math.max(0, now - this.filledAt) * this.perSecond);
		this.filledAt = now;
		if (this.thousandths < 1000) {
			return false;
		}
		this.thousandths -= 1000;
		return true;
	}
}
