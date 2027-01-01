package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The functions that the programs of one effect layer call, with what the layer declares for them and what the last run
 * emitted and sent. A function that is not here is not supported and ends the run.
 */
public final class PkbFunctions implements PkbCalls {
	/** So many are looked at to see in what particles differ; a power of two. */
	static final int PARTICLES = 8;
	private static final int RANDOM_START = 0x12345678;
	private static final float SHORTEST_INTERVAL = 1e-12f;
	private static final float VIEWER_HEIGHT = 1000;
	private static final String EXTRACT = "extractPayloadElement";
	/** What tells a particle how many were started before it. */
	private static final String COUNT_BEFORE = "EmittedCount";

	/** The bit in the last argument of a transform that has it turn. */
	private static final int TURNS = 2;

	private final Map<String, PkbCurve> curves = new HashMap<>();
	private final Map<String, PkbShape> shapes = new HashMap<>();
	private final Map<String, float[]> eventStreams = new HashMap<>();
	private final Map<String, List<String>> payloadNames = new HashMap<>();
	private List<String> rootPayloadNames = Collections.emptyList();
	private PkbPayload parentPayload;
	private boolean parentSucceeded;

	private PkbProgram program;
	private float dt;
	private float age;
	private boolean running = true;
	private float way;
	private float speed;
	/** About which axis of the world the effect is turned by half, or -1. */
	private int turnedAbout = -1;
	private boolean killed;
	private boolean missedGround;
	/** Whether the wind that some samplers have at each place is taken to rest. */
	private boolean calm;
	private boolean askedForWind;
	private int random;
	private int randomStart = RANDOM_START;
	private boolean drewRandom;
	/** Which of those that one event starts at once the programs run for, and how that one's random numbers differ. */
	private int index;
	private int indexRandom;
	private int lastKey;
	private int payloadCount;
	private final Map<Integer, Integer> countOfKey = new HashMap<>();
	private final List<PkbValue> elements = new ArrayList<>();
	private final Map<String, PkbPayload> pending = new HashMap<>();
	private Map<String, PkbPayload> sent = new HashMap<>();
	private List<PkbEmission> emissions = new ArrayList<>();

	/** Declares a curve sampler by the name of its external. */
	public void putCurve(final String name, final PkbCurve curve) {
		this.curves.put(name, curve);
	}

	/** Declares a shape sampler by the name of its external. */
	public void putShape(final String name, final PkbShape shape) {
		this.shapes.put(name, shape);
	}

	/**
	 * Has the programs draw the random numbers of another particle than usual. The generator multiplies by an odd
	 * number, so that at each draw the numbers of all the particles lie evenly apart.
	 */
	void setParticle(final int particle) {
		this.randomStart = RANDOM_START + (particle * (int) ((1L << 32) / PARTICLES));
	}

	/** Has the programs run for another one of those that an event starts at once, with the same random numbers. */
	void setIndex(final int index) {
		this.index = index;
		this.indexRandom = 0;
	}

	/** Like {@link #setIndex}, with random numbers of its own. */
	void setOneOfStart(final int index) {
		int mixed = index * 0x9E3779B9;
		mixed = (mixed ^ (mixed >>> 15)) * 0x85EBCA6B;
		this.index = index;
		this.indexRandom = mixed ^ (mixed >>> 13);
	}

	/** Whether any run asked for a random number. */
	boolean hasDrawnRandom() {
		return this.drewRandom;
	}

	/** Declares an event stream sampler by the name of its external. */
	public void putEventStream(final String name, final float[] times) {
		this.eventStreams.put(name, times);
	}

	/** Declares the names of what the layer sends with an event, by the name of the event's external. */
	public void putPayloadNames(final String event, final List<String> names) {
		this.payloadNames.put(event, names);
	}

	/** Declares the names of what the layer receives with the event that starts it. */
	public void setRootPayloadNames(final List<String> names) {
		this.rootPayloadNames = names;
	}

	/**
	 * Tells what the parent layer sent.
	 *
	 * @param payload   what came with the event that starts this layer; null when nothing did
	 * @param succeeded whether the parent's run succeeded, so that a value it did not send is zero and not unknown
	 */
	public void setParent(final PkbPayload payload, final boolean succeeded) {
		this.parentPayload = payload;
		this.parentSucceeded = succeeded;
	}

