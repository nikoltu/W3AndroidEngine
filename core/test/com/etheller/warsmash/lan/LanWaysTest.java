package com.etheller.warsmash.lan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.InetAddress;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import com.etheller.warsmash.lan.LanTestGame.Player;
import com.etheller.warsmash.lan.TestNetwork.Kind;
import com.etheller.warsmash.lan.TestNetwork.Machine;

/** Devices with several networks, networks that change under a lobby and a game, and one that stops passing UDP. */
class LanWaysTest {
	private static final int HOTSPOT = 43;

	private static void onlyNetworkOf(final Machine m, final Kind kind, final int net, final boolean internet) {
		final InetAddress before = m.address;
		m.connect(kind, net, internet);
		m.disconnect(before);
	}

	/** The host is the hotspot and has mobile data, and so has every guest, whose Wi-Fi leads to no internet. */
	private static void onTheHotspot(final Player p) {
		p.machine.radio(p.number > 0 ? 3 : 0, p.number > 0 ? 5 : 0, 0);
		onlyNetworkOf(p.machine, p.number == 0 ? Kind.HOTSPOT : Kind.WIFI, HOTSPOT, false);
		p.machine.connect(Kind.MOBILE, p.number, true);
	}

	private static LanTestGame announced(final long seed) {
		final LanTestGame game = new LanTestGame(seed);
		game.announced = true;
		return game;
	}

	private static void checkEven(final LanTestGame game) throws Exception {
		game.run(3000);
		game.measure(20000);
		final LanTestGame.Felt felt = game.felt(p -> p.client.hostId() != p.client.participantId());
		assertEquals(0, felt.stands, 0, "stands " + felt);
		assertTrue(felt.packets < 50, "no datagrams " + felt);
		checkAll(game);
	}

	private static void checkAll(final LanTestGame game) throws Exception {
		game.orders = false;
		game.run(5000);
		game.checkSameGame();
		for (final Player p : game.players) {
			assertTrue(p.given.isEmpty(), "P" + p.number + " waits for " + p.given.keySet());
		}
	}

	@Test
	@Timeout(120)
	void aHotspotWithMobileDataIsFoundAtItsOwnAddressAndPlaysWithGuestsThatHaveSomeToo() throws Exception {
		final LanTestGame game = announced(1).begin(4, LanWaysTest::onTheHotspot);
		for (final Player p : game.players.subList(1, 4)) {
			assertEquals(game.player(0).machine.address, p.foundAt.getAddress());
		}
		checkEven(game);
	}

	/** The host is a guest itself: its own Wi-Fi has no internet and its mobile data has. */
	@Test
	@Timeout(120)
	void aHostWhoseWiFiHasNoInternetAnswersOverIt() throws Exception {
		final LanTestGame game = announced(1).begin(3, p -> {
			p.machine.radio(3, 5, 0);
			onlyNetworkOf(p.machine, Kind.WIFI, HOTSPOT, false);
			p.machine.connect(Kind.MOBILE, p.number, true);
		});
		checkEven(game);
	}

	/** It is in the home's Wi-Fi and gives a hotspot as well, and has a guest on each. */
	@Test
	@Timeout(120)
	void aHostOnTwoNetworksPlaysWithTheGuestsOfBoth() throws Exception {
		final InetAddress[] at = new InetAddress[3];
		final LanTestGame game = announced(1).begin(3, p -> {
			p.machine.radio(3, 5, 0);
			if (p.number == 0) {
				at[1] = p.machine.address;
				at[2] = p.machine.connect(Kind.HOTSPOT, HOTSPOT, false).address;
			}
			else if (p.number == 2) {
				onlyNetworkOf(p.machine, Kind.WIFI, HOTSPOT, true);
			}
		});
		assertEquals(at[1], game.player(1).foundAt.getAddress());
		assertEquals(at[2], game.player(2).foundAt.getAddress());
		checkEven(game);
	}

