package com.etheller.warsmash.lan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Random;
import java.util.TreeMap;
import java.util.Map;
import java.util.function.Consumer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.warsmash.WarsmashGdxMapScreen;
import com.etheller.warsmash.lan.ui.LanWindowText;
import com.etheller.warsmash.launcher.GameResult;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.RecordedGames;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.ReplayRecording;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.ChecksumSteps;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.StepBenchWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameCache;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameCacheSync;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandHost;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandRecorder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerGameResult;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerScore;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;

import net.warsmash.lan.protocol.LanProtocol;

/**
 * LAN games of the real simulation with a player or a network that fails: the others play on in the same game, their
 * wait ends, what the leaver had is dealt with once and alike, and the recording of each plays to its end.
 */
class LanRealGameTest {
	private static final int INTERVAL = 100;
	private static final int UNITS = 4;

	@TempDir
	Path folder;
	private final List<Match> matches = new ArrayList<Match>();
	/** The device whose games all go astray at a step, and that step; each later game so many steps later. */
	private int odd = -1;
	private int oddFrom;
	private int oddLater;

	@AfterEach
	void restoreDisk() {
		// an open recording could not be deleted on Windows
		for (final Match match : this.matches) {
			for (final Integer number : new ArrayList<Integer>(match.recordings.keySet())) {
				match.close(number, false);
			}
		}
		CGameCache.setDisk(null);
	}

	/** The map: some fighters for each player, and a script that hands a leaver's units to the next player. */
	private static final class Battle {
		private final CSimulation game;
		private final List<List<CUnit>> units = new ArrayList<List<CUnit>>();
		/** The players whose leaving the script heard of, in that order. */
		private final List<Integer> left = new ArrayList<Integer>();

		Battle(final int players) {
			this(players, 0);
		}

		/** The map's script decides the game at the second {@code decided}: the last player has lost it. */
		Battle(final int players, final int decided) {
			try {
				final StepBenchWorld world = new StepBenchWorld();
				this.game = world.game;
				for (int i = 0; i < players; i++) {
					final CPlayer player = this.game.getPlayer(i);
					player.setController(CMapControl.USER);
					player.setSlotState(CPlayerSlotState.PLAYING);
					player.addEvent(new Leaves(player));
					final List<CUnit> own = new ArrayList<CUnit>();
					for (int n = 0; n < UNITS; n++) {
						own.add(world.unit((n % 2) == 0 ? StepBenchWorld.SOLDIER : StepBenchWorld.ARCHER, i,
								1000 + ((i % 2) * 900) + (n * 90), 1000 + ((i / 2) * 900)));
					}
					this.units.add(own);
				}
				if (decided > 0) {
					final CTimer end = new CTimer() {
						@Override
						public void onFire(final CSimulation simulation) {
							for (int i = 0; i < players; i++) {
								final CPlayer player = simulation.getPlayer(i);
								if (player.getSlotState() == CPlayerSlotState.PLAYING) {
									final boolean lost = i == (players - 1);
									player.setRemovedResult(lost ? CPlayerGameResult.DEFEAT : CPlayerGameResult.VICTORY);
									if (lost) {
										player.setSlotState(CPlayerSlotState.LEFT);
										player.setPlayerState(simulation, CPlayerState.OBSERVER, 1);
									}
								}
							}
						}
					};
					end.setTimeoutTime(decided);
					end.start(this.game);
				}
			}
			catch (final IOException e) {
				throw new IllegalStateException(e);
			}
		}

		private final class Leaves extends CPlayerEvent {
			private final int player;

			Leaves(final CPlayer player) {
				super(null, player, null, JassGameEventsWar3.EVENT_PLAYER_LEAVE, null);
				this.player = player.getId();
			}

			@Override
			public void fire(final CPlayer unused, final TriggerExecutionScope scope) {
				Battle.this.left.add(this.player);
				for (int i = 1; i < Battle.this.units.size(); i++) {
					final int heir = (this.player + i) % Battle.this.units.size();
					if (Battle.this.game.getPlayer(heir).getSlotState() == CPlayerSlotState.PLAYING) {
						for (final CUnit unit : new ArrayList<CUnit>(Battle.this.game.getUnits())) {
							if (unit.getPlayerIndex() == this.player) {
								unit.changeOwner(Battle.this.game, heir, true);
							}
						}
						return;
					}
				}
			}
		}
	}

	/** Who has won, lost or left and the numbers of the score screen, which the checksum of the game leaves out. */
	private static String results(final CSimulation game, final int players) {
		final StringBuilder all = new StringBuilder();
		for (int slot = 0; slot < players; slot++) {
			final CPlayer player = game.getPlayer(slot);
			all.append(slot).append(' ').append(player.getRemovedResult()).append(' ').append(player.getSlotState());
			for (final CPlayerScore score : CPlayerScore.VALUES) {
				all.append(' ').append(player.getScore(score));
			}
			all.append('\n');
		}
		return all.toString();
	}

	/** The battle as the turn manager of a LAN game plays it. */
	private static final class Played implements LanTestGame.Played {
		private final LanTestGame.Player owner;
		private final Battle battle;
		private final List<Long> states = new ArrayList<Long>();
		private final List<Integer> results = new ArrayList<Integer>();
		private final Map<Integer, CPlayerUnitOrderListener> appliers = new TreeMap<Integer, CPlayerUnitOrderListener>();
		/** What the players said, signalled and paused, with the step. */
		private final List<String> heard = new ArrayList<String>();
		private boolean paused;
		private boolean astray;
		private int astrayAt = -1;

		Played(final LanTestGame.Player owner, final int players, final int decided) {
			this.owner = owner;
			this.battle = new Battle(players, decided);
			this.battle.game.setPlayerCommandHost(new CPlayerCommandHost() {
				@Override
				public void clickDialogButton(final int player, final int dialog, final int button) {
				}

				@Override
				public void setGamePaused(final int player, final boolean paused) {
					Played.this.paused = paused;
					heard(player, paused ? "pauses" : "goes on");
				}

				@Override
				public void minimapSignal(final int player, final float x, final float y) {
					heard(player, "signals " + (int) x);
				}

				@Override
				public void chatMessage(final int player, final int recipient, final int recipientPlayer,
						final String message) {
					heard(player, "says to " + recipient + "/" + recipientPlayer + " " + message);
				}

				private void heard(final int player, final String what) {
					Played.this.heard.add(tick() + " " + player + " " + what);
				}
			});
		}

		@Override
		public void step() {
			this.battle.game.update();
			if (this.astray || (tick() == this.astrayAt)) {
				this.astray = false;
				this.battle.game.getPlayer(0).setGold(777);
			}
			this.states.add((long) checksum());
			this.results.add(results(this.battle.game, this.battle.units.size()).hashCode());
		}

		@Override
		public List<Long> states() {
			return this.states;
		}

		@Override
		public int tick() {
			return this.battle.game.getGameTurnTick();
		}

		@Override
		public int checksum() {
			return SimulationChecksum.compute(this.battle.game);
		}

		@Override
		public ChecksumSteps checksumSteps(final int interval) {
			return SimulationChecksum.sliced(interval);
		}

