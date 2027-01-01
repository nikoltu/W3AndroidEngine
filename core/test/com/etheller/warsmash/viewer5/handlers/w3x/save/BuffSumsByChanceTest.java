package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/**
 * Units of every kind among carriers of auras and casters of spells that come, go, die, rise, learn, forget and change
 * sides by chance. After every step each unit has the speed, armour, damage, attack speed and regeneration that the
 * buffs on it add up to, and whenever it was quiet for a while it is in the auras it should be in and in no other.
 */
class BuffSumsByChanceTest {
	private static final int ROUND = 200;
	private static final int BUSY = 70;
	private static final int LEVELS = 3;
	private static final float NEAR = 40;

	/** What a buff changes, by the data field: the stat and the key under which only the strongest counts. */
	private static final class Kind {
		final String id;
		final String code;
		final String buff;
		final String targets;
		final boolean aura;
		/** What an item gives to its bearer. */
		final boolean worn;
		final float[][] data;
		final String[] stats;

		Kind(final String id, final String code, final String buff, final String targets, final float[][] data, final String... stats) {
			this.id = id;
			this.code = code;
			this.buff = buff;
			this.targets = targets;
			this.aura = id.startsWith("X");
			this.worn = id.startsWith("I");
			this.data = data;
			this.stats = stats;
		}

		float area(final int level) {
			return 500 + (100 * level);
		}

		String described() {
			final StringBuilder text = new StringBuilder("[" + this.id + "]\ncode=" + this.code + "\nlevels=" + LEVELS + "\nMissilespeed=0\n");
			for (int level = 1; level <= LEVELS; level++) {
				text.append("Rng#=9000\nDur#=@\nHeroDur#=%\nCost#=0\nCool#=0\nCast#=0\n".replace("#", "" + level)
						.replace("@", "" + (2 + level)).replace("%", "" + level));
				text.append("Area" + level + "=" + (int) area(level) + "\nBuffID" + level + "=" + this.buff + "\ntargs" + level + "=" + this.targets + "\n");
				for (int i = 0; i < this.data.length; i++) {
					text.append("Data" + (char) ('A' + i) + level + "=" + value(i, level) + "\n");
				}
			}
			return text.toString();
		}

		float value(final int field, final int level) {
			final float[] values = this.data[field];
			return values.length == 1 ? values[0] : values[level - 1];
		}
	}

	private static float[] by(final float... values) {
		return values;
	}

	private static final String FRIENDS = "air,ground,friend,self,vuln,invu";
	private static final String ENEMIES = "air,ground,enemy,neutral,organic";
	private static final String ANY = "air,ground,enemy,friend,self,neutral";

