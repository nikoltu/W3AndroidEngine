package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.state.CUnitState;

/** An hour of life and mana that grow always, by day, at night or on blight, while their maxima change all the time. */
class LifeOverAnHourTest {
	private static final int HOUR = 72000;
	private static final String[] KINDS = { "always", "day", "night", "blight" };
	private static final float PER_SECOND = 0.25f;
	private static final float START = 1000;

	/** Units nothing happens to, one of each kind, and as many that change twice a second. */
	private static class Hour extends ContinuedGame.Story {
		@Override
		String units() {
			final StringBuilder text = new StringBuilder();
			for (int i = 0; i < KINDS.length; i++) {
				final String unit = "\n" + OldSaveWorld.FIGHTER + "\nacquire=0\nregenType=" + KINDS[i] + "\n";
				text.append("[q00" + i + "]" + unit + "HP=5000\nregenHP=" + PER_SECOND + "\nmanaN=5000\nmana0=" + START + "\nregenMana="
						+ PER_SECOND + "\n");
				text.append("[c00" + i + "]" + unit + "HP=333\nregenHP=1.7\nmanaN=77\nmana0=50\nregenMana=1.3\n");
			}
			return text.toString();
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				for (int i = 0; i < KINDS.length; i++) {
					game.place("q00" + i, 0, 600 * (i + 1), 1000).setLife(game.game, START);
					game.place("c00" + i, 0, 600 * (i + 1), 2000);
				}
			}
			if ((step % 10) == 5) {
				final Random random = new Random(step);
				final CUnit unit = game.unit("c00" + random.nextInt(KINDS.length), 0, 0);
				final int amount = random.nextInt(200) - 100;
				switch (random.nextInt(6)) {
				case 0:
					unit.setHandicap(0.1f + (random.nextInt(19) * 0.1f));
					break;
				case 1:
					// The maximum has the handicap in it, what is added has not: without this it could be all that there is.
					unit.setHandicap(1);
					unit.addMaxLifeRelative(game.game, (350 + amount) - unit.getMaximumLife());
					break;
				case 2:
					unit.addMaxManaRelative((150 + amount) - unit.getMaximumMana());
					break;
				case 3:
					unit.setMaximumLifeByScript(game.game, 250 + amount);
					break;
				case 4:
					unit.setUnitState(game.game, CUnitState.LIFE, Math.max(1, amount * 5));
					break;
				default:
					unit.setUnitState(game.game, CUnitState.MANA, amount * 3);
					break;
				}
			}
		}
	}

	@Test
	void growsByItsTimeAndStaysInRange() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Hour());
		game.playTo(2);
		final CUnit[] quiet = new CUnit[KINDS.length];
		final CUnit[] changed = new CUnit[KINDS.length];
		for (int i = 0; i < KINDS.length; i++) {
			quiet[i] = game.unit("q00" + i, 0, 0);
			changed[i] = game.unit("c00" + i, 0, 0);
		}
		final int[] grown = new int[KINDS.length];
		for (int step = 3; step <= HOUR; step++) {
			if (step == (HOUR / 2)) {
				game.game.setBlight(quiet[3].getX(), quiet[3].getY(), 300, true);
			}
			game.playTo(step);
			grown[0]++;
			grown[game.game.isDay() ? 1 : 2]++;
			grown[3] += step >= (HOUR / 2) ? 1 : 0;
			for (final CUnit unit : changed) {
				final boolean inRange = (unit.getLife() > 0) && (unit.getLife() <= unit.getMaximumLife()) && (unit.getMana() >= 0)
						&& (unit.getMana() <= unit.getMaximumMana());
				assertTrue(inRange, "step " + step + ": " + unit.getLife() + "/" + unit.getMaximumLife() + " " + unit.getMana() + "/"
						+ unit.getMaximumMana());
			}
		}
		for (int i = 0; i < KINDS.length; i++) {
			assertEquals(START + (grown[i] * PER_SECOND * 0.05f), quiet[i].getLife(), 20, KINDS[i]);
			assertEquals(START + (grown[0] * PER_SECOND * 0.05f), quiet[i].getMana(), 20, KINDS[i]);
		}
		game.close();
	}

	@Test
	void theSameFromASaveInTheMiddle() throws IOException {
		assertEquals("", ContinuedGame.differencesSavedAt(new Hour(), HOUR, HOUR / 2, HOUR - 7));
	}
}
