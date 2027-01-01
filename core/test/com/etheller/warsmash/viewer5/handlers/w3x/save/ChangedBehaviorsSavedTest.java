package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.AbstractCAbilityBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellItems;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilitySpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.CAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;

/**
 * What units do, saved 1, 5 and 20 steps after it began: the loaded game has the checksum of the one that was not left
 * after each of the next 200 steps, and its scripts hear the same.
 */
class ChangedBehaviorsSavedTest {
	private static final int START = 40;
	private static final int[] SAVES = { START + 1, START + 5, START + 20 };
	private static final int END = START + 20 + 200;

	private static String differences(final ContinuedGame.Story story) throws IOException {
		return ContinuedGame.differencesSavedAt(story, END, SAVES);
	}

	/** Each spell with a caster, an enemy, a friend and a corpse of its own, at the first of them it can be cast at. */
	private static final class Spells extends ContinuedGame.Story {
		private static final int IN_A_ROW = 4;
		private final List<String> ids;
		private final boolean friendFirst;
		private final List<String> cast = new ArrayList<>();

		private Spells(final List<String> ids, final boolean friendFirst) {
			this.ids = ids;
			this.friendFirst = friendFirst;
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			final String common = "\n" + OldSaveWorld.FIGHTER.replace("type=mechanical\n", "")
					+ "\nacquire=0\nHP=9000\nmanaN=2000\nmana0=2000\ncargoSize=1\n";
			final StringBuilder text = new StringBuilder("[x001]\n" + OldSaveWorld.FIGHTER + "\nHP=9000\n");
			for (int i = 0; i < this.ids.size(); i++) {
				text.append("[xc0" + (char) ('a' + i) + "]" + common + "abilList=" + this.ids.get(i) + '\n');
				text.append("[xt0" + (char) ('a' + i) + "]" + common + "weapsOn=0\n");
			}
			return text.toString();
		}

		@Override
		String abilities() {
			final StringBuilder text = new StringBuilder();
			for (final String id : this.ids) {
				text.append("[" + id + "]\ncode=" + id + "\nlevels=1\nRng1=900\nDur1=3\nHeroDur1=3\nArea1=300\nCost1=5\n"
						+ "Cool1=2\nUnitID1=x001\nMissilespeed=300\nMissileHoming=1\nLightningEffect=CLPB\nBuffID1=B"
						+ id.substring(1) + ",C" + id.substring(1) + "\nEfctID1=X" + id.substring(1)
						+ "\ntargs1=ground,air,structure,enemies,friend,self,neutral,organic,mechanical\n");
				for (final char data : "ABCDEFGHI".toCharArray()) {
					text.append("Data" + data + "1=2\n");
				}
			}
			return text.toString();
		}

		private static CUnit of(final ContinuedGame game, final String type, final int player) {
			for (final CUnit unit : game.game.getUnitsIncludingNew()) {
				if (unit.getTypeId().toString().equals(type) && (unit.getPlayerIndex() == player)) {
					return unit;
				}
			}
			return null;
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			for (int i = 0; i < this.ids.size(); i++) {
				final char mark = (char) ('a' + i);
				final float x = 500 + ((i % IN_A_ROW) * 900);
				final float y = 500 + ((i / IN_A_ROW) * 900);
				if (step == 1) {
					game.place("xc0" + mark, 0, x, y);
					// Hurt, for the spells that heal.
					game.place("xt0" + mark, 0, x + 150, y + 150).setLife(game.game, 5000);
					game.place("xt0" + mark, 1, x + 250, y).setLife(game.game, 5000);
				}
				else if (step == START) {
					cast(game, this.ids.get(i), of(game, "xc0" + mark, 0), of(game, "xt0" + mark, 0), of(game, "xt0" + mark, 1));
				}
			}
		}