	/** The stats are written field, sign, stat and key; the percentages of damage are of the attack's own. */
	private static List<Kind> kinds() {
		return Arrays.asList( //
				new Kind("XHad", "AHad", "BHad", FRIENDS, new float[][] { by(1.5f, 3, 4.5f), by(0) }, "A+DEF BHad"),
				new Kind("XIad", "AHad", "BHad", FRIENDS, new float[][] { by(2), by(0) }, "A+DEF BHad"),
				new Kind("XHap", "AHad", "BHap", FRIENDS, new float[][] { by(0.25f, 0.5f, 1), by(1) }, "A+DEFPCT BHap"),
				new Kind("XOae", "AOae", "BOae", FRIENDS, new float[][] { by(0.1f, 0.2f, 0.3f), by(0.05f, 0.1f, 0.15f) }, "A+MV BOae", "B+AS BOae"),
				new Kind("XUau", "AUau", "BUau", FRIENDS, new float[][] { by(0.1f, 0.2f, 0.3f), by(0.5f, 1, 1.5f), by(0) }, "A+MV BUau", "B+HP BUau"),
				new Kind("XEar", "AEar", "BEar", FRIENDS, new float[][] { by(0.1f, 0.2f, 0.3f), by(0), by(1), by(0) }, "A+RPCT BEar"),
				new Kind("XOac", "AOac", "BOac", FRIENDS, new float[][] { by(0.1f, 0.15f, 0.2f), by(1), by(1), by(0) }, "A+PCT BOac"),
				new Kind("Xakf", "Aakb", "Bakf", FRIENDS, new float[][] { by(3, 5, 7), by(1), by(1), by(1) }, "A+ATK Bakf"),
				new Kind("XHab", "AHab", "BHab", FRIENDS, new float[][] { by(0.75f, 1.5f, 2.25f), by(0) }, "A+MP BHab"),
				new Kind("Xasl", "Aasl", "Basl", ENEMIES, new float[][] { by(-0.1f, -0.3f, -0.6f), by(-0.1f, -0.2f, -0.3f) }, "A+MV Basl", "B+AS Basl"),
				new Kind("Ablo", "Ablo", "Bblo", ANY, new float[][] { by(0.4f, 0.5f, 0.6f), by(0.25f, 0.3f, 0.35f), by(0) }, "A+AS bloodlust", "B+MV bloodlust"),
				new Kind("Aslo", "Aslo", "Bslo", ANY, new float[][] { by(0.6f, 0.65f, 0.7f), by(0.25f, 0.3f, 0.35f), by(0) }, "A-MV slow", "B-AS slow"),
				new Kind("AHtc", "AHtc", "BHtc", ANY, new float[][] { by(1), by(0), by(0.5f, 0.55f, 0.75f), by(0.5f, 0.2f, 0.1f) }, "C-MV slow", "D-AS slow"),
				new Kind("Acri", "Acri", "Bcri", ANY, new float[][] { by(0.75f, 0.8f, 0.85f), by(0.1f, 0.2f, 0.5f), by(0.5f, 0.6f, 0.7f) }, "A-MV cripple", "B-AS cripple",
						"C-PCT cripple"),
				new Kind("Aroa", "Aroa", "Broa", ANY, new float[][] { by(0.25f, 0.35f, 0.45f), by(0, 1, 2), by(0, 2, 3), by(0, 1, 2) }, "A+PCT roar", "B+DEF roar",
						"C+HP roar", "D+MP roar"),
				new Kind("ANbr", "ANbr", "BNbr", ANY, new float[][] { by(10, 20, 30), by(0), by(0), by(0) }, "A+ATK roar"),
				new Kind("ANht", "ANht", "BNht", ANY, new float[][] { by(0.3f, 0.4f, 0.5f), by(0, 2, 3), by(0), by(0) }, "A-PCT howlofterror", "B-DEF howlofterror"),
				new Kind("Afae", "Afae", "Bfae", ANY, new float[][] { by(4, 5, 6) }, "A-DEF faerieFire"),
				new Kind("Auhf", "Auhf", "Buhf", ANY, new float[][] { by(0.75f, 1, 4), by(0) }, "A+AS unholyfrenzy"), //
				new Kind("IIas", "AIas", "", "", new float[][] { by(0.15f, 0.2f, 1) }, "A+AS IIas"),
				new Kind("IIms", "AIms", "", "", new float[][] { by(30, 50, 60) }, "A+FLAT IIms"),
				new Kind("IId1", "AIde", "", "", new float[][] { by(1, 2, 3) }, "A+DEF IId1"));
	}

	private static final String CARRIER = "x0c1";
	private static final String CASTER = "x0c2";
	private static final String[] TYPES = { "x001", "x002", "x003", "x004", "x005", "Xh01", "x0b1", "x001", "Xh01" };

	private static final class Field extends ContinuedGame.Story {
		private final int seed;
		private final boolean strictImages;
		private final List<Kind> kinds = kinds();
		private final List<String> faults = new ArrayList<>();
		private final Set<String> seen = new java.util.TreeSet<>();
		/** Where each unit stood when it became quiet; one that walked since is not asked for its auras. */
		private final Map<Integer, String> places = new TreeMap<>();
		private int inAuras;
		private int asked;

