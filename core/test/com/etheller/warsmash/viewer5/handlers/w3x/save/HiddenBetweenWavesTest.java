package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Spells that come in waves hit those that nobody of the caster's side can see as well. */
class HiddenBetweenWavesTest {
	private static final int LIFE = 9000;
	private static final float[][] PLACES = { { 0, 0 }, { 100, 0 }, { 0, 200 }, { -250, 50 }, { 300, -150 }, { -100, -420 } };

	private enum Hidden {
		NEVER, BETWEEN_WAVES, ALWAYS
	}

	@ParameterizedTest
	@CsvSource({ "AHbz, " + OrderIds.blizzard + ", DataA1=10 DataB1=50 DataC1=10 DataD1=0.5 DataF1=9999 Cast1=1 Area1=450",
			"ANvc, " + OrderIds.volcano + ", DataA1=3 DataB1=10 DataC1=3 DataD1=3 DataE1=100 DataF1=0.5 Dur1=1 HeroDur1=1 Area1=500",
			"ANst, " + OrderIds.stampede + ", DataA1=5 DataB1=60 DataC1=45 DataD1=200 DataE1=0.3 Dur1=30 HeroDur1=30 Area1=1000" })
	void theHiddenLoseAsMuchAsTheOthers(final String id, final int order, final String data) throws IOException {
		final float[] seen = lost(id, order, data.split(" "), Hidden.NEVER);
		for (final float one : seen) {
			assertTrue(one > 0, "every place is hit");
		}
		assertArrayEquals(seen, lost(id, order, data.split(" "), Hidden.BETWEEN_WAVES));
		assertArrayEquals(seen, lost(id, order, data.split(" "), Hidden.ALWAYS));
	}

	private static float[] lost(final String id, final int order, final String[] data, final Hidden hidden) throws IOException {
		final SpellStage stage = new SpellStage(id, "Apiv").with("Apiv", "Dur1=0", "HeroDur1=0", "DataA1=0");
		if (BehaviorSpells.KINDS.containsKey(id)) {
			stage.with(id, data);
		}
		else {
			stage.ability(id, id, String.join("\n", data), "Rng1=800", "Cost1=1", "Cool1=90", "Missilespeed=700",
					"BuffID1=B" + id.substring(1), "EfctID1=X" + id.substring(1), "targs1=ground,enemy,neutral,organic");
		}
		stage.ability("XNvc", "XNvc", "Missilespeed=500");
		stage.unitType("t0ca", "regenHP=0", "weapsOn=0", "castpt=0", "castbsw=0", "propWin=180", "abilList=" + id);
		stage.unitType("t0sm", "regenHP=0", "weapsOn=0", "def=0", "HP=" + LIFE, "abilList=" + (hidden == Hidden.ALWAYS ? "Apiv" : ""));
		stage.start();
		try {
			final CUnit caster = stage.place("t0ca", 0, 1000, 1500);
			final float x = id.equals("ANst") ? 1060 : 1600;
			final CUnit[] units = new CUnit[PLACES.length];
			for (int i = 0; i < units.length; i++) {
				units[i] = stage.place("t0sm", 1, x + PLACES[i][0], 1500 + PLACES[i][1]);
			}
			stage.play(3);
			caster.setMana(500);
			stage.order(caster, id, order, id.equals("ANst") ? 1300 : x, 1500);
			stage.play(200);
			if (hidden == Hidden.BETWEEN_WAVES) {
				for (final CUnit unit : units) {
					unit.add(stage.game.game, stage.game.game.getAbilityData().createAbility(War3ID.fromString("Apiv"),
							stage.game.game.getHandleIdAllocator().createId()));
				}
			}
			stage.play(100);
			if (hidden != Hidden.NEVER) {
				assertEquals(false, units[0].isVisible(stage.game.game, 0));
			}
			stage.play(500);
			final float[] lost = new float[units.length];
			for (int i = 0; i < units.length; i++) {
				lost[i] = LIFE - units[i].getLife();
			}
			return lost;
		}
		finally {
			stage.game.close();
		}
	}
}
