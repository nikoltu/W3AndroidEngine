package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.datasources.IndependentStream;
import com.etheller.warsmash.datasources.LayeredDataSource;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.ModelViewer;
import com.etheller.warsmash.viewer5.PathSolver;
import com.etheller.warsmash.viewer5.Resource;
import com.etheller.warsmash.viewer5.SceneLightManager;
import com.etheller.warsmash.viewer5.handlers.mdx.pkb.PkbCache;
import com.etheller.warsmash.viewer5.handlers.mdx.pkb.PkbEffectFiles;
import com.hiveworkshop.rms.parsers.mdlx.MdlxBone;
import com.hiveworkshop.rms.parsers.mdlx.MdlxGeoset;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxParticleEmitter2;
import com.hiveworkshop.rms.parsers.mdlx.MdlxParticleEmitterPopcorn;
import com.hiveworkshop.rms.parsers.mdlx.MdlxSequence;

/** A Reforged model shows the effect files that fit the engine's particles, and stand-ins for the others. */
class ReforgedEffectsTest {
	private static final String MODEL = "units\\test.mdx";
	private static final String TEXTURE = "Textures/FX/a.dds";
	private static final String CLASSIC = "classic ";

	private static int nextFile;

	private final Files files = new Files();
	private final TestViewer viewer = TestObjects.allocate(TestViewer.class);
	private final float scaleBefore = ClassicEffects.emissionScale;
	/** The results are kept for the whole run: each test has files of its own names. */
	private final String fits = "fx/fits" + (++nextFile);
	private final String ribbon = "fx/ribbon" + nextFile;
	private final String broken = "fx/broken" + nextFile;

	ReforgedEffectsTest() {
		this.files.put(GraphicsSet.DE.getPackages()[0] + "\\units\\human\\footman\\footman.mdx", new byte[1]);
		this.files.put("_de.w3mod/" + TEXTURE, new byte[1]);
		this.files.put("textures/genericglow64.blp", new byte[1]);
		this.files.put("_de.w3mod/" + this.fits + ".pkb", PkbEffectFiles.billboards(TEXTURE));
		this.files.put("_de.w3mod/" + this.ribbon + ".pkb", PkbEffectFiles.ribbons(TEXTURE));
		final byte[] damaged = PkbEffectFiles.billboards(TEXTURE);
		this.files.put("_de.w3mod/" + this.broken + ".pkb", java.util.Arrays.copyOf(damaged, damaged.length / 2));
		this.viewer.dataSource = LayeredDataSource.wrap(this.files, GraphicsSet.DE, "enus");
	}

	@AfterEach
	void tearDown() {
		ClassicEffects.emissionScale = this.scaleBefore;
	}

	private void turnOn() {
		this.viewer.setEffectFiles(new PkbCache());
	}

	private static MdlxBone bone(final int id) {
		final MdlxBone bone = new MdlxBone();
		bone.name = "bone" + id;
		bone.objectId = id;
		return bone;
	}

	/** A model of a bone and, on it, a popcorn emitter for each of the effects. */
	private static MdlxModel model(final boolean visible, final String... effects) {
		final MdlxModel model = new MdlxModel();
		model.version = 1000;
		if (visible) {
			model.geosets.add(new MdlxGeoset());
		}
		for (int i = 0; i < effects.length; i++) {
			model.bones.add(bone(i));
			model.pivotPoints.add(new float[3]);
		}
		for (int i = 0; i < effects.length; i++) {
			final MdlxParticleEmitterPopcorn popcorn = new MdlxParticleEmitterPopcorn();
			popcorn.name = "effect" + i;
			popcorn.objectId = effects.length + i;
			popcorn.parentId = i;
			popcorn.path = effects[i] + ".pkfx";
			popcorn.emissionRate = 1;
			popcorn.speed = 1;
			popcorn.alpha = 1;
			model.particleEmittersPopcorn.add(popcorn);
			model.pivotPoints.add(new float[] { i, 0, 0 });
		}
		return model;
	}

	/** The Classic model has a particle emitter on each of the bones. */
	private static MdlxModel classicModel(final int count) {
		final MdlxModel model = new MdlxModel();
		model.version = 800;
		for (int i = 0; i < count; i++) {
			model.bones.add(bone(i));
			model.pivotPoints.add(new float[3]);
		}
		for (int i = 0; i < count; i++) {
			final MdlxParticleEmitter2 emitter = new MdlxParticleEmitter2();
			emitter.name = CLASSIC + i;
			emitter.objectId = count + i;
			emitter.parentId = i;
			emitter.emissionRate = 5;
			emitter.headIntervals = new long[][] { { 0, 0, 1 }, { 0, 0, 1 } };
			emitter.tailIntervals = new long[][] { { 0, 0, 1 }, { 0, 0, 1 } };
			model.particleEmitters2.add(emitter);
			model.pivotPoints.add(new float[3]);
		}
		return model;
	}

	private static byte[] bytes(final MdlxModel model) {
		final ByteBuffer written = model.saveMdx();
		final byte[] bytes = new byte[written.remaining()];
		written.get(bytes);
		return bytes;
	}

