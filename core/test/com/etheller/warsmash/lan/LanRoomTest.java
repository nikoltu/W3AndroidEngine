package com.etheller.warsmash.lan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.File;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import net.warsmash.lan.LanGameSetup;
import net.warsmash.lan.client.LanClient;
import net.warsmash.lan.host.LanHost;
import net.warsmash.lan.maps.LanMapIndex;
import net.warsmash.lan.protocol.LanData;
import net.warsmash.lan.protocol.LanData.SlotInfo;
import net.warsmash.lan.protocol.LanMessages;
import net.warsmash.lan.protocol.LanProtocol;
import net.warsmash.lan.protocol.LanTimings;
import net.warsmash.lan.transport.LanAddress;
import net.warsmash.lan.transport.LanDiscovery;
import net.warsmash.lan.transport.LanLoop;
import net.warsmash.lan.transport.LanTime;

/** The room before a LAN game, with its maps, over a bad network: real hosts and clients and a clock moved by hand. */
class LanRoomTest {
	private static final int SEEDS = Integer.getInteger("lan.room.runs", 40);
	private static final long FIRST_SEED = Long.getLong("lan.room.seed", 1L);

	@TempDir
	Path tmp;

	/** What a device does beside its network threads is done at once. */
	private static final class AtOnce extends LanTime {
		/** The network whose time goes on while a loop that shuts down waits for its last words to be taken. */
		TestNetwork net;

		@Override
		public void select(final java.nio.channels.Selector selector, final long ms) throws IOException {
			for (long i = 0; i < ms; i++) {
				this.net.tick();
			}
			selector.selectNow();
		}

		@Override
		public void start(final Thread thread) {
			thread.run();
		}
	}

	private final AtOnce time = new AtOnce();
	private final List<Room> rooms = new ArrayList<Room>();

	@BeforeEach
	void handleMapsAtOnce() {
		LanTime.use(this.time);
	}

	/** Also what a device that died held: Windows deletes no folder with an open map in it. */
	@AfterEach
	void closeRooms() throws IOException {
		for (final Room room : this.rooms) {
			this.time.net = room.net;
			for (final Guest g : room.guests) {
				g.closes();
			}
		}
		LanTime.use(null);
		assertEquals(new ArrayList<Path>(), openFiles(this.tmp.toRealPath()));
	}

	/** The files under the folder this program has open, where the system tells. */
	private static List<Path> openFiles(final Path folder) throws IOException {
		final List<Path> open = new ArrayList<Path>();
		final Path all = Path.of("/proc/self/fd");
		if (Files.isDirectory(all)) {
			try (DirectoryStream<Path> entries = Files.newDirectoryStream(all)) {
				for (final Path entry : entries) {
					try {
						final Path file = Files.readSymbolicLink(entry);
						if (file.startsWith(folder)) {
							open.add(file);
						}
					}
					catch (final NoSuchFileException e) {
						// closed meanwhile, as the one this folder is read with
					}
				}
			}
		}
		return open;
	}

	/** Where the launcher's page is. */
	private enum Page {
		JOINING, LOBBY, COUNTDOWN, LOADING, REJOIN, OUT
	}

	private final class Room {
		final TestNetwork net;
		final LanTimings timings = new LanTimings();
		final List<Guest> guests = new ArrayList<Guest>();
		final List<String> log = new ArrayList<String>();
		final Path dir;
		InetSocketAddress address;
		int countdownMs = 1000;
		int seats = 4;

		Room(final long seed) {
			this(new TestNetwork(seed), "room" + seed);
		}

		/** One of several rooms of the same network. */
		Room(final TestNetwork net, final String folder) {
			this.net = net;
			LanRoomTest.this.rooms.add(this);
			LanRoomTest.this.time.net = this.net;
			this.dir = LanRoomTest.this.tmp.resolve(folder);
		}

		LanHost.Config hostConfig() {
			final LanHost.Config c = new LanHost.Config();
			c.maxSlots = this.seats;
			c.countdownMs = this.countdownMs;
			c.options.observers = LanProtocol.OBSERVERS_REFEREES;
			c.commandValidator = new LanCommandValidator();
			return c;
		}

		Guest guest(final String name) {
			final Guest g = new Guest(this, name);
			this.guests.add(g);
			return g;
		}

		Guest host(final File map) throws IOException {
			final Guest g = guest("Host");
			g.opens(map);
			until("the host in its lobby", 5000, () -> g.page == Page.LOBBY && g.mapState == LanClient.MAP_READY);
			return g;
		}

		void tick() throws IOException {
			this.net.tick();
			for (final Guest g : new ArrayList<Guest>(this.guests)) {
				if (!g.dead) {
					for (final LanLoop loop : new ArrayList<LanLoop>(g.loops)) {
						loop.turnOnce();
					}
					if (g.closing) {
						g.closes();
					}
				}
			}
		}

		void run(final long ms) throws IOException {
			for (long i = 0; i < ms; i++) {
				tick();
			}
		}

		void until(final String what, final long ms, final java.util.function.BooleanSupplier done) throws IOException {
			for (long i = 0; !done.getAsBoolean(); i++) {
				if (i >= ms) {
					throw new AssertionError("waited " + ms + " ms for " + what + state());
				}
				tick();
			}
		}

		void say(final String what) {
			this.log.add((this.net.now() - 1_000_000) + " " + what);
		}

