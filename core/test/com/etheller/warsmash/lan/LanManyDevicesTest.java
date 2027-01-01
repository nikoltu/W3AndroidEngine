package com.etheller.warsmash.lan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.Locale;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import com.etheller.warsmash.lan.LanTestGame.Player;
import com.etheller.warsmash.util.WarsmashConstants;

/**
 * LAN games of up to 24 devices on radios that pass only so much. With {@code JAVA_TOOL_OPTIONS=-Dlan.many.table=true}
 * it prints the table of all of them.
 */
class LanManyDevicesTest {
	private static LanTestGame game(final long seed, final int count, final int hostSpeed, final int guestSpeed)
			throws Exception {
		final LanTestGame game = new LanTestGame(seed);
		game.seats = 24;
		return game.begin(count, p -> {
			p.machine.speed = p.number == 0 ? hostSpeed : guestSpeed;
			if (p.number > 0) {
				p.machine.radio(3, 8, 0.01);
			}
		});
	}

	private static void row(final String what, final LanTestGame game, final Player except, final String more) {
		System.out.println(String.format(Locale.ROOT, "MANY | %-46s | %s | %s", what,
				game.felt(p -> (p.number > 0) && (p != except)), more));
		System.out.println(String.format(Locale.ROOT, "MANY | %-46s | %s |", "   the host", game.felt(p -> p.number == 0)));
	}

	@Test
	@Timeout(600)
	void table() throws Exception {
		if (!Boolean.getBoolean("lan.many.table")) {
			return;
		}
		System.out.println("MANY | what | order ms | 95% | stands/min | ms/min | longest | packets/s | kB/s |");
		for (final int speed : new int[] { 0, 1000, 250, 100, 50 }) {
			for (final int count : new int[] { 2, 4, 8, 12, 24 }) {
				if ((speed == 50) && (count == 24)) {
					// less than the start alone takes
					continue;
				}
				final LanTestGame game = game(1, count, speed, speed == 0 ? 0 : 1000);
				game.run(5000);
				game.measure(30000);
				String more = "";
				try {
					game.checkSameGame();
				}
				catch (final AssertionError e) {
					more = e.getMessage();
				}
				row(count + " seats, host's radio " + speed + " kB/s", game, null,
						more + " reconnects " + game.players.stream().mapToInt(p -> p.reconnects).sum());
			}
		}
		for (final int who : new int[] { 1, 0 }) {
			for (final boolean frozen : new boolean[] { false, true }) {
				for (final int seconds : new int[] { 5, 30, 90 }) {
					sleep(who, frozen, seconds);
				}
			}
		}
		for (final int who : new int[] { 1, 0 }) {
			for (final long jump : new long[] { 5000, 30000, 90000, 3600000 }) {
				jump(who, jump);
			}
		}
	}

	private static String states(final LanTestGame game) {
		final StringBuilder b = new StringBuilder();
		for (final Player p : game.players) {
			b.append(p.end == null ? "" : " P" + p.number + " out: " + p.end).append(p.restarts > 0 ? " P" + p.number
					+ " starts over" : "");
		}
		return b.append(" reconnects ").append(game.players.stream().mapToInt(p -> p.reconnects).sum()).append(" hosts ")
				.append(Arrays.toString(game.players.stream().mapToInt(p -> p.client.hostId()).distinct().toArray()))
				.append(" ticks ").append(Arrays.toString(game.players.stream().mapToInt(p -> p.world().tick()).toArray()))
				.toString();
	}

	private static void sleep(final int who, final boolean frozen, final int seconds) throws Exception {
		final LanTestGame game = game(1, 4, 1000, 1000);
		game.run(5000);
		game.beginMeasuring();
		game.player(who).standsStill(seconds * 1000L, frozen);
		game.run(seconds * 1000L);
		final int before = game.player(2).world().tick();
		final long back = LanEvenGameTest.recovery(game);
		row((who == 0 ? "host " : "guest ") + (frozen ? "sleeps " : "in the background ") + seconds + " s", game,
				game.player(who), "others made " + before + " steps, even after " + back + states(game));
	}

	private static void jump(final int who, final long by) throws Exception {
		final LanTestGame game = game(1, 4, 1000, 1000);
		game.run(5000);
		game.beginMeasuring();
		game.player(who).clockAhead = by;
		final long back = LanEvenGameTest.recovery(game);
		game.run(10000);
		row((who == 0 ? "host's" : "guest's") + " clock jumps " + (by / 1000) + " s", game, null,
				"even after " + back + states(game));
	}

