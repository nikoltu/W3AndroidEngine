package com.etheller.warsmash.lan;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;

import net.warsmash.lan.LanGameSetup;
import net.warsmash.lan.client.LanClient;
import net.warsmash.lan.host.LanHost;
import net.warsmash.lan.protocol.LanMessages;
import net.warsmash.lan.protocol.LanProtocol;
import net.warsmash.lan.protocol.LanTimings;
import net.warsmash.lan.transport.LanDiscovery;
import net.warsmash.lan.transport.LanLoop;

/**
 * A LAN game of real hosts, clients and turn managers over a {@link TestNetwork}, played by a clock moved by hand: the
 * same seed gives the same game, a minute of it takes a moment, and what the players feel of the network is measured.
 */
final class LanTestGame {
	private static final long MILLI = 1_000_000L;
	private static final double STEP = 50;
	private static final int FRAME = 16;
	private static final int MAX_STEPS_PER_FRAME = 3;
	private static final int EXTRA_STEP_BUDGET = 3;
	/** Steps further apart than this are a game that stands: a step is due every 50 ms, a frame every 16. */
	private static final int STANDS_AFTER = 85;

	/** As the launcher does while its page is shown. */
	private static final int SEARCH_MS = 2500;
	/** A radio that was silent for seconds and then loses a packet hides a game from the first two or three. */
	private static final int SEARCHES = 8;

	final TestNetwork net;
	final List<Player> players = new ArrayList<Player>();
	private final Random random;
	final LanTimings timings = new LanTimings();
	LanHost host;
	InetSocketAddress address;
	/** Whether the host announces the game and the others look for it, instead of knowing its address. */
	boolean announced;
	int seats = 12;
	/** The name the game is announced with and looked for by; null when there is only one game. */
	String name;
	/** The device of a player, a new one unless told otherwise. */
	java.util.function.IntFunction<TestNetwork.Machine> devices = number -> LanTestGame.this.net.machine();
	/** Whether the players give orders. */
	boolean orders = true;
	/** Whether what is measured counts. */
	private boolean measuring;
	private long measuredFrom;

	/** The game a player's device plays. */
	interface Played extends LockstepTurnManager.Game {
		void step();

		/** What it was like, from its start on: the same on every device. */
		List<Long> states();
	}

	/** Makes the game of a player, one of numbers when nothing else is said. */
	java.util.function.Function<Player, Played> worlds = World::new;
	/** Told of each game that begins, also the one that takes the place of a dropped one. */
	java.util.function.Consumer<Player> begun = player -> {
	};
	/** Gives the orders of a player, instead of those the game counts. */
	java.util.function.Consumer<Player> gives;

	/** One device: its network threads, its game and its player. */
	final class Player {
		final int number;
		final TestNetwork.Machine machine;
		final List<LanLoop> loops = new ArrayList<LanLoop>();
		LanClient client;
		/** Where the game was announced. */
		InetSocketAddress foundAt;
		LanMessages.LobbyState lobby;
		private LanDiscovery announcing;
		LockstepTurnManager manager;
		private Played world;
		/** What the waiting window knows, or null for a player without one. */
		LanPlay windows;
		/** The host this device has, also one it became. */
		LanHost ownHost;
		/** No frame is made until then, and with {@link #frozen} the network threads stand still too. */
		long awayUntil;
		boolean frozen;
		/** How much this device's clock has jumped. */
		long clockAhead;
		/** The player has left the game; the device may still have to hand it over. */
		boolean over;
		private boolean closing;
		LanGameSetup setup;
		/** What the player joins as, a {@link LanProtocol} ROLE_. */
		int role = LanProtocol.ROLE_PLAYER;
		boolean go;
		boolean gone;
		String end;
		/** The delay of each participant's link as this player was told it last. */
		Map<Integer, Integer> links = new HashMap<Integer, Integer>();
		/** What the watchers said, as this player was told it. */
		final List<String> chats = new ArrayList<String>();
		int desyncs;
		LanMessages.Desync desync;
		/** As the session keeps them; null for none. */
		LanStateDumps dumps;
		int reconnects;
		int restarts;
		/** What the device needs for a step. */
		int stepMillis = 2;
		/** What it needs to draw a picture. */
		int drawMillis;
		private long busyUntil;
		private long lastFrame;
		private double time;
		private long nextOrder;
		private int orderNumber;
		private int appliedOrders;
		String wrongOrder;
		final Map<Integer, Long> given = new HashMap<Integer, Long>();
		long lastStep;
		final List<Long> delays = new ArrayList<Long>();
		long stood;
		int stands;
		long longest;
		private long[] traffic;

