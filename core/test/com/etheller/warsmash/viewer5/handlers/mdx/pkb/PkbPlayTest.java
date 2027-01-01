package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import static com.etheller.warsmash.viewer5.handlers.mdx.pkb.PkbEffectTest.links;
import static com.etheller.warsmash.viewer5.handlers.mdx.pkb.PkbFileTest.field;
import static com.etheller.warsmash.viewer5.handlers.mdx.pkb.PkbProgramWriter.VOID;
import static com.etheller.warsmash.viewer5.handlers.mdx.pkb.PkbProgramWriter.register;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.mdx.EffectPlayer;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxParticleEmitterPopcorn;
import com.hiveworkshop.rms.parsers.mdlx.MdlxSequence;

/**
 * Plays made-up effects of each kind through the engine's particles and beside them the programs of the file, step by
 * step, and compares what both draw.
 */
class PkbPlayTest {
	private static final float FRAME = 1 / 60f;
	private static final int NONE = PkbProgram.Call.NO_SLOT;
	private static final int INIT = 0;
	private static final int FIXED_STEP = 4;
	private static final int VARYING = 5;
	/** So many lives of the program does each particle find its nearest among, where each has numbers of its own. */
	private static final int LIVES = 512;

	private final PkbEffectTest file = new PkbEffectTest();
	/** When the effect stops, or 0, and how fast it moves. */
	private int stopFrame;
	private float speed;
	private String sequence = "Stand";
	/** Whether each has to be where one of the program is at the same moment. */
	private boolean timed;
	/** The axis about which the effect is turned by half, or -1. */
	private int turnedAbout = -1;
	/** The largest differences: how far off the place, the share of the size, of the color, and degrees of the turn. */
	private float place;
	private float size;
	private float color;
	private float turn;
	/** The largest difference in the number of parts, and that of the means over the whole time. */
	private int parts;
	private float meanParts;
	private float meanOfProgram;
	/** Of the places of all parts along each axis the middle and how far they lie from it in the mean. */
	private final Places places = new Places();
	private final Places placesOfProgram = new Places();

	private static final class Places {
		private final double[] sums = new double[3];
		private final double[] squares = new double[3];
		private int count;

		private void add(final float[] drawn) {
			this.count++;
			for (int i = 0; i < 3; i++) {
				this.sums[i] += drawn[EffectPlayer.PLACE + i];
				this.squares[i] += drawn[EffectPlayer.PLACE + i] * (double) drawn[EffectPlayer.PLACE + i];
			}
		}

		private double middle(final int axis) {
			return this.sums[axis] / this.count;
		}

		private double spread(final int axis) {
			return Math.sqrt(Math.max((this.squares[axis] / this.count) - (middle(axis) * middle(axis)), 0));
		}

		@Override
		public String toString() {
			return String.format(Locale.ROOT, "(%.1f~%.1f %.1f~%.1f %.1f~%.1f)", middle(0), spread(0), middle(1), spread(1),
					middle(2), spread(2));
		}
	}

	@Override
	public String toString() {
		return String.format(Locale.ROOT, "place %.3f, size %.3f, color %.3f, turn %.2f, parts %d, mean %.2f of %.2f, places %s of %s",
				this.place, this.size, this.color, this.turn, this.parts, this.meanParts, this.meanOfProgram,
				this.places, this.placesOfProgram);
	}

