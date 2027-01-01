package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import static com.etheller.warsmash.viewer5.handlers.mdx.pkb.PkbFileTest.field;
import static com.etheller.warsmash.viewer5.handlers.mdx.pkb.PkbProgramWriter.VOID;
import static com.etheller.warsmash.viewer5.handlers.mdx.pkb.PkbProgramWriter.register;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.mdx.HeadShape;
import com.etheller.warsmash.viewer5.handlers.mdx.HeadTurn;
import com.etheller.warsmash.viewer5.handlers.mdx.ParticleLook;

/** What is found out about the layers of hand-made effects. */
class PkbEffectTest {
	private static final int NONE = PkbProgram.Call.NO_SLOT;
	private static final int INIT = 0;
	private static final int FIXED_STEP = 4;
	private static final int VARYING = 5;

	private final PkbFileTest.Builder builder = new PkbFileTest.Builder();
	private int objectCount;
	private final List<Integer> layerSlots = new ArrayList<>();
	private final List<Integer> eventSlots = new ArrayList<>();

	int object(final String className, final byte[]... fields) {
		this.builder.object(className, fields);
		return ++this.objectCount;
	}

	byte[] text(final int id, final String text) {
		return field(id, this.builder.string(text));
	}

	static byte[] links(final int id, final List<Integer> links) {
		final Object[] values = new Object[links.size() + 1];
		values[0] = links.size();
		for (int i = 0; i < links.size(); i++) {
			values[i + 1] = links.get(i);
		}
		return field(id, values);
	}

	static byte[] links(final int id, final Integer... links) {
		return links(id, Arrays.asList(links));
	}

	int program(final int identifier, final PkbProgramWriter writer) {
		final List<Integer> externals = new ArrayList<>();
		for (final PkbProgram.External external : writer.externals) {
			externals.add(object("CCompilerBlobCacheExternal", text(0, external.name), text(1, external.typeName)));
		}
		final List<Integer> calls = new ArrayList<>();
		for (final PkbProgram.Call call : writer.calls) {
			calls.add(object("CCompilerBlobCacheFunctionDef", text(0, call.symbolName), field(1, call.symbolSlot)));
		}
		final byte[] blob = writer.blob();
		final int words = (blob.length + 3) / 4;
		return object("CCompilerBlobCache", field(1, identifier), field(2, words, Arrays.copyOf(blob, words * 4)),
				links(3, externals), links(4, calls));
	}

	int number(final String name, final Object... numbers) {
		return object("CLayerCompileCacheRendererProperty", text(0, name), field(2, numbers));
	}

	int renderer(final int rendererClass, final int blend, final int billboardMode) {
		final int type = number("Transparent.Type", blend, 0, 0, 0);
		final int mode = number("BillboardingMode", billboardMode, 0, 0, 0);
		return object("CLayerCompileCacheRenderer", field(0, rendererClass), links(2, type, mode));
	}

	int billboard() {
		return renderer(PkbRenderer.BILLBOARD, PkbRenderer.BLEND_ADD, 0);
	}

	private int curve(final int keyCount) {
		final Object[] numbers = new Object[keyCount + 1];
		numbers[0] = keyCount;
		for (int i = 0; i < keyCount; i++) {
			numbers[i + 1] = (float) i;
		}
		final int data = object("CParticleNodeSamplerData_Curve", field(9, 1), field(16, numbers), field(17, numbers));
		return sampler("curve", data);
	}

	int sampler(final String name, final int data) {
		return object("CLayerCompileCacheSampler", text(0, name), field(1, data));
	}

	int event(final String name, final String... payload) {
		final List<Integer> payloads = new ArrayList<>();
		for (final String payloadName : payload) {
			payloads.add(object("CLayerCompileCacheEventPayload", text(0, payloadName)));
		}
		return object("CLayerCompileCacheEvent", text(0, name), links(2, payloads));
	}

	/** A layer in the next layer slot, started by an event slot or, with -1, by none. */
	void layer(final int parentEvent, final byte[]... fields) {
		final int layer = object("CLayerCompileCache", fields);
		this.layerSlots.add(object("CLayerGraphCompileCache_LayerSlot", field(0, layer),
				parentEvent < 0 ? links(1) : links(1, parentEvent)));
	}

	void eventSlot(final String name, final int parentLayer) {
		this.eventSlots.add(object("CLayerGraphCompileCache_EventSlot", text(0, name), field(1, parentLayer)));
	}

	PkbEffect effect() {
		object("CLayerGraphCompileCache", links(2, this.layerSlots), links(3, this.eventSlots));
		final PkbEffect effect = PkbEffect.read(this.builder.build());
		assertNotNull(effect);
		return effect;
	}

	int storesInverseLifetime(final int identifier, final float value) {
		final PkbProgramWriter writer = new PkbProgramWriter();
		return program(identifier, writer.store(writer.floats(value), "self.invLife"));
	}

	int emits(final float perSecond) {
		final PkbProgramWriter writer = new PkbProgramWriter();
		return program(FIXED_STEP, writer.call("generate", NONE, register(PkbValue.INT3, 0), VOID, writer.floats(1),
				writer.floats(1 / perSecond)));
	}

	@Test
	void aSimpleLayerFits() {
		layer(-1, links(8, billboard()), links(10, storesInverseLifetime(INIT, 0.5f), emits(10)), links(7, curve(3)));
		final PkbEffect effect = effect();
		final PkbLayer layer = effect.getLayers().get(0);
		assertEquals(2, layer.getLifetime());
		assertEquals(10, layer.getRate(), 1e-4f);
		assertNull(layer.getParent());
		assertNull(layer.getVelocity(), "there is no program that tells it");
		assertTrue(effect.fitsBillboardEngine());
	}

	private boolean fitsWith(final int renderer, final int curveKeys) {
		layer(-1, links(8, renderer), links(10, storesInverseLifetime(INIT, 0.5f), emits(10)),
				links(7, curve(curveKeys)));
		return effect().fitsBillboardEngine();
	}

	@Test
	void ordinaryBlendingFits() {
		assertTrue(fitsWith(renderer(PkbRenderer.BILLBOARD, PkbRenderer.BLEND_BLEND, 0), 3));
	}

	/** A size that rises to 1 and falls again, all in so much of the life. */
	private PkbEffect withPeak(final float width) {
		final int data = object("CParticleNodeSamplerData_Curve", field(9, 1),
				field(16, 5, 0f, 0.5f - (width / 2), 0.5f, 0.5f + (width / 2), 1f), field(17, 5, 0f, 0f, 1f, 0f, 0f));
		layer(-1, links(8, billboard()), links(10, storesInverseLifetime(INIT, 0.5f), emits(10)),
				links(7, sampler("curve", data)));
		return effect();
	}

	@Test
	void aLongCurveFitsWhenTheTableFollowsIt() {
		assertTrue(withPeak(0.4f).fitsBillboardEngine());
	}

	@Test
	void aShortPeakHasMomentsOfItsOwn() {
		final PkbEffect effect = withPeak(0.05f);
		assertTrue(effect.fitsBillboardEngine());
		final ParticleLook.Course size = effect.getLayers().get(0).getLook().drawn.getSize();
		assertEquals(0, size.at(0.47f, 0), 1e-3f);
		assertEquals(0.8f, size.at(0.495f, 0), 1e-3f);
		assertEquals(1, size.at(0.5f, 0), 1e-3f);
		assertEquals(0, size.at(0.53f, 0), 1e-3f);
	}

	@Test
	void aCurveThatBendsMoreOftenThanTheTableHasMomentsDoesNotFit() {
		layer(-1, links(8, billboard()), links(10, storesInverseLifetime(INIT, 0.5f), emits(10)),
				links(7, sampler("curve", zigzag())));
		final PkbEffect effect = effect();
		assertFalse(effect.fitsBillboardEngine());
		assertTrue(effect.whyUnfit().get(0).startsWith("layer 0: size error "), effect.whyUnfit().toString());
	}

	private int zigzag() {
		final Object[] times = new Object[42];
		final Object[] values = new Object[42];
		times[0] = 41;
		values[0] = 41;
		for (int i = 0; i <= 40; i++) {
			times[i + 1] = i / 40f;
			values[i + 1] = (float) (i % 2);
		}
		return object("CParticleNodeSamplerData_Curve", field(9, 1), field(16, times), field(17, values));
	}

	/** A size of 1 that is 3 from that share of the life on. */
	@Test
	void aJumpOfTheProgramHasMomentsOfItsOwn() {
		final PkbProgramWriter varying = new PkbProgramWriter();
		final int ratio = register(PkbValue.FLOAT, 0);
		final int late = register(PkbValue.BOOL, 1);
		final int size = register(PkbValue.FLOAT, 2);
		varying.u8(0x43).u32(ratio).u16(varying.external("self.lifeRatio", "float"));
		varying.u8(0x4E, 15).u32(late, ratio, varying.floats(0.43f));
		varying.u8(0x52).u32(size, varying.floats(1), varying.floats(3), late).store(size, "n30__Size");
		final PkbEffect effect = lying(PkbRenderer.FACES_SCREEN, new PkbProgramWriter(), varying);
		assertTrue(effect.fitsBillboardEngine(), effect.whyUnfit().toString());
		final ParticleLook.Course course = effect.getLayers().get(0).getLook().drawn.getSize();
		assertEquals(1, course.at(0.41f, 0), 1e-3f);
		assertEquals(3, course.at(0.45f, 0), 1e-3f);
	}

	@Test
	void aSizeDrawnAnewAtEachStepFlickers() {
		final PkbProgramWriter varying = new PkbProgramWriter();
		final int size = register(PkbValue.FLOAT, 0);
		varying.call("rand", NONE, size, varying.floats(1), varying.floats(3)).store(size, "n30__Size");
		final PkbEffect effect = lying(PkbRenderer.FACES_SCREEN, new PkbProgramWriter(), varying);
		assertTrue(effect.getNotes().get(0).contains("size flickers"), effect.getNotes().toString());
	}

	@Test
	void aSizeDrawnAtBirthDoesNotFlicker() {
		assertFalse(withSizeByParticle().getNotes().toString().contains("flicker"));
	}

	/** Stores size (4 - 2 r) * f, r being the ratio of life and f from 1 to 3 for each particle. */
	private PkbEffect withSizeByParticle() {
		final PkbProgramWriter init = new PkbProgramWriter();
		final int factor = register(PkbValue.FLOAT, 0);
		init.call("rand", NONE, factor, init.floats(1), init.floats(3)).store(factor, "f");
		final PkbProgramWriter varying = new PkbProgramWriter();
		final int ratio = register(PkbValue.FLOAT, 1);
		final int size = register(PkbValue.FLOAT, 2);
		varying.u8(0x43).u32(factor).u16(varying.external("f", "float"));
		varying.u8(0x43).u32(ratio).u16(varying.external("self.lifeRatio", "float"));
		varying.u8(0x73).u32(ratio, ratio, varying.floats(2)).u8(0x72).u32(size, varying.floats(4), ratio);
		varying.u8(0x73).u32(size, size, factor).store(size, "n30__Size");
		return lying(PkbRenderer.FACES_SCREEN, init, varying);
	}

	@Test
	void theSizeOfEachParticleIsTheMeanTimesAFactor() {
		final PkbEffect effect = withSizeByParticle();
		assertTrue(effect.fitsBillboardEngine());
		final PkbLayer.Look look = effect.getLayers().get(0).getLook();
		assertFalse(look.isPlain());
		final ParticleLook.Course size = look.drawn.getSize();
		final float lowest = size.getLowest() * size.at(0, 0);
		final float highest = size.getHighest() * size.at(0, 0);
		assertTrue((lowest >= 4) && (lowest < 5) && (highest > 11) && (highest <= 12), lowest + " " + highest);
		assertEquals(size.at(0, 0) / 2, size.at(1, 1), 1e-3f);
		assertTrue(effect.getNotes().get(0).startsWith("layer 0: size error 0.00 (0."), effect.getNotes().toString());
	}

	@Test
	void aColorOfAnotherHueForEachParticleIsThatOfOneThatWasLookedAt() throws Exception {
		final PkbEffect effect = lying(PkbRenderer.FACES_SCREEN, storesRandom(new PkbProgramWriter(), "n30__Color"),
				new PkbProgramWriter());
		assertTrue(effect.fitsBillboardEngine(), () -> effect.whyUnfit().toString());
		assertFalse(effect.getLayers().get(0).getLook().isPlain());
		assertTrue(effect.getNotes().get(0).contains("each particle with the color of one of 8"),
				effect.getNotes().toString());
		final PkbInput color = effect.getLayers().get(0).color;
		final java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
		effect.getLayers().get(0).getLook().drawn.write(new java.io.DataOutputStream(bytes));
		final ParticleLook look = ParticleLook
				.read(new java.io.DataInputStream(new java.io.ByteArrayInputStream(bytes.toByteArray())));
		final float[][] drawn = com.etheller.warsmash.viewer5.handlers.mdx.EffectPlayer.colors(look, 0.5f, 8);
		for (int i = 0; i < 8; i++) {
			assertArrayEquals(color.getMoments(0, 3)[i][0], Arrays.copyOf(drawn[i], 3), 1e-6f);
		}
	}

	@Test
	void aColorThatChangesOftenHasMoreMoments() {
		final Object[] times = new Object[21];
		final Object[] values = new Object[(20 * 4) + 1];
		times[0] = 20;
		values[0] = 20 * 4;
		for (int i = 0; i < 20; i++) {
			times[i + 1] = i / 19f;
			for (int lane = 0; lane < 4; lane++) {
				values[(i * 4) + lane + 1] = (float) (i % 2);
			}
		}
		layer(-1, links(8, billboard()), links(10, storesInverseLifetime(INIT, 0.5f), emits(10)),
				links(7, sampler("curve", object("CParticleNodeSamplerData_Curve", field(9, 4), field(16, times),
						field(17, values)))));
		final PkbEffect effect = effect();
		assertTrue(effect.fitsBillboardEngine(), () -> effect.whyUnfit().toString());
		final ParticleLook.Course color = effect.getLayers().get(0).getLook().drawn.getColor();
		assertEquals(1, color.at(7 / 19f, 0), 0.01f);
		assertEquals(0, color.at(8 / 19f, 0), 0.01f);
	}

	@Test
	void whatTheRendererIsGivenGoesBeforeTheCurves() {
		final PkbProgramWriter varying = new PkbProgramWriter();
		varying.store(varying.floats(3, 5), "n30__Size").store(varying.floats(2, 1, 0, 0.5f), "n30__Color");
		layer(-1, links(8, billboard()), links(7, curve(3)), links(10, storesInverseLifetime(INIT, 0.5f), emits(10)),
				field(9, program(VARYING, varying)));
		final ParticleLook look = effect().getLayers().get(0).getLook().drawn;
		assertEquals(3, look.getSize().at(0.5f, 0));
		assertEquals(5, look.getSize().at(0.5f, 1));
		assertEquals(2, look.getColor().at(1, 0));
		assertEquals(0.5f, look.getAlpha().at(1, 0));
	}

