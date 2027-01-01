package com.etheller.warsmash.viewer5;

import java.util.ArrayList;
import java.util.List;

public class EmittedObjectUpdater {
	final List<EmittedObject> objects;
	private int alive;
	private int updates;
	private double seconds;
	private int caughtUp;

	public EmittedObjectUpdater() {
		this.objects = new ArrayList<>();
		this.alive = 0;
	}

	public void add(final EmittedObject object) {
		this.objects.add(object);
		this.alive++;
	}

	/** Counts the frames, so that an emitter can tell whether it was left out of some. */
	public int getUpdates() {
		return this.updates;
	}

	/** The time of all updates, of which an emitter out of view has none. */
	public double getSeconds() {
		return this.seconds;
	}

	/** How many objects came in this frame that would have come before if their emitters had been in view. */
	public int getCaughtUp() {
		return this.caughtUp;
	}

	public void addCaughtUp(final int count) {
		this.caughtUp += count;
	}

	public void update(final float dt) {
		this.updates++;
		this.seconds += dt;
		this.caughtUp = 0;
		for (int i = 0; i < this.alive; i++) {
			final EmittedObject object = this.objects.get(i);

			object.update(dt);

			if (object.health <= 0) {
				this.alive -= 1;

				object.emitter.kill(object);

				// Swap between this object and the last living object.
				// Decrement the iterator so the swapped object is updated this frame.
				if (i != this.alive) {
					this.objects.set(i, this.objects.remove(this.alive));
					i -= 1;
				}
				else {
					this.objects.remove(this.alive);
				}
			}
		}
	}
}
