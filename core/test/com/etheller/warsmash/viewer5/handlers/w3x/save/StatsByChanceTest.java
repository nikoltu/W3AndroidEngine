package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.stream.IntStream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemLifeBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CIllusions;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.template.AbstractCAbilityAbilityBuilderAuraTemplate;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAreaTargetVisibility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.state.CUnitState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;

/**
 * Units of three players go through everything that changes them, chosen at random and all at once: upgrades up and down,
 * auras that come, go, rise and end, other types and owners, death and return, transports, buildings half built, the
 * time of day. Life and mana are in range all the time; when it is quiet again, the units in an aura are those it is for
 * and everything else is what a new unit has. -Dstats.seeds= plays more.
 */
class StatsByChanceTest {
	private static final String[] EFFECTS = { "ratd 1 1", "ratx 2 3", "ratr 50 25", "rats 0.25 0.1", "rarm 0 0", "rhpx 100 50",
			"rhpo 0.2 0.1", "rmnx 50 25", "rman 0.2 0.1", "rmnr 0.5 0.25", "rhpr 1 0.5", "rmvx 20 10", "rmov 0.1 0.05", "rart 1 0",
			"renw 3 0", "rlum 10 10", "rspp 0.1 0.1", "rauv 0 0", "rhpx -150 -50", "rmnx -50 -60" };
	private static final String[] AURAS = { "AHad", "AHab", "AOae", "AUau", "AUav", "AEah", "AOac", "Aoar", "Aarm" };
	private static final String[] DATA = { "1.5,0", "0.5,0", "0.1,0.1", "0.1,0.5,0", "0.2", "3,0", "0.1,1,1,0", "0.01,1", "0.02,1" };
	private static final String[] TYPES = { "x001", "x002", "Xh01", "x003", "x004" };
	private static final int UNITS = 14;
	private static final int CALM = 240;
	private static final int END = 560;
	/** An aura looks every three seconds who has left it. */
	private static final int LEAVING = 70;

	private static final class Told extends ContinuedGame.Story {
		private final int seed;
		private final boolean wild;

		Told(final int seed, final boolean wild) {
			this.seed = seed;
			this.wild = wild;
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			final StringBuilder upgrades = new StringBuilder("upgrades=");
			for (int i = 0; i < EFFECTS.length; i++) {
				upgrades.append(i > 0 ? "," : "").append(String.format("Rx%02d", i));
			}
			final String unit = "\n" + OldSaveWorld.FIGHTER + "\nacquire=0\nmanaN=200\nmana0=100\nregenMana=1\ndefUp=2\ncargoSize=1\n"
					+ "atkType2=pierce\nweapTp2=missile\ncool2=1\ndmgplus2=5\ndice2=1\nsides2=2\nrangeN2=300\ntargs2=air\n" + upgrades + "\n";
			return "[x001]" + unit + "abilList=Ahar\n[x002]" + unit
					+ "HP=900\nspd=300\ndef=5\ndefUp=3\nmanaN=300\nweapTp1=missile\nrangeN1=500\nregenType=night\nabilList=AHad,AOac\n[Xh01]"
					+ unit + "STR=22\nAGI=13\nINT=17\nPrimary=STR\nabilList=AUau,AHab\n[x003]" + unit
					+ "isbldg=1\ncollision=72\nmovetp=\nspd=0\npathTex=own4\nbldtm=5\ntargType=structure\nabilList=AOae\ngoldcost=0\n[x004]" + unit
					+ "HP=120\nmanaN=0\nmana0=0\nabilList=Aoar,AEah\n[x0z1]" + unit + "HP=5000\nabilList=Acar,Aloa,Adro\n[x005]" + unit
					+ "HP=5000\nBuilds=x003\n";
		}

		@Override
		String upgrades() {
			final StringBuilder text = new StringBuilder();
			for (int i = 0; i < EFFECTS.length; i++) {
				final String[] parts = EFFECTS[i].split(" ");
				text.append(String.format("[Rx%02d]\nclass=melee\nmaxlevel=2\nrace=human\neffect1=%s\nbase1=%s\nmod1=%s\n", i, parts[0],
						parts[1], parts[2]));
			}
			return text.toString();
		}

