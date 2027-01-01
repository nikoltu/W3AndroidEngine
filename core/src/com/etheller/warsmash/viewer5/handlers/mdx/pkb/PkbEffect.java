package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;

/** An effect with its layers analysed. It holds nothing of the file's bytes. */
public final class PkbEffect {
	/** Of the particles that others start, which quickly become too many to draw. */
	private static final float MOST_ALIVE = 500;

	private final List<PkbLayer> layers = new ArrayList<>();

	/** Whether the programs were not looked at, as they could not help. */
	private final boolean neverShown;

	private PkbEffect(final PkbFile file, final boolean onlyToShow) {
		this(readLayers(file), onlyToShow);
	}

	PkbEffect(final List<PkbLayer> layers, final boolean onlyToShow) {
		this.layers.addAll(layers);
		this.neverShown = onlyToShow && !couldFit(PkbLayer::isNeverShown);
		if (this.neverShown) {
			return;
		}
		final Set<PkbLayer> drawing = PkbAnalysis.analyse(getStartedLayers(), 0);
		drawing.addAll(calmLayers());
		// more particles never have a layer shown that is not shown with the first one
		drawing.removeIf(layer -> layer.getRenderers().stream().noneMatch(layer::isShown));
		if (!drawing.isEmpty() && (!onlyToShow || couldFit((layer, renderer) -> !layer.isShown(renderer)))) {
			for (int particle = 1; particle < PkbFunctions.PARTICLES; particle++) {
				final Map<PkbLayer, PkbLayer> copyOf = copyLayers();
				final List<PkbLayer> others = new ArrayList<>();
				for (final PkbLayer layer : drawing) {
					others.add(copyOf.get(layer));
				}
				PkbAnalysis.analyse(others, particle);
				for (final PkbLayer layer : drawing) {
					layer.compare(copyOf.get(layer));
				}
			}
		}
		if (!onlyToShow || fitsBillboardEngine() || fitsPartly()) {
			findWays(drawing);
		}
		float alive = 0;
		for (final PkbLayer layer : this.layers) {
			alive += layer.countBornOfParents();
		}
		if (alive > MOST_ALIVE) {
			for (final PkbLayer layer : this.layers) {
				layer.thin(MOST_ALIVE / alive);
			}
		}
	}

	/** @param drawing the layers whose particles differ */
	private void findWays(final Set<PkbLayer> drawing) {
		final Map<PkbLayer, PkbWayFinder.Plan> plans = new LinkedHashMap<>();
		final Set<PkbLayer> ofSeveralParents = new HashSet<>();
		followEach(wayFinders(getLayersWithWays(), 0, -1), (layer, finder) -> {
			final PkbWayFinder.Plan plan = finder.plan();
			if (plan != null) {
				final boolean several = drawing.contains(layer) && (layer.parent != null) && (countParents(layer) > 1);
				finder.add(plan, several ? countParents(layer) : 1);
				plans.put(layer, plan);
				if (several) {
					ofSeveralParents.add(layer);
				}
			}
		});
		for (int particle = 1; !ofSeveralParents.isEmpty() && (particle < PkbFunctions.PARTICLES); particle++) {
			followEach(wayFinders(ofSeveralParents, particle, -1),
					(layer, finder) -> finder.add(plans.get(layer), countParents(layer)));
			final int next = particle + 1;
			ofSeveralParents.removeIf(layer -> next >= countParents(layer));
		}
		final List<PkbLayer> asking = new ArrayList<>(plans.keySet());
		// what never dies goes with the model
		asking.removeIf(layer -> layer.isEndless() || !PkbWayFinder.asksForEffect(layer, this.layers));
		if (!asking.isEmpty()) {
			final Map<PkbLayer, float[]> aboutX = new HashMap<>();
			followEach(wayFinders(asking, 0, 0), (layer, finder) -> aboutX.put(layer, finder.first(plans.get(layer))));
			followEach(wayFinders(asking, 0, 2), (layer, finder) -> PkbWayFinder.split(plans.get(layer),
					aboutX.get(layer), finder.first(plans.get(layer))));
		}
		plans.keySet().removeIf(layer -> layer.failure != null);
		followEach(plans, PkbLayer::setWays);
	}

