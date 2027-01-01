package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import static com.etheller.warsmash.viewer5.handlers.mdx.pkb.PkbProgramWriter.VOID;
import static com.etheller.warsmash.viewer5.handlers.mdx.pkb.PkbProgramWriter.register;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.HashMap;

import org.junit.jupiter.api.Test;

/** The functions that the programs of effect files call. */
class PkbFunctionsTest {
	private static final int NONE = PkbProgram.Call.NO_SLOT;

	private final PkbMachine machine = new PkbMachine();
	private final PkbFunctions functions = new PkbFunctions();
	private float dt = 1;

	private boolean run(final PkbProgramWriter writer) {
		return this.machine.run(writer.decode(), this.functions, this.dt, 3, 0, new HashMap<>());
	}

	/** Runs one call on the external "it" and gives its result. */
	private PkbValue call(final String name, final int bank, final PkbValue... args) {
		final PkbProgramWriter writer = new PkbProgramWriter();
		final int target = register(bank, 0);
		writer.call(name, writer.external("it", "sampler"), target, constants(writer, args)).store(target, "result");
		assertTrue(run(writer), name);
		return this.machine.getStoredValue(0);
	}

	private boolean isRefused(final String name, final int bank, final PkbValue... args) {
		final PkbProgramWriter writer = new PkbProgramWriter();
		writer.external("it", "sampler");
		return !run(writer.call(name, 0, register(bank, 0), constants(writer, args)));
	}

	private static int[] constants(final PkbProgramWriter writer, final PkbValue... values) {
		final int[] operands = new int[values.length];
		for (int i = 0; i < values.length; i++) {
			operands[i] = writer.constant(values[i]);
		}
		return operands;
	}

	private static PkbValue f(final float... lanes) {
		return PkbValue.ofFloats(lanes);
	}

	private static PkbValue n(final int... lanes) {
		return PkbValue.ofInts(lanes);
	}

	private static void assertFloats(final PkbValue value, final float... lanes) {
		assertEquals(lanes.length, value.getLaneCount());
		for (int i = 0; i < lanes.length; i++) {
			assertEquals(lanes[i], value.getFloat(i), 1e-5f, "lane " + i + " of " + value);
		}
	}

	private static float unit(final int state) {
		return Float.intBitsToFloat((state >>> 9) | 0x3F800000) - 1;
	}

	private static int step(final int state) {
		return (int) ((((state & 0xFFFFFFFFL) * 0x000D0F95L) + 0x00D19EC3L) & 0xFFFFFFFFL);
	}

	@Test
	void everyRunStartsTheSameRandomNumbers() {
		final int first = step(0x12345678);
		final int second = step(first);
		for (int i = 0; i < 2; i++) {
			assertFloats(call("rand", PkbValue.FLOAT, f(0), f(1)), unit(first));
		}
		assertFloats(call("rand", PkbValue.FLOAT2, f(1), f(2, 5)), 1 + unit(first), 1 + (4 * unit(second)));
		assertTrue(isRefused("rand", PkbValue.FLOAT, f(1)));
		assertTrue(isRefused("rand", PkbValue.INT, n(1), n(5)));
	}

	@Test
	void randomDirectionsHaveTheAskedLength() {
		final int first = step(0x12345678);
		final int second = step(first);
		final double angle = unit(first) * 2 * Math.PI;
		final double cosine = 1 - (2 * unit(second));
		final double sine = Math.sqrt(1 - (cosine * cosine));
		final float x = (float) (sine * Math.cos(angle));
		final float z = (float) (sine * Math.sin(angle));
		assertFloats(call("vrand", PkbValue.FLOAT3), x, (float) cosine, z);
		final double u = unit(step(second));
		final float radius = (float) Math.cbrt(1 + (u * 7));
		assertFloats(call("vrand", PkbValue.FLOAT3, f(2), f(1)), radius * x, radius * (float) cosine, radius * z);
		final float inner = (float) Math.cbrt(u * 8);
		assertFloats(call("vrand", PkbValue.FLOAT3, f(-3), f(2)), inner * x, inner * (float) cosine, inner * z);
	}

	@Test
	void aRayHitsNoGround() {
		assertFalse(this.functions.hasMissedGround());
		assertFloats(call("scene.intersect", PkbValue.FLOAT4, f(0, 0, 5), f(0, 0, -1), f(100)), 0, 0, 0,
				Float.POSITIVE_INFINITY);
		assertTrue(this.functions.hasMissedGround());
		assertTrue(isRefused("scene.intersect", PkbValue.FLOAT, f(0, 0, 5), f(0, 0, -1), f(100)));
	}

