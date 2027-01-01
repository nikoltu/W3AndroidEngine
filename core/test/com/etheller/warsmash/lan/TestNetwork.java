package com.etheller.warsmash.lan;

import java.io.IOException;
import java.net.ConnectException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketAddress;
import java.net.SocketException;
import java.net.SocketOption;
import java.net.DatagramSocket;
import java.net.NetworkInterface;
import java.net.ProtocolFamily;
import java.nio.ByteBuffer;
import java.nio.channels.AlreadyConnectedException;
import java.nio.channels.ClosedChannelException;
import java.nio.channels.DatagramChannel;
import java.nio.channels.MembershipKey;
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
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;

import net.warsmash.lan.transport.DefaultLanNetwork;
import net.warsmash.lan.transport.LanAddress;
import net.warsmash.lan.transport.LanRoutes;

/**
 * A Wi-Fi network made of nothing but packets in memory and a clock moved by hand. Each {@link Machine} hands out
 * selectors and channels of its own, so the host and the clients use the code of a real game down to the socket.
 * <p>
 * A packet goes over the sender's radio and the receiver's. Each radio has a delay, a jitter (the order stays, as on
 * Wi-Fi) and a loss that comes in bursts; it can stop for a while, in which everything is lost. TCP does here what
 * Android's does: a lost segment is sent again when later ones were acknowledged or, with nothing behind it, after a
 * probe of two round trips and then a timer of at least 200 ms that doubles, and what follows a gap waits for it.
 * <p>
 * A radio with a {@link Machine#speed} passes one packet after the other, whichever way they go; what would wait too
 * long is lost, and a link over it sends no more ahead than its congestion window.
 * One thread.
 */
final class TestNetwork {
	/** The headers of a TCP and of a UDP packet over IPv4, without what Wi-Fi puts around them. */
	private static final int TCP_HEADERS = 52;
	private static final int UDP_HEADERS = 28;
	private static final int SEGMENT = 1400;
	/** How long a receiver keeps an acknowledgment back in the hope of data to send it with. */
	private static final int DELAYED_ACK = 40;
	private static final int LEAST_TIMEOUT = 200;
	private static final int BURST = 200;
	private static final double LOSS_IN_BURST = 0.5;
	private static final int MOST_OVERTAKEN = 400;
	/** What a radio's queue holds, in milliseconds of sending. */
	private static final int QUEUE = 250;
	private static final int FIRST_WINDOW = 10 * SEGMENT;
	private static final int LARGEST_WINDOW = 256 * 1024;

	private static final class Event implements Comparable<Event> {
		final long at;
		final long order;
		final Runnable task;

		Event(final long at, final long order, final Runnable task) {
			this.at = at;
			this.order = order;
			this.task = task;
		}

		@Override
		public int compareTo(final Event o) {
			return this.at != o.at ? Long.compare(this.at, o.at) : Long.compare(this.order, o.order);
		}
	}

	private long now = 1_000_000;
	private long order;
	private final PriorityQueue<Event> events = new PriorityQueue<Event>();
	private final Random random;
	/** Apart from the other, so that a network without disorder is the same as before. */
	private final Random disorder;
	/** Every address there is now, with the interface that has it. */
	private final Map<InetAddress, Wire> wires = new HashMap<InetAddress, Wire>();
	private int nextAddress = 1;

	/** Whether what is sent to everybody reaches anybody: many access points let it through to none or keep it back. */
	boolean passesBroadcasts = true;

	TestNetwork(final long seed) {
		this.random = new Random(seed);
		this.disorder = new Random(seed * 17);
	}

	long now() {
		return this.now;
	}

	/** Moves the clock a millisecond on and lets everything due by then happen. */
	void tick() {
		this.now++;
		Event e;
		while (((e = this.events.peek()) != null) && (e.at <= this.now)) {
			this.events.poll();
			e.task.run();
		}
	}

	private void at(final long time, final Runnable task) {
		this.events.add(new Event(time, this.order++, task));
	}

	Machine machine() {
		return new Machine();
	}

	enum Kind {
		/** A guest's Wi-Fi. */
		WIFI,
		/** The Wi-Fi others are guests of. */
		HOTSPOT,
		/** Mobile data: whatever is sent there reaches no player. */
		MOBILE,
		/** A virtual private network that takes everything not tied to another one, and has no player in it. */
		VPN
	}

	/** One network interface of a machine. */
	final class Wire {
		final Machine machine;
		final Kind kind;
		final InetAddress address;

		private Wire(final Machine machine, final Kind kind, final InetAddress address) {
			this.machine = machine;
			this.kind = kind;
			this.address = address;
		}

		private boolean reaches(final InetAddress there) {
			return (this.kind != Kind.MOBILE) && (this.kind != Kind.VPN) && sameSubnet(this.address, there);
		}
	}

	private static boolean sameSubnet(final InetAddress a, final InetAddress b) {
		final int prefix = a.getAddress().length == 4 ? 3 : 8;
		return (a.getAddress().length == b.getAddress().length) && java.util.Arrays.equals(
				java.util.Arrays.copyOf(a.getAddress(), prefix), java.util.Arrays.copyOf(b.getAddress(), prefix));
	}

