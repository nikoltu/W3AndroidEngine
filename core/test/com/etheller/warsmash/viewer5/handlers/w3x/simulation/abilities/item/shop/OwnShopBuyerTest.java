package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.save.ScriptedGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/** A shop of the player's own sells items only to a unit that one of its looks for buyers has picked. */
class OwnShopBuyerTest {
	private static final int GOODS = War3ID.fromString("xi01").getValue();
	private static final int GOLD = 1000;
	private static final int PRICE = 300;

	private ScriptedGame scripted;
	private CPlayer player;

	@BeforeEach
	void start() throws IOException {
		final String shop = String.join("\n", "isbldg=1", "defType=fort", "collision=72", "targType=structure",
				"type=mechanical", "pathTex=own4", "race=human", "HP=1500");
		this.scripted = new ScriptedGame(new ScriptedGame.Data()
				.units("[Xh01]", ScriptedGame.FIGHTER, "acquire=0", "STR=22", "AGI=13", "INT=17", "Primary=STR",
						"Propernames=First", "nameCount=1", "abilList=AInv", //
						"[x0s1]", shop, "abilList=Aneu,Asid", "Sellitems=xi01", //
						"[x0s2]", shop, "abilList=Asid", "Sellitems=xi01")
				.items("[xi01]", "HP=75", "droppable=1", "sellable=1", "class=Permanent", "Level=1", "goldcost=" + PRICE,
						"stockStart=0", "stockRegen=60", "stockMax=1", "stockInitial=1")
				.abilities("[AInv]", "code=AInv", "levels=1", "DataA1=6", "DataB1=1", "DataC1=1", "DataD1=1", "DataE1=1", //
						"[Aneu]", "code=Aneu", "levels=1", "DataA1=600", "DataB1=1", "DataC1=1", "DataD1=0")
				.script("native IssueNeutralImmediateOrderById takes player p, unit u, integer id returns boolean"));
		this.scripted.playTo(1);
		this.player = this.scripted.simulation.getPlayer(0);
		this.player.setGold(GOLD);
	}

	@AfterEach
	void end() {
		this.scripted.close();
	}

	private boolean buy(final CUnit shop) {
		return this.scripted.call("IssueNeutralImmediateOrderById", this.player, shop, GOODS)
				.visit(BooleanJassValueVisitor.getInstance());
	}

	private void assertRefused(final CUnit shop) {
		assertFalse(buy(shop));
		assertEquals(GOLD, this.player.getGold());
	}

	private void assertSold(final CUnit shop, final CUnit hero) {
		assertNull(hero.getInventoryData().getItemInSlot(0));
		assertTrue(buy(shop));
		assertEquals(GOLD - PRICE, this.player.getGold());
		assertNotNull(hero.getInventoryData().getItemInSlot(0));
	}

	@Test
	void aNewShopSellsNothingBeforeItsFirstLook() {
		final CUnit hero = this.scripted.unit("Xh01", 0, 1250, 1000);
		this.scripted.step(20);
		final CUnit shop = this.scripted.unit("x0s1", 0, 1500, 1000);
		this.scripted.step(2);
		assertRefused(shop);
		this.scripted.step(18);
		assertRefused(shop);
		this.scripted.step(22);
		assertSold(shop, hero);
	}

	@Test
	void aBuyerWhoComesLaterIsPickedAtTheNextLook() {
		final CUnit shop = this.scripted.unit("x0s1", 0, 1500, 1000);
		this.scripted.step(3 * ScriptedGame.SECOND);
		final CUnit hero = this.scripted.unit("Xh01", 0, 1250, 1000);
		this.scripted.step(10);
		assertRefused(shop);
		this.scripted.step(12);
		assertSold(shop, hero);
	}

	@Test
	void withoutAUnitNearbyTheOwnerBuysNothing() {
		final CUnit shop = this.scripted.unit("x0s1", 0, 1500, 1000);
		this.scripted.step(5 * ScriptedGame.SECOND);
		assertRefused(shop);
	}

	@Test
	void aShopThatIsNoNeutralBuildingStillSellsWithoutABuyer() {
		final CUnit shop = this.scripted.unit("x0s2", 0, 1500, 1000);
		this.scripted.step(2);
		assertTrue(buy(shop));
		assertEquals(GOLD - PRICE, this.player.getGold());
	}
}
