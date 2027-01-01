package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/** SetProduce for a unit that only a neutral camp sells. */
class MercenariesNearTheTownTest {
	private static final War3ID HIRED = War3ID.fromString("nmrc");
	private static final int PRICE = 50;
	private static final String CAMP = String.join("\n", "[ncmp]", "Name=Camp", "isbldg=1", "HP=900", "abilList=xAnu,Avul",
			"pathTex=own8", "race=other", "Sellunits=nmrc", //
			"[nmrc]", "Name=Hired", "movetp=foot", "spd=270", "HP=400", "sight=900", "goldcost=" + PRICE, "fused=0",
			"stockMax=2", "stockRegen=30", "stockStart=0", "stockInitial=2", "race=other");

	private static final String ANY_VISITOR = "[xAnu]\ncode=Aneu\nlevels=1\nDataA1=600\nDataB1=2\nDataC1=1\nDataD1=1\n";

	private AIPlayersWorld world;
	private AIController ai;
	private CUnit hall;

	@BeforeEach
	void setUp() throws Exception {
		this.world = AIPlayersWorld.withMore(0, CAMP, ANY_VISITOR);
		this.world.game.update();
		this.ai = this.world.ai.get(0).getController();
		for (final CUnit unit : this.world.game.getUnits()) {
			if ((unit.getPlayerIndex() == 0) && unit.isBuilding()) {
				this.hall = unit;
			}
		}
		this.world.game.getPlayer(0).setGold(1000);
	}

	private void camp(final float away, final boolean visited) {
		final float x = this.hall.getX() + away;
		this.world.game.createUnit(War3ID.fromString("ncmp"), 15, x, this.hall.getY(), 270);
		if (visited) {
			this.ai.ignoredUnits.add(
					this.world.game.createUnit(War3ID.fromString("aFoo"), 0, x - 300, this.hall.getY(), 0));
		}
		seconds(3);
		this.world.game.getPlayer(0).setGold(1000);
	}

	private void seconds(final int seconds) {
		for (int i = 0; i < (seconds * 20); i++) {
			this.world.game.update();
		}
	}

	private boolean produce(final int count, final int town) {
		return this.ai.setProduce(count, HIRED.getValue(), town);
	}

	private int hired() {
		return this.ai.getUnitCount(HIRED.getValue(), true);
	}

	@Test
	void aCampNearTheTownSellsWhatItHasInStockAndMoreWhenItIsBack() {
		camp(1000, true);
		assertTrue(produce(3, -1));
		assertEquals(1000 - (2 * PRICE), this.world.game.getPlayer(0).getGold());
		assertFalse(produce(1, -1), "sold out");
		seconds(2);
		assertEquals(2, hired());
		seconds(31);
		assertTrue(produce(1, 0));
		seconds(1);
		assertEquals(3, hired());
	}

	@Test
	void aCampFarFromTheTownsOrWithoutAVisitorSellsNothing() {
		camp(2300, true);
		assertFalse(produce(1, -1));
		// away from the building sites of the town, whose workers would be visitors
		camp(-1200, false);
		assertFalse(produce(1, -1));
		assertEquals(0, hired());
	}
}
