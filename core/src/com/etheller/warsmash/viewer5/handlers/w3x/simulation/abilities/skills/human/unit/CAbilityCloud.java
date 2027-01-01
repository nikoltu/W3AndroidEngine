package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.unit;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityPointTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;

/**
 * Cloud (Dragonhawk Rider): a cloud stays over the target area for the duration and the enemy buildings under it
 * cannot use the attacks it prevents.
 */
public class CAbilityCloud extends CAbilityPointTargetSpellBase {
	private float areaOfEffect;
	private int attacksPrevented;
	private War3ID buffId;
	@SavedDefault("null")
	private War3ID effectId;
	private int channelEndTick;
	@SavedDefault("null")
	private SimulationRenderComponent sound;

	public CAbilityCloud(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.cloudoffog;
	}

	@Override
	public float getUIAreaOfEffect() {
		return this.areaOfEffect > 0 ? this.areaOfEffect : Float.NaN;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.areaOfEffect = worldEditorAbility.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0);
		this.attacksPrevented = worldEditorAbility.getFieldAsInteger(AbilityFields.DATA_A + level, 0);
		this.buffId = AbstractCAbilityTypeDefinition.getBuffId(worldEditorAbility, level);
		this.effectId = AbstractCAbilityTypeDefinition.getEffectId(worldEditorAbility, level);
	}

	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		final float duration = getDuration();
		if (this.effectId == null) {
			this.effectId = AbstractCAbilityTypeDefinition.getEffectId(simulation, getAlias(), getLevel());
		}
		final SimulationRenderComponentModel cloud = simulation.spawnSpellEffectOnPoint(target.getX(),
				target.getY(), 0, isSet(this.effectId) ? this.effectId : getAlias(), CEffectType.EFFECT, 0);
		stopSound();
		if (isSet(this.effectId)) {
			this.sound = simulation.unitLoopSoundEffectEvent(caster, this.effectId);
		}
		final CTimer fade = new CTimer() {
			@Override
			public void onFire(final CSimulation game) {
				cloud.remove();
			}
		};
		fade.setTimeoutTime(duration);
		fade.start(simulation);
		simulation.getWorldCollision().enumUnitsInRange(target.getX(), target.getY(), this.areaOfEffect,
				(enumUnit) -> {
					if (!enumUnit.isUnitAlly(simulation.getPlayer(caster.getPlayerIndex()))
							&& enumUnit.canBeTargetedBy(simulation, caster, false, getTargetsAllowed(),
									new BooleanAbilityTargetCheckReceiver<CWidget>())) {
						enumUnit.raiseSpellEffectHitEvents(simulation, caster, 1);
						final CBuffCloud previous = enumUnit.getFirstAbilityOfType(CBuffCloud.class);
						if (previous != null) {
							enumUnit.remove(simulation, previous);
						}
						enumUnit.add(simulation, new CBuffCloud(simulation.getHandleIdAllocator().createId(),
								this.buffId, duration, this.attacksPrevented));
					}
					return false;
				});
		this.channelEndTick = simulation.getGameTurnTick() + CTimer.wholeSteps(duration);
		return true;
	}

	/** Measured on 1.29: the caster channels as long as the cloud lasts. */
	@Override
	public boolean doChannelTick(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		return simulation.getGameTurnTick() < this.channelEndTick;
	}

	@Override
	public void doChannelEnd(final CSimulation game, final CUnit unit, final AbilityTarget target,
			final boolean interrupted) {
		stopSound();
	}

	private void stopSound() {
		if (this.sound != null) {
			this.sound.remove();
			this.sound = null;
		}
	}

	private static boolean isSet(final War3ID id) {
		return (id != null) && !War3ID.NONE.equals(id);
	}
}
