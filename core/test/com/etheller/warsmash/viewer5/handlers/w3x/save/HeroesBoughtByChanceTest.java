package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit.QueueItemType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellUnits;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;

/**
 * Two players with two altars each and a tavern train, hire, cancel, lose, revive and awaken heroes at random, while
 * buildings fall and heroes and altars change sides. Gold, lumber, free heroes, food, the limits and who is being
 * revived where always come out as the heroes and the queues of the game say.
 */
class HeroesBoughtByChanceTest {
	private static final int PASSIVE = 15;
	private static final int END = 330;
	private static final int COST = 425;
	private static final int WOOD = 100;
	private static final String[] TYPES = { "Xs01", "Xs02", "Xs03", "Xs04" };

	private static final class Market extends ContinuedGame.Story {
		private final int seed;
		private final List<String> faults = new ArrayList<>();
		private final Map<String, Integer> done = new TreeMap<>();
		private String last = "";

		private Market(final int seed) {
			this.seed = seed;
		}

		@Override
		String units() {
			final String unit = "\n" + OldSaveWorld.FIGHTER + "\nacquire=0\nweapsOn=0\n";
			final StringBuilder units = new StringBuilder();
			for (int i = 0; i < TYPES.length; i++) {
				units.append("[").append(TYPES[i]).append("]").append(unit)
						.append("STR=22\nAGI=13\nINT=17\nPrimary=STR\nPropernames=First\nnameCount=1\nbldtm=1\nfused=5\ngoldcost=")
						.append(COST).append("\nlumbercost=").append(WOOD)
						.append("\nstockMax=20\nstockInitial=20\nstockStart=0\nstockRegen=1\n");
			}
			final String building = unit + "isbldg=1\ndefType=fort\ncollision=72\ntargType=structure\npathTex=own4\n"
					+ "HP=1500\ntype=mechanical\nfused=0\n";
			return units + "[xsb1]" + unit + "[xsa1]" + building + "Trains=Xs01,Xs02,Xs03\nRevive=1\nfmade=14\n[xst1]"
					+ building + "abilList=Aneu,Aawa\nSellunits=Xs01,Xs03,Xs04\n";
		}

		@Override
		String abilities() {
			return "[Aneu]\ncode=Aneu\nlevels=1\nDataA1=4000\nDataB1=4\nDataC1=1\nDataD1=1\n[Aawa]\ncode=Aawa\nlevels=1\n";
		}

		@Override
		String misc() {
			return String.join("\n", "FoodCeiling=40", "NeutralBuildingPollPeriod=0.1", "ReviveBaseFactor=0.4",
					"ReviveLevelFactor=0.1", "ReviveBaseLumberFactor=0.1", "ReviveLumberLevelFactor=0.2",
					"ReviveMaxFactor=1.2", "ReviveTimeFactor=0.65", "ReviveMaxTimeFactor=2", "HeroMaxReviveCostGold=400",
					"HeroMaxReviveCostLumber=700", "HeroMaxReviveTime=110", "ReviveRefundRate=1", "TrainRefundRate=1",
					"HeroReviveLifeFactor=1", "AwakenBaseFactor=0.8", "AwakenLevelFactor=0.1",
					"AwakenBaseLumberFactor=0.8", "AwakenLumberLevelFactor=0.1", "AwakenMaxFactor=2",
					"HeroMaxAwakenCostGold=700", "HeroMaxAwakenCostLumber=1500", "HeroAwakenLifeFactor=0.5",
					"DecayTime=1", "BoneDecayTime=1", "DissipateTime=0.3");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("xst1", PASSIVE, 2000, 3800);
				for (int i = 0; i < 2; i++) {
					final CPlayer player = game.game.getPlayer(i);
					player.setController(CMapControl.USER);
					player.setGold(3000);
					player.setLumber(2000);
					player.setHeroTokens(1);
					for (final String type : TYPES) {
						player.setTechtreeMaxAllowed(War3ID.fromString(type), 1 + (this.seed % 2));
					}
					player.setTechtreeMaxAllowed(War3ID.fromString("HERO"), 3);
					altar(game, i, 0);
					altar(game, i, 1);
					game.place("xsb1", i, 1700 + (i * 40), 3600);
				}
				return;
			}
			if (step < 4) {
				return;
			}
			check(game, step, "the step");
			final Random random = new Random((this.seed * 1000L) + step);
			for (int i = random.nextInt(3); i > 0; i--) {
				act(game, step, random);
			}
		}

		private static void altar(final ContinuedGame game, final int player, final int place) {
			game.game.countFood(game.place("xsa1", player, 300 + (place * 1000), 300 + (player * 1100)));
		}

