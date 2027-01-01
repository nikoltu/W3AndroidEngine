package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;

/**
 * Both searches against a plain one written straight from the rules: a list that is gone through for the lowest cost,
 * the last of equal ones, and squares worked out from the cells each time.
 */
class PlainSearchComparisonTest {
	private static final class Node {
		int x;
		int y;
		int size;
		int placeX;
		int placeY;
		int cost;
		int puts;
		Node parent;
	}

	private static final class Entry {
		final Node node;
		final int cost;
		final int put;

		Entry(final Node node, final int cost, final int put) {
			this.node = node;
			this.cost = cost;
			this.put = put;
		}
	}

	private abstract static class PlainSearch {
		final Map<Integer, Node> nodes = new LinkedHashMap<>();
		/** A heap from index 1 on; a node put in again stays in it with its old cost as well. */
		final List<Entry> open = new ArrayList<>(Collections.singletonList(null));
		Node nearest;
		long nearestDistance = Long.MAX_VALUE;
		int goalX;
		int goalY;
		int taken;

		abstract int measure(int dx, int dy);

		abstract int estimate(int dx, int dy);

		abstract void neighbours(Node node);

		/** The node a place is part of, or null when there is no room. */
		abstract Node nodeAt(int x, int y);

		void enter(final Node from, final int x, final int y) {
			final Node at = nodeAt(x, y);
			if (at == null) {
				return;
			}
			final int key = (at.y * 1000) + at.x;
			Node node = this.nodes.get(key);
			if (node == null) {
				node = at;
				final boolean atGoal = (from != null) && isGoal(node);
				node.placeX = atGoal ? this.goalX : x;
				node.placeY = atGoal ? this.goalY : y;
				node.cost = Integer.MAX_VALUE;
				this.nodes.put(key, node);
				final long dx = node.placeX - this.goalX;
				final long dy = node.placeY - this.goalY;
				if (((dx * dx) + (dy * dy)) < this.nearestDistance) {
					this.nearestDistance = (dx * dx) + (dy * dy);
					this.nearest = node;
				}
			}
			final int cost = from == null ? 0
					: from.cost + measure(node.placeX - from.placeX, node.placeY - from.placeY);
			if (cost < node.cost) {
				node.cost = cost;
				node.parent = from;
				put(node);
			}
		}

		private boolean isGoal(final Node node) {
			return (this.goalX >= node.x) && (this.goalY >= node.y) && (this.goalX < (node.x + node.size))
					&& (this.goalY < (node.y + node.size));
		}

		private void put(final Node node) {
			this.open.add(new Entry(node, total(node), ++node.puts));
			for (int i = this.open.size() - 1; (i > 1)
					&& (this.open.get(i).cost <= this.open.get(i / 2).cost); i /= 2) {
				Collections.swap(this.open, i, i / 2);
			}
		}

		private Entry take() {
			final Entry first = this.open.get(1);
			final Entry last = this.open.remove(this.open.size() - 1);
			final int count = this.open.size() - 1;
			if (count > 0) {
				this.open.set(1, last);
				for (int i = 1; (i * 2) <= count;) {
					int below = i * 2;
					if ((below < count) && (this.open.get(below + 1).cost <= this.open.get(below).cost)) {
						below++;
					}
					if (last.cost <= this.open.get(below).cost) {
						break;
					}
					Collections.swap(this.open, i, below);
					i = below;
				}
			}
			return first;
		}

		String search(final int startX, final int startY, final int limit) {
			Node end = null;
			while ((this.open.size() > 1) && (this.taken < limit) && (end == null)) {
				final Entry entry = take();
				final Node best = entry.node;
				this.taken++;
				if (entry.put != best.puts) {
					continue;
				}
				best.puts++;
				if (isGoal(best)) {
					end = best;
				}
				else {
					neighbours(best);
				}
			}
			final StringBuilder way = new StringBuilder();
			for (Node node = end != null ? end : this.nearest; node != null; node = node.parent) {
				way.insert(0, node.placeX + "," + node.placeY + " ");
			}
			return way + "after " + this.taken + (end != null ? " reached" : "");
		}

