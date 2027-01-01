package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.listener;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;

/**
 * The names under which a listener keeps what an attack is about, for one cast or attack id: it is asked several times
 * for the same one.
 */
final class ABAttackKeys {
	private final int id;
	final String attacker;
	final String target;
	final String attack;

	private ABAttackKeys(final int id) {
		this.id = id;
		this.attacker = ABLocalStoreKeys.ATTACKINGUNIT + id;
		this.target = ABLocalStoreKeys.ATTACKTARGET + id;
		this.attack = ABLocalStoreKeys.THEATTACK + id;
	}

	/** The given names when they are those of the id, else new ones. */
	static ABAttackKeys of(final ABAttackKeys last, final int id) {
		return (last != null) && (last.id == id) ? last : new ABAttackKeys(id);
	}
}