		@Override
		String abilities() {
			final StringBuilder text = new StringBuilder("[Acar]\ncode=Acar\nlevels=1\nDataA1=8\nDur1=0.1\nRng1=150\n"
					+ "targs1=ground,friend,player\n[Aloa]\ncode=Aloa\nlevels=1\nRng1=900\ntargs1=ground,friend,player\n[Adro]\ncode=Adro\nlevels=1\n"
					+ "Rng1=900\n[Ahar]\ncode=Ahar\nlevels=1\nDataA1=1\nDataB1=10\nDataC1=10\nCool1=1\nRng1=116\n"
					+ "targs1=ground,structure,tree,neutral\n[BIil]\ncode=BIil\n[AIml]\ncode=AIml\nlevels=1\nDataA1=100\n[AImm]\ncode=AImm\n"
					+ "levels=1\nDataA1=100\n[Apiv]\ncode=Apiv\nlevels=1\nDur1=1\n");
			for (int i = 0; i < AURAS.length; i++) {
				text.append("[" + AURAS[i] + "]\ncode=" + AURAS[i] + "\nlevels=3\n");
				final String[] data = DATA[i].split(",");
				for (int level = 1; level <= 3; level++) {
					text.append("Area" + level + "=" + (400 + (200 * level)) + "\nBuffID" + level + "=B" + AURAS[i].substring(1) + "\ntargs"
							+ level + "=air,ground,structure,friend,self,vuln,invu\n");
					for (int field = 0; field < data.length; field++) {
						final float value = Float.parseFloat(data[field]);
						final boolean flag = (field > 0) && !data[field].contains(".");
						text.append("Data" + (char) ('A' + field) + level + "=" + (flag ? (int) value : value * level) + "\n");
					}
				}
			}
			return text.toString();
		}

		@Override
		String script() {
			return String.join("\n", "native UnitAddAbility takes unit u, integer id returns boolean",
					"native UnitRemoveAbility takes unit u, integer id returns boolean",
					"native SetUnitAbilityLevel takes unit u, integer id, integer level returns integer",
					"native BlzUnitDisableAbility takes unit u, integer id, boolean off, boolean hide returns nothing",
					"native IssueBuildOrderById takes unit u, integer id, real x, real y returns boolean",
					"native BlzSetUnitMaxHP takes unit u, integer n returns nothing",
					"native BlzSetUnitMaxMana takes unit u, integer n returns nothing",
					"native SetPlayerHandicap takes player p, real v returns nothing",
					"function main takes nothing returns nothing", "call HearAllUnits()", "endfunction", "");
		}

		CUnit unit(final ContinuedGame game, final int slot) {
			for (final CUnit unit : game.game.getUnitsIncludingNew()) {
				if ((unit.getTriggerEditorCustomValue() == (slot + 1)) && !unit.isIllusion()) {
					return unit;
				}
			}
			return null;
		}

		private static void place(final ContinuedGame game, final int slot, final String type, final int player, final float x, final float y) {
			game.place(type, player, x, y).setTriggerEditorCustomValue(slot + 1);
		}

		private static float place(final Random chance) {
			return 700 + chance.nextInt(1800);
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			final Random chance = new Random((this.seed * 100003L) + step);
			chance.nextInt();
			if (step == 1) {
				for (int player = 0; player < 3; player++) {
					game.game.getPlayer(player).setGold(100000);
					game.game.getPlayer(player).setLumber(100000);
				}
				for (int i = 0; i < UNITS; i++) {
					place(game, i, i == (UNITS - 1) ? "x0z1" : i == (UNITS - 2) ? "x005" : TYPES[i % TYPES.length],
							i % 3, place(chance), place(chance));
				}
			}
			if (step == CALM) {
				for (int i = 0; i < UNITS; i++) {
					final CUnit unit = unit(game, i);
					if (unit != null) {
						while (unit.getFirstAbilityOfType(CAbilityItemLifeBonus.class) != null) {
							game.call("UnitRemoveAbility", unit, id("AIml"));
						}
						game.call("UnitRemoveAbility", unit, id("AImm"));
					}
				}
			}
			if ((step < 3) || (step >= CALM)) {
				return;
			}
			for (int i = 0; i < 2; i++) {
				act(chance, step, game);
			}
		}

		private static int id(final String name) {
			return War3ID.fromString(name).getValue();
		}