	@Test
	void aRibbonDoesNotFit() {
		assertFalse(fitsWith(renderer(PkbRenderer.RIBBON, 0, 0), 3));
	}

	@Test
	void anOpaqueBillboardDoesNotFit() {
		assertFalse(fitsWith(renderer(PkbRenderer.BILLBOARD, PkbRenderer.BLEND_OPAQUE, 0), 3));
	}

	@Test
	void aBillboardOfAModeThatIsNotKnownDoesNotFit() {
		assertFalse(fitsWith(renderer(PkbRenderer.BILLBOARD, 0, 6), 3));
	}

	@Test
	void aBillboardAlongAnAxisDoesNotFitWithoutOne() {
		assertFalse(fitsWith(renderer(PkbRenderer.BILLBOARD, 0, PkbRenderer.AXIAL), 3));
	}

	/** An effect whose particles have what the varying program stores; those of the init program are kept too. */
	private PkbEffect lying(final int mode, final PkbProgramWriter init, final PkbProgramWriter varying) {
		init.store(init.floats(0.5f), "self.invLife");
		layer(-1, links(8, renderer(PkbRenderer.BILLBOARD, 0, mode)), links(10, program(INIT, init), emits(10)),
				field(9, program(VARYING, varying)));
		return effect();
	}

	private static HeadShape shape(final PkbEffect effect) {
		assertTrue(effect.fitsBillboardEngine());
		final PkbLayer layer = effect.getLayers().get(0);
		return layer.getShape(layer.getRenderers().get(0));
	}

	/** The first axis at an age. */
	private static float[] axis(final HeadShape shape, final float age) {
		final float[][] axes = (float[][]) TestObjects.get(shape, "axis0");
		return axes[Math.round(age * (axes.length - 1))];
	}

	@Test
	void anAxisThatChangesOverLifeIsFollowed() {
		final PkbProgramWriter varying = new PkbProgramWriter();
		final int ratio = register(PkbValue.FLOAT, 0);
		final int axis = register(PkbValue.FLOAT3, 1);
		varying.u8(0x43).u32(ratio).u16(varying.external("self.lifeRatio", "float"));
		varying.u8(0x4C, 2).u32(axis, VOID, VOID, ratio).store(axis, "n30_1__Axis");
		final HeadShape shape = shape(lying(PkbRenderer.AXIAL, new PkbProgramWriter(), varying));
		assertEquals(HeadShape.Kind.AXIAL, shape.getKind());
		assertFalse(shape.followsWay());
		assertArrayEquals(new float[] { 0, 0, 0.2f }, axis(shape, 0.2f), 1e-6f);
		assertArrayEquals(new float[] { 0, 0, 1 }, axis(shape, 1), 1e-6f);
	}

	private PkbEffect withoutLength(final int mode) {
		final PkbProgramWriter varying = new PkbProgramWriter();
		return lying(mode, new PkbProgramWriter(), varying.store(varying.floats(0, 0, 0), "n30__Axis"));
	}

	@Test
	void whatHasNoHeightIsRightlyNotSeen() {
		final PkbEffect effect = withoutLength(PkbRenderer.AXIAL);
		assertTrue(effect.fitsBillboardEngine());
		final PkbLayer layer = effect.getLayers().get(0);
		assertTrue(layer.isWithoutHeight(layer.getRenderers().get(0)));
	}

	@Test
	void aCapsuleWithoutLengthIsSeen() {
		final PkbEffect effect = withoutLength(PkbRenderer.AXIAL_CAPSULE);
		assertEquals(HeadShape.Kind.CAPSULE, shape(effect).getKind());
		final PkbLayer layer = effect.getLayers().get(0);
		assertFalse(layer.isWithoutHeight(layer.getRenderers().get(0)));
	}

	/** Stores a direction that is another one for each particle. */
	private static PkbProgramWriter storesRandom(final PkbProgramWriter writer, final String... names) {
		final int direction = register(PkbValue.FLOAT3, 1);
		writer.call("vrand", NONE, direction, writer.floats(1), writer.floats(1));
		for (final String name : names) {
			writer.store(direction, name);
		}
		return writer;
	}

	@Test
	void anAxisAtRandomIsDrawnByEachParticle() {
		final HeadShape shape = shape(lying(PkbRenderer.AXIAL, storesRandom(new PkbProgramWriter(), "n30__Axis"),
				new PkbProgramWriter()));
		assertNotNull(TestObjects.get(shape, "spread"));
	}

	@Test
	void twoAxesAtRandomBelongTogether() {
		final HeadShape shape = shape(lying(PkbRenderer.PLANE,
				storesRandom(new PkbProgramWriter(), "n30__Axis", "n30__NormalAxis"), new PkbProgramWriter()));
		final float[][][] first = (float[][][]) TestObjects.get(shape, "choices0");
		final float[][][] second = (float[][][]) TestObjects.get(shape, "choices1");
		assertEquals(8, first.length);
		for (int i = 0; i < first.length; i++) {
			assertArrayEquals(first[i][0], second[i][0]);
		}
		assertFalse(Arrays.equals(first[0][0], first[1][0]));
	}

	/** As the game's files have it: made to length 1, or zero when there is no way yet, as when it is born. */
	@Test
	void anAxisAlongTheWayBetweenTwoStepsPointsThereFromBirthOn() {
		final PkbProgramWriter varying = new PkbProgramWriter();
		final int time = register(PkbValue.FLOAT, 0);
		final int way = register(PkbValue.FLOAT3, 1);
		final int square = register(PkbValue.FLOAT, 2);
		final int inverse = register(PkbValue.FLOAT, 3);
		final int all = register(PkbValue.FLOAT3, 4);
		final int still = register(PkbValue.BOOL, 5);
		varying.u8(0x43).u32(time).u16(varying.external("scene.dt", "float")).u8(0x6F).u32(way, time);
		varying.u8(0x73).u32(way, way, varying.floats(0, 3, 4)).store(way, "self__Position");
		varying.u8(0x50, 29).u32(square, way, way).u8(0x4F, 1).u32(inverse, square).u8(0x6F).u32(all, inverse);
		varying.u8(0x4E, 13).u32(still, square, varying.floats(6.25e-14f)).u8(0x73).u32(way, way, all);
		varying.u8(0x52).u32(way, way, varying.floats(0, 0, 0), still).store(way, "n30__Axis");
		final HeadShape shape = shape(lying(PkbRenderer.AXIAL, new PkbProgramWriter(), varying));
		assertArrayEquals(new float[] { 0, 0.6f, 0.8f }, axis(shape, 0), 1e-4f);
		assertArrayEquals(new float[] { 0, 0.6f, 0.8f }, axis(shape, 1), 1e-4f);
	}

	@Test
	void anAxisAlongTheWayTakesTheWayOfEachParticle() {
		final PkbProgramWriter varying = new PkbProgramWriter();
		final int time = register(PkbValue.FLOAT, 0);
		final int way = register(PkbValue.FLOAT3, 1);
		final int position = register(PkbValue.FLOAT3, 2);
		final int times = register(PkbValue.FLOAT3, 3);
		varying.u8(0x43).u32(time).u16(varying.external("scene.dt", "float"));
		varying.u8(0x43).u32(way).u16(varying.external("way", "float3"));
		varying.u8(0x6F).u32(times, time);
		varying.u8(0x73).u32(position, way, times).store(position, "self__Position").store(way, "n30__Axis");
		final HeadShape shape = shape(
				lying(PkbRenderer.AXIAL_SPHEROID, storesRandom(new PkbProgramWriter(), "way"), varying));
		assertEquals(HeadShape.Kind.SPHEROID, shape.getKind());
		assertTrue(shape.followsWay());
		assertEquals(1, ((float[]) TestObjects.get(shape, "axisLengths"))[0], 1e-4f);
	}

	@Test
	void anAxisThatAStoppedProgramHadYetToStoreDoesNotFit() {
		final PkbProgramWriter varying = new PkbProgramWriter();
		varying.call("noise", NONE, VOID).store(varying.floats(0, 0, 1), "n30__Axis");
		final PkbEffect effect = lying(PkbRenderer.AXIAL, new PkbProgramWriter(), varying);
		assertFalse(effect.fitsBillboardEngine());
		assertEquals("layer 0: first axis unknown ({0; 1})", effect.whyUnfit().get(0));
	}

	@Test
	void aPlaneNeedsBothAxes() {
		final PkbProgramWriter both = new PkbProgramWriter();
		both.store(both.floats(1, 0, 0), "n30__Axis").store(both.floats(0, 0, 1), "n30__NormalAxis");
		assertEquals(HeadShape.Kind.PLANE, shape(lying(PkbRenderer.PLANE, new PkbProgramWriter(), both)).getKind());
	}

	@Test
	void aPlaneWithoutItsSecondAxisTakesOneAcrossTheFirst() {
		final PkbProgramWriter one = new PkbProgramWriter();
		one.store(one.floats(3, 0.5f, 0), "n30__Axis");
		final HeadShape shape = shape(lying(PkbRenderer.PLANE, new PkbProgramWriter(), one));
		final float[] normal = ((float[][]) TestObjects.get(shape, "axis1"))[0];
		assertEquals(0, (3 * normal[0]) + (0.5f * normal[1]), 1e-5f);
		assertEquals(1, PkbInput.length(normal), 1e-5f);
	}

	@Test
	void aPlaneNeedsOnlyItsSecondAxis() {
		final PkbProgramWriter one = new PkbProgramWriter();
		one.store(one.floats(0, 0, 1), "n30__NormalAxis");
		assertEquals(HeadShape.Kind.PLANE, shape(lying(PkbRenderer.PLANE, new PkbProgramWriter(), one)).getKind());
		final PkbProgramWriter zero = new PkbProgramWriter();
		zero.store(zero.floats(0, 0, 0), "n30__Axis").store(zero.floats(0, 0, 1), "n30__NormalAxis");
		assertEquals(HeadShape.Kind.PLANE, shape(lying(PkbRenderer.PLANE, new PkbProgramWriter(), zero)).getKind());
		assertFalse(lying(PkbRenderer.PLANE, new PkbProgramWriter(), new PkbProgramWriter()).fitsBillboardEngine());
	}

	/** Stores an angle that starts at random from 1 to 3 and turns by the ratio of life, times another such number. */
	private HeadTurn turn(final boolean speedAtRandom, final boolean even) {
		final PkbProgramWriter init = new PkbProgramWriter();
		final int start = register(PkbValue.FLOAT, 0);
		init.call("rand", NONE, start, init.floats(1), init.floats(3)).store(start, "start");
		final PkbProgramWriter varying = new PkbProgramWriter();
		final int ratio = register(PkbValue.FLOAT, 1);
		final int angle = register(PkbValue.FLOAT, 2);
		varying.u8(0x43).u32(start).u16(varying.external("start", "float"));
		varying.u8(0x43).u32(ratio).u16(varying.external("self.lifeRatio", "float"));
		if (!even) {
			varying.u8(0x73).u32(ratio, ratio, ratio);
		}
		if (speedAtRandom) {
			varying.u8(0x73).u32(ratio, ratio, start);
		}
		varying.u8(0x72).u32(angle, start, ratio);
		final PkbEffect effect = lying(PkbRenderer.FACES_SCREEN, init, varying.store(angle, "n30__Rotation"));
		final HeadShape shape = shape(effect);
		assertEquals(HeadShape.Kind.SCREEN, shape.getKind());
		assertEquals(even || !speedAtRandom, !effect.getNotes().toString().contains("irregular"));
		return (HeadTurn) TestObjects.get(shape, "turn");
	}

	private static float number(final HeadTurn turn, final String field) {
		return (float) TestObjects.get(turn, field);
	}

	@Test
	void eachParticleStartsAtAnAngleOfItsOwn() {
		final HeadTurn turn = turn(false, false);
		final float lowest = number(turn, "lowestStart");
		final float highest = number(turn, "highestStart");
		assertTrue((lowest >= 1) && (lowest < 1.25f) && (highest > 2.7f) && (highest <= 3), lowest + " " + highest);
		final float[] course = (float[]) TestObjects.get(turn, "course");
		assertEquals(0, course[0]);
		assertEquals(-0.25f, course[course.length / 2], 0.05f);
		assertEquals(-1, course[course.length - 1], 1e-3f);
	}

	@Test
	void eachParticleTurnsAtASpeedOfItsOwn() {
		final HeadTurn turn = turn(true, true);
		assertEquals(-number(turn, "highestStart"), number(turn, "lowestSpeed"), 1e-3f);
		assertEquals(-number(turn, "lowestStart"), number(turn, "highestSpeed"), 1e-3f);
	}

	@Test
	void aTurnAtRandomThatIsNotEvenIsLeftOut() {
		final HeadTurn turn = turn(true, false);
		assertEquals(0, number(turn, "highestSpeed"));
		assertArrayEquals(new float[1], (float[]) TestObjects.get(turn, "course"));
	}

	private PkbEffect drawnBy(final int... rendererClasses) {
		for (final int rendererClass : rendererClasses) {
			layer(-1, links(8, renderer(rendererClass, PkbRenderer.BLEND_ADD, 0)),
					links(10, storesInverseLifetime(INIT, 0.5f), emits(10)));
		}
		return effect();
	}

	@Test
	void aRibbonOrLightInFewerThanAThirdOfTheLayersIsLeftOut() {
		final PkbEffect effect = drawnBy(PkbRenderer.BILLBOARD, PkbRenderer.RIBBON, PkbRenderer.BILLBOARD,
				PkbRenderer.BILLBOARD, PkbRenderer.LIGHT, PkbRenderer.BILLBOARD, PkbRenderer.BILLBOARD);
		assertTrue(effect.fitsPartly());
		assertFalse(effect.fitsBillboardEngine());
	}

	@Test
	void aRibbonInAThirdOfTheLayersIsNotLeftOut() {
		final PkbEffect effect = drawnBy(PkbRenderer.BILLBOARD, PkbRenderer.RIBBON, PkbRenderer.BILLBOARD);
		assertFalse(effect.fitsPartly());
		assertFalse(effect.fitsBillboardEngine());
	}

	@Test
	void aMeshIsNeverLeftOut() {
		assertFalse(drawnBy(PkbRenderer.MESH, PkbRenderer.BILLBOARD, PkbRenderer.BILLBOARD, PkbRenderer.BILLBOARD,
				PkbRenderer.BILLBOARD).fitsPartly());
	}

	@Test
	void anEffectThatFitsWhollyDoesNotCountAsPartlyFitting() {
		assertFalse(drawnBy(PkbRenderer.BILLBOARD).fitsPartly());
	}