	/** Has a layer whose particles cannot be followed for a fault not drawn, for it not to cost the whole effect. */
	private static <T> void followEach(final Map<PkbLayer, T> found, final BiConsumer<PkbLayer, T> follower) {
		found.forEach((layer, of) -> {
			try {
				follower.accept(layer, of);
			}
			catch (final RuntimeException e) {
				layer.fail(e);
			}
		});
	}

	/** How many are looked at. */
	private static int countParents(final PkbLayer layer) {
		return layer.parentsOnTime > 0 ? Math.min(layer.parentsOnTime, PkbFunctions.PARTICLES) : PkbFunctions.PARTICLES;
	}

	private List<PkbLayer> getLayersWithWays() {
		final List<PkbLayer> withWays = new ArrayList<>(this.layers);
		withWays.removeIf(layer -> !layer.needsWays());
		return withWays;
	}

	/** By layer what follows its particles, on copies of them, in the order of the layers. */
	private Map<PkbLayer, PkbWayFinder> wayFinders(final Collection<PkbLayer> wanted, final int particle,
			final int turnedAbout) {
		final Map<PkbLayer, PkbLayer> copyOf = new IdentityHashMap<>();
		final List<PkbLayer> copies = new ArrayList<>();
		for (final PkbLayer layer : wanted) {
			copies.add(copyWithParents(layer, copyOf));
		}
		final Map<PkbLayer, PkbWayFinder> finderOf = PkbAnalysis.wayFinders(copies, particle, turnedAbout);
		final Map<PkbLayer, PkbWayFinder> finders = new LinkedHashMap<>();
		for (final PkbLayer layer : this.layers) {
			final PkbWayFinder finder = finderOf.get(copyOf.get(layer));
			if (copyOf.containsKey(layer) && (copyOf.get(layer).failure != null)) {
				layer.fail(copyOf.get(layer).failure);
			}
			else if (finder != null) {
				// as long as the engine has all of them live
				copyOf.get(layer).lifetime = layer.lifetime;
				finders.put(layer, finder);
			}
		}
		return finders;
	}

	private List<PkbLayer> getStartedLayers() {
		final List<PkbLayer> started = new ArrayList<>(this.layers);
		started.removeIf(layer -> !layer.isStarted);
		return started;
	}

	/** The layers as they were before they were analysed. */
	private Map<PkbLayer, PkbLayer> copyLayers() {
		final Map<PkbLayer, PkbLayer> copyOf = new IdentityHashMap<>();
		for (final PkbLayer layer : this.layers) {
			copyWithParents(layer, copyOf);
		}
		return copyOf;
	}

	private static PkbLayer copyWithParents(final PkbLayer layer, final Map<PkbLayer, PkbLayer> copyOf) {
		if ((layer == null) || copyOf.containsKey(layer)) {
			return copyOf.get(layer);
		}
		final PkbLayer copy = new PkbLayer(layer);
		copyOf.put(layer, copy);
		copy.isStarted = layer.isStarted;
		copy.isEntry = layer.isEntry;
		copy.parent = copyWithParents(layer.parent, copyOf);
		copy.parentEvent = layer.parentEvent;
		return copy;
	}

	/**
	 * Replaces the layers that cannot be shown for a wind that is not known by what they are without one, where that
	 * can be shown.
	 *
	 * @return like {@link PkbAnalysis#analyse}, of those that were replaced
	 */
	private Set<PkbLayer> calmLayers() {
		final Map<PkbLayer, PkbLayer> copyOf = new IdentityHashMap<>();
		final Map<Integer, PkbLayer> calmed = new LinkedHashMap<>();
		for (int i = 0; i < this.layers.size(); i++) {
			final PkbLayer layer = this.layers.get(i);
			if (layer.isStarted && layer.asksForWind && layer.getRenderers().stream()
					.anyMatch(renderer -> !renderer.isDistortion() && !layer.isShown(renderer))) {
				calmed.put(i, copyWithParents(layer, copyOf));
			}
		}
		if (calmed.isEmpty()) {
			return Collections.emptySet();
		}
		copyOf.values().forEach(PkbLayer::setCalm);
		final Set<PkbLayer> drawing = PkbAnalysis.analyse(calmed.values(), 0);
		for (final Map.Entry<Integer, PkbLayer> entry : calmed.entrySet()) {
			final PkbLayer layer = entry.getValue();
			if (layer.getRenderers().stream()
					.allMatch(renderer -> renderer.isDistortion()
							|| (layer.isShown(renderer) && !layer.isWithoutHeight(renderer)))) {
				this.layers.set(entry.getKey(), layer);
			}
			else {
				drawing.remove(layer);
			}
		}
		return drawing;
	}

