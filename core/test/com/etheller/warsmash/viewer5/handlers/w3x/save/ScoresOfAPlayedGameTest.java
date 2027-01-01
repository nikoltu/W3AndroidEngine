package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellUnits;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CIllusions;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerScore;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;

/**
 * Every number of the score screen after a game in which each player trains, builds, hires, researches, gathers, gives,
 * picks up, kills, loses and takes back: counted beside the game as each thing happens, and the same in a game that was
 * saved and loaded on the way.
 */
class ScoresOfAPlayedGameTest {
	private static final int PASSIVE = OldSaveWorld.PLAYERS - 1;
	private static final int END = 330;
	private static final int SOLDIER = 110;
	private static final int FARM = 100;
	private static final int HERO = 525;
	private static final int HEAVY = 370;
	private static final int UPGRADE_LEVELS = 3;

	private static class Played extends ContinuedGame.Story {
		private final int players;
		private final List<Map<CPlayerScore, Integer>> counted = new ArrayList<>();
		private final int[] heroes;
		private final int[] experience;
		private final Map<String, Integer> named = new HashMap<>();

		Played(final int players) {
			this.players = players;
			this.heroes = new int[players];
			this.experience = new int[players];
			for (int i = 0; i < players; i++) {
				this.counted.add(new EnumMap<>(CPlayerScore.class));
			}
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			final String unit = "\n" + OldSaveWorld.FIGHTER.replace("type=mechanical", "type=_")
					+ "\nacquire=0\nweapsOn=0\nregenHP=0\nlumbercost=10\nbldtm=1\nfused=1\n";
			final String building = "\nisbldg=1\ndefType=fort\ncollision=72\nsight=300\nnsight=300\ntargType=structure"
					+ "\ntype=mechanical\npathTex=own4\nHP=1500\nrace=human\ndeath=2\npreventPlace=unbuildable\n";
			return "[xs01]" + unit + "[xs02]" + unit + "[xs03]" + unit + "stockMax=99\nstockInitial=99\nstockStart=0\nstockRegen=1\n[xs04]" + unit
					+ "[xs05]" + unit + "fused=50\ngoldcost=300\nlumbercost=70\n[xsw1]" + unit
					+ "type=peon\nBuilds=xsf1\nabilList=Ahrp\n[Xs01]" + unit
					+ "STR=22\nAGI=13\nINT=17\nPrimary=STR\nPropernames=First\nnameCount=1\ngoldcost=425\nlumbercost=100\nabilList=AInv\n"
					+ "[xsh1]" + building + "Trains=xs01,Xs01\nResearches=Rx01\nRevive=1\nfmade=40\n[xsf1]" + building
					+ "goldcost=80\nlumbercost=20\nbldtm=2\nreptm=2\ngoldRep=80\nlumberRep=20\nfmade=8\n[xsm1]" + building + "abilList=Aneu\nSellunits=xs03\n";
		}

		@Override
		String items() {
			return OldSaveWorld.ITEMS;
		}

		@Override
		String abilities() {
			return "[AInv]\ncode=AInv\nlevels=1\nDataA1=6\nDataB1=1\nDataC1=1\nDataD1=1\nDataE1=1\n"
					+ "[AIde]\ncode=AIde\nlevels=1\nDataA1=3\n"
					+ "[Ahrp]\ncode=Arep\nlevels=1\nRng1=100\nDataA1=0.35\nDataB1=1.5\nDataC1=0.15\nDataD1=0.6\n"
					+ "targs1=ground,structure,mechanical,friend,vuln,invu\n[Aneu]\ncode=Aneu\nlevels=1\nDataA1=900\nDataB1=4\n"
					+ "DataC1=1\nDataD1=1\n";
		}

		@Override
		String upgrades() {
			return OldSaveWorld.UPGRADES.replace("timebase=60", "timebase=1");
		}

		@Override
		String misc() {
			return "HeroReviveLifeFactor=1\nReviveBaseFactor=0.4\nReviveTimeFactor=1\nReviveMaxTimeFactor=2\n"
					+ "HeroMaxReviveTime=2\nReviveMaxFactor=4\nFoodCeiling=100\nUpkeepUsage=50,80\nUpkeepGoldTax=0,0.3\n"
					+ "UpkeepLumberTax=0,0.5\nNeutralBuildingPollPeriod=0.1\n";
		}

		/** The one a player fights, never an ally: with four players and more two follow each other in a team. */
		private int enemy(final int player) {
			return (player + (this.players / 2)) % this.players;
		}

		private boolean inTeams() {
			return this.players >= 4;
		}

