package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;

/** Two games of one program know nothing of each other. */
class GamesBesideEachOtherTest {
	private static ContinuedGame played() throws IOException {
		final ContinuedGame game = new ContinuedGame(new ContinuedGameTest.Fight());
		game.playTo(40);
		return game;
	}

	private static byte[] saved(final ContinuedGame game) throws IOException {
		return (byte[]) TestObjects.get(game.save(), "bodies");
	}

	@Test
	void aSaveHoldsNothingOfTheUnitsOfTheOther() throws IOException {
		final ContinuedGame alone = played();
		final byte[] expected = saved(alone);
		alone.close();
		final ContinuedGame first = played();
		final ContinuedGame second = played();
		second.playTo(60);
		assertArrayEquals(expected, saved(first));
		first.close();
		second.close();
	}
}