	private static List<PkbLayer> readLayers(final PkbFile file) {
		final List<PkbLayer> layers = new ArrayList<>();
		final Map<PkbObject, PkbLayer> layerOf = new IdentityHashMap<>();
		for (final PkbObject data : file.objects("CLayerCompileCache")) {
			final PkbLayer layer = PkbLayer.of(data);
			layers.add(layer);
			layerOf.put(data, layer);
		}
		final List<PkbObject> graphs = file.objects("CLayerGraphCompileCache");
		if (!graphs.isEmpty()) {
			linkLayers(graphs.get(0), layerOf);
		}
		return layers;
	}

	/** Reads and analyses an effect, which is worth keeping; null when the file is damaged. */
	public static PkbEffect read(final ByteBuffer source) {
		final PkbFile file = PkbFile.read(source);
		return file == null ? null : new PkbEffect(file, false);
	}

	/** Like {@link #read}, but stops when it is known not to fit, and then does not know all reasons. */
	public static PkbEffect readToShow(final ByteBuffer source) {
		final PkbFile file = PkbFile.read(source);
		return file == null ? null : new PkbEffect(file, true);
	}

	private static void linkLayers(final PkbObject graph, final Map<PkbObject, PkbLayer> layerOf) {
		final List<PkbObject> layerSlots = ofClass(graph.getLinks("LayerSlots"), "CLayerGraphCompileCache_LayerSlot");
		final List<PkbObject> eventSlots = ofClass(graph.getLinks("EventSlots"), "CLayerGraphCompileCache_EventSlot");
		final boolean[] started = findStarted(graph, layerSlots, eventSlots, layerOf);
		for (int i = 0; i < layerSlots.size(); i++) {
			final PkbLayer layer = layerOfSlot(layerSlots, i, layerOf);
			if ((layer == null) || (layer.parent != null)) {
				continue;
			}
			final PkbObject event = parentEvent(layerSlots.get(i), layerSlots, eventSlots, started);
			if (event != null) {
				layer.parent = layerOfSlot(layerSlots, event.getInt("ParentLayerSlot", 0), layerOf);
				layer.parentEvent = layer.parent == null ? null : event.getString("EventName", "");
			}
		}
		if (started != null) {
			for (final PkbLayer layer : layerOf.values()) {
				layer.isStarted = false;
			}
			for (int i = 0; i < started.length; i++) {
				final PkbLayer layer = layerOfSlot(layerSlots, i, layerOf);
				if (layer != null) {
					layer.isStarted |= started[i];
				}
			}
		}
	}

	/** The same, with none in place of an object that a damaged file links to by mistake. */
	private static List<PkbObject> ofClass(final List<PkbObject> objects, final String className) {
		final List<PkbObject> right = new ArrayList<>(objects);
		right.replaceAll(object -> (object == null) || !object.className().equals(className) ? null : object);
		return right;
	}

	/** The event that starts a layer: the first, but rather one of a layer that is itself started; null for none. */
	private static PkbObject parentEvent(final PkbObject layerSlot, final List<PkbObject> layerSlots,
			final List<PkbObject> eventSlots, final boolean[] started) {
		PkbObject first = null;
		for (final int slot : layerSlot.getInts("ParentEventSlots", new int[0])) {
			final PkbObject event = get(eventSlots, slot);
			if (event == null) {
				if (started == null) {
					return null;
				}
				continue;
			}
			final int parent = event.getInt("ParentLayerSlot", 0);
			if ((started == null) || (get(layerSlots, parent) == null) || started[parent]) {
				return event;
			}
			first = first == null ? event : first;
		}
		return first;
	}