		@Override
		public boolean ended() {
			return false;
		}

		@Override
		public boolean simPaused() {
			return this.paused;
		}

		@Override
		public CPlayerUnitOrderListener player(final int named) {
			// a referee's pause is given from the seat nobody plays
			final int slot = named >= LanProtocol.WATCHER_SLOT_BASE ? this.battle.units.size() : named;
			return this.appliers.computeIfAbsent(slot, s -> new CPlayerCommandRecorder(this.battle.game, s,
					new CPlayerUnitOrderExecutor(this.battle.game, s)));
		}

		@Override
		public void note(final int slot, final String note) {
			if (slot >= 0) {
				player(slot).syncData(CGameCacheSync.PREFIX, note);
			}
		}

		@Override
		public int slotOf(final int participant) {
			return this.owner.setup.participant(participant).slot;
		}
	}

	/** A game with players who look at the waiting window and give orders. */
	private final class Match {
		private final LanTestGame game;
		private final int count;
		private final Random random;
		private final Map<Integer, ReplayRecording> recordings = new TreeMap<Integer, ReplayRecording>();
		private final Map<Integer, List<File>> files = new TreeMap<Integer, List<File>>();
		private final long[] nextOrder;
		/** What each player read, each text once, and when it stood there first and last. */
		private final List<Map<String, long[]>> read = new ArrayList<Map<String, long[]>>();
		private final List<List<String>> told = new ArrayList<List<String>>();
		private long since;
		/** The second in which the map's script decides the game, 0 for never. */
		private int decided;
		/** Whether the players go on without the missing as soon as they may. */
		private boolean votes = true;

		Match(final long seed, final int count) {
			this.game = new LanTestGame(seed);
			this.count = count;
			this.random = new Random(seed * 13);
			this.nextOrder = new long[count];
			for (int i = 0; i < count; i++) {
				this.read.add(new java.util.LinkedHashMap<String, long[]>());
				this.told.add(new ArrayList<String>());
			}
			this.game.worlds = player -> {
				final Played played = new Played(player, count, this.decided);
				if (player.number == LanRealGameTest.this.odd) {
					played.astrayAt = LanRealGameTest.this.oddFrom + (player.restarts * LanRealGameTest.this.oddLater);
				}
				return played;
			};
			this.game.begun = this::begun;
			this.game.gives = this::play;
			this.game.watches = this::look;
			LanRealGameTest.this.matches.add(this);
		}

		private LanTestGame.Player player(final int number) {
			return this.game.players.get(number);
		}

		private Battle battle(final int number) {
			return ((Played) player(number).world()).battle;
		}

		private int slot(final int number) {
			final LanTestGame.Player p = player(number);
			return p.setup.participant(p.client.participantId()).slot;
		}

		Match begin() throws IOException {
			lobby();
			this.game.start();
			this.game.run(3000);
			mark();
			return this;
		}

		void lobby() throws IOException {
			this.game.lobby(this.count, p -> p.machine.radio(4, 6, 0));
		}

		/** What is measured and read from now on counts. */
		void mark() {
			this.since = this.game.net.now();
			this.game.beginMeasuring();
			this.read.forEach(Map::clear);
			this.told.forEach(List::clear);
		}

		private void begun(final LanTestGame.Player p) {
			final CSimulation simulation = ((Played) p.world()).battle.game;
			TestObjects.set(p.manager, "simulation", simulation);
			p.windows = new LanPlay(p.setup, p.client.participantId(), p.client.timings(), p.client::vote,
					this.game.net::now);
			if (p.client.hostId() != p.windows.currentHost()) {
				p.windows.onHostChanged(p.client.hostId());
			}
			p.windows.idle();
			p.manager.setPlay(p.windows);
			p.manager.setStateDumps(p.dumps);
			try {
				close(p.number, false);
				final List<File> own = this.files.computeIfAbsent(p.number, n -> new ArrayList<File>());
				final File file = LanRealGameTest.this.folder
						.resolve(this.game.net.hashCode() + " " + p.number + " " + own.size() + ".wsr").toFile();
				own.add(file);
				final ReplayRecording recording = RecordedGames.record(simulation, file, INTERVAL,
						p.manager.checksumSteps());
				this.recordings.put(p.number, recording);
				p.manager.setRecording(recording);
			}
			catch (final IOException e) {
				throw new IllegalStateException(e);
			}
		}

		private void close(final int number, final boolean kept) {
			final ReplayRecording recording = this.recordings.remove(number);
			if (recording != null) {
				if (!kept) {
					recording.doNotSave();
				}
				recording.gameEnded();
				recording.close();
			}
		}

		private LanCommandSender sender(final LanTestGame.Player p) {
			return new LanCommandSender(command -> p.client.sendCommand(command));
		}

		private void play(final LanTestGame.Player p) {
			final long now = this.game.net.now();
			if ((p.role != LanProtocol.ROLE_PLAYER) || (now < this.nextOrder[p.number]) || p.client.isCatchingUp()) {
				return;
			}
			this.nextOrder[p.number] = now + 200 + this.random.nextInt(600);
			final CUnit unit = battle(p.number).units.get(slot(p.number)).get(this.random.nextInt(UNITS));
			for (final CAbility ability : unit.getAbilities()) {
				if (ability instanceof CAbilityMove) {
					sender(p).issuePointOrder(unit.getHandleId(), ability.getHandleId(), OrderIds.smart,
							900 + this.random.nextInt(1800), 900 + this.random.nextInt(1800), false);
				}
			}
		}

		void pause(final int number, final boolean pause) {
			sender(player(number)).setGamePaused(pause);
		}

		private void look() {
			final long now = this.game.net.now();
			if ((now % 50) != 0) {
				return;
			}
			for (final LanTestGame.Player p : this.game.players) {
				if ((p.windows == null) || p.gone || p.over || (now < p.awayUntil)) {
					continue;
				}
				for (String line; (line = p.windows.pollMessage()) != null;) {
					this.told.get(p.number).add(line);
				}
				final LanPlay.Window w = p.windows.window();
				if (w == null) {
					continue;
				}
				final String text = LanWindowText.of(w).replaceAll("\\|[cC][0-9a-fA-F]{8}|\\|[rR]", "")
						.replaceAll("[0-9]+ ?(s\\b|%)", "#").replace("|n", " / ");
				this.read.get(p.number).computeIfAbsent(text, t -> new long[] { now - this.since, 0 })[1] = now - this.since;
				if (this.votes && w.canContinue()) {
					p.windows.continueWithout();
				}
			}
		}

		void run(final long ms) throws IOException {
			this.game.run(ms);
		}

		/** Whoever is told of a wait is told whose it is, and of nobody else. */
		void waitsOnlyFor(final int missing) {
			for (final LanTestGame.Player p : this.game.players) {
				if (stays(p)) {
					for (final String text : this.read.get(p.number).keySet()) {
						assertFalse(text.replace("P" + missing + " - ", "").matches(".*P[0-9] - .*"),
								"P" + p.number + " reads " + text);
					}
				}
			}
		}