	@Test
	void curvesAreSampled() {
		final float[] times = { 0, 1 };
		final float[] values = { 0, 10 };
		this.functions.putCurve("it", PkbCurve.of(times, values, null, 1));
		assertFloats(call("sample", PkbValue.FLOAT, f(0.25f)), 2.5f);
		assertFloats(call("sample", PkbValue.FLOAT, f(-1)), 0);
		assertFloats(call("sample", PkbValue.FLOAT, f(2)), 10);
		this.functions.putCurve("it", PkbCurve.of(times, values, new float[4], 1));
		assertFloats(call("sample", PkbValue.FLOAT, f(0.5f)), 5);
		assertFloats(call("sample", PkbValue.FLOAT, f(0.25f)), 1.5625f);
		this.functions.putCurve("it", PkbCurve.of(times, values, new float[] { 100, 8, 16, 100 }, 1));
		assertFloats(call("sample", PkbValue.FLOAT, f(0.5f)), 4);
		this.functions.putCurve("it",
				PkbCurve.of(new float[] { 0, 1, 1, 3 }, new float[] { 0, 0, 1, 2, 3, 4, 5, 8 }, null, 0));
		assertFloats(call("sample", PkbValue.FLOAT2, f(1)), 3, 4);
		assertFloats(call("sample", PkbValue.FLOAT2, f(2)), 4, 6);
		assertNull(PkbCurve.of(new float[0], values, null, 1));
		assertNull(PkbCurve.of(times, values, null, 2));
	}

	@Test
	void samplingWhatIsNoCurveEndsTheRun() {
		assertTrue(isRefused("sample", PkbValue.FLOAT, f(0)));
		assertTrue(isRefused("noise", PkbValue.FLOAT, f(0)));
	}

	@Test
	void aStreamEmitsByItsInterval() {
		final PkbValue result = call("generate", PkbValue.INT3, f(0), f(1), f(0.1f));
		assertEquals(0, result.getFloat(0));
		assertEquals(10, result.getBits(1));
		assertEquals(1, this.functions.getEmissions().size());
		final PkbEmission emission = this.functions.getEmissions().get(0);
		assertEquals(PkbEmission.Kind.GENERATE, emission.kind);
		assertEquals(10, emission.count);
		assertEquals(10, emission.rate);
		assertEquals(emission.key, result.getBits(2));
		this.dt = 0.5f;
		final PkbValue carried = call("generate", PkbValue.INT3, f(0.5f), f(1), f(0.8f));
		assertEquals(0.75f, carried.getFloat(0));
		assertEquals(1, carried.getBits(1));
		assertEquals(2.5f, this.functions.getEmissions().get(0).rate);
		assertEquals(0, call("generate", PkbValue.INT3, f(0), f(1), f(0)).getBits(1));
		assertEquals(0, call("generate", PkbValue.INT3, f(-5), f(1), f(1)).getBits(1));
	}

	@Test
	void anEventStreamCountsTheTimesPassed() {
		this.functions.putEventStream("it", new float[] { 0, 1, 2, 3 });
		assertEquals(2, call("generate", PkbValue.INT3, f(0), f(1), f(3)).getBits(1));
		assertEquals(2, call("generate", PkbValue.INT3, f(0), f(3), f(1)).getBits(1));
		assertEquals(0, this.machine.getStoredValue(0).getBits(2));
		final PkbEmission emission = this.functions.getEmissions().get(0);
		assertEquals(PkbEmission.Kind.EVENT_STREAM, emission.kind);
		assertEquals(2, emission.count);
	}

	@Test
	void aTriggerEmitsOnceWhenItsConditionHolds() {
		this.dt = 0.5f;
		assertEquals(1, call("trigger", PkbValue.INT3, n(-1), f(0)).getBits(1));
		assertEquals(2, this.functions.getEmissions().get(0).rate);
		assertEquals(0, call("trigger", PkbValue.INT3, n(0), f(0)).getBits(1));
		assertEquals(PkbEmission.Kind.TRIGGER, this.functions.getEmissions().get(0).kind);
	}

