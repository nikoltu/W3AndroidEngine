package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellItems;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellUnits;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * A fountain, a roost, a guarded gold mine and a marketplace that a script stocks anew all the time, for half an hour in
 * which two players use them.
 */
class NeutralPlacesTest {
	private static final int SECOND = 20;
	private static final int MINUTE = 60 * SECOND;
	private static final int PASSIVE = 15;
	private static final int CREEPS = 12;
	private static final int END = 30 * MINUTE;
	private static final int SLOTS = 3;
	private static final int FOUNTAIN_GONE = 20 * MINUTE;
	private static final int HALL_BESIDE_MINE = 2 * MINUTE;

	private static final class Places extends ContinuedGameTest.Scripted {
		Places() {
			super("native AddItemToStock takes unit u, integer i, integer now, integer most returns nothing",
					"native RemoveItemFromStock takes unit u, integer i returns nothing",
					"native SetItemTypeSlots takes unit u, integer n returns nothing", "globals", "unit market = null",
					"integer turn = 0", "integer array goods", "endglobals", "function Restock takes nothing returns nothing",
					"set turn = turn + 1", "call RemoveItemFromStock(market, goods[turn - (turn / 5) * 5])",
					"call AddItemToStock(market, goods[turn + 3 - ((turn + 3) / 5) * 5], 1, 1)", "endfunction",
					"function main takes nothing returns nothing", "call HearAllUnits()", "set goods[0] = 'xs00'",
					"set goods[1] = 'xs01'", "set goods[2] = 'xs02'", "set goods[3] = 'xs03'", "set goods[4] = 'xs04'",
					"set market = CreateUnit(Player(15), 'x0m1', 2500, 700, 270)",
					"call SetItemTypeSlots(market, " + SLOTS + ")",
					"call TimerStart(CreateTimer(), 30, true, function Restock)", "endfunction");
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String misc() {
			return "FoodCeiling=100\nItemSaleAggroRange=0\nUnitSaleAggroRange=0\n";
		}

		@Override
		String units() {
			final String unit = "]\n" + OldSaveWorld.FIGHTER + "\nacquire=0\n";
			final String building = "]\nisbldg=1\ndefType=fort\ncollision=72\ntargType=structure\npathTex=own4\nHP=1500\n";
			return "[Xh01" + unit + "HP=1000\nregenHP=0\nmanaN=100\nSTR=22\nAGI=13\nINT=17\nPrimary=STR\nPropernames=First\nnameCount=1"
					+ "\nabilList=AInv\n[x0d1" + unit.replace("movetp=foot", "movetp=fly")
					+ "stockMax=1\nstockRegen=60\nstockStart=90\n[x0c1" + unit.replace("acquire=0", "acquire=200")
					+ "canSleep=1\nregenHP=2\n[x001" + unit + "HP=1000\nregenHP=0\n[x0f1" + building
					+ "abilList=Xfou\n[x0r1" + building + "abilList=Aneu,Asud\nSellunits=x0d1\n[x0m1" + building
					+ "abilList=Aneu,Asid\n[x0b9" + building + "[x0g1" + building + "abilList=Agld\n";
		}

		@Override
		String items() {
			final StringBuilder items = new StringBuilder();
			for (int i = 0; i < 5; i++) {
				items.append("[xs0" + i + "]\nHP=75\ndroppable=1\nsellable=1\nclass=Permanent\nLevel=1\ngoldcost=10\nstockRegen=20"
						+ (i == 2 ? "\nRequires=x0f1" : "") + "\n");
			}
			return items.toString();
		}

		@Override
		String abilities() {
			return "[Aneu]\ncode=Aneu\nlevels=1\nDataA1=600\nDataB1=1\nDataC1=1\nDataD1=1\n[AInv]\ncode=AInv\nlevels=1\n"
					+ "DataA1=6\nDataB1=1\nDataC1=1\nDataD1=1\nDataE1=1\n[Agld]\ncode=Agld\nlevels=1\nDataA1=12500\n"
					+ "[Xfou]\ncode=Aoar\nlevels=1\nDataA1=0.01\nDataB1=1\nArea1=600\ntargs1=ground,air,friend,enemies,neutral,vuln,invu\n"
					+ "BuffID1=BCnr\n";
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("x0f1", PASSIVE, 700, 700);
				game.place("x0r1", PASSIVE, 2500, 1500);
				game.place("x0g1", PASSIVE, 3000, 3000);
				game.place("x0c1", CREEPS, 2800, 2800);
				game.place("x0c1", CREEPS, 2900, 2800);
				for (int player = 0; player < 2; player++) {
					game.game.getPlayer(player).setGold(5000);
					game.game.getPlayer(player).setUnitFoodMade(game.place("x0b9", player, 300, 2000 + (player * 600)), 50);
					game.place("Xh01", player, 2200, 900 + (player * 200));
					final CUnit hurt = game.place("x001", player, 900, 600 + (player * 200));
					hurt.setLife(game.game, 100);
				}
			}
			if (step == HALL_BESIDE_MINE) {
				game.place("x0b9", 0, 2700, 2700).setLife(game.game, 200);
			}
			if (step == FOUNTAIN_GONE) {
				for (int player = 0; player < 2; player++) {
					game.unit("x001", player, 0).setLife(game.game, 300);
				}
				game.unit("x0f1", PASSIVE, 0).kill(game.game);
			}
			if ((step > 0) && ((step % (5 * SECOND)) == 0)) {
				buy(game, (step / (5 * SECOND)) % 2);
			}
		}

