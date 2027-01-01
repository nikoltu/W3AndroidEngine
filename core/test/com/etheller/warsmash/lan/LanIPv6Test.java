package com.etheller.warsmash.lan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.DatagramChannel;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import com.etheller.warsmash.lan.LanTestGame.Player;

import net.warsmash.lan.protocol.LanCodec;
import net.warsmash.lan.protocol.LanProtocol;
import net.warsmash.lan.protocol.LanTimings;
import net.warsmash.lan.transport.LanDiscovery;
import net.warsmash.lan.transport.LanLoop;

/** Games in networks that give their devices IPv6 addresses only, or to some of them. */
@Timeout(120)
class LanIPv6Test {
	private static LanTestGame lobby(final int count, final Consumer<Player> device) throws Exception {
		final LanTestGame game = new LanTestGame(1);
		game.announced = true;
		return game.lobby(count, p -> {
			p.machine.radio(3, 5, 0.005);
			device.accept(p);
		});
	}

	private static void checkPlays(final LanTestGame game) throws Exception {
		game.orders = false;
		game.run(5000);
		game.checkSameGame();
		for (final Player p : game.players) {
			assertTrue(p.gone || p.given.isEmpty(), "P" + p.number + " waits for " + p.given.keySet());
		}
	}

	@Test
	void aGameIsFoundAndPlayed() throws Exception {
		final LanTestGame game = lobby(4, p -> p.machine.hasOnlyIPv6(0)).start();
		assertTrue(game.player(1).foundAt.getAddress() instanceof Inet6Address);
		game.run(20000);
		assertTrue(game.player(3).world().tick() > 300);
		checkPlays(game);
	}

	/** The next host knows the others from the old one, whose interface has another name than theirs. */
	@Test
	void theGameGoesOnWhenItsHostIsGone() throws Exception {
		final LanTestGame game = lobby(4, p -> p.machine.hasOnlyIPv6(0)).start();
		game.run(5000);
		game.player(0).dies();
		game.run(8000);
		final int tick = game.player(2).world().tick();
		game.until("the game", 60000,
				() -> game.players.subList(1, 4).stream().allMatch(p -> p.world().tick() > (tick + 100)));
		assertEquals(game.player(1).client.participantId(), game.player(3).client.hostId());
		checkPlays(game);
	}

	@Test
	void aLobbyGoesOnWhenItsHostIsGone() throws Exception {
		final LanTestGame game = lobby(4, p -> p.machine.hasOnlyIPv6(0));
		game.run(1000);
		game.player(0).dies();
		game.players.remove(0);
		game.run(15000);
		for (final Player p : game.players) {
			assertTrue(p.client.isConnected(), "P" + p.number);
			assertEquals(game.player(0).client.participantId(), p.client.hostId());
		}
	}

	@Test
	void whoLosesTheNetworkAndGetsAnotherAddressComesBack() throws Exception {
		final LanTestGame game = lobby(3, p -> p.machine.hasOnlyIPv6(0)).start();
		game.run(5000);
		for (final int who : new int[] { 2, 0 }) {
			game.player(who).machine.hasOnlyIPv6(0);
			game.run(4000);
			final int tick = game.player(1).world().tick();
			game.until("everybody after P" + who, 60000,
					() -> game.players.stream().allMatch(p -> p.world().tick() > (tick + 100)));
		}
		checkPlays(game);
	}

	/** A host with both is found over IPv4 by all who have it, and stays there in their lists. */
	@Test
	void aMixedNetworkPlaysOneGame() throws Exception {
		final LanTestGame game = lobby(4, p -> {
			if (p.number == 3) {
				p.machine.hasOnlyIPv6(0);
			}
			else if (p.number != 1) {
				p.machine.connectIPv6(0);
			}
		}).start();
		assertTrue(game.player(1).foundAt.getAddress() instanceof Inet4Address);
		assertTrue(game.player(3).foundAt.getAddress() instanceof Inet6Address);
		game.run(20000);
		assertTrue(game.player(3).world().tick() > 300);
		checkPlays(game);
	}

	/** One of those before IPv6 keeps the address heard last, and looks for the game at no IPv6 address later. */
	@Test
	void anOlderVersionHearsTheGameOverIPv4Only() throws Exception {
		final LanTestGame game = lobby(1, p -> p.machine.connectIPv6(0));
		final TestNetwork.Machine older = game.net.machine();
		older.connectIPv6(0);
		final DatagramChannel heard = older.provider.openDatagramChannel();
		heard.bind(new InetSocketAddress(LanProtocol.DEFAULT_PORT));
		int games = 0;
		int overIPv6 = 0;
		for (int i = 0; i < 10; i++) {
			game.run(1000);
			final ByteBuffer data = ByteBuffer.allocate(2048);
			for (InetSocketAddress from; (from = (InetSocketAddress) heard.receive(data)) != null; data.clear()) {
				final boolean known = LanCodec.decodeDatagram(data.array(), 0, data.position()) != null;
				assertEquals(from.getAddress() instanceof Inet4Address, known, "from " + from);
				games += known ? 1 : 0;
				overIPv6 += known ? 0 : 1;
			}
		}
		heard.close();
		assertTrue((games > 4) && (overIPv6 > 4), games + " and " + overIPv6);
	}

	@Test
	void aGameFoundBothWaysStaysAtOneAddress() throws Exception {
		final LanTestGame game = lobby(1, p -> p.machine.connectIPv6(0));
		final TestNetwork.Machine device = game.net.machine();
		device.connectIPv6(0);
		final LanLoop loop = new LanLoop("search", new LanTimings(), device.provider, game.net::now);
		final LanDiscovery discovery = new LanDiscovery(loop, device.network);
		final Set<InetAddress> addresses = new HashSet<InetAddress>();
		game.watches = () -> {
			try {
				loop.turnOnce();
			}
			catch (final IOException e) {
				throw new IllegalStateException(e);
			}
		};
		discovery.open();
		discovery.search();
		game.run(3000);
		for (int i = 0; i < 100; i++) {
			game.run(100);
			addresses.add(discovery.games().get(0).address);
		}
		assertEquals(1, addresses.size(), addresses.toString());
		assertTrue(addresses.iterator().next() instanceof Inet4Address);
	}
}
