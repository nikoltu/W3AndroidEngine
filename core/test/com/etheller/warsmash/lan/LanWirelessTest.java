package com.etheller.warsmash.lan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import com.etheller.warsmash.lan.LanTestGame.Player;
import com.etheller.warsmash.lan.TestNetwork.Kind;

import net.warsmash.lan.protocol.LanDelay;

/**
 * What the players of a LAN game on a home's Wi-Fi feel of it, with two, four and eight of them on a
 * {@link TestNetwork}. With {@code JAVA_TOOL_OPTIONS=-Dlan.wireless.table=true} it prints the table of all networks.
 */
class LanWirelessTest {
	private static final int SEEDS = 3;
	private static final int SECONDS = 60;

	/** A network: what the radios are like, and what happens to them as the game goes on. */
	private abstract static class Air {
		final String name;

		Air(final String name) {
			this.name = name;
		}

		/** Of a guest; the host gives the Wi-Fi. */
		abstract void radio(Player guest);

		/** Called every tenth of a second. */
		void passes(final LanTestGame game, final int tenth) {
		}

		/** Whose game is measured. */
		boolean measured(final Player p, final int count) {
			return p.number > 0;
		}
	}

	private static Air steady(final String name, final int delay, final int jitter, final double loss, final boolean singly) {
		return new Air(name) {
			@Override
			void radio(final Player guest) {
				guest.machine.radio(delay, jitter, loss);
				guest.machine.losesSingly = singly;
			}
		};
	}

	/** Half a second of silence every ten seconds, for each guest at another time. */
	private static Air dozes(final String name, final boolean lost) {
		return new Air(name) {
			@Override
			void radio(final Player guest) {
				guest.machine.radio(2, 3, 0);
			}

			@Override
			void passes(final LanTestGame game, final int tenth) {
				for (final Player p : game.players) {
					if ((p.number > 0) && ((tenth % 100) == (p.number * 13))) {
						if (lost) {
							p.machine.stop(500);
						}
						else {
							p.machine.sleeps(500);
						}
					}
				}
			}
		};
	}

	/** The last guest's device is slow; {@code others} says whose game is measured. */
	private static Air slow(final String name, final int stepMillis, final int drawMillis, final boolean others) {
		return new Air(name) {
			@Override
			void radio(final Player guest) {
				guest.machine.radio(2, 3, 0);
			}

			@Override
			void passes(final LanTestGame game, final int tenth) {
				final Player last = game.player(game.players.size() - 1);
				last.stepMillis = stepMillis;
				last.drawMillis = drawMillis;
			}

			@Override
			boolean measured(final Player p, final int count) {
				return (p.number == (count - 1)) != others;
			}
		};
	}

	/** The first guest goes to another access point every twenty seconds: nothing for a second, then a new address. */
	private static Air roams(final String name, final boolean others) {
		return new Air(name) {
			@Override
			void radio(final Player guest) {
				guest.machine.radio(2, 3, 0);
			}

			@Override
			void passes(final LanTestGame game, final int tenth) {
				final TestNetwork.Machine m = game.player(1).machine;
				if ((tenth % 200) == 50) {
					m.stop(1000);
				}
				else if ((tenth % 200) == 60) {
					final java.net.InetAddress before = m.address;
					m.connect(Kind.WIFI, 0, true);
					m.disconnect(before);
				}
			}

			@Override
			boolean measured(final Player p, final int count) {
				return others ? p.number != 1 : p.number == 1;
			}
		};
	}

	private static List<Air> all() {
		final List<Air> all = new ArrayList<Air>();
		all.add(steady("even 5 ms", 5, 0, 0, false));
		all.add(steady("30 ms, jitter to 200", 30, 170, 0, false));
		for (final int percent : new int[] { 1, 5, 15 }) {
			all.add(steady("5+5 ms, " + percent + "% lost singly", 5, 5, percent / 100.0, true));
			all.add(steady("5+5 ms, " + percent + "% lost in bursts", 5, 5, percent / 100.0, false));
		}
		all.add(dozes("0.5 s of 10 s lost", true));
		all.add(dozes("0.5 s of 10 s held back", false));
		all.add(slow("one steps in 65 ms: the others", 65, 0, true));
		all.add(slow("   the slow one", 65, 0, false));
		all.add(slow("one draws in 200 ms: the others", 5, 200, true));
		all.add(slow("   the slow one", 5, 200, false));
		all.add(roams("one changes its access point: the others", true));
		all.add(roams("   the one", false));
		return all;
	}

	private static LanTestGame play(final long seed, final int count, final Air air) throws Exception {
		final LanTestGame game = new LanTestGame(seed).begin(count, p -> {
		});
		game.players.subList(1, count).forEach(air::radio);
		for (int tenth = 0; tenth < ((10 + SECONDS) * 10); tenth++) {
			if (tenth == 100) {
				game.beginMeasuring();
			}
			air.passes(game, tenth);
			game.run(100);
		}
		return game;
	}

