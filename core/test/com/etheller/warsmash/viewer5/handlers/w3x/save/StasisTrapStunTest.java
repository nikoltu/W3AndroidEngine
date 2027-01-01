package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/**
 * Measured on the original with the data of the game: the trap stuns a footman and a grunt for 6 seconds and a paladin for
 * 2.5, and what a script finds on them is the general stun BPSE, not the trap's own Bsta.
 */
class StasisTrapStunTest {
	private static final String HERO = "Vh01";

	@Test
	void aTrapStunsHeroesForTheHeroDurationAndOthersForItsStunDuration() throws IOException {
		final SpellStage stage = new SpellStage("Asta").unitType(HERO, "STR=22", "AGI=13", "INT=17", "Primary=STR",
				"Propernames=First", "nameCount=1")
				.with("Asta", "DataA1=1", "DataB1=400", "DataC1=400", "DataD1=6", "Dur1=60", "HeroDur1=2.5", "BuffID1=Bsta")
				.start();
		final CUnit caster = stage.place(BehaviorSpells.caster("Asta"), 0, 600, 600);
		final CUnit unit = stage.place(BehaviorSpells.PLAIN, 1, 1000, 1200);
		final CUnit hero = stage.place(HERO, 1, 1200, 1000);
		stage.play(2);
		stage.orders.add(() -> BehaviorSpells.order(stage.game, caster, "Asta", unit, false));
		int unitSteps = 0;
		int heroSteps = 0;
		for (int step = 0; step < 300; step++) {
			stage.play(1);
			for (final CUnit stunned : new CUnit[] { unit, hero }) {
				assertNull(BehaviorSpells.ability(stunned, "Bsta"));
				assertEquals(stunned.isStunnedBySpell(), BehaviorSpells.ability(stunned, "BPSE") != null);
			}
			unitSteps += unit.isStunnedBySpell() ? 1 : 0;
			heroSteps += hero.isStunnedBySpell() ? 1 : 0;
		}
		assertEquals(120, unitSteps);
		assertEquals(50, heroSteps);
		stage.game.close();
	}
}
