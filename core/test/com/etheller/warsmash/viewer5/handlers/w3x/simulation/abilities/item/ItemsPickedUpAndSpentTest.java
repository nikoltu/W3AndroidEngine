package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item;

import static com.etheller.warsmash.viewer5.handlers.w3x.save.ScriptedWorld.id;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.save.ScriptedWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellItems;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/** Items on the ground, in the hands of one hero and the next and at a shop: slots, charges, cooldowns and gold. */
class ItemsPickedUpAndSpentTest {
	private static final int SECOND = 20;
	private static final int PASSIVE = 15;
	private static final String POTION = "xi01";
	private static final String RING = "xi02";
	/** Two types with five charges and one cooldown group. */
	private static final String SALVE = "xi03";
	private static final String FLASK = "xi04";
	/** Used without charges. */
	private static final String WAND = "xi05";
	private static final int PRICE = 100;

	private ScriptedWorld world;

	@BeforeEach
	void open() throws IOException {
		final ScriptedWorld.Data data = new ScriptedWorld.Data();
		data.units = String.join("\n", "[Xh01]", ScriptedWorld.FIGHTER, "acquire=0", "STR=22", "AGI=13", "INT=17",
				"Primary=STR", "manaN=100", "Propernames=First", "nameCount=1", "abilList=AInv", "[x0s1]", "isbldg=1",
				"defType=fort", "collision=72", "sight=900", "nsight=600", "targType=structure", "pathTex=own4",
				"HP=1500", "abilList=Aneu,Apit", "Sellitems=" + RING);
		final String common = "\nHP=75\nLevel=1\ndroppable=1\nclass=Permanent\n";
		final String used = common + "usable=1\nuses=5\nperishable=1\nabilList=AIhe\ncooldownID=AIhe\n";
		data.items = "[" + POTION + "]" + used.replace("uses=5", "uses=1") + "[" + RING + "]" + common
				+ "abilList=AIde\ngoldcost=" + PRICE + "\nstockMax=3\nstockRegen=2\n[" + SALVE + "]" + used + "[" + FLASK
				+ "]" + used + "[" + WAND + "]" + used.replace("uses=5\nperishable=1", "uses=0");
		data.abilities = String.join("\n", "[AInv]", "code=AInv", "levels=1", "DataA1=6", "DataB1=1", "DataC1=1",
				"DataD1=1", "DataE1=1", "[AIhe]", "code=AIhe", "levels=1", "DataA1=50", "Cool1=20", "[AIde]",
				"code=AIde", "levels=1", "DataA1=4", "[Aneu]", "code=Aneu", "levels=1", "DataA1=600", "DataB1=1",
				"DataC1=1", "DataD1=1", "[Apit]", "code=Apit", "levels=1");
		data.script = String.join("\n", "type rect extends agent", "native Rect takes real a, real b, real c, real d returns rect",
				"native EnumItemsInRect takes rect r, boolexpr f, code c returns nothing",
				"native GetEnumItem takes nothing returns item",
				"native UnitAddItem takes unit u, item i returns boolean",
				"native UnitAddItemById takes unit u, integer id returns item",
				"native UnitRemoveItem takes unit u, item i returns nothing",
				"native UnitUseItem takes unit u, item i returns boolean",
				"native UnitHasItem takes unit u, item i returns boolean",
				"native SetWidgetLife takes widget w, real life returns nothing",
				"native GetWidgetLife takes widget w returns real", "native GetItemTypeId takes item i returns integer",
				"native GetItemCharges takes item i returns integer", "native IsItemOwned takes item i returns boolean",
				"native IsItemVisible takes item i returns boolean", "native GetSoldItem takes nothing returns item",
				"native GetBuyingUnit takes nothing returns unit", "native GetSellingUnit takes nothing returns unit",
				"function Yes takes boolean b returns string", "if b then", "return \"yes\"", "endif", "return \"no\"",
				"endfunction", "function Found takes nothing returns nothing",
				"call Say(\"found \" + I2S(GetHandleId(GetEnumItem())))", "endfunction",
				"function Search takes nothing returns nothing",
				"call EnumItemsInRect(Rect(900.0, 900.0, 1100.0, 1100.0), null, function Found)", "endfunction",
				"function Sold takes nothing returns nothing",
				"call Say(\"seller \" + I2S(GetHandleId(GetSellingUnit())) + \" buyer \" + I2S(GetHandleId(GetBuyingUnit()))"
						+ " + \" held \" + Yes(UnitHasItem(GetBuyingUnit(), GetSoldItem())) + \" owned \""
						+ " + Yes(IsItemOwned(GetSoldItem())))",
				"endfunction", "native TimerStart takes timer t, real s, boolean again, code c returns nothing",
				"native CreateTimer takes nothing returns timer", "function main takes nothing returns nothing",
				"local trigger t = CreateTrigger()", "call TriggerRegisterPlayerUnitEvent(t, Player(" + PASSIVE
						+ "), ConvertPlayerUnitEvent(" + JassGameEventsWar3.EVENT_PLAYER_UNIT_SELL_ITEM.getEventId()
						+ "), null)",
				"call TriggerAddAction(t, function Sold)", "call TimerStart(CreateTimer(), 0.5, true, function Search)",
				"set t = null", "endfunction", "");
		this.world = new ScriptedWorld(data);
	}

