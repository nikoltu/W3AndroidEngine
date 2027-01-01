package net.warsmash.lan;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.BindException;
import java.net.ConnectException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.DatagramSocketImpl;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.PortUnreachableException;
import java.net.ProtocolFamily;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketAddress;
import java.net.SocketException;
import java.net.SocketImpl;
import java.net.SocketOption;
import java.net.SocketTimeoutException;
import java.net.StandardSocketOptions;
import java.nio.ByteBuffer;
import java.nio.channels.AlreadyConnectedException;
import java.nio.channels.ClosedChannelException;
import java.nio.channels.ClosedSelectorException;
import java.nio.channels.DatagramChannel;
import java.nio.channels.MembershipKey;
import java.nio.channels.NotYetConnectedException;
import java.nio.channels.Pipe;
import java.nio.channels.SelectableChannel;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.channels.spi.AbstractSelectableChannel;
import java.nio.channels.spi.AbstractSelectionKey;
import java.nio.channels.spi.AbstractSelector;
import java.nio.channels.spi.SelectorProvider;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;

/**
 * The sockets of one machine that talks to itself, in memory: what is sent is there at once, and who calls a port where
 * nobody listens is refused at once, on every system. So a {@link HandClock} knows of all that is on its way, which it
 * cannot of the machine's own sockets. An address of another machine never answers.
 * <p>
 * All of it is guarded by the clock's lock. The channels may block, which takes the clock's time.
 */
public final class HandNetwork extends SelectorProvider {
	/** What one end of a link takes before it is read. */
	private static final int ROOM = 256 * 1024;
	private static final int DATAGRAMS = 500;
	private static final int FIRST_PORT = 20000;

	private final HandClock clock;
	private int nextPort = FIRST_PORT;
	private final List<Door> doors = new ArrayList<Door>();
	private final List<Datagrams> datagrams = new ArrayList<Datagrams>();
	private final Map<InetAddress, Boolean> local = new HashMap<InetAddress, Boolean>();

	HandNetwork(final HandClock clock) {
		this.clock = clock;
	}

	private boolean isLocal(final InetAddress address) {
		return address.isLoopbackAddress() || address.isAnyLocalAddress() || this.local.computeIfAbsent(address, a -> {
			try {
				return NetworkInterface.getByInetAddress(a) != null;
			}
			catch (final SocketException e) {
				throw new IllegalStateException(e);
			}
		});
	}

	/** What a socket of any address says its address is to that one. */
	private static InetSocketAddress seenBy(final InetSocketAddress own, final InetAddress other) {
		return !own.getAddress().isAnyLocalAddress() ? own
				: new InetSocketAddress(other.isLoopbackAddress() || other.isAnyLocalAddress()
						? InetAddress.getLoopbackAddress() : other, own.getPort());
	}

	private int freePort() {
		return this.nextPort++;
	}

	private InetSocketAddress placeFor(final SocketAddress wanted) {
		final InetSocketAddress address = wanted == null ? new InetSocketAddress(0) : (InetSocketAddress) wanted;
		return address.getPort() != 0 ? address : new InetSocketAddress(address.getAddress(), freePort());
	}

	private static boolean overlap(final InetSocketAddress a, final InetSocketAddress b) {
		return (a.getPort() == b.getPort()) && (a.getAddress().isAnyLocalAddress()
				|| b.getAddress().isAnyLocalAddress() || a.getAddress().equals(b.getAddress()));
	}

	private static boolean isAt(final InetSocketAddress bound, final InetSocketAddress asked) {
		return (bound.getPort() == asked.getPort())
				&& (bound.getAddress().isAnyLocalAddress() || bound.getAddress().equals(asked.getAddress()));
	}

	private Door doorAt(final InetSocketAddress address) {
		for (final Door d : this.doors) {
			if (isAt(d.local, address)) {
				return d;
			}
		}
		return null;
	}

	/** Whether somebody takes links at that port. */
	public boolean listens(final int port) {
		synchronized (this.clock) {
			return this.doors.stream().anyMatch(d -> d.local.getPort() == port);
		}
	}

	/** Lets those go on that wait without the clock's time. */
	private void changed() {
		this.clock.notifyAll();
	}

	private boolean await(final BooleanSupplier done, final long ms) {
		return this.clock.await(done, ms);
	}

