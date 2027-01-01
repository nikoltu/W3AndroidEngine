package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Finds out where the points of a ribbon lie, by running a parent through its life and a child it starts at each step. */
final class PkbStrandFinder {
	private static final float STEP = 1 / 30f;
	/** Seconds; after that a parent that lives longer begins anew. */
	static final float LONGEST = 10;
	/** Steps for which the effect moves by a unit each, to see what that changes. */
	private static final int MOVED_STEPS = 10;
	private static final float MOVED_ON = 3;
	private static final float SAME = 1e-3f;
	/** So many times the life of a point is looked at for how large it is. */
	private static final int LOOKS = 8;
	/** As many as a ribbon of the engine has. */
	private static final int MOST_POINTS = 256;
	/** So many steps are at first gone over at once. */
	private static final int BLOCK = 8;
	/** So many steps of a parent's life are gone one by one before it is tried whether half a block at once does too. */
	private static final int FINE_STEPS = 2 * BLOCK;

	/** The parts of the programs that tell the points, the same for every particle. */
	static final class Programs {
		private final PkbLookProgram look;
		private final PkbProgram init;
		private final PkbProgram[] parent;

		Programs(final PkbLayer child) {
			this.look = new PkbLookProgram(child.varyingProgram, child.state.keySet(), PkbLookProgram.Input.POSITION,
					PkbLookProgram.Input.TEXTURE_U, PkbLookProgram.Input.TEXTURE_ID, PkbLookProgram.Input.AXIS);
			final Set<String> read = new HashSet<>();
			if (this.look.program != null) {
				this.look.program.addRead(read);
			}
			for (final PkbLookProgram.Input input : PkbLookProgram.Input.values()) {
				read.add(this.look.getName(input));
			}
			this.init = child.initProgram == null ? null : child.initProgram.only(read::contains, false);
			this.parent = PkbAnalysis.programsOf(child.parent, name -> false, false, child.parentEvent);
		}
	}

	private final PkbMachine machine;
	private final PkbLayer parent;
	private final PkbFunctions parentFunctions;
	private final Map<String, PkbValue> bornParent;
	private final PkbLayer child;
	private final PkbFunctions functions;
	private final PkbLookProgram look;
	private final Programs programs;
	/** The input that is not known. */
	private PkbLookProgram.Input unknown;
	private boolean hasTexture;

	private Map<String, PkbValue> parentState;
	private PkbPayload sent;
	private boolean sentAll;
	/** The points by step. */
	private float[][] rows;
	private Course course;
	/** Whether the places do not lie evenly enough for the steps that are known. */
	private boolean needsAll;

	/** By step what a parent sent last with an event and since when that is the same, for all that the event starts. */
	static final class Course {
		private PkbPayload[] sent;
		private boolean[] sentAll;
		private int[] sameSince;
		/** From which step on only each half of a block is known; the last one when all are. */
		private int fineUntil;
		private int first;

		private Course(final int steps) {
			this.sent = new PkbPayload[steps + 1];
			this.sentAll = new boolean[steps + 1];
			this.sameSince = new int[steps + 1];
		}
	}

	PkbStrandFinder(final PkbMachine machine, final PkbLayer parent, final PkbFunctions parentFunctions,
			final Map<String, PkbValue> bornParent, final PkbLayer child, final PkbFunctions functions) {
		this.machine = machine;
		this.parent = parent;
		this.parentFunctions = parentFunctions;
		this.bornParent = bornParent;
		this.child = child;
		this.functions = functions;
		this.programs = child.getStrandPrograms();
		this.look = this.programs.look;
	}

	/** What the last look did not know; null when it knew all. */
	PkbLookProgram.Input getUnknown() {
		return this.unknown;
	}

	String getName(final PkbLookProgram.Input input) {
		return this.look.getName(input);
	}

	/** Whether the points have a place in the texture of their own. */
	boolean hasTexture() {
		return this.hasTexture;
	}

	float getSeconds() {
		return this.parent.isMortal() ? Math.min(this.parent.lifetime, LONGEST) : LONGEST;
	}

	/**
	 * The points that a parent starts at once as it lives for no time, in the order of their index, which is taken for
	 * that of the ribbon; null when a value is unknown.
	 */
	float[][] findStart() {
		start();
		step(0, STEP);
		final PkbPayload payload = this.sent != null ? this.sent : this.child.received;
		final int started = payload == null ? 1 : Math.max(payload.getCount(), 1);
		final float[][] points = new float[Math.min(started, MOST_POINTS)][];
		final int middle = middleOf(payload);
		final float[] look = findLook(middle, payload);
		final boolean sameLook = !differ(findLook(0, payload), look) && !differ(findLook(started - 1, payload), look);
		for (int i = 0; i < points.length; i++) {
			final int index = points.length == 1 ? 0 : (int) (((long) i * (started - 1)) / (points.length - 1));
			this.functions.setOneOfStart(index);
			final float[] point = findPoint(0);
			if (point == null) {
				points[0] = null;
				break;
			}
			points[i] = Arrays.copyOf(point, PkbStrands.VALUES_OF_START);
			final float[] own = sameLook ? look : findLook(index, payload);
			for (int j = 0; j < look.length; j++) {
				points[i][PkbStrands.SIZE + j] = look[j] > 0 ? own[j] / look[j] : 1;
			}
		}
		this.functions.setIndex(middle);
		end();
		return points[0] == null ? null : points;
	}

