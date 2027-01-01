package com.etheller.warsmash.lan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import com.etheller.warsmash.lan.LanTestGame.Player;
import com.etheller.warsmash.testing.TestObjects;

import net.warsmash.lan.TurnArchive;

/** Twelve players in one long game: what it costs each, and how soon one who was away plays again. */
class LanTwelveForHoursTest {
	/** A game of two hours: {@code -Dlan.long.minutes=120}. */
	private static final int MINUTES = Integer.getInteger("lan.long.minutes", 12);
	/** What a step of a large battle costs a device that plays again what it missed. */
	private static final int STEP_MILLIS = Integer.getInteger("lan.long.step", 3);

	@Test
	@Timeout(3600)
	void aLongGameOfTwelveCostsLittleAndWhoWasAwayIsSoonBack() throws Exception {
		final LanTestGame game = new LanTestGame(12);
		final long[] next = new long[12];
		game.gives = p -> {
			// a group of twelve units is sent somewhere, two to three times a second
			if (game.net.now() >= next[p.number]) {
				next[p.number] = game.net.now() + 300 + ((game.net.now() * 7919) % 200);
				final LanCommandSender sender = new LanCommandSender(command -> p.client.sendCommand(command));
				final float x = 100 + ((game.net.now() * 31) % 9000);
				for (int unit = 0; unit < 12; unit++) {
					sender.issuePointOrder(1000 + (p.number * 100) + unit, 2, 851986, x + (100 * unit),
							(x * 7) % 9001, false);
				}
			}
		};
		game.begin(12, p -> p.machine.radio(p.number == 0 ? 0 : 5, 5, 0.005));
		game.players.forEach(p -> p.stepMillis = STEP_MILLIS);
		// after three minutes it would have left
		final int[] aways = { 1, 2 };
		int minutes = 0;
		int away = 0;
		while (minutes < MINUTES) {
			game.measure(60000);
			minutes++;
			if ((minutes % 30) == 1 || (minutes == MINUTES)) {
				final LanTestGame.Felt guest = game.felt(p -> p.number > 0);
				final LanTestGame.Felt host = game.felt(p -> p.number == 0);
				final long kept = ((TurnArchive) TestObjects.get(game.host, "archive")).bytes();
				System.out.printf("LONG | %3d min | a guest %5.1f kB/s | the host %6.1f kB/s | turns kept %5.2f MB%n",
						minutes, guest.bytes / 1000, host.bytes / 1000, kept / 1e6);
				assertTrue(guest.bytes < 40_000, "a guest: " + guest);
				assertTrue(host.bytes < 400_000, "the host: " + host);
				assertTrue(kept < (minutes * 250_000L), "kept: " + kept);
			}
			if ((away < aways.length) && (minutes >= (2 * (away + 1)))) {
				final Player who = game.player(3 + away);
				who.standsStill(aways[away] * 60000L, true);
				game.run(aways[away] * 60000L);
				minutes += aways[away];
				final long from = game.net.now();
				final long bytes = who.machine.bytesIn;
				final int missed = game.player(0).world().tick() - who.world().tick();
				game.until("back after " + aways[away] + " min", 900000, () -> who.client.isConnected()
						&& !who.client.isCatchingUp() && ((game.player(0).world().tick() - who.world().tick()) < 8));
				System.out.printf("LONG | away for %d min: plays again after %.1f s, %d steps missed, %d kB%n", aways[away],
						(game.net.now() - from) / 1000.0, missed, (who.machine.bytesIn - bytes) / 1000);
				assertTrue((game.net.now() - from) < (8000 + (missed * 2L * STEP_MILLIS)), "back only then");
				away++;
			}
		}
		game.run(3000);
		game.checkSameGame();
		assertEquals(0, game.players.stream().mapToInt(p -> p.restarts).sum());
	}
}
