package com.etheller.warsmash.parsers.jass.ai;

import static com.etheller.warsmash.parsers.jass.ai.ComputerPlayerNativesTest.loseEverything;
import static com.etheller.warsmash.parsers.jass.ai.ComputerPlayerNativesTest.newGame;
import static com.etheller.warsmash.parsers.jass.ai.ComputerPlayerNativesTest.unit;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.warsmash.parsers.jass.JassAIEnvironment;
import com.etheller.warsmash.parsers.jass.ai.ComputerPlayerNativesTest.Script;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;

/**
 * Every function of common.ai, called by one thread of a campaign's script with ordinary and with odd arguments while
 * another sends waves: the calls end, no thread is lost or doubled, the waves come afterwards, and all of it goes on
 * the same out of a saved game.
 */
class ScriptCallsDuringWavesTest {
	private static final int SECOND = ComputerPlayersEnduranceTest.SECOND;
	private static final int WAVE = 100;
	private static final int TICK = 101;
	private static final int DONE = 102;
	private static final int CALL_AT = 20 * SECOND;
	private static final int LONGEST = 260 * SECOND;
	private static final int WAVES_AFTER = 2;
	private static final long SLOW_STEP = 1500;

	private static final String SOURCE = "native Foe takes integer number returns player\n"
			+ "native Thing takes integer number returns unit\n"
			+ "function Ends takes nothing returns nothing\nendfunction\n"
			+ "function Junk takes nothing returns integer\nreturn 'ha01'\nendfunction\n"
			+ "function Fails takes nothing returns integer\nlocal integer i = 0\nreturn 1 / i\nendfunction\n"
			+ "function Endless takes nothing returns integer\nloop\nendloop\nreturn 0\nendfunction\n"
			+ "function Sleeps takes nothing returns integer\ncall Sleep(1)\nreturn 0\nendfunction\n"
			+ "function Ticks takes nothing returns nothing\nloop\ncall Log(" + TICK + ")\ncall Sleep(1)\nendloop\nendfunction\n"
			+ "function Calls takes nothing returns nothing\ncall Sleep(" + (CALL_AT / SECOND) + ")\n@calls"
			+ "call Log(" + DONE + ")\nendfunction\n"
			+ "function main takes nothing returns nothing\ncall SetCampaignAI()\ncall StopGathering()\ncall CreateCaptains()\n"
			+ "call StartThread(function Ticks)\ncall StartThread(function Calls)\nloop\n"
			+ "call SetCaptainHome(3, 1600, 1600)\ncall InitAssault()\ncall AddAssault(3, 'ha01')\n"
			+ "if SuicidePlayer(Foe(1), true) then\ncall Log(" + WAVE + ")\ncall Sleep(15)\nendif\ncall Sleep(1)\nendloop\nendfunction\n";

	private interface Trouble {
		void happen(CSimulation game);
	}

	private enum Situation {
		IN_TOWN(1, (game) -> {
		}), BEFORE_THE_FIRST_BUILDING(0, (game) -> {
			for (final CUnit unit : new ArrayList<>(game.getUnitsIncludingNew())) {
				if ((unit.getPlayerIndex() == 0) && unit.isBuilding()) {
					game.removeUnit(unit);
				}
			}
		}), WITHOUT_UNITS(CALL_AT - 10, (game) -> loseEverything(game, 0, false)),
		WITHOUT_ANYTHING(CALL_AT - 10, (game) -> loseEverything(game, 0, true)),
		UNDER_ATTACK(CALL_AT - (3 * SECOND), (game) -> {
			for (int i = 0; i < 5; i++) {
				unit(game, "ha01", 1, 1500 + (i * 60), 1100);
			}
		}), AFTER_THE_HALL_FELL(CALL_AT - (5 * SECOND), (game) -> {
			for (final CUnit unit : new ArrayList<>(game.getUnits())) {
				if ((unit.getPlayerIndex() == 0) && unit.isBuilding()) {
					unit.setLife(game, 0);
				}
			}
		}), DEFEATED(CALL_AT - 10, (game) -> game.getPlayer(0).setSlotState(CPlayerSlotState.LEFT)),
		GIVEN_TO_A_PERSON(CALL_AT - 10, (game) -> game.getPlayer(0).setController(CMapControl.USER));

