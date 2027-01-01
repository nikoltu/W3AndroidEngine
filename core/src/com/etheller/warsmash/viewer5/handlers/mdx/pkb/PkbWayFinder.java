package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.etheller.warsmash.viewer5.handlers.mdx.ParticleWays;

/** Finds out where some particles of a layer are from birth to death, by running their programs step by step. */
final class PkbWayFinder {
	/** So many particles are looked at where they differ, but no more numbers than this are kept. */
	private static final int MOST_WAYS = 64;
	private static final int MOST_NUMBERS = 3072;
	/** Of all of them together, for the time it takes. */
	private static final int MOST_RUNS = 4096;
	private static final int LANES = 3;
	private static final int STEPS_A_SECOND = 30;
	private static final int LEAST_STEPS = 32;
	private static final int MOST_STEPS = 256;
	/** At first by so much. */
	private static final int FEWER_STEPS = 8;
	private static final int MOST_STEPS_OF_PARENT = 64;
	/** Seconds; what lives as long as the effect is followed for so long. */
	private static final float LONGEST = 8;
	private static final float PARENT_LONGEST = 20;
	/** So many places of a parent are kept for each. */
	private static final int MOST_STARTS = 64;
	/** Of the length of the way, by which it may be off. */
	private static final float NEAR = 0.01f;
	/** Whole times this lie evenly spread between the whole numbers. */
	private static final float GOLDEN = 0.618034f;
	/** How far the effect goes to see whether the particles go with it. */
	private static final float MOVED = 100;

	/** The parts of the programs that tell the place, the same for every particle. */
	static final class Programs {
		private final PkbLookProgram look;
		private final PkbProgram init;
		private final PkbProgram[] steps;
		private final boolean asksForWay;
		private final boolean asksForWayLater;
		private final boolean drawsRandom;
		private final boolean asksForPayload;

		Programs(final PkbLayer layer) {
			this.look = new PkbLookProgram(layer.varyingProgram, layer.state.keySet(), PkbLookProgram.Input.POSITION);
			final String position = this.look.getName(PkbLookProgram.Input.POSITION);
			final Set<String> read = new HashSet<>();
			read.add(position);
			this.steps = PkbAnalysis.programsOf(layer, position::equals, false, null);
			boolean way = false;
			boolean random = false;
			boolean payload = false;
			for (final PkbProgram program : this.steps) {
				if (program != null) {
					program.addRead(read);
					way |= program.asksForPlaceOfEffect();
					random |= program.drawsRandom;
					payload |= program.asksForPayload();
				}
			}
			this.init = layer.initProgram == null ? null : layer.initProgram.only(read::contains, false);
			this.asksForWayLater = way;
			this.asksForWay = way || ((this.init != null) && this.init.asksForPlaceOfEffect());
			this.drawsRandom = random || ((this.init != null) && this.init.drawsRandom);
			this.asksForPayload = payload || ((this.init != null) && this.init.asksForPayload());
		}
	}

	private final PkbMachine machine;
	private final PkbLayer layer;
	private final PkbFunctions functions;
	private final Programs programs;
	private final String position;
	/** Null when nothing is known of a parent that goes on. */
	private PkbFunctions parentFunctions;
	private Map<String, PkbValue> bornParent;
	private Map<String, PkbPayload[]> sentByEvent;
	private PkbPayload[] sent;
	/** What the particle looked at was started with. */
	private PkbPayload received;
	/** Whether the ways of the particles differ by the moment of the birth. */
	private boolean mixed;

	PkbWayFinder(final PkbMachine machine, final PkbLayer layer, final PkbFunctions functions) {
		this.machine = machine;
		this.layer = layer;
		this.functions = functions;
		this.received = layer.received;
		this.programs = layer.getWayPrograms();
		this.position = this.programs.look.getName(PkbLookProgram.Input.POSITION);
	}

	/**
	 * @param born the state that a parent is born with
	 * @param sent what it sends through its life, by event, as far as that was looked for already
	 */
	void setParent(final PkbFunctions functions, final Map<String, PkbValue> born,
			final Map<String, PkbPayload[]> sent) {
		if ((this.layer.parent.lifetime != 0) && !Float.isNaN(this.layer.parent.lifetime) && asksForPayload()) {
			this.parentFunctions = functions;
			this.bornParent = born;
			this.sentByEvent = sent;
		}
	}