		/** Nobody's game stood for longer than this. */
		void nobodyWaitedLongerThan(final long ms) {
			for (final LanTestGame.Player p : this.game.players) {
				if (stays(p)) {
					assertTrue(longest(p.number) <= ms, toString());
				}
			}
		}

		void allRead(final String line, final int... except) {
			for (final LanTestGame.Player p : this.game.players) {
				if (stays(p) && Arrays.stream(except).noneMatch(n -> n == p.number)) {
					assertTrue(this.told.get(p.number).contains(line), "P" + p.number + " " + this);
				}
			}
		}

		private boolean stays(final LanTestGame.Player p) {
			return !p.gone && !p.over;
		}

		/** The players who are still there play the same running game, and these are the ones who left it, in that order. */
		void playOn(final int... leavers) throws IOException {
			final Map<Integer, Integer> before = new TreeMap<Integer, Integer>();
			for (final LanTestGame.Player p : this.game.players) {
				if (stays(p)) {
					before.put(p.number, p.world().tick());
				}
			}
			run(5000);
			final List<Integer> expected = new ArrayList<Integer>();
			for (final int leaver : leavers) {
				expected.add(slot(leaver));
			}
			Played first = null;
			for (final LanTestGame.Player p : this.game.players) {
				if (!stays(p)) {
					continue;
				}
				final String who = "P" + p.number + " " + this;
				assertEquals(null, p.end, who);
				assertTrue(p.world().tick() >= (before.get(p.number) + 90), who + " stands at " + p.world().tick());
				final Played played = (Played) p.world();
				assertFalse(played.simPaused(), who);
				assertEquals(expected, played.battle.left, who);
				for (int slot = 0; slot < this.count; slot++) {
					assertEquals(expected.contains(slot) ? CPlayerSlotState.LEFT : CPlayerSlotState.PLAYING,
							played.battle.game.getPlayer(slot).getSlotState(), who + " slot " + slot);
				}
				if (first == null) {
					first = played;
				}
				else {
					final int both = Math.min(first.states.size(), played.states.size());
					assertEquals(first.states.subList(0, both), played.states.subList(0, both), who);
				}
			}
			assertNotNull(first);
			for (final LanTestGame.Player p : this.game.players) {
				if ((p.world() != null) && (p.world().tick() > 0) && !((p.windows != null) && p.windows.isGivenUp())) {
					final Played played = (Played) p.world();
					final int both = Math.min(first.results.size(), played.results.size());
					assertEquals(first.results.subList(0, both), played.results.subList(0, both), "results of P" + p.number);
				}
			}
		}

		/** The recordings of these players play from the first step to the last with the same checksums. */
		void replaysPlay(final int... players) throws IOException {
			for (final int number : players) {
				final Battle last = battle(number);
				close(number, true);
				final List<File> own = this.files.get(number);
				final CReplay replay;
				try (InputStream in = new FileInputStream(own.get(own.size() - 1))) {
					replay = CReplay.read(in);
				}
				final Battle again = new Battle(this.count, this.decided);
				final CReplayPlayer player = new CReplayPlayer(replay, again.game, SimulationChecksum.sliced(INTERVAL));
				while (player.canStep()) {
					player.beforeStep();
					again.game.update();
					player.afterStep();
				}
				assertEquals(last.game.getGameTurnTick(), again.game.getGameTurnTick(), "P" + number);
				assertEquals(-1, player.getDesyncTick(), "P" + number + " " + player.report());
				assertTrue(player.getChecksumsCompared() > 0);
				assertEquals(SimulationChecksum.compute(last.game), SimulationChecksum.compute(again.game));
				assertEquals(last.left, again.left);
				assertEquals(results(last.game, this.count), results(again.game, this.count));
			}
		}

		long longest(final int number) {
			return this.game.felt(p -> p.number == number).longest;
		}

		@Override
		public String toString() {
			final StringBuilder all = new StringBuilder();
			for (final LanTestGame.Player p : this.game.players) {
				all.append("\n  P").append(p.number).append(p.gone ? " (gone)" : p.over ? " (left)" : "").append(" at ")
						.append(p.world() == null ? -1 : p.world().tick()).append(", stood ").append(longest(p.number))
						.append(" ms, reads");
				this.read.get(p.number).forEach((text, at) -> all.append(" [").append(at[0]).append("-").append(at[1])
						.append(" ").append(text).append("]"));
				all.append(", is told ").append(this.told.get(p.number)).append(p.end == null ? "" : ", end " + p.end);
			}
			return all.toString();
		}

		void print(final String what) {
			System.out.println("LAN game: " + what + this);
		}
	}

	/** A far way is the one player's trouble: the others' game goes on at its pace, however long the way is. */
	@Test
	void aPlayerWithALongDelay() throws IOException {
		for (final int delay : new int[] { 100, 300, 1000, 3000 }) {
			final Match m = new Match(delay, 3).begin();
			m.player(2).machine.radio(delay, delay / 10, 0);
			m.run(20000);
			final int before = m.player(0).world().tick();
			m.mark();
			m.run(20000);
			m.print("late by " + delay);
			assertTrue((m.player(0).world().tick() - before) >= 390, m.toString());
			assertEquals(0, Math.max(m.longest(0), m.longest(1)), m.toString());
			m.playOn();
			m.replaysPlay(0, 1, 2);
		}
	}

	/** An app in the background answers later and later: that is no far way, and the wait for it is one wait. */
	@Test
	void answersThatComeLaterFromOneWhoDoesNotPlay() throws IOException {
		final Match m = new Match(42, 3).begin();
		final int before = m.player(0).world().tick();
		m.player(2).client.appState(LanProtocol.APP_BACKGROUND);
		m.run(20);
		m.player(2).standsStill(40000, false);
		for (int i = 1; i <= 12; i++) {
			m.player(2).machine.radio(i * 200, 0, 0);
			m.run(2500);
			assertTrue((m.player(0).world().tick() - before) <= 25, m.toString());
		}
		m.run(3500);
		m.print("the answers come later and later");
		m.waitsOnlyFor(2);
		m.allRead("P2 is absent.", 2);
	}

	@Test
	void packetsLostDoubledAndOutOfOrder() throws IOException {
		for (int seed = 0; seed < 3; seed++) {
			final Match m = new Match(seed, 3).begin();
			for (final LanTestGame.Player p : m.game.players) {
				p.machine.radio(10, 20, seed == 2 ? 0.1 : 0.03);
				p.machine.doubled = 0.3;
				p.machine.overtaken = 0.3;
			}
			m.run(40000);
			m.print("disorder " + seed);
			m.nobodyWaitedLongerThan(2000);
			m.playOn();
			m.replaysPlay(0, 1, 2);
		}
	}

	/** The one with the call finds the game where it left it, or the others a new host when it was theirs. */
	@Test
	void aPhoneCall() throws IOException {
		for (final int who : new int[] { 2, 0 }) {
			for (final boolean frozen : new boolean[] { false, true }) {
				final Match m = new Match(20 + who, 3).begin();
				m.player(who).client.appState(LanProtocol.APP_BACKGROUND);
				m.run(20);
				m.player(who).standsStill(20000, frozen);
				m.run(20000);
				m.player(who).client.appState(LanProtocol.APP_FOREGROUND);
				m.run(25000);
				m.print("away for 20 s: P" + who + (frozen ? " frozen" : ""));
				m.waitsOnlyFor(who);
				m.nobodyWaitedLongerThan(21000);
				m.playOn();
				m.replaysPlay(0, 1, 2);
			}
		}
	}

