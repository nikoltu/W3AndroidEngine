package net.warsmash.lan.protocol;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import net.warsmash.lan.protocol.LanData.CmdEntry;
import net.warsmash.lan.protocol.LanData.PresenceEntry;
import net.warsmash.lan.protocol.LanData.TurnData;

class TurnDatagramTest {
	private static final byte[] KEY = TurnDatagram.key(new byte[] { 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16 });

	private static byte[] turn(final int n, final int commandBytes) throws LanProtocolException {
		final List<CmdEntry> cmds = new ArrayList<CmdEntry>();
		cmds.add(new CmdEntry(1, n + 1, new byte[commandBytes]));
		final ByteWriter w = new ByteWriter(1000);
		new TurnData(n, 1, cmds, new ArrayList<PresenceEntry>()).write(w);
		return w.toByteArray();
	}

	private static byte[] up() {
		final TurnDatagram.Up u = new TurnDatagram.Up();
		u.participant = 3;
		u.run = -7;
		u.number = 12;
		u.heard = 11;
		u.have = 40;
		u.done = -1;
		return TurnDatagram.up(u, KEY, Arrays.asList(new LanMessages.Cmd(5, new byte[] { 1, 2 }),
				new LanMessages.Cmd(6, new byte[] { 3 })));
	}

	@Test
	void whatIsWrittenIsRead() throws LanProtocolException {
		final byte[] sent = up();
		final TurnDatagram.Up u = TurnDatagram.readUp(sent, sent.length);
		assertEquals("3 -7 12 11 40 -1", u.participant + " " + u.run + " " + u.number + " " + u.heard + " " + u.have + " "
				+ u.done);
		assertEquals(2, u.commands.size());
		assertEquals(6, u.commands.get(1).seq);
		assertArrayEquals(new byte[] { 1, 2 }, u.commands.get(0).bytes);
		assertTrue(u.from(KEY));
		assertFalse(u.from(TurnDatagram.key(new byte[16])));

		final byte[] down = TurnDatagram.down(true, 9, 6, KEY, Arrays.asList(turn(41, 10), turn(42, 20)));
		final TurnDatagram.Down d = TurnDatagram.readDown(down, down.length, KEY);
		assertEquals(9, d.number);
		assertEquals(6, d.lastSeq);
		assertEquals(42, d.turns.get(1).n);
		assertEquals(20, d.turns.get(1).cmds.get(0).bytes.length);
		assertNull(TurnDatagram.readDown(down, down.length, TurnDatagram.key(new byte[16])), "another player's");
		assertNull(TurnDatagram.readUp(down, down.length));
		assertNull(TurnDatagram.readDown(sent, sent.length, KEY));
	}

	@Test
	void aDatagramHoldsTheFirstThatFit() throws LanProtocolException {
		final List<byte[]> turns = new ArrayList<byte[]>();
		for (int n = 0; n < 60; n++) {
			turns.add(turn(n, 100));
		}
		final byte[] down = TurnDatagram.down(true, 1, 0, KEY, turns);
		assertTrue(down.length <= TurnDatagram.MAX_BYTES, down.length + " bytes");
		final TurnDatagram.Down d = TurnDatagram.readDown(down, down.length, KEY);
		assertTrue(d.turns.size() > 5, d.turns.size() + " turns");
		for (int n = 0; n < d.turns.size(); n++) {
			assertEquals(n, d.turns.get(n).n);
		}
		final List<LanMessages.Cmd> commands = new ArrayList<LanMessages.Cmd>();
		for (int n = 0; n < 300; n++) {
			commands.add(new LanMessages.Cmd(n, new byte[(n % 7) * 40]));
		}
		final byte[] up = TurnDatagram.up(new TurnDatagram.Up(), KEY, commands);
		assertTrue(up.length <= TurnDatagram.MAX_BYTES, up.length + " bytes");
		assertNotNull(TurnDatagram.readUp(up, up.length));
	}

	@Test
	void garbageIsNoDatagram() throws LanProtocolException {
		final Random random = new Random(5);
		for (final byte[] good : new byte[][] { up(), TurnDatagram.down(true, 9, 6, KEY, Arrays.asList(turn(41, 10))) }) {
			for (int length = 0; length < good.length; length++) {
				assertNull(TurnDatagram.readUp(good, length));
				assertNull(TurnDatagram.readDown(good, length, KEY));
			}
			for (int i = 0; i < 20000; i++) {
				final byte[] bad = good.clone();
				for (int k = random.nextInt(4); k >= 0; k--) {
					bad[random.nextInt(bad.length)] = (byte) random.nextInt();
				}
				TurnDatagram.readUp(bad, bad.length);
				TurnDatagram.readDown(bad, bad.length, KEY);
			}
		}
	}

	@Test
	void aDatagramDamagedAnywhereIsNone() throws LanProtocolException {
		final byte[] up = up();
		final byte[] down = TurnDatagram.down(true, 9, 6, KEY, Arrays.asList(turn(41, 10), turn(42, 20)));
		for (final byte[] good : new byte[][] { up, down }) {
			for (int bit = 0; bit < good.length * 8; bit++) {
				final byte[] bad = good.clone();
				bad[bit / 8] ^= (byte) (1 << (bit % 8));
				assertNull(TurnDatagram.readUp(bad, bad.length), "bit " + bit);
				assertNull(TurnDatagram.readDown(bad, bad.length, KEY), "bit " + bit);
			}
		}
	}

	@Test
	void datagramsWithoutAChecksumAreReadAsSuch() throws LanProtocolException {
		final TurnDatagram.Up u = new TurnDatagram.Up();
		u.sealed = false;
		final byte[] up = TurnDatagram.up(u, KEY, new ArrayList<LanMessages.Cmd>());
		assertEquals(1, up[4]);
		assertFalse(TurnDatagram.readUp(up, up.length).sealed);
		final byte[] down = TurnDatagram.down(false, 9, 6, KEY, Arrays.asList(turn(41, 10)));
		assertEquals(2, down[4]);
		assertFalse(TurnDatagram.readDown(down, down.length, KEY).sealed);
	}

	@Test
	void aPortWithoutRoomAboveItHasNone() {
		assertEquals(6212, TurnDatagram.port(6112));
		assertEquals(0, TurnDatagram.port(65500));
		assertEquals(0, TurnDatagram.port(0));
	}
}
