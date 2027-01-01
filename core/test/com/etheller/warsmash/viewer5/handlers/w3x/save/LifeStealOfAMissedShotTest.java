package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** A shot that lands where its target has left steals no life, and leaves nothing of the theft on the shooter. */
class LifeStealOfAMissedShotTest {
	private static final int LIFE = 4000;

	@ParameterizedTest
	@ValueSource(strings = { "msplash", "artillery" })
	void withoutTheItemTheShooterNoLongerSteals(final String weapon) throws IOException {
		final SpellStage stage = new SpellStage("AIva");
		stage.unitType("t0at", "regenHP=0", "def=0", "cool1=2", "dmgpt1=0.2", "dmgplus1=99", "dice1=1", "sides1=1", "propWin=180",
				"rangeN1=900", "weapTp1=" + weapon, "Missilespeed=900", "MissileHoming=0", "Farea1=50", "Harea1=60", "Qarea1=70",
				"Hfact1=0.5", "Qfact1=0.25", "splashTargs1=ground,enemy", "abilList=AIva");
		stage.unitType("t0pl", "regenHP=0", "weapsOn=0", "def=0");
		stage.start();
		try {
			final CUnit shooter = stage.place("t0at", 0, 1000, 1500);
			final CUnit target = stage.place("t0pl", 1, 1600, 1500);
			stage.play(3);
			shooter.setLife(stage.game.game, LIFE);
			target.setLife(stage.game.game, LIFE);
			stage.order(shooter, "CAbilityAttack", OrderIds.attack, target);
			stage.play(12);
			target.setPoint(1600, 1900, stage.game.game.getWorldCollision(), stage.game.game.getRegionManager());
			stage.play(14);
			assertEquals(LIFE, target.getLife());
			assertEquals(LIFE, shooter.getLife());
			stage.play(45);
			assertEquals(LIFE - 100, target.getLife());
			assertEquals(LIFE + 50, shooter.getLife());
			shooter.remove(stage.game.game, BehaviorSpells.ability(shooter, "AIva"));
			stage.play(40);
			assertEquals(LIFE - 200, target.getLife());
			assertEquals(LIFE + 50, shooter.getLife());
		}
		finally {
			stage.game.close();
		}
	}
}