	/** The index at which the look of the points is that of the layer. */
	static int middleOf(final PkbPayload payload) {
		return payload == null ? 0 : payload.getCount() / 2;
	}

	/** The largest size, brightness and alpha of a point through its life, with the usual random numbers. */
	private float[] findLook(final int index, final PkbPayload payload) {
		this.functions.setIndex(index);
		this.functions.setParent(payload, this.sentAll);
		final PkbLookProgram program = this.child.getLookProgram();
		final Map<String, PkbValue> state = this.child.newState();
		if (this.child.initProgram != null) {
			this.machine.run(this.child.initProgram, this.functions, 0, 0, 0, state);
		}
		final float[] largest = new float[PkbStrands.VALUES_OF_START - PkbStrands.VALUES];
		for (int i = 0; i <= LOOKS; i++) {
			final float share = i / (float) LOOKS;
			final boolean succeeded = (program.program == null) || this.machine.look(program.program, this.functions,
					share * this.child.lifetime, share * this.child.lifetime, share, state);
			final PkbValue size = program.read(PkbLookProgram.Input.SIZE, this.machine, succeeded, state, payload);
			if ((size != null) && !size.isUnknown()) {
				largest[0] = Math.max(largest[0], size.getFloat(0));
			}
			final PkbValue color = program.read(PkbLookProgram.Input.COLOR, this.machine, succeeded, state, payload);
			if ((color != null) && !color.isUnknown()) {
				largest[1] = Math.max(largest[1],
						Math.max(color.getFloat(0), Math.max(color.getFloat(1), color.getFloat(2))));
				largest[2] = Math.max(largest[2], color.getFloat(3));
			}
		}
		return largest;
	}

	/** Goes through the life of the parent, in larger steps after the first where those tell the same. */
	Course findCourse() {
		final int steps = Math.max(1, Math.round(getSeconds() / STEP));
		final Course found = new Course(steps);
		found.fineUntil = steps;
		start();
		for (int i = 0; i <= steps; i++) {
			if ((i == (FINE_STEPS + 1)) && (steps > (2 * FINE_STEPS)) && findLater(found)) {
				found.fineUntil = FINE_STEPS;
				return found;
			}
			step(i * STEP, STEP);
			note(found, i, i - 1);
		}
		return found;
	}

	private void note(final Course course, final int step, final int before) {
		course.sent[step] = this.sent;
		course.sentAll[step] = this.sentAll;
		course.sameSince[step] = (step > 0) && ((this.sent == null) || this.sent.isSame(course.sent[before]))
				? course.sameSince[before] : step;
		if ((this.sent != null) && (course.sent[course.first] == null)) {
			course.first = step;
		}
	}

	/**
	 * Goes on from the first steps to the end by half blocks, and by whole ones to see whether the size of the steps
	 * changes anything.
	 *
	 * @return false when it does, with the parent as it was
	 */
	private boolean findLater(final Course course) {
		final int steps = course.sent.length - 1;
		final Map<String, PkbValue> before = copy(this.parentState);
		final PkbPayload sentBefore = this.sent;
		final boolean sentAllBefore = this.sentAll;
		if (sentBefore == null) {
			return false;
		}
		final PkbPayload[] byBlock = new PkbPayload[steps + 1];
		for (int from = FINE_STEPS; from < steps; from += BLOCK) {
			final int to = Math.min(from + BLOCK, steps);
			step(to * STEP, (to - from) * STEP);
			byBlock[to] = this.sent;
		}
		this.parentState = copy(before);
		this.sent = sentBefore;
		this.sentAll = sentAllBefore;
		boolean same = true;
		for (int from = FINE_STEPS; same && (from < steps); from += BLOCK) {
			final int to = Math.min(from + BLOCK, steps);
			final int middle = (from + to) / 2;
			if (middle > from) {
				step(middle * STEP, (middle - from) * STEP);
				note(course, middle, from);
			}
			step(to * STEP, (to - Math.max(middle, from)) * STEP);
			note(course, to, middle);
			same = this.sent.isNear(byBlock[to]);
		}
		if (!same) {
			this.parentState = before;
			this.sent = sentBefore;
			this.sentAll = sentAllBefore;
		}
		return same;
	}

