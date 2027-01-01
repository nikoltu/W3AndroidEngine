package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.darkranger;


import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderGenericActive;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;

public class CAbilityCharm extends CAbilityTargetSpellBase {
	private static final War3ID ITEM_COMMAND = War3ID.fromString("AIco");

	private int maximumCreepLevel;

	public CAbilityCharm(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.maximumCreepLevel = worldEditorAbility.getFieldAsInteger(AbilityFields.DATA_A + level, 0);
	}

	@Override
	public int getBaseOrderId() {
		// Measured: the item version answers only to its own order id, not to "charm".
		return ITEM_COMMAND.equals(getCode()) ? OrderIds.itemcommand : OrderIds.charm;
	}

	@Override
	protected void innerCheckCanTarget(final CSimulation game, final CUnit unit, final int orderId,
			final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		final CUnit targetUnit = target.visit(AbilityTargetVisitor.UNIT);
		if (targetUnit != null) {
			if (targetUnit.getUnitType().getLevel() <= maximumCreepLevel) {
				super.innerCheckCanTarget(game, unit, orderId, target, receiver);
			}
			else {
				receiver.targetCheckFailed(CommandStringErrorKeys.THAT_CREATURE_IS_TOO_POWERFUL);
			}
		}
		else {
			receiver.targetCheckFailed(CommandStringErrorKeys.MUST_TARGET_A_UNIT_WITH_THIS_ACTION);
		}
	}

	@Override
	protected boolean isStoppedBySpellShield() {
		return true;
	}

	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit unit, final AbilityTarget target) {
		simulation.createTemporarySpellEffectOnUnit(unit, getAlias(), CEffectType.CASTER);
		final CUnit targetUnit = target.visit(AbilityTargetVisitor.UNIT);
		simulation.createTemporarySpellEffectOnUnit(targetUnit, getAlias(), CEffectType.TARGET);
		targetUnit.changeOwner(simulation, unit.getPlayerIndex(), true);
		targetUnit.markTakenBySpell(simulation);
		targetUnit.fireStopOrderEvents(simulation);
		fireOffOrderEvents(simulation, targetUnit);
		return false;
	}

	/** Measured: a taken unit with Defend tells of undefend right after its stop, as one that a script pauses does. */
	public static void fireOffOrderEvents(final CSimulation simulation, final CUnit taken) {
		// Collected first: a script may change the abilities in the events.
		final List<COrderNoTarget> orders = new ArrayList<>();
		for (final CAbility ability : taken.getAbilities()) {
			if ((ability instanceof final CAbilityAbilityBuilderGenericActive active) && !active.isSwitchedOffByEffect()) {
				final int orderId = active.getOrderWhenDisabled(simulation, taken);
				if (orderId != 0) {
					orders.add(new COrderNoTarget(taken.getPlayerIndex(), ability.getHandleId(), orderId, false));
				}
			}
		}
		for (final COrderNoTarget order : orders) {
			if (!taken.isDead() && !taken.isRemovedFromGame()) {
				taken.fireOrderEvents(simulation, order);
			}
		}
	}

	public int getMaximumCreepLevel() {
		return maximumCreepLevel;
	}

}