	// ------------------------------------------------------------------ TCP

	private static final class Options {
		private final Map<SocketOption<?>, Object> values = new HashMap<SocketOption<?>, Object>();

		synchronized void set(final SocketOption<?> name, final Object value) {
			this.values.put(name, value);
		}

		@SuppressWarnings("unchecked")
		synchronized <T> T get(final SocketOption<T> name) {
			final Object value = this.values.get(name);
			return value != null || (name.type() != Boolean.class) ? (T) value : (T) Boolean.FALSE;
		}
	}

	private interface Ready {
		int ready();
	}

	private final class Link extends SocketChannel implements Ready {
		final Options options = new Options();
		InetSocketAddress local;
		InetSocketAddress remote;
		Link peer;
		boolean pending;
		boolean connected;
		boolean refused;
		final ArrayDeque<ByteBuffer> came = new ArrayDeque<ByteBuffer>();
		int waiting;
		/** The other end sends no more. */
		boolean ended;
		boolean reset;
		boolean outputShut;
		boolean closed;

		Link() {
			super(HandNetwork.this);
		}

		@Override
		public int ready() {
			if (!this.connected) {
				return this.pending && this.refused ? SelectionKey.OP_CONNECT : 0;
			}
			if (this.pending) {
				return SelectionKey.OP_CONNECT;
			}
			return (hasNews() ? SelectionKey.OP_READ : 0) | (takes() ? SelectionKey.OP_WRITE : 0);
		}

		private boolean hasNews() {
			return this.closed || (this.waiting > 0) || this.ended || this.reset;
		}

		private boolean takes() {
			return this.closed || this.reset || this.peer.closed || (this.peer.waiting < ROOM);
		}

		private void meets(final Link other) {
			this.peer = other;
			this.connected = true;
		}

		@Override
		public boolean connect(final SocketAddress address) throws IOException {
			synchronized (HandNetwork.this.clock) {
				if (this.closed) {
					throw new ClosedChannelException();
				}
				if (this.connected) {
					throw new AlreadyConnectedException();
				}
				final InetSocketAddress asked = (InetSocketAddress) address;
				this.remote = asked.getAddress().isAnyLocalAddress()
						? new InetSocketAddress(InetAddress.getLoopbackAddress(), asked.getPort()) : asked;
				this.local = seenBy(placeFor(this.local), this.remote.getAddress());
				this.pending = true;
				if (isLocal(this.remote.getAddress())) {
					final Door door = doorAt(this.remote);
					if (door == null) {
						this.refused = true;
					}
					else {
						door.asks(this);
					}
				}
				changed();
			}
			return isBlocking() && finishConnect();
		}

		@Override
		public boolean finishConnect() throws IOException {
			if (isBlocking()) {
				await(() -> this.closed || this.refused || this.connected, 0);
			}
			synchronized (HandNetwork.this.clock) {
				if (this.closed) {
					throw new ClosedChannelException();
				}
				if (this.refused) {
					close();
					throw new ConnectException("Connection refused");
				}
				if (this.connected) {
					this.pending = false;
				}
				return this.connected;
			}
		}

		private void check() throws IOException {
			if (this.closed) {
				throw new ClosedChannelException();
			}
			if (!this.connected || this.pending) {
				throw new NotYetConnectedException();
			}
		}

		@Override
		public int read(final ByteBuffer target) throws IOException {
			if (isBlocking()) {
				await(this::hasNews, 0);
			}
			synchronized (HandNetwork.this.clock) {
				check();
				final int before = target.position();
				while (target.hasRemaining() && !this.came.isEmpty()) {
					final ByteBuffer head = this.came.peek();
					final ByteBuffer part = head.duplicate();
					part.limit(part.position() + Math.min(part.remaining(), target.remaining()));
					head.position(part.limit());
					target.put(part);
					if (!head.hasRemaining()) {
						this.came.poll();
					}
				}
				final int count = target.position() - before;
				this.waiting -= count;
				changed();
				if ((count > 0) || !target.hasRemaining()) {
					return count;
				}
				if (this.reset) {
					throw new SocketException("Connection reset");
				}
				return this.ended ? -1 : 0;
			}
		}

