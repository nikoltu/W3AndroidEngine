package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.tinker;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAreaTargetVisibility;
import com.etheller.warsmash.util.RandomBounds;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitEnumFunction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityPointTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStun;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CAbilityProjectileListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CWeaponSoundTypeJass;

public class CAbilityClusterRockets extends CAbilityPointTargetSpellBase {
	/** Measured on 1.29: the first hit comes 0.78 to 0.8 s after the cast from 600 as from 750 away. */
	private static final float MISSILE_ARRIVAL_DELAY = 0.8f;
	private static final float PER_ROCKET_DELAY = 0.01f;
	private static final War3ID CLUSTER_ROCKETS = War3ID.fromString("ANcs");
	private static final War3ID CLUSTER_ROCKETS_1 = War3ID.fromString("ANc1");
	private static final War3ID CLUSTER_ROCKETS_2 = War3ID.fromString("ANc2");
	private static final War3ID CLUSTER_ROCKETS_3 = War3ID.fromString("ANc3");
	private final Rectangle recycleRect = new Rectangle();
	private float buildingReduction;
	private float damage;
	private float maximumDamagePerWave;
	private int missileCount;
	private float damageInterval;
	private float effectDuration;
	private float areaOfEffect;
	private int currentWave;
	private int nextWaveTick;
	private int nextMissileTick;
	private int currentMissile;
	private int effectDurationEndTick;
	/** Until when the caster is held; the waves and the stun end by the tick above. */
	@SavedDefault("0")
	private int channelEndTick;
	private int missileLaunchingEndTick;
	private int missileLaunchDurationTicks;
	private War3ID buffId;

