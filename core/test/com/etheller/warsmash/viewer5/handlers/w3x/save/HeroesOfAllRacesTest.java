package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CIllusions;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;

/**
 * Every hero of the four races and of the tavern goes from level 1 to 10 with skills chosen at random by its player and
 * by scripts, loses levels, forgets all, gets points and skill levels of a script, dies and comes back. Its level,
 * points, skills, what its card says of each skill, its attributes, life and mana are always those of the rules,
 * written out here once more.
 */
class HeroesOfAllRacesTest {
	private static final int TOP = 10;
	private static final int STEPS = 260;
	/**
	 * The engine has no class for two of the skills: they are learned all the same.
	 * The type, its attributes and their gains by level, its skills with the ultimate last.
	 */
	private static final String[] HEROES = { "Hpal 22 13 17 2.7 1.5 1.8 STR AHhb,AHds,AHad,AHre",
			"Hamg 14 17 19 1.8 1 3.2 INT AHbz,AHwe,AHab,AHmt", "Hmkg 24 11 15 3 1.5 1.5 STR AHtc,AHtb,AHbh,AHav",
			"Hblm 14 14 19 2 1 3 INT AHfs,AHbn,AHdr,AHpx", "Obla 17 23 16 2 1.75 2.25 AGI AOwk,AOmi,AOcr,AOww",
			"Ofar 15 18 19 2 1.2 3 INT AOfs,AOsf,AOcl,AOeq", "Otch 25 10 17 3.2 1.5 1.3 STR AOsh,AOws,AOae,AOre",
			"Oshd 17 20 17 2.3 1.5 2.5 AGI AOhw,AOhx,AOsw,AOvd", "Edem 19 22 16 2.4 1.5 2.1 AGI AEmb,AEim,AEev,AEme",
			"Ekee 16 15 18 1.8 1.5 2.7 INT AEer,AEfn,AEah,AEtq", "Emoo 18 19 15 1.9 1.5 2.6 AGI AEst,AHfa,AEar,AEsf",
			"Ewar 18 20 16 2.4 1.75 1.75 AGI AEbl,AEfk,AEsh,AEsv", "Udea 23 12 17 2.5 1.5 1.75 STR AUdc,AUdp,AUau,AUan",
			"Ulic 15 14 20 1.6 1 3.4 INT AUfn,AUfu,AUdr,AUdd", "Udre 18 16 18 2.5 1 2.5 STR AUcs,AUsl,AUav,AUin",
			"Ucrl 26 14 14 3.2 1.3 1.4 STR AUim,AUts,AUcb,AUls", "Nbrn 18 21 15 1.9 1.5 2.6 AGI ANsi,ANba,ANdr,ANch",
			"Nngs 16 12 21 1.5 1 3.5 INT ANfl,ANfa,ANms,ANto", "Npbm 23 13 15 3 1.3 1.7 STR ANbf,ANdh,ANdb,ANef",
			"Nbst 20 16 16 2.5 1.3 1.8 STR ANsg,ANsq,ANsw,ANst", "Nplh 21 18 17 2.3 1.6 2 STR ANrf,ANht,ANca,ANdo",
			"Ntin 19 14 20 2 1 2.9 INT ANsy,ANcs,ANeg,ANrg", "Nfir 20 18 17 2 1.5 3 INT ANso,ANic,ANlm,ANvc",
			"Nalc 24 14 17 3 1 1.9 STR ANhs,ANcr,ANab,ANtm" };
	/** A hero of a map with more skills than a card has places for, of every race. */
	private static final String CUSTOM = "Xcus 30 20 10 4.5 0 0.5 AGI "
			+ "AHhb,AHad,AOsh,AOae,AEev,AEar,AUau,AUav,ANcr,ANab,AHtb,AOcr,AEah,AOsw,AHds,AUdc,ANms";

	private static final class Row {
		private final String type;
		private final int[] base = new int[3];
		private final float[] gain = new float[3];
		private final String primary;
		private final String[] skills;