	@Test
	void eachUnfitLayerTellsWhy() {
		final PkbProgramWriter stops = new PkbProgramWriter();
		stops.call("noise", NONE, VOID);
		final int bent = zigzag();
		layer(-1, links(8, billboard()), links(10, storesInverseLifetime(INIT, 0.5f), emits(10)));
		layer(-1, links(8, renderer(PkbRenderer.BILLBOARD, PkbRenderer.BLEND_OPAQUE, 6)), links(10, program(INIT, stops)));
		layer(-1, links(8, billboard()), links(10, storesInverseLifetime(INIT, 0.5f), emits(10)),
				links(7, sampler("curve", bent)));
		layer(-1, links(8, renderer(PkbRenderer.RIBBON, 0, 0)));
		final PkbProgramWriter quiet = new PkbProgramWriter();
		quiet.call("trigger", NONE, VOID, quiet.ints(0));
		layer(-1, links(8, billboard()), links(10, storesInverseLifetime(INIT, 0.5f), program(FIXED_STEP, quiet)));
		eventSlot("born", 4);
		burstingLayer(0, 1);
		final List<String> why = effect().whyUnfit();
		assertEquals(5, why.size(), why.toString());
		assertEquals("layer 1: billboard mode 6, blend 4, lifetime unknown (never stored, stopped at noise),"
				+ " rate unknown (nothing emits, born without a parent)", why.get(0));
		assertTrue(why.get(1).matches("layer 2: size error [01]\\.\\d\\d .*"), why.get(1));
		assertEquals("layer 3: ribbon of points whose lifetime is unknown (never stored)", why.get(2));
		assertEquals("layer 4: rate 0, born without a parent", why.get(3));
		assertEquals("layer 5: rate 0, event born of the parent never seen (the parent has no program that starts it)",
				why.get(4));
	}

	@Test
	void anEffectThatFitsHasNoReasonsButNotes() {
		layer(-1, links(8, billboard()), links(10, storesInverseLifetime(INIT, 0.5f), emits(10)));
		final PkbEffect effect = effect();
		assertTrue(effect.whyUnfit().isEmpty());
		assertEquals(Arrays.asList("layer 0: no texture"), effect.getNotes());
	}

	@Test
	void theLogTellsAllThatTheFileSaysOfARibbonAndOfARendererWithoutABlend() {
		final int texture = object("CLayerCompileCacheRendererProperty", text(0, "Diffuse.DiffuseMap"),
				text(3, "Textures/Trail.dds"));
		final int ribbon = object("CLayerCompileCacheRenderer", field(0, PkbRenderer.RIBBON),
				links(2, texture, number("BillboardingMode", 2, 0, 0, 0), number("Made.Up", 0.5f, 0, 1.5f, 0)),
				text(3, "Library/Materials/Trail.pkma"));
		final int opaque = object("CLayerCompileCacheRenderer", field(0, PkbRenderer.BILLBOARD),
				links(2, number("Made.Type", 0, 0, 0, 0)));
		final PkbProgramWriter writer = new PkbProgramWriter();
		writer.store(writer.floats(3), "Size_1").store(writer.floats(1, 0, 0), "Axis_1");
		layer(-1, links(8, ribbon, opaque), field(9, program(VARYING, writer)));
		assertEquals(Arrays.asList("layer 0: ribbon of blend -1 (Trail.pkma, Diffuse.DiffuseMap=Textures/Trail.dds, "
				+ "BillboardingMode=2, Made.Up=0.5 0 1.5; a particle has Axis_1 Size_1), "
				+ "blend -1 (no material, Made.Type=0)"), trimmed(effect().whyUnfit()));
	}

	@Test
	void whatOnlyBendsThePictureIsLeftOutOfTheRest() {
		final int bending = object("CLayerCompileCacheRenderer", field(0, PkbRenderer.BILLBOARD),
				links(2, number("BillboardingMode", 5, 0, 0, 0)), text(3, "Library/Distortion_Billboard.pkma"));
		layer(-1, links(8, bending));
		assertEquals(Arrays.asList("only bends the picture"), effect().whyUnfit());
		layer(-1, links(8, billboard()), links(10, storesInverseLifetime(INIT, 0.5f), emits(10)), links(7, curve(3)));
		final PkbEffect effect = effect();
		assertTrue(effect.fitsBillboardEngine(), () -> effect.whyUnfit().toString());
		assertTrue(effect.whyUnfit().isEmpty());
		assertTrue(effect.getNotes().contains("layer 0: without its bending of the picture"));
		assertEquals(1, PkbDrawn.of(effect.getLayers()).size());
	}

	@Test
	void theRestOfALayerIsDrawnThatBendsThePictureToo() {
		final int bending = object("CLayerCompileCacheRenderer", field(0, PkbRenderer.BILLBOARD),
				text(3, "Library/Distortion_Billboard.pkma"));
		final PkbProgramWriter unknown = new PkbProgramWriter();
		unknown.call("noise", NONE, VOID);
		layer(-1, links(8, bending), links(10, program(INIT, unknown)));
		layer(-1, links(8, bending, billboard()), links(10, storesInverseLifetime(INIT, 0.5f), emits(10)),
				links(7, curve(3)));
		final PkbEffect effect = effect();
		assertTrue(effect.fitsBillboardEngine(), () -> effect.whyUnfit().toString());
		assertEquals(1, PkbDrawn.of(effect.getLayers()).size(), "what bends the picture is no picture itself");
	}

	/** Only what is said of the kind of the renderers. */
	private static List<String> trimmed(final List<String> lines) {
		return Arrays.asList(lines.get(0).replaceFirst("(Made\\.Type=0\\)).*", "$1"));
	}

	@Test
	void whatCannotFitIsNotLookedAtFurther() {
		for (final int rendererClass : new int[] { PkbRenderer.BILLBOARD, PkbRenderer.MESH }) {
			layer(-1, links(8, renderer(rendererClass, PkbRenderer.BLEND_ADD, 0)),
					links(10, storesInverseLifetime(INIT, 0.5f), emits(10)));
		}
		object("CLayerGraphCompileCache", links(2, this.layerSlots), links(3, this.eventSlots));
		final PkbEffect effect = PkbEffect.readToShow(this.builder.build());
		assertTrue(Float.isNaN(effect.getLayers().get(0).getLifetime()));
		assertFalse(effect.fitsBillboardEngine());
		assertFalse(effect.fitsPartly());
		assertEquals(Arrays.asList("layer 1: mesh"), effect.whyUnfit());
	}

	@Test
	void anEffectWithoutAnythingToDrawIsShownAsIt() {
		layer(-1, links(10, storesInverseLifetime(INIT, 0.5f), emits(10)));
		assertNothingToSee(effect());
	}

	private static void assertNothingToSee(final PkbEffect effect) {
		assertTrue(effect.fitsBillboardEngine(), () -> effect.whyUnfit().toString());
		assertTrue(effect.whyUnfit().isEmpty());
		assertTrue(PkbDrawn.of(effect.getLayers()).isEmpty());
	}

	/** An alpha that rises with the share of the life, which an endless particle has nothing of. */
	private static PkbProgramWriter getsVisible() {
		final PkbProgramWriter varying = new PkbProgramWriter();
		final int ratio = register(PkbValue.FLOAT, 0);
		final int color = register(PkbValue.FLOAT4, 1);
		varying.u8(0x43).u32(ratio).u16(varying.external("self.lifeRatio", "float"));
		varying.u8(0x4C, 3).u32(color, ratio, ratio, ratio, ratio);
		return varying.store(color, "n30__Color");
	}

	@Test
	void whatIsNeverSeenIsNotDrawnAndDoesNotKeepTheRestFromIt() {
		layer(-1, links(8, billboard()), links(10, storesInverseLifetime(INIT, 0), emits(1)),
				field(9, program(VARYING, getsVisible())));
		assertNothingToSee(effect());
		layer(-1, links(8, billboard()),
				links(10, storesInverseLifetime(INIT, Float.POSITIVE_INFINITY), emits(1)));
		layer(-1, links(8, billboard()), links(10, storesInverseLifetime(INIT, 0.5f), emits(10)), links(7, curve(3)));
		final PkbEffect effect = effect();
		assertTrue(effect.fitsBillboardEngine(), () -> effect.whyUnfit().toString());
		assertEquals(1, PkbDrawn.of(effect.getLayers()).size());
		assertEquals("layer 0: never seen, as it stays invisible", effect.getNotes().get(0));
		assertEquals("layer 1: never seen, as it lives for no time", effect.getNotes().get(1));
	}

	@Test
	void aRendererIsRead() {
		final int texture = object("CLayerCompileCacheRendererProperty", text(0, "Diffuse.DiffuseMap"),
				text(3, "Textures/Dust.dds"));
		final int atlas = number("Atlas.SubDiv", 4, 2, 0, 0);
		final int softness = number("SoftParticles.SoftnessDistance", 1.5f, 0, 0, 0);
		final int renderer = object("CLayerCompileCacheRenderer", field(0, 2),
				links(2, texture, atlas, softness, 0xFFFFFFFF), text(3, "Library/Materials/Default.pkma"), field(4, 7));
		layer(-1, links(8, renderer, renderer(3, 3, 2)));
		final List<PkbRenderer> renderers = effect().getLayers().get(0).getRenderers();
		final PkbRenderer first = renderers.get(0);
		assertEquals(PkbRenderer.MESH, first.rendererClass);
		assertEquals("Default.pkma", first.material);
		assertEquals("Textures/Dust.dds", first.texture);
		assertEquals(4, first.atlasColumns);
		assertEquals(2, first.atlasRows);
		assertEquals(1.5f, first.softnessDistance);
		assertEquals(7, first.drawOrder);
		assertEquals(PkbRenderer.BLEND_NONE, first.blend);
		assertEquals(PkbRenderer.LIGHT, renderers.get(1).rendererClass);
		assertEquals(PkbRenderer.BLEND_BLEND_ADD, renderers.get(1).blend);
		assertEquals(2, renderers.get(1).billboardMode);
	}

	/** Stores (0, 0, speed * t - t * t) as the position, the speed being the external "speed". */
	private int moves(final boolean stops) {
		final PkbProgramWriter writer = new PkbProgramWriter();
		final int time = register(PkbValue.FLOAT, 0);
		final int speed = register(PkbValue.FLOAT, 1);
		final int left = register(PkbValue.FLOAT, 2);
		final int height = register(PkbValue.FLOAT, 3);
		final int position = register(PkbValue.FLOAT3, 4);
		writer.u8(0x43).u32(time).u16(writer.external("scene.dt", "float"));
		writer.u8(0x43).u32(speed).u16(writer.external("speed", "float"));
		writer.u8(0x72).u32(left, speed, time).u8(0x73).u32(height, left, time);
		writer.u8(0x4C, 2).u32(position, VOID, VOID, height).store(position, "self__Position");
		if (stops) {
			writer.call("noise", NONE, VOID);
		}
		return program(VARYING, writer);
	}

	private int speedAttribute() {
		return object("CLayerCompileCacheAttrib", text(0, "speed"), field(10, 3f, 0f, 0f, 0f));
	}

	@Test
	void theMotionIsFoundFromThePositions() {
		layer(-1, links(3, speedAttribute()), links(10, moves(false)));
		layer(-1, links(3, speedAttribute()), field(9, moves(true)));
		for (final PkbLayer layer : effect().getLayers()) {
			assertArrayEquals(new float[] { 0, 0, 3 }, layer.getVelocity(), 1e-3f);
			assertArrayEquals(new float[] { 0, 0, -2 }, layer.getAcceleration(), 1e-2f);
		}
	}

	@Test
	void withoutAPositionALayerRestsWhenItsProgramRan() {
		layer(-1, field(9, program(VARYING, new PkbProgramWriter())));
		layer(-1, field(9, program(VARYING, new PkbProgramWriter().call("noise", NONE, VOID))));
		final List<PkbLayer> layers = effect().getLayers();
		assertArrayEquals(new float[3], layers.get(0).getVelocity());
		assertArrayEquals(new float[3], layers.get(0).getAcceleration());
		assertNull(layers.get(1).getVelocity());
		assertNull(layers.get(1).getAcceleration());
	}

	@Test
	void aDrawingLayerWithoutARateTakesThatOfItsParent() {
		layer(-1, links(10, emits(60)));
		eventSlot("born", 0);
		layer(0, links(8, billboard()), links(10, storesInverseLifetime(INIT, 1)));
		layer(0);
		final PkbEffect effect = effect();
		final PkbLayer child = effect.getLayers().get(1);
		assertSame(effect.getLayers().get(0), child.getParent());
		assertEquals("born", child.getParentEvent());
		assertEquals(60, child.getRate(), 1e-3f);
		assertTrue(Float.isNaN(effect.getLayers().get(2).getRate()));
		assertTrue(effect.fitsBillboardEngine());
	}

	/** Starts particles with an event, as often as a value is not zero. */
	static PkbProgramWriter starts(final PkbProgramWriter writer, final String event, final int condition) {
		final int slot = writer.external(event, "event");
		final int started = register(PkbValue.INT3, 0);
		return writer.call("trigger", NONE, started, condition).call("initPayload", slot, VOID, VOID, started)
				.call("kick", slot, VOID);
	}

	/** Starts particles with an event at the times of a stream. */
	int startsAt(final String event) {
		final PkbProgramWriter writer = new PkbProgramWriter();
		final int dt = register(PkbValue.FLOAT, 1);
		final int age = register(PkbValue.FLOAT, 2);
		final int back = register(PkbValue.FLOAT, 3);
		final int end = register(PkbValue.FLOAT, 4);
		final int started = register(PkbValue.INT3, 0);
		writer.u8(0x43).u32(dt).u16(writer.external("scene.dt", "float"));
		writer.call("effect.age", NONE, age);
		writer.u8(0x73).u32(back, dt, writer.floats(-1)).u8(0x72).u32(end, age, back);
		final int slot = writer.external(event, "event");
		writer.call("generate", writer.external("stream", "sampler"), started, writer.floats(0), age, end)
				.call("initPayload", slot, VOID, VOID, started).call("kick", slot, VOID);
		return program(FIXED_STEP, writer);
	}

	private void burstingLayer(final int parentEvent, final float inverseLifetime) {
		layer(parentEvent, links(8, billboard()), links(10, storesInverseLifetime(INIT, inverseLifetime)));
	}

	@Test
	void aLayerWithoutARateIsBornWhenItsParentStartsIt() {
		final int times = object("CParticleNodeSamplerData_EventStream", field(10, 3, 0f, 0.01f, 0.51f));
		layer(-1, links(7, sampler("stream", times)), links(10, startsAt("born")));
		eventSlot("born", 0);
		burstingLayer(0, 1);
		final PkbEffect effect = effect();
		final PkbLayer layer = effect.getLayers().get(1);
		assertEquals(0, layer.getRate());
		assertEquals(2, layer.bursts.size());
		assertEquals(0, layer.bursts.get(0).time);
		assertEquals(2, layer.bursts.get(0).amount);
		assertEquals(0.5f, layer.bursts.get(1).time, 0.02f);
		assertEquals(1, layer.bursts.get(1).amount);
		assertTrue(effect.fitsBillboardEngine());
	}

