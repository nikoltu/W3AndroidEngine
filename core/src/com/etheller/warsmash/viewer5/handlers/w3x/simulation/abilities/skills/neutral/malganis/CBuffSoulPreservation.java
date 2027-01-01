package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.malganis;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimed;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

/**
 * Soul Preservation on its target: when the time runs out the unit passes to the caster's player and dies with the
 * caster as its killer. Taken off earlier it has no effect.
 */
public class CBuffSoulPreservation extends CBuffTimed {
	private final CUnit caster;
	private int takeTick;

	public CBuffSoulPreservation(final int handleId, final War3ID alias, final float duration, final CUnit caster) {
		super(handleId, alias, alias, duration);
		this.caster = caster;
	}

	@Override
	protected void onBuffAdd(final CSimulation game, final CUnit unit) {
		this.takeTick = game.getGameTurnTick() + CTimer.wholeSteps(getDurationMax());
	}

	@Override
	public void onTickHeldByPause(final CSimulation game, final CUnit unit) {
		this.takeTick++;
		super.onTickHeldByPause(game, unit);
	}

	@Override
	protected void onBuffRemove(final CSimulation game, final CUnit unit) {
		if (!unit.isDead() && (game.getGameTurnTick() >= this.takeTick)) {
			unit.changeOwner(game, this.caster.getPlayerIndex(), true);
			unit.die(game, this.caster);
		}
	}

	@Override
	public boolean isTimedLifeBar() {
		return false;
	}

	@Override
	public boolean isPositive() {
		return false;
	}
}
