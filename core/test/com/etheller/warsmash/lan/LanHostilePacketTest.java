package com.etheller.warsmash.lan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import com.etheller.warsmash.lan.LanTestGame.Player;

import net.warsmash.lan.protocol.LanCodec;
import net.warsmash.lan.protocol.LanData;
import net.warsmash.lan.protocol.LanData.SlotInfo;
import net.warsmash.lan.protocol.LanMessage;
import net.warsmash.lan.protocol.LanMessages;
import net.warsmash.lan.protocol.LanProtocol;
import net.warsmash.lan.protocol.LanProtocolException;
import net.warsmash.lan.protocol.LanTimings;
import net.warsmash.lan.protocol.TurnDatagram;
import net.warsmash.lan.transport.LanConnection;
import net.warsmash.lan.transport.LanDatagrams;
import net.warsmash.lan.transport.LanLoop;

/**
 * What is damaged, cut, doubled, old, lies about its length or comes from somebody who has nothing to do with the game:
 * no game or lobby ends by it, and the players see nothing of it.
 */
class LanHostilePacketTest {
	private static final int SEEDS = Integer.getInteger("lan.hostile.seeds", 3);

	/** A program that can speak to the host as it likes. */
	private static final class Foe implements LanConnection.Listener {
		final LanTestGame game;
		final LanLoop loop;
		final Random random;
		LanConnection conn;
		boolean welcomed;
		boolean plays;
		int links;

		Foe(final LanTestGame game, final TestNetwork.Machine machine, final Random random) throws IOException {
			this.game = game;
			this.random = random;
			this.loop = new LanLoop("foe", new LanTimings(), machine.provider, game.net::now);
			this.loop.setNetwork(machine.network);
			// the game's loops are turned together
			game.player(1).loops.add(this.loop);
		}

		void connect(final LanMessage greeting) {
			connect(this.game.address, greeting);
		}

		void connect(final InetSocketAddress door, final LanMessage greeting) {
			this.loop.connect(door, 2000, new LanLoop.ConnectCallback() {
				@Override
				public void onConnected(final LanConnection c) {
					c.setListener(Foe.this);
					Foe.this.conn = c;
					Foe.this.links++;
					if (greeting != null) {
						c.send(greeting);
					}
				}

				@Override
				public void onFailed(final IOException error) {
				}
			});
		}

		@Override
		public void onMessage(final LanConnection c, final LanMessage m) {
			if (m instanceof LanMessages.Welcome) {
				this.welcomed = true;
				c.send(new LanMessages.Ready(true));
			}
			else if (m instanceof LanMessages.Start) {
				c.send(new LanMessages.Loaded());
			}
			else if (m instanceof LanMessages.Turn) {
				this.plays = true;
				c.send(new LanMessages.TurnDone(((LanMessages.Turn) m).turn.n));
			}
		}

		@Override
		public void onClosed(final LanConnection c, final String reason) {
			if (c == this.conn) {
				this.conn = null;
			}
		}
	}

	private static LanMessages.Hello hello(final int role) {
		final LanMessages.Hello h = new LanMessages.Hello();
		h.playerName = "Foe";
		h.wantedRole = role;
		return h;
	}

	private static int number(final Random r) {
		final int[] often = { 0, 1, -1, 5, 127, 128, 200, 253, 254, 255, 256, 1000, 65535, Integer.MAX_VALUE, Integer.MIN_VALUE };
		return r.nextInt(3) == 0 ? r.nextInt() : often[r.nextInt(often.length)];
	}

	private static byte[] bytes(final Random r, final int most) {
		final byte[] b = new byte[r.nextInt(most + 1)];
		r.nextBytes(b);
		return b;
	}

