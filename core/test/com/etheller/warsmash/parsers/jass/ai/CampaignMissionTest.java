package com.etheller.warsmash.parsers.jass.ai;

import static com.etheller.warsmash.parsers.jass.ai.ComputerPlayerNativesTest.unit;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.warsmash.parsers.jass.ai.ComputerPlayerNativesTest.Script;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;

/** What a mission asks of its computer players for half an hour: waves, guards, targets that are gone, allies. */
class CampaignMissionTest {
	private static final int SECOND = ComputerPlayersEnduranceTest.SECOND;
	private static final int MINUTE = 60 * SECOND;
	private static final int FOE = 1;

	private static final String BASICS = "native Foe takes integer number returns player\n"
			+ "native Target takes nothing returns unit\nglobals\ninteger clock = 0\nendglobals\n"
			+ "function Clock takes nothing returns nothing\nloop\ncall Sleep(1)\nset clock = clock + 1\nendloop\nendfunction\n"
			+ "function Guards takes nothing returns nothing\nloop\nif GetUnitCount('hb01') < 3 then\n"
			+ "call SetProduce(1, 'hb01', -1)\nendif\ncall FillGuardPosts()\ncall ReturnGuardPosts()\ncall Sleep(2)\n"
			+ "endloop\nendfunction\n"
			+ "function Begin takes nothing returns nothing\ncall SetCampaignAI()\ncall StopGathering()\ncall CreateCaptains()\n"
			+ "call SetIgnoreInjured(false)\ncall StartThread(function Clock)\nendfunction\n"
			+ "function Form takes integer size, integer due returns nothing\nloop\ncall InitAssault()\n"
			+ "if not AddAssault(size, 'ha01') then\nif GetUnitCount('ha01') == GetUnitCountDone('ha01') then\n"
			+ "call SetProduce(1, 'ha01', -1)\nendif\nendif\n"
			+ "exitwhen clock >= due\ncall Sleep(2)\nendloop\nendfunction\n";

	private CSimulation game;
	private final List<Script> scripts = new ArrayList<>();
	private CUnit target;

	private void mission(final int players) throws Exception {
		this.game = new ComputerPlayersEconomyTest.Match(0, false, players).game;
		for (final CUnit unit : new ArrayList<>(this.game.getUnitsIncludingNew())) {
			if (this.game.isNeutralAggressive(unit.getPlayerIndex())) {
				this.game.removeUnit(unit);
			}
		}
		for (int i = 0; i < players; i++) {
			this.game.getPlayer(i).setAiScript(null);
			this.game.getPlayer(i).setGold(100000);
			this.game.getPlayer(i).setLumber(100000);
		}
	}

	private Script script(final int player, final String main) throws Exception {
		final Script script = new Script(this.game, player);
		script.program.getJassNativeManager().createNative("Target",
				(arguments, scope, triggerScope) -> script.unit(this.target));
		script.program.getJassNativeManager().createNative("Foe", (arguments, scope, triggerScope) -> new HandleJassValue(
				script.type("player"), this.game.getPlayer(arguments.get(0).visit(IntegerJassValueVisitor.getInstance()))));
		script.start(BASICS + "function main takes nothing returns nothing\nlocal integer wave = 1\ncall Begin()\n" + main
				+ "endfunction\n");
		this.scripts.add(script);
		final CUnit hall = hall(player);
		unit(this.game, "barr", player, hall.getX() + 100, hall.getY() + 600);
		for (int i = 0; i < 3; i++) {
			unit(this.game, "farm", player, hall.getX() - 600, hall.getY() - 300 + (i * 200));
		}
		return script;
	}

	private CUnit hall(final int player) {
		for (final CUnit unit : this.game.getUnitsIncludingNew()) {
			if ((unit.getPlayerIndex() == player) && !unit.isDead() && "hall".equals(unit.getTypeId().toString())) {
				return unit;
			}
		}
		throw new AssertionError("no hall");
	}

	private List<CUnit> soldiers(final int player) {
		return units(player, "ha01");
	}

