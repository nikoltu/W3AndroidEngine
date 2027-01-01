package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellItems;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellUnits;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/**
 * Two players buy and hire at random at a merchant, a camp and a marketplace that a script fills, while their heroes come
 * and go, the shops fall, change hands and are built anew, and a script sets, stops and speeds the clock. Beside the game
 * a model keeps the stock, its timers, the buyers, what is paid, carried and lies about, the hour and the sight by the
 * rules alone. -Dshops.seeds= plays more.
 */
class NeutralShopsByChanceTest {
	private static final int SECOND = 20;
	private static final int FIRST = 5;
	private static final int END = 1400;
	private static final int PASSIVE = 15;
	private static final int LOOK = 2 * SECOND;
	private static final int SIGHT_CHANGE = 3 * SECOND;
	private static final int SLOTS = 3;
	private static final int FOOD = 30;
	private static final int TOME_GOLD = 70;
	private static final int SIGHT_BY_DAY = 1400;
	private static final int SIGHT_BY_NIGHT = 800;
	private static final String[] SHOPS = { "x0m1", "x0c1", "x0k1" };
	private static final float[][] PLACES = { { 800, 800 }, { 2400, 800 }, { 800, 2400 } };
	private static final String HALL = "x0h1";

	private static final class Good {
		private final String id;
		private final int gold;
		private final int lumber;
		private final int food;
		private final int most;
		private final int again;
		private final int start;
		private final int first;

		private Good(final String id, final int gold, final int lumber, final int food, final int most, final int again, final int start,
				final int first) {
			this.id = id;
			this.gold = gold;
			this.lumber = lumber;
			this.food = food;
			this.most = most;
			this.again = again;
			this.start = start;
			this.first = first;
		}

		private boolean isUnit() {
			return this.food >= 0;
		}

		private String stock() {
			return "\ngoldcost=" + this.gold + "\nlumbercost=" + this.lumber + "\nstockMax=" + this.most + "\nstockRegen=" + this.again
					+ "\nstockStart=" + this.start + "\nstockInitial=" + this.first + "\n";
		}
	}

	private static final class Goods {
		private final Map<String, Good> all = new LinkedHashMap<>();

		private Goods() {
			add(new Good("xs00", 40, 0, -1, 3, 5, 0, 1));
			add(new Good("xs01", 90, 20, -1, 1, 8, 4, 1));
			add(new Good("xs02", 30, 0, -1, 2, 6, 9, 2));
			add(new Good("xs03", 10, 5, -1, 2, 7, 0, 1));
			add(new Good("x0u1", 120, 0, 3, 2, 6, 3, 1));
			add(new Good("x0u2", 150, 40, 0, 3, 4, 0, 1));
			add(new Good("x0u3", 60, 0, 1, 4, 9, 12, 3));
		}

		private void add(final Good good) {
			this.all.put(good.id, good);
		}
	}

	private static War3ID id(final String id) {
		return War3ID.fromString(id);
	}

	private static final class World extends ContinuedGame.Story {
		private final Goods goods = new Goods();
		private final int seed;
		/** Null where the game is played without its model. */
		private Model model;

		World(final int seed) {
			this.seed = seed;
		}

		@Override
		String misc() {
			return "FoodCeiling=100\nItemSaleAggroRange=0\nUnitSaleAggroRange=0\n";
		}

		@Override
		String units() {
			final String unit = "]\n" + OldSaveWorld.FIGHTER + "\nacquire=0\nweapsOn=0\n";
			final String building = "]\nisbldg=1\ndefType=fort\ncollision=72\ntargType=structure\npathTex=own4\nHP=1500\n";
			final StringBuilder units = new StringBuilder("[Xh01" + unit + "STR=22\nAGI=13\nINT=17\nPrimary=STR\nPropernames=First\n"
					+ "nameCount=1\nabilList=AInv\n[x001" + unit + "[" + HALL + building + "[x0m1" + building
					+ "abilList=Aneu,Asid\nSellitems=xs00,xs01,xs02\n[x0c1" + building + "abilList=Aneu,Asud\nSellunits=x0u1,x0u2,x0u3\n"
					+ "[x0k1" + building + "abilList=Aneu,Asid\n");
			for (final Good good : this.goods.all.values()) {
				if (good.isUnit()) {
					units.append('[').append(good.id).append(unit).append("fused=").append(good.food).append(good.stock())
							.append(good.id.equals("x0u2") ? "Requires=" + HALL + "\n" : "");
				}
			}
			return units.toString();
		}

