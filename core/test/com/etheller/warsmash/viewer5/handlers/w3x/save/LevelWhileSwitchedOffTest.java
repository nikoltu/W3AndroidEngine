package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;

/** An ability its player may not have is switched off from the start; a script can still set its level. */
class LevelWhileSwitchedOffTest {
	private static final String[] ABILITIES = { "AIva", "AIDB", "Apo2", "Aliq", "Aven", "Apts", "Afra", "Afrb", "Aspa",
			"ANdo", "ANpa", "AHtc", "Absk", "AHav", "Auhf", "AUfu", "Ablo", "Afzy", "Acri", "ANht", "ANso", "AUts", "AIsr",
			"Apiv", "Agho", "Aeth", "Agyv", "Aamk", "AHbn", "Aslo", "Ainf", "ANsi", "Aroa", "Afae", "AOwk", "AIdd", "Adef",
			"Acan" };

	private static OldSaveWorld world(final String ability) throws IOException {
		return new OldSaveWorld("[ygat]" + OldSaveWorld.FIGHTER + "acquire=0\nweapsOn=0\nabilList=" + ability + "\n",
				"[" + ability + "]\ncode=" + ability + "\nlevels=2\nRng1=300\nRng2=400\nArea1=300\nArea2=400\nDur1=5\nDur2=6\n"
						+ "DataA1=0.5\nDataB1=0.5\nDataC1=1\nDataD1=0.5\nDataE1=0.5\n"
						+ "DataA2=0.6\nDataB2=0.6\nDataC2=2\nDataD2=0.6\nDataE2=0.6\n"
						+ "BuffID1=Bone\nBuffID2=Bone\ntargs1=ground,enemy,friend,self\ntargs2=ground,enemy,friend,self\n");
	}

	private static CUnit switchedOffAndLeveled(final OldSaveWorld world, final String ability) {
		final War3ID id = War3ID.fromString(ability);
		world.game.getPlayer(0).setAbilityEnabled(world.game, id, false);
		final CUnit unit = world.game.createUnit(War3ID.fromString("ygat"), 0, 1500, 2000, 0);
		world.step(2);
		world.game.getAbilityData().getAbilityType(id).setLevel(world.game, unit,
				(CLevelingAbility) unit.getAbilityByRawcode(id), 2);
		return unit;
	}

	@Test
	void theLevelOfAnyIsSetAndItIsSwitchedOnAfterwards() throws IOException {
		final StringBuilder wrong = new StringBuilder();
		for (final String ability : ABILITIES) {
			final OldSaveWorld world = world(ability);
			try {
				switchedOffAndLeveled(world, ability);
				world.game.getPlayer(0).setAbilityEnabled(world.game, War3ID.fromString(ability), true);
				world.step(5);
			}
			catch (final RuntimeException e) {
				wrong.append(ability).append(' ').append(e).append(" at ").append(e.getStackTrace()[0]).append('\n');
			}
		}
		assertEquals("", wrong.toString());
	}

	@Test
	void itGivesNothingUntilItIsSwitchedOnAndThenWhatItsLevelGives() throws IOException {
		final OldSaveWorld world = world("AUts");
		final CUnit unit = switchedOffAndLeveled(world, "AUts");
		assertEquals(0f, unit.getTotalTemporaryDefenseBonus());
		world.game.getPlayer(0).setAbilityEnabled(world.game, War3ID.fromString("AUts"), true);
		world.step(2);
		assertEquals(2f, unit.getTotalTemporaryDefenseBonus());
	}
}
