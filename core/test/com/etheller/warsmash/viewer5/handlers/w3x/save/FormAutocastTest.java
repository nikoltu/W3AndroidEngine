package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.CAutocastAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** A unit whose new form has an autocast on from the start tells of it and casts it. */
class FormAutocastTest {
	/** A form that flies has its type from the start of the change, one that walks at its end. */
	private static void autocast(final String moves, final boolean researched,
			final String ownAbilities) throws Exception {
		final SpellStage stage = new SpellStage("Arav", "Afae")
				.with("Arav", "DataA1=u001", "UnitID1=u002", "DataB1=0", "DataC1=0.3", "DataD1=0", "Dur1=1", "HeroDur1=0",
						"Cast1=0", "Cool1=0")
				.with("Afae", "Cool1=1", "Cast1=0", "checkDep=1", "Requires=u004", "targs1=ground,enemy")
				.unitType("u001", ownAbilities).unitType("u004").unitType("u005", "acquire=600")
				.unitType("u002", "abilList=Arav,Afae", "auto=Afae", "acquire=600", movement(moves)).start();
		if (researched) {
			stage.game.game.getPlayer(0).addTechtreeUnlocked(stage.game.game, War3ID.fromString("u004"));
		}
		final CUnit druid = stage.place("u001", 0, 1000, 1000);
		final CUnit enemy = stage.place("u005", 1, 1000, 1300);
		stage.play(5);
		stage.order(druid, "Arav", OrderIds.ravenform);
		stage.play(100);
		assertEquals("u002", druid.getTypeId().toString());
		assertTrue(((CAutocastAbility) druid.getAbilityByRawcode(War3ID.fromString("Afae"))).isAutoCastOn());
		final List<Integer> orders = stage.orders(druid, SpellStage.ORDER);
		if (researched) {
			assertTrue(stage.steps(druid, SpellStage.EFFECT).size() > 1);
			assertEquals(List.of(OrderIds.ravenform, OrderIds.faeriefireon), orders);
			assertEquals(stage.steps(druid, SpellStage.ENDCAST).get(0), stage.steps(druid, SpellStage.ORDER).get(1));
		}
		else {
			assertEquals(List.of(OrderIds.ravenform), orders);
			assertEquals(1, stage.steps(druid, SpellStage.EFFECT).size());
		}
		assertFalse(enemy.isDead());
		stage.order(druid, "Arav", OrderIds.unravenform);
		stage.play(60);
		assertEquals("u001", druid.getTypeId().toString());
		assertFalse(stage.orders(druid, SpellStage.ORDER).subList(orders.size(), stage.orders(druid, SpellStage.ORDER).size())
				.contains(OrderIds.faeriefireon));
		stage.game.close();
	}

	private static String movement(final String moves) {
		return "movetp=" + moves + ("fly".equals(moves) ? "\nmoveHeight=200" : "");
	}

	@Test
	void aFlyingFormHasItsAutocastOn() throws Exception {
		autocast("fly", true, "abilList=Arav");
	}

	@Test
	void aWalkingFormHasItsAutocastOn() throws Exception {
		autocast("foot", true, "abilList=Arav");
	}

	/** The unit has had the spell before the change too, switched off. */
	@Test
	void aFormThatSharesTheSpellHasItOn() throws Exception {
		autocast("fly", true, "abilList=Arav,Afae");
		autocast("foot", true, "abilList=Afae,Arav");
	}

	@Test
	void anAutocastThatWantsAResearchIsNotTold() throws Exception {
		autocast("fly", false, "abilList=Arav");
		autocast("foot", false, "abilList=Arav");
	}
}