	/** The line is there for as long as the game goes at the slow device's pace, and not for a moment's work. */
	@Test
	void everyoneReadsWhoseDeviceTheGameGoesSlowerFor() throws IOException {
		final Match m = new Match(130, 3).begin();
		m.player(2).standsStill(400, false);
		m.run(10000);
		assertTrue(m.read.stream().allMatch(Map::isEmpty), m.toString());
		m.player(2).stepMillis = 75;
		m.run(30000);
		for (int number = 0; number < 3; number++) {
			assertEquals("[Waiting for P2 (slow device)]", m.read.get(number).keySet().toString());
		}
		m.player(2).stepMillis = 2;
		m.run(15000);
		m.mark();
		m.run(5000);
		assertTrue(m.read.stream().allMatch(Map::isEmpty), m.toString());
		m.playOn();
		m.replaysPlay(0, 1, 2);
	}

	/** A device that is heard and plays nothing is slow, one that is not heard has no good connection. */
	@Test
	void whoIsWaitedForIsNamedWithTheReason() throws IOException {
		for (final boolean frozen : new boolean[] { false, true }) {
			final Match m = new Match(131, 3).begin();
			m.votes = false;
			m.player(1).standsStill(4500, frozen);
			m.run(10000);
			for (final int number : new int[] { 0, 2 }) {
				assertEquals("[Waiting for players… / P1 - " + (frozen ? "bad connection" : "slow device") + " - #]",
						m.read.get(number).keySet().toString());
			}
			m.mark();
			m.playOn();
			assertTrue(m.read.stream().allMatch(Map::isEmpty), m.toString());
		}
	}

	@Test
	void aPlayerLeaves() throws IOException {
		final Match m = new Match(31, 3).begin();
		m.player(1).quit();
		m.run(5000);
		m.print("leaves");
		m.allRead("P1 has left the game.");
		m.nobodyWaitedLongerThan(0);
		m.playOn(1);
		m.replaysPlay(0, 1, 2);
	}

	/** Whoever only dropped can come back for three minutes: till then its units stay its own, and the script hears of no leaving. */
	@Test
	void aPlayersDeviceDies() throws IOException {
		final Match m = new Match(32, 3).begin();
		m.player(1).dies();
		m.run(80000);
		m.print("dies");
		m.waitsOnlyFor(1);
		m.allRead("P1 is absent.");
		m.nobodyWaitedLongerThan(31000);
		m.playOn();
		m.replaysPlay(0, 2);
	}

	/** After three minutes the script hears that it has left, whether the host or another, and so does it on its return. */
	@Test
	void whoIsGoneForLongHasLeft() throws IOException {
		for (final int who : new int[] { 1, 0 }) {
			final Match m = new Match(120 + who, 3).begin();
			m.player(who).standsStill(200000, true);
			m.run(170000);
			assertTrue(m.battle(2).left.isEmpty(), m.toString());
			m.run(45000);
			m.print("away for 200 s: P" + who);
			m.allRead("P" + who + " has left the game.", who);
			assertTrue(m.player(who).windows.window().hostLost, m.toString());
			assertEquals("quit", ended(m.player(who)).result);
			m.player(who).over = true;
			m.playOn(who);
			m.replaysPlay(0, 1, 2);
		}
	}

	/** Of two one wins, and it is the one whose network still works. */
	@Test
	void whoseNetworkIsGoneForLongHasLostToTheOnlyOpponent() throws IOException {
		for (final int who : new int[] { 1, 0 }) {
			final Match m = new Match(124 + who, 2).begin();
			m.votes = false;
			m.player(who).machine.disconnect(m.player(who).machine.address);
			m.run(200000);
			m.print("without a network: P" + who);
			assertEquals("quit", ended(m.player(who)).result);
			assertTrue(m.battle(who).left.isEmpty(), m.toString());
			assertEquals(Arrays.asList(m.slot(who)), m.battle(1 - who).left);
			assertEquals(null, m.player(1 - who).end);
			m.replaysPlay(1 - who);
		}
	}

	@Test
	void theOnlyOpponentsDeviceDies() throws IOException {
		final Match m = new Match(38, 2).begin();
		m.votes = false;
		m.player(1).dies();
		m.run(63000);
		assertTrue(m.player(0).windows.window().canClaim(), m.toString());
		m.player(0).windows.claimVictory();
		m.run(2000);
		m.print("the only opponent dies");
		m.waitsOnlyFor(1);
		m.playOn(1);
		m.replaysPlay(0);
	}

	@Test
	void aPlayerDropsWhileLoading() throws IOException {
		for (final boolean loaded : new boolean[] { false, true }) {
			final Match m = new Match(33, 3);
			m.lobby();
			m.mark();
			m.game.watches = () -> {
				m.look();
				final LanTestGame.Player p = m.player(2);
				if (!p.gone && (p.setup != null) && (loaded == (p.manager != null))) {
					p.dies();
				}
			};
			m.game.start();
			m.run(90000);
			m.print("drops while loading, loaded " + loaded);
			m.waitsOnlyFor(2);
			m.allRead("P2 is absent.");
			m.nobodyWaitedLongerThan(31000);
			m.playOn();
			m.replaysPlay(0, 1);
		}
	}

	@Test
	void theHostGoes() throws IOException {
		for (final boolean dies : new boolean[] { false, true }) {
			final Match m = new Match(34, 3).begin();
			if (dies) {
				m.player(0).dies();
			}
			else {
				m.player(0).quit();
			}
			m.run(80000);
			m.print("the host " + (dies ? "dies" : "leaves"));
			m.waitsOnlyFor(0);
			m.allRead(dies ? "P0 is absent." : "P0 has left the game.");
			m.allRead("P1 is now the host.", 1);
			m.nobodyWaitedLongerThan(dies ? 16000 : 1500);
			m.playOn(dies ? new int[0] : new int[] { 0 });
			m.replaysPlay(1, 2);
		}
	}

	/** The others are ahead of the one far away by the turns on their way to it when the host goes. */
	@Test
	void theHostGoesWhileAPlayerIsFarAway() throws IOException {
		for (final boolean dies : new boolean[] { false, true }) {
			for (final int far : new int[] { 1, 2 }) {
				final Match m = new Match(39, 4).begin();
				m.player(far).machine.radio(1500, 100, 0);
				m.run(20000);
				if (dies) {
					m.player(0).dies();
				}
				else {
					m.player(0).quit();
				}
				m.run(80000);
				m.print("the host goes, far away: P" + far + ", dies " + dies);
				m.playOn(dies ? new int[0] : new int[] { 0 });
				m.replaysPlay(1, 2, 3);
			}
		}
	}