		private void cast(final ContinuedGame game, final String id, final CUnit caster, final CUnit friend,
				final CUnit enemy) {
			final CAbility ability = caster == null ? null : caster.getAbilityByRawcode(War3ID.fromString(id));
			if (!(ability instanceof CAbilitySpellBase)) {
				return;
			}
			final int order = ((CAbilitySpellBase) ability).getBaseOrderId();
			final BooleanAbilityActivationReceiver usable = new BooleanAbilityActivationReceiver();
			ability.checkCanUse(game.game, caster, 0, order, false, usable);
			if (!usable.isOk()) {
				return;
			}
			for (final CUnit target : this.friendFirst ? new CUnit[] { friend, enemy } : new CUnit[] { enemy, friend }) {
				final BooleanAbilityTargetCheckReceiver<CWidget> atUnit = new BooleanAbilityTargetCheckReceiver<>();
				ability.checkCanTarget(game.game, caster, 0, order, false, target, atUnit);
				if (atUnit.isTargetable()) {
					this.cast.add(id);
					game.order(caster, id, order, target.getHandleId(), false);
					return;
				}
			}
			final BooleanAbilityTargetCheckReceiver<AbilityPointTarget> atPoint = new BooleanAbilityTargetCheckReceiver<>();
			ability.checkCanTarget(game.game, caster, 0, order, false, new AbilityPointTarget(enemy.getX(), enemy.getY()),
					atPoint);
			if (atPoint.isTargetable()) {
				this.cast.add(id);
				game.order(caster, id, order, enemy.getX(), enemy.getY(), false);
				return;
			}
			final BooleanAbilityTargetCheckReceiver<Void> atNothing = new BooleanAbilityTargetCheckReceiver<>();
			ability.checkCanTargetNoTarget(game.game, caster, 0, order, false, atNothing);
			if (atNothing.isTargetable()) {
				this.cast.add(id);
				game.order(caster, id, order, false);
			}
		}
	}

