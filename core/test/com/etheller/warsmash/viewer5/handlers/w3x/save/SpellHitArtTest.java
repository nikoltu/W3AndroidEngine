package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** The art a spell shows on the unit it is aimed at, besides the rows of {@link SpellArtTest}. */
class SpellHitArtTest {
	@Test
	void aControlledMindShowsTheArtOfCasterAndTarget() throws Exception {
		final DrawnStage stage = new DrawnStage();
		stage.ability("Ax01", "AHmc", "DataA1=9", "Dur1=5", "HeroDur1=5", "Rng1=800", "BuffID1=Bx01",
				"targs1=ground,enemy").unitType("u001", "abilList=Ax01").unitType("u002").start();
		final CUnit caster = stage.place("u001", 0, 1000, 1000);
		final CUnit target = stage.place("u002", 1, 1300, 1000);
		stage.order(caster, "Ax01", OrderIds.mindcontrol, target);
		stage.play(60);
		assertEquals(0, target.getPlayerIndex());
		assertTrue(stage.drawn.contains("CASTER of Ax01 on " + caster.getHandleId()), stage.drawn::toString);
		assertTrue(stage.drawn.contains("TARGET of Ax01 on " + target.getHandleId()), stage.drawn::toString);
		stage.game.close();
	}

	@Test
	void onlyTheUnitAnAcidBombIsThrownAtShowsTheArtOfTheAbility() throws Exception {
		final DrawnStage stage = new DrawnStage();
		stage.ability("Ax01", "ANab", "DataA1=0", "DataC1=1", "DataD1=1", "DataE1=1", "Dur1=5", "HeroDur1=5",
				"Rng1=800", "Area1=300", "Missilespeed=900", "BuffID1=Bx01", "targs1=ground,enemy")
				.unitType("u001", "abilList=Ax01").unitType("u002").start();
		final CUnit caster = stage.place("u001", 0, 1000, 1000);
		final CUnit target = stage.place("u002", 1, 1400, 1000);
		final CUnit beside = stage.place("u002", 1, 1500, 1000);
		stage.order(caster, "Ax01", OrderIds.acidbomb, target);
		stage.play(80);
		assertTrue(stage.drawn.contains("TARGET of Ax01 on " + target.getHandleId()), stage.drawn::toString);
		assertTrue(stage.drawn.contains("TARGET of Bx01 on " + beside.getHandleId()), stage.drawn::toString);
		assertFalse(stage.drawn.contains("TARGET of Ax01 on " + beside.getHandleId()), stage.drawn::toString);
		stage.game.close();
	}
}
