package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.inventory;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerScore;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetItemVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetStillAliveVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CAbstractRangedBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

public class CBehaviorGetItem extends CAbstractRangedBehavior {
	private final CAbilityInventory inventory;
	/** The unit has no room for the item: it goes near it and takes nothing. */
	private boolean onlyFollow;
	private boolean walking;

	public CBehaviorGetItem(final CUnit unit, final CAbilityInventory inventory) {
		super(unit);
		this.inventory = inventory;
	}

	public CBehavior reset(CSimulation game, final CItem targetItem) {
		this.onlyFollow = false;
		return innerReset(game, targetItem);
	}

	public CBehavior resetToFollow(final CSimulation game, final CItem targetItem) {
		this.onlyFollow = true;
		this.walking = false;
		return innerReset(game, targetItem);
	}

	@Override
	public boolean isWithinRange(final CSimulation simulation) {
		if (this.onlyFollow) {
			// Measured on 1.29: a unit that stands this near its own edge does not move, one that walks comes until
			// its centre is that near.
			final float range = simulation.getGameplayConstants().getFollowItemRange();
			return this.unit.canReach(this.target,
					this.walking ? Math.max(0, range - this.unit.getUnitType().getCollisionSize()) : range);
		}
		return this.unit.canReach(this.target, simulation.getGameplayConstants().getPickupItemRange());
	}

	@Override
	public void endMove(final CSimulation game, final boolean interrupted) {
	}

	@Override
	public void begin(final CSimulation game) {
	}

	@Override
	public void end(final CSimulation game, final boolean interrupted) {
	}

	@Override
	public int getHighlightOrderId() {
		return OrderIds.getitem;
	}

	@Override
	protected CBehavior update(final CSimulation simulation, final boolean withinFacingWindow) {
		if (!this.unit.getAbilities().contains(this.inventory)) {
			// The unit changed on its way into a form without this inventory.
			return this.unit.pollNextOrderBehavior(simulation);
		}
		final CItem targetItem = this.target.visit(AbilityTargetItemVisitor.INSTANCE);
		endWalkToTarget(simulation);
		if (this.onlyFollow) {
			return this.unit.pollNextOrderBehavior(simulation);
		}
		if (this.inventory.giveItem(simulation, this.unit, targetItem, true) != -1) {
			// Measured: items picked up count for the score, items a script gives do not.
			simulation.getPlayer(this.unit.getPlayerIndex()).addScore(CPlayerScore.ITEMS_GAINED, 1);
		}
		if ((this.unit.getCurrentBehavior() != this) || (this.target != targetItem)) {
			// The unit casts the spell of a power up, or has a new order of a script from the pick up event.
			return this.unit.getCurrentBehavior();
		}
		return this.unit.pollNextOrderBehavior(simulation);
	}

	@Override
	protected CBehavior updateOnInvalidTarget(final CSimulation simulation) {
		return this.unit.pollNextOrderBehavior(simulation);
	}

	@Override
	protected boolean checkTargetStillValid(final CSimulation simulation) {
		// An inventory taken away on the way holds nothing any more, and the item stays where it lies.
		return (this.unit.getInventoryData() == this.inventory)
				&& this.target.visit(AbilityTargetStillAliveVisitor.INSTANCE);
	}

	@Override
	protected void resetBeforeMoving(final CSimulation simulation) {
		this.walking = true;
	}

	@Override
	public boolean interruptable() {
		return true;
	}

	@Override
	public CBehaviorCategory getBehaviorCategory() {
		return CBehaviorCategory.MOVEMENT;
	}

}