		private void act(final Random chance, final int step, final ContinuedGame game) {
			final int slot = chance.nextInt(UNITS);
			final CUnit unit = unit(game, slot);
			final int player = chance.nextInt(3);
			final float x = place(chance);
			final float y = place(chance);
			final boolean yes = chance.nextBoolean();
			final int what = chance.nextInt(this.wild ? 34 : 29);
			final String aura = AURAS[chance.nextInt(AURAS.length)];
			final int level = chance.nextInt(3);
			if (what < 6) {
				game.game.getPlayer(player).setTechResearchedByScript(game.game,
						War3ID.fromString(String.format("Rx%02d", chance.nextInt(EFFECTS.length))), level);
				return;
			}
			if (what == 6) {
				final CAllianceType type = CAllianceType.VALUES[0];
				game.game.getPlayer(player).setAlliance((player + 1) % 3, type, yes);
				return;
			}
			if (what == 7) {
				game.game.setGameTimeOfDay(chance.nextInt(24));
				return;
			}
			if (unit == null) {
				place(game, slot, TYPES[chance.nextInt(TYPES.length)], player, x, y);
				return;
			}
			if (unit.isDead()) {
				if (!unit.isHero() && !unit.isBuilding() && !unit.isIllusion() && yes) {
					unit.resurrect(game.game);
				}
				else {
					game.game.removeUnit(unit);
				}
				return;
			}
			final CUnit transport = unit(game, UNITS - 1);
			switch (what) {
			case 8:
				unit.kill(game.game);
				break;
			case 9:
				game.game.removeUnit(unit);
				break;
			case 10:
			case 11:
				if (!unit.isBuilding() && !unit.isHidden()) {
					unit.setPointAndCheckUnstuck(x, y, game.game);
				}
				break;
			case 12:
				unit.changeOwner(game.game, player, yes);
				break;
			case 13:
				if (!unit.isBuilding() && !unit.isHero() && (slot < (UNITS - 2))) {
					unit.setTypeId(game.game, War3ID.fromString(TYPES[new int[] { 0, 1, 4 }[level]]), yes);
				}
				break;
			case 14:
			case 15:
				game.call("UnitAddAbility", unit, id(aura));
				break;
			case 16:
				game.call("UnitRemoveAbility", unit, id(aura));
				break;
			case 17:
			case 18:
				game.call("SetUnitAbilityLevel", unit, id(aura), level + 1);
				break;
			case 19:
				game.call("BlzUnitDisableAbility", unit, id(aura), yes, yes);
				break;
			case 20:
				game.call(yes ? "UnitAddAbility" : "UnitRemoveAbility", unit, id("AIml"));
				break;
			case 21:
				game.call(yes ? "UnitAddAbility" : "UnitRemoveAbility", unit, id("AImm"));
				break;
			case 22:
				game.call(yes ? "UnitAddAbility" : "UnitRemoveAbility", unit, id("Apiv"));
				break;
			case 23:
				if (!unit.isBuilding()) {
					CIllusions.create(game.game, unit, player, x, y, 270, 1, 1, 6, War3ID.fromString("BIil"));
				}
				break;
			case 24:
				unit.setPaused(yes, game.game);
				break;
			case 25:
				if ((transport != null) && !transport.isDead() && !unit.isHidden()) {
					game.game.getUnit(transport.getHandleId()).order(game.game, OrderIds.load, unit);
				}
				break;
			case 26:
				if ((transport != null) && !transport.isDead() && (transport.getCargoData() != null) && (transport.getCargoData().getCargoCount() > 0)) {
					transport.getCargoData().dropUnitByIndex(game.game, transport, 0);
				}
				break;
			case 27:
				final CUnit worker = unit(game, UNITS - 2);
				if ((worker != null) && !worker.isDead()) {
					game.call("IssueBuildOrderById", worker, id("x003"), x, y);
				}
				break;
			case 28:
				unit.setUnitState(game.game, yes ? CUnitState.LIFE : CUnitState.MANA, (float) (chance.nextInt(400) + 1));
				break;
			case 29:
				game.call("BlzSetUnitMaxHP", unit, chance.nextInt(700) - 100);
				break;
			case 30:
				game.call("BlzSetUnitMaxMana", unit, chance.nextInt(400) - 100);
				break;
			case 31:
				game.call("SetPlayerHandicap", game.game.getPlayer(player), chance.nextInt(5) * 0.25f);
				break;
			case 32:
				unit.setUnitState(game.game, yes ? CUnitState.LIFE : CUnitState.MANA, (float) (chance.nextInt(4000) - 1000));
				break;
			default:
				unit.setUnitState(game.game, yes ? CUnitState.LIFE : CUnitState.MANA, (float) (chance.nextInt(700) - 100));
				break;
			}
		}
	}

