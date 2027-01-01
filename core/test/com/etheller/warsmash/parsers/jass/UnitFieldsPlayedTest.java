package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.interpreter.ast.function.ConvertedConstant;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/** What the fields of a unit's type do in the game once a script gives them to one unit. */
class UnitFieldsPlayedTest {
	private static final float X = 512;
	private static final float Y = 512;

	private final NativeTestWorld world = new NativeTestWorld();
	private final CUnit unit = unit();
	private final CUnit other = unit();

	UnitFieldsPlayedTest() throws Exception {
	}

	private CUnit unit() {
		return this.world.game.createUnit(War3ID.fromString("x001"), 0, X, Y, 0);
	}

	private JassValue call(final String name, final String field, final JassValue... value) {
		final JassValue[] arguments = new JassValue[2 + value.length];
		arguments[0] = new HandleJassValue(null, this.unit);
		arguments[1] = new HandleJassValue(null, new ConvertedConstant("unitfield", War3ID.fromString(field).getValue()));
		System.arraycopy(value, 0, arguments, 2, value.length);
		return this.world.program.getJassNativeManager().getUndeclaredNative(name).call(Arrays.asList(arguments),
				this.world.program.getGlobalScope(), null);
	}

	private float sight(final CUnit unit) {
		return unit.getCurrentSightRadius(this.world.game);
	}

	private void run(final int seconds) {
		for (int i = 0; i < (seconds * 50); i++) {
			this.world.game.update();
		}
	}

	@Test
	void theSightRadiusIsHowFarTheUnitSees() {
		run(1);
		final float before = sight(this.other);
		call("BlzSetUnitRealField", "usir", RealJassValue.of(before + 300));
		assertEquals(before + 300,
				call("BlzGetUnitRealField", "usir").visit(RealJassValueVisitor.getInstance()).floatValue(), 0.01f);
		assertTrue(sight(this.unit) < (before + 300));
		run(4);
		assertEquals(before + 300, sight(this.unit), 0.01f);
		assertEquals(before, sight(this.other), 0.01f);
		// what an item adds comes on top
		this.unit.addSightBonus(100);
		assertEquals(before + 400, sight(this.unit), 0.01f);
	}

	@Test
	void theOccluderHeightIsHowHighABuildingStandsInTheWay() {
		final PathingGrid grid = this.world.game.getPathingGrid();
		call("BlzSetUnitRealField", "uocc", RealJassValue.of(256));
		assertEquals(0, height(grid));
		final int[] walls = new int[64];
		Arrays.fill(walls, 0xFFFF00FF);
		final ArgbImage ground = new ArgbImage(8, 8, walls);
		this.unit.regeneratePathingInstance(this.world.game, ground);
		assertEquals(2, height(grid));
		call("BlzSetUnitRealField", "uocc", RealJassValue.of(384));
		assertEquals(3, height(grid));
		call("BlzSetUnitRealField", "uocc", RealJassValue.of(0));
		assertEquals(0, height(grid));
	}

	private static int height(final PathingGrid grid) {
		return grid.getOccluderLevels(grid.getFogOfWarIndexX(X), grid.getFogOfWarIndexY(Y));
	}

	@Test
	void theTurnTableIsHowFastTheModelTurns() {
		run(1);
		call("BlzSetUnitIntegerField", "uori", IntegerJassValue.of(8));
		this.unit.setFacing(90);
		this.other.setFacing(90);
		for (int i = 0; i < 4; i++) {
			this.world.game.update();
		}
		final float turned = this.unit.getDrawnFacing(this.world.game);
		assertTrue(Math.abs(turned - this.other.getDrawnFacing(this.world.game)) > 0.5f, turned + " degrees");
	}

	@Test
	void theSelectionCircleLiesOnTheWater() {
		assertFalse(RenderUnit.isSelectionCircleAboveWater(this.unit));
		call("BlzSetUnitBooleanField", "usew", BooleanJassValue.of(true));
		assertTrue(RenderUnit.isSelectionCircleAboveWater(this.unit));
		assertFalse(RenderUnit.isSelectionCircleAboveWater(this.other));
	}

	@Test
	void thePictureIsToldWhatItShows() {
		final int before = this.world.renderEvents;
		call("BlzSetUnitRealField", "umxp", RealJassValue.of(20));
		call("BlzSetUnitIntegerField", "uept", IntegerJassValue.of(4));
		call("BlzSetUnitBooleanField", "ushr", BooleanJassValue.of(true));
		call("BlzSetUnitStringField", "uubs", new StringJassValue("HMED"));
		assertEquals(before + 4, this.world.renderEvents);
	}
}
