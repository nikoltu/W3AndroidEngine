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

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;

/**
 * Heroes of two allies and an enemy gather experience of whatever dies near them or far away: units, heroes, creeps,
 * summoned ones, buildings and illusions, slain by units, towers and heroes, in maps with other tables and level
 * limits, while they die, rise, get levels and experience of scripts and lose levels again. Experience, level and skill
 * points are always those of the rules, written out here once more.
 */
class ExperienceByChanceTest {
	private static final int CREEPS = 12;
	private static final int END = 260;
	/** Highest level, experience to level 2, its factors, what creeps give by level, towers, the top, far away. */
	private static final int[][] MAPS = { { 10, 200, 1, 100, 1, 0, 0 }, { 10, 200, 1, 100, 0, 0, 1 }, { 3, 100, 1, 50, 1, 1, 1 },
			{ 25, 50, 1, 10, 0, 1, 0 }, { 1, 200, 1, 100, 1, 0, 1 }, { 60, 20, 1, 2, 1, 0, 1 } };
	private static final int[] CREEP_RATE = { 80, 70, 60, 50, 0 };

	private static final class Hunt extends ContinuedGame.Story {
		private final int seed;
		private final int[] map;
		private final List<String> faults = new ArrayList<>();
		private final Map<String, Integer> done = new TreeMap<>();

		private Hunt(final int seed) {
			this.seed = seed;
			this.map = MAPS[seed % MAPS.length];
		}

		@Override
		String units() {
			final String unit = OldSaveWorld.FIGHTER + "\nacquire=0\nweapsOn=0\nfused=0\nregenHP=0\n";
			final String skills = this.seed % 2 == 0 ? "heroAbilList=AHs1,AHs2\n" : "heroAbilList=AHs1,AHs2,AHs3,AHs4\n";
			return "[Xh01]\n" + unit + skills + "STR=22\nAGI=13\nINT=17\nPrimary=STR\nPropernames=First\nnameCount=1\n[x001]\n" + unit
					+ "level=1\n[x002]\n" + unit + "level=2\n[x007]\n" + unit + "level=7\n[x0tw]\n" + unit
					+ "level=3\nisbldg=1\ndefType=fort\n";
		}

		@Override
		String abilities() {
			final String skill = "\ncode=AIab\nhero=1\nreqLevel=1\nlevelSkip=2\nlevels=";
			return "[AHs1]" + skill + "3\n[AHs2]" + skill + "3\n[AHs3]" + skill + "3\n[AHs4]\ncode=AIab\nhero=1\nreqLevel=6\nlevels=1\n";
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String misc() {
			return String.join("\n", "MaxHeroLevel=" + this.map[0], "NeedHeroXP=" + this.map[1],
					"NeedHeroXPFormulaA=" + this.map[2], "NeedHeroXPFormulaB=" + this.map[3], "NeedHeroXPFormulaC=0",
					"GrantNormalXP=25", "GrantNormalXPFormulaA=1", "GrantNormalXPFormulaB=5", "GrantNormalXPFormulaC=5",
					"GrantHeroXP=100,120,160,220,300", "GrantHeroXPFormulaA=1", "GrantHeroXPFormulaB=0",
					"GrantHeroXPFormulaC=100", "HeroFactorXP=80,70,60,50,0", "SummonedKillFactor=0.5", "HeroExpRange=1200",
					"BuildingKillsGiveExp=" + this.map[4], "MaxLevelHeroesDrainExp=" + this.map[5],
					"GlobalExperience=" + this.map[6], "HeroReviveLifeFactor=1");
		}

		private int total(final int level) {
			int total = 0;
			for (int at = 2; at <= level; at++) {
				total = at == 2 ? this.map[1] : (this.map[2] * total) + (this.map[3] * at);
			}
			return total;
		}

		private static int given(final CUnit victim) {
			if (victim.isHero()) {
				final int[] table = { 100, 120, 160, 220, 300 };
				final int level = victim.getHeroData().getHeroLevel();
				return level <= 5 ? table[level - 1] : 300 + (100 * (level - 5));
			}
			final int level = victim.getUnitType().getLevel();
			int given = 25;
			for (int i = 2; i <= level; i++) {
				given += (5 * i) + 5;
			}
			return victim.getClassifications().contains(CUnitClassification.SUMMONED) ? given / 2 : given;
		}

		/** One hero of the rules. */
		private final class Ruled {
			private int xp;
			private int level = 1;
			private int points = 1;

			private void gain(final int gained) {
				final int before = this.level;
				this.xp += gained;
				while ((this.level < Hunt.this.map[0]) && (this.xp >= total(this.level + 1))) {
					this.level++;
				}
				if (this.level == Hunt.this.map[0]) {
					this.xp = Math.min(this.xp, total(this.level));
				}
				// nothing is ever learned here
				final int most = Hunt.this.seed % 2 == 0 ? 6 : 10;
				this.points = Math.min(most, (this.points + this.level) - before);
			}

			private void strip(final int levels) {
				final int to = Math.max(1, this.level - levels);
				if (to < this.level) {
					this.points = Math.max(0, this.points - (this.level - to));
					this.level = to;
					this.xp = total(to);
				}
			}

			private int fromCreeps(final float share) {
				float left = share;
				float gained = 0;
				for (int at = this.level; left > 0; at++) {
					final float rate = CREEP_RATE[Math.min(at, 5) - 1] / 100f;
					final float needed = at < Hunt.this.map[0] ? total(at + 1) - Math.max(this.xp, total(at)) : Float.MAX_VALUE;
					if (rate == 0) {
						break;
					}
					if ((left * rate) <= needed) {
						gained += left * rate;
						break;
					}
					gained += needed;
					left -= needed / rate;
				}
				return Math.round(gained);
			}

			@Override
			public String toString() {
				return this.level + " with " + this.xp + " and " + this.points;
			}
		}

		private static String state(final CUnit hero) {
			final CAbilityHero data = hero.getHeroData();
			return data.getHeroLevel() + " with " + data.getXp() + " and " + data.getSkillPoints();
		}

		private Ruled ruled(final CUnit hero) {
			final Ruled ruled = new Ruled();
			ruled.xp = hero.getHeroData().getXp();
			ruled.level = hero.getHeroData().getHeroLevel();
			ruled.points = hero.getHeroData().getSkillPoints();
			return ruled;
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				for (int i = 0; i < 6; i++) {
					game.place("Xh01", new int[] { 0, 0, 0, 2, 2, 1 }[i], 600 + (i * 150), 600);
				}
				for (final int player : new int[] { 0, 2 }) {
					for (final CAllianceType kind : new CAllianceType[] { CAllianceType.PASSIVE, CAllianceType.SHARED_XP }) {
						if ((kind == CAllianceType.PASSIVE) || ((this.seed % 3) > 0)) {
							game.game.getPlayer(player).setAlliance(2 - player, kind, true);
						}
					}
				}
				if ((this.seed % 5) == 4) {
					game.game.getPlayer(0).setHandicapXP(0.5f);
				}
				return;
			}
			if (step < 4) {
				return;
			}
			final Random random = new Random((this.seed * 1000L) + step);
			if (random.nextInt(3) > 0) {
				act(game, step, random);
			}
		}

