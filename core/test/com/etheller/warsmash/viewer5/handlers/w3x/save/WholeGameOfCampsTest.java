package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellItems;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellUnits;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;

/**
 * An hour in which two players kill every camp of a map, through days and nights: some camps are teased and left alone
 * first, one is fought by both at once, two lie side by side and one lies at a lake. What the creeps carry falls out of
 * item tables of several sets, and the heroes spend their gold in a shop and a mercenary camp between the fights.
 */
class WholeGameOfCampsTest {
	private static final int SECOND = 20;
	private static final int MINUTE = 60 * SECOND;
	private static final int PASSIVE = 15;
	private static final int CREEPS = 12;
	/** The camps by their first creep; the third and the fourth lie close together, the last at the lake. */
	private static final int[][] CAMPS = { { 700, 700 }, { 2000, 600 }, { 3300, 700 }, { 3300, 1250 }, { 600, 2000 },
			{ 3400, 2300 }, { 700, 3400 }, { 2000, 3500 }, { 3300, 3400 } };
	private static final int IN_A_CAMP = 3;
	/** A camp has so long, in it the heroes tease it, go shopping, fight and pick up. */
	private static final int TURN = 6 * MINUTE;
	private static final int END = 60 * MINUTE;
	private static final int LAKE = 105;

	static final class Hour extends ContinuedGameTest.Scripted {
		private final int turn;

		Hour(final int turn) {
			super("type itempool extends handle", "native CreateItemPool takes nothing returns itempool",
					"native ItemPoolAddItemType takes itempool p, integer id, real weight returns nothing",
					"native PlaceRandomItem takes itempool p, real x, real y returns item",
					"type itemtype extends handle", "native ConvertItemType takes integer i returns itemtype",
					"native ChooseRandomItemEx takes itemtype t, integer level returns integer",
					"native GetUnitY takes unit u returns real",
					"native CreateItem takes integer id, real x, real y returns item",
					"native GetTriggeringTrigger takes nothing returns trigger",
					"native ConvertUnitEvent takes integer i returns unitevent",
					"native TriggerRegisterUnitEvent takes trigger t, unit u, unitevent e returns event",
					"type fgamestate extends handle",
					"native SetFloatGameState takes fgamestate w, real v returns nothing",
					"native ConvertFGameState takes integer i returns fgamestate", "globals", "itempool table = null",
					"endglobals", "function Drop takes nothing returns nothing",
					"local unit u = GetTriggerUnit()", "local item i = PlaceRandomItem(table, GetUnitX(u), GetUnitY(u))",
					"local integer id = 0", "if i != null then", "call Say(\"dropped\")", "endif",
					"if GetRandomInt(1, 100) <= 40 then", "set id = ChooseRandomItemEx(ConvertItemType(0), 1)",
					"set i = CreateItem(id, GetUnitX(u), GetUnitY(u))", "call Say(\"dropped\")", "endif",
					"call DestroyTrigger(GetTriggeringTrigger())", "set i = null", "set u = null", "endfunction",
					"function Camp takes real x, real y returns nothing", "local integer n = 0", "local unit u",
					"local trigger t", "loop", "exitwhen n == " + IN_A_CAMP,
					"set u = CreateUnit(Player(12), 'x0c1', x + 90 * n, y, 270)", "set t = CreateTrigger()",
					"call TriggerRegisterUnitEvent(t, u, ConvertUnitEvent(53))",
					"call TriggerRegisterUnitEvent(t, u, ConvertUnitEvent(287))",
					"call TriggerAddAction(t, function Drop)", "set n = n + 1", "endloop", "set u = null", "set t = null",
					"endfunction", "function main takes nothing returns nothing",
					"call SetFloatGameState(ConvertFGameState(2), 8)", "set table = CreateItemPool()",
					"call ItemPoolAddItemType(table, 'xp01', 3)", "call ItemPoolAddItemType(table, 'xp02', 1)", camps(),
					"call HearAllUnits()", "endfunction");
			this.turn = turn;
		}

		private static String camps() {
			final StringBuilder calls = new StringBuilder();
			for (final int[] camp : CAMPS) {
				calls.append("call Camp(").append(camp[0]).append(", ").append(camp[1]).append(")\n");
			}
			return calls.toString();
		}