	private EffectPlayer engine(final PkbEffect effect) {
		assertTrue(effect.fitsBillboardEngine(), () -> effect.whyUnfit().toString());
		final MdlxModel model = new MdlxModel();
		final MdlxSequence stand = new MdlxSequence();
		stand.name = this.sequence;
		stand.interval[1] = 100000;
		model.sequences.add(stand);
		final MdlxParticleEmitterPopcorn popcorn = new MdlxParticleEmitterPopcorn();
		popcorn.name = "effect";
		popcorn.objectId = -1;
		popcorn.emissionRate = 1;
		popcorn.speed = 1;
		popcorn.alpha = 1;
		final List<PkbDrawn> drawn;
		try {
			final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
			PkbDrawn.write(PkbDrawn.of(effect.getLayers()), new DataOutputStream(bytes));
			drawn = PkbDrawn.read(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
		}
		catch (final IOException e) {
			throw new AssertionError(e);
		}
		drawn.forEach(renderer -> TestObjects.set(renderer, "texture", "a.dds"));
		final DataSource everyFile = (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(),
				new Class<?>[] { DataSource.class }, (proxy, method, args) -> ((String[]) args[0])[0]);
		assertEquals(1, PkbEmitters.add(model, popcorn, drawn, everyFile));
		return new EffectPlayer(model);
	}

	private static float length(final float[] a, final float[] b, final int from, final int count) {
		double square = 0;
		for (int i = from; i < (from + count); i++) {
			final double apart = a[i] - (b == null ? 0 : b[i]);
			square += apart * apart;
		}
		return (float) Math.sqrt(square);
	}

	private static float degrees(final float[] a, final float[] b, final int from) {
		final float lengths = length(a, null, from, 3) * length(b, null, from, 3);
		double along = 0;
		for (int i = from; i < (from + 3); i++) {
			along += a[i] * b[i];
		}
		return lengths < 1e-6f ? 0 : (float) Math.toDegrees(Math.acos(Math.min(Math.max(along / lengths, -1), 1)));
	}

	/** How far what is drawn is from one of the program: the place, the size, the color and the turn. */
	private static float[] differences(final float[] is, final float[] expected, final float largest,
			final boolean ofRibbon) {
		final float widths = Math.abs(length(is, null, EffectPlayer.WIDTH, 3) - length(expected, null, EffectPlayer.WIDTH, 3));
		final float heights = ofRibbon ? 0
				: Math.abs(length(is, null, EffectPlayer.HEIGHT, 3) - length(expected, null, EffectPlayer.HEIGHT, 3));
		return new float[] { length(is, expected, EffectPlayer.PLACE, 3), Math.max(widths, heights) / largest,
				Math.max(length(is, expected, EffectPlayer.COLOR, 3) / (float) Math.sqrt(3),
						Math.abs(is[EffectPlayer.ALPHA] - expected[EffectPlayer.ALPHA])),
				ofRibbon ? 0 : degrees(is, expected, EffectPlayer.HEIGHT) };
	}

	/** Plays the layer that draws, whose particles find themselves among so many lives of the program. */
	private void play(final PkbEffect effect, final int lives, final float seconds) {
		final EffectPlayer engine = engine(effect);
		final PkbProgramPlayer program = new PkbProgramPlayer(effect.getLayers(), FRAME);
		if (this.turnedAbout >= 0) {
			engine.turn(new Quaternion(new Vector3(this.turnedAbout == 0 ? 1 : 0, this.turnedAbout == 1 ? 1 : 0,
					this.turnedAbout == 2 ? 1 : 0), 180), 1);
			program.turn(this.turnedAbout);
		}
		PkbLayer layer = null;
		for (final PkbLayer each : effect.getLayers()) {
			layer = each.getRenderers().isEmpty() ? layer : each;
		}
		final List<PkbProgramPlayer.Part> all = new ArrayList<>();
		float largest = 1e-6f;
		for (int i = 0; i < lives; i++) {
			all.add(PkbProgramPlayer.live(layer, FRAME, i, seconds));
			for (final float[] drawn : all.get(i).drawn) {
				largest = Math.max(largest, Math.max(length(drawn, null, EffectPlayer.WIDTH, 3),
						layer.hasRibbon() ? 0 : length(drawn, null, EffectPlayer.HEIGHT, 3)));
			}
		}
		final int frames = Math.round(seconds / FRAME);
		for (int frame = 1; frame <= frames; frame++) {
			if (frame == this.stopFrame) {
				engine.stop();
				program.stop();
			}
			engine.frame(FRAME, frame * FRAME * this.speed);
			program.move(frame * FRAME * this.speed, this.speed);
			program.frame();
			final List<float[]> drawn = engine.drawn();
			final int count = program.getDrawn().size();
			program.getDrawn().forEach(part -> this.placesOfProgram.add(part.last()));
			drawn.forEach(this.places::add);
			this.parts = Math.max(this.parts, Math.abs(count - drawn.size()));
			this.meanParts += drawn.size() / (float) frames;
			this.meanOfProgram += count / (float) frames;
			final boolean together = layer.hasRibbon() || layer.isEndless() || (this.speed > 0) || this.timed;
			for (final float[] particle : drawn) {
				if (together && program.getDrawn().isEmpty()) {
					continue;
				}
				float[] nearest = null;
				float least = Float.POSITIVE_INFINITY;
				for (final PkbProgramPlayer.Part part : together ? program.getDrawn() : all) {
					final int step = together ? part.drawn.size() - 1 : Math.min(Math.round(particle[EffectPlayer.SECONDS] / FRAME), part.drawn.size() - 1);
					final float[] differences = differences(particle, part.drawn.get(step), largest, layer.hasRibbon());
					final float sum = (differences[0] / largest) + differences[1] + differences[2]
							+ (differences[3] / 90);
					if (sum < least) {
						least = sum;
						nearest = differences;
					}
				}
				this.place = Math.max(this.place, nearest[0]);
				this.size = Math.max(this.size, nearest[1]);
				this.color = Math.max(this.color, nearest[2]);
				this.turn = Math.max(this.turn, nearest[3]);
			}
		}
	}

	private int life(final PkbProgramWriter init) {
		return this.file.program(INIT, init.store(init.floats(0.5f), "self.invLife"));
	}

	/** Goes by a velocity, which is in the state when none is given, and falls by so much, step by step. */
	private static PkbProgramWriter goes(final PkbProgramWriter varying, final float[] velocity, final float fall) {
		final int dt = register(PkbValue.FLOAT, 20);
		final int steps = register(PkbValue.FLOAT3, 21);
		final int place = register(PkbValue.FLOAT3, 22);
		final int time = register(PkbValue.FLOAT, 23);
		final int fallen = register(PkbValue.FLOAT, 24);
		final int way = register(PkbValue.FLOAT3, 25);
		varying.u8(0x43).u32(dt).u16(varying.external("scene.dt", "float")).u8(0x6F).u32(steps, dt);
		varying.u8(0x43).u32(place).u16(varying.external("place", "float3"));
		if (velocity == null) {
			varying.u8(0x43).u32(way).u16(varying.external("way", "float3")).u8(0x73).u32(steps, steps, way);
		}
		else {
			varying.u8(0x73).u32(steps, steps, varying.floats(velocity));
		}
		varying.u8(0x71).u32(place, place, steps).store(place, "place");
		// half the fall times the square of the time
		varying.u8(0x43).u32(time).u16(varying.external("time", "float")).u8(0x71).u32(time, time, dt).store(time, "time");
		varying.u8(0x73).u32(fallen, time, time).u8(0x73).u32(fallen, fallen, varying.floats(-fall / 2));
		varying.u8(0x4C, 2).u32(steps, varying.floats(0), varying.floats(0), fallen);
		return varying.u8(0x71).u32(place, place, steps).store(place, "n30__Position");
	}

	/**
	 * The kinds, with how far each may be off: the place, the shares of the size and the color, the degrees of the turn,
	 * the number of parts at a moment and the share of it in the mean.
	 */
	enum Kind {
		UP(0.51f, 0.01f, 0.01f, 0.1f, 1, 0.01f), TINTED(0, 0.01f, 0.1f, 0.1f, 1, 0.01f),
		SIZED(0, 0.02f, 0.01f, 0.1f, 1, 0.01f), TURNED(0, 0.01f, 0.01f, 5, 1, 0.01f),
		TURNING(0, 0.01f, 0.01f, 10, 1, 0.01f), AXIAL(0, 0.01f, 0.01f, 0.1f, 1, 0.01f),
		SPHEROID(0, 0.01f, 0.01f, 0.2f, 1, 0.01f), CAPSULE(0, 0.01f, 0.01f, 0.1f, 1, 0.01f),
		PLANE(0, 0.01f, 0.01f, 0.1f, 1, 0.01f), RANDOM_AXIS(0, 0.01f, 0.01f, 20, 1, 0.01f),
		BURSTS(0, 0.01f, 0.01f, 0.1f, 1, 0.02f), LATE_CHILD(0, 0.01f, 0.01f, 0.1f, 2, 0.02f),
		/** The next sequence may show it on, so it begins to go a quarter of a second after the stop. */
		STANDING(0, 0.01f, 0.6f, 0.1f, 1, 1),
		/** After a sequence that nothing follows on: in the program they stay, but are not seen. */
		FADING(0, 0.01f, 0.01f, 0.1f, 1, 1), TRAIL(0.1f, 0.01f, 0.01f, 0, 2, 0.02f),
		MORTAL_TRAIL(0.1f, 0.01f, 0.01f, 0, 2, 0.05f), ONE_START(1, 0.01f, 0.01f, 0, 5, 0.05f),
		/** A stretch of the way is five long. */
		LEFT_ON_WAY(5.1f, 0.04f, 0.04f, 0.1f, 2, 0.04f),
		ACROSS(0.01f, 0.01f, 0.01f, 0.1f, 1, 0.01f),
		/** The nearest of the lives at the end of a way of a hundred is so far off. */
		SCATTERED(14, 0.01f, 0.01f, 0.1f, 1, 0.01f), WAY_AXIS(14, 0.01f, 0.01f, 8, 1, 0.01f),
		BIRTH_PLACE(7, 0.01f, 0.01f, 0.1f, 1, 0.01f), SLOWED(0.4f, 0.01f, 0.01f, 0.1f, 1, 0.01f),
		/** Smoke of one that flies, or goes round, which is told from where that is. */
		COMET(0.2f, 0.01f, 0.01f, 0.1f, 2, 0.03f), COMET_LEFT(0.2f, 0.01f, 0.01f, 0.1f, 2, 0.03f),
		COMET_ROUND(0.2f, 0.01f, 0.01f, 0.1f, 2, 0.03f),
		/** One that never dies. */
		CIRCLING(0.5f, 0.01f, 0.01f, 0.1f, 1, 0.02f),
		/** From where the effect was at the birth. */
		LEFT_BEHIND(1.1f, 0.02f, 0.01f, 0.1f, 1, 0.02f),
		/** Always beside the effect. */
		TAKEN_ALONG(0.1f, 0.02f, 0.01f, 0.1f, 1, 0.02f);

		private final float[] limits;

		Kind(final float... limits) {
			this.limits = limits;
		}
	}

	private static void compare(final Kind... kinds) {
		final List<String> tooFar = new ArrayList<>();
		for (final Kind kind : kinds) {
			final PkbPlayTest test = new PkbPlayTest();
			test.play(kind);
			final float[] is = { test.place, test.size, test.color, test.turn, test.parts,
					Math.abs(test.meanParts - test.meanOfProgram) / test.meanOfProgram };
			for (int i = 0; i < is.length; i++) {
				if (!(is[i] <= (kind.limits[i] + 1e-3f))) {
					tooFar.add(kind + ": " + test);
					break;
				}
			}
		}
		assertEquals(new ArrayList<>(), tooFar);
	}

	@Test
	void whatAddsAndCoversKeepsItsColorHoweverClearItIs() {
		this.file.layer(-1, links(8, this.file.renderer(PkbRenderer.BILLBOARD, PkbRenderer.BLEND_BLEND_ADD, 0)),
				links(10, life(new PkbProgramWriter()), comes(null, 10)),
				field(9, this.file.program(VARYING, changes(new PkbProgramWriter()))));
		final EffectPlayer player = engine(this.file.effect());
		assertArrayEquals(new int[] { GL20.GL_ONE, GL20.GL_ONE_MINUS_SRC_ALPHA }, player.blend());
		for (int frame = 0; frame < 110; frame++) {
			player.frame(FRAME, 0);
		}
		final float[] oldest = player.drawn().get(0);
		assertEquals(1, oldest[EffectPlayer.COLOR], 0.01f);
		assertTrue(oldest[EffectPlayer.ALPHA] < 0.3f);
	}

	@Test
	void theLookOverTheLifeIsThatOfTheProgram() {
		compare(Kind.UP, Kind.TINTED, Kind.SIZED, Kind.TURNED, Kind.TURNING);
	}

	@Test
	void theAxesOverTheLifeAreThoseOfTheProgram() {
		compare(Kind.AXIAL, Kind.SPHEROID, Kind.CAPSULE, Kind.PLANE, Kind.RANDOM_AXIS);
	}

	@Test
	void asManyComeAndGoAsTheProgramStarts() {
		compare(Kind.BURSTS, Kind.LATE_CHILD, Kind.STANDING, Kind.FADING, Kind.LEFT_ON_WAY);
	}

	@Test
	void ribbonsLieWhereTheProgramHasThem() {
		compare(Kind.TRAIL, Kind.MORTAL_TRAIL, Kind.ONE_START);
	}

	@Test
	void theWaysAreNoFurtherFromTheProgramThanTheyWere() {
		compare(Kind.ACROSS, Kind.SCATTERED, Kind.WAY_AXIS, Kind.BIRTH_PLACE, Kind.SLOWED);
	}

	@Test
	void whatAMovingParentLeavesIsBornWhereThatIs() {
		compare(Kind.COMET, Kind.COMET_LEFT, Kind.COMET_ROUND);
	}

	/** Of three parents that leave the effect together with 3 a second, and each die at another time. */
	@Test
	void eachParentIsWhereItsOwnLifeHasIt() {
		this.file.parentsAtOnce = 3;
		final EffectPlayer player = engine(this.file.trail(links(8, this.file.billboard()), 0.25f));
		int born = 0;
		for (int frame = 1; (frame * FRAME) < 0.3f; frame++) {
			player.frame(FRAME, 0);
			for (final float[] drawn : player.drawn()) {
				if (drawn[EffectPlayer.SECONDS] < (1.5f * FRAME)) {
					assertEquals(3 * frame * FRAME, drawn[EffectPlayer.PLACE], 0.1f);
					born++;
				}
			}
		}
		assertTrue(born > 6, born + " born");
	}

	@Test
	void theWaysGoWithTheModelOnlyWhereTheProgramSaysSo() {
		compare(Kind.LEFT_BEHIND, Kind.TAKEN_ALONG);
	}

	/** The push is of the effect, the wind from the side and the pull to the ground are of the world. */
	@Test
	void theWaysTurnWithTheModelButNotThePullOfTheWorld() {
		for (int axis = 0; axis < 3; axis++) {
			final PkbPlayTest test = new PkbPlayTest();
			test.turnedAbout = axis;
			test.timed = true;
			test.play(Kind.LEFT_BEHIND);
			// one is born up to a frame later than the other, and falls by nearly two in one at the end
			assertEquals(0, test.place, 2, test::toString);
		}
	}

	@Test
	void theWaysAreAsLargeAsTheModel() {
		final PkbEffect effect = pushed(false);
		final EffectPlayer usual = engine(effect);
		final EffectPlayer large = engine(effect);
		large.turn(new Quaternion(), 3);
		for (int frame = 1; frame <= 60; frame++) {
			usual.frame(FRAME, 0);
			large.frame(FRAME, 0);
		}
		for (int i = 0; i < usual.drawn().size(); i++) {
			for (int axis = 0; axis < 3; axis++) {
				assertEquals(3 * usual.drawn().get(i)[EffectPlayer.PLACE + axis],
						large.drawn().get(i)[EffectPlayer.PLACE + axis], 0.01f);
			}
		}
		assertTrue(usual.drawn().get(0)[EffectPlayer.PLACE + 1] > 10);
	}

	/** Pushed to the side and up by the effect and to another side and down by the world. */
	private PkbEffect pushed(final boolean taken) {
		final PkbProgramWriter init = new PkbProgramWriter();
		final PkbProgramWriter varying = new PkbProgramWriter();
		final int place = register(PkbValue.FLOAT3, 26);
		final int way = register(PkbValue.FLOAT3, 27);
		if (taken) {
			varying.call("xform_l2w_f_masked", NONE, place, varying.floats(5, 10, 15), varying.ints(19));
			return lying(1, init, changes(varying).store(place, "n30__Position"));
		}
		init.call("xform_l2w_f_masked", NONE, place, init.floats(0, 0, 0), init.ints(17)).store(place, "place");
		init.call("xform_l2w_d_masked", NONE, way, init.floats(10, 20, 40), init.ints(18));
		init.u8(0x71).u32(way, way, init.floats(5, 0, 0)).store(way, "way");
		return lying(1, init, goes(changes(varying), null, 30));
	}

	@Test
	void whatNeverDiesGoesRoundAsTheProgramHasIt() {
		compare(Kind.CIRCLING);
	}

	/** Each place on the sphere is as likely, so that the mean of many is its middle. */
	@Test
	void theBirthsAndTheWaysAreSpreadAsThoseOfTheProgram() {
		for (final Kind kind : new Kind[] { Kind.SCATTERED, Kind.BIRTH_PLACE }) {
			final PkbPlayTest test = new PkbPlayTest();
			test.play(kind);
			for (int axis = 0; axis < 3; axis++) {
				assertEquals(test.placesOfProgram.middle(axis), test.places.middle(axis), 5, test::toString);
				assertEquals(test.placesOfProgram.spread(axis), test.places.spread(axis), 4, test::toString);
			}
		}
	}

	/** One layer of ten a second that live two seconds. */
	private PkbEffect lying(final int mode, final PkbProgramWriter init, final PkbProgramWriter varying) {
		this.file.layer(-1, links(8, this.file.renderer(PkbRenderer.BILLBOARD, 0, mode)), links(10, life(init), comes(null, 10)),
				field(9, this.file.program(VARYING, varying)));
		return this.file.effect();
	}

	/** Has so many come a second, with an event if there is one. */
	private int comes(final String event, final float perSecond) {
		final PkbProgramWriter writer = new PkbProgramWriter();
		final int dt = register(PkbValue.FLOAT, 1);
		final int rest = register(PkbValue.FLOAT, 2);
		final int started = register(PkbValue.INT3, 0);
		writer.u8(0x43).u32(dt).u16(writer.external("scene.dt", "float"));
		writer.u8(0x43).u32(rest).u16(writer.external("rest", "float"));
		writer.call("generate", NONE, started, rest, dt, writer.floats(1 / perSecond)).store(started, "rest");
		if (event != null) {
			final int slot = writer.external(event, "event");
			writer.call("initPayload", slot, VOID, VOID, started).call("kick", slot, VOID);
		}
		return this.file.program(FIXED_STEP, writer);
	}

	private static int ratio(final PkbProgramWriter varying) {
		final int ratio = register(PkbValue.FLOAT, 1);
		varying.u8(0x43).u32(ratio).u16(varying.external("self.lifeRatio", "float"));
		return ratio;
	}

	/** Stores a size and a color that change over the life. */
	private static PkbProgramWriter changes(final PkbProgramWriter varying) {
		final int ratio = ratio(varying);
		final int size = register(PkbValue.FLOAT, 2);
		final int alpha = register(PkbValue.FLOAT, 3);
		final int color = register(PkbValue.FLOAT4, 4);
		varying.u8(0x73).u32(size, ratio, ratio).u8(0x73).u32(size, size, varying.floats(20)).u8(0x71).u32(size, size,
				varying.floats(5));
		varying.u8(0x72).u32(alpha, varying.floats(1), ratio);
		varying.u8(0x4C, 3).u32(color, varying.floats(1), alpha, ratio, alpha);
		return varying.store(size, "n30__Size").store(color, "n30__Color");
	}

	private static PkbProgramWriter random(final String name, final int bank, final float low, final float high) {
		final PkbProgramWriter init = new PkbProgramWriter();
		final int number = register(bank, 5);
		return init.call("rand", NONE, number, bank == PkbValue.FLOAT ? init.floats(low) : init.floats(low, low, low),
				bank == PkbValue.FLOAT ? init.floats(high) : init.floats(high, high, high)).store(number, name);
	}

	private static PkbProgramWriter direction(final String name, final float length) {
		final PkbProgramWriter init = new PkbProgramWriter();
		final int number = register(PkbValue.FLOAT3, 5);
		return init.call("vrand", NONE, number, init.floats(length), init.floats(length)).store(number, name);
	}

	private void play(final Kind kind) {
		final PkbProgramWriter init = new PkbProgramWriter();
		final PkbProgramWriter varying = new PkbProgramWriter();
		switch (kind) {
		case UP:
			play(lying(1, init, goes(changes(varying), new float[] { 0, 0, 40 }, 30)), 1, 6);
			break;
		case ACROSS:
			play(lying(1, init, goes(changes(varying), new float[] { 0, 30, 40 }, 0)), 1, 6);
			break;
		case SCATTERED:
			play(lying(1, direction("way", 50), goes(changes(varying), null, 0)), LIVES, 20);
			break;
		case BIRTH_PLACE:
			play(lying(1, direction("place", 50), goes(changes(varying), new float[] { 0, 0, 40 }, 0)), LIVES, 20);
			break;
		case TINTED: {
			final int color = register(PkbValue.FLOAT3, 1);
			varying.u8(0x43).u32(color).u16(varying.external("tint", "float3")).store(color, "n30__Color");
			play(lying(1, random("tint", PkbValue.FLOAT3, 0, 1), varying), LIVES, 20);
			break;
		}
		case TURNED:
		case TURNING: {
			final int ratio = ratio(varying);
			final int start = register(PkbValue.FLOAT, 2);
			final int angle = register(PkbValue.FLOAT, 3);
			varying.u8(0x43).u32(start).u16(varying.external("start", "float"));
			if (kind == Kind.TURNING) {
				varying.u8(0x73).u32(ratio, ratio, start);
			}
			varying.u8(0x71).u32(angle, start, ratio).store(angle, "n30__Rotation");
			play(lying(1, random("start", PkbValue.FLOAT, 0, 3), varying), LIVES, 20);
			break;
		}
		case AXIAL:
		case SPHEROID:
		case CAPSULE:
		case PLANE: {
			final int axis = register(PkbValue.FLOAT3, 6);
			final int ratios = register(PkbValue.FLOAT3, 7);
			changes(varying).u8(0x6F).u32(ratios, register(PkbValue.FLOAT, 1)).u8(0x73).u32(axis, ratios, varying.floats(20, 10, 0))
					.u8(0x71).u32(axis, axis, varying.floats(5, 0, 15)).store(axis, "n30__Axis");
			varying.store(varying.floats(0, 0, 1), "n30__NormalAxis");
			play(lying(kind == Kind.AXIAL ? PkbRenderer.AXIAL : kind == Kind.SPHEROID ? PkbRenderer.AXIAL_SPHEROID
					: kind == Kind.CAPSULE ? PkbRenderer.AXIAL_CAPSULE : PkbRenderer.PLANE, init, varying), 1, 6);
			break;
		}
		case RANDOM_AXIS:
			play(lying(PkbRenderer.AXIAL, direction("n30__Axis", 20), changes(varying)), LIVES, 20);
			break;
		case WAY_AXIS: {
			final int way = register(PkbValue.FLOAT3, 6);
			goes(changes(varying), null, 0).u8(0x43).u32(way).u16(varying.external("way", "float3")).store(way, "n30__Axis");
			play(lying(PkbRenderer.AXIAL, direction("way", 50), varying), LIVES, 20);
			break;
		}
		case BURSTS: {
			final int times = this.file.object("CParticleNodeSamplerData_EventStream", field(10, 3, 0f, 0.01f, 1.51f));
			this.file.layer(-1, links(7, this.file.sampler("stream", times)), links(10, this.file.startsAt("born")));
			this.file.eventSlot("born", 0);
			this.file.layer(0, links(8, this.file.billboard()), links(10, life(init)),
					field(9, this.file.program(VARYING, changes(varying))));
			play(this.file.effect(), 1, 6);
			break;
		}
		case LATE_CHILD: {
			final PkbProgramWriter dying = new PkbProgramWriter();
			final int late = register(PkbValue.INT, 6);
			final int ended = register(PkbValue.FLOAT, 7);
			final int ratio = ratio(dying);
			// whole numbers leave out the fraction
			dying.u8(0x73).u32(ended, ratio, dying.floats(1.001f)).u8(0x4B).u32(late, ended);
			this.file.layer(-1, links(10, this.file.storesInverseLifetime(INIT, 0), comes("born", 20)));
			this.file.eventSlot("born", 0);
			this.file.layer(0, links(10, this.file.storesInverseLifetime(INIT, 2),
					this.file.program(FIXED_STEP, PkbEffectTest.starts(dying, "OnDeath", late))));
			this.file.eventSlot("OnDeath", 1);
			this.file.layer(1, links(8, this.file.billboard()), links(10, life(init)),
					field(9, this.file.program(VARYING, changes(varying))));
			play(this.file.effect(), 1, 6);
			break;
		}
		case SIZED: {
			final int factor = register(PkbValue.FLOAT, 8);
			final int size = register(PkbValue.FLOAT, 2);
			changes(varying).u8(0x43).u32(factor).u16(varying.external("factor", "float"));
			varying.u8(0x73).u32(size, size, factor).store(size, "n30__Size");
			play(lying(1, random("factor", PkbValue.FLOAT, 1, 3), varying), LIVES, 20);
			break;
		}
		case SLOWED: {
			final int dt = register(PkbValue.FLOAT, 20);
			final int steps = register(PkbValue.FLOAT3, 21);
			final int place = register(PkbValue.FLOAT3, 22);
			final int way = register(PkbValue.FLOAT3, 23);
			final int less = register(PkbValue.FLOAT3, 24);
			init.store(init.floats(0, 0, 100), "way");
			changes(varying).u8(0x43).u32(dt).u16(varying.external("scene.dt", "float")).u8(0x6F).u32(steps, dt);
			varying.u8(0x43).u32(way).u16(varying.external("way", "float3"));
			varying.u8(0x43).u32(place).u16(varying.external("place", "float3"));
			varying.u8(0x73).u32(less, way, steps).u8(0x71).u32(place, place, less).store(place, "place");
			varying.u8(0x73).u32(less, less, varying.floats(2, 2, 2)).u8(0x72).u32(way, way, less).store(way, "way");
			play(lying(1, init, varying.store(place, "n30__Position")), 1, 6);
			break;
		}
		case LEFT_ON_WAY:
			this.speed = 60;
			this.file.layer(-1, links(10, this.file.storesInverseLifetime(INIT, 0), this.file.startsAlongWay("__e_Trail", 5)));
			this.file.eventSlot("__e_Trail", 0);
			this.file.layer(0, links(8, this.file.billboard()), links(10, life(init)),
					field(9, this.file.program(VARYING, changes(varying))));
			play(this.file.effect(), 1, 6);
			break;
		case STANDING:
		case FADING:
			this.sequence = kind == Kind.FADING ? "Death" : this.sequence;
			this.stopFrame = 240;
			play(this.file.comesAndGoes(false, true), 1, 6);
			break;
		case COMET:
		case COMET_LEFT:
		case COMET_ROUND:
			this.file.sentAs = kind == Kind.COMET_LEFT ? "Position" : "Place";
			this.timed = true;
			this.file.trailTurns = kind == Kind.COMET_ROUND;
			play(this.file.trail(links(8, this.file.billboard()), kind == Kind.COMET_ROUND ? 0 : 0.25f), 1,
					kind == Kind.COMET_ROUND ? 7 : 6);
			break;
		case CIRCLING: {
			final int dt = register(PkbValue.FLOAT, 1);
			final int time = register(PkbValue.FLOAT, 2);
			final int angle = register(PkbValue.FLOAT, 3);
			final int side = register(PkbValue.FLOAT2, 4);
			final int place = register(PkbValue.FLOAT3, 5);
			varying.u8(0x43).u32(dt).u16(varying.external("scene.dt", "float"));
			varying.u8(0x43).u32(time).u16(varying.external("time", "float")).u8(0x71).u32(time, time, dt).store(time, "time");
			varying.u8(0x73).u32(angle, time, varying.floats(3)).u8(0x4F, 7).u32(side, angle);
			varying.u8(0x4C, 1).u32(place, side, varying.floats(0)).u8(0x73).u32(place, place, varying.floats(20, 20, 20))
					.store(place, "n30__Position");
			this.file.layer(-1, links(8, this.file.billboard()),
					links(10, this.file.storesInverseLifetime(INIT, 0), this.file.emits(1)), field(9, this.file.program(VARYING, varying)));
			play(this.file.effect(), 1, 9);
			break;
		}
		case LEFT_BEHIND:
		case TAKEN_ALONG:
			this.speed = this.turnedAbout >= 0 ? 0 : 60;
			play(pushed(kind == Kind.TAKEN_ALONG), 1, 6);
			break;
		case TRAIL:
			play(this.file.trail(links(8, this.file.ribbon()), 0), 1, 9.9f);
			break;
		case MORTAL_TRAIL:
			play(this.file.trail(links(8, this.file.ribbon()), 1), LIVES, 20);
			break;
		case ONE_START:
			play(this.file.startOfFive(), LIVES, 20);
			break;
		default:
			throw new IllegalArgumentException(kind.name());
		}
	}
}
