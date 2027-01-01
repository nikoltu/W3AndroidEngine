package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors;

import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetStillAliveVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * An idle ghost without a weapon (a Shade) on its way to an enemy, in a game saved before 0.7.406: it stops, as nothing
 * makes one go by itself.
 */
public class CBehaviorApproachEnemy extends CAbstractRangedBehavior {
	private boolean turnedAway;

	public CBehaviorApproachEnemy(final CUnit unit) {
		super(unit);
	}

	public CBehavior reset(final CSimulation game, final CUnit enemy) {
		return innerReset(game, enemy);
	}

	@Override
	public boolean isWithinRange(final CSimulation simulation) {
		this.turnedAway = true;
		this.unit.beginBehavior(simulation, this.unit.pollNextOrderBehavior(simulation), true);
		return true;
	}

	@Override
	protected CBehavior update(final CSimulation simulation, final boolean withinFacingWindow) {
		if (this.turnedAway) {
			this.turnedAway = false;
			return this.unit.getCurrentBehavior();
		}
		this.unit.getUnitAnimationListener().playAnimation(false, PrimaryTag.STAND, SequenceUtils.EMPTY, 1.0f, false);
		return this;
	}

	@Override
	protected CBehavior updateOnInvalidTarget(final CSimulation simulation) {
		if (this.turnedAway) {
			this.turnedAway = false;
			return this.unit.getCurrentBehavior();
		}
		return this.unit.pollNextOrderBehavior(simulation);
	}

	@Override
	protected boolean checkTargetStillValid(final CSimulation simulation) {
		return this.target.visit(AbilityTargetStillAliveVisitor.INSTANCE) && !((CUnit) this.target).isRemovedFromGame()
				&& ((CUnit) this.target).isVisible(simulation, this.unit.getPlayerIndex());
	}

	@Override
	protected void resetBeforeMoving(final CSimulation simulation) {
	}

	@Override
	public void begin(final CSimulation game) {
	}

	@Override
	public void end(final CSimulation game, final boolean interrupted) {
	}

	@Override
	public void endMove(final CSimulation game, final boolean interrupted) {
	}

	@Override
	public boolean interruptable() {
		return true;
	}

	@Override
	public int getHighlightOrderId() {
		return OrderIds.stop;
	}

	@Override
	public CBehaviorCategory getBehaviorCategory() {
		return CBehaviorCategory.MOVEMENT;
	}
}