		@Override
		public int write(final ByteBuffer source) throws IOException {
			int written = 0;
			do {
				if (isBlocking()) {
					await(this::takes, 0);
				}
				synchronized (HandNetwork.this.clock) {
					check();
					if (this.outputShut) {
						throw new ClosedChannelException();
					}
					if (this.reset) {
						throw new IOException("Connection reset by peer");
					}
					final int count = this.peer.closed ? source.remaining()
							: Math.min(source.remaining(), Math.max(0, ROOM - this.peer.waiting));
					final byte[] data = new byte[count];
					source.get(data);
					if (this.peer.closed) {
						// nobody is there to read it, which the other end answers
						this.reset |= count > 0;
					}
					else if (count > 0) {
						this.peer.came.add(ByteBuffer.wrap(data));
						this.peer.waiting += count;
					}
					written += count;
					changed();
				}
			}
			while (isBlocking() && source.hasRemaining());
			return written;
		}

		@Override
		public long read(final ByteBuffer[] targets, final int offset, final int length) throws IOException {
			long count = 0;
			for (int i = offset; i < (offset + length); i++) {
				if (targets[i].hasRemaining()) {
					final int n = (count > 0) && !hasMore() ? 0 : read(targets[i]);
					if (n <= 0) {
						return count > 0 ? count : n;
					}
					count += n;
				}
			}
			return count;
		}

		private boolean hasMore() {
			synchronized (HandNetwork.this.clock) {
				return this.waiting > 0;
			}
		}

		@Override
		public long write(final ByteBuffer[] sources, final int offset, final int length) throws IOException {
			long count = 0;
			for (int i = offset; i < (offset + length); i++) {
				count += write(sources[i]);
				if (sources[i].hasRemaining()) {
					break;
				}
			}
			return count;
		}

		@Override
		public SocketChannel shutdownOutput() throws IOException {
			synchronized (HandNetwork.this.clock) {
				check();
				this.outputShut = true;
				this.peer.ended = true;
				changed();
			}
			return this;
		}

		@Override
		public SocketChannel shutdownInput() {
			return this;
		}

		@Override
		protected void implCloseSelectableChannel() {
			synchronized (HandNetwork.this.clock) {
				if (this.closed) {
					return;
				}
				this.closed = true;
				if (this.connected) {
					final Integer linger = this.options.get(StandardSocketOptions.SO_LINGER);
					// who closes with something unread, or without a wait for it, breaks the link
					if ((this.waiting > 0) || ((linger != null) && (linger == 0))) {
						this.peer.reset = true;
					}
					this.peer.ended = true;
				}
				this.came.clear();
				this.waiting = 0;
				changed();
			}
		}

		@Override
		protected void implConfigureBlocking(final boolean block) {
		}

		@Override
		public SocketChannel bind(final SocketAddress address) {
			synchronized (HandNetwork.this.clock) {
				this.local = placeFor(address);
			}
			return this;
		}

		@Override
		public <T> SocketChannel setOption(final SocketOption<T> name, final T value) throws IOException {
			if (!isOpen()) {
				throw new ClosedChannelException();
			}
			this.options.set(name, value);
			return this;
		}

		@Override
		public <T> T getOption(final SocketOption<T> name) {
			return this.options.get(name);
		}

		@Override
		public Set<SocketOption<?>> supportedOptions() {
			return Collections.emptySet();
		}

		@Override
		public boolean isConnected() {
			return this.connected && !this.pending;
		}

		@Override
		public boolean isConnectionPending() {
			return this.pending;
		}

		@Override
		public SocketAddress getRemoteAddress() throws IOException {
			if (!isOpen()) {
				throw new ClosedChannelException();
			}
			return isConnected() ? this.remote : null;
		}

		@Override
		public SocketAddress getLocalAddress() throws IOException {
			if (!isOpen()) {
				throw new ClosedChannelException();
			}
			return this.local;
		}

		@Override
		public Socket socket() {
			try {
				return new LinkSocket(this);
			}
			catch (final SocketException e) {
				throw new IllegalStateException(e);
			}
		}
	}

	private final class Door extends ServerSocketChannel implements Ready {
		final Options options = new Options();
		InetSocketAddress local;
		int most;
		/** Made links nobody has taken yet, and the callers there was no room for. */
		final ArrayDeque<Link> made = new ArrayDeque<Link>();
		final ArrayDeque<Link> callers = new ArrayDeque<Link>();

