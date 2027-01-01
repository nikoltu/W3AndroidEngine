package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.save.ScriptedGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/** When a neutral shop has something to sell again for a buyer that takes everything as soon as it can. */
class ShopStockTimesTest {
	private static final int NEUTRAL = 15;
	private static final int PRICE = 10;
	/** The buyer tries every tenth of a second. */
	private static final int TRY = ScriptedGame.SECOND / 10;
	/** 4.3 seconds. */
	private static final int SECOND_SHOP_LATER = 86;
	private static final double TOLERANCE = 0.2;

	private static final class Shop {
		private final CUnit unit;
		private final int madeAt;
		private final List<double[]> sold = new ArrayList<>();

		private Shop(final CUnit unit, final int madeAt) {
			this.unit = unit;
			this.madeAt = madeAt;
		}
	}

	private ScriptedGame scripted;
	private CSimulation game;
	private CUnit buyer;

	private static ScriptedGame.Data data(final int startDelay, final int interval, final int maximum) {
		final String goods = String.join("\n", "goldcost=" + PRICE, "stockStart=" + startDelay, "stockRegen=" + interval,
				"stockMax=" + maximum, "stockInitial=1");
		final String shop = String.join("\n", "isbldg=1", "defType=fort", "collision=72", "targType=structure", "type=mechanical",
				"pathTex=own4", "race=human", "HP=1500");
		return new ScriptedGame.Data()
				.units("[x001]", ScriptedGame.FIGHTER, "acquire=0", "fused=0", goods, //
						"[Xh01]", ScriptedGame.FIGHTER, "acquire=0", "STR=22", "AGI=13", "INT=17", "Primary=STR",
						"Propernames=First", "nameCount=1", "abilList=AInv", //
						"[x0s1]", shop, "abilList=Aneu,Asid", "Sellitems=xi01", //
						"[x0s2]", shop, "abilList=Aneu,Asud", "Sellunits=x001", //
						"[x0s3]", shop, "abilList=Aneu,Asid", "Sellitems=xi02")
				.items("[xi01]", "HP=75", "droppable=1", "sellable=1", "class=Permanent", "Level=1", goods, //
						"[xi02]", "HP=75", "droppable=1", "sellable=1", "class=Permanent", "Level=1", goods, "Requires=x0s2")
				.abilities("[AInv]", "code=AInv", "levels=1", "DataA1=6", "DataB1=1", "DataC1=1", "DataD1=1", "DataE1=1", //
						"[Aneu]", "code=Aneu", "levels=1", "DataA1=900", "DataB1=1", "DataC1=1", "DataD1=0")
				.script("native IssueNeutralImmediateOrderById takes player p, unit u, integer id returns boolean");
	}

	private Shop shop(final String type, final float y) {
		return new Shop(this.scripted.unit(type, NEUTRAL, 1500, y), this.game.getGameTurnTick());
	}

	private void buyAll(final Shop shop, final int goods) {
		final CPlayer player = this.game.getPlayer(0);
		int count = 0;
		while (true) {
			final int gold = player.getGold();
			this.scripted.call("IssueNeutralImmediateOrderById", player, shop.unit, goods);
			if (player.getGold() == gold) {
				break;
			}
			assertEquals(PRICE, gold - player.getGold());
			count++;
			final CItem bought = this.buyer.getInventoryData().getItemInSlot(0);
			if (bought != null) {
				this.game.removeItem(bought);
			}
		}
		if (count > 0) {
			shop.sold.add(new double[] { (this.game.getGameTurnTick() - shop.madeAt) / (double) ScriptedGame.SECOND, count });
		}
	}