		@Override
		String items() {
			final StringBuilder items = new StringBuilder();
			for (final Good good : this.goods.all.values()) {
				if (!good.isUnit()) {
					items.append('[').append(good.id).append("]\nHP=75\nLevel=1\ndroppable=1\nsellable=1").append(good.stock())
							.append(good.id.equals("xs02") ? "class=PowerUp\npowerup=1\nusable=1\nuses=1\nperishable=1\nabilList=AIgo\n"
									: "class=Permanent\n");
				}
			}
			return items.toString();
		}

		@Override
		String abilities() {
			return "[Aneu]\ncode=Aneu\nlevels=1\nDataA1=600\nDataB1=1\nDataC1=1\nDataD1=1\n[AInv]\ncode=AInv\nlevels=1\n"
					+ "DataA1=" + SLOTS + "\nDataB1=0\nDataC1=1\nDataD1=1\nDataE1=1\n[AIgo]\ncode=AIgo\nlevels=1\nDataA1=" + TOME_GOLD + "\n";
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				for (int shop = 0; shop < SHOPS.length; shop++) {
					game.place(SHOPS[shop], PASSIVE, PLACES[shop][0], PLACES[shop][1]);
				}
				for (int player = 0; player < 2; player++) {
					game.game.getPlayer(player).setGold(1500);
					game.game.getPlayer(player).setLumber(800);
					game.place("Xh01", player, 2400, 2400 + (player * 200));
					final CUnit hall = game.place(HALL, player, 3300, 500 + (player * 500));
					game.game.getPlayer(player).setUnitFoodMade(hall, FOOD);
					game.game.getPlayer(player).addTechtreeUnlocked(game.game, hall.getTypeId());
				}
			}
			if ((step >= FIRST) && (step <= (END - 100))) {
				act(new Random((this.seed * 1000003L) + step), game);
			}
		}

		static CUnit shop(final CSimulation game, final int number) {
			for (final CUnit unit : game.getUnitsIncludingNew()) {
				if (!unit.isDead() && unit.getTypeId().equals(id(SHOPS[number]))) {
					return unit;
				}
			}
			return null;
		}

		private void act(final Random random, final ContinuedGame played) {
			final CSimulation game = played.game;
			random.nextInt();
			final int chance = random.nextInt(1000);
			final int player = random.nextInt(2);
			final int number = random.nextInt(SHOPS.length);
			final CUnit shop = shop(game, number);
			final CUnit hero = played.unit("Xh01", player, 0);
			final CPlayer buyer = game.getPlayer(player);
			if (chance < 420) {
				if (shop != null) {
					buy(random, played, player, number, shop);
				}
			}
			else if (chance < 500) {
				final int place = random.nextInt(SHOPS.length + 1);
				final float x = place == SHOPS.length ? 2400 : PLACES[place][0] + 260;
				final float y = place == SHOPS.length ? 2400 : PLACES[place][1] + (player * 100);
				hero.setPoint(x, y, game.getWorldCollision(), game.getRegionManager());
				if (this.model != null) {
					this.model.at[player] = place;
				}
			}
			else if (chance < 520) {
				hero.setHiddenByScript(!hero.isHidden());
				if (this.model != null) {
					this.model.hidden[player] = hero.isHidden();
				}
			}
			else if (chance < 560) {
				final CAbilityInventory inventory = hero.getInventoryData();
				final int slot = random.nextInt(SLOTS);
				if ((random.nextInt(4) == 0) && !hero.isHidden() && (inventory.getItemInSlot(slot) != null)) {
					if (this.model != null) {
						this.model.dropped(player, slot);
					}
					inventory.dropItem(game, hero, slot, hero.getX(), hero.getY(), false);
				}
			}
			else if (chance < 590) {
				final int money = random.nextInt(4) * 400;
				final int wood = random.nextInt(4) * 60;
				buyer.setGold(money);
				buyer.setLumber(wood);
				if (this.model != null) {
					this.model.gold[player] = money;
					this.model.lumber[player] = wood;
				}
			}
			else if (chance < 650) {
				final CUnit market = shop(game, 2);
				if (market != null) {
					stock(random, game, market);
				}
			}
			else if (chance < 665) {
				if (shop == null) {
					played.place(SHOPS[number], PASSIVE, PLACES[number][0], PLACES[number][1]);
				}
				else {
					shop.kill(game);
				}
				if (this.model != null) {
					this.model.shopChanged(number, shop == null);
				}
			}
			else if (chance < 690) {
				if (shop != null) {
					final int owner = new int[] { PASSIVE, 0, 1 }[random.nextInt(3)];
					shop.changeOwner(game, owner, true);
					if (this.model != null) {
						this.model.shops[number].owner = owner;
					}
				}
			}
			else if (chance < 700) {
				final int most = random.nextInt(6) - 1;
				buyer.setTechtreeMaxAllowedByScript(game, id("x0u1"), most);
				if (this.model != null) {
					this.model.mostHired[player] = most;
				}
			}
			else if (chance < 710) {
				changeHall(played, player);
			}
			else if (chance < 730) {
				final CUnit hired = anyHired(random, game, player);
				if (hired != null) {
					hired.kill(game);
					if (this.model != null) {
						this.model.hired.get(player).remove(hired.getTypeId().toString());
					}
				}
			}
			else if (chance < 745) {
				clock(random, game);
			}
		}