		String state() {
			final StringBuilder b = new StringBuilder("\n");
			for (final Guest g : this.guests) {
				b.append(g).append('\n');
			}
			for (final String line : this.log.subList(Math.max(0, this.log.size() - 60), this.log.size())) {
				b.append(line).append('\n');
			}
			return b.toString();
		}

		List<Guest> here() {
			return this.guests.stream().filter(g -> !g.dead && g.page != Page.OUT).collect(Collectors.toList());
		}

		/** Those a host that was cut off has not started its game with: they have a room of their own then. */
		List<Guest> waiting() {
			return here().stream().filter(g -> g.setup == null).collect(Collectors.toList());
		}

		/** Everybody still here and not in a game is in one lobby and sees it as it is. */
		void checkOneRoom() {
			final List<Guest> here = waiting();
			if (here.isEmpty()) {
				return;
			}
			final List<Guest> hosts = here.stream().filter(g -> g.hosts()).collect(Collectors.toList());
			assertEquals(1, hosts.size(), "hosts" + state());
			final Guest host = hosts.get(0);
			final Set<Integer> ids = new HashSet<Integer>();
			for (final Guest g : here) {
				assertEquals(Page.LOBBY, g.page, g.name + state());
				assertTrue(ids.add(g.client.participantId()), g.name + state());
				assertEquals(host.client.participantId(), g.lobby.ownerId, g.name + state());
				assertEquals(seats(host.lobby), seats(g.lobby), g.name + state());
			}
			final Set<Integer> people = new HashSet<Integer>();
			final Set<Integer> colors = new HashSet<Integer>();
			for (final SlotInfo s : host.lobby.slots) {
				if (s.kind == LanProtocol.SLOT_HUMAN) {
					people.add(s.participantId);
				}
				if ((s.kind == LanProtocol.SLOT_HUMAN) || (s.kind == LanProtocol.SLOT_COMPUTER)) {
					assertTrue(colors.add(s.color), "two of one color" + state());
				}
			}
			for (final LanData.ObserverInfo o : host.lobby.observers) {
				people.add(o.participantId);
			}
			assertEquals(ids, people, "who is in the room" + state());
		}
	}

	private static String seats(final LanMessages.LobbyState lobby) {
		final StringBuilder b = new StringBuilder(lobby.map.name + " " + lobby.map.crc32 + ":");
		for (final SlotInfo s : lobby.slots) {
			b.append(' ').append(s.kind).append('/').append(s.participantId).append('/').append(s.race).append('/')
					.append(s.team).append('/').append(s.color).append('/').append(s.handicap).append('/').append(s.ready);
		}
		for (final LanData.ObserverInfo o : lobby.observers) {
			b.append(" o").append(o.participantId).append('/').append(o.role);
		}
		return b.toString();
	}

	private final class Guest extends LanClient.Listener {
		final Room room;
		final String name;
		final TestNetwork.Machine machine;
		final List<LanLoop> loops = new ArrayList<LanLoop>();
		final LanMapIndex maps;
		final File downloads;
		final LanClient.Config config = new LanClient.Config();
		LanHost.Config template;
		LanClient client;
		/** The host made here, which a session keeps apart from one this device became. */
		LanHost first;
		LanHost ownHost;
		Page page = Page.JOINING;
		LanMessages.LobbyState lobby;
		LanMessages.Reject reject;
		String end;
		boolean dead;
		boolean go;
		boolean kicked;
		private boolean closing;
		private LanDiscovery announcing;
		int mapState = -1;
		int mapFailure;
		File mapFile;
		long mapStartedAt = -1;
		LanGameSetup setup;
		int starts;

		Guest(final Room room, final String name) {
			this(room, name, room.net.machine(), room.dir.resolve(name));
		}

		Guest(final Room room, final String name, final TestNetwork.Machine machine, final Path folder) {
			this.room = room;
			this.name = name;
			this.machine = machine;
			this.downloads = folder.toFile();
			this.maps = new LanMapIndex(null, this.downloads);
		}

		LanLoop loop(final String what) throws IOException {
			final LanLoop loop = new LanLoop(what, this.room.timings, this.machine.provider, this.room.net::now);
			loop.setNetwork(this.machine.network);
			this.loops.add(loop);
			return loop;
		}

		/** Makes the game and comes to its lobby. */
		void opens(final File map) throws IOException {
			final LanHost.Config c = this.room.hostConfig();
			c.map = this.maps.describe(map);
			c.mapFile = map;
			this.maps.addRoot(map.getParentFile());
			this.ownHost = new LanHost(loop("host"), c);
			this.first = this.ownHost;
			final int port = this.ownHost.open();
			announce();
			this.room.address = new InetSocketAddress(this.machine.address, port);
			this.template = c;
			join(new InetSocketAddress(InetAddress.getLoopbackAddress(), port));
		}

		Guest join(final InetSocketAddress address) throws IOException {
			this.config.playerName = this.name;
			this.config.mapIndex = this.maps;
			this.config.autoLoad = true;
			this.config.reconnectMs = this.room.timings.reconnectMs;
			this.config.ownHost = this.ownHost;
			this.config.discovery = loop -> new LanDiscovery(loop, this.machine.network);
			if (this.ownHost == null) {
				this.config.hostTemplate = this.room.hostConfig();
			}
			else {
				this.config.templateOnceGuest = this.template;
				final LanHost own = this.ownHost;
				own.setOnGaveWay(() -> {
					if (own.wentTo() != null) {
						this.client.ownHostWent(address, own.wentTo());
					}
				});
			}
			this.client = new LanClient(loop("client " + this.name), this.config, this);
			this.client.connect(address);
			return this;
		}

