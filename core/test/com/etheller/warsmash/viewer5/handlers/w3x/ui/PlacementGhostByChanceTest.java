package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.StepBenchWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.AbstractCAbilityBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CBuildingPathingType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.BuildOnBuildingIntersector;

/**
 * A ghost anywhere among trees, mines, blight, buildings and units: it has a red cell exactly where the order to build
 * is refused.
 */
class PlacementGhostByChanceTest {
	private static final int MIDDLE = 2048;
	private static final int SEEDS = 40;
	private static final int PLACES = 250;

	/** Cells that nothing walks on, that are only not built on, or that ask for nothing. */
	private static ArgbImage cells(final Random random, final int width, final int height) {
		final int[] cells = new int[width * height];
		for (int i = 0; i < cells.length; i++) {
			final int kind = random.nextInt(8);
			cells[i] = kind == 0 ? 0xFF000000 : kind < 3 ? 0xFF0000FF : 0xFFFF00FF;
		}
		return new ArgbImage(width, height, cells);
	}

	@Test
	void theGhostIsRedWhereTheOrderIsRefused() throws IOException {
		final List<String> faults = new ArrayList<>();
		int refused = 0;
		int free = 0;
		for (int seed = 0; seed < SEEDS; seed++) {
			final Random random = new Random(seed);
			final StepBenchWorld world = new StepBenchWorld();
			final CSimulation game = world.game;
			// The ghost does not tell of a unit the player cannot see.
			game.getPlayer(1).setAlliance(0, CAllianceType.SHARED_VISION, true);
			final CUnit worker = game.createUnit(War3ID.fromString("x005"), 0, MIDDLE, MIDDLE, 0);
			final List<CDestructable> trees = new ArrayList<>();
			for (int i = 0; i < 12; i++) {
				trees.add(world.tree(place(random), place(random)));
			}
			for (int i = 0; i < 3; i++) {
				game.createUnit(StepBenchWorld.TOWER, i % 2, place(random), place(random), 270);
				game.createUnit(StepBenchWorld.SOLDIER, 1, place(random), place(random), 0);
				game.createUnit(StepBenchWorld.SOLDIER, 0, place(random), place(random), 0);
			}
			if (random.nextInt(3) == 0) {
				game.createUnit(War3ID.fromString("x0m1"), 15, place(random), place(random), 270);
			}
			game.setBlight(place(random), place(random), 700, true);
			game.setBlight(place(random), place(random), 200, false);
			game.update();
			final CUnitType type = game.getUnitData().getUnitType(War3ID.fromString("x0b1"));
			final PlacementFootprint footprint = new PlacementFootprint(game, 0, Runnable::run);
			for (int i = 0; i < PLACES; i++) {
				if ((i % 50) == 0) {
					final ArgbImage shape = cells(random, 2 + random.nextInt(9), 2 + random.nextInt(9));
					TestObjects.set(type, "buildingPathingPixelMap", shape);
					TestObjects.set(type, "preventedPathingTypes",
							random.nextBoolean() ? EnumSet.of(CBuildingPathingType.UNBUILDABLE)
									: EnumSet.of(CBuildingPathingType.UNBUILDABLE, CBuildingPathingType.BLIGHTED));
					TestObjects.set(type, "requiredPathingTypes",
							type.getPreventedPathingTypes().contains(CBuildingPathingType.BLIGHTED) || random.nextBoolean()
									? EnumSet.noneOf(CBuildingPathingType.class)
									: EnumSet.of(CBuildingPathingType.BLIGHTED));
					trees.get(random.nextInt(trees.size())).setLife(game, 0);
				}
				final ArgbImage shape = type.getBuildingPathingPixelMap();
				final float x = AbstractCAbilityBuild.roundToBuildGrid(place(random), shape.getWidth());
				final float y = AbstractCAbilityBuild.roundToBuildGrid(place(random), shape.getHeight());
				boolean red = false;
				for (final boolean cell : footprint.at(type, worker, x, y, i, i).blocked) {
					red |= cell;
				}
				final boolean obstructed = AbstractCAbilityBuild.isBuildLocationObstructed(game, type, shape, false, x, y,
						worker, new BuildOnBuildingIntersector());
				if (red != obstructed) {
					faults.add(seed + ": " + shape.getWidth() + "x" + shape.getHeight() + " at " + x + " " + y + " red " + red
							+ " refused " + obstructed + " " + type.getPreventedPathingTypes() + type.getRequiredPathingTypes());
				}
				if (obstructed) {
					refused++;
				}
				else {
					free++;
				}
			}
		}
		assertEquals("", String.join("\n", faults));
		assertTrue((refused > 1000) && (free > 1000), refused + " " + free);
	}

	@Test
	void aBuildingAnOddNumberOfCellsWideMovesWhoStandsOnItsCells() throws IOException {
		final CSimulation game = new StepBenchWorld().game;
		final CUnitType type = game.getUnitData().getUnitType(StepBenchWorld.TOWER);
		final int[] cells = new int[49];
		Arrays.fill(cells, 0xFFFF00FF);
		TestObjects.set(type, "buildingPathingPixelMap", new ArgbImage(7, 7, cells));
		final float middle = AbstractCAbilityBuild.roundToBuildGrid(MIDDLE, 7);
		final CUnit worker = game.createUnit(War3ID.fromString("x005"), 0, MIDDLE + 600, MIDDLE, 0);
		// The cells end 112 from the middle and a soldier is 16 wide to each side.
		final CUnit onTheEdge = game.createUnit(StepBenchWorld.SOLDIER, 0, middle - 122, middle, 0);
		final CUnit beside = game.createUnit(StepBenchWorld.SOLDIER, 0, middle + 134, middle, 0);
		game.update();
		final float edgeX = onTheEdge.getX();
		final float besideX = beside.getX();
		final CUnit tower = game.createUnit(StepBenchWorld.TOWER, 0, middle, middle, 270);
		assertEquals(middle, tower.getX());
		AbstractCAbilityBuild.moveControlledUnitsAside(game, tower, worker);
		assertNotEquals(edgeX, onTheEdge.getX());
		assertEquals(besideX, beside.getX());
	}

	private static float place(final Random random) {
		return (MIDDLE - 700) + random.nextInt(1400);
	}
}
