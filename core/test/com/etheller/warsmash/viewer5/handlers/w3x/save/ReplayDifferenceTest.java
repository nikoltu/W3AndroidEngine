package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.util.Collections;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameCache;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayHeader;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayRecorder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CMapDifficulty;

/** A replay whose playback is another game: the log says from when on, in which part of the state and which object. */
class ReplayDifferenceTest {
	private static final int INTERVAL = 30;
	private static final int END = 300;
	private static final int CHANGED_AT = 100;
	private static final int UNITS = 60;

	/** Many units that stand still, one of which or whose player is another one from a step on. */
	private static final class Standing extends ContinuedGameTest.Scripted {
		private final Consumer<ContinuedGame> change;

		private Standing(final Consumer<ContinuedGame> change) {
			super("globals", "integer count = 5", "endglobals", "function main takes nothing returns nothing", "endfunction");
			this.change = change;
		}

		@Override
		String units() {
			return "[x002]\n" + OldSaveWorld.FIGHTER + "\nacquire=0\n";
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				for (int i = 0; i < UNITS; i++) {
					game.place("x002", 0, 700 + ((i % 10) * 120), 700 + ((i / 10) * 120));
				}
			}
			if (step == CHANGED_AT) {
				this.change.accept(game);
			}
		}
	}

	private static byte[] record(final ContinuedGame.Story story) throws IOException {
		final ContinuedGame game = new ContinuedGame(story);
		game.playTo(0);
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		final CReplayRecorder recorder = new CReplayRecorder(game.game,
				new CReplayWriter(bytes, new CReplayHeader("test", "abc1234", false, "Maps/Test.w3x", 1, 1, 1, 1L, 7, 0, 1f,
						CMapDifficulty.NORMAL, INTERVAL, Collections.emptyList(), CGameCache.snapshot())),
				SimulationChecksum.sliced(INTERVAL));
		for (int step = 1; step <= END; step++) {
			game.playTo(step);
			recorder.afterStep();
		}
		recorder.finish();
		game.close();
		return bytes.toByteArray();
	}

	/** @return what the log says */
	private static String playAs(final ContinuedGame.Story story, final byte[] file) throws IOException {
		final CReplay replay = CReplay.read(new ByteArrayInputStream(file));
		final ContinuedGame game = new ContinuedGame(story);
		final PrintStream before = System.err;
		final ByteArrayOutputStream log = new ByteArrayOutputStream();
		System.setErr(new PrintStream(log, true, "UTF-8"));
		try {
			game.playTo(0);
			final CReplayPlayer player = new CReplayPlayer(replay, game.game, SimulationChecksum.sliced(INTERVAL));
			while (player.canStep()) {
				player.beforeStep();
				game.playTo(game.game.getGameTurnTick() + 1);
				player.afterStep();
			}
		}
		finally {
			System.setErr(before);
			game.close();
		}
		return log.toString("UTF-8");
	}

	private static String last(final String log, final String text) {
		return log.substring(log.lastIndexOf(text));
	}

	@Test
	void theLogNamesTheUnitThatIsAnotherOne() throws IOException {
		final byte[] file = record(new Standing(game -> {
		}));
		assertEquals("", playAs(new Standing(game -> {
		}), file));
		for (final int number : new int[] { 0, 17, 42, 59 }) {
			final int[] handle = new int[1];
			final String log = playAs(new Standing(game -> {
				final CUnit unit = game.unit("x002", 0, number);
				handle[0] = unit.getHandleId();
				unit.setLife(game.game, unit.getLife() - 1);
			}), file);
			assertTrue(log.contains("the same at step 82, another game at step 112, different: units\n"), log);
			final String named = last(log, "objects that may be the first: ");
			assertTrue(named.startsWith("objects that may be the first: 1\n  units: unit " + handle[0] + " type=x002"), log);
		}
	}

	@Test
	void theLogNamesThePlayer() throws IOException {
		final byte[] file = record(new Standing(game -> {
		}));
		final String log = playAs(new Standing(game -> game.game.getPlayer(3).setGold(4321)), file);
		assertTrue(log.contains("different: players\n"), log);
		assertTrue(last(log, "objects that may be the first: ")
				.startsWith("objects that may be the first: 1\n  players: player 3 gold=4321"), log);
	}
}