	/** Everything a device with a VPN sends goes into it, but for what is tied to the Wi-Fi. */
	@Test
	@Timeout(120)
	void aVpnOnTheDeviceOfTheHostOrOfAGuestHidesNoGame() throws Exception {
		for (final int who : new int[] { 0, 1 }) {
			final LanTestGame game = announced(1).begin(3, p -> {
				p.machine.radio(3, 5, 0);
				if (p.number == who) {
					p.machine.connect(Kind.VPN, 1, true);
				}
			});
			checkEven(game);
		}
	}

	/** Cable and Wi-Fi lead to different networks here, and the system sends what it is not told to over the one. */
	@Test
	@Timeout(120)
	void aGameIsFoundOnTheNetworkWithoutInternetToo() throws Exception {
		final LanTestGame game = announced(1).begin(3, p -> {
			p.machine.radio(3, 5, 0);
			if (p.number == 0) {
				p.machine.connect(Kind.WIFI, 7, false);
			}
			else if (p.number == 2) {
				onlyNetworkOf(p.machine, Kind.WIFI, 7, true);
			}
		});
		checkEven(game);
	}

	/** The times until a guest's list shows the game, from the first search on. */
	@Test
	void aGameIsFoundWhereBroadcastsDoNotPass() throws Exception {
		for (final double lost : new double[] { 0, 0.05, 0.15 }) {
			for (final boolean passes : new boolean[] { true, false }) {
				int longest = 0;
				for (int seed = 1; seed <= 20; seed++) {
					final LanTestGame game = announced(seed * 1_000_003L).lobby(1, p -> p.machine.radio(3, 20, lost));
					game.net.passesBroadcasts = passes;
					final TestNetwork.Machine guest = game.net.machine();
					guest.radio(5, 30, lost);
					// after a silence the bursts of loss begin with the first packet, every other time
					guest.losesSingly = true;
					game.player(0).machine.losesSingly = true;
					final net.warsmash.lan.transport.LanLoop loop = new net.warsmash.lan.transport.LanLoop("search",
							new net.warsmash.lan.protocol.LanTimings(), guest.provider, game.net::now);
					loop.setNetwork(guest.network);
					game.player(0).loops.add(loop);
					final net.warsmash.lan.transport.LanDiscovery search = new net.warsmash.lan.transport.LanDiscovery(
							loop, guest.network);
					search.open();
					final long from = game.net.now();
					while (search.games().isEmpty()) {
						final long now = game.net.now() - from;
						assertTrue(now < 60000, "never found");
						if ((now % 2500) == 0) {
							search.search();
						}
						if ((now % 6000) == 3000) {
							search.searchEach();
						}
						game.run(1);
					}
					longest = Math.max(longest, (int) (game.net.now() - from));
				}
				System.out.println("FOUND | " + (int) (lost * 100) + " % lost | broadcasts "
						+ (passes ? "pass" : "do not pass") + " | longest of twenty " + longest + " ms");
				assertTrue((lost > 0) || (longest < (passes ? 1000 : 4000)), "only after " + longest);
			}
		}
	}

	/** They join by the typed address; who is lost is looked for where it was. */
	@Test
	@Timeout(120)
	void aNetworkThatKeepsBroadcastsBackCarriesAGameThroughItsChanges() throws Exception {
		final LanTestGame game = new LanTestGame(1);
		game.net.passesBroadcasts = false;
		game.begin(4, p -> p.machine.radio(3, 5, 0));
		for (final int who : new int[] { 2, 0 }) {
			game.run(5000);
			onlyNetworkOf(game.player(who).machine, Kind.WIFI, 0, true);
			game.run(4000);
			final int tick = game.player(1).world().tick();
			game.until("everybody after P" + who, 60000,
					() -> game.players.stream().allMatch(p -> p.world().tick() > (tick + 100)));
		}
		// the host made turns nobody got before it knew that it was alone, so it plays the game again from the start
		assertEquals(1, game.player(0).restarts);
		game.orders = false;
		game.run(5000);
		for (final Player p : game.players) {
			final int both = Math.min(p.world().states().size(), game.player(1).world().states().size());
			assertEquals(game.player(1).world().states().subList(0, both), p.world().states().subList(0, both), "P" + p.number);
			assertEquals(0, p.desyncs);
		}
	}

