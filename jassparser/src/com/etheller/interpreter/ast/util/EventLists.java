package com.etheller.interpreter.ast.util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;

/**
 * The registrations of an event are walked as they were when the event fired: a trigger a handler registers is
 * first run by the next event, and a registration a handler removes (a destroyed trigger) is not run any more.
 * Measured on 1.29.
 */
public final class EventLists {
	private EventLists() {
	}

	public static <E> Iterable<E> firing(final List<E> registered) {
		return firing(registered, registered);
	}

	/** Like {@link #firing(List)}, for an event that was for the registrations of an earlier time. */
	public static <E> Iterable<E> firing(final List<E> earlier, final List<E> registered) {
		if (registered.isEmpty()) {
			return Collections.emptyList();
		}
		final List<E> atFiring = new ArrayList<>(earlier);
		return () -> new Iterator<E>() {
			private int index;
			/** How far the registrations moved up because earlier ones were removed. */
			private int shift;
			private E upcoming;

			@Override
			public boolean hasNext() {
				while ((this.upcoming == null) && (this.index < atFiring.size())) {
					final int position = this.index++;
					final E candidate = atFiring.get(position);
					int found = position - this.shift;
					if ((found < 0) || (found >= registered.size()) || (registered.get(found) != candidate)) {
						found = registered.indexOf(candidate);
					}
					if (found >= 0) {
						this.shift = position - found;
						this.upcoming = candidate;
					}
				}
				return this.upcoming != null;
			}

			@Override
			public E next() {
				if (!hasNext()) {
					throw new NoSuchElementException();
				}
				final E result = this.upcoming;
				this.upcoming = null;
				return result;
			}
		};
	}
}
