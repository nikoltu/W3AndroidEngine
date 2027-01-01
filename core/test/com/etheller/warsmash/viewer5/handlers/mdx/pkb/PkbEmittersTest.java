package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import static com.etheller.warsmash.viewer5.handlers.mdx.pkb.PkbFileTest.field;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.viewer5.handlers.mdx.HeadShape;
import com.etheller.warsmash.viewer5.handlers.mdx.OrientedParticleEmitter;
import com.etheller.warsmash.viewer5.handlers.mdx.ParticleEmitter2Object;
import com.etheller.warsmash.viewer5.handlers.mdx.ParticleLook;
import com.hiveworkshop.rms.parsers.mdlx.AnimationMap;
import com.hiveworkshop.rms.parsers.mdlx.InterpolationType;
import com.hiveworkshop.rms.parsers.mdlx.MdlxBone;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxParticleEmitter2;
import com.hiveworkshop.rms.parsers.mdlx.MdlxParticleEmitterPopcorn;
import com.hiveworkshop.rms.parsers.mdlx.MdlxSequence;
import com.hiveworkshop.rms.parsers.mdlx.timeline.MdlxFloatTimeline;

/** The engine's emitters that stand for the layers of an effect. */
class PkbEmittersTest {
	private static final String WRITTEN = "_de.w3mod\\Textures/FX\\a.tif";
	private static final String FOUND = "Textures/FX/a.dds";

	private final MdlxModel model = new MdlxModel();
	private final MdlxParticleEmitterPopcorn popcorn = new MdlxParticleEmitterPopcorn();
	private final List<PkbLayer> layers = new ArrayList<>();

	PkbEmittersTest() {
		final MdlxBone bone = new MdlxBone();
		bone.objectId = 0;
		this.model.bones.add(bone);
		this.popcorn.name = "effect";
		this.popcorn.objectId = 1;
		this.popcorn.parentId = 0;
		this.popcorn.emissionRate = 1;
		this.popcorn.speed = 1;
		this.popcorn.alpha = 1;
		this.model.particleEmittersPopcorn.add(this.popcorn);
		this.model.pivotPoints.add(new float[3]);
		this.model.pivotPoints.add(new float[] { 1, 2, 3 });
	}

	/** A data source that has the one texture. */
	private static DataSource dataSource() {
		return (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(), new Class<?>[] { DataSource.class },
				(proxy, method, args) -> {
					if (method.getName().equals("findFirst")) {
						return Arrays.asList((String[]) args[0]).contains(FOUND) ? FOUND : null;
					}
					throw new UnsupportedOperationException(method.getName());
				});
	}

	/** A layer of a billboard with lifetime 2 and rate 10, and the curves given as times and values in turn. */
	private PkbLayer layer(final int blend, final int drawOrder, final String texture, final float[]... curves) {
		return layer(PkbRenderer.FACES_SCREEN, blend, drawOrder, texture, curves);
	}

	private PkbLayer layer(final int mode, final int blend, final int drawOrder, final String texture,
			final float[]... curves) {
		final PkbFileTest.Builder builder = new PkbFileTest.Builder();
		final String property = "CLayerCompileCacheRendererProperty";
		builder.object(property, field(0, builder.string("Diffuse.DiffuseMap")), field(3, builder.string(texture)));
		builder.object(property, field(0, builder.string("Transparent.Type")), field(2, blend, 0, 0, 0));
		builder.object(property, field(0, builder.string("Atlas.SubDiv")), field(2, 4, 2, 0, 0));
		builder.object(property, field(0, builder.string("BillboardingMode")), field(2, mode, 0, 0, 0));
		builder.object("CLayerCompileCacheRenderer", field(2, 4, 1, 2, 3, 4), field(4, drawOrder));
		final Object[] samplers = new Object[(curves.length / 2) + 1];
		samplers[0] = curves.length / 2;
		int id = 5;
		for (int i = 0; i < curves.length; i += 2) {
			final int lanes = curves[i + 1].length / curves[i].length;
			builder.object("CParticleNodeSamplerData_Curve", field(9, lanes), field(16, numbers(curves[i])),
					field(17, numbers(curves[i + 1])));
			// names whose order in a hash map is not that of the file
			builder.object("CLayerCompileCacheSampler", field(0, builder.string("curve" + (9 - i))), field(1, id + 1));
			id += 2;
			samplers[(i / 2) + 1] = id;
		}
		builder.object("CLayerCompileCache", field(7, samplers), field(8, 1, 5));
		final PkbLayer layer = new PkbLayer(PkbFile.read(builder.build()).byId(id + 1));
		layer.lifetime = 2;
		layer.rate = 10;
		this.layers.add(layer);
		return layer;
	}

