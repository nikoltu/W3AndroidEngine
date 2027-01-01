package com.etheller.warsmash.lan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.InetSocketAddress;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import com.etheller.warsmash.lan.LanTestGame.Player;

import net.warsmash.lan.protocol.LanMessages;
import net.warsmash.lan.protocol.LanTimings;
import net.warsmash.lan.protocol.TurnDatagram;
import net.warsmash.lan.transport.LanDatagrams;
import net.warsmash.lan.transport.LanLoop;

/**
 * How evenly a LAN game plays on crowded networks, measured on a {@link TestNetwork}. With
 * {@code JAVA_TOOL_OPTIONS=-Dlan.even.table=true} it prints the table of all networks.
 */
class LanEvenGameTest {
	private static final int SEEDS = 3;

	private interface Radio {
		void set(Player p);
	}

	private static String row(final String what, final java.util.List<LanTestGame.Felt> felt, final String more) {
		final LanTestGame.Felt f = new LanTestGame.Felt();
		for (final LanTestGame.Felt one : felt) {
			f.order += one.order;
			f.late += one.late;
			f.stands += one.stands / felt.size();
			f.stood += one.stood / felt.size();
			f.longest = Math.max(f.longest, one.longest);
			f.packets += one.packets / felt.size();
			f.bytes += one.bytes / felt.size();
		}
		f.order /= felt.size();
		f.late /= felt.size();
		return String.format(Locale.ROOT, "EVEN | %-44s | %s | %s", what, f, more);
	}

	/** All guests have the radio; the host is the hotspot. */
	private static void steady(final java.util.List<Callable<String>> rows, final String what, final int count, final Radio radio) {
		rows.add(() -> steady(what, count, radio));
	}

	private static String steady(final String what, final int count, final Radio radio) throws Exception {
		final java.util.List<LanTestGame.Felt> felt = new java.util.ArrayList<>();
		int again = 0;
		for (int seed = 1; seed <= SEEDS; seed++) {
			final LanTestGame game = new LanTestGame(seed).begin(count, radio::set);
			game.run(10000);
			game.measure(60000);
			game.checkSameGame();
			felt.add(game.felt(p -> p.number > 0));
			again += game.players.stream().mapToInt(p -> p.reconnects).sum();
		}
		return row(count + " phones, " + what, felt, again + " links lost");
	}

	private static Radio guests(final int delay, final int jitter, final double loss) {
		return p -> {
			if (p.number > 0) {
				p.machine.radio(delay, jitter, loss);
			}
		};
	}

	/** One guest's link stops; how long after its return everybody plays with the host's newest turns again. */
	private static String stop(final int ms) throws Exception {
		final java.util.List<LanTestGame.Felt> felt = new java.util.ArrayList<>();
		long back = 0;
		int again = 0;
		for (int seed = 1; seed <= 5; seed++) {
			final LanTestGame game = new LanTestGame(seed).begin(4, guests(10, 20, 0.01)::set);
			game.run(10000 + (seed * 137));
			game.beginMeasuring();
			final Player away = game.player(1);
			away.machine.stop(ms);
			game.run(ms);
			back += recovery(game);
			game.run(Math.max(0, 20000 - ms));
			game.checkSameGame();
			felt.add(game.felt(p -> p != away));
			again += game.players.stream().mapToInt(p -> p.reconnects).sum();
		}
		return row("4 phones, one link stops for " + (ms / 1000) + " s", felt,
				"even again after " + (back / 5) + " ms, " + again + " links lost");
	}

	/** Until every game has played for half a second without standing, near the host's newest turn. */
	static long recovery(final LanTestGame game) throws Exception {
		final long from = game.net.now();
		long good = from;
		while ((game.net.now() - good) < 500) {
			game.run(1);
			final int newest = game.players.get(0).client.lastTurn();
			for (final Player p : game.players) {
				if (!p.gone && (((game.net.now() - p.lastStep) > 120) || ((newest - p.world().tick()) > 8))) {
					good = game.net.now();
				}
			}
			if ((game.net.now() - from) > 60000) {
				return 60000;
			}
		}
		return good - from;
	}

