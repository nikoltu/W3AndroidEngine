package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;

/** Runs the programs of an effect's layers to find out how long particles live, how many come and how they move. */
final class PkbAnalysis {
	static final String INVERSE_LIFETIME = "self.invLife";
	private static final double TIME_STEP = 0.01;
	/** Seconds, for a direction that a particle only has after some time. */
	private static final float FIRST_STEP = 0.01f;
	/** A parent's life is gone through in steps of this length to see when it starts particles. */
	private static final float BURST_STEP = 1 / 30f;
	/** Seconds, for a parent that lives as long as the effect; the longest sequences take about as much. */
	private static final float LONGEST_WATCHED = 10;
	/** Seconds, for a parent that has started all it could by then; what it does later is taken to go on like that. */
	private static final float SHORTEST_WATCHED = 4;
	private static final float LONGEST_LIFE = 60;
	private static final int MOST_GENERATIONS = 8;
	/** How many are alive of a layer whose parents never cease to come nor to start them. */
	private static final float MOST_OF_ENDLESS_PARENTS = 250;
	/** The way that the effect moves in each step, when it is looked at what a parent starts for the way it covers. */
	private static final float WAY_STEP = 1;
	/** For how long a parent is followed before the effect stops, to see what that changes. */
	private static final int STEPS_BEFORE_STOP = 30;
	/** Of the setting in which the game tells an effect where it goes to; the engine tells its models no such place. */
	private static final String TARGET = "TargetPosition";
	private static final float FAR_TARGET = 100;
	/** In place of an event. */
	private static final String DEATH = "";

	private final PkbMachine machine = new PkbMachine();
	/** How many values the last run stored; none when its program was absent. */
	private int storedCount;
	/** Where the last run stopped; empty when it did not. */
	private String stop = "";
	/** Why the last births looked for are not known. */
	private String birthTrouble;
	/** The layer whose parent has something of its own programs behind that; null when none has. */
	private PkbLayer birthTroubleOf;
	/** Whether the last births looked for count from the stop of the effect. */
	private boolean afterStop;
	/** Whether they come for the way that the effect covers, and not with the time. */
	private boolean alongWay;
	/** Whether what kept them from being known is that the parent never started any. */
	private boolean neverStarted;
	/** Whether the last look at a particle came to its end. */
	private boolean looked;
	private final Map<PkbLayer, Runs> runsOfLayer = new IdentityHashMap<>();
	private final Map<PkbLayer, Births> birthsOfLayer = new IdentityHashMap<>();

	/** What was found out about the births of a layer, which those of all it starts, and they start, hang on. */
	private static final class Births {
		private final List<PkbBurst> bursts;
		private final boolean afterStop;
		private final boolean alongWay;
		private final String trouble;
		private final PkbLayer troubleOf;

		private Births(final List<PkbBurst> bursts, final PkbAnalysis analysis) {
			this.bursts = bursts;
			this.afterStop = analysis.afterStop;
			this.alongWay = analysis.alongWay;
			this.trouble = analysis.birthTrouble;
			this.troubleOf = analysis.birthTroubleOf;
		}
	}

	/** What the children of an analysed layer need of it. */
	private static final class Runs {
		/** Used for the fixed-step run only, so that what that run sent stays. */
		private final PkbFunctions fixedStepFunctions;
		private final PkbFunctions functions;
		private boolean fixedStepSucceeded;
		private boolean parentFailed = true;
		/** The state of a particle that is just born. */
		private Map<String, PkbValue> bornState;
		/** What one particle starts with each event, from its birth on; null when it was not looked for yet. */
		private Map<String, List<PkbBurst>> started;
		private final Set<String> eventsOfUnknownCount = new HashSet<>();
		/** Those that it starts for the way that the effect covers. */
		private final Set<String> eventsAlongWay = new HashSet<>();
		/** The parts of the programs that count what is started; null until they are needed. */
		private PkbProgram[] counting;
		private float watched;
		private final Map<String, PkbPayload[]> sentByEvent = new HashMap<>();
		/** What it sends through its life to the ribbons, by event. */
		private final Map<String, PkbStrandFinder.Course> courses = new HashMap<>();
		private String watchStop = "";
		/** What it starts first after the stop of the effect, by event; null when it was not looked for yet. */
		private Map<String, PkbBurst> startedAfterStop;
		private Map<String, PkbBurst> deathAfterStop;

		private Runs(final PkbLayer layer) {
			this.fixedStepFunctions = layer.newFunctions();
			this.functions = layer.newFunctions();
		}

		private boolean asksForWind() {
			return this.fixedStepFunctions.hasAskedForWind() || this.functions.hasAskedForWind();
		}

		private void setParent(final PkbPayload payload, final boolean succeeded) {
			this.parentFailed = !succeeded;
			this.fixedStepFunctions.setParent(payload, succeeded);
			this.functions.setParent(payload, succeeded);
		}
	}

	private final int particle;
	/** The events with which each layer starts others. */
	private final Map<PkbLayer, Set<String>> eventsOf = new IdentityHashMap<>();
	/** The layers looked for, whose parents only have to be run for them. */
	private final Set<PkbLayer> wanted = Collections.newSetFromMap(new IdentityHashMap<>());

	private int turnedAbout = -1;

	private PkbAnalysis(final int particle) {
		this.particle = particle;
		this.machine.setGoesOn();
	}

	/**
	 * @param particle each one has other random numbers; the first one's are the usual ones
	 * @return those layers whose programs, or a parent's, draw random numbers
	 */
	static Set<PkbLayer> analyse(final Collection<PkbLayer> layers, final int particle) {
		final PkbAnalysis analysis = new PkbAnalysis(particle);
		for (final PkbLayer layer : layers) {
			if (layer.parent != null) {
				analysis.eventsOf.computeIfAbsent(layer.parent, parent -> new HashSet<>());
				if (!isDeath(layer.parentEvent)) {
					analysis.eventsOf.get(layer.parent).add(layer.parentEvent);
				}
			}
		}
		analysis.wanted.addAll(layers);
		for (final PkbLayer layer : layers) {
			analysis.analyseWithParents(layer);
		}
		final Set<PkbLayer> drawing = Collections.newSetFromMap(new IdentityHashMap<>());
		for (final PkbLayer layer : layers) {
			PkbLayer next = layer;
			for (int i = 0; (next != null) && (i < layers.size()); i++) {
				final Runs runs = analysis.runsOfLayer.get(next);
				if (runs.functions.hasDrawnRandom() || runs.fixedStepFunctions.hasDrawnRandom()) {
					drawing.add(layer);
					break;
				}
				next = next.parent;
			}
		}
		return drawing;
	}

