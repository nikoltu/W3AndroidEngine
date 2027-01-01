package com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.AbstractCAbilityBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.archmage.CAbilityBlizzard;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.archmage.CAbilityMassTeleport;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderActivePointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ExternStringMsgAbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ExternStringMsgTargetCheckReceiver;

public class COrderTargetWidget implements COrder {
	private final int playerIndex;
	private final int abilityHandleId;
	private final int orderId;
	private final int targetHandleId;
	private final boolean queued;
	private boolean autoOrder;

	public COrderTargetWidget(final int playerIndex, final int abilityHandleId, final int orderId, final int targetHandleId,
			final boolean queued) {
		this(playerIndex, abilityHandleId, orderId, targetHandleId, queued, false);
	}

	public COrderTargetWidget(final int playerIndex, final int abilityHandleId, final int orderId, final int targetHandleId,
			final boolean queued, final boolean autoOrder) {
		this.playerIndex = playerIndex;
		this.abilityHandleId = abilityHandleId;
		this.orderId = orderId;
		this.targetHandleId = targetHandleId;
		this.queued = queued;
		this.autoOrder = autoOrder;
	}

	@Override
	public int getAbilityHandleId() {
		return this.abilityHandleId;
	}

	@Override
	public int getPlayerIndex() {
		return this.playerIndex;
	}

	@Override
	public int getOrderId() {
		return this.orderId;
	}

	@Override
	public CWidget getTarget(final CSimulation game) {
		return game.getWidget(this.targetHandleId);
	}

	/** Whether the order names that widget, also one that is gone by now. */
	public boolean isOnto(final AbilityTarget target) {
		return (target instanceof CWidget) && (((CWidget) target).getHandleId() == this.targetHandleId);
	}

	@Override
	public boolean isQueued() {
		return this.queued;
	}

	@Override
	public CBehavior begin(final CSimulation game, final CUnit caster) {
		final CAbility ability = game.getAbility(this.abilityHandleId);
		if (ability == null) {
			final CWidget presentTarget = this.getTarget(game);
			return presentTarget == null ? caster.pollNextOrderBehavior(game)
					: caster.beginWithPresentAbility(game, this, presentTarget, this.autoOrder);
		}
		final ExternStringMsgAbilityActivationReceiver activation = new ExternStringMsgAbilityActivationReceiver();
		ability.checkCanUse(game, caster, this.playerIndex, this.orderId, this.autoOrder, activation);
		if (activation.isUseOk()) {
			final CWidget target = game.getWidget(this.targetHandleId);
			if (target == null) {
				return caster.pollNextOrderBehavior(game);
			}
			final ExternStringMsgTargetCheckReceiver<CWidget> targetReceiver = new ExternStringMsgTargetCheckReceiver<CWidget>();
			ability.checkCanTarget(game, caster, this.playerIndex, this.orderId, this.autoOrder, target, targetReceiver.reset());
			final CWidget checkedTarget = targetReceiver.getTarget();
			if (checkedTarget != null) {
				if ((ability instanceof AbstractCAbilityBuild) || ((this.orderId == OrderIds.attack)
						&& (checkedTarget instanceof CUnit) && ((CUnit) checkedTarget).isInvulnerable())) {
					// Measured: a script attack order on an invulnerable unit is reported as an attack order at the
					// unit's spot, and the order to haunt a gold mine as a build order at the mine's.
					caster.fireOrderEvents(game, new COrderTargetPoint(this.playerIndex, this.abilityHandleId,
							this.orderId, new AbilityPointTarget(checkedTarget.getX(), checkedTarget.getY()),
							this.queued, this.autoOrder));
				}
				else {
					fireEventsFor(game, caster, ability, checkedTarget);
				}
				if (!caster.goesOnWithOrder(game, this, ability)) {
					return caster.pollNextOrderBehavior(game);
				}
				if (!caster.endCastBeforeRecast(game, ability)) {
					return caster.getCurrentBehavior();
				}
				return ability.begin(game, caster, this.playerIndex, this.orderId, this.autoOrder, checkedTarget);
			}
			else if (caster.lacksRoomForItemOf(game, this)) {
				// Seen on 1.29: scripts hear of the order all the same (Jungle Trolls joins the item to one of its
				// kind in the full inventory), and the unit does what they tell it, or goes near the item.
				fireEventsFor(game, caster, ability, target);
				if (!caster.isStillBeginning(this)) {
					return caster.getCurrentBehavior();
				}
				if (!caster.goesOnWithOrder(game, this, ability)) {
					return caster.pollNextOrderBehavior(game);
				}
				if (!caster.endCastBeforeRecast(game, ability)) {
					return caster.getCurrentBehavior();
				}
				if (!this.queued) {
					game.getCommandErrorListener().showInterfaceError(this.playerIndex,
							CommandStringErrorKeys.INVENTORY_IS_FULL);
				}
				return ((CAbilityInventory) ability).beginFollowItem(game, (CItem) target);
			}
			else {
				game.getCommandErrorListener().showInterfaceError(this.playerIndex,
						targetReceiver.getExternStringKey());
				return caster.pollNextOrderBehavior(game);
			}
		}
		else {
			game.getCommandErrorListener().showInterfaceError(this.playerIndex,
					activation.getExternStringKey());
			return caster.pollNextOrderBehavior(game);
		}
	}