	public CAbilityClusterRockets(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.buildingReduction = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_E + level, 0);
		this.damage = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.maximumDamagePerWave = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_D + level, 0);
		this.missileCount = worldEditorAbility.getFieldAsInteger(AbilityFields.DATA_C + level, 0);

		this.damageInterval = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
		this.effectDuration = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_F + level, 0);
		setCastingTime(0); // dont use the casting time field normally
		this.areaOfEffect = worldEditorAbility.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0);
		this.buffId = AbstractCAbilityTypeDefinition.getBuffId(worldEditorAbility, level);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.clusterrockets;
	}

	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit unit, final AbilityTarget target) {
		simulation.createTemporarySpellEffectOnUnit(unit, getAlias(), CEffectType.CASTER);
		final int gameTurnTick = simulation.getGameTurnTick();
		this.currentWave = 0;
		this.currentMissile = 0;
		final int missileTravelTicks = CTimer.ceilSteps(MISSILE_ARRIVAL_DELAY);
		int durationTicks = CTimer.ceilSteps(this.effectDuration);
		this.nextWaveTick = gameTurnTick + missileTravelTicks;
		this.nextMissileTick = gameTurnTick;
		this.effectDurationEndTick = this.nextWaveTick + durationTicks;
		this.channelEndTick = gameTurnTick + CTimer.wholeSteps(channelSeconds());

		final int expectedMissileCount = (int) StrictMath.ceil((this.effectDuration) / PER_ROCKET_DELAY);
		this.missileLaunchingEndTick = gameTurnTick + durationTicks;
		// Without a duration (maps that only want the salvo) all the rockets still go up, spread over the area.
		if ((expectedMissileCount > this.missileCount) || (durationTicks <= 0)) {
			final int shortenedDurationTicks = this.missileCount
					* CTimer.ceilSteps(PER_ROCKET_DELAY);
			this.missileLaunchingEndTick = gameTurnTick + shortenedDurationTicks;
			durationTicks = shortenedDurationTicks;
		}
		this.missileLaunchDurationTicks = durationTicks;
		return true;
	}

	@Override
	public boolean doChannelTick(final CSimulation simulation, final CUnit unit, final AbilityTarget target) {
		final int gameTurnTick = simulation.getGameTurnTick();
		if (gameTurnTick > this.effectDurationEndTick) {
			return gameTurnTick < this.channelEndTick;
		}
		if ((gameTurnTick >= this.nextMissileTick) && (this.currentMissile < this.missileCount)) {
			final Random seededRandom = simulation.getSeededRandom();
			final float elapsedTimeRatio = this.missileLaunchDurationTicks == 0 ? 0 : 1.0f
					- ((this.missileLaunchingEndTick - gameTurnTick) / (float) this.missileLaunchDurationTicks);
			final float targetingAngle = (float) ((unit.angleTo(target) + StrictMath.PI)
					- (elapsedTimeRatio * (StrictMath.PI * 2)));

			final float targetingX = target.getX()
					+ ((float) StrictMath.cos(targetingAngle) * this.areaOfEffect * 0.5f);
			final float targetingY = target.getY()
					+ ((float) StrictMath.sin(targetingAngle) * this.areaOfEffect * 0.5f);
			final float randomAngle = RandomBounds.nextFloat(seededRandom, (float) (StrictMath.PI * 2));
			final float randomDistance = seededRandom.nextFloat() * this.areaOfEffect * 0.25f;
			final float missileLandX = targetingX + ((float) StrictMath.cos(randomAngle) * randomDistance);
			final float missileLandY = targetingY + ((float) StrictMath.sin(randomAngle) * randomDistance);
			final AbilityPointTarget missileLandPoint = new AbilityPointTarget(missileLandX, missileLandY);
			final double angleToLandPoint = unit.angleTo(missileLandPoint);
			final double distance = unit.distance(missileLandPoint);
			double speed = distance / MISSILE_ARRIVAL_DELAY;
			if (speed < simulation.getGameplayConstants().getMinUnitSpeed()) {
				speed = simulation.getGameplayConstants().getMinUnitSpeed();
			}
			simulation.createProjectile(unit, getAlias(), unit.getX(), unit.getY(), (float) angleToLandPoint,
					(float) speed, false, missileLandPoint, CAbilityProjectileListener.DO_NOTHING);
			this.nextMissileTick = gameTurnTick
					+ CTimer.ceilSteps(PER_ROCKET_DELAY);
			this.currentMissile++;
		}
		if ((gameTurnTick >= this.nextWaveTick) && (this.currentWave < waveCount())) {
			this.currentWave++;
			final List<CUnit> damageTargets = new ArrayList<>();
			simulation.getWorldCollision()
					.enumUnitsInRect(this.recycleRect.set(target.getX() - this.areaOfEffect,
							target.getY() - this.areaOfEffect, this.areaOfEffect * 2, this.areaOfEffect * 2),
							new CUnitEnumFunction() {
								@Override
								public boolean call(final CUnit possibleTarget) {
									if (possibleTarget.canReach(target, CAbilityClusterRockets.this.areaOfEffect)
											&& possibleTarget.canBeAreaTargetedBy(simulation, unit,
													CAreaTargetVisibility.ANY, getTargetsAllowed())) {
										damageTargets.add(possibleTarget);
									}
									return false;
								}
							});
			if (this.currentWave == 1) {
				// stun
				for (final CUnit damageTarget : damageTargets) {
					damageTarget.add(simulation, new CBuffRockets(simulation.getHandleIdAllocator().createId(),
							this.buffId, getDurationForTarget(damageTarget), this.effectDurationEndTick, unit));
				}
			}
			float damagePerTarget = this.damage;
			if ((damagePerTarget * damageTargets.size()) > this.maximumDamagePerWave) {
				damagePerTarget = this.maximumDamagePerWave / damageTargets.size();
			}
			final float damagePerTargetBuilding = damagePerTarget * (this.buildingReduction);
			for (final CUnit damageTarget : damageTargets) {
				float thisTargetDamage;
				if (damageTarget.isBuilding()) {
					thisTargetDamage = damagePerTargetBuilding;
				}
				else {
					thisTargetDamage = damagePerTarget;
				}
				damageTarget.damage(simulation, unit, DAMAGE_FLAGS, CAttackType.SPELLS, CDamageType.FIRE,
						CWeaponSoundTypeJass.WHOKNOWS.name(), thisTargetDamage);
			}
			this.nextWaveTick = gameTurnTick
					+ CTimer.ceilSteps(this.damageInterval);
		}
		return gameTurnTick < Math.max(this.effectDurationEndTick, this.channelEndTick);
	}

	/**
	 * Measured on 1.29: the cast ends this long after its effect, at every level. Not measured for the abilities of a map,
	 * whose casters are free when the rockets are over.
	 */
	private float channelSeconds() {
		final War3ID id = getAlias();
		if (CLUSTER_ROCKETS.equals(id)) {
			return 2.25f;
		}
		return CLUSTER_ROCKETS_1.equals(id) || CLUSTER_ROCKETS_2.equals(id) || CLUSTER_ROCKETS_3.equals(id) ? 3.43f : 0;
	}

	/**
	 * Measured on 1.29: the first wave does damage too, and there are as many waves as the interval goes whole into the
	 * duration, at least one: four in 1 s as in the 1.01 s of the game's own data, six in 1.5 s.
	 */
	private int waveCount() {
		return this.damageInterval > 0 ? Math.max(1, (int) ((this.effectDuration / this.damageInterval) + 0.001f)) : 1;
	}

	private static final class CBuffRockets extends CBuffStun {
		private final int effectEndTick;
		@SavedDefault("null")
		private final CUnit caster;

		private CBuffRockets(final int handleId, final War3ID alias, final float duration, final int effectEndTick,
				final CUnit caster) {
			super(handleId, alias, duration);
			this.effectEndTick = effectEndTick;
			this.caster = caster;
		}

		/** Measured on 1.29: an enemy's damaged event with no damage follows when the stun is over. */
		@Override
		public void onRemove(final CSimulation game, final CUnit unit) {
			super.onRemove(game, unit);
			unit.raiseSpellEffectHitEvents(game, this.caster, 1);
		}

		/** Measured on 1.29: on a unit a script has paused it is gone too when the rockets are over. */
		@Override
		public void onTickHeldByPause(final CSimulation game, final CUnit unit) {
			if (game.getGameTurnTick() >= this.effectEndTick) {
				unit.remove(game, this);
			}
			else {
				super.onTickHeldByPause(game, unit);
			}
		}
	}

	@Override
	public float getUIAreaOfEffect() {
		return this.areaOfEffect;
	}

}