	/** What the last run emitted, in the order of the calls. */
	public List<PkbEmission> getEmissions() {
		return this.emissions;
	}

	/** What the last run sent with an event, for the children it starts; null when it did not send the event. */
	public PkbPayload getSent(final String event) {
		return this.sent.get(event);
	}

	/** Whether the effect has not been stopped yet, which it has not at first. */
	void setRunning(final boolean running) {
		this.running = running;
	}

	/** Has the effect be so far from where it started, along the first axis, and move so fast; it rests at first. */
	void setMoved(final float way, final float speed) {
		this.way = way;
		this.speed = speed;
	}

	/** Whether any run looked for the ground, of which there is none here. */
	boolean hasMissedGround() {
		return this.missedGround;
	}

	/** Has no wind blow, of which it is not known how it is at a place. */
	void setCalm() {
		this.calm = true;
	}

	/** Whether any run asked for the wind at a place. */
	boolean hasAskedForWind() {
		return this.askedForWind;
	}

	/** Whether the last run ended the particle's life. */
	boolean hasKilled() {
		return this.killed;
	}

	/** What the last run sent, by event. */
	Map<String, PkbPayload> getSent() {
		return this.sent;
	}

	@Override
	public void begin(final PkbProgram program, final float dt, final float age) {
		this.program = program;
		this.dt = dt;
		this.age = age;
		this.random = this.randomStart + this.indexRandom;
		this.killed = false;
		this.lastKey = 0;
		this.payloadCount = 0;
		this.countOfKey.clear();
		this.elements.clear();
		this.pending.clear();
		// children and callers may still hold the results of the run before
		if (!this.sent.isEmpty()) {
			this.sent = new HashMap<>();
		}
		if (!this.emissions.isEmpty()) {
			this.emissions = new ArrayList<>();
		}
	}

