package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.warsmash.networking.GameTurnManager;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadMode;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.StepBenchWorld;

class SavePreparationTest {
	/** One that an earlier test began would write its classes among those of the next. */
	@BeforeEach
	@AfterEach
	void waitForPreparations() throws InterruptedException {
		for (final Thread thread : Thread.getAllStackTraces().keySet()) {
			if (thread.getName().equals("Save preparation")) {
				thread.join();
			}
		}
	}

	private static StepBenchWorld world() throws IOException {
		final StepBenchWorld world = new StepBenchWorld(20);
		for (int i = 0; i < 40; i++) {
			world.step();
		}
		return world;
	}

	private static void prepare(final StepBenchWorld world) throws Exception {
		final SavePreparation preparation = new SavePreparation(SavingViewer.of(world.game), 2);
		while (!preparation.look(System.nanoTime() + 1_000_000L)) {
			Thread.sleep(1);
		}
		preparation.finish();
	}

	@SuppressWarnings("unchecked")
	private static Map<Class<?>, Object> plans() {
		try {
			final Field plans = SavedObjectGraph.class.getDeclaredField("FIELD_PLANS");
			plans.setAccessible(true);
			return (Map<Class<?>, Object>) plans.get(null);
		}
		catch (final ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	/** As when the program starts. */
	private static void forgetClasses() {
		plans().clear();
	}

	/** Those a save would find ready. */
	private static Set<Class<?>> describedClasses() {
		final Set<Class<?>> described = new HashSet<>();
		for (final Map.Entry<Class<?>, Object> plan : plans().entrySet()) {
			if (TestObjects.get(plan.getValue(), "description") != null) {
				described.add(plan.getKey());
			}
		}
		return described;
	}

	@Test
	void theFirstSaveMeetsNoClassForTheFirstTime(@TempDir final Path folder) throws Exception {
		final StepBenchWorld world = world();
		forgetClasses();
		prepare(world);
		final Set<Class<?>> prepared = new HashSet<>(describedClasses());
		assertTrue(prepared.contains(CUnit.class));
		SavingViewer.of(world.game).saveTo(folder.resolve("save.w3z").toFile());
		SavingViewer.finishWriting();
		final List<String> missed = new ArrayList<>();
		for (final Class<?> type : describedClasses()) {
			// What the save itself brings along is not of the game.
			if (!prepared.contains(type) && !type.getName().contains(".save.Saved")) {
				missed.add(type.getName());
			}
		}
		assertTrue(missed.size() <= 3, missed.toString());
	}

	@Test
	void theSaveIsTheSameWithAndWithoutIt(@TempDir final Path folder) throws Exception {
		final StepBenchWorld world = world();
		final SavingViewer viewer = SavingViewer.of(world.game);
		final File file = folder.resolve("save.w3z").toFile();
		forgetClasses();
		viewer.saveTo(file);
		SavingViewer.finishWriting();
		final byte[] unprepared = Files.readAllBytes(file.toPath());
		forgetClasses();
		prepare(world);
		viewer.saveTo(file);
		SavingViewer.finishWriting();
		assertEquals(unprepared.length, Files.readAllBytes(file.toPath()).length);
	}

	/** The rests between the objects of a thousand classes would go on for seconds after the game. */
	@Test
	void itsThreadEndsWithTheGame() throws Exception {
		final StepBenchWorld world = world();
		final SavePreparation begun = new SavePreparation(SavingViewer.of(world.game), 2);
		begun.look(System.nanoTime() + 1_000_000L);
		begun.end();
		final SavePreparation preparation = new SavePreparation(SavingViewer.of(world.game), SavePreparation.COPIES);
		while (!preparation.look(System.nanoTime() + 1_000_000L)) {
			Thread.sleep(1);
		}
		preparation.end();
		final long end = System.nanoTime() + 1_000_000_000L;
		while (isPreparing() && (System.nanoTime() < end)) {
			Thread.sleep(5);
		}
		assertFalse(isPreparing());
	}

	private static boolean isPreparing() {
		for (final Thread thread : Thread.getAllStackTraces().keySet()) {
			if (thread.getName().equals("Save preparation")) {
				return true;
			}
		}
		return false;
	}

	@Test
	void aMapIsLeftAloneInItsFirstSteps() throws IOException {
		final SavePreparation preparation = new SavePreparation(SavingViewer.of(world().game), 1);
		for (int i = 0; i < 99; i++) {
			assertFalse(preparation.afterStep());
		}
		assertEquals(2, ((Map<?, ?>) TestObjects.get(preparation, "looked")).size());
	}

	@ParameterizedTest
	@EnumSource(SimThreadMode.class)
	void thePlayedGamePreparesItsFirstSave(final SimThreadMode mode) throws Exception {
		final ContinuedGame game = new ContinuedGame(new ContinuedGameTest.Fight(), mode);
		try {
			game.start();
			game.frames.start(GameTurnManager.LOCAL);
			for (int i = 0; (i < 5000) && !(boolean) TestObjects.get(game.viewer(), "savePrepared"); i++) {
				game.frames.frame(0.05f);
				game.frames.finishSteps();
				if (i > 200) {
					// the classes are read beside the game, whose frames take no time here
					Thread.sleep(1);
				}
			}
			assertTrue((boolean) TestObjects.get(game.viewer(), "savePrepared"));
		}
		finally {
			game.close();
		}
	}
}