	/** Has each step of a course known, for those who need the places between. */
	private void refine(final Course course) {
		final int steps = course.sent.length - 1;
		final Course all = new Course(steps);
		start();
		for (int i = 0; i <= steps; i++) {
			step(i * STEP, STEP);
			note(all, i, i - 1);
		}
		course.sent = all.sent;
		course.sentAll = all.sentAll;
		course.sameSince = all.sameSince;
		course.first = all.first;
		course.fineUntil = steps;
	}

	/** The values of the points by the age of the parent, one row when they stay the same; null when one is unknown. */
	float[][] findPlaces(final Course course) {
		this.needsAll = false;
		final float[][] places = findPlacesOf(course);
		if (!this.needsAll) {
			return places;
		}
		refine(course);
		return findPlacesOf(course);
	}

	private float[][] findPlacesOf(final Course course) {
		final int steps = course.sent.length - 1;
		final int first = course.first;
		this.course = course;
		this.rows = new float[steps + 1][];
		start();
		boolean known = findRow(first);
		for (int from = first; known && (from < steps); from += BLOCK) {
			final int to = Math.min(from + BLOCK, steps);
			known = findRow(to) && findBetween(from, to);
		}
		end();
		if (!known) {
			return null;
		}
		// those before the first event are never born
		for (int i = 0; i < first; i++) {
			this.rows[i] = this.rows[first];
		}
		for (final float[] row : this.rows) {
			if (differ(row, this.rows[0])) {
				return this.rows;
			}
		}
		return new float[][] { this.rows[0] };
	}

	/** Has the points of one step known, where the parent did not send the same before. */
	private boolean findRow(final int step) {
		final int since = this.course.sameSince[step];
		if (this.rows[since] == null) {
			this.sent = this.course.sent[since];
			this.sentAll = this.course.sentAll[since];
			this.rows[since] = findPoint(since * STEP);
		}
		this.rows[step] = this.rows[since];
		return this.rows[step] != null;
	}

	/** Has those between two steps known: where the one in the middle lies evenly between them, the others do too. */
	private boolean findBetween(final int from, final int to) {
		if ((to - from) < 2) {
			return true;
		}
		final int middle = (from + to) / 2;
		if (!findRow(middle)) {
			return false;
		}
		if (to > this.course.fineUntil) {
			if (differ(this.rows[middle], between(from, to, middle))) {
				this.needsAll = true;
				return false;
			}
			for (int i = from + 1; i < to; i++) {
				this.rows[i] = i == middle ? this.rows[i]
						: i < middle ? between(from, middle, i) : between(middle, to, i);
			}
			return true;
		}
		if (((to - from) == BLOCK) || differ(this.rows[middle], between(from, to, middle))) {
			return findBetween(from, middle) && findBetween(middle, to);
		}
		for (int i = from + 1; i < to; i++) {
			if (i != middle) {
				this.rows[i] = between(from, to, i);
			}
		}
		return true;
	}

	private float[] between(final int from, final int to, final int step) {
		final float share = (step - from) / (float) (to - from);
		final float[] row = new float[PkbStrands.VALUES];
		for (int i = 0; i < row.length; i++) {
			row[i] = this.rows[from][i] + ((this.rows[to][i] - this.rows[from][i]) * share);
		}
		return row;
	}

	/** How far the place in the texture goes on with each unit of the effect's way, and whether the points move with it. */
	boolean findMoved(final float[] textureByWay) {
		start();
		for (int i = 0; i <= MOVED_STEPS; i++) {
			step(i * STEP, STEP);
		}
		final float[] resting = findPoint(MOVED_STEPS * STEP);
		start();
		for (int i = 0; i <= MOVED_STEPS; i++) {
			move(i);
			step(i * STEP, STEP);
		}
		final float[] moved = findPoint(MOVED_STEPS * STEP);
		this.movesOn = true;
		final float[] movedOn = findPoint(MOVED_STEPS * STEP);
		this.movesOn = false;
		end();
		if ((resting == null) || (moved == null) || (movedOn == null)) {
			return false;
		}
		textureByWay[0] = (moved[PkbStrands.TEXTURE] - resting[PkbStrands.TEXTURE]) / MOVED_STEPS;
		final boolean bornThere = Math.abs(moved[0] - resting[0]) > (MOVED_STEPS / 2f);
		return !bornThere || (Math.abs((movedOn[0] + movedOn[3] + movedOn[6]) - (moved[0] + moved[3] + moved[6])) > (MOVED_ON / 2));
	}

	/** Whether the effect is moved between the birth and the end of a child. */
	private boolean movesOn;

	private void move(final float way) {
		this.parentFunctions.setMoved(way, 1 / STEP);
		this.functions.setMoved(way, 1 / STEP);
	}