		private final int at;
		private final Trouble trouble;

		Situation(final int at, final Trouble trouble) {
			this.at = at;
			this.trouble = trouble;
		}
	}

	private static List<String> values(final String name, final String type) {
		switch (type) {
		case "integer":
			return Arrays.asList("1", "0", "-1", "3", "99", "-2147483647", "2147483647", "'ha01'", "'work'", "'hall'",
					"'Hero'", "'zzzz'");
		case "real":
			return Arrays.asList("1700", "0", "-99999", "1000000000");
		case "boolean":
			return Arrays.asList("true", "false");
		case "code":
			return "StartThread".equals(name) ? Arrays.asList("function Ends", "function Fails", "function Sleeps")
					: Arrays.asList("function Junk", "function Fails", "function Endless", "function Sleeps", "null");
		case "unit":
			return Arrays.asList("Thing(1)", "null", "Thing(2)", "Thing(3)", "Thing(4)", "Thing(5)");
		case "player":
			return Arrays.asList("Foe(1)", "null", "Foe(0)", "Foe(5)", "Foe(15)");
		default:
			throw new IllegalStateException(type);
		}
	}

	/** Each value of each argument with ordinary ones beside it, then each value in all places at once. */
	private static List<String> calls(final String line) {
		final String[] parts = line.split(" ");
		final int count = parts.length - 2;
		final List<String> calls = new ArrayList<>();
		if (count == 0) {
			calls.add("call " + parts[1] + "()");
			calls.add("call " + parts[1] + "()");
			return calls;
		}
		final String[] ordinary = new String[count];
		for (int i = 0; i < count; i++) {
			ordinary[i] = "SetProduce".equals(parts[1]) || "AddAssault".equals(parts[1]) ? new String[] { "1", "'ha01'", "0" }[i]
					: values(parts[1], parts[i + 2]).get(0);
		}
		for (int i = 0; i < count; i++) {
			for (final String value : values(parts[1], parts[i + 2])) {
				final String[] arguments = ordinary.clone();
				arguments[i] = value;
				calls.add("call " + parts[1] + "(" + String.join(", ", arguments) + ")");
			}
		}
		for (int row = 1; row < 7; row++) {
			final String[] arguments = new String[count];
			for (int i = 0; i < count; i++) {
				final List<String> values = values(parts[1], parts[i + 2]);
				arguments[i] = values.get(row % values.size());
			}
			calls.add("call " + parts[1] + "(" + String.join(", ", arguments) + ")");
		}
		return calls;
	}

	private static Script script(final String calls) throws Exception {
		final CSimulation game = newGame();
		game.getPlayer(1).setAiScript(null);
		final Script script = new Script(game, 0);
		final CUnit own = unit(game, "ha01", 0, 1000, 1700);
		final CUnit dead = unit(game, "ha01", 0, 1060, 1700);
		final CUnit removed = unit(game, "ha01", 0, 1120, 1700);
		unit(game, "Hero", 0, 1180, 1700);
		final CUnit[] halls = new CUnit[2];
		for (final CUnit unit : game.getUnitsIncludingNew()) {
			if (unit.isBuilding() && (unit.getPlayerIndex() < 2)) {
				halls[unit.getPlayerIndex()] = unit;
			}
		}
		final CUnit[] things = { null, own, dead, removed, halls[1], halls[0] };
		script.program.getJassNativeManager().createNative("Thing", (arguments, scope, triggerScope) -> {
			final CUnit thing = things[arguments.get(0).visit(IntegerJassValueVisitor.getInstance())];
			return script.unit(thing == null ? null : game.getUnit(thing.getHandleId()));
		});
		script.program.getJassNativeManager().createNative("Foe", (arguments, scope, triggerScope) -> new HandleJassValue(
				script.type("player"), game.getPlayer(arguments.get(0).visit(IntegerJassValueVisitor.getInstance()))));
		dead.setLife(game, 0);
		game.removeUnit(removed);
		return script.start(SOURCE.replace("@calls", calls));
	}