		private void act(final ContinuedGame game, final int step, final Random random) {
			final List<CUnit> heroes = new ArrayList<>();
			for (final CUnit unit : game.game.getUnitsIncludingNew()) {
				if (unit.isHero() && !unit.isIllusion() && !unit.isRemovalPending() && !unit.isRemovedFromGame()) {
					heroes.add(unit);
				}
			}
			final Ruled[] expected = new Ruled[heroes.size()];
			for (int i = 0; i < expected.length; i++) {
				expected[i] = ruled(heroes.get(i));
			}
			final int chosen = random.nextInt(heroes.size());
			final CUnit hero = heroes.get(chosen);
			final Ruled ruled = expected[chosen];
			final int chance = random.nextInt(100);
			String what;
			if (chance < 60) {
				what = kill(game, random, heroes, expected);
			}
			else if (chance < 68) {
				what = "moved";
				if (!hero.isDead()) {
					hero.setPointAndCheckUnstuck(random.nextBoolean() ? 700 : 3700, 600 + random.nextInt(3000), game.game);
				}
			}
			else if (chance < 76) {
				what = "raised";
				if (hero.isDead()) {
					hero.reviveHeroAtPoint(game.game, 700, 700, false);
				}
			}
			else if (chance < 80) {
				what = "suspended";
				hero.getHeroData().setXpSuspended(!hero.getHeroData().isXpSuspended());
			}
			else if (chance < 86) {
				what = "given experience";
				final int gained = 10 + random.nextInt(400);
				hero.getHeroData().addXpUnscaled(game.game, hero, gained, false);
				ruled.gain(gained);
			}
			else if (chance < 92) {
				what = "given levels";
				final int level = 1 + random.nextInt(this.map[0] + 2);
				hero.getHeroData().setHeroLevel(game.game, hero, level, false);
				ruled.gain(Math.max(0, total(Math.min(level, this.map[0])) - ruled.xp));
			}
			else {
				what = "stripped";
				final int levels = 1 + random.nextInt(4);
				hero.getHeroData().stripLevels(game.game, hero, levels);
				ruled.strip(levels);
			}
			this.done.merge(what, 1, Integer::sum);
			for (int i = 0; i < expected.length; i++) {
				if (!expected[i].toString().equals(state(heroes.get(i))) && (this.faults.size() < 3)) {
					this.faults.add("seed " + this.seed + " step " + step + " " + what + ": hero " + i + " is at "
							+ state(heroes.get(i)) + " and not " + expected[i]);
				}
			}
		}

		private static double apart(final CUnit hero, final CUnit victim) {
			return Math.hypot(hero.getX() - victim.getX(), hero.getY() - victim.getY());
		}