	/**
	 * Has the layers and those that start them run as far as it takes to follow their particles.
	 *
	 * @param turnedAbout like that of {@link PkbFunctions#setTurned}
	 */
	static Map<PkbLayer, PkbWayFinder> wayFinders(final Collection<PkbLayer> layers, final int particle,
			final int turnedAbout) {
		final PkbAnalysis analysis = new PkbAnalysis(particle);
		analysis.turnedAbout = turnedAbout;
		final Map<PkbLayer, PkbWayFinder> finders = new IdentityHashMap<>();
		for (final PkbLayer layer : layers) {
			analysis.analyseWithParents(layer);
		}
		for (final PkbLayer layer : layers) {
			final PkbWayFinder finder = new PkbWayFinder(analysis.machine, layer, analysis.runsOfLayer.get(layer).functions);
			final Runs parentRuns = analysis.runsOfLayer.get(layer.parent);
			if (parentRuns != null) {
				finder.setParent(parentRuns.functions, parentRuns.bornState, parentRuns.sentByEvent);
			}
			finders.put(layer, finder);
		}
		return finders;
	}

	private void analyseWithParents(final PkbLayer layer) {
		final List<PkbLayer> chain = new ArrayList<>();
		final Set<PkbLayer> seen = Collections.newSetFromMap(new IdentityHashMap<>());
		PkbLayer next = layer;
		while ((next != null) && !this.runsOfLayer.containsKey(next) && seen.add(next)) {
			chain.add(next);
			next = next.parent;
		}
		// the first one of a cycle finds its parent not analysed and does without
		for (int i = chain.size() - 1; i >= 0; i--) {
			analyseLayer(chain.get(i));
		}
	}

	private void analyseLayer(final PkbLayer layer) {
		final Runs runs = new Runs(layer);
		// a fault in one of them is not to cost the whole effect
		try {
			runLayer(layer, runs);
		}
		catch (final RuntimeException e) {
			this.runsOfLayer.put(layer, runs);
			layer.fail(e);
		}
		final Runs parentRuns = this.runsOfLayer.get(layer.parent);
		layer.asksForWind = runs.asksForWind() || ((parentRuns != null) && parentRuns.asksForWind())
				|| ((layer.parent != null) && layer.parent.asksForWind);
	}

	private void runLayer(final PkbLayer layer, final Runs runs) {
		runs.functions.setParticle(this.particle);
		runs.fixedStepFunctions.setParticle(this.particle);
		runs.functions.setTurned(this.turnedAbout);
		runs.fixedStepFunctions.setTurned(this.turnedAbout);
		final Runs parentRuns = this.runsOfLayer.get(layer.parent);
		if (parentRuns != null) {
			receivePayload(layer, parentRuns, runs);
		}
		this.runsOfLayer.put(layer, runs);

		run(layer.initProgram, runs.functions, 0, 0, 0, layer.state);
		PkbValue inverseLifetime = lastStored(INVERSE_LIFETIME);
		final String initStop = this.stop;

		runs.bornState = copy(layer.state);

		runs.fixedStepSucceeded = run(layer.fixedStepProgram, runs.fixedStepFunctions, 1, 1, 0, layer.state);
		final String fixedStepStop = this.stop;
		if (inverseLifetime == null) {
			inverseLifetime = lastStored(INVERSE_LIFETIME);
		}
		layer.lifetimeTrouble = inverseLifetime == null ? "never stored" + initStop
				: inverseLifetime.isUnknown() ? "comes from an unknown value" : "";
		layer.lifetime = lifetime(inverseLifetime);
		final List<PkbEmission> emissions = layer.fixedStepProgram == null ? Collections.emptyList()
				: runs.fixedStepFunctions.getEmissions();
		if (!emissions.isEmpty()) {
			layer.rate = rate(emissions);
			layer.rateTrouble = "comes from an unknown value";
		}
		else if (!layer.getRenderers().isEmpty() && (parentRuns != null)) {
			layer.rate = layer.parent.rate;
			layer.rateTrouble = "that of the parent, " + layer.parent.rateTrouble;
		}
		else {
			layer.rateTrouble = "nothing emits" + fixedStepStop;
			layer.emitsNothing = fixedStepStop.isEmpty();
		}
		if (!this.wanted.contains(layer)) {
			return;
		}
		findMotion(layer, runs.functions,
				(inverseLifetime == null) || inverseLifetime.isUnknown() ? 0 : inverseLifetime.getFloat(0));
		if (!layer.getRenderers().isEmpty()) {
			findInputs(layer, runs);
		}
		layer.missesGround = runs.functions.hasMissedGround() || runs.fixedStepFunctions.hasMissedGround();
		if ((this.particle == 0) && !layer.getRenderers().isEmpty()) {
			findBirths(layer);
		}
		if (layer.hasRibbon() && layer.hasStrandOf(this.particle)) {
			findStrands(layer, runs);
		}
	}

	/** What the ribbons of a layer are made of, which are drawn through the particles of one parent each. */
	private void findStrands(final PkbLayer layer, final Runs runs) {
		final PkbLayer parent = layer.parent;
		if ((parent == null) || !layer.isMortal() || !this.runsOfLayer.containsKey(parent)) {
			layer.strandTrouble = parent == null ? "one point alone, born without a parent" : "";
			return;
		}
		List<PkbBurst> started = Collections.emptyList();
		if (this.particle == 0) {
			this.birthTroubleOf = null;
			this.afterStop = false;
			this.alongWay = false;
			this.birthTrouble = "";
			final List<PkbBurst> parents = births(parent, 0);
			final boolean parentsAfterStop = this.afterStop;
			final boolean parentsAlongWay = this.alongWay;
			this.alongWay = false;
			started = parents == null ? null : startedBy(parent, layer);
			if (started == null) {
				layer.strandTrouble = this.birthTrouble;
				layer.strandTroubleOf = this.birthTroubleOf;
				return;
			}
			if (!parent.isMortal() && !parent.isEndless() && (parent.lifetime != 0)) {
				layer.strandTrouble = "the parent's death unknown";
				layer.strandTroubleOf = layer;
				return;
			}
			if (parent.isEndless() && (parentsAfterStop || parentsAlongWay || !comeWithTheEffect(parents))) {
				layer.strandTrouble = "endless parents that do not come with the effect";
				return;
			}
			if (countPoints(started) < 2) {
				layer.strandTrouble = "one point alone, started once";
				layer.strandTroubleOf = layer;
				return;
			}
			layer.setParentBirths(parents, parentsAfterStop, parentsAlongWay);
		}
		final PkbStrandFinder finder = new PkbStrandFinder(this.machine, parent, this.runsOfLayer.get(parent).functions,
				this.runsOfLayer.get(parent).bornState, layer, runs.functions);
		final boolean atOnce = parent.lifetime == 0;
		final float[][] places = atOnce ? finder.findStart()
				: finder.findPlaces(this.runsOfLayer.get(parent).courses.computeIfAbsent(layer.parentEvent,
						event -> finder.findCourse()));
		if (places == null) {
			layer.strandTrouble = finder.getUnknown().word + " unknown";
			layer.strandUnknown = finder.getName(finder.getUnknown());
			return;
		}
		final float[] textureByWay = new float[1];
		final boolean follow = (this.particle == 0) && finder.findMoved(textureByWay);
		layer.hasTexturePlaces = finder.hasTexture();
		layer.strands = new PkbStrands(places, finder.getSeconds(),
				parent.isMortal() || atOnce ? parent.lifetime : Float.POSITIVE_INFINITY, started, this.alongWay, textureByWay[0],
				follow);
	}