		private static void buy(final ContinuedGame game, final int player) {
			for (final String type : new String[] { "x0m1", "x0r1" }) {
				final CUnit shop = game.unit(type, PASSIVE, 0);
				for (final CAbility ability : shop.getAbilities()) {
					if (ability instanceof CAbilitySellItems) {
						for (final War3ID item : ((CAbilitySellItems) ability).getItemsSold()) {
							game.command(player, orders -> orders.issueImmediateOrder(shop.getHandleId(), ability.getHandleId(),
									item.getValue(), false));
						}
					}
					else if (ability instanceof CAbilitySellUnits) {
						game.command(player, orders -> orders.issueImmediateOrder(shop.getHandleId(), ability.getHandleId(),
								War3ID.fromString("x0d1").getValue(), false));
					}
				}
			}
			final CUnit hero = game.unit("Xh01", player, 0);
			if (hero.getInventoryData().getItemInSlot(4) != null) {
				// makes room for the next
				for (int slot = 0; slot < 6; slot++) {
					if (hero.getInventoryData().getItemInSlot(slot) != null) {
						game.game.removeItem(hero.getInventoryData().getItemInSlot(slot));
					}
				}
			}
		}
	}

	@Test
	void everyPlaceDoesItsWork() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Places());
		game.playTo(2);
		final CUnit[] hurt = { game.unit("x001", 0, 0), game.unit("x001", 1, 0) };
		final Set<String> bought = new TreeSet<>();
		int mostTypes = 0;
		for (int step = 3; step <= END; step++) {
			game.playTo(step);
			for (int player = 0; player < 2; player++) {
				for (int slot = 0; slot < 6; slot++) {
					final CItem item = game.unit("Xh01", player, 0).getInventoryData().getItemInSlot(slot);
					if (item != null) {
						bought.add(item.getTypeId().toString());
					}
				}
			}
			mostTypes = Math.max(mostTypes,
					game.game.getItemStock(game.unit("x0m1", PASSIVE, 0), false).getItemsSold().size());
			if (step == MINUTE) {
				// a hundredth of a thousand each second, for the units of both players
				assertEquals(700, hurt[0].getLife(), 30);
				assertEquals(700, hurt[1].getLife(), 30);
			}
			if (step == (HALL_BESIDE_MINE + MINUTE)) {
				assertEquals(1, count(game, "x0b9", 0), "the hall beside the mine still stands");
			}
		}
		// The healing ends with the fountain, but for the moment its effect lasts longer.
		assertEquals(300, hurt[0].getLife(), 35);
		assertEquals(300, hurt[1].getLife(), 35);
		assertEquals(Set.of("xs00", "xs01", "xs02", "xs03", "xs04"), bought);
		assertEquals(SLOTS, mostTypes);
		final int hired = count(game, "x0d1", 0) + count(game, "x0d1", 1);
		assertTrue((hired >= 20) && (hired <= 29), hired + " hired from the roost");
		for (int i = 0; i < 2; i++) {
			final CUnit guard = game.unit("x0c1", CREEPS, i);
			assertEquals(0, Math.hypot(guard.getX() - (2800 + (100 * i)), guard.getY() - 2800), 50);
		}
		game.close();
	}

	private static int count(final ContinuedGame game, final String type, final int player) {
		int count = 0;
		for (final CUnit unit : game.game.getUnits()) {
			count += !unit.isDead() && (unit.getPlayerIndex() == player) && unit.getTypeId().toString().equals(type) ? 1 : 0;
		}
		return count;
	}

	@Test
	void theSameFromEverySave() throws IOException {
		assertEquals("", ContinuedGame.differencesSavedAt(new Places(), END, HALL_BESIDE_MINE + 40, 7 * MINUTE + 13,
				FOUNTAIN_GONE - 1, FOUNTAIN_GONE + 7));
	}
}