		private void count(final int player, final CPlayerScore score, final int number) {
			this.counted.get(player).merge(score, number, Integer::sum);
		}

		private void gained(final int player, final CPlayerScore score, final int cost) {
			count(player, score, 1);
			count(player, CPlayerScore.UNIT_TOTAL, cost);
		}

		private CUnit named(final ContinuedGame game, final String name, final int player) {
			return (CUnit) game.game.getWidget(this.named.get(name + player));
		}

		private CUnit name(final String name, final int player, final CUnit unit) {
			this.named.put(name + player, unit.getHandleId());
			return unit;
		}

		private CUnit put(final ContinuedGame game, final String type, final int player, final float dx, final float dy) {
			final CUnit unit = game.place(type, player, x(player) + dx, y(player) + dy);
			game.game.countFood(unit);
			return unit;
		}

		private static float x(final int player) {
			return 100 + ((player % 4) * 1000);
		}

		private static float y(final int player) {
			return 100 + ((player / 4) * 1300);
		}

		private void hit(final ContinuedGame game, final CUnit source, final CUnit target) {
			assertTrue(!target.isDead());
			target.damage(game.game, source, new CGenericDamageFlags(false, false), CAttackType.CHAOS,
					CDamageType.UNIVERSAL, "WHOKNOWS", 1000000);
			assertTrue(target.isDead());
		}

		/** Kills with the hero of the player, whose heroes get what the hero of the killer got. */
		private void killWithHero(final ContinuedGame game, final int player, final CUnit target) {
			final CUnit hero = named(game, "hero", player);
			final int before = hero.getHeroData().getXp();
			hit(game, hero, target);
			this.experience[player] += hero.getHeroData().getXp() - before;
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.game.createUnit(War3ID.fromString("xsm1"), PASSIVE, 2000, 4000, 270);
				for (int i = 0; i < this.players; i++) {
					final CPlayer player = game.game.getPlayer(i);
					player.setController((i % 2) == 0 ? CMapControl.USER : CMapControl.COMPUTER);
					player.setSlotState(CPlayerSlotState.PLAYING);
					player.setGold(9000);
					player.setLumber(9000);
				}
			}
			for (int i = 0; i < this.players; i++) {
				act(step, game, i);
			}
			for (int i = 0; i < this.players; i++) {
				final CPlayer player = game.game.getPlayer(i);
				this.counted.get(i).merge(CPlayerScore.FOOD_MAXUSED, player.getFoodUsed(), Math::max);
				this.counted.get(i).merge(CPlayerScore.FOOD_MAXPROD, player.getFoodCap(), Math::max);
			}
		}