	/** A good network on which each link stands still for a third of a second now and then. */
	private static String hiccups() throws Exception {
		final java.util.List<LanTestGame.Felt> felt = new java.util.ArrayList<>();
		for (int seed = 1; seed <= SEEDS; seed++) {
			final LanTestGame game = new LanTestGame(seed).begin(4, guests(2, 3, 0)::set);
			game.run(5000);
			game.beginMeasuring();
			for (int i = 1; i <= 9; i++) {
				game.player(1 + (i % 3)).machine.stop(300);
				game.run(13000 + (i * 7));
			}
			game.checkSameGame();
			felt.add(game.felt(p -> p.number > 0));
		}
		return row("4 phones, good Wi-Fi that stops for 0.3 s", felt, "each link every 39 s");
	}

	private static String slow(final int stepMillis) throws Exception {
		final LanTestGame game = new LanTestGame(1).begin(4, guests(5, 10, 0)::set);
		game.run(5000);
		final Player slow = game.player(3);
		slow.stepMillis = stepMillis;
		game.run(10000);
		final int tick = game.player(0).world().tick();
		game.measure(60000);
		game.checkSameGame();
		return row("4 phones, one needs " + stepMillis + " ms a step: the others",
				java.util.Arrays.asList(game.felt(p -> p != slow)),
				String.format(Locale.ROOT, "%.1f steps a second", (game.player(0).world().tick() - tick) / 60.0)) + "\n"
				+ row("   the slow one", java.util.Arrays.asList(game.felt(p -> p == slow)), "");
	}

	private static String hostGoes() throws Exception {
		long back = 0;
		for (int seed = 1; seed <= 5; seed++) {
			final LanTestGame game = new LanTestGame(seed).begin(4, guests(10, 20, 0.01)::set);
			game.run(10000);
			game.player(0).machine.stop(Long.MAX_VALUE);
			game.player(0).gone = true;
			final long from = game.net.now();
			final int tick = game.player(1).world().tick();
			game.until("the next host", 60000,
					() -> game.players.stream().allMatch(p -> p.gone || (p.world().tick() > (tick + 60))));
			back += game.net.now() - from - 3000;
			game.run(5000);
			game.checkSameGame();
		}
		return "EVEN | the host is switched off: the others play on after " + (back / 5) + " ms";
	}

	/** The same seed gives the same game to the millisecond, and a bad network leaves everyone in the same one. */
	@Test
	@Timeout(120)
	void aGameOnTheTestNetworkIsTheSameEachTime() throws Exception {
		final String[] felt = new String[2];
		for (int i = 0; i < 2; i++) {
			final LanTestGame game = new LanTestGame(7).begin(3, guests(10, 50, 0.1)::set);
			game.measure(20000);
			game.checkSameGame();
			felt[i] = game.felt(p -> true) + " " + game.player(0).world().checksum();
		}
		assertEquals(felt[0], felt[1]);
	}

	private static LanTestGame.Felt feltByGuests(final LanTestGame game) throws Exception {
		game.run(5000);
		game.measure(60000);
		game.checkSameGame();
		return game.felt(p -> p.number > 0);
	}

	/** Nobody's order is missing or came twice, also none of the last ones. */
	private static void checkOrders(final LanTestGame game) throws Exception {
		game.orders = false;
		game.run(5000);
		game.checkSameGame();
		for (final Player p : game.players) {
			assertTrue(p.gone || p.given.isEmpty(), "P" + p.number + " waits for " + p.given.keySet());
		}
	}

	@Test
	@Timeout(120)
	void aLostPacketDoesNotStopTheGameUntilATimerRunsOut() throws Exception {
		final LanTestGame game = new LanTestGame(1).begin(4, guests(10, 50, 0.1)::set);
		final LanTestGame.Felt felt = feltByGuests(game);
		assertTrue(felt.stood < 1500, "stands " + felt);
		assertTrue(felt.longest < 400, "stands long " + felt);
		assertTrue(felt.late < 450, "late orders " + felt);
		checkOrders(game);
	}

	@Test
	@Timeout(120)
	void anEvenGameSendsFewPackets() throws Exception {
		final LanTestGame.Felt felt = feltByGuests(new LanTestGame(1).begin(4, guests(2, 3, 0)::set));
		assertTrue(felt.packets < 45, "sends " + felt);
		assertTrue(felt.bytes < 3500, "sends " + felt);
	}