	@Test
	void whatComesAtTimesDoesNotComeAgainAndAgain() {
		final int times = object("CParticleNodeSamplerData_EventStream", field(10, 3, 0f, 0.01f, 1.51f));
		layer(-1, links(7, sampler("stream", times)), links(10, startsAt("born")));
		eventSlot("born", 0);
		burstingLayer(0, 1);
		final PkbLayer layer = effect().getLayers().get(1);
		assertNotNull(layer.bursts, "one falls into the second that tells the rate of others");
		assertEquals(2, layer.bursts.size());
		assertEquals(1.5f, layer.bursts.get(1).time, 0.02f);
	}

	/** A layer that lives for 4 seconds, and starts particles from that share of its life on. */
	private PkbLayer startedLate(final int identifier, final float shareOfLife) {
		final PkbProgramWriter writer = new PkbProgramWriter();
		final int ratio = register(PkbValue.FLOAT, 1);
		final int scaled = register(PkbValue.FLOAT, 3);
		final int late = register(PkbValue.INT, 4);
		writer.u8(0x43).u32(ratio).u16(writer.external("self.lifeRatio", "float"));
		writer.u8(0x73).u32(scaled, ratio, writer.floats(1 / shareOfLife));
		// whole numbers leave out the fraction
		writer.u8(0x4B).u32(late, scaled);
		layer(-1, links(10, storesInverseLifetime(INIT, 0.25f),
				program(identifier, starts(writer, "__e_Child 1", late))));
		eventSlot("__e_Child 1", 0);
		burstingLayer(0, 1);
		final PkbEffect effect = effect();
		assertTrue(effect.fitsBillboardEngine(), effect.whyUnfit().toString());
		return effect.getLayers().get(1);
	}

	@Test
	void aParentIsWatchedOverItsWholeLife() {
		final PkbBurst burst = startedLate(FIXED_STEP, 0.75f).bursts.get(0);
		assertEquals(3, burst.time, 0.05f);
		assertEquals(1, burst.duration, 0.05f);
		assertEquals(30, burst.amount, 1.5f);
	}

	@Test
	void aParentStartsParticlesInItsVaryingProgramToo() {
		assertEquals(3, startedLate(VARYING, 0.75f).bursts.get(0).time, 0.05f);
	}

	@Test
	void whatAParentStartsInItsLastMomentCounts() {
		final PkbBurst burst = startedLate(FIXED_STEP, 1).bursts.get(0);
		assertEquals(4, burst.time);
		assertEquals(0, burst.duration);
	}

	/** Emits so many a second and starts particles with an event for them. */
	private int streams(final String event, final float perSecond) {
		final PkbProgramWriter writer = new PkbProgramWriter();
		final int dt = register(PkbValue.FLOAT, 1);
		final int left = register(PkbValue.FLOAT, 2);
		final int started = register(PkbValue.INT3, 0);
		writer.u8(0x43).u32(left).u16(writer.external("left", "float"));
		writer.u8(0x43).u32(dt).u16(writer.external("scene.dt", "float"));
		writer.u8(0x72).u32(left, left, dt).store(left, "left");
		final int slot = writer.external(event, "event");
		writer.call("generate", NONE, started, writer.floats(0), dt, writer.floats(1 / perSecond))
				.call("initPayload", slot, VOID, VOID, started).call("kick", slot, VOID);
		return program(FIXED_STEP, writer);
	}

	/** A steady layer, each particle of which leaves some when it dies. */
	private PkbLayer leftByAStream(final float perSecond, final float inverseLifetime) {
		layer(-1, links(10, streams("born", perSecond)));
		eventSlot("born", 0);
		final PkbProgramWriter dying = new PkbProgramWriter();
		final int ratio = register(PkbValue.FLOAT, 1);
		dying.u8(0x43).u32(ratio).u16(dying.external("self.lifeRatio", "float"));
		layer(0, links(10, storesInverseLifetime(INIT, 4), program(FIXED_STEP, starts(dying, "OnDeath", ratio))));
		eventSlot("OnDeath", 1);
		burstingLayer(1, inverseLifetime);
		final PkbEffect effect = effect();
		assertTrue(effect.fitsBillboardEngine(), effect.whyUnfit().toString());
		return effect.getLayers().get(2);
	}

	@Test
	void particlesThatASteadyLayerLeavesComeSteadilyToo() {
		final PkbLayer layer = leftByAStream(60, 1);
		assertEquals(1, layer.bursts.size());
		assertEquals(0.25f, layer.bursts.get(0).time, 1e-3f);
		assertEquals(Float.POSITIVE_INFINITY, layer.bursts.get(0).duration);
		assertEquals(60, layer.bursts.get(0).amount, 1);
	}

	@Test
	void particlesThatOthersStartAreThinnedWhenTooManyLive() {
		assertEquals(100, leftByAStream(600, 0.2f).bursts.get(0).amount, 1, "each lives 5 seconds");
	}

	@Test
	void aLayerBornFromADeathComesAtTheEndOfItsParentsLife() {
		final int times = object("CParticleNodeSamplerData_EventStream", field(10, 3, 0f, 0.01f, 0.51f));
		layer(-1, links(7, sampler("stream", times)), links(10, startsAt("born")));
		eventSlot("born", 0);
		final PkbProgramWriter dying = new PkbProgramWriter();
		final int ratio = register(PkbValue.FLOAT, 1);
		dying.u8(0x43).u32(ratio).u16(dying.external("self.lifeRatio", "float"));
		layer(0, links(8, billboard()), links(10, storesInverseLifetime(INIT, 4),
				program(FIXED_STEP, starts(dying, "OnDeath", ratio))));
		eventSlot("OnDeath", 1);
		burstingLayer(1, 1);
		final PkbEffect effect = effect();
		final List<PkbBurst> bursts = effect.getLayers().get(2).bursts;
		assertEquals(0.25f, bursts.get(0).time);
		assertEquals(2, bursts.get(0).amount, "each of the parent's particles leaves one");
		assertEquals(0.75f, bursts.get(1).time, 0.02f);
		assertTrue(effect.fitsBillboardEngine());
	}

	@Test
	void aLayerThatNothingIsKnownToStartDoesNotFit() {
		final PkbProgramWriter quiet = new PkbProgramWriter();
		quiet.call("trigger", NONE, VOID, quiet.ints(0));
		layer(-1, links(10, program(FIXED_STEP, quiet)));
		eventSlot("born", 0);
		burstingLayer(0, 1);
		eventSlot("OnDeath", 0);
		burstingLayer(1, 1);
		final PkbEffect effect = effect();
		assertNull(effect.getLayers().get(1).bursts);
		assertNull(effect.getLayers().get(2).bursts);
		assertFalse(effect.fitsBillboardEngine());
	}

	@Test
	void endlessParticlesOfABurstFitWhenTheyComeAtTheStart() {
		final PkbProgramWriter once = new PkbProgramWriter();
		final int start = once.ints(1);
		layer(-1, links(10, program(INIT, starts(once, "born", start)), program(FIXED_STEP, new PkbProgramWriter())));
		eventSlot("born", 0);
		final PkbProgramWriter quiet = new PkbProgramWriter();
		quiet.call("trigger", NONE, VOID, quiet.ints(0));
		layer(0, links(8, billboard()), links(10, storesInverseLifetime(INIT, 0), program(FIXED_STEP, quiet)));
		final PkbEffect effect = effect();
		assertEquals(1, effect.getLayers().get(1).getEndlessCount());
		assertTrue(effect.fitsBillboardEngine());
	}

	/** An endless layer, whose alpha is what the parent sends times an attribute, and whose size is a scene value. */
	@Test
	void anInvisibleLayerTellsWhatItWaitsFor() {
		final PkbProgramWriter sending = new PkbProgramWriter();
		final int slot = sending.external("born", "event");
		final int power = register(PkbValue.FLOAT, 0);
		final int element = register(PkbValue.INT, 1);
		sending.u8(0x43).u32(power).u16(sending.external("Power", "float"));
		sending.call("buildPayloadElement", slot, element, VOID, power, power, sending.ints(0));
		sending.call("appendPayload", slot, VOID, VOID, sending.ints(0), element).call("kick", slot, VOID);
		layer(-1, links(3, attribute("Power", 0)), links(5, event("born", "Strength")),
				links(10, program(INIT, sending), emits(1)));
		eventSlot("born", 0);
		final PkbProgramWriter init = new PkbProgramWriter();
		final int received = register(PkbValue.FLOAT, 0);
		final int shown = register(PkbValue.FLOAT, 1);
		final int color = register(PkbValue.FLOAT4, 2);
		init.call("extractPayloadElementF1", NONE, received, init.ints(0));
		init.u8(0x43).u32(shown).u16(init.external("Shown", "float")).u8(0x73).u32(received, received, shown);
		init.u8(0x4C, 3).u32(color, init.floats(1), init.floats(0.5f), init.floats(0.25f), received);
		init.store(color, "n30__Color").store(init.floats(0), "self.invLife");
		final int ratio = register(PkbValue.FLOAT, 3);
		init.u8(0x43).u32(ratio).u16(init.external("self.lifeRatio", "float")).store(ratio, "n30__Size");
		layer(0, links(8, billboard()), links(3, attribute("Shown", 1)), field(12, event("root", "Strength")),
				links(10, program(INIT, init)));
		final String why = effect().whyUnfit().get(0);
		assertTrue(why.contains("endless and born invisible (alpha 0.0: (parent field Strength * attribute Shown = "),
				why);
		assertTrue(why.contains("parent field Strength = attribute Power = "), why);
		assertTrue(why.contains("size 0.0: self.lifeRatio)"), why);
	}

	/**
	 * An endless layer whose alpha follows a curve over the first second of the effect's age, divided by the age where
	 * that is asked for, and is gone half a second after the effect stopped.
	 */
	private PkbLayer comingAndGoing(final boolean dividedByAge, final boolean fades) {
		return comesAndGoes(dividedByAge, fades).getLayers().get(0);
	}

	PkbEffect comesAndGoes(final boolean dividedByAge, final boolean fades) {
		final PkbProgramWriter init = new PkbProgramWriter();
		init.store(init.floats(0), "self.invLife").store(init.floats(0), "gone");
		final PkbProgramWriter varying = new PkbProgramWriter();
		final int age = register(PkbValue.FLOAT, 0);
		final int running = register(PkbValue.BOOL, 1);
		final int alpha = register(PkbValue.FLOAT, 2);
		final int gone = register(PkbValue.FLOAT, 3);
		final int dt = register(PkbValue.FLOAT, 4);
		final int left = register(PkbValue.FLOAT, 5);
		final int color = register(PkbValue.FLOAT4, 6);
		varying.call("effect.age", NONE, age).call("effect.isRunning", NONE, running);
		if (dividedByAge) {
			varying.u8(0x74).u32(alpha, age, age);
		}
		else {
			varying.call("sample", varying.external("curve", "sampler"), alpha, age);
		}
		varying.u8(0x43).u32(dt).u16(varying.external("scene.dt", "float"));
		varying.u8(0x52).u32(dt, dt, varying.floats(0), running);
		varying.u8(0x43).u32(gone).u16(varying.external("gone", "float"));
		varying.u8(0x71).u32(gone, gone, dt).store(gone, "gone");
		varying.u8(0x75).u32(left, gone, varying.floats(-2), varying.floats(1));
		if (fades) {
			varying.u8(0x52).u32(alpha, left, alpha, running);
		}
		varying.u8(0x4C, 3).u32(color, varying.floats(1), varying.floats(1), varying.floats(1), alpha);
		varying.store(color, "n30__Color").store(varying.floats(4), "n30__Size");
		layer(-1, links(8, billboard()), links(7, curve(2)), links(10, program(INIT, init), emits(1)),
				field(9, program(VARYING, varying)));
		final PkbEffect effect = effect();
		assertTrue(effect.fitsBillboardEngine(), () -> effect.whyUnfit().toString());
		return effect;
	}

	@Test
	void anEndlessParticleComesAndGoesWithTheEffect() {
		final ParticleLook look = comingAndGoing(false, true).getLook().drawn;
		assertEquals(1, look.getStartSeconds(), 0.05f);
		assertEquals(0.5f, look.getStopSeconds(), 0.05f);
		final float all = look.getStartSeconds() + look.getStopSeconds();
		assertEquals(0, look.getAlpha().at(0, 0), 0.05f);
		assertEquals(0.5f, look.getAlpha().at(0.5f / all, 0), 0.05f);
		assertEquals(1, look.getAlpha().at(look.getStartSeconds() / all, 0), 0.05f);
		assertEquals(0.5f, look.getAlpha().at((look.getStartSeconds() + 0.25f) / all, 0), 0.05f);
		assertEquals(0, look.getAlpha().at(1, 0), 0.01f);
		assertEquals(4, look.getSize().at(0.5f, 0), 1e-4f);
	}

	@Test
	void anEndlessParticleThatDoesNotFadeGoesAtOnce() {
		final ParticleLook look = comingAndGoing(false, false).getLook().drawn;
		assertEquals(1, look.getStartSeconds(), 0.05f);
		assertEquals(0, look.getStopSeconds());
	}

	@Test
	void whatIsNoNumberAtBirthIsWhatItIsAStepLater() {
		final ParticleLook look = comingAndGoing(true, false).getLook().drawn;
		assertFalse(look.isOfEffect());
		assertEquals(1, look.getAlpha().at(0, 0));
	}

	@Test
	void anEventThatIsNeverSeenTellsTheParentsCondition() {
		final PkbProgramWriter writer = new PkbProgramWriter();
		final int wind = register(PkbValue.FLOAT, 1);
		final int strong = register(PkbValue.BOOL, 2);
		writer.u8(0x43).u32(wind).u16(writer.external("Wind", "float"));
		writer.u8(0x4E, 14).u32(strong, wind, writer.floats(5));
		layer(-1, links(3, attribute("Wind", 1)), links(10, program(FIXED_STEP, starts(writer, "__e_Child 1", strong))));
		eventSlot("__e_Child 1", 0);
		burstingLayer(0, 1);
		assertEquals("layer 1: rate 0, event __e_Child 1 of the parent never seen (started: one when (attribute Wind = "
				+ "1 > 5) from attribute Wind = 1; the parent lives for an unknown time, never stored)", effect().whyUnfit().get(0));
	}

	/** Calls a function that is not supported, whose result is in the register. */
	private static PkbProgramWriter asksForShape(final PkbProgramWriter writer, final int into) {
		return writer.call("projectPCoords", writer.external("body", "sampler"), into, writer.floats(1, 2, 3));
	}