		private int total(final Node node) {
			return node.cost + estimate(node.placeX - this.goalX, node.placeY - this.goalY);
		}
	}

	private static final class PlainLongSearch extends PlainSearch {
		private final PathingGrid grid;
		private final int room;

		PlainLongSearch(final PathingGrid grid, final boolean wide) {
			this.grid = grid;
			this.room = wide ? 4 : 2;
		}

		@Override
		int measure(final int dx, final int dy) {
			return LongSearch.measure(dx, dy);
		}

		@Override
		int estimate(final int dx, final int dy) {
			return measure(dx, dy);
		}

		private boolean open(final int x, final int y) {
			for (int i = 0; i < (this.room * this.room); i++) {
				if (!MovementType.FOOT.isPathable(
						this.grid.getCellPathing((x * 2) + (i % this.room), (y * 2) + (i / this.room)))) {
					return false;
				}
			}
			return true;
		}

		@Override
		Node nodeAt(final int x, final int y) {
			for (int size = 8; size > 0; size /= 2) {
				final Node node = new Node();
				node.x = Math.floorDiv(x, size) * size;
				node.y = Math.floorDiv(y, size) * size;
				node.size = size;
				boolean open = true;
				for (int i = 0; (i < (size * size)) && open; i++) {
					open = open(node.x + (i % size), node.y + (i / size));
				}
				if (open) {
					return node;
				}
			}
			return null;
		}

		@Override
		void neighbours(final Node node) {
			final int endX = node.x + node.size;
			final int endY = node.y + node.size;
			side(node, node.y - 1, true);
			side(node, endX, false);
			side(node, endY, true);
			side(node, node.x - 1, false);
			corner(node, endX, node.y - 1, -1, 1);
			corner(node, endX, endY, -1, -1);
			corner(node, node.x - 1, endY, 1, -1);
			corner(node, node.x - 1, node.y - 1, 1, 1);
		}

		/** Every node along the side, at its place nearest to that of the node before. */
		private void side(final Node node, final int across, final boolean alongX) {
			final int from = alongX ? node.x : node.y;
			final int place = alongX ? node.placeX : node.placeY;
			for (int i = from; i < (from + node.size);) {
				final Node next = nodeAt(alongX ? i : across, alongX ? across : i);
				final int end = next == null ? i + 1 : Math.min(i + next.size, from + node.size);
				final int nearest = Math.max(i, Math.min(place, end - 1));
				enter(node, alongX ? nearest : across, alongX ? across : nearest);
				i = end;
			}
		}

		private void corner(final Node node, final int x, final int y, final int inX, final int inY) {
			final Node besideX = nodeAt(x + inX, y);
			final Node besideY = nodeAt(x, y + inY);
			final int least = node.size == 1 ? 1 : 2;
			if ((besideX != null) && (besideY != null) && (besideX.size >= least) && (besideY.size >= least)) {
				enter(node, x, y);
			}
		}
	}

	private static final class PlainLocalSearch extends PlainSearch {
		private static final int[][] STEPS = { { -1, -1 }, { 0, -1 }, { 1, -1 }, { -1, 0 }, { 1, 0 }, { -1, 1 },
				{ 0, 1 }, { 1, 1 } };
		private final PathingGrid grid;
		private final int cells;

		PlainLocalSearch(final PathingGrid grid, final int cells) {
			this.grid = grid;
			this.cells = cells;
		}

		@Override
		int measure(final int dx, final int dy) {
			return (dx != 0) && (dy != 0) ? 21 : 15;
		}

		@Override
		int estimate(final int dx, final int dy) {
			return LocalSearch.estimate(dx, dy);
		}

