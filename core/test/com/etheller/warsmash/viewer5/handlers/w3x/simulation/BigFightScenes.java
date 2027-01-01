package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import com.etheller.warsmash.parsers.jass.ScriptBenchWorld;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderEventPool;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrameRing;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrameWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.CAutocastAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;

/**
 * Fights with everything at once: "races" 150 units of four races on each side with auras, spells that cast themselves,
 * orbs, bouncing and splash missiles; "crowd" 24 players with 100 units each, most of which stand; "heroes" ten heroes
 * with summoned units, spells on an area, poison and buffs that end in every step. The fallen are replaced. A name that
 * ends with "+" has a script that hears of every hit, attack, death and spell. All numbers are made up.
 */
final class BigFightScenes extends StepBenchWorld {
	static final Set<String> KINDS = Set.of("races", "crowd", "heroes", "races+", "crowd+", "heroes+");

	private static final int CROWD = 24;
	private static final String LEAPING = "weapTp1=mbounce,rangeN1=350,Missilespeed=900,MissileHoming=1,targCount1=3,"
			+ "Farea1=300,damageLoss1=0.3,splashTargs1=ground";
	private static final String BLAST = "weapTp1=msplash,rangeN1=600,Missilespeed=900,MissileHoming=1,Farea1=60,Harea1=120,"
			+ "Qarea1=180,Hfact1=0.5,Qfact1=0.25,splashTargs1=ground,enemy,cool1=3";
	private static final String SIEGE = BLAST.replace("msplash", "artillery").replace("rangeN1=600", "rangeN1=900")
			.replace("MissileHoming=1", "MissileHoming=0");
	private static final String SHOT = "weapTp1=missile,rangeN1=500,Missilespeed=900,MissileHoming=1";
	private static final String MAGIC = ",manaN=9000,mana0=9000,regenMana=5";
	private static final String HEROIC = "STR=22,AGI=13,INT=17,STRplus=2.7,AGIplus=1.5,INTplus=1.8,Primary=STR,manaN=9000,mana0=9000,"
			+ "HP=9000,Propernames=First,nameCount=1";

	/** Six kinds of each race, the last a hero: what is different in its row, then its abilities. */
	private static final String[][] RACES = {
			{ "", SHOT, SHOT + MAGIC + "|Yhea", SHOT + MAGIC + "|Yslo", SIEGE, HEROIC + "|YHad YHab" },
			{ "|YOcr", SHOT + "|Yven", SHOT + MAGIC + "|Yblo", "|Yakb", SHOT + "|YIlb", HEROIC + "|YOae" },
			{ "|YIva", SHOT + "|YIcb", SHOT + MAGIC + "|Ycrs", BLAST + "|YIob", SIEGE, HEROIC + "|YUau" },
			{ SHOT, LEAPING, SHOT + MAGIC + "|Yfae", SHOT + "|Yspo", "|YEah", HEROIC + "|YEar" } };
	/** Of ten units of a race: how many are of each kind but the hero. */
	private static final int[] SHARE = { 0, 0, 0, 1, 1, 1, 2, 3, 4, 4 };

	private static final String SUMMONER = "ys01";
	private static final String GIVER = "ys02";
	/** What the heroes do in turn: a summons, spells around them and on a place, poison. */
	private static final String[] SPELLS = { "YHwe", "YHtc", "YOws", "YHfs", "YEsh" };
	private static final int GIVERS = 60;
	/** Steps between two spells of a hero. */
	private static final int CAST_STEPS = 30;

	private static final class Place {
		private War3ID type;
		private int player;
		private float x;
		private float y;
		private CUnit unit;
	}

	private final String kind;
	private final List<Place> places = new ArrayList<>();
	private final List<CUnit> givers = new ArrayList<>();
	private final List<Place> walkers = new ArrayList<>();
	private int nextPlace;
	private final boolean listened;

	BigFightScenes(final String name) throws IOException {
		super(units(), abilities(), name.startsWith("crowd") ? CROWD : 2);
		this.kind = name.replace("+", "");
		switch (this.kind) {
		case "races":
			for (int i = 0; i < 300; i++) {
				final int number = i / 2;
				final int race = number % 4;
				final int share = (number / 4) % 10;
				final float back = 100 + ((number / 25) * 90);
				put(type(race, number < 8 ? 5 : SHARE[share]), i & 1, (SIZE / 2) + ((i & 1) == 0 ? -back : back),
						3500 + ((number % 25) * 110));
			}
			break;
		case "crowd":
			for (int i = 0; i < (CROWD / 2); i++) {
				this.game.getPlayer(i * 2).setController(CMapControl.COMPUTER);
			}
			for (int player = 0; player < CROWD; player++) {
				final float x = 700 + ((player % 5) * 2350);
				final float y = 700 + ((player / 5) * 2350);
				for (int i = 0; i < 100; i++) {
					final int race = player % 4;
					// a tenth fights in the corner without a camp, out of sight of the others
					final boolean out = (i % 10) == 0;
					final Place place = put(type(race, i < 2 ? 5 : SHARE[(i / 3) % 10]), player,
							out ? 10100 + (player * 85) : x + ((i % 10) * 85), (out ? 10500 : y) + ((i / 10) * 85));
					if ((i % 10) == 5) {
						this.walkers.add(place);
					}
				}
			}
			break;
		case "heroes":
			for (int i = 0; i < 10; i++) {
				put(War3ID.fromString(SUMMONER), i & 1, (SIZE / 2) + ((i & 1) == 0 ? -250 : 250), 4000 + ((i / 2) * 300));
			}
			for (int i = 0; i < 60; i++) {
				put((i % 3) == 0 ? ARCHER : SOLDIER, i & 1, (SIZE / 2) + ((i & 1) == 0 ? -400 : 400),
						3700 + ((i / 2) * 70));
			}
			for (int i = 0; i < GIVERS; i++) {
				this.givers.add(unit(War3ID.fromString(GIVER), i & 1, 300 + ((i % 10) * 100), 300 + ((i / 10) * 100)));
			}
			break;
		default:
			throw new IllegalArgumentException(name);
		}
		for (final Place place : this.places) {
			fill(place);
		}
		this.listened = name.endsWith("+");
		if (this.listened) {
			ScriptBenchWorld.listen(this);
		}
		else {
			this.game.update();
		}
	}