	private static void assertSold(final String expected, final Shop shop, final String which) {
		final StringBuilder told = new StringBuilder(which + " sold");
		shop.sold.forEach((sale) -> told.append(' ').append(sale[0]).append(':').append((int) sale[1]));
		final String[] sales = expected.split(" ");
		for (int i = 0; i < sales.length; i++) {
			final String[] sale = sales[i].split(":");
			assertEquals(true, i < shop.sold.size(), told + ", not " + expected);
			assertEquals(Double.parseDouble(sale[0]), shop.sold.get(i)[0], TOLERANCE, told.toString());
			assertEquals(Integer.parseInt(sale[1]), (int) shop.sold.get(i)[1], told.toString());
		}
		assertEquals(sales.length, shop.sold.size(), told.toString());
	}

	/** The times are seconds since the shop was made, each with how many were sold then. */
	@ParameterizedTest
	@CsvSource({ "0, 5, 2, 0, 2.1:2 7.2:1 12.2:1 17.2:1", "0, 5, 1, 0, 2.1:1 7.2:1 12.3:1 17.4:1",
			"0, 2, 3, 0, 2.1:3 4.2:1 6.2:1 8.2:1", "4, 5, 2, 0, 4.1:1 9.1:1 14.1:1 19.1:1",
			"10, 3, 1, 0, 10.1:1 13.2:1 16.3:1", "0, 12, 3, 0, 2.1:3 14.2:1 26.2:1", "0, 6, 2, 15, 15.0:2 21.1:1 27.1:1" })
	void aBuyerTakesEverythingAsSoonAsItIsThere(final int startDelay, final int interval, final int maximum,
			final int firstTry, final String sales) throws IOException {
		final String[] all = sales.split(" ");
		final int end = (int) ((Double.parseDouble(all[all.length - 1].split(":")[0]) + 1) * ScriptedGame.SECOND);
		for (final String type : new String[] { "x0s1", "x0s2" }) {
			final int goods = War3ID.fromString(type.equals("x0s1") ? "xi01" : "x001").getValue();
			this.scripted = new ScriptedGame(data(startDelay, interval, maximum));
			try {
				this.game = this.scripted.simulation;
				this.scripted.playTo(1);
				this.game.getPlayer(0).setGold(100000);
				this.buyer = this.scripted.unit("Xh01", 0, 1500, 1500);
				this.scripted.step(20);
				final Shop[] shops = { shop(type, 1200), null };
				final int start = this.game.getGameTurnTick();
				for (int step = 0; step <= (end + SECOND_SHOP_LATER); step++) {
					if (step == SECOND_SHOP_LATER) {
						shops[1] = shop(type, 1800);
					}
					for (final Shop shop : shops) {
						final int age = shop == null ? -1 : this.game.getGameTurnTick() - shop.madeAt;
						if ((age >= (firstTry * ScriptedGame.SECOND)) && (age <= end) && ((age % TRY) == 0)) {
							buyAll(shop, goods);
						}
					}
					this.scripted.step(1);
				}
				assertEquals(start + end + SECOND_SHOP_LATER + 1, this.game.getGameTurnTick());
				assertSold(sales, shops[0], "first " + type);
				assertSold(sales, shops[1], "second " + type);
			}
			finally {
				this.scripted.close();
			}
		}
	}

	/** A shop of the map sells what a race's own shop would ask a building for, and gets it again as well. */
	@Test
	void aShopThatOnlySellsGetsMoreOfWhatNeedsABuilding() throws IOException {
		for (final int startDelay : new int[] { 0, 3 }) {
			this.scripted = new ScriptedGame(data(startDelay, 5, 1));
			try {
				this.game = this.scripted.simulation;
				this.scripted.playTo(1);
				this.game.getPlayer(0).setGold(100000);
				this.buyer = this.scripted.unit("Xh01", 0, 1500, 1500);
				this.scripted.step(20);
				final Shop shop = shop("x0s3", 1200);
				for (int step = 0; step <= (14 * ScriptedGame.SECOND); step++) {
					buyAll(shop, War3ID.fromString("xi02").getValue());
					this.scripted.step(1);
				}
				assertSold(startDelay == 0 ? "2.1:1 7.1:1 12.1:1" : "3.0:1 8.0:1 13.0:1", shop, "after " + startDelay);
			}
			finally {
				this.scripted.close();
			}
		}
	}
}
