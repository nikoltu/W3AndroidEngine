package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;

import com.etheller.warsmash.viewer5.handlers.mdx.HeadShape;
import com.etheller.warsmash.viewer5.handlers.mdx.HeadTurn;
import com.etheller.warsmash.viewer5.handlers.mdx.ParticleLook;
import com.etheller.warsmash.viewer5.handlers.mdx.ParticleWays;

/** One layer of an effect: what the file declares for it and what {@link PkbAnalysis} found out by running it. */
public final class PkbLayer {
	private static final int INIT = 0;
	private static final int PHYSICS = 3;
	private static final int FIXED_STEP = 4;
	private static final int VARYING = 5;
	private static final int COLOR_LANES = 4;
	/** Of the largest value, for a look that is still told. */
	private static final float LARGEST_ERROR = 0.25f;
	private static final int MOST_ENDLESS = 1000;
	/** Endless particles are all made at once: so far apart they may be born, and so late it counts as the start. */
	static final float LATEST_START = 0.1f;

	private final List<PkbRenderer> renderers = new ArrayList<>();
	/** In the order of the file. */
	private final Map<String, PkbCurve> curves = new LinkedHashMap<>();
	private final Map<String, PkbShape> shapes = new HashMap<>();
	private final Map<String, float[]> eventStreams = new HashMap<>();
	private final Map<String, List<String>> payloadNames = new HashMap<>();
	private final List<String> rootPayloadNames;
	private final Map<String, PkbValue> attributes = new HashMap<>();

	/** Null for a program that is absent or cannot be decoded. */
	final PkbProgram initProgram;
	final PkbProgram physicsProgram;
	final PkbProgram fixedStepProgram;
	final PkbProgram varyingProgram;

	/** The parts of the varying program that tell the look and the way; null until they are needed. */
	private PkbLookProgram lookProgram;
	private PkbProgram wayProgram;
	private PkbWayFinder.Programs wayPrograms;
	/** The parts of the parent's programs that tell what it sends. */
	private PkbProgram[] parentPrograms;
	/** How many parents are born with the effect; 0 when they come at any time or that is not known. */
	int parentsOnTime;
	/** Where the particles go; null when they fly as the velocity and the acceleration tell. */
	ParticleWays ways;
	/** Whether the particles go with the model when it moves on. */
	boolean followsModel;
	/** Those that tell the points of its ribbons. */
	private PkbStrandFinder.Programs strandPrograms;

	PkbLayer parent;
	String parentEvent;
	/** Whether it is started when the effect begins, itself or through its parents. */
	boolean isStarted = true;
	/** Whether the file has the effect itself start the layer. */
	boolean isEntry;
	/** Whether none of its programs starts particles of its own. */
	boolean emitsNothing;
	/** Whether the wind that its programs ask for is taken to rest. */
	private boolean calm;
	/** Whether its programs or those that start it ask for a wind. */
	boolean asksForWind;
	/** What the parent sends with that event; null when that is not known. */
	PkbPayload received;

	/** The externals by name: the attributes first, then what the init and the fixed-step program left in them. */
	final Map<String, PkbValue> state = new HashMap<>();
	float lifetime = Float.NaN;
	float rate = Float.NaN;
	/** In place of the rate: the particles that the parent's event starts at known times; null when not known. */
	List<PkbBurst> bursts;
	private boolean bornOfParents;
	/** Whether there are more and more of its parents, so that a number was set to it. */
	boolean isBounded;
	/** Whether it has no more than a chance to be born, and is drawn always. */
	private boolean isByChance;
	/** What the renderers may take from the programs. */
	final PkbInput axis0 = new PkbInput();
	final PkbInput axis1 = new PkbInput();
	final PkbInput rotation = new PkbInput();
	final PkbInput size = new PkbInput();
	final PkbInput color = new PkbInput();
	private Look look;
	/** What {@link #whyNothing} found, empty for null; null until it is asked for, which is after the analysis. */
	private String nothingFound;
	/** What came up in the reading of its programs, for which it is not drawn; null when nothing did. */
	RuntimeException failure;
	/** Whether the first axis points where each particle flies. */
	boolean axisFollowsWay;
	/** Whether that of some particle does not. */
	private boolean hasOtherAxis;
	/** For {@link PkbEffect#whyUnfit()} only: why the three are not known. */
	String lifetimeTrouble = "";
	String rateTrouble = "";
	String birthTrouble = "";
	/** The layer whose parent's programs tell more about it; null when none do. */
	PkbLayer birthTroubleOf;
	float[] velocity;
	float[] acceleration;
	/** Whether they have a place that is not known; without one they rest. */
	boolean isWayUnknown;
	/** Whether its programs look for the ground, and got told that there is none. */
	boolean missesGround;
	/** Whether its parent starts it only on the way to a target of the effect, which is not known. */
	boolean waitsForTarget;
	/** Whether the bursts count from the stop of the effect, not from its start. */
	boolean bornAfterStop;
	/** Whether the rate and the amounts of the bursts are for each unit of the way that the effect covers. */
	boolean bornAlongWay;
	/** How an endless particle comes and goes with the effect; null when it stays as it is born. */
	PkbStanding standing;

	/** What its ribbons are made of; null when there are none or it is not known. */
	PkbStrands strands;
	/** Why not, for {@link PkbEffect#whyUnfit()} only. */
	String strandTrouble = "";
	PkbLayer strandTroubleOf;
	/** The external that is not known. */
	String strandUnknown;
	/** Whether the points of the ribbons have their place in the texture. */
	boolean hasTexturePlaces;
	/** When the parents are born whose particles make one ribbon each. */
	List<PkbBurst> parentBirths;
	boolean parentsAfterStop;
	boolean parentsAlongWay;
	/** How many parents differ in the ribbons that are drawn. */
	private int strandParents = PkbFunctions.PARTICLES;

