package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.listener;

import java.util.List;
import java.util.Map;

import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.integercallbacks.ABIntegerCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPostDamageListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.replacement.CUnitPriorityLoopData;

public class ABAttackPostDamageListener implements CUnitAttackPostDamageListener {

	private Map<String, Object> localStore;
	private ABIntegerCallback priority;
	private List<ABAction> actions;
	
	private int triggerId = 0;
	private boolean useCastId;
	@SavedTransient
	private ABAttackKeys keys;
	
	public ABAttackPostDamageListener(Map<String, Object> localStore, ABIntegerCallback priority, List<ABAction> actions, int castId, boolean useCastId) {
		this.localStore = localStore;
		this.priority = priority;
		this.actions = actions;
		this.useCastId = useCastId;
		if (useCastId) {
			this.triggerId = castId;
		}
	}
	
	private ABAttackKeys keysOf(final int id) {
		this.keys = ABAttackKeys.of(this.keys, id);
		return this.keys;
	}

	@Override
	public void onHit(CSimulation simulation, CUnit attacker, AbilityTarget target, CUnitAttack attack, float damage, CUnitPriorityLoopData loop) {
		final int id = this.triggerId;
		if (!this.useCastId) {
			this.triggerId++;
		}
		final ABAttackKeys names = keysOf(id);
		final String totalKey = ABLocalStoreKeys.TOTALDAMAGEDEALT + id;
		final String loopKey = ABLocalStoreKeys.LISTENERLOOP + id;
		final Object attackerBefore = localStore.put(names.attacker, attacker);
		final Object targetBefore = localStore.put(names.target, target);
		final Object totalBefore = localStore.put(totalKey, damage);
		final Object attackBefore = localStore.put(names.attack, attack);
		final Object loopBefore = localStore.put(loopKey, loop);
		if (actions != null) {
			for (ABAction action : actions) {
				action.runAction(simulation, attacker, localStore, id);
			}
		}
		ABListenerValues.takeBack(localStore, names.attacker, attackerBefore);
		ABListenerValues.takeBack(localStore, names.target, targetBefore);
		ABListenerValues.takeBack(localStore, totalKey, totalBefore);
		ABListenerValues.takeBack(localStore, names.attack, attackBefore);
		ABListenerValues.takeBack(localStore, loopKey, loopBefore);
	}

	@Override
	public int getPriority(CSimulation simulation, CUnit attacker, AbilityTarget target, CUnitAttack attack) {
		final int id = this.triggerId;
		final ABAttackKeys names = keysOf(id);
		final Object attackerBefore = localStore.put(names.attacker, attacker);
		final Object targetBefore = localStore.put(names.target, target);
		final Object attackBefore = localStore.put(names.attack, attack);
		int prio = this.priority.callback(simulation, attacker, this.localStore, id);
		ABListenerValues.takeBack(localStore, names.attacker, attackerBefore);
		ABListenerValues.takeBack(localStore, names.target, targetBefore);
		ABListenerValues.takeBack(localStore, names.attack, attackBefore);
		return prio;
	}

}