		Door() {
			super(HandNetwork.this);
		}

		@Override
		public int ready() {
			return this.made.isEmpty() ? 0 : SelectionKey.OP_ACCEPT;
		}

		void asks(final Link caller) {
			this.callers.add(caller);
			answer();
		}

		/** As a machine's queue, which takes one more than it was told. */
		private void answer() {
			while (!this.callers.isEmpty() && (this.made.size() <= this.most)) {
				final Link caller = this.callers.poll();
				if (caller.closed) {
					continue;
				}
				final Link here = new Link();
				here.local = caller.remote;
				here.remote = caller.local;
				here.meets(caller);
				caller.meets(here);
				this.made.add(here);
			}
			changed();
		}

		@Override
		public ServerSocketChannel bind(final SocketAddress address, final int backlog) throws IOException {
			synchronized (HandNetwork.this.clock) {
				if (!isOpen()) {
					throw new ClosedChannelException();
				}
				final InetSocketAddress place = placeFor(address);
				for (final Door d : HandNetwork.this.doors) {
					if (overlap(d.local, place)) {
						throw new BindException("Address already in use");
					}
				}
				this.local = place;
				this.most = backlog > 0 ? backlog : 50;
				HandNetwork.this.doors.add(this);
			}
			return this;
		}

		@Override
		public SocketChannel accept() throws IOException {
			return isBlocking() ? accept(0) : take();
		}

		private Link accept(final long ms) throws IOException {
			if (!await(() -> !isOpen() || !this.made.isEmpty(), ms)) {
				throw new SocketTimeoutException("Accept timed out");
			}
			return take();
		}

		private Link take() throws IOException {
			synchronized (HandNetwork.this.clock) {
				if (!isOpen()) {
					throw new ClosedChannelException();
				}
				final Link link = this.made.poll();
				answer();
				return link;
			}
		}

		@Override
		protected void implCloseSelectableChannel() {
			final List<Link> left;
			synchronized (HandNetwork.this.clock) {
				HandNetwork.this.doors.remove(this);
				for (final Link caller : this.callers) {
					caller.refused = true;
				}
				this.callers.clear();
				left = new ArrayList<Link>(this.made);
				this.made.clear();
				for (final Link link : left) {
					link.peer.reset = true;
				}
				changed();
			}
			for (final Link link : left) {
				quietly(link);
			}
		}

		@Override
		protected void implConfigureBlocking(final boolean block) {
		}

		@Override
		public <T> ServerSocketChannel setOption(final SocketOption<T> name, final T value) {
			this.options.set(name, value);
			return this;
		}

		@Override
		public <T> T getOption(final SocketOption<T> name) {
			return this.options.get(name);
		}

		@Override
		public Set<SocketOption<?>> supportedOptions() {
			return Collections.emptySet();
		}

		@Override
		public SocketAddress getLocalAddress() {
			return this.local;
		}

		@Override
		public ServerSocket socket() {
			try {
				return new DoorSocket(this);
			}
			catch (final IOException e) {
				throw new IllegalStateException(e);
			}
		}
	}

	private static void quietly(final java.io.Closeable c) {
		try {
			c.close();
		}
		catch (final IOException e) {
			throw new IllegalStateException(e);
		}
	}

	// ------------------------------------------------------------------ UDP

	private static final class Datagram {
		final byte[] data;
		final InetSocketAddress from;

		Datagram(final byte[] data, final InetSocketAddress from) {
			this.data = data;
			this.from = from;
		}
	}

	private final class Datagrams extends DatagramChannel implements Ready {
		final Options options = new Options();
		final ArrayDeque<Datagram> came = new ArrayDeque<Datagram>();
		InetSocketAddress local;
		InetSocketAddress remote;
		/** What went to the peer found nobody. */
		boolean refused;

		Datagrams() {
			super(HandNetwork.this);
		}

		@Override
		public int ready() {
			return SelectionKey.OP_WRITE | (hasNews() ? SelectionKey.OP_READ : 0);
		}

		private boolean hasNews() {
			return !isOpen() || !this.came.isEmpty() || this.refused;
		}