	PkbLayer(final PkbObject data) {
		for (final PkbObject renderer : data.getLinks("Renderers")) {
			if (renderer != null) {
				this.renderers.add(new PkbRenderer(renderer));
			}
		}
		for (final PkbObject sampler : data.getLinks("Samplers")) {
			if (sampler != null) {
				readSampler(sampler.getString("SamplerName", ""), sampler.getLink("Sampler"));
			}
		}
		for (final PkbObject attribute : data.getLinks("Attribs")) {
			if (attribute != null) {
				this.attributes.put(attribute.getString("AttrName", ""),
						PkbValue.ofFloats(attribute.getFloats("AttrDefaultValueF4", new float[4])));
			}
		}
		putAttributes();
		this.rootPayloadNames = payloadNames(data.getLink("RootEvent"));
		for (final PkbObject event : data.getLinks("Events")) {
			if (event != null) {
				this.payloadNames.put(event.getString("EventName", ""), payloadNames(event));
			}
		}
		final List<PkbObject> fixed = data.getLinks("BlobCache_IR_TimeFixed");
		this.initProgram = program(withIdentifier(fixed, INIT));
		this.physicsProgram = program(withIdentifier(fixed, PHYSICS));
		this.fixedStepProgram = program(withIdentifier(fixed, FIXED_STEP));
		final PkbObject varying = data.getLink("BlobCache_IR_TimeVarying");
		this.varyingProgram = program(varying != null ? varying : withIdentifier(fixed, VARYING));
	}

	/** In place of a layer that cannot be read. */
	private PkbLayer() {
		this.rootPayloadNames = payloadNames(null);
		this.initProgram = null;
		this.physicsProgram = null;
		this.fixedStepProgram = null;
		this.varyingProgram = null;
	}

	/** The layer of a file, which is only not drawn when something in it is not what it should be. */
	static PkbLayer of(final PkbObject data) {
		try {
			return new PkbLayer(data);
		}
		catch (final RuntimeException e) {
			final PkbLayer layer = new PkbLayer();
			layer.fail(e);
			return layer;
		}
	}

	/** The same layer before it was analysed, but for the moments of its look, without its parent. */
	PkbLayer(final PkbLayer other) {
		this.renderers.addAll(other.renderers);
		this.curves.putAll(other.curves);
		this.shapes.putAll(other.shapes);
		this.eventStreams.putAll(other.eventStreams);
		this.payloadNames.putAll(other.payloadNames);
		this.rootPayloadNames = other.rootPayloadNames;
		this.attributes.putAll(other.attributes);
		putAttributes();
		this.initProgram = other.initProgram;
		this.physicsProgram = other.physicsProgram;
		this.fixedStepProgram = other.fixedStepProgram;
		this.varyingProgram = other.varyingProgram;
		this.lookProgram = other.lookProgram;
		this.wayProgram = other.wayProgram;
		this.wayPrograms = other.wayPrograms;
		this.parentPrograms = other.parentPrograms;
		this.parentsOnTime = other.parentsOnTime;
		this.strandPrograms = other.strandPrograms;
		this.strandParents = other.strandParents;
		this.standing = other.standing;
		this.calm = other.calm;
		this.size.takeTimes(other.size);
		this.color.takeTimes(other.color);
	}

	void setCalm() {
		this.calm = true;
	}

	PkbLookProgram getLookProgram() {
		if (this.lookProgram == null) {
			this.lookProgram = new PkbLookProgram(this.varyingProgram, this.state.keySet(), PkbLookProgram.Input.SIZE,
					PkbLookProgram.Input.COLOR, PkbLookProgram.Input.AXIS, PkbLookProgram.Input.NORMAL_AXIS,
					PkbLookProgram.Input.ROTATION);
		}
		return this.lookProgram;
	}

	/** Null without a varying program. */
	PkbProgram getWayProgram() {
		if ((this.wayProgram == null) && (this.varyingProgram != null)) {
			this.wayProgram = this.varyingProgram.only(PkbAnalysis::isPosition, false);
		}
		return this.wayProgram;
	}

	PkbProgram[] getParentPrograms() {
		if (this.parentPrograms == null) {
			this.parentPrograms = PkbAnalysis.programsOf(this.parent, name -> false, false, this.parentEvent);
		}
		return this.parentPrograms;
	}

	PkbWayFinder.Programs getWayPrograms() {
		if (this.wayPrograms == null) {
			this.wayPrograms = new PkbWayFinder.Programs(this);
		}
		return this.wayPrograms;
	}

	PkbStrandFinder.Programs getStrandPrograms() {
		if (this.strandPrograms == null) {
			this.strandPrograms = new PkbStrandFinder.Programs(this);
		}
		return this.strandPrograms;
	}

	/** What a particle has before its programs run. */
	Map<String, PkbValue> newState() {
		final Map<String, PkbValue> born = new HashMap<>();
		for (final Map.Entry<String, PkbValue> attribute : this.attributes.entrySet()) {
			born.put(attribute.getKey(), new PkbValue().set(attribute.getValue()));
		}
		return born;
	}

	boolean hasRibbon() {
		for (final PkbRenderer renderer : this.renderers) {
			if (renderer.rendererClass == PkbRenderer.RIBBON) {
				return true;
			}
		}
		return false;
	}

	void setParentBirths(final List<PkbBurst> births, final boolean afterStop, final boolean alongWay) {
		this.parentBirths = births;
		this.parentsAfterStop = afterStop;
		this.parentsAlongWay = alongWay;
		if (this.parent.isEndless()) {
			// those are there but once
			float count = 0;
			for (final PkbBurst birth : births) {
				count += birth.amount;
			}
			this.strandParents = (int) Math.min(Math.ceil(count), PkbFunctions.PARTICLES);
		}
	}

	boolean hasStrandOf(final int parent) {
		return parent < this.strandParents;
	}

