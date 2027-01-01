package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

public class CBuffStun extends CBuffTimed {
	private StateModBuff stunBuff;
	/** Whom the order event of the stun names; null when nobody is known. */
	@SavedDefault("null")
	private CUnit sourceUnit;

	public CBuffStun(final int handleId, final War3ID alias, final float duration) {
		super(handleId, alias, alias, duration);
		stunBuff = new StateModBuff(StateModBuffType.STUN, 1);
	}

	public CBuffStun(final int handleId, final War3ID alias, final float duration, final CUnit sourceUnit) {
		this(handleId, alias, duration);
		this.sourceUnit = sourceUnit;
	}

	@Override
	public CUnit getSourceUnit() {
		return this.sourceUnit;
	}

	@Override
	public void onDeath(CSimulation game, CUnit cUnit) {
		super.onDeath(game, cUnit);
	}

	@Override
	protected void onBuffAdd(final CSimulation game, final CUnit unit) {
		unit.addStateModBuff(stunBuff);
		unit.computeUnitState(game, stunBuff.getBuffType());
	}

	@Override
	protected void onBuffRemove(final CSimulation game, final CUnit unit) {
		unit.removeStateModBuff(stunBuff);
		unit.computeUnitState(game, stunBuff.getBuffType());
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