	/** So plays also one whose host knows nothing of the datagrams, and a host with a player who does not. */
	@Test
	@Timeout(120)
	void withoutDatagramsTheLinkCarriesTheGame() throws Exception {
		final LanTestGame game = new LanTestGame(1).begin(4, p -> {
			guests(2, 3, 0).set(p);
			p.machine.dropsDatagrams = true;
		});
		final LanTestGame.Felt felt = feltByGuests(game);
		assertEquals(0, felt.stands, 0, "stands " + felt);
		assertTrue(felt.order <= 48, "late orders " + felt);
		checkOrders(game);
	}

	@Test
	@Timeout(120)
	void datagramsThatComeAndGoLoseNoOrder() throws Exception {
		final LanTestGame game = new LanTestGame(3).begin(4, guests(10, 50, 0.1)::set);
		for (int i = 0; i < 40; i++) {
			game.player(i % 4).machine.dropsDatagrams = (i % 3) != 0;
			game.run(1000 + (i * 7));
			if ((i % 13) == 12) {
				game.player(1 + (i % 3)).machine.stop(7000);
			}
		}
		assertTrue(game.players.stream().mapToInt(p -> p.reconnects).sum() > 0, "no link was lost");
		game.players.forEach(p -> p.machine.dropsDatagrams = false);
		game.run(10000);
		checkOrders(game);
	}

	@Test
	@Timeout(120)
	void ordersKeepTheirOrderWhenTheyChangeTheWay() throws Exception {
		final LanTestGame game = new LanTestGame(1).begin(4, guests(2, 3, 0)::set);
		for (int i = 0; i < 300; i++) {
			game.player(0).machine.dropsDatagrams = (i % 2) == 0;
			game.run(1600 + (i % 7));
		}
		assertEquals(0, game.players.stream().mapToInt(p -> p.reconnects).sum());
		checkOrders(game);
	}

	/** The host's datagrams still come to the players, theirs no longer to it. */
	@Test
	@Timeout(120)
	void datagramsThatPassOnlyOneWayHoldNoOrderBack() throws Exception {
		final LanTestGame game = new LanTestGame(1).begin(3, guests(2, 3, 0)::set);
		game.run(3000);
		game.player(0).machine.dropsDatagrams = true;
		game.beginMeasuring();
		game.run(20000);
		final LanTestGame.Felt felt = game.felt(p -> p.number > 0);
		assertTrue((felt.order < 120) && (felt.late < 500), "late orders " + felt);
		assertTrue(felt.longest < 1000, "stands long " + felt);
		checkOrders(game);
	}

	/** The order goes by datagram only, and none comes through any more. */
	@Test
	@Timeout(120)
	void anOrderLostWithTheLastDatagramsGoesOverTheLink() throws Exception {
		final LanTestGame game = new LanTestGame(1).begin(3, guests(2, 3, 0)::set);
		game.orders = false;
		game.run(3000);
		final Player p = game.player(1);
		game.players.forEach(each -> each.machine.dropsDatagrams = true);
		game.orders = true;
		game.run(20);
		assertEquals(1, p.given.size());
		game.orders = false;
		game.run(1000);
		checkOrders(game);
	}

	@Test
	@Timeout(120)
	void datagramsOfAStrangerAreNotAPlayers() throws Exception {
		final LanTestGame game = new LanTestGame(1).begin(3, guests(2, 3, 0)::set);
		game.run(3000);
		final TestNetwork.Machine stranger = game.net.machine();
		stranger(game, stranger);
		assertEquals(0, stranger.packetsIn, "the host answers a stranger");
		// another program on a player's device
		stranger(game, game.player(2).machine);
		checkOrders(game);
	}