	private static boolean comeWithTheEffect(final List<PkbBurst> parents) {
		for (final PkbBurst born : parents) {
			if (born.isStream() || (born.time > PkbLayer.LATEST_START)) {
				return false;
			}
		}
		return true;
	}

	/** What starts the particles tells more than the rate, unless that is the one of a parent there is only one of. */
	private void findBirths(final PkbLayer layer) {
		final List<PkbBurst> parents = layer.parent == null ? null : births(layer.parent, 0);
		if ((parents != null) && comeWithTheEffect(parents)) {
			float count = 0;
			for (final PkbBurst born : parents) {
				count += born.amount;
			}
			layer.parentsOnTime = (int) Math.ceil(count);
		}
		this.birthTrouble = "born without a parent";
		this.birthTroubleOf = null;
		this.afterStop = false;
		this.alongWay = false;
		if ((layer.parent != null)
				&& (!(layer.rate > 0) || (layer.parent.parent != null) || startsAtTimes(layer.parent))) {
			final List<PkbBurst> births = births(layer, 0);
			if (births != null) {
				layer.setBirths(births, this.afterStop);
				layer.bornAlongWay = this.alongWay;
			}
		}
		else if ((layer.parent == null) && layer.isEntry && Float.isNaN(layer.rate) && layer.emitsNothing) {
			layer.setBirths(births(layer, 0), false);
		}
		layer.birthTrouble = this.birthTrouble;
		layer.birthTroubleOf = this.birthTroubleOf;
	}

	/** Whether a layer starts others only at the times of a list, so that those of one second are no rate. */
	private boolean startsAtTimes(final PkbLayer layer) {
		final Runs runs = this.runsOfLayer.get(layer);
		boolean any = false;
		if (runs != null) {
			for (final PkbEmission emission : runs.fixedStepFunctions.getEmissions()) {
				if (emission.kind != PkbEmission.Kind.EVENT_STREAM) {
					return false;
				}
				any = true;
			}
		}
		return any;
	}

	/** When the particles of a layer are born, counted from the start of the effect; null when that is not known. */
	private List<PkbBurst> births(final PkbLayer layer, final int generation) {
		final Births known = this.birthsOfLayer.get(layer);
		if (known != null) {
			this.afterStop = known.afterStop;
			this.alongWay = known.alongWay;
			if (known.bursts == null) {
				this.birthTrouble = known.trouble;
				this.birthTroubleOf = known.troubleOf;
			}
			return known.bursts;
		}
		final List<PkbBurst> births = findBirths(layer, generation);
		if (!isBornOfItself(layer)) {
			this.birthsOfLayer.put(layer, new Births(births, this));
		}
		return births;
	}

	private static boolean isBornOfItself(final PkbLayer layer) {
		PkbLayer next = layer;
		for (int i = 0; (next != null) && (i <= MOST_GENERATIONS); i++) {
			next = next.parent;
		}
		return next != null;
	}

	private List<PkbBurst> findBirths(final PkbLayer layer, final int generation) {
		final PkbLayer parent = layer.parent;
		if (parent == null) {
			return Collections.singletonList(new PkbBurst(0, 0, 1));
		}
		if ((generation == MOST_GENERATIONS) || !this.runsOfLayer.containsKey(parent)) {
			this.birthTrouble = "born of itself";
			return null;
		}
		final List<PkbBurst> parents = births(parent, generation + 1);
		if ((parents != null) && isDeath(layer.parentEvent) && parent.isEndless() && !this.afterStop) {
			return birthsAfterStop(parents, layer);
		}
		this.neverStarted = false;
		final List<PkbBurst> started = parents == null ? null : startedBy(parent, layer);
		if (started == null) {
			if (this.neverStarted && parent.isEndless() && !this.afterStop) {
				final String trouble = this.birthTrouble;
				final List<PkbBurst> births = birthsAfterStop(parents, layer);
				this.birthTrouble = births == null ? trouble : this.birthTrouble;
				return births;
			}
			return null;
		}
		final List<PkbBurst> births = PkbBurst.combine(parents, started);
		if ((births == null) && layer.isMortal()) {
			layer.isBounded = true;
			return PkbBurst.combineUntil(parents, started, layer.lifetime, MOST_OF_ENDLESS_PARENTS);
		}
		if ((births == null) && layer.isEndless()) {
			layer.isBounded = true;
			return PkbBurst.combineAtStart(parents, started, MOST_OF_ENDLESS_PARENTS);
		}
		if (births == null) {
			// the file has no bound for that: neither the parents nor what they start comes to an end
			this.birthTrouble = "more and more parents start them: " + rates(parents)
					+ " parents a second, which never die, each start " + rates(started) + " a second";
			this.birthTroubleOf = layer;
		}
		return births;
	}

	private static float rates(final List<PkbBurst> bursts) {
		float rate = 0;
		for (final PkbBurst burst : bursts) {
			rate += burst.isStream() ? burst.amount : 0;
		}
		return rate;
	}

	/** What the parents, which live as long as the effect, start when that has stopped, mostly because it kills them. */
	private List<PkbBurst> birthsAfterStop(final List<PkbBurst> parents, final PkbLayer child) {
		float count = 0;
		for (final PkbBurst born : parents) {
			count += born.isStream() ? Float.NaN : born.amount;
		}
		final PkbBurst last;
		if (isDeath(child.parentEvent)) {
			count *= child.received == null ? 0 : child.received.getCount();
			final Runs runs = this.runsOfLayer.get(child.parent);
			if ((count > 0) && (runs.deathAfterStop == null)) {
				runs.deathAfterStop = findAfterStop(child.parent, Collections.emptySet());
			}
			last = count > 0 ? runs.deathAfterStop.get(DEATH) : null;
		}
		else {
			last = startedAfterStop(child.parent).get(child.parentEvent);
			count *= last == null ? 1 : last.amount;
		}
		final float time = last == null ? Float.NaN : last.time;
		if (Float.isNaN(time)) {
			this.birthTrouble = count > 0 ? "the parent's death unknown"
					: count == 0 ? "how many come at the parent's death unknown" : "more and more parents start them";
			this.birthTroubleOf = child;
			return null;
		}
		this.afterStop = true;
		return Collections.singletonList(new PkbBurst(time, 0, count));
	}