		private void act(final ContinuedGame game, final int step, final Random random) {
			final int index = random.nextInt(2);
			final CPlayer player = game.game.getPlayer(index);
			final int[][] money = { money(game, 0), money(game, 1) };
			final int gold = player.getGold();
			final int lumber = player.getLumber();
			final int tokens = player.getHeroTokens();
			int payer = index;
			final List<CUnit> altars = units(game, index, true);
			final CUnit altar = altars.isEmpty() ? null : altars.get(random.nextInt(altars.size()));
			final List<CUnit> heroes = new ArrayList<>(player.getHeroes());
			final CUnit hero = heroes.isEmpty() ? null : heroes.get(random.nextInt(heroes.size()));
			final int queued = altar == null ? 0 : queued(altar);
			final boolean wasDead = (hero != null) && hero.isDead();
			final int had = heroes.size();
			final CGameplayConstants constants = game.game.getGameplayConstants();
			final CPlayerUnitOrderExecutor orders = new CPlayerUnitOrderExecutor(game.game, index);
			String what = "nothing";
			int goldPaid = 0;
			int lumberPaid = 0;
			int tokensPaid = 0;
			final int chance = random.nextInt(100);
			if ((chance < 22) && (altar != null)) {
				final String type = TYPES[random.nextInt(3)];
				final boolean allowed = player.isTechtreeAllowedByMax(War3ID.fromString(type))
						&& (count(game, index) < 3) && (queued < 7);
				orders.issueImmediateOrder(altar.getHandleId(), altar.getFirstAbilityOfType(CAbilityQueue.class).getHandleId(),
						War3ID.fromString(type).getValue(), false);
				if (queued(altar) > queued) {
					what = "trains";
					tokensPaid = tokens > 0 ? 1 : 0;
					goldPaid = tokens > 0 ? 0 : COST;
					lumberPaid = tokens > 0 ? 0 : WOOD;
					if (!allowed) {
						fault(step, "trained above the limit");
					}
				}
			}
			else if (chance < 32) {
				final CUnit tavern = game.unit("xst1", PASSIVE, 0);
				final String type = new String[] { "Xs01", "Xs03", "Xs04" }[random.nextInt(3)];
				final int all = count(game, index);
				orders.issueImmediateOrder(tavern.getHandleId(),
						tavern.getFirstAbilityOfType(CAbilitySellUnits.class).getHandleId(),
						War3ID.fromString(type).getValue(), false);
				if (player.getHeroes().size() > had) {
					what = "hires";
					tokensPaid = tokens > 0 ? 1 : 0;
					goldPaid = tokens > 0 ? 0 : COST;
					lumberPaid = tokens > 0 ? 0 : WOOD;
					if (all >= 3) {
						fault(step, "hired above the limit");
					}
				}
			}
			else if ((chance < 44) && (altar != null)) {
				if (queued > 0) {
					final int at = random.nextBoolean() ? queued - 1 : random.nextInt(queued);
					what = "cancels " + altar.getBuildQueueTypes()[at];
					if (altar.getBuildQueueTypes()[at] == QueueItemType.UNIT) {
						final boolean token = token(altar, at);
						tokensPaid = token ? -1 : 0;
						goldPaid = token ? 0 : -COST;
						lumberPaid = token ? 0 : -WOOD;
					}
					else {
						final CUnit cancelled = game.game.getUnit(altar.getBuildQueue()[at].getValue());
						goldPaid = -constants.getHeroReviveGoldCost(COST, cancelled.getHeroData().getHeroLevel());
						lumberPaid = -constants.getHeroReviveLumberCost(WOOD, cancelled.getHeroData().getHeroLevel());
					}
					if (at == (queued - 1)) {
						orders.issueImmediateOrder(altar.getHandleId(),
								altar.getFirstAbilityOfType(CAbilityQueue.class).getHandleId(), OrderIds.cancel, false);
					}
					else {
						orders.unitCancelTrainingItem(altar.getHandleId(), at);
					}
					if (queued(altar) != (queued - 1)) {
						fault(step, "not cancelled");
					}
				}
			}
			else if ((chance < 64) && (altar != null) && (hero != null)) {
				final int level = hero.getHeroData().getHeroLevel();
				altar.order(game.game, OrderIds.revive, hero);
				if (queued(altar) > queued) {
					what = "revives";
					goldPaid = constants.getHeroReviveGoldCost(COST, level);
					lumberPaid = constants.getHeroReviveLumberCost(WOOD, level);
				}
			}
			else if ((chance < 70) && (hero != null)) {
				final int level = hero.getHeroData().getHeroLevel();
				final CUnit tavern = game.unit("xst1", PASSIVE, 0);
				orders.issueTargetOrder(tavern.getHandleId(), ContinuedGame.ability(tavern, "Aawa"), OrderIds.awaken,
						hero.getHandleId(), false);
				if (wasDead && !hero.isDead()) {
					what = "awakens";
					goldPaid = constants.getHeroAwakenGoldCost(COST, level);
					lumberPaid = constants.getHeroAwakenLumberCost(WOOD, level);
				}
			}
			else if (chance < 82) {
				if ((hero != null) && !wasDead) {
					what = "dies";
					hero.kill(game.game);
				}
			}
			else if ((chance < 84) && (hero != null)) {
				what = "level";
				hero.getHeroData().setHeroLevel(game.game, hero, hero.getHeroData().getHeroLevel() + 1 + random.nextInt(2), false);
			}
			else if (chance < 88) {
				what = altar == null ? "builds" : random.nextBoolean() ? "falls" : random.nextBoolean() ? "goes" : "builds";
				if (what.equals("falls")) {
					final int[] back = back(game, altar);
					goldPaid = -back[0];
					lumberPaid = -back[1];
					tokensPaid = -back[2];
					altar.kill(game.game);
				}
				else if (what.equals("goes")) {
					// its queue is paid back at the end of the step
					game.game.removeUnit(altar);
				}
				else if (altars.size() < 2) {
					altar(game, index, random.nextInt(2));
				}
			}
			else if ((chance < 91) && (altar != null)) {
				what = "altar given";
				final int[] back = back(game, altar);
				goldPaid = -back[0];
				lumberPaid = -back[1];
				tokensPaid = -back[2];
				altar.changeOwner(game.game, 1 - index, true);
			}
			else if ((chance < 94) && (hero != null)) {
				what = wasDead ? "dead given" : "hero given";
				if (hero.getHeroData().isReviving()) {
					// the altar goes on with it, and its owner gets the price back if it is cancelled
					what += " in revival";
				}
				hero.changeOwner(game.game, 1 - index, true);
			}
			else if ((chance < 96) && (hero != null) && wasDead) {
				what = "risen by script";
				if (hero.getHeroData().isReviving()) {
					what += " in revival";
					payer = altarOf(game, hero).getPlayerIndex();
					goldPaid = -constants.getHeroReviveGoldCost(COST, hero.getHeroData().getHeroLevel());
					lumberPaid = -constants.getHeroReviveLumberCost(WOOD, hero.getHeroData().getHeroLevel());
				}
				hero.reviveHeroAtPoint(game.game, 2500, 2500, false);
			}
			else if (chance < 98) {
				what = "money";
				player.setGold(gold + 800);
				player.setLumber(lumber + 200);
				goldPaid = -800;
				lumberPaid = -200;
			}
			this.done.merge(what, 1, Integer::sum);
			this.last += " " + step + ":" + index + " " + what;
			money[payer][0] -= goldPaid;
			money[payer][1] -= lumberPaid;
			money[payer][2] -= tokensPaid;
			for (int i = 0; i < 2; i++) {
				if (!Arrays.equals(money[i], money(game, i))) {
					fault(step, what + " leaves " + i + " " + Arrays.toString(money(game, i)) + " and not "
							+ Arrays.toString(money[i]));
				}
			}
			check(game, step, what);
		}