	@AfterEach
	void close() {
		this.world.close();
	}

	private CUnit hero(final float x, final float y) {
		final CUnit hero = this.world.unit("Xh01", 0, x, y);
		hero.setLife(this.world.game(), 200);
		return hero;
	}

	private CItem give(final CUnit hero, final String type) {
		final CItem item = this.world.item(type, hero.getX(), hero.getY());
		assertTrue(this.world.flag("UnitAddItem", hero, item));
		return item;
	}

	private static CItem slot(final CUnit hero, final int slot) {
		return hero.getInventoryData().getItemInSlot(slot);
	}

	private void assertTwoSlots(final CUnit hero, final CItem first, final CItem second, final int charges) {
		assertSame(first, slot(hero, 0));
		assertSame(second, slot(hero, 1));
		assertNull(slot(hero, 2));
		assertEquals(charges, this.world.integer("GetItemCharges", first));
		assertEquals(charges, this.world.integer("GetItemCharges", second));
	}

	@Test
	void theSameTypePickedUpAgainTakesItsOwnSlot() {
		final String[] types = { POTION, RING };
		for (int charges = 1; charges >= 0; charges--) {
			final String type = types[1 - charges];
			final CUnit byScript = hero(600, 600);
			assertTwoSlots(byScript, give(byScript, type), give(byScript, type), charges);

			final CUnit walking = hero(600, 2000);
			final CItem held = give(walking, type);
			final CItem lying = this.world.item(type, 1200, 2000);
			this.world.orders(0).issueTargetOrder(walking.getHandleId(), walking.getInventoryData().getHandleId(),
					OrderIds.smart, lying.getHandleId(), false);
			this.world.steps(5 * SECOND);
			assertTrue(walking.getX() > 1000, "it walked: " + walking.getX());
			assertTwoSlots(walking, held, lying, charges);
			this.world.game().removeUnit(byScript);
			this.world.game().removeUnit(walking);
			this.world.steps(1);
		}
	}

	private void assertUsed(final CUnit hero, final CItem item) {
		final int charges = item.getCharges();
		final float life = hero.getLife();
		this.world.flag("UnitUseItem", hero, item);
		this.world.steps(2);
		assertEquals(Math.max(0, charges - 1), item.getCharges());
		assertEquals(life + 50, hero.getLife(), 1);
	}

	private void assertRefused(final CUnit hero, final CItem item) {
		final int charges = item.getCharges();
		final float life = hero.getLife();
		assertFalse(this.world.flag("UnitUseItem", hero, item));
		this.world.steps(2);
		assertEquals(charges, item.getCharges());
		assertEquals(life, hero.getLife(), 1);
	}

	@Test
	void anItemPickedUpAgainIsStillCooling() {
		for (final String type : new String[] { SALVE, WAND }) {
			final CUnit hero = hero(600, 600);
			final CItem item = give(hero, type);
			assertUsed(hero, item);
			this.world.call("UnitRemoveItem", hero, item);
			this.world.steps(SECOND);
			assertTrue(this.world.flag("UnitAddItem", hero, item));
			assertRefused(hero, item);
			this.world.steps(19 * SECOND);
			assertUsed(hero, item);
		}
	}

	@Test
	void twoTypesOfOneCooldownGroupWaitForEachOther() {
		for (final boolean salveFirst : new boolean[] { true, false }) {
			final CUnit hero = hero(600, 600);
			final CItem salve = give(hero, SALVE);
			final CItem flask = give(hero, FLASK);
			assertUsed(hero, salveFirst ? salve : flask);
			assertRefused(hero, salveFirst ? flask : salve);
		}
	}

	private void useAndGiveOn(final CUnit first, final CUnit second, final CItem item) {
		assertUsed(first, item);
		this.world.call("UnitRemoveItem", first, item);
		assertTrue(this.world.flag("UnitAddItem", second, item));
	}