	/** A frame that says what it likes in the form the host expects, or null when it cannot be written. */
	private static byte[] word(final Random r) {
		final LanMessage m;
		final int small = r.nextInt(256);
		switch (r.nextInt(24)) {
		case 0:
			m = new LanMessages.SlotRequest(r.nextInt(8), small, r.nextInt(256), r.nextInt(256), r.nextInt(256));
			break;
		case 1:
			m = new LanMessages.SlotRequest(small, r.nextInt(5), r.nextInt(8), r.nextInt(24), 100);
			break;
		case 2:
			m = new LanMessages.Ready(r.nextBoolean());
			break;
		case 3:
			m = new LanMessages.Chat(r.nextInt(4), number(r), "x" + r.nextInt());
			break;
		case 4:
			m = new LanMessages.PlayerState(small, r.nextInt(2));
			break;
		case 5:
			m = new LanMessages.MapRequest(number(r), r.nextInt(2));
			break;
		case 6:
			m = new LanMessages.MapStatus(r.nextInt(4), r.nextInt(101));
			break;
		case 7:
			m = new LanMessages.LoadProgress(small, r.nextInt(101));
			break;
		case 8:
			m = new LanMessages.Loaded();
			break;
		case 9:
		case 10:
			m = new LanMessages.Cmd(number(r), bytes(r, 60));
			break;
		case 11:
			m = new LanMessages.TurnDone(number(r));
			break;
		case 12:
			m = new LanMessages.Checksum(number(r), r.nextInt(), new int[r.nextInt(5)]);
			break;
		case 13:
			m = new LanMessages.CaughtUp(number(r), r.nextInt());
			break;
		case 14:
			m = new LanMessages.Resync(r.nextInt(4), number(r));
			break;
		case 15:
			m = new LanMessages.AppState(r.nextInt(5));
			break;
		case 16:
			m = new LanMessages.Vote(r.nextInt(3));
			break;
		case 17:
			m = new LanMessages.HostSlot(r.nextInt(8), r.nextInt(5), r.nextInt(3));
			break;
		case 18:
			m = new LanMessages.HostSetup(r.nextInt(8), small, small, small, 100);
			break;
		case 19:
			m = new LanMessages.HostOptions(new LanData.Options());
			break;
		case 20:
			m = new LanMessages.Presence(r.nextInt(6), r.nextInt(4));
			break;
		case 21:
			m = new LanMessages.HostChanged(r.nextInt(6), number(r));
			break;
		case 22:
			m = new LanMessages.MigrateHello(r.nextInt(6), new byte[LanProtocol.TOKEN_BYTES], number(r),
					new ArrayList<>(), small);
			break;
		default:
			m = hello(r.nextInt(3));
			break;
		}
		try {
			return LanCodec.encodeFrame(m);
		}
		catch (final LanProtocolException | RuntimeException e) {
			return null;
		}
	}

	/** Good, damaged, cut, mad or with a length that lies. */
	private static byte[] spoiled(final Random r) {
		final byte[] frame = word(r);
		if ((frame == null) || (r.nextInt(8) == 0)) {
			return bytes(r, 300);
		}
		switch (r.nextInt(6)) {
		case 0:
			frame[r.nextInt(frame.length)] ^= (byte) (1 + r.nextInt(255));
			return frame;
		case 1:
			return java.util.Arrays.copyOf(frame, r.nextInt(frame.length));
		case 2:
			frame[1 + r.nextInt(4)] = (byte) r.nextInt(256);
			return frame;
		default:
			return frame;
		}
	}

	private static void wellPlayed(final LanTestGame game, final List<Player> players) {
		final int tick = players.stream().mapToInt(p -> p.world().tick()).min().getAsInt();
		for (final Player p : players) {
			assertNull(p.end, "P" + p.number);
			assertEquals(0, p.desyncs, "P" + p.number);
			assertEquals(0, p.restarts, "P" + p.number);
			assertNull(p.wrongOrder, "P" + p.number);
			assertEquals(players.get(0).world().states().subList(0, tick), p.world().states().subList(0, tick),
					"the game of P" + p.number);
		}
	}

	@Test
	@Timeout(300)
	void aStrangerAtTheirDoorsIsNotNoticedByThePlayers() throws Exception {
		for (int seed = 1; seed <= SEEDS; seed++) {
			final Random random = new Random(seed);
			final LanTestGame game = new LanTestGame(seed).begin(4, p -> p.machine.radio(p.number == 0 ? 0 : 3, 5, 0));
			game.run(3000);
			final Foe foe = new Foe(game, game.net.machine(), random);
			final LanDatagrams beside = LanDatagrams.connect(foe.loop, new InetSocketAddress(game.player(0).machine.address,
					TurnDatagram.port(game.host.port())), (data, length, from) -> {
					});
			game.beginMeasuring();
			for (int i = 0; i < 1500; i++) {
				if (foe.conn == null) {
					final Player guest = game.player(1 + random.nextInt(3));
					foe.connect(random.nextInt(4) != 0 ? game.address
							: new InetSocketAddress(guest.machine.address, guest.client.standbyPort()),
							random.nextInt(3) == 0 ? hello(random.nextInt(3)) : null);
					game.run(10);
				}
				if (foe.conn != null) {
					foe.conn.sendFrame(spoiled(random));
				}
				beside.send(bytes(random, 1200), null);
				game.run(random.nextInt(20));
			}
			assertTrue(foe.links > 20, "links " + foe.links);
			assertEquals(0, game.felt(p -> true).stands, "the players wait");
			assertEquals(0, game.players.stream().mapToInt(p -> p.reconnects).sum());
			wellPlayed(game, game.players);
		}
	}