	private void putAttributes() {
		for (final Map.Entry<String, PkbValue> attribute : this.attributes.entrySet()) {
			this.state.put(attribute.getKey(), new PkbValue().set(attribute.getValue()));
		}
	}

	private void readSampler(final String name, final PkbObject data) {
		if (data == null) {
			return;
		}
		switch (data.className()) {
		case "CParticleNodeSamplerData_Curve": {
			final float[] times = data.getFloats("Times", new float[0]);
			final PkbCurve curve = PkbCurve.of(times, data.getFloats("FloatValues", new float[0]),
					data.getFloats("FloatTangents", null), data.getInt("ValueType", 0));
			if (curve != null) {
				this.curves.put(name, curve);
			}
			break;
		}
		case "CParticleNodeSamplerData_EventStream":
			this.eventStreams.put(name, data.getFloats("Times", new float[0]));
			break;
		case PkbShape.CLASS_NAME:
			this.shapes.put(name, new PkbShape(data));
			break;
		default:
			break;
		}
	}

	/** The names at their places in the event's payload. */
	private static List<String> payloadNames(final PkbObject event) {
		if (event == null) {
			return Collections.emptyList();
		}
		final List<String> names = new ArrayList<>();
		for (final PkbObject payload : event.getLinks("EventPayload")) {
			names.add(payload == null ? "" : payload.getString("PayloadName", ""));
		}
		return names;
	}

	private static PkbObject withIdentifier(final List<PkbObject> blobs, final int identifier) {
		for (final PkbObject blob : blobs) {
			if ((blob != null) && (blob.getInt("Identifier", 0) == identifier)) {
				return blob;
			}
		}
		return null;
	}

	private static PkbProgram program(final PkbObject data) {
		final ByteBuffer view = data == null ? null : data.getBlob("Blob");
		if (view == null) {
			return null;
		}
		final byte[] blob = new byte[view.remaining()];
		view.get(blob);
		final List<PkbProgram.External> externals = new ArrayList<>();
		for (final PkbObject external : data.getLinks("Externals")) {
			externals.add(external == null ? new PkbProgram.External("", "")
					: new PkbProgram.External(external.getString("NameGUID", ""), external.getString("TypeName", "")));
		}
		final List<PkbProgram.Call> calls = new ArrayList<>();
		for (final PkbObject call : data.getLinks("ExternalCalls")) {
			calls.add(call == null ? new PkbProgram.Call("", PkbProgram.Call.NO_SLOT) : new PkbProgram.Call(
					call.getString("SymbolName", ""), call.getInt("SymbolSlot", PkbProgram.Call.NO_SLOT)));
		}
		return PkbProgram.decode(blob, externals, calls);
	}

	/** The functions the layer's programs call, with all that the layer declares for them. */
	PkbFunctions newFunctions() {
		final PkbFunctions functions = new PkbFunctions();
		for (final Map.Entry<String, PkbCurve> curve : this.curves.entrySet()) {
			functions.putCurve(curve.getKey(), curve.getValue());
		}
		for (final Map.Entry<String, PkbShape> shape : this.shapes.entrySet()) {
			functions.putShape(shape.getKey(), shape.getValue());
		}
		for (final Map.Entry<String, float[]> stream : this.eventStreams.entrySet()) {
			functions.putEventStream(stream.getKey(), stream.getValue());
		}
		for (final Map.Entry<String, List<String>> event : this.payloadNames.entrySet()) {
			functions.putPayloadNames(event.getKey(), event.getValue());
		}
		functions.setRootPayloadNames(this.rootPayloadNames);
		if (this.calm) {
			functions.setCalm();
		}
		return functions;
	}

	/** What the file sets an attribute to; null when there is none of that name. */
	PkbValue getAttribute(final String name) {
		return this.attributes.get(name);
	}

	String getPayloadName(final String event, final int index) {
		return name(this.payloadNames.getOrDefault(event, Collections.emptyList()), index);
	}

	String getRootPayloadName(final int index) {
		return name(this.rootPayloadNames, index);
	}

	private static String name(final List<String> names, final int index) {
		return (index >= 0) && (index < names.size()) ? names.get(index) : null;
	}

	/** The curve the color of the particles follows over their life, or null. */
	PkbCurve getColor() {
		return firstCurve(COLOR_LANES);
	}

	/** The curve their size follows, or null. */
	PkbCurve getSize() {
		return firstCurve(1);
	}

	/** The first curve of the file with so many numbers per key, or null. */
	private PkbCurve firstCurve(final int componentCount) {
		for (final PkbCurve curve : this.curves.values()) {
			if (curve.getComponentCount() == componentCount) {
				return curve;
			}
		}
		return null;
	}

	/** The size and the color over life, from what the renderer is given or else from the curves. */
	static final class Look {
		private final boolean isOfCurves;
		private final boolean ownSize;
		private final boolean ownColor;
		private final PkbTable size;
		private final PkbTable color;
		private final PkbTable alpha;
		/** For each particle that was looked at, where they differ in more than how bright and opaque they are. */
		private final PkbTable[] colors;
		private final PkbTable[] alphas;
		final PkbKeys keys;
		final ParticleLook drawn;