		private static int[] money(final ContinuedGame game, final int player) {
			final CPlayer owner = game.game.getPlayer(player);
			return new int[] { owner.getGold(), owner.getLumber(), owner.getHeroTokens() };
		}

		private void fault(final int step, final String what) {
			if (this.faults.size() < 3) {
				this.faults.add("seed " + this.seed + " step " + step + " " + what + " after"
						+ this.last.substring(Math.max(0, this.last.length() - 300)));
			}
		}

		/** What the queue of the altar gives back. */
		private static int[] back(final ContinuedGame game, final CUnit altar) {
			final CGameplayConstants constants = game.game.getGameplayConstants();
			final int[] back = new int[3];
			for (int i = 0; i < queued(altar); i++) {
				if (altar.getBuildQueueTypes()[i] == QueueItemType.HERO_REVIVE) {
					final int level = game.game.getUnit(altar.getBuildQueue()[i].getValue()).getHeroData().getHeroLevel();
					back[0] += constants.getHeroReviveGoldCost(COST, level);
					back[1] += constants.getHeroReviveLumberCost(WOOD, level);
				}
				else if (token(altar, i)) {
					back[2]++;
				}
				else {
					back[0] += COST;
					back[1] += WOOD;
				}
			}
			return back;
		}

		private static CUnit altarOf(final ContinuedGame game, final CUnit hero) {
			for (int player = 0; player < 2; player++) {
				for (final CUnit altar : units(game, player, true)) {
					for (int i = 0; i < queued(altar); i++) {
						if ((altar.getBuildQueueTypes()[i] == QueueItemType.HERO_REVIVE)
								&& (altar.getBuildQueue()[i].getValue() == hero.getHandleId())) {
							return altar;
						}
					}
				}
			}
			return null;
		}