		Guest join() throws IOException {
			return join(this.room.address);
		}

		boolean hosts() {
			return (this.ownHost != null) && !this.ownHost.hasGivenWay() && (this.page != Page.OUT) && !this.dead;
		}

		private void turn(final Page next) {
			if (this.page != next) {
				this.room.say(this.name + " " + this.page + " -> " + next);
				this.page = next;
			}
		}

		/** Leaves as the launcher does: says so and closes everything. */
		void leaves() {
			this.room.say(this.name + " leaves");
			this.client.leave(LanProtocol.LEAVE_NORMAL);
			closes();
		}

		void closes() {
			turn(Page.OUT);
			this.closing = false;
			for (final LanLoop loop : this.loops) {
				loop.shutdown();
			}
			this.loops.clear();
		}

		void dies() {
			this.room.say(this.name + " dies");
			this.dead = true;
			this.machine.stop(Long.MAX_VALUE);
		}

		SlotInfo seat() {
			if (this.lobby != null) {
				for (final SlotInfo s : this.lobby.slots) {
					if ((s.kind == LanProtocol.SLOT_HUMAN) && (s.participantId == this.client.participantId())) {
						return s;
					}
				}
			}
			return null;
		}

		@Override
		public void onWelcome(final LanMessages.Welcome welcome) {
			turn(welcome.gameState == LanProtocol.STATE_LOBBY ? Page.LOBBY : Page.REJOIN);
		}

		@Override
		public void onLobby(final LanMessages.LobbyState l) {
			this.lobby = l;
		}

		@Override
		public void onReject(final LanMessages.Reject r) {
			this.reject = r;
			this.room.say(this.name + " refused: " + r.text);
			closesSoon();
		}

		@Override
		public void onKicked(final String reason) {
			this.kicked = true;
			closesSoon();
		}

		@Override
		public void onDisconnected(final String reason) {
			this.end = reason;
			this.room.say(this.name + " is out: " + reason);
			closesSoon();
		}

		/** The page closes the session after the event. */
		private void closesSoon() {
			turn(Page.OUT);
			this.closing = true;
		}

		@Override
		public void onCountdown(final int seconds) {
			turn(Page.COUNTDOWN);
		}

		@Override
		public void onCountdownCancel() {
			if (this.page == Page.COUNTDOWN) {
				turn(Page.LOBBY);
			}
		}

		@Override
		public void onStart(final LanGameSetup s) {
			this.starts++;
			this.setup = s;
			turn(Page.LOADING);
		}

		@Override
		public void onRejoin(final LanGameSetup s, final int from, final int total) {
			this.setup = s;
			this.go = true;
			turn(Page.REJOIN);
		}

		@Override
		public void onGo() {
			this.go = true;
		}

		@Override
		public void onPromoted(final LanHost host) {
			this.room.say(this.name + " hosts");
			this.ownHost = host;
			announce();
		}

		/** As the session does, also for a host this device became. */
		private void announce() {
			if (this.announcing == null) {
				this.announcing = new LanDiscovery(this.loops.get(0), this.machine.network);
				try {
					this.announcing.open();
				}
				catch (final IOException e) {
					throw new IllegalStateException(e);
				}
			}
			this.ownHost.setDiscovery(this.announcing);
		}

		@Override
		public void onMapState(final int state, final LanData.MapInfo map, final File file, final int failure) {
			if ((state == LanClient.MAP_DOWNLOADING) && (this.mapState != state)) {
				this.mapStartedAt = this.room.net.now();
			}
			this.room.say(this.name + " map " + map.name + " " + state + (failure == 0 ? "" : " failure " + failure));
			this.mapState = state;
			this.mapFile = file;
			this.mapFailure = failure;
		}

		@Override
		public String toString() {
			return this.name + "#" + (this.client == null ? "-" : this.client.participantId()) + " " + this.page
					+ (this.hosts() ? " hosts" : "") + (this.dead ? " dead" : "") + " map " + this.mapState + " "
					+ (this.lobby == null ? "-" : "of " + this.lobby.ownerId + " " + seats(this.lobby));
		}
	}

	private File map(final Path dir, final String name, final int size, final long content) throws IOException {
		final byte[] bytes = new byte[size];
		new Random(content).nextBytes(bytes);
		System.arraycopy(new byte[] { 'H', 'M', '3', 'W' }, 0, bytes, 0, 4);
		java.util.Arrays.fill(bytes, 4, 512, (byte) 0);
		System.arraycopy(new byte[] { 'M', 'P', 'Q', 0x1A, 32, 0, 0, 0 }, 0, bytes, 512, 8);
		Files.createDirectories(dir);
		return Files.write(dir.resolve(name), bytes).toFile();
	}