	@Test
	void whatDoesNotHangOnAnUnknownPlaceIsStillKnown() {
		final PkbProgramWriter writer = new PkbProgramWriter();
		final int found = register(PkbValue.FLOAT3, 5);
		final int element = register(PkbValue.INT, 6);
		final int slot = writer.external("born", "event");
		asksForShape(writer, found).store(found, "Place");
		writer.call("buildPayloadElement", slot, element, VOID, found, found, writer.ints(0));
		writer.call("appendPayload", slot, VOID, VOID, writer.ints(0), element);
		layer(-1, links(5, event("born", "Place")), links(10, storesInverseLifetime(INIT, 1),
				program(FIXED_STEP, starts(writer, "born", writer.ints(1)))));
		eventSlot("born", 0);
		final PkbProgramWriter init = new PkbProgramWriter();
		final int received = register(PkbValue.FLOAT3, 0);
		init.call("extractPayloadElementF3", NONE, received, init.ints(0)).store(received, "start");
		init.store(init.floats(0.5f), "self.invLife");
		final PkbProgramWriter varying = new PkbProgramWriter();
		varying.u8(0x43).u32(received).u16(varying.external("start", "float3")).store(received, "self__Position");
		layer(0, field(12, event("root", "Place")), links(8, billboard()),
				links(10, program(INIT, init), nothingEmitted()), field(9, program(VARYING, varying)));
		final PkbEffect effect = effect();
		assertTrue(effect.fitsBillboardEngine(), () -> effect.whyUnfit().toString());
		assertEquals(30, effect.getLayers().get(1).bursts.get(0).amount, 1);
		assertTrue(effect.getNotes().toString().contains("does not fly, as its way is unknown"));
	}

	/** An event slot that starts the layers of these slots. */
	private void startingSlot(final String name, final int parentLayer, final Integer... targets) {
		this.eventSlots.add(object("CLayerGraphCompileCache_EventSlot", text(0, name), field(1, parentLayer),
				links(2, targets)));
	}

	private PkbEffect effectWithEntries(final Integer... entries) {
		object("CLayerGraphCompileCache", links(1, entries), links(2, this.layerSlots), links(3, this.eventSlots));
		return PkbEffect.read(this.builder.build());
	}

	/** Emits nothing, or with a parent event what that starts. */
	private void quietLayer(final int... parentEvents) {
		final int layer = object("CLayerCompileCache", links(8, billboard()),
				links(10, storesInverseLifetime(INIT, 0.5f)));
		final Integer[] parents = Arrays.stream(parentEvents).boxed().toArray(Integer[]::new);
		this.layerSlots.add(object("CLayerGraphCompileCache_LayerSlot", field(0, layer), links(1, parents)));
	}

	@Test
	void theEntryWhoseEventNoLayerSendsStartsTheEffectAndTheOthersOnlyNameEvents() {
		final PkbProgramWriter starting = new PkbProgramWriter();
		final int emitter = object("CLayerCompileCache",
				links(10, storesInverseLifetime(INIT, 1), program(FIXED_STEP, starts(starting, "Signal", starting.ints(4)))));
		this.layerSlots.add(object("CLayerGraphCompileCache_LayerSlot", field(0, emitter), links(1, 0)));
		quietLayer(1);
		quietLayer();
		startingSlot("", -1, 0);
		startingSlot("Signal", 0, 1);
		// neither the empty name nor the first event slot is told
		final int first = object("CLayerGraphCompileCache_EntrySlot");
		final int named = object("CLayerGraphCompileCache_EntrySlot", text(0, "Root"), field(1, 1));
		final PkbEffect effect = effectWithEntries(first, named);
		assertTrue(effect.getLayers().get(0).isStarted);
		assertTrue(effect.getLayers().get(1).isStarted);
		assertFalse(effect.getLayers().get(2).isStarted);
		assertTrue(effect.getLayers().get(0).isEntry);
		assertFalse(effect.getLayers().get(1).isEntry);
		assertTrue(effect.getNotes().contains("layer 2: started by nothing"), () -> effect.getNotes().toString());
	}

	@Test
	void aLayerThatTheEffectStartsHasOneParticleWhateverTheNameOfTheEntry() {
		quietLayer(0);
		startingSlot("", -1, 0);
		final PkbEffect effect = effectWithEntries(
				object("CLayerGraphCompileCache_EntrySlot", text(0, "miniExplode1")));
		assertTrue(effect.fitsBillboardEngine(), () -> effect.whyUnfit().toString());
		assertEquals(1, PkbDrawn.of(effect.getLayers()).size());
		final List<PkbBurst> bursts = effect.getLayers().get(0).bursts;
		assertEquals(1, bursts.size());
		assertEquals(0, bursts.get(0).time);
		assertEquals(1, bursts.get(0).amount);
	}

	@Test
	void anEffectOfWhichNothingIsStartedDoesNotDraw() {
		quietLayer();
		startingSlot("", -1);
		final PkbEffect effect = effectWithEntries(object("CLayerGraphCompileCache_EntrySlot"));
		assertFalse(effect.fitsBillboardEngine());
		assertEquals(Collections.singletonList("nothing draws"), effect.whyUnfit());
	}

	@Test
	void whatHangsOnAnUnknownPlaceStaysUnknown() {
		final PkbProgramWriter writer = new PkbProgramWriter();
		final int found = register(PkbValue.FLOAT3, 5);
		final int far = register(PkbValue.FLOAT, 6);
		asksForShape(writer, found).u8(0x50, 29).u32(far, found, found);
		layer(-1, links(10, storesInverseLifetime(INIT, 1), program(FIXED_STEP, starts(writer, "born", far))));
		eventSlot("born", 0);
		burstingLayer(0, 1);
		final PkbProgramWriter varying = new PkbProgramWriter();
		asksForShape(varying, found).store(found, "n30__Axis");
		layer(-1, links(8, renderer(PkbRenderer.BILLBOARD, PkbRenderer.BLEND_ADD, PkbRenderer.AXIAL)),
				links(10, storesInverseLifetime(INIT, 0.5f), emits(10)), field(9, program(VARYING, varying)));
		final List<String> why = effect().whyUnfit();
		assertEquals(2, why.size(), why.toString());
		assertTrue(why.get(0).contains("event born of the parent never seen, stopped at projectPCoords")
				|| why.get(0).contains("how many the parent starts unknown"), why.get(0));
		assertTrue(why.get(1).startsWith("layer 2: first axis unknown"), why.get(1));
	}

	@Test
	void whatIsSentUnderAnUnknownNameIsNotTakenForZero() {
		final PkbProgramWriter writer = new PkbProgramWriter();
		final int slot = writer.external("born", "event");
		final int element = register(PkbValue.INT, 1);
		writer.call("buildPayloadElement", slot, element, VOID, writer.floats(4), writer.floats(4), writer.ints(0));
		writer.call("appendPayload", slot, VOID, VOID, writer.ints(3), element).call("kick", slot, VOID);
		layer(-1, links(5, event("born", "Other")), links(10, program(FIXED_STEP, writer)));
		eventSlot("born", 0);
		receiver(0);
		assertTrue(Float.isNaN(effect().getLayers().get(1).getLifetime()));
	}

	/** A parent that starts particles when a random number is above a bound, which that of the first one is not. */
	private PkbLayer startedByChance(final float parentInverseLife, final int count) {
		final PkbProgramWriter writer = new PkbProgramWriter();
		final int chance = register(PkbValue.FLOAT, 1);
		final int started = register(PkbValue.INT3, 0);
		final int slot = writer.external("__e_Child", "event");
		writer.call("rand", NONE, chance, writer.floats(-count), writer.floats(count));
		writer.call("generate", NONE, started, writer.floats(0.9999f), chance, writer.floats(1))
				.call("initPayload", slot, VOID, VOID, started).call("kick", slot, VOID);
		layer(-1, links(10, storesInverseLifetime(INIT, parentInverseLife), program(FIXED_STEP, writer)));
		eventSlot("__e_Child", 0);
		burstingLayer(0, 1);
		final PkbEffect effect = effect();
		assertTrue(effect.fitsBillboardEngine(), () -> effect.whyUnfit().toString());
		assertEquals(count == 1, effect.getNotes().toString().contains("always there"));
		return effect.getLayers().get(1);
	}

	@Test
	void whatOnlySomeParentsStartIsCountedInTheMean() {
		final PkbBurst one = startedByChance(Float.POSITIVE_INFINITY, 1).bursts.get(0);
		assertEquals(0, one.time);
		assertEquals(1, one.amount, 1e-3f);
	}

	@Test
	void theChanceMayBeDrawnWhenTheParentIsBorn() {
		final PkbProgramWriter born = new PkbProgramWriter();
		final int chance = register(PkbValue.FLOAT, 0);
		born.call("rand", NONE, chance, born.floats(-40), born.floats(40)).store(chance, "chance");
		born.store(born.floats(Float.POSITIVE_INFINITY), "self.invLife");
		final PkbProgramWriter writer = new PkbProgramWriter();
		final int started = register(PkbValue.INT3, 1);
		final int slot = writer.external("__e_Child", "event");
		writer.u8(0x43).u32(chance).u16(writer.external("chance", "float"));
		writer.call("generate", NONE, started, writer.floats(0.9999f), chance, writer.floats(1))
				.call("initPayload", slot, VOID, VOID, started).call("kick", slot, VOID);
		layer(-1, links(10, program(INIT, born), program(FIXED_STEP, writer)));
		eventSlot("__e_Child", 0);
		burstingLayer(0, 1);
		assertEquals(10, effect().getLayers().get(1).bursts.get(0).amount, 2);
	}

	@Test
	void manyThatOnlySomeParentsStartAreFewer() {
		assertEquals(10, startedByChance(Float.POSITIVE_INFINITY, 40).bursts.get(0).amount, 2, "a quarter of 40");
	}

	@Test
	void whatAParentWithoutALifeLeavesAtItsDeathIsBornAtOnce() {
		final PkbProgramWriter dying = new PkbProgramWriter();
		layer(-1, links(10, storesInverseLifetime(INIT, Float.POSITIVE_INFINITY),
				program(FIXED_STEP, starts(dying, "OnDeath", dying.ints(1)))));
		eventSlot("OnDeath", 0);
		layer(0, links(8, billboard()), links(10, storesInverseLifetime(INIT, 0.5f), nothingEmitted()));
		final PkbEffect effect = effect();
		assertTrue(effect.fitsBillboardEngine(), () -> effect.whyUnfit().toString());
		assertEquals(0, effect.getLayers().get(1).bursts.get(0).time);
	}

	/** The file has no bound for them. */
	@Test
	void parentsThatNeverEndStartNoMoreThanCanBeDrawn() {
		final PkbLayer many = ofEndlessParents(13, 258, 0.5f);
		assertEquals(250, many.countBornOfParents(), 1);
		assertEquals(0, many.bursts == null ? 0 : many.bursts.get(0).time, 0.1f);
	}

	@Test
	void fewOfThemBecomeMoreWithTheirParents() {
		final PkbLayer few = ofEndlessParents(1, 5, 1);
		assertEquals(40, few.countBornOfParents(), 6, "of the parents of eight seconds");
		assertTrue(few.bursts.size() > 1);
		assertTrue(few.bursts.get(0).amount < 10);
	}

	/** Has so many come a second, what is left of one step for the next. */
	private int comes(final String event, final float perSecond) {
		final PkbProgramWriter writer = new PkbProgramWriter();
		final int dt = register(PkbValue.FLOAT, 1);
		final int rest = register(PkbValue.FLOAT, 2);
		final int started = register(PkbValue.INT3, 0);
		writer.u8(0x43).u32(dt).u16(writer.external("scene.dt", "float"));
		writer.u8(0x43).u32(rest).u16(writer.external("rest", "float"));
		writer.call("generate", NONE, started, rest, dt, writer.floats(1 / perSecond)).store(started, "rest");
		final int slot = writer.external(event, "event");
		writer.call("initPayload", slot, VOID, VOID, started).call("kick", slot, VOID);
		return program(FIXED_STEP, writer);
	}

	private PkbLayer ofEndlessParents(final float parents, final float started, final float inverseLife) {
		layer(-1, links(10, storesInverseLifetime(INIT, 0), comes("born", parents)));
		eventSlot("born", 0);
		layer(0, links(10, storesInverseLifetime(INIT, 0), comes("again", started)));
		eventSlot("again", 1);
		layer(1, links(8, billboard()), links(10, storesInverseLifetime(INIT, inverseLife), nothingEmitted()));
		final PkbEffect effect = effect();
		assertTrue(effect.fitsBillboardEngine(), () -> effect.whyUnfit().toString());
		return effect.getLayers().get(2);
	}

	@Test
	void parentsThatNeverEndAreCounted() {
		layer(-1, links(10, storesInverseLifetime(INIT, 0), streams("born", 60)));
		eventSlot("born", 0);
		layer(0, links(10, storesInverseLifetime(INIT, 0), streams("again", 30)));
		eventSlot("again", 1);
		layer(1, links(8, billboard()), links(10, nothingEmitted()));
		final String why = effect().whyUnfit().toString();
		assertTrue(why.matches(".*more and more parents start them: [56]\\d\\.\\d+ parents a second, which never die, "
				+ "each start [23]\\d\\.\\d+ a second.*"), why);
	}

	private PkbDrawn endlessOfEndless(final float parents, final float children) {
		layer(-1, links(10, storesInverseLifetime(INIT, 0), streams("born", parents)));
		eventSlot("born", 0);
		layer(0, links(10, storesInverseLifetime(INIT, 0), streams("again", children)));
		eventSlot("again", 1);
		layer(1, links(8, billboard()), links(10, storesInverseLifetime(INIT, 0), nothingEmitted()));
		final PkbEffect effect = effect();
		assertTrue(effect.fitsBillboardEngine(), () -> effect.whyUnfit().toString());
		assertTrue(effect.getNotes().toString().contains("no more than a set number"));
		return PkbDrawn.of(effect.getLayers()).get(0);
	}

	@Test
	void childrenThatNeverDieOfMoreAndMoreParentsAreAsManyAsInTheFirstSecond() {
		final List<PkbBurst> ten = Collections.singletonList(new PkbBurst(0.5f, Float.POSITIVE_INFINITY, 10));
		final List<PkbBurst> born = PkbBurst.combineAtStart(ten, ten, 250);
		assertEquals(1, born.size());
		assertEquals(1, born.get(0).time, "with the first of them");
		assertEquals(50, born.get(0).amount, 0.1);
		assertEquals(250, endlessOfEndless(60, 30).endlessCount);
	}