	private boolean asksForPayload() {
		return this.programs.asksForPayload || ((this.layer.received != null) && !this.layer.state.containsKey(this.position)
				&& (this.layer.received.get(PkbLookProgram.Input.POSITION.word) != null));
	}

	private float getParentSeconds() {
		return this.layer.parent.isMortal() ? Math.min(this.layer.parent.lifetime, PARENT_LONGEST) : LONGEST;
	}

	/**
	 * What a parent sends at each step of its life, which is the same as before until it sends again.
	 *
	 * @param last the step from which on it need not be known
	 */
	private PkbPayload[] findSent(final int last) {
		final PkbLayer parent = this.layer.parent;
		final float seconds = getParentSeconds();
		int steps = LEAST_STEPS;
		while ((steps < MOST_STEPS_OF_PARENT) && (steps < (seconds * STEPS_A_SECOND))) {
			steps *= 2;
		}
		final PkbPayload[] sent = new PkbPayload[steps + 1];
		final Map<String, PkbValue> state = new HashMap<>();
		this.bornParent.forEach((name, value) -> state.put(name, new PkbValue().set(value)));
		final PkbProgram[] ofParent = this.layer.getParentPrograms();
		int known = 0;
		for (int i = 0; (i <= steps) && ((i <= last) || (sent[i - 1] == null)); i++) {
			known = i;
			final float age = (seconds * i) / steps;
			this.machine.setSceneTime(age);
			sent[i] = i == 0 ? null : sent[i - 1];
			for (final PkbProgram program : ofParent) {
				if ((program != null) && (program.codeLength > 0)) {
					this.machine.run(program, this.parentFunctions, i == 0 ? 0 : seconds / steps, age,
							parent.isMortal() ? Math.min(age / parent.lifetime, 1) : 0, state);
					final PkbPayload payload = this.parentFunctions.getSent(this.layer.parentEvent);
					if ((payload != null) && ((sent[i] == null) || !payload.isSame(sent[i]))) {
						sent[i] = payload;
					}
				}
			}
		}
		this.machine.setSceneTime(0);
		// those before the first event are never born
		for (int i = known - 1; i >= 0; i--) {
			sent[i] = sent[i] == null ? sent[i + 1] : sent[i];
		}
		return sent[known] == null ? null : sent;
	}

	/**
	 * Finds where the births are while the parent goes on, from where they are at its first event; null when that is
	 * always the same place or the ways differ by more than the place of the birth. The particles then are those of any
	 * moments.
	 */
	private float[] findStarts(final Plan plan) {
		this.sent = this.parentFunctions == null ? null
				: this.sentByEvent.computeIfAbsent(this.layer.parentEvent, event -> findSent(Integer.MAX_VALUE));
		if (this.sent == null) {
			return null;
		}
		if (PkbAnalysis.isDeath(this.layer.parentEvent)) {
			plan.keepMoment(this.sent.length - 1);
			receive(this.sent[this.sent.length - 1]);
			this.sent = null;
			return null;
		}
		receive(this.sent[0]);
		final float[] first = run(0, plan);
		final float[] starts = new float[this.sent.length * LANES];
		float[] way = first;
		boolean goes = false;
		for (int i = 1; (way != null) && (i < this.sent.length); i++) {
			if (this.sent[i] != this.sent[i - 1]) {
				receive(this.sent[i]);
				way = i == (this.sent.length / 2) || i == (this.sent.length - 1) ? run(0, plan) : findBirth();
				for (int j = LANES; (way != null) && (j < way.length); j++) {
					final float apart = (way[j] - way[j % LANES]) - (first[j] - first[j % LANES]);
					this.mixed |= Math.abs(apart) > (2 * plan.near);
				}
			}
			for (int lane = 0; (way != null) && (lane < LANES); lane++) {
				starts[(i * LANES) + lane] = way[lane] - first[lane];
				goes |= Math.abs(starts[(i * LANES) + lane]) > plan.near;
			}
		}
		receive(this.sent[0]);
		if (way == null) {
			this.sent = null;
			receive(this.layer.received);
			return null;
		}
		plan.keepMoment(this.mixed ? momentOf(0) : 0);
		return goes ? starts : null;
	}

	private void receive(final PkbPayload payload) {
		this.received = payload;
		this.functions.setParent(payload, true);
	}

	/** Only the place of the birth. */
	private float[] findBirth() {
		final float[] way = run(0, 0, 1, false);
		return way == null ? null : Arrays.copyOf(way, LANES);
	}