	private static void inRange(final ContinuedGame game, final int step, final List<String> wrong) {
		for (final CUnit unit : game.game.getUnitsIncludingNew()) {
			final float life = unit.getLife();
			final float mana = unit.getMana();
			if (!(mana >= 0) || !(mana <= Math.max(0, unit.getMaximumMana())) || (unit.getMaximumMana() < 0) || Float.isNaN(life)
					|| (!unit.isDead() && ((life > unit.getMaximumLife()) || (life <= 0)))) {
				wrong.add(step + ": " + unit.getTypeId() + " " + unit.getHandleId() + " life " + life + "/" + unit.getMaximumLife() + " mana " + mana
						+ "/" + unit.getMaximumMana() + " dead " + unit.isDead());
			}
			if (unit.isDead() && !unit.hasEverDied() && !unit.isMadeWithoutLife()) {
				wrong.add(step + ": " + unit.getTypeId() + " " + unit.getHandleId() + " has no life and did not die");
			}
		}
	}

	@SuppressWarnings("unchecked")
	private static void auras(final ContinuedGame game, final Map<Integer, Float> atRest, final List<String> wrong) {
		for (final CUnit carrier : game.game.getUnits()) {
			for (final CAbility ability : carrier.getAbilities()) {
				if (!(ability instanceof AbstractCAbilityAbilityBuilderAuraTemplate)) {
					continue;
				}
				final Collection<CUnit> group = (Collection<CUnit>) TestObjects.get(ability, "auraGroup");
				final boolean works = !carrier.isDead() && !ability.isDisabled() && carrier.bestowsAuras(game.game);
				final float range = 400 + (200 * ((CLevelingAbility) ability).getLevel());
				for (final CUnit unit : game.game.getUnits()) {
					boolean expected = works && carrier.canReach(unit, range)
							&& unit.canBeAreaTargetedBy(game.game, carrier, CAreaTargetVisibility.ANY,
									(EnumSet<CTargetType>) TestObjects
											.get(ability, "targetsAllowed"));
					if (!Float.valueOf(unit.getX() + unit.getY()).equals(atRest.get(unit.getHandleId()))
							|| !Float.valueOf(carrier.getX() + carrier.getY()).equals(atRest.get(carrier.getHandleId()))) {
						continue;
					}
					final boolean found = (group != null) && group.contains(unit);
					final String code = ability.getAlias().toString();
					if (code.equals("Aoar") || code.equals("Aarm") || code.equals("AHab") || code.equals("AUav")) {
						// these leave some out; none they do not reach is in them
						expected &= found;
					}
					if (expected != found) {
						wrong.add(code + " of " + describe(carrier) + (ability.isDisabled() ? " off" : "") + (found ? " has " : " lacks ")
								+ describe(unit));
					}
				}
			}
		}
	}

	private static String describe(final CUnit unit) {
		return unit.getTypeId() + " " + unit.getHandleId() + " of " + unit.getPlayerIndex() + (unit.isHidden() ? " hidden" : "")
				+ (unit.isPaused() ? " paused" : "") + (unit.isIllusion() ? " illusion" : "") + (unit.isDead() ? " dead" : "")
				+ (unit.isConstructing() ? " half built" : "");
	}

	private static TreeMap<String, String> base(final CUnit unit) {
		final TreeMap<String, String> base = new TreeMap<>();
		for (int i = 0; i < unit.getUnitSpecificAttacks().size(); i++) {
			final CUnitAttack attack = unit.getUnitSpecificAttacks().get(i);
			base.put("attack " + i, attack.getDamageBase() + " " + attack.getDamageDice() + " " + attack.getRange());
		}
		base.put("attacks", String.valueOf(unit.getCurrentAttacks().size()));
		base.put("armor", unit.getPermanentDefenseBonus() + " " + unit.getDefenseTypeIndex());
		base.put("speed", String.valueOf(Math.round(10 * unit.getBaseSpeed())));
		base.put("regeneration", Math.round(100 * unit.getLifeRegenBonus()) + " " + Math.round(100 * unit.getManaRegenBonus()));
		base.put("maximum", unit.getMaximumLife() + " " + unit.getMaximumMana());
		final CAbilityHarvest harvest = unit.getFirstAbilityOfType(CAbilityHarvest.class);
		if (harvest != null) {
			base.put("harvest", harvest.getLumberCapacity() + " ");
		}
		return base;
	}