	/** Fresh soldiers for the next wave as soon as the last one is on its way and killed. */
	private static final class Play {
		private final Script script;
		private final Situation situation;
		private int wavesSeen;
		private int killAt;
		private int step;
		private int doneAt = -1;
		private int wavesAfter;
		private int marches;
		private int ticksAfter;
		private long slowest;

		private Play(final Script script, final Situation situation) {
			this.script = script;
			this.situation = situation;
		}

		private int logged(final int value) {
			int count = 0;
			for (final String line : this.script.log) {
				if (line.endsWith(" " + value)) {
					count++;
				}
			}
			return count;
		}

		private void step() {
			final CSimulation game = this.script.game;
			if (this.step == this.situation.at) {
				this.situation.trouble.happen(game);
			}
			if ((this.step % (15 * SECOND)) == 1) {
				int soldiers = 0;
				for (final CUnit unit : game.getUnits()) {
					soldiers += (unit.getPlayerIndex() == 0) && !unit.isDead() && "ha01".equals(unit.getTypeId().toString()) ? 1 : 0;
				}
				for (; soldiers < 4; soldiers++) {
					unit(game, "ha01", 0, 1500 + (soldiers * 60), 1700);
				}
			}
			final int waves = logged(WAVE);
			if (waves > this.wavesSeen) {
				this.wavesSeen = waves;
				this.killAt = this.step + (12 * SECOND);
			}
			if (this.step == this.killAt) {
				boolean marched = false;
				for (final CUnit unit : new ArrayList<>(game.getUnits())) {
					if ((unit.getPlayerIndex() == 0) && (unit.distance(1600, 1600) > 400) && !unit.isBuilding()
							&& "ha01".equals(unit.getTypeId().toString())) {
						marched |= !unit.isDead();
						unit.setLife(game, 0);
					}
				}
				this.marches += marched && (this.doneAt >= 0) ? 1 : 0;
			}
			final long start = System.nanoTime();
			game.update();
			this.slowest = Math.max(this.slowest, (System.nanoTime() - start) / 1000000);
			this.step++;
			if ((this.doneAt < 0) && (logged(DONE) > 0)) {
				this.doneAt = this.step;
				// The attack on the town is over, or the next waves would have their fight at home.
				loseEverything(game, 1, false);
				this.wavesAfter = -logged(WAVE);
				this.ticksAfter = -logged(TICK);
			}
		}

		private String trouble() {
			if (this.script.errors() > 0) {
				return "an exception came out of the call";
			}
			if (this.doneAt < 0) {
				return "the calling thread is gone";
			}
			if (this.slowest > SLOW_STEP) {
				return "a step of " + this.slowest + " ms";
			}
			final int ticks = this.ticksAfter + logged(TICK);
			final int seconds = (this.step - this.doneAt) / SECOND;
			if (Math.abs(ticks - seconds) > 1) {
				return ticks + " passes of the second thread in " + seconds + " s";
			}
			final int threads = this.script.program.getGlobalScope().getThreads().size();
			if (threads != 2) {
				return threads + " threads are left";
			}
			final int waves = this.wavesAfter + logged(WAVE);
			return (waves < WAVES_AFTER) || (this.marches < WAVES_AFTER)
					? "only " + waves + " waves in " + seconds + " s, " + this.marches + " left the town" : null;
		}
	}

	private static String play(final String name, final Situation situation, final boolean saved) throws Exception {
		final StringBuilder calls = new StringBuilder();
		for (final String line : ComputerPlayerNativesTest.NATIVES) {
			if (line.split(" ")[1].equals(name)) {
				for (final String call : calls(line)) {
					calls.append(call).append("\ncall Sleep(0.1)\n");
				}
			}
		}
		return play(calls.toString(), name, situation, saved);
	}