	/** Lets a parent layer send "Size" and "Turn" with its event "born", which starts two children. */
	private PkbPayload sendFromParent(final boolean kick) {
		this.functions.putPayloadNames("born", Arrays.asList("Size", "Turn"));
		final PkbProgramWriter writer = new PkbProgramWriter();
		final int event = writer.external("born", "event");
		final int other = register(PkbValue.INT3, 0);
		final int generated = register(PkbValue.INT3, 1);
		final int payload = register(PkbValue.INT, 2);
		final int element = register(PkbValue.INT, 3);
		writer.call("trigger", NONE, other, writer.ints(1), VOID);
		writer.call("generate", NONE, generated, VOID, writer.floats(2), writer.floats(1));
		writer.call("allocatePayload", event, payload);
		writer.call("initPayload", event, VOID, payload, generated);
		final int size = writer.floats(2);
		final int turn = writer.floats(1, 2, 3, 4);
		writer.call("buildPayloadElement", event, element, payload, size, size, writer.ints(0));
		writer.call("appendPayload", event, payload, payload, writer.ints(0), element);
		writer.call("buildPayloadElement", event, element, payload, size, turn, writer.ints(1));
		writer.call("appendPayload", event, payload, payload, writer.ints(1), element);
		if (kick) {
			writer.call("kick", event, VOID);
		}
		assertTrue(run(writer));
		return this.functions.getSent("born");
	}

	private PkbValue extract(final PkbPayload payload, final boolean succeeded, final String name, final int bank,
			final int index) {
		this.functions.setRootPayloadNames(Arrays.asList("Size", "Turn", "Missing"));
		this.functions.setParent(payload, succeeded);
		return call(name, bank, n(index));
	}

	@Test
	void aChildReceivesWhatItsParentSent() {
		final PkbPayload payload = sendFromParent(true);
		assertEquals(2, payload.getCount());
		final PkbValue size = extract(payload, true, "extractPayloadElementF1", PkbValue.FLOAT, 0);
		assertFloats(size, 2);
		assertFalse(size.isUnknown());
		assertFloats(extract(payload, true, "extractPayloadElementO", PkbValue.QUATERNION, 1), 1, 2, 3, 4);
		assertFloats(extract(payload, true, "extractPayloadElementF3", PkbValue.FLOAT4, 1), 1, 2, 3, 0);
		final PkbValue missing = extract(payload, true, "extractPayloadElementF1", PkbValue.FLOAT, 2);
		assertFloats(missing, 0);
		assertFalse(missing.isUnknown());
		assertTrue(isRefused("extractPayloadElementF5", PkbValue.FLOAT, n(0)));
		assertTrue(isRefused("extractPayloadElementF1", PkbValue.FLOAT, n(3)));
	}

	@Test
	void withoutAKickNothingIsSent() {
		assertNull(sendFromParent(false));
	}

	@Test
	void valuesOfAnUnresolvedParentAreUnknown() {
		final PkbValue size = extract(null, false, "extractPayloadElementF1", PkbValue.FLOAT, 0);
		assertFloats(size, 0);
		assertTrue(size.isUnknown());
		this.functions.putCurve("it", PkbCurve.of(new float[] { 0 }, new float[] { 1 }, null, 1));
		final PkbProgramWriter writer = new PkbProgramWriter();
		final int sampler = writer.external("it", "sampler");
		final int value = register(PkbValue.FLOAT, 0);
		final int generated = register(PkbValue.INT3, 1);
		writer.call("extractPayloadElementF1", NONE, value, writer.ints(0)).call("sample", sampler, value, value);
		writer.store(value, "sampled").call("generate", NONE, generated, VOID, VOID, value);
		writer.store(generated, "generated");
		assertTrue(run(writer));
		assertTrue(this.machine.getStoredValue(0).isUnknown());
		assertTrue(this.machine.getStoredValue(1).isUnknown());
		assertTrue(this.functions.getEmissions().get(0).unknown);
	}

	@Test
	void fixedValues() {
		assertFloats(call("duration", PkbValue.FLOAT), 1.0e6f);
		assertFloats(call("effect.age", PkbValue.FLOAT), 3);
		assertEquals(-1, call("effect.isRunning", PkbValue.BOOL).getBits(0));
		assertEquals(-1, call("effect.isRenderingEnabled", PkbValue.BOOL).getBits(0));
		assertEquals(0, call("effect.isTeleporting", PkbValue.BOOL).getBits(0));
		assertFloats(call("effect.position", PkbValue.FLOAT3), 0, 0, 0);
		assertFloats(call("effect.axisSide", PkbValue.FLOAT3), 1, 0, 0);
		assertFloats(call("effect.axisForward", PkbValue.FLOAT3), 0, 1, 0);
		assertFloats(call("effect.axisUp", PkbValue.FLOAT3), 0, 0, 1);
		assertFloats(call("view.resolution", PkbValue.FLOAT2), 1, 1);
		assertEquals(1, call("view.count", PkbValue.INT).getBits(0));
		assertEquals(0, call("self.kill", PkbValue.INT).getBits(0));
	}