	@Override
	public boolean call(final String name, final int slot, final PkbValue[] args, final int argCount,
			final PkbValue result) {
		switch (name) {
		case "rand":
			return rand(args, argCount, result);
		case "vrand":
			return randomDirection(args, argCount, result);
		case "sample":
			return sample(slot, args, argCount, result);
		case "samplePosition": {
			final PkbShape shape = this.shapes.get(this.program.getExternalName(slot));
			final PkbValue coordinates = valueArgument(args, argCount, 0);
			if ((shape != null) && (coordinates != null) && (coordinates.getLaneCount() >= 3)) {
				// see projectPCoords
				return copy(coordinates, result);
			}
			return (shape != null) && shape.samplePosition(this, result);
		}
		case "samplePCoords": {
			final PkbShape shape = this.shapes.get(this.program.getExternalName(slot));
			return (shape != null) && (result.getLaneCount() >= 3) && shape.samplePosition(this, result);
		}
		case "projectPCoords": {
			// only calls for the same shape can do something with coordinates, so the place itself stands for them
			final PkbShape shape = this.shapes.get(this.program.getExternalName(slot));
			final PkbValue place = valueArgument(args, argCount, 0);
			return (shape != null) && (place != null) && (place.getLaneCount() >= 3) && (result.getLaneCount() >= 3)
					&& shape.findNearest(place, result);
		}
		case "sampleNormal": {
			final PkbShape shape = this.shapes.get(this.program.getExternalName(slot));
			final PkbValue coordinates = valueArgument(args, argCount, 0);
			return (shape != null) && (coordinates != null) && (coordinates.getLaneCount() >= 3)
					&& shape.findNormal(coordinates, result);
		}
		case "generate":
			return generate(slot, args, argCount, result);
		case "trigger":
			return trigger(args, argCount, result);
		case "initPayload":
			return initPayload(slot, args, argCount);
		case "kick":
			return kick(slot);
		case "allocatePayload":
			result.setBits(0, this.payloadCount++);
			return true;
		case "buildPayloadElement":
			return buildPayloadElement(args, argCount, result);
		case "appendPayload":
			return appendPayload(slot, args, argCount, result);
		case "duration":
			return number(1.0e6f, result);
		case "effect.age":
			return number(this.age, result);
		case "effect.isRunning":
			for (int i = 0; i < result.getLaneCount(); i++) {
				result.setBits(i, this.running ? PkbValue.TRUE : 0);
			}
			return true;
		case "effect.isRenderingEnabled":
			for (int i = 0; i < result.getLaneCount(); i++) {
				result.setBits(i, PkbValue.TRUE);
			}
			return true;
		case "effect.position":
			return vector(this.way, 0, 0, result);
		case "effect.velocity":
			return vector(this.speed, 0, 0, result);
		case "view.position":
			// where that is does not matter, but a viewer in the middle of the effect has no direction
			return vector(0, 0, this.speed == 0 ? 0 : VIEWER_HEIGHT, result);
		case "effect.isTeleporting":
		case "_pksi_War3.HasTeleported_SI":
		case "view.direction":
			return true;
		case "scene.intersect":
			if ((result.getLaneCount() != 4) || PkbValue.holdsInts(result.getBank())) {
				return false;
			}
			// the normal and the distance, which is without end when nothing is hit
			this.missedGround = true;
			for (int i = 0; i < 4; i++) {
				result.setFloat(i, i == 3 ? Float.POSITIVE_INFINITY : 0);
			}
			return true;
		case "self.kill":
			this.killed |= (argCount > 0) && !args[0].isUnknown() && args[0].isNonZero(0);
			return true;
		case "effect.axisSide":
			return vector(1, 0, 0, result) && turn(result);
		case "effect.axisForward":
			return vector(0, 1, 0, result) && turn(result);
		case "effect.axisUp":
			return vector(0, 0, 1, result) && turn(result);
		case "view.resolution":
			return vector(1, 1, 0, result);
		case "view.count":
			return number(1, result);
		case "rotate":
		case "radians.rotate":
			return rotate(args, argCount, result);
		case "orientation_mult":
			return multiplyOrientations(args, argCount, result);
		case "orientation_axisSide":
		case "orientation_axisUp":
		case "orientation_axisForward":
			return axisOfOrientation(name, valueArgument(args, argCount, 0), result);
		case "scene.orientation_f_norm":
		case "scene.orientation":
			return orientationOfForward(valueArgument(args, argCount, 0), result);
		case "rgb2hsv":
			return hsvOfRgb(valueArgument(args, argCount, 0), result);
		case "hsv2rgb":
			return rgbOfHsv(valueArgument(args, argCount, 0), result);
		default:
			if (name.startsWith(EXTRACT)) {
				return extractPayloadElement(name, args, argCount, result);
			}
			if (name.startsWith("xform_") && name.endsWith("_masked")) {
				return copy(valueArgument(args, argCount, 0), result)
						&& transform(name, valueArgument(args, argCount, 1), result);
			}
			return false;
		}
	}

	/** The n-th argument that is a value and not an object, or null. */
	private static PkbValue valueArgument(final PkbValue[] args, final int argCount, final int number) {
		int left = number;
		for (int i = 0; i < argCount; i++) {
			if ((args[i].getBank() != 0) && (left-- == 0)) {
				return args[i];
			}
		}
		return null;
	}

	private static int countValues(final PkbValue[] args, final int argCount) {
		int count = 0;
		for (int i = 0; i < argCount; i++) {
			if (args[i].getBank() != 0) {
				count++;
			}
		}
		return count;
	}

	/** Has the effect be turned by half about an axis of the world; -1 when it is not, as at first. */
	void setTurned(final int about) {
		this.turnedAbout = about;
	}

	private boolean turn(final PkbValue vector) {
		for (int i = 0; (this.turnedAbout >= 0) && (i < Math.min(vector.getLaneCount(), 3)); i++) {
			if (i != this.turnedAbout) {
				vector.setFloat(i, -vector.getFloat(i));
			}
		}
		return true;
	}

	private boolean transform(final String name, final PkbValue mask, final PkbValue vector) {
		final boolean turns = !name.startsWith("xform_w2w") && ((mask == null) || ((mask.getBits(0) & TURNS) != 0));
		// into the space of the effect it goes the other way round
		if (turns && name.startsWith("xform_l2w")) {
			turn(vector);
		}
		move(name, vector);
		return !turns || name.startsWith("xform_l2w") || turn(vector);
	}

