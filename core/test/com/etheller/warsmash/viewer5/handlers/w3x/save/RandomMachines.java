package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.IOException;
import java.io.PrintStream;
import java.lang.reflect.Method;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.TimeZone;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.etheller.warsmash.networking.GameTurnManager;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.ReplaySession;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadGuard;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadMode;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandLog;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GameOptions;

/**
 * One random game on many machines, step by step beside each other: each is another player's, in another language, with
 * another window, its frames of another length and made by another way, with other units selected; and a script that
 * does on each what only that player sees. One machine comes back from the save of another, one leaves. They play as fast
 * as they can, some several steps behind, save when they like and come back from saves of their own; each has other
 * settings, another system language and its map in another language with other pictures.
 */
final class RandomMachines {
	private static final int END = 200;
	private static final String[] LANGUAGES = { "enUS", "deDE", "zhCN", "ruRU" };
	private static final SimThreadMode[] MODES = { null, SimThreadMode.OFF, SimThreadMode.SERIAL, SimThreadMode.ON };
	private static final float[] FRAME_TIMES = { 0.05f, 0.016f, 0.11f, 0.033f };
	/** Dots for commas, no dot on a small I, other digits. */
	private static final Locale[] SYSTEMS = { Locale.US, Locale.GERMANY, new Locale("tr", "TR"),
			Locale.forLanguageTag("ar-EG-u-nu-arab"), new Locale("hi", "IN") };
	/** The most steps a slow machine is behind the first. */
	private static final int BEHIND = 12;