	@SuppressWarnings("unchecked")
	private static List<String> spellsWrittenInCode() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Spells(List.of(), false));
		final List<String> ids = new ArrayList<>();
		((Map<War3ID, CAbilityTypeDefinition>) TestObjects.get(game.game.getAbilityData(), "codeToAbilityTypeDefinition"))
				.forEach((id, definition) -> {
					if (definition instanceof CAbilityTypeDefinitionSpellBase) {
						ids.add(id.asStringValue());
					}
				});
		game.close();
		Collections.sort(ids);
		return ids;
	}

	@Test
	void spellsGoOnTheSame() throws IOException {
		final List<String> ids = spellsWrittenInCode();
		final List<String> cast = new ArrayList<>();
		final StringBuilder wrong = new StringBuilder();
		for (int first = 0; first < ids.size(); first += 16) {
			final List<String> part = ids.subList(first, Math.min(first + 16, ids.size()));
			for (final boolean friendFirst : new boolean[] { false, true }) {
				final Spells spells = new Spells(part, friendFirst);
				if (!differences(spells).isEmpty()) {
					for (final String id : part) {
						final String alone = differences(new Spells(List.of(id), friendFirst));
						if (!alone.isEmpty()) {
							wrong.append(id).append(friendFirst ? " on a friend: " : ": ").append(alone);
						}
					}
					if (wrong.length() == 0) {
						wrong.append(part).append(" only together\n");
					}
				}
				cast.addAll(spells.cast);
			}
		}
		assertEquals("", wrong.toString());
		assertTrue(cast.stream().distinct().count() > 100, "cast: " + cast);
	}

	/** The things and places all scenes share; what happens is told by the scene. */
	private static final class Scene extends ContinuedGame.Story {
		private final String name;
		private final Consumer<ContinuedGame> placed;
		private final Consumer<ContinuedGame> start;
		/** What has to be under way at one of the saves at least. */
		private final Predicate<ContinuedGame> underWay;
		private int laterStep = -1;
		private Consumer<ContinuedGame> later;
		private boolean savedByRelease;

		private Scene(final String name, final Consumer<ContinuedGame> placed, final Consumer<ContinuedGame> start,
				final Predicate<ContinuedGame> underWay) {
			this.name = name;
			this.placed = placed;
			this.start = start;
			this.underWay = underWay;
		}

		private Scene then(final int after, final Consumer<ContinuedGame> what) {
			this.laterStep = START + after;
			this.later = what;
			return this;
		}

		@Override
		boolean isSavedByRelease() {
			return this.savedByRelease;
		}

		@Override
		public String toString() {
			return this.name;
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			final String fighter = "\n" + OldSaveWorld.FIGHTER + "\nacquire=0\nHP=3000\n";
			final String building = "\nisbldg=1\ndefType=fort\ncollision=72\nsight=900\nnsight=600\ntargType=structure\n"
					+ "type=mechanical\npathTex=own4\ndeath=2\npreventPlace=unbuildable\nHP=1500\ngoldcost=100\nbldtm=4\nrace=";
			final StringBuilder text = new StringBuilder("[Xh01]" + fighter + "STR=22\nAGI=13\nINT=17\nPrimary=STR\nmanaN=300\n"
					+ "mana0=300\nPropernames=First\nnameCount=1\nfused=5\ngoldcost=100\nbldtm=4\nabilList=AInv,AEsf\n");
			for (final String race : RACES) {
				text.append("[xw").append(race, 0, 2).append("]").append(fighter.replace("race=human", "race=" + race))
						.append("type=peon\nBuilds=xb").append(race, 0, 2).append("\n[xb").append(race, 0, 2).append("]")
						.append(building).append(race).append("\n");
			}
			return text.append("[x0b1]" + building + "human\nreptm=20\ngoldRep=50\nResearches=Rx01\nUpgrade=x0b3\nRevive=1\nTrains=xfoe\nfmade=50\n")
					.append("[x0b3]" + building + "human\nHP=2000\nfmade=50\n")
					.append("[x0s1]" + building + "human\nabilList=Aneu,Asid\nSellitems=xgds\n")
					.append("[xsge]" + fighter + "rangeN1=1000\nminRange=300\nweapTp1=artillery\natkType1=siege\n"
							+ "Missilespeed=400\nMissilearc=0.3\nMissileHoming=0\nFarea1=60\nHarea1=150\nQarea1=250\nHfact1=0.5\n"
							+ "Qfact1=0.25\nsplashTargs1=ground,structure,enemy\n")
					.append("[xsem]" + fighter + "rangeN1=800\nweapTp1=msplash\nMissilespeed=250\nMissileHoming=1\nFarea1=60\n"
							+ "Harea1=150\nQarea1=250\nHfact1=0.5\nQfact1=0.25\nsplashTargs1=ground,enemy\n")
					.append("[xarc]" + fighter + "rangeN1=800\nweapTp1=missile\nMissilespeed=250\nMissileHoming=1\n")
					.append("[xfoe]" + fighter + "goldcost=10\nbldtm=3\nfused=1\n[xunw]" + fighter + "weapsOn=0\n")
					.append("[xslo]" + fighter + "manaN=300\nmana0=300\nabilList=Aslo\nauto=Aslo\n")
					.append("[xnor]" + fighter + "manaN=300\nmana0=300\nabilList=Abrf\n[xfrm]" + fighter
							+ "manaN=300\nmana0=300\nspd=350\nabilList=Abrf\n")
					.append("[xna2]" + fighter + "manaN=300\nmana0=300\nabilList=Abr2,Aslo\nauto=Aslo\n[xfa2]" + fighter
							+ "manaN=300\nmana0=300\nspd=350\nabilList=Abr2,Aslo\nauto=Aslo\n")
					.append("[xrep]" + fighter + "type=peon\nabilList=Ahrp\n[xnet]" + fighter
							+ "manaN=300\nmana0=300\nabilList=Aens\n[xddk]" + fighter + "manaN=300\nmana0=300\nabilList=AUdd\n")
					.append("[xfly]" + fighter.replace("movetp=foot", "movetp=fly") + "moveHeight=300\nmoveFloor=60\ntargType=air\n")
					.append("[xcor]" + fighter + "manaN=300\nmana0=300\nabilList=Aetf\n[xeth]" + fighter
							+ "manaN=300\nmana0=300\nspd=350\nabilList=Aetf\n[xwrd]" + fighter + "weapsOn=0\n")
					.toString();
		}

		@Override
		String items() {
			final StringBuilder text = new StringBuilder();
			for (final String[] item : new String[][] { { "xpot", "AIhe" }, { "xwai", "AIre" }, { "xaim", "ANfd" } }) {
				text.append("[" + item[0] + "]\nHP=75\nLevel=1\nusable=1\nuses=2\nperishable=1\nclass=Charged\nabilList=" + item[1]
						+ "\n");
			}
			for (final String[] rune : new String[][] { { "xrwd", "Aeye" }, { "xrsp", "Aspl" }, { "xrro", "AIrv" } }) {
				text.append("[" + rune[0] + "]\nHP=75\nLevel=1\nusable=1\npowerup=1\nclass=PowerUp\nabilList=" + rune[1] + "\n");
			}
			return text.append("[xgds]\nHP=75\ndroppable=1\nsellable=1\nclass=Permanent\nLevel=1\ngoldcost=100\nstockStart=0\n"
					+ "stockRegen=60\nstockMax=3\nstockInitial=3\n").toString();
		}

		@Override
		String abilities() {
			final String spell = "\nlevels=1\nRng1=900\nDur1=4\nHeroDur1=4\nArea1=600\ntargs1=ground,friend,self,enemies\n";
			return "[AInv]\ncode=AInv\nlevels=1\nDataA1=6\nDataB1=1\nDataC1=1\nDataD1=1\nDataE1=1\n" //
					+ "[AIhe]\ncode=AIhe\nlevels=1\nDataA1=150\nCool1=2\n" //
					+ "[AIre]\ncode=AIre" + spell + "DataA1=50\nDataB1=50\nCast1=1\n" //
					+ "[ANfd]\ncode=ANfd" + spell + "DataC1=20\nCast1=1\n" //
					+ "[Aeye]\ncode=Aeye" + spell + "UnitID1=xwrd\nBuffID1=Beye\n" //
					+ "[Aspl]\ncode=Aspl" + spell + "DataA1=0.5\nDataB1=4\nBuffID1=Bspl\n" //
					+ "[AIrv]\ncode=AIrv" + spell //
					+ "[AEsf]\ncode=AEsf" + spell + "DataA1=10\nDataB1=1\nBuffID1=AEsd,AEsf\n" //
					+ "[Aslo]\ncode=Aslo" + spell + "DataA1=0.5\nDataB1=0.25\nCost1=5\nCool1=1\nBuffID1=Bslo\n" //
					+ "[Aneu]\ncode=Aneu\nlevels=1\nDataA1=600\nDataB1=1\nDataC1=1\nDataD1=0\n" //
					+ "[Abrf]\ncode=Abrf\nlevels=1\nDataA1=xnor\nUnitID1=xfrm\nDataB1=0\nDataC1=0.3\nDataD1=0.2\nCast1=0.1\nDur1=1.5\n"
					+ "[Abr2]\ncode=Abrf\nlevels=1\nDataA1=xna2\nUnitID1=xfa2\nDataB1=0\nDataC1=0.3\nDataD1=0.2\nCast1=0.1\nDur1=1.5\n"
					+ "[Ahrp]\ncode=Arep\nlevels=1\nDataA1=0.35\nDataB1=1.5\nRng1=50\ntargs1=ground,structure,mechanical,friend\n"
					+ "[Aens]\ncode=Aens\nlevels=1\nRng1=900\nDataA1=1\nDataB1=200\nDur1=20\nHeroDur1=20\nBuffID1=Beng,Bena\n"
					+ "Missilespeed=2000\ntargs1=ground,air,enemies\n" //
					+ "[AUdd]\ncode=AUdd\nlevels=1\nRng1=900\nDataA1=0.04\nDataB1=0.2\nDur1=10\nHeroDur1=10\nArea1=300\n"
					+ "EfctID1=XUdd\n" //
					+ "[Aetf]\ncode=Aetf\nlevels=1\nDataA1=xcor\nUnitID1=xeth\nDataB1=0\nDataC1=0.3\nDataD1=0.2\nCast1=0.1\nDur1=1.5\n";
		}

		@Override
		String upgrades() {
			return "[Rx01]\nclass=melee\nmaxlevel=3\ngoldbase=10\ntimebase=4\nrace=human\neffect1=ratx\nbase1=2\nmod1=2";
		}

		@Override
		String misc() {
			return "ReviveBaseFactor=1\nReviveTimeFactor=1\nReviveMaxTimeFactor=2\nHeroMaxReviveTime=120\n"
					+ "ReviveMaxFactor=4\nFoodCeiling=100\nUpgradeInProgressIdChange=1";
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.game.getPlayer(0).setGold(3000);
				game.game.getPlayer(0).setLumber(3000);
				this.placed.accept(game);
			}
			else if (step == START) {
				this.start.accept(game);
			}
			else if (step == this.laterStep) {
				this.later.accept(game);
			}
		}
	}

	private static final String[] RACES = { "human", "orc", "undead", "nightelf" };

	private static CUnit one(final ContinuedGame game, final String type) {
		for (final CUnit unit : game.game.getUnitsIncludingNew()) {
			if (unit.getTypeId().toString().equals(type)) {
				return unit;
			}
		}
		return null;
	}

	private static void give(final ContinuedGame game, final String item) {
		final CUnit hero = one(game, "Xh01");
		final CItem made = game.game.createItem(War3ID.fromString(item), hero.getX(), hero.getY());
		hero.getInventoryData().giveItem(game.game, hero, made, false);
	}

	private static void attack(final ContinuedGame game, final String from, final String at) {
		game.order(one(game, from), "CAbilityAttack", OrderIds.attack, one(game, at).getHandleId(), false);
	}

	private static void walk(final ContinuedGame game, final String type, final float x, final float y) {
		game.order(one(game, type), "CAbilityMove", OrderIds.move, x, y, false);
	}

	private static boolean flies(final ContinuedGame game) {
		return !((Collection<?>) TestObjects.get(game.game, "projectiles")).isEmpty();
	}

	private static void buy(final ContinuedGame game) {
		final CUnit shop = one(game, "x0s1");
		final int sells = shop.getFirstAbilityOfType(CAbilitySellItems.class).getHandleId();
		game.command(0, player -> player.issueImmediateOrder(shop.getHandleId(), sells, War3ID.fromString("xgds").getValue(),
				false));
	}

	private static void intoForm(final ContinuedGame game, final String type, final String ability) {
		final CUnit unit = one(game, type);
		game.order(unit, ability,
				((AbilityBuilderActiveAbility) unit.getAbilityByRawcode(War3ID.fromString(ability))).getBaseOrderId(), false);
	}

	static Stream<Scene> scenes() {
		final Consumer<ContinuedGame> hero = game -> {
			game.place("Xh01", 0, 1000, 1000).setLife(game.game, 500);
			game.place("xfoe", 1, 1500, 1000);
		};
		final Predicate<ContinuedGame> casts = game -> one(game, "Xh01").getCurrentBehavior().isInCastTime();
		final Predicate<ContinuedGame> always = game -> true;
		final List<Scene> scenes = new ArrayList<>(Arrays.asList(new Scene("a potion", hero.andThen(game -> give(game, "xpot")),
				game -> game.order(one(game, "Xh01"), "CAbilityInventory", OrderIds.itemuse00, false),
				game -> one(game, "Xh01").getLife() > 600).then(50,
						game -> game.order(one(game, "Xh01"), "CAbilityInventory", OrderIds.itemuse00, false)),
				new Scene("an item with a casting time", hero.andThen(game -> give(game, "xwai")),
						game -> game.order(one(game, "Xh01"), "CAbilityInventory", OrderIds.itemuse00, false), casts),
				new Scene("an item at a target", hero.andThen(game -> give(game, "xaim")),
						game -> game.order(one(game, "Xh01"), "CAbilityInventory", OrderIds.itemuse00,
								one(game, "xfoe").getHandleId(), false),
						casts)));
		for (final String rune : new String[] { "xrwd", "xrsp", "xrro" }) {
			scenes.add(new Scene("the rune " + rune + " on a walk", hero, game -> {
				walk(game, "Xh01", 2500, 1000);
				give(game, rune);
			}, always).then(3, game -> give(game, rune)));
			scenes.add(new Scene("the rune " + rune + " in a channel", hero,
					game -> game.order(one(game, "Xh01"), "AEsf", OrderIds.starfall, false),
					game -> one(game, "Xh01").getCurrentBehavior().isChanneling()).then(15, game -> give(game, rune)));
		}
		for (final String race : RACES) {
			final String end = race.substring(0, 2);
			scenes.add(new Scene("a building of the " + race, game -> game.place("xw" + end, 0, 1024, 1250), game -> {
				final CUnit worker = one(game, "xw" + end);
				game.order(worker, worker.getFirstAbilityOfType(AbstractCAbilityBuild.class).getClass().getSimpleName(),
						War3ID.fromString("xb" + end).getValue(), 1024, 1024, false);
			}, game -> (one(game, "xb" + end) != null) && one(game, "xb" + end).isConstructing()));
		}
		final Predicate<ContinuedGame> shoots = ChangedBehaviorsSavedTest::flies;
		scenes.add(new Scene("another form", game -> game.place("xnor", 0, 1000, 1000), game -> intoForm(game, "xnor", "Abrf"),
				always).then(100, game -> intoForm(game, "xfrm", "Abrf")));
		scenes.add(new Scene("an ethereal form", game -> game.place("xcor", 0, 1000, 1000),
				game -> intoForm(game, "xcor", "Aetf"), always));
		final Consumer<ContinuedGame> town = game -> {
			game.game.getPlayer(0).setUnitFoodMade(game.place("x0b1", 0, 1024, 1024), 50);
			game.place("Xh01", 0, 1400, 1400).kill(game.game);
		};
		scenes.add(new Scene("a revival", town,
				game -> one(game, "x0b1").queueRevivingHero(game.game, one(game, "Xh01")), game -> one(game, "Xh01").isDead()));
		scenes.add(new Scene("an upgrade of a building", town,
				game -> one(game, "x0b1").beginUpgrade(game.game, War3ID.fromString("x0b3")), game -> one(game, "x0b1").isUpgrading()));
		scenes.add(new Scene("research and training", town, game -> {
			one(game, "x0b1").queueResearch(game.game, War3ID.fromString("Rx01"));
			one(game, "x0b1").queueTrainingUnit(game.game, War3ID.fromString("xfoe"));
		}, game -> one(game, "x0b1").getBuildQueueTypes()[0] != null));
		// The first look comes 2 seconds after the shop.
		for (final int later : new int[] { 10, 45 }) {
			scenes.add(new Scene("a new shop asked after " + later, hero, game -> game.place("x0s1", 0, 1250, 1000), always)
					.then(later, ChangedBehaviorsSavedTest::buy));
		}
		scenes.add(new Scene("a siege unit backing off", game -> {
			game.place("xsge", 0, 1000, 1000);
			game.place("xunw", 1, 1150, 1000);
		}, game -> attack(game, "xsge", "xunw"), game -> one(game, "xsge").getX() < 995));
		scenes.add(new Scene("a siege unit that is followed", game -> {
			game.place("xsge", 0, 1000, 1000);
			game.place("xunw", 1, 1150, 1000);
		}, game -> attack(game, "xsge", "xunw"), always).then(15, game -> walk(game, "xunw", 700, 1000)));
		for (final String shooter : new String[] { "xarc", "xsem", "xsge" }) {
			final Consumer<ContinuedGame> duel = game -> {
				game.place(shooter, 0, 1000, 1000);
				game.place("xunw", 1, 1700, 1000);
			};
			scenes.add(new Scene("the missile of " + shooter + " at one who walks", duel, game -> {
				attack(game, shooter, "xunw");
				walk(game, "xunw", 1700, 1600);
			}, shoots));
			scenes.add(new Scene("the missile of " + shooter + " at one hidden for a moment", duel,
					game -> attack(game, shooter, "xunw"), shoots).then(18, game -> {
						one(game, "xunw").setHidden(true);
						game.game.unitHiddenByScript(one(game, "xunw"));
						one(game, "xunw").setHidden(false);
					}));
			scenes.add(new Scene("the missile of " + shooter + " at one who is removed", duel,
					game -> attack(game, shooter, "xunw"), shoots).then(22, game -> game.game.removeUnit(one(game, "xunw"))));
		}
		scenes.add(new Scene("an attack without a weapon", game -> {
			game.place("xunw", 0, 1000, 1000);
			game.place("xfoe", 1, 1700, 1000);
		}, game -> one(game, "xunw").order(game.game, OrderIds.attack, one(game, "xfoe")), always));
		scenes.add(new Scene("an autocast in a fight", game -> {
			game.place("xslo", 0, 1000, 1000);
			game.place("xfoe", 1, 1500, 1000);
		}, game -> {
			attack(game, "xslo", "xfoe");
			attack(game, "xfoe", "xslo");
		}, always));
		scenes.add(new Scene("a walk paused for a while", game -> game.place("xfoe", 0, 1000, 1000), game -> {
			walk(game, "xfoe", 2500, 1000);
		}, always).then(18, game -> one(game, "xfoe").pauseByScript(true, game.game)));
		return scenes.stream();
	}

	/** All that v0.7.405 knew: no unit backed off, and a missile hit its target whatever had happened to it. */
	static Stream<Scene> scenesOfTheRelease() {
		final List<Scene> scenes = scenes().filter(
				scene -> !scene.name.startsWith("a siege unit") && !scene.name.endsWith("hidden for a moment"))
				.collect(Collectors.toList());
		final Predicate<ContinuedGame> always = game -> true;
		scenes.add(new Scene("a worker on its way to a repair", game -> {
			game.place("x0b1", 0, 1024, 1024).setLife(game.game, 500);
			game.place("xrep", 0, 1024, 1500);
		}, game -> game.order(one(game, "xrep"), "Ahrp", OrderIds.repair, one(game, "x0b1").getHandleId(), false),
				game -> one(game, "xrep").getCurrentBehavior() == one(game, "xrep").getMoveBehavior()));
		scenes.add(new Scene("a pause of a script", game -> {
			game.place("xfoe", 0, 1000, 1000);
			walk(game, "xfoe", 2500, 1000);
		}, game -> {
			one(game, "xfoe").pauseByScript(true, game.game);
			one(game, "xfoe").firePauseOrderEvents(game.game);
		}, game -> one(game, "xfoe").isPaused()).then(60, game -> one(game, "xfoe").pauseByScript(false, game.game)));
		scenes.add(new Scene("a form with the same autocast", game -> game.place("xna2", 0, 1000, 1000),
				game -> intoForm(game, "xna2", "Abr2"), always));
		scenes.add(new Scene("a flyer in a net", game -> {
			game.place("xnet", 0, 1000, 1000);
			game.place("xfly", 1, 1300, 1000);
		}, game -> game.order(one(game, "xnet"), "Aens", OrderIds.ensnare, one(game, "xfly").getHandleId(), false),
				game -> (one(game, "xfly").getFlyHeight() > 60) && (one(game, "xfly").getFlyHeight() < 300)));
		scenes.forEach(scene -> scene.savedByRelease = true);
		return scenes.stream();
	}

	@ParameterizedTest
	@MethodSource("scenesOfTheRelease")
	void aSceneSavedByTheReleaseGoesOnTheSame(final Scene scene) throws IOException {
		aSceneGoesOnTheSame(scene);
	}

	/** Far on nothing hangs, and what is paid and done is what it would have been. */
	@Test
	void aLongGameSavedByTheReleaseGoesOnTheSame() throws IOException {
		final StringBuilder wrong = new StringBuilder();
		for (final Scene scene : scenesOfTheRelease().collect(Collectors.toList())) {
			final ContinuedGame whole = new ContinuedGame(scene);
			whole.playTo(SAVES[1]);
			final ContinuedGame loaded = whole.savedAndLoaded();
			whole.playTo(SAVES[1] + 2000);
			loaded.playTo(SAVES[1] + 2000);
			if (whole.checksum() != loaded.checksum()) {
				wrong.append(scene).append('\n');
			}
			whole.close();
			loaded.close();
		}
		assertEquals("", wrong.toString());
	}

	/** Its look and sound came to the ability with v0.7.405's followers: the cast under way and the next ones have them. */
	@Test
	void deathAndDecaySavedByTheReleaseIsSeen() throws IOException {
		final Scene scene = new Scene("death and decay", game -> game.place("xddk", 0, 1000, 1000),
				game -> game.order(one(game, "xddk"), "AUdd", OrderIds.deathanddecay, 1400, 1000, false), game -> true);
		scene.savedByRelease = true;
		final ContinuedGame whole = new ContinuedGame(scene);
		whole.playTo(START + 30);
		assertTrue(one(whole, "xddk").getCurrentBehavior().isChanneling());
		final ContinuedGame loaded = whole.savedAndLoaded();
		loaded.playTo(START + 31);
		assertEquals(War3ID.fromString("XUdd"),
				TestObjects.get(one(loaded, "xddk").getAbilityByRawcode(War3ID.fromString("AUdd")), "effectId"));
		whole.close();
		loaded.close();
	}

	@ParameterizedTest
	@MethodSource("scenes")
	void aSceneGoesOnTheSame(final Scene scene) throws IOException {
		boolean underWay = false;
		final ContinuedGame game = new ContinuedGame(scene);
		for (final int step : SAVES) {
			game.playTo(step);
			underWay |= scene.underWay.test(game);
		}
		game.close();
		assertTrue(underWay, "nothing was under way");
		assertEquals("", differences(scene));
	}
}