	private PkbLayer layer(final float[]... curves) {
		return layer(PkbRenderer.BLEND_ADD, 0, WRITTEN, curves);
	}

	private static Object[] numbers(final float[] values) {
		final Object[] numbers = new Object[values.length + 1];
		numbers[0] = values.length;
		for (int i = 0; i < values.length; i++) {
			numbers[i + 1] = values[i];
		}
		return numbers;
	}

	private int add() {
		return PkbEmitters.add(this.model, this.popcorn, PkbDrawn.of(this.layers), dataSource());
	}

	private MdlxParticleEmitter2 only() {
		assertEquals(1, add());
		return this.model.particleEmitters2.get(0);
	}

	@Test
	void anEmitterHasTheNumbersOfItsLayer() {
		this.popcorn.flags = 0x10000 | 0x8000 | 0x40000 | 0x8;
		layer(PkbRenderer.BLEND_ADD, 7, WRITTEN);
		final MdlxParticleEmitter2 emitter = only();
		assertEquals(MdlxParticleEmitter2.FilterMode.ADDITIVE, emitter.filterMode);
		assertEquals(2, emitter.lifeSpan);
		assertEquals(10, emitter.emissionRate);
		assertEquals(4, emitter.columns);
		assertEquals(2, emitter.rows);
		assertEquals(7, emitter.priorityPlane);
		assertEquals(0, emitter.squirt);
		assertEquals(0x1000 | 0x10000 | 0x8000 | 0x40000, emitter.flags);
		assertEquals(2, emitter.objectId);
		assertEquals(0, emitter.parentId);
		assertArrayEquals(new float[] { 1, 2, 3 }, this.model.pivotPoints.get(2));
		assertEquals(FOUND, this.model.textures.get(emitter.textureId).path);
		assertArrayEquals(new long[] { 0, 0, 1 }, emitter.headIntervals[1]);
		assertArrayEquals(new float[] { 1, 1, 1 }, emitter.segmentColors[1]);
		assertArrayEquals(new short[] { 255, 255, 255 }, emitter.segmentAlphas);
		assertArrayEquals(new float[] { 1, 1, 1 }, emitter.segmentScaling);
		assertTrue(emitter.timelines.isEmpty());
	}

	@Test
	void emittersAreAddedInTheOrderTheyAreDrawn() {
		layer(PkbRenderer.BLEND_BLEND, 5, WRITTEN);
		layer(PkbRenderer.BLEND_ALPHA_KEY, -1, WRITTEN);
		layer(PkbRenderer.BLEND_NO_ALPHA_ADD, 5, WRITTEN);
		assertEquals(3, add());
		final List<MdlxParticleEmitter2> emitters = this.model.particleEmitters2;
		assertEquals(MdlxParticleEmitter2.FilterMode.ALPHAKEY, emitters.get(0).filterMode);
		assertEquals(MdlxParticleEmitter2.FilterMode.BLEND, emitters.get(1).filterMode);
		assertEquals(MdlxParticleEmitter2.FilterMode.ADDITIVE, emitters.get(2).filterMode);
		assertEquals(4, emitters.get(2).objectId);
		assertEquals(1, this.model.textures.size());
	}

	@Test
	void whatCannotBeShownIsLeftOut() {
		layer(PkbRenderer.BLEND_ADD, 0, "Textures/FX/missing.tga");
		layer(PkbRenderer.BLEND_OPAQUE, 0, WRITTEN);
		layer().lifetime = Float.NaN;
		layer().rate = Float.NaN;
		assertEquals(0, add());
		assertTrue(this.model.textures.isEmpty());
		assertEquals(2, this.model.pivotPoints.size());
	}