		@Override
		OldSaveWorld.Ground ground() {
			return (cellX, cellY) -> (cellX >= LAKE) && (cellY >= LAKE) ? (short) PathingFlags.UNWALKABLE : 0;
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String misc() {
			return "GuardDistance=600\nMaxGuardDistance=1000\nGuardReturnTime=5\nItemSaleAggroRange=600\n"
					+ "UnitSaleAggroRange=600\nFoodCeiling=100\nPawnItemRate=0.5\nPawnItemRange=300\n";
		}

		@Override
		String units() {
			final String shop = "\nisbldg=1\ndefType=fort\ncollision=72\nsight=900\nnsight=600\ntargType=structure"
					+ "\npathTex=own4\nHP=1500\nabilList=Aneu,";
			return "[Xh01]\n" + OldSaveWorld.FIGHTER + "\nacquire=300\nHP=1500\nregenHP=6\nSTR=22\nAGI=13\nINT=17\nPrimary=STR"
					+ "\nPropernames=First\nnameCount=1\nabilList=AInv\n[x0c1]\n" + OldSaveWorld.FIGHTER
					+ "\nacquire=300\ncanSleep=1\nregenHP=2\nHP=350\nbountyplus=60\nrace=creeps\n[x0h1]\n" + OldSaveWorld.FIGHTER
					+ "\nfused=1\nstockMax=2\nstockRegen=60\nstockStart=120\nstockInitial=1\n[x0b9]" + shop
					+ "\n[x0s1]" + shop + "Asid\nSellitems=xs01,xs02\n[x0s2]" + shop + "Asud\nSellunits=x0h1\n";
		}

		@Override
		String items() {
			final String common = "\nHP=75\ndroppable=1\nsellable=1\npawnable=1\nLevel=1\noldLevel=1\ngoldcost=100\n";
			return "[xp01]" + common + "abilList=AIde\nclass=Permanent\npickRandom=1\n[xp02]" + common
					+ "abilList=AIhe\nusable=1\nuses=1\nperishable=1\nclass=Charged\n[xs01]" + common
					+ "abilList=AIhe\nusable=1\nuses=1\nperishable=1\nclass=Purchasable\nstockMax=2\nstockRegen=60\n[xs02]"
					+ common + "abilList=AIde\nclass=Purchasable\nstockMax=1\nstockStart=440\nstockRegen=120\nRequires=x0b1\n";
		}

		@Override
		String abilities() {
			return "[Aneu]\ncode=Aneu\nlevels=1\nDataA1=600\nDataB1=1\nDataC1=1\nDataD1=1\n[AInv]\ncode=AInv\nlevels=1\n"
					+ "DataA1=6\nDataB1=1\nDataC1=1\nDataD1=1\nDataE1=1\n[AIhe]\ncode=AIhe\nlevels=1\nDataA1=150\nCool1=1\n"
					+ "[AIde]\ncode=AIde\nlevels=1\nDataA1=1\n";
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("x0s1", PASSIVE, 2000, 1900);
				game.place("x0s2", PASSIVE, 2000, 2300);
				for (int player = 0; player < 2; player++) {
					game.game.getPlayer(player).setGold(1000);
					game.game.getPlayer(player).setAlliance(1 - player, CAllianceType.PASSIVE, true);
					game.game.getPlayer(player).setUnitFoodMade(game.place("x0b9", player, 1500, 1800 + (400 * player)), 50);
					game.place("Xh01", player, 1700, 1900 + (200 * player));
				}
				return;
			}
			if ((step == 0) || ((step % SECOND) != 0)) {
				return;
			}
			for (int player = 0; player < 2; player++) {
				lead(step, player, game);
			}
		}

		/** Both go to the same camp every third time, else each to one of its own. */
		private void lead(final int step, final int player, final ContinuedGame game) {
			final int turn = step / this.turn;
			final int second = (step % this.turn) / SECOND;
			final int length = this.turn / SECOND;
			final int camp = (turn + (((turn % 3) == 0) ? 0 : player)) % CAMPS.length;
			final CUnit hero = game.unit("Xh01", player, 0);
			if (hero.isDead()) {
				hero.resurrect(game.game);
				return;
			}
			final int x = CAMPS[camp][0];
			final int y = CAMPS[camp][1];
			if (second == 0) {
				// walks by, and is off again before the fight is over
				game.order(hero, "CAbilityMove", OrderIds.move, x + 90, y - 150, false);
			}
			else if (second == (length / 6)) {
				game.order(hero, "CAbilityMove", OrderIds.move, 1800, 2100, false);
			}
			else if ((second > (length / 4)) && (second < (length / 2)) && ((second % 10) == 0)) {
				buy(game, player, second);
			}
			else if ((second == (length / 2)) || (second == ((length * 2) / 3))) {
				for (final CUnit unit : game.game.getUnits()) {
					if ((unit.getPlayerIndex() == player) && !unit.isDead() && !unit.isBuilding()) {
						game.order(unit, "CAbilityAttack", OrderIds.attack, x + 90, y - 20, false);
					}
				}
			}
			else if ((second > ((length * 4) / 5)) && ((second % 5) == 0)) {
				pickUp(game, hero);
			}
		}