	/** The address an interface gives itself; unlike real ones it tells the networks apart, as the scope does there. */
	private static InetAddress link(final int net, final int number, final int scope) {
		final byte[] bytes = new byte[16];
		bytes[0] = (byte) 0xFE;
		bytes[1] = (byte) 0x80;
		bytes[7] = (byte) net;
		bytes[15] = (byte) number;
		try {
			return java.net.Inet6Address.getByAddress(null, bytes, scope);
		}
		catch (final java.net.UnknownHostException e) {
			throw new IllegalStateException(e);
		}
	}

	private static boolean isForEverybody(final InetAddress address) {
		return address.isMulticastAddress() || ((address.getAddress().length == 4) && (address.getAddress()[3] == -1));
	}

	/** An address of one link only is refused without the interface, as the system does. */
	private static void checkScope(final InetAddress there) throws IOException {
		if ((there instanceof java.net.Inet6Address) && (there.isLinkLocalAddress() || there.isMulticastAddress())
				&& (((java.net.Inet6Address) there).getScopeId() == 0)) {
			throw new java.net.SocketException("Invalid argument");
		}
	}

	private static InetAddress ip(final int a, final int b, final int c, final int d) {
		try {
			return InetAddress.getByAddress(new byte[] { (byte) a, (byte) b, (byte) c, (byte) d });
		}
		catch (final java.net.UnknownHostException e) {
			throw new IllegalStateException(e);
		}
	}

	/**
	 * A device with its radio. As on Android, a socket that is not tied to an interface goes over the device's own
	 * hotspot to its guests and everywhere else over the one interface that has the internet.
	 */
	final class Machine {
		/** Where the others reach it: its first interface, later the last one it was given for them. */
		InetAddress address;
		final Provider provider = new Provider(this);
		final Ways network = new Ways(this);
		private final java.util.List<Wire> interfaces = new java.util.ArrayList<Wire>();
		private Wire internet;
		private int delay;
		private int jitter;
		private double loss;
		private long stoppedUntil;
		private long asleepUntil;
		/** Whether each packet is lost or not by itself, instead of several in a row. */
		boolean losesSingly;
		private boolean lossy;
		private long burstChange;
		private int nextPort = 40000;
		private final Map<Integer, Door> doors = new HashMap<Integer, Door>();
		private final java.util.List<Datagrams> datagrams = new java.util.ArrayList<Datagrams>();
		/** What the radio sent and heard, packets of the machine to itself left out. */
		long packetsOut;
		long bytesOut;
		long packetsIn;
		long bytesIn;
		/** The share of its datagrams that come twice, and of those that come so late that later ones overtake them. */
		double doubled;
		/** What becomes of a datagram sent from here on its way; null leaves all as they are. */
		java.util.function.UnaryOperator<byte[]> spoils;
		double overtaken;
		/** Turns the machine's UDP off, as a firewall does. */
		boolean dropsDatagrams;

		Machine() {
			connect(Kind.WIFI, 0, true);
		}

		/** Another interface comes up, in the network {@code net}. */
		Wire connect(final Kind kind, final int net, final boolean internet) {
			final int number = TestNetwork.this.nextAddress++;
			return add(new Wire(this, kind, (kind == Kind.MOBILE) || (kind == Kind.VPN) ? ip(10, 200, net, number) : ip(10, 0, net, number)),
					internet);
		}

		/** The network {@code net} gives the machine an IPv6 address too; every machine numbers its interfaces its own way. */
		Wire connectIPv6(final int net) {
			final int number = TestNetwork.this.nextAddress++;
			return add(new Wire(this, Kind.WIFI, link(net, number, 10 + number)), false);
		}

		/** All it has on its networks is an IPv6 address of the network {@code net}. */
		void hasOnlyIPv6(final int net) {
			for (final Wire w : this.interfaces.toArray(new Wire[0])) {
				disconnect(w.address);
			}
			connectIPv6(net);
		}

		private Wire add(final Wire w, final boolean internet) {
			this.interfaces.add(w);
			TestNetwork.this.wires.put(w.address, w);
			if (internet) {
				this.internet = w;
			}
			if ((w.kind != Kind.MOBILE) && (w.kind != Kind.VPN)) {
				this.address = w.address;
			}
			this.network.changed();
			return w;
		}

		/** It goes down with its address; the links over it are not told, they fall silent. */
		void disconnect(final InetAddress address) {
			final Wire w = TestNetwork.this.wires.remove(address);
			this.interfaces.remove(w);
			if (this.internet == w) {
				this.internet = null;
			}
			this.network.changed();
		}

		private int scopeOf(final Wire w) {
			return w.address instanceof java.net.Inet6Address ? ((java.net.Inet6Address) w.address).getScopeId() : 0;
		}

		/** How many sockets programs of the machine listen on. */
		int listening() {
			return this.doors.size() + this.datagrams.size();
		}