		@Override
		public DatagramChannel bind(final SocketAddress address) throws IOException {
			synchronized (HandNetwork.this.clock) {
				if (!isOpen()) {
					throw new ClosedChannelException();
				}
				final InetSocketAddress place = placeFor(address);
				for (final Datagrams d : HandNetwork.this.datagrams) {
					if (overlap(d.local, place) && !(d.options.get(StandardSocketOptions.SO_REUSEADDR)
							&& this.options.get(StandardSocketOptions.SO_REUSEADDR))) {
						throw new BindException("Address already in use");
					}
				}
				this.local = place;
				HandNetwork.this.datagrams.add(this);
			}
			return this;
		}

		@Override
		public DatagramChannel connect(final SocketAddress address) throws IOException {
			synchronized (HandNetwork.this.clock) {
				if (this.local == null) {
					bind(null);
				}
				this.remote = (InetSocketAddress) address;
				this.came.clear();
			}
			return this;
		}

		@Override
		public DatagramChannel disconnect() {
			this.remote = null;
			return this;
		}

		@Override
		public int send(final ByteBuffer source, final SocketAddress target) throws IOException {
			synchronized (HandNetwork.this.clock) {
				if (!isOpen()) {
					throw new ClosedChannelException();
				}
				if (this.local == null) {
					bind(null);
				}
				final byte[] data = new byte[source.remaining()];
				source.get(data);
				final InetSocketAddress to = (InetSocketAddress) target;
				final byte[] address = to.getAddress().getAddress();
				final boolean everybody = address[address.length - 1] == -1;
				if (!everybody && !isLocal(to.getAddress())) {
					return data.length;
				}
				final Datagram sent = new Datagram(data, seenBy(this.local, to.getAddress()));
				Datagrams heard = null;
				for (final Datagrams d : HandNetwork.this.datagrams) {
					if ((d.remote != null) && !d.remote.equals(sent.from)) {
						continue;
					}
					if (everybody) {
						if ((d.local.getPort() == to.getPort()) && d.local.getAddress().isAnyLocalAddress()) {
							d.comes(sent);
						}
					}
					// of several at a port the one of just this address hears it, or else the last
					else if (isAt(d.local, to) && ((heard == null) || heard.local.getAddress().isAnyLocalAddress())) {
						heard = d;
					}
				}
				if (heard != null) {
					heard.comes(sent);
				}
				else if (!everybody) {
					this.refused = this.remote != null;
				}
				changed();
				return data.length;
			}
		}

		private void comes(final Datagram d) {
			if (this.came.size() < DATAGRAMS) {
				this.came.add(d);
			}
		}

		@Override
		public SocketAddress receive(final ByteBuffer target) throws IOException {
			return isBlocking() ? receive(target, 0) : take(target);
		}

		private SocketAddress receive(final ByteBuffer target, final long ms) throws IOException {
			if (!await(this::hasNews, ms)) {
				throw new SocketTimeoutException("Receive timed out");
			}
			return take(target);
		}

		private SocketAddress take(final ByteBuffer target) throws IOException {
			synchronized (HandNetwork.this.clock) {
				if (!isOpen()) {
					throw new ClosedChannelException();
				}
				if (this.refused) {
					this.refused = false;
					throw new PortUnreachableException();
				}
				final Datagram d = this.came.poll();
				if (d == null) {
					return null;
				}
				target.put(d.data, 0, Math.min(d.data.length, target.remaining()));
				return d.from;
			}
		}

		@Override
		public int read(final ByteBuffer target) throws IOException {
			final int before = target.position();
			receive(target);
			return target.position() - before;
		}

		@Override
		public int write(final ByteBuffer source) throws IOException {
			if (this.remote == null) {
				throw new NotYetConnectedException();
			}
			return send(source, this.remote);
		}

		@Override
		protected void implCloseSelectableChannel() {
			synchronized (HandNetwork.this.clock) {
				HandNetwork.this.datagrams.remove(this);
				changed();
			}
		}

		@Override
		protected void implConfigureBlocking(final boolean block) {
		}

		@Override
		public <T> DatagramChannel setOption(final SocketOption<T> name, final T value) {
			this.options.set(name, value);
			return this;
		}

		@Override
		public <T> T getOption(final SocketOption<T> name) {
			return this.options.get(name);
		}

		@Override
		public Set<SocketOption<?>> supportedOptions() {
			return Collections.emptySet();
		}

		@Override
		public boolean isConnected() {
			return this.remote != null;
		}

		@Override
		public SocketAddress getRemoteAddress() {
			return this.remote;
		}

