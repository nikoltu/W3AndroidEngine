package net.warsmash.lan.protocol;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.CRC32;

import net.warsmash.lan.protocol.LanData.TurnData;

/**
 * The turns and orders of a running game as datagrams beside the TCP link. What the other side has not said it has is
 * in every datagram, so a lost one is made good by the next, where TCP keeps everything behind a lost packet back
 * until a timer has run out. The link stays the one that decides: whoever has no datagrams coming plays over it alone,
 * as do builds that know nothing of them, which are never sent any since a host only answers.
 * <p>
 * Datagram: i32 magic, u8 kind, 8 bytes that only the two ends of the link know, body; the sealed kinds end with the
 * CRC-32 of all before it, since the network's own 16 bits let one of many damaged datagrams through. A build that
 * does not know these drops them, and is asked and answered in the kinds it knows.
 */
public final class TurnDatagram {
	private static final int MAGIC = 0x57335431;
	private static final int UP = 1;
	private static final int DOWN = 2;
	private static final int SEALED_UP = 3;
	private static final int SEALED_DOWN = 4;
	private static final int SEAL_BYTES = 4;
	private static final int KEY_BYTES = 8;
	/** The host's datagram port is this far above the TCP port the game is reached at. */
	public static final int PORT_OFFSET = 100;
	/** What passes every network in one piece. */
	public static final int MAX_BYTES = 1200;
	private static final int DOWN_HEAD = 4 + 1 + KEY_BYTES + 4 + 4 + 1 + SEAL_BYTES;
	private static final int UP_HEAD = 4 + 1 + 1 + KEY_BYTES + (5 * 4) + 1 + SEAL_BYTES;
	/** The most bytes of a turn that goes this way. */
	public static final int MAX_TURN_BYTES = MAX_BYTES - DOWN_HEAD;
	private static final int MAX_COUNT = 255;

	/** From a player to the host. */
	public static final class Up {
		public int participant;
		public boolean sealed = true;
		byte[] key;
		/** Another number for every link, and the datagram's own on it. */
		public int run;
		public int number;
		/** The newest datagram of the host that came. */
		public int heard;
		/** The last turn held without a gap, and the last one played. */
		public int have;
		public int done;
		public final List<LanMessages.Cmd> commands = new ArrayList<LanMessages.Cmd>();

		public boolean from(final byte[] key) {
			return MessageDigest.isEqual(this.key, key);
		}
	}

	/** From the host to a player. */
	public static final class Down {
		public boolean sealed;
		public int number;
		/** The last of the player's orders the host has taken. */
		public int lastSeq;
		public final List<TurnData> turns = new ArrayList<TurnData>();
	}

	private TurnDatagram() {
	}

	/** The datagram port that belongs to a game's TCP port, 0 for none. */
	public static int port(final int tcpPort) {
		return (tcpPort <= 0) || (tcpPort > (65535 - PORT_OFFSET)) ? 0 : tcpPort + PORT_OFFSET;
	}

