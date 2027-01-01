package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityTalents;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;

/**
 * Talent Retraining: the hero gives back every talent it chose and gets their points again, as with the script call
 * BlzResetUnitTalents. A unit without talents cannot use it.
 */
public class CAbilityItemTalentRetrain extends AbstractCAbilityItemInstantUse {
	public CAbilityItemTalentRetrain(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.itemretrain;
	}

	@Override
	public boolean checkBeforeQueue(final CSimulation game, final CUnit caster, final int playerIndex,
			final int orderId, final boolean autoOrder, final AbilityTarget target) {
		if ((orderId == getBaseOrderId()) && !isSpellCast()) {
			final CAbilityTalents talents = CAbilityTalents.of(caster);
			if (talents == null) {
				return false;
			}
			useNow(game, caster, () -> {
				game.createTemporarySpellEffectOnUnit(caster, getAlias(), CEffectType.CASTER);
				game.unitSoundEffectEvent(caster, getAlias());
				talents.reset(game, caster);
			});
			return false;
		}
		return true;
	}

	@Override
	protected boolean hasSpellForm() {
		return true;
	}

	@Override
	protected void applySpellEffect(final CSimulation game, final CUnit caster) {
		final CAbilityTalents talents = CAbilityTalents.of(caster);
		if (talents == null) {
			return;
		}
		game.createTemporarySpellEffectOnUnit(caster, getAlias(), CEffectType.CASTER);
		talents.reset(game, caster);
	}

	@Override
	protected void innerCheckCanUse(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final AbilityActivationReceiver receiver) {
		if (CAbilityTalents.of(unit) == null) {
			receiver.activationCheckFailed(
					CommandStringErrorKeys.ONLY_HEROES_THAT_HAVE_LEARNED_SPELLS_NOT_IN_COOLDOWN_CAN_USE_THIS_ITEM);
			return;
		}
		super.innerCheckCanUse(game, unit, playerIndex, orderId, receiver);
	}
}