		private static boolean isAltarGoing(final ContinuedGame game) {
			for (final CUnit unit : game.game.getUnitsIncludingNew()) {
				if (unit.isRemovalPending()) {
					return true;
				}
			}
			return false;
		}

		private static boolean token(final CUnit altar, final int place) {
			return ((boolean[]) TestObjects.get(TestObjects.get(altar, "production"), "buildQueueHeroToken"))[place];
		}

		private static int queued(final CUnit altar) {
			int queued = 0;
			while ((queued < 7) && (altar.getBuildQueueTypes()[queued] != null)) {
				queued++;
			}
			return queued;
		}

		private static List<CUnit> units(final ContinuedGame game, final int player, final boolean altars) {
			final List<CUnit> units = new ArrayList<>();
			for (final CUnit unit : game.game.getUnitsIncludingNew()) {
				if ((unit.getPlayerIndex() == player) && !unit.isRemovalPending() && !unit.isRemovedFromGame()
						&& (altars ? !unit.isDead() && unit.getTypeId().toString().equals("xsa1") : unit.isHero())) {
					units.add(unit);
				}
			}
			return units;
		}

		/** The heroes the player has, alive or dead, and those in training. */
		private static int count(final ContinuedGame game, final int player) {
			int count = units(game, player, false).size();
			for (final CUnit altar : units(game, player, true)) {
				for (int i = 0; i < queued(altar); i++) {
					count += altar.getBuildQueueTypes()[i] == QueueItemType.UNIT ? 1 : 0;
				}
			}
			return count;
		}

		private void check(final ContinuedGame game, final int step, final String after) {
			for (int index = 0; index < 2; index++) {
				final CPlayer player = game.game.getPlayer(index);
				int food = 0;
				int cap = 0;
				final int[] training = new int[TYPES.length];
				final int[] living = new int[TYPES.length];
				final List<CUnit> heroes = units(game, index, false);
				for (final CUnit hero : heroes) {
					if (!hero.isDead()) {
						food += 5;
						living[hero.getTypeId().toString().charAt(3) - '1']++;
					}
					final CUnit altar = altarOf(game, hero);
					final CAbilityHero data = hero.getHeroData();
					if ((data.isReviving() != (altar != null)) && !isAltarGoing(game)) {
						fault(step, "reviving " + data.isReviving() + " in " + altar + " after " + after);
					}
					if ((altar != null) && !hero.isDead()) {
						fault(step, "a living hero is revived after " + after);
					}
					if (data.isAwaitingRevive() && !hero.isDead()) {
						fault(step, "a living hero waits after " + after);
					}
				}
				if (isAltarGoing(game)) {
					continue;
				}
				for (final CUnit altar : units(game, index, true)) {
					cap += 14;
					for (int i = 0; i < queued(altar); i++) {
						if (altar.getBuildQueueTypes()[i] == QueueItemType.UNIT) {
							training[altar.getBuildQueue()[i].toString().charAt(3) - '1']++;
						}
					}
					if ((queued(altar) > 0) && (Boolean) TestObjects.get(TestObjects.get(altar, "production"), "queuedUnitFoodPaid")) {
						food += 5;
					}
				}
				final StringBuilder expected = new StringBuilder();
				final StringBuilder found = new StringBuilder();
				expected.append(food).append(" of ").append(cap).append(" heroes ").append(heroes.size());
				found.append(player.getFoodUsed()).append(" of ").append(player.getFoodCap()).append(" heroes ")
						.append(player.getHeroes().size());
				for (int i = 0; i < TYPES.length; i++) {
					final War3ID type = War3ID.fromString(TYPES[i]);
					expected.append(", ").append(training[i]).append(' ').append(living[i]);
					found.append(", ").append(player.getTechtreeInProgress(type)).append(' ')
							.append(player.getTechtreeUnlocked(type));
				}
				if (!expected.toString().equals(found.toString())) {
					fault(step, index + " has " + found + " and not " + expected + " after " + after);
				}
			}
		}
	}

	@Test
	void moneyFoodAndLimitsAreThoseOfTheHeroesAndTheQueues() throws IOException {
		final List<String> faults = new ArrayList<>();
		final Map<String, Integer> done = new TreeMap<>();
		for (int seed = 0; seed < 60; seed++) {
			final Market market = new Market(seed);
			final ContinuedGame game = new ContinuedGame(market);
			game.playTo(END);
			faults.addAll(market.faults);
			market.done.forEach((what, times) -> done.merge(what, times, Integer::sum));
			game.close();
		}
		assertEquals("", String.join("\n", faults), done.toString());
		assertTrue(done.size() > 18, done.toString());
	}

	@Test
	void aSaveInBetweenChangesNothing() throws IOException {
		for (int seed = 100; seed < 106; seed++) {
			assertEquals("", ContinuedGame.differencesSavedAt(new Market(seed), END, 40, 90, 150, 220, 300));
		}
	}
}