	@Test
	@Timeout(300)
	void whateverAPlayersProgramSaysTheOthersPlayOn() throws Exception {
		int played = 0;
		for (int seed = 1; seed <= (10 * SEEDS); seed++) {
			final Random random = new Random(seed * 31L);
			final LanTestGame game = new LanTestGame(seed);
			game.lobby(3, p -> p.machine.radio(p.number == 0 ? 0 : 3, 5, 0));
			final Foe foe = new Foe(game, game.net.machine(), random);
			foe.connect(hello(LanProtocol.ROLE_PLAYER));
			game.until("the foe in the lobby", 5000, () -> foe.welcomed);
			game.start();
			game.run(3000);
			assertTrue(foe.plays);
			for (int i = 0; i < 200; i++) {
				if (foe.conn != null) {
					foe.conn.sendFrame(spoiled(random));
					played++;
				}
				game.run(random.nextInt(60));
			}
			if (foe.conn != null) {
				foe.conn.close("enough");
			}
			// as long as anybody who is gone is waited for
			game.run(game.timings.absentAfterMs + 5000);
			final int tick = game.player(0).world().tick();
			game.run(5000);
			assertTrue((game.player(0).world().tick() - tick) > 90, "seed " + seed + ": the game stands");
			wellPlayed(game, game.players);
		}
		assertTrue(played > (10 * SEEDS), "said " + played);
	}

	@Test
	@Timeout(300)
	void whateverAGuestsProgramSaysTheLobbyIsOneTheGameCanStartWith() throws Exception {
		for (int seed = 1; seed <= (20 * SEEDS); seed++) {
			final Random random = new Random(seed * 77L);
			final LanTestGame game = new LanTestGame(seed);
			game.seats = 6;
			game.observers = LanProtocol.OBSERVERS_REFEREES;
			game.lobby(3, p -> p.machine.radio(p.number == 0 ? 0 : 3, 5, 0));
			final Foe foe = new Foe(game, game.net.machine(), random);
			for (int i = 0; i < 200; i++) {
				if (foe.conn == null) {
					foe.connect(hello(random.nextInt(3)));
					game.run(20);
				}
				if (foe.conn != null) {
					final byte[] frame = random.nextInt(10) == 0 ? spoiled(random) : word(random);
					if (frame != null) {
						foe.conn.sendFrame(frame);
					}
				}
				game.run(random.nextInt(20));
				for (final SlotInfo s : game.player(0).lobby.slots) {
					assertTrue(s.color < LanProtocol.MAX_SLOTS, "seed " + seed + ": color " + s.color);
					assertTrue(s.race <= 4, "seed " + seed + ": race " + s.race);
					assertTrue((s.handicap >= 50) && (s.handicap <= 100) && (s.team < 6));
				}
			}
			if (foe.conn != null) {
				foe.conn.close("enough");
			}
			game.run(1000);
			for (final Player p : game.players) {
				assertNull(p.end);
				assertEquals(3, p.lobby.slots.stream().filter(s -> s.kind == LanProtocol.SLOT_HUMAN).count());
			}
			game.start();
			game.run(2000);
			wellPlayed(game, game.players);
		}
	}

	/** Datagrams with a checksum are nothing to a build from before them. */
	@Test
	@Timeout(120)
	void aHostThatKnowsNoChecksumIsAskedWithoutOne() throws Exception {
		final LanTestGame game = new LanTestGame(3).lobby(3, p -> p.machine.radio(p.number == 0 ? 0 : 3, 5, 0));
		final int[] kinds = new int[5];
		for (final Player p : game.players) {
			p.machine.spoils = data -> {
				if (data[4] >= 3) {
					return new byte[1];
				}
				kinds[data[4]]++;
				return data;
			};
		}
		game.start();
		game.run(20000);
		assertTrue(kinds[1] > 100 && kinds[2] > 100, kinds[1] + " to and " + kinds[2] + " from the host");
		wellPlayed(game, game.players);
	}

	@Test
	@Timeout(300)
	void datagramsThatAreCutDoubledOldOrDamagedAreMadeUpFor() throws Exception {
		for (int seed = 1; seed <= SEEDS; seed++) {
			final Random random = new Random(seed * 13L);
			final LanTestGame game = new LanTestGame(seed).begin(4, p -> p.machine.radio(p.number == 0 ? 0 : 3, 5, 0));
			game.run(3000);
			for (final Player p : game.players) {
				p.machine.doubled = 0.1;
				p.machine.overtaken = 0.1;
				final List<byte[]> before = new ArrayList<byte[]>();
				p.machine.spoils = data -> {
					before.add(data);
					switch (random.nextInt(12)) {
					case 0:
						return java.util.Arrays.copyOf(data, random.nextInt(data.length));
					case 1:
						final byte[] longer = java.util.Arrays.copyOf(data, data.length + 1 + random.nextInt(50));
						return longer;
					case 2:
						final byte[] other = data.clone();
						other[random.nextInt(13)] ^= (byte) (1 + random.nextInt(255));
						return other;
					case 4:
						final byte[] anywhere = data.clone();
						anywhere[random.nextInt(data.length)] ^= (byte) (1 + random.nextInt(255));
						return anywhere;
					case 3:
						return before.get(random.nextInt(before.size()));
					default:
						return data;
					}
				};
			}
			game.beginMeasuring();
			game.run(60000);
			assertEquals(0, game.players.stream().mapToInt(p -> p.reconnects).sum());
			assertTrue(game.felt(p -> true).longest < 400, "stands " + game.felt(p -> true));
			wellPlayed(game, game.players);
		}
	}
}