		Player(final int number) {
			this.number = number;
			this.machine = LanTestGame.this.devices.apply(number);
		}

		LanLoop loop(final String name) throws IOException {
			final LanLoop loop = new LanLoop(name, LanTestGame.this.timings, this.machine.provider,
					() -> LanTestGame.this.net.now() + this.clockAhead);
			loop.setNetwork(this.machine.network);
			this.loops.add(loop);
			return loop;
		}

		void join() throws IOException {
			final LanClient.Config c = new LanClient.Config();
			c.playerName = "P" + this.number;
			c.wantedRole = this.role;
			c.autoAck = false;
			c.autoLoad = true;
			c.turnEvents = false;
			c.autoCaughtUp = false;
			c.reconnectMs = LanTestGame.this.timings.reconnectMs;
			c.canHost = this.machine.network::isNetworkAvailable;
			if (this.number > 0) {
				c.hostTemplate = hostConfig();
			}
			else {
				c.ownHost = LanTestGame.this.host;
				c.templateOnceGuest = hostConfig();
			}
			this.client = new LanClient(loop("client " + this.number), c, new LanClient.Listener() {
				@Override
				public void onLobby(final LanMessages.LobbyState l) {
					Player.this.lobby = l;
				}

				@Override
				public void onKicked(final String reason) {
					// as the app, which ends its session
					Player.this.over = true;
					Player.this.client.close();
				}

				@Override
				public void onPromoted(final LanHost promoted) {
					Player.this.ownHost = promoted;
					if (LanTestGame.this.announced) {
						announce(promoted);
					}
				}

				@Override
				public void onChat(final LanMessages.Chat chat) {
					Player.this.chats.add(chat.text);
					tell(play -> play.onWatcherChat(chat.from, chat.channel, chat.text));
				}

				@Override
				public void onStart(final LanGameSetup s) {
					Player.this.setup = s;
				}

				@Override
				public void onGo() {
					if (Player.this.manager == null) {
						play();
					}
					Player.this.go = true;
				}

				@Override
				public void onReconnected() {
					Player.this.reconnects++;
					tell(LanPlay::onReconnected);
				}

				@Override
				public void onReconnecting() {
					tell(play -> play.onReconnecting(Player.this.client.hasLeftItsNetwork()));
				}

				@Override
				public void onLag(final List<net.warsmash.lan.protocol.LanData.LagEntry> entries) {
					tell(play -> play.onLag(entries));
				}

				@Override
				public void onDelays(final Map<Integer, Integer> delays) {
					Player.this.links = delays;
				}

				@Override
				public void onLagEnd() {
					tell(LanPlay::onLagEnd);
				}

				@Override
				public void onMigrating() {
					tell(LanPlay::onMigrating);
				}

				@Override
				public void onHostChanged(final int newHost, final int firstTurn) {
					tell(play -> play.onHostChanged(newHost));
				}

				@Override
				public void onResync(final int kind, final int tick) {
					Player.this.restarts++;
					if ((Player.this.windows != null) && (kind == LanProtocol.RESYNC_GIVE_UP)) {
						Player.this.windows.onResync(kind, tick);
						return;
					}
					if (Player.this.dumps != null) {
						// the manager drops the game as it does in the engine
						Player.this.manager.setRestarter(() -> {
						});
						Player.this.windows.onResync(kind, tick);
						Player.this.manager.getLatestCompletedTurn();
					}
					play();
				}

				@Override
				public void onOtherGivenUp(final int participant) {
					tell(play -> play.onOtherGivenUp(participant));
				}

				@Override
				public void onNoResult() {
					tell(LanPlay::onNoResult);
				}

				@Override
				public void onDesync(final LanMessages.Desync d) {
					Player.this.desyncs++;
					Player.this.desync = d;
					if (Player.this.dumps != null) {
						Player.this.dumps.onDesync(d, Player.this.setup, Player.this.client.participantId());
					}
				}

				@Override
				public void onDisconnected(final String reason) {
					Player.this.end = reason;
					tell(play -> play.onDisconnected(reason, Player.this.client.hasLostItsLink()));
				}
			});
			if (this.number == 0) {
				final LanHost own = LanTestGame.this.host;
				own.setOnGaveWay(() -> {
					if (own.wentTo() != null) {
						this.client.ownHostWent(new InetSocketAddress(InetAddress.getLoopbackAddress(),
								LanTestGame.this.address.getPort()), own.wentTo());
					}
				});
			}
			if (LanTestGame.this.announced) {
				c.discovery = loop -> new LanDiscovery(loop, this.machine.network);
			}
			if (LanTestGame.this.announced && (this.number > 0)) {
				this.foundAt = search();
				this.client.connect(this.foundAt);
				return;
			}
			this.client.connect(this.number == 0
					? new InetSocketAddress(InetAddress.getLoopbackAddress(), LanTestGame.this.address.getPort())
					: LanTestGame.this.address);
		}