		private Wire way(final Wire tiedTo, final InetAddress to) {
			if (tiedTo != null) {
				return this.interfaces.contains(tiedTo)
						&& (tiedTo.address.getAddress().length == to.getAddress().length) ? tiedTo : null;
			}
			for (final Wire w : this.interfaces) {
				if (((w.kind == Kind.HOTSPOT) || !(to instanceof java.net.Inet4Address)) && w.reaches(to)) {
					return w;
				}
				if (to.isMulticastAddress() && (((java.net.Inet6Address) to).getScopeId() == scopeOf(w))) {
					return w;
				}
			}
			return to instanceof java.net.Inet4Address ? this.internet : null;
		}

		/** One way over this radio: a delay, up to so much more, and the share of packets lost on average. */
		void radio(final int delayMs, final int jitterMs, final double lost) {
			this.delay = delayMs;
			this.jitter = jitterMs;
			this.loss = lost;
		}

		/** Kilobytes a second the radio passes, both ways together; 0 for no limit. */
		int speed;
		private double busyUntil;

		/** When a packet that comes to the radio at a time has passed it, or -1 when the queue is full. */
		private double passes(final double time, final int bytes) {
			if (this.speed == 0) {
				return time;
			}
			final double begins = Math.max(time, this.busyUntil);
			if ((begins - time) > QUEUE) {
				return -1;
			}
			this.busyUntil = begins + ((double) bytes / this.speed);
			return this.busyUntil;
		}

		/** Nothing passes the radio for so long; {@link Long#MAX_VALUE} switches the machine off. */
		void stop(final long ms) {
			this.stoppedUntil = ms == Long.MAX_VALUE ? ms : TestNetwork.this.now + ms;
		}

		/** The radio saves power for so long: what is sent to it and by it waits, and then comes all at once. */
		void sleeps(final long ms) {
			this.asleepUntil = TestNetwork.this.now + ms;
		}

		private boolean loses() {
			if (this.stoppedUntil > TestNetwork.this.now) {
				return true;
			}
			if (this.loss <= 0) {
				return false;
			}
			if (this.losesSingly) {
				return TestNetwork.this.random.nextDouble() < this.loss;
			}
			while (this.burstChange <= TestNetwork.this.now) {
				this.lossy = !this.lossy && (this.burstChange != 0);
				final double mean = this.lossy ? BURST : BURST * ((LOSS_IN_BURST / this.loss) - 1);
				this.burstChange = Math.max(this.burstChange, TestNetwork.this.now) + 1
						+ (long) (-Math.log(1 - TestNetwork.this.random.nextDouble()) * mean);
			}
			return this.lossy && (TestNetwork.this.random.nextDouble() < LOSS_IN_BURST);
		}

		private long time() {
			return this.delay + (this.jitter == 0 ? 0 : TestNetwork.this.random.nextInt(this.jitter + 1));
		}
	}

	/** The last arrival on the way from one machine to another: later packets do not overtake it. */
	private final Map<List<InetAddress>, Long> lastArrival = new HashMap<List<InetAddress>, Long>();

	/** Sends a packet from an address of the machine; the task runs when it arrives, if it does. */
	private void packet(final Machine from, final InetAddress own, final InetAddress there, final int bytes,
			final Runnable arrives) {
		packet(from, own, there, bytes, 0, arrives);
	}

	/** Sends a datagram, which can come twice and after later ones, each of the two on its own. */
	private void datagram(final Machine from, final InetAddress own, final InetAddress there, final int bytes,
			final Runnable arrives) {
		for (int copies = this.disorder.nextDouble() < from.doubled ? 2 : 1; copies > 0; copies--) {
			packet(from, own, there, bytes,
					this.disorder.nextDouble() < from.overtaken ? 1 + this.disorder.nextInt(MOST_OVERTAKEN) : 0, arrives);
		}
	}

	/** {@code late} is how much later than the packets sent after it this one comes; 0 keeps the order. */
	private void packet(final Machine from, final InetAddress own, final InetAddress there, final int bytes,
			final int late, final Runnable arrives) {
		final Wire target = this.wires.get(there);
		if (there.isLoopbackAddress() || ((target != null) && (target.machine == from))) {
			at(this.now, arrives);
			return;
		}
		from.packetsOut++;
		from.bytesOut += bytes;
		final Wire source = this.wires.get(own);
		if ((source == null) || (target == null) || !source.reaches(there) || (target.kind == Kind.MOBILE)) {
			return;
		}
		final Machine to = target.machine;
		if (from.loses() | to.loses()) {
			return;
		}
		final List<InetAddress> way = java.util.Arrays.asList(own, there);
		final double sent = from.passes(this.now, bytes);
		if (sent < 0) {
			return;
		}
		final double heard = sent + from.time() + to.time();
		long arrival = Math.max(Math.max((long) Math.ceil(heard), Math.max(from.asleepUntil, to.asleepUntil)),
				this.lastArrival.getOrDefault(way, 0L));
		if (late == 0) {
			this.lastArrival.put(way, arrival);
		}
		else {
			arrival += late;
		}
		final Runnable taken = () -> {
			if ((to.stoppedUntil <= this.now) && (from.stoppedUntil != Long.MAX_VALUE)
					&& (this.wires.get(there) == target)) {
				to.packetsIn++;
				to.bytesIn += bytes;
				arrives.run();
			}
		};
		if (to.speed == 0) {
			at(arrival, taken);
			return;
		}
		at(arrival, () -> {
			// what is still on its way holds the radio up for nobody
			final double passed = to.passes(this.now, bytes);
			if (passed >= 0) {
				at((long) Math.ceil(passed), taken);
			}
		});
	}