	private static LanTestGame wifi(final long seed) throws Exception {
		return announced(seed).lobby(4, p -> p.machine.radio(3, 5, 0));
	}

	/** Long enough for everybody to notice, and then as long as it takes until they are in one lobby again. */
	private static void meetAgain(final LanTestGame game) throws Exception {
		game.run(6000);
		game.until("everybody in one lobby", 60000, game::together);
	}

	@Test
	@Timeout(120)
	void aGuestWhoseAddressChangesInTheLobbyComesBackToIt() throws Exception {
		final LanTestGame game = wifi(1);
		onlyNetworkOf(game.player(2).machine, Kind.WIFI, 0, true);
		meetAgain(game);
		checkEven(game.start());
	}

	@Test
	@Timeout(120)
	void aHostWhoseAddressChangesInTheLobbyIsFoundAgain() throws Exception {
		final LanTestGame game = wifi(1);
		onlyNetworkOf(game.player(0).machine, Kind.WIFI, 0, true);
		meetAgain(game);
		checkEven(game.start());
	}

	/** The next host turns away whom it has not heard of, and then there are as many lobbies as guests. */
	@Test
	@Timeout(120)
	void aHostThatGoesOffRightAfterGuestsCameLeavesOneLobby() throws Exception {
		final LanTestGame game = new LanTestGame(1).lobby(2, p -> p.machine.radio(2, 0, 0));
		game.run(1000);
		for (int i = 2; i < 4; i++) {
			final Player p = game.new Player(i);
			p.machine.radio(2, 0, 0);
			game.players.add(p);
			p.join();
		}
		game.until("both in the lobby", 60000,
				() -> game.player(2).client.isConnected() && game.player(3).client.isConnected());
		game.run(10);
		game.player(0).machine.stop(Long.MAX_VALUE);
		final java.util.List<Player> left = game.players.subList(1, 4);
		game.run(20000);
		for (final Player p : left) {
			assertTrue(p.client.isConnected(), "P" + p.number);
			assertEquals(left.get(0).client.participantId(), p.client.hostId(), "the host of P" + p.number);
		}
	}

	/** Home Wi-Fi off, own hotspot on: the guests follow to the new network. */
	@Test
	@Timeout(120)
	void aLobbyMovesToTheHotspotOfItsHost() throws Exception {
		final LanTestGame game = wifi(1);
		for (final Player p : game.players) {
			onTheHotspot(p);
			game.run(p.number * 700);
		}
		meetAgain(game);
		checkEven(game.start());
	}

	@Test
	@Timeout(120)
	void aGuestWhoseAddressChangesInTheGamePlaysOn() throws Exception {
		final LanTestGame game = wifi(1).start();
		game.run(5000);
		onlyNetworkOf(game.player(2).machine, Kind.WIFI, 0, true);
		game.run(4000);
		game.until("the guest", 30000, () -> game.player(2).client.isConnected() && (game.player(2).reconnects > 0));
		checkEven(game);
	}

	@Test
	@Timeout(120)
	void aGameWhoseHostChangesItsAddressGoesOn() throws Exception {
		final LanTestGame game = wifi(1).start();
		game.run(5000);
		onlyNetworkOf(game.player(0).machine, Kind.WIFI, 0, true);
		game.run(4000);
		final int tick = game.player(1).world().tick();
		game.until("the game", 60000, () -> game.players.stream().allMatch(p -> p.world().tick() > (tick + 100)));
		checkEven(game);
	}

	/** Android tells of every change, also of the mobile network's, and the host's socket is opened again each time. */
	@Test
	@Timeout(120)
	void aNetworkThatOftenSaysItChangedKeepsTheGameEven() throws Exception {
		final LanTestGame game = wifi(1).start();
		game.run(5000);
		game.beginMeasuring();
		for (int i = 0; i < 40; i++) {
			game.players.forEach(p -> p.machine.network.changed());
			game.run(500);
		}
		assertEquals(0, game.felt(p -> p.number > 0).stands, 0);
		checkAll(game);
	}