		private Look(final PkbLayer layer) {
			final PkbCurve sizeCurve = layer.getSize();
			final PkbCurve colorCurve = layer.getColor();
			final boolean onlyStart = layer.isEndless();
			final boolean ownSize = isUsed(layer.size, "Size", sizeCurve);
			final boolean ownColor = isUsed(layer.color, "Color", colorCurve);
			this.size = ownSize ? PkbTable.of(layer.size, 0, 2)
					: sizeCurve != null ? PkbTable.of(sizeCurve, 0, 2, onlyStart)
							: PkbTable.constant(layer.getPlainSize(), 2);
			this.color = ownColor ? PkbTable.of(layer.color, 0, 3)
					: colorCurve != null ? PkbTable.of(colorCurve, 0, 3, onlyStart) : PkbTable.constant(1, 3);
			this.alpha = ownColor ? PkbTable.of(layer.color, 3, 1)
					: colorCurve != null ? PkbTable.of(colorCurve, 3, 1, onlyStart) : PkbTable.constant(1, 1);
			this.ownSize = ownSize;
			this.ownColor = ownColor;
			final boolean differ = ownColor && layer.color.isOfSeveral()
					&& (Math.max(this.color.error, this.alpha.error) > LARGEST_ERROR);
			this.colors = differ ? PkbTable.ofEach(layer.color, 0, 3) : null;
			this.alphas = differ ? PkbTable.ofEach(layer.color, 3, 1) : null;
			this.isOfCurves = !ownSize && !ownColor;
			this.keys = this.size.differsByParticle() || this.color.differsByParticle() || this.alpha.differsByParticle()
					|| (this.colors != null) || !isSquare() ? PkbKeys.NONE : this.isOfCurves ? PkbKeys.of(colorCurve, sizeCurve)
					: PkbKeys.of(this.size, this.color, this.alpha);
			this.drawn = new ParticleLook(this.size.course, this.color.course, this.alpha.course,
					ownSize && layer.size.flickers(), ownColor && layer.color.flickers(),
					layer.standing == null ? 0 : layer.standing.getStartSeconds(),
					layer.standing == null ? 0 : layer.standing.getStopSeconds(),
					differ ? PkbTable.courses(this.colors) : null, differ ? PkbTable.courses(this.alphas) : null);
		}

		private static boolean isUsed(final PkbInput input, final String name, final PkbCurve curve) {
			return input.isGiven() && !input.isUnknown() && (input.isOfRenderer(name) || (curve == null));
		}

		/** Whether the engine's plain particles show it, which cost the least. */
		boolean isPlain() {
			return this.keys.followed && !this.drawn.isOfEffect();
		}

		private boolean isSquare() {
			for (int i = 0; i < this.size.course.getMomentCount(); i++) {
				final float age = this.size.course.getTime(i);
				if (this.size.course.at(age, 0) != this.size.course.at(age, 1)) {
					return false;
				}
			}
			return true;
		}

		private void addTroubles(final List<String> troubles) {
			if (!isPlain()) {
				addTrouble(this.size, "size", troubles);
				addTrouble(this.colors != null ? this.colors[0] : this.color, "color", troubles);
				addTrouble(this.alphas != null ? this.alphas[0] : this.alpha, "alpha", troubles);
			}
		}

		private static void addTrouble(final PkbTable table, final String name, final List<String> troubles) {
			if (table.error > LARGEST_ERROR) {
				troubles.add(table.describe(name));
			}
		}

		private void addNotes(final List<String> notes) {
			addNote(this.size, "size", notes);
			if (this.colors != null) {
				notes.add("each particle with the color of one of " + this.colors.length);
				return;
			}
			addNote(this.color, "color", notes);
			addNote(this.alpha, "alpha", notes);
		}

		private static void addNote(final PkbTable table, final String name, final List<String> notes) {
			if (table.differsByParticle()) {
				notes.add(table.describe(name));
			}
		}
	}

	Look getLook() {
		if (this.look == null) {
			this.look = new Look(this);
		}
		return this.look;
	}

	/** Writes red, green, blue and alpha as the plain particles have them. */
	void readColor(final float age, final float[] out) {
		final PkbCurve curve = getColor();
		if (getLook().isOfCurves && (curve != null)) {
			final PkbValue value = new PkbValue().reset(PkbValue.FLOAT4);
			curve.sample(age, value);
			for (int lane = 0; lane < COLOR_LANES; lane++) {
				out[lane] = value.getFloat(lane);
			}
			return;
		}
		for (int lane = 0; lane < 3; lane++) {
			out[lane] = this.look.drawn.getColor().at(age, lane);
		}
		out[3] = this.look.drawn.getAlpha().at(age, 0);
	}

	float readSize(final float age) {
		final PkbCurve curve = getSize();
		if (getLook().isOfCurves && (curve != null)) {
			final PkbValue value = new PkbValue().reset(PkbValue.FLOAT);
			curve.sample(age, value);
			return value.getFloat(0);
		}
		return this.look.drawn.getSize().at(age, 0);
	}

	/** Whether the engine's own billboard particles can show what a renderer of the layer draws. */
	boolean isShown(final PkbRenderer renderer) {
		return getTroubles(renderer).isEmpty();
	}

	/** Whether nothing that the programs do could have the renderer shown. */
	boolean isNeverShown(final PkbRenderer renderer) {
		return !getTroublesOfKind(renderer, false).isEmpty();
	}

	/**
	 * What keeps the engine's particles from showing the renderer whatever the programs do.
	 *
	 * @param explained whether to tell what the file says of it, where that is not plain
	 */
	List<String> getTroublesOfKind(final PkbRenderer renderer, final boolean explained) {
		if (renderer.rendererClass == PkbRenderer.RIBBON) {
			final String trouble = getRibbonTrouble(renderer);
			return trouble == null ? Collections.emptyList()
					: Collections.singletonList("ribbon " + trouble
							+ (explained ? " (" + renderer.getTold() + "; " + tellExternals() + ")" : ""));
		}
		if (renderer.rendererClass != PkbRenderer.BILLBOARD) {
			return Collections.singletonList(renderer.rendererClass == PkbRenderer.MESH ? "mesh"
							: renderer.rendererClass == PkbRenderer.LIGHT ? "light"
									: "renderer class " + renderer.rendererClass);
		}
		final List<String> troubles = new ArrayList<>();
		if ((renderer.billboardMode < PkbRenderer.FACES_SCREEN) || (renderer.billboardMode > PkbRenderer.PLANE)) {
			troubles.add("billboard mode " + renderer.billboardMode);
		}
		if ((renderer.blend != PkbRenderer.BLEND_ADD) && (renderer.blend != PkbRenderer.BLEND_NO_ALPHA_ADD)
				&& (renderer.blend != PkbRenderer.BLEND_BLEND) && (renderer.blend != PkbRenderer.BLEND_BLEND_ADD)
				&& (renderer.blend != PkbRenderer.BLEND_ALPHA_KEY)) {
			troubles.add("blend " + renderer.blend
					+ (explained && (renderer.blend == PkbRenderer.BLEND_NONE) ? " (" + renderer.getTold() + ")" : ""));
		}
		return troubles;
	}