	@Test
	void twoLeaveInOneTurn() throws IOException {
		for (final int[] two : new int[][] { { 1, 2 }, { 0, 3 } }) {
			final Match m = new Match(35, 4).begin();
			for (final int who : two) {
				m.player(who).quit();
			}
			m.run(15000);
			m.print("two leave " + Arrays.toString(two));
			m.nobodyWaitedLongerThan(two[0] == 0 ? 1500 : 0);
			final List<Integer> order = m.battle(two[0] == 0 ? 1 : 0).left;
			assertEquals(2, order.size(), m.toString());
			m.playOn(order.get(0) == m.slot(two[0]) ? two : new int[] { two[1], two[0] });
			m.replaysPlay(two[0] == 0 ? new int[] { 1, 2 } : new int[] { 0, 3 });
		}
	}

	/** What happened while a link was cut is news to the one who had it cut. */
	@Test
	void aPlayerLeavesWhileAnothersLinkIsCut() throws IOException {
		final Match m = new Match(41, 4).begin();
		// the window learns at such a step that the game is behind: one of the missed ones before P1 leaves
		do {
			m.player(2).machine.stop(0);
			m.run(1050);
			m.player(2).machine.stop(8000);
			m.run(500);
		}
		while (!LanRejoin.progressDue(m.player(2).world().tick() + 5));
		m.player(1).quit();
		m.run(20000);
		m.print("P1 leaves while the link of P2 is cut");
		assertEquals(1, m.player(2).reconnects);
		m.allRead("P1 has left the game.");
		m.playOn(1);
		m.replaysPlay(0, 2, 3);
	}

	/** Also the host, and the one whose pause it is, which any other can end. */
	@Test
	void aPauseWhileAnotherDrops() throws IOException {
		for (final int drops : new int[] { 2, 0, 1 }) {
			final Match m = new Match(36, 4).begin();
			m.pause(1, true);
			m.run(1000);
			assertTrue(m.player(3).world().simPaused());
			m.player(drops).dies();
			m.run(80000);
			assertTrue(m.player(3).world().simPaused());
			m.pause(3, false);
			m.run(5000);
			m.print("P1 pauses, dies: P" + drops);
			m.waitsOnlyFor(drops);
			m.allRead("P" + drops + " is absent.");
			m.playOn();
			m.replaysPlay(3);
		}
	}

	/** Whoever lost its link in a pause is counted in again while the pause lasts, so it can end it. */
	@Test
	void aCutLinkInAPause() throws IOException {
		final Match m = new Match(40, 3).begin();
		m.pause(1, true);
		m.run(1000);
		m.player(2).machine.stop(12000);
		m.run(20000);
		assertEquals(1, m.player(2).reconnects);
		assertTrue(m.player(2).world().simPaused());
		m.pause(2, false);
		m.run(3000);
		m.print("a cut link in a pause");
		m.waitsOnlyFor(2);
		m.playOn();
		m.replaysPlay(0, 1, 2);
	}

	/** The one that differs plays the game again from its start; the others go on meanwhile. */
	@Test
	void anotherChecksum() throws IOException {
		for (final int who : new int[] { 2, 0 }) {
			final Match m = new Match(37, 3).begin();
			((Played) m.player(who).world()).astray = true;
			m.run(40000);
			m.print("out of step: P" + who);
			assertEquals(1, m.player(who).restarts);
			m.nobodyWaitedLongerThan(200);
			m.playOn();
			m.replaysPlay(0, 1, 2);
		}
	}

	/**
	 * One difference of each kind on one device: the next checksum finds it, the log names the part, that device plays
	 * the game again from the start and nobody else waits for it.
	 */
	@Test
	void aDifferenceOfEachKindIsFoundNamedAndMendedWithoutAWaitForTheOthers() throws IOException {
		final Map<String, Consumer<Battle>> kinds = new LinkedHashMap<>();
		kinds.put("random", battle -> battle.game.getSeededRandom().nextInt());
		kinds.put("players", battle -> battle.game.getPlayer(1).setLumber(5));
		kinds.put("units", battle -> battle.units.get(1).get(0).setLife(battle.game, 17));
		kinds.put("order", battle -> Collections.swap(battle.game.getUnits(), 0, 1));
		kinds.put("pathing", battle -> {
			final CUnit unit = battle.units.get(0).get(1);
			for (final CAbility ability : unit.getAbilities()) {
				if (ability instanceof CAbilityMove) {
					new CPlayerUnitOrderExecutor(battle.game, 0).issuePointOrder(unit.getHandleId(),
							ability.getHandleId(), OrderIds.smart, 1500, 1500, false);
				}
			}
		});
		for (final Map.Entry<String, Consumer<Battle>> kind : kinds.entrySet()) {
			final Match m = new Match(37, 4).begin();
			m.mark();
			final int from = m.player(0).world().tick();
			kind.getValue().accept(m.battle(2));
			for (int ms = 0; (m.player(0).desync == null) && (ms < 20000); ms += 20) {
				m.run(20);
			}
			assertNotNull(m.player(0).desync, kind.getKey());
			final int until = m.player(0).world().tick();
			assertTrue((until - from) <= (2 * INTERVAL), kind.getKey() + " found after " + (until - from) + " steps");
			m.run(20000);
			for (int number = 0; number < 4; number++) {
				final LanTestGame.Player p = m.player(number);
				final String log = LanDesyncReport.text(p.desync, p.setup, p.client.participantId());
				assertTrue(log.contains("different: " + kind.getKey()), log);
				assertTrue(log.contains(": player " + (m.slot(2) + 1) + "\n"), log);
				assertEquals(number == 2 ? 1 : 0, p.restarts, kind.getKey() + " P" + number);
			}
			assertEquals(0, Math.max(m.longest(0), Math.max(m.longest(1), m.longest(3))), m.toString());
			m.playOn();
		}
	}

	/** Two players, a computer on the third seat, an observer and a referee. */
	@Test
	void thoseWhoWatchSeeTheSameGameToItsEnd() throws IOException {
		final Match m = new Match(51, 4);
		m.game.seats = 3;
		m.game.observers = LanProtocol.OBSERVERS_REFEREES;
		m.game.lobby(4, p -> {
			p.role = p.number < 2 ? LanProtocol.ROLE_PLAYER
					: p.number == 2 ? LanProtocol.ROLE_OBSERVER : LanProtocol.ROLE_REFEREE;
			p.machine.radio(4, 6, 0);
		});
		m.player(0).client.hostSlot(2, LanProtocol.ACTION_COMPUTER, 1);
		m.run(1000);
		m.game.start();
		m.run(3000);
		m.mark();
		m.player(2).client.chat(LanProtocol.CHAT_OBSERVERS, "among us");
		m.player(3).client.chat(LanProtocol.CHAT_ALL, "to all");
		m.run(1000);
		for (int number = 0; number < 4; number++) {
			final List<String> lines = new ArrayList<String>();
			for (LanPlay.WatcherChat line; (line = m.player(number).windows.pollChat()) != null;) {
				lines.add(line.name + ": " + line.text);
			}
			assertEquals(List.of(number == 3 ? "P2: among us" : "P3: to all"),
					lines, "P" + number);
		}

		m.pause(3, true);
		m.run(1000);
		for (int number = 0; number < 4; number++) {
			assertTrue(m.player(number).world().simPaused(), "P" + number);
		}
		m.pause(3, false);
		m.run(1000);
		m.mark();

		// the observer's device goes astray: nobody else waits
		m.battle(2).game.getPlayer(1).setLumber(5);
		m.run(20000);
		for (int number = 0; number < 4; number++) {
			assertEquals(number == 2 ? 1 : 0, m.player(number).restarts, "P" + number);
		}
		assertEquals(0, Math.max(m.longest(0), Math.max(m.longest(1), m.longest(3))), m.toString());
		m.playOn();

		// the player who stays hosts before those who watch do, and after the last one these see on
		m.player(0).quit();
		m.run(10000);
		for (int number = 1; number < 4; number++) {
			assertEquals(m.player(1).client.participantId(), m.player(number).client.hostId(), "P" + number);
		}
		m.playOn(0);
		m.player(1).quit();
		m.run(10000);
		for (int number = 2; number < 4; number++) {
			assertEquals(m.player(3).client.participantId(), m.player(number).client.hostId(), "P" + number);
		}
		m.playOn(0, 1);
	}