	/** Of places only, not of directions. */
	private boolean move(final String name, final PkbValue place) {
		if (this.way != 0) {
			place.setFloat(0, place.getFloat(0) + (name.startsWith("xform_l2w_f") ? this.way
					: name.startsWith("xform_w2l_f") ? -this.way : 0));
		}
		return true;
	}

	private static boolean number(final float number, final PkbValue result) {
		if (PkbValue.holdsInts(result.getBank())) {
			result.setBits(0, (int) number);
		}
		else {
			result.setFloat(0, number);
		}
		return true;
	}

	private static boolean vector(final float x, final float y, final float z, final PkbValue result) {
		result.setFloat(0, x);
		result.setFloat(1, y);
		result.setFloat(2, z);
		return true;
	}

	private static boolean copy(final PkbValue source, final PkbValue result) {
		if (source == null) {
			return false;
		}
		for (int i = 0; i < result.getLaneCount(); i++) {
			result.setBits(i, source.getBits(i));
		}
		return true;
	}

	/** The next random number, from 0 to below 1. */
	float unit() {
		return Float.intBitsToFloat((nextBits() >>> 9) | 0x3F800000) - 1;
	}

	/** The next state of the random numbers, all 32 bits of it. */
	int nextBits() {
		this.drewRandom = true;
		this.random = (this.random * 0x000D0F95) + 0x00D19EC3;
		return this.random;
	}

	private boolean rand(final PkbValue[] args, final int argCount, final PkbValue result) {
		final PkbValue low = valueArgument(args, argCount, 0);
		final PkbValue high = valueArgument(args, argCount, 1);
		// how a whole random number is made of the bounds is not known
		if ((high == null) || PkbValue.holdsInts(result.getBank())) {
			return false;
		}
		for (int i = 0; i < result.getLaneCount(); i++) {
			final float from = low.getFloat(low.getLaneCount() == 1 ? 0 : i);
			final float to = high.getFloat(high.getLaneCount() == 1 ? 0 : i);
			result.setFloat(i, from + (unit() * (to - from)));
		}
		return true;
	}

	private boolean randomDirection(final PkbValue[] args, final int argCount, final PkbValue result) {
		final int valueCount = countValues(args, argCount);
		if (valueCount == 1) {
			return false;
		}
		final double angle = unit() * 2 * Math.PI;
		final float cosine = 1 - (2 * unit());
		final double sine = Math.sqrt(1 - (cosine * cosine));
		double radius = 1;
		if (valueCount >= 2) {
			final double a = Math.max(0, valueArgument(args, argCount, 0).getFloat(0));
			final double b = Math.max(0, valueArgument(args, argCount, 1).getFloat(0));
			final double inner = Math.pow(Math.min(a, b), 3);
			final double outer = Math.pow(Math.max(a, b), 3);
			radius = Math.cbrt(inner + (unit() * (outer - inner)));
		}
		return vector((float) (radius * sine * Math.cos(angle)), (float) (radius * cosine),
				(float) (radius * sine * Math.sin(angle)), result);
	}

	private boolean sample(final int slot, final PkbValue[] args, final int argCount, final PkbValue result) {
		final PkbCurve curve = this.curves.get(this.program.getExternalName(slot));
		final PkbValue time = valueArgument(args, argCount, 0);
		if ((curve == null) || (time == null)) {
			// only a wind gives a direction for a place
			final boolean isWind = (time != null) && (time.getBank() == PkbValue.FLOAT3)
					&& (result.getBank() == PkbValue.FLOAT3);
			this.askedForWind |= isWind;
			return isWind && this.calm;
		}
		curve.sample(time.getFloat(0), result);
		return true;
	}