	/**
	 * What the script does for the player at this screen only: it also keeps units there, makes, starts and destroys
	 * handles of its own and asks the game what the others do not ask.
	 */
	private static final String OWN = String.join("\n", "native GetLocalPlayer takes nothing returns player",
			"native GetPlayerId takes player p returns integer", "native SelectUnit takes unit u, boolean b returns nothing",
			"native ClearSelection takes nothing returns nothing",
			"native SetUnitVertexColor takes unit u, integer r, integer g, integer b, integer a returns nothing",
			"type effect extends agent", "native AddSpecialEffect takes string s, real x, real y returns effect",
			"native DestroyEffect takes effect e returns nothing", "native BlzGetLocale takes nothing returns string",
			"native BlzGetLocalClientWidth takes nothing returns integer",
			"native DisplayTextToPlayer takes player p, real x, real y, string s returns nothing",
			"native SetUnitTimeScale takes unit u, real r returns nothing", "type force extends agent",
			"type group extends agent", "type hashtable extends agent", "type location extends agent",
			"type texttag extends handle", "type region extends agent",
			"native CreateForce takes nothing returns force", "native DestroyForce takes force f returns nothing",
			"native ForceAddPlayer takes force f, player p returns nothing",
			"native CreateGroup takes nothing returns group", "native DestroyGroup takes group g returns nothing",
			"native GroupAddUnit takes group g, unit u returns boolean",
			"native GroupEnumUnitsInRange takes group g, real x, real y, real r, boolexpr f returns nothing",
			"native FirstOfGroup takes group g returns unit",
			"native InitHashtable takes nothing returns hashtable",
			"native SaveUnitHandle takes hashtable h, integer a, integer b, unit u returns boolean",
			"native SaveStr takes hashtable h, integer a, integer b, string s returns boolean",
			"native FlushParentHashtable takes hashtable h returns nothing",
			"native Location takes real x, real y returns location", "native RemoveLocation takes location l returns nothing",
			"native GetLocationZ takes location l returns real", "native CreateTextTag takes nothing returns texttag",
			"native DestroyTextTag takes texttag t returns nothing", "native DestroyTimer takes timer t returns nothing",
			"native DestroyTrigger takes trigger t returns nothing",
			"native TriggerRegisterTimerEvent takes trigger t, real r, boolean b returns event",
			"native TerrainDeformCrater takes real x, real y, real r, real d, integer t, boolean b returns handle",
			"native StringHash takes string s returns integer",
			"globals", "unit ownUnit = null", "item ownItem = null", "group ownGroup = null", "hashtable ownTable = null", "timer ownTimer = null",
			"trigger ownTrigger = null", "integer ownCalls = 0", "string ownText = \"\"",
			"integer ownNumber = 0", "integer turnsOfOwn = 0", "endglobals",
			"function OwnCall takes nothing returns nothing", "set ownCalls = ownCalls + 1", "endfunction",
			"function OwnHandles takes integer turn, integer me returns nothing", "local integer kind = turn + me * 3",
			"local force f = null", "local location l = null", "local texttag t = null", "local unit first = null",
			"set kind = kind - kind / 8 * 8", "if kind == 0 then", "set ownUnit = Pick(turn + me)", "elseif kind == 1 then",
			"if ownTable != null then", "call FlushParentHashtable(ownTable)", "endif", "set ownTable = InitHashtable()",
			"call SaveUnitHandle(ownTable, me, StringHash(ownText), Pick(turn))",
			"call SaveStr(ownTable, me, 1, ownText + I2S(turn))", "elseif kind == 2 then", "if ownGroup == null then",
			"set ownGroup = CreateGroup()", "endif", "call GroupEnumUnitsInRange(ownGroup, 1000, 1000, 600, null)",
			"set first = FirstOfGroup(ownGroup)", "call GroupAddUnit(ownGroup, Pick(me))", "elseif kind == 3 then",
			"if ownTimer != null then", "call DestroyTimer(ownTimer)", "endif", "set ownTimer = CreateTimer()",
			"call TimerStart(ownTimer, 0.1 * me, true, function OwnCall)", "elseif kind == 4 then",
			"if ownTrigger != null then", "call DestroyTrigger(ownTrigger)", "endif", "set ownTrigger = CreateTrigger()",
			"call TriggerRegisterTimerEvent(ownTrigger, 0.2, true)",
			"call TriggerRegisterPlayerUnitEvent(ownTrigger, Player(0), ConvertPlayerUnitEvent(20), null)",
			"call TriggerAddAction(ownTrigger, function OwnCall)", "elseif kind == 5 then", "set f = CreateForce()",
			"call ForceAddPlayer(f, GetLocalPlayer())", "if me == 1 then", "call DestroyForce(f)", "endif", "elseif kind == 6 then",
			"set l = Location(turn * 10, 900)", "call GetLocationZ(l)", "call RemoveLocation(l)",
			"call TerrainDeformCrater(900, 900, 200, 40, 400, false)", "else", "set t = CreateTextTag()",
			"if me > 1 then", "call DestroyTextTag(t)", "endif", "set ownUnit = null", "set ownGroup = null", "endif",
			"set first = null", "set l = null", "set f = null", "endfunction",
			"function Own takes nothing returns nothing", "local integer me = GetPlayerId(GetLocalPlayer())",
			"local unit u = Pick(turnsOfOwn)", "local string art = \"\"", "local effect e = null",
			"set turnsOfOwn = turnsOfOwn + 1", "set ownText = BlzGetLocale()",
			"set ownNumber = me * 1000 + BlzGetLocalClientWidth()", "if ownText == \"deDE\" then", "set art = \"Own.mdl\"", "endif",
			"set e = AddSpecialEffect(art, 500 + turnsOfOwn, 600)", "if GetLocalPlayer() == Player(0) then", "call ClearSelection()", "endif", "if u != null then", "if me > 1 and ownNumber > 3000 then",
			"call SetUnitVertexColor(u, me * 20, 255, 100, 255)", "else", "call SelectUnit(u, me == 1)", "endif", "endif",
			"call DisplayTextToPlayer(GetLocalPlayer(), 0, 0, ownText + I2S(ownNumber))", "call DestroyEffect(e)",
			"call OwnHandles(turnsOfOwn, me)", "set e = null",
			"set u = null", "endfunction");

	private RandomMachines() {
	}

	/** One of the programs that play it; the frames of some of them make the steps. */
	private static final class Machine implements GameTurnManager {
		private final int player;
		private final RandomWorld world;
		private ContinuedGame game;
		private int allowed;
		private int told = -1;
		private final Object options;
		private final Random pace;
		/** The steps after which it saves; it comes back from its own save after a negative one. */
		private final int[] saves;
		private int nextSave;

		private Machine(final int player, final RandomWorld world, final int seed) throws IOException {
			this.player = player;
			this.world = world;
			this.pace = new Random((seed * 31L) + player);
			this.saves = RandomGames.saves((seed * 13) + player);
			this.options = options(player);
			beAtWork();
			show(new ContinuedGame(world, MODES[player % MODES.length]));
			if (this.game.frames != null) {
				this.game.frames.start(this);
			}
		}

