package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;

/** An item that cannot be dropped stays with its holder whatever the player orders; a shop may still buy it. */
class UndroppableItemTest {
	private ContinuedGame game;
	private CUnit hero;
	private CItem item;

	private void carry() throws IOException {
		this.game = new ContinuedGame(new ItemsInTheirEventsTest.Bag());
		this.game.playTo(2);
		this.hero = this.game.place("Xh01", 0, 1000, 1000);
		this.item = this.game.game.createItem(War3ID.fromString("xi01"), 1000, 1000);
		this.game.call("UnitAddItem", this.hero, this.item);
		this.item.setDroppable(false);
	}

	private int inventory() {
		return this.hero.getFirstAbilityOfType(CAbilityInventory.class).getHandleId();
	}

	/** As a player of the game orders: between two steps. */
	private CPlayerUnitOrderExecutor player() {
		return new CPlayerUnitOrderExecutor(this.game.game, 0);
	}

	private boolean held() {
		return this.hero.getInventoryData().isHeld(this.item);
	}

	@Test
	void aPlayerCannotPutItDownOrHandItOn() throws IOException {
		carry();
		final CUnit friend = this.game.place("Xh01", 0, 1100, 1000);
		player().issueDropItemAtPointOrder(this.hero.getHandleId(), inventory(),
				OrderIds.dropitem, this.item.getHandleId(), 1050, 1000, false);
		this.game.playTo(20);
		assertTrue(held());
		player().issueDropItemAtTargetOrder(this.hero.getHandleId(), inventory(),
				OrderIds.dropitem, this.item.getHandleId(), friend.getHandleId(), false);
		this.game.playTo(60);
		assertTrue(held());
	}

	@Test
	void aScriptCannotPutItDownButCanRemoveIt() throws IOException {
		carry();
		this.game.call("UnitDropItemPoint", this.hero, this.item, 1050f, 1000f);
		this.game.playTo(40);
		assertTrue(held());
		this.game.call("UnitRemoveItem", this.hero, this.item);
		assertNull(this.item.getContainedInventory());
	}

	@Test
	void aShopStillBuysIt() throws IOException {
		carry();
		final CUnit shop = this.game.place("x0p1", 15, 1000, 800);
		this.game.playTo(8);
		player().issueDropItemAtTargetOrder(this.hero.getHandleId(), inventory(),
				OrderIds.dropitem, this.item.getHandleId(), shop.getHandleId(), false);
		this.game.playTo(80);
		assertFalse(held());
	}
}
