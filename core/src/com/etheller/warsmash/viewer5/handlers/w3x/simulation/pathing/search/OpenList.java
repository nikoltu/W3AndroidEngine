package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search;

import java.util.Arrays;

/**
 * The nodes a search still has to look at, the cheapest first. Which of equally cheap ones comes first follows from the
 * way the heap is put in order, so its steps must stay as they are. A node that is put in again keeps its former place
 * in the list as well; that one counts as looked at when its turn comes, and is passed over. Nodes are numbers below
 * the capacity; {@link #forget} has to be called for each before its first use in a search.
 */
final class OpenList {
	static final int OUTDATED = -1;

	private static final int COST_SHIFT = 32;
	private static final int NODE_SHIFT = 10;
	private static final int TURNS = (1 << NODE_SHIFT) - 1;

	/** From 1 on, those below entry i being 2i and 2i + 1; each its cost, its node and the turn of that in one number. */
	private long[] entries = new long[256];
	private int last;
	/** Changes for a node with every put and take. */
	private int[] turnOfNode = new int[0];

	void clear(final int capacity) {
		if (capacity > (1 << (COST_SHIFT - NODE_SHIFT))) {
			throw new IllegalArgumentException("Too many nodes: " + capacity);
		}
		if (this.turnOfNode.length < capacity) {
			this.turnOfNode = new int[capacity];
		}
		this.last = 0;
	}

	void forget(final int node) {
		this.turnOfNode[node] = 0;
	}

	boolean isEmpty() {
		return this.last == 0;
	}

	void put(final int node, final int cost) {
		int place = ++this.last;
		if (place == this.entries.length) {
			this.entries = Arrays.copyOf(this.entries, place * 2);
		}
		final long[] list = this.entries;
		while ((place > 1) && (cost <= (int) (list[place >> 1] >> COST_SHIFT))) {
			list[place] = list[place >> 1];
			place >>= 1;
		}
		list[place] = ((long) cost << COST_SHIFT) | (((long) node << NODE_SHIFT) & 0xFFFFFFFFL)
				| (++this.turnOfNode[node] & TURNS);
	}

	/** The next node, or OUTDATED for one that was put in again later or has been taken since. */
	int take() {
		final long[] list = this.entries;
		final int first = (int) list[1];
		final int node = first >>> NODE_SHIFT;
		final int count = --this.last;
		if (count > 0) {
			final long moved = list[count + 1];
			final int cost = (int) (moved >> COST_SHIFT);
			int place = 1;
			while (place <= (count >> 1)) {
				int below = place * 2;
				int costBelow = (int) (list[below] >> COST_SHIFT);
				if (below < count) {
					final int other = (int) (list[below + 1] >> COST_SHIFT);
					if (other <= costBelow) {
						below++;
						costBelow = other;
					}
				}
				if (cost <= costBelow) {
					break;
				}
				list[place] = list[below];
				place = below;
			}
			list[place] = moved;
		}
		if ((first & TURNS) != (this.turnOfNode[node] & TURNS)) {
			return OUTDATED;
		}
		this.turnOfNode[node]++;
		return node;
	}
}