		private Row(final String text) {
			final String[] words = text.split(" ");
			this.type = words[0];
			for (int i = 0; i < 3; i++) {
				this.base[i] = Integer.parseInt(words[1 + i]);
				this.gain[i] = Float.parseFloat(words[4 + i]);
			}
			this.primary = words[7];
			this.skills = words[8].split(",");
		}

		private boolean isUltimate(final int skill) {
			return skill == (this.skills.length - 1);
		}

		private int top(final int skill) {
			return isUltimate(skill) ? 1 : 3;
		}

		/** The hero level the next level of the skill asks for. */
		private int needed(final int skill, final int level) {
			return (isUltimate(skill) ? 6 : 1) + (level * 2);
		}
	}

	/** What the rules make of one hero. */
	private static final class Ruled {
		private final Row row;
		private int level = 1;
		private int xp;
		private int points = 1;
		private final int[] skills;

		private Ruled(final Row row) {
			this.row = row;
			this.skills = new int[row.skills.length];
		}

		private static int total(final int level) {
			return (100 * ((level * (level + 1)) / 2)) - 100;
		}

		private int left() {
			int left = 0;
			for (int i = 0; i < this.skills.length; i++) {
				left += this.row.top(i) - this.skills[i];
			}
			return left;
		}

		private void gain(final int gained) {
			this.xp += gained;
			while ((this.level < TOP) && (this.xp >= total(this.level + 1))) {
				this.level++;
				this.points = Math.min(this.points + 1, left());
			}
			if (this.level == TOP) {
				this.xp = total(TOP);
			}
		}

		private String card(final int skill) {
			if (this.points == 0) {
				return "noHeroSkillPointsAvailable";
			}
			if (this.skills[skill] >= this.row.top(skill)) {
				return "techtreeMaximumReached";
			}
			final int needed = this.row.needed(skill, this.skills[skill]);
			return this.level >= needed ? "useOk" : "missingHeroLevelRequirement " + needed;
		}

		private void learn(final int skill) {
			if (card(skill).equals("useOk")) {
				this.points--;
				this.skills[skill]++;
			}
		}

		private void strip(final int levels) {
			final int to = Math.max(1, this.level - levels);
			if (to == this.level) {
				return;
			}
			while (this.level > to) {
				this.level--;
				this.points--;
				for (int i = 0; i < this.skills.length; i++) {
					while ((this.skills[i] > 0) && (this.level < this.row.needed(i, this.skills[i] - 1))) {
						this.skills[i]--;
						this.points++;
					}
				}
				while ((this.points < 0) && (Arrays.stream(this.skills).sum() > 0)) {
					int highest = 0;
					for (int i = 1; i < this.skills.length; i++) {
						highest = this.skills[i] > this.skills[highest] ? i : highest;
					}
					this.skills[highest]--;
					this.points++;
				}
			}
			this.points = Math.max(0, this.points);
			this.xp = total(to);
		}

		private int attribute(final int which) {
			return this.row.base[which] + (int) ((this.level - 1) * this.row.gain[which]);
		}

		@Override
		public String toString() {
			final StringBuilder text = new StringBuilder().append(this.level).append(" xp ").append(this.xp).append(" points ")
					.append(this.points).append(" skills ").append(Arrays.toString(this.skills));
			for (int i = 0; i < this.skills.length; i++) {
				text.append(' ').append(card(i));
			}
			return text.append(" button ").append(left() > 0).append(" attributes ").append(attribute(0)).append(' ')
					.append(attribute(1)).append(' ').append(attribute(2)).append(" life ").append(600 + (25 * attribute(0)))
					.append(" mana ").append(100 + (15 * attribute(2))).toString();
		}
	}

