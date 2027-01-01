package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.IntStream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityLoad;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegion;

/**
 * Units walk, are moved, made, boarded, landed, hidden, given away, killed and removed at random while regions get cells
 * and lose them, and the script moves, hides, kills and removes units in the middle of the events. A unit enters only what
 * the script does not know it to be in and leaves only what it does, and once all is quiet the script knows each to be
 * where it is. -Dregions.seeds= plays more.
 */
class RegionsByChanceTest {
	private static final int END = 600;
	private static final int REGIONS = 6;
	private static final int ROUND = 40;
	private static final int QUIET = 30;

	private static final String[] LAND = { "type region extends agent", "type event extends agent",
			"type triggeraction extends handle", "native CreateRegion takes nothing returns region",
			"native TriggerRegisterEnterRegion takes trigger t, region r, boolexpr f returns event",
			"native TriggerRegisterLeaveRegion takes trigger t, region r, boolexpr f returns event",
			"native GetTriggeringRegion takes nothing returns region", "native GetEnteringUnit takes nothing returns unit",
			"native GetLeavingUnit takes nothing returns unit", "native GetHandleId takes handle h returns integer",
			"native GetRandomInt takes integer a, integer b returns integer",
			"native CreateUnit takes player p, integer id, real x, real y, real f returns unit",
			"native SetUnitPosition takes unit u, real x, real y returns nothing",
			"native SetUnitX takes unit u, real x returns nothing", "native SetUnitY takes unit u, real y returns nothing",
			"native ShowUnit takes unit u, boolean b returns nothing",
			"native SetUnitOwner takes unit u, player p, boolean b returns nothing",
			"native KillUnit takes unit u returns nothing", "native RemoveUnit takes unit u returns nothing",
			"native IssuePointOrder takes unit u, string o, real x, real y returns boolean",
			"native SetUnitUserData takes unit u, integer i returns nothing",
			"native GetUnitUserData takes unit u returns integer", "native I2R takes integer i returns real", "native CreateTimer takes nothing returns timer",
			"native TimerStart takes timer t, real r, boolean p, code c returns nothing", "globals", "region array area", "region r0", "region r1",
			"region r2", "region r3", "region r4", "region r5", "boolean quiet = false", "integer step = 0", "integer units = 0",
			"endglobals",
			"function Number takes unit u returns integer",
			"if GetUnitUserData(u) == 0 then", "set units = units + 1", "call SetUnitUserData(u, units)", "endif",
			"return GetUnitUserData(u)", "endfunction", "function Place takes nothing returns real", "return I2R(GetRandomInt(600, 1700))", "endfunction",
			"function Meddle takes unit u returns nothing", "local integer what = GetRandomInt(0, 24)", "if quiet then", "return",
			"endif", "if what < 3 then", "call SetUnitPosition(u, Place(), Place())", "elseif what == 3 then",
			"call SetUnitX(u, Place())", "elseif what == 4 then", "call IssuePointOrder(u, \"move\", Place(), Place())",
			"elseif what == 5 then", "call KillUnit(u)", "elseif what == 6 then", "call RemoveUnit(u)", "elseif what == 7 then",
			"call ShowUnit(u, false)", "elseif what == 8 then", "call SetUnitOwner(u, Player(1), true)",
			"elseif what == 9 then", "call Say(\"silent \" + I2S(Number(CreateUnit(Player(0), 'x001', Place(), Place(), 0))))", "elseif what == 10 then",
			"call SetUnitPosition(u, Place(), Place())", "call SetUnitY(u, Place())", "endif", "endfunction",
			"function In takes nothing returns nothing",
			"call Say(\"in \" + I2S(Number(GetEnteringUnit())) + \" \" + I2S(GetHandleId(GetTriggeringRegion())))",
			"call Meddle(GetEnteringUnit())", "endfunction", "function Out takes nothing returns nothing",
			"call Say(\"out \" + I2S(Number(GetLeavingUnit())) + \" \" + I2S(GetHandleId(GetTriggeringRegion())))",
			"call Meddle(GetLeavingUnit())", "endfunction", "function Quiet takes nothing returns nothing",
			"set step = step + 1", "set quiet = step - step / 40 * 40 >= 30", "endfunction", "function main takes nothing returns nothing", "local integer i = 0",
			"local trigger t = CreateTrigger()", "local trigger s = CreateTrigger()", "call TriggerAddAction(t, function In)",
			"call TriggerAddAction(s, function Out)", "loop", "exitwhen i >= 6", "set area[i] = CreateRegion()",
			"call TriggerRegisterEnterRegion(t, area[i], null)", "call TriggerRegisterLeaveRegion(s, area[i], null)",
			"call Say(\"region \" + I2S(GetHandleId(area[i])))", "set i = i + 1", "endloop",
			"set r0 = area[0]", "set r1 = area[1]", "set r2 = area[2]", "set r3 = area[3]", "set r4 = area[4]",
			"set r5 = area[5]", "call TimerStart(CreateTimer(), 0.05, true, function Quiet)", "endfunction", "" };

