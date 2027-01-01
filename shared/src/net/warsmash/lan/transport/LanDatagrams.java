package net.warsmash.lan.transport;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.StandardSocketOptions;
import java.nio.ByteBuffer;
import java.nio.channels.DatagramChannel;
import java.nio.channels.SelectionKey;
import java.util.HashMap;
import java.util.Map;

/** A datagram socket on the loop thread. What cannot be sent is lost, like what the network loses. */
public final class LanDatagrams implements LanLoop.Handler {
	/** Called on the loop thread. */
	public interface Listener {
		/** The array is used again for the next one. */
		void onDatagram(byte[] data, int length, InetSocketAddress from);
	}

	private static final int MOST_AT_ONCE = 64;
	private final LanLoop loop;
	private final int port;
	private final InetSocketAddress peer;
	private final Listener listener;
	private final byte[] data = new byte[2048];
	/** Null when it could not be opened again on a changed network, until the next change. */
	private DatagramChannel channel;
	/** On a machine with several networks, those to each of the others, from the same port; else null. */
	private Map<InetAddress, DatagramChannel> ways;
	private int boundRevision;
	private boolean closed;

	private LanDatagrams(final LanLoop loop, final int port, final InetSocketAddress peer, final Listener listener)
			throws IOException {
		this.loop = loop;
		this.port = port;
		this.peer = peer;
		this.listener = listener;
		open();
	}

	private void open() throws IOException {
		final LanNetwork network = this.loop.network();
		// read first: a change meanwhile is then seen as a change by the next datagram
		this.boundRevision = network == null ? 0 : network.networkRevision();
		this.ways = this.peer == null && network != null && network.hasSeveralWays()
				? new HashMap<InetAddress, DatagramChannel>() : null;
		this.channel = open(this.peer == null ? null : this.peer.getAddress());
	}

	private DatagramChannel open(final InetAddress to) throws IOException {
		final LanNetwork network = this.loop.network();
		final DatagramChannel ch = this.loop.selectors().openDatagramChannel();
		try {
			ch.configureBlocking(false);
			if (network != null) {
				network.bind(ch, to);
			}
			if (this.peer != null) {
				ch.connect(this.peer);
			}
			else {
				if (this.ways != null) {
					ch.setOption(StandardSocketOptions.SO_REUSEADDR, Boolean.TRUE);
				}
				ch.bind(new InetSocketAddress(this.port));
			}
			ch.register(this.loop.selector(), SelectionKey.OP_READ, this);
		}
		catch (final IOException e) {
			ch.close();
			throw e;
		}
		return ch;
	}

	private DatagramChannel wayTo(final InetAddress to) {
		if (this.ways == null) {
			return this.channel;
		}
		DatagramChannel way = this.ways.get(to);
		if (way == null) {
			try {
				way = open(to);
			}
			catch (final IOException e) {
				LanLog.warn("no way of its own to a player", e);
				way = this.channel;
			}
			this.ways.put(to, way);
		}
		return way;
	}

	/** A socket others send to keeps the network it was opened on; the one with a peer ends with the link to it. */
	private void followTheNetwork() {
		final LanNetwork network = this.loop.network();
		if (this.peer != null || network == null || this.boundRevision == network.networkRevision()) {
			return;
		}
		closeChannel();
		try {
			open();
		}
		catch (final IOException e) {
			LanLog.warn("cannot reopen the datagram socket", e);
		}
	}

	/** A socket others send to. Loop thread. */
	public static LanDatagrams listen(final LanLoop loop, final int port, final Listener listener) throws IOException {
		return new LanDatagrams(loop, port, null, listener);
	}

	/** A socket that hears only that address and sends only there. Loop thread. */
	public static LanDatagrams connect(final LanLoop loop, final InetSocketAddress peer, final Listener listener)
			throws IOException {
		return new LanDatagrams(loop, 0, peer, listener);
	}

	public void send(final byte[] datagram, final InetSocketAddress to) {
		if (this.closed) {
			return;
		}
		followTheNetwork();
		if (this.channel == null) {
			return;
		}
		try {
			if (this.peer != null) {
				this.channel.write(ByteBuffer.wrap(datagram));
			}
			else {
				wayTo(to.getAddress()).send(ByteBuffer.wrap(datagram), to);
			}
		}
		catch (final IOException e) {
			// no way there now, or nobody listens there: the TCP link carries the game
		}
	}

	@Override
	public void onKey(final SelectionKey key) {
		final DatagramChannel heard = (DatagramChannel) key.channel();
		for (int i = 0; (i < MOST_AT_ONCE) && heard.isOpen(); i++) {
			final ByteBuffer b = ByteBuffer.wrap(this.data);
			final InetSocketAddress from;
			try {
				from = (InetSocketAddress) heard.receive(b);
			}
			catch (final IOException e) {
				// the answer to a datagram sent: nobody listens there
				return;
			}
			if (from == null) {
				return;
			}
			this.listener.onDatagram(this.data, b.position(), from);
		}
	}

	public void close() {
		this.closed = true;
		closeChannel();
	}

	private void closeChannel() {
		if (this.channel != null) {
			close(this.channel);
			this.channel = null;
		}
		if (this.ways != null) {
			this.ways.values().forEach(LanDatagrams::close);
			this.ways = null;
		}
	}

	private static void close(final DatagramChannel channel) {
		try {
			channel.close();
		}
		catch (final IOException e) {
			LanLog.warn("closing datagram socket", e);
		}
	}
}