		private void act(final int step, final ContinuedGame game, final int i) {
			final CPlayer player = game.game.getPlayer(i);
			final int enemy = enemy(i);
			switch (step) {
			case 1:
				name("hall", i, put(game, "xsh1", i, 300, 300));
				name("worker", i, put(game, "xsw1", i, 300, 550));
				name("victim", i, put(game, "xs04", i, 600, 100));
				name("mine", i, put(game, "xs04", i, 700, 100));
				name("friend", i, put(game, "xs04", i, 800, 100));
				name("given", i, put(game, "xs04", i, 600, 200));
				name("unseen", i, put(game, "xs04", i, 700, 200));
				if (inTeams()) {
					player.setAlliance(i ^ 1, CAllianceType.PASSIVE, true);
				}
				break;
			case 3:
				named(game, "hall", i).queueTrainingUnit(game.game, War3ID.fromString("xs01"));
				named(game, "hall", i).queueTrainingUnit(game.game, War3ID.fromString("Xs01"));
				assertTrue(named(game, "worker", i).order(game.game, War3ID.fromString("xsf1").getValue(),
						new AbilityPointTarget(x(i) + 600, y(i) + 600)));
				break;
			case 5:
				name("made", i, game.game.createUnitByScript(War3ID.fromString("xs02"), i, x(i) + 700, y(i) + 300, 0));
				gained(i, CPlayerScore.UNITS_TRAINED, SOLDIER);
				break;
			case 7:
				player.addHarvestedGold(game.game, 10);
				player.addHarvestedLumber(game.game, 20);
				count(i, CPlayerScore.GOLD_MINED_TOTAL, 10);
				count(i, CPlayerScore.GOLD_MINED_UPKEEP, 10);
				count(i, CPlayerScore.LUMBER_TOTAL, 20);
				break;
			case 100: {
				game.unit("xs01", i, 0);
				gained(i, CPlayerScore.UNITS_TRAINED, SOLDIER);
				final CUnit hero = name("hero", i, game.unit("Xs01", i, 0));
				gained(i, CPlayerScore.UNITS_TRAINED, HERO);
				this.heroes[i]++;
				assertTrue(!name("farm", i, game.unit("xsf1", i, 0)).isConstructing());
				gained(i, CPlayerScore.STRUCT_BUILT, FARM);
				hero.setPoint(x(i) + 500, y(i) + 900, game.game.getWorldCollision(), game.game.getRegionManager());
				final CItem lying = game.game.createItem(OldSaveWorld.RING, hero.getX() + 40, hero.getY());
				game.order(hero, "CAbilityInventory", OrderIds.smart, lying.getHandleId(), false);
				count(i, CPlayerScore.ITEMS_GAINED, 1);
				final CItem present = game.game.createItem(OldSaveWorld.RING, hero.getX(), hero.getY());
				hero.getInventoryData().giveItem(game.game, hero, present, false);
				named(game, "hall", i).order(game.game, War3ID.fromString("Rx01").getValue(), null);
				break;
			}
			case 106:
				named(game, "hero", i).setPoint(1700 + (i * 40), 3800, game.game.getWorldCollision(),
						game.game.getRegionManager());
				break;
			case 116: {
				final CUnit shop = game.unit("xsm1", PASSIVE, 0);
				game.command(i, orders -> orders.issueImmediateOrder(shop.getHandleId(),
						shop.getFirstAbilityOfType(CAbilitySellUnits.class).getHandleId(),
						War3ID.fromString("xs03").getValue(), false));
				gained(i, CPlayerScore.UNITS_TRAINED, SOLDIER);
				count(i, CPlayerScore.MERCS_HIRED, 1);
				break;
			}
			case 130:
				assertEquals(2, java.util.Arrays.stream(new int[] { 0, 1 })
						.filter(slot -> named(game, "hero", i).getInventoryData().getItemInSlot(slot) != null).count());
				game.unit("xs03", i, 0);
				if (player.getRace().getId() == 1) {
					count(i, CPlayerScore.TECH_PERCENT, 100 / UPGRADE_LEVELS);
				}
				// A copy is no unit gained and no hero used, and nobody gets anything for its end.
				name("image", i, CIllusions.create(game.game, named(game, "hero", i), i, x(i) + 500, y(i) + 1000, 0, 1, 1,
						60, War3ID.fromString("BIil")));
				name("lost image", i, CIllusions.create(game.game, named(game, "hero", i), i, x(i) + 600, y(i) + 1000, 0, 1,
						1, 60, War3ID.fromString("BIil")));
				break;
			case 140:
				// What a copy kills its player has killed.
				hit(game, named(game, "image", i), named(game, "victim", enemy));
				gained(i, CPlayerScore.UNITS_KILLED, SOLDIER);
				killWithHero(game, i, named(game, "lost image", enemy));
				// Nobody has killed these, or none that may count it.
				killWithHero(game, i, named(game, "mine", i));
				named(game, "unseen", i).kill(game.game);
				if (inTeams()) {
					killWithHero(game, i, named(game, "friend", i ^ 1));
				}
				break;
			case 145:
				// Neither the one who gives nor the one who takes gains or loses a unit.
				named(game, "given", i).changeOwner(game.game, enemy, true);
				break;
			case 150:
				// The unit the enemy was given counts as the enemy's.
				killWithHero(game, i, named(game, "given", i));
				gained(i, CPlayerScore.UNITS_KILLED, SOLDIER);
				killWithHero(game, i, named(game, "farm", enemy));
				gained(i, CPlayerScore.STRUCT_RAZED, FARM);
				break;
			case 160:
				game.command(i, orders -> orders.transferResources(enemy, 50, 30));
				count(i, CPlayerScore.GOLD_GIVEN, 50);
				count(i, CPlayerScore.LUMBER_GIVEN, 30);
				count(enemy, CPlayerScore.GOLD_RECEIVED, 50);
				count(enemy, CPlayerScore.LUMBER_RECEIVED, 30);
				break;
			case 170:
				if (i < enemy) {
					killWithHero(game, i, named(game, "hero", enemy));
					gained(i, CPlayerScore.UNITS_KILLED, HERO);
					count(i, CPlayerScore.HEROES_KILLED, 1);
				}
				break;
			case 175:
				if (i > enemy) {
					named(game, "hall", i).queueRevivingHero(game.game, named(game, "hero", i));
				}
				break;
			case 240:
				// A hero that comes back is no new one.
				assertTrue(!named(game, "hero", i).isDead());
				game.game.createUnitByScript(War3ID.fromString("xs05"), i, x(i) + 800, y(i) + 500, 0);
				gained(i, CPlayerScore.UNITS_TRAINED, HEAVY);
				assertTrue((player.getFoodUsed() > 50) && (player.getFoodUsed() <= 80), "food " + player.getFoodUsed());
				break;
			case 250:
				player.addHarvestedGold(game.game, 10);
				player.addHarvestedLumber(game.game, 20);
				count(i, CPlayerScore.GOLD_MINED_TOTAL, 10);
				count(i, CPlayerScore.GOLD_MINED_UPKEEP, 7);
				count(i, CPlayerScore.GOLD_LOST_UPKEEP, 3);
				count(i, CPlayerScore.LUMBER_TOTAL, 20);
				count(i, CPlayerScore.LUMBER_LOST_UPKEEP, 10);
				break;
			case 260: {
				// The hero goes to another player with all it knows; what it learns there is that player's.
				if (i < enemy) {
					final CUnit hero = named(game, "hero", i);
					hero.changeOwner(game.game, enemy, true);
					final int before = hero.getHeroData().getXp();
					hero.getHeroData().addXpUnscaled(game.game, hero, 60, false);
					this.experience[enemy] += hero.getHeroData().getXp() - before;
				}
				break;
			}
			default:
				break;
			}
		}