		/** Settings of its own, as the game's menu makes them. */
		private static Object options(final int player) {
			final GameOptions options = TestObjects.allocate(GameOptions.class);
			TestObjects.set(options, "values", new HashMap<>());
			for (final Method method : GameOptions.class.getMethods()) {
				if (!method.getName().startsWith("set") || (method.getParameterCount() != 1)
						|| method.getName().equals("setDebugPaths")) {
					continue;
				}
				final Class<?> type = method.getParameterTypes()[0];
				final int pick = player + method.getName().length();
				if (type == boolean.class) {
					TestObjects.call(options, method.getName(), new Class<?>[] { type }, (pick % 2) == 0);
				}
				else if (type == int.class) {
					TestObjects.call(options, method.getName(), new Class<?>[] { type }, pick % 3);
				}
			}
			return options;
		}

		/** What belongs to the whole program is this machine's. */
		private void beAtWork() {
			letGamesAlternate();
			TestObjects.set(this.options, "current", this.options);
			Locale.setDefault(SYSTEMS[this.player % SYSTEMS.length]);
			TimeZone.setDefault(TimeZone.getTimeZone(ZoneOffset.ofHours(this.player - 5)));
		}

		/** The guard knows the threads of one game, and the others are played here meanwhile. */
		private static void letGamesAlternate() {
			SimThreadGuard.reset();
			SimThreadGuard.registerGl(Thread.currentThread());
			SimThreadGuard.threadsAlternate(true);
		}

		private void show(final ContinuedGame shown) {
			this.game = shown;
			TestObjects.set(shown.viewer(), "localPlayerIndex", this.player);
			shown.viewer().setReplaySession(new OwnValues(this.player));
		}

		/** Comes back with the save of another machine, and is still its own player's. */
		private void loadFrom(final ContinuedGame other) throws IOException {
			beAtWork();
			final ContinuedGame before = this.game;
			show(ContinuedGame.load(this.world, other.save()));
			before.close();
		}

		private int ticks() {
			return this.game.game.getGameTurnTick();
		}

		/** Goes on to that step or not so far, a few steps at a time, and saves when it likes. */
		private int goOn(final int step, final boolean atOnce) throws IOException {
			if (!atOnce && ((step - ticks()) < BEHIND) && (this.pace.nextInt(this.player == 1 ? 2 : 6) > 0)) {
				return ticks();
			}
			int to = step;
			if ((this.nextSave < this.saves.length) && (Math.abs(this.saves[this.nextSave]) <= step)) {
				to = Math.max(ticks(), Math.abs(this.saves[this.nextSave]));
			}
			step(to);
			if ((this.nextSave < this.saves.length) && (to == Math.abs(this.saves[this.nextSave]))) {
				if (this.saves[this.nextSave++] < 0) {
					loadFrom(this.game);
				}
				else {
					this.game.save();
				}
			}
			return to;
		}

		private int checksum() {
			beAtWork();
			return this.game.checksum();
		}

		private void step(final int step) {
			beAtWork();
			if (this.game.frames == null) {
				this.game.playTo(step);
				return;
			}
			this.game.start();
			this.allowed = step;
			// Its own thread would ask for more steps while another machine is at work.
			this.game.viewer().unparkSimulation();
			for (int frame = 0; this.game.game.getGameTurnTick() < step; frame++) {
				this.game.frames.frame(FRAME_TIMES[(this.player + frame) % FRAME_TIMES.length]);
				this.game.frames.finishSteps();
				if (frame > 1000) {
					throw new IllegalStateException("stands still at step " + this.game.game.getGameTurnTick());
				}
			}
			this.game.viewer().parkSimulation(10_000);
		}

		@Override
		public int getLatestCompletedTurn() {
			final int tick = this.game.game.getGameTurnTick();
			if (tick >= this.allowed) {
				return tick - 1;
			}
			if (this.told < tick) {
				this.told = tick;
				this.game.tellStoryAndOrder();
			}
			return tick;
		}

		@Override
		public void turnCompleted(final int gameTurnTick) {
		}

		@Override
		public void framesSkipped(final float skippedCount) {
		}
	}

	/** What a script reads of its machine is another on each. */
	private static final class OwnValues implements ReplaySession {
		private final int player;
		private int reads;

		private OwnValues(final int player) {
			this.player = player;
		}

		@Override
		public float localValue(final float value) {
			return (this.player * 100) + (this.reads++ % 7);
		}

		@Override
		public int localInt(final int value) {
			return 800 + (this.player * 160);
		}

		@Override
		public String localText(final String text) {
			return LANGUAGES[this.player % LANGUAGES.length];
		}

		@Override
		public byte[] localFile(final byte[] bytes) {
			return bytes;
		}

		@Override
		public void gameEnded() {
		}

		@Override
		public void close() {
		}
	}

