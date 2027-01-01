package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/** Attributes a script sets to more than any life or mana can be. */
class HugeAttributesTest {
	@Test
	void aHeroOfEndlessStrengthAndIntelligenceLives() throws IOException {
		final ScriptedGame game = new ScriptedGame(new ScriptedGame.Data()
				.units("[Xh01]", ScriptedGame.FIGHTER, "acquire=0", "STR=22", "AGI=13", "INT=17", "manaN=100", "Primary=STR",
						"Propernames=First")
				.script("native SetHeroStr takes unit u, integer i, boolean b returns nothing",
						"native SetHeroInt takes unit u, integer i, boolean b returns nothing"));
		try {
			game.playTo(1);
			final CUnit hero = game.unit("Xh01", 0, 1000, 1000);
			game.step(2);
			final int life = hero.getMaximumLife();
			final int mana = hero.getMaximumMana();
			for (final int value : new int[] { 99999999, Integer.MAX_VALUE }) {
				game.call("SetHeroStr", hero, value, true);
				game.call("SetHeroInt", hero, value, true);
				game.step(2);
				assertFalse(hero.isDead(), "dead with " + value);
				assertTrue(hero.getMaximumLife() > 100000000, "life " + hero.getMaximumLife());
				assertTrue(hero.getMaximumMana() > 100000000, "mana " + hero.getMaximumMana());
				assertTrue((hero.getMana() >= 0) && (hero.getLife() > 0));
				game.call("SetHeroStr", hero, 22, true);
				game.call("SetHeroInt", hero, 17, true);
				game.step(2);
				assertEquals(life, hero.getMaximumLife());
				assertEquals(mana, hero.getMaximumMana());
			}
		}
		finally {
			game.close();
		}
	}
}
