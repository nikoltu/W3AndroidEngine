package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStun;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * Plays hours of random orders on random maps whose ground changes, with units of every way to move that a script moves,
 * pauses, hides and slows, and names whoever stands still although it is on its way, walks into a wall or jumps. Run
 * {@link #main} with the first map, how many maps, how many minutes each and what may happen besides orders.
 */
final class LongWalks extends SimulationTestWorld {
	static final int GROUND = 1;
	static final int SCRIPT = 2;
	static final int ALL = GROUND | SCRIPT;
	/** Nobody is told to follow a unit: only moves, attack-moves and patrols to points, and attacks. */
	static final int POINTS = 4;
	/** Still on its way to a point no ground leads to. */
	static final String HAS_NO_WAY = "has no way";
	private static final int MINUTE = 60 * SECOND;
	private static final int UNITS = 40;
	/** A unit that starts to walk goes off others it stands on and off closed ground, 128 and half a cell either way. */
	private static final double MOST_ASIDE = 204;
	private static final short WATER = PathingFlags.UNWALKABLE | PathingFlags.UNBUILDABLE;
	private static final War3ID TREE = War3ID.fromString("LTlt");
	private static final War3ID GATE = War3ID.fromString("LTg1");
	private static final War3ID STUN = War3ID.fromString("BPSE");
	private static final War3ID[] KINDS = { MURLOC, STRONG, GIANT, War3ID.fromString("xhov"),
			War3ID.fromString("xamp"), War3ID.fromString("xshp"), FLYER, War3ID.fromString("xsma") };
	private static final int[] ORDERS = { OrderIds.move, OrderIds.move, OrderIds.move, OrderIds.attack, OrderIds.patrol,
			OrderIds.smart };

	/** What is known of a unit from step to step. */
	private static final class Watched {
		CUnit unit;
		float x;
		float y;
		boolean open;
		float stayX;
		float stayY;
		int staySince;
		boolean named;
		String order = "";
	}

	final Map<String, Integer> cases = new TreeMap<>();
	final List<String> examples = new ArrayList<>();
	private final List<Watched> units = new ArrayList<>();
	private final List<CDestructable> trees = new ArrayList<>();
	private final List<CDestructable> gates = new ArrayList<>();
	private final List<CUnit> buildings = new ArrayList<>();
	private final int seed;
	private final int events;
	private final Random random;
	private int step;
	private int lastGroundChange;

	LongWalks(final int seed, final int events) throws Exception {
		this.seed = seed;
		this.events = events;
		this.random = new Random(seed);
		setUp();
		TestObjects.set(this.types.get(GIANT), "collisionSize", 48f);
		TestObjects.set(this.types.get(STRONG), "collisionSize", 32f);
		mover("xhov", MovementType.HOVER, 32f);
		mover("xamp", MovementType.AMPHIBIOUS, 16f);
		mover("xshp", MovementType.FLOAT, 48f);
		mover("xsma", MovementType.HORSE, 8f);
		TestObjects.set(this.types.get(FLYER), "collisionSize", 32f);
		TestObjects.set(this.types.get(HALL), "maxLife", 100000);
		destructableType(TREE, CTargetType.TREE, 50, 0, closed(2, 2), null);
		destructableType(GATE, CTargetType.DEBRIS, 500, 0, closed(2, 8), null);
		makeMap();
	}

	private void mover(final String id, final MovementType movementType, final float collisionSize) {
		final CUnitType type = type(War3ID.fromString(id), false, 1, 0, 100);
		TestObjects.set(type, "movementType", movementType);
		TestObjects.set(type, "collisionSize", collisionSize);
	}

	private void makeMap() {
		// the ground of the map itself: what setCellPathing changes counts as changed by a script
		final short[] cells = (short[]) TestObjects.get(this.grid, "pathingGrid");
		Arrays.fill(cells, PathingFlags.UNSWIMABLE);
		final int lakes = 1 + this.random.nextInt(4);
		for (int i = 0; i < lakes; i++) {
			final int radius = 15 + this.random.nextInt(30);
			round(cells, this.random.nextInt(CELLS), this.random.nextInt(CELLS), radius, WATER);
			// shallows, where walkers and ships both come
			round(cells, this.random.nextInt(CELLS), this.random.nextInt(CELLS), radius / 3, PathingFlags.UNBUILDABLE);
		}
		for (int i = this.random.nextInt(6); i > 0; i--) {
			final boolean across = this.random.nextBoolean();
			final int at = 20 + this.random.nextInt(CELLS - 40);
			final int from = this.random.nextInt(CELLS / 2);
			final int to = from + (CELLS / 3);
			final int gap = from + this.random.nextInt(CELLS / 3);
			for (int cell = from; cell < to; cell++) {
				if ((cell < gap) || (cell > (gap + 5))) {
					for (int thick = 0; thick < 3; thick++) {
						cells[across ? (((at + thick) * CELLS) + cell) : ((cell * CELLS) + at + thick)] = WATER
								| PathingFlags.UNSWIMABLE;
					}
				}
			}
		}
		for (int i = 0; i < 25; i++) {
			final float x = 300 + this.random.nextInt((int) SIZE - 900);
			final float y = 300 + this.random.nextInt((int) SIZE - 900);
			for (int tree = this.random.nextInt(24); tree >= 0; tree--) {
				tree(x + (this.random.nextInt(8) * 64), y + (this.random.nextInt(8) * 64));
			}
		}
		for (int i = 0; i < 6; i++) {
			this.gates.add(destructable(GATE, 64 * (6 + this.random.nextInt((CELLS / 2) - 12)),
					64 * (6 + this.random.nextInt((CELLS / 2) - 12))));
		}
		for (int i = 0; i < 6; i++) {
			building();
		}
		for (int i = 0; i < UNITS; i++) {
			born();
		}
	}

	private static void round(final short[] cells, final int atX, final int atY, final int radius, final short flags) {
		for (int y = Math.max(0, atY - radius); y < Math.min(CELLS, atY + radius); y++) {
			for (int x = Math.max(0, atX - radius); x < Math.min(CELLS, atX + radius); x++) {
				if ((((x - atX) * (x - atX)) + ((y - atY) * (y - atY))) < (radius * radius)) {
					cells[(y * CELLS) + x] = flags;
				}
			}
		}
	}

	private void tree(final float x, final float y) {
		this.trees.add(destructable(TREE, x, y));
		this.lastGroundChange = this.step;
	}

	private void building() {
		final float x = 64 * (6 + this.random.nextInt((CELLS / 2) - 12));
		final float y = 64 * (6 + this.random.nextInt((CELLS / 2) - 12));
		final CUnit building = create(HALL, this.random.nextInt(3), x, y);
		this.buildings.add(building);
		for (final Watched watched : this.units) {
			if (!watched.unit.isDead() && !watched.unit.isHidden() && isOver(watched.unit, building)) {
				watched.unit.pushOutOfNewStructure(this.game, building);
				placed(watched);
			}
		}
		this.lastGroundChange = this.step;
	}

	private static boolean isOver(final CUnit unit, final CUnit building) {
		final float reach = ((HALL_CELLS / 2) * 32) + unit.getUnitType().getCollisionSize();
		return (unit.getUnitType().getMovementType() != MovementType.FLY)
				&& (Math.abs(unit.getX() - building.getX()) < reach) && (Math.abs(unit.getY() - building.getY()) < reach);
	}

	private void born() {
		final War3ID kind = KINDS[this.random.nextInt(KINDS.length)];
		final MovementType movementType = this.types.get(kind).getMovementType();
		final float size = this.types.get(kind).getCollisionSize();
		for (int i = 0; i < 1000; i++) {
			final float x = 200 + this.random.nextInt((int) SIZE - 400);
			final float y = 200 + this.random.nextInt((int) SIZE - 400);
			if (this.grid.isPathable(x, y, movementType, size)) {
				final Watched watched = new Watched();
				watched.unit = create(kind, this.random.nextInt(3), x, y);
				placed(watched);
				this.units.add(watched);
				return;
			}
		}
	}

	/** The unit was put where it is now. */
	private void placed(final Watched watched) {
		watched.x = watched.unit.getX();
		watched.y = watched.unit.getY();
		watched.open = isOpen(watched);
		stays(watched);
	}

	private void stays(final Watched watched) {
		watched.stayX = watched.unit.getX();
		watched.stayY = watched.unit.getY();
		watched.staySince = this.step;
		watched.named = false;
	}

	private boolean isOpen(final Watched watched) {
		final CUnit unit = watched.unit;
		return this.grid.isPathable(unit.getX(), unit.getY(), unit.getMovementType(),
				unit.getUnitType().getCollisionSize());
	}

	private AbilityPointTarget somewhere() {
		return new AbilityPointTarget(this.random.nextInt((int) SIZE), this.random.nextInt((int) SIZE));
	}

	private void orders() {
		final Watched watched = this.units.get(this.random.nextInt(this.units.size()));
		if (watched.unit.isDead()) {
			return;
		}
		final int order = ORDERS[this.random.nextInt(ORDERS.length)];
		final AbilityTarget target;
		switch (this.random.nextInt(5)) {
		case 0:
			target = this.units.get(this.random.nextInt(this.units.size())).unit;
			break;
		case 1:
			target = this.buildings.isEmpty() ? somewhere()
					: this.buildings.get(this.random.nextInt(this.buildings.size()));
			break;
		default:
			target = somewhere();
			break;
		}
		if ((target == watched.unit) || (((this.events & POINTS) != 0) && (target instanceof CUnit)
				&& (order != OrderIds.attack))) {
			return;
		}
		if ((target instanceof AbilityPointTarget) && (order != OrderIds.attack) && (this.random.nextInt(3) == 0)) {
			// several points one after the other
			watched.unit.order(this.game, new COrderTargetPoint(watched.unit.getPlayerIndex(),
					watched.unit.getFirstAbilityOfType(CAbilityMove.class).getHandleId(), order,
					(AbilityPointTarget) target, true), true);
			return;
		}
		if (watched.unit.order(this.game, order, target)) {
			watched.order = order + " to " + (target instanceof CUnit ? describe((CUnit) target)
					: (target.getX() + "," + target.getY())) + " at " + this.step;
			// an order puts a unit that stands on others or on closed ground beside them
			placed(watched);
		}
	}

	private void changeGround() {
		switch (this.random.nextInt(8)) {
		case 0:
			tree(this.random.nextInt((int) SIZE), this.random.nextInt((int) SIZE));
			break;
		case 1:
			if (!this.trees.isEmpty()) {
				this.trees.remove(this.random.nextInt(this.trees.size())).setLife(this.game, 0);
			}
			break;
		case 2:
			if (this.buildings.size() < 12) {
				building();
			}
			break;
		case 3:
			if (this.buildings.size() > 3) {
				this.buildings.remove(this.random.nextInt(this.buildings.size())).kill(this.game);
			}
			break;
		case 4:
			final int x = this.random.nextInt(CELLS - 10);
			final int y = this.random.nextInt(CELLS - 10);
			final boolean shut = this.random.nextBoolean();
			for (int cell = 0; cell < 8; cell++) {
				this.grid.setTerrainFlag((x * 32) + 16, ((y + cell) * 32) + 16, PathingFlags.UNWALKABLE, shut);
			}
			break;
		case 5:
		case 6:
			final CDestructable gate = this.gates.get(this.random.nextInt(this.gates.size()));
			if (gate.isDead()) {
				gate.setLife(this.game, gate.getMaxLife());
			}
			else {
				gate.setLife(this.game, 0);
			}
			break;
		default:
			// a tree right on the way of somebody
			final Watched watched = this.units.get(this.random.nextInt(this.units.size()));
			tree(watched.unit.getX() + 150, watched.unit.getY());
			break;
		}
		this.lastGroundChange = this.step;
	}

	private void script() {
		final Watched watched = this.units.get(this.random.nextInt(this.units.size()));
		final CUnit unit = watched.unit;
		if (unit.isDead()) {
			return;
		}
		switch (this.random.nextInt(9)) {
		case 0:
			CUnitScriptPlacement.setX(unit, Math.min(unit.getX() + 200, SIZE - 100), this.game);
			this.game.unitRepositioned(unit);
			placed(watched);
			break;
		case 1:
			CUnitScriptPlacement.endOrder(unit, this.game);
			final AbilityPointTarget place = somewhere();
			CUnitScriptPlacement.place(unit, place.x, place.y, this.game);
			placed(watched);
			break;
		case 2:
		case 3:
			unit.pauseByScript(!unit.isPaused(), this.game);
			stays(watched);
			break;
		case 4:
			unit.setHiddenByScript(!unit.isHidden());
			if (unit.isHidden()) {
				this.game.unitHiddenByScript(unit);
			}
			stays(watched);
			break;
		case 5:
			unit.setSpeed(new int[] { 0, 1, 100, 270, 270, 270, 522, 5000 }[this.random.nextInt(8)]);
			stays(watched);
			break;
		case 6:
			unit.setPathingDisabled(!unit.isPathingDisabled());
			placed(watched);
			break;
		case 7:
			unit.add(this.game, new CBuffStun(this.game.getHandleIdAllocator().createId(), STUN,
					1 + this.random.nextInt(10)));
			stays(watched);
			break;
		default:
			unit.setSpeed(270);
			if (unit.isPaused()) {
				unit.pauseByScript(false, this.game);
			}
			unit.setHiddenByScript(false);
			unit.setPathingDisabled(false);
			placed(watched);
			break;
		}
	}

	private void name(final String what, final Watched watched) {
		final CUnit unit = watched.unit;
		final String kind = what + " " + unit.getUnitType().getMovementType();
		if (this.cases.merge(kind, 1, Integer::sum) <= 3) {
			this.examples.add("map " + this.seed + " step " + this.step + ": " + kind + surroundings(unit) + ", "
					+ describe(unit) + " of " + unit.getPlayerIndex() + " open " + isOpen(watched) + " from " + watched.x
					+ "," + watched.y + " open " + watched.open + " ground " + (this.step - this.lastGroundChange)
					+ " speed " + unit.getSpeed() + " ordered " + watched.order + " | "
					+ (unit.getMoveBehavior() == null ? "" : unit.getMoveBehavior().traceSummary() + " for "
							+ unit.getMoveBehavior().getTarget())
					+ ground(unit));
		}
	}

	/** The cells round the unit, closed ones marked, the middle one its own. */
	private String ground(final CUnit unit) {
		final StringBuilder text = new StringBuilder(" cells");
		for (int y = 3; y >= -3; y--) {
			text.append(' ');
			for (int x = -3; x <= 3; x++) {
				text.append(this.grid.isPathable(unit.getX() + (x * 32), unit.getY() + (y * 32), unit.getMovementType())
						? '.' : '#');
			}
		}
		return text.toString();
	}

	/** Whether the unit walks or, as the follow and the patrol do between two walks, is about to. */
	private static boolean isOnItsWay(final CUnit unit) {
		final CBehavior behavior = unit.getCurrentBehavior();
		if ((unit.getMoveBehavior() != null) && (unit.orders.defaultBehavior == unit.getMoveBehavior())
				&& (unit.getMoveBehavior().getRangedBehavior() != unit.getFollowBehavior())) {
			// a follower that has fought stays where the fight left it
			return false;
		}
		return (behavior == unit.getMoveBehavior()) || (behavior == unit.getPatrolBehavior())
				|| (behavior == unit.getFollowBehavior()) || (behavior == unit.getAttackMoveBehavior());
	}

	/** Whether open ground, without standing units on it if asked, leads all the way or near to where the unit is going. */
	private boolean canComeNearer(final CUnit unit, final boolean roundOthers) {
		final boolean follows = (unit.getCurrentBehavior() == unit.getFollowBehavior())
				|| (unit.getMoveBehavior().getRangedBehavior() == unit.getFollowBehavior());
		final AbilityTarget goal = follows ? unit.getFollowBehavior().getTarget() : unit.getMoveBehavior().getTarget();
		if (unit.distance(goal.getX(), goal.getY()) < (follows ? 700 : 160)) {
			// beside it
			return false;
		}
		final double near = Math.min(StrictMath.hypot(goal.getX() - unit.getX(), goal.getY() - unit.getY()) / 2, 512);
		final boolean[] seen = new boolean[CELLS * CELLS];
		final Deque<Integer> open = new ArrayDeque<>();
		final int start = ((int) (unit.getY() / 32) * CELLS) + (int) (unit.getX() / 32);
		final float offsetX = unit.getX() - ((start % CELLS) * 32);
		final float offsetY = unit.getY() - ((start / CELLS) * 32);
		seen[start] = true;
		open.add(start);
		while (!open.isEmpty()) {
			final int cell = open.poll();
			for (int side = 0; side < 4; side++) {
				final int x = (cell % CELLS) + (side == 0 ? 1 : side == 1 ? -1 : 0);
				final int y = (cell / CELLS) + (side == 2 ? 1 : side == 3 ? -1 : 0);
				if ((x < 0) || (y < 0) || (x >= CELLS) || (y >= CELLS) || seen[(y * CELLS) + x]) {
					continue;
				}
				seen[(y * CELLS) + x] = true;
				final float atX = (x * 32) + offsetX;
				final float atY = (y * 32) + offsetY;
				if (!isFree(unit, atX, atY, roundOthers)) {
					continue;
				}
				if (StrictMath.hypot(goal.getX() - atX, goal.getY() - atY) < near) {
					return true;
				}
				open.add((y * CELLS) + x);
			}
		}
		return false;
	}

	private String surroundings(final CUnit unit) {
		int walkers = 0;
		int others = 0;
		for (final Watched near : this.units) {
			if ((near.unit != unit) && !near.unit.isDead() && !near.unit.isHidden()
					&& (near.unit.distance(unit.getX(), unit.getY()) < 200)) {
				if (isOnItsWay(near.unit)) {
					walkers++;
				}
				else {
					others++;
				}
			}
		}
		return ", near " + walkers + " on their way and " + others + " others";
	}

	private boolean isFree(final CUnit unit, final float x, final float y, final boolean ofOthers) {
		final MovementType movementType = unit.getMovementType();
		final float size = unit.getUnitType().getCollisionSize();
		return this.grid.isPathable(x, y, movementType, size) && (!ofOthers || (movementType == MovementType.FLY)
				|| !this.game.getWorldCollision().intersectsStandingUnitOtherThan(
						new Rectangle(x - size, y - size, 2 * size, 2 * size), unit, null, movementType,
						this.game.getGameTurnTick()));
	}

	private void look() {
		for (final Watched watched : this.units) {
			final CUnit unit = watched.unit;
			if (unit.isDead()) {
				continue;
			}
			final float x = unit.getX();
			final float y = unit.getY();
			final boolean moved = (x != watched.x) || (y != watched.y);
			if (Float.isNaN(x) || (x < 0) || (y < 0) || (x > SIZE) || (y > SIZE)) {
				name("off the map", watched);
				placed(watched);
				continue;
			}
			if (moved && !unit.isPathingDisabled()) {
				final double way = StrictMath.hypot(x - watched.x, y - watched.y);
				if (way > ((unit.getSpeed() / SECOND) + MOST_ASIDE)) {
					name("jumps", watched);
				}
				if (watched.open && !isOpen(watched)) {
					name("walks into a wall", watched);
				}
			}
			watched.x = x;
			watched.y = y;
			final boolean busy = isOnItsWay(unit);
			if (!busy || unit.isPaused() || unit.isHidden() || (unit.getSpeed() < 20)
					|| (StrictMath.hypot(x - watched.stayX, y - watched.stayY) > 64)) {
				if (busy || !watched.named) {
					stays(watched);
				}
			}
			else if (!watched.named && ((this.step - watched.staySince) >= MINUTE)) {
				if (canComeNearer(unit, true)) {
					name("stands", watched);
				}
				else if (canComeNearer(unit, false)) {
					name("is shut in by others", watched);
				}
				else if (unit.getMoveBehavior().getRangedBehavior() == null) {
					// a patrol or a follow goes on trying, but this order should be over
					name(HAS_NO_WAY, watched);
				}
				watched.named = true;
			}
		}
	}

	void play(final int steps) {
		for (int i = 0; i < steps; i++, this.step++) {
			if ((this.step % 5) == 0) {
				orders();
			}
			if (((this.events & GROUND) != 0) && ((this.step % (3 * SECOND)) == 7)) {
				changeGround();
			}
			if (((this.events & SCRIPT) != 0) && ((this.step % SECOND) == 11)) {
				script();
			}
			if ((this.step % (10 * SECOND)) == 13) {
				this.units.removeIf(watched -> watched.unit.isDead());
				while (this.units.size() < UNITS) {
					born();
				}
			}
			for (final Watched watched : this.units) {
				watched.open = !watched.unit.isDead() && isOpen(watched);
			}
			this.game.update();
			look();
		}
	}

	public static void main(final String[] args) throws Exception {
		final Map<String, Integer> all = new TreeMap<>();
		for (int seed = Integer.parseInt(args[0]), end = seed + Integer.parseInt(args[1]); seed < end; seed++) {
			final LongWalks walks = new LongWalks(seed, Integer.parseInt(args[3]));
			walks.play(Integer.parseInt(args[2]) * MINUTE);
			walks.examples.forEach(System.out::println);
			walks.cases.forEach((what, count) -> all.merge(what, count, Integer::sum));
		}
		System.out.println(all);
	}
}