	/** What the launcher of this device is told of the game as it ends there now. */
	private static GameResult ended(final LanTestGame.Player p) {
		final CSimulation simulation = ((Played) p.world()).battle.game;
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(viewer, "simulation", simulation);
		TestObjects.set(viewer, "gameTurnManager", p.manager);
		TestObjects.set(viewer, "mapFileName", "Maps/Battle.w3x");
		TestObjects.set(viewer, "localPlayerIndex", p.setup.participant(p.client.participantId()).slot);
		final WarsmashGdxMapScreen screen = TestObjects.allocate(WarsmashGdxMapScreen.class);
		TestObjects.set(screen, "viewer", viewer);
		return (GameResult) TestObjects.call(screen, "readGameResult", new Class<?>[] { String.class },
				screen.localPlayerResult());
	}

	/**
	 * After the map has decided the game its end is shown to everybody: whatever each does then, the winners have won,
	 * who lost has lost and did not merely watch, and each has all the others as opponents.
	 */
	@Test
	void theHistoryOfEveryDeviceTellsTheSameEnd() throws IOException {
		for (int kind = 0; kind < 5; kind++) {
			final Match m = new Match(70 + kind, 4);
			m.decided = 10;
			m.begin();
			m.run(9000);
			final List<LanTestGame.Player> players = m.game.players;
			final Map<Integer, GameResult> results = new TreeMap<Integer, GameResult>();
			// by hand one after the other, the host first or last, all in the same moment, with a dead device between
			final int[][] order = { { 0, 1, 2, 3 }, { 3, 2, 1, 0 }, { 3, 2, 1, 0 }, { 1, 0, 3, 2 }, { 2, 3, 0, 1 } };
			for (final int number : order[kind]) {
				if ((kind >= 3) && (number == order[kind][1])) {
					players.get(number).dies();
				}
				results.put(number, ended(players.get(number)));
				if (!players.get(number).gone) {
					players.get(number).quit();
				}
				if (kind != 2) {
					m.run(4000);
				}
			}
			m.replaysPlay(0, 1, 2, 3);
			for (final LanTestGame.Player p : players) {
				final String who = "end " + kind + ", P" + p.number;
				final GameResult result = results.get(p.number);
				assertEquals(m.slot(p.number) == 3 ? "defeat" : "victory", result.result, who);
				assertEquals(GameResult.KIND_LAN, result.kind, who);
				assertFalse(result.observer, who + " played");
				final List<Integer> teams = new ArrayList<Integer>();
				result.opponents.forEach(o -> teams.add(o.color));
				assertEquals(3, teams.size(), who + " against " + teams);
			}
		}
	}

	/** Who leaves loses, unless the last opponent left before either knew of the other: then nobody has lost. */
	@Test
	void whoLeavesInTheMomentTheLastOpponentLeavesHasNotLost() throws IOException {
		for (final int first : new int[] { 0, 1 }) {
			for (final int apart : new int[] { 0, 30, 3000 }) {
				final Match m = new Match(90 + first, 2).begin();
				m.run(5000);
				for (final int number : new int[] { first, 1 - first }) {
					// the score screen is shown from here on, and the session ends after it
					m.player(number).over = true;
					m.player(number).client.leave(LanProtocol.LEAVE_QUIT);
					if (number == first) {
						m.run(apart);
					}
				}
				m.run(3000);
				for (final LanTestGame.Player p : m.game.players) {
					assertEquals(apart < 1000 ? GameResult.BROKEN_OFF : "quit", ended(p).result,
							"P" + p.number + ", P" + first + " first, " + apart + " ms apart");
					assertEquals(net.warsmash.lan.client.LanClient.LEFT_REASON, p.end);
				}
			}
		}
		final Match three = new Match(93, 3).begin();
		for (final int number : new int[] { 0, 1 }) {
			three.player(number).over = true;
			three.player(number).client.leave(LanProtocol.LEAVE_QUIT);
		}
		three.run(3000);
		assertEquals("quit", ended(three.player(0)).result);
		assertEquals("quit", ended(three.player(1)).result, "the third one plays on");
	}

	/** Neither the one whose game could not be kept in step nor the one left alone by that has won or lost. */
	@Test
	void aGameOfTwoThatCannotBeKeptInStepIsBrokenOffForBoth() throws IOException {
		this.odd = 1;
		this.oddFrom = 120;
		final Match m = new Match(94, 2).begin();
		m.run(60000);
		assertTrue(m.player(1).windows.isGivenUp());
		assertEquals(GameResult.BROKEN_OFF, ended(m.player(1)).result);
		assertEquals("quit", ended(m.player(0)).result, "who leaves meanwhile does so by choice");
		m.battle(0).game.getPlayer(m.slot(0)).setRemovedResult(CPlayerGameResult.VICTORY);
		assertEquals(GameResult.BROKEN_OFF, ended(m.player(0)).result);
	}

