package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.lich;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAreaTargetVisibility;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityWispHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityPointTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CWeaponSoundTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponent;

/**
 * Death and Decay: while channeled, each unit in the area, of any owner, loses a share of its maximum life every
 * second to a clock of its own (buildings scaled by the building reduction), and the trees in the area are destroyed.
 * What it looks and sounds like is in its effect object (XUdd), whose model shows one small patch of decay: the area is
 * covered by waves of them.
 */
public class CAbilityDeathAndDecay extends CAbilityPointTargetSpellBase {
	private float maxLifeFractionPerSecond;
	private static final float INTERVAL = 1f;
	private static final float FIRST_TREE_PULSE_DELAY = 0.3125f;
	private static final float ART_RING = 0.5f;
	private static final float ART_SCATTER = 0.4f;
	/** A wave of more patches than this puts one of them in the middle instead of on the ring. */
	private static final int ART_RING_ONLY = 5;

	private float buildingFactor;
	private float areaOfEffect;
	private int channelEndTick;
	private int nextPulseTick;
	@SavedDefault("null")
	private War3ID effectId;
	@SavedDefault("0")
	private int nextArtTick;
	@SavedDefault("null")
	private SimulationRenderComponent sound;
	private final Map<CUnit, Integer> nextHitTicks = new LinkedHashMap<>();

	public CAbilityDeathAndDecay(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.deathanddecay;
	}

	@Override
	public float getUIAreaOfEffect() {
		return this.areaOfEffect > 0 ? this.areaOfEffect : Float.NaN;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.maxLifeFractionPerSecond = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.buildingFactor = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
		this.areaOfEffect = worldEditorAbility.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0);
		this.effectId = AbstractCAbilityTypeDefinition.getEffectId(worldEditorAbility, level);
	}

	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		final int tick = simulation.getGameTurnTick();
		this.channelEndTick = tick + ticks(getDuration());
		this.nextPulseTick = tick + ticks(FIRST_TREE_PULSE_DELAY);
		this.nextHitTicks.clear();
		// A unit steps out when its own first hit has hurt it.
		simulation.getHarmfulAreas().add(simulation, caster, target.getX(), target.getY(), this.areaOfEffect, 0,
				getDuration(), true);
		simulation.createTemporarySpellEffectOnUnit(caster, getAlias(), CEffectType.CASTER);
		stopSound();
		beginArt(simulation, caster);
		if (isSet(this.effectId)) {
			spawnArtWave(simulation, target, tick);
		}
		return true;
	}

	@Override
	public boolean doChannelTick(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		final int tick = simulation.getGameTurnTick();
		if (tick >= this.channelEndTick) {
			return false;
		}
		if (this.effectId == null) {
			beginArt(simulation, caster);
		}
		if (isSet(this.effectId) && (tick >= this.nextArtTick)) {
			spawnArtWave(simulation, target, tick);
		}
		hitUnits(simulation, caster, target, tick);
		if (tick >= this.nextPulseTick) {
			this.nextPulseTick = tick + ticks(INTERVAL);
			simulation.getWorldCollision().enumDestructablesInRange(target.getX(), target.getY(), this.areaOfEffect,
					(enumDest) -> {
						if (enumDest.canBeTargetedBy(simulation, caster, CAbilityWispHarvest.TREE_ALIVE_TYPE_ONLY)) {
							enumDest.setLife(simulation, 0);
						}
						return false;
					});
		}
		return true;
	}

	/**
	 * Two ten sided dice patches, spread evenly round a circle half the radius wide from a random angle and each moved
	 * a little off it; the next wave comes within a second. The draws are the art's own, so that what is only seen does
	 * not move the game's random numbers.
	 */
	private void spawnArtWave(final CSimulation simulation, final AbilityTarget target, final int tick) {
		final Random random = new Random((getHandleId() * 31L) + tick);
		int count = 2 + random.nextInt(10) + random.nextInt(10);
		if (count > ART_RING_ONLY) {
			count--;
			spawnArt(simulation, target.getX(), target.getY(), random);
		}
		final double start = random.nextDouble() * 2 * StrictMath.PI;
		final float ring = this.areaOfEffect * ART_RING;
		for (int i = 0; i < count; i++) {
			final double angle = start + ((2 * StrictMath.PI * i) / count);
			spawnArt(simulation, target.getX() + (ring * (float) StrictMath.cos(angle)),
					target.getY() + (ring * (float) StrictMath.sin(angle)), random);
		}
		this.nextArtTick = tick + Math.max(1, ticks(random.nextFloat()));
	}

	private void spawnArt(final CSimulation simulation, final float x, final float y, final Random random) {
		final float scatter = this.areaOfEffect * ART_SCATTER;
		simulation.spawnSpellEffectOnPoint(x + ((random.nextFloat() - 0.5f) * scatter),
				y + ((random.nextFloat() - 0.5f) * scatter), 0, this.effectId, CEffectType.EFFECT, 0).remove();
	}

	private void beginArt(final CSimulation simulation, final CUnit caster) {
		if (this.effectId == null) {
			this.effectId = AbstractCAbilityTypeDefinition.getEffectId(simulation, getAlias(), getLevel());
		}
		if (isSet(this.effectId)) {
			this.sound = simulation.unitLoopSoundEffectEvent(caster, this.effectId);
		}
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

	/** Measured: a unit's first hit comes at random within a second of its entering the area, then one every second. */
	private void hitUnits(final CSimulation simulation, final CUnit caster, final AbilityTarget target,
			final int tick) {
		final Set<CUnit> inArea = new LinkedHashSet<>();
		simulation.getWorldCollision().enumUnitsInRange(target.getX(), target.getY(), this.areaOfEffect,
				(enumUnit) -> {
					if (enumUnit.canBeAreaTargetedBy(simulation, caster, CAreaTargetVisibility.ANY,
							getTargetsAllowed())) {
						inArea.add(enumUnit);
					}
					return false;
				});
		this.nextHitTicks.keySet().retainAll(inArea);
		for (final CUnit unit : inArea) {
			if (!this.nextHitTicks.containsKey(unit)) {
				this.nextHitTicks.put(unit, tick + ticks(simulation.getSeededRandom().nextFloat() * INTERVAL));
			}
		}
		for (final CUnit unit : inArea) {
			final Integer nextHitTick = this.nextHitTicks.get(unit);
			if (nextHitTick == null) {
				// A hit just now ended the channel.
				break;
			}
			if (tick >= nextHitTick) {
				this.nextHitTicks.put(unit, tick + ticks(INTERVAL));
				unit.damage(simulation, caster, DAMAGE_FLAGS, CAttackType.SPELLS, CDamageType.UNIVERSAL,
						CWeaponSoundTypeJass.WHOKNOWS.name(), unit.getMaximumLife() * this.maxLifeFractionPerSecond
								* INTERVAL * (unit.isBuilding() ? this.buildingFactor : 1f));
			}
		}
	}

	@Override
	public void doChannelEnd(final CSimulation game, final CUnit unit, final AbilityTarget target,
			final boolean interrupted) {
		this.nextHitTicks.clear();
		stopSound();
	}

	private static int ticks(final float seconds) {
		return CTimer.ceilSteps(seconds);
	}
}