	/** The address of another machine as this one is told it: with the interface it is reached over. */
	private static InetAddress seenBy(final Machine machine, final InetAddress address) {
		if (address instanceof java.net.Inet6Address) {
			for (final Wire w : machine.interfaces) {
				if (w.reaches(address)) {
					final byte[] b = address.getAddress();
					return link(b[7], b[15], ((java.net.Inet6Address) w.address).getScopeId());
				}
			}
		}
		return address;
	}

	private Machine at(final InetAddress address, final Machine asking) {
		if (address.isLoopbackAddress()) {
			return asking;
		}
		final Wire w = this.wires.get(address);
		return w == null ? null : w.machine;
	}

	/** The device's networks as the game is told of them, by the rules it uses on a phone. */
	final class Ways extends DefaultLanNetwork {
		private final Machine machine;

		private Ways(final Machine machine) {
			this.machine = machine;
		}

		void changed() {
			networkChanged();
		}

		private LanRoutes<Wire> routes() {
			final LanRoutes<Wire> routes = new LanRoutes<Wire>();
			for (final Wire w : this.machine.interfaces) {
				if (w.kind != Kind.HOTSPOT) {
					routes.add(w, "net" + w.address, w.kind == Kind.MOBILE, w.kind == Kind.VPN, Collections.singletonMap(
							w.address, w.kind == Kind.VPN ? 32 : w.address.getAddress().length == 4 ? 24 : 64));
				}
			}
			return routes;
		}

		@Override
		public List<InetAddress> localAddresses() {
			final List<InetAddress> own = new java.util.ArrayList<InetAddress>();
			for (final Wire w : this.machine.interfaces) {
				if (w.kind != Kind.MOBILE) {
					own.add(w.address);
				}
			}
			return own;
		}

		@Override
		public List<InetAddress> broadcastAddresses() {
			final List<InetAddress> all = new java.util.ArrayList<InetAddress>();
			all.add(ip(255, 255, 255, 255));
			for (final InetAddress own : localAddresses()) {
				if (TestNetwork.this.wires.get(own).kind == Kind.VPN) {
					continue;
				}
				all.add(own.getAddress().length == 4 ? broadcastOf(own, 24) : LanAddress.everybodyAt(own));
			}
			return all;
		}

		@Override
		public boolean isThisMachine(final InetAddress address) {
			return at(address, null) == this.machine;
		}

		@Override
		public void bind(final SocketChannel channel, final InetAddress peer) {
			((Stream) channel).tiedTo = routes().to(peer);
		}

		@Override
		public void bind(final DatagramChannel channel, final InetAddress peer) {
			((Datagrams) channel).tiedTo = peer == null ? routes().toEverybody(localAddresses()) : routes().to(peer);
		}

		@Override
		public boolean hasSeveralWays() {
			return !routes().besideEverybody(localAddresses()).isEmpty();
		}

		@Override
		public boolean bindAlso(final DatagramChannel channel, final int next) {
			final List<Wire> beside = routes().besideEverybody(localAddresses());
			if (next >= beside.size()) {
				return false;
			}
			((Datagrams) channel).tiedTo = beside.get(next);
			return true;
		}
	}

	// ------------------------------------------------------------------ TCP

	private static final class Segment {
		final long from;
		final byte[] data;
		final boolean last;
		long sentAt;
		int times;

		Segment(final long from, final byte[] data, final boolean last) {
			this.from = from;
			this.data = data;
			this.last = last;
		}

		long to() {
			return this.from + this.data.length + (this.last ? 1 : 0);
		}
	}

	/** One end of a TCP link. */
	private final class Stream extends SocketChannel implements Ready {
		final Machine machine;
		Wire tiedTo;
		InetSocketAddress local;
		InetSocketAddress remote;
		Stream peer;
		boolean connected;
		IOException failed;
		boolean pending;
		// sending
		long written;
		boolean finished;
		final TreeMap<Long, Segment> unacknowledged = new TreeMap<Long, Segment>();
		double smoothed = -1;
		double variation;
		int backoff;
		long timerFor;
		double window = FIRST_WINDOW;
		double threshold = LARGEST_WINDOW;
		long narrowedUntil;
		// receiving
		long expected;
		final TreeMap<Long, Segment> early = new TreeMap<Long, Segment>();
		final ArrayDeque<ByteBuffer> readable = new ArrayDeque<ByteBuffer>();
		boolean ended;
		boolean reset;
		boolean owesAck;
		int unackedSegments;

		Stream(final Provider provider) {
			super(provider);
			this.machine = provider.machine;
		}

