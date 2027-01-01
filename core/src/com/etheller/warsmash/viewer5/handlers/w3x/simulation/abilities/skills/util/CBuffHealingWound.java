package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/** A wound that lowers what heals, life drains and regeneration give the unit (Orb of Fire of version 3.0). */
public class CBuffHealingWound extends CBuffTimed {
	private final float healingMultiplier;

	public CBuffHealingWound(final int handleId, final War3ID alias, final float duration,
			final float healingMultiplier) {
		super(handleId, alias, alias, duration);
		this.healingMultiplier = healingMultiplier;
	}

	@Override
	protected void onBuffAdd(final CSimulation game, final CUnit unit) {
		unit.setWoundHealingFactor(this.healingMultiplier);
	}

	@Override
	protected void onBuffRemove(final CSimulation game, final CUnit unit) {
		unit.setWoundHealingFactor(1f);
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