	@Test
	void whatLooksForTheGroundIsDrawnAsWithoutOne() {
		final PkbProgramWriter varying = new PkbProgramWriter();
		final int hit = register(PkbValue.FLOAT4, 0);
		varying.call("scene.intersect", NONE, hit, varying.floats(0, 0, 5), varying.floats(0, 0, -1), varying.floats(9));
		varying.u8(0x72).u32(hit, varying.floats(1, 1, 1, 1), hit).store(varying.floats(3), "n30__Size");
		layer(-1, links(8, billboard()), links(10, storesInverseLifetime(INIT, 0.5f), emits(10)),
				field(9, program(VARYING, varying)));
		final PkbEffect effect = effect();
		assertTrue(effect.fitsBillboardEngine(), () -> effect.whyUnfit().toString());
		assertTrue(effect.getNotes().toString().contains("as if no ground was near"));
	}

	@Test
	void aLongConditionIsToldInParts() {
		final PkbProgramWriter writer = new PkbProgramWriter();
		final int wind = register(PkbValue.FLOAT, 1);
		final int sum = register(PkbValue.FLOAT, 2);
		final int strong = register(PkbValue.BOOL, 3);
		writer.u8(0x43).u32(wind).u16(writer.external("Wind", "float"));
		writer.u8(0x43).u32(sum).u16(writer.external("Wind", "float"));
		for (int i = 2; i < 12; i++) {
			writer.u8(0x75).u32(sum, sum, wind, writer.floats(i));
		}
		writer.u8(0x4E, 12).u32(strong, sum, writer.floats(5));
		layer(-1, links(3, attribute("Wind", 1)), links(10, program(FIXED_STEP, starts(writer, "__e_Child 1", strong))));
		eventSlot("__e_Child 1", 0);
		burstingLayer(0, 1);
		final String why = effect().whyUnfit().get(0);
		assertFalse(why.contains("something"), why);
		assertTrue(why.matches(".*one when \\(+part\\w+ .* < 5\\) where part\\w+ = .* \\+ 2\\).*"), why);
	}

	/** Starts particles for each stretch of the way between two steps, as the trails of the game's files do. */
	int startsAlongWay(final String event, final float stretch) {
		final PkbProgramWriter writer = new PkbProgramWriter();
		final int started = register(PkbValue.INT3, 0);
		final int now = register(PkbValue.FLOAT3, 1);
		final int before = register(PkbValue.FLOAT3, 2);
		final int square = register(PkbValue.FLOAT, 3);
		final int slot = writer.external(event, "event");
		writer.call("xform_l2w_f_masked", NONE, now, writer.floats(0, 0, 0), writer.ints(17));
		writer.u8(0x43).u32(before).u16(writer.external("before", "float3")).store(now, "before");
		writer.u8(0x72).u32(before, now, before).u8(0x50, 29).u32(square, before, before);
		writer.u8(0x4F, 0).u32(square, square);
		final int rest = register(PkbValue.FLOAT, 4);
		writer.u8(0x43).u32(rest).u16(writer.external("rest", "float"));
		writer.call("generate", NONE, started, rest, square, writer.floats(stretch))
				.call("initPayload", slot, VOID, VOID, started).call("kick", slot, VOID).store(started, "rest");
		return program(FIXED_STEP, writer);
	}

	/** Adds the wind at a place, as one of its samplers has it, to a vector. */
	private static PkbProgramWriter addsWind(final PkbProgramWriter writer, final int vector) {
		final int wind = register(PkbValue.FLOAT3, 9);
		return writer.call("sample", writer.external("turbulence", "sampler"), wind, vector).u8(0x71).u32(vector,
				vector, wind);
	}

	@Test
	void anAxisThatTheWindTurnsIsShownAsWithoutOne() {
		final PkbProgramWriter varying = new PkbProgramWriter();
		final int axis = register(PkbValue.FLOAT3, 1);
		varying.u8(0x71).u32(axis, varying.floats(1, 0, 0), varying.floats(0, 2, 0));
		final PkbEffect effect = lying(PkbRenderer.AXIAL, new PkbProgramWriter(),
				addsWind(varying, axis).store(axis, "n30__Axis"));
		assertArrayEquals(new float[] { 1, 2, 0 }, axis(shape(effect), 0), 1e-4f);
		assertTrue(effect.getNotes().toString().contains("as if its wind was still"), effect.getNotes()::toString);
	}

	@Test
	void anAxisThatIsNothingButWindDoesNotFit() {
		final PkbProgramWriter varying = new PkbProgramWriter();
		final int axis = register(PkbValue.FLOAT3, 1);
		varying.u8(0x71).u32(axis, varying.floats(0, 0, 0), varying.floats(0, 0, 0));
		final PkbEffect effect = lying(PkbRenderer.AXIAL, new PkbProgramWriter(),
				addsWind(varying, axis).store(axis, "n30__Axis"));
		assertTrue(effect.whyUnfit().get(0).contains("first axis unknown"), effect.whyUnfit()::toString);
	}

	/** Starts particles for the way that a place covers, which flies a unit in a second and is moved by the wind. */
	@Test
	void whatIsLeftOnAWayThatTheWindBendsIsCountedWithoutIt() {
		final PkbProgramWriter writer = new PkbProgramWriter();
		final int time = register(PkbValue.FLOAT, 1);
		final int now = register(PkbValue.FLOAT3, 2);
		final int before = register(PkbValue.FLOAT3, 3);
		final int length = register(PkbValue.FLOAT, 4);
		final int rest = register(PkbValue.FLOAT, 5);
		final int started = register(PkbValue.INT3, 0);
		writer.u8(0x43).u32(time).u16(writer.external("self.lifeRatio", "float")).u8(0x6F).u32(now, time);
		writer.u8(0x73).u32(now, now, writer.floats(2, 0, 0));
		addsWind(writer, now);
		writer.u8(0x43).u32(before).u16(writer.external("before", "float3")).store(now, "before");
		writer.u8(0x72).u32(before, now, before).u8(0x50, 29).u32(length, before, before).u8(0x4F, 0).u32(length, length);
		writer.u8(0x43).u32(rest).u16(writer.external("rest", "float"));
		final int slot = writer.external("__e_Trail", "event");
		writer.call("generate", NONE, started, rest, length, writer.floats(0.1f))
				.call("initPayload", slot, VOID, VOID, started).call("kick", slot, VOID).store(started, "rest");
		layer(-1, links(10, storesInverseLifetime(INIT, 0.5f), program(FIXED_STEP, writer)));
		eventSlot("__e_Trail", 0);
		burstingLayer(0, 1);
		final PkbEffect effect = effect();
		assertTrue(effect.fitsBillboardEngine(), () -> effect.whyUnfit().toString());
		float total = 0;
		for (final PkbBurst burst : effect.getLayers().get(1).bursts) {
			total += burst.isStream() ? burst.amount * burst.duration : burst.amount;
		}
		assertEquals(20, total, 1.5f, "two units, one for each tenth");
		assertTrue(effect.getNotes().toString().contains("layer 1: as if its wind was still"),
				effect.getNotes()::toString);
	}

	@Test
	void aTrailBesideTheEffectTowardsTheViewerIsBornAlongTheWay() {
		final PkbProgramWriter init = new PkbProgramWriter();
		final PkbProgramWriter fixed = new PkbProgramWriter();
		final int started = register(PkbValue.INT3, 0);
		final int now = register(PkbValue.FLOAT3, 1);
		final int before = register(PkbValue.FLOAT3, 2);
		final int square = register(PkbValue.FLOAT, 3);
		final int rest = register(PkbValue.FLOAT, 4);
		final int all = register(PkbValue.FLOAT3, 5);
		for (final PkbProgramWriter writer : new PkbProgramWriter[] { init, fixed }) {
			writer.call("view.position", NONE, now, writer.ints(0));
			writer.call("xform_w2l_f_masked", NONE, now, now, writer.ints(67)).u8(0x50, 29).u32(square, now, now);
			writer.u8(0x4F, 1).u32(square, square).u8(0x6F).u32(all, square).u8(0x73).u32(now, now, all);
			writer.call("xform_l2w_f_masked", NONE, now, now, writer.ints(19));
			writer.u8(0x43).u32(before).u16(writer.external("before", "float3")).store(now, "before");
		}
		init.store(init.floats(0), "self.invLife");
		fixed.u8(0x72).u32(before, now, before).u8(0x50, 29).u32(square, before, before).u8(0x4F, 0).u32(square, square);
		fixed.u8(0x43).u32(rest).u16(fixed.external("rest", "float"));
		final int slot = fixed.external("__e_Trail", "event");
		fixed.call("generate", NONE, started, rest, square, fixed.floats(0.05f))
				.call("initPayload", slot, VOID, VOID, started).call("kick", slot, VOID).store(started, "rest");
		layer(-1, links(10, program(INIT, init), program(FIXED_STEP, fixed)));
		eventSlot("__e_Trail", 0);
		layer(0, links(8, billboard()), links(10, storesInverseLifetime(INIT, 0.5f), nothingEmitted()));
		final PkbEffect effect = effect();
		assertTrue(effect.fitsBillboardEngine(), () -> effect.whyUnfit().toString());
		assertTrue(effect.getLayers().get(1).bornAlongWay);
		assertEquals(20, effect.getLayers().get(1).getRate(), 1);
	}

	@Test
	void whatIsSentBeforeAProgramStopsIsStarted() {
		final PkbProgramWriter writer = new PkbProgramWriter();
		starts(writer, "__e_Child 1", writer.ints(1)).call("somethingUnknown", NONE, VOID);
		layer(-1, links(10, storesInverseLifetime(INIT, 1), program(VARYING, writer)));
		eventSlot("__e_Child 1", 0);
		burstingLayer(0, 1);
		final PkbEffect effect = effect();
		assertTrue(effect.fitsBillboardEngine(), () -> effect.whyUnfit().toString());
	}

	/** A parent that starts a child for each 0.1 of the way of its own place, which goes on by 2 a second. */
	private PkbEffect leavesOnItsWay() {
		final PkbProgramWriter init = new PkbProgramWriter();
		final int time = register(PkbValue.FLOAT, 0);
		final int before = register(PkbValue.FLOAT, 1);
		final int rest = register(PkbValue.FLOAT, 2);
		final int started = register(PkbValue.INT3, 3);
		init.u8(0x43).u32(time).u16(init.external("scene.time", "float")).store(time, "before");
		init.store(init.floats(1), "self.invLife");
		final PkbProgramWriter step = new PkbProgramWriter();
		final int slot = step.external("__e_Signal", "event");
		step.call("insert", NONE, VOID, step.floats(0, 0, 0));
		step.u8(0x43).u32(time).u16(step.external("scene.time", "float"));
		step.u8(0x43).u32(before).u16(step.external("before", "float")).store(time, "before");
		step.u8(0x72).u32(before, time, before).u8(0x73).u32(before, before, step.floats(2));
		step.u8(0x43).u32(rest).u16(step.external("rest", "float"));
		step.call("generate", NONE, started, rest, before, step.floats(0.1f)).store(started, "rest");
		step.call("initPayload", slot, VOID, VOID, started).call("kick", slot, VOID);
		layer(-1, links(10, program(INIT, init), program(FIXED_STEP, step)));
		eventSlot("__e_Signal", 0);
		burstingLayer(0, 1);
		return effect();
	}

	@Test
	void whatAParentLeavesOnItsOwnWayIsBornAsTimeGoesOn() {
		final PkbEffect effect = leavesOnItsWay();
		assertTrue(effect.fitsBillboardEngine(), () -> effect.whyUnfit().toString());
		float count = 0;
		for (final PkbBurst burst : effect.getLayers().get(1).bursts) {
			count += burst.isStream() ? burst.amount * burst.duration : burst.amount;
		}
		assertEquals(20, count, 1.5f);
	}

	/** A layer that comes on the way to a target, by so many a second as that is far away. */
	private void layerToTarget() {
		final PkbProgramWriter step = new PkbProgramWriter();
		final int slot = step.external("__e_Child", "event");
		final int target = register(PkbValue.FLOAT3, 0);
		final int far = register(PkbValue.FLOAT, 1);
		final int dt = register(PkbValue.FLOAT, 2);
		final int started = register(PkbValue.INT3, 3);
		step.u8(0x43).u32(target).u16(step.external("__a_Game.TargetPosition", "float3"));
		step.u8(0x50, 29).u32(far, target, target).u8(0x4F, 0).u32(far, far);
		step.u8(0x43).u32(dt).u16(step.external("scene.dt", "float")).u8(0x73).u32(far, far, dt);
		step.call("generate", NONE, started, step.floats(0), far, step.floats(1));
		step.call("initPayload", slot, VOID, VOID, started).call("kick", slot, VOID);
		layer(-1, links(3, attribute("__a_Game.TargetPosition", 0)),
				links(10, storesInverseLifetime(INIT, 2), program(FIXED_STEP, step)));
		eventSlot("__e_Child", 0);
		burstingLayer(0, 1);
	}

	@Test
	void whatComesOnTheWayToATargetIsLeftOutOfTheRest() {
		layerToTarget();
		final PkbEffect alone = effect();
		assertFalse(alone.fitsBillboardEngine());
		assertEquals(Arrays.asList("draws only on the way to a target"), alone.whyUnfit());
		layer(-1, links(8, billboard()), links(10, storesInverseLifetime(INIT, 0.5f), emits(10)), links(7, curve(3)));
		final PkbEffect effect = effect();
		assertTrue(effect.fitsBillboardEngine(), () -> effect.whyUnfit().toString());
		assertEquals(1, PkbDrawn.of(effect.getLayers()).size());
		assertEquals("layer 1: not drawn, as it comes on the way to a target, which is not known",
				effect.getNotes().get(0));
	}

	@Test
	void theFunctionAtWhichAProgramStopsIsTold() {
		final PkbProgramWriter writer = new PkbProgramWriter();
		final int place = register(PkbValue.FLOAT3, 1);
		writer.call("closestF3", NONE, place, writer.floats(0, 0, 0));
		writer.call("self.kill", NONE, VOID, place).call("somethingUnknown", NONE, VOID);
		layer(-1, links(10, storesInverseLifetime(INIT, 1),
				program(FIXED_STEP, starts(writer, "__e_Child 1", writer.ints(1)))));
		eventSlot("__e_Child 1", 0);
		burstingLayer(0, 1);
		final String why = effect().whyUnfit().get(0);
		assertTrue(why.contains("never seen, stopped at somethingUnknown"), why);
	}

	/** Bytes that are allocated for reading layers of which each waits for an event of the one before that never comes. */
	private static long readsChain(final int length) {
		final PkbEffectTest test = new PkbEffectTest();
		for (int i = 0; i < length; i++) {
			final PkbProgramWriter writer = new PkbProgramWriter();
			final int running = register(PkbValue.BOOL, 1);
			final int never = register(PkbValue.INT, 2);
			writer.call("effect.isRunning", NONE, running);
			writer.u8(0x52).u32(never, writer.ints(0), writer.ints(0), running);
			test.layer(i - 1, links(8, test.ribbon()), links(10, test.storesInverseLifetime(INIT, 0),
					test.program(FIXED_STEP, starts(writer, "e" + i, never))));
			test.eventSlot("e" + i, i);
		}
		test.effect();
		final ByteBuffer file = test.builder.build();
		final com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory
				.getThreadMXBean();
		final long thread = Thread.currentThread().getId();
		final long before = threads.getThreadAllocatedBytes(thread);
		PkbEffect.read(file);
		return threads.getThreadAllocatedBytes(thread) - before;
	}

