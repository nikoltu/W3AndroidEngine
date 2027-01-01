package com.etheller.warsmash.viewer5.handlers.w3x.simulation.region;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.save.ScriptedGame;

/** A region is the set of cells its rects and cells touch; which points, units and enter events that makes. */
class RegionCellsTest {
	private static final int CELLS = 128;
	/** A cell border away from the edge of the map; all places are told from here. */
	private static final float BASE = 1024;

	private CRegionManager manager;
	private CRegion region;

	@BeforeEach
	void begin() throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = CELLS;
		wpm.getSize()[1] = CELLS;
		wpm.setPathing(new short[CELLS * CELLS]);
		this.manager = new CRegionManager(new Rectangle(0, 0, CELLS * 32f, CELLS * 32f),
				new PathingGrid(wpm, new float[] { 0, 0 }));
		this.region = new CRegion();
	}

	private static Rectangle rect(final float minX, final float minY, final float maxX, final float maxY) {
		return new Rectangle(BASE + minX, BASE + minY, maxX - minX, maxY - minY);
	}

	private boolean has(final float x, final float y) {
		return this.region.contains(BASE + x, BASE + y, this.manager);
	}

	/** The first and the last point inside each stretch, along x or along y at the other coordinate. */
	private List<Float> inside(final boolean alongX, final float other) {
		final List<Float> found = new ArrayList<>();
		boolean before = false;
		for (float at = -600; at <= 600; at += 0.25f) {
			final boolean now = alongX ? has(at, other) : has(other, at);
			if (now != before) {
				found.add(now ? at : at - 0.25f);
			}
			before = now;
		}
		return found;
	}

	@Test
	void clearingOneOfTwoRectsTakesWhatTheyShareToo() {
		this.region.addRect(rect(0, 0, 150, 90), this.manager);
		this.region.addRect(rect(100, 0, 300, 90), this.manager);
		assertEquals(Arrays.asList(0f, 319.75f), inside(true, 50));
		this.region.clearRect(rect(100, 0, 300, 90), this.manager);
		assertEquals(Arrays.asList(0f, 95.75f), inside(true, 50), "only what the first has alone");
	}

	@Test
	void aRectAddedTwiceIsClearedOnce() {
		this.region.addRect(rect(0, 0, 150, 90), this.manager);
		this.region.addRect(rect(0, 0, 150, 90), this.manager);
		this.region.clearRect(rect(0, 0, 150, 90), this.manager);
		for (float y = -40; y < 150; y += 16) {
			assertEquals(List.of(), inside(true, y));
		}
	}

	@Test
	void aCellClearedFromARectOverItLeavesTheRest() {
		this.region.addCell(BASE + 50, BASE + 50, this.manager);
		this.region.addRect(rect(0, 0, 95, 95), this.manager);
		this.region.clearCell(BASE + 50, BASE + 50, this.manager);
		assertEquals(Arrays.asList(0f, 31.75f, 64f, 95.75f), inside(true, 50));
		assertEquals(Arrays.asList(0f, 31.75f, 64f, 95.75f), inside(false, 50));
		assertEquals(Arrays.asList(0f, 95.75f), inside(true, 10));
		assertEquals(Arrays.asList(0f, 95.75f), inside(true, 80));
	}

	/** The cell that begins where a rect ends belongs to it. */
	@Test
	void aRectOnCellBordersTakesTheCellAfterIt() {
		this.region.addRect(rect(-96, -96, 96, 96), this.manager);
		assertEquals(Arrays.asList(-96f, 127.75f), inside(true, 0));
		assertEquals(Arrays.asList(-96f, 127.75f), inside(false, 0));
	}

	@Test
	void aRectEndingInsideACellTakesAllOfTheCell() {
		for (final float maxX : new float[] { 32, 40, 63 }) {
			for (final float maxY : new float[] { 0, 10, 31 }) {
				this.region = new CRegion();
				this.region.addRect(rect(0, 0, maxX, maxY), this.manager);
				assertEquals(Arrays.asList(0f, 63.75f), inside(true, 0), maxX + "," + maxY);
				assertEquals(Arrays.asList(0f, 31.75f), inside(false, 0), maxX + "," + maxY);
			}
		}
	}

	@Test
	void theGapBetweenTwoRectsIsOutside() {
		this.region.addRect(rect(-200, 0, -100, 90), this.manager);
		this.region.addRect(rect(100, 0, 200, 90), this.manager);
		assertEquals(Arrays.asList(-224f, -96.25f, 96f, 223.75f), inside(true, 50));
	}

	private static final String[] NATIVES = { "type region extends agent", "type rect extends agent",
			"native CreateRegion takes nothing returns region", "native RegionAddRect takes region r, rect q returns nothing",
			"native Rect takes real a, real b, real c, real d returns rect",
			"native IsUnitInRegion takes region r, unit u returns boolean",
			"native TriggerRegisterEnterRegion takes trigger t, region r, boolexpr f returns event",
			"native GetEnteringUnit takes nothing returns unit", "native GetUnitTypeId takes unit u returns integer",
			"native CreateUnit takes player p, integer id, real x, real y, real f returns unit",
			"native SetUnitX takes unit u, real x returns nothing" };

	private static List<String> told(final int steps, final String... script) throws IOException {
		final List<String> lines = new ArrayList<>(Arrays.asList(NATIVES));
		lines.addAll(Arrays.asList(script));
		try (ScriptedGame scripted = new ScriptedGame(new ScriptedGame.Data()
				.units("[x001]", ScriptedGame.FIGHTER, "[x002]", ScriptedGame.FIGHTER)
				.script(lines.toArray(new String[0])))) {
			scripted.playTo(steps);
			final List<String> told = new ArrayList<>();
			scripted.said().forEach((said) -> told.add(said.substring(said.indexOf(' ') + 1)));
			return told;
		}
	}

	@Test
	void aUnitIsWhereItsCentreIs() throws IOException {
		final List<String> told = told(2, "function Look takes region r, unit u, real x returns nothing",
				"call SetUnitX(u, x)", "if IsUnitInRegion(r, u) then", "call Say(\"in\")", "else", "call Say(\"out\")", "endif",
				"endfunction", "function main takes nothing returns nothing", "local region r = CreateRegion()",
				"local unit u = CreateUnit(Player(0), 'x001', 1000, 1000, 0)",
				"call RegionAddRect(r, Rect(1024, 960, 1124, 1100))", "call Look(r, u, 1023)", "call Look(r, u, 1024)",
				"call Look(r, u, 1124)", "call Look(r, u, 1140)", "call Look(r, u, 1151)", "call Look(r, u, 1152)",
				"call Look(r, u, 1160)", "endfunction");
		assertEquals(Arrays.asList("out", "in", "in", "in", "in", "out", "out"), told);
	}

	/** Peasants made by the first trigger, where the others of the same place, another place and all of the map see them. */
	private static List<String> peasantsSeen(final String... made) throws IOException {
		final List<String> script = new ArrayList<>(Arrays.asList("globals", "integer array seen", "endglobals",
				"function Count takes integer i returns nothing", "if GetUnitTypeId(GetEnteringUnit()) == 'x002' then",
				"set seen[i] = seen[i] + 1", "endif", "endfunction", "function First takes nothing returns nothing",
				"call Count(1)", "if GetUnitTypeId(GetEnteringUnit()) == 'x001' then"));
		script.addAll(Arrays.asList(made));
		script.addAll(Arrays.asList("endif", "endfunction"));
		for (int i = 2; i <= 4; i++) {
			script.addAll(Arrays.asList("function Other" + i + " takes nothing returns nothing", "call Count(" + i + ")",
					"endfunction"));
		}
		script.addAll(Arrays.asList("function Watch takes region r, code c returns nothing", "local trigger t = CreateTrigger()",
				"call TriggerRegisterEnterRegion(t, r, null)", "call TriggerAddAction(t, c)", "endfunction",
				"native TimerStart takes timer t, real r, boolean p, code c returns nothing",
				"native CreateTimer takes nothing returns timer", "function Tell takes nothing returns nothing",
				"call Say(I2S(seen[1]) + \" \" + I2S(seen[2]) + \" \" + I2S(seen[3]) + \" \" + I2S(seen[4]))", "endfunction",
				"function main takes nothing returns nothing", "local region place = CreateRegion()",
				"local region all = CreateRegion()", "local region elsewhere = CreateRegion()",
				"call RegionAddRect(place, Rect(1024, 1024, 1500, 1500))", "call RegionAddRect(all, Rect(500, 500, 3500, 3500))",
				"call RegionAddRect(elsewhere, Rect(2048, 2048, 2500, 2500))", "call Watch(place, function First)",
				"call Watch(place, function Other2)", "call Watch(all, function Other3)",
				"call Watch(elsewhere, function Other4)", "call CreateUnit(Player(0), 'x001', 1200, 1200, 0)",
				"call TimerStart(CreateTimer(), 1, false, function Tell)", "endfunction"));
		return told(30, script.toArray(new String[0]));
	}

	private static final String HERE = "call CreateUnit(Player(0), 'x002', 1300, 1300, 0)";
	private static final String ELSEWHERE = "call CreateUnit(Player(0), 'x002', 2300, 2300, 0)";

	@Test
	void theTriggerThatMakesAUnitDoesNotSeeItEnter() throws IOException {
		assertEquals(List.of("0 1 1 0"), peasantsSeen(HERE));
	}

	@Test
	void aUnitMadeElsewhereIsSeenThere() throws IOException {
		assertEquals(List.of("0 0 1 1"), peasantsSeen(ELSEWHERE));
		assertEquals(List.of("0 1 2 1"), peasantsSeen(HERE, ELSEWHERE));
	}
}