		private void buy(final Random random, final ContinuedGame played, final int player, final int number, final CUnit shop) {
			final List<War3ID> sold = new ArrayList<>();
			CAbility counter = null;
			for (final CAbility ability : shop.getAbilities()) {
				if (ability instanceof CAbilitySellItems) {
					counter = ability;
					sold.addAll(((CAbilitySellItems) ability).getItemsSold());
				}
				else if (ability instanceof CAbilitySellUnits) {
					counter = ability;
					sold.addAll(((CAbilitySellUnits) ability).getUnitsSold());
				}
			}
			if (sold.isEmpty()) {
				return;
			}
			final War3ID good = sold.get(random.nextInt(sold.size()));
			final int ability = counter.getHandleId();
			if (this.model != null) {
				this.model.ordered(player, number, good.toString());
			}
			played.command(player, orders -> orders.issueImmediateOrder(shop.getHandleId(), ability, good.getValue(), false));
		}

		private void stock(final Random random, final CSimulation game, final CUnit market) {
			final String good = "xs0" + random.nextInt(4);
			final CAbilitySellItems counter = game.getItemStock(market, true);
			if (random.nextInt(4) == 0) {
				counter.removeFromStock(id(good));
				if (this.model != null) {
					this.model.shops[2].shelf.remove(good);
				}
				return;
			}
			final int now = random.nextInt(4);
			final int most = random.nextInt(4);
			counter.addToStock(game, id(good), now, most);
			if (this.model != null) {
				this.model.stocked(good, now, most);
			}
		}

		private void changeHall(final ContinuedGame played, final int player) {
			for (final CUnit unit : played.game.getUnitsIncludingNew()) {
				if (!unit.isDead() && (unit.getPlayerIndex() == player) && unit.getTypeId().equals(id(HALL))) {
					unit.kill(played.game);
					if (this.model != null) {
						this.model.hall[player] = false;
					}
					return;
				}
			}
			final CUnit hall = played.place(HALL, player, 3300, 500 + (player * 500));
			played.game.getPlayer(player).setUnitFoodMade(hall, FOOD);
			played.game.getPlayer(player).addTechtreeUnlocked(played.game, hall.getTypeId());
			if (this.model != null) {
				this.model.hall[player] = true;
			}
		}

		private static CUnit anyHired(final Random random, final CSimulation game, final int player) {
			final List<CUnit> found = new ArrayList<>();
			for (final CUnit unit : game.getUnitsIncludingNew()) {
				if (!unit.isDead() && (unit.getPlayerIndex() == player) && unit.getTypeId().toString().startsWith("x0u")) {
					found.add(unit);
				}
			}
			return found.isEmpty() ? null : found.get(random.nextInt(found.size()));
		}