	private MdlxParticleEmitter2 moving(final float x, final float y, final float z) {
		this.layers.clear();
		this.model.particleEmitters2.clear();
		layer().velocity = new float[] { x, y, z };
		return only();
	}

	@Test
	void theVelocityGivesSpeedAndLatitude() {
		assertEquals(100, moving(0, 0, 100).speed);
		assertEquals(0, moving(0, 0, 100).latitude);
		assertEquals(5, moving(3, 4, 0).speed);
		assertEquals(90, moving(3, 4, 0).latitude, 1e-3f);
		assertEquals(180, moving(0, 0, -1).latitude, 1e-3f);
		assertEquals(0, moving(0, 0, 0).latitude);
	}

	@Test
	void endlessParticlesStandAsTheyAreBorn() {
		final PkbLayer layer = layer(new float[] { 0, 0.2f, 0.4f, 0.6f, 1 }, new float[] { 3, 9, 0, 9, 0 });
		layer.lifetime = Float.POSITIVE_INFINITY;
		layer.rate = 1.5f;
		final MdlxParticleEmitter2 emitter = only();
		assertEquals(ParticleEmitter2Object.STANDING, emitter.flags & ParticleEmitter2Object.STANDING);
		assertEquals(0x80000, emitter.flags & 0x80000, "they go where the model goes");
		assertEquals(2, emitter.emissionRate);
		assertArrayEquals(new float[] { 3, 3, 3 }, emitter.segmentScaling);
	}

	@Test
	void endlessParticlesThatAreBornLateComeThen() {
		sequence("Stand", 0, 5000);
		sequence("Death", 6000, 9000);
		sequence("Attack", 10000, 11000);
		this.popcorn.animationVisiblityGuide = "Always=On,Death=Off";
		final PkbLayer layer = layer(new float[] { 0, 1 }, new float[] { 3, 3 });
		layer.lifetime = Float.POSITIVE_INFINITY;
		layer.rate = 0;
		layer.setBirths(Arrays.asList(new PkbBurst(2, 0, 3), new PkbBurst(2.05f, 0, 1)), false);
		final MdlxParticleEmitter2 emitter = only();
		final MdlxFloatTimeline rate = (MdlxFloatTimeline) emitter.timelines.get(1);
		assertArrayEquals(new long[] { 0, 2000, 6000, 10000 }, rate.frames);
		assertArrayEquals(new float[][] { { 0 }, { 4 }, { 0 }, { 0 } }, rate.values);
	}

	@Test
	void endlessParticlesThatComeOneAfterTheOtherLateAreNotDrawn() {
		final PkbLayer layer = layer(new float[] { 0, 1 }, new float[] { 3, 3 });
		layer.lifetime = Float.POSITIVE_INFINITY;
		layer.rate = 0;
		layer.setBirths(Arrays.asList(new PkbBurst(2, 0, 3), new PkbBurst(3, 0, 1)), false);
		assertEquals(0, add());
	}

	@Test
	void endlessParticlesThatAreBornInvisibleAreNotDrawn() {
		layer(new float[] { 0, 1 }, new float[] { 0, 1 }).lifetime = Float.POSITIVE_INFINITY;
		layer(new float[] { 0, 1 }, new float[] { 1, 1, 1, 0, 1, 1, 1, 1 }).lifetime = Float.POSITIVE_INFINITY;
		assertEquals(0, add());
	}

	@Test
	void aBurstIsASquirtInTheSequencesThatShowIt() {
		sequence("Stand", 0, 1000);
		sequence("Death", 2000, 3000);
		sequence("Attack", 4000, 4300);
		this.popcorn.animationVisiblityGuide = "Always=On,Death=Off";
		this.popcorn.emissionRate = 2;
		final PkbLayer layer = layer();
		layer.rate = 0;
		assertEquals(0, add(), "nothing tells when they are born");
		layer.bursts = Arrays.asList(new PkbBurst(0, 0, 3), new PkbBurst(0.1f, 0, 1), new PkbBurst(0.5f, 0, 5));
		final MdlxParticleEmitter2 emitter = only();
		assertEquals(1, emitter.squirt);
		assertEquals(0, emitter.emissionRate);
		final MdlxFloatTimeline rate = (MdlxFloatTimeline) emitter.timelines.get(1);
		assertEquals(AnimationMap.KP2E.getWar3id(), rate.name);
		assertEquals(InterpolationType.DONT_INTERP, rate.interpolationType);
		assertArrayEquals(new long[] { 0, 250, 500, 750, 2000, 4000, 4150 }, rate.frames);
		assertArrayEquals(new float[][] { { 8 }, { 0 }, { 10 }, { 0 }, { 0 }, { 8 }, { 0 } }, rate.values);
	}

