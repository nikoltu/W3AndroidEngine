package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.listener;

import java.util.List;
import java.util.Map;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABCondition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackEvasionListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;

public class ABAttackEvasionListener implements CUnitAttackEvasionListener {

	private Map<String, Object> localStore;
	private List<ABCondition> conditions;
	
	private int triggerId = 0;
	private boolean useCastId;
	
	public ABAttackEvasionListener(Map<String, Object> localStore, List<ABCondition> conditions, int castId, boolean useCastId) {
		this.localStore = localStore;
		this.conditions = conditions;
		this.useCastId = useCastId;
		if (useCastId) {
			this.triggerId = castId;
		}
	}
	
	@Override
	public boolean onAttack(CSimulation simulation, CUnit attacker, CUnit target, boolean isAttack, boolean isRanged,
			CAttackType attackType, CDamageType damageType) {
		final int id = this.triggerId;
		if (!this.useCastId) {
			this.triggerId++;
		}
		boolean evade = false;
		final String attackerKey = ABLocalStoreKeys.ATTACKINGUNIT + id;
		final String targetKey = ABLocalStoreKeys.ATTACKTARGET + id;
		final String isAttackKey = ABLocalStoreKeys.DAMAGEISATTACK + id;
		final String isRangedKey = ABLocalStoreKeys.DAMAGEISRANGED + id;
		final String attackTypeKey = ABLocalStoreKeys.ATTACKTYPE + id;
		final String damageTypeKey = ABLocalStoreKeys.DAMAGETYPE + id;
		final Object attackerBefore = localStore.put(attackerKey, attacker);
		final Object targetBefore = localStore.put(targetKey, target);
		final Object isAttackBefore = localStore.put(isAttackKey, isAttack);
		final Object isRangedBefore = localStore.put(isRangedKey, isRanged);
		final Object attackTypeBefore = localStore.put(attackTypeKey, attackType);
		final Object damageTypeBefore = localStore.put(damageTypeKey, damageType);
		if (conditions != null) {
			for (ABCondition condition : conditions) {
				evade = evade || condition.callback(simulation, target, localStore, id);
			}
		}
		ABListenerValues.takeBack(localStore, attackerKey, attackerBefore);
		ABListenerValues.takeBack(localStore, targetKey, targetBefore);
		ABListenerValues.takeBack(localStore, isAttackKey, isAttackBefore);
		ABListenerValues.takeBack(localStore, isRangedKey, isRangedBefore);
		ABListenerValues.takeBack(localStore, attackTypeKey, attackTypeBefore);
		ABListenerValues.takeBack(localStore, damageTypeKey, damageTypeBefore);
		return evade;
	}

}