	/** The state of the lobby goes to everybody: with many who change something at once it must not go for each change. */
	@Test
	@Timeout(120)
	void twentyFourWhoAreReadyAtOnceAllStartAtAWeakHost() throws Exception {
		final LanTestGame game = new LanTestGame(1);
		game.seats = 24;
		game.lobby(24, p -> {
			p.machine.speed = p.number == 0 ? 250 : 1000;
			if (p.number > 0) {
				p.machine.radio(3, 8, 0.01);
			}
		});
		game.run(5000);
		final long before = game.player(0).machine.bytesOut;
		game.players.forEach(p -> p.client.setReady(true));
		game.run(2000);
		assertEquals(24, game.player(0).lobby.slots.stream().filter(slot -> slot.ready).count());
		final long sent = game.player(0).machine.bytesOut - before;
		assertTrue(sent < 150_000, "sent " + sent);
		game.player(0).client.requestStart();
		game.until("the start of all", 10_000, () -> game.players.stream().allMatch(p -> p.go));
	}

	/** What a player lacks is in every datagram to it: the more a crowded network keeps back the more there would be. */
	@Test
	@Timeout(120)
	void aHostOnASlowRadioCarriesManyPlayers() throws Exception {
		for (final int[] row : new int[][] { { 24, 400 }, { 12, 100 } }) {
			final LanTestGame game = game(1, row[0], row[1], 1000);
			game.run(5000);
			game.measure(30000);
			final LanTestGame.Felt felt = game.felt(p -> p.number > 0);
			assertEquals(0, game.players.stream().mapToInt(p -> p.reconnects).sum(), row[0] + " players: " + felt);
			assertTrue(felt.longest < 1000, row[0] + " players stand long: " + felt);
			assertTrue(felt.late < 500, row[0] + " players, late orders: " + felt);
			game.checkSameGame();
		}
	}

	/** What was under way to each of twelve on a long way was taken for a crowded network, and they got their turns late. */
	@Test
	@Timeout(120)
	void twelvePlayersOnALongWayWaitNoLongerThanFour() throws Exception {
		final LanTestGame far = new LanTestGame(1).begin(12, p -> p.machine.radio(p.number == 0 ? 0 : 36, 8, 0));
		far.run(5000);
		final LanTestGame.Felt even = far.measure(30000).felt(p -> p.number > 0);
		assertTrue(even.order < 150, "order, stands: " + even);
		far.checkSameGame();
		final LanTestGame loses = new LanTestGame(1).begin(12, p -> {
			p.machine.radio(p.number == 0 ? 0 : 90, 20, p.number == 0 ? 0 : 0.01);
			p.machine.losesSingly = true;
		});
		loses.run(5000);
		final LanTestGame.Felt felt = loses.measure(30000).felt(p -> p.number > 0);
		assertTrue(felt.stands < 15, "with lost packets: " + felt);
		loses.checkSameGame();
	}

	/** Four times a second each of twelve players sends a selection of twelve units off. */
	@Test
	@Timeout(120)
	void aLargeFightOfTwelveIsLittleForAHomesWirelessNetwork() throws Exception {
		final LanTestGame game = new LanTestGame(1);
		game.gives = p -> {
			if ((game.net.now() % 250) < 16) {
				final LanCommandSender sender = new LanCommandSender(command -> p.client.sendCommand(command));
				for (int unit = 0; unit < 12; unit++) {
					sender.issuePointOrder(1000 + unit, 2, 851986, 50f + (100 * unit), 77f, false);
				}
			}
		};
		game.begin(12, p -> p.machine.radio(p.number == 0 ? 0 : 10, 3, 0.02));
		game.run(5000);
		game.measure(20000);
		final LanTestGame.Felt guest = game.felt(p -> p.number > 0);
		final LanTestGame.Felt host = game.felt(p -> p.number == 0);
		assertTrue(guest.bytes < 45_000, "a guest: " + guest);
		assertTrue(host.bytes < 500_000, "the host: " + host);
		assertTrue(guest.longest < 600, "stands: " + guest);
		game.checkSameGame();
	}

	/** Seconds until all have the same host and make their steps together again, over which the game is the same. */
	private static double together(final LanTestGame game) throws Exception {
		final long from = game.net.now();
		game.until("all in one game", 30_000, () -> {
			final int newest = game.players.stream().mapToInt(p -> p.client.lastTurn()).max().getAsInt();
			return (game.players.stream().mapToInt(p -> p.client.hostId()).distinct().count() == 1)
					&& game.players.stream().allMatch(p -> p.client.isConnected() && ((newest - p.world().tick()) < 8));
		});
		final double seconds = (game.net.now() - from) / 1000.0;
		game.run(5000);
		// a host the others went on without plays their game from the start, and what it did alone before is gone
		if (game.player(0).restarts == 1) {
			game.player(0).restarts = 0;
			game.player(0).wrongOrder = null;
		}
		game.checkSameGame();
		return seconds;
	}