		@Override
		public int ready() {
			int ops = 0;
			if (this.pending && (this.connected || (this.failed != null))) {
				ops |= SelectionKey.OP_CONNECT;
			}
			if (this.connected && !this.pending) {
				if (room() > 0) {
					ops |= SelectionKey.OP_WRITE;
				}
				if (!this.readable.isEmpty() || this.ended || this.reset) {
					ops |= SelectionKey.OP_READ;
				}
			}
			return ops;
		}

		@Override
		public boolean connect(final SocketAddress address) throws IOException {
			if (this.connected) {
				throw new AlreadyConnectedException();
			}
			this.remote = (InetSocketAddress) address;
			checkScope(this.remote.getAddress());
			final boolean here = at(this.remote.getAddress(), this.machine) == this.machine;
			final Wire way = here ? null : this.machine.way(this.tiedTo, this.remote.getAddress());
			if (!here && (way == null)) {
				throw new java.net.NoRouteToHostException("Network is unreachable");
			}
			this.local = new InetSocketAddress(here ? this.remote.getAddress() : way.address, this.machine.nextPort++);
			this.pending = true;
			greet(1000);
			return false;
		}

		private void send(final int bytes, final Runnable arrives) {
			packet(this.machine, this.local.getAddress(), this.remote.getAddress(), bytes, arrives);
		}

		private void greet(final int again) {
			if (!isOpen() || this.connected || (this.failed != null)) {
				return;
			}
			final Machine to = at(this.remote.getAddress(), this.machine);
			if (to != null) {
				send(TCP_HEADERS, () -> {
					final Door door = to.doors.get(this.remote.getPort());
					if (door == null) {
						packet(to, this.remote.getAddress(), this.local.getAddress(), TCP_HEADERS, () -> {
							if (!this.connected) {
								this.failed = new ConnectException("Connection refused");
							}
						});
						return;
					}
					if (this.peer == null) {
						final Stream other = new Stream(to.provider);
						other.local = this.remote;
						other.remote = new InetSocketAddress(seenBy(to, this.local.getAddress()), this.local.getPort());
						other.connected = true;
						other.peer = this;
						this.peer = other;
						door.waiting.add(other);
					}
					packet(to, this.remote.getAddress(), this.local.getAddress(), TCP_HEADERS, () -> this.connected = this.failed == null);
				});
			}
			at(TestNetwork.this.now + again, () -> greet(again * 2));
		}

		@Override
		public boolean finishConnect() throws IOException {
			if (this.failed != null) {
				close();
				throw this.failed;
			}
			if (this.connected) {
				this.pending = false;
			}
			return this.connected;
		}

		@Override
		public int write(final ByteBuffer source) throws IOException {
			if (!isOpen()) {
				throw new ClosedChannelException();
			}
			if (this.reset) {
				throw new IOException("Connection reset by peer");
			}
			final int n = Math.min(source.remaining(), room());
			for (int left = n; left > 0;) {
				final byte[] data = new byte[Math.min(SEGMENT, left)];
				left -= data.length;
				source.get(data);
				add(new Segment(this.written, data, false));
			}
			return n;
		}

		@Override
		public long write(final ByteBuffer[] sources, final int offset, final int length) throws IOException {
			int all = 0;
			for (int i = offset; i < (offset + length); i++) {
				all += sources[i].remaining();
			}
			final ByteBuffer together = ByteBuffer.allocate(all);
			for (int i = offset; i < (offset + length); i++) {
				together.put(sources[i].duplicate());
			}
			together.flip();
			final int written = write(together);
			for (int i = offset, left = written; left > 0; i++) {
				final int n = Math.min(left, sources[i].remaining());
				sources[i].position(sources[i].position() + n);
				left -= n;
			}
			return written;
		}

		/** What may be sent now: all there is where no radio has a limit. */
		private int room() {
			if ((this.machine.speed == 0) && ((this.peer == null) || (this.peer.machine.speed == 0))) {
				return Integer.MAX_VALUE;
			}
			return this.unacknowledged.isEmpty() ? (int) this.window
					: (int) Math.max(0, this.window - (this.written - this.unacknowledged.firstKey()));
		}

		/** Something was lost: the window halves, once for all that was under way. */
		private void lost(final double least) {
			if (TestNetwork.this.now >= this.narrowedUntil) {
				this.window = Math.max(least, this.window / 2);
				this.threshold = this.window;
				this.narrowedUntil = TestNetwork.this.now + (long) Math.max(1, this.smoothed);
			}
		}

		private void add(final Segment s) {
			this.written = s.to();
			this.unacknowledged.put(s.from, s);
			transmit(s);
			watch();
		}

		private void transmit(final Segment s) {
			s.sentAt = TestNetwork.this.now;
			s.times++;
			// what came is acknowledged with it
			this.owesAck = false;
			this.unackedSegments = 0;
			final long ack = this.expected;
			final Set<Long> held = new HashSet<Long>(this.early.keySet());
			send(TCP_HEADERS + s.data.length, () -> {
				this.peer.acknowledged(ack, held);
				this.peer.arrived(s);
			});
		}