		private Field(final int seed) {
			this.seed = seed;
			this.strictImages = (seed % 2) == 1;
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String misc() {
			final int images = this.strictImages ? 0 : 1;
			return "IllusionsGetMoveSpeedBonus=" + images + "\nIllusionsGetDefenseBonus=" + images + "\nIllusionsCanRestoreLife=" + images
					+ "\nIllusionsCanRestoreMana=" + images + "\nMinUnitSpeed=150\nMaxUnitSpeed=400";
		}

		@Override
		String units() {
			final String unit = OldSaveWorld.FIGHTER.replace("acquire=600", "acquire=0").replace("type=mechanical", "type=") + "\nHP=6000\nmanaN=5000\nregenMana=0.5\n";
			final String idle = unit.replace("weapsOn=1", "weapsOn=0");
			return "[x001]\n" + unit + "[x002]\n" + unit + "rangeN1=500\nweapTp1=missile\nMissilespeed=600\ndice1=3\nsides1=6\n" //
					+ "[x003]\n" + unit + "type=mechanical\n[x004]\n" + unit + "abilList=Amim\n[x005]\n" + unit + "abilList=Arsk\nspd=390\n" //
					+ "[Xh01]\n" + unit + "STR=22\nAGI=13\nINT=17\nPrimary=STR\nPropernames=First\nnameCount=1\n" //
					+ "[x0b1]\n" + unit + "isbldg=1\ntargType=structure\nspd=0\n" //
					+ "[" + CARRIER + "]\n" + idle + "[" + CASTER + "]\n" + idle;
		}

		@Override
		String abilities() {
			final StringBuilder text = new StringBuilder("[Amim]\ncode=Amim\nlevels=1\n[Arsk]\ncode=Arsk\nlevels=1\nDataA1=1\nDataB1=1\nDataC1=1\n");
			this.kinds.forEach(kind -> text.append(kind.described()));
			return text.toString();
		}

		private List<CUnit> units(final ContinuedGame game, final boolean carriers) {
			final List<CUnit> units = new ArrayList<>();
			for (final CUnit unit : game.game.getUnits()) {
				if (!unit.getTypeId().toString().equals(CASTER) && (unit.getTypeId().toString().equals(CARRIER) == carriers)) {
					units.add(unit);
				}
			}
			return units;
		}

		private CAbility give(final ContinuedGame game, final CUnit unit, final Kind kind) {
			final CAbility ability = game.game.getAbilityData().createAbility(War3ID.fromString(kind.id), game.game.getHandleIdAllocator().createId());
			unit.add(game.game, ability);
			return ability;
		}

		@Override
		String script() {
			return "native SetUnitAbilityLevel takes unit u, integer id, integer level returns integer\nfunction main takes nothing returns nothing\nendfunction\n";
		}

		private static void level(final ContinuedGame game, final CUnit unit, final CAbility ability, final int level) {
			game.call("SetUnitAbilityLevel", unit, ability.getAlias().getValue(), level);
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			final Random random = new Random((this.seed * 100003L) + step);
			if (step == 1) {
				for (int i = 0; i < TYPES.length; i++) {
					game.place(TYPES[i], i % 2, 1200 + ((i % 3) * 400), 1200 + ((i / 3) * 400));
				}
				for (int i = 0; i < 6; i++) {
					game.place(CARRIER, i % 2, 1000 + ((i % 3) * 500), 1100 + ((i / 3) * 600));
				}
				for (int i = 0; i < 2; i++) {
					game.place(CASTER, i, 1500, 1500 + (i * 200));
				}
			}
			if (step == 2) {
				final List<CUnit> others = units(game, false);
				for (int i = 7; i < TYPES.length; i++) {
					others.get(i).makeIllusion(game.game, 1, 1, War3ID.fromString("BIil"));
				}
				for (final CUnit unit : game.game.getUnits()) {
					if (unit.getTypeId().toString().equals(CASTER)) {
						for (final Kind kind : this.kinds) {
							if (!kind.aura && !kind.worn) {
								give(game, unit, kind);
							}
						}
					}
				}
			}
			if (step > 4) {
				final int now = step % ROUND;
				if ((now > 0) && (now < BUSY)) {
					for (int i = random.nextInt(3); i > 0; i--) {
						happen(game, random);
					}
				}
				if (now == BUSY) {
					game.game.getUnits().forEach(unit -> this.places.put(unit.getHandleId(), place(unit)));
				}
				check(game, step, now == 0);
			}
		}

		private static String place(final CUnit unit) {
			return unit.getX() + " " + unit.getY();
		}

		private static <T> T one(final List<T> list, final Random random) {
			return list.isEmpty() ? null : list.get(random.nextInt(list.size()));
		}

		private void happen(final ContinuedGame game, final Random random) {
			final CUnit carrier = one(units(game, true), random);
			final CUnit unit = one(units(game, false), random);
			final CUnit any = random.nextBoolean() ? carrier : unit;
			final List<CAbility> auras = new ArrayList<>();
			for (final CAbility ability : carrier.getAbilities()) {
				if (kind(ability) != null) {
					auras.add(ability);
				}
			}
			switch (random.nextInt(18)) {
			case 0:
			case 1:
				final Kind more = this.kinds.get(random.nextInt(this.kinds.size()));
				if (more.aura && !carrier.isDead() && (carrier.getAbilityLevel(War3ID.fromString(more.id)) == 0)) {
					final CAbility given = give(game, carrier, more);
					level(game, carrier, given, 1 + random.nextInt(LEVELS));
				}
				break;
			case 2:
				if (auras.size() > 2) {
					carrier.remove(game.game, one(auras, random));
				}
				break;
			case 3:
				if (!auras.isEmpty()) {
					level(game, carrier, one(auras, random), 1 + random.nextInt(LEVELS));
				}
				break;
			case 4:
			case 5:
				if (!any.isBuilding() && !any.isDead()) {
					any.setPoint(700 + random.nextInt(1800), 700 + random.nextInt(1800), game.game.getWorldCollision(), game.game.getRegionManager());
				}
				break;
			case 6:
				if (any.isDead()) {
					any.resurrect(game.game);
				}
				else if ((random.nextInt(3) == 0) && !any.isBuilding() && !any.isIllusion()) {
					any.kill(game.game);
				}
				break;
			case 7:
				any.changeOwner(game.game, random.nextInt(2), true);
				break;
			case 8:
				any.setHidden(!any.isHidden());
				break;
			case 9:
				if (!unit.isDead() && !unit.isIllusion() && unit.getTypeId().toString().matches("x00[12]")) {
					unit.setTypeId(game.game, War3ID.fromString("x00" + (unit.getTypeId().toString().equals("x001") ? 2 : 1)), true);
				}
				break;
			case 10:
				final CBuff buff = one(LifeWorld.buffs(unit), random);
				if (buff != null) {
					unit.removeByScript(game.game, buff);
				}
				break;
			case 11:
				final Kind item = this.kinds.get(this.kinds.size() - 1 - random.nextInt(3));
				final CAbility worn = unit.getAbilityByRawcode(War3ID.fromString(item.id));
				if (unit.isDead() || unit.isIllusion()) {
					break;
				}
				if (worn == null) {
					final CAbility given = give(game, unit, item);
					level(game, unit, given, 1 + random.nextInt(LEVELS));
				}
				else {
					unit.remove(game.game, worn);
				}
				break;
			case 12:
				if (!carrier.isDead()) {
					if (carrier.isPaused()) {
						carrier.pauseByScript(false, game.game);
					}
					else {
						carrier.pauseByScript(true, game.game);
					}
				}
				break;
			case 13:
				// Neither a silence nor a stun of its carrier ends an aura.
				if (!carrier.isDead()) {
					final StateModBuff state = new StateModBuff(
							random.nextBoolean() ? StateModBuffType.DISABLE_SPELLS : StateModBuffType.STUN, 1);
					carrier.addStateModBuff(state);
					carrier.computeUnitState(game.game, state.getBuffType());
				}
				break;
			default:
				cast(game, random, unit);
				break;
			}
		}

		private void cast(final ContinuedGame game, final Random random, final CUnit target) {
			final List<CUnit> casters = new ArrayList<>();
			for (final CUnit unit : game.game.getUnits()) {
				if (unit.getTypeId().toString().equals(CASTER)) {
					casters.add(unit);
				}
			}
			final CUnit caster = one(casters, random);
			final List<CAbility> spells = new ArrayList<>();
			for (final CAbility ability : caster.getAbilities()) {
				if (kind(ability) != null) {
					spells.add(ability);
				}
			}
			final CAbility spell = one(spells, random);
			level(game, caster, spell, 1 + random.nextInt(LEVELS));
			if (!target.isDead()) {
				LifeWorld.cast(game.game, caster, spell, target);
			}
		}

		private Kind kind(final CAbility ability) {
			for (final Kind kind : this.kinds) {
				if (!(ability instanceof CBuff) && kind.id.equals(String.valueOf(ability.getAlias()))) {
					return kind;
				}
			}
			return null;
		}

		private void fault(final int step, final CUnit unit, final String what) {
			if (this.faults.size() < 6) {
				this.faults.add("seed " + this.seed + " step " + step + " " + unit.getTypeId() + (unit.isIllusion() ? " image " : " ") + unit.getHandleId() + " " + what
						+ " with " + LifeWorld.buffs(unit).stream().map(buff -> buff.getAlias() + " " + buff.getLevel()).reduce("", (a, b) -> a + "," + b));
			}
		}

		private void check(final ContinuedGame game, final int step, final boolean quiet) {
			for (final CUnit unit : units(game, false)) {
				if (unit.isDead()) {
					continue;
				}
				final Map<String, Map<String, Float>> stats = new TreeMap<>();
				final Map<String, Integer> levels = new TreeMap<>();
				for (final CUnit carrier : units(game, true)) {
					for (final CAbility ability : carrier.getAbilities()) {
						final Kind kind = kind(ability);
						if (kind == null) {
							continue;
						}
						final Set<?> group = (Set<?>) TestObjects.get(ability, "auraGroup");
						final boolean in = (group != null) && group.contains(unit);
						// A hidden unit stays in the auras it is in and comes into no other.
						if (quiet && !unit.isHidden()) {
							reach(step, unit, carrier, kind, ((CLevelingAbility) ability).getLevel(), in);
						}
						if (in) {
							this.inAuras++;
							levels.merge(kind.buff, ((CLevelingAbility) ability).getLevel(), Math::max);
							add(stats, unit, kind, ((CLevelingAbility) ability).getLevel());
						}
					}
				}
				final Map<String, Integer> shown = new TreeMap<>();
				for (final CBuff buff : LifeWorld.buffs(unit)) {
					final String alias = buff.getAlias().toString();
					if (buff.isAura()) {
						if (shown.put(alias, buff.getLevel()) != null) {
							fault(step, unit, "twice " + alias);
						}
						continue;
					}
					for (final Kind kind : this.kinds) {
						if (!kind.aura && kind.buff.equals(alias)) {
							this.seen.add(alias + buff.getLevel());
							final boolean shorter = unit.isHero() || unit.getTypeId().toString().equals("x005");
							near(step, unit, "time of " + alias, buff.getLevel() + (shorter ? 0 : 2), buff.getDurationMax());
							add(stats, unit, kind, buff.getLevel());
						}
					}
				}
				for (final CAbility ability : unit.getAbilities()) {
					final Kind kind = kind(ability);
					if ((kind != null) && kind.worn) {
						add(stats, unit, kind, ((CLevelingAbility) ability).getLevel());
					}
				}
				if (!levels.equals(shown)) {
					fault(step, unit, "shows the auras " + shown + " and not " + levels);
				}
				compare(step, unit, stats);
			}
		}

		private void reach(final int step, final CUnit unit, final CUnit carrier, final Kind kind, final int level, final boolean in) {
			final double apart = Math.hypot(unit.getX() - carrier.getX(), unit.getY() - carrier.getY());
			if ((Math.abs(apart - kind.area(level)) < NEAR) || !place(unit).equals(this.places.get(unit.getHandleId()))) {
				return;
			}
			final boolean friends = unit.getPlayerIndex() == carrier.getPlayerIndex();
			final boolean shoots = unit.getTypeId().toString().equals("x002");
			if (in && !shoots && kind.code.equals("AEar")) {
				// It shot when it came in; whether the change of its type takes it out is not known.
				return;
			}
			final boolean should = !carrier.isDead() && (apart < kind.area(level)) && !unit.isBuilding()
					&& (kind.targets.equals(FRIENDS) ? friends : !friends && !unit.getTypeId().toString().equals("x003"))
					&& (shoots || !kind.code.equals("AEar"));
			this.asked += should ? 1 : 0;
			if (should != in) {
				fault(step, unit, (carrier.isHidden() ? "hidden carrier " : "") + (carrier.isPaused() ? "paused " : "") + (unit.isHidden() ? "hidden unit " : "") + (should ? "misses " : "keeps ") + kind.id + " " + level + " of " + carrier.getHandleId() + " " + (int) apart + " away");
			}
		}

		private void add(final Map<String, Map<String, Float>> stats, final CUnit unit, final Kind kind, final int level) {
			for (final String stat : kind.stats) {
				final String[] words = stat.substring(2).split(" ");
				final float value = kind.value(stat.charAt(0) - 'A', level) * (stat.charAt(1) == '-' ? -1 : 1);
				if (this.strictImages && unit.isIllusion() && ((words[0].startsWith("DEF")) || kind.code.equals("AUau")
						|| (kind.aura && words[0].matches("HP|MP")))) {
					continue;
				}
				stats.computeIfAbsent(words[0], key -> new TreeMap<>()).merge(words[1], value, (a, b) -> Math.abs(a) > Math.abs(b) ? a : b);
			}
		}

		private static float sum(final Map<String, Map<String, Float>> stats, final String stat) {
			float sum = 0;
			for (final float value : stats.getOrDefault(stat, new TreeMap<>()).values()) {
				sum += value;
			}
			return sum;
		}

		private void compare(final int step, final CUnit unit, final Map<String, Map<String, Float>> stats) {
			final String type = unit.getTypeId().toString();
			final boolean hero = type.equals("Xh01");
			final float speed = type.equals("x005") ? 390 : 270;
			if (!unit.isBuilding()) {
				near(step, unit, "speed", Math.max(150, Math.min(400, (speed + sum(stats, "FLAT")) * (1 + sum(stats, "MV")))), unit.getSpeed());
			}
			final float armour = hero ? 0 + (0.3f * 13) : 2;
			near(step, unit, "armour", armour + sum(stats, "DEF") + (armour * sum(stats, "DEFPCT")), (Float) TestObjects.get(TestObjects.get(unit, "defenseState"), "currentDefense"));
			final Object numbers = TestObjects.get(unit, "stats");
			near(step, unit, "life again", 0.25f + (hero ? 22 * 0.05f : 0) + sum(stats, "HP"), (Float) TestObjects.get(numbers, "currentLifeRegenPerTick") * 20);
			near(step, unit, "mana again", 0.5f + (hero ? 17 * 0.05f : 0) + sum(stats, "MP"), (Float) TestObjects.get(numbers, "currentManaRegenPerTick") * 20);
			final CUnitAttack attack = unit.getUnitSpecificAttacks().get(0);
			final float pace = 1 + (hero ? 13 * 0.02f : 0) + sum(stats, "AS");
			near(step, unit, "attacks every", 1.4f / Math.max(0.2f, Math.min(5, pace)), attack.getCooldownTime());
			final boolean shoots = type.equals("x002");
			final int base = 11 + (hero ? 22 : 0);
			final int dice = shoots ? 3 : 1;
			final int sides = shoots ? 6 : 3;
			int more = (int) sum(stats, "ATK");
			for (final String kind : shoots ? new String[] { "PCT", "RPCT" } : new String[] { "PCT" }) {
				for (final float share : stats.getOrDefault(kind, new TreeMap<>()).values()) {
					final int bonus = (int) (base * share) + (int) Math.ceil(((dice * (1 + sides)) / 2) * share);
					more += bonus;
				}
			}
			near(step, unit, "damage", more, attack.getTotalTemporaryDamageBonus());
		}

		private void near(final int step, final CUnit unit, final String what, final float expected, final float found) {
			if (Math.abs(expected - found) > 0.01f) {
				fault(step, unit, what + " " + found + " and not " + expected);
			}
		}
	}

	@Test
	void everyUnitHasWhatItsBuffsAddUpTo() throws IOException {
		final List<String> faults = new ArrayList<>();
		final Set<String> seen = new java.util.TreeSet<>();
		int inAuras = 0;
		int asked = 0;
		for (int seed = 0; seed < 30; seed++) {
			final Field field = new Field(seed);
			final ContinuedGame game = new ContinuedGame(field);
			game.playTo((ROUND * 7) + 2);
			faults.addAll(field.faults);
			seen.addAll(field.seen);
			inAuras += field.inAuras;
			asked += field.asked;
			game.close();
		}
		assertEquals("", String.join("\n", faults));
		assertEquals(9 * LEVELS, seen.size(), seen.toString());
		assertTrue(inAuras > 100000, inAuras + " in auras");
		assertTrue(asked > 500, asked + " asked for");
	}

	@Test
	void aSaveInBetweenChangesNothing() throws IOException {
		for (int seed = 50; seed < 54; seed++) {
			assertEquals("", ContinuedGame.differencesSavedAt(new Field(seed), 700, 30, 65, 110, 260, 460));
		}
	}
}