	private boolean generate(final int slot, final PkbValue[] args, final int argCount, final PkbValue result) {
		final PkbValue carry = valueArgument(args, argCount, 0);
		final PkbValue second = valueArgument(args, argCount, 1);
		final PkbValue third = valueArgument(args, argCount, 2);
		if (third == null) {
			return false;
		}
		final float[] times = this.eventStreams.get(this.program.getExternalName(slot));
		if (times != null) {
			final float from = Math.min(second.getFloat(0), third.getFloat(0));
			final float to = Math.max(second.getFloat(0), third.getFloat(0));
			int count = 0;
			for (final float time : times) {
				if ((time >= from) && (time < to)) {
					count++;
				}
			}
			emit(PkbEmission.Kind.EVENT_STREAM, 0, 0, count, 0, second.isUnknown() || third.isUnknown(), result);
			return true;
		}
		final float interval = third.getFloat(0);
		final float emitted = interval > SHORTEST_INTERVAL ? second.getFloat(0) / interval : 0;
		final float total = Math.max(0, carry.getFloat(0) + emitted);
		final float whole = (float) Math.floor(total);
		emit(PkbEmission.Kind.GENERATE, ++this.lastKey, total - whole, (int) whole, perSecond(emitted),
				carry.isUnknown() || second.isUnknown() || third.isUnknown(), result);
		return true;
	}

	private boolean trigger(final PkbValue[] args, final int argCount, final PkbValue result) {
		final PkbValue condition = valueArgument(args, argCount, 0);
		if (condition == null) {
			return false;
		}
		final int count = condition.isNonZero(0) ? 1 : 0;
		emit(PkbEmission.Kind.TRIGGER, ++this.lastKey, 0, count, perSecond(count), condition.isUnknown(), result);
		return true;
	}

	private float perSecond(final float count) {
		return this.dt > 0 ? count / this.dt : 0;
	}

	private void emit(final PkbEmission.Kind kind, final int key, final float carry, final int count,
			final float rate, final boolean unknown, final PkbValue result) {
		this.emissions.add(new PkbEmission(kind, key, count, rate, unknown));
		this.countOfKey.put(key, count);
		result.setFloat(0, carry);
		result.setBits(1, count);
		result.setBits(2, key);
	}

	private PkbPayload pendingPayload(final String event) {
		PkbPayload payload = this.pending.get(event);
		if (payload == null) {
			payload = new PkbPayload();
			this.pending.put(event, payload);
		}
		return payload;
	}

	private boolean initPayload(final int slot, final PkbValue[] args, final int argCount) {
		final String event = this.program.getExternalName(slot);
		final PkbValue generated = valueArgument(args, argCount, countValues(args, argCount) - 1);
		if ((event == null) || (generated == null)) {
			return false;
		}
		final Integer count = this.countOfKey.get(generated.getBits(2));
		if (count == null) {
			return false;
		}
		pendingPayload(event).setCount(count);
		return true;
	}

	private boolean kick(final int slot) {
		final String event = this.program.getExternalName(slot);
		if (event == null) {
			return false;
		}
		final PkbPayload payload = this.pending.remove(event);
		if (payload != null) {
			this.sent.put(event, payload);
		}
		return true;
	}

	private boolean buildPayloadElement(final PkbValue[] args, final int argCount, final PkbValue result) {
		if (argCount < 4) {
			return false;
		}
		final PkbValue a = args[1];
		final PkbValue b = args[2];
		final PkbValue chosen = (args[3].getBits(0) & 0xFF) != 0 ? b : a;
		final int laneCount = Math.max(a.getLaneCount(), b.getLaneCount());
		final PkbValue element = new PkbValue().reset(PkbValue.holdsInts(a.getBank()) ? PkbValue.integerBank(laneCount)
				: PkbValue.floatBank(laneCount));
		copy(chosen, element);
		element.setUnknown(chosen.isUnknown() || args[3].isUnknown());
		result.setBits(0, this.elements.size());
		this.elements.add(element);
		return true;
	}

	private boolean appendPayload(final int slot, final PkbValue[] args, final int argCount, final PkbValue result) {
		final PkbValue previous = valueArgument(args, argCount, 0);
		final PkbValue declared = valueArgument(args, argCount, 1);
		final PkbValue element = valueArgument(args, argCount, 2);
		final String event = this.program.getExternalName(slot);
		final List<String> names = this.payloadNames.get(event);
		if ((element == null) || (names == null) || !isIndex(declared.getBits(0), names)
				|| !isIndex(element.getBits(0), this.elements)) {
			if (event != null) {
				pendingPayload(event).setIncomplete();
			}
			return false;
		}
		pendingPayload(event).put(names.get(declared.getBits(0)), this.elements.get(element.getBits(0)));
		return copy(previous, result);
	}