		private void arrived(final Segment s) {
			if (!isOpen()) {
				if (!s.last) {
					send(TCP_HEADERS, () -> this.peer.reset = true);
				}
				else {
					sendAck(s.to());
				}
				return;
			}
			final boolean gap = (s.from != this.expected) || !this.early.isEmpty();
			if (s.from >= this.expected) {
				this.early.put(s.from, s);
			}
			Segment next;
			while ((next = this.early.remove(this.expected)) != null) {
				this.expected = next.to();
				if (next.last) {
					this.ended = true;
				}
				else {
					this.readable.add(ByteBuffer.wrap(next.data));
				}
			}
			if (gap || s.last || (++this.unackedSegments >= 2)) {
				sendAck(this.expected);
			}
			else if (!this.owesAck) {
				this.owesAck = true;
				at(TestNetwork.this.now + DELAYED_ACK, () -> {
					if (this.owesAck) {
						sendAck(this.expected);
					}
				});
			}
		}

		private void sendAck(final long upTo) {
			this.owesAck = false;
			this.unackedSegments = 0;
			final Set<Long> held = new HashSet<Long>(this.early.keySet());
			send(TCP_HEADERS, () -> this.peer.acknowledged(upTo, held));
		}

		private void acknowledged(final long upTo, final Set<Long> held) {
			long newest = -1;
			for (final Iterator<Segment> it = this.unacknowledged.values().iterator(); it.hasNext();) {
				final Segment s = it.next();
				if ((s.to() <= upTo) || held.contains(s.from)) {
					it.remove();
					this.window = Math.min(LARGEST_WINDOW, this.window + (this.window < this.threshold ? s.data.length
							: (s.data.length * (double) SEGMENT) / this.window));
					newest = Math.max(newest, s.sentAt);
					if (s.times == 1) {
						measured(TestNetwork.this.now - s.sentAt);
					}
				}
			}
			if (newest < 0) {
				return;
			}
			this.backoff = 0;
			// Those sent well before one that has arrived are lost.
			final long window = (long) Math.max(1, this.smoothed / 4);
			for (final Segment s : new ArrayList<Segment>(this.unacknowledged.values())) {
				if ((s.sentAt + window) < newest) {
					lost(2 * SEGMENT);
					transmit(s);
				}
			}
			watch();
		}

		private void measured(final long rtt) {
			if (this.smoothed < 0) {
				this.smoothed = rtt;
				this.variation = rtt / 2.0;
				return;
			}
			this.variation = (0.75 * this.variation) + (0.25 * Math.abs(this.smoothed - rtt));
			this.smoothed = (0.875 * this.smoothed) + (0.125 * rtt);
		}

		/** Sets the timer that sends the newest again after two round trips, then the oldest after the timeout. */
		private void watch() {
			final long mine = ++this.timerFor;
			if (this.unacknowledged.isEmpty()) {
				return;
			}
			final double rtt = this.smoothed < 0 ? LEAST_TIMEOUT : this.smoothed;
			final long timeout = (long) Math.max(LEAST_TIMEOUT, rtt + (4 * this.variation)) << Math.min(10, this.backoff);
			final long probe = (long) (2 * rtt) + (this.unacknowledged.size() == 1 ? LEAST_TIMEOUT : 2);
			final boolean probes = (this.backoff == 0) && (probe < timeout);
			at(TestNetwork.this.now + (probes ? probe : timeout), () -> {
				if ((mine != this.timerFor) || this.unacknowledged.isEmpty() || this.reset || this.peer.reset) {
					return;
				}
				if (probes) {
					transmit(this.unacknowledged.lastEntry().getValue());
				}
				else {
					lost(2 * SEGMENT);
					transmit(this.unacknowledged.firstEntry().getValue());
				}
				this.backoff++;
				watch();
			});
		}

		@Override
		public int read(final ByteBuffer target) throws IOException {
			if (!isOpen()) {
				throw new ClosedChannelException();
			}
			if (this.reset) {
				throw new IOException("Connection reset by peer");
			}
			int n = 0;
			while (target.hasRemaining() && !this.readable.isEmpty()) {
				final ByteBuffer head = this.readable.peek();
				while (target.hasRemaining() && head.hasRemaining()) {
					target.put(head.get());
					n++;
				}
				if (!head.hasRemaining()) {
					this.readable.poll();
				}
			}
			return (n == 0) && this.ended ? -1 : n;
		}

		private void finish() {
			if (!this.finished && (this.peer != null) && !this.reset) {
				this.finished = true;
				add(new Segment(this.written, new byte[0], true));
			}
		}

		@Override
		public SocketChannel shutdownOutput() {
			finish();
			return this;
		}

		@Override
		protected void implCloseSelectableChannel() {
			finish();
		}

		@Override
		protected void implConfigureBlocking(final boolean block) {
		}

		@Override
		public long read(final ByteBuffer[] targets, final int offset, final int length) {
			throw new UnsupportedOperationException();
		}

		@Override
		public SocketChannel shutdownInput() {
			return this;
		}

		@Override
		public SocketChannel bind(final SocketAddress address) {
			return this;
		}

		@Override
		public <T> SocketChannel setOption(final SocketOption<T> name, final T value) {
			return this;
		}

		@Override
		public <T> T getOption(final SocketOption<T> name) {
			return null;
		}

		@Override
		public Set<SocketOption<?>> supportedOptions() {
			return Collections.emptySet();
		}