		private static void buy(final ContinuedGame game, final int player, final int second) {
			final CUnit shop = game.unit((second % 30) == 0 ? "x0s2" : "x0s1", PASSIVE, 0);
			final War3ID goods = War3ID.fromString((second % 30) == 0 ? "x0h1" : (second % 20) == 0 ? "xs02" : "xs01");
			for (final CAbility ability : shop.getAbilities()) {
				if ((ability instanceof CAbilitySellItems) || (ability instanceof CAbilitySellUnits)) {
					game.command(player, orders -> orders.issueImmediateOrder(shop.getHandleId(), ability.getHandleId(),
							goods.getValue(), false));
				}
			}
		}

		private static void pickUp(final ContinuedGame game, final CUnit hero) {
			for (final CItem item : game.game.getItems()) {
				if (!item.isHidden() && !item.isDead() && hero.canReach(item, 900)) {
					game.order(hero, "AInv", OrderIds.smart, item.getHandleId(), false);
					return;
				}
			}
		}
	}

	@Test
	void everyCampIsKilledAndEverythingFalls() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Hour(TURN));
		final Set<String> owned = new TreeSet<>();
		int slept = 0;
		int fought = 0;
		for (int step = SECOND; step <= END; step += SECOND) {
			game.playTo(step);
			for (final CUnit unit : game.game.getUnits()) {
				if (unit.getPlayerIndex() == CREEPS) {
					slept += unit.isNaturallyAsleep() ? 1 : 0;
					fought += unit.getLife() < unit.getMaximumLife() ? 1 : 0;
				}
				else if (unit.getPlayerIndex() < 2) {
					owned.add(unit.getTypeId().toString());
					if (unit.getInventoryData() != null) {
						for (int slot = 0; slot < 6; slot++) {
							final CItem item = unit.getInventoryData().getItemInSlot(slot);
							if (item != null) {
								owned.add(item.getTypeId().toString());
							}
						}
					}
				}
			}
			for (final CItem item : game.game.getItems()) {
				assertTrue(item.isHidden() || game.game.getPathingGrid().isPathable(item.getX(), item.getY(),
						PathingGrid.MovementType.FOOT), item.getTypeId() + " at " + item.getX() + "," + item.getY());
			}
		}
		assertTrue(slept > 0, "no creep slept");
		assertTrue(fought > 0, "no camp was teased");
		assertEquals(Set.of("Xh01", "x0b9", "x0h1", "xp01", "xs01", "xs02"), owned);
		int fallen = 0;
		for (final CItem item : game.game.getItems()) {
			fallen += item.getTypeId().toString().startsWith("xp") ? 1 : 0;
		}
		final long said = game.said.stream().filter(line -> line.endsWith("dropped")).count();
		assertTrue(said >= (CAMPS.length * IN_A_CAMP), said + " fell");
		assertEquals(said, fallen);
		for (final CUnit unit : game.game.getUnits()) {
			assertFalse((unit.getPlayerIndex() == CREEPS) && !unit.isDead(), "left at " + unit.getX() + "," + unit.getY()
					+ " life " + unit.getLife());
		}
		game.close();
	}

	@Test
	void theSameFromEverySave() throws IOException {
		assertEquals("", ContinuedGame.differencesSavedAt(new Hour(TURN), END, 7 * MINUTE + 11, 19 * MINUTE + 5,
				34 * MINUTE + 3, 50 * MINUTE));
	}

	@Test
	void theSameInItsReplay() throws IOException {
		ReplayedGameTest.playsTheSame(new Hour(40 * SECOND), 8 * MINUTE);
	}
}