		@Override
		public SocketAddress getLocalAddress() {
			return this.local;
		}

		@Override
		public DatagramSocket socket() {
			return new DatagramsSocket(this);
		}

		@Override
		public long read(final ByteBuffer[] targets, final int offset, final int length) {
			throw new UnsupportedOperationException();
		}

		@Override
		public long write(final ByteBuffer[] sources, final int offset, final int length) {
			throw new UnsupportedOperationException();
		}

		@Override
		public MembershipKey join(final InetAddress group, final NetworkInterface on) {
			throw new UnsupportedOperationException();
		}

		@Override
		public MembershipKey join(final InetAddress group, final NetworkInterface on, final InetAddress source) {
			throw new UnsupportedOperationException();
		}
	}

	// ------------------------------------------------------------------ as plain sockets

	/** As {@code new Socket(host, port)}. */
	public Socket socket(final String host, final int port) throws IOException {
		final Link link = new Link();
		link.connect(new InetSocketAddress(host, port));
		return new LinkSocket(link);
	}

	/** As {@code new ServerSocket(port)}. */
	public ServerSocket serverSocket(final int port) throws IOException {
		return serverSocket(port, 0, null);
	}

	/** As {@code new ServerSocket(port, backlog, address)}. */
	public ServerSocket serverSocket(final int port, final int backlog, final InetAddress address) throws IOException {
		final Door door = new Door();
		door.bind(new InetSocketAddress(address, port), backlog);
		return new DoorSocket(door);
	}

	/** As {@code new DatagramSocket(port, address)}. */
	public DatagramSocket datagramSocket(final int port, final InetAddress address) throws IOException {
		final Datagrams datagrams = new Datagrams();
		datagrams.bind(new InetSocketAddress(address, port));
		return new DatagramsSocket(datagrams);
	}

	private final class LinkSocket extends Socket {
		private final Link link;
		private int timeout;

		LinkSocket(final Link link) throws SocketException {
			super((SocketImpl) null);
			this.link = link;
		}

		@Override
		public void connect(final SocketAddress address, final int ms) throws IOException {
			this.link.configureBlocking(false);
			this.link.connect(address);
			final boolean answered = await(() -> this.link.closed || this.link.refused || this.link.connected, ms);
			this.link.configureBlocking(true);
			if (!answered) {
				this.link.close();
				throw new SocketTimeoutException("Connect timed out");
			}
			this.link.finishConnect();
		}

		@Override
		public void setSoTimeout(final int ms) {
			this.timeout = ms;
		}

		@Override
		public InputStream getInputStream() {
			return new InputStream() {
				@Override
				public int read() throws IOException {
					final byte[] one = new byte[1];
					return read(one, 0, 1) < 0 ? -1 : one[0] & 0xFF;
				}

				@Override
				public int read(final byte[] data, final int offset, final int length) throws IOException {
					if (!await(LinkSocket.this.link::hasNews, LinkSocket.this.timeout)) {
						throw new SocketTimeoutException("Read timed out");
					}
					return LinkSocket.this.link.read(ByteBuffer.wrap(data, offset, length));
				}
			};
		}

		@Override
		public OutputStream getOutputStream() {
			return new OutputStream() {
				@Override
				public void write(final int one) throws IOException {
					write(new byte[] { (byte) one }, 0, 1);
				}

				@Override
				public void write(final byte[] data, final int offset, final int length) throws IOException {
					LinkSocket.this.link.write(ByteBuffer.wrap(data, offset, length));
				}
			};
		}

		@Override
		public synchronized void close() throws IOException {
			this.link.close();
		}

		@Override
		public boolean isClosed() {
			return this.link.closed;
		}

		@Override
		public SocketAddress getLocalSocketAddress() {
			return this.link.local;
		}

		@Override
		public int getLocalPort() {
			return this.link.local.getPort();
		}

		@Override
		public SocketAddress getRemoteSocketAddress() {
			return this.link.remote;
		}
	}

	private static final class DoorSocket extends ServerSocket {
		private final Door door;
		private int timeout;

		DoorSocket(final Door door) throws IOException {
			this.door = door;
		}

		@Override
		public void setSoTimeout(final int ms) {
			this.timeout = ms;
		}

		@Override
		public Socket accept() throws IOException {
			return this.door.accept(this.timeout).socket();
		}

