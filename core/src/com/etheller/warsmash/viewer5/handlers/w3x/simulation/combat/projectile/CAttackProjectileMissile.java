package com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile;

import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackMissile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.replacement.CUnitAttackSettings;

public class CAttackProjectileMissile extends CAttackProjectile {
	protected final CUnitAttackMissile unitAttack;
	protected final int bounceIndex;
	private CUnitAttackSettings settings;
	private List<CWidget> chainTargets;
	/** What the target's own count was as the missile set out for it. */
	@SavedDefault("0")
	private int targetLossesAtLaunch;
	/** Where the attacker stood as it sent the missile; NaN in games saved before it was kept. */
	@SavedDefault("NaN")
	private float sentFromX;
	@SavedDefault("NaN")
	private float sentFromY;

	public CAttackProjectileMissile(final float x, final float y, final float speed, final AbilityTarget target,
			final CUnit source, final float damage, final CUnitAttackMissile unitAttack, final int bounceIndex,
			final CUnitAttackListener attackListener, final CUnitAttackSettings settings) {
		super(x, y, speed, target, source, damage, settings.isProjectileHomingEnabled(), attackListener);
		this.unitAttack = unitAttack;
		this.bounceIndex = bounceIndex;
		this.settings = settings;
		this.sentFromX = source.getX();
		this.sentFromY = source.getY();
		this.targetLossesAtLaunch = lossesOf(target);
	}

	private static int lossesOf(final AbilityTarget target) {
		final CUnit unit = (target == null) ? null : target.visit(AbilityTargetVisitor.UNIT);
		return (unit == null) ? 0 : unit.getTimesLostToMissiles();
	}

	@Override
	public void setTarget(final AbilityTarget target) {
		super.setTarget(target);
		this.targetLossesAtLaunch = lossesOf(target);
	}

	@Override
	protected void onHitTarget(CSimulation game) {
		final boolean known = !Float.isNaN(this.sentFromX);
		final float fromX = known ? this.sentFromX : getSource().getX();
		final float fromY = known ? this.sentFromY : getSource().getY();
		// A target hidden at any moment of the flight, shown again or not, or turned invisible by the
		// Ghost ability is lost to the missile. No other invisibility does that.
		if (isTargetGone(game) || (lossesOf(getTarget()) != this.targetLossesAtLaunch)) {
			if (!isHomingEnabled()) {
				this.unitAttack.landWithoutTarget(game, getSource(), getTarget().visit(AbilityTargetVisitor.UNIT), this.damage,
						getX(), getY(), this.attackListener, this.settings, fromX, fromY);
			}
			return;
		}
		CUnit tarU = getTarget().visit(AbilityTargetVisitor.UNIT);
		if (tarU == null || tarU.checkForAttackProjReaction(game, getSource(), this)) {
			this.unitAttack.doDamage(game, getSource(), getTarget(), this.damage, getX(), getY(), this.bounceIndex,
					this.attackListener, this.settings, this.chainTargets, fromX, fromY);
		}
		else if (!isDone()) {
			// The one that sent it back counts as hit, so that a bounce does not come to it again.
			if (this.chainTargets == null) {
				this.chainTargets = new ArrayList<>();
			}
			this.chainTargets.add(tarU);
		}

	}

	@Override
	protected void flyAgain(final CSimulation game) {
		final CAttackProjectileMissile next = new CAttackProjectileMissile(getX(), getY(), getSpeed(), getTarget(),
				getSource(), this.damage, this.unitAttack, this.bounceIndex, this.attackListener, this.settings);
		next.setReflected(isReflected());
		next.chainTargets = this.chainTargets;
		next.sentFromX = getX();
		next.sentFromY = getY();
		game.launchProjectile(next, this.settings, this.bounceIndex);
	}

	/** The targets a bouncing attack has hit before this missile's own target. */
	public void setChainTargets(final List<CWidget> chainTargets) {
		this.chainTargets = chainTargets;
	}

	public CUnitAttack getUnitAttack() {
		return this.unitAttack;
	}
}