		/** As the session does for a host of this device, also for one that took the game over. */
		private void announce(final LanHost made) {
			if (this.announcing == null) {
				this.announcing = new LanDiscovery(this.loops.get(0), this.machine.network);
				try {
					this.announcing.open();
				}
				catch (final IOException e) {
					throw new IllegalStateException(e);
				}
			}
			made.setDiscovery(this.announcing);
		}

		/** Looks for the game as the launcher does; null when it is not found in time. */
		private InetSocketAddress search() throws IOException {
			final LanLoop loop = loop("search " + this.number);
			final LanDiscovery discovery = new LanDiscovery(loop, this.machine.network);
			discovery.open();
			for (int i = 0; (i < SEARCHES * SEARCH_MS) && (found(discovery) == null); i++) {
				if ((i % SEARCH_MS) == 0) {
					discovery.search();
				}
				LanTestGame.this.net.tick();
				LanTestGame.this.watches.run();
				LanTestGame.this.turnLoops();
			}
			final LanDiscovery.Found found = found(discovery);
			if (found == null) {
				throw new AssertionError("P" + this.number + " finds no game");
			}
			discovery.close();
			this.loops.remove(loop);
			return new InetSocketAddress(found.address, found.info.tcpPort);
		}

		private LanDiscovery.Found found(final LanDiscovery discovery) {
			return discovery.games().stream().filter(found -> (LanTestGame.this.name == null)
					|| LanTestGame.this.name.equals(found.info.gameName)).findFirst().orElse(null);
		}

		private void tell(final java.util.function.Consumer<LanPlay> news) {
			if (this.windows != null) {
				news.accept(this.windows);
			}
		}

		/** The player leaves the game from its menu; a host hands it over first. */
		void quit() {
			this.over = true;
			this.client.leave(LanProtocol.LEAVE_QUIT);
			if (this.ownHost == null) {
				return;
			}
			if (this.ownHost.hasOtherPlayersInGame()) {
				this.ownHost.retire(() -> {
				});
			}
			else {
				// as the session does that nobody is left in
				this.loops.forEach(LanLoop::shutdown);
				this.loops.clear();
			}
		}

		/** The player is done with the game, and the session closes when it may, as {@link LanSession#retire} has it. */
		void endsSession() {
			this.over = true;
			this.client.leave(LanProtocol.LEAVE_QUIT);
			final Runnable closer = () -> this.closing = true;
			if ((this.ownHost != null) && this.ownHost.hasOtherPlayersInGame()) {
				this.ownHost.retire(closer);
			}
			else if ((this.ownHost != null) || !this.client.leaveWaits(closer)) {
				closer.run();
			}
		}

		/** The device is switched off. */
		void dies() {
			this.gone = true;
			this.machine.stop(Long.MAX_VALUE);
		}

		/** The device does nothing for so long; {@code frozen}, not even its network threads. */
		void standsStill(final long ms, final boolean frozen) {
			this.awayUntil = LanTestGame.this.net.now() + ms;
			this.frozen = frozen;
		}

		private boolean isAway() {
			return LanTestGame.this.net.now() < this.awayUntil;
		}

		Played world() {
			return this.world;
		}