	@Test
	void streamsAreRatesInTheSequencesThatShowThem() {
		sequence("Stand", 0, 1000);
		sequence("Death", 2000, 3000);
		this.popcorn.animationVisiblityGuide = "Always=On,Death=Off";
		this.popcorn.emissionRate = 2;
		final PkbLayer layer = layer();
		layer.rate = 0;
		layer.bursts = Arrays.asList(new PkbBurst(0.2f, 0.4f, 10), new PkbBurst(0.5f, Float.POSITIVE_INFINITY, 20),
				new PkbBurst(0.8f, 0, 3), new PkbBurst(1, 0, 3));
		final MdlxParticleEmitter2 emitter = only();
		assertEquals(0, emitter.squirt);
		final MdlxFloatTimeline rate = (MdlxFloatTimeline) emitter.timelines.get(1);
		assertArrayEquals(new long[] { 0, 200, 500, 600, 800, 900, 2000 }, rate.frames);
		final float[] rates = { 0, 20, 60, 40, 100, 40, 0 };
		for (int i = 0; i < rates.length; i++) {
			assertEquals(rates[i], rate.values[i][0], 1e-3f);
		}
	}

	@Test
	void whatIsBornWhenTheEffectStopsComesWithTheDeath() {
		sequence("Stand", 0, 1000);
		sequence("Death", 2000, 3000);
		sequence("Decay", 4000, 5000);
		this.popcorn.animationVisiblityGuide = "Always=On,Death=Off,Decay=Off";
		final PkbLayer layer = layer();
		layer.rate = 0;
		layer.setBirths(Arrays.asList(new PkbBurst(0.5f, 0, 3)), true);
		final MdlxParticleEmitter2 emitter = only();
		final MdlxFloatTimeline shown = (MdlxFloatTimeline) emitter.timelines.get(0);
		assertArrayEquals(new long[] { 0, 4000 }, shown.frames);
		final MdlxFloatTimeline rate = (MdlxFloatTimeline) emitter.timelines.get(1);
		assertArrayEquals(new long[] { 0, 2000, 2500, 2750, 4000 }, rate.frames);
		assertArrayEquals(new float[][] { { 0 }, { 0 }, { 3 }, { 0 }, { 0 } }, rate.values);
	}

	@Test
	void whatIsBornWhenTheEffectStopsNeedsADeathThatStopsIt() {
		sequence("Death", 2000, 3000);
		final PkbLayer layer = layer();
		layer.rate = 0;
		layer.setBirths(Arrays.asList(new PkbBurst(0.5f, 0, 3)), true);
		assertEquals(0, add());
	}

	@Test
	void aBurstNeedsASequence() {
		final PkbLayer layer = layer();
		layer.rate = 0;
		layer.bursts = Arrays.asList(new PkbBurst(0, 0, 3));
		assertEquals(0, add());
	}

	/** The kind of the heads of a renderer; null when they are like those of model files. */
	private HeadShape.Kind kind(final int mode, final boolean hasAxes) {
		final PkbLayer layer = layer(mode, PkbRenderer.BLEND_ADD, 0, WRITTEN);
		if (hasAxes) {
			layer.axis0.sample("Axis", PkbValue.ofFloats(0, 0, 4));
			layer.axis1.sample("NormalAxis", PkbValue.ofFloats(0, 1, 0));
		}
		assertEquals(1, add());
		this.layers.clear();
		final MdlxParticleEmitter2 emitter = this.model.particleEmitters2.remove(0);
		assertEquals(0, emitter.flags & 0x100000, "not flat by itself");
		return emitter instanceof OrientedParticleEmitter
				? ((HeadShape) TestObjects.get(emitter, "headShape")).getKind()
				: null;
	}

