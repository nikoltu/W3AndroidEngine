package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.malganis;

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
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;

/**
 * Soul Preservation (Mal'Ganis): works only on units of the Unit ID type. The target gets the buff and, when its time
 * runs out, passes to the caster's player and dies. Measured on 1.29: a creep casts it unasked, on the nearest
 * such unit in reach that has no such buff yet; for a player, the computer included, it is only cast when ordered.
 */
public class CAbilitySoulPreservation extends CAbilityTargetSpellBase {
	private static final int LOOK_INTERVAL_TICKS = 10;
	/** Measured on 1.29: the look after a spell comes this much later. */
	private static final int AFTER_SPELL_TICKS = 8;

	private War3ID preservedUnitId;
	private War3ID buffId;
	private int nextLookTick = -1;

	public CAbilitySoulPreservation(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.preservedUnitId = War3ID
				.fromFieldValue(worldEditorAbility.getFieldAsString(AbilityFields.UNIT_ID + level, 0));
		final War3ID buff = War3ID.fromFieldValue(worldEditorAbility.getFieldAsString(AbilityFields.BUFF + level, 0));
		this.buffId = War3ID.NONE.equals(buff) ? getAlias() : buff;
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.soulpreservation;
	}

	@Override
	protected void innerCheckCanTargetSpell(final CSimulation game, final CUnit unit, final int orderId,
			final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		final CUnit targetUnit = target.visit(AbilityTargetVisitor.UNIT);
		if ((targetUnit == null) || !targetUnit.getTypeId().equals(this.preservedUnitId)) {
			receiver.targetCheckFailed(CommandStringErrorKeys.UNABLE_TO_TARGET_THIS_UNIT);
		}
		else {
			receiver.targetOk(target);
		}
	}

	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		final CUnit targetUnit = target.visit(AbilityTargetVisitor.UNIT);
		if ((targetUnit == null) || targetUnit.isDead()) {
			return false;
		}
		simulation.createTemporarySpellEffectOnUnit(caster, getAlias(), CEffectType.CASTER);
		simulation.createTemporarySpellEffectOnUnit(targetUnit, getAlias(), CEffectType.TARGET);
		final CBuffSoulPreservation present = buffOn(targetUnit);
		if (present != null) {
			targetUnit.remove(simulation, present);
		}
		simulation.unitSoundEffectEvent(targetUnit, this.buffId);
		targetUnit.add(simulation, new CBuffSoulPreservation(simulation.getHandleIdAllocator().createId(), this.buffId,
				getDurationForTarget(targetUnit), caster));
		return false;
	}

	private static CBuffSoulPreservation buffOn(final CUnit unit) {
		for (final CAbility ability : unit.getAbilities()) {
			if (ability instanceof CBuffSoulPreservation) {
				return (CBuffSoulPreservation) ability;
			}
		}
		return null;
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
		if (!game.isNeutralAggressive(unit.getPlayerIndex())) {
			return;
		}
		final int tick = game.getGameTurnTick();
		if (this.nextLookTick < 0) {
			this.nextLookTick = tick + LOOK_INTERVAL_TICKS;
		}
		if ((unit.getCurrentBehavior() != null)
				&& (unit.getCurrentBehavior().getBehaviorCategory() == CBehaviorCategory.SPELL)) {
			this.nextLookTick = tick + AFTER_SPELL_TICKS;
			return;
		}
		if (tick < this.nextLookTick) {
			return;
		}
		this.nextLookTick = tick + LOOK_INTERVAL_TICKS;
		if (unit.isDead() || unit.isHidden() || unit.isPaused() || (this.preservedUnitId == null)) {
			return;
		}
		final int orderId = getBaseOrderId();
		final BooleanAbilityActivationReceiver use = BooleanAbilityActivationReceiver.INSTANCE.reset();
		checkCanUse(game, unit, unit.getPlayerIndex(), orderId, true, use);
		if (!use.isOk()) {
			return;
		}
		final float range = getCastRange();
		final CUnit[] nearest = new CUnit[1];
		game.getWorldCollision().enumUnitsInRange(unit.getX(), unit.getY(), range, other -> {
			if ((other != unit) && !other.isDead() && !other.isHidden() && other.getTypeId().equals(this.preservedUnitId)
					&& (buffOn(other) == null) && unit.canReach(other, range)
					&& ((nearest[0] == null) || (unit.distance(other) < unit.distance(nearest[0])))) {
				nearest[0] = other;
			}
			return false;
		});
		if (nearest[0] == null) {
			return;
		}
		final BooleanAbilityTargetCheckReceiver<CWidget> allowed = BooleanAbilityTargetCheckReceiver.<CWidget>getInstance()
				.reset();
		checkCanTarget(game, unit, unit.getPlayerIndex(), orderId, true, nearest[0], allowed);
		if (allowed.isTargetable()) {
			unit.order(game, orderId, nearest[0], true);
		}
	}
}
