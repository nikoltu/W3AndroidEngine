package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/** Heroes an altar brings back in maps whose constants ask for more than all of the life and mana, or for less than none. */
class RevivedFullestTest {
	private static final class Story extends ContinuedGame.Story {
		private final String factors;

		private Story(final String factors) {
			this.factors = factors;
		}

		@Override
		String misc() {
			return "ReviveBaseFactor=0.4\nReviveMaxFactor=4\nReviveTimeFactor=0.65\nReviveMaxTimeFactor=2\n" + this.factors;
		}

		@Override
		String units() {
			return String.join("\n", "[Xh01]", ScriptedGame.FIGHTER, "acquire=0", "STR=22", "AGI=13", "INT=17", "manaN=100",
					"Primary=STR", "Propernames=First", "[x0b4]", "isbldg=1", "collision=36", "HP=500", "Revive=1",
					"fmade=40");
		}
	}

	private static void revive(final String factors, final boolean full) throws IOException {
		final ContinuedGame game = new ContinuedGame(new Story(factors));
		try {
			game.playTo(1);
			game.game.getPlayer(0).setGold(5000);
			final CUnit hero = game.game.createUnitSimple(War3ID.fromString("Xh01"), 0, 1000, 1000, 270);
			final CUnit altar = game.place("x0b4", 0, 600, 1024);
			game.game.getPlayer(0).setUnitFoodMade(altar, 40);
			game.playTo(3);
			hero.kill(game.game);
			game.playTo(100);
			altar.queueRevivingHero(game.game, hero);
			for (int tick = 101; hero.isDead() && (tick < 1500); tick++) {
				game.playTo(tick);
			}
			assertFalse(hero.isDead());
			assertEquals(hero.getMaximumLife(), hero.getLife(), 1f);
			assertEquals(full ? hero.getMaximumMana() : 0, hero.getMana(), 1f);
		}
		finally {
			game.close();
		}
	}

	@Test
	void moreThanAllIsAll() throws IOException {
		revive("HeroReviveLifeFactor=5\nHeroReviveManaFactor=7\nHeroReviveManaStart=0", true);
	}

	@Test
	void lessThanNoManaIsNone() throws IOException {
		revive("HeroReviveLifeFactor=1\nHeroReviveManaFactor=-1\nHeroReviveManaStart=0", false);
	}
}