	/** The commands of a random game, and that one of its players leaves. */
	private static List<CPlayerCommandLog.Entry> commands(final RandomWorld.Kind kind, final int seed, final int left) {
		final List<CPlayerCommandLog.Entry> commands = new ArrayList<>(
				RandomGames.play(new RandomWorld(kind, seed, END - 20)).commands);
		commands.removeIf(command -> command.getGameTurnTick() > left && command.getPlayerIndex() == 1);
		commands.addAll(RandomGames.commands(left, 1, CPlayerUnitOrderListener::leaveGame));
		commands.sort((one, other) -> Integer.compare(one.getGameTurnTick(), other.getGameTurnTick()));
		return commands;
	}

	/** Where the machines are no longer in the same game, or nothing. */
	static String fault(final RandomWorld.Kind kind, final int seed, final int count) {
		final String fault = fault(kind, seed, count, false);
		// Step by step beside each other what differs can be named.
		return fault.startsWith("apart") ? fault + "; " + fault(kind, seed, count, true) : fault;
	}

	private static String fault(final RandomWorld.Kind kind, final int seed, final int count, final boolean together) {
		final Random random = new Random((seed + 5L) * 0x9E3779B97F4A7C15L);
		random.nextInt();
		final int loaded = 10 + random.nextInt(END - 40);
		final int left = 60 + random.nextInt(END - 80);
		final List<CPlayerCommandLog.Entry> commands = commands(kind, seed, left);
		final String[] fault = { "" };
		final Graphics graphics = Gdx.graphics;
		final Locale system = Locale.getDefault();
		final TimeZone zone = TimeZone.getDefault();
		final int[] at = new int[2];
		final int[] checksums = new int[END + 1];
		final String error = RandomGames.listening(errors -> {
			final List<Machine> machines = new ArrayList<>();
			for (int i = 0; i < count; i++) {
				machines.add(new Machine(i, new RandomWorld(kind, commands, OWN,
						"call TimerStart(CreateTimer(), 0.35, true, function Own)", i), seed));
			}
			for (int step = 1; (step <= END) && fault[0].isEmpty() && errors.isEmpty(); step++) {
				at[0] = step;
				final Machine first = machines.get(0);
				first.step(step);
				checksums[step] = first.checksum();
				for (int i = 1; i < machines.size(); i++) {
					final Machine machine = machines.get(i);
					at[1] = machine.player;
					final int before = machine.ticks();
					final int tick = machine.goOn(step, together || (step == END));
					if ((tick > before) && (machine.checksum() != checksums[tick]) && fault[0].isEmpty()) {
						fault[0] = tick < step ? "apart after step " + before + " to " + tick
								: "another game: " + ContinuedGame.rowDifference(first.game.rows(), machine.game.rows());
					}
				}
				if ((step == left) && (count > 2)) {
					machines.remove(1).game.close();
				}
				if (step == loaded) {
					machines.get(machines.size() - 1).loadFrom(first.game);
				}
			}
			for (final Machine machine : machines) {
				if (fault[0].isEmpty() && errors.isEmpty() && (machine.ticks() < END)) {
					machine.step(END);
					fault[0] = machine.checksum() == checksums[END] ? "" : "apart at the end, machine " + machine.player;
				}
				machine.game.close();
			}
		});
		Gdx.graphics = graphics;
		Locale.setDefault(system);
		TimeZone.setDefault(zone);
		TestObjects.set(TestObjects.allocate(GameOptions.class), "current", null);
		SimThreadGuard.reset();
		final String found = fault[0].isEmpty() ? error : fault[0];
		return found.isEmpty() ? ""
				: kind + " seed " + seed + ", " + count + " machines, step " + at[0] + ", machine " + at[1] + ", back after "
						+ loaded + ", left after " + left + ": " + found;
	}

	/** Games of new numbers, on 2, 4 and 12 machines in turn; returns the faults. */
	static String search(final int from, final int games, final PrintStream to) {
		final StringBuilder faults = new StringBuilder();
		final RandomWorld.Kind[] kinds = RandomWorld.Kind.values();
		for (int i = from; i < (from + games); i++) {
			final String fault = fault(kinds[i % kinds.length], i, i % 6 == 5 ? 12 : i % 2 == 0 ? 2 : 4);
			if (!fault.isEmpty()) {
				faults.append(fault).append('\n');
				if (to != null) {
					to.println(fault);
				}
			}
		}
		if (to != null) {
			to.println("machines: " + games);
		}
		return faults.toString();
	}
}
