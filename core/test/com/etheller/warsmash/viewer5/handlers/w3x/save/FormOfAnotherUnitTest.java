package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Which units Robo-Goblin and Ethereal Form change, and the events of their casts. */
class FormOfAnotherUnitTest {
	private static final String HERO = "STR=22\nAGI=13\nINT=17\nPrimary=STR\nPropernames=First\nnameCount=1";

	private static SpellStage stage(final String form, final String seconds, final String hero) throws Exception {
		return new SpellStage(form).with(form, "DataA1=u001", "UnitID1=u002", "DataB1=0", "DataC1=0", "DataD1=0", "DataE1=5",
				"DataF1=5", "Dur1=" + seconds, "HeroDur1=0", "Cast1=0", "Cool1=1").unitType("u001", hero, "abilList=" + form)
				.unitType("u002", hero, "abilList=" + form, "HP=9500", "manaN=1600")
				.unitType("Hx03", HERO, "abilList=" + form).unitType("u003", "abilList=" + form).start();
	}

	private static void changes(final String form, final int into, final int back, final String seconds, final String hero)
			throws Exception {
		final SpellStage stage = stage(form, seconds, hero);
		final CUnit unit = stage.place("u001", 0, 1000, 1000);
		stage.play(2);
		stage.order(unit, form, into);
		stage.play(60);
		assertEquals("u002", unit.getTypeId().toString());
		assertEquals(1, stage.steps(unit, SpellStage.EFFECT).size());
		assertEquals(List.of(), stage.steps(unit, SpellStage.FINISH));
		assertEquals(Double.parseDouble(seconds), stage.seconds(unit, SpellStage.EFFECT, SpellStage.ENDCAST), 0.051);
		stage.order(unit, form, back);
		stage.play(60);
		assertEquals("u001", unit.getTypeId().toString());
		stage.game.close();
	}

	private static void leavesAlone(final String form, final int into, final String seconds, final String hero,
			final String type) throws Exception {
		final SpellStage stage = stage(form, seconds, hero);
		final CUnit unit = stage.place(type, 0, 1000, 1000);
		stage.play(2);
		final int life = unit.getMaximumLife();
		final int mana = unit.getMaximumMana();
		for (int cast = 1; cast <= 2; cast++) {
			stage.order(unit, form, into);
			stage.play(60);
			assertEquals(type, unit.getTypeId().toString());
			assertEquals(life, unit.getMaximumLife());
			assertEquals(mana, unit.getMaximumMana());
			assertEquals(cast, stage.steps(unit, SpellStage.CHANNEL).size());
			assertEquals(cast, stage.steps(unit, SpellStage.CAST).size());
			assertEquals(cast, stage.steps(unit, SpellStage.EFFECT).size());
			assertEquals(cast, stage.steps(unit, SpellStage.ENDCAST).size());
			assertEquals(List.of(), stage.steps(unit, SpellStage.FINISH));
		}
		assertEquals(Double.parseDouble(seconds), stage.seconds(unit, SpellStage.EFFECT, SpellStage.ENDCAST), 0.051);
		// What it was given later on is what it goes back from.
		unit.setTypeId(stage.game.game, War3ID.fromString("u001"), true);
		stage.play(2);
		stage.order(unit, form, into);
		stage.play(60);
		assertEquals("u002", unit.getTypeId().toString());
		stage.game.close();
	}

	@Test
	void robogoblinChangesItsOwnHeroWithoutAFinishEvent() throws Exception {
		changes("ANrg", OrderIds.robogoblin, OrderIds.unrobogoblin, "1.5", HERO);
	}

	@Test
	void etherealFormChangesItsOwnUnitWithoutAFinishEvent() throws Exception {
		changes("Aetf", OrderIds.etherealform, OrderIds.unetherealform, "0.7", "");
	}

	@Test
	void robogoblinLeavesAnotherUnitAsItIs() throws Exception {
		leavesAlone("ANrg", OrderIds.robogoblin, "1.5", HERO, "Hx03");
	}

	@Test
	void etherealFormLeavesAnotherUnitAsItIs() throws Exception {
		leavesAlone("Aetf", OrderIds.etherealform, "0.7", "", "Hx03");
		leavesAlone("Aetf", OrderIds.etherealform, "0.7", "", "u003");
	}

	@Test
	void ravenFormStillHasItsFinishEvent() throws Exception {
		final SpellStage stage = stage("Arav", "0.7", "");
		final CUnit unit = stage.place("u001", 0, 1000, 1000);
		stage.play(2);
		stage.order(unit, "Arav", OrderIds.ravenform);
		stage.play(60);
		assertEquals(1, stage.steps(unit, SpellStage.FINISH).size());
		stage.game.close();
	}
}