	@Test
	void whatNeverComesIsLookedForOnceInAChainOfLayers() {
		readsChain(8);
		final long second = readsChain(2) - readsChain(1);
		final long next = (readsChain(8) - readsChain(3)) / 5;
		assertTrue(next < (second / 4), second + " for the second, " + next + " for each after the third");
	}

	@Test
	void whatIsLeftAlongTheWayHasARateForThat() {
		layer(-1, links(10, storesInverseLifetime(INIT, 0), startsAlongWay("__e_Trail", 0.05f)));
		eventSlot("__e_Trail", 0);
		layer(0, links(8, billboard()), links(10, storesInverseLifetime(INIT, 0.5f), nothingEmitted()));
		final PkbEffect effect = effect();
		assertTrue(effect.fitsBillboardEngine(), () -> effect.whyUnfit().toString());
		final PkbLayer layer = effect.getLayers().get(1);
		assertTrue(layer.bornAlongWay);
		assertEquals(20, layer.getRate(), 1);
		assertTrue(effect.getNotes().toString().contains("born only while the model moves"));
	}

	@Test
	void aLongStretchOfTheWayIsStillARate() {
		layer(-1, links(10, storesInverseLifetime(INIT, 0.5f), startsAlongWay("__e_Trail", 25)));
		eventSlot("__e_Trail", 0);
		layer(0, links(8, billboard()), links(10, storesInverseLifetime(INIT, 0.5f), nothingEmitted()));
		final PkbLayer layer = effect().getLayers().get(1);
		assertTrue(layer.bornAlongWay);
		assertEquals(1, layer.bursts.size());
		assertEquals(2, layer.bursts.get(0).duration, 1e-3f);
		assertEquals(0.04f, layer.bursts.get(0).amount, 0.01f);
	}

	@Test
	void whatAParentStartsOnlyWhenTheEffectStopsIsBornThen() {
		final PkbProgramWriter writer = new PkbProgramWriter();
		final int running = register(PkbValue.BOOL, 1);
		final int stopped = register(PkbValue.INT, 2);
		writer.call("effect.isRunning", NONE, running);
		writer.u8(0x52).u32(stopped, writer.ints(2), writer.ints(0), running);
		layer(-1, links(10, storesInverseLifetime(INIT, 0), program(FIXED_STEP, starts(writer, "__e_Trigger", stopped))));
		eventSlot("__e_Trigger", 0);
		layer(0, links(8, billboard()), links(10, storesInverseLifetime(INIT, 0.5f), nothingEmitted()));
		final PkbEffect effect = effect();
		assertTrue(effect.fitsBillboardEngine(), () -> effect.whyUnfit().toString());
		final PkbLayer layer = effect.getLayers().get(1);
		assertTrue(layer.bornAfterStop);
		assertEquals(0, layer.bursts.get(0).time);
		assertEquals(1, layer.bursts.get(0).amount);
	}

	/** A parent that sends its place, which goes on by 3 a second, with 30 points a second that rise by 2 a second. */
	PkbEffect trail(final byte[] renderers, final float parentInverseLife) {
		final PkbProgramWriter writer = new PkbProgramWriter();
		final int slot = writer.external("__e_Trail", "event");
		final int time = register(PkbValue.FLOAT, 0);
		final int place = register(PkbValue.FLOAT3, 1);
		final int element = register(PkbValue.INT, 2);
		final int started = register(PkbValue.INT3, 3);
		final int dt = register(PkbValue.FLOAT, 4);
		final int rest = register(PkbValue.FLOAT, 5);
		writer.u8(0x43).u32(time).u16(writer.external("scene.time", "float")).u8(0x6F).u32(place, time);
		writer.u8(0x73).u32(place, place, writer.floats(3, 0, 0));
		if (this.trailTurns) {
			final int side = register(PkbValue.FLOAT2, 6);
			writer.u8(0x73).u32(time, time, writer.floats(5)).u8(0x4F, 7).u32(side, time);
			writer.u8(0x4C, 1).u32(place, side, writer.floats(0));
		}
		writer.u8(0x43).u32(dt).u16(writer.external("scene.dt", "float"));
		writer.u8(0x43).u32(rest).u16(writer.external("rest", "float"));
		writer.call("generate", NONE, started, rest, dt, writer.floats(1 / 30f)).store(started, "rest");
		writer.call("buildPayloadElement", slot, element, VOID, place, place, writer.ints(0));
		writer.call("appendPayload", slot, VOID, VOID, writer.ints(0), element);
		writer.call("initPayload", slot, VOID, VOID, started).call("kick", slot, VOID);
		int inverseLife = storesInverseLifetime(INIT, parentInverseLife);
		if (this.parentsAtOnce > 0) {
			final PkbProgramWriter random = new PkbProgramWriter();
			final int number = register(PkbValue.FLOAT, 0);
			random.call("rand", NONE, number, random.floats(parentInverseLife), random.floats(3)).store(number, "self.invLife");
			inverseLife = program(INIT, random);
			final PkbProgramWriter first = new PkbProgramWriter();
			first.call("generate", NONE, started, first.floats(0), first.floats(this.parentsAtOnce), first.floats(1));
			final int firstSlot = first.external("first", "event");
			first.call("initPayload", firstSlot, VOID, VOID, started).call("kick", firstSlot, VOID);
			layer(-1, links(10, storesInverseLifetime(INIT, Float.POSITIVE_INFINITY), program(FIXED_STEP, first)));
			eventSlot("first", 0);
		}
		final int before = this.parentsAtOnce > 0 ? 1 : 0;
		layer(before - 1, links(5, event("__e_Trail", this.sentAs)), links(10, inverseLife, program(FIXED_STEP, writer)));
		eventSlot("__e_Trail", before);
		final PkbProgramWriter init = new PkbProgramWriter();
		final int received = register(PkbValue.FLOAT3, 0);
		init.call("extractPayloadElementF3", NONE, received, init.ints(0)).store(received, "start");
		init.store(init.floats(0.5f), "self.invLife");
		final PkbProgramWriter varying = new PkbProgramWriter();
		final int start = register(PkbValue.FLOAT3, 0);
		final int since = register(PkbValue.FLOAT, 1);
		final int way = register(PkbValue.FLOAT3, 2);
		final int ratio = register(PkbValue.FLOAT, 3);
		varying.u8(0x43).u32(start).u16(varying.external("start", "float3"));
		varying.u8(0x43).u32(since).u16(varying.external("scene.dt", "float")).u8(0x6F).u32(way, since);
		varying.u8(0x73).u32(way, way, varying.floats(0, 0, 2)).u8(0x71).u32(start, start, way);
		varying.u8(0x43).u32(ratio).u16(varying.external("self.lifeRatio", "float"));
		if (this.sentAs.equals("Place")) {
			varying.store(start, "n30__Position");
		}
		varying.store(start, "start").store(ratio, "n30__TextureU").store(varying.floats(4), "n30__Size");
		if (this.trailPicture != 0) {
			varying.store(varying.ints(this.trailPicture), "n30__TextureID");
		}
		final byte[] initProgram = links(10, program(INIT, init), nothingEmitted());
		final byte[] varyingProgram = field(9, program(VARYING, varying));
		for (int i = 0; i < this.trailCount; i++) {
			layer(before, field(12, event("root", this.sentAs)), renderers, initProgram, varyingProgram);
		}
		return effect();
	}

	/** Under the name of a place, that is the one of the points, which then have none of their own. */
	String sentAs = "Place";
	/** How many of that parent another one starts, each to live for a time of its own; 0 for one that comes itself. */
	int parentsAtOnce;
	/** How many ribbons the same event has points for. */
	private int trailCount = 1;
	/** Whether the parent goes round in a circle, by 5 in the angle each second. */
	boolean trailTurns;
	/** The number of the picture of its points. */
	private int trailPicture;

	@Test
	void ribbonsOfTheSameEventLieAsOneAloneDoes() throws IOException {
		this.trailTurns = true;
		final List<PkbDrawn> alone = PkbDrawn.of(trail(links(8, ribbon()), 0).getLayers());
		final PkbEffectTest several = new PkbEffectTest();
		several.trailTurns = true;
		several.trailCount = 3;
		final List<PkbDrawn> drawn = PkbDrawn.of(several.trail(links(8, several.ribbon()), 0).getLayers());
		assertEquals(3, drawn.size());
		for (final PkbDrawn one : drawn) {
			assertArrayEquals(written(alone.get(0)), written(one));
		}
	}