	/** The files of a device say which value of which object was another one, also compared with another device's. */
	@Test
	void theStatesKeptOfADifferenceNameTheUnitAndTheValue() throws Exception {
		final Match m = new Match(38, 3).begin();
		for (int number = 0; number < 3; number++) {
			m.player(number).dumps = new LanStateDumps(this.folder.resolve("states" + number).toFile());
			m.player(number).manager.setStateDumps(m.player(number).dumps);
		}
		// of an evening before
		for (final String old : new String[] { "state-20200101-200000-0000000a-00000100-later-140.txt.gz",
				"state-20200102-200000-0000000b-00000100-dropped-120.txt.gz" }) {
			assertTrue(this.folder.resolve("states2").toFile().isDirectory()
					|| this.folder.resolve("states2").toFile().mkdirs());
			java.nio.file.Files.write(this.folder.resolve("states2").resolve(old), new byte[1]);
		}
		for (int round = 1; round <= 3; round++) {
			final java.io.PrintStream err = System.err;
			final java.io.ByteArrayOutputStream log = new java.io.ByteArrayOutputStream();
			System.setErr(new java.io.PrintStream(log, true, "UTF-8"));
			m.nextOrder[0] = m.nextOrder[1] = m.nextOrder[2] = Long.MAX_VALUE;
			m.run(5000);
			final CUnit unit = m.battle(2).units.get(1).get(0);
			unit.setMana(40 + round);
			final int handle = unit.getHandleId();
			final int desyncs = m.player(2).desyncs;
			m.run(25000);
			assertEquals(desyncs + 1, m.player(2).desyncs);
			final List<List<File>> kept = new ArrayList<List<File>>();
			for (int number = 0; number < 3; number++) {
				final File states = this.folder.resolve("states" + number).toFile();
				final int files = number != 2 ? round : (3 * round) + Math.max(0, 3 - round);
				for (int i = 0; (i < 500) && ((LanStateDumps.kept(states).size() != files)
						|| (states.list().length != files)); i++) {
					Thread.sleep(10);
				}
				kept.add(LanStateDumps.kept(states));
				assertEquals(files, kept.get(number).size(), "P" + number + " " + kept.get(number));
			}
			final File later = kept.get(2).get(0);
			final File dropped = kept.get(2).get(1);
			final File again = kept.get(2).get(2);
			assertTrue(later.getName().contains("-later-") && dropped.getName().contains("-dropped-")
					&& again.getName().contains("-again-"), kept.toString());
			final List<String> differences = StateDumpDiff.compare(dropped, again);
			assertEquals(1, differences.stream().filter(line -> line.startsWith("units: unit " + handle + " (type ")
					&& line.contains(") mana: ")).count(), differences.toString());
			for (int i = 0; (i < 500) && !log.toString("UTF-8").contains("values differ"); i++) {
				Thread.sleep(10);
			}
			System.setErr(err);
			assertTrue(log.toString("UTF-8").contains("units: unit " + handle + " (type "), log.toString("UTF-8"));
			assertEquals(List.of(), StateDumpDiff.compare(later, kept.get(0).get(0)));
			assertEquals(List.of(), StateDumpDiff.compare(later, kept.get(1).get(0)));
			if (round == 1) {
				System.out.println("DUMPS " + differences + " " + later.length() + " bytes " + kept.get(2));
			}

		}
	}

	/** Alliances, shared units, gold and orders to the units shared, by all at once and several in one step. */
	private static void dealings(final Match m, final Random random, final int ms) throws IOException {
		for (int at = 0; at < ms; at += 100) {
			for (final LanTestGame.Player p : m.game.players) {
				if (!m.stays(p) || p.client.isCatchingUp() || (p.manager == null)) {
					continue;
				}
				final LanCommandSender sender = m.sender(p);
				for (int i = random.nextInt(4); i > 0; i--) {
					final int other = random.nextInt(m.count);
					sender.setAlliance(other, random.nextInt(CAllianceType.SHARED_ADVANCED_CONTROL.ordinal() + 1), random.nextInt(3) > 0);
					sender.transferResources(other, random.nextInt(400), random.nextInt(400));
					final List<CUnit> units = m.battle(p.number).units.get(other);
					final CUnit unit = units.get(random.nextInt(UNITS));
					for (final CAbility ability : unit.getAbilities()) {
						if (ability instanceof CAbilityMove) {
							sender.issuePointOrder(unit.getHandleId(), ability.getHandleId(), OrderIds.smart,
									900 + random.nextInt(1800), 900 + random.nextInt(1800), false);
						}
					}
				}
			}
			m.run(100);
		}
	}

	private static int[] riches(final Match m, final int number) {
		final int[] all = new int[2];
		for (int slot = 0; slot < m.count; slot++) {
			all[0] += m.battle(number).game.getPlayer(slot).getGold();
			all[1] += m.battle(number).game.getPlayer(slot).getLumber();
		}
		return all;
	}

	private static void rich(final Match m) {
		for (final LanTestGame.Player p : m.game.players) {
			for (int slot = 0; slot < m.count; slot++) {
				m.battle(p.number).game.getPlayer(slot).setGold(500);
				m.battle(p.number).game.getPlayer(slot).setLumber(300);
			}
		}
	}

	@Test
	void whatSeveralGiveEachOtherInOneStepIsTheSameForAllAndNothingIsLost() throws IOException {
		for (int seed = 0; seed < 4; seed++) {
			final Match m = new Match(50 + seed, 4).begin();
			// the same step for all, so that it is no difference
			m.pause(0, true);
			m.run(1000);
			rich(m);
			m.pause(0, false);
			dealings(m, new Random(seed), 15000);
			m.playOn();
			for (final LanTestGame.Player p : m.game.players) {
				assertEquals("[2000, 1200]", Arrays.toString(riches(m, p.number)), m.toString());
				for (int slot = 0; slot < m.count; slot++) {
					assertTrue(m.battle(p.number).game.getPlayer(slot).getGold() >= 0);
				}
			}
			assertTrue(m.battle(0).game.getPlayer(0).getGold() != 500, "nothing was given");
		}
	}

	/** One pauses, a second one pauses too, the first leaves: anyone who is left ends the pause. */
	@Test
	void whoPausedTheGameLeavesIt() throws IOException {
		for (final int pauses : new int[] { 1, 0 }) {
			final Match m = new Match(60, 4).begin();
			m.pause(pauses, true);
			m.pause(2, true);
			m.run(1000);
			m.player(pauses).quit();
			m.run(5000);
			assertTrue(m.player(3).world().simPaused(), m.toString());
			m.pause(3, false);
			m.run(3000);
			m.print("P" + pauses + " pauses and leaves");
			m.allRead("P" + pauses + " has left the game.");
			m.playOn(pauses);
			m.replaysPlay(2, 3);
		}
	}

	private interface Moment {
		/** Returns who is missing then, or -1. */
		int begin(Match m) throws IOException;
	}

	/** Whatever goes on when the host goes, the others are in one running game soon after. */
	@Test
	void theHostGoesAtAnyMoment() throws IOException {
		final Map<String, Moment> moments = new java.util.LinkedHashMap<String, Moment>();
		moments.put("dealings", m -> {
			dealings(m, new Random(1), 1000);
			return -1;
		});
		moments.put("a pause", m -> {
			m.pause(2, true);
			m.run(500);
			return -1;
		});
		moments.put("the end of a pause", m -> {
			m.pause(2, true);
			m.run(2000);
			m.pause(3, false);
			return -1;
		});
		moments.put("a wait", m -> {
			m.player(1).dies();
			m.run(10000);
			return 1;
		});
		moments.put("the vote", m -> {
			m.votes = false;
			m.player(1).dies();
			m.run(33000);
			m.votes = true;
			m.run(60);
			return 1;
		});
		moments.put("a cut link", m -> {
			m.player(2).machine.stop(8000);
			m.run(7000);
			return -1;
		});
		moments.put("a game played again", m -> {
			((Played) m.player(2).world()).astray = true;
			for (int i = 0; (i < 3000) && (m.player(2).restarts == 0); i++) {
				m.run(10);
			}
			assertEquals(1, m.player(2).restarts);
			return -1;
		});
		for (final Map.Entry<String, Moment> moment : moments.entrySet()) {
			for (final boolean dies : new boolean[] { false, true }) {
				final Match m = new Match(70, 4).begin();
				final int missing = moment.getValue().begin(m);
				if (dies) {
					m.player(0).dies();
				}
				else {
					m.player(0).quit();
				}
				m.run(moment.getKey().equals("a pause") ? 30000 : 90000);
				if (moment.getKey().equals("a pause")) {
					assertTrue(m.player(3).world().simPaused(), m.toString());
					m.pause(3, false);
					m.run(60000);
				}
				m.print("the host goes in " + moment.getKey() + ", dies " + dies + ", missing " + missing);
				m.playOn(dies ? new int[0] : new int[] { 0 });
				m.replaysPlay(2, 3);
			}
		}
	}