		private void play() {
			this.world = LanTestGame.this.worlds.apply(this);
			this.manager = new LockstepTurnManager(LanStorm.turnsOf(this.client), this.world, 100,
					() -> (LanTestGame.this.net.now() + this.clockAhead) * MILLI);
			LanTestGame.this.begun.accept(this);
		}

		private void frame() {
			final long now = LanTestGame.this.net.now();
			if (!this.go || this.gone || this.over || isAway() || (now < this.busyUntil) || ((now - this.lastFrame) < FRAME)) {
				return;
			}
			if (this.lastFrame == 0) {
				this.lastFrame = now - FRAME;
				this.lastStep = now;
			}
			if (LanTestGame.this.gives != null) {
				LanTestGame.this.gives.accept(this);
			}
			else if (LanTestGame.this.orders && (now >= this.nextOrder)) {
				this.nextOrder = now + 200 + LanTestGame.this.random.nextInt(400);
				giveOrder();
			}
			this.time += now - this.lastFrame;
			this.lastFrame = now;
			if (this.world.simPaused()) {
				this.time = 0;
				this.manager.whilePaused();
				return;
			}
			final int before = this.world.tick();
			// as the viewer makes the steps of a frame
			final boolean catchingUp = this.client.isCatchingUp();
			int most = catchingUp ? 64 : MAX_STEPS_PER_FRAME;
			while ((catchingUp || (this.time >= STEP)) && (most-- > 0) && !this.world.simPaused()
					&& (this.manager.getLatestCompletedTurn() >= this.world.tick()) && !this.world.simPaused()) {
				this.time = Math.max(0, this.time - STEP);
				step();
			}
			if ((this.time > (STEP * 3)) || (most < 0)) {
				this.time = 0;
			}
			for (int extra = this.manager.extraSteps(); (extra > 0) && !this.world.simPaused(); extra--) {
				if ((this.manager.getLatestCompletedTurn() < this.world.tick()) || this.world.simPaused()) {
					break;
				}
				if (((this.world.tick() - before) * this.stepMillis) >= EXTRA_STEP_BUDGET) {
					this.manager.extraStepsLeftOut();
					break;
				}
				step();
			}
			this.busyUntil = now + ((this.world.tick() - before) * (long) this.stepMillis) + this.drawMillis;
		}

		private void step() {
			final long now = LanTestGame.this.net.now();
			final long gap = now - this.lastStep;
			if (LanTestGame.this.measuring && (gap > STANDS_AFTER)) {
				this.stands++;
				this.stood += gap - (long) STEP;
				this.longest = Math.max(this.longest, gap - (long) STEP);
			}
			this.lastStep = now;
			this.world.step();
			this.manager.turnCompleted(this.world.tick());
		}

		/** One order the game counts. */
		void giveOrder() {
			this.given.put(++this.orderNumber, LanTestGame.this.net.now());
			new LanCommandSender(command -> this.client.sendCommand(command)).issuePointOrder(1, 2, this.orderNumber,
					this.number, 0, false);
		}

		private void applied(final int order) {
			if (order != ++this.appliedOrders) {
				this.wrongOrder = "order " + order + " came as number " + this.appliedOrders;
			}
			final Long since = this.given.remove(order);
			if ((since != null) && LanTestGame.this.measuring) {
				this.delays.add(LanTestGame.this.net.now() - since);
			}
		}

		private long[] counters() {
			return new long[] { this.machine.packetsOut, this.machine.bytesOut, this.machine.packetsIn,
					this.machine.bytesIn };
		}
	}

	/** A world of one number, which every order and every step changes. */
	private final class World implements Played {
		private final Player owner;
		private long state = 1;
		private int tick;
		private final List<Long> states = new ArrayList<Long>();

		World(final Player owner) {
			this.owner = owner;
		}

		private void mix(final long value) {
			this.state = ((this.state ^ value) * 0x9E3779B97F4A7C15L) + 0x632BE5ABL;
			this.state ^= this.state >>> 29;
		}

		@Override
		public List<Long> states() {
			return this.states;
		}

		@Override
		public void step() {
			this.tick++;
			mix(this.tick);
			this.states.add(this.state);
		}

		@Override
		public int tick() {
			return this.tick;
		}

		@Override
		public int checksum() {
			return (int) (this.state ^ (this.state >>> 32));
		}