		@Override
		public Socket socket() {
			throw new UnsupportedOperationException();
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
		public SocketAddress getRemoteAddress() {
			return this.remote;
		}

		@Override
		public SocketAddress getLocalAddress() {
			return this.local;
		}
	}

	/** A listening TCP socket. */
	private final class Door extends ServerSocketChannel implements Ready {
		final Machine machine;
		final ArrayDeque<Stream> waiting = new ArrayDeque<Stream>();
		InetSocketAddress local;

		Door(final Provider provider) {
			super(provider);
			this.machine = provider.machine;
		}

		@Override
		public int ready() {
			return this.waiting.isEmpty() ? 0 : SelectionKey.OP_ACCEPT;
		}

		@Override
		public ServerSocketChannel bind(final SocketAddress address, final int backlog) throws IOException {
			int port = ((InetSocketAddress) address).getPort();
			if (port == 0) {
				port = this.machine.nextPort++;
			}
			if (this.machine.doors.putIfAbsent(port, this) != null) {
				throw new java.net.BindException("Address already in use");
			}
			this.local = new InetSocketAddress(this.machine.address, port);
			return this;
		}

		@Override
		public SocketChannel accept() {
			return this.waiting.poll();
		}

		@Override
		public ServerSocket socket() {
			try {
				return new ServerSocket() {
					@Override
					public SocketAddress getLocalSocketAddress() {
						return Door.this.local;
					}
				};
			}
			catch (final IOException e) {
				throw new IllegalStateException(e);
			}
		}

		@Override
		public SocketAddress getLocalAddress() {
			return this.local;
		}

		@Override
		protected void implCloseSelectableChannel() {
			if (this.local != null) {
				this.machine.doors.remove(this.local.getPort(), this);
			}
		}

		@Override
		protected void implConfigureBlocking(final boolean block) {
		}

		@Override
		public <T> ServerSocketChannel setOption(final SocketOption<T> name, final T value) {
			return this;
		}

		@Override
		public <T> T getOption(final SocketOption<T> name) {
			return null;
		}