	/** What a particle starts first after the stop of the effect with the events that it never sent before. */
	private Map<String, PkbBurst> startedAfterStop(final PkbLayer layer) {
		final Runs runs = this.runsOfLayer.get(layer);
		if (runs.startedAfterStop == null) {
			final Set<String> events = new HashSet<>(this.eventsOf.getOrDefault(layer, Collections.emptySet()));
			events.removeAll(runs.started.keySet());
			boolean asksForStop = false;
			for (final PkbProgram program : countingOf(layer, runs)) {
				asksForStop |= (program != null) && program.asksForStop();
			}
			// for one that does not, all goes on as it was watched
			runs.startedAfterStop = asksForStop ? findAfterStop(layer, events) : Collections.emptyMap();
		}
		return runs.startedAfterStop;
	}

	/**
	 * What a particle does first after the stop of the effect, counted from that, by event. What it is not known to do,
	 * or has done before, is not among it.
	 *
	 * @param events those with which it starts others, or none for its death
	 */
	private Map<String, PkbBurst> findAfterStop(final PkbLayer layer, final Set<String> events) {
		final Runs runs = this.runsOfLayer.get(layer);
		final Set<String> missing = new HashSet<>(events.isEmpty() ? Collections.singleton(DEATH) : events);
		final PkbProgram[] programs = countingOf(layer, runs);
		final Map<String, PkbValue> state = copy(runs.bornState);
		final Map<String, PkbBurst> found = new HashMap<>();
		boolean dead = false;
		for (int step = 0; (step < (STEPS_BEFORE_STOP + PkbStanding.MOST)) && !dead && !missing.isEmpty(); step++) {
			final boolean stopped = step >= STEPS_BEFORE_STOP;
			runs.functions.setRunning(!stopped);
			final float age = step * PkbStanding.STEP;
			this.machine.setSceneTime(age);
			for (final PkbProgram program : programs) {
				if ((program != null) && (program.codeLength > 0)) {
					run(program, runs.functions, PkbStanding.STEP, age, 0, state);
					dead |= runs.functions.hasKilled();
					for (final Iterator<String> each = missing.iterator(); each.hasNext();) {
						final String event = each.next();
						final int count = event.equals(DEATH) ? (dead ? 1 : 0) : countSent(runs.functions, event);
						if (count > 0) {
							each.remove();
							if (stopped) {
								found.put(event, new PkbBurst((step - STEPS_BEFORE_STOP) * PkbStanding.STEP, 0, count));
							}
						}
					}
				}
			}
		}
		runs.functions.setRunning(true);
		this.machine.setSceneTime(0);
		return found;
	}

	/** How many the last run started with an event; 0 also when that is not known. */
	private static int countSent(final PkbFunctions functions, final String event) {
		for (final PkbEmission emission : functions.getEmissions()) {
			if (emission.unknown) {
				return 0;
			}
		}
		final PkbPayload sent = functions.getSent(event);
		return sent == null ? 0 : sent.getCount();
	}

	/** What one particle of the parent starts, counted from its birth; null when that is not known. */
	private List<PkbBurst> startedBy(final PkbLayer parent, final PkbLayer child) {
		final Runs runs = this.runsOfLayer.get(parent);
		final String event = child.parentEvent;
		if (isDeath(event)) {
			final int count = child.received == null ? 0 : child.received.getCount();
			if ((count == 0) || !(parent.isMortal() || (parent.lifetime == 0))) {
				this.birthTrouble = count == 0 ? "how many come at the parent's death unknown"
						: "the parent's death unknown";
				this.birthTroubleOf = child;
				return null;
			}
			return Collections.singletonList(new PkbBurst(parent.lifetime, 0, count));
		}
		if (runs.started == null) {
			runs.started = new HashMap<>();
			final Set<String> events = this.eventsOf.getOrDefault(parent, Collections.emptySet());
			watch(parent, runs, events);
			if (!runs.started.keySet().containsAll(events) && runs.functions.hasDrawnRandom()
					&& countsByRandom(parent, runs)) {
				watchOthers(parent, runs, events);
			}
			boolean asksForWay = false;
			for (final PkbProgram program : countingOf(parent, runs)) {
				asksForWay |= (program != null) && program.asksForWay();
			}
			final Set<String> alone = asksForWay ? findLonePoints(parent, runs) : Collections.emptySet();
			if (asksForWay && !(alone.isEmpty() && runs.started.keySet().containsAll(events))) {
				watchMoving(parent, runs, alone);
			}
		}
		final List<PkbBurst> started = runs.started.get(event);
		if (runs.eventsOfUnknownCount.contains(event)) {
			this.birthTrouble = "how many the parent starts unknown";
			this.birthTroubleOf = child;
			return null;
		}
		if (started == null) {
			this.neverStarted = true;
			this.birthTrouble = "event " + event + " of the parent never seen" + runs.watchStop;
			this.birthTroubleOf = child;
			child.waitsForTarget = (this.particle == 0) && comesOnTheWayToTarget(parent, runs, event);
			return null;
		}
		if (runs.eventsAlongWay.contains(event)) {
			if (this.alongWay) {
				this.birthTrouble = "the parent and what it starts both come for the way that the effect covers";
				this.birthTroubleOf = child;
				return null;
			}
			this.alongWay = true;
		}
		final float end = parent.isMortal() ? parent.lifetime : Float.POSITIVE_INFINITY;
		final List<PkbBurst> gathered = PkbBurst.gather(started, runs.watched, end);
		if ((parent.parent != null) && Float.isNaN(parent.lifetime)
				&& Float.isInfinite(gathered.get(gathered.size() - 1).duration)) {
			this.birthTrouble = "the parent's death unknown";
			this.birthTroubleOf = child;
			return null;
		}
		return runs.eventsAlongWay.contains(event) ? asWay(gathered, runs.watched, end) : gathered;
	}

