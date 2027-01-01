package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.listener;

import java.util.List;
import java.util.Map;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackEffectListenerStacking;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListenerDamageModResult;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.replacement.CUnitAttackSettings;

public class ABAttackPreDamageListener implements CUnitAttackPreDamageListener {

	private Map<String, Object> localStore;
	private List<ABAction> actions;

	private int triggerId = 0;
	private boolean useCastId;

	public ABAttackPreDamageListener(Map<String, Object> localStore, List<ABAction> actions, int castId,
			boolean useCastId) {
		this.localStore = localStore;
		this.actions = actions;
		this.useCastId = useCastId;
		if (useCastId) {
			this.triggerId = castId;
		}
	}

	@Override
	public CUnitAttackEffectListenerStacking onAttack(CSimulation simulation, CUnit attacker, AbilityTarget target,
			AbilityPointTarget attackImpactLocation, CUnitAttack attack, CUnitAttackSettings settings,
			CUnitAttackPreDamageListenerDamageModResult damageResult) {
		final int id = this.triggerId;
		if (!this.useCastId) {
			this.triggerId++;
		}
		final String attackerKey = ABLocalStoreKeys.ATTACKINGUNIT + id;
		final String targetKey = ABLocalStoreKeys.ATTACKTARGET + id;
		final String locationKey = ABLocalStoreKeys.ATTACKIMPACTLOCATION + id;
		final String attackKey = ABLocalStoreKeys.THEATTACK + id;
		final String settingsKey = ABLocalStoreKeys.ATTACKSETTINGS + id;
		final String baseKey = ABLocalStoreKeys.BASEDAMAGEDEALT + id;
		final String bonusKey = ABLocalStoreKeys.BONUSDAMAGEDEALT + id;
		final String resultKey = ABLocalStoreKeys.PREDAMAGERESULT + id;
		final String stackingKey = ABLocalStoreKeys.PREDAMAGESTACKING + id;
		final Object attackerBefore = localStore.put(attackerKey, attacker);
		final Object targetBefore = localStore.put(targetKey, target);
		final Object locationBefore = localStore.put(locationKey, attackImpactLocation);
		final Object attackBefore = localStore.put(attackKey, attack);
		final Object settingsBefore = localStore.put(settingsKey, settings);
		final Object baseBefore = localStore.put(baseKey, damageResult.getBaseDamage());
		final Object bonusBefore = localStore.put(bonusKey, damageResult.getBonusDamage());
		final Object resultBefore = localStore.put(resultKey, damageResult);
		CUnitAttackEffectListenerStacking stacking = new CUnitAttackEffectListenerStacking();
		final Object stackingBefore = localStore.put(stackingKey, stacking);
		if (actions != null) {
			for (ABAction action : actions) {
				action.runAction(simulation, attacker, localStore, id);
			}
		}
		ABListenerValues.takeBack(localStore, attackerKey, attackerBefore);
		ABListenerValues.takeBack(localStore, targetKey, targetBefore);
		ABListenerValues.takeBack(localStore, locationKey, locationBefore);
		ABListenerValues.takeBack(localStore, attackKey, attackBefore);
		ABListenerValues.takeBack(localStore, settingsKey, settingsBefore);
		ABListenerValues.takeBack(localStore, baseKey, baseBefore);
		ABListenerValues.takeBack(localStore, bonusKey, bonusBefore);
		ABListenerValues.takeBack(localStore, resultKey, resultBefore);
		ABListenerValues.takeBack(localStore, stackingKey, stackingBefore);
		return stacking;
	}

}