	@Test
	void particlesLieAsTheirModeSays() {
		assertEquals(HeadShape.Kind.HALF_AXES, kind(PkbRenderer.FACES_SCREEN, true));
		assertEquals(HeadShape.Kind.HALF_AXES, kind(PkbRenderer.FACES_VIEWER, true));
		assertEquals(HeadShape.Kind.AXIAL, kind(PkbRenderer.AXIAL, true));
		assertEquals(HeadShape.Kind.SPHEROID, kind(PkbRenderer.AXIAL_SPHEROID, true));
		assertEquals(HeadShape.Kind.CAPSULE, kind(PkbRenderer.AXIAL_CAPSULE, true));
		assertEquals(HeadShape.Kind.PLANE, kind(PkbRenderer.PLANE, true));
	}

	@Test
	void whatHasNoHeightGetsNoEmitter() {
		final PkbLayer layer = layer(PkbRenderer.AXIAL, PkbRenderer.BLEND_ADD, 0, WRITTEN);
		layer.axis0.sample("Axis", PkbValue.ofFloats(0, 0, 0));
		assertEquals(0, add());
	}

	@Test
	void aPlaneWhoseSecondAxisHasNoLengthGetsNoEmitter() {
		final PkbLayer layer = layer(PkbRenderer.PLANE, PkbRenderer.BLEND_ADD, 0, WRITTEN);
		layer.axis1.sample("NormalAxis", PkbValue.ofFloats(0, 0, 0));
		assertEquals(0, add());
	}

	@Test
	void withoutAxesOnlyParticlesThatFaceTheScreenAreDrawn() {
		assertNull(kind(PkbRenderer.FACES_SCREEN, false));
		assertNull(kind(PkbRenderer.FACES_VIEWER, false));
		for (int mode = PkbRenderer.AXIAL; mode <= PkbRenderer.PLANE; mode++) {
			layer(mode, PkbRenderer.BLEND_ADD, 0, WRITTEN);
		}
		assertEquals(0, add());
	}

	@Test
	void gravityIsTheAccelerationDownwards() {
		layer().acceleration = new float[] { 5, 6, -50 };
		assertEquals(50, only().gravity);
	}

	@Test
	void theMiddleKeyIsTheMiddleOfTheParticle() {
		layer(new float[] { 0, 0.2f, 1 }, new float[] { 1, 5, 2 });
		final MdlxParticleEmitter2 emitter = only();
		assertEquals(0.2f, emitter.timeMiddle);
		assertArrayEquals(new float[] { 1, 5, 2 }, emitter.segmentScaling);
	}

	@Test
	void theFirstCurvesOfTheFileCount() {
		layer(new float[] { 0, 1 }, new float[] { 1, 3 }, new float[] { 0, 1 },
				new float[] { 1, 0.5f, 0, 2, 0, 0.5f, 1, -1 }, new float[] { 0, 0.3f, 1 }, new float[] { 7, 8, 9 });
		final MdlxParticleEmitter2 emitter = only();
		assertEquals(0.5f, emitter.timeMiddle);
		assertArrayEquals(new float[] { 1, 2, 3 }, emitter.segmentScaling);
		assertArrayEquals(new float[] { 0.5f, 0.5f, 0.5f }, emitter.segmentColors[1]);
		assertArrayEquals(new short[] { 255, 128, 0 }, emitter.segmentAlphas);
	}

	@Test
	void aLongCurveIsFollowedByItsBestMiddleKey() {
		layer(new float[] { 0, 0.25f, 0.75f, 1 }, new float[] { 0, 2, 4, 9 });
		final MdlxParticleEmitter2 emitter = only();
		assertEquals(0.75f, emitter.timeMiddle);
		assertArrayEquals(new float[] { 0, 4, 9 }, emitter.segmentScaling);
	}

	@Test
	void colorAndSizeShareTheMiddleThatIsBestForBoth() {
		layer(new float[] { 0, 0.4f, 0.5f, 1 }, new float[] { 0, 8, 10, 0 }, new float[] { 0, 0.5f, 1 },
				new float[] { 0, 0, 0, 0, 1, 1, 1, 1, 0, 0, 0, 0 });
		final MdlxParticleEmitter2 emitter = only();
		assertEquals(0.5f, emitter.timeMiddle);
		assertArrayEquals(new float[] { 0, 10, 0 }, emitter.segmentScaling);
	}

