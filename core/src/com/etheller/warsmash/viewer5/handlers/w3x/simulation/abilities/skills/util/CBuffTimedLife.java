package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

public class CBuffTimedLife extends CBuffTimed {
	/** Seen on 1.29: what the time bar says for the code most maps give UnitApplyTimedLife, which no data file has. */
	public static final String NAMELESS_LABEL = "Timed Life";
	private static final War3ID NAMELESS = War3ID.fromString("BTLF");

	private final boolean explode;

	private final boolean summon;
	private boolean replaced;

	public CBuffTimedLife(final int handleId, final War3ID alias, final float duration, boolean explode) {
		this(handleId, alias, duration, explode, true);
	}

	/**
	 * A non-summon timed life (UnitApplyTimedLife) leaves the unit's food alone.
	 */
	public CBuffTimedLife(final int handleId, final War3ID alias, final float duration, final boolean explode,
			final boolean summon) {
		super(handleId, alias, alias, duration);
		this.explode = explode;
		this.summon = summon;
	}

	@Override
	protected void onBuffAdd(final CSimulation game, final CUnit unit) {
		if (this.explode) {
			unit.setExplodesOnDeath(true);
			unit.setExplodesOnDeathBuffId(getAlias());
		}

		if (this.summon) {
			final CPlayer player = game.getPlayer(unit.getPlayerIndex());
			player.setUnitFoodMade(unit, 0);
			game.getPlayer(unit.getPlayerIndex()).setUnitFoodUsed(unit, 0);
		}
	}

	public static boolean isNamelessTimedLife(final War3ID alias) {
		return NAMELESS.equals(alias);
	}

	public void markReplaced() {
		this.replaced = true;
	}

	@Override
	protected void onBuffRemove(final CSimulation game, final CUnit unit) {
		if (!this.replaced) {
			if (unit.isAnimatedCorpse() && !unit.isDead()) {
				// Measured on 1.29: a unit of Animate Dead vanishes when the spell ends, but dies like others when killed.
				unit.setExplodesOnDeath(true);
				unit.setExplodesOnDeathBuffId(getAlias());
			}
			unit.kill(game);
		}
	}

	@Override
	public boolean isTimedLifeBar() {
		return true;
	}
}