	@Test
	void anItemWithoutChargesIsStillCoolingForTheNextHero() {
		final CUnit first = hero(600, 600);
		final CUnit second = hero(700, 600);
		final CItem wand = give(first, WAND);
		useAndGiveOn(first, second, wand);
		assertRefused(second, wand);
		this.world.steps(20 * SECOND);
		assertUsed(second, wand);
	}

	/** The measured rule of {@link CItem#carryCooldown}: with charges it is the user that waits, not the item. */
	@Test
	void theCooldownOfAnItemWithChargesStaysWithItsUser() {
		final CUnit first = hero(600, 600);
		final CUnit second = hero(700, 600);
		final CItem salve = give(first, SALVE);
		useAndGiveOn(first, second, salve);
		assertUsed(second, salve);
		assertRefused(first, give(first, SALVE));
	}

	@Test
	void anItemWithoutLifeStaysOnTheGround() {
		final CItem ring = this.world.item(RING, 1000, 1000);
		this.world.call("SetWidgetLife", ring, 0f);
		int seconds = 0;
		for (final int second : new int[] { 1, 5, 30 }) {
			this.world.said();
			this.world.steps((second - seconds) * SECOND);
			seconds = second;
			final String when = "after " + second + " s";
			assertEquals(0f, this.world.real("GetWidgetLife", ring), when);
			assertEquals(id(RING), this.world.integer("GetItemTypeId", ring), when);
			assertTrue(this.world.flag("IsItemVisible", ring), when);
			assertFalse(this.world.flag("IsItemOwned", ring), when);
			final List<String> found = this.world.said();
			assertFalse(found.isEmpty(), when);
			assertEquals("found " + ring.getScriptHandleId(), found.get(found.size() - 1), when);
			this.world.steps(SECOND / 2);
			assertEquals(List.of("found " + ring.getScriptHandleId()), this.world.said(), when);
			this.world.steps(SECOND / 2);
			seconds++;
		}
	}

	@Test
	void anItemThatLeavesTheGiverOnTheWayIsNotHandedOver() {
		final CUnit giver = hero(600, 600);
		final CUnit receiver = hero(2000, 600);
		final CItem ring = give(giver, RING);
		this.world.orders(0).issueDropItemAtTargetOrder(giver.getHandleId(), giver.getInventoryData().getHandleId(),
				OrderIds.dropitem, ring.getHandleId(), receiver.getHandleId(), false);
		this.world.steps(SECOND);
		assertTrue((giver.getX() > 700) && (giver.getX() < 1700), "on the way: " + giver.getX());
		this.world.call("UnitRemoveItem", giver, ring);
		final float x = ring.getX();
		final float y = ring.getY();
		assertEquals(giver.getX(), x, 100);
		this.world.steps(10 * SECOND);
		assertTrue(giver.isIdleForAttack(), "the order is over");
		assertNull(slot(receiver, 0));
		assertNull(slot(giver, 0));
		assertNull(ring.getContainedInventory());
		assertFalse(ring.isHidden());
		assertEquals(x, ring.getX());
		assertEquals(y, ring.getY());
	}

	private CUnit shop() {
		final CUnit shop = this.world.unit("x0s1", PASSIVE, 1000, 2000);
		this.world.game().getPlayer(0).setGold(500);
		return shop;
	}

	private void buy(final CUnit shop) {
		this.world.steps(3 * SECOND);
		this.world.said();
		this.world.orders(0).issueImmediateOrder(shop.getHandleId(),
				shop.getFirstAbilityOfType(CAbilitySellItems.class).getHandleId(), id(RING), false);
		this.world.steps(1);
	}

	private int itemsInTheGame() {
		return this.world.game().getItems().size();
	}

	@Test
	void aBoughtItemIsTheBuyersOnlyAfterTheSellEvent() {
		final CUnit shop = shop();
		final CUnit hero = hero(1200, 2000);
		buy(shop);
		assertEquals(500 - PRICE, this.world.game().getPlayer(0).getGold());
		assertNotNull(slot(hero, 0));
		assertEquals(War3ID.fromString(RING), slot(hero, 0).getTypeId());
		assertEquals(List.of("seller " + shop.getScriptHandleId() + " buyer " + hero.getScriptHandleId() + " held no owned no"),
				this.world.said());
		assertTrue(this.world.flag("IsItemOwned", slot(hero, 0)));
	}

	@Test
	void aHeroWithSixItemsBuysNothing() {
		final CUnit shop = shop();
		final CUnit hero = hero(1200, 2000);
		for (int i = 0; i < 6; i++) {
			give(hero, RING);
		}
		buy(shop);
		assertEquals(500, this.world.game().getPlayer(0).getGold());
		assertEquals(6, itemsInTheGame());
		assertEquals(List.of(), this.world.said());
	}
}