		@Override
		public boolean ended() {
			return false;
		}

		@Override
		public CPlayerUnitOrderListener player(final int slot) {
			return (CPlayerUnitOrderListener) Proxy.newProxyInstance(LanTestGame.class.getClassLoader(),
					new Class<?>[] { CPlayerUnitOrderListener.class }, (proxy, method, args) -> {
						mix(slot);
						mix(method.getName().hashCode());
						mix(Arrays.deepHashCode(args));
						if (method.getName().equals("issuePointOrder") && ((Float) args[3] == this.owner.number)) {
							this.owner.applied((Integer) args[2]);
						}
						return null;
					});
		}

		@Override
		public int slotOf(final int participant) {
			return this.owner.setup.participant(participant).slot;
		}
	}

	LanTestGame(final long seed) {
		this(seed, new TestNetwork(seed));
	}

	/** One of several games of the same network. */
	LanTestGame(final long seed, final TestNetwork net) {
		this.net = net;
		this.random = new Random(seed * 31);
	}

	/** Who may watch, a {@link LanProtocol} OBSERVERS_. */
	int observers = LanProtocol.OBSERVERS_NONE;

	private LanHost.Config hostConfig() {
		final LanHost.Config c = new LanHost.Config();
		c.map.name = "Test.w3x";
		c.map.size = 1000;
		c.maxSlots = this.seats;
		if (this.name != null) {
			c.options.gameName = this.name;
		}
		c.countdownMs = 100;
		c.options.observers = this.observers;
		c.commandValidator = new LanCommandValidator();
		return c;
	}

	/** The first player hosts, the others join; {@code radios} is told each as it comes, before it says a word. */
	LanTestGame begin(final int count, final java.util.function.Consumer<Player> radios) throws IOException {
		return lobby(count, radios).start();
	}

	/** The first half of {@link #begin}: everybody is in the lobby. */
	LanTestGame lobby(final int count, final java.util.function.Consumer<Player> radios) throws IOException {
		for (int i = 0; i < count; i++) {
			final Player p = new Player(i);
			radios.accept(p);
			if (i == 0) {
				this.host = new LanHost(p.loop("host"), hostConfig());
				p.ownHost = this.host;
				this.address = new InetSocketAddress(p.machine.address, this.host.open());
				if (this.announced) {
					p.announce(this.host);
				}
			}
			this.players.add(p);
			p.join();
			until("P" + i + " in the lobby or refused", 60000, () -> p.client.isConnected() || (p.end != null));
			if (!p.client.isConnected()) {
				// every packet of the first five seconds was lost: the player is told and chooses the game again
				assertEquals("connect failed: connect timed out", p.end);
				p.end = null;
				p.join();
				until("P" + i + " in the lobby", 60000, () -> p.client.isConnected());
			}
		}
		return this;
	}

	/** One more comes to the lobby; whether it is let in shows later. */
	Player joins() throws IOException {
		final Player p = new Player(this.players.size());
		p.machine.radio(3, 5, 0);
		this.players.add(p);
		p.join();
		return p;
	}

	/** Whether everybody is in one and the same lobby. */
	boolean together() {
		final int owner = this.players.get(0).client.hostId();
		for (final Player p : this.players) {
			if (!p.client.isConnected() || (p.client.hostId() != owner) || (p.lobby.slots.stream()
					.filter(slot -> slot.kind == LanProtocol.SLOT_HUMAN).count() != this.players.size())) {
				return false;
			}
		}
		return true;
	}

	LanTestGame start() throws IOException {
		final LanClient owner = this.players.stream().map(p -> p.client)
				.filter(c -> c.hostId() == c.participantId()).findFirst().get();
		for (final Player p : this.players) {
			p.client.setReady(true);
		}
		run(2000);
		owner.requestStart();
		until("the start", 60000, () -> this.players.stream().allMatch(p -> p.go || p.gone));
		return this;
	}

	void until(final String what, final long ms, final java.util.function.BooleanSupplier done) throws IOException {
		final long end = this.net.now() + ms;
		while (!done.getAsBoolean()) {
			if (this.net.now() >= end) {
				throw new AssertionError("waited " + ms + " ms for " + what);
			}
			tick();
		}
	}