	/** What the file has a ribbon be that the bands of the engine cannot; null when there is nothing. */
	private static String getRibbonTrouble(final PkbRenderer renderer) {
		if ((renderer.blend != PkbRenderer.BLEND_ADD) && (renderer.blend != PkbRenderer.BLEND_NO_ALPHA_ADD)
				&& (renderer.blend != PkbRenderer.BLEND_BLEND) && (renderer.blend != PkbRenderer.BLEND_ALPHA_KEY)) {
			return "of blend " + renderer.blend;
		}
		if ((renderer.billboardMode < PkbRenderer.FACES_SCREEN)
				|| (renderer.billboardMode > PkbRenderer.RIBBON_ACROSS_AXIS)) {
			return "of mode " + renderer.billboardMode;
		}
		return null;
	}

	/** What keeps the points of the ribbons from being known. */
	private void addStrandTroubles(final PkbRenderer renderer, final boolean explained, final List<String> troubles) {
		if (!isMortal()) {
			troubles.add("ribbon of points " + (isEndless() ? "that never die"
					: Float.isNaN(this.lifetime) ? "whose lifetime is unknown (" + this.lifetimeTrouble + ")"
							: "with lifetime " + this.lifetime));
		}
		else if (this.strands == null) {
			troubles.add("ribbon of " + this.strandTrouble + (!explained ? ""
					: this.strandUnknown != null ? " (" + new PkbSources(this).ofExternal(this.strandUnknown) + ")"
							: this.strandTroubleOf != null ? " (" + this.strandTroubleOf.whenStarted() + ")" : ""));
		}
		else {
			if (renderer.ownTexture && !this.hasTexturePlaces) {
				troubles.add("ribbon without places in the texture");
			}
			getLook().addTroubles(troubles);
		}
	}

	/** The names of what a particle has while it lives, among them what its renderers draw with. */
	private String tellExternals() {
		if (this.varyingProgram == null) {
			return "no program through the life";
		}
		final Set<String> names = new TreeSet<>();
		for (final PkbProgram.External external : this.varyingProgram.externals) {
			names.add(external.name);
		}
		return "a particle has " + String.join(" ", names);
	}

	/** What keeps them from it, a few words each. */
	List<String> getTroubles(final PkbRenderer renderer) {
		return getTroubles(renderer, false);
	}

	/** @param explained whether to tell what in the file makes it so, where that is not plain */
	List<String> getTroubles(final PkbRenderer renderer, final boolean explained) {
		final List<String> troubles = new ArrayList<>(getTroublesOfKind(renderer, explained));
		if (renderer.rendererClass != PkbRenderer.BILLBOARD) {
			if ((renderer.rendererClass == PkbRenderer.RIBBON) && troubles.isEmpty() && (whyNothing() == null)) {
				addStrandTroubles(renderer, explained, troubles);
			}
			return troubles;
		}
		if (whyNothing() != null) {
			return troubles;
		}
		final String shapeTrouble = getShapeTrouble(renderer);
		if (shapeTrouble != null) {
			troubles.add(shapeTrouble + (explained ? whyUnknown(shapeTrouble) : ""));
		}
		if (isEndless()) {
			if (!isEverVisible()) {
				troubles.add("endless and born invisible" + (explained ? whyInvisible() : ""));
			}
			if (this.bornAfterStop || this.bornAlongWay) {
				troubles.add(this.bornAlongWay ? "endless and born along the way" : "endless and born when the effect stops");
			}
			else if (this.getEndlessCount() == 0) {
				troubles.add(this.bursts != null ? "endless and born late" : getRateTrouble(explained));
			}
			return troubles;
		}
		getLook().addTroubles(troubles);
		if (!isMortal()) {
			troubles.add(Float.isNaN(this.lifetime) ? "lifetime unknown (" + this.lifetimeTrouble + ")"
					: "lifetime " + this.lifetime + (explained
							? " (" + new PkbSources(this).ofExternal(PkbAnalysis.INVERSE_LIFETIME) + ")" : ""));
		}
		if (!isFinitePositive(this.rate) && (this.bursts == null)) {
			troubles.add(getRateTrouble(explained));
		}
		return troubles;
	}

	private String whyUnknown(final String shapeTrouble) {
		final PkbInput axis = shapeTrouble.equals("first axis unknown") ? this.axis0
				: shapeTrouble.equals("second axis unknown") ? this.axis1 : null;
		return axis == null ? "" : " (" + new PkbSources(this).ofExternal(axis.getName()) + ")";
	}

	/** What the alpha or the size that is not above zero depends on. */
	private String whyInvisible() {
		final ParticleLook start = getLook().drawn;
		final PkbSources sources = new PkbSources(this);
		final StringBuilder text = new StringBuilder();
		if (!(start.getAlpha().at(0, 0) > 0)) {
			text.append("; alpha ").append(start.getAlpha().at(0, 0)).append(": ")
					.append(getLook().ownColor ? sources.ofExternal(this.color.getName(), 3) : "of a curve");
		}
		if (!(Math.max(start.getSize().at(0, 0), start.getSize().at(0, 1)) > 0)) {
			text.append("; size ").append(start.getSize().at(0, 0)).append(": ")
					.append(getLook().ownSize ? sources.ofExternal(this.size.getName(), 0)
							: getSize() != null ? "of a curve" : sources.ofExternal("Size", 0));
		}
		return " (" + text.substring(2) + ")";
	}