		void check(final ContinuedGame game, final String when) throws Exception {
			for (int i = 0; i < this.players; i++) {
				final CPlayer player = game.game.getPlayer(i);
				final Map<CPlayerScore, Integer> expected = new EnumMap<>(this.counted.get(i));
				final int heroTotal = this.experience[i] * 10;
				final int resources = of(expected, CPlayerScore.GOLD_MINED_UPKEEP) + of(expected, CPlayerScore.LUMBER_TOTAL)
						- of(expected, CPlayerScore.LUMBER_LOST_UPKEEP);
				expected.put(CPlayerScore.HERO_TOTAL, heroTotal);
				expected.put(CPlayerScore.RESOURCE_TOTAL, resources);
				expected.put(CPlayerScore.TOTAL, of(expected, CPlayerScore.UNIT_TOTAL) + heroTotal + resources);
				for (final CPlayerScore score : CPlayerScore.VALUES) {
					expected.putIfAbsent(score, 0);
				}
				final Map<CPlayerScore, Integer> shown = new EnumMap<>(CPlayerScore.class);
				for (final CPlayerScore score : CPlayerScore.VALUES) {
					shown.put(score, player.getScore(score));
				}
				assertEquals(expected.toString(), shown.toString(), when + " player " + i);
				assertEquals(this.heroes[i], player.getHeroesUsed(), when + " heroes of player " + i);
				assertEquals(this.experience[i], player.getExperienceGained(), when + " experience of player " + i);
			}
		}