	/** What is done to a room for a while, by its players and by its network, comes from the seed. */
	private void restless(final long seed) throws IOException {
		final Random random = new Random(seed * 7919);
		final Room room = new Room(seed);
		final Path own = room.dir.resolve("maps");
		final File[] maps = { map(own, "One.w3x", 60_000, seed), map(own, "Two.w3x", 200_000, seed + 1000),
				map(own, "The Third (4).w3x", 30_000, seed + 2000) };
		final boolean hostsGo = random.nextBoolean();
		final Guest first = room.host(maps[0]);
		first.machine.radio(3, 10, 0.03);
		int number = 1;
		final long begun = room.net.now();
		while ((room.net.now() - begun) < 40_000) {
			final List<Guest> here = room.here();
			final Guest who = here.isEmpty() ? null : here.get(random.nextInt(here.size()));
			final Guest host = here.stream().filter(Guest::hosts).findFirst().orElse(null);
			if (who == null) {
				return;
			}
			if (here.stream().anyMatch(g -> g.setup != null)) {
				break;
			}
			switch (random.nextInt(18)) {
			case 0:
			case 1:
			case 2:
				if ((here.size() < 6) && (number < 14) && (host != null)) {
					final Guest g = room.guest("P" + number++);
					g.machine.radio(random.nextInt(20), random.nextInt(40), random.nextInt(4) * 0.05);
					g.machine.doubled = 0.1;
					g.machine.overtaken = 0.1;
					room.say(g.name + " joins " + host.name);
					g.join(new InetSocketAddress(host.machine.address,
							host.ownHost.port() == 0 ? host.client.standbyPort() : host.ownHost.port()));
				}
				break;
			case 3:
				if ((who != host) && (random.nextInt(3) == 0)) {
					who.leaves();
				}
				break;
			case 4:
			case 5:
			case 6:
				if (who.lobby != null) {
					final SlotInfo seat = who.seat();
					who.client.slotRequest(seat == null || random.nextInt(3) == 0 ? random.nextInt(6) : seat.index,
							random.nextInt(5), random.nextInt(4), random.nextInt(12), 50 + (10 * random.nextInt(6)));
				}
				break;
			case 7:
			case 8:
				who.client.setReady(random.nextInt(4) != 0);
				break;
			case 9:
				who.client.slotRequest(random.nextBoolean() ? LanProtocol.REQUEST_OBSERVER : LanProtocol.REQUEST_REFEREE,
						0, 0, 0, 100);
				break;
			case 10:
				if (host == first) {
					final File next = maps[random.nextInt(3)];
					room.say("map " + next.getName() + " "
							+ host.ownHost.changeMap(host.maps.describe(next), next, 2 + random.nextInt(5), false));
				}
				break;
			case 11:
			case 12:
				if (host != null) {
					host.client.hostSlot(random.nextInt(5), random.nextInt(3), random.nextInt(3));
				}
				break;
			case 13:
				if (host != null) {
					host.client.hostSetup(random.nextInt(5), random.nextInt(5), random.nextInt(4), random.nextInt(12), 70);
				}
				break;
			case 14:
				if (host != null) {
					final LanData.Options o = new LanData.Options();
					o.gameName = "Game";
					o.observers = random.nextInt(4) == 0 ? LanProtocol.OBSERVERS_NONE : LanProtocol.OBSERVERS_REFEREES;
					host.client.hostOptions(o);
				}
				break;
			case 15:
				if ((who != host) || hostsGo) {
					final int ms = 500 + random.nextInt(12000);
					room.say(who.name + " is cut off for " + ms);
					who.machine.stop(ms);
				}
				break;
			case 16:
				if ((who != host) ? random.nextInt(4) == 0 : hostsGo && (random.nextInt(4) == 0)) {
					if (random.nextBoolean()) {
						who.dies();
					}
					else {
						who.leaves();
					}
				}
				break;
			default:
				if (host != null) {
					host.client.requestStart();
					if (random.nextInt(3) != 0) {
						room.run(random.nextInt(900));
						host.client.cancelCountdown();
					}
				}
				break;
			}
			room.run(random.nextInt(900));
		}
		for (final Guest g : room.guests) {
			if (!g.dead) {
				g.machine.radio(2, 3, 0);
			}
		}
		room.run(60_000);
		room.checkOneRoom();
		starts(room);
		for (int i = random.nextInt(4); i > 0; i--) {
			room.run(random.nextInt(800));
			final List<Guest> here = room.here();
			final Guest who = here.isEmpty() ? null : here.get(random.nextInt(here.size()));
			if (who == null) {
				return;
			}
			if (random.nextInt(4) == 0) {
				who.leaves();
			}
			else {
				final int ms = 300 + random.nextInt(9000);
				room.say(who.name + " is cut off for " + ms + " at the start");
				who.machine.stop(ms);
			}
		}
		room.run(60_000);
		if ((room.waiting().size() == 1) && room.guests.stream().anyMatch(g -> g.dead)) {
			// Cut off or not, it cannot know, and starts nothing alone for a while.
			room.waiting().get(0).leaves();
		}
		if (!room.waiting().isEmpty()) {
			room.checkOneRoom();
			starts(room);
		}
		room.until("everybody in the game", 200_000,
				() -> room.here().stream().allMatch(g -> g.go && (g.setup != null)));
		for (final Guest g : room.here()) {
			assertTrue(room.here().stream().anyMatch(h -> h.hosts() && (h.setup.seed == g.setup.seed)
					&& (h.client.participantId() == g.client.hostId())), g.name + " plays with no host" + room.state());
		}
	}

	private void starts(final Room room) throws IOException {
		if (room.waiting().stream().allMatch(g -> g.seat() == null)) {
			// a game of watchers alone does not start
			room.waiting().forEach(g -> g.page = Page.OUT);
			return;
		}
		final Guest host = room.waiting().stream().filter(Guest::hosts).findFirst().get();
		room.until("the maps", 30_000,
				() -> room.waiting().stream().allMatch(g -> g.mapState == LanClient.MAP_READY));
		room.waiting().forEach(g -> g.client.setReady(true));
		room.run(1000);
		host.client.requestStart();
	}

