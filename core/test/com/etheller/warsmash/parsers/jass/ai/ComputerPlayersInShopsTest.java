package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItemType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellItems;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CItemData;

/** What the heroes of a computer player buy where they come to a shop. */
class ComputerPlayersInShopsTest {
	private static final float X = 6144;
	private static final float Y = 6144;
	private static final int PRICE = 100;

	private static final class Items extends CItemData {
		private Map<War3ID, CItemType> types;

		private Items() {
			super(null, 0);
		}

		@Override
		public CItemType getItemType(final War3ID typeId) {
			return this.types.get(typeId);
		}

		@Override
		public CItem create(final CSimulation simulation, final War3ID typeId, final float x, final float y,
				final int handleId) {
			return new CItem(handleId, x, y, 75, typeId, this.types.get(typeId));
		}
	}

	private AIPlayersWorld world;
	private AIController ai;
	private CUnit shop;
	private final Map<War3ID, CItemType> types = new HashMap<>();

	@BeforeEach
	void setUp() throws Exception {
		this.world = AIPlayersWorld.withScripts("native SetHeroesBuyItems takes boolean state returns nothing\n"
				+ "function main takes nothing returns nothing\ncall StopGathering()\ncall SetHeroesBuyItems(true)\n"
				+ "endfunction\n", null);
		for (final CUnit unit : new ArrayList<>(this.world.game.getUnitsIncludingNew())) {
			this.world.game.removeUnit(unit);
		}
		final Items items = TestObjects.allocate(Items.class);
		items.types = this.types;
		TestObjects.set(this.world.game, "itemData", items);
		this.world.game.update();
		this.ai = this.world.ai.get(0).getController();
		this.world.game.getPlayer(0).setGold(1000);
		this.shop = this.world.game.createUnit(War3ID.fromString("ngad"), 15, X, Y, 0);
	}

	private void sells(final String... ids) {
		final List<War3ID> sold = new ArrayList<>();
		for (final String id : ids) {
			final CItemType type = TestObjects.allocate(CItemType.class);
			TestObjects.set(type, "goldCost", PRICE);
			TestObjects.set(type, "abilityList", new ArrayList<>());
			TestObjects.set(type, "requirements", new ArrayList<>());
			TestObjects.set(type, "stockMax", 3);
			TestObjects.set(type, "stockInitial", 3);
			TestObjects.set(type, "maxLife", 75);
			this.types.put(War3ID.fromString(id), type);
			sold.add(War3ID.fromString(id));
		}
		this.shop.add(this.world.game, new CAbilitySellItems(this.world.game.getHandleIdAllocator().createId(), sold, false));
	}

	private CUnit hero(final float x) {
		return this.world.game.createUnit(War3ID.fromString("AHer"), 0, x, Y - 300, 0);
	}

	private void seconds(final int seconds) {
		for (int i = 0; i < (seconds * 20); i++) {
			this.world.game.update();
		}
	}

	private static String held(final CUnit hero) {
		final StringBuilder held = new StringBuilder();
		for (int i = 0; i < 6; i++) {
			final CItem item = hero.getInventoryData().getItemInSlot(i);
			held.append(item == null ? "" : item.getTypeId() + " ");
		}
		return held.toString().trim();
	}

	@Test
	void aHeroBuysTheFirstThingOfTheListOnceForEachTimeItComes() {
		sells("pman", "stwp", "phea");
		final CUnit hero = hero(X);
		seconds(10);
		assertEquals("stwp", held(hero));
		assertEquals(1000 - PRICE, this.world.game.getPlayer(0).getGold());
	}

	@Test
	void withoutTheScriptsWordNothingIsBought() {
		sells("stwp");
		this.ai.setHeroesBuyItems(false);
		final CUnit hero = hero(X);
		seconds(5);
		assertEquals("", held(hero));
	}

	@Test
	void eachVisitBringsTheNextThingAndOneOrbOnly() {
		sells("sreg", "hslv", "stwp", "ofir", "oli2", "rnec", "phea", "pman", "pclr");
		final CUnit hero = hero(X);
		for (int i = 0; i < 6; i++) {
			seconds(3);
			hero.setPointAndCheckUnstuck(X + 3000, Y, this.world.game);
			seconds(3);
			hero.setPointAndCheckUnstuck(X, Y - 300, this.world.game);
		}
		seconds(3);
		assertEquals("stwp ofir rnec phea", held(hero));
	}

	@Test
	void aHeroWithoutManaBuysAManaPotion() {
		sells("pman", "pclr");
		final CUnit hero = hero(X);
		hero.setMaximumMana(200);
		hero.setMana(0);
		seconds(3);
		assertEquals("pman", held(hero));
	}

	@Test
	void aSalveIsBoughtForTheHurtHero() {
		sells("sreg", "hslv");
		final CUnit hero = hero(X);
		hero.setLife(this.world.game, Math.min(150, hero.getMaximumLife() - 60));
		seconds(3);
		assertEquals("hslv", held(hero));
	}
}