		private void clock(final Random random, final CSimulation game) {
			final int what = random.nextInt(3);
			if (what == 0) {
				final int hour = random.nextInt(24);
				game.setGameTimeOfDay(hour);
				if (this.model != null) {
					this.model.hour = hour;
				}
			}
			else if (what == 1) {
				final int speed = random.nextInt(5) * 5;
				game.setTimeOfDayScale(speed);
				if (this.model != null) {
					this.model.speed = speed;
				}
			}
			else {
				final boolean stopped = !game.isTimeOfDaySuspended();
				game.setTimeOfDaySuspended(stopped);
				if (this.model != null) {
					this.model.stopped = stopped;
				}
			}
		}
	}

	private static final class Stock {
		private final Good good;
		private int now;
		private int most;
		private int due;
		private boolean open;

		private Stock(final Good good) {
			this.good = good;
			this.most = good.most;
		}

		private void pass(final int tick) {
			if (!this.open) {
				if (tick < this.due) {
					return;
				}
				this.open = true;
				this.now = this.good.start == 0 ? this.most : Math.min(this.good.first, this.most);
				this.due = -1;
			}
			if (this.now >= this.most) {
				return;
			}
			if (this.due < 0) {
				this.due = tick + (this.good.again * SECOND);
			}
			else if (tick >= this.due) {
				this.now++;
				this.due = this.now < this.most ? tick + (this.good.again * SECOND) : -1;
			}
		}
	}

	private static final class Shop {
		private final Map<String, Stock> shelf = new LinkedHashMap<>();
		private final boolean[] buyers = new boolean[2];
		private int owner = PASSIVE;
		private int nextLook;
	}

	/** The rules, without a look at how the game comes to its numbers. */
	private static final class Model {
		private final CSimulation game;
		private final ContinuedGame played;
		private final Map<String, Good> goods;
		private final Set<String> seen;
		private final Shop[] shops = new Shop[SHOPS.length];
		private final int[] gold = { 1500, 1500 };
		private final int[] lumber = { 800, 800 };
		private final int[] at = { SHOPS.length, SHOPS.length };
		private final boolean[] hidden = new boolean[2];
		private final boolean[] hall = { true, true };
		private final int[] mostHired = { -1, -1 };
		private final String[][] bags = new String[2][SLOTS];
		private final List<String> ground = new ArrayList<>();
		private final List<List<String>> hired = List.of(new ArrayList<>(), new ArrayList<>());
		private double hour;
		private double speed = 1;
		private boolean stopped;
		private int sameLight;
		private boolean day;
		private final StringBuilder faults = new StringBuilder();

		private Model(final ContinuedGame played, final Map<String, Good> goods, final Set<String> seen) {
			this.played = played;
			this.game = played.game;
			this.goods = goods;
			this.seen = seen;
			this.hour = this.game.getGameTimeOfDay();
			this.day = this.game.isDay();
			for (int shop = 0; shop < SHOPS.length; shop++) {
				open(shop, 1);
				for (int tick = 1; tick < this.game.getGameTurnTick(); tick++) {
					pass(this.shops[shop], shop, tick);
				}
			}
		}

		private void open(final int number, final int tick) {
			final Shop shop = new Shop();
			shop.nextLook = tick + LOOK;
			for (final String good : new String[][] { { "xs00", "xs01", "xs02" }, { "x0u1", "x0u2", "x0u3" }, {} }[number]) {
				final Stock stock = new Stock(this.goods.get(good));
				stock.due = tick + (stock.good.start * SECOND);
				shop.shelf.put(good, stock);
			}
			this.shops[number] = shop;
		}

		private void shopChanged(final int number, final boolean made) {
			if (made) {
				open(number, this.game.getGameTurnTick());
				this.seen.add("built anew");
			}
			else {
				this.shops[number] = null;
			}
		}

		private void stocked(final String good, final int now, final int most) {
			final Stock stock = this.shops[2].shelf.computeIfAbsent(good, which -> new Stock(this.goods.get(which)));
			stock.open = true;
			stock.most = most;
			stock.now = Math.min(now, Math.max(1, most));
			stock.due = -1;
		}

		private int count(final int player, final String unit) {
			int count = 0;
			for (final String one : this.hired.get(player)) {
				count += one.equals(unit) ? 1 : 0;
			}
			return count;
		}

		private int foodUsed(final int player) {
			int food = 0;
			for (final String one : this.hired.get(player)) {
				food += this.goods.get(one).food;
			}
			return food;
		}

		private int freeSlot(final int player) {
			for (int slot = 0; slot < SLOTS; slot++) {
				if (this.bags[player][slot] == null) {
					return slot;
				}
			}
			return -1;
		}

		private String refusal(final int player, final Shop shop, final Stock stock) {
			final Good good = stock.good;
			if (good.id.equals("x0u1") && (this.mostHired[player] >= 0) && (count(player, good.id) >= this.mostHired[player])) {
				return "limit";
			}
			if (good.id.equals("x0u2") && !this.hall[player]) {
				return "requirement";
			}
			if (!(shop.buyers[player] && !this.hidden[player]) && !(good.isUnit() && (shop.owner == player))) {
				return "nobody there";
			}
			if (stock.now <= 0) {
				return "sold out";
			}
			if (!good.isUnit() && !good.id.equals("xs02") && (freeSlot(player) < 0)) {
				return "bag full";
			}
			if (this.gold[player] < good.gold) {
				return "gold";
			}
			if (this.lumber[player] < good.lumber) {
				return "lumber";
			}
			if (good.isUnit() && (good.food > 0) && ((foodUsed(player) + good.food) > (this.hall[player] ? FOOD : 0))) {
				return "food";
			}
			return "";
		}

		private void ordered(final int player, final int number, final String id) {
			final Shop shop = this.shops[number];
			final Stock stock = shop.shelf.get(id);
			final String refusal = refusal(player, shop, stock);
			this.seen.add(refusal.isEmpty() ? "sold " + id : refusal);
			if (!refusal.isEmpty()) {
				return;
			}
			if (shop.owner == (1 - player)) {
				this.seen.add("at the other's shop");
			}
			this.gold[player] -= stock.good.gold;
			this.lumber[player] -= stock.good.lumber;
			stock.now--;
			if (stock.good.isUnit()) {
				this.hired.get(player).add(id);
			}
			else if (id.equals("xs02")) {
				this.gold[player] += TOME_GOLD;
			}
			else {
				this.bags[player][freeSlot(player)] = id;
			}
		}

		private void dropped(final int player, final int slot) {
			this.ground.add(this.bags[player][slot]);
			this.bags[player][slot] = null;
		}

		private void pass(final Shop shop, final int number, final int tick) {
			for (final Stock stock : shop.shelf.values()) {
				stock.pass(tick);
			}
			if (tick >= shop.nextLook) {
				shop.nextLook = tick + LOOK;
				for (int player = 0; player < 2; player++) {
					shop.buyers[player] = (this.at[player] == number) && !this.hidden[player];
				}
			}
		}

		private String look() {
			final int tick = this.game.getGameTurnTick() - 1;
			this.faults.setLength(0);
			for (int number = 0; number < SHOPS.length; number++) {
				final Shop shop = this.shops[number];
				final CUnit unit = World.shop(this.game, number);
				compare(SHOPS[number] + " stands", (unit != null) + "", (shop != null) + "");
				if ((shop == null) || (unit == null)) {
					continue;
				}
				pass(shop, number, tick);
				compareShelf(number, shop, unit);
			}
			for (int player = 0; player < 2; player++) {
				comparePlayer(player);
			}
			final List<String> lying = new ArrayList<>();
			for (final CItem item : this.game.getItems()) {
				if (!item.isDead() && !item.isHidden() && (item.getContainedInventory() == null)) {
					lying.add(item.getTypeId().toString());
				}
			}
			compare("on the ground", new TreeSet<>(lying) + " " + lying.size(), new TreeSet<>(this.ground) + " " + this.ground.size());
			compareClock();
			return this.faults.toString();
		}

		private void compareShelf(final int number, final Shop shop, final CUnit unit) {
			final CAbilitySellItems items = this.game.getItemStock(unit, false);
			final CAbilitySellUnits units = this.game.getUnitStock(unit, false);
			final List<String> sold = new ArrayList<>();
			if (items != null) {
				items.getItemsSold().forEach(one -> sold.add(one + " " + items.getStock(one)));
			}
			if (units != null) {
				units.getUnitsSold().forEach(one -> sold.add(one + " " + units.getStock(one)));
			}
			final List<String> expected = new ArrayList<>();
			shop.shelf.values().forEach(stock -> expected.add(stock.good.id + " " + stock.now));
			compare(SHOPS[number] + " shelf", sold + "", expected + "");
		}

		private void comparePlayer(final int number) {
			final CPlayer player = this.game.getPlayer(number);
			final String who = "player " + number + " ";
			compare(who + "gold", player.getGold() + "", this.gold[number] + "");
			compare(who + "lumber", player.getLumber() + "", this.lumber[number] + "");
			compare(who + "food", player.getFoodUsed() + "", foodUsed(number) + "");
			for (final Good good : this.goods.values()) {
				if (good.isUnit()) {
					compare(who + good.id, player.getTechCount(id(good.id)) + "", count(number, good.id) + "");
				}
			}
			final CAbilityInventory inventory = this.played.unit("Xh01", number, 0).getInventoryData();
			for (int slot = 0; slot < SLOTS; slot++) {
				final CItem item = inventory.getItemInSlot(slot);
				compare(who + "slot " + slot, item == null ? "null" : item.getTypeId() + "", this.bags[number][slot] + "");
			}
		}

		private void compareClock() {
			if (!this.stopped) {
				this.hour = (this.hour + ((0.05 * this.speed * 24) / 480)) % 24;
			}
			final double apart = Math.abs(this.game.getGameTimeOfDay() - this.hour);
			if (Math.min(apart, 24 - apart) > 0.01) {
				compare("hour", this.game.getGameTimeOfDay() + "", this.hour + "");
			}
			final boolean boundary = (Math.abs(this.hour - 6) < 0.01) || (Math.abs(this.hour - 18) < 0.01);
			final boolean light = boundary ? this.game.isDay() : (this.hour > 6) && (this.hour < 18);
			compare("day", this.game.isDay() + "", light + "");
			this.sameLight = light == this.day ? this.sameLight + 1 : 0;
			this.day = light;
			final float sight = this.played.unit("Xh01", 0, 0).getCurrentSightRadius(this.game);
			if (this.sameLight > SIGHT_CHANGE) {
				compare("sight", sight + "", (float) (light ? SIGHT_BY_DAY : SIGHT_BY_NIGHT) + "");
				this.seen.add(light ? "sees by day" : "sees by night");
			}
			else if ((sight < SIGHT_BY_NIGHT) || (sight > SIGHT_BY_DAY)) {
				compare("sight", sight + "", "between");
			}
		}

		private void compare(final String what, final String found, final String expected) {
			if (!found.equals(expected)) {
				this.faults.append(what).append(" is ").append(found).append(" and not ").append(expected).append("; ");
			}
		}
	}

	static IntStream seeds() {
		return IntStream.range(0, Integer.getInteger("shops.seeds", 12));
	}

	private static void play(final int seed, final Set<String> seen) throws IOException {
		final World world = new World(seed);
		final ContinuedGame game = new ContinuedGame(world);
		game.playTo(FIRST - 1);
		world.model = new Model(game, world.goods.all, seen);
		for (int step = FIRST; step <= END; step++) {
			game.playTo(step);
			assertEquals("", world.model.look(), "seed " + seed + " step " + step);
		}
		game.close();
	}

	@ParameterizedTest
	@MethodSource("seeds")
	void everythingGoesByTheBook(final int seed) throws IOException {
		play(seed, new TreeSet<>());
	}

	@ParameterizedTest
	@MethodSource("seeds")
	void itGoesOnTheSameAfterASave(final int seed) throws IOException {
		assertEquals("", ContinuedGame.differences(new World(seed), 20 + (seed % 50), END - 100, 197, END));
	}

	@Test
	void everythingHappens() throws IOException {
		final Set<String> seen = new TreeSet<>();
		for (int seed = 0; seed < 20; seed++) {
			play(seed, seen);
		}
		assertTrue(seen.containsAll(List.of("limit", "requirement", "nobody there", "sold out", "bag full", "gold", "lumber", "food",
				"built anew", "at the other's shop", "sees by day", "sees by night", "sold xs00", "sold xs01", "sold xs02", "sold xs03",
				"sold x0u1", "sold x0u2", "sold x0u3")), seen.toString());
	}
}