	/** What marks a player's datagrams: made from the token only the player and the host have. */
	public static byte[] key(final byte[] token) {
		try {
			final MessageDigest sha = MessageDigest.getInstance("SHA-256");
			sha.update(token);
			sha.update("turns".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
			return java.util.Arrays.copyOf(sha.digest(), KEY_BYTES);
		}
		catch (final NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	/** How many of the commands fit, from the first on. */
	public static int fitting(final List<LanMessages.Cmd> commands) {
		int count = 0;
		for (int size = UP_HEAD; (count < commands.size()) && (count < MAX_COUNT); count++) {
			size += 6 + commands.get(count).bytes.length;
			if (size > MAX_BYTES) {
				break;
			}
		}
		return count;
	}

	/** As many of the commands as fit are taken, from the first on. */
	public static byte[] up(final Up u, final byte[] key, final List<LanMessages.Cmd> commands) {
		final List<LanMessages.Cmd> taken = commands.subList(0, fitting(commands));
		try {
			final ByteWriter w = new ByteWriter(MAX_BYTES);
			w.i32(MAGIC).u8(u.sealed ? SEALED_UP : UP).u8(u.participant).raw(key, 0, KEY_BYTES).i32(u.run).i32(u.number).i32(u.heard).i32(u.have).i32(u.done)
					.u8(taken.size());
			for (final LanMessages.Cmd c : taken) {
				w.i32(c.seq).bytes(c.bytes);
			}
			return u.sealed ? seal(w) : w.toByteArray();
		}
		catch (final LanProtocolException e) {
			throw new IllegalStateException(e);
		}
	}

	/** As many of the turns, encoded and in order, as fit are taken, from the first on. */
	public static byte[] down(final boolean sealed, final int number, final int lastSeq, final byte[] key,
			final List<byte[]> turns) {
		int count = 0;
		for (int size = DOWN_HEAD; (count < turns.size()) && (count < MAX_COUNT); count++) {
			size += turns.get(count).length;
			if (size > MAX_BYTES) {
				break;
			}
		}
		try {
			final ByteWriter w = new ByteWriter(MAX_BYTES);
			w.i32(MAGIC).u8(sealed ? SEALED_DOWN : DOWN).raw(key, 0, KEY_BYTES).i32(number).i32(lastSeq).u8(count);
			for (int i = 0; i < count; i++) {
				w.raw(turns.get(i), 0, turns.get(i).length);
			}
			return sealed ? seal(w) : w.toByteArray();
		}
		catch (final LanProtocolException e) {
			throw new IllegalStateException(e);
		}
	}

	private static byte[] seal(final ByteWriter w) throws LanProtocolException {
		final byte[] body = w.toByteArray();
		return w.i32(sum(body, body.length)).toByteArray();
	}

	private static int sum(final byte[] data, final int length) {
		final CRC32 crc = new CRC32();
		crc.update(data, 0, length);
		return (int) crc.getValue();
	}

	/** Of a datagram of the kind {@code sealed}, where its body ends; -1 for a damaged one. */
	private static int bodyEnd(final byte[] data, final int length, final int sealed) throws LanProtocolException {
		if (length <= (4 + SEAL_BYTES) || data[4] != sealed) {
			return length;
		}
		final int end = length - SEAL_BYTES;
		return new ByteReader(data, end, SEAL_BYTES).i32() == sum(data, end) ? end : -1;
	}

	private static byte[] readKey(final ByteReader r) throws LanProtocolException {
		final byte[] key = new byte[KEY_BYTES];
		for (int i = 0; i < key.length; i++) {
			key[i] = (byte) r.u8();
		}
		return key;
	}

	/** Null for anything else than a player's datagram. */
	public static Up readUp(final byte[] data, final int length) {
		try {
			final int end = bodyEnd(data, length, SEALED_UP);
			if (end < 0) {
				return null;
			}
			final ByteReader r = new ByteReader(data, 0, end);
			if ((r.i32() != MAGIC) || (r.u8() != (end < length ? SEALED_UP : UP))) {
				return null;
			}
			final Up u = new Up();
			u.sealed = end < length;
			u.participant = r.u8();
			u.key = readKey(r);
			u.run = r.i32();
			u.number = r.i32();
			u.heard = r.i32();
			u.have = r.i32(-1, Integer.MAX_VALUE);
			u.done = r.i32(-1, Integer.MAX_VALUE);
			for (int n = r.u8(); n > 0; n--) {
				u.commands.add(new LanMessages.Cmd(r.i32(0, Integer.MAX_VALUE), r.bytes(LanProtocol.MAX_COMMAND_BYTES)));
			}
			r.expectEnd();
			return u;
		}
		catch (final LanProtocolException e) {
			return null;
		}
	}

	/** Null for anything else than the host's datagram to the player with that key. */
	public static Down readDown(final byte[] data, final int length, final byte[] key) {
		try {
			final int end = bodyEnd(data, length, SEALED_DOWN);
			if (end < 0) {
				return null;
			}
			final ByteReader r = new ByteReader(data, 0, end);
			if ((r.i32() != MAGIC) || (r.u8() != (end < length ? SEALED_DOWN : DOWN)) || !MessageDigest.isEqual(readKey(r), key)) {
				return null;
			}
			final Down d = new Down();
			d.sealed = end < length;
			d.number = r.i32();
			d.lastSeq = r.i32();
			for (int n = r.u8(); n > 0; n--) {
				d.turns.add(TurnData.read(r));
			}
			r.expectEnd();
			return d;
		}
		catch (final LanProtocolException e) {
			return null;
		}
	}
}