	private static byte[] written(final PkbDrawn drawn) throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		PkbDrawn.write(Collections.singletonList(drawn), new DataOutputStream(bytes));
		return bytes.toByteArray();
	}

	@Test
	void thePointsOfARibbonLieWhereTheParentWasThoughNotEachIsLookedAt() {
		this.trailTurns = true;
		final PkbStrands strands = PkbDrawn.of(trail(links(8, ribbon()), 0).getLayers()).get(0).strands;
		assertEquals(1, strands.getParentCount(), "there is but one parent");
		final float[] point = new float[PkbStrands.VALUES];
		for (int i = 0; i <= 300; i++) {
			final float age = i / 30f;
			strands.read(0, age, point);
			assertEquals(Math.sin(5 * age), point[0], 0.002, "at " + age);
			assertEquals(Math.cos(5 * age), point[1], 0.002, "at " + age);
		}
	}

	int ribbon(final int... others) {
		final List<Integer> properties = new ArrayList<>();
		for (final int other : others) {
			properties.add(other);
		}
		properties.add(number("Transparent.Type", 0, 0, 0, 0));
		properties.add(number("CustomTextureU", -1, 0, 0, 0));
		return object("CLayerCompileCacheRenderer", field(0, PkbRenderer.RIBBON), links(2, properties));
	}

	@Test
	void theParticlesOfOneParentAreThePointsOfARibbon() throws Exception {
		final PkbEffect effect = trail(links(8, ribbon()), 0);
		assertTrue(effect.fitsBillboardEngine(), () -> effect.whyUnfit().toString());
		assertTrue(effect.getNotes().toString().contains("ribbon that begins anew after 10.0 seconds"));
		final java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
		PkbDrawn.write(PkbDrawn.of(effect.getLayers()), new java.io.DataOutputStream(bytes));
		final PkbDrawn drawn = PkbDrawn
				.read(new java.io.DataInputStream(new java.io.ByteArrayInputStream(bytes.toByteArray()))).get(0);
		assertEquals(1, drawn.rate, "one parent");
		assertEquals(2, drawn.lifetime);
		final PkbStrands strands = drawn.strands;
		assertTrue(strands.isOfEndlessParents() && strands.ownTexture && strands.adds());
		assertEquals(30, strands.count(1, 2, 0), 1);
		final float[] point = new float[PkbStrands.VALUES];
		strands.read(0, 4, point);
		assertArrayEquals(new float[] { 12, 0, 0, 0, 0, 4, 0, 0, 0, 0, 0, 0, 0, 1, 0, 0 }, point, 1e-3f);
	}

	@Test
	void aRibbonOfAParentThatDiesIsBornWithIt() {
		final PkbDrawn drawn = PkbDrawn.of(trail(links(8, ribbon()), 1).getLayers()).get(0);
		assertEquals(1, drawn.bursts.size());
		assertEquals(1, drawn.bursts.get(0).amount);
		assertEquals(1, drawn.strands.parentLife);
		assertEquals(0, drawn.strands.count(1.5f, 2, 0));
	}

	@Test
	void theTextureOfARibbonLiesAsTheFileSays() {
		final PkbDrawn drawn = PkbDrawn.of(trail(links(8, ribbon(number("TextureUVs.RotateTexture", -1, 0, 0, 0),
				number("BillboardingMode", 1, 0, 0, 0))), 0).getLayers()).get(0);
		assertTrue(drawn.strands.alongHeight);
		assertTrue(drawn.strands.reversed);
		assertTrue(drawn.strands.faces);
	}

	@Test
	void aRibbonWithSeveralPicturesKnowsThatOfEachPoint() {
		this.trailPicture = 5;
		final PkbEffect effect = trail(links(8, ribbon(number("Atlas.SubDiv", 2, 4, 0, 0))), 0);
		assertTrue(effect.fitsBillboardEngine(), () -> effect.whyUnfit().toString());
		final PkbDrawn drawn = PkbDrawn.of(effect.getLayers()).get(0);
		assertEquals(2, drawn.columns);
		assertEquals(4, drawn.rows);
		final float[] point = new float[PkbStrands.VALUES];
		drawn.strands.read(0, 1, point);
		assertEquals(5, point[PkbStrands.PICTURE]);
		assertEquals(5, point[PkbStrands.PICTURE + 1]);
	}

	@Test
	void aRibbonOfOnePointIsNotDrawn() {
		layer(-1, links(8, ribbon()), links(10, storesInverseLifetime(INIT, 0.5f)));
		assertEquals(Arrays.asList("layer 0: ribbon of one point alone, born without a parent"), effect().whyUnfit());
	}

	/** A parent that lives for no time and starts five points, each as far along and as large as its index tells. */
	PkbEffect startOfFive() {
		final PkbProgramWriter writer = new PkbProgramWriter();
		final int slot = writer.external("__e_Trail", "event");
		final int started = register(PkbValue.INT3, 0);
		writer.call("generate", NONE, started, writer.floats(0), writer.floats(5), writer.floats(1));
		writer.call("initPayload", slot, VOID, VOID, started).call("kick", slot, VOID);
		writer.store(writer.floats(Float.POSITIVE_INFINITY), "self.invLife");
		layer(-1, links(5, event("__e_Trail", "Place")), links(10, program(INIT, writer)));
		eventSlot("__e_Trail", 0);
		final PkbProgramWriter init = new PkbProgramWriter();
		final int index = register(PkbValue.FLOAT, 0);
		final int chance = register(PkbValue.FLOAT, 1);
		final int place = register(PkbValue.FLOAT3, 2);
		init.call("extractPayloadElementF1", NONE, index, init.ints(1)).store(index, "index");
		init.call("rand", NONE, chance, init.floats(0), init.floats(1));
		init.u8(0x4C, 2).u32(place, index, chance, init.floats(0)).store(place, "start");
		init.store(init.floats(0.5f), "self.invLife");
		final PkbProgramWriter varying = new PkbProgramWriter();
		varying.u8(0x43).u32(place).u16(varying.external("start", "float3")).store(place, "n30__Position");
		varying.u8(0x43).u32(index).u16(varying.external("index", "float")).store(index, "n30__Size");
		varying.store(index, "n30__TextureU");
		layer(0, field(12, event("root", "Place", "EmittedCount")), links(8, ribbon()),
				links(10, program(INIT, init), nothingEmitted()), field(9, program(VARYING, varying)));
		return effect();
	}

	@Test
	void theRibbonOfAParentThatLivesForNoTimeRunsThroughItsPointsInTheirOrder() throws Exception {
		final PkbEffect effect = startOfFive();
		assertTrue(effect.fitsBillboardEngine(), () -> effect.whyUnfit().toString());
		assertTrue(effect.getNotes().toString().contains("order assumed"), effect.getNotes().toString());
		final java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
		PkbDrawn.write(PkbDrawn.of(effect.getLayers()), new java.io.DataOutputStream(bytes));
		final PkbDrawn drawn = PkbDrawn
				.read(new java.io.DataInputStream(new java.io.ByteArrayInputStream(bytes.toByteArray()))).get(0);
		final PkbStrands strands = drawn.strands;
		assertTrue(strands.isOfOneStart());
		assertEquals(8, strands.getParentCount());
		assertEquals(5, strands.getStartCount(0));
		assertEquals(1, drawn.bursts.get(0).amount, "one parent");
		final float[] point = new float[PkbStrands.VALUES_OF_START];
		final java.util.Set<Float> chances = new java.util.HashSet<>();
		for (int i = 0; i < 5; i++) {
			strands.readOfStart(0, i, point);
			assertEquals(i, point[0], 1e-6f);
			assertEquals(i, point[PkbStrands.TEXTURE], 1e-6f);
			assertEquals(i, point[PkbStrands.SIZE] * drawn.look.getSize().at(0, 0), 1e-4f);
			chances.add(point[1]);
		}
		assertEquals(5, chances.size(), "each draws its own random numbers");
	}

	@Test
	void aRibbonOfOnePointAtRestIsATrailWhileTheEffectMoves() {
		layer(-1, links(3, attribute("rest", 1)),
				links(10, storesInverseLifetime(INIT, 0), startsAlongWay("__e_Trail", 0.05f)));
		eventSlot("__e_Trail", 0);
		final PkbProgramWriter init = new PkbProgramWriter();
		init.store(init.floats(0.5f), "self.invLife").store(init.floats(0), "TextureU_1");
		layer(0, links(8, ribbon()), links(10, program(INIT, init), nothingEmitted()));
		final PkbEffect effect = effect();
		assertTrue(effect.fitsBillboardEngine(), () -> effect.whyUnfit().toString());
		assertEquals(1, PkbDrawn.of(effect.getLayers()).size());
	}

	@Test
	void anEndlessStreamThatBeginsLateFits() {
		final PkbProgramWriter late = new PkbProgramWriter();
		final int time = register(PkbValue.FLOAT, 1);
		final int begun = register(PkbValue.BOOL, 2);
		final int step = register(PkbValue.FLOAT, 3);
		final int started = register(PkbValue.INT3, 4);
		final int rest = register(PkbValue.FLOAT, 5);
		final int slot = late.external("born", "event");
		late.call("effect.age", NONE, time).u8(0x4E, 14).u32(begun, time, late.floats(1));
		late.u8(0x43).u32(step).u16(late.external("scene.dt", "float"));
		late.u8(0x52).u32(step, late.floats(0), step, begun);
		late.u8(0x43).u32(rest).u16(late.external("rest", "float"));
		late.call("generate", NONE, started, rest, step, late.floats(0.1f)).call("initPayload", slot, VOID, VOID, started)
				.call("kick", slot, VOID).store(started, "rest");
		layer(-1, links(10, storesInverseLifetime(INIT, 0), program(FIXED_STEP, late)));
		eventSlot("born", 0);
		layer(0, links(8, billboard()), links(10, storesInverseLifetime(INIT, 0), nothingEmitted()));
		final PkbEffect effect = effect();
		assertTrue(effect.fitsBillboardEngine(), () -> effect.whyUnfit().toString());
		assertEquals(10, effect.getLayers().get(1).getEndlessCount());
		assertEquals(1, effect.getLayers().get(1).getEndlessDelay(), 0.2f);
	}

	/** A parent that lives endlessly, and dies some time after the effect stopped, leaving one. */
	private PkbEffect leftAtTheStop(final float seconds) {
		final PkbProgramWriter writer = new PkbProgramWriter();
		final int slot = writer.external("OnDeath", "event");
		final int started = register(PkbValue.INT3, 0);
		final int running = register(PkbValue.BOOL, 1);
		final int dt = register(PkbValue.FLOAT, 2);
		final int gone = register(PkbValue.FLOAT, 3);
		final int late = register(PkbValue.BOOL, 4);
		writer.call("effect.isRunning", NONE, running).u8(0x43).u32(dt).u16(writer.external("scene.dt", "float"));
		writer.u8(0x52).u32(dt, dt, writer.floats(0), running);
		writer.u8(0x43).u32(gone).u16(writer.external("gone", "float"));
		writer.u8(0x71).u32(gone, gone, dt).store(gone, "gone");
		writer.u8(0x4E, 14).u32(late, gone, writer.floats(seconds));
		writer.call("self.kill", NONE, VOID, late).call("trigger", NONE, started, writer.ints(1))
				.call("initPayload", slot, VOID, VOID, started).call("kick", slot, VOID);
		layer(-1, links(10, storesInverseLifetime(INIT, 0), program(FIXED_STEP, writer)));
		eventSlot("OnDeath", 0);
		layer(0, links(8, billboard()), links(10, storesInverseLifetime(INIT, 0.5f), nothingEmitted()));
		return effect();
	}

	@Test
	void whatAParentLeavesWhenTheEffectStopsIsBornThen() {
		final PkbEffect effect = leftAtTheStop(0.99f);
		assertTrue(effect.fitsBillboardEngine(), () -> effect.whyUnfit().toString());
		final PkbLayer layer = effect.getLayers().get(1);
		assertTrue(layer.bornAfterStop);
		assertEquals(1, layer.bursts.size());
		assertEquals(1, layer.bursts.get(0).time, 0.05f);
		assertEquals(1, layer.bursts.get(0).amount);
	}

	@Test
	void aParentThatTheStopDoesNotKillLeavesNothing() {
		assertFalse(leftAtTheStop(100).fitsBillboardEngine());
	}

	@Test
	void aParentThatLivesForNoTimeHasItsLastMomentAtOnce() {
		final PkbProgramWriter writer = new PkbProgramWriter();
		final int ratio = register(PkbValue.FLOAT, 1);
		final int over = register(PkbValue.BOOL, 2);
		writer.u8(0x43).u32(ratio).u16(writer.external("self.lifeRatio", "float"));
		writer.u8(0x4E, 14).u32(over, ratio, writer.floats(0.99f));
		layer(-1, links(10, storesInverseLifetime(INIT, Float.POSITIVE_INFINITY),
				program(FIXED_STEP, starts(writer, "__e_Child 1", over))));
		eventSlot("__e_Child 1", 0);
		burstingLayer(0, 1);
		final PkbEffect effect = effect();
		assertTrue(effect.fitsBillboardEngine(), () -> effect.whyUnfit().toString());
		assertEquals(0, effect.getLayers().get(1).bursts.get(0).time);
	}

	@Test
	void aDeathThatIsNotKnownTellsWhatKillsTheParent() {
		final PkbProgramWriter writer = new PkbProgramWriter();
		final int slot = writer.external("OnDeath", "event");
		final int started = register(PkbValue.INT3, 0);
		final int gone = register(PkbValue.BOOL, 2);
		writer.u8(0x43).u32(gone).u16(writer.external("effect.stopped", "bool"));
		writer.call("self.kill", NONE, VOID, gone).call("trigger", NONE, started, writer.ints(1))
				.call("initPayload", slot, VOID, VOID, started).call("kick", slot, VOID);
		layer(-1, links(10, storesInverseLifetime(INIT, 0), program(FIXED_STEP, writer)));
		eventSlot("OnDeath", 0);
		layer(0, links(8, billboard()), links(10, storesInverseLifetime(INIT, 0.5f), nothingEmitted()));
		final String why = effect().whyUnfit().get(0);
		assertTrue(why.endsWith("the parent's death unknown (the parent lives endlessly, killed when effect.stopped)"), why);
	}

	int nothingEmitted() {
		final PkbProgramWriter quiet = new PkbProgramWriter();
		return program(FIXED_STEP, quiet.call("trigger", NONE, VOID, quiet.ints(0)));
	}

	private int attribute(final String name, final float value) {
		return object("CLayerCompileCacheAttrib", text(0, name), field(10, value, 0f, 0f, 0f));
	}

	@Test
	void aProgramThatStopsTooEarlyLeavesTheLifetimeUnknown() {
		final PkbProgramWriter early = new PkbProgramWriter().call("noise", NONE, VOID);
		layer(-1, links(8, billboard()),
				links(10, program(INIT, early.store(early.floats(1), "self.invLife")), emits(10)));
		final PkbProgramWriter late = new PkbProgramWriter();
		late.store(late.floats(4), "self.invLife").call("noise", NONE, VOID);
		layer(-1, links(8, billboard()), links(10, program(INIT, late), emits(10)));
		final PkbEffect effect = effect();
		assertTrue(Float.isNaN(effect.getLayers().get(0).getLifetime()));
		assertEquals(0.25f, effect.getLayers().get(1).getLifetime());
		assertFalse(effect.fitsBillboardEngine());
	}

	@Test
	void lifetimesOfSpecialValues() {
		layer(-1, links(10, storesInverseLifetime(INIT, 0)));
		layer(-1, links(10, storesInverseLifetime(INIT, Float.POSITIVE_INFINITY)));
		layer(-1, links(10, storesInverseLifetime(FIXED_STEP, 2)));
		layer(-1, links(10, storesInverseLifetime(INIT, 4), storesInverseLifetime(FIXED_STEP, 2)));
		layer(-1);
		final List<PkbLayer> layers = effect().getLayers();
		assertEquals(Float.POSITIVE_INFINITY, layers.get(0).getLifetime());
		assertEquals(0, layers.get(1).getLifetime());
		assertEquals(0.5f, layers.get(2).getLifetime());
		assertEquals(0.25f, layers.get(3).getLifetime());
		assertTrue(Float.isNaN(layers.get(4).getLifetime()));
	}

	@Test
	void theRateOfAnEventStreamIsItsCount() {
		final int data = object("CParticleNodeSamplerData_EventStream", field(10, 4, 0f, 0.25f, 0.5f, 3f));
		final PkbProgramWriter writer = new PkbProgramWriter();
		final int stream = writer.external("stream", "sampler");
		writer.call("generate", stream, VOID, VOID, writer.floats(0), writer.floats(1));
		layer(-1, links(7, sampler("stream", data)), links(10, program(FIXED_STEP, writer)));
		assertEquals(3, effect().getLayers().get(0).getRate());
	}

	/** A program that sends a value, or the life ratio when it is null, as "Rate" with an event. */
	private int sends(final int identifier, final String event, final Float value) {
		final PkbProgramWriter writer = new PkbProgramWriter();
		final int slot = writer.external(event, "event");
		final int sent = register(PkbValue.FLOAT, 0);
		final int element = register(PkbValue.INT, 1);
		if (value == null) {
			writer.u8(0x43).u32(sent).u16(writer.external("self.lifeRatio", "float"));
		}
		else {
			writer.u8(0x4A).u32(sent, writer.floats(value));
		}
		writer.call("buildPayloadElement", slot, element, VOID, sent, sent, writer.ints(0));
		writer.call("appendPayload", slot, VOID, VOID, writer.ints(0), element).call("kick", slot, VOID);
		return program(identifier, writer);
	}

	/** A layer whose inverse lifetime is the "Rate" that its parent sends. */
	private void receiver(final int parentEvent) {
		final PkbProgramWriter writer = new PkbProgramWriter();
		final int received = register(PkbValue.FLOAT, 0);
		writer.call("extractPayloadElementF1", NONE, received, writer.ints(0)).store(received, "self.invLife");
		layer(parentEvent, field(12, event("root", "Rate")), links(10, program(INIT, writer)));
	}

	@Test
	void aChildReceivesWhatTheFixedStepOfItsParentSends() {
		eventSlot("born", 1);
		receiver(0);
		layer(-1, links(5, event("born", "Rate")), links(10, sends(FIXED_STEP, "born", 4f)));
		final PkbLayer child = effect().getLayers().get(0);
		assertEquals(0.25f, child.getLifetime(), "the parent comes later in the file");
		assertEquals(4, child.received.get("Rate").getFloat(0));
	}

	@Test
	void anEventOfDeathIsSentAtTheEndOfALife() {
		layer(-1, links(5, event("OnDeath", "Rate")), links(10, sends(FIXED_STEP, "OnDeath", null)));
		eventSlot("OnDeath", 0);
		receiver(0);
		layer(-1, links(5, event("born", "Rate")), links(10, sends(FIXED_STEP, "born", null)));
		eventSlot("born", 2);
		receiver(1);
		final List<PkbLayer> layers = effect().getLayers();
		assertEquals(1, layers.get(1).getLifetime());
		assertEquals(Float.POSITIVE_INFINITY, layers.get(3).getLifetime());
	}

	@Test
	void anotherProgramOfTheParentCanSend() {
		layer(-1, links(5, event("born", "Rate")), links(10, emits(1), sends(INIT, "born", 2f)));
		eventSlot("born", 0);
		receiver(0);
		assertEquals(0.5f, effect().getLayers().get(1).getLifetime());
	}

	@Test
	void whatNoParentSendsIsUnknown() {
		layer(-1, links(10, emits(1)));
		eventSlot("born", 0);
		receiver(0);
		receiver(-1);
		receiver(9);
		final List<PkbLayer> layers = effect().getLayers();
		for (int i = 1; i < 4; i++) {
			assertTrue(Float.isNaN(layers.get(i).getLifetime()));
		}
	}

	@Test
	void layersThatStartEachOtherAreStillAnalysed() {
		eventSlot("a", 1);
		eventSlot("b", 0);
		eventSlot("c", 2);
		layer(0, links(8, billboard()), links(10, storesInverseLifetime(INIT, 2)));
		layer(1, links(8, billboard()), links(10, storesInverseLifetime(INIT, 4)));
		layer(2, links(8, billboard()));
		final PkbEffect effect = effect();
		assertEquals(0.5f, effect.getLayers().get(0).getLifetime());
		assertEquals(0.25f, effect.getLayers().get(1).getLifetime());
		assertFalse(effect.fitsBillboardEngine());
	}

	@Test
	void aDamagedFileIsNoEffect() {
		assertNull(PkbEffect.read(ByteBuffer.allocate(64)));
	}
}