	private static String row(final int count, final Air air) throws Exception {
		final LanTestGame.Felt sum = new LanTestGame.Felt();
		int links = 0;
		for (int seed = 1; seed <= SEEDS; seed++) {
			final LanTestGame game = play(seed, count, air);
			game.checkSameGame();
			final LanTestGame.Felt f = game.felt(p -> air.measured(p, count));
			sum.order += f.order;
			sum.late += f.late;
			sum.stands += f.stands / SEEDS;
			sum.stood += f.stood / SEEDS;
			sum.longest = Math.max(sum.longest, f.longest);
			sum.packets += f.packets / SEEDS;
			sum.bytes += f.bytes / SEEDS;
			links += game.players.stream().mapToInt(p -> p.reconnects).sum();
		}
		sum.order /= SEEDS;
		sum.late /= SEEDS;
		return String.format(Locale.ROOT, "WIFI | %d | %-41s | %s | %d", count, air.name, sum, links);
	}

	@Test
	@Timeout(600)
	void table() throws Exception {
		if (!Boolean.getBoolean("lan.wireless.table")) {
			return;
		}
		final List<Callable<String>> rows = new ArrayList<Callable<String>>();
		for (final Air air : all()) {
			for (final int count : new int[] { 2, 4, 8 }) {
				rows.add(() -> row(count, air));
			}
		}
		final ExecutorService threads = Executors.newFixedThreadPool(4);
		System.out.println("WIFI | players | network | order ms | 95% | stands/min | ms/min | longest | packets/s | kB/s | links");
		for (final Future<String> row : threads.invokeAll(rows)) {
			System.out.println(row.get());
		}
		threads.shutdown();
	}

	private static LanTestGame.Felt felt(final int count, final Air air) throws Exception {
		final LanTestGame game = play(1, count, air);
		game.checkSameGame();
		return game.felt(p -> air.measured(p, count));
	}

	/** Each hitch left steps lying ready, which every later order had to wait for. */
	@Test
	@Timeout(120)
	void ordersAreAsQuickAgainSoonAfterAHitch() throws Exception {
		for (final int count : new int[] { 2, 4 }) {
			for (final int ms : new int[] { 150, 300, 500, 900 }) {
				final LanTestGame game = new LanTestGame(ms).begin(count, p -> p.machine.radio(p.number == 0 ? 0 : 2, 3, 0));
				game.run(5000);
				final long before = game.measure(10000).felt(p -> p.number > 0).order;
				game.players.subList(1, count).forEach(p -> p.machine.stop(ms));
				game.run(15000);
				final LanTestGame.Felt after = game.measure(10000).felt(p -> p.number > 0);
				// less than a whole step can be left
				assertTrue(after.order <= (before + 50), ms + " ms: " + before + ", then " + after);
				assertEquals(0, after.stands, 0, ms + " ms: " + after);
				game.checkSameGame();
			}
		}
	}

	/** A few milliseconds of jitter looked like two steps, and the steps a short stop left behind stayed for good. */
	@Test
	@Timeout(120)
	void ordersAreQuickAgainSoonAfterADeviceStoodStillForAMoment() throws Exception {
		for (final int ms : new int[] { 200, 300, 400 }) {
			long sum = 0;
			for (int seed = 1; seed <= 4; seed++) {
				final LanTestGame game = new LanTestGame(seed).begin(4, p -> p.machine.radio(p.number == 0 ? 0 : 5, 3, 0));
				game.run(10000);
				game.player(3).standsStill(ms, true);
				game.run(10000);
				final LanTestGame.Felt after = game.measure(10000).felt(p -> p.number == 3);
				assertEquals(0, after.stands, 0, ms + " ms: " + after);
				sum += after.order;
				game.checkSameGame();
			}
			assertTrue(sum <= (4 * 115), ms + " ms: " + (sum / 4));
		}
	}

	/** Without steps in reserve it stood twice a second for a moment, all the time. */
	@Test
	@Timeout(120)
	void aNetworkWithStrongJitterGetsTheStepsItNeedsAndKeepsThem() throws Exception {
		for (final int count : new int[] { 2, 4 }) {
			final LanTestGame.Felt felt = felt(count, steady("jitter", 30, 170, 0, false));
			assertTrue(felt.stands < 5, count + " players stand " + felt);
			assertTrue(felt.late < 600, count + " players, late orders " + felt);
		}
	}

	@Test
	@Timeout(120)
	void lostPacketsStopTheGameSeldom() throws Exception {
		for (final int count : new int[] { 2, 4, 8 }) {
			final LanTestGame.Felt felt = felt(count, steady("loss", 5, 5, 0.05, true));
			assertTrue(felt.stands < 5, count + " players stand " + felt);
			assertTrue(felt.late < 260, count + " players, late orders " + felt);
		}
	}