	@Test
	void aRestlessRoomSettlesAndItsGameStartsForAll() throws Exception {
		final List<String> failures = new ArrayList<String>();
		for (long seed = FIRST_SEED; seed < (FIRST_SEED + SEEDS); seed++) {
			try {
				restless(seed);
			}
			catch (final AssertionError | RuntimeException e) {
				failures.add("seed " + seed + ": " + e + (e instanceof RuntimeException
						? java.util.Arrays.asList(e.getStackTrace()).subList(0, 6).toString() : ""));
			}
		}
		assertTrue(failures.isEmpty(), failures.size() + " of " + SEEDS + "\n" + String.join("\n\n", failures));
	}

	/**
	 * In these the lobby fell in two, and either part lost everybody it knew of the other and took in new players; in
	 * the fourth one both hosts have the same number, in the last one the old host started alone meanwhile.
	 */
	@ParameterizedTest
	@ValueSource(longs = { 50470, 50508, 50527, 61661, 90494 })
	void twoPartsOfALobbyThatKnowNobodyOfEachOtherBecomeOneAgain(final long seed) throws Exception {
		restless(seed);
	}

	/** The host is on two networks: this guest reaches nobody but the host, and each of the others costs it seconds. */
	@Test
	void aGuestWhoseAppWasInTheBackgroundIsSoonBackWithItsHost() throws Exception {
		final Room room = new Room(6);
		room.seats = 12;
		final Guest host = room.host(map(room.dir.resolve("maps"), "One.w3x", 60_000, 1));
		host.machine.connect(TestNetwork.Kind.WIFI, 7, false);
		for (int i = 1; i <= 10; i++) {
			room.guest("P" + i).join();
		}
		final Guest last = room.guest("Last");
		final InetAddress home = last.machine.address;
		last.machine.connect(TestNetwork.Kind.WIFI, 7, true);
		last.machine.disconnect(home);
		room.run(3000);
		last.join(new InetSocketAddress(host.machine.address, room.address.getPort()));
		room.until("everybody", 10_000, () -> room.guests.stream().allMatch(g -> g.mapState == LanClient.MAP_READY));
		last.machine.stop(12_000);
		room.run(12_000);
		room.until("its seat", 10_000, () -> last.client.isConnected() && (last.seat() != null));
		room.run(1000);
		room.checkOneRoom();
	}

	/** One lobby after the other on the same devices, some on the one network, some on the other, the hosts on both. */
	@ParameterizedTest
	@ValueSource(longs = { 1, 2, 3, 4 })
	void anEveningOfLobbiesLeavesNothingBehind(final long first) throws Exception {
		final long seed = first + Long.getLong("lan.room.evening", 0);
		final Random random = new Random(seed * 104729);
		final TestNetwork net = new TestNetwork(seed);
		final Path dir = this.tmp.resolve("evening" + seed);
		final File[] maps = { map(dir.resolve("maps"), "One.w3x", 60_000, seed),
				map(dir.resolve("maps"), "Two.w3x", 200_000, seed + 1000),
				map(dir.resolve("maps"), "The Third (4).w3x", 30_000, seed + 2000) };
		final List<TestNetwork.Machine> devices = new ArrayList<TestNetwork.Machine>();
		for (int i = 0; i < 27; i++) {
			final TestNetwork.Machine device = net.machine();
			device.radio(2 + random.nextInt(8), random.nextInt(20), random.nextInt(3) * 0.01);
			if (i < 4) {
				final InetAddress home = device.address;
				device.connect(TestNetwork.Kind.WIFI, 7, false);
				device.address = home;
			}
			else if ((i % 2) == 0) {
				final InetAddress home = device.address;
				device.connect(TestNetwork.Kind.WIFI, 7, true);
				device.disconnect(home);
			}
			devices.add(device);
		}
		for (int number = 0; number < 8; number++) {
			final Room room = new Room(net, "evening" + seed);
			room.seats = number == 3 ? LanProtocol.MAX_SLOTS : 2 + random.nextInt(11);
			final int hosting = random.nextInt(4);
			final Guest anna = new Guest(room, "Anna", devices.get(hosting), dir.resolve("device" + hosting));
			room.guests.add(anna);
			anna.opens(maps[random.nextInt(3)]);
			room.until("the host in its lobby", 5000, () -> (anna.page == Page.LOBBY) && (anna.lobby != null));
			// only where all reach each other does another one take over while the host's app is in the background
			final boolean one = (number % 3) == 1;
			final int actions = number == 3 ? 90 : 40;
			for (int i = 0; i < actions; i++) {
				final List<Guest> here = room.here();
				final Guest who = here.get(random.nextInt(here.size()));
				final Guest host = here.stream().filter(Guest::hosts).findFirst().orElse(null);
				if (host == null) {
					room.run(500);
					continue;
				}
				switch (random.nextInt(number == 3 ? 14 : 10)) {
				case 0:
					if (who != host) {
						who.leaves();
					}
					break;
				case 1:
					final File next = maps[random.nextInt(3)];
					host.ownHost.changeMap(host.maps.describe(next), next,
							number == 3 ? LanProtocol.MAX_SLOTS : 2 + random.nextInt(11), false);
					break;
				case 2:
				case 3:
					host.client.hostSlot(random.nextInt(room.seats), random.nextInt(3), random.nextInt(3));
					break;
				case 4:
					who.machine.stop(500 + random.nextInt((who != host) || one ? 9000 : 2500));
					break;
				case 5:
					if (who != host) {
						who.dies();
						who.closes();
					}
					break;
				default:
					final int device = random.nextInt(devices.size());
					final boolean other = (device >= 4) && ((device % 2) == 0);
					if (here.stream().noneMatch(g -> g.machine == devices.get(device)) && !(one && other)) {
						devices.get(device).stop(0);
						final Guest g = new Guest(room, random.nextInt(3) == 0 ? "Anna" : "P" + device,
								devices.get(device), dir.resolve("device" + device));
						room.guests.add(g);
						g.join(new InetSocketAddress(host.machine.network.localAddresses().get(other ? 1 : 0),
								host.ownHost.port() == 0 ? host.client.standbyPort() : host.ownHost.port()));
					}
					break;
				}
				room.run(random.nextInt(900));
			}
			room.run(40_000);
			room.checkOneRoom();
			final Guest host = room.here().stream().filter(Guest::hosts).findFirst().get();
			for (final Guest g : room.here()) {
				if (g != host) {
					g.leaves();
					room.run(random.nextInt(300));
				}
			}
			room.run(40_000);
			room.checkOneRoom();
			host.leaves();
			room.run(1000);
			for (final TestNetwork.Machine device : devices) {
				assertEquals(0, device.listening(), "sockets after game " + number);
			}
			for (final Guest g : room.guests) {
				assertTrue(g.loops.isEmpty(), g.name + " after game " + number);
			}
			assertEquals(new ArrayList<Path>(), openFiles(dir.toRealPath()));
		}
	}

