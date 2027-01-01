package com.etheller.warsmash.parsers.jass.ai;

import static com.etheller.warsmash.parsers.jass.ai.ComputerPlayerNativesTest.unit;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.warsmash.parsers.jass.JassAIEnvironment;
import com.etheller.warsmash.parsers.jass.ai.ComputerPlayerNativesTest.Script;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;

/** A mission saved every few seconds, whatever its computer player is at, goes on from each save as it did itself. */
class MissionSavedStatesTest {
	private static final int SECOND = ComputerPlayersEnduranceTest.SECOND;
	private static final int LENGTH = 200;
	private static final int BETWEEN_SAVES = 7;
	private static final int FOLLOWED = 15;
	private static final int FOE = 1;

	private static final String SOURCE = "native Foe takes integer number returns player\n"
			+ "native Target takes nothing returns unit\nglobals\ninteger clock = 0\nendglobals\n"
			+ "function Clock takes nothing returns nothing\nloop\ncall Sleep(1)\nset clock = clock + 1\nendloop\nendfunction\n"
			+ "function Guards takes nothing returns nothing\nloop\nif GetUnitCount('hb01') < 2 then\n"
			+ "call SetProduce(1, 'hb01', -1)\nendif\ncall FillGuardPosts()\ncall ReturnGuardPosts()\ncall Sleep(2)\n"
			+ "endloop\nendfunction\n"
			+ "function Form takes integer size, integer due returns nothing\nloop\ncall InitAssault()\n"
			+ "if not AddAssault(size, 'ha01') then\nif GetUnitCount('ha01') == GetUnitCountDone('ha01') then\n"
			+ "call SetProduce(1, 'ha01', -1)\nendif\nendif\nexitwhen clock >= due\ncall Sleep(2)\nendloop\nendfunction\n"
			+ "function Home takes integer due returns nothing\nloop\nexitwhen clock >= due\ncall Sleep(1)\nendloop\n"
			+ "call ClearCaptainTargets()\ncall CaptainGoHome()\nendfunction\n"
			+ "function main takes nothing returns nothing\ncall SetCampaignAI()\ncall StopGathering()\ncall CreateCaptains()\n"
			+ "call SetReplacementCount(3)\ncall StartThread(function Clock)\ncall StartThread(function Guards)\n"
			+ "call Form(3, 20)\ncall Log(1)\ncall AttackMoveKill(Target())\ncall Home(55)\n"
			+ "call ClearHarvestAI()\ncall HarvestGold(0, 2)\ncall HarvestWood(0, 2)\n"
			+ "call Form(3, 75)\ncall Log(2)\ncall SuicidePlayer(Foe(1), false)\ncall Sleep(15)\ncall ClearHarvestAI()\n"
			+ "call Form(3, 110)\ncall Log(3)\ncall SuicideUnit(3, 'ha01')\n"
			+ "call Form(3, 130)\ncall Log(4)\ncall AttackMoveKill(Target())\n"
			+ "loop\nexitwhen CommandsWaiting() > 0\ncall Sleep(1)\nendloop\ncall Log(GetLastCommand())\ncall PopLastCommand()\n"
			+ "call CaptainGoHome()\ncall Form(2, 175)\ncall Log(5)\ncall CaptainAttack(4000, 4000)\n"
			+ "loop\ncall Sleep(5)\nendloop\nendfunction\n";

	private static List<CUnit> units(final CSimulation game, final int player, final String type) {
		final List<CUnit> units = new ArrayList<>();
		for (final CUnit unit : game.getUnitsIncludingNew()) {
			if ((unit.getPlayerIndex() == player) && !unit.isDead() && type.equals(unit.getTypeId().toString())) {
				units.add(unit);
			}
		}
		return units;
	}

	private static Script mission() throws Exception {
		final CSimulation game = new ComputerPlayersEconomyTest.Match(0, false, 2).game;
		for (int i = 0; i < 2; i++) {
			game.getPlayer(i).setAiScript(null);
			game.getPlayer(i).setGold(100000);
			game.getPlayer(i).setLumber(100000);
		}
		final CUnit hall = units(game, 0, "hall").get(0);
		final CUnit foe = units(game, FOE, "hall").get(0);
		unit(game, "barr", 0, hall.getX() + 100, hall.getY() + 600);
		for (int i = 0; i < 3; i++) {
			unit(game, "farm", 0, hall.getX() - 600, (hall.getY() - 300) + (i * 200));
		}
		for (int i = 0; i < 2; i++) {
			unit(game, "hb01", 0, hall.getX() + 900, (hall.getY() - 300) + (i * 300));
			unit(game, "farm", FOE, foe.getX(), foe.getY() + 1200 + (i * 400));
			unit(game, "ha01", FOE, foe.getX() + 300, foe.getY() + 900 + (i * 100));
		}
		final Script script = new Script(game, 0);
		script.program.getJassNativeManager().createNative("Foe", (arguments, scope, triggerScope) -> new HandleJassValue(
				script.type("player"), game.getPlayer(arguments.get(0).visit(IntegerJassValueVisitor.getInstance()))));
		script.program.getJassNativeManager().createNative("Target", (arguments, scope, triggerScope) -> {
			final List<CUnit> farms = units(game, FOE, "farm");
			return script.unit(farms.isEmpty() ? null : farms.get(0));
		});
		return script.start(SOURCE);
	}

