package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellItems;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;

/** Who gets an item at whose shop: two players order there before, while and after the shop passes to another owner. */
class ShopsThatChangeHandsTest {
	private static final int PASSIVE = 15;
	private static final int FIRST = 60;
	private static final int CHANGED = 80;
	private static final int SECOND = 84;
	private static final int THIRD = 200;
	private static final int END = 260;
	private static final int PRICE = 100;

	private enum Buyer {
		HERO, UNIT_WITH_ITEMS, UNIT_WITHOUT, FULL_HERO, FULL_HERO_WITH_A_STACK, HERO_FAR_AWAY, TWO_HEROES
	}

	private static final class Shop extends ContinuedGameTest.Scripted {
		private final Buyer buyer;
		private final int from;
		private final int to;
		private final boolean allied;
		private final String kind;
		final List<String> bought = new ArrayList<>();

		Shop(final Buyer buyer, final int from, final int to, final boolean allied, final String kind) {
			super("function main takes nothing returns nothing", "call HearAllUnits()", "endfunction");
			this.buyer = buyer;
			this.from = from;
			this.to = to;
			this.allied = allied;
			this.kind = kind;
		}

		@Override
		String misc() {
			return "ItemStacking=1\nItemSaleAggroRange=0\nUnitSaleAggroRange=0\nNeutralBuildingPollPeriod=0.5\n";
		}

		@Override
		String units() {
			final String unit = "\n" + OldSaveWorld.FIGHTER + "\nacquire=0\nweapsOn=0\nregenHP=0\nHP=1000\n";
			return "[Xh01]" + unit + "STR=22\nAGI=13\nINT=17\nPrimary=STR\nPropernames=First\nnameCount=1\nabilList=AInv\n"
					+ "[x0u1]" + unit + "abilList=Aiun\n[x0u2]" + unit
					+ "[x0s1]\nisbldg=1\ndefType=fort\ncollision=72\ntargType=structure\npathTex=own4"
					+ "\nHP=1500\nabilList=" + this.kind + "\nSellitems=xs01\n";
		}

		@Override
		String items() {
			return "[xs01]\nHP=75\ndroppable=1\nsellable=1\nLevel=1\ngoldcost=" + PRICE
					+ "\nstockMax=3\nstockRegen=3\nstockInitial=3\nuses=1\nstackMax=3\nperishable=1\nclass=Charged\nabilList=AIde\n"
					+ "[xs02]\nHP=75\ndroppable=1\nclass=Permanent\nabilList=AIde\n";
		}

		@Override
		String abilities() {
			final String bag = "\ncode=AInv\nlevels=1\nDataA1=6\nDataB1=0\nDataC1=1\nDataD1=1\nDataE1=1\n";
			return "[AInv]" + bag + "[Aiun]" + bag + "[AIde]\ncode=AIde\nlevels=1\nDataA1=4\n"
					+ "[" + this.kind + "]\ncode=" + this.kind + "\nlevels=1\nDataA1=600\nDataB1=1\nDataC1=1\nDataD1=1\n";
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("x0s1", this.from, 1500, 1500);
				for (int player = 0; player < 2; player++) {
					game.game.getPlayer(player).setController(CMapControl.USER);
					game.game.getPlayer(player).setGold(1000);
					game.game.getPlayer(player).setAlliance(1 - player, CAllianceType.PASSIVE, this.allied);
					final String type = this.buyer == Buyer.UNIT_WITH_ITEMS ? "x0u1"
							: this.buyer == Buyer.UNIT_WITHOUT ? "x0u2" : "Xh01";
					final CUnit unit = game.place(type, player, this.buyer == Buyer.HERO_FAR_AWAY ? 3000 : 1300 + (400 * player),
							1300);
					if (this.buyer == Buyer.TWO_HEROES) {
						game.place(type, player, 1300 + (400 * player), 1700);
					}
					if (this.buyer.name().startsWith("FULL")) {
						for (int i = 0; i < 6; i++) {
							unit.getInventoryData().giveItem(game.game, unit,
									game.game.createItem(War3ID.fromString(
											(i == 4) && (this.buyer == Buyer.FULL_HERO_WITH_A_STACK) ? "xs01" : "xs02"), 1300, 1300),
									false);
						}
					}
				}
			}
			if (step == CHANGED) {
				shop(game).changeOwner(game.game, this.to, true);
			}
			for (int player = 0; player < 2; player++) {
				if ((step == (FIRST + player)) || (step == (SECOND + player)) || (step == (THIRD + player))) {
					buy(step, game, player);
				}
			}
		}

