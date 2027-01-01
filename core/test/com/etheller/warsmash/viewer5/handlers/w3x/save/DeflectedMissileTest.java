package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** What a unit with Defend sends back flies to the one that shot it. */
class DeflectedMissileTest {
	private static final int LIFE = 4000;

	/** The life the shooter, the one that defends itself and the one beside it lose, when nothing or this happens to the shooter meanwhile. */
	@ParameterizedTest
	@CsvSource({ "missile, pierce, 600, '', 100 10 0", "missile, pierce, 585, '', 100 10 0", "missile, pierce, 607, '', 100 10 0",
			"missile, magic, 600, '', 200 20 0", "missile, normal, 600, '', 0 100 0", "instant, pierce, 600, '', 100 10 0",
			"msplash, pierce, 600, '', 100 10 0", "artillery, pierce, 600, '', 100 10 0", "mline, pierce, 600, '', 100 10 0",
			"mbounce, pierce, 600, '', 100 10 80", "missile, pierce, 600, SAVED, 100 10 0", "mbounce, pierce, 600, SAVED, 100 10 80",
			"missile, pierce, 600, MOVED, 100 10 0", "missile, pierce, 600, GONE, gone 10 0" })
	void itHitsTheShooter(final String weapon, final String attack, final float away, final String what, final String lost)
			throws IOException {
		final SpellStage stage = new SpellStage("Adef").with("Adef", "DataA1=0.5", "DataB1=0", "DataC1=0", "DataD1=0", "DataE1=0.5",
				"DataF1=100", "DataG1=0.2", "DataH1=0.2").constants("DefendDeflection=1");
		stage.unitType("t0at", "regenHP=0", "def=0", "cool1=60", "dmgpt1=0.2", "dmgplus1=99", "dice1=1", "sides1=1", "propWin=180",
				"rangeN1=900", "weapTp1=" + weapon, "atkType1=" + attack, "Missilespeed=900", "MissileHoming=1",
				"Farea1=" + (weapon.equals("mbounce") ? 700 : 50), "Harea1=60", "Qarea1=70", "Hfact1=0.5", "Qfact1=0.25", "spillDist1=300",
				"spillRadius1=60", "damageLoss1=0.2", "targCount1=3", "splashTargs1=ground,enemy");
		stage.unitType("t0de", "regenHP=0", "weapsOn=0", "def=0", "abilList=Adef");
		stage.unitType("t0pl", "regenHP=0", "weapsOn=0", "def=0");
		stage.start();
		try {
			final int[] handles = { stage.place("t0at", 0, 1000, 1500).getHandleId(), stage.place("t0de", 1, 1000 + away, 1500).getHandleId(),
					stage.place("t0pl", 1, 1000 + away, 1600).getHandleId() };
			stage.play(3);
			for (final int handle : handles) {
				stage.game.game.getUnit(handle).setLife(stage.game.game, LIFE);
			}
			final CUnit defender = stage.game.game.getUnit(handles[1]);
			stage.order(defender, "Adef", OrderIds.defend);
			stage.play(4);
			stage.order(stage.game.game.getUnit(handles[0]), "CAbilityAttack", OrderIds.attack, defender);
			for (int i = 0; (i < 40) && (defender.getLife() == LIFE); i++) {
				stage.play(1);
			}
			if ("SAVED".equals(what)) {
				stage.play(3);
				stage.reload();
			}
			else if ("MOVED".equals(what)) {
				stage.game.game.getUnit(handles[0]).setPoint(1000, 1900, stage.game.game.getWorldCollision(),
						stage.game.game.getRegionManager());
			}
			else if ("GONE".equals(what)) {
				stage.game.game.removeUnit(stage.game.game.getUnit(handles[0]));
			}
			stage.play(60);
			final StringBuilder told = new StringBuilder();
			for (final int handle : handles) {
				final CUnit unit = stage.game.game.getUnit(handle);
				told.append(told.length() == 0 ? "" : " ").append(unit == null ? "gone" : String.valueOf(Math.round(LIFE - unit.getLife())));
			}
			assertEquals(lost, told.toString());
		}
		finally {
			stage.game.close();
		}
	}
}