		private static int of(final Map<CPlayerScore, Integer> scores, final CPlayerScore score) {
			return scores.getOrDefault(score, 0);
		}
	}

	/** Whatever comes next: units and heroes gained and lost, loads of gold and lumber brought home and given away. */
	private static final class AnyGame extends Played {
		private final Random random;
		private final int players;

		AnyGame(final int players, final long seed) {
			super(players);
			this.players = players;
			this.random = new Random(seed);
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				for (int i = 0; i < this.players; i++) {
					game.game.getPlayer(i).setController((i % 2) == 0 ? CMapControl.USER : CMapControl.COMPUTER);
					game.game.getPlayer(i).setSlotState(CPlayerSlotState.PLAYING);
					game.game.getPlayer(i).setGold(5000);
					game.game.getPlayer(i).setLumber(5000);
				}
			}
			else if (step > 2) {
				play(game, this.random.nextInt(this.players));
			}
			for (int i = 0; i < this.players; i++) {
				final CPlayer player = game.game.getPlayer(i);
				super.counted.get(i).merge(CPlayerScore.FOOD_MAXUSED, player.getFoodUsed(), Math::max);
				super.counted.get(i).merge(CPlayerScore.FOOD_MAXPROD, player.getFoodCap(), Math::max);
			}
		}

		private void play(final ContinuedGame game, final int i) {
			final CPlayer player = game.game.getPlayer(i);
			switch (this.random.nextInt(6)) {
			case 0:
			case 1: {
				final boolean hero = this.random.nextInt(8) == 0;
				game.game.createUnitByScript(War3ID.fromString(hero ? "Xs01" : "xs01"), i,
						100 + this.random.nextInt(4000), 100 + this.random.nextInt(3000), 0);
				super.gained(i, CPlayerScore.UNITS_TRAINED, hero ? HERO : SOLDIER);
				super.heroes[i] += hero ? 1 : 0;
				break;
			}
			case 2:
			case 3: {
				final int of = this.random.nextInt(this.players);
				final CUnit source = any(game, i);
				final CUnit target = any(game, of);
				if ((source != null) && (target != null) && (source != target)) {
					kill(game, i, source, of, target);
				}
				break;
			}
			case 4: {
				final int gold = 10 * (1 + this.random.nextInt(5));
				final int lumber = 10 * (1 + this.random.nextInt(5));
				final boolean taxed = player.getFoodUsed() > 50;
				player.addHarvestedGold(game.game, gold);
				player.addHarvestedLumber(game.game, lumber);
				super.count(i, CPlayerScore.GOLD_MINED_TOTAL, gold);
				super.count(i, CPlayerScore.GOLD_MINED_UPKEEP, taxed ? (gold * 7) / 10 : gold);
				super.count(i, CPlayerScore.GOLD_LOST_UPKEEP, taxed ? (gold * 3) / 10 : 0);
				super.count(i, CPlayerScore.LUMBER_TOTAL, lumber);
				super.count(i, CPlayerScore.LUMBER_LOST_UPKEEP, taxed ? lumber / 2 : 0);
				break;
			}
			default: {
				final int to = (i + 1 + this.random.nextInt(this.players - 1)) % this.players;
				final int gold = Math.min(player.getGold(), this.random.nextInt(60));
				final int lumber = Math.min(player.getLumber(), this.random.nextInt(60));
				game.command(i, orders -> orders.transferResources(to, gold, lumber));
				super.count(i, CPlayerScore.GOLD_GIVEN, gold);
				super.count(i, CPlayerScore.LUMBER_GIVEN, lumber);
				super.count(to, CPlayerScore.GOLD_RECEIVED, gold);
				super.count(to, CPlayerScore.LUMBER_RECEIVED, lumber);
				break;
			}
			}
		}

		private CUnit any(final ContinuedGame game, final int player) {
			final List<CUnit> alive = new ArrayList<>();
			for (final CUnit unit : game.game.getUnitsIncludingNew()) {
				if ((unit.getPlayerIndex() == player) && !unit.isDead()) {
					alive.add(unit);
				}
			}
			return alive.isEmpty() ? null : alive.get(this.random.nextInt(alive.size()));
		}

		private void kill(final ContinuedGame game, final int killer, final CUnit source, final int victim,
				final CUnit target) {
			final int[] before = experienceOfAll(game);
			final boolean hero = target.isHero();
			super.hit(game, source, target);
			final int[] after = experienceOfAll(game);
			for (int i = 0; i < this.players; i++) {
				super.experience[i] += after[i] - before[i];
			}
			if (killer != victim) {
				super.gained(killer, CPlayerScore.UNITS_KILLED, hero ? HERO : SOLDIER);
				super.count(killer, CPlayerScore.HEROES_KILLED, hero ? 1 : 0);
			}
		}

		private int[] experienceOfAll(final ContinuedGame game) {
			final int[] experience = new int[this.players];
			for (final CUnit unit : game.game.getUnitsIncludingNew()) {
				if (unit.isHero() && (unit.getPlayerIndex() < this.players)) {
					experience[unit.getPlayerIndex()] += unit.getHeroData().getXp();
				}
			}
			return experience;
		}
	}

	@Test
	void theScoresOfAnyGameAreWhatHappened() throws Exception {
		int kills = 0;
		for (int seed = 0; seed < 12; seed++) {
			final int players = 2 + (seed % 5);
			final AnyGame story = new AnyGame(players, seed);
			ContinuedGame game = new ContinuedGame(story);
			if ((seed % 2) == 1) {
				game.playTo(50 + (seed * 25));
				game = game.savedAndLoaded();
			}
			game.playTo(600);
			story.check(game, "seed " + seed);
			for (int i = 0; i < players; i++) {
				kills += game.game.getPlayer(i).getScore(CPlayerScore.HEROES_KILLED);
			}
		}
		assertTrue(kills > 20, kills + " heroes killed");
	}

	/** Two in the game at once, four and twelve in teams of two; every second one is a computer player's. */
	@ParameterizedTest
	@ValueSource(ints = { 2, 4, 12 })
	void theScoresAreWhatHappened(final int players) throws Exception {
		final int[] saves = { 0, 4, 30, 101, 112, 117, 135, 143, 155, 172, 180, 245, 262 };
		for (final int saved : saves) {
			final Played story = new Played(players);
			ContinuedGame game = new ContinuedGame(story);
			if (saved > 0) {
				game.playTo(saved);
				game = game.savedAndLoaded();
			}
			game.playTo(END);
			story.check(game, players + " players, saved at " + saved);
			assertNotEquals(0, story.experience[0]);
		}
	}
}