	@Override
	public int hashCode() {
		final int prime = 31;
		int result = 1;
		result = (prime * result) + this.abilityHandleId;
		result = (prime * result) + this.orderId;
		result = (prime * result) + (this.queued ? 1231 : 1237);
		result = (prime * result) + this.targetHandleId;
		return result;
	}

	@Override
	public boolean equals(final Object obj) {
		if (this == obj) {
			return true;
		}
		if (obj == null) {
			return false;
		}
		if (getClass() != obj.getClass()) {
			return false;
		}
		final COrderTargetWidget other = (COrderTargetWidget) obj;
		if (this.abilityHandleId != other.abilityHandleId) {
			return false;
		}
		if (this.orderId != other.orderId) {
			return false;
		}
		if (this.queued != other.queued) {
			return false;
		}
		if (this.targetHandleId != other.targetHandleId) {
			return false;
		}
		return true;
	}

	@Override
	public void fireEvents(final CSimulation game, final CUnit unit) {
		fireEventsFor(game, unit, game.getAbility(this.abilityHandleId), getTarget(game));
	}

	/**
	 * Measured: a point spell ordered at a unit tells of an order at the place where the unit stands, and so does Mass
	 * Teleport; a wave (Carrion Swarm, Shockwave, Impale) tells of an order at the unit. An attack on what stands within
	 * the minimum range of the unit is told as an order at that place, too.
	 */
	private void fireEventsFor(final CSimulation game, final CUnit unit, final CAbility ability, final CWidget target) {
		if ((target != null) && (((ability instanceof CAbilityAbilityBuilderActivePointTarget) && !isWave(this.orderId))
				|| (ability instanceof CAbilityBlizzard) || isMassTeleportOfUnit(ability)
				|| ((this.orderId == OrderIds.attack) && (ability instanceof CAbilityAttack)
						&& CAbilityAttack.isTooNear(unit, target)))) {
			unit.fireOrderEvents(game, new COrderTargetPoint(this.playerIndex, this.abilityHandleId, this.orderId,
					new AbilityPointTarget(target.getX(), target.getY()), this.queued, this.autoOrder));
		}
		else {
			unit.fireOrderEvents(game, this);
		}
	}

	/** The orders of the codes AUcs, AOsh and AUim, which every variant of these spells has. */
	private static boolean isWave(final int orderId) {
		return (orderId == OrderIds.carrionswarm) || (orderId == OrderIds.shockwave) || (orderId == OrderIds.impale);
	}

	private static boolean isMassTeleportOfUnit(final CAbility ability) {
		return (ability instanceof CAbilityMassTeleport) && (ability.getItem() == null);
	}
}
