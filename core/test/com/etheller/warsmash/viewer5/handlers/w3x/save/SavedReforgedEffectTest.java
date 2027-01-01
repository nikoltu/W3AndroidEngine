package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.EmittedObjectUpdater;
import com.etheller.warsmash.viewer5.PathSolver;
import com.etheller.warsmash.viewer5.Resource;
import com.etheller.warsmash.viewer5.SimpleScene;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.Particle2;
import com.etheller.warsmash.viewer5.handlers.mdx.ParticleEmitter2;
import com.etheller.warsmash.viewer5.handlers.mdx.pkb.PkbEffectsOfAllKinds;
import com.etheller.warsmash.viewer5.handlers.mdx.pkb.PkbEffectsOfAllKinds.Time;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderSpellEffect;
import com.hiveworkshop.rms.parsers.mdlx.MdlxBone;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxSequence;

/** The particles of a Reforged effect go on in a loaded game: what is over stays over, and the rest is there again. */
class SavedReforgedEffectTest {
	private static final float FRAME = 1 / 50f;
	private static final int LENGTH = 20000;
	private static final float X = 3000;

	private static final class LoadingViewer extends War3MapViewer {
		private SavedReforgedEffectTest test;
		private RenderSpellEffect shown;

		private LoadingViewer() {
			super(null, null, null, null);
		}

		@Override
		public RenderSpellEffect addSpecialEffect(final String modelName, final float x, final float y,
				final float yaw) {
			this.shown = this.test.effect(x);
			return this.shown;
		}

		@Override
		public Resource load(final String src, final PathSolver pathSolver, final Object solverParams) {
			return null;
		}
	}

	private final MdxModel model = model();
	private final EmittedObjectUpdater updater = new EmittedObjectUpdater();
	private final SimpleScene scene = TestObjects.allocate(SimpleScene.class);

	SavedReforgedEffectTest() {
		final Camera camera = new Camera();
		camera.viewport(new Rectangle(0, 0, 800, 600));
		camera.perspective(1, 800f / 600, 16, 5000);
		camera.update();
		TestObjects.set(this.scene, "camera", camera);
		TestObjects.set(this.scene, "allInstances", new ArrayList<>());
		TestObjects.set(this.scene, "emitterObjectUpdater", this.updater);
	}

	private static MdxModel model() {
		final MdlxModel file = new MdlxModel();
		file.version = 1000;
		final MdlxSequence stand = new MdlxSequence();
		stand.name = "Stand";
		stand.interval = new long[] { 0, LENGTH };
		file.sequences.add(stand);
		final MdlxBone bone = new MdlxBone();
		bone.name = "bone";
		bone.objectId = 0;
		bone.parentId = -1;
		file.bones.add(bone);
		file.pivotPoints.add(new float[3]);
		PkbEffectsOfAllKinds.addOfAllTimes(file);
		final War3MapViewer viewer = TestObjects.allocate(LoadingViewer.class);
		TestObjects.set(viewer, "textureMappers", new HashMap<>());
		final MdxModel model = new MdxModel(null, viewer, ".mdx", null, "made.mdx");
		// the one texture is that of a file that names none
		file.textures.clear();
		try {
			model.load(file);
		}
		catch (final IOException e) {
			throw new AssertionError(e);
		}
		model.ok = true;
		return model;
	}

	private RenderSpellEffect effect(final float x) {
		final MdxComplexInstance instance = new MdxComplexInstance(this.model);
		instance.load();
		instance.scene = this.scene;
		instance.setLocation(x, 0, 0);
		return new RenderSpellEffect(instance, null, 0, RenderSpellEffect.DEFAULT_ANIMATION_QUEUE, SequenceUtils.EMPTY)
				.setOrigin("Test.mdx", null, null, x, 0, 0).holdUntilDestroyed();
	}

	private RenderSpellEffect loaded(final RenderSpellEffect effect) {
		final SavedEffect saved = SavedEffect.of(effect);
		TestObjects.set(saved, "liveObject", null);
		final LoadingViewer viewer = TestObjects.allocate(LoadingViewer.class);
		viewer.test = this;
		saved.show(viewer);
		return viewer.shown;
	}