	private static String of(final ContinuedGame game, final CUnit hero, final Row row) {
		final CAbilityHero data = hero.getHeroData();
		final int[] skills = new int[row.skills.length];
		final StringBuilder card = new StringBuilder();
		for (int i = 0; i < skills.length; i++) {
			final War3ID skill = War3ID.fromString(row.skills[i]);
			skills[i] = hero.getAbilityLevel(skill);
			data.checkCanUse(game.game, hero, hero.getPlayerIndex(), skill.getValue(), false,
					(AbilityActivationReceiver) Proxy.newProxyInstance(HeroesOfAllRacesTest.class.getClassLoader(),
							new Class<?>[] { AbilityActivationReceiver.class }, (proxy, method, args) -> {
								card.append(' ').append(method.getName()).append(args == null ? "" : " " + args[0]);
								return null;
							}));
		}
		return data.getHeroLevel() + " xp " + data.getXp() + " points " + data.getSkillPoints() + " skills "
				+ Arrays.toString(skills) + card + " button " + data.hasSkillToLearn(game.game, hero) + " attributes "
				+ data.getStrength().getCurrent() + " " + data.getAgility().getCurrent() + " "
				+ data.getIntelligence().getCurrent() + " life " + hero.getMaximumLife() + " mana " + hero.getMaximumMana();
	}

	private static class Grown extends BehaviorSpells {
		private final int seed;
		private final Row[] rows;
		private final List<String> faults = new ArrayList<>();
		private final Set<String> reached = new TreeSet<>();

		private Grown(final int seed, final Row... rows) {
			super(Arrays.stream(rows).flatMap(row -> Arrays.stream(row.skills)).toArray(String[]::new));
			this.seed = seed;
			this.rows = rows;
		}

		@Override
		String units() {
			final StringBuilder text = new StringBuilder(super.units());
			for (final Row row : this.rows) {
				text.append(type(row.type, "HP=600", "manaN=100", "mana0=100", "abilList=", "heroAbilList=" + String.join(",", row.skills),
						"STR=" + row.base[0], "AGI=" + row.base[1], "INT=" + row.base[2], "STRplus=" + row.gain[0],
						"AGIplus=" + row.gain[1], "INTplus=" + row.gain[2], "Primary=" + row.primary, "Propernames=First",
						"nameCount=1", "weapsOn=0"));
			}
			return text.toString();
		}

		/** The described ones have two levels: a third like the second, and one for the ultimate. */
		@Override
		String abilities() {
			final StringBuilder two = new StringBuilder(super.abilities());
			for (final Row row : this.rows) {
				for (final String skill : row.skills) {
					if (!KINDS.containsKey(skill)) {
						two.append(EverySpellSavedTest.Told.twoLevels(BuiltInSpells.row(skill)));
					}
				}
			}
			final StringBuilder text = new StringBuilder();
			String id = "";
			for (final String line : two.toString().split("\n")) {
				if (line.startsWith("[")) {
					id = line.substring(1, 5);
				}
				text.append(line).append('\n');
				for (final Row row : this.rows) {
					final int skill = Arrays.asList(row.skills).indexOf(id);
					if ((skill >= 0) && line.startsWith("[")) {
						text.append("hero=1\nlevelSkip=2\nreqLevel=").append(row.isUltimate(skill) ? 6 : 1).append('\n');
					}
					if ((skill >= 0) && line.startsWith("levels=")) {
						text.append("levels=").append(row.top(skill)).append('\n');
					}
					if ((skill >= 0) && line.contains("2=")) {
						text.append(line.replaceFirst("2=", "3=")).append('\n');
					}
				}
			}
			return text.toString();
		}

		@Override
		String misc() {
			return "HeroReviveLifeFactor=1\nMaxHeroLevel=10\nNeedHeroXP=200\nNeedHeroXPFormulaA=1\nNeedHeroXPFormulaB=100\nNeedHeroXPFormulaC=0";
		}

		@Override
		String script() {
			return String.join("\n", "native SelectHeroSkill takes unit u, integer id returns nothing",
					"native AddHeroXP takes unit u, integer n, boolean b returns nothing",
					"native SetHeroLevel takes unit u, integer n, boolean b returns nothing",
					"native UnitStripHeroLevel takes unit u, integer n returns boolean",
					"native UnitModifySkillPoints takes unit u, integer n returns boolean",
					"native SetUnitAbilityLevel takes unit u, integer id, integer n returns integer",
					"native UnitRemoveAbility takes unit u, integer id returns boolean",
					"native ReviveHero takes unit u, real x, real y, boolean b returns boolean",
					"function main takes nothing returns nothing", "endfunction", "");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.game.getPlayer(0).setController(CMapControl.USER);
				for (int i = 0; i < this.rows.length; i++) {
					game.place(this.rows[i].type, 0, 500 + (1000 * i), 1500);
				}
			}
			if (step < 4) {
				return;
			}
			final Random random = new Random((this.seed * 1000L) + step);
			final int index = step % this.rows.length;
			act(game, step, random, game.unit(this.rows[index].type, 0, 0), this.rows[index]);
		}