	private Room roomOf(final int guests) throws IOException {
		final Room room = new Room(5);
		room.host(map(room.dir.resolve("maps"), "One.w3x", 60_000, 1));
		for (int i = 1; i <= guests; i++) {
			final Guest g = room.guest("P" + i).join();
			room.until("the map of " + g.name, 10_000, () -> g.mapState == LanClient.MAP_READY);
			g.client.setReady(true);
		}
		room.run(500);
		return room;
	}

	/** The next host by the seats is cut off when the start is told, and the host leaves before that is back. */
	@ParameterizedTest
	@ValueSource(ints = { 2000, 3000, 4000, 5000, 6000, 7000, 8000, 12_000 })
	void aGameThatLoadsDoesNotEndInTheLobbyOfOneWhoMissedItsStart(final int cutOff) throws Exception {
		final Room room = roomOf(3);
		final Guest host = room.guests.get(0);
		for (final Guest g : room.guests) {
			g.config.autoLoad = false;
		}
		host.client.requestStart();
		room.run(500);
		room.guests.get(1).machine.stop(cutOff);
		room.run(1000);
		assertEquals(Page.LOADING, room.guests.get(2).page);
		assertEquals(Page.COUNTDOWN, room.guests.get(1).page);
		host.leaves();
		for (int i = 0; i < 30_000; i++) {
			room.tick();
			assertTrue(room.guests.get(2).page != Page.LOBBY && room.guests.get(3).page != Page.LOBBY,
					"back in a lobby" + room.state());
		}
		room.until("the one who missed the start", 60_000, () -> room.guests.get(1).setup != null);
		for (final Guest g : room.here()) {
			g.client.loaded();
		}
		room.until("the game", 60_000, () -> room.here().stream().allMatch(g -> g.go));
		assertEquals(1, room.here().stream().map(g -> g.setup.seed).distinct().count());
		assertNull(room.guests.get(1).end);
	}

	private static void bad(final Guest g) {
		g.machine.radio(20, 40, 0.1);
		g.machine.doubled = 0.1;
		g.machine.overtaken = 0.1;
	}

	private static void sameMap(final File expected, final Guest g) throws IOException {
		org.junit.jupiter.api.Assertions.assertArrayEquals(Files.readAllBytes(expected.toPath()),
				Files.readAllBytes(g.mapFile.toPath()), "the map of " + g.name);
	}

	@Test
	void ofTwoWhoComeAtOnceForTheLastSeatOneIsToldThatTheRoomIsFull() throws Exception {
		for (int seed = 0; seed < 30; seed++) {
			final Room room = new Room(100 + seed);
			room.host(map(room.dir.resolve("maps"), "One.w3x", 60_000, 1));
			room.guest("P1").join();
			room.guest("P2").join();
			room.until("the first three", 10_000, () -> room.guests.stream().allMatch(g -> g.page == Page.LOBBY));
			final Guest a = room.guest("P3");
			final Guest b = room.guest("P4");
			bad(a);
			bad(b);
			a.join();
			b.join();
			room.until("both answers", 30_000, () -> (a.page != Page.JOINING) && (b.page != Page.JOINING));
			room.run(5000);
			assertEquals(4, room.here().size(), room.state());
			final Guest out = a.page == Page.OUT ? a : b;
			assertEquals(LanProtocol.REJECT_FULL, out.reject.reason);
			room.checkOneRoom();
			// The seat that gets free is had by the one who tries again, from the same device.
			(out == a ? b : a).leaves();
			room.run(3000);
			final Guest again = room.guest(out.name + " again").join();
			room.until("the free seat", 10_000, () -> again.page == Page.LOBBY);
			room.run(3000);
			room.checkOneRoom();
		}
	}