	private boolean extractPayloadElement(final String name, final PkbValue[] args, final int argCount,
			final PkbValue result) {
		final int width = widthOfExtract(name);
		final PkbValue index = valueArgument(args, argCount, 0);
		if ((width == 0) || (index == null) || !isIndex(index.getBits(0), this.rootPayloadNames)) {
			return false;
		}
		final String field = this.rootPayloadNames.get(index.getBits(0));
		final PkbValue value = this.parentPayload == null ? null : this.parentPayload.get(field);
		if (value == null) {
			result.setUnknown(!this.parentSucceeded || ((this.parentPayload != null) && this.parentPayload.isIncomplete()));
		}
		else {
			for (int i = 0; i < Math.min(width, result.getLaneCount()); i++) {
				result.setBits(i, value.getBits(i));
			}
			result.setUnknown(value.isUnknown());
		}
		if ((this.index != 0) && field.equals(COUNT_BEFORE)) {
			if (PkbValue.holdsInts(result.getBank())) {
				result.setBits(0, result.getBits(0) + this.index);
			}
			else {
				result.setFloat(0, result.getFloat(0) + this.index);
			}
		}
		return true;
	}

	/** How many lanes the extracting function of a name gives; 0 when there is no such function. */
	private static int widthOfExtract(final String name) {
		final int length = name.length() - EXTRACT.length();
		if ((length < 1) || (length > 2)) {
			return 0;
		}
		final char type = name.charAt(EXTRACT.length());
		if (type == 'O') {
			return PkbValue.LANES;
		}
		final int width = length == 2 ? name.charAt(EXTRACT.length() + 1) - '0' : 0;
		return ((type == 'F') || (type == 'I') || (type == 'B')) && (width >= 1) && (width <= PkbValue.LANES) ? width
				: 0;
	}

	private static boolean isIndex(final int index, final List<?> list) {
		return (index >= 0) && (index < list.size());
	}

	private static boolean rotate(final PkbValue[] args, final int argCount, final PkbValue result) {
		final int valueCount = countValues(args, argCount);
		if ((valueCount != 2) && (valueCount != 3)) {
			return false;
		}
		final PkbValue vector = valueArgument(args, argCount, 0);
		final PkbValue turn = valueArgument(args, argCount, 1);
		final float x = vector.getFloat(0);
		final float y = vector.getFloat(1);
		final float z = vector.getFloat(2);
		float ax = turn.getFloat(0);
		float ay = turn.getFloat(1);
		float az = turn.getFloat(2);
		if (valueCount == 2) {
			final float w = turn.getFloat(3);
			final float tx = ((ay * z) - (az * y)) + (w * x);
			final float ty = ((az * x) - (ax * z)) + (w * y);
			final float tz = ((ax * y) - (ay * x)) + (w * z);
			return vector(x + (2 * ((ay * tz) - (az * ty))), y + (2 * ((az * tx) - (ax * tz))),
					z + (2 * ((ax * ty) - (ay * tx))), result);
		}
		final float length = (float) Math.sqrt((ax * ax) + (ay * ay) + (az * az));
		if (length != 0) {
			ax /= length;
			ay /= length;
			az /= length;
		}
		final float angle = valueArgument(args, argCount, 2).getFloat(0);
		final float cosine = (float) Math.cos(angle);
		final float sine = (float) Math.sin(angle);
		final float along = ((ax * x) + (ay * y) + (az * z)) * (1 - cosine);
		return vector((x * cosine) + (((ay * z) - (az * y)) * sine) + (ax * along),
				(y * cosine) + (((az * x) - (ax * z)) * sine) + (ay * along),
				(z * cosine) + (((ax * y) - (ay * x)) * sine) + (az * along), result);
	}