	private void run(final float seconds, final float speed, final RenderSpellEffect... effects) {
		for (int i = 0; i < Math.round(seconds / FRAME); i++) {
			for (final RenderSpellEffect effect : effects) {
				final MdxComplexInstance instance = effect.getModelInstance();
				instance.setLocation(instance.localLocation.x + (speed * FRAME), 0, 0);
				effect.updateAnimations(null, FRAME);
				instance.recalculateTransformation();
				instance.updateAnimations(FRAME);
			}
			this.updater.update(FRAME);
		}
	}

	private static ParticleEmitter2 emitter(final RenderSpellEffect effect, final Time time) {
		return effect.getModelInstance().particleEmitters2.get(time.ordinal());
	}

	private static int alive(final RenderSpellEffect effect, final Time time) {
		return emitter(effect, time).alive;
	}

	@Test
	void whatIsOverStaysOverAndTheRestIsThereAgain() {
		final RenderSpellEffect first = effect(X);
		run(2, 0, first);
		assertEquals(0, alive(first, Time.ONE_SHOT));
		final RenderSpellEffect loaded = loaded(first);
		assertEquals(first.getModelInstance().frame, loaded.getModelInstance().frame);
		run(FRAME, 0, first, loaded);
		assertEquals(0, alive(loaded, Time.ONE_SHOT), "it went off long before the game was saved");
		assertEquals(3, alive(loaded, Time.STAYING));
		run(0.4f, 0, first, loaded);
		assertEquals(0, alive(loaded, Time.LATE_SHOT));
		assertTrue(alive(loaded, Time.LOOP) > 0);
		assertTrue(alive(loaded, Time.RIBBON) > 0);
		run(0.8f, 0, first, loaded);
		assertEquals(8, alive(first, Time.LATE_SHOT));
		assertEquals(8, alive(loaded, Time.LATE_SHOT), "it is still to come when the game is saved");
		run(2, 0, first, loaded);
		for (final Time time : Time.values()) {
			assertEquals(alive(first, time), alive(loaded, time), 1, time.name());
		}
		assertEquals(3, alive(loaded, Time.STAYING));
		assertEquals(0, alive(loaded, Time.TRAIL), "it rests");
	}

	@Test
	void aShotThatIsStillSeenWhenTheGameIsSavedIsSeenInTheLoadedOne() {
		final RenderSpellEffect first = effect(X);
		run(0.2f, 0, first);
		assertEquals(8, alive(first, Time.ONE_SHOT));
		final RenderSpellEffect loaded = loaded(first);
		run(FRAME, 0, loaded);
		assertEquals(8, alive(loaded, Time.ONE_SHOT));
		run(1, 0, loaded);
		assertEquals(0, alive(loaded, Time.ONE_SHOT));
	}

	private static float oldest(final ParticleEmitter2 emitter) {
		float oldest = 0;
		for (int i = 0; i < emitter.alive; i++) {
			final Object health = TestObjects.get(emitter.objects.get(i), "health");
			oldest = Math.max(oldest, (float) TestObjects.get(TestObjects.get(emitter, "emitterObject"), "lifeSpan") - (float) health);
		}
		return oldest;
	}

	@Test
	void theSmokeOfALoadedGameIsThereAtOnce() {
		final RenderSpellEffect first = effect(X);
		run(3, 0, first);
		final RenderSpellEffect loaded = loaded(first);
		run(FRAME, 0, first, loaded);
		assertTrue(alive(first, Time.LOOP) > 2);
		assertEquals(alive(first, Time.LOOP), alive(loaded, Time.LOOP), 1);
		assertEquals(oldest(emitter(first, Time.LOOP)), oldest(emitter(loaded, Time.LOOP)), 0.15f);
	}

	@Test
	void aShotIsAsOldInTheLoadedGame() {
		final RenderSpellEffect first = effect(X);
		run(0.3f, 0, first);
		final RenderSpellEffect loaded = loaded(first);
		run(FRAME, 0, first, loaded);
		assertEquals(8, alive(loaded, Time.ONE_SHOT));
		assertEquals(oldest(emitter(first, Time.ONE_SHOT)), oldest(emitter(loaded, Time.ONE_SHOT)), 0.03f);
	}