	/**
	 * Which layers start when the effect begins, themselves or through their parents. That is what the entry starts
	 * whose event no layer sends. The other entries only give a name to an event that a layer sends.
	 *
	 * @return null when the file does not tell
	 */
	private static boolean[] findStarted(final PkbObject graph, final List<PkbObject> layerSlots,
			final List<PkbObject> eventSlots, final Map<PkbObject, PkbLayer> layerOf) {
		final boolean[] started = new boolean[layerSlots.size()];
		boolean any = false;
		for (final PkbObject entry : graph.getLinks("EntrySlots")) {
			final PkbObject event = (entry == null) || !entry.className().equals("CLayerGraphCompileCache_EntrySlot")
					? null : get(eventSlots, entry.getInt("EventSlot", 0));
			if ((event == null) || (event.getInt("ParentLayerSlot", 0) >= 0)) {
				continue;
			}
			any = true;
			for (final int target : event.getInts("LayerTargets", new int[0])) {
				final PkbLayer layer = layerOfSlot(layerSlots, target, layerOf);
				if (layer != null) {
					layer.isEntry = true;
				}
				start(target, layerSlots, eventSlots, started);
			}
		}
		return any ? started : null;
	}

	/** Has the layer of a slot started, and all that it starts. */
	private static void start(final int slot, final List<PkbObject> layerSlots, final List<PkbObject> eventSlots,
			final boolean[] started) {
		if ((get(layerSlots, slot) == null) || started[slot]) {
			return;
		}
		started[slot] = true;
		for (final PkbObject event : eventSlots) {
			if ((event != null) && (event.getInt("ParentLayerSlot", 0) == slot)) {
				for (final int target : event.getInts("LayerTargets", new int[0])) {
					start(target, layerSlots, eventSlots, started);
				}
			}
		}
		for (int i = 0; i < layerSlots.size(); i++) {
			if (layerSlots.get(i) != null) {
				for (final int parent : layerSlots.get(i).getInts("ParentEventSlots", new int[0])) {
					final PkbObject event = get(eventSlots, parent);
					if ((event != null) && (event.getInt("ParentLayerSlot", 0) == slot)) {
						start(i, layerSlots, eventSlots, started);
					}
				}
			}
		}
	}

	private static PkbObject get(final List<PkbObject> slots, final int slot) {
		return (slot < 0) || (slot >= slots.size()) ? null : slots.get(slot);
	}

	private static PkbLayer layerOfSlot(final List<PkbObject> layerSlots, final int slot,
			final Map<PkbObject, PkbLayer> layerOf) {
		final PkbObject data = get(layerSlots, slot);
		return data == null ? null : layerOf.get(data.getLink("LayerCache"));
	}

	/** In the order of the file. */
	public List<PkbLayer> getLayers() {
		return Collections.unmodifiableList(this.layers);
	}

	/** Whether the engine's own billboard particles can show the whole effect, be it that there is nothing to see. */
	public boolean fitsBillboardEngine() {
		return (countSkippedLayers(this::isUnshown) == 0) && (isAnythingDrawn() || drawsNothing());
	}

	/** What only waits for a target is no reason to show nothing at all. */
	private boolean isAnythingDrawn() {
		return (countDrawingLayers() > 0) && !getStartedLayers().stream()
				.filter(layer -> !layer.getRenderers().stream().allMatch(PkbRenderer::isDistortion))
				.allMatch(layer -> layer.isWithoutTarget() || (layer.failure != null));
	}

	/** Whether no layer of the file draws anything, bends the picture or would do so if something started it. */
	private boolean drawsNothing() {
		for (final PkbLayer layer : this.layers) {
			if (!layer.getRenderers().isEmpty()) {
				return false;
			}
		}
		return true;
	}