	private static boolean multiplyOrientations(final PkbValue[] args, final int argCount, final PkbValue result) {
		final PkbValue a = valueArgument(args, argCount, 0);
		final PkbValue b = valueArgument(args, argCount, 1);
		if (b == null) {
			return false;
		}
		final float ax = a.getFloat(0);
		final float ay = a.getFloat(1);
		final float az = a.getFloat(2);
		final float aw = a.getFloat(3);
		final float bx = b.getFloat(0);
		final float by = b.getFloat(1);
		final float bz = b.getFloat(2);
		final float bw = b.getFloat(3);
		result.setFloat(0, ((aw * bx) + (ax * bw) + (ay * bz)) - (az * by));
		result.setFloat(1, ((aw * by) - (ax * bz)) + (ay * bw) + (az * bx));
		result.setFloat(2, (((aw * bz) + (ax * by)) - (ay * bx)) + (az * bw));
		result.setFloat(3, (aw * bw) - (ax * bx) - (ay * by) - (az * bz));
		return true;
	}

	private static boolean axisOfOrientation(final String name, final PkbValue orientation, final PkbValue result) {
		if (orientation == null) {
			return false;
		}
		final float x = orientation.getFloat(0);
		final float y = orientation.getFloat(1);
		final float z = orientation.getFloat(2);
		final float w = orientation.getFloat(3);
		switch (name) {
		case "orientation_axisSide":
			return vector(1 - (2 * ((y * y) + (z * z))), 2 * ((x * y) + (z * w)), 2 * ((x * z) - (y * w)), result);
		case "orientation_axisUp":
			return vector(2 * ((x * y) - (z * w)), 1 - (2 * ((x * x) + (z * z))), 2 * ((y * z) + (x * w)), result);
		default:
			return vector(2 * ((x * z) + (y * w)), 2 * ((y * z) - (x * w)), 1 - (2 * ((x * x) + (y * y))), result);
		}
	}

	private static boolean orientationOfForward(final PkbValue forward, final PkbValue result) {
		if (forward == null) {
			return true;
		}
		final float q0 = forward.getFloat(2);
		final float q1 = forward.getFloat(0);
		final float q3 = 1 + forward.getFloat(1);
		final float squared = (q0 * q0) + (q1 * q1) + (q3 * q3);
		if (squared < 1e-12f) {
			result.setFloat(0, 1);
			return true;
		}
		final float length = (float) Math.sqrt(squared);
		result.setFloat(0, q0 / length);
		result.setFloat(2, -q1 / length);
		result.setFloat(3, q3 / length);
		return true;
	}

	private static float alpha(final PkbValue colour) {
		return colour.getLaneCount() < PkbValue.LANES ? 1 : colour.getFloat(3);
	}

	private static boolean hsvOfRgb(final PkbValue colour, final PkbValue result) {
		if (colour == null) {
			return false;
		}
		final float r = colour.getFloat(0);
		final float g = colour.getFloat(1);
		final float b = colour.getFloat(2);
		final float max = Math.max(r, Math.max(g, b));
		final float range = max - Math.min(r, Math.min(g, b));
		float hue = 0;
		float saturation = 0;
		if (range > 1e-6f) {
			saturation = max == 0 ? 0 : range / max;
			if (r == max) {
				hue = (g - b) / range;
				if (hue < 0) {
					hue += 6;
				}
			}
			else if (g == max) {
				hue = 2 + ((b - r) / range);
			}
			else {
				hue = 4 + ((r - g) / range);
			}
		}
		result.setFloat(3, alpha(colour));
		return vector(hue / 6, saturation, max, result);
	}

	private static boolean rgbOfHsv(final PkbValue colour, final PkbValue result) {
		if (colour == null) {
			return false;
		}
		final float hue = colour.getFloat(0);
		final float saturation = Math.min(Math.max(colour.getFloat(1), 0), 1);
		final float value = Math.max(colour.getFloat(2), 0);
		result.setFloat(3, alpha(colour));
		return vector(channel(hue + 1, saturation, value), channel(hue + (2 / 3f), saturation, value),
				channel(hue + (1 / 3f), saturation, value), result);
	}

	private static float channel(final float shiftedHue, final float saturation, final float value) {
		final float fraction = shiftedHue - (float) Math.floor(shiftedHue);
		final float k = Math.min(Math.max(Math.abs((fraction * 6) - 3) - 1, 0), 1);
		return value * (1 + ((k - 1) * saturation));
	}
}