	/** From now on every step hands its frame to a drawing side that lets go of it at once. */
	SimFrameWriter writeFrames() {
		final SimFrameWriter writer = new SimFrameWriter(
				new SimFrameRing(SimFrameRing.DEFAULT_CAPACITY, new RenderEventPool()), 0);
		writer.setAutoRelease(true);
		this.game.setStepEndListener(writer);
		return writer;
	}

	private static War3ID type(final int race, final int kind) {
		return War3ID.fromString("yr" + race + kind);
	}

	private Place put(final War3ID type, final int player, final float x, final float y) {
		final Place place = new Place();
		place.type = type;
		place.player = player;
		place.x = x;
		place.y = y;
		this.places.add(place);
		return place;
	}

	private void fill(final Place place) {
		place.unit = unit(place.type, place.player, place.x, place.y);
		for (final CAbility ability : new ArrayList<>(place.unit.getAbilities())) {
			if (ability instanceof CAutocastAbility) {
				place.unit.turnOnGivenAutocast(this.game, (CAutocastAbility) ability);
			}
		}
	}

	@Override
	void replaceLosses() {
		for (final Place place : this.places) {
			if (place.unit.isDead()) {
				fill(place);
			}
		}
	}

	/** This step's orders, which are not the simulation's own. */
	@Override
	public void order() {
		replaceLosses();
		final int tick = this.game.getGameTurnTick();
		for (int i = 0; i < this.walkers.size(); i++) {
			final Place walker = this.walkers.get(i);
			if (((tick + (i * 7)) % 200) == 0) {
				final boolean out = (((tick + (i * 7)) / 200) & 1) == 0;
				give(walker.unit, "Amov", OrderIds.move, null, walker.x + (out ? 900 : 0), walker.y);
			}
		}
		if (this.kind.equals("heroes")) {
			for (int i = 0; i < 10; i++) {
				final int since = tick + (i * 3);
				if ((since % CAST_STEPS) == 0) {
					cast(this.places.get(i), this.places.get((i + 1 + (2 * (since % 5))) % 10), (since / CAST_STEPS) % SPELLS.length);
				}
			}
			// the buffs last two seconds and begin in every step, so one ends in every step too
			for (int i = 0; i < 2; i++) {
				final CUnit giver = this.givers.get(((tick * 2) + i) % GIVERS);
				final CUnit target = this.places.get(this.nextPlace++ % this.places.size()).unit;
				give(giver, (this.nextPlace % 3) == 0 ? "YGlo" : "YGae",
						(this.nextPlace % 3) == 0 ? OrderIds.bloodlust : OrderIds.faeriefire, target, 0, 0);
			}
		}
	}

	private void cast(final Place hero, final Place enemy, final int spell) {
		final float x = enemy.unit.getX();
		final float y = enemy.unit.getY();
		switch (spell) {
		case 0:
			give(hero.unit, SPELLS[spell], OrderIds.waterelemental, null, 0, 0);
			break;
		case 1:
			give(hero.unit, SPELLS[spell], OrderIds.thunderclap, null, 0, 0);
			break;
		case 2:
			give(hero.unit, SPELLS[spell], OrderIds.stomp, null, 0, 0);
			break;
		case 3:
			give(hero.unit, SPELLS[spell], OrderIds.flamestrike, null, x, y);
			break;
		default:
			give(hero.unit, SPELLS[spell], OrderIds.shadowstrike, enemy.unit, 0, 0);
			break;
		}
	}

	private void give(final CUnit unit, final String code, final int order, final CUnit target, final float x,
			final float y) {
		final CAbility ability = unit.getAbilityByRawcode(War3ID.fromString(code));
		final int player = unit.getPlayerIndex();
		if (target != null) {
			unit.order(this.game, new COrderTargetWidget(player, ability.getHandleId(), order, target.getHandleId(), false),
					false);
		}
		else if (x != 0) {
			unit.order(this.game,
					new COrderTargetPoint(player, ability.getHandleId(), order, new AbilityPointTarget(x, y), false), false);
		}
		else {
			unit.order(this.game, new COrderNoTarget(player, ability.getHandleId(), order, false), false);
		}
	}