	private float getSeconds() {
		return this.layer.isEndless() ? LONGEST : this.layer.lifetime;
	}

	/** Runs a particle through its life in so many steps, of which some are kept; null when a place is not known. */
	private float[] run(final int index, final int steps, final int kept, final boolean moved) {
		final Map<String, PkbValue> state = this.layer.newState();
		if (index == 0) {
			this.functions.setIndex(0);
		}
		else {
			this.functions.setOneOfStart(index);
		}
		final float[] way = new float[(kept + 1) * LANES];
		final float seconds = getSeconds();
		boolean known = true;
		this.machine.setSceneTime(0);
		if (this.programs.init != null) {
			this.machine.run(this.programs.init, this.functions, 0, 0, 0, state);
		}
		for (int i = 0; known && (i <= steps); i++) {
			final float age = (seconds * i) / Math.max(steps, 1);
			this.machine.setSceneTime(age);
			if (moved && (i == 1)) {
				this.functions.setMoved(MOVED, 0);
			}
			for (final PkbProgram program : this.programs.steps) {
				if ((program != null) && (program.codeLength > 0)) {
					// what a program sends besides is not looked at, so it may stop
					this.machine.run(program, this.functions, i == 0 ? 0 : seconds / steps, age,
							this.layer.isEndless() ? 0 : i / (float) Math.max(steps, 1), state);
				}
			}
			if ((i % Math.max(steps / kept, 1)) == 0) {
				known = read(state, way, (i / Math.max(steps / kept, 1)) * LANES);
			}
		}
		this.functions.setMoved(0, 0);
		this.functions.setIndex(0);
		this.machine.setSceneTime(0);
		return known ? way : null;
	}

	private boolean read(final Map<String, PkbValue> state, final float[] out, final int offset) {
		final PkbValue sent = this.received == null ? null
				: this.received.get(PkbLookProgram.Input.POSITION.word);
		final PkbValue place = state.containsKey(this.position) ? state.get(this.position) : sent;
		if (place == null) {
			return true;
		}
		boolean known = !place.isUnknown();
		for (int i = 0; i < LANES; i++) {
			out[offset + i] = place.getFloat(i);
			known &= !Float.isNaN(out[offset + i]) && !Float.isInfinite(out[offset + i]);
		}
		return known;
	}

	/** How the ways of all particles of a layer are looked for and kept, which the first one tells. */
	static final class Plan {
		private float seconds;
		/** How many steps are kept, and how many are gone. */
		private int kept;
		private int steps;
		/** Whether a way is told from one in so many steps and one in half of them. */
		private boolean goesOn;
		/** Whether the way goes with the effect when that moves on. */
		private boolean follows;
		/** The first one, finely. */
		private float[] fine;
		private float near;
		private final List<float[]> ways = new ArrayList<>();
		/** By parent how many of the ways are those of its children, and where they are born as it goes on. */
		private final List<Integer> counts = new ArrayList<>();
		private final List<float[]> starts = new ArrayList<>();
		private final List<Float> startSeconds = new ArrayList<>();
		private boolean timed;
		private float[] ofWorld;
		private boolean turning = true;
		/** At which step of its parent the first particle is started; -1 when that does not count. */
		private int firstMoment = -1;

		boolean follows() {
			return this.follows;
		}

		/**
		 * Whether it is the way of the engine's own particles, which fly along the axis of the emitter and fall.
		 *
		 * @param acceleration may be null
		 */
		boolean isPlain(final float[] velocity, final float[] acceleration) {
			if (velocity == null) {
				return false;
			}
			for (final float[] start : this.starts) {
				if (start != null) {
					return false;
				}
			}
			for (final float[] way : this.ways) {
				for (int i = 0; i < (way.length / LANES); i++) {
					final float age = (this.seconds * i) / this.kept;
					final float world = this.ofWorld == null ? 0 : this.ofWorld[(i * LANES) + 2];
					final float up = i == 0 ? 0 : age * (velocity[2] + (acceleration == null ? 0 : (acceleration[2] * age) / 2));
					final float side = this.ofWorld == null ? 0
							: Math.abs(this.ofWorld[i * LANES]) + Math.abs(this.ofWorld[(i * LANES) + 1]);
					if (!((side + Math.abs(way[i * LANES]) + Math.abs(way[(i * LANES) + 1])
							+ Math.abs((way[(i * LANES) + 2] + world) - up)) <= (2 * this.near))) {
						return false;
					}
				}
			}
			return this.turning && (velocity[2] >= 0);
		}