	private List<CUnit> units(final int player, final String type) {
		final List<CUnit> soldiers = new ArrayList<>();
		for (final CUnit unit : this.game.getUnits()) {
			if ((unit.getPlayerIndex() == player) && !unit.isDead() && type.equals(unit.getTypeId().toString())) {
				soldiers.add(unit);
			}
		}
		return soldiers;
	}

	private void play(final int steps, final Consumer<Integer> each) {
		for (int i = 0; i < steps; i++) {
			each.accept(this.game.getGameTurnTick());
			this.game.update();
		}
	}

	private int killThoseOnTheirWay(final int player) {
		int killed = 0;
		final CUnit hall = hall(player);
		for (final CUnit unit : soldiers(player)) {
			if (unit.distance(hall.getX(), hall.getY()) > 1500) {
				unit.setLife(this.game, 0);
				killed++;
			}
		}
		return killed;
	}

	@AfterEach
	void noCallWasBroken() {
		SimulationChecksum.gameClosed(this.game);
		for (final Script script : this.scripts) {
			assertEquals(0, script.errors());
		}
	}

	/** The goal is taken back, as recruits would else go after a wave that has died, one by one (not measured). */
	private static final String WAVES = "loop\ncall Form(3, wave * 90)\ncall SuicidePlayer(Foe(1), false)\ncall Log(wave)\n"
			+ "loop\ncall Sleep(2)\nexitwhen CaptainIsEmpty() or clock > wave * 90 + 60\nendloop\ncall ClearCaptainTargets()\n"
			+ "call CaptainGoHome()\nset wave = wave + 1\nendloop\n";

	@Test
	void wavesComeAtTheirTimesForHalfAnHourThoughAllAreKilled() throws Exception {
		mission(2);
		final Script script = script(0, WAVES);
		final int[] killed = new int[40];
		play(30 * MINUTE, (tick) -> killed[Math.max(0, (tick / SECOND) - 5) / 90] += killThoseOnTheirWay(0));
		final StringBuilder waves = new StringBuilder();
		for (int wave = 1; wave < 20; wave++) {
			waves.append(killed[wave]).append(' ');
		}
		assertEquals("3 ".repeat(19), waves.toString());
		for (int wave = 1; wave < 20; wave++) {
			final String[] line = script.log.get(wave - 1).split(" ");
			assertEquals(String.valueOf(wave), line[1]);
			assertEquals(wave * 90, Integer.parseInt(line[0]) / (float) SECOND, 3);
		}
	}

	/** The guards of the start are trained again, as often as the script allows, and go to their places; so do the posts'. */
	@Test
	void guardsAreReplacedWhileTheWavesGoOn() throws Exception {
		mission(2);
		final CUnit hall = hall(0);
		final float[][] places = { { hall.getX() + 900, hall.getY() - 300 }, { hall.getX() + 900, hall.getY() },
				{ hall.getX() - 100, hall.getY() + 1100 } };
		for (int i = 0; i < 2; i++) {
			unit(this.game, "hb01", 0, places[i][0], places[i][1]);
		}
		script(0, "call SetReplacementCount(4)\ncall AddGuardPost('hb01', " + places[2][0] + ", " + places[2][1] + ")\n"
				+ "call StartThread(function Guards)\n" + WAVES);
		final List<String> kept = new ArrayList<>();
		play(18 * MINUTE, (tick) -> {
			killThoseOnTheirWay(0);
			if (((tick % (3 * MINUTE)) == (170 * SECOND))) {
				final StringBuilder there = new StringBuilder();
				for (final float[] place : places) {
					int count = 0;
					for (final CUnit unit : units(0, "hb01")) {
						if (unit.distance(place[0], place[1]) < 120) {
							unit.setLife(this.game, 0);
							count++;
						}
					}
					there.append(count);
				}
				kept.add(there.toString());
			}
		});
		assertEquals("111 111 111 111 111 001", String.join(" ", kept));
	}