		private String kill(final ContinuedGame game, final Random random, final List<CUnit> heroes, final Ruled[] expected) {
			final int owner = new int[] { 1, 1, CREEPS, CREEPS, 0 }[random.nextInt(5)];
			final int kind = random.nextInt(7);
			CUnit victim;
			if (kind < 2) {
				victim = heroes.get(random.nextInt(heroes.size()));
				if (victim.isDead()) {
					return "nothing";
				}
			}
			else {
				victim = game.place(new String[] { "x001", "x002", "x007", "x0tw", "x001" }[kind - 2], owner,
						random.nextInt(4) == 0 ? 2300 : random.nextBoolean() ? 900 : 3500, 900 + random.nextInt(2500));
			}
			for (final CUnit hero : heroes) {
				final double apart = apart(hero, victim);
				if ((apart > 1200) && (apart < 1280)) {
					// whether the sizes of the two count at the edge of the range is not measured
					if (!victim.isHero()) {
						game.game.removeUnit(victim);
					}
					return "at the edge";
				}
			}
			String what = victim.isHero() ? "hero" : victim.isBuilding() ? "building" : owner == CREEPS ? "creep" : "unit";
			if (kind == 6) {
				victim.addClassification(CUnitClassification.SUMMONED);
				what = "summoned " + what;
			}
			if (random.nextInt(10) == 0) {
				if (!victim.isHero()) {
					victim.makeIllusion(game.game, victim.getPlayerIndex(), 1, War3ID.fromString("BIil"));
					what = "illusion of a " + what;
				}
			}
			final int slayer = random.nextInt(8) == 0 ? 1 : random.nextBoolean() ? 0 : 2;
			final boolean tower = random.nextInt(5) == 0;
			final CUnit killer = game.place(tower ? "x0tw" : "x001", slayer, victim.getX(), victim.getY());
			what += tower ? " by a tower" : "";
			final boolean friends = (slayer == victim.getPlayerIndex()) || ((slayer != 1) && ((victim.getPlayerIndex() % 2) == 0)
					&& (victim.getPlayerIndex() < CREEPS));
			if (!victim.isIllusion() && !friends && (!tower || (this.map[4] == 1))) {
				final List<Integer> near = new ArrayList<>();
				final List<Integer> all = new ArrayList<>();
				for (int i = 0; i < heroes.size(); i++) {
					final CUnit hero = heroes.get(i);
					final boolean shares = (hero.getPlayerIndex() == slayer)
							|| ((slayer != 1) && (hero.getPlayerIndex() == (2 - slayer)) && ((this.seed % 3) > 0));
					if (shares && !hero.isDead() && (hero != victim)) {
						all.add(i);
						if (apart(hero, victim) <= 1200) {
							near.add(i);
						}
					}
				}
				if (near.isEmpty() && (this.map[6] == 1)) {
					near.addAll(all);
					what += " far away";
				}
				near.removeIf(i -> heroes.get(i).getHeroData().isXpSuspended()
						|| ((this.map[5] == 0) && (expected[i].level == this.map[0])));
				for (final int i : near) {
					final float share = given(victim) * (1f / near.size());
					final int gained = victim.getPlayerIndex() == CREEPS ? expected[i].fromCreeps(share) : (int) share;
					expected[i].gain((int) (gained * game.game.getPlayer(heroes.get(i).getPlayerIndex()).getHandicapXP()));
				}
				what += near.isEmpty() ? " for nobody" : near.size() > 1 ? " shared" : "";
			}
			victim.setLife(game.game, 1);
			victim.damage(game.game, killer, new CGenericDamageFlags(true, false), CAttackType.NORMAL, CDamageType.NORMAL, null, 50);
			if (!victim.isDead()) {
				what += " survived";
			}
			game.game.removeUnit(killer);
			if (!victim.isHero()) {
				game.game.removeUnit(victim);
			}
			return what;
		}
	}

	@Test
	void everyKillGivesWhatTheRulesSay() throws IOException {
		final List<String> faults = new ArrayList<>();
		final Map<String, Integer> done = new TreeMap<>();
		for (int seed = 0; seed < 90; seed++) {
			final Hunt hunt = new Hunt(seed);
			final ContinuedGame game = new ContinuedGame(hunt);
			game.playTo(END);
			faults.addAll(hunt.faults);
			hunt.done.forEach((what, times) -> done.merge(what, times, Integer::sum));
			game.close();
		}
		assertEquals("", String.join("\n", faults), done.toString());
		for (final String what : Arrays.asList("hero shared", "creep shared", "unit by a tower shared", "summoned unit", "building",
				"hero far away shared", "illusion of a creep")) {
			assertTrue(done.containsKey(what), what + " of " + done);
		}
		assertTrue(done.keySet().stream().noneMatch(what -> what.contains("survived")), done.toString());
	}

	@Test
	void aSaveInBetweenChangesNothing() throws IOException {
		for (int seed = 200; seed < 206; seed++) {
			assertEquals("", ContinuedGame.differencesSavedAt(new Hunt(seed), END, 30, 110, 190, 240));
		}
	}
}