		private void keepMoment(final int step) {
			this.firstMoment = this.ways.isEmpty() ? step : this.firstMoment;
		}

		boolean isEmpty() {
			return this.ways.isEmpty();
		}

		ParticleWays toWays() {
			boolean same = true;
			for (final float[] way : this.ways) {
				same &= farthest(way, this.ways.get(0)) <= this.near;
			}
			boolean goes = false;
			for (final float[] start : this.starts) {
				goes |= start != null;
			}
			final float[][] courses = goes ? toStarts() : null;
			final float[][] all = same && (!goes || (this.starts.size() == 1)) ? new float[][] { this.ways.get(0) }
					: inTurn();
			final float[] seconds = goes ? new float[courses.length] : null;
			for (int i = 0; goes && (i < seconds.length); i++) {
				seconds[i] = this.startSeconds.get(i);
			}
			return new ParticleWays(all, this.ofWorld, this.seconds, this.turning, courses, seconds, this.timed);
		}

		/** One of each parent after the other. */
		private float[][] inTurn() {
			final int parents = this.counts.size();
			int most = 0;
			for (final int count : this.counts) {
				most = Math.max(most, count);
			}
			final float[][] all = new float[most * parents][];
			int from = 0;
			for (int parent = 0; parent < parents; parent++) {
				for (int i = 0; i < most; i++) {
					all[(i * parents) + parent] = this.ways.get(from + (i % this.counts.get(parent)));
				}
				from += this.counts.get(parent);
			}
			return all;
		}

		private float[][] toStarts() {
			int length = 0;
			for (final float[] start : this.starts) {
				length = Math.max(length, start == null ? 0 : start.length);
			}
			final float[][] fine = new float[this.starts.size()][];
			int kept = 1;
			for (int i = 0; i < fine.length; i++) {
				fine[i] = this.starts.get(i) == null ? new float[length] : this.starts.get(i);
				kept = Math.max(kept, keptOf(fine[i], NEAR * extent(fine[i])));
			}
			kept = Math.min(kept, MOST_STARTS);
			final float[][] courses = new float[fine.length][(kept + 1) * LANES];
			for (int i = 0; i < fine.length; i++) {
				// not every parent is looked at in as many steps
				final int steps = (fine[i].length / LANES) - 1;
				for (int j = 0; j < courses[i].length; j++) {
					courses[i][j] = fine[i][((((j / LANES) * steps) / kept) * LANES) + (j % LANES)];
				}
			}
			return courses;
		}
	}

	/** Has the first particle tell how the others are looked for; null when its way is not known. */
	Plan plan() {
		final Plan plan = new Plan();
		plan.seconds = getSeconds();
		int steps = LEAST_STEPS;
		while ((steps < MOST_STEPS) && (steps < (plan.seconds * STEPS_A_SECOND))) {
			steps *= 2;
		}
		plan.fine = findFine(steps);
		if (plan.fine == null) {
			return null;
		}
		steps = (plan.fine.length / LANES) - 1;
		plan.near = NEAR * extent(plan.fine);
		if (this.layer.isEndless()) {
			endless(plan, steps);
		}
		else if (plan.near > 0) {
			// any of the others may be the one that is hard to tell
			final float[] second = this.programs.drawsRandom ? run(1, steps, steps, false) : null;
			plan.kept = Math.max(keptOf(plan.fine, plan.near),
					second == null ? 1 : keptOf(second, NEAR * extent(second)));
			plan.steps = plan.kept;
			float[] coarse = null;
			while (plan.steps < steps) {
				final float[] finer = run(0, plan.steps, plan.kept, false);
				if (isSame(plan, finer)) {
					break;
				}
				plan.goesOn = (coarse != null) && (finer != null) && isSame(plan, goOn(coarse, finer));
				if (plan.goesOn) {
					break;
				}
				coarse = finer;
				plan.steps *= 2;
			}
		}
		else {
			plan.kept = 1;
			plan.steps = 1;
		}
		if (this.programs.asksForWayLater) {
			final float[] moved = run(0, plan.steps, 1, true);
			final float[] resting = run(0, plan.steps, 1, false);
			plan.follows = (moved != null) && (resting != null)
					&& (Math.abs(moved[moved.length - LANES] - resting[resting.length - LANES]) > (MOVED / 2));
		}
		return plan;
	}

