package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.save.ScriptedGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;

/** What a normal hit takes from a unit by its armor, and the armor an upgrade gives. */
class ArmorDamageTest extends CorpseTestWorld {
	private static final double TOLERANCE = 0.01;
	private static final int LIFE = 5000;

	private double lifeLost(final float armor, final float damage) throws IOException {
		newGame();
		TestObjects.set(this.game.getGameplayConstants(), "defenseArmor", 0.06f);
		TestObjects.set(this.types.get(KNIGHT), "maxLife", LIFE);
		final CUnit source = unit(FOOTMAN, OWNER, X, Y);
		final CUnit target = unit(KNIGHT, OWNER + 1, X + 300, Y);
		target.setMaximumLife(LIFE);
		target.setLife(this.game, LIFE);
		target.setTemporaryDefenseBonus(armor);
		assertEquals(armor, target.getDefense());
		target.damage(this.game, source, new CGenericDamageFlags(true, false), CAttackType.NORMAL, CDamageType.NORMAL, null,
				damage);
		return LIFE - target.getLife();
	}

	/** Below zero only whole points count, and none below -20. */
	@ParameterizedTest
	@CsvSource({ "0, 1000", "-0.5, 1000", "-0.9, 1000", "-1, 1060", "-1.5, 1060", "-1.99, 1060", "-2, 1116.4",
			"-2.9, 1116.4", "-3, 1169.41", "-10, 1461.38", "-19, 1691.37", "-19.9, 1691.37", "-20, 1709.89" })
	void aThousandDamageOnArmorOfNoneAndLess(final float armor, final double lost) throws IOException {
		assertEquals(lost, lifeLost(armor, 1000), TOLERANCE);
	}

	@ParameterizedTest
	@CsvSource({ "1, 94.340", "2, 89.286", "4, 80.645", "6, 73.529", "8, 67.568" })
	void aHundredDamageOnArmor(final float armor, final double lost) throws IOException {
		assertEquals(lost, lifeLost(armor, 100), TOLERANCE);
	}

	/** The upgrade gives each unit what its own type says for a level, whenever the unit was made. */
	@Test
	void anArmorUpgradeCountsForUnitsMadeBeforeAndAfterIt() throws IOException {
		final War3ID plating = War3ID.fromString("Rx02");
		try (ScriptedGame scripted = new ScriptedGame(new ScriptedGame.Data()
				.units("[x001]", ScriptedGame.FIGHTER, "def=2", "defUp=2", "upgrades=Rx02")
				.upgrades("[Rx02]", "Name=Test Plating,Test Plating,Test Plating", "class=armor", "maxlevel=3", "race=human",
						"effect1=rarm"))) {
			scripted.playTo(1);
			final CSimulation simulation = scripted.simulation;
			final CUnit before = scripted.unit("x001", 0, 1000, 1000);
			final CUnit other = scripted.unit("x001", 1, 2000, 1000);
			scripted.step(1);
			assertEquals(2, before.getDefense(), TOLERANCE);
			for (int level = 1; level <= 3; level++) {
				simulation.getPlayer(0).setTechResearched(simulation, plating, level);
				final CUnit after = scripted.unit("x001", 0, 1000, 1000 + (level * 200));
				scripted.step(1);
				assertEquals(2 + (2 * level), before.getDefense(), TOLERANCE, "made before level " + level);
				assertEquals(2 + (2 * level), after.getDefense(), TOLERANCE, "made after level " + level);
				assertEquals(2, other.getDefense(), TOLERANCE, "of another player");
			}
		}
	}
}