	/** Told of every millisecond. */
	Runnable watches = () -> {
	};

	void run(final long ms) throws IOException {
		for (final long end = this.net.now() + ms; this.net.now() < end;) {
			tick();
		}
	}

	private void turnLoops() throws IOException {
		for (final Player p : this.players) {
			for (final LanLoop loop : new ArrayList<LanLoop>(p.loops)) {
				loop.turnOnce();
			}
			if (p.closing) {
				p.closing = false;
				p.loops.forEach(LanLoop::shutdown);
				p.loops.clear();
			}
		}
	}

	/** What is left of this game goes on while another one of its network moves the clock. */
	void goesOnBeside() throws IOException {
		turnLoops();
	}

	private void tick() throws IOException {
		this.net.tick();
		this.watches.run();
		for (final Player p : this.players) {
			if (p.gone || (p.frozen && p.isAway())) {
				continue;
			}
			p.frame();
			for (final LanLoop loop : p.loops) {
				loop.turnOnce();
			}
		}
	}

	LanTestGame measure(final long ms) throws IOException {
		beginMeasuring();
		run(ms);
		this.measuring = false;
		return this;
	}

	void beginMeasuring() {
		this.measuring = true;
		this.measuredFrom = this.net.now();
		for (final Player p : this.players) {
			p.traffic = p.counters();
			p.delays.clear();
			p.stood = 0;
			p.stands = 0;
			p.longest = 0;
		}
	}

	/** Every player's game went through the same states as far as it has come. */
	void checkSameGame() {
		final Player first = this.players.stream().filter(p -> !p.gone).findFirst().get();
		for (final Player p : this.players) {
			if (p.gone) {
				continue;
			}
			final int both = Math.min(p.world.states().size(), first.world.states().size());
			if (!p.world.states().subList(0, both).equals(first.world.states().subList(0, both))) {
				throw new AssertionError("P" + p.number + " plays another game");
			}
			if ((p.desyncs + p.restarts) > 0) {
				throw new AssertionError("P" + p.number + ": " + p.desyncs + " differences, " + p.restarts + " restarts");
			}
			if (p.wrongOrder != null) {
				throw new AssertionError("P" + p.number + ": " + p.wrongOrder);
			}
			if (p.end != null) {
				throw new AssertionError("P" + p.number + " is out: " + p.end);
			}
		}
	}

	/** What the players of this measuring felt, those of {@code who}. */
	Felt felt(final java.util.function.Predicate<Player> who) {
		final List<Long> delays = new ArrayList<Long>();
		final Felt f = new Felt();
		final double seconds = (this.net.now() - this.measuredFrom) / 1000.0;
		int count = 0;
		for (final Player p : this.players) {
			if (!who.test(p)) {
				continue;
			}
			count++;
			delays.addAll(p.delays);
			f.stood += p.stood;
			f.stands += p.stands;
			f.longest = Math.max(f.longest, p.longest);
			final long[] traffic = p.counters();
			f.packets += ((traffic[0] - p.traffic[0]) + (traffic[2] - p.traffic[2])) / seconds;
			f.bytes += ((traffic[1] - p.traffic[1]) + (traffic[3] - p.traffic[3])) / seconds;
		}
		Collections.sort(delays);
		f.order = delays.isEmpty() ? 0 : delays.get(delays.size() / 2);
		f.late = delays.isEmpty() ? 0 : delays.get((delays.size() * 95) / 100);
		f.stood = (f.stood * 60) / (seconds * count);
		f.stands = (f.stands * 60) / (seconds * count);
		f.packets /= count;
		f.bytes /= count;
		return f;
	}

	static final class Felt {
		/** From an order to the step that has it: the middle, and what one in twenty is over; milliseconds. */
		long order;
		long late;
		/** How often and how long the game stood, in a minute; and the longest of it. */
		double stands;
		double stood;
		long longest;
		/** Both ways over the player's radio, in a second. */
		double packets;
		double bytes;

		@Override
		public String toString() {
			return String.format(Locale.ROOT, "%4d | %4d | %5.1f | %6.0f | %5d | %4.0f | %5.1f", this.order, this.late,
					this.stands, this.stood, this.longest, this.packets, this.bytes / 1000);
		}
	}

	Player player(final int number) {
		return this.players.get(number);
	}
}