	/** Whether a parent would send an event if the effect had a target away from it. */
	private boolean comesOnTheWayToTarget(final PkbLayer parent, final Runs runs, final String event) {
		final Runs aimed = new Runs(parent);
		aimed.bornState = parent.newState();
		boolean hasTarget = false;
		for (final Map.Entry<String, PkbValue> setting : aimed.bornState.entrySet()) {
			if (setting.getKey().endsWith(TARGET)) {
				setting.getValue().setFloat(0, FAR_TARGET);
				hasTarget = true;
			}
		}
		if (!hasTarget) {
			return false;
		}
		aimed.counting = runs.counting;
		aimed.functions.setParent(parent.received, !runs.parentFailed);
		run(parent.initProgram, aimed.functions, 0, 0, 0, aimed.bornState);
		aimed.started = new HashMap<>();
		watch(parent, aimed, Collections.singleton(event));
		return aimed.started.containsKey(event);
	}

	/** The events that start only ribbons, and of each but one point, of which nothing is seen while the effect rests. */
	private Set<String> findLonePoints(final PkbLayer parent, final Runs runs) {
		final Set<String> alone = new HashSet<>();
		final Set<String> others = new HashSet<>();
		for (final PkbLayer layer : this.wanted) {
			if ((layer.parent == parent) && runs.started.containsKey(layer.parentEvent)) {
				(layer.hasRibbon() && (countPoints(runs.started.get(layer.parentEvent)) < 2) ? alone : others)
						.add(layer.parentEvent);
			}
		}
		alone.removeAll(others);
		return alone;
	}

	private static float countPoints(final List<PkbBurst> started) {
		float count = 0;
		for (final PkbBurst burst : started) {
			count += burst.isStream() ? 2 : burst.amount;
		}
		return count;
	}

	/** What comes too seldom to be a stream while it was watched is one of the way nevertheless. */
	private static List<PkbBurst> asWay(final List<PkbBurst> gathered, final float watched, final float end) {
		float total = 0;
		for (final PkbBurst burst : gathered) {
			if (burst.isStream()) {
				return gathered;
			}
			total += burst.amount;
		}
		return Collections.singletonList(new PkbBurst(0, end, total / watched));
	}

	private static PkbProgram[] countingOf(final PkbLayer layer, final Runs runs) {
		if (runs.counting == null) {
			runs.counting = programsOf(layer, name -> false, true);
		}
		return runs.counting;
	}

	/** Whether other particles of the layer, which draw other random numbers, may start something else. */
	private static boolean countsByRandom(final PkbLayer layer, final Runs runs) {
		final Set<String> read = new HashSet<>();
		for (final PkbProgram program : countingOf(layer, runs)) {
			if (program != null) {
				if (program.drawsRandom) {
					return true;
				}
				program.addRead(read);
			}
		}
		return ((layer.initProgram != null) && layer.initProgram.only(read::contains, true).drawsRandom);
	}

	/** Goes through the life of a particle and keeps what it starts. */
	private void watch(final PkbLayer layer, final Runs runs, final Set<String> events) {
		final PkbProgram[] programs = countingOf(layer, runs);
		final Map<String, PkbValue> state = copy(runs.bornState);
		// one that lives for no time has its last moment at once
		final float life = layer.isMortal() || (layer.lifetime == 0) ? layer.lifetime : Float.POSITIVE_INFINITY;
		runs.watched = Math.min(life, layer.isMortal() ? LONGEST_LIFE : LONGEST_WATCHED);
		for (int step = 0; (step * BURST_STEP) < runs.watched; step++) {
			final float age = step * BURST_STEP;
			if ((age >= SHORTEST_WATCHED) && runs.started.keySet().containsAll(events)) {
				runs.watched = age;
				break;
			}
			if (!runStep(programs, runs, age, age / life, state)) {
				break;
			}
		}
		if (layer.isMortal() || (life == 0)) {
			// its last moment, for what waits for that
			final Map<String, List<PkbBurst>> before = runs.started;
			runs.started = new HashMap<>();
			runStep(programs, runs, life, 1, state);
			runs.started.putAll(before);
		}
		this.machine.setSceneTime(0);
		if (run(layer.initProgram, runs.functions, 0, 0, 0, copy(runs.bornState))) {
			final Map<String, List<PkbBurst>> later = runs.started;
			runs.started = new HashMap<>();
			keepStarted(runs, 0);
			runs.started.putAll(later);
		}
	}

	/** Looks for what this particle never starts in the lives of others, and keeps the mean of all. */
	private void watchOthers(final PkbLayer layer, final Runs runs, final Set<String> events) {
		final Map<String, TreeMap<Float, PkbBurst>> found = new HashMap<>();
		for (int other = 0; other < PkbFunctions.PARTICLES; other++) {
			if (other == this.particle) {
				continue;
			}
			final Runs others = new Runs(layer);
			others.counting = runs.counting;
			others.functions.setParticle(other);
			others.functions.setParent(layer.received, !runs.parentFailed);
			others.bornState = layer.newState();
			run(layer.initProgram, others.functions, 0, 0, 0, others.bornState);
			others.started = new HashMap<>();
			watch(layer, others, events);
			runs.watched = Math.max(runs.watched, others.watched);
			for (final Map.Entry<String, List<PkbBurst>> started : others.started.entrySet()) {
				if (!runs.started.containsKey(started.getKey())) {
					for (final PkbBurst burst : started.getValue()) {
						found.computeIfAbsent(started.getKey(), event -> new TreeMap<>()).merge(burst.time,
								burst.times(1f / PkbFunctions.PARTICLES),
								(a, b) -> new PkbBurst(a.time, 0, a.amount + b.amount));
					}
					if (others.eventsOfUnknownCount.contains(started.getKey())) {
						runs.eventsOfUnknownCount.add(started.getKey());
					}
				}
			}
		}
		for (final Map.Entry<String, TreeMap<Float, PkbBurst>> bursts : found.entrySet()) {
			runs.started.put(bursts.getKey(), new ArrayList<>(bursts.getValue().values()));
		}
	}

