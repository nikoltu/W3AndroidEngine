package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUpgradeData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CBuildingPathingType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;

/** Two players with a town and heroes, for tests outside this package of what a watcher of the game is shown. */
public abstract class WatchedTestWorld extends HeroTestWorld {
	protected static final War3ID BARRACKS = War3ID.fromString("hbar");
	protected static final War3ID FARM = War3ID.fromString("hhou");
	protected static final War3ID TOWN_HALL = HALL;
	protected static final War3ID KEEP = War3ID.fromString("hkee");
	protected static final War3ID FOOTMEN = FOOTMAN;
	protected static final War3ID KNIGHTS = KNIGHT;
	protected static final War3ID HERO = PALADIN;
	protected static final War3ID HERO_ALTAR = ALTAR;
	protected static final War3ID SWORDS = War3ID.fromString("Rhme");
	/** Steps that each building, unit, research and revival takes. */
	protected static final int WORK = 10 * SECOND;
	private int placed;

	private static final class Upgrades extends CUpgradeData {
		private CUpgradeType swords;

		private Upgrades() {
			super(null, null, null, 1);
		}

		@Override
		public CUpgradeType getType(final War3ID typeId) {
			return typeId.equals(SWORDS) ? this.swords : null;
		}
	}

	@BeforeEach
	void watchedGame() {
		for (final War3ID id : new War3ID[] { BARRACKS, FARM, HALL, KEEP }) {
			type(id, true, 0, 0, 0);
			TestObjects.set(this.types.get(id), "maxLife", 1000);
			TestObjects.set(this.types.get(id), "preventedPathingTypes", EnumSet.noneOf(CBuildingPathingType.class));
			TestObjects.set(this.types.get(id), "requiredPathingTypes", EnumSet.noneOf(CBuildingPathingType.class));
		}
		for (final War3ID id : new War3ID[] { BARRACKS, FARM, HALL, KEEP, FOOTMAN, KNIGHT, PALADIN }) {
			TestObjects.set(this.types.get(id), "buildTime", WORK / SECOND);
		}
		final Upgrades upgrades = new Upgrades();
		upgrades.swords = TestObjects.allocate(CUpgradeType.class);
		TestObjects.set(upgrades.swords, "typeId", SWORDS);
		TestObjects.set(upgrades.swords, "timeBase", WORK / SECOND);
		TestObjects.set(upgrades.swords, "levelData", new ArrayList<>());
		TestObjects.set(this.game, "upgradeData", upgrades);
		plays(0, CMapControl.USER);
		plays(1, CMapControl.COMPUTER);
	}

	protected void plays(final int player, final CMapControl controller) {
		player(player).setController(controller);
		player(player).setSlotState(CPlayerSlotState.PLAYING);
	}

	protected CSimulation game() {
		return this.game;
	}

	protected CUnit place(final War3ID type, final int owner) {
		final CUnit unit = unit(type, owner, 512 + (512 * (this.placed % 14)), 512 + (512 * (this.placed / 14)));
		this.placed++;
		run(1);
		return unit;
	}

	protected CUnit site(final War3ID type, final int owner) {
		final CUnit building = place(type, owner);
		building.setConstructing(true);
		return building;
	}

	protected void steps(final int count) {
		run(count);
	}

	protected void train(final CUnit building, final War3ID type) {
		building.queueTrainingUnit(this.game, type);
	}

	protected void research(final CUnit building, final War3ID upgrade) {
		CUnitProduction.queueResearch(building, this.game, upgrade);
	}

	/** Sets how far the front of the queue or the building is. */
	protected void worked(final CUnit building, final float share) {
		TestObjects.set(TestObjects.get(building, "production"), "constructionProgress",
				(share * WORK) / SECOND);
	}

	/** Its handle names no unit any more, while what refers to it stays. */
	protected void forget(final CUnit unit) {
		((Map<?, ?>) TestObjects.get(this.game, "handleIdToUnit")).remove(unit.getHandleId());
	}

	protected void setUpkeep(final int... foodUsed) {
		TestObjects.set(this.game.getGameplayConstants(), "upkeepUsage", foodUsed);
	}

	protected long stateOfGame() {
		return (31 * checksum()) + SimulationChecksum.compute(this.game);
	}
}