	private static final class World extends SameScriptBothWays.Told {
		private final Random random;
		private final Set<String> seen;
		private final Map<Integer, CRegion> regions = new HashMap<>();
		private final Map<Integer, Set<Integer>> known = new HashMap<>();
		/** Made by a trigger of a region, which are in theirs without an event. */
		private final Set<Integer> silent = new TreeSet<>();
		private int heard;

		World(final int seed, final Set<String> seen) {
			super(String.join("\n", LAND));
			this.random = new Random(seed);
			this.seen = seen;
		}

		@Override
		String units() {
			final String unit = "\n" + OldSaveWorld.FIGHTER + "\nacquire=0\ncargoSize=1\n";
			return "[x001]" + unit + "[x0z1]" + unit + "abilList=Acar,Aloa,Adro\n";
		}

		@Override
		String abilities() {
			return "[Acar]\ncode=Acar\nlevels=1\nDataA1=8\nDur1=0.1\nRng1=150\ntargs1=ground,friend,player\n"
					+ "[Aloa]\ncode=Aloa\nlevels=1\nRng1=500\ntargs1=ground,friend,player\n"
					+ "[Adro]\ncode=Adro\nlevels=1\nRng1=500\n";
		}

		private float place() {
			return 600 + this.random.nextInt(1100);
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			hear(game);
			final CSimulation simulation = game.game;
			final int inRound = step % ROUND;
			if (step == 1) {
				for (int i = 0; i < 8; i++) {
					game.place(i < 6 ? "x001" : "x0z1", 0, place(), place());
				}
			}
			if (inRound < QUIET) {
				for (int i = 0; i < 2; i++) {
					act(game, simulation);
				}
			}
			else if (inRound == (QUIET + 3)) {
				for (final CUnit unit : new ArrayList<>(simulation.getUnits())) {
					unit.order(simulation, OrderIds.stop, null);
					if (!unit.isLoaded()) {
						game.call("SetUnitPosition", unit, unit.getX() + 40, unit.getY());
					}
				}
			}
			else if (inRound == (ROUND - 1)) {
				compare(simulation);
			}
		}