	private static void stranger(final LanTestGame game, final TestNetwork.Machine stranger) throws Exception {
		final LanLoop loop = new LanLoop("stranger", new LanTimings(), stranger.provider, game.net::now);
		final LanDatagrams socket = LanDatagrams.connect(loop, new InetSocketAddress(game.player(0).machine.address,
				TurnDatagram.port(game.host.port())), (data, length, from) -> {
				});
		game.beginMeasuring();
		for (int i = 0; i < 100; i++) {
			final TurnDatagram.Up u = new TurnDatagram.Up();
			u.participant = i % 4;
			u.run = 5;
			u.number = 1000 + i;
			u.have = 50;
			u.done = 50;
			socket.send(TurnDatagram.up(u, new byte[8], java.util.Arrays.asList(new LanMessages.Cmd(i, new byte[] { 1 }))),
					null);
			socket.send(new byte[] { 0x57, 0x33 }, null);
			game.run(50);
		}
		assertEquals(0, game.felt(p -> true).stands, 0);
		assertEquals(0, game.players.stream().mapToInt(p -> p.reconnects).sum());
	}

	@Test
	@Timeout(120)
	void theTurnsComeAsFastAsTheSlowestDevicePlays() throws Exception {
		final LanTestGame game = new LanTestGame(1).begin(4, guests(5, 10, 0)::set);
		final Player slow = game.player(3);
		slow.stepMillis = 65;
		game.run(15000);
		final int tick = slow.world().tick();
		game.measure(30000);
		final LanTestGame.Felt others = game.felt(p -> p != slow);
		final LanTestGame.Felt own = game.felt(p -> p == slow);
		assertTrue(own.order < 800, "the slow one's orders " + own);
		assertTrue(others.stood < 8000, "the others stand " + others);
		assertTrue((slow.world().tick() - tick) >= 440, "the game is slower than the device: "
				+ (slow.world().tick() - tick));
		slow.stepMillis = 5;
		game.run(20000);
		final int fast = slow.world().tick();
		game.run(10000);
		assertTrue((slow.world().tick() - fast) >= 198, "the usual pace is not back: " + (slow.world().tick() - fast));
		checkOrders(game);
	}

	@Test
	@Timeout(120)
	void aLinkThatBrokeIsTriedAgainUntilTheNetworkIsBack() throws Exception {
		long most = 0;
		for (int ms = 7000; ms <= 10000; ms += 100) {
			final LanTestGame game = new LanTestGame(ms).begin(3, guests(10, 20, 0)::set);
			game.run(5000);
			game.player(1).machine.stop(ms);
			game.run(ms);
			most = Math.max(most, recovery(game));
			assertEquals(1, game.player(1).reconnects);
			checkOrders(game);
		}
		assertTrue(most < 1900, "even again after " + most + " ms");
	}

	@Test
	@Timeout(600)
	void table() throws Exception {
		if (!Boolean.getBoolean("lan.even.table")) {
			return;
		}
		final java.util.List<Callable<String>> rows = new java.util.ArrayList<>();
		steady(rows, "good Wi-Fi 2+3 ms", 4, guests(2, 3, 0));
		steady(rows, "20+20 ms, no loss", 4, guests(20, 20, 0));
		steady(rows, "60+60 ms, no loss", 4, guests(60, 60, 0));
		steady(rows, "125+0 ms, no loss", 4, guests(125, 0, 0));
		steady(rows, "5+15 ms, loss 1%", 4, guests(5, 15, 0.01));
		steady(rows, "5+30 ms, loss 3%", 4, guests(5, 30, 0.03));
		steady(rows, "10+50 ms, loss 10%", 4, guests(10, 50, 0.10));
		steady(rows, "5+30 ms, loss 3%", 12, guests(5, 30, 0.03));
		steady(rows, "10+50 ms, loss 10%", 12, guests(10, 50, 0.10));
		steady(rows, "5+30 ms, loss 3%", 2, guests(5, 30, 0.03));
		rows.add(LanEvenGameTest::hiccups);
		for (final int ms : new int[] { 1000, 2000, 4000, 8000 }) {
			rows.add(() -> stop(ms));
		}
		for (final int ms : new int[] { 40, 55, 65, 90 }) {
			rows.add(() -> slow(ms));
		}
		rows.add(LanEvenGameTest::hostGoes);
		final ExecutorService threads = Executors.newFixedThreadPool(4);
		System.out.println("EVEN | network | order ms | 95% | stands/min | ms/min | longest | packets/s | kB/s |");
		for (final Future<String> row : threads.invokeAll(rows)) {
			System.out.println(row.get());
		}
		threads.shutdown();
	}
}