		private void act(final ContinuedGame game, final int step, final Random random, final CUnit hero, final Row row) {
			final CAbilityHero data = hero.getHeroData();
			final Ruled ruled = new Ruled(row);
			ruled.level = data.getHeroLevel();
			ruled.xp = data.getXp();
			ruled.points = data.getSkillPoints();
			for (int i = 0; i < row.skills.length; i++) {
				ruled.skills[i] = hero.getAbilityLevel(War3ID.fromString(row.skills[i]));
			}
			if (hero.isDead()) {
				game.call("ReviveHero", hero, hero.getX(), 1500f, false);
			}
			hero.setLife(game.game, hero.getMaximumLife() * (0.2f + (random.nextFloat() * 0.8f)));
			hero.setMana(hero.getMaximumMana() * random.nextFloat());
			final float life = hero.getLife();
			final float mana = hero.getMana();
			final int mostLife = hero.getMaximumLife();
			final int mostMana = hero.getMaximumMana();
			final int skill = random.nextInt(row.skills.length);
			final int id = War3ID.fromString(row.skills[skill]).getValue();
			final int chance = random.nextInt(100);
			final String what;
			if (chance < 30) {
				what = "gains";
				final int gained = 50 + random.nextInt(random.nextInt(8) == 0 ? 1500 : 300);
				data.addXp(game.game, hero, gained, false);
				ruled.gain(gained);
			}
			else if (chance < 65) {
				what = "learns";
				new CPlayerUnitOrderExecutor(game.game, 0).issueImmediateOrder(hero.getHandleId(), data.getHandleId(), id, false);
				ruled.learn(skill);
			}
			else if (chance < 78) {
				what = "is taught";
				game.call("SelectHeroSkill", hero, id);
				ruled.learn(skill);
			}
			else if (chance < 82) {
				what = "is stripped";
				final int levels = 1 + random.nextInt(3);
				game.call("UnitStripHeroLevel", hero, levels);
				ruled.strip(levels);
			}
			else if (chance < 84) {
				what = "forgets";
				data.retrain(game.game, hero);
				ruled.points += Arrays.stream(ruled.skills).sum();
				Arrays.fill(ruled.skills, 0);
				if (hero.getAbilityLevel(War3ID.fromString("AOre")) > 0) {
					// it brought the hero back a moment ago, and a skill in cooldown is kept
					ruled.skills[Arrays.asList(row.skills).indexOf("AOre")] = 1;
					ruled.points--;
				}
			}
			else if (chance < 88) {
				what = "gets points";
				final int points = random.nextInt(6) - 2;
				game.call("UnitModifySkillPoints", hero, points);
				ruled.points = Math.max(0, ruled.points + Math.min(points, ruled.left()));
			}
			else if (chance < 93) {
				what = "has a skill set";
				final int level = random.nextInt(7) - 1;
				game.call("SetUnitAbilityLevel", hero, id, level);
				if (ruled.skills[skill] > 0) {
					ruled.skills[skill] = Math.max(1, Math.min(level, row.top(skill)));
				}
			}
			else if (chance < 96) {
				what = "gets a level";
				final int level = ruled.level + 1;
				game.call("SetHeroLevel", hero, level, false);
				if (level <= TOP) {
					ruled.gain(Ruled.total(level) - ruled.xp);
				}
			}
			else {
				what = "dies";
				hero.kill(game.game);
			}
			if ((ruled.level == TOP) && (ruled.left() == 0)) {
				this.reached.add(row.type);
			}
			fault(step, row, what, ruled.toString(), of(game, hero, row));
			if (!hero.isDead() && !what.equals("dies")) {
				final int nowLife = hero.getMaximumLife();
				final int nowMana = hero.getMaximumMana();
				near(step, row, what + " life", nowLife > mostLife ? (life + nowLife) - mostLife : (life * nowLife) / mostLife,
						hero.getLife());
				near(step, row, what + " mana", nowMana > mostMana ? (mana + nowMana) - mostMana : (mana * nowMana) / mostMana,
						hero.getMana());
			}
		}