		private CUnit shop(final ContinuedGame game) {
			for (final CUnit unit : game.game.getUnitsIncludingNew()) {
				if (unit.getTypeId().toString().equals("x0s1")) {
					return unit;
				}
			}
			throw new IllegalStateException();
		}

		private static int owned(final ContinuedGame game, final int player) {
			int charges = 0;
			for (final CUnit unit : game.game.getUnits()) {
				final CAbilityInventory bag = unit.getInventoryData();
				for (int slot = 0; (bag != null) && (unit.getPlayerIndex() == player) && (slot < 6); slot++) {
					final CItem item = bag.getItemInSlot(slot);
					charges += (item != null) && item.getTypeId().toString().equals("xs01") ? item.getCharges() : 0;
				}
			}
			return charges;
		}

		private void buy(final int step, final ContinuedGame game, final int player) {
			final CUnit shop = shop(game);
			final int gold = game.game.getPlayer(player).getGold();
			final int before = owned(game, player);
			final int stock = stock(shop);
			new CPlayerUnitOrderExecutor(game.game, player)
					.issueImmediateOrder(shop.getHandleId(), ContinuedGame.ability(shop, "CAbilitySellItems"),
							War3ID.fromString("xs01").getValue(), false);
			this.bought.add((owned(game, player) - before) + " for " + (gold - game.game.getPlayer(player).getGold()) + ", "
					+ (stock - stock(shop)) + " off the shelf");
		}

		/** Three pieces, two more by the last orders; each player orders once before, just after and long after the change. */
		private List<String> expected() {
			final List<String> expected = new ArrayList<>();
			final int[] room = new int[2];
			Arrays.fill(room, this.buyer == Buyer.FULL_HERO_WITH_A_STACK ? 2 : 9);
			int stock = 3;
			for (int order = 0; order < 3; order++) {
				stock = order == 2 ? Math.min(3, stock + 2) : stock;
				for (int player = 0; player < 2; player++) {
					final int owner = order == 0 ? this.from : this.to;
					final boolean welcome = this.kind.equals("Aneu") || this.allied || (owner == PASSIVE) || (owner == player);
					final boolean able = (this.buyer != Buyer.UNIT_WITHOUT) && (this.buyer != Buyer.FULL_HERO)
							&& (this.buyer != Buyer.HERO_FAR_AWAY) && (room[player] > 0);
					final int sold = welcome && able && (stock > 0) ? 1 : 0;
					stock -= sold;
					room[player] -= sold;
					expected.add(sold + " for " + (sold * PRICE) + ", " + sold + " off the shelf");
				}
			}
			return expected;
		}

		private static int stock(final CUnit shop) {
			return shop.getFirstAbilityOfType(CAbilitySellItems.class).getStock(War3ID.fromString("xs01"));
		}
	}

	private static List<Shop> shops(final Buyer buyer) {
		final List<Shop> shops = new ArrayList<>();
		for (final String kind : new String[] { "Aneu", "Aall" }) {
			for (final int from : new int[] { PASSIVE, 0, 1 }) {
				for (final int to : new int[] { PASSIVE, 0, 1 }) {
					shops.add(new Shop(buyer, from, to, false, kind));
					shops.add(new Shop(buyer, from, to, true, kind));
				}
			}
		}
		return shops;
	}

	private static String name(final Shop shop) {
		return shop.kind + " of " + shop.from + ", then " + shop.to + (shop.allied ? ", allied" : "");
	}

	@ParameterizedTest
	@EnumSource(Buyer.class)
	void whoeverIsWelcomeAndHasRoomGetsOnePieceForThePrice(final Buyer buyer) throws IOException {
		final List<String> faults = new ArrayList<>();
		for (final Shop shop : shops(buyer)) {
			final ContinuedGame game = new ContinuedGame(shop);
			game.playTo(END);
			game.close();
			if (!shop.bought.equals(shop.expected())) {
				faults.add(name(shop) + ": " + shop.bought + ", not " + shop.expected());
			}
		}
		assertEquals("", String.join("\n", faults));
	}

	@ParameterizedTest
	@EnumSource(Buyer.class)
	void theSameFromASaveBeforeAndAfterTheChange(final Buyer buyer) throws IOException {
		for (final Shop shop : shops(buyer)) {
			assertEquals("", ContinuedGame.differencesSavedAt(shop, END, FIRST - 5, CHANGED - 2, CHANGED + 2, 130), name(shop));
		}
	}
}