		@Override
		Node nodeAt(final int x, final int y) {
			for (int i = 0; i < (this.cells * this.cells); i++) {
				if (!MovementType.FOOT.isPathable(this.grid.getCellPathing((x - (this.cells / 2)) + (i % this.cells),
						(y - (this.cells / 2)) + (i / this.cells)))) {
					return null;
				}
			}
			final Node node = new Node();
			node.x = x;
			node.y = y;
			node.size = 1;
			return node;
		}

		@Override
		void neighbours(final Node node) {
			for (final int[] step : STEPS) {
				if ((step[0] == 0) || (step[1] == 0) || ((nodeAt(node.x + step[0], node.y) != null)
						&& (nodeAt(node.x, node.y + step[1]) != null))) {
					enter(node, node.x + step[0], node.y + step[1]);
				}
			}
		}
	}

	@Test
	void longWaysAreThoseOfThePlainSearch() {
		final Random random = new Random(31L);
		int compared = 0;
		for (int map = 0; map < 600; map++) {
			final int size = 16 + random.nextInt(48);
			final PathingGrid grid = SearchMaps.grid(size, size, SearchMaps.random(random, size, size));
			final boolean wide = random.nextInt(4) == 0;
			final TerrainSquares squares = new TerrainSquares(grid, MovementType.FOOT, wide);
			final int count = size / 2;
			final PlainLongSearch plain = new PlainLongSearch(grid, wide);
			final int startX = random.nextInt(count);
			final int startY = random.nextInt(count);
			plain.goalX = random.nextInt(count);
			plain.goalY = random.nextInt(count);
			if (!squares.isOpen(startX, startY) || ((startX == plain.goalX) && (startY == plain.goalY))) {
				continue;
			}
			final int limit = random.nextInt(3) == 0 ? 1 + random.nextInt(60) : 5000;
			plain.enter(null, startX, startY);
			final LongSearch search = new LongSearch();
			search.search(squares, startX, startY, plain.goalX, plain.goalY, limit, null);
			final StringBuilder way = new StringBuilder();
			for (int i = 0; i < search.getWayLength(); i++) {
				way.append(search.getPlaceX(i)).append(',').append(search.getPlaceY(i)).append(' ');
			}
			assertEquals(plain.search(startX, startY, limit),
					way + "after " + search.getNodesTaken() + (search.isReached() ? " reached" : ""), "map " + map);
			compared++;
		}
		assertEquals(true, compared > 200, "compared " + compared);
	}

	@Test
	void localWaysAreThoseOfThePlainSearch() {
		final Random random = new Random(32L);
		int compared = 0;
		for (int map = 0; map < 400; map++) {
			final int size = 10 + random.nextInt(25);
			final PathingGrid grid = SearchMaps.grid(size, size, SearchMaps.random(random, size, size));
			final float radius = 8f + (random.nextInt(4) * 16f);
			final UnitField field = new UnitField();
			field.set(grid, null, MovementType.FOOT, radius, null, null, 0);
			final PlainLocalSearch plain = new PlainLocalSearch(grid, PathFootprint.cells(radius));
			final int startX = random.nextInt(size);
			final int startY = random.nextInt(size);
			plain.goalX = random.nextInt(size);
			plain.goalY = random.nextInt(size);
			if (!field.isFree(startX, startY)) {
				continue;
			}
			final int limit = random.nextBoolean() ? 1 + random.nextInt(60) : 700;
			plain.enter(null, startX, startY);
			final LocalSearch search = new LocalSearch();
			search.search(field, size, size, startX, startY, plain.goalX, plain.goalY, limit);
			final StringBuilder way = new StringBuilder();
			for (int i = 0; i < search.getWayLength(); i++) {
				way.append(search.getWayX(i)).append(',').append(search.getWayY(i)).append(' ');
			}
			assertEquals(plain.search(startX, startY, limit),
					way + "after " + search.getNodesTaken() + (search.isReached() ? " reached" : ""), "map " + map);
			compared++;
		}
		assertEquals(true, compared > 150, "compared " + compared);
	}
}