	private String getRateTrouble(final boolean explained) {
		final String birth = this.birthTrouble
				+ (explained && (this.birthTroubleOf != null) ? " (" + this.birthTroubleOf.whenStarted() + ")" : "");
		return Float.isNaN(this.rate) ? "rate unknown (" + this.rateTrouble + ", " + birth + ")"
				: this.rate == 0 ? "rate 0, " + birth : "rate " + this.rate;
	}

	/** On what the parent's programs have it depend that they start the layer. */
	private String whenStarted() {
		final PkbSources sources = new PkbSources(this.parent);
		final String count = sources.ofEvent(this.parentEvent);
		if (PkbAnalysis.isDeath(this.parentEvent) && !this.parent.isMortal()) {
			final String kill = sources.ofKill();
			return this.parent.tellLifetime() + (kill == null ? ", nothing kills it" : ", killed when " + kill);
		}
		return count == null ? "the parent has no program that starts it"
				: "started: " + count + "; " + this.parent.tellLifetime();
	}

	private String tellLifetime() {
		return "the parent lives " + (isEndless() ? "endlessly"
				: Float.isNaN(this.lifetime) ? "for an unknown time, " + this.lifetimeTrouble
						: "for " + this.lifetime);
	}

	/** What is drawn otherwise than the file says, or not at all, although the renderer counts as shown. */
	List<String> getNotes(final PkbRenderer renderer) {
		final List<String> notes = new ArrayList<>();
		if (whyNothing() != null) {
			notes.add(whyNothing());
			return notes;
		}
		if (this.rotation.isUnknown()) {
			notes.add("rotation unknown");
		}
		else if (this.rotation.isGiven() && !this.rotation.isRegularTurn()) {
			notes.add("rotation without its irregular turn");
		}
		if (this.size.isUnknown() || this.color.isUnknown()) {
			notes.add(this.size.isUnknown() ? "size unknown, taken from a curve" : "color unknown, taken from a curve");
		}
		getLook().addNotes(notes);
		if (this.size.flickers() || this.color.flickers()) {
			notes.add(!this.color.flickers() ? "size flickers" : this.size.flickers() ? "size and color flicker" : "color flickers");
		}
		if ((this.standing != null) && this.standing.goesOn) {
			notes.add("goes on changing with the effect");
		}
		if (this.isWayUnknown) {
			notes.add("does not fly, as its way is unknown");
		}
		if (this.isByChance) {
			notes.add("always there, where the file has it come by chance");
		}
		if (this.isBounded) {
			notes.add("no more than a set number, where the file has more and more");
		}
		if (this.calm) {
			notes.add("as if its wind was still");
		}
		if (this.missesGround) {
			notes.add("as if no ground was near");
		}
		if (this.bornAfterStop) {
			notes.add("born when the effect stops, for which the model needs a death sequence that ends it");
		}
		if (renderer.rendererClass == PkbRenderer.RIBBON) {
			addRibbonNotes(renderer, notes);
		}
		if (this.bornAlongWay) {
			notes.add("born only while the model moves, for each stretch of its way");
		}
		final int mode = renderer.billboardMode;
		if ((mode >= PkbRenderer.AXIAL) && (mode <= PkbRenderer.AXIAL_CAPSULE) && !this.axisFollowsWay
				&& this.axis0.isRandom() && !this.axis0.isSteady()) {
			notes.add("first axis at random without its turn over life");
		}
		if ((renderer.texture == null) || renderer.texture.isEmpty()) {
			notes.add("no texture");
		}
		return notes;
	}

	private void addRibbonNotes(final PkbRenderer renderer, final List<String> notes) {
		if (renderer.bendsTextureEvenly) {
			notes.add("ribbon whose texture does not bend evenly where its width changes");
		}
		if (renderer.transformsTexture) {
			notes.add("ribbon without the transform of its texture");
		}
		if (renderer.flipsV) {
			notes.add("ribbon whose texture is not turned round across it");
		}
		if (this.strands.isOfOneStart()) {
			notes.add("ribbon whose points start together, their order assumed to be that of their index");
		}
		if (this.strands.isMoving(0) && !this.strands.isOfOneStart() && (this.strands.parentLife > this.strands.seconds)) {
			notes.add("ribbon that begins anew after " + this.strands.seconds + " seconds");
		}
	}

	/** Whether it is known when its particles die. */
	boolean isMortal() {
		return isFinitePositive(this.lifetime);
	}

	/** Whether its particles live as long as the effect; they stay as they are born. */
	boolean isEndless() {
		return this.lifetime == Float.POSITIVE_INFINITY;
	}

	/** Takes over when the particles are born, which goes before the rate. */
	void setBirths(final List<PkbBurst> births, final boolean afterStop) {
		this.bornAfterStop = afterStop;
		this.bornOfParents = true;
		final float total = countAll(births);
		if (total < 1) {
			// the chance that there is one
			this.isByChance = true;
			setBirths(times(births, 1 / total), afterStop);
			return;
		}
		final PkbBurst first = births.get(0);
		if (!afterStop && (births.size() == 1) && Float.isInfinite(first.duration) && (first.time <= LATEST_START)) {
			this.rate = first.amount;
			return;
		}
		this.bursts = births;
	}

	/** Without end when there is a stream among them. */
	private static float countAll(final List<PkbBurst> births) {
		float total = 0;
		for (final PkbBurst birth : births) {
			total += birth.isStream() ? Float.POSITIVE_INFINITY : birth.amount;
		}
		return total;
	}

	private static List<PkbBurst> times(final List<PkbBurst> births, final float factor) {
		final List<PkbBurst> scaled = new ArrayList<>();
		for (final PkbBurst birth : births) {
			scaled.add(birth.times(factor));
		}
		return scaled;
	}