	/** The way of the first particle in so many steps, or in fewer when twice as many of those change nothing. */
	private float[] findFine(final int most) {
		float[] coarse = run(0, most / FEWER_STEPS, most / FEWER_STEPS, false);
		for (int steps = (2 * most) / FEWER_STEPS; (coarse != null) && (steps < most);
				steps *= this.layer.isEndless() ? FEWER_STEPS : 2) {
			final float[] fine = run(0, steps, steps, false);
			if (fine == null) {
				return null;
			}
			// one that goes round has to be seen as finely as can be
			final float near = this.layer.isEndless() ? 0 : (NEAR * extent(fine)) / 2;
			boolean same = !this.layer.isEndless() || (extent(fine) == 0);
			for (int i = 0; same && (i <= (steps / 2)); i++) {
				same = distance(coarse, i, fine, 2 * i) <= near;
			}
			if (same) {
				return fine;
			}
			coarse = fine;
		}
		return coarse == null ? null : run(0, most, most, false);
	}

	/** One that comes back to where it was goes round; any other stays where it is born. */
	private void endless(final Plan plan, final int steps) {
		final float[] fine = plan.fine;
		int round = 0;
		boolean left = false;
		for (int i = 1; (i < steps) && (round == 0) && (plan.near > 0); i++) {
			final float away = distance(fine, i, fine, 0);
			left |= away > (10 * plan.near);
			final float stride = distance(fine, 1, fine, 0);
			if (left && (away <= ((stride / 2) + plan.near))
					&& (distance(fine, i + 1, fine, 1) <= ((stride / 2) + plan.near))) {
				round = i;
			}
		}
		if (round == 0) {
			plan.kept = 1;
			plan.steps = 1;
			plan.seconds = 1;
			plan.fine = Arrays.copyOf(fine, LANES);
			return;
		}
		plan.seconds = (getSeconds() * round) / steps;
		plan.fine = Arrays.copyOf(fine, (round + 1) * LANES);
		plan.kept = round;
		plan.steps = steps;
	}

	/** Where the places come to as the steps get shorter still, for ways that lie half as far off in half the steps. */
	private static float[] goOn(final float[] coarse, final float[] finer) {
		final float[] way = new float[finer.length];
		for (int i = 0; i < way.length; i++) {
			way[i] = (2 * finer[i]) - coarse[i];
		}
		return way;
	}

	private static boolean isSame(final Plan plan, final float[] coarse) {
		if (coarse == null) {
			return false;
		}
		final int each = ((plan.fine.length / LANES) - 1) / plan.kept;
		for (int i = 0; i <= plan.kept; i++) {
			if (distance(coarse, i, plan.fine, i * each) > plan.near) {
				return false;
			}
		}
		return true;
	}

	/** How many even steps of the way, straight between them, are near enough to it. */
	private static int keptOf(final float[] fine, final float near) {
		final int steps = (fine.length / LANES) - 1;
		int kept = 1;
		while ((kept < steps) && !isNear(fine, steps / kept, near)) {
			kept *= 2;
		}
		return kept;
	}

	private static boolean isNear(final float[] fine, final int each, final float near) {
		for (int i = 0; i < (fine.length / LANES); i++) {
			final int from = Math.min((i / each) * each, ((fine.length / LANES) - 1) - each);
			final float share = (i - from) / (float) each;
			float square = 0;
			for (int lane = 0; lane < LANES; lane++) {
				final float start = fine[(from * LANES) + lane];
				final float between = start + ((fine[((from + each) * LANES) + lane] - start) * share);
				final float apart = fine[(i * LANES) + lane] - between;
				square += apart * apart;
			}
			if (square > (near * near)) {
				return false;
			}
		}
		return true;
	}

	private void startAnywhere(final int number) {
		if (this.mixed) {
			receive(this.sent[momentOf(number)]);
		}
	}

	private int momentOf(final int number) {
		return (int) ((((number + 0.5f) * GOLDEN) % 1) * this.sent.length);
	}

	/** Takes over the ways of some particles that one parent started. */
	void add(final Plan plan, final int parents) {
		final float[] starts = findStarts(plan);
		final int count = countOfEach(plan, parents);
		int known = 0;
		for (int i = 0; i < count; i++) {
			startAnywhere(i);
			final float[] way = run(i, plan);
			if (way != null) {
				plan.ways.add(way);
				known++;
			}
		}
		if (known > 0) {
			plan.counts.add(known);
			plan.starts.add(this.mixed ? null : starts);
			plan.startSeconds.add(starts == null ? 1 : getParentSeconds());
			plan.timed = this.layer.parentsOnTime > 0;
		}
	}

