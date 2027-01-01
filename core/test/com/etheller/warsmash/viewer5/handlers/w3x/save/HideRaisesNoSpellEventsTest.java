package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** An order to hide is told of as an order alone. */
class HideRaisesNoSpellEventsTest {
	private static final int MIDNIGHT = 0;

	private static SpellStage stage(final String hide) throws IOException {
		final SpellStage stage = hide.equals("Ashm")
				? new SpellStage("AOws").ability("Ashm", "Ashm", "DataA1=1.5", "DataB1=1.5", "DataC1=1.5", "DataD1=0")
				: new SpellStage("AOws", hide);
		stage.unitType("u001", "abilList=AOws," + hide, "castpt=0.3", "castbsw=0.5", "manaN=400", "mana0=400").start();
		stage.game.game.setGameTimeOfDay(MIDNIGHT);
		return stage;
	}

	private static void assertHidesUntold(final String hide) throws IOException {
		final SpellStage stage = stage(hide);
		final CUnit archer = stage.place("u001", 0, 1000, 1000);
		stage.play(2);
		stage.order(archer, hide, OrderIds.ambush);
		stage.play(40);
		assertEquals(List.of(OrderIds.ambush), stage.orders(archer, SpellStage.ORDER), hide);
		for (final int event : SpellStage.OF_A_CAST) {
			assertEquals(List.of(), stage.steps(archer, event), hide + " " + event);
		}
		// Leaving the hiding tells of nothing either, and the next spell tells of all it does.
		stage.order(archer, "AOws", OrderIds.stomp);
		stage.play(60);
		for (final int event : SpellStage.OF_A_CAST) {
			assertEquals(1, stage.steps(archer, event).size(), hide + " " + event);
		}
		stage.game.close();
	}

	@Test
	void anArcherThatHidesRaisesNoSpellEvents() throws IOException {
		assertHidesUntold("Ashm");
	}

	@Test
	void anAmbushRaisesNoSpellEvents() throws IOException {
		assertHidesUntold("Ahid");
	}
}