	/** The most particles whose births the parents tell that are alive together; how fast the model moves is not known. */
	float countBornOfParents() {
		// how many points a ribbon has is up to its emitter
		if (!this.bornOfParents || this.bornAlongWay || hasRibbon() || this.renderers.isEmpty()) {
			return 0;
		}
		if (isEndless()) {
			return getEndlessCount();
		}
		return !isMortal() ? 0
				: this.bursts == null ? this.rate * this.lifetime : PkbBurst.mostAlive(this.bursts, this.lifetime);
	}

	/** Has only a share of them born. */
	void thin(final float share) {
		if (!this.bornOfParents) {
			return;
		}
		if (this.bursts == null) {
			this.rate *= share;
			return;
		}
		this.bursts = times(this.bursts, share);
	}

	/** How many of them are made: as many as the layer emits in its first second; 0 when that is not known. */
	int getEndlessCount() {
		float count = 0;
		if (this.bursts == null) {
			count = isFinitePositive(this.rate) ? this.rate : 0;
		}
		else {
			final float latest = this.bursts.get(0).time + LATEST_START;
			for (final PkbBurst burst : this.bursts) {
				if (burst.time > latest) {
					return 0;
				}
				count += burst.isStream() ? burst.amount * Math.min(burst.duration, 1) : burst.amount;
			}
		}
		return (int) Math.min(Math.ceil(count), MOST_ENDLESS);
	}

	/** Seconds from the start of the effect until its endless particles are there. */
	float getEndlessDelay() {
		final float time = !isEndless() || (this.bursts == null) ? 0 : this.bursts.get(0).time;
		return time > LATEST_START ? time : 0;
	}

	/** Whether an endless particle is seen at birth, or later when it comes with the effect. */
	/** Why there is never anything to see of it although all is known; null when there is or may be. */
	String whyNothing() {
		if (this.nothingFound == null) {
			this.nothingFound = findNothing();
		}
		return this.nothingFound.isEmpty() ? null : this.nothingFound;
	}

	/** Has it not drawn, while the others of the effect are. */
	void fail(final RuntimeException why) {
		this.failure = why;
		this.nothingFound = null;
	}

	/** Whether it or what starts it only comes on the way to a target. */
	boolean isWithoutTarget() {
		if (hasRibbon()) {
			return (this.strands == null) && (this.strandTroubleOf != null) && this.strandTroubleOf.waitsForTarget;
		}
		return !isFinitePositive(this.rate) && (this.bursts == null) && (this.birthTroubleOf != null)
				&& this.birthTroubleOf.waitsForTarget;
	}

	private String findNothing() {
		if (this.failure != null) {
			return "not drawn, as reading it failed: " + this.failure;
		}
		if (isWithoutTarget()) {
			return "not drawn, as it comes on the way to a target, which is not known";
		}
		if ((this.lifetime == 0) && !isUpToTheGame(PkbAnalysis.INVERSE_LIFETIME::equals)) {
			return "never seen, as it lives for no time";
		}
		return isEndless() && !this.color.isUnknown() && !this.size.isUnknown() && !isEverVisible()
				&& !isUpToTheGame(getLookProgram()::isSizeOrColor) ? "never seen, as it stays invisible" : "";
	}

	/** Whether some externals hang on a setting, which the file only gives the usual value of, or on the parent. */
	private boolean isUpToTheGame(final Predicate<String> wanted) {
		final Set<String> read = new HashSet<>();
		boolean asksParent = false;
		for (final PkbProgram program : PkbAnalysis.programsOf(this, wanted, false, null)) {
			if (program != null) {
				program.addRead(read);
				asksParent |= program.asksForPayload();
			}
		}
		if (this.initProgram != null) {
			final PkbProgram init = this.initProgram.only(name -> read.contains(name) || wanted.test(name), false);
			init.addRead(read);
			asksParent |= init.asksForPayload();
		}
		for (final String name : this.attributes.keySet()) {
			asksParent |= read.contains(name) || wanted.test(name);
		}
		return asksParent;
	}

	private boolean isEverVisible() {
		final ParticleLook drawn = getLook().drawn;
		for (int i = 0; i <= (drawn.isOfEffect() ? PkbTable.STEPS : 0); i++) {
			final float age = i / (float) PkbTable.STEPS;
			if ((drawn.getAlpha().at(age, 0) > 0)
					&& (Math.max(drawn.getSize().at(age, 0), drawn.getSize().at(age, 1)) > 0)) {
				return true;
			}
		}
		return false;
	}

	/** The size of the particles when no curve tells it. */
	float getPlainSize() {
		PkbValue size = this.state.get("Size");
		if ((size == null) && (this.received != null)) {
			size = this.received.get("Size");
		}
		return (size == null) || size.isUnknown() ? 1 : size.getFloat(0);
	}

	void setWays(final PkbWayFinder.Plan plan) {
		this.followsModel = plan.follows();
		if (!plan.isEmpty() && !plan.isPlain(this.velocity, this.acceleration)) {
			this.ways = plan.toWays();
		}
	}

	/** Whether the engine's particles need more than a velocity and an acceleration to go where they should. */
	boolean needsWays() {
		return this.isStarted && !this.isWayUnknown && (this.lifetime > 0) && (whyNothing() == null) && this.renderers.stream()
				.anyMatch(renderer -> (renderer.rendererClass == PkbRenderer.BILLBOARD) && isShown(renderer));
	}

	/** Takes over in what another particle of the layer differs. */
	void compare(final PkbLayer other) {
		if ((this.failure != null) || (other.failure != null)) {
			fail(this.failure != null ? this.failure : other.failure);
			return;
		}
		if ((this.strands != null) && (other.strands != null)) {
			this.strands.addParent(other.strands);
		}
		this.look = null;
		this.nothingFound = null;
		this.axis0.compare(other.axis0);
		this.axis1.compare(other.axis1);
		this.rotation.compare(other.rotation);
		this.size.compare(other.size);
		this.color.compare(other.color);
		this.hasOtherAxis |= !isWayOf(other);
		// particles of the engine fly anywhere at an angle to the upward direction, so only that one is shared by all
		this.axisFollowsWay = !this.hasOtherAxis && isWayOf(this)
				&& (this.axis0.isRandom() || (Math.abs(this.velocity[2]) < (0.999f * PkbInput.length(this.velocity))));
	}