	@Test
	void coloursAreConverted() {
		assertFloats(call("rgb2hsv", PkbValue.FLOAT4, f(1, 0, 0)), 0, 1, 1, 1);
		assertFloats(call("rgb2hsv", PkbValue.FLOAT4, f(0, 1, 0)), 1 / 3f, 1, 1, 1);
		assertFloats(call("rgb2hsv", PkbValue.FLOAT4, f(0, 0, 1)), 2 / 3f, 1, 1, 1);
		assertFloats(call("rgb2hsv", PkbValue.FLOAT4, f(1, 0, 0.5f)), 5.5f / 6, 1, 1, 1);
		assertFloats(call("rgb2hsv", PkbValue.FLOAT4, f(0.5f, 0.5f, 0.5f, 0.25f)), 0, 0, 0.5f, 0.25f);
		final PkbValue hsv = new PkbValue().set(call("rgb2hsv", PkbValue.FLOAT4, f(0.2f, 0.6f, 0.9f, 0.3f)));
		assertFloats(call("hsv2rgb", PkbValue.FLOAT4, hsv), 0.2f, 0.6f, 0.9f, 0.3f);
		assertFloats(call("hsv2rgb", PkbValue.FLOAT4, f(0, 2, -1, 1)), 0, 0, 0, 1);
		assertFloats(call("hsv2rgb", PkbValue.FLOAT4, f(-1, 2, 1)), 1, 0, 0, 1);
		assertTrue(isRefused("rgb2hsv", PkbValue.FLOAT4));
	}

	@Test
	void axesAndOrientationsOfADirection() {
		final PkbValue none = f(0, 0, 0, 1);
		assertFloats(call("orientation_axisSide", PkbValue.FLOAT3, none), 1, 0, 0);
		assertFloats(call("orientation_axisUp", PkbValue.FLOAT3, none), 0, 1, 0);
		assertFloats(call("orientation_axisForward", PkbValue.FLOAT3, none), 0, 0, 1);
		final PkbValue turn = f(0.5f, 0.5f, 0.5f, 0.5f);
		assertFloats(call("orientation_axisSide", PkbValue.FLOAT3, turn), 0, 1, 0);
		assertFloats(call("orientation_axisUp", PkbValue.FLOAT3, turn), 0, 0, 1);
		assertFloats(call("orientation_axisForward", PkbValue.FLOAT3, turn), 1, 0, 0);
		final float half = (float) Math.sqrt(0.5);
		for (final String name : new String[] { "scene.orientation_f_norm", "scene.orientation" }) {
			assertFloats(call(name, PkbValue.FLOAT4), 0, 0, 0, 0);
			assertFloats(call(name, PkbValue.FLOAT4, f(0, 1, 0)), 0, 0, 0, 1);
			assertFloats(call(name, PkbValue.FLOAT4, f(0, -1, 0)), 1, 0, 0, 0);
			assertFloats(call(name, PkbValue.FLOAT4, f(1, 0, 0)), 0, 0, -half, half);
			assertFloats(call(name, PkbValue.FLOAT4, f(0, 0, 1)), half, 0, 0, half);
		}
	}

	@Test
	void vectorsAndOrientationsAreTurned() {
		final float half = (float) Math.sqrt(0.5);
		final PkbValue quarterTurn = f(0, 0, half, half);
		assertFloats(call("rotate", PkbValue.FLOAT3, f(1, 0, 0), quarterTurn), 0, 1, 0);
		assertFloats(call("radians.rotate", PkbValue.FLOAT3, f(1, 0, 2), f(0, 0, 5), f((float) (Math.PI / 2))), 0, 1,
				2);
		assertFloats(call("orientation_mult", PkbValue.QUATERNION, quarterTurn, quarterTurn), 0, 0, 1, 0);
		assertFloats(call("orientation_mult", PkbValue.QUATERNION, f(1, 0, 0, 0), f(0, 1, 0, 0)), 0, 0, 1, 0);
		final PkbValue sampler = new PkbValue().reset(0);
		assertFloats(call("xform_position_masked", PkbValue.FLOAT3, sampler, f(1, 2, 3), f(4)), 1, 2, 3);
	}
}
