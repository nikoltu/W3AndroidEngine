package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.RemovablePathingMapInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CGroupMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search.TwoStagePathing;

/**
 * Many units in narrow places, each case on a made-up map of its own, with what became of the walks. Arguments of the
 * bench: cases, counts, how many times each, "details"; or "mine".
 */
public final class NarrowWalks {
	public static final String[] CASES = { "gap1", "gap2", "gap2script", "meet", "meetup", "meetgap", "meetopen", "ramp",
			"ring", "farms", "bigsmall", "bigsmallgap" };
	static final int CELLS = 160;
	/** The bench ends a walk after three minutes. */
	private static final int STEPS = 3600;
	private static final float CELL = 32f;
	private static final short WALL = (short) (PathingFlags.UNWALKABLE | PathingFlags.UNBUILDABLE);
	/** How far beside the places of the group it was sent with a unit may end up. */
	private static final float PLACE_REACH = 400f;
	/** What the unit walks between two looks at its direction. */
	private static final float LEG = 48f;

	private static final class Walker {
		private CUnit unit;
		private float goalX;
		private float goalY;
		private float legX;
		private float legY;
		private float directionX;
		private float directionY;
		private int turnsBack;
		private int endedStep = -1;
		private float reach;
		private boolean flies;
	}

	public final WalkingWorld world;
	private final List<Walker> walkers = new ArrayList<>();
	private final String name;
	private final int count;
	private final float shift;
	private RemovablePathingMapInstance gate;
	private int step;
	private long worst;
	private int mostSearches;
	private int stepsOver10;
	private int searchesAtSecond;
	private long hash = 1;

	/** @param variant shifts where the units start, as one walk more or less round the others is chance */
	public NarrowWalks(final String name, final int count, final int variant) throws IOException {
		this.name = name;
		this.count = count;
		this.shift = variant * 11f;
		this.world = new WalkingWorld(CELLS, ground(name));
		start();
	}

	private static short[] ground(final String name) {
		final short[] cells = new short[CELLS * CELLS];
		switch (name) {
		case "gap1":
			wall(cells, 80, 80, 1);
			break;
		case "gap2":
		case "gap2script":
			wall(cells, 80, 79, 2);
			break;
		case "bigsmallgap":
		case "farms":
		case "meetgap":
			wall(cells, 80, 78, 4);
			break;
		case "meet":
			// a corridor of 8 cells, 50 long
			for (int x = 55; x < 105; x++) {
				wall(cells, x, 76, 8);
			}
			break;
		case "meetup":
			for (int y = 55; y < 105; y++) {
				for (int x = 0; x < CELLS; x++) {
					if ((x < 76) || (x >= 84)) {
						cells[(y * CELLS) + x] = WALL;
					}
				}
			}
			break;
		case "ramp":
			// a cliff with a slanting ramp of 6 cells
			for (int x = 74; x < 86; x++) {
				wall(cells, x, 70 + (x - 74), 6);
			}
			break;
		default:
		}
		return cells;
	}

	private static void wall(final short[] cells, final int x, final int openFrom, final int open) {
		for (int y = 0; y < CELLS; y++) {
			if ((y < openFrom) || (y >= (openFrom + open))) {
				cells[(y * CELLS) + x] = WALL;
			}
		}
	}

	private void start() {
		final float middle = 80 * CELL;
		switch (this.name) {
		case "gap1":
			select(0, block(0, this.count, 1000, middle, 8f), 4100, middle);
			break;
		case "gap2script":
			for (final Walker walker : block(0, this.count, 1000, middle, 31f)) {
				send(walker, 4100, middle);
			}
			break;
		case "meetup":
			select(0, block(0, this.count / 2, middle, 1000, 31f), middle, 4300);
			select(1, block(1, this.count - (this.count / 2), middle, 4100, 31f), middle, 800);
			break;
		case "meet":
		case "meetgap":
		case "meetopen":
			select(0, block(0, this.count / 2, 1000, middle, 31f), 4300, middle);
			select(1, block(1, this.count - (this.count / 2), 4100, middle, 31f), 800, middle);
			break;
		case "ring":
			for (final Walker walker : block(0, this.count, 1000, middle, 31f)) {
				walker.reach = 700;
				send(walker, 3000, middle);
			}
			break;
		case "bigsmall":
		case "bigsmallgap":
			select(0, block(0, this.count, 1000, middle, 0f), 4100, middle);
			break;
		default:
			select(0, block(0, this.count, 1000, middle, 31f), 4100, middle);
		}
		final int fliers = this.count / 4;
		for (int i = 0; i < fliers; i++) {
			final Walker flier = walker(2, 700 + ((i % 5) * 70f), 1500 + ((i / 5) * 70f), 31f);
			TestObjects.set(flier.unit.getUnitType(), "movementType", MovementType.FLY);
			flier.flies = true;
			flier.reach = 500;
			send(flier, 4300, 3500);
		}
	}