	private void addClassic(final int count) {
		this.files.put(MODEL, bytes(classicModel(count)));
	}

	private MdlxModel resolve(final MdlxModel model) {
		return ClassicEffects.resolve(this.viewer, MODEL, model);
	}

	private static List<String> emitters(final MdlxModel model) {
		final List<String> names = new ArrayList<>();
		for (final MdlxParticleEmitter2 emitter : model.particleEmitters2) {
			names.add(emitter.name);
		}
		return names;
	}

	@Test
	void turnedOffTheStandInsAreAsBefore() throws IOException {
		addClassic(2);
		final MdlxModel expected = model(true, this.fits, this.ribbon);
		assertTrue(ClassicEffects.graft(expected, new MdlxModel(this.files.read(MODEL)), Collections.emptySet()));
		final MdlxModel is = resolve(model(true, this.fits, this.ribbon));
		assertEquals(List.of(CLASSIC + 0, CLASSIC + 1), emitters(is));
		// the empty geosets cannot be written
		expected.geosets.clear();
		is.geosets.clear();
		assertArrayEquals(bytes(expected), bytes(is));
		assertEquals(0, this.files.effectReads);
		assertNotSame(is, resolve(model(false, this.fits)), "the Classic model stands for one that is all effect");
	}

	@Test
	void anEffectThatFitsIsShownWithoutAStandIn() {
		addClassic(1);
		turnOn();
		final MdlxModel model = model(true, this.fits);
		assertSame(model, resolve(model));
		assertEquals(List.of("effect0 (effect 0)"), emitters(model));
		final MdlxParticleEmitter2 emitter = model.particleEmitters2.get(0);
		assertEquals(PkbEffectFiles.LIFETIME, emitter.lifeSpan);
		assertEquals(PkbEffectFiles.RATE, emitter.emissionRate, 1e-3f);
	}

	@Test
	void aRibbonEffectKeepsItsClassicEmitters() {
		addClassic(1);
		turnOn();
		assertEquals(List.of(CLASSIC + 0), emitters(resolve(model(true, this.ribbon))));
		assertEquals(List.of(CLASSIC + 0), emitters(resolve(model(true, "fx/missing"))));
	}

	@Test
	void aBrokenFileIsToldOnceAndReplaced() {
		turnOn();
		final ByteArrayOutputStream log = new ByteArrayOutputStream();
		final PrintStream out = System.out;
		final PrintStream err = System.err;
		try (PrintStream stream = new PrintStream(log, true)) {
			System.setOut(stream);
			System.setErr(stream);
			for (int map = 0; map < 2; map++) {
				turnOn();
				for (int i = 0; i < 2; i++) {
					assertEquals(List.of("effect0 (fallback)"), emitters(resolve(model(true, this.broken))));
				}
			}
		}
		finally {
			System.setOut(out);
			System.setErr(err);
		}
		assertEquals(1, log.toString().split(this.broken, -1).length - 1, log.toString());
		assertEquals(1, this.files.effectReads);
	}

	@Test
	void eachNodeOfAModelIsHandledOnItsOwn() {
		turnOn();
		assertEquals(List.of("effect0 (effect 0)", "effect1 (fallback)"),
				emitters(resolve(model(true, this.fits, this.ribbon))));
		addClassic(2);
		final MdlxModel model = resolve(model(true, this.fits, this.ribbon));
		assertEquals(List.of("effect0 (effect 0)", CLASSIC + 1), emitters(model));
		final MdlxParticleEmitter2 classic = model.particleEmitters2.get(1);
		assertEquals(1, classic.parentId);
		assertEquals(model.pivotPoints.size() - 1, classic.objectId);
		// the only Classic emitter stands for the effect that is played, so the other one gets a plain glow
		addClassic(1);
		assertEquals(List.of("effect0 (effect 0)", "effect1 (fallback)"),
				emitters(resolve(model(true, this.fits, this.ribbon))));
	}

	@Test
	void aModelThatIsAllEffectStaysOnlyWhenEveryEffectIsShown() {
		addClassic(2);
		turnOn();
		final MdlxModel shown = model(false, this.fits, this.fits);
		assertSame(shown, resolve(shown));
		assertEquals(2, shown.particleEmitters2.size());
		assertEquals(List.of(CLASSIC + 0, CLASSIC + 1), emitters(resolve(model(false, this.fits, this.ribbon))));
	}

	@Test
	void theGlowOfAHeroStays() {
		addClassic(2);
		turnOn();
		assertEquals(List.of("effect1 (effect 0)", "effect0 (ground)", "effect0 (body)"),
				emitters(resolve(model(true, "SharedFX/Hero_Glow/Hero_Glow", this.fits))));
	}

	@Test
	void theScaleOfTheEffectsHolds() {
		turnOn();
		ClassicEffects.emissionScale = 0.5f;
		assertEquals(PkbEffectFiles.RATE / 2,
				resolve(model(true, this.fits)).particleEmitters2.get(0).emissionRate, 1e-3f);
		ClassicEffects.emissionScale = 0;
		assertTrue(resolve(model(true, this.fits)).particleEmitters2.isEmpty());
	}

