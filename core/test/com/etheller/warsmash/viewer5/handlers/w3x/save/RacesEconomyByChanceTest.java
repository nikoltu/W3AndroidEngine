package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.upgrade.CAbilityUpgrade;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;

/**
 * Four players, each with the buildings, units and upgrades of its race, train, research, upgrade, cancel, gather, lose
 * and give away at random. Beside the game a model keeps the books by the rules alone: what every button answers, what is
 * paid and paid back, the food, the upkeep and what counts for the requirements. -Deconomy.seeds= plays more.
 */
class RacesEconomyByChanceTest {
	private static final String RACES = "houe";
	private static final int FIRST = 5;
	private static final int END = 700;
	private static final int QUEUE = 7;
	private static final double TRAIN_BACK = 0.8;
	private static final double RESEARCH_BACK = 0.6;
	private static final double UPGRADE_BACK = 0.75;
	private static final int CEILING = 32;

	/** One type of the data: what it costs, asks for, makes and counts for. */
	private static final class Kind {
		private final String id;
		private int gold;
		private int lumber;
		private int goldMore;
		private int lumberMore;
		private int food;
		private int made;
		private int levels;
		private String[][] asks = { {} };
		private String[] trains = {};
		private String[] researches = {};
		private String next = "";
		private final List<String> countsFor = new ArrayList<>();

		private Kind(final String id) {
			this.id = id;
			this.countsFor.add(id);
		}

		private String[] asks(final int level) {
			return this.asks[Math.min(level, this.asks.length - 1)];
		}
	}

	private static Map<String, Kind> kinds() {
		final Map<String, Kind> kinds = new HashMap<>();
		for (int race = 0; race < 4; race++) {
			final String r = RACES.charAt(race) + "";
			final String name = r.toUpperCase();
			for (int tier = 1; tier <= 3; tier++) {
				final Kind hall = add(kinds, r + "0h" + tier);
				hall.gold = (200 * tier) + (race * 15);
				hall.lumber = 90 * tier;
				hall.made = 5 * tier;
				hall.trains = new String[] { r + "001" };
				hall.next = tier < 3 ? r + "0h" + (tier + 1) : "";
				hall.asks = new String[][] { tier == 2 ? new String[] { r + "0b1 1" } : tier == 3 ? new String[] { r + "0s1 1" } : new String[0] };
				for (int lower = 1; lower < tier; lower++) {
					hall.countsFor.add(r + "0h" + lower);
				}
			}
			final Kind barracks = add(kinds, r + "0b1");
			barracks.trains = new String[] { r + "001", r + "002", r + "003", r + "004" };
			final Kind smith = add(kinds, r + "0s1");
			smith.researches = new String[] { name + "x01", name + "x02" };
			final Kind other = add(kinds, r + "0s2");
			other.researches = new String[] { name + "x01", name + "x02" };
			other.countsFor.add(r + "0s1");
			add(kinds, r + "0f1").made = 6 + race;
			for (int i = 1; i <= 4; i++) {
				final Kind unit = add(kinds, r + "00" + i);
				unit.gold = (45 * i) + (race * 7);
				unit.lumber = (i - 1) * 15;
				unit.food = i == 1 ? race % 2 : i;
			}
			kinds.get(r + "002").asks = new String[][] { { r + "0s1 1", r + "0h2 1" } };
			kinds.get(r + "003").asks = new String[][] { { r + "0h3 1", name + "x01 2" } };
			kinds.get(r + "004").asks = new String[][] { { r + "0s1 2", name + "x02 1", r + "001 1" } };
			final Kind steel = add(kinds, name + "x01");
			steel.levels = 3;
			steel.gold = 100 + race;
			steel.goldMore = 55;
			steel.lumber = 30;
			steel.lumberMore = 25;
			steel.asks = new String[][] { {}, { r + "0h2 1" }, { r + "0h3 1", r + "0b1 1" } };
			final Kind training = add(kinds, name + "x02");
			training.levels = 1;
			training.gold = 75;
			training.lumber = 125;
			training.asks = new String[][] { { r + "0h1 1", r + "0f1 1" } };
		}
		return kinds;
	}

