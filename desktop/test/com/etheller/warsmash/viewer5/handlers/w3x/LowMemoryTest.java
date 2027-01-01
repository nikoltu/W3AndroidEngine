package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

/** A game in a program of its own with a small Java heap that something fills more and more. */
class LowMemoryTest {
	private static final float FRAME = 0.05f;
	private static final int BALLAST = 256 << 10;

	private static String script() throws Exception {
		return new String(Files.readAllBytes(
				Paths.get("test/com/etheller/warsmash/viewer5/handlers/w3x/remembered-buildings.j")),
				StandardCharsets.UTF_8).replace("\r\n", "\n");
	}

	/** Arguments: the case and the folder of the saves. */
	public static void main(final String[] args) throws Exception {
		final DrawnGame game = new DrawnGame(script());
		game.frames(60, FRAME);
		final File folder = new File(args[1]);
		if ("fill".equals(args[0])) {
			fill(game, folder);
		}
		else if ("save".equals(args[0])) {
			saveWithoutRoom(game, folder);
		}
		else {
			cutOff(game, folder);
		}
		System.exit(0);
	}

	/** Each frame leaves something behind, until a frame ends on an error. */
	private static void fill(final DrawnGame game, final File folder) throws Exception {
		final LowMemory memory = new LowMemory(game.viewer);
		final FileHandle early = new FileHandle(new File(folder, "early.w3z"));
		final FileHandle last = new FileHandle(new File(folder, "last.w3z"));
		game.viewer.setSaveGameListener((file, saved) -> System.out.println("early save " + saved));
		final List<byte[]> ballast = new ArrayList<>();
		long now = 0;
		int levels = 0;
		try {
			while (true) {
				ballast.add(new byte[BALLAST]);
				game.frames(1, FRAME);
				now += 2_000_000_000L;
				final LowMemory.Level level = memory.look(now);
				if (level == LowMemory.Level.NEARLY_OUT) {
					levels++;
					game.viewer.requestSaveGame(early);
				}
				Thread.sleep(2);
			}
		}
		catch (final OutOfMemoryError e) {
			final boolean cutOff = game.viewer.isStepCutOff();
			ballast.clear();
			System.out.println("rescued " + memory.rescue(last) + " cut off " + cutOff);
		}
		System.out.println("asked for a save " + levels);
		CSaveStorage.finishBackgroundWrites();
	}

	/** The save itself needs more than there is: the game is still there afterwards. */
	private static void saveWithoutRoom(final DrawnGame game, final File folder) throws Exception {
		final List<byte[]> ballast = new ArrayList<>();
		final int tick = game.viewer.simulation.getGameTurnTick();
		try {
			while (addTo(ballast, BALLAST)) {
			}
			// what a real shortage leaves: enough to go on with, not enough for the save's buffers
			for (int i = 0; i < 2; i++) {
				ballast.remove(ballast.size() - 1);
			}
			game.viewer.setSaveGameListener((file, saved) -> ballast.clear());
			game.viewer.requestSaveGame(new FileHandle(new File(folder, "none.w3z")));
			MapViewerSaves.runPendingSaveRequests(game.viewer);
		}
		finally {
			ballast.clear();
		}
		CSaveStorage.finishBackgroundWrites();
		System.out.println("the program goes on");
		game.frames(20, FRAME);
		System.out.println("steps after it " + ((game.viewer.simulation.getGameTurnTick() - tick) > 5));
		System.out.println("saved then " + SavedGame.save(game.viewer, new FileHandle(new File(folder, "then.w3z"))));
		CSaveStorage.finishBackgroundWrites();
	}

	private static boolean addTo(final List<byte[]> ballast, final int size) {
		try {
			ballast.add(new byte[size]);
			return true;
		}
		catch (final OutOfMemoryError e) {
			return false;
		}
	}

	/** An error in the middle of a step: what the step left is not saved. */
	private static void cutOff(final DrawnGame game, final File folder) {
		game.viewer.simulation.registerTimer(new CTimer() {
			@Override
			public void onFire(final CSimulation simulation) {
				throw new OutOfMemoryError("made up");
			}
		});
		try {
			game.frames(20, FRAME);
		}
		catch (final OutOfMemoryError e) {
			System.out.println("cut off " + game.viewer.isStepCutOff() + " saved "
					+ new LowMemory(game.viewer).rescue(new FileHandle(new File(folder, "torn.w3z"))));
		}
	}

	@TempDir
	private Path folder;

	private String run(final String what) throws Exception {
		final File out = new File(this.folder.toFile(), "out.txt");
		// this collector uses the heap to its end, as a phone's does; the usual one gives up a small one a fifth earlier
		final Process process = new ProcessBuilder(new File(System.getProperty("java.home"), "bin/java").getPath(),
				"-Xmx96m", "-XX:+UseSerialGC", "-cp", System.getProperty("java.class.path"), LowMemoryTest.class.getName(), what,
				this.folder.toString()).redirectErrorStream(true).redirectOutput(out).start();
		assertTrue(process.waitFor(180, TimeUnit.SECONDS));
		final String text = new String(Files.readAllBytes(out.toPath()), StandardCharsets.UTF_8).replace("\r\n", "\n");
		assertEquals(0, process.exitValue(), text);
		return text;
	}

	private void assertLoads(final String name) throws Exception {
		final FileHandle file = new FileHandle(new File(this.folder.toFile(), name));
		assertTrue(file.exists(), name);
		final DrawnGame loaded = new DrawnGame(script(), file);
		try {
			final int tick = loaded.viewer.simulation.getGameTurnTick();
			assertTrue(tick > 0);
			loaded.frames(20, FRAME);
			assertTrue(loaded.viewer.simulation.getGameTurnTick() > tick);
		}
		finally {
			loaded.dispose();
		}
	}

	@Test
	void theGameIsSavedBeforeTheMemoryRunsOutAndOnceMoreWhenItDid() throws Exception {
		final String out = run("fill");
		assertTrue(out.contains("early save DONE"), out);
		assertTrue(out.contains("asked for a save 1\n"), out);
		assertLoads("early.w3z");
		if (out.contains("cut off false")) {
			assertTrue(out.contains("rescued true"), out);
			assertLoads("last.w3z");
		}
		else {
			assertTrue(out.contains("rescued false cut off true"), out);
		}
	}

	@Test
	void aSaveTheMemoryIsTooShortForDoesNotEndTheGame() throws Exception {
		final String out = run("save");
		assertTrue(out.contains("the program goes on"), out);
		assertFalse(new File(this.folder.toFile(), "none.w3z").exists());
		assertTrue(out.contains("steps after it true"), out);
		assertTrue(out.contains("saved then true"), out);
		assertLoads("then.w3z");
	}

	@Test
	void aStepCutOffIsNotSaved() throws Exception {
		final String out = run("step");
		assertTrue(out.contains("cut off true saved false"), out);
		assertFalse(new File(this.folder.toFile(), "torn.w3z").exists());
	}
}
