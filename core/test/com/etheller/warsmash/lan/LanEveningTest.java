package com.etheller.warsmash.lan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.channels.Selector;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.etheller.warsmash.lan.LanTestGame.Player;

import net.warsmash.lan.transport.LanTime;

/** One LAN game after the other on the same devices, the next one while the last one is still being left. */
class LanEveningTest {
	/** Who plays which game, by device; the first one hosts. */
	private static final int[][] GAMES = { { 0, 1, 2, 3 }, { 0, 1, 2, 3 }, { 1, 0, 2, 3 }, { 2, 1, 0 }, { 3, 4, 1 },
			{ 3, 1, 4, 0, 2 }, { 0, 3 }, { 0, 3, 2, 4 }, { 4, 0, 1, 2, 3 }, { 1, 4, 3, 2 } };

	private TestNetwork net;

	@BeforeEach
	void timeGoesOnWhileLoopsClose() {
		LanTime.use(new LanTime() {
			@Override
			public void select(final Selector selector, final long ms) throws IOException {
				for (long i = 0; i < ms; i++) {
					LanEveningTest.this.net.tick();
				}
				selector.selectNow();
			}
		});
	}

	@AfterEach
	void giveTheClockBack() {
		LanTime.use(null);
	}

	@ParameterizedTest
	@ValueSource(longs = { 1, 2, 3, 4, 5, 6, 7, 8, 9, 10 })
	void tenGamesInARowOnTheSameDevicesStayApart(final long seed) throws Exception {
		this.net = new TestNetwork(seed);
		final Map<Integer, TestNetwork.Machine> devices = new HashMap<Integer, TestNetwork.Machine>();
		for (int i = 0; i < 5; i++) {
			final TestNetwork.Machine device = this.net.machine();
			device.radio(5, 20, 0.01);
			devices.put(i, device);
		}
		final List<LanTestGame> games = new ArrayList<LanTestGame>();
		final Set<Long> seeds = new HashSet<Long>();
		for (int number = 0; number < GAMES.length; number++) {
			final int[] who = GAMES[number];
			final LanTestGame game = new LanTestGame((seed * 100) + number, this.net);
			game.name = "Game " + number;
			game.announced = true;
			game.devices = seat -> devices.get(who[seat]);
			game.watches = () -> {
				try {
					for (final LanTestGame earlier : games) {
						earlier.goesOnBeside();
					}
				}
				catch (final IOException e) {
					throw new IllegalStateException(e);
				}
			};
			game.begin(who.length, player -> {
			});
			game.run(15000);
			assertTrue(seeds.add(game.player(0).setup.seed));
			for (final Player p : game.players) {
				assertEquals(who.length, p.setup.participants.size(), "who plays game " + number);
				assertEquals(0, p.reconnects, "P" + p.number + " of game " + number);
			}
			game.orders = false;
			game.run(3000);
			game.checkSameGame();
			for (final Player p : game.players) {
				assertTrue(p.world().tick() > 300, "P" + p.number + " of game " + number + " at " + p.world().tick());
				assertTrue(p.given.isEmpty(), "P" + p.number + " of game " + number + " waits for " + p.given.keySet());
			}
			// the last one hears nothing for a while and is still in the old game when the next one begins
			final Player last = game.player(who.length - 1);
			if ((number % 2) == 1) {
				last.machine.stop(4000);
			}
			for (final Player p : game.players) {
				p.endsSession();
				game.run(100);
			}
			games.add(game);
		}
		final LanTestGame last = games.get(games.size() - 1);
		// who left while the next host was looked for finds that everybody has
		last.run(15000);
		for (final LanTestGame game : games) {
			for (final Player p : game.players) {
				assertTrue(p.loops.isEmpty(), "P" + p.number + " of " + game.name + " is not closed");
			}
		}
		for (final TestNetwork.Machine device : devices.values()) {
			assertEquals(0, device.listening());
		}
	}
}