		private void act(final ContinuedGame game, final CSimulation simulation) {
			final List<CUnit> units = new ArrayList<>(simulation.getUnits());
			final CUnit unit = units.isEmpty() ? null : units.get(this.random.nextInt(units.size()));
			final int what = this.random.nextInt(22);
			if ((unit == null) || (units.size() < 6)) {
				game.call("CreateUnit", simulation.getPlayer(0), War3ID
						.fromString(this.random.nextInt(4) == 0 ? "x0z1" : "x001").getValue(), place(), place(), 0f);
			}
			else if (what < 6) {
				final CRegion region = new ArrayList<>(this.regions.values())
						.get(this.random.nextInt(this.regions.size()));
				final Rectangle rect = new Rectangle(place(), place(), this.random.nextInt(500),
						this.random.nextInt(500));
				if (what < 3) {
					region.addRect(rect, simulation.getRegionManager());
				}
				else {
					region.clearRect(rect, simulation.getRegionManager());
				}
			}
			else if (what < 11) {
				unit.order(simulation, OrderIds.move, new AbilityPointTarget(place(), place()));
			}
			else if (what < 13) {
				if (!unit.isLoaded()) {
					game.call("SetUnitPosition", unit, place(), place());
				}
			}
			else if (what == 13) {
				game.call("ShowUnit", unit, unit.isHidden() && !unit.isLoaded());
			}
			else if (what == 14) {
				game.call("KillUnit", unit);
			}
			else if (what == 15) {
				game.call("RemoveUnit", unit);
			}
			else if (what == 16) {
				game.call("SetUnitOwner", unit, simulation.getPlayer(this.random.nextInt(2)), true);
			}
			else {
				for (final CUnit ship : units) {
					if ((ship.getCargoData() == null) || ship.isDead() || ship.isHidden()) {
						continue;
					}
					if ((what < 20) && (unit.getCargoData() == null) && !unit.isDead() && !unit.isHidden()
							&& (unit.getPlayerIndex() == ship.getPlayerIndex())) {
						if (CAbilityLoad.loadUnit(simulation, ship, unit, false)) {
							this.seen.add("boarded");
						}
						return;
					}
					if ((what >= 20) && (ship.getCargoData().getCargoCount() > 0)) {
						ship.getCargoData().dropUnitByIndex(simulation, ship, 0);
						this.seen.add("landed");
						return;
					}
				}
			}
		}

		private void hear(final ContinuedGame game) {
			for (; this.heard < game.said.size(); this.heard++) {
				final String line = game.said.get(this.heard);
				final String[] words = line.substring(line.indexOf(' ') + 1).split(" ");
				final int first = Integer.parseInt(words[1]);
				if (words[0].equals("region")) {
					this.regions.put(first, (CRegion) game.global("r" + this.regions.size()));
					continue;
				}
				if (words[0].equals("silent")) {
					this.silent.add(first);
				}
				if (this.silent.contains(first)) {
					continue;
				}
				final Set<Integer> in = this.known.computeIfAbsent(first, key -> new TreeSet<>());
				final int region = Integer.parseInt(words[2]);
				this.seen.add(words[0]);
				if (words[0].equals("in")) {
					assertTrue(in.add(region), line + ", but it was known to be in it");
				}
				else {
					assertTrue(in.remove(region), line + ", but it was not known to be in it");
				}
			}
		}

		private void compare(final CSimulation simulation) {
			for (final CUnit unit : simulation.getUnits()) {
				if (unit.isLoaded() || this.silent.contains(unit.getTriggerEditorCustomValue())) {
					continue;
				}
				final Set<Integer> in = new TreeSet<>();
				for (final Map.Entry<Integer, CRegion> region : this.regions.entrySet()) {
					if (region.getValue().contains(unit.getX(), unit.getY(), simulation.getRegionManager())) {
						in.add(region.getKey());
					}
				}
				this.seen.add(in.isEmpty() ? "in none" : in.size() > 1 ? "in several" : "in one");
				this.seen.add(unit.isHidden() ? "hidden" : unit.isDead() ? "dead" : "alive");
				assertEquals(in, this.known.getOrDefault(unit.getTriggerEditorCustomValue(), new TreeSet<>()), "step "
						+ simulation.getGameTurnTick() + ", unit " + unit.getTriggerEditorCustomValue() + (unit.isDead() ? " dead" : "")
						+ (unit.isHidden() ? " hidden" : ""));
			}
		}
	}

	/** The last two move a unit between two events that were waiting for it. */
	static IntStream seeds() {
		return IntStream.concat(IntStream.range(0, Integer.getInteger("regions.seeds", 12)), IntStream.of(363, 570));
	}

	@ParameterizedTest
	@MethodSource("seeds")
	void theScriptKnowsWhereEachIs(final int seed) throws IOException {
		final Set<String> seen = new TreeSet<>();
		final ContinuedGame game = new ContinuedGame(new World(seed, seen));
		game.playTo(END);
		game.close();
		assertTrue(seen.containsAll(
				Arrays.asList("in", "out", "boarded", "in none", "in one", "in several", "alive", "dead", "hidden")), () -> seen.toString());
	}
}