	private List<Walker> block(final int owner, final int count, final float middleX, final float middleY,
			final float size) {
		final List<Walker> block = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			final float collision = size > 0 ? size : (i % 6) == 0 ? 48f : (i % 3) == 0 ? 32f : 16f;
			final float apart = size > 0 ? 72f : 130f;
			block.add(walker(owner, (middleX - 350 - this.shift) + ((i % 10) * apart),
					(middleY - ((count / 20f) * apart)) + this.shift + ((i / 10) * apart), collision));
		}
		return block;
	}

	private Walker walker(final int owner, final float x, final float y, final float collision) {
		final Walker walker = new Walker();
		walker.unit = this.world.unit(owner, x, y, 0f, 270, collision, 0.6f, 1.05f);
		walker.legX = x;
		walker.legY = y;
		walker.reach = 700;
		this.walkers.add(walker);
		return walker;
	}

	/** As a player sends what is selected. */
	private void select(final int owner, final List<Walker> selected, final float x, final float y) {
		final List<CUnit> units = new ArrayList<>();
		for (final Walker walker : selected) {
			units.add(walker.unit);
		}
		final float[] slots = CGroupMove.slots(this.world.simulation, units, x, y);
		for (int i = 0; i < units.size(); i++) {
			send(selected.get(i), slots[i * 2], slots[(i * 2) + 1]);
		}
		CGroupMove.linkMoving(units, false);
	}

	private void send(final Walker walker, final float x, final float y) {
		walker.goalX = x;
		walker.goalY = y;
		final AbilityTarget target = new AbilityPointTarget(x, y);
		this.world.order(walker.unit, target);
	}

	/** The opening of the farms closes after 10 s and is open again from 25 s on, over and over. */
	private void openAndClose() {
		final int phase = this.step % 500;
		if (this.name.equals("farms") && (phase == 200)) {
			final int[] pixels = new int[4 * 4];
			Arrays.fill(pixels, 0xFFFF00FF);
			this.gate = this.world.simulation.getPathingGrid().blitRemovablePathingOverlayTexture((80 * CELL) + 64,
					80 * CELL, 0, new ArgbImage(4, 4, pixels));
		}
		else if (this.name.equals("farms") && (phase == 0) && (this.gate != null)) {
			this.gate.remove();
			this.gate = null;
		}
	}

	/** Returns how many are still on their way. */
	public int step() {
		openAndClose();
		final long start = System.nanoTime();
		final int left = this.world.step();
		final long took = System.nanoTime() - start;
		this.worst = Math.max(this.worst, took);
		if (took > 10_000_000L) {
			this.stepsOver10++;
		}
		for (final Walker walker : this.walkers) {
			look(walker);
		}
		this.step++;
		if ((this.step % 20) == 0) {
			final int searches = this.world.searches();
			this.mostSearches = Math.max(this.mostSearches, searches - this.searchesAtSecond);
			this.searchesAtSecond = searches;
		}
		return left;
	}

	private void look(final Walker walker) {
		final float x = walker.unit.getX();
		final float y = walker.unit.getY();
		this.hash = (((this.hash * 31) + Float.floatToIntBits(x)) * 31) + Float.floatToIntBits(y);
		if ((walker.endedStep < 0) && !this.world.isWalking(walker.unit)) {
			walker.endedStep = this.step;
		}
		final float dx = x - walker.legX;
		final float dy = y - walker.legY;
		final float length = (float) Math.sqrt((dx * dx) + (dy * dy));
		if (length >= LEG) {
			if ((((dx * walker.directionX) + (dy * walker.directionY)) / length) < -0.5f) {
				walker.turnsBack++;
			}
			walker.directionX = dx / length;
			walker.directionY = dy / length;
			walker.legX = x;
			walker.legY = y;
		}
	}

	public void run(final int steps) {
		while ((this.step < steps) && (step() > 0)) {
			// goes on
		}
	}

	public void useTwoStageSearch() {
		TestObjects.set(this.world.simulation, "twoStagePathing",
				new TwoStagePathing(this.world.simulation.getPathingGrid(), this.world.simulation.getWorldCollision(), 16));
	}

	/** With the two-stage search the units of a group are given their places anew on the way: any of them will do. */
	private boolean isThere(final Walker walker) {
		if (isNear(walker, walker, walker.reach)) {
			return true;
		}
		if (this.world.simulation.usesTwoStagePathing() && !walker.flies) {
			for (final Walker other : this.walkers) {
				if ((other.unit.getPlayerIndex() == walker.unit.getPlayerIndex()) && !other.flies
						&& isNear(walker, other, PLACE_REACH)) {
					return true;
				}
			}
		}
		return false;
	}

	private static boolean isNear(final Walker walker, final Walker sent, final float reach) {
		return Math.hypot(walker.unit.getX() - sent.goalX, walker.unit.getY() - sent.goalY) <= reach;
	}

	public int stillWalking() {
		int still = 0;
		for (final Walker walker : this.walkers) {
			still += this.world.isWalking(walker.unit) ? 1 : 0;
		}
		return still;
	}

	/** Those whose order has ended or not, but who are not where they were sent. */
	public int notThere() {
		int missing = 0;
		for (final Walker walker : this.walkers) {
			missing += isThere(walker) ? 0 : 1;
		}
		return missing;
	}

	public int turnBackOften() {
		int often = 0;
		for (final Walker walker : this.walkers) {
			often += walker.turnsBack > 5 ? 1 : 0;
		}
		return often;
	}

	public float lastEnded() {
		int last = 0;
		for (final Walker walker : this.walkers) {
			last = Math.max(last, walker.endedStep < 0 ? this.step : walker.endedStep);
		}
		return last * WarsmashConstants.SIMULATION_STEP_TIME;
	}

	public int searches() {
		return this.world.searches();
	}

	/** Every place of every unit in every step. */
	public long fingerprint() {
		return this.hash;
	}

	public String row() {
		return String.format("%-11s %3d | %6.1f s | not there %3d, walking %3d | turn back %3d | >10ms %3d, worst %5.1f"
				+ " | searches %5d, %5.1f/s, most %4d | %016x", this.name, this.count, lastEnded(), notThere(), stillWalking(), turnBackOften(), this.stepsOver10,
				this.worst / 1e6, searches(), searches() / Math.max(0.05f, lastEnded()), this.mostSearches, this.hash);
	}

	/** Where those are that did not come. */
	public String missing() {
		final StringBuilder text = new StringBuilder();
		for (final Walker walker : this.walkers) {
			if (!isThere(walker)) {
				text.append(String.format("  %d%s size %.0f at %.0f,%.0f goal %.0f,%.0f %s %s%n", walker.unit.getHandleId(),
						walker.flies ? " flies" : "", walker.unit.getUnitType().getCollisionSize(), walker.unit.getX(),
						walker.unit.getY(), walker.goalX, walker.goalY,
						this.world.isWalking(walker.unit) ? "walking" : "ended " + walker.endedStep,
						walker.unit.getMoveBehavior().traceSummary()));
			}
		}
		return text.toString();
	}

	public static void main(final String[] args) throws IOException {
		if ((args.length > 0) && args[0].equals("mine")) {
			for (int warm = 0; warm < 2; warm++) {
				for (final int count : new int[] { 12, 40, 100 }) {
					System.out.println(new MineCrowd(count).run(2400));
				}
			}
			return;
		}
		final List<String> cases = args.length > 0 ? Arrays.asList(args[0].split(",")) : Arrays.asList(CASES);
		final String[] counts = (args.length > 1 ? args[1] : "12,40,100").split(",");
		final int variants = args.length > 2 ? Integer.parseInt(args[2]) : 3;
		for (int warm = 0; warm < 3; warm++) {
			new NarrowWalks("gap2", 40, 9 + warm).run(STEPS);
		}
		for (final String name : cases) {
			for (final String count : counts) {
				for (int variant = 0; variant < variants; variant++) {
					final NarrowWalks walks = new NarrowWalks(name, Integer.parseInt(count), variant);
					walks.run(STEPS);
					System.out.println(walks.row());
					if (args.length > 3) {
						System.out.print(walks.missing());
					}
				}
			}
		}
	}
}