	private static String play(final String calls, final String name, final Situation situation, final boolean saved)
			throws Exception {
		final Play play = new Play(script(calls), situation);
		Play copy = null;
		int from = 0;
		while ((play.step < LONGEST) && ((play.doneAt < 0) || (play.step < (play.doneAt + (80 * SECOND))))) {
			if (saved && (play.step == (CALL_AT + 25))) {
				copy = new Play(script(calls), situation);
				ComputerPlayersSaveTest.load(play.script.game, new JassAIEnvironment[] { play.script.environment },
						new Object[0], copy.script.game, new JassAIEnvironment[] { copy.script.environment }, new Object[0]);
				copy.script.log.addAll(play.script.log);
				copy.step = play.step;
				copy.wavesSeen = play.wavesSeen;
				copy.killAt = play.killAt;
				copy.doneAt = play.doneAt;
				from = play.step;
			}
			play.step();
			if (copy != null) {
				copy.step();
				if (((play.step % SECOND) == 0) && !ComputerPlayersSaveTest.unitsOf(play.script.game)
						.equals(ComputerPlayersSaveTest.unitsOf(copy.script.game))) {
					return "saved, it goes on in another way " + (play.step - from) + " steps later";
				}
			}
		}
		if (copy != null) {
			final int expected = SimulationChecksum.compute(play.script.game);
			final int found = SimulationChecksum.compute(copy.script.game);
			SimulationChecksum.gameClosed(copy.script.game);
			if ((expected != found) || !play.script.log.equals(copy.script.log)) {
				return "saved, it ends in another way";
			}
		}
		SimulationChecksum.gameClosed(play.script.game);
		return play.trouble();
	}

	private static List<String> names() {
		final List<String> names = new ArrayList<>();
		for (final String line : ComputerPlayerNativesTest.NATIVES) {
			final String name = line.split(" ")[1];
			// These write on the screen, and there is none; Sleep stops the thread that calls it.
			if (!name.startsWith("Di") && !name.startsWith("De") && !"Sleep".equals(name)) {
				names.add(name);
			}
		}
		return names;
	}

	@Test
	void aSleepOfNoLengthLastsAStepAtMostAndOneOfAllTimeDisturbsNobody() throws Exception {
		for (final String length : new String[] { "0", "-5", "-1000000000", "0.00001", "1000000000", "1000000.0 * 2000000.0" }) {
			final boolean forGood = (length.length() > 8) && !length.startsWith("-");
			final Play play = new Play(script("call StartThread(function Ends)\ncall Sleep(" + length + ")\n"), Situation.IN_TOWN);
			while (play.step < (110 * SECOND)) {
				play.step();
			}
			SimulationChecksum.gameClosed(play.script.game);
			assertEquals(forGood ? 0 : 1, play.logged(DONE), length);
			assertEquals(110, play.logged(TICK), 1.0, length);
			if (forGood) {
				assertEquals(3, play.script.program.getGlobalScope().getThreads().size(), length);
			}
			else {
				assertEquals(null, play.trouble(), length);
			}
		}
	}

	/** Each function in one of the situations; JAVA_TOOL_OPTIONS=-Dai.calls=all plays all of them in each, in two minutes. */
	@Test
	void theWavesComeAfterEveryCall() throws Exception {
		final boolean all = "all".equals(System.getProperty("ai.calls"));
		final List<String> failures = new ArrayList<>();
		final List<String> names = names();
		final Situation[] situations = Situation.values();
		for (int i = 0; i < names.size(); i++) {
			for (final Situation situation : situations) {
				if (all || (situation.ordinal() == (i % situations.length))) {
					final String trouble = play(names.get(i), situation, ((i / situations.length) + situation.ordinal()) % 2 == 0);
					if (trouble != null) {
						failures.add(situation + " " + names.get(i) + ": " + trouble);
					}
				}
			}
		}
		assertEquals("", String.join("\n", failures));
	}
}