	@Test
	@Timeout(120)
	void aDeviceThatSleptIsSoonInTheGameAgain() throws Exception {
		for (final int who : new int[] { 1, 0 }) {
			for (final boolean frozen : new boolean[] { false, true }) {
				for (final int seconds : new int[] { 5, 30, 90 }) {
					final LanTestGame game = game(1, 4, 1000, 1000);
					game.run(5000);
					game.player(who).standsStill(seconds * 1000L, frozen);
					game.run(seconds * 1000L);
					final double back = together(game);
					final String what = "P" + who + (frozen ? " frozen " : " in the background ") + seconds + " s: " + back;
					assertTrue(back < 10, what);
					assertTrue(game.players.stream().allMatch(p -> p.end == null), what);
				}
			}
		}
	}

	/** As a phone's clock does that stands while the device sleeps and is then put right. */
	@Test
	@Timeout(120)
	void aClockThatJumpsAheadBreaksNoLink() throws Exception {
		for (final int who : new int[] { 1, 0 }) {
			for (final long jump : new long[] { 5000, 90000, 3600000 }) {
				final LanTestGame game = game(1, 4, 1000, 1000);
				game.run(5000);
				game.beginMeasuring();
				game.player(who).clockAhead = jump;
				game.run(10000);
				assertTrue(game.felt(p -> true).longest < 1000, "P" + who + " " + jump + " ms: " + game.felt(p -> true));
				assertEquals(0, game.players.stream().mapToInt(p -> p.reconnects).sum());
				game.checkSameGame();
			}
		}
	}

	/** What a player does in one step: orders for a full selection of units, orders for one, and data of the map. */
	private static void manyOrders(final Player p, final int groups, final int single, final int data) {
		final LanCommandSender sender = new LanCommandSender(command -> p.client.sendCommand(command));
		final int[] units = new int[WarsmashConstants.MAX_SELECTION_SIZE];
		Arrays.fill(units, 1000);
		for (int i = 0; i < Math.max(groups, Math.max(single, data)); i++) {
			if (i < groups) {
				sender.issueGroupPointOrder(units, units, 851971, new float[units.length], new float[units.length], false);
			}
			if (i < data) {
				sender.syncData("map", String.join("", Collections.nCopies(20, "synced " + i)));
			}
			if (i < single) {
				p.giveOrder();
			}
		}
	}

	/** Until every order of every player is played by the one who gave it; all others play the same. */
	private static void played(final double loss, final int count, final int groups, final int single, final int data,
			final long most, final double mostKilobytes) throws Exception {
		final LanTestGame game = new LanTestGame(1);
		game.begin(count, p -> {
			if (p.number > 0) {
				p.machine.radio(3, 8, loss);
			}
		});
		game.orders = false;
		game.run(5000);
		game.beginMeasuring();
		final long bytes = game.player(1).machine.bytesOut;
		final long from = game.net.now();
		game.players.forEach(p -> manyOrders(p, groups, single, data));
		game.until("all orders", 60_000, () -> game.players.stream().allMatch(p -> p.given.isEmpty()));
		final long ms = game.net.now() - from;
		final double sent = (game.player(1).machine.bytesOut - bytes) / 1000.0;
		game.run(1000);
		game.checkSameGame();
		final String what = String.format(Locale.ROOT, "%d players, %d for groups, %d single, %d data, loss %.2f: %d ms, "
				+ "%.1f kB sent by a guest, longest stand %d ms", count, groups, single, data, loss, ms, sent,
				game.felt(p -> true).longest);
		assertTrue(ms <= most, what);
		assertTrue(sent <= mostKilobytes, what);
		assertTrue(game.felt(p -> true).longest < 500, what);
	}

	/** Each order goes to the host about once, however many there are in a step, and as many in a turn as it holds. */
	@Test
	@Timeout(120)
	void hundredsOfOrdersInOneStepArePlayedSoonAndInOrder() throws Exception {
		for (final double loss : new double[] { 0, 0.02 }) {
			final long more = loss > 0 ? 250 : 0;
			played(loss, 4, 0, 100, 0, 200 + more, 10);
			played(loss, 4, 0, 300, 0, 400 + more, 25);
			played(loss, 4, 100, 100, 0, 500 + more, 90);
			played(loss, 12, 50, 50, 0, 500 + more, 50);
			played(loss, 4, 0, 60, 60, 400 + more, 25);
			played(loss, 12, 20, 100, 30, 500 + more, 45);
		}
	}

	/** A map that sends data from every player five times a second for as long as it lasts. */
	@Test
	@Timeout(120)
	void aMapThatSendsDataAllTheTimeKeepsTheGameEven() throws Exception {
		final LanTestGame game = game(1, 8, 1000, 1000);
		game.run(5000);
		game.beginMeasuring();
		for (int i = 0; i < 100; i++) {
			game.players.forEach(p -> manyOrders(p, 0, 0, 4));
			game.run(200);
		}
		final LanTestGame.Felt felt = game.felt(p -> p.number > 0);
		assertTrue(felt.late < 450, "late orders " + felt);
		assertTrue(felt.longest < 500, "stands long " + felt);
		game.run(1000);
		game.checkSameGame();
		assertEquals(0, game.players.stream().mapToInt(p -> p.reconnects).sum());
	}
}