	@Test
	void anEffectIsPlayedWithoutItsRibbon() {
		final String ribbon = this.fits + "ribbon";
		this.files.put("_de.w3mod/" + ribbon + ".pkb", PkbEffectFiles.withRibbon(TEXTURE));
		turnOn();
		final List<MdlxParticleEmitter2> emitters = resolve(model(true, ribbon)).particleEmitters2;
		assertEquals(4, emitters.size());
		assertEquals("effect0 (effect 0)", emitters.get(0).name);
	}

	@Test
	void theScaleHoldsForABurst() {
		final String burst = this.fits + "burst";
		this.files.put("_de.w3mod/" + burst + ".pkb", PkbEffectFiles.burst(TEXTURE));
		turnOn();
		ClassicEffects.emissionScale = 0.5f;
		final MdlxModel model = model(true, burst);
		final MdlxSequence stand = new MdlxSequence();
		stand.name = "Stand";
		stand.interval[1] = 1000;
		model.sequences.add(stand);
		final MdlxParticleEmitter2 emitter = resolve(model).particleEmitters2.get(0);
		assertEquals("effect0 (effect 0)", emitter.name);
		assertEquals(1, emitter.squirt);
		assertArrayEquals(new float[] { PkbEffectFiles.BURST / 2f }, (float[]) emitter.timelines.get(0).values[0]);
	}

	@Test
	void anEffectThatEmitsNothingByItselfKeepsItsStandIn() {
		addClassic(1);
		turnOn();
		final MdlxModel model = model(true, this.fits);
		model.particleEmittersPopcorn.get(0).emissionRate = 0;
		assertEquals(List.of(CLASSIC + 0), emitters(resolve(model)));
	}

	@Test
	void theFileIsReadAheadOnTheHelperAndKeptForTheRun() throws InterruptedException {
		turnOn();
		final MdlxModel model = model(true, this.fits);
		final Thread helper = new Thread(
				() -> ClassicEffects.prepare(this.viewer.getEffectFiles(), this.viewer.dataSource, model));
		helper.start();
		helper.join();
		assertEquals(1, this.files.effectReads);
		assertSame(helper, this.files.reader);
		resolve(model);
		turnOn();
		assertEquals(1, resolve(model(true, this.fits.toUpperCase(Locale.ROOT))).particleEmitters2.size());
		assertEquals(1, this.files.effectReads);
	}

	@Test
	void aFileOfTheOwnersThreadIsNotReadOnTheHelper() {
		turnOn();
		this.files.independent = false;
		final MdlxModel model = model(true, this.fits);
		ClassicEffects.prepare(this.viewer.getEffectFiles(), this.viewer.dataSource, model);
		assertEquals(0, this.files.effectReads);
		assertEquals(1, resolve(model).particleEmitters2.size());
		assertEquals(1, this.files.effectReads);
	}

	@Test
	void aMapsOwnFileIsNotTakenForTheOneOfTheGame() {
		turnOn();
		assertEquals(List.of("effect0 (effect 0)"), emitters(resolve(model(true, this.fits))));
		this.files.put("_de.w3mod/" + this.fits + ".pkb", PkbEffectFiles.ribbons(TEXTURE));
		this.files.origin = "map";
		turnOn();
		assertEquals(List.of("effect0 (fallback)"), emitters(resolve(model(true, this.fits))));
	}

	private static final class TestViewer extends ModelViewer {
		private TestViewer() {
			super(null, null);
		}

		@Override
		public SceneLightManager createLightManager(final boolean simple) {
			return null;
		}

		@Override
		public Resource load(final String src, final PathSolver pathSolver, final Object solverParams) {
			return null;
		}
	}

	private static final class Files implements DataSource {
		private final Map<String, byte[]> files = new HashMap<>();
		private boolean independent = true;
		private String origin;
		private int effectReads;
		private Thread reader;

		private static String key(final String path) {
			return path.replace('/', '\\').toLowerCase(Locale.ROOT);
		}

		private void put(final String path, final byte[] content) {
			this.files.put(key(path), content);
		}

		private byte[] content(final String path) {
			if (key(path).endsWith(".pkb")) {
				this.effectReads++;
				this.reader = Thread.currentThread();
			}
			return this.files.get(key(path));
		}

		@Override
		public InputStream getResourceAsStream(final String filepath) {
			return has(filepath) ? new ByteArrayInputStream(content(filepath)) : null;
		}

		@Override
		public IndependentStream.Opener opener(final String filepath) {
			return this.independent && has(filepath) ? () -> getResourceAsStream(filepath) : null;
		}

		@Override
		public String originOf(final String filepath) {
			return this.origin;
		}

		@Override
		public File getFile(final String filepath) {
			return null;
		}

		@Override
		public File getDirectory(final String filepath) {
			return null;
		}

		@Override
		public ByteBuffer read(final String path) {
			return has(path) ? ByteBuffer.wrap(content(path)) : null;
		}

		@Override
		public boolean has(final String filepath) {
			return this.files.containsKey(key(filepath));
		}

		@Override
		public Collection<String> getListfile() {
			return this.files.keySet();
		}

		@Override
		public void close() {
		}
	}
}