	/** The kinds of buffs the living hold, and how many units were summoned. */
	@Override
	public String describe() {
		final Set<String> buffs = new TreeSet<>();
		int held = 0;
		int summoned = 0;
		for (final CUnit unit : this.game.getUnits()) {
			if (unit.isDead()) {
				continue;
			}
			if (unit.getTypeId().equals(War3ID.fromString("ye01"))) {
				summoned++;
			}
			for (final CAbility ability : unit.getAbilities()) {
				if (ability.getAbilityCategory() == CAbilityCategory.BUFF) {
					buffs.add(ability.getAlias() + "");
					held++;
				}
			}
		}
		return super.describe() + " summoned " + summoned + " holding " + held + " of " + buffs + " next handle "
				+ this.game.getHandleIdAllocator().getNextHandleId()
				+ (this.listened ? ScriptBenchWorld.describe(this) : "");
	}

	private static String units() {
		final StringBuilder rows = new StringBuilder();
		for (int race = 0; race < RACES.length; race++) {
			for (int kind = 0; kind < RACES[race].length; kind++) {
				rows.append(row(type(race, kind) + "", fields(RACES[race][kind])));
			}
		}
		rows.append(row(SUMMONER, fields(HEROIC.replace("HP=9000", "HP=90000") + "|" + String.join(" ", SPELLS))));
		rows.append(row(GIVER, fields("weapsOn=0,acquire=0,castpt=0,castbsw=0,propWin=180" + MAGIC + "|YGlo YGae")));
		rows.append(row("ye01", fields(SHOT)));
		return rows.toString();
	}

	private static String[] fields(final String text) {
		final String[] parts = text.split("\\|");
		// lists within a field are of words, the next field begins with a name
		final String own = parts.length == 0 ? "" : parts[0].replaceAll(",(?=\\w+=)", "\n");
		return new String[] { own, parts.length > 1 ? "abilList=" + parts[1].replace(' ', ',') : "" };
	}

	private static String ability(final String code, final String data, final String... more) {
		final StringBuilder row = new StringBuilder("[Y" + code.substring(1) + "]\ncode=" + code
				+ "\nlevels=1\nRng1=600\nDur1=20\nHeroDur1=20\nCost1=1\nCool1=1\nArea1=300\nBuffID1=B" + code.substring(1)
				+ ",C" + code.substring(1) + "\nEfctID1=X" + code.substring(1)
				+ "\ntargs1=ground,air,organic,enemy,neutral\nMissilespeed=900\nMissileHoming=1\n");
		final String[] values = data.split(",");
		for (int i = 0; i < values.length; i++) {
			row.append("Data").append((char) ('A' + i)).append("1=").append(values[i]).append('\n');
		}
		return row + String.join("\n", more) + "\n";
	}

	private static String abilities() {
		final String friends = "targs1=ground,friend,self";
		final String wide = "Area1=900";
		final String summon = "UnitID1=ye01";
		final StringBuilder rows = new StringBuilder();
		rows.append(ability("AHad", "1.5", friends, wide)).append(ability("AHab", "0.75", friends, wide));
		rows.append(ability("AOae", "0.1,0.1", friends, wide)).append(ability("AUau", "0.1,0.5", friends, wide));
		rows.append(ability("AEar", "0.1,1,1,1", friends, wide)).append(ability("Aakb", "0.1,1,1,1", friends, wide));
		rows.append(ability("AEah", "0.1,1", friends, wide));
		rows.append(ability("Ahea", "25", friends)).append(ability("Ablo", "0.4,0.25,0.3", friends));
		rows.append(ability("Acrs", "0.33")).append(ability("Aslo", "0.6,0.25,0"));
		rows.append(ability("Afae", "4,1")).append(ability("Aven", "3,0.3,0.3,0")).append(ability("Aspo", "3,0.3,0.3,0"));
		rows.append(ability("AOcr", "15,2,0,0,0,0")).append(ability("AIva", "0.5"));
		rows.append(ability("AIcb", "5,5")).append(ability("AIlb", "5,20")).append(ability("AIob", "5"));
		rows.append(ability("AHwe", "2", summon)).append(ability("AHtc", "30,0,0.5,0.5,0"));
		rows.append(ability("AOws", "30,0,0.5,0.5,0")).append(ability("AHfs", "10,0.3,5,0.5,0,500", "Dur1=4"));
		rows.append(ability("AEsh", "30,10,0.5,3,0.5", "Dur1=15", "HeroDur1=15", "Rng1=1500"));
		final String everywhere = "Rng1=20000\nDur1=2\nHeroDur1=2\nCool1=0\ntargs1=ground,friend,self,enemy";
		rows.append(ability("Ablo", "0.4,0.25,0.3", everywhere).replace("[Yblo]", "[YGlo]"));
		rows.append(ability("Afae", "4,1", everywhere).replace("[Yfae]", "[YGae]"));
		return rows.toString();
	}
}