	/** What the triggers of the map do in this second. */
	private static void happen(final Script script, final int second) {
		final CSimulation game = script.game;
		final List<CUnit> soldiers = units(game, 0, "ha01");
		switch (second) {
		case 40:
			units(game, FOE, "farm").get(0).setLife(game, 0);
			break;
		case 65:
			unit(game, "ha01", FOE, 4000, 4000).changeOwner(game, 0, true);
			break;
		case 80:
			if (!soldiers.isEmpty()) {
				soldiers.get(0).changeOwner(game, FOE, true);
			}
			break;
		case 95:
			for (final CUnit guard : units(game, 0, "hb01")) {
				guard.setLife(game, 0);
			}
			break;
		case 120:
			script.environment.setPaused(true);
			break;
		case 125:
			script.environment.setPaused(false);
			break;
		case 145:
			for (final CUnit target : units(game, FOE, "farm")) {
				game.removeUnit(target);
			}
			break;
		case 152:
			script.environment.command(9, 0);
			break;
		default:
			break;
		}
	}

	private static String state(final AIController ai) {
		boolean fights = false;
		for (final CUnit unit : ai.attackCaptain.getMembers()) {
			fights |= unit.getCurrentBehavior() instanceof CBehaviorAttack;
		}
		return (ai.attackCaptain.hasGoal() ? "goal" : "no goal") + (fights ? ", fights" : "")
				+ (ai.suicideTarget != null ? ", to its death" : "") + (ai.attackCaptain.size() == 0 ? ", empty" : "");
	}

	@Test
	void aMissionSavedInAnyOfItsStatesGoesOnTheSame() throws Exception {
		final Script script = mission();
		final Set<String> states = new TreeSet<>();
		final List<Script> copies = new ArrayList<>();
		final List<Integer> since = new ArrayList<>();
		final List<Integer> logged = new ArrayList<>();
		for (int step = 0; step < (LENGTH * SECOND); step++) {
			final int second = step / SECOND;
			if ((step % SECOND) == 0) {
				happen(script, second);
				for (final Script copy : copies) {
					happen(copy, second);
				}
			}
			if ((step > 0) && ((step % ((BETWEEN_SAVES * SECOND) + 3)) == 0)) {
				final Script copy = mission();
				ComputerPlayersSaveTest.load(script.game, new JassAIEnvironment[] { script.environment }, new Object[0],
						copy.game, new JassAIEnvironment[] { copy.environment }, new Object[0]);
				copies.add(copy);
				since.add(step);
				logged.add(script.log.size());
				states.add(state(script.ai));
			}
			script.game.update();
			for (int i = 0; i < copies.size(); i++) {
				final Script copy = copies.get(i);
				copy.game.update();
				final String name = "saved at " + since.get(i) + ", step " + step;
				assertEquals(ComputerPlayersSaveTest.unitsOf(script.game), ComputerPlayersSaveTest.unitsOf(copy.game), name);
				assertEquals(script.log.subList(logged.get(i), script.log.size()), copy.log, name);
				assertEquals(state(script.ai), state(copy.ai), name);
			}
			if (!copies.isEmpty() && (step > (since.get(0) + (FOLLOWED * SECOND)))) {
				final Script copy = copies.remove(0);
				assertEquals(SimulationChecksum.compute(script.game), SimulationChecksum.compute(copy.game));
				SimulationChecksum.gameClosed(copy.game);
				assertEquals(0, copy.errors());
				since.remove(0);
				logged.remove(0);
			}
		}
		SimulationChecksum.gameClosed(script.game);
		assertEquals(0, script.errors());
		final List<String> waves = new ArrayList<>();
		for (final String line : script.log) {
			waves.add(line.split(" ")[1]);
		}
		assertEquals(List.of("1", "2", "3", "4", "9", "5"), waves);
		assertTrue(states.containsAll(Set.of("no goal", "no goal, empty", "goal", "goal, fights", "goal, to its death",
				"goal, fights, to its death")), states.toString());
	}
}