	/**
	 * Goes through it once more while the effect moves, and keeps what it starts only then. As many come for each unit
	 * of the way as were started, the time being gone through in steps of that length.
	 *
	 * @param alone the events that start a single one at rest, and are taken from here when there are more
	 */
	private void watchMoving(final PkbLayer layer, final Runs runs, final Set<String> alone) {
		final PkbProgram[] programs = countingOf(layer, runs);
		final Map<String, PkbValue> state = layer.newState();
		final Map<String, List<PkbBurst>> resting = runs.started;
		final Set<String> unknownCount = new HashSet<>(runs.eventsOfUnknownCount);
		runs.started = new HashMap<>();
		final float life = layer.isMortal() ? layer.lifetime : Float.POSITIVE_INFINITY;
		final float speed = WAY_STEP / BURST_STEP;
		runs.functions.setMoved(0, speed);
		run(layer.initProgram, runs.functions, 0, 0, 0, state);
		for (int step = 0; (step * BURST_STEP) < runs.watched; step++) {
			runs.functions.setMoved(step * WAY_STEP, speed);
			if (!runStep(programs, runs, step * BURST_STEP, (step * BURST_STEP) / life, state)) {
				break;
			}
		}
		this.machine.setSceneTime(0);
		runs.functions.setMoved(0, 0);
		for (final Map.Entry<String, List<PkbBurst>> started : runs.started.entrySet()) {
			final boolean isMore = alone.contains(started.getKey()) && (countPoints(started.getValue()) >= 2);
			if ((resting.containsKey(started.getKey()) && !isMore) || runs.eventsOfUnknownCount.contains(started.getKey())) {
				continue;
			}
			final List<PkbBurst> forUnit = new ArrayList<>();
			for (final PkbBurst burst : started.getValue()) {
				forUnit.add(burst.times(1 / speed));
			}
			resting.put(started.getKey(), forUnit);
			runs.eventsAlongWay.add(started.getKey());
		}
		runs.started = resting;
		runs.eventsOfUnknownCount.clear();
		runs.eventsOfUnknownCount.addAll(unknownCount);
	}

	/**
	 * The parts of the programs that a particle has through its life, the fixed-step program first, that tell some
	 * externals or start others.
	 */
	private static PkbProgram[] programsOf(final PkbLayer layer, final Predicate<String> wanted,
			final boolean countsEvents) {
		return programsOf(layer, wanted, countsEvents, null);
	}

	/** @param sent the event of which it is needed too what it sends, or null */
	static PkbProgram[] programsOf(final PkbLayer layer, final Predicate<String> wanted, final boolean countsEvents,
			final String sent) {
		final PkbProgram[] whole = { layer.fixedStepProgram, layer.physicsProgram, layer.varyingProgram };
		final PkbProgram[] parts = new PkbProgram[whole.length];
		final Set<String> read = new HashSet<>();
		int before;
		do {
			// what one of them reads another may write
			before = read.size();
			for (int i = 0; i < whole.length; i++) {
				if (whole[i] != null) {
					parts[i] = whole[i].only(name -> read.contains(name) || wanted.test(name), countsEvents,
							sent);
					parts[i].addRead(read);
				}
			}
		}
		while (read.size() > before);
		return parts;
	}

	/** Runs all programs that a particle has through its life; false when the one that starts others mostly fails. */
	private boolean runStep(final PkbProgram[] programs, final Runs runs, final float age, final float lifeRatio,
			final Map<String, PkbValue> state) {
		this.machine.setSceneTime(age);
		for (final PkbProgram program : programs) {
			if ((program == null) || (program.codeLength == 0)) {
				continue;
			}
			final boolean succeeded = run(program, runs.functions, BURST_STEP, age, lifeRatio, state);
			if (!this.stop.isEmpty()) {
				runs.watchStop = this.stop;
			}
			// what was sent before a run ended is on its way
			keepStarted(runs, age);
			if (!succeeded && (program == programs[0])) {
				return false;
			}
		}
		return true;
	}

	/** Keeps what the last run started at an age. */
	private static void keepStarted(final Runs runs, final float age) {
		boolean unknown = false;
		for (final PkbEmission emission : runs.functions.getEmissions()) {
			unknown |= emission.unknown;
		}
		for (final Map.Entry<String, PkbPayload> sent : runs.functions.getSent().entrySet()) {
			final int count = sent.getValue().getCount();
			if (count <= 0) {
				continue;
			}
			if (unknown) {
				runs.eventsOfUnknownCount.add(sent.getKey());
			}
			runs.started.computeIfAbsent(sent.getKey(), event -> new ArrayList<>()).add(new PkbBurst(age, 0, count));
		}
	}

	static boolean isDeath(final String event) {
		return event.contains("Death") || event.contains("__e_Kill");
	}

	/**
	 * Runs a program, which may be absent. What an unsuccessful run stored before it stopped goes into the state too.
	 */
	private boolean run(final PkbProgram program, final PkbFunctions functions, final float dt, final float age,
			final float lifeRatio, final Map<String, PkbValue> state) {
		this.stop = "";
		if (program == null) {
			this.storedCount = 0;
			return false;
		}
		final boolean succeeded = this.machine.run(program, functions, dt, age, lifeRatio, state);
		this.storedCount = this.machine.getStoredCount();
		final String unsupported = this.machine.getUnsupportedCall();
		if (!succeeded || (unsupported != null)) {
			this.stop = ", stopped at " + (unsupported == null ? "an instruction" : unsupported);
		}
		if (succeeded) {
			return true;
		}
		for (int i = 0; i < this.storedCount; i++) {
			state.put(this.machine.getStoredName(i), new PkbValue().set(this.machine.getStoredValue(i)));
		}
		return false;
	}

	/** A copy of the last value the last run stored under a name, or null. */
	private PkbValue lastStored(final String name) {
		for (int i = this.storedCount - 1; i >= 0; i--) {
			if (this.machine.getStoredName(i).equals(name)) {
				return new PkbValue().set(this.machine.getStoredValue(i));
			}
		}
		return null;
	}

	private static float lifetime(final PkbValue inverseLifetime) {
		if ((inverseLifetime == null) || inverseLifetime.isUnknown()) {
			return Float.NaN;
		}
		final float inverse = inverseLifetime.getFloat(0);
		if (Float.isInfinite(inverse)) {
			return 0;
		}
		return inverse == 0 ? Float.POSITIVE_INFINITY : 1 / inverse;
	}

	private static float rate(final List<PkbEmission> emissions) {
		boolean steady = false;
		for (final PkbEmission emission : emissions) {
			steady |= emission.kind != PkbEmission.Kind.EVENT_STREAM;
		}
		float largest = 0;
		for (final PkbEmission emission : emissions) {
			if (steady && (emission.kind == PkbEmission.Kind.EVENT_STREAM)) {
				continue;
			}
			final float rate = steady ? emission.rate : emission.count;
			if (emission.unknown || Float.isNaN(rate) || Float.isInfinite(rate)) {
				return Float.NaN;
			}
			largest = Math.max(largest, rate);
		}
		return largest;
	}