	/** How many are looked at of each of so many parents. */
	private int countOfEach(final Plan plan, final int parents) {
		final int sent = this.layer.received == null ? 1 : Math.max(this.layer.received.getCount(), 1);
		if (!this.programs.drawsRandom && !this.mixed && !(this.programs.asksForPayload && (sent > 1))) {
			return 1;
		}
		final int most = Math.max(Math.min(Math.min(MOST_WAYS, MOST_NUMBERS / ((plan.kept + 1) * LANES)),
				MOST_RUNS / plan.steps) / parents, 1);
		return !this.programs.drawsRandom && !this.mixed ? Math.min(most, sent) : most;
	}

	/** The way of the first particle alone; null when a place is not known. */
	float[] first(final Plan plan) {
		final PkbPayload[] sent = (plan.firstMoment < 0) || (this.parentFunctions == null) ? null
				: findSent(plan.firstMoment);
		if (sent != null) {
			receive(sent[plan.firstMoment]);
		}
		return run(0, plan);
	}

	private float[] run(final int index, final Plan plan) {
		if (!this.layer.isEndless()) {
			final float[] way = run(index, plan.steps, plan.kept, false);
			final float[] coarse = (way == null) || !plan.goesOn ? null : run(index, plan.steps / 2, plan.kept, false);
			return coarse == null ? way : goOn(coarse, way);
		}
		final int steps = plan.kept == 1 ? 1 : plan.steps;
		final float[] way = run(index, steps, steps, false);
		return way == null ? null : Arrays.copyOf(way, (plan.kept == 1 ? 1 : plan.kept + 1) * LANES);
	}

	/**
	 * Tells apart what of the ways turns with the effect and what lies along the axes of the world, as the pull to the
	 * ground does.
	 *
	 * @param aboutX the first way with the effect turned by half about the first axis
	 * @param aboutZ the same about the third axis
	 */
	static void split(final Plan plan, final float[] aboutX, final float[] aboutZ) {
		if ((aboutX == null) || (aboutZ == null) || plan.follows || plan.ways.isEmpty()) {
			return;
		}
		final float[] first = plan.ways.get(0);
		final float[] ofWorld = new float[first.length];
		final float[] own = new float[first.length];
		for (int i = 0; i < first.length; i++) {
			final float turned = (i % LANES) == 0 ? aboutZ[i] : aboutX[i];
			ofWorld[i] = (first[i] + turned) / 2;
			own[i] = (first[i] - turned) / 2;
		}
		final float near = Math.max(plan.near, NEAR * PkbInput.length(first));
		final float[] none = new float[first.length];
		if (farthest(ofWorld, none) <= near) {
			return;
		}
		if (farthest(own, none) <= near) {
			plan.turning = false;
			return;
		}
		plan.ofWorld = ofWorld;
		for (final float[] way : plan.ways) {
			for (int i = 0; i < way.length; i++) {
				way[i] -= ofWorld[i];
			}
		}
	}

	/** Whether the programs of a layer or of those that start it ask where the effect is or how it is turned. */
	static boolean asksForEffect(final PkbLayer layer, final Collection<PkbLayer> all) {
		PkbLayer next = layer.parent;
		boolean asks = layer.getWayPrograms().asksForWay;
		for (int i = 0; !asks && (next != null) && (i < all.size()); i++) {
			for (final PkbProgram program : new PkbProgram[] { next.initProgram, next.fixedStepProgram,
					next.varyingProgram }) {
				asks |= (program != null) && program.asksForPlaceOfEffect();
			}
			next = next.parent;
		}
		return asks;
	}

	private static float extent(final float[] way) {
		float extent = 0;
		for (int i = 1; i < (way.length / LANES); i++) {
			extent = Math.max(extent, distance(way, i, way, 0));
		}
		return extent;
	}

	private static float farthest(final float[] a, final float[] b) {
		float farthest = 0;
		for (int i = 0; i < (a.length / LANES); i++) {
			farthest = Math.max(farthest, distance(a, i, b, i));
		}
		return farthest;
	}

	private static float distance(final float[] a, final int atA, final float[] b, final int atB) {
		float square = 0;
		for (int lane = 0; lane < LANES; lane++) {
			final float apart = a[(atA * LANES) + lane] - b[(atB * LANES) + lane];
			square += apart * apart;
		}
		return (float) Math.sqrt(square);
	}
}
