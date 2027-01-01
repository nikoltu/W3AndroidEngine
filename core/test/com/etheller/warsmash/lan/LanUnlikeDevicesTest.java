package com.etheller.warsmash.lan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.etheller.warsmash.lan.LanTestGame.Player;

/** One game of strong and weak devices; what each waits for its orders, and for the others. */
class LanUnlikeDevicesTest {
	private static final int STRONG_STEP = 12;
	private static final int STRONG_DRAW = 8;

	private final LanTestGame game = new LanTestGame(5);
	private LanTestGame.Felt others;
	private LanTestGame.Felt its;

	private void begin() throws Exception {
		this.game.begin(6, p -> p.machine.radio(4, 8, 0.002));
		this.game.players.forEach(LanUnlikeDevicesTest::strong);
		this.game.run(10000);
	}

	private static void strong(final Player p) {
		p.stepMillis = STRONG_STEP;
		p.drawMillis = STRONG_DRAW;
	}

	private double phase(final String what, final int ms, final Player weak) throws Exception {
		final int tick = this.game.player(0).world().tick();
		this.game.measure(ms);
		final double pace = ((this.game.player(0).world().tick() - tick) * 1000.0) / ms;
		this.others = this.game.felt(p -> p != weak);
		this.its = this.game.felt(p -> p == weak);
		System.out.printf("UNLIKE | %-52s | others %s | weak %s | %.1f steps/s%n", what, this.others, this.its, pace);
		return pace;
	}

	/** Everything that happens to one device in an evening; the guest and then the host is the weak one. */
	@ParameterizedTest
	@ValueSource(ints = { 3, 0 })
	@Timeout(300)
	void theGameGoesAtThePaceOfTheWeakestAndBackAgain(final int number) throws Exception {
		begin();
		final Player weak = this.game.player(number);
		phase("all strong: 12 ms a step, 8 ms a picture", 60000, weak);
		final long usual = this.others.order;
		final long own = this.its.order;
		weak.stepMillis = 3 * STRONG_STEP;
		weak.drawMillis = 3 * STRONG_DRAW;
		assertEquals(20, phase("at a third of the speed, first 10 s", 10000, weak), 0.3);
		assertEquals(20, phase("at a third of the speed, then", 60000, weak), 0.3);
		assertTrue(this.others.order <= usual + 80, "the others' orders " + this.others);
		assertTrue(this.its.order <= own + 150, "its orders " + this.its);
		strong(weak);
		this.game.run(10000);
		phase("strong again after 10 s", 30000, weak);
		this.game.run(600000);
		for (int i = 1; i <= 6; i++) {
			heat(weak, i);
			phase("after ten minutes it heats up, " + weak.stepMillis + " ms a step", 20000, weak);
		}
		// what it can make of such steps and pictures is a little over twelve steps a second
		assertTrue(phase("hot", 60000, weak) > 11.5, "the game is slower than the device");
		assertTrue(this.others.order <= usual + 80, "the others' orders " + this.others);
		assertTrue(this.its.order < 800, "its orders " + this.its);
		for (int i = 5; i >= 0; i--) {
			heat(weak, i);
			phase("cools down, " + weak.stepMillis + " ms a step", 10000, weak);
		}
		assertEquals(20, phase("cool", 30000, weak), 0.3);
		assertTrue(this.its.order <= own + 110, "its orders " + this.its);
		for (final int away : new int[] { 2000, 5000, 20000, 60000 }) {
			weak.standsStill(away, false);
			this.game.run(away);
			final long back = LanEvenGameTest.recovery(this.game);
			assertTrue(back < 2000, "even again " + back + " ms after " + away);
			assertEquals(20, phase(String.format("even %d ms after %d s in the background", back, away / 1000), 20000, weak),
					0.3);
			assertTrue(this.others.order <= usual + 80, "the others' orders " + this.others);
			assertTrue(this.its.order <= own + 110, "its orders " + this.its);
		}
		this.game.checkSameGame();
	}

	private static void heat(final Player p, final int degree) {
		p.stepMillis = STRONG_STEP + (degree * 10);
		p.drawMillis = STRONG_DRAW + (degree * 4);
	}
}