	private static Kind add(final Map<String, Kind> kinds, final String id) {
		final Kind kind = new Kind(id);
		kinds.put(id, kind);
		return kind;
	}

	private static War3ID id(final String id) {
		return War3ID.fromString(id);
	}

	private static String asked(final Kind kind) {
		final StringBuilder text = new StringBuilder();
		for (int level = 0; level < kind.asks.length; level++) {
			final StringBuilder what = new StringBuilder();
			final StringBuilder amounts = new StringBuilder();
			for (final String ask : kind.asks[level]) {
				what.append(what.length() == 0 ? "" : ",").append(ask, 0, 4);
				amounts.append(amounts.length() == 0 ? "" : ",").append(ask.substring(5));
			}
			final String suffix = level == 0 ? "" : level + "";
			text.append("Requires").append(suffix).append('=').append(what).append("\nRequiresamount").append(suffix).append('=')
					.append(amounts).append('\n');
		}
		return text.toString();
	}

	static final class Land extends ContinuedGame.Story {
		private final Map<String, Kind> kinds = kinds();
		private final int seed;
		/** Null where the game is played without its model. */
		private Model model;

		Land(final int seed) {
			this.seed = seed;
		}

		@Override
		String units() {
			final StringBuilder units = new StringBuilder();
			for (final Kind kind : this.kinds.values().stream().sorted((a, b) -> a.id.compareTo(b.id)).toList()) {
				if (kind.levels > 0) {
					continue;
				}
				final boolean building = kind.id.charAt(1) == '0' && Character.isLetter(kind.id.charAt(2));
				units.append('[').append(kind.id).append("]\n").append(OldSaveWorld.FIGHTER).append("\nweapsOn=0\nacquire=0\ngoldcost=")
						.append(kind.gold).append("\nlumbercost=").append(kind.lumber).append("\nfused=").append(kind.food)
						.append("\nfmade=").append(kind.made).append("\nbldtm=").append(building ? 3 : 1).append('\n')
						.append(building ? "isbldg=1\n" : "upgrades=" + kind.id.substring(0, 1).toUpperCase() + "x01\n")
						.append("Trains=").append(String.join(",", kind.trains)).append("\nResearches=")
						.append(String.join(",", kind.researches)).append("\nUpgrade=").append(kind.next).append('\n')
						.append(kind.id.endsWith("0s2") ? "DependencyOr=" + kind.id.charAt(0) + "0s1\n" : "").append(asked(kind));
			}
			return units.toString();
		}

		@Override
		String upgrades() {
			final StringBuilder upgrades = new StringBuilder();
			for (final Kind kind : this.kinds.values()) {
				if (kind.levels > 0) {
					upgrades.append('[').append(kind.id).append("]\nclass=melee\nrace=human\nmaxlevel=").append(kind.levels)
							.append("\ngoldbase=").append(kind.gold).append("\ngoldmod=").append(kind.goldMore).append("\nlumberbase=")
							.append(kind.lumber).append("\nlumbermod=").append(kind.lumberMore)
							.append("\ninherit=1\ntimebase=2\ntimemod=1\neffect1=rhpx\nbase1=100\nmod1=50\n")
							.append(kind.levels == 1 ? "effect2=rtma\nbase2=1\ncode2=" + raised(kind.id) + "\n" : "").append(asked(kind));
				}
			}
			return upgrades.toString();
		}

		@Override
		String misc() {
			return "FoodCeiling=" + CEILING + "\nUpkeepUsage=10,20\nUpkeepGoldTax=0,0.3,0.6\nUpkeepLumberTax=0,0.1,0.2\nTrainRefundRate="
					+ TRAIN_BACK + "\nResearchRefundRate=" + RESEARCH_BACK + "\nUpgradeRefundRate=" + UPGRADE_BACK + "\n";
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				for (int player = 0; player < 4; player++) {
					final String r = RACES.charAt(player) + "";
					game.game.getPlayer(player).setFoodCapCeiling(CEILING);
					game.game.getPlayer(player).setGold(4000);
					game.game.getPlayer(player).setLumber(3000);
					final String[] town = { "0h1", "0h1", "0b1", "0b1", "0s1", "0s2", "0f1", "0f1", "001", "001" };
					for (int i = 0; i < town.length; i++) {
						put(game, r + town[i], player, 300 + ((i % 5) * 300), 300 + (player * 900) + ((i / 5) * 350));
					}
				}
			}
			if ((step >= FIRST) && (step <= (END - 60))) {
				act(new Random((this.seed * 1000003L) + step), game.game);
			}
		}

