package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Weapons with numbers no unit of the game has. */
class OddWeaponsTest {
	private static final float LIFE = 1000000;

	/** What the target, the unit behind it and the one beside it lose by one shot. */
	private static float[] lostByOneShot(final String kind, final String... more) throws IOException {
		final ScriptedGame game = new ScriptedGame(new ScriptedGame.Data().units("[x002]", ScriptedGame.FIGHTER, "acquire=0",
				"weapTp1=" + kind, "cool1=100", "dmgplus1=99", "dice1=1", "sides1=1", "rangeN1=500", "Missilespeed=900", "MissileHoming=1",
				"splashTargs1=ground,enemy", "targCount1=3", "Farea1=100", "damageLoss1=0", String.join("\n", more), "[x003]",
				ScriptedGame.FIGHTER, "acquire=0", "weapsOn=0", "regenHP=0", "def=0", "HP=" + (int) LIFE));
		try {
			game.playTo(1);
			final CUnit attacker = game.unit("x002", 0, 1000, 1000);
			final CUnit[] targets = { game.unit("x003", 1, 1400, 1000), game.unit("x003", 1, 1480, 1000), game.unit("x003", 1, 1400, 1090) };
			game.step(2);
			assertTrue(attacker.order(game.simulation, OrderIds.attack, targets[0]));
			game.step(60);
			final float[] lost = new float[targets.length];
			for (int i = 0; i < lost.length; i++) {
				lost[i] = LIFE - targets[i].getLife();
			}
			return lost;
		}
		finally {
			game.close();
		}
	}

	@Test
	void aSplashOverTheWholeMapHitsAllOfIt() throws IOException {
		for (final String area : new String[] { "99999", "2147483647" }) {
			for (final float lost : lostByOneShot("msplash", "Farea1=" + area)) {
				assertEquals(100, lost, 0.01, area);
			}
		}
	}

	@Test
	void aBounceThatLosesMoreThanAllOfItsDamageDoesNone() throws IOException {
		final float[] lost = lostByOneShot("mbounce", "damageLoss1=3");
		assertEquals(100, lost[0], 0.01);
		assertEquals(0, lost[1] + lost[2], 0.01);
	}
}