		@Override
		public void close() throws IOException {
			// also called by the machine's own class before there is a door
			if (this.door != null) {
				this.door.close();
			}
		}

		@Override
		public boolean isClosed() {
			return !this.door.isOpen();
		}

		@Override
		public SocketAddress getLocalSocketAddress() {
			return this.door.local;
		}

		@Override
		public int getLocalPort() {
			return this.door.local.getPort();
		}
	}

	/** A machine's socket needs something it would work with; it is never asked. */
	private static final class NoSocket extends DatagramSocketImpl {
		@Override
		protected void create() {
		}

		@Override
		protected void bind(final int port, final InetAddress address) {
			throw new UnsupportedOperationException();
		}

		@Override
		protected void send(final DatagramPacket packet) {
			throw new UnsupportedOperationException();
		}

		@Override
		protected int peek(final InetAddress address) {
			throw new UnsupportedOperationException();
		}

		@Override
		protected int peekData(final DatagramPacket packet) {
			throw new UnsupportedOperationException();
		}

		@Override
		protected void receive(final DatagramPacket packet) {
			throw new UnsupportedOperationException();
		}

		@Override
		@Deprecated
		protected void setTTL(final byte ttl) {
			throw new UnsupportedOperationException();
		}

		@Override
		@Deprecated
		protected byte getTTL() {
			throw new UnsupportedOperationException();
		}

		@Override
		protected void setTimeToLive(final int ttl) {
			throw new UnsupportedOperationException();
		}

		@Override
		protected int getTimeToLive() {
			throw new UnsupportedOperationException();
		}

		@Override
		protected void join(final InetAddress group) {
			throw new UnsupportedOperationException();
		}

		@Override
		protected void leave(final InetAddress group) {
			throw new UnsupportedOperationException();
		}

		@Override
		protected void joinGroup(final SocketAddress group, final NetworkInterface on) {
			throw new UnsupportedOperationException();
		}

		@Override
		protected void leaveGroup(final SocketAddress group, final NetworkInterface on) {
			throw new UnsupportedOperationException();
		}

		@Override
		protected void close() {
		}

		@Override
		public void setOption(final int id, final Object value) {
			throw new UnsupportedOperationException();
		}

		@Override
		public Object getOption(final int id) {
			throw new UnsupportedOperationException();
		}
	}

	private static final class DatagramsSocket extends DatagramSocket {
		private final Datagrams datagrams;
		private int timeout;

		DatagramsSocket(final Datagrams datagrams) {
			super(new NoSocket());
			this.datagrams = datagrams;
		}

		@Override
		public void setSoTimeout(final int ms) {
			this.timeout = ms;
		}

		@Override
		public void send(final DatagramPacket p) throws IOException {
			this.datagrams.send(ByteBuffer.wrap(p.getData(), p.getOffset(), p.getLength()), p.getSocketAddress());
		}

		@Override
		public void receive(final DatagramPacket p) throws IOException {
			final ByteBuffer data = ByteBuffer.wrap(p.getData(), p.getOffset(), p.getLength());
			final SocketAddress from = this.datagrams.receive(data, this.timeout);
			p.setLength(data.position() - p.getOffset());
			p.setSocketAddress(from);
		}

		@Override
		public void close() {
			quietly(this.datagrams);
		}

		@Override
		public boolean isClosed() {
			return !this.datagrams.isOpen();
		}

		@Override
		public SocketAddress getLocalSocketAddress() {
			return this.datagrams.local;
		}

		@Override
		public int getLocalPort() {
			return this.datagrams.local.getPort();
		}
	}

	// ------------------------------------------------------------------ selecting

	@Override
	public DatagramChannel openDatagramChannel() {
		return new Datagrams();
	}

	@Override
	public DatagramChannel openDatagramChannel(final ProtocolFamily family) {
		return new Datagrams();
	}

	@Override
	public Pipe openPipe() {
		throw new UnsupportedOperationException();
	}

	@Override
	public AbstractSelector openSelector() {
		return new Choice();
	}

	@Override
	public ServerSocketChannel openServerSocketChannel() {
		return new Door();
	}

	@Override
	public SocketChannel openSocketChannel() {
		return new Link();
	}