		private static void put(final ContinuedGame game, final String type, final int player, final float x, final float y) {
			final CUnit unit = game.place(type, player, x, y);
			final CPlayer owner = game.game.getPlayer(player);
			owner.setUnitFoodUsed(unit, unit.getUnitType().getFoodUsed());
			owner.setUnitFoodMade(unit, unit.getUnitType().getFoodMade());
			owner.addTechtreeUnlocked(game.game, unit.getTypeId());
		}

		static boolean isThere(final CUnit unit) {
			return !unit.isDead() && !unit.isRemovedFromGame() && !unit.isRemovalPending();
		}

		private static CUnit any(final Random random, final CSimulation game, final Predicate<CUnit> which) {
			final List<CUnit> found = new ArrayList<>();
			for (final CUnit unit : game.getUnitsIncludingNew()) {
				if (isThere(unit) && which.test(unit)) {
					found.add(unit);
				}
			}
			return found.isEmpty() ? null : found.get(random.nextInt(found.size()));
		}

		private void act(final Random random, final CSimulation game) {
			random.nextInt();
			final int player = random.nextInt(4);
			final int chance = random.nextInt(100);
			final CPlayer owner = game.getPlayer(player);
			final Predicate<CUnit> own = unit -> unit.getPlayerIndex() == player;
			if (chance < 56) {
				final CUnit building = any(random, game, own.and(CUnit::isBuilding));
				if (building == null) {
					return;
				}
				final Kind kind = this.kinds.get(building.getTypeId().toString());
				final List<String> buttons = buttons(kind);
				if (!buttons.isEmpty()) {
					final String button = buttons.get(random.nextInt(buttons.size()));
					if (this.model != null) {
						this.model.ordered(building, button);
					}
					building.order(game, id(button).getValue(), null);
				}
			}
			else if (chance < 61) {
				final CUnit building = any(random, game,
						own.and(unit -> unit.isBuilding() && (unit.isUpgrading() || (unit.getBuildQueue()[0] != null))));
				if (building != null) {
					if (this.model != null) {
						this.model.cancelled(building);
					}
					building.order(game, OrderIds.cancel, null);
				}
			}
			else if (chance < 78) {
				final int load = 10 * (1 + random.nextInt(10));
				if (this.model != null) {
					this.model.gathered(player, load);
				}
				owner.addHarvestedGold(game, load);
				owner.addHarvestedLumber(game, load);
			}
			else if (chance < 81) {
				final int level = random.nextInt(4);
				final String upgrade = RACES.toUpperCase().charAt(player) + "x0" + (1 + random.nextInt(2));
				if (this.model != null) {
					this.model.set(player, upgrade, level);
				}
				owner.setTechResearchedByScript(game, id(upgrade), level);
			}
			else if (chance < 84) {
				final String[] limited = { "001", "002", "0h2", "x01" };
				final String what = limited[random.nextInt(limited.length)];
				final String type = (what.startsWith("x") ? RACES.toUpperCase() : RACES).charAt(player) + what;
				final int most = random.nextInt(8) - 1;
				if (this.model != null) {
					this.model.books[player].most.put(type, most);
				}
				owner.setTechtreeMaxAllowedByScript(game, id(type), most);
			}
			else if (chance < 88) {
				final int money = (1 + random.nextInt(4)) * 1000;
				if (this.model != null) {
					this.model.books[player].gold = money;
					this.model.books[player].lumber = money;
				}
				owner.setGold(money);
				owner.setLumber(money);
			}
			else if ((this.seed % 3 == 0) || (chance >= 96)) {
				final CUnit unit = any(random, game, own.and(any -> !any.isBuilding() || (random.nextInt(6) == 0)));
				if (unit == null) {
					return;
				}
				final int what = random.nextInt(3);
				if (this.model != null) {
					this.model.befell(unit, what, (player + 1) % 4);
				}
				if (what == 0) {
					unit.kill(game);
				}
				else if (what == 1) {
					game.removeUnit(unit);
				}
				else {
					unit.changeOwner(game, (player + 1) % 4, true);
				}
			}
		}
	}

	/** The unit of which the upgrade of one level allows one more, where it is limited. */
	private static String raised(final String upgrade) {
		return upgrade.substring(0, 1).toLowerCase() + "002";
	}

	private static List<String> buttons(final Kind kind) {
		final List<String> buttons = new ArrayList<>(List.of(kind.trains));
		buttons.addAll(List.of(kind.researches));
		if (!kind.next.isEmpty()) {
			buttons.add(kind.next);
		}
		return buttons;
	}

	private static final class Book {
		private int gold = 4000;
		private int lumber = 3000;
		private final Map<String, Integer> levels = new HashMap<>();
		private final Map<String, Integer> given = new HashMap<>();
		private final Map<String, Integer> most = new HashMap<>();
	}

	private static final class Item {
		private final Kind kind;
		private final int level;
		private War3ID queued;
		private boolean started;

		private Item(final Kind kind, final int level) {
			this.kind = kind;
			this.level = level;
		}
	}

	private static final class Thing {
		private final CUnit unit;
		private Kind kind;
		private int owner;
		private final List<Item> queue = new ArrayList<>();
		private Kind becomes;

		private Thing(final CUnit unit, final Kind kind) {
			this.unit = unit;
			this.kind = kind;
			this.owner = unit.getPlayerIndex();
		}
	}

	/** The rules, and nothing of the game but which item of a queue is done and which units are new. */
	private static final class Model {
		private final CSimulation game;
		private final Map<String, Kind> kinds;
		private final Book[] books = { new Book(), new Book(), new Book(), new Book() };
		private final List<Thing> things = new ArrayList<>();
		private final Map<CUnit, Thing> of = new HashMap<>();
		private final StringBuilder faults = new StringBuilder();
		private final Set<String> seen;

		private Model(final CSimulation game, final Map<String, Kind> kinds, final Set<String> seen) {
			this.game = game;
			this.kinds = kinds;
			this.seen = seen;
			for (final CUnit unit : game.getUnitsIncludingNew()) {
				enter(unit);
			}
		}

		private Thing enter(final CUnit unit) {
			final Thing thing = new Thing(unit, this.kinds.get(unit.getTypeId().toString()));
			this.things.add(thing);
			this.of.put(unit, thing);
			return thing;
		}

		private int foodUsed(final int player) {
			int used = 0;
			for (final Thing thing : this.things) {
				if (thing.owner == player) {
					used += thing.kind.food;
					used += !thing.queue.isEmpty() && thing.queue.get(0).started ? thing.queue.get(0).kind.food : 0;
				}
			}
			return used;
		}

		private int foodMade(final int player) {
			return this.things.stream().filter(thing -> thing.owner == player).mapToInt(thing -> thing.kind.made).sum();
		}

		private int count(final int player, final String type) {
			if (this.kinds.get(type).levels > 0) {
				return this.books[player].levels.getOrDefault(type, 0);
			}
			return (int) this.things.stream().filter(thing -> (thing.owner == player) && thing.kind.countsFor.contains(type)).count();
		}

		private int inWork(final int player, final String type) {
			int count = 0;
			for (final Thing thing : this.things) {
				if (thing.owner == player) {
					count += (int) thing.queue.stream().filter(item -> item.kind.id.equals(type)).count();
					count += (thing.becomes != null) && thing.becomes.id.equals(type) ? 1 : 0;
				}
			}
			return count;
		}

		/** Why the button refuses, or nothing. */
		private String refusal(final Thing thing, final Kind wanted) {
			final int player = thing.owner;
			final Book book = this.books[player];
			final boolean upgrade = wanted.id.equals(thing.kind.next);
			if ((thing.becomes != null) || (upgrade && !thing.queue.isEmpty())) {
				return "busy";
			}
			final int level = wanted.levels > 0 ? count(player, wanted.id) : 0;
			if ((wanted.levels > 0) && ((inWork(player, wanted.id) > 0) || (level >= wanted.levels))) {
				return "no level";
			}
			final int most = book.most.getOrDefault(wanted.id, -1);
			if ((most >= 0) && ((count(player, wanted.id) + inWork(player, wanted.id)) >= most)) {
				return "limit";
			}
			for (final String ask : wanted.asks(level)) {
				if (count(player, ask.substring(0, 4)) < Integer.parseInt(ask.substring(5))) {
					return "requirement";
				}
			}
			if (book.gold < gold(thing, wanted, level)) {
				return "gold";
			}
			if (book.lumber < lumber(thing, wanted, level)) {
				return "lumber";
			}
			final int used = foodUsed(player) + wanted.food;
			if ((wanted.food > 0) && (used > Math.min(CEILING, foodMade(player)))
					&& (thing.queue.isEmpty() || (used > CEILING))) {
				return "food";
			}
			return "";
		}

		/** A hall pays only what the next one costs more. */
		private static int gold(final Thing thing, final Kind wanted, final int level) {
			return (wanted.gold + (level * wanted.goldMore)) - (wanted.id.equals(thing.kind.next) ? thing.kind.gold : 0);
		}

		private static int lumber(final Thing thing, final Kind wanted, final int level) {
			return (wanted.lumber + (level * wanted.lumberMore)) - (wanted.id.equals(thing.kind.next) ? thing.kind.lumber : 0);
		}

		void ordered(final CUnit building, final String button) {
			final Thing thing = this.of.get(building);
			final Kind wanted = this.kinds.get(button);
			final String refusal = refusal(thing, wanted);
			this.seen.add(refusal.isEmpty() ? "ordered " + button.substring(1) : refusal);
			if (!refusal.isEmpty() || (thing.queue.size() >= QUEUE)) {
				return;
			}
			final Book book = this.books[thing.owner];
			final int level = wanted.levels > 0 ? count(thing.owner, wanted.id) : 0;
			book.gold -= gold(thing, wanted, level);
			book.lumber -= lumber(thing, wanted, level);
			if (wanted.id.equals(thing.kind.next)) {
				thing.becomes = wanted;
			}
			else {
				thing.queue.add(new Item(wanted, level));
			}
		}

		private void back(final int player, final double gold, final double lumber) {
			this.books[player].gold += (int) gold;
			this.books[player].lumber += (int) lumber;
		}

		private void back(final Thing thing, final Item item) {
			final double rate = item.kind.levels > 0 ? RESEARCH_BACK : TRAIN_BACK;
			back(thing.owner, (gold(thing, item.kind, item.level) * rate) + 0.0001, (lumber(thing, item.kind, item.level) * rate) + 0.0001);
		}

		void cancelled(final CUnit building) {
			final Thing thing = this.of.get(building);
			if (thing.becomes != null) {
				back(thing.owner, (gold(thing, thing.becomes, 0) * UPGRADE_BACK) + 0.0001, (lumber(thing, thing.becomes, 0) * UPGRADE_BACK) + 0.0001);
				thing.becomes = null;
				this.seen.add("upgrade cancelled");
			}
			else {
				back(thing, thing.queue.remove(thing.queue.size() - 1));
			}
		}

		void gathered(final int player, final int load) {
			final int used = foodUsed(player);
			final int upkeep = used > 20 ? 2 : used > 10 ? 1 : 0;
			this.seen.add("upkeep " + upkeep);
			this.books[player].gold += load - ((load * 3 * upkeep) / 10);
			this.books[player].lumber += load - ((load * upkeep) / 10);
		}

		void set(final int player, final String upgrade, final int wanted) {
			final Book book = this.books[player];
			final int most = book.most.getOrDefault(upgrade, -1);
			int level = count(player, upgrade);
			if (wanted < level) {
				if ((most < 0) || (book.given.getOrDefault(upgrade, 0) < most)) {
					allowMore(player, upgrade, (wanted > 0 ? 1 : 0) - (level > 0 ? 1 : 0));
					book.levels.put(upgrade, wanted);
				}
				return;
			}
			while ((level < Math.min(wanted, this.kinds.get(upgrade).levels))
					&& ((most < 0) || ((book.given.getOrDefault(upgrade, 0) + inWork(player, upgrade)) < most))) {
				level++;
				raise(player, upgrade);
				endResearch(player, upgrade);
			}
		}

		/** A level from elsewhere ends the research that is under way, not one that waits its turn. */
		private void endResearch(final int player, final String upgrade) {
			for (final Thing thing : this.things) {
				if ((thing.owner == player) && !thing.queue.isEmpty() && thing.queue.get(0).kind.id.equals(upgrade)) {
					thing.queue.remove(0);
					this.seen.add("research ended by a script");
				}
			}
		}

		/** A unit brings the levels of the upgrades it uses along, if its new owner has less. */
		private void bring(final Thing thing, final int newOwner) {
			final String upgrade = thing.kind.id.substring(0, 1).toUpperCase() + "x01";
			final int more = count(thing.owner, upgrade) - count(newOwner, upgrade);
			if (!thing.unit.isBuilding() && (more > 0)) {
				this.books[newOwner].levels.merge(upgrade, more, Integer::sum);
				this.books[newOwner].given.merge(upgrade, more, Integer::sum);
				endResearch(newOwner, upgrade);
				this.seen.add("levels brought along");
			}
		}

		private void allowMore(final int player, final String upgrade, final int by) {
			if (this.kinds.get(upgrade).levels == 1) {
				this.books[player].most.computeIfPresent(raised(upgrade), (type, most) -> most < 0 ? most : most + by);
				this.seen.add("limit moved");
			}
		}

		private void raise(final int player, final String upgrade) {
			// A research that waited in a queue while a script gave the last level goes one above it.
			allowMore(player, upgrade, count(player, upgrade) == 0 ? 1 : 0);
			this.books[player].levels.merge(upgrade, 1, Integer::sum);
			this.books[player].given.merge(upgrade, 1, Integer::sum);
		}

		void befell(final CUnit unit, final int what, final int newOwner) {
			final Thing thing = this.of.get(unit);
			for (final Item item : thing.queue) {
				back(thing, item);
			}
			thing.queue.clear();
			if (what == 2) {
				bring(thing, newOwner);
				thing.owner = newOwner;
			}
			else {
				this.things.remove(thing);
			}
		}

		/** Takes what is done off the queues and compares everything. */
		String look() {
			for (final Thing thing : new ArrayList<>(this.things)) {
				final War3ID[] queue = thing.unit.getBuildQueue();
				if (!thing.queue.isEmpty() && (thing.queue.get(0).queued != null) && (thing.queue.get(0).queued != queue[0])) {
					final Item done = thing.queue.remove(0);
					if (done.kind.levels > 0) {
						raise(thing.owner, done.kind.id);
					}
					else {
						made(thing.owner, done.kind);
					}
					this.seen.add("done " + done.kind.id.substring(1));
				}
				if ((thing.becomes != null) && !thing.unit.isUpgrading()) {
					thing.kind = thing.becomes;
					thing.becomes = null;
					this.seen.add("done " + thing.kind.id.substring(1));
				}
			}
			for (final Thing thing : this.things) {
				compareQueue(thing);
			}
			for (int player = 0; player < 4; player++) {
				comparePlayer(player);
			}
			for (final Thing thing : this.things) {
				compareButtons(thing);
			}
			return this.faults.toString();
		}

		private void made(final int player, final Kind kind) {
			for (final CUnit unit : this.game.getUnitsIncludingNew()) {
				if (!this.of.containsKey(unit) && (unit.getPlayerIndex() == player) && unit.getTypeId().toString().equals(kind.id)) {
					enter(unit);
					return;
				}
			}
			this.faults.append("no ").append(kind.id).append(" came; ");
		}

		private void compareQueue(final Thing thing) {
			final War3ID[] queue = thing.unit.getBuildQueue();
			for (int i = 0; i < queue.length; i++) {
				final Item item = i < thing.queue.size() ? thing.queue.get(i) : null;
				compare(thing.unit + " place " + i, queue[i] + "", item == null ? "null" : item.kind.id);
				if (item != null) {
					item.queued = queue[i];
					item.started = (i == 0) && (Boolean) TestObjects.get(TestObjects.get(thing.unit, "production"), "queuedUnitFoodPaid");
				}
			}
			compare(thing.kind.id + " upgrading", thing.unit.isUpgrading() + "", (thing.becomes != null) + "");
			compare("type", thing.unit.getTypeId() + "", thing.kind.id);
			if (thing.kind.levels == 0 && !thing.unit.isBuilding()) {
				final int level = count(thing.owner, thing.kind.id.substring(0, 1).toUpperCase() + "x01");
				compare(thing.kind.id + " life", thing.unit.getMaximumLife() + "", (600 + (level == 0 ? 0 : 50 + (level * 50))) + "");
			}
		}

		private void comparePlayer(final int number) {
			final CPlayer player = this.game.getPlayer(number);
			final Book book = this.books[number];
			final String who = "player " + number + " ";
			compare(who + "gold", player.getGold() + "", book.gold + "");
			compare(who + "lumber", player.getLumber() + "", book.lumber + "");
			compare(who + "food used", player.getFoodUsed() + "", foodUsed(number) + "");
			compare(who + "food made", player.getFoodCap() + "", foodMade(number) + "");
			for (final Kind kind : this.kinds.values()) {
				compare(who + "has " + kind.id, player.getTechCount(id(kind.id)) + "", count(number, kind.id) + "");
			}
			for (final Thing thing : this.things) {
				if ((thing.owner == number) && !thing.queue.isEmpty() && !thing.queue.get(0).started) {
					this.seen.add("waits for food");
					if ((foodUsed(number) + thing.queue.get(0).kind.food) <= Math.min(CEILING, foodMade(number))) {
						this.faults.append(who).append("has food for the ").append(thing.queue.get(0).kind.id).append(" that waits; ");
					}
				}
			}
		}

		private void compareButtons(final Thing thing) {
			if (!Land.isThere(thing.unit)) {
				return;
			}
			for (final String button : buttons(thing.kind)) {
				boolean usable = false;
				for (final CAbility ability : thing.unit.getAbilities()) {
					if (button.equals(thing.kind.next) ? ability instanceof CAbilityUpgrade : ability instanceof CAbilityQueue) {
						final BooleanAbilityActivationReceiver receiver = BooleanAbilityActivationReceiver.INSTANCE.reset();
						ability.checkCanUse(this.game, thing.unit, thing.owner, id(button).getValue(), false, receiver);
						usable |= receiver.isOk();
					}
				}
				final String refusal = refusal(thing, this.kinds.get(button));
				compare(thing.kind.id + " of " + thing.owner + " button " + button + " (" + refusal + ")", usable + "", refusal.isEmpty() + "");
			}
		}

		private void compare(final String what, final String found, final String expected) {
			if (!found.equals(expected)) {
				this.faults.append(what).append(" is ").append(found).append(" and not ").append(expected).append("; ");
			}
		}
	}

	static IntStream seeds() {
		return IntStream.range(0, Integer.getInteger("economy.seeds", 12));
	}

	private static void play(final int seed, final Set<String> seen) throws IOException {
		final Land land = new Land(seed);
		final ContinuedGame game = new ContinuedGame(land);
		game.playTo(FIRST - 1);
		land.model = new Model(game.game, land.kinds, seen);
		for (int step = FIRST; step <= END; step++) {
			game.playTo(step);
			assertEquals("", land.model.look(), "seed " + seed + " step " + step);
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
		assertEquals("", ContinuedGame.differences(new Land(seed), 20 + (seed % 50), END - 100, 97, END));
	}

	@Test
	void everythingHappens() throws IOException {
		final Set<String> seen = new TreeSet<>();
		for (int seed = 0; seed < 12; seed++) {
			play(seed, seen);
		}
		assertTrue(seen.containsAll(List.of("busy", "no level", "limit", "requirement", "gold", "food", "waits for food", "upkeep 2",
				"research ended by a script", "levels brought along", "limit moved",
				"upgrade cancelled", "done 0h3", "done 003", "done 004", "done x01")), seen.toString());
	}
}