	private static void derived(final CUnit unit, final List<String> wrong) {
		final String before = numbers(unit);
		for (final NonStackingStatBuffType type : NonStackingStatBuffType.values()) {
			if (!type.isHeroStat()) {
				unit.computeDerivedFields(type);
			}
		}
		final String after = numbers(unit);
		if (!before.equals(after)) {
			wrong.add(describe(unit) + " has " + before + " in place of " + after);
		}
	}

	private static String numbers(final CUnit unit) {
		final StringBuilder text = new StringBuilder();
		text.append("speed ").append(unit.getSpeed()).append(" armor ").append(unit.getDefense()).append(" life ").append(unit.getMaximumLife())
				.append(" mana ").append(unit.getMaximumMana());
		final Object stats = TestObjects.get(unit, "stats");
		text.append(" regeneration ").append(TestObjects.get(stats, "currentLifeRegenPerTick")).append(' ')
				.append(TestObjects.get(stats, "currentManaRegenPerTick")).append(' ').append(TestObjects.get(stats, "baseLifeRegenPerTick"));
		for (final CUnitAttack attack : unit.getUnitSpecificAttacks()) {
			text.append(" attack ").append(attack.getMinDamageDisplay()).append('-').append(attack.getMaxDamageDisplay()).append(' ')
					.append(attack.getTemporaryDamageBonus()).append(' ').append(TestObjects.get(attack, "attackSpeedModifier"));
		}
		return text.toString();
	}

	static IntStream seeds() {
		return IntStream.range(Integer.getInteger("stats.first", 0), Integer.getInteger("stats.first", 0) + Integer.getInteger("stats.seeds", 12));
	}

	@ParameterizedTest
	@MethodSource("seeds")
	void whatAUnitHasFollowsFromWhatItIsAndWhoStandsNear(final int seed) throws IOException {
		final Told told = new Told(seed, false);
		final ContinuedGame game = new ContinuedGame(told);
		final List<String> wrong = new ArrayList<>();
		final Map<Integer, Float> atRest = new HashMap<>();
		for (int step = 1; step <= END; step++) {
			game.playTo(step);
			if (step == (END - LEAVING)) {
				game.game.getUnits().forEach(unit -> atRest.put(unit.getHandleId(), unit.getX() + unit.getY()));
			}
			inRange(game, step, wrong);
		}
		auras(game, atRest, wrong);
		for (final CUnit unit : new ArrayList<>(game.game.getUnits())) {
			if (unit.isDead()) {
				continue;
			}
			derived(unit, wrong);
			if (unit.isIllusion() || unit.isConstructing()) {
				continue;
			}
			final CUnit fresh = game.place(unit.getTypeId().toString(), unit.getPlayerIndex(), 3600, 3600);
			final TreeMap<String, String> usual = base(fresh);
			final TreeMap<String, String> found = base(unit);
			game.game.removeUnit(fresh);
			usual.forEach((name, value) -> {
				if (!value.equals(found.get(name)) && !(unit.isHero() && name.equals("maximum"))) {
					wrong.add(describe(unit) + ": " + name + " " + found.get(name) + " in place of " + value);
				}
			});
		}
		game.close();
		assertEquals("", String.join("\n", wrong.subList(0, Math.min(25, wrong.size()))));
	}

	@ParameterizedTest
	@MethodSource("seeds")
	void lifeAndManaStayInRangeWhateverAScriptSets(final int seed) throws IOException {
		final Told told = new Told(seed, true);
		final ContinuedGame game = new ContinuedGame(told);
		final List<String> wrong = new ArrayList<>();
		for (int step = 1; step <= CALM; step++) {
			game.playTo(step);
			inRange(game, step, wrong);
		}
		game.close();
		assertEquals("", String.join("\n", wrong.subList(0, Math.min(25, wrong.size()))));
	}

	@ParameterizedTest
	@MethodSource("seeds")
	void theSameAfterASave(final int seed) throws IOException {
		assertEquals("", ContinuedGame.differencesSavedAt(new Told(seed, true), 300, 31 + (seed % 9), 97 + (seed % 11), 190 + (seed % 13)));
	}
}