	private static final class Key extends AbstractSelectionKey {
		final Choice selector;
		final AbstractSelectableChannel channel;
		volatile int interest;
		volatile int ready;

		Key(final Choice selector, final AbstractSelectableChannel channel, final int interest) {
			this.selector = selector;
			this.channel = channel;
			this.interest = interest;
		}

		@Override
		public SelectableChannel channel() {
			return this.channel;
		}

		@Override
		public Selector selector() {
			return this.selector;
		}

		@Override
		public int interestOps() {
			check();
			return this.interest;
		}

		@Override
		public SelectionKey interestOps(final int ops) {
			check();
			this.interest = ops;
			return this;
		}

		@Override
		public int readyOps() {
			check();
			return this.ready;
		}

		private void check() {
			if (!isValid()) {
				throw new java.nio.channels.CancelledKeyException();
			}
		}
	}

	/** A selector; its keys are changed by the thread that selects, under the lock, for others look at them too. */
	final class Choice extends AbstractSelector {
		private final Set<SelectionKey> keys = new LinkedHashSet<SelectionKey>();
		private final Set<SelectionKey> selected = new LinkedHashSet<SelectionKey>();
		private boolean woken;

		Choice() {
			super(HandNetwork.this);
		}

		/** Whether a channel has something its thread asked for; the caller holds the lock. */
		boolean hasNews() {
			if (!isOpen()) {
				return true;
			}
			for (final SelectionKey k : this.keys) {
				final Key key = (Key) k;
				if (key.isValid() && ((((Ready) key.channel).ready() & key.interest) != 0)) {
					return true;
				}
			}
			return false;
		}

		@Override
		protected SelectionKey register(final AbstractSelectableChannel channel, final int ops, final Object attachment) {
			final Key key = new Key(this, channel, ops);
			key.attach(attachment);
			synchronized (HandNetwork.this.clock) {
				this.keys.add(key);
			}
			return key;
		}

		private void forgetCancelled() {
			final Set<SelectionKey> cancelled;
			synchronized (cancelledKeys()) {
				cancelled = new HashSet<SelectionKey>(cancelledKeys());
				cancelledKeys().clear();
			}
			synchronized (HandNetwork.this.clock) {
				this.keys.removeAll(cancelled);
			}
			for (final SelectionKey key : cancelled) {
				this.selected.remove(key);
				deregister((AbstractSelectionKey) key);
			}
		}

		@Override
		public int selectNow() {
			if (!isOpen()) {
				throw new ClosedSelectorException();
			}
			forgetCancelled();
			int count = 0;
			synchronized (HandNetwork.this.clock) {
				this.woken = false;
				for (final SelectionKey k : this.keys) {
					final Key key = (Key) k;
					final int ready = key.isValid() ? ((Ready) key.channel).ready() & key.interest : 0;
					if (ready != 0) {
						key.ready = ready;
						this.selected.add(key);
						count++;
					}
				}
			}
			return count;
		}

		/** With the machine's time, for a thread that goes on when the clock was given back. */
		@Override
		public int select(final long timeout) throws IOException {
			final long end = System.nanoTime() + (timeout * 1_000_000L);
			synchronized (HandNetwork.this.clock) {
				try {
					while (!this.woken && !hasNews()) {
						final long left = (end - System.nanoTime()) / 1_000_000L;
						if ((timeout > 0) && (left <= 0)) {
							break;
						}
						HandNetwork.this.clock.wait(timeout > 0 ? left : 0);
					}
				}
				catch (final InterruptedException e) {
					Thread.currentThread().interrupt();
				}
			}
			return selectNow();
		}

		@Override
		public int select() throws IOException {
			return select(0);
		}

		@Override
		public Selector wakeup() {
			synchronized (HandNetwork.this.clock) {
				this.woken = true;
				changed();
			}
			return this;
		}

		@Override
		public Set<SelectionKey> keys() {
			return this.keys;
		}

		@Override
		public Set<SelectionKey> selectedKeys() {
			return this.selected;
		}

		@Override
		protected void implCloseSelector() {
			final List<SelectionKey> left;
			synchronized (HandNetwork.this.clock) {
				left = new ArrayList<SelectionKey>(this.keys);
				this.keys.clear();
				changed();
			}
			for (final SelectionKey key : left) {
				key.cancel();
				deregister((AbstractSelectionKey) key);
			}
		}
	}
}