	@Test
	void aCurveThatThreeKeysMissIsDrawnFromATable() {
		this.popcorn.color = new float[] { 0.5f, 1, 0.25f };
		this.popcorn.alpha = 0.5f;
		layer(new float[] { 0, 0.2f, 0.4f, 0.8f, 1 }, new float[] { 0, 1, 0, 1, 0 });
		final MdlxParticleEmitter2 emitter = only();
		final ParticleLook look = (ParticleLook) TestObjects.get(emitter, "look");
		assertEquals(1, look.getSize().at(0.8f, 0), 1e-5f);
		assertEquals(0, look.getSize().at(0.4f, 1), 1e-5f);
		assertArrayEquals(new float[] { 0.5f, 1, 0.25f, 0.5f }, (float[]) TestObjects.get(emitter, "tint"));
	}

	@Test
	void emittersOfALayerShareItsTable() {
		layer(new float[] { 0, 0.2f, 0.4f, 0.8f, 1 }, new float[] { 0, 1, 0, 1, 0 });
		final Object look = TestObjects.get(only(), "look");
		add();
		assertSame(look, TestObjects.get(this.model.particleEmitters2.get(1), "look"));
	}

	@Test
	void withoutASizeCurveTheAttributeOrThePayloadCounts() {
		final PkbLayer layer = layer();
		layer.received = new PkbPayload();
		layer.received.put("Size", PkbValue.ofFloats(6));
		final PkbLayer other = layer();
		other.received = layer.received;
		other.state.put("Size", PkbValue.ofFloats(4, 0, 0, 0));
		assertEquals(2, add());
		assertEquals(6, this.model.particleEmitters2.get(0).segmentScaling[1]);
		assertEquals(4, this.model.particleEmitters2.get(1).segmentScaling[1]);
	}

	@Test
	void theNumbersOfTheNodeAreFactors() {
		this.popcorn.color = new float[] { 0.5f, 1, 0.25f };
		this.popcorn.alpha = 0.5f;
		this.popcorn.speed = 2;
		this.popcorn.emissionRate = 3;
		layer().velocity = new float[] { 0, 0, 10 };
		final MdlxParticleEmitter2 emitter = only();
		assertArrayEquals(new float[] { 0.5f, 1, 0.25f }, emitter.segmentColors[2]);
		assertEquals(128, emitter.segmentAlphas[0]);
		assertEquals(20, emitter.speed);
		assertEquals(30, emitter.emissionRate);
	}

	private void sequence(final String name, final long from, final long to) {
		final MdlxSequence sequence = new MdlxSequence();
		sequence.name = name;
		sequence.interval[0] = from;
		sequence.interval[1] = to;
		this.model.sequences.add(sequence);
	}

	@Test
	void theEmitterIsPutOutWhereTheNodeIsNotShown() {
		sequence("Stand", 0, 100);
		sequence("Walk", 400, 500);
		sequence("Death First", 200, 300);
		this.popcorn.animationVisiblityGuide = "Always=On, Death=Off";
		final MdlxFloatTimeline track = new MdlxFloatTimeline();
		track.name = AnimationMap.KPPV.getWar3id();
		track.interpolationType = InterpolationType.DONT_INTERP;
		track.frames = new long[] { 0, 50, 400 };
		track.values = new float[][] { { 0 }, { 1 }, { 0 } };
		this.popcorn.timelines.add(track);
		layer();
		final MdlxFloatTimeline gate = (MdlxFloatTimeline) only().timelines.get(0);
		assertEquals(AnimationMap.KP2V.getWar3id(), gate.name);
		assertArrayEquals(new long[] { 200, 400 }, gate.frames);
		assertArrayEquals(new float[][] { { 0 }, { 0 } }, gate.values);
	}

	@Test
	void texturePathsAreThoseOfTheGame() {
		assertEquals(FOUND, PkbEmitters.texturePath("_de.w3mod/Textures/FX/a.tif"));
		assertEquals(FOUND, PkbEmitters.texturePath("C:\\war3.w3mod\\_HD.W3MOD\\Textures\\FX\\a.TGA"));
		assertEquals("Textures/b.dds", PkbEmitters.texturePath("Textures/b.dds"));
	}
}