	private static boolean isWayOf(final PkbLayer layer) {
		return layer.axis0.isGiven() && !layer.axis0.isUnknown() && (layer.velocity != null)
				&& layer.axis0.isParallel(layer.velocity);
	}

	/** What keeps the particles from lying as the file says, or null when they can. */
	String getShapeTrouble(final PkbRenderer renderer) {
		switch (renderer.billboardMode) {
		case PkbRenderer.FACES_SCREEN:
		case PkbRenderer.FACES_VIEWER:
			return hasHalfAxes() ? first(trouble(this.axis0, "first"), trouble(this.axis1, "second")) : null;
		case PkbRenderer.AXIAL:
		case PkbRenderer.AXIAL_SPHEROID:
		case PkbRenderer.AXIAL_CAPSULE:
			return this.axisFollowsWay ? null : trouble(this.axis0, "first");
		case PkbRenderer.PLANE:
			// any vector across the one will do for the other when that is missing
			return !this.axis1.isGiven() ? first(trouble(this.axis0, "first"), length(this.axis0, "first"))
					: first(this.axis0.isUnknown() ? "first axis unknown" : null, trouble(this.axis1, "second"));
		default:
			return null;
		}
	}

	private static String first(final String... troubles) {
		for (final String trouble : troubles) {
			if (trouble != null) {
				return trouble;
			}
		}
		return null;
	}

	private static String length(final PkbInput axis, final String which) {
		return axis.isZero() ? which + " axis without length" : null;
	}

	/** Whether a renderer without trouble shows nothing: its heads are as high as an axis that has no length. */
	boolean isWithoutHeight(final PkbRenderer renderer) {
		final int mode = renderer.billboardMode;
		return ((mode == PkbRenderer.AXIAL) || (mode == PkbRenderer.AXIAL_SPHEROID)) ? hasNoLength(this.axis0)
				: (mode == PkbRenderer.PLANE) && hasNoLength(this.axis1);
	}

	private static boolean hasNoLength(final PkbInput axis) {
		return axis.isGiven() && !axis.isUnknown() && !axis.isRandom() && axis.isZero();
	}

	private static String trouble(final PkbInput axis, final String which) {
		return !axis.isGiven() ? which + " axis missing" : axis.isUnknown() ? which + " axis unknown" : null;
	}

	private boolean hasHalfAxes() {
		return this.axis0.isGiven() && this.axis1.isGiven() && !(this.axis0.isZero() && this.axis1.isZero());
	}

	/** How the particles of a renderer without trouble lie; null when they simply face the screen. */
	HeadShape getShape(final PkbRenderer renderer) {
		final HeadTurn turn = this.rotation.toTurn();
		final int mode = renderer.billboardMode;
		if ((mode == PkbRenderer.FACES_SCREEN) || (mode == PkbRenderer.FACES_VIEWER)) {
			if (hasHalfAxes()) {
				return ofTwoAxes(HeadShape.Kind.HALF_AXES, null);
			}
		}
		else {
			if (mode == PkbRenderer.PLANE) {
				return ofTwoAxes(HeadShape.Kind.PLANE, turn);
			}
			final HeadShape.Kind kind = mode == PkbRenderer.AXIAL ? HeadShape.Kind.AXIAL
					: mode == PkbRenderer.AXIAL_CAPSULE ? HeadShape.Kind.CAPSULE : HeadShape.Kind.SPHEROID;
			return this.axisFollowsWay ? HeadShape.alongWay(kind, this.axis0.lengths(this.velocity))
					: this.axis0.isRandom() ? HeadShape.scattered(kind, this.axis0.toSpread())
							: HeadShape.of(kind, this.axis0.vectors(), null, null);
		}
		return turn == null ? null : HeadShape.turned(turn);
	}

	private HeadShape ofTwoAxes(final HeadShape.Kind kind, final HeadTurn turn) {
		final float[][][] first = this.axis0.vectorsWith(this.axis1.isGiven() ? this.axis1 : this.axis0);
		final float[][][] second = this.axis1.isGiven() ? this.axis1.vectorsWith(this.axis0) : this.axis0.vectorsAcross();
		return this.axis0.isRandom() || (this.axis1.isGiven() && this.axis1.isRandom())
				? HeadShape.chosen(kind, first, second, turn)
				: HeadShape.of(kind, first[0], second[0], turn);
	}

	private static boolean isFinitePositive(final float value) {
		return (value > 0) && !Float.isInfinite(value);
	}

	public List<PkbRenderer> getRenderers() {
		return Collections.unmodifiableList(this.renderers);
	}

	/** The layer whose event starts the particles of this one, or null. */
	public PkbLayer getParent() {
		return this.parent;
	}

	/** The name of the parent's event, or null without a parent. */
	public String getParentEvent() {
		return this.parentEvent;
	}

	/** Seconds a particle lives: infinite when it never dies, NaN when that is not known. */
	public float getLifetime() {
		return this.lifetime;
	}

	/**
	 * What the layer emits per second, or, for a layer that draws and emits nothing itself, what its parent does. NaN
	 * when there is no such rate or it is not known.
	 */
	public float getRate() {
		return this.rate;
	}

	/** How a new particle moves, three numbers; null when that is not known. */
	public float[] getVelocity() {
		return this.velocity == null ? null : this.velocity.clone();
	}

	/** Three numbers; null when that is not known. */
	public float[] getAcceleration() {
		return this.acceleration == null ? null : this.acceleration.clone();
	}
}