	/** Nothing of an effect out of view is updated, but its particles go on. */
	private void outOfView(final float seconds, final RenderSpellEffect effect) {
		for (int i = 0; i < Math.round(seconds / FRAME); i++) {
			this.updater.update(FRAME);
		}
		effect.getModelInstance().advanceClock(seconds);
	}

	@Test
	void whatComesBackIntoViewIsAsIfItHadBeenSeen() {
		final RenderSpellEffect seen = effect(X);
		final RenderSpellEffect other = effect(X);
		run(1, 0, seen, other);
		run(2.2f, 0, seen);
		other.getModelInstance().advanceClock(2.2f);
		assertEquals(0, alive(other, Time.LOOP));
		run(FRAME, 0, seen, other);
		assertEquals(alive(seen, Time.LOOP), alive(other, Time.LOOP), 1);
		assertEquals(oldest(emitter(seen, Time.LATE_SHOT)), oldest(emitter(other, Time.LATE_SHOT)), 0.03f);
		assertEquals(8, alive(other, Time.LATE_SHOT), "it went off out of view and is still seen");
		assertEquals(0, alive(other, Time.ONE_SHOT));
		outOfView(5, other);
		run(FRAME, 0, other);
		assertEquals(0, alive(other, Time.LATE_SHOT), "it is over");
		assertEquals(0, alive(other, Time.TRAIL));
	}

	/** The frame that has them all is not the one in which each gets all its particles, but none is empty in it. */
	@Test
	void manyThatComeIntoViewTogetherAreThereAtOnceAndWholeSoonAfter() {
		final RenderSpellEffect seen = effect(X);
		run(3, 0, seen);
		final RenderSpellEffect[] loaded = new RenderSpellEffect[60];
		for (int i = 0; i < loaded.length; i++) {
			loaded[i] = loaded(seen);
		}
		final RenderSpellEffect[] shown = Arrays.copyOf(loaded, loaded.length + 1);
		shown[loaded.length] = seen;
		run(FRAME, 0, shown);
		int all = 0;
		for (final RenderSpellEffect effect : loaded) {
			assertTrue(alive(effect, Time.LOOP) >= (alive(seen, Time.LOOP) / 5), "none is empty");
			all += alive(effect, Time.LOOP);
		}
		assertTrue(all < ((loaded.length * alive(seen, Time.LOOP)) / 2), "" + all);
		run(3 * FRAME, 0, shown);
		for (final RenderSpellEffect effect : loaded) {
			assertEquals(alive(seen, Time.LOOP), alive(effect, Time.LOOP), 2);
			assertEquals(oldest(emitter(seen, Time.LOOP)), oldest(emitter(effect, Time.LOOP)), 0.15f);
		}
	}

	@Test
	void aShortTimeOutOfViewMakesNoneTwice() {
		final RenderSpellEffect effect = effect(X);
		run(1, 0, effect);
		run(2.2f, 0, effect);
		final int usual = alive(effect, Time.LOOP);
		assertEquals(8, alive(effect, Time.LATE_SHOT));
		outOfView(0.1f, effect);
		run(FRAME, 0, effect);
		assertEquals(8, alive(effect, Time.LATE_SHOT));
		assertEquals(usual, alive(effect, Time.LOOP), 1);
	}

	@Test
	void theTrailGoesOnFromWhereTheEffectIs() {
		final RenderSpellEffect first = effect(X);
		run(3, 200, first);
		assertTrue(alive(first, Time.TRAIL) > 10);
		final float place = first.getModelInstance().localLocation.x;
		final RenderSpellEffect loaded = loaded(first);
		loaded.getModelInstance().setLocation(place, 0, 0);
		run(FRAME, 0, loaded);
		assertEquals(0, alive(loaded, Time.TRAIL), "none on a way from elsewhere");
		run(3, 200, first, loaded);
		assertEquals(alive(first, Time.TRAIL), alive(loaded, Time.TRAIL), 1);
		final ParticleEmitter2 trail = emitter(loaded, Time.TRAIL);
		for (int i = 0; i < trail.alive; i++) {
			assertTrue(((Particle2) trail.objects.get(i)).location.x >= (place - 1));
		}
	}
}