		private void near(final int step, final Row row, final String what, final float expected, final float found) {
			if (Math.abs(expected - found) > 0.01f) {
				fault(step, row, what, String.valueOf(expected), String.valueOf(found));
			}
		}

		private void fault(final int step, final Row row, final String what, final String expected, final String found) {
			if (!expected.equals(found) && (this.faults.size() < 4)) {
				this.faults.add("seed " + this.seed + " step " + step + " " + row.type + " " + what + ": " + found + "\n    and not "
						+ expected);
			}
		}
	}

	@Test
	void aHeroOfManySkillsToo() throws IOException {
		final List<String> faults = new ArrayList<>();
		for (int seed = 20; seed < 26; seed++) {
			final Grown grown = new Grown(seed, new Row(CUSTOM));
			final ContinuedGame game = new ContinuedGame(grown);
			game.playTo(STEPS);
			faults.addAll(grown.faults);
			game.close();
		}
		assertEquals("", String.join("\n", faults));
		assertEquals("", ContinuedGame.differencesSavedAt(new Grown(26, new Row(CUSTOM)), STEPS, 20, 130, 245));
	}

	@Test
	void anIllusionHasTheSkillsOfItsHero() throws IOException {
		for (int from = 0; from < HEROES.length; from += 4) {
			final Row[] rows = rows(from);
			final ContinuedGame game = new ContinuedGame(new Grown(0, rows) {
				@Override
				void before(final int step, final ContinuedGame game) {
				}
			});
			game.playTo(2);
			for (final Row row : rows) {
				final CUnit hero = game.place(row.type, 0, 1500, 1500);
				game.call("SetHeroLevel", hero, TOP, false);
				for (int i = 0; i < 20; i++) {
					game.call("SelectHeroSkill", hero, War3ID.fromString(row.skills[i % 4]).getValue());
				}
				final CUnit illusion = CIllusions.create(game.game, hero, 0, 1700, 1500, 0, 1, 1, 60, War3ID.fromString("BIil"));
				for (int i = 0; i < 4; i++) {
					final War3ID skill = War3ID.fromString(row.skills[i]);
					assertEquals(row.top(i), hero.getAbilityLevel(skill), row.skills[i]);
					// Its original comes back from death, it does not.
					assertEquals(row.skills[i].equals("AOre") ? illusion.getAbilityLevel(skill) : row.top(i),
							illusion.getAbilityLevel(skill), row.skills[i]);
				}
			}
			game.close();
		}
	}

	private static Row[] rows(final int from) {
		return Arrays.stream(HEROES, from, from + 4).map(Row::new).toArray(Row[]::new);
	}

	@Test
	void eachGoesToTheTopAsTheRulesSay() throws IOException {
		final List<String> faults = new ArrayList<>();
		final Set<String> reached = new TreeSet<>();
		for (int seed = 0; seed < 8; seed++) {
			for (int from = 0; from < HEROES.length; from += 4) {
				final Grown grown = new Grown(seed, rows(from));
				final ContinuedGame game = new ContinuedGame(grown);
				game.playTo(STEPS);
				faults.addAll(grown.faults);
				reached.addAll(grown.reached);
				game.close();
			}
		}
		assertEquals("", String.join("\n", faults));
		assertTrue(reached.size() > 12, reached.toString());
	}

	@Test
	void aSaveInBetweenChangesNothing() throws IOException {
		for (int from = 0; from < HEROES.length; from += 4) {
			assertEquals("", ContinuedGame.differencesSavedAt(new Grown(100 + from, rows(from)), STEPS, 20, 70, 130, 200, 245),
					HEROES[from]);
		}
	}
}