	@Test
	void aProgramOfAnotherKindIsToldWhyOverABadNetworkAndLeavesNoSeatTaken() throws Exception {
		final Room room = roomOf(1);
		final int[] reasons = { LanProtocol.REJECT_VERSION, LanProtocol.REJECT_DATA };
		for (int i = 0; i < 2; i++) {
			final Guest g = room.guest("Other" + i);
			bad(g);
			if (i == 0) {
				g.config.engineVersion = "another";
			}
			else {
				g.config.dataChecksum = 99;
			}
			g.join();
			room.until("the refusal", 30_000, () -> g.page == Page.OUT);
			assertEquals(reasons[i], g.reject.reason, g.reject.text);
		}
		room.run(1000);
		room.checkOneRoom();
	}

	@Test
	void receiversOfDifferentSpeedGetTheMapThoughItIsBrokenOffAndChanged() throws Exception {
		for (int seed = 0; seed < 10; seed++) {
			final Room room = new Room(200 + seed);
			final Path own = room.dir.resolve("maps");
			final File one = map(own, "One.w3x", 3_000_000, seed);
			final File two = map(own, "Two.w3x", 900_000, seed + 50);
			final Guest host = room.host(one);
			final Guest quick = room.guest("Quick");
			final Guest slow = room.guest("Slow");
			slow.machine.radio(60, 60, 0.1);
			quick.join();
			slow.join();
			room.until("a seat", 10_000, () -> slow.page == Page.LOBBY);
			room.until("a part of the map", 60_000,
					() -> (slow.mapState == LanClient.MAP_DOWNLOADING) && (quick.mapState >= LanClient.MAP_DOWNLOADING));
			room.run(60 + (seed * 10));
			assertTrue(slow.mapState == LanClient.MAP_DOWNLOADING, "broken off too late" + room.state());
			slow.machine.stop(9000);
			room.until("the quick one's map", 60_000, () -> quick.mapState == LanClient.MAP_READY);
			sameMap(one, quick);
			assertTrue(slow.mapState != LanClient.MAP_READY, "waited for the slow one" + room.state());
			if ((seed % 2) == 0) {
				room.until("the slow one's map", 400_000, () -> slow.mapState == LanClient.MAP_READY);
				sameMap(one, slow);
			}
			host.ownHost.changeMap(host.maps.describe(two), two, 4, false);
			room.until("the other map", 400_000, () -> room.guests.stream()
					.allMatch(g -> (g.mapState == LanClient.MAP_READY) && (g.mapFile.length() == two.length())));
			sameMap(two, quick);
			sameMap(two, slow);
			room.run(1000);
			room.checkOneRoom();
			starts(room);
			room.until("the game", 60_000, () -> room.guests.stream().allMatch(g -> g.go));
		}
	}

	@Test
	void aMapWithUnusualLettersInItsNameArrivesUnderThatName() throws Exception {
		final String name = "\u0411\u0438\u0442\u0432\u0430 \u6226\u3044 \u00e9t\u00e9 (4).w3x";
		final String encoding = System.getProperty("sun.jnu.encoding", "UTF-8");
		assumeTrue(java.nio.charset.Charset.forName(encoding).newEncoder().canEncode(name), encoding);
		final Room room = new Room(7);
		final File map = map(room.dir.resolve("maps"), name, 300_000, 1);
		room.host(map);
		final Guest g = room.guest("P1");
		bad(g);
		g.join();
		room.until("the map", 60_000, () -> g.mapState == LanClient.MAP_READY);
		assertEquals(name, g.mapFile.getName());
		sameMap(map, g);
	}

	/** One takes its time, one leaves, one never gets done: the others wait for the first alone, and all start as one. */
	@Test
	void aSlowPlayerIsWaitedForAndOneWhoFailsToLoadIsNot() throws Exception {
		final Room room = roomOf(3);
		for (final Guest g : room.guests) {
			g.config.autoLoad = false;
		}
		final Guest host = room.guests.get(0);
		final Guest slow = room.guests.get(1);
		final Guest leaver = room.guests.get(2);
		final Guest stuck = room.guests.get(3);
		host.client.requestStart();
		room.until("loading", 10_000, () -> room.guests.stream().allMatch(g -> g.page == Page.LOADING));
		host.client.loaded();
		for (int percent = 0; percent < 100; percent += 20) {
			slow.client.loadProgress(percent);
			room.run(room.timings.loadTimeoutMs / 3);
			assertTrue(!host.go, "did not wait for the slow one at " + percent + room.state());
			if (percent == 20) {
				leaver.leaves();
			}
		}
		slow.client.loaded();
		room.until("the start without the one that is stuck", 2L * room.timings.loadTimeoutMs, () -> host.go && slow.go);
		// It gets done after all and comes into the running game.
		stuck.client.loaded();
		room.until("the late one", 30_000, () -> stuck.go);
		assertNull(stuck.end);
		assertEquals(host.setup.seed, stuck.setup.seed);
	}

