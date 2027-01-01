package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;

/** What a unit answers as its hero data is the first hero ability it has, whatever happens to its abilities. */
class HeroDataOfUnitTest {
	private static final String HERO = String.join("\n", "STR=22", "AGI=13", "INT=17", "Primary=STR",
			"Propernames=First", "nameCount=1", "");

	private static ContinuedGame.Story story() {
		return new ContinuedGame.Story() {
			@Override
			String units() {
				return String.join("\n", "[x001]", OldSaveWorld.FIGHTER, "[x002]", OldSaveWorld.FIGHTER, "[Hx03]",
						OldSaveWorld.FIGHTER, HERO, "[Hx04]", OldSaveWorld.FIGHTER, HERO);
			}

			@Override
			void before(final int step, final ContinuedGame game) {
				if (step == 1) {
					game.place("x001", 0, 1000, 1000);
					game.place("Hx03", 0, 1300, 1000);
				}
			}
		};
	}

	private static CAbilityHero firstOfList(final CUnit unit) {
		for (final CAbility ability : unit.getAbilities()) {
			if (ability instanceof CAbilityHero) {
				return (CAbilityHero) ability;
			}
		}
		return null;
	}

	private static void become(final CUnit unit, final CSimulation game, final String type) {
		unit.setTypeId(game, War3ID.fromString(type), true);
		assertSame(firstOfList(unit), unit.getHeroData(), type);
	}

	@Test
	void itIsTheFirstHeroAbilityOfTheList() throws Exception {
		final ContinuedGame game = new ContinuedGame(story());
		game.start();
		game.playTo(3);
		final CUnit soldier = game.unit("x001", 0, 0);
		final CUnit hero = game.unit("Hx03", 0, 0);
		assertNull(soldier.getHeroData());
		assertNotNull(hero.getHeroData());
		assertSame(firstOfList(hero), hero.getHeroData());

		become(hero, game.game, "Hx04");
		assertNotNull(hero.getHeroData());
		become(hero, game.game, "x002");
		become(hero, game.game, "Hx03");
		become(soldier, game.game, "Hx04");
		assertNotNull(soldier.getHeroData());
		become(soldier, game.game, "x001");

		final CAbilityHero first = hero.getHeroData();
		assertNotNull(first);
		final CAbilityHero second = game.place("Hx04", 1, 1600, 1000).getHeroData();
		assertNotNull(second);
		hero.add(game.game, second);
		assertSame(first, hero.getHeroData());
		hero.remove(game.game, first);
		assertSame(second, hero.getHeroData());
		hero.remove(game.game, second);
		assertNull(hero.getHeroData());
		hero.add(game.game, first);
		assertSame(first, hero.getHeroData());
		game.close();
	}

	@Test
	void aLoadedGameLooksForItAnew() throws Exception {
		final ContinuedGame game = new ContinuedGame(story());
		game.start();
		game.playTo(3);
		final CAbilityHero before = game.unit("Hx03", 0, 0).getHeroData();
		assertNotNull(before);
		final ContinuedGame loaded = game.savedAndLoaded();
		final CUnit hero = loaded.unit("Hx03", 0, 0);
		assertNotNull(hero.getHeroData());
		assertNotSame(before, hero.getHeroData());
		assertSame(firstOfList(hero), hero.getHeroData());
		assertNull(loaded.unit("x001", 0, 0).getHeroData());
		loaded.close();
		game.close();
	}
}