	private void start() {
		this.parentState = copy(this.bornParent);
		this.sent = null;
		this.sentAll = true;
	}

	private void end() {
		this.parentFunctions.setMoved(0, 0);
		this.functions.setMoved(0, 0);
		this.functions.setParent(this.child.received, true);
		this.machine.setSceneTime(0);
	}

	/** Runs the parent once more; what it sends is kept until it sends again. */
	private void step(final float age, final float dt) {
		this.machine.setSceneTime(age);
		final float lifeRatio = this.parent.isMortal() ? Math.min(age / this.parent.lifetime, 1)
				: this.parent.lifetime == 0 ? 1 : 0;
		for (final PkbProgram program : this.programs.parent) {
			if ((program == null) || (program.codeLength == 0)) {
				continue;
			}
			final boolean succeeded = this.machine.run(program, this.parentFunctions, dt, age, lifeRatio,
					this.parentState);
			final PkbPayload payload = this.parentFunctions.getSent(this.child.parentEvent);
			if (payload != null) {
				this.sent = payload;
				this.sentAll = succeeded;
			}
		}
	}

	/** Runs a child that is started now through its life. */
	private float[] findPoint(final float age) {
		final PkbPayload payload = this.sent != null ? this.sent : this.child.received;
		this.functions.setParent(payload, this.sentAll);
		final Map<String, PkbValue> state = this.child.newState();
		this.machine.setSceneTime(age);
		if (this.programs.init != null) {
			this.machine.run(this.programs.init, this.functions, 0, age, 0, state);
		}
		final float[][] places = new float[3][3];
		final float[] point = new float[PkbStrands.VALUES];
		for (int i = 0; i < places.length; i++) {
			final float share = i / 2f;
			final float seconds = share * this.child.lifetime;
			if (this.movesOn && (i > 0)) {
				move(MOVED_STEPS + (share * MOVED_ON));
			}
			this.machine.setSceneTime(age + seconds);
			final boolean succeeded = (this.look.program == null)
					|| this.machine.look(this.look.program, this.functions, seconds, age + seconds, share, state);
			if (!read(PkbLookProgram.Input.POSITION, succeeded, state, payload, places[i], 0, 3)) {
				return null;
			}
			if ((i != 1) && !read(PkbLookProgram.Input.TEXTURE_U, succeeded, state, payload, point,
					PkbStrands.TEXTURE + (i / 2), 1)) {
				return null;
			}
			if ((i != 1) && !read(PkbLookProgram.Input.TEXTURE_ID, succeeded, state, payload, point,
					PkbStrands.PICTURE + (i / 2), 1)) {
				return null;
			}
			if ((i == 0) && !read(PkbLookProgram.Input.AXIS, succeeded, state, payload, point, PkbStrands.FACING, 3)) {
				return null;
			}
		}
		for (int lane = 0; lane < 3; lane++) {
			final float first = places[0][lane];
			final float bend = 2 * ((places[2][lane] - (2 * places[1][lane])) + first);
			point[PkbStrands.PLACE + lane] = first;
			point[PkbStrands.BEND + lane] = bend;
			point[PkbStrands.WAY + lane] = places[2][lane] - first - bend;
		}
		return point;
	}

	/** Reads an input, which stays zero when there is none; false when it is not known. */
	private boolean read(final PkbLookProgram.Input input, final boolean succeeded, final Map<String, PkbValue> state,
			final PkbPayload payload, final float[] out, final int offset, final int count) {
		final PkbValue value = this.look.read(input, this.machine, succeeded, state, payload);
		if (value == null) {
			return true;
		}
		this.hasTexture |= input == PkbLookProgram.Input.TEXTURE_U;
		boolean known = !value.isUnknown();
		for (int i = 0; i < count; i++) {
			out[offset + i] = PkbValue.holdsInts(value.getBank()) ? value.getBits(i) : value.getFloat(i);
			known &= !Float.isNaN(out[offset + i]) && !Float.isInfinite(out[offset + i]);
		}
		if (!known && (input != PkbLookProgram.Input.AXIS) && (input != PkbLookProgram.Input.TEXTURE_ID)) {
			this.unknown = input;
			return false;
		}
		return true;
	}

	private static boolean differ(final float[] a, final float[] b) {
		for (int i = 0; i < a.length; i++) {
			if (Math.abs(a[i] - b[i]) > SAME) {
				return true;
			}
		}
		return false;
	}

	private static Map<String, PkbValue> copy(final Map<String, PkbValue> state) {
		final Map<String, PkbValue> copy = new HashMap<>();
		for (final Map.Entry<String, PkbValue> entry : state.entrySet()) {
			copy.put(entry.getKey(), new PkbValue().set(entry.getValue()));
		}
		return copy;
	}
}
