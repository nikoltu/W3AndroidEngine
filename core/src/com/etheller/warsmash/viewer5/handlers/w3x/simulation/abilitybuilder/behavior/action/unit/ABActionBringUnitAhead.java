package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.unit;

import java.util.Map;

import com.etheller.warsmash.parsers.jass.JassTextGenerator;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.unitcallbacks.ABUnitCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABSingleAction;

/** Shows a unit of ABActionCreateUnitAhead where it is and lets it act; it is the last created unit from here on. */
public class ABActionBringUnitAhead implements ABSingleAction {

	private ABUnitCallback unit;

	@Override
	public void runAction(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
			final int castId) {
		final CUnit broughtUnit = this.unit.callback(game, caster, localStore, castId);
		localStore.put(ABLocalStoreKeys.LASTCREATEDUNIT, broughtUnit);
		if (broughtUnit.isDead() || broughtUnit.isRemovedFromGame()) {
			return;
		}
		if (!broughtUnit.isBuilding()) {
			broughtUnit.setPointAndCheckUnstuck(broughtUnit.getX(), broughtUnit.getY(), game);
		}
		broughtUnit.setHidden(false);
		broughtUnit.pauseByScript(false, game);
		broughtUnit.updateFogOfWar(game);
		broughtUnit.getUnitAnimationListener().playAnimation(true, PrimaryTag.BIRTH, SequenceUtils.EMPTY, 1.0f, true);
		broughtUnit.getUnitAnimationListener().queueAnimation(PrimaryTag.STAND, SequenceUtils.EMPTY, true);
	}

	@Override
	public String generateJassEquivalent(final JassTextGenerator jassTextGenerator) {
		return "JASSTODO";
	}
}