	/** One leaves while the game waits for another, and the host's device dies before the wait is over. */
	@Test
	void whoLeavesDuringAWaitHasLeftAlsoWhenTheHostThenDies() throws IOException {
		final Match m = new Match(75, 5).begin();
		m.player(1).dies();
		m.run(10000);
		m.player(4).quit();
		m.run(1000);
		m.player(0).dies();
		m.run(90000);
		m.print("one leaves during a wait, then the host dies");
		m.playOn(4);
		m.replaysPlay(2, 3);
	}

	/** What is said to all, to allies and to one is in the replay of each device, also by who left and past a new host. */
	@Test
	void whatIsSaidIsInTheReplayOfEveryDevice() throws IOException {
		final Match m = new Match(76, 4).begin();
		for (int recipient = 0; recipient < 4; recipient++) {
			m.sender(m.player(recipient)).chatMessage(recipient, 1, "to " + recipient + " from P" + recipient);
		}
		m.run(1000);
		m.player(3).quit();
		m.run(3000);
		m.player(0).quit();
		m.run(20000);
		m.sender(m.player(1)).chatMessage(0, 0, "to all from the host now");
		m.sender(m.player(2)).chatMessage(1, 0, "to allies, later");
		m.playOn(3, 0);
		m.replaysPlay(0, 1, 2, 3);
		final List<String> first = said(m, 1);
		assertEquals(6, first.size(), first.toString());
		assertEquals(first, said(m, 2));
		assertEquals(first.subList(0, 4), said(m, 0));
		assertEquals(first.subList(0, 4), said(m, 3));
	}

	/** Far links that lose packets, and devices that stand still meanwhile or are without a network for seconds. */
	@Test
	void everyLineSignalAndPauseIsHeardOnceInOrderAndInTheSameStepOnBadLinks() throws IOException {
		final Match m = new Match(77, 4).begin();
		for (final LanTestGame.Player p : m.game.players) {
			p.machine.radio(60, 80, 0.05);
		}
		final Random random = new Random(7);
		final List<List<String>> given = new ArrayList<List<String>>();
		for (int i = 0; i < 4; i++) {
			given.add(new ArrayList<String>());
		}
		for (int round = 0; round < 80; round++) {
			final int who = random.nextInt(4);
			final LanCommandSender sender = m.sender(m.player(who));
			final int recipient = random.nextInt(4);
			// few enough for the host's limits, which count real seconds
			if ((round % 3) == 0) {
				sender.chatMessage(recipient, 1, "line " + (round / 6));
				given.get(m.slot(who)).add("says to " + recipient + "/1 line " + (round / 6));
			}
			if ((round % 2) == 0) {
				sender.minimapSignal(round, 5);
				given.get(m.slot(who)).add("signals " + round);
			}
			if ((round % 10) == 3) {
				m.pause(who, true);
				m.run(1500);
				final int other = (who + 1) % 4;
				m.pause(other, false);
				given.get(m.slot(who)).add("pauses");
				given.get(m.slot(other)).add("goes on");
				m.run(1000);
			}
			if ((round % 20) == 9) {
				m.player(random.nextInt(4)).standsStill(3000, true);
			}
			if ((round % 20) == 19) {
				m.player(1 + random.nextInt(3)).machine.stop(6000);
			}
			m.run(random.nextInt(900));
		}
		m.run(40000);
		final List<String> first = ((Played) m.player(0).world()).heard;
		for (int number = 1; number < 4; number++) {
			assertEquals(first, ((Played) m.player(number).world()).heard, "P" + number);
		}
		for (int slot = 0; slot < 4; slot++) {
			final String own = " " + slot + " ";
			final List<String> heard = new ArrayList<String>();
			for (final String line : first) {
				final int at = line.indexOf(' ');
				if (line.startsWith(own, at)) {
					heard.add(line.substring(at + own.length()));
				}
			}
			assertEquals(given.get(slot), heard, "player " + slot);
		}
		m.playOn();
	}

	private static List<String> said(final Match m, final int number) throws IOException {
		final List<File> own = m.files.get(number);
		final CReplay replay;
		try (InputStream in = new FileInputStream(own.get(own.size() - 1))) {
			replay = CReplay.read(in);
		}
		final Battle again = new Battle(m.count);
		final CReplayPlayer player = new CReplayPlayer(replay, again.game, SimulationChecksum.sliced(INTERVAL));
		final List<String> said = new ArrayList<String>();
		player.setChatListener((sender, recipient, to, message) -> said
				.add(again.game.getGameTurnTick() + " " + sender + " " + recipient + " " + to + " " + message));
		while (player.canStep()) {
			player.beforeStep();
			again.game.update();
			player.afterStep();
		}
		return said;
	}

	/** One device whose game never is that of the others is given up; they play on, the host's own player or not. */
	@Test
	void aDeviceThatAlwaysDiffers() throws IOException {
		for (final int later : new int[] { 0, 150 }) {
			for (final int who : new int[] { 2, 0 }) {
				this.odd = who;
				this.oddFrom = 120;
				this.oddLater = later;
				final Match m = new Match(80, 4).begin();
				m.run(60000);
				m.print("always differs: P" + who + ", next time " + later + " steps later");
				final LanTestGame.Player different = m.player(who);
				assertTrue(different.windows.isGivenUp(), m.toString());
				assertEquals(later == 0 ? 2 : 4, different.restarts, "the word that gave it up counts as one");
				assertEquals(GameResult.BROKEN_OFF, ended(different).result);
				final CPlayer winner = m.battle(1).game.getPlayer(m.slot(1));
				winner.setRemovedResult(CPlayerGameResult.VICTORY);
				assertEquals("victory", ended(m.player(1)).result, "won against two others as well");
				winner.setRemovedResult(null);
				for (final LanTestGame.Player p : m.game.players) {
					if (p != different) {
						assertEquals(0, p.restarts, m.toString());
						assertEquals(0, m.longest(p.number), m.toString());
						assertTrue(m.told.get(p.number).contains("P" + who + " is absent."), m.toString());
					}
				}
				// it goes back to the menu, with it the host when it was that
				different.quit();
				m.run(10000);
				m.playOn(m.battle(1).left.isEmpty() ? new int[0] : new int[] { who });
				m.replaysPlay(1, 3);
			}
		}
	}
}