	/**
	 * The host is gone before the watcher hears that it had its line, so the watcher says it again to the next one. Who
	 * had it from the old host does not hear it twice, and who says the same words later is heard.
	 */
	@Test
	@Timeout(120)
	void aWatchersLineAtAChangeOfHostIsHeardOnce() throws Exception {
		final LanTestGame game = new LanTestGame(1);
		game.observers = net.warsmash.lan.protocol.LanProtocol.OBSERVERS_REFEREES;
		game.begin(4, p -> {
			p.machine.radio(20, 0, 0);
			p.role = p.number == 3 ? net.warsmash.lan.protocol.LanProtocol.ROLE_REFEREE : p.role;
		});
		game.run(3000);
		final Player watcher = game.player(3);
		watcher.client.chat(net.warsmash.lan.protocol.LanProtocol.CHAT_ALL, "gg");
		// the host has passed it on, and the answer is not with the watcher yet
		game.until("the line at the host", 1000, () -> !game.player(0).chats.isEmpty());
		game.run(2);
		watcher.machine.stop(1000);
		game.until("the line", 1000, () -> !game.player(1).chats.isEmpty());
		game.player(0).dies();
		game.until("the next host", 60000,
				() -> game.players.subList(1, 4).stream().allMatch(p -> p.client.hostId() == game.player(1).client.participantId()));
		game.run(12000);
		for (final Player p : game.players.subList(1, 4)) {
			assertEquals(java.util.Arrays.asList("gg"), p.chats, "P" + p.number);
		}
		watcher.client.chat(net.warsmash.lan.protocol.LanProtocol.CHAT_ALL, "gg");
		game.run(1000);
		for (final Player p : game.players.subList(1, 4)) {
			assertEquals(java.util.Arrays.asList("gg", "gg"), p.chats, "P" + p.number);
		}
	}

	@Test
	@Timeout(120)
	void aNetworkThatStopsPassingDatagramsStopsNoGame() throws Exception {
		final LanTestGame game = wifi(1).start();
		game.run(5000);
		game.beginMeasuring();
		game.players.forEach(p -> p.machine.dropsDatagrams = true);
		game.run(20000);
		final LanTestGame.Felt felt = game.felt(p -> p.number > 0);
		assertTrue(felt.longest < 1000, "stands long " + felt);
		assertEquals(0, game.players.stream().mapToInt(p -> p.reconnects).sum());
		checkAll(game);
	}

	/** The others stood until the silence of its old address was long enough to end the link. */
	@Test
	@Timeout(120)
	void aGuestThatChangesItsAccessPointInTheGameHoldsTheOthersUpForAMoment() throws Exception {
		final LanTestGame game = new LanTestGame(1).begin(4, p -> p.machine.radio(3, 5, 0));
		game.run(5000);
		game.beginMeasuring();
		onlyNetworkOf(game.player(2).machine, Kind.WIFI, 0, true);
		game.run(10000);
		assertEquals(1, game.player(2).reconnects);
		assertTrue(game.felt(p -> p.number != 2).longest < 500, "the others stand " + game.felt(p -> p.number != 2));
		assertTrue(game.felt(p -> p.number == 2).longest < 1500, "it stands " + game.felt(p -> p.number == 2));
		checkAll(game);
	}

	/** Nobody takes the game over meanwhile, and it does not go on alone. */
	@Test
	@Timeout(120)
	void aGuestThatIsWithoutANetworkForSevenSecondsComesBackToTheGame() throws Exception {
		final LanTestGame game = new LanTestGame(1).begin(4, p -> p.machine.radio(3, 5, 0));
		game.run(5000);
		final Machine m = game.player(2).machine;
		m.disconnect(m.address);
		game.run(7000);
		m.connect(Kind.WIFI, 0, true);
		game.run(5000);
		assertEquals(1, game.player(2).reconnects);
		for (final Player p : game.players) {
			assertEquals(game.player(0).client.participantId(), p.client.hostId());
		}
		checkAll(game);
	}
}