	/** Runs the program that tells the look of a particle through its life; an endless one has that of the effect. */
	private void findInputs(final PkbLayer layer, final Runs runs) {
		final PkbFunctions functions = runs.functions;
		if (!layer.isMortal()) {
			lookAt(layer, functions, 0);
			sampleAxes(layer, functions, 0);
			if (!layer.isEndless() || !stand(layer, runs)) {
				lookAt(layer, functions, 0);
				sample(layer, layer.size, PkbLookProgram.Input.SIZE);
				sample(layer, layer.color, PkbLookProgram.Input.COLOR);
			}
		}
		else if (this.particle == 0) {
			lookAtFirst(layer, functions);
		}
		else {
			for (int i = 0; i < PkbTable.MOMENTS; i++) {
				lookAt(layer, functions, i / (float) (PkbTable.MOMENTS - 1));
				if (layer.size.getTimes() == null) {
					sample(layer, layer.size, PkbLookProgram.Input.SIZE);
				}
				if (layer.color.getTimes() == null) {
					sample(layer, layer.color, PkbLookProgram.Input.COLOR);
				}
				sampleAxes(layer, functions, i);
			}
			sampleAtOwnTimes(layer, functions, layer.size, PkbLookProgram.Input.SIZE);
			sampleAtOwnTimes(layer, functions, layer.color, PkbLookProgram.Input.COLOR);
		}
	}

	/** Follows an endless particle from the start of the effect and after its stop; false when it stays as it is born. */
	private boolean stand(final PkbLayer layer, final Runs runs) {
		final PkbLookProgram look = layer.getLookProgram();
		final PkbProgram[] programs = programsOf(layer, look::isSizeOrColor, false);
		boolean asksForTime = false;
		for (final PkbProgram program : programs) {
			asksForTime |= (program != null) && program.asksForTime();
		}
		if (!asksForTime || ((this.particle > 0) && (layer.standing == null))) {
			layer.standing = null;
			return false;
		}
		final PkbStanding standing = this.particle > 0 ? layer.standing.another() : new PkbStanding();
		final Map<String, PkbValue> state = copy(runs.bornState);
		int step = 0;
		boolean known = true;
		for (boolean more = true; known && more && (step < PkbStanding.MOST); step++) {
			known = standStep(layer, programs, runs, step, state);
			if (known && (this.particle > 0)) {
				standing.addOfAnother(size(layer, state), color(layer, state), false);
				more = standing.lacksStart();
			}
			else if (known) {
				more = standing.addToStart(size(layer, state), color(layer, state));
			}
		}
		if (known && (this.particle == 0)) {
			standing.endStart();
		}
		runs.functions.setRunning(false);
		final int stopped = step;
		for (boolean more = (this.particle == 0) || standing.lacksStop(); known && more
				&& ((step - stopped) < PkbStanding.MOST); step++) {
			known = standStep(layer, programs, runs, step, state);
			if (known && (this.particle > 0)) {
				standing.addOfAnother(size(layer, state), color(layer, state), true);
				more = standing.lacksStop();
			}
			else if (known) {
				more = standing.addToStop(size(layer, state), color(layer, state));
			}
		}
		runs.functions.setRunning(true);
		this.machine.setSceneTime(0);
		if (!known || ((this.particle == 0) && !standing.isEverSeen())) {
			layer.standing = null;
			return false;
		}
		layer.standing = standing;
		takeStanding(layer);
		return true;
	}

	private void takeStanding(final PkbLayer layer) {
		final PkbLookProgram look = layer.getLookProgram();
		final PkbInput[] inputs = { layer.size, layer.color };
		final PkbLookProgram.Input[] names = { PkbLookProgram.Input.SIZE, PkbLookProgram.Input.COLOR };
		final boolean comesOrGoes = (layer.standing.getStartSeconds() + layer.standing.getStopSeconds()) > 0;
		for (int i = 0; i < inputs.length; i++) {
			final String name = look.getName(names[i]);
			if (!comesOrGoes) {
				inputs[i].sample(name, layer.standing.at(0)[i]);
			}
			else if (this.particle == 0) {
				for (int step = 0; step <= PkbTable.STEPS; step++) {
					inputs[i].look(name, layer.standing.at(step / (float) PkbTable.STEPS)[i], step);
				}
				inputs[i].settle();
			}
			else {
				final float[] times = inputs[i].getTimes();
				for (int moment = 0; moment < (times != null ? times.length : PkbTable.MOMENTS); moment++) {
					inputs[i].sample(name, layer.standing
							.at(times != null ? times[moment] : moment / (float) (PkbTable.MOMENTS - 1))[i]);
				}
			}
		}
	}

	/** Runs the programs once more; false when what the particle is drawn with is not known then. */
	private boolean standStep(final PkbLayer layer, final PkbProgram[] programs, final Runs runs, final int step,
			final Map<String, PkbValue> state) {
		final float age = step * PkbStanding.STEP;
		this.machine.setSceneTime(age);
		for (final PkbProgram program : programs) {
			if ((program != null) && (program.codeLength > 0)) {
				run(program, runs.functions, PkbStanding.STEP, age, 0, state);
			}
		}
		final PkbValue size = size(layer, state);
		final PkbValue color = color(layer, state);
		return ((size == null) || !size.isUnknown()) && ((color == null) || !color.isUnknown());
	}

	private static PkbValue size(final PkbLayer layer, final Map<String, PkbValue> state) {
		return layer.getLookProgram().read(PkbLookProgram.Input.SIZE, state, layer);
	}

	private static PkbValue color(final PkbLayer layer, final Map<String, PkbValue> state) {
		return layer.getLookProgram().read(PkbLookProgram.Input.COLOR, state, layer);
	}

	/**
	 * Has the axes of the last look. One along the way between two steps has no length when the particle is born, as no
	 * time has passed: it then points where the particle flies first.
	 */
	private void sampleAxes(final PkbLayer layer, final PkbFunctions functions, final float lifeRatio) {
		final PkbLookProgram look = layer.getLookProgram();
		if ((lifeRatio == 0) && this.looked && (look.program != null) && look.program.asksForTime()
				&& (isWithoutLength(look.read(PkbLookProgram.Input.AXIS, this.machine, true, layer))
						|| isWithoutLength(look.read(PkbLookProgram.Input.NORMAL_AXIS, this.machine, true, layer)))) {
			this.looked = this.machine.look(look.program, functions,
					layer.isMortal() ? Math.min(FIRST_STEP, layer.lifetime) : FIRST_STEP, 0, 0, layer.state);
		}
		sample(layer, layer.axis0, PkbLookProgram.Input.AXIS);
		sample(layer, layer.axis1, PkbLookProgram.Input.NORMAL_AXIS);
		sample(layer, layer.rotation, PkbLookProgram.Input.ROTATION);
	}

	private static boolean isWithoutLength(final PkbValue axis) {
		return (axis != null) && !axis.isUnknown() && (axis.getFloat(0) == 0) && (axis.getFloat(1) == 0)
				&& (axis.getFloat(2) == 0);
	}