		@Override
		public Set<SocketOption<?>> supportedOptions() {
			return Collections.emptySet();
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
		final Machine machine;
		final ArrayDeque<Datagram> waiting = new ArrayDeque<Datagram>();
		Wire tiedTo;
		/** Only its port counts while it has no peer. */
		InetSocketAddress local;
		InetSocketAddress remote;
		boolean refused;

		Datagrams(final Provider provider) {
			super(provider);
			this.machine = provider.machine;
		}

		@Override
		public int ready() {
			return SelectionKey.OP_WRITE | (this.waiting.isEmpty() && !this.refused ? 0 : SelectionKey.OP_READ);
		}

		@Override
		public DatagramChannel bind(final SocketAddress address) throws IOException {
			int port = address == null ? 0 : ((InetSocketAddress) address).getPort();
			if (port == 0) {
				port = this.machine.nextPort++;
			}
			// several may share a port, as the searches for games do
			this.machine.datagrams.add(this);
			this.local = new InetSocketAddress(this.machine.address, port);
			return this;
		}

		@Override
		public DatagramChannel connect(final SocketAddress address) throws IOException {
			if (this.local == null) {
				bind(null);
			}
			this.remote = (InetSocketAddress) address;
			return this;
		}

		@Override
		public int send(final ByteBuffer source, final SocketAddress target) throws IOException {
			if (this.local == null) {
				bind(null);
			}
			final byte[] whole = new byte[source.remaining()];
			source.get(whole);
			final byte[] data = this.machine.spoils == null ? whole : this.machine.spoils.apply(whole);
			final InetSocketAddress address = (InetSocketAddress) target;
			final InetAddress there = address.getAddress();
			checkScope(there);
			final boolean here = at(there, this.machine) == this.machine;
			final Wire way = here ? null
					: this.machine.way(there instanceof java.net.Inet4Address ? this.tiedTo : null, there);
			if (!here && (way == null)) {
				throw new java.net.NoRouteToHostException("Network is unreachable");
			}
			final InetSocketAddress from = new InetSocketAddress(here ? there : way.address, this.local.getPort());
			if (!isForEverybody(there)) {
				datagram(this.machine, from.getAddress(), there, UDP_HEADERS + data.length,
						() -> arrive(data, from, address, false));
				return data.length;
			}
			// one packet in the air for everybody; each hears it or not for itself
			for (final Wire w : TestNetwork.this.wires.values().toArray(new Wire[0])) {
				if (TestNetwork.this.passesBroadcasts && way.reaches(w.address) && ((there.getAddress()[0] == -1) || way.reaches(there))) {
					datagram(this.machine, way.address, w.address, UDP_HEADERS + data.length,
							() -> arrive(data, from, new InetSocketAddress(w.address, address.getPort()), true));
				}
			}
			return data.length;
		}

		private void arrive(final byte[] data, final InetSocketAddress from, final InetSocketAddress to,
				final boolean everybody) {
			final Machine machine = at(to.getAddress(), this.machine);
			if (machine.dropsDatagrams) {
				return;
			}
			boolean heard = false;
			for (int i = machine.datagrams.size() - 1; (i >= 0) && (everybody || !heard); i--) {
				final Datagrams d = machine.datagrams.get(i);
				if ((d.local.getPort() == to.getPort()) && ((d.remote == null) || d.remote.equals(from))) {
					d.waiting.add(new Datagram(data, new InetSocketAddress(seenBy(machine, from.getAddress()), from.getPort())));
					heard = true;
				}
			}
			if (!heard && !everybody) {
				datagram(machine, to.getAddress(), from.getAddress(), UDP_HEADERS + 28, () -> this.refused = this.remote != null);
			}
		}

		private void check() throws IOException {
			if (!isOpen()) {
				throw new ClosedChannelException();
			}
			if (this.refused) {
				this.refused = false;
				throw new java.net.PortUnreachableException();
			}
		}

		@Override
		public SocketAddress receive(final ByteBuffer target) throws IOException {
			check();
			final Datagram d = this.waiting.poll();
			if (d == null) {
				return null;
			}
			target.put(d.data, 0, Math.min(d.data.length, target.remaining()));
			return d.from;
		}

		@Override
		public int read(final ByteBuffer target) throws IOException {
			final int before = target.position();
			receive(target);
			return target.position() - before;
		}

		@Override
		public int write(final ByteBuffer source) throws IOException {
			check();
			return send(source, this.remote);
		}

		@Override
		protected void implCloseSelectableChannel() {
			if (this.local != null) {
				this.machine.datagrams.remove(this);
			}
		}

		@Override
		protected void implConfigureBlocking(final boolean block) {
		}

		@Override
		public <T> DatagramChannel setOption(final SocketOption<T> name, final T value) {
			return this;
		}

		@Override
		public <T> T getOption(final SocketOption<T> name) {
			return null;
		}

		@Override
		public Set<SocketOption<?>> supportedOptions() {
			return Collections.emptySet();
		}

		@Override
		public DatagramSocket socket() {
			throw new UnsupportedOperationException();
		}

		@Override
		public boolean isConnected() {
			return this.remote != null;
		}

		@Override
		public DatagramChannel disconnect() {
			this.remote = null;
			return this;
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

	// ------------------------------------------------------------------ selecting

	private interface Ready {
		int ready();
	}

	final class Provider extends SelectorProvider {
		private final Machine machine;

		private Provider(final Machine machine) {
			this.machine = machine;
		}

		@Override
		public DatagramChannel openDatagramChannel() {
			return new Datagrams(this);
		}

		@Override
		public DatagramChannel openDatagramChannel(final ProtocolFamily family) {
			return new Datagrams(this);
		}

		@Override
		public Pipe openPipe() {
			throw new UnsupportedOperationException();
		}

		@Override
		public AbstractSelector openSelector() {
			return new Choice(this);
		}

		@Override
		public ServerSocketChannel openServerSocketChannel() {
			return new Door(this);
		}

		@Override
		public SocketChannel openSocketChannel() {
			return new Stream(this);
		}
	}

	private static final class Choice extends AbstractSelector {
		private final Set<SelectionKey> keys = new LinkedHashSet<SelectionKey>();
		private final Set<SelectionKey> selected = new LinkedHashSet<SelectionKey>();

		Choice(final SelectorProvider provider) {
			super(provider);
		}

		private final class Key extends AbstractSelectionKey {
			final AbstractSelectableChannel channel;
			int interest;
			int ready;

			Key(final AbstractSelectableChannel channel) {
				this.channel = channel;
			}

			@Override
			public SelectableChannel channel() {
				return this.channel;
			}

			@Override
			public Selector selector() {
				return Choice.this;
			}

			@Override
			public int interestOps() {
				return this.interest;
			}

			@Override
			public SelectionKey interestOps(final int ops) {
				this.interest = ops;
				return this;
			}

			@Override
			public int readyOps() {
				return this.ready;
			}
		}

		@Override
		protected SelectionKey register(final AbstractSelectableChannel channel, final int ops, final Object attachment) {
			final Key key = new Key(channel);
			key.interest = ops;
			key.attach(attachment);
			this.keys.add(key);
			return key;
		}

		@Override
		public int selectNow() {
			for (final SelectionKey key : cancelledKeys()) {
				this.keys.remove(key);
				this.selected.remove(key);
				deregister((AbstractSelectionKey) key);
			}
			cancelledKeys().clear();
			for (final SelectionKey k : this.keys) {
				final Key key = (Key) k;
				key.ready = ((Ready) key.channel).ready() & key.interest;
				if (key.ready != 0) {
					this.selected.add(key);
				}
			}
			return this.selected.size();
		}

		@Override
		public int select(final long timeout) {
			throw new UnsupportedOperationException("the clock is moved by hand");
		}

		@Override
		public int select() {
			throw new UnsupportedOperationException("the clock is moved by hand");
		}

		@Override
		public Selector wakeup() {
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
		protected void implCloseSelector() throws IOException {
			for (final SelectionKey key : new ArrayList<SelectionKey>(this.keys)) {
				key.channel().close();
			}
		}
	}
}