	/** The turns come slower then: a player who waited for some in reserve would only stand longer. */
	@Test
	@Timeout(120)
	void nobodyPutsStepsAsideInAGameASlowDeviceHoldsBack() throws Exception {
		for (final int step : new int[] { 55, 65, 90 }) {
			final LanTestGame.Felt felt = felt(4, slow("slow", step, 0, true));
			assertTrue(felt.longest <= 130, step + " ms a step, the others stand " + felt);
			assertTrue(felt.order < 100, step + " ms a step, late orders " + felt);
		}
	}

	/** Of a device that cleans its memory or loads something nobody else sees anything, and it is not put out. */
	@Test
	@Timeout(120)
	void aSecondInWhichADeviceStandsStillIsNotSeenByTheOthers() throws Exception {
		for (final int count : new int[] { 2, 4, 12 }) {
			final LanTestGame game = new LanTestGame(count).begin(count, p -> p.machine.radio(p.number == 0 ? 0 : 3, 4, 0));
			final Player stops = game.player(count - 1);
			game.run(8000);
			game.beginMeasuring();
			for (int i = 0; i < 4; i++) {
				stops.standsStill(1000, (i & 1) == 0);
				game.run(5000);
				assertTrue((game.player(0).world().tick() - stops.world().tick()) < 5, count + " players, not caught up");
			}
			final LanTestGame.Felt others = game.felt(p -> p != stops);
			assertTrue(others.longest <= 130, count + " players: " + others);
			assertTrue(stops.client.isConnected() && (stops.reconnects == 0));
			game.checkSameGame();
		}
	}

	/** Three seconds of much to do on one device made everybody's game slow for half a minute. */
	@Test
	@Timeout(120)
	void theGameHasItsPaceAgainSoonAfterADeviceHadMuchToDo() throws Exception {
		final LanTestGame game = new LanTestGame(1).begin(4, p -> p.machine.radio(p.number == 0 ? 0 : 3, 4, 0));
		game.run(8000);
		game.player(3).stepMillis = 120;
		game.run(3000);
		game.player(3).stepMillis = 20;
		game.run(8000);
		final int tick = game.player(1).world().tick();
		game.run(10000);
		final int steps = game.player(1).world().tick() - tick;
		assertTrue(steps >= 195, steps + " steps in ten seconds");
		game.checkSameGame();
	}

	/** It can play no more than so many steps, but it need not play the ones of long ago. */
	@Test
	@Timeout(120)
	void theOrdersOfASlowDeviceAreFewStepsLate() throws Exception {
		for (final int[] row : new int[][] { { 52, 19 }, { 55, 18 }, { 90, 11 } }) {
			final LanTestGame game = play(1, 4, slow("slow", row[0], 0, false));
			game.checkSameGame();
			final LanTestGame.Felt own = game.felt(p -> p.number == 3);
			assertTrue(own.order <= (row[0] * 7), row[0] + " ms a step: " + own);
			final int tick = game.player(0).world().tick();
			game.run(20000);
			final double steps = (game.player(0).world().tick() - tick) / 20.0;
			assertTrue(steps >= (row[1] - 0.2), row[0] + " ms a step, the game makes " + steps + " a second");
		}
	}

	/** Its sign stayed as good as its last answer was. */
	@Test
	@Timeout(120)
	void theSignOfAPlayerNobodyHearsIsPoor() throws Exception {
		final LanTestGame game = new LanTestGame(1).begin(3, p -> p.machine.radio(p.number == 0 ? 0 : 2, 3, 0));
		game.run(8000);
		final int silent = game.player(2).client.participantId();
		assertEquals(LanDelay.GOOD, LanDelay.step(game.player(1).links.get(silent)));
		game.player(2).machine.stop(4800);
		game.run(4700);
		assertEquals(LanDelay.POOR, LanDelay.step(game.player(1).links.get(silent)), game.player(1).links.toString());
		assertEquals(LanDelay.GOOD, LanDelay.step(game.player(1).links.get(game.player(1).client.participantId())));
		game.run(20000);
		assertEquals(LanDelay.GOOD, LanDelay.step(game.player(1).links.get(silent)));
	}

	private static double sentASecond(final LanTestGame game) throws Exception {
		game.run(3000);
		final long before = game.player(1).machine.packetsOut;
		game.run(20000);
		return (game.player(1).machine.packetsOut - before) / 20.0;
	}

	/** Each packet wakes the radio of a phone. */
	@Test
	@Timeout(120)
	void aPhoneSendsFewPacketsWhileNothingHappens() throws Exception {
		final LanTestGame game = new LanTestGame(1);
		game.orders = false;
		game.lobby(4, p -> p.machine.radio(p.number == 0 ? 0 : 2, 3, 0));
		final double lobby = sentASecond(game);
		assertTrue(lobby < 3.5, lobby + " a second in the lobby");
		game.start();
		final double idle = sentASecond(game);
		assertTrue(idle < 16, idle + " a second in the game");
		game.orders = true;
		final double playing = sentASecond(game);
		assertTrue(playing < 18, playing + " a second with orders");
		game.orders = false;
		game.players.forEach(p -> p.client.simPaused(true));
		final double paused = sentASecond(game);
		assertTrue(paused < 16, paused + " a second in a pause");
	}
}