	private void sample(final PkbLayer layer, final PkbInput input, final PkbLookProgram.Input name) {
		final PkbLookProgram look = layer.getLookProgram();
		input.sample(look.getName(name), look.read(name, this.machine, this.looked, layer));
	}

	private void sampleAtOwnTimes(final PkbLayer layer, final PkbFunctions functions, final PkbInput input,
			final PkbLookProgram.Input name) {
		if (input.getTimes() != null) {
			for (final float time : input.getTimes()) {
				lookAt(layer, functions, time);
				sample(layer, input, name);
			}
		}
	}

	/** Goes through the life twice as finely as the moments are, and finer when those do not tell the look. */
	private void lookAtFirst(final PkbLayer layer, final PkbFunctions functions) {
		for (int step = 0; step <= PkbTable.STEPS; step += 2) {
			lookAt(layer, functions, step / (float) PkbTable.STEPS);
			look(layer, layer.size, PkbLookProgram.Input.SIZE, step);
			look(layer, layer.color, PkbLookProgram.Input.COLOR, step);
			if ((step % 4) == 0) {
				sampleAxes(layer, functions, step);
			}
		}
		final boolean sizeBends = layer.size.bends();
		final boolean colorBends = layer.color.bends();
		for (int step = 1; (sizeBends || colorBends) && (step < PkbTable.STEPS); step += 2) {
			lookAt(layer, functions, step / (float) PkbTable.STEPS);
			if (sizeBends) {
				look(layer, layer.size, PkbLookProgram.Input.SIZE, step);
			}
			if (colorBends) {
				look(layer, layer.color, PkbLookProgram.Input.COLOR, step);
			}
		}
		layer.size.settle();
		layer.color.settle();
		final PkbProgram program = layer.getLookProgram().program;
		if ((program != null) && functions.hasDrawnRandom()) {
			layer.size.setFlickers(isDrawnAnew(program, layer.size));
			layer.color.setFlickers(isDrawnAnew(program, layer.color));
		}
	}

	private void look(final PkbLayer layer, final PkbInput input, final PkbLookProgram.Input name, final int step) {
		final PkbLookProgram look = layer.getLookProgram();
		input.look(look.getName(name), look.read(name, this.machine, this.looked, layer), step);
	}

	/** Whether the program that is run at each step draws random numbers for the value. */
	private static boolean isDrawnAnew(final PkbProgram program, final PkbInput input) {
		return input.isGiven() && program.only(input.getName()::equals, false).drawsRandom;
	}

	/** Has the machine hold what a renderer may draw a particle with at a share of its life. */
	private void lookAt(final PkbLayer layer, final PkbFunctions functions, final float lifeRatio) {
		final PkbProgram program = layer.getLookProgram().program;
		this.looked = (program == null) || this.machine.look(program, functions,
				lifeRatio == 0 ? 0 : lifeRatio * layer.lifetime, 0, lifeRatio, layer.state);
	}

	static boolean isPosition(final String name) {
		return name.endsWith("__Position") || name.startsWith("Position_");
	}

	private void findMotion(final PkbLayer layer, final PkbFunctions functions, final float inverseLifetime) {
		final PkbValue[] positions = new PkbValue[3];
		for (int i = 0; i < positions.length; i++) {
			final float time = (float) (i * TIME_STEP);
			final float lifeRatio = time == 0 ? 0 : Math.min(Math.max(inverseLifetime * time, 0), 1);
			final PkbProgram program = layer.getWayProgram();
			final boolean succeeded = (program != null)
					&& this.machine.look(program, functions, time, 0, lifeRatio, layer.state);
			this.storedCount = program == null ? 0 : this.machine.getStoredCount();
			for (int j = 0; (j < this.storedCount) && (positions[i] == null); j++) {
				if (isPosition(this.machine.getStoredName(j))) {
					positions[i] = lastStored(this.machine.getStoredName(j));
				}
			}
			if (positions[i] == null) {
				if (succeeded) {
					layer.velocity = new float[3];
					layer.acceleration = new float[3];
				}
				return;
			}
			if (positions[i].isUnknown()) {
				layer.isWayUnknown = true;
				return;
			}
		}
		final float[] velocity = new float[3];
		final float[] acceleration = new float[3];
		for (int i = 0; i < 3; i++) {
			final double p0 = positions[0].getFloat(i);
			final double p1 = positions[1].getFloat(i);
			final double p2 = positions[2].getFloat(i);
			velocity[i] = (float) (((4 * p1) - p2 - (3 * p0)) / (2 * TIME_STEP));
			acceleration[i] = (float) (((p2 - (2 * p1)) + p0) / (TIME_STEP * TIME_STEP));
		}
		layer.velocity = isFinite(velocity) ? velocity : null;
		layer.acceleration = isFinite(acceleration) ? acceleration : null;
	}

	private static boolean isFinite(final float[] values) {
		for (final float value : values) {
			if (Float.isNaN(value) || Float.isInfinite(value)) {
				return false;
			}
		}
		return true;
	}

	private static Map<String, PkbValue> copy(final Map<String, PkbValue> state) {
		final Map<String, PkbValue> copy = new HashMap<>();
		for (final Map.Entry<String, PkbValue> entry : state.entrySet()) {
			copy.put(entry.getKey(), new PkbValue().set(entry.getValue()));
		}
		return copy;
	}

	private void receivePayload(final PkbLayer child, final Runs parentRuns, final Runs childRuns) {
		findPayload(child, parentRuns, childRuns);
		if ((child.parent.lifetime == 0) && child.hasRibbon()) {
			childRuns.functions.setIndex(PkbStrandFinder.middleOf(child.received));
		}
	}

	private void findPayload(final PkbLayer child, final Runs parentRuns, final Runs childRuns) {
		final PkbLayer parent = child.parent;
		final String event = child.parentEvent;
		final boolean death = isDeath(event);
		if (!death && (parent.fixedStepProgram != null)) {
			final PkbPayload sent = parentRuns.fixedStepFunctions.getSent(event);
			if (sent != null) {
				child.received = sent;
				childRuns.setParent(sent, parentRuns.fixedStepSucceeded);
				return;
			}
		}
		final PkbProgram[] programs = { parent.fixedStepProgram, parent.varyingProgram, parent.initProgram };
		for (final PkbProgram program : programs) {
			if (program != null) {
				final boolean succeeded = run(program, parentRuns.functions, 1, 1, death ? 1 : 0, copy(parent.state));
				final PkbPayload sent = parentRuns.functions.getSent(event);
				if (sent != null) {
					child.received = sent;
					childRuns.setParent(sent, succeeded);
					return;
				}
			}
		}
	}
}
