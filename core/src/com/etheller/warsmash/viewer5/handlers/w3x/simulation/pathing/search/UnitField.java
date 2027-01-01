package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.FootprintUnits;

/** The places of a ground unit or a ship on the map as it is: the terrain, buildings and trees, and the units that stand. */
public final class UnitField implements LocalField {
	private PathingGrid grid;
	private CWorldCollision collision;
	private MovementType movementType;
	private int cells;
	private CUnit unit;
	private CUnit target;
	private int tick;
	private int targetX;
	private int targetY;
	private int targetCells;
	/** Kept for the many places of one search; a line has few, and asks for each by itself. */
	private final FootprintUnits gathered = new FootprintUnits();
	private int searches;
	private boolean gathers;
	private TerrainSquares terrain;
	private final Rectangle shipPlace = new Rectangle();

	/**
	 * @param worldCollision where the other units are, or null for a map without units
	 * @param targetUnit     the unit it goes to, which is no obstacle, or null
	 */
	public void set(final PathingGrid pathingGrid, final CWorldCollision worldCollision, final MovementType type,
			final float collisionRadius, final CUnit searchingUnit, final CUnit targetUnit, final int gameTurnTick) {
		this.grid = pathingGrid;
		this.collision = worldCollision;
		this.movementType = type;
		this.cells = PathFootprint.cells(collisionRadius);
		this.unit = searchingUnit;
		this.target = targetUnit;
		this.tick = gameTurnTick;
		this.gathers = false;
		this.terrain = null;
		if (targetUnit != null) {
			this.targetCells = PathFootprint.cells(targetUnit.getUnitType().getCollisionSize());
			this.targetX = PathFootprint.firstCell(pathingGrid.getCellX(targetUnit.getX()), this.targetCells);
			this.targetY = PathFootprint.firstCell(pathingGrid.getCellY(targetUnit.getY()), this.targetCells);
		}
	}

	/**
	 * Gathers the units there are for a search that comes to many places.
	 *
	 * @param squares the squares of the terrain for units of the smaller size
	 */
	void gather(final TerrainSquares squares) {
		this.terrain = squares;
		if ((this.collision != null) && (this.movementType != MovementType.FLOAT)) {
			this.gathers = true;
			this.gathered.prepare(this.grid, this.collision, ++this.searches, this.tick, this.cells, this.movementType);
		}
	}

	/** Lets go of the units of the last search. */
	public void clearUnits() {
		this.unit = null;
		this.target = null;
	}

	@Override
	public boolean isFree(final int cellX, final int cellY) {
		if (this.gathers) {
			return isTerrainFree(cellX, cellY) && !this.gathered.intersects(this.grid.getWorldX(cellX),
					this.grid.getWorldY(cellY), this.unit, this.target);
		}
		if (this.movementType == MovementType.FLOAT) {
			return isTerrainFree(cellX, cellY) && ((this.collision == null)
					|| !isTakenByShip(this.grid.getWorldX(cellX), this.grid.getWorldY(cellY)));
		}
		return isTerrainFree(cellX, cellY) && ((this.collision == null) || !this.collision.intersectsFootprintOtherThan(
				this.grid, this.grid.getWorldX(cellX), this.grid.getWorldY(cellY), this.cells, this.unit, this.target,
				this.movementType, this.tick));
	}

	/** Ships are in each other's way where their collision squares overlap, as when they move. */
	boolean isTakenByShip(final float x, final float y) {
		final Rectangle own = this.unit.getCollisionRectangle();
		if (own == null) {
			this.shipPlace.setSize(0, 0);
		}
		else {
			this.shipPlace.set(own);
		}
		return this.collision.intersectsStandingUnitOtherThan(this.shipPlace.setCenter(x, y), this.unit, this.target,
				this.movementType, this.tick);
	}

	boolean isTerrainFree(final int cellX, final int cellY) {
		final int firstX = PathFootprint.firstCell(cellX, this.cells);
		final int firstY = PathFootprint.firstCell(cellY, this.cells);
		if ((this.terrain != null) && this.terrain.isInOneNode(firstX, firstY, this.cells)) {
			return true;
		}
		for (int y = firstY; y < (firstY + this.cells); y++) {
			for (int x = firstX; x < (firstX + this.cells); x++) {
				if (!this.movementType.isPathable(this.grid.getCellPathing(x, y))) {
					return false;
				}
			}
		}
		return true;
	}

	@Override
	public boolean isAtTarget(final int cellX, final int cellY) {
		if (this.target == null) {
			return false;
		}
		final int firstX = PathFootprint.firstCell(cellX, this.cells);
		final int firstY = PathFootprint.firstCell(cellY, this.cells);
		return (firstX < (this.targetX + this.targetCells)) && (this.targetX < (firstX + this.cells))
				&& (firstY < (this.targetY + this.targetCells)) && (this.targetY < (firstY + this.cells));
	}
}