	/**
	 * Whether they can show it but for ribbons and lights that are a small part of it: those are in fewer than a third
	 * of the layers that draw.
	 */
	public boolean fitsPartly() {
		final int skipped = countSkippedLayers(this::isUnshown);
		return (skipped > 0) && ((skipped * 3) < countDrawingLayers());
	}

	private boolean isUnshown(final PkbLayer layer, final PkbRenderer renderer) {
		return this.neverShown ? layer.isNeverShown(renderer) : !layer.isShown(renderer);
	}

	/** Whether the effect fits, at least partly, when these are the renderers that are not shown. */
	private boolean couldFit(final BiPredicate<PkbLayer, PkbRenderer> unshown) {
		return (countDrawingLayers() > 0) && ((countSkippedLayers(unshown) * 3) < countDrawingLayers());
	}

	/** Those that only bend the picture are left out without the rest being the worse for it. */
	private int countDrawingLayers() {
		int count = 0;
		for (final PkbLayer layer : this.layers) {
			if (layer.isStarted && !layer.getRenderers().stream().allMatch(PkbRenderer::isDistortion)) {
				count++;
			}
		}
		return count;
	}

	/** The layers with a ribbon or a light; all that draw when there is something else that cannot be shown. */
	private int countSkippedLayers(final BiPredicate<PkbLayer, PkbRenderer> unshown) {
		int count = 0;
		for (final PkbLayer layer : getStartedLayers()) {
			boolean skips = false;
			for (final PkbRenderer renderer : layer.getRenderers()) {
				if (!renderer.isDistortion() && unshown.test(layer, renderer)) {
					if ((renderer.rendererClass != PkbRenderer.RIBBON)
							&& (renderer.rendererClass != PkbRenderer.LIGHT)) {
						return countDrawingLayers();
					}
					skips = true;
				}
			}
			if (skips) {
				count++;
			}
		}
		return count;
	}

	/** For tests and logs: what stops each layer that the engine's particles cannot show; empty when they show all. */
	public List<String> whyUnfit() {
		if ((countDrawingLayers() > 0) && !isAnythingDrawn()) {
			return getFailures().isEmpty() ? Collections.singletonList("draws only on the way to a target")
					: Collections.singletonList("reading failed: " + getFailures());
		}
		return (countDrawingLayers() == 0) && !drawsNothing()
				? Collections.singletonList(getStartedLayers().stream().allMatch(layer -> layer.getRenderers().isEmpty())
						? "nothing draws"
						: "only bends the picture")
				: describe((layer, renderer) -> renderer.isDistortion() || !layer.isStarted ? Collections.emptyList() : this.neverShown ? layer.getTroublesOfKind(renderer, true)
						: layer.getTroubles(renderer, true));
	}

	/** What came up in the reading of single layers, which are not drawn for it. */
	public List<RuntimeException> getFailures() {
		final List<RuntimeException> failures = new ArrayList<>();
		for (final PkbLayer layer : this.layers) {
			if (layer.failure != null) {
				failures.add(layer.failure);
			}
		}
		return failures;
	}

	/** For tests and logs: what is shown, but otherwise than the file says. */
	public List<String> getNotes() {
		return describe((layer, renderer) -> !layer.isStarted ? Collections.singletonList("started by nothing") : renderer.isDistortion()
				? Collections.singletonList("without its bending of the picture")
				: !isUnshown(layer, renderer) ? layer.getNotes(renderer)
				: Collections.emptyList());
	}

	/** The words for each layer, which is named by its place in the file. */
	private List<String> describe(final BiFunction<PkbLayer, PkbRenderer, List<String>> describer) {
		final List<String> lines = new ArrayList<>();
		for (int i = 0; i < this.layers.size(); i++) {
			final PkbLayer layer = this.layers.get(i);
			final Set<String> words = new LinkedHashSet<>();
			for (final PkbRenderer renderer : layer.getRenderers()) {
				words.addAll(describer.apply(layer, renderer));
			}
			if (!words.isEmpty()) {
				lines.add("layer " + i + ": " + String.join(", ", words));
			}
		}
		return lines;
	}
}