	/** One after the other the target falls, is removed, is hidden, goes to an ally or cannot be hurt, on the way or before. */
	@Test
	void aTargetThatIsGoneHoldsNoWaveUp() throws Exception {
		for (final boolean before : new boolean[] { false, true }) {
			this.scripts.clear();
			mission(3);
			this.game.getPlayer(0).setAlliance(2, CAllianceType.PASSIVE, true);
			this.game.getPlayer(2).setAlliance(0, CAllianceType.PASSIVE, true);
			final Script script = script(0, "loop\ncall Form(3, wave * 90)\ncall Log(wave)\ncall AttackMoveKill(Target())\nloop\n"
					+ "call Sleep(2)\nexitwhen CaptainIsEmpty() or CaptainAtGoal() or CaptainRetreating() or clock > wave * 90 + 60\n"
					+ "endloop\ncall ClearCaptainTargets()\ncall CaptainGoHome()\nset wave = wave + 1\nendloop\n");
			final CUnit foe = hall(FOE);
			this.target = unit(this.game, "farm", FOE, foe.getX(), foe.getY() + 2000);
			final int[] round = { 0 };
			final List<String> seen = new ArrayList<>();
			play(15 * MINUTE, (tick) -> {
				final int second = tick % (90 * SECOND);
				if ((tick > MINUTE) && (second == ((before ? 88 : 5) * SECOND)) && (this.target != null)) {
					switch (round[0]++ % 5) {
					case 0:
						this.target.setLife(this.game, 0);
						break;
					case 1:
						this.game.removeUnit(this.target);
						break;
					case 2:
						this.target.setHidden(true);
						break;
					case 3:
						this.target.changeOwner(this.game, 2, true);
						break;
					default:
						this.target.setInvulnerable(this.game, true);
					}
				}
				if ((tick > MINUTE) && (second == (70 * SECOND))) {
					final AICaptain captain = script.ai.attackCaptain;
					int home = 0;
					for (final CUnit unit : soldiers(0)) {
						home += unit.distance(hall(0).getX(), hall(0).getY()) < 1500 ? 1 : 0;
					}
					seen.add((captain.hasGoal() ? "goal" : "") + home);
					this.target = unit(this.game, "farm", FOE, foe.getX(), foe.getY() + 2000);
				}
			});
			assertEquals("[3, 3, 3, 3, 3, 3, 3, 3, 3, 3]", seen.toString(), before ? "gone before" : "gone on the way");
			assertEquals(9, script.log.size());
		}
	}

	@Test
	void alliesAttackOneTargetAndThenTheNext() throws Exception {
		mission(4);
		final int[] team = { 0, 2, 3 };
		for (final int one : team) {
			for (final int other : team) {
				if (one != other) {
					this.game.getPlayer(one).setAlliance(other, CAllianceType.PASSIVE, true);
				}
			}
		}
		final String rest = "loop\ncall Sleep(2)\nexitwhen CaptainIsEmpty() or GetAllianceTarget() == null or clock > wave * 90 + 80\nendloop\n"
				+ "call CaptainGoHome()\nset wave = wave + 1\nendloop\n";
		script(0, "loop\ncall Form(3, wave * 90)\ncall SetAllianceTarget(Target())\ncall AttackMoveKill(GetAllianceTarget())\n" + rest);
		for (int i = 1; i < 3; i++) {
			script(team[i], "loop\ncall Form(3, wave * 90 + 2)\ncall AttackMoveKill(GetAllianceTarget())\n" + rest);
		}
		final CUnit foe = hall(FOE);
		this.target = unit(this.game, "farm", FOE, foe.getX(), foe.getY() + 1200);
		final List<String> goals = new ArrayList<>();
		play(12 * MINUTE, (tick) -> {
			if ((tick > MINUTE) && ((tick % (90 * SECOND)) == (6 * SECOND))) {
				final StringBuilder same = new StringBuilder();
				for (final Script script : this.scripts) {
					same.append(script.ai.attackCaptain.getGoalUnit() == this.target ? "=" : "x").append(script.ai.attackCaptain.size());
				}
				goals.add(same.toString());
			}
			if ((tick > MINUTE) && ((tick % (90 * SECOND)) == (40 * SECOND))) {
				this.target.setLife(this.game, 0);
				this.target = unit(this.game, "farm", FOE, foe.getX(), foe.getY() + 1200);
			}
		});
		assertEquals("=3=3=3 ".repeat(7).trim(), String.join(" ", goals));
	}
}