	/** The devices of a game that is over have a room again, hosted by another of them, with the keys they still know. */
	@Test
	void theSameDevicesPlayAgainInAnotherRoom() throws Exception {
		final Room room = roomOf(2);
		final Guest host = room.guests.get(0);
		host.client.requestStart();
		room.until("the game", 30_000, () -> room.guests.stream().allMatch(g -> g.go));
		final long firstSeed = host.setup.seed;
		final List<Guest> before = new ArrayList<Guest>(room.guests);
		before.forEach(Guest::leaves);
		room.run(2000);
		for (final Guest g : before) {
			assertTrue(g.loops.isEmpty(), g.name);
		}
		final Room second = new Room(6);
		final Guest again = second.host(before.get(1).mapFile);
		for (int i = 0; i < 2; i++) {
			second.guest("P" + i).join();
		}
		second.until("the maps", 20_000, () -> second.guests.stream().allMatch(g -> g.mapState == LanClient.MAP_READY));
		starts(second);
		second.until("the second game", 30_000, () -> second.guests.stream().allMatch(g -> g.go));
		assertTrue(again.setup.seed != firstSeed);
		assertEquals(1, second.guests.stream().map(g -> g.setup.seed).distinct().count());
	}

	/** The guest types the address as the host's device shows it, without the interface. */
	@Test
	void aMapIsSentInANetworkWithIPv6Only() throws Exception {
		final Room room = new Room(3);
		final Guest host = room.guest("Host");
		final Guest guest = room.guest("Guest");
		host.machine.hasOnlyIPv6(0);
		guest.machine.hasOnlyIPv6(0);
		host.opens(map(room.dir.resolve("maps"), "One.w3x", 300_000, 1));
		guest.join(new InetSocketAddress(
				LanAddress.of(LanAddress.text(host.machine.address), null, guest.machine.network), room.address.getPort()));
		room.until("the map", 30_000, () -> guest.mapState == LanClient.MAP_READY);
		starts(room);
		room.until("the game", 30_000, () -> host.go && guest.go);
	}

	/** Nobody of the others answers any more: the lobby is the last one's, who may fill it again or start. */
	@Test
	void whoIsLeftAloneInALobbyWhoseHostDiedStartsAfterAWhile() throws Exception {
		final Room room = roomOf(1);
		final Guest left = room.guests.get(1);
		room.guests.get(0).dies();
		final long since = room.net.now();
		while (!left.go && ((room.net.now() - since) < 200_000)) {
			room.run(200);
			pressStart(room);
		}
		assertTrue(left.go, room.state());
		assertTrue((room.net.now() - since) > 100_000, "it may as well be cut off itself");
		assertTrue((room.net.now() - since) < 150_000, "waited " + (room.net.now() - since));
	}

	/** The host is gone while the next one by the seats still gets the map, which another one has. */
	@Test
	void whoHasNotTheMapYetDoesNotTakeOverTheLobby() throws Exception {
		for (final boolean dies : new boolean[] { false, true }) {
			final Room room = new Room(dies ? 5 : 6);
			final Guest host = room.host(map(room.dir.resolve("maps"), "One.w3x", 6_000_000, 1));
			final Guest slow = room.guest("Slow");
			slow.machine.speed = 100;
			slow.join();
			room.until("a seat", 10_000, () -> slow.page == Page.LOBBY);
			final Guest quick = room.guest("Quick").join();
			room.until("the map of one", 30_000, () -> quick.mapState == LanClient.MAP_READY);
			assertEquals(LanClient.MAP_DOWNLOADING, slow.mapState);
			if (dies) {
				host.dies();
			}
			else {
				host.leaves();
			}
			slow.machine.speed = 0;
			room.until("the map of the other", 60_000, () -> slow.mapState == LanClient.MAP_READY);
			room.run(1000);
			assertTrue(quick.hosts(), room.state());
			room.checkOneRoom();
			starts(room);
			room.until("the game", 30_000, () -> room.here().size() == 2 && room.here().stream().allMatch(g -> g.go));
		}
	}

	/** Whoever finds itself host of a lobby has everybody ready and presses the start. */
	private static void pressStart(final Room room) {
		for (final Guest g : room.here()) {
			if ((g.page == Page.LOBBY) && (g.setup == null)) {
				g.client.setReady(true);
				if (g.hosts()) {
					g.client.requestStart();
				}
			}
		}
	}

	@Test
	void whoMissedTheStartDoesNotStartAGameOfItsOwnInTheOldLobby() throws Exception {
		for (final int who : new int[] { 1, 3 }) {
			for (final int cutOff : new int[] { 6000, 9000, 13_500, 20_000, 30_000, 70_000 }) {
				final Room room = roomOf(3);
				room.guests.get(0).client.requestStart();
				room.run(500);
				room.guests.get(who).machine.stop(cutOff);
				for (int i = 0; i < ((cutOff + 40_000) / 200); i++) {
					room.run(200);
					pressStart(room);
				}
				for (final Guest g : room.guests) {
					assertTrue(g.go && (g.setup.seed == room.guests.get(0).setup.seed), g.name + " after " + cutOff + room.state());
				}
			}
		}
	}

	@Test
	void aLobbyWhoseHostIsGoneStillStarts() throws Exception {
		final Room left = roomOf(1);
		left.guests.get(0).leaves();
		final Room dead = roomOf(2);
		dead.guests.get(0).dies();
		for (final Room room : new Room[] { left, dead }) {
			LanRoomTest.this.time.net = room.net;
			for (int i = 0; i < 200; i++) {
				room.run(200);
				pressStart(room);
			}
			assertTrue(room.here().stream().allMatch(g -> g.go), room.state());
		}
	}
}
