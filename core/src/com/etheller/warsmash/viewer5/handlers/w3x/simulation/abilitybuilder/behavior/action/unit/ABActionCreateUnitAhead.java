package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.unit;

import java.util.Map;

import com.etheller.warsmash.parsers.jass.JassTextGenerator;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.idcallbacks.ABIDCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.locationcallbacks.ABLocationCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABSingleAction;

/**
 * Summons a unit that scripts know from now on, but that is hidden and takes no orders until ABActionBringUnitAhead
 * brings it.
 */
public class ABActionCreateUnitAhead implements ABSingleAction {

	private ABIDCallback id;
	private ABLocationCallback loc;

	@Override
	public void runAction(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
			final int castId) {
		final War3ID theId = this.id.callback(game, caster, localStore, castId);
		final AbilityPointTarget location = this.loc.callback(game, caster, localStore, castId);
		final CUnit unit = theId == null ? null
				: game.createUnitSimple(theId, caster.getPlayerIndex(), location.getX(), location.getY(), 0);
		if (unit == null) {
			Log.warn("Ability could not create unit " + theId + " for player " + caster.getPlayerIndex());
			localStore.remove(ABLocalStoreKeys.LASTCREATEDUNIT);
			return;
		}
		unit.setHidden(true);
		unit.pauseByScript(true, game);
		if (!unit.isBuilding() && ((game.getPlayableMapArea() == null)
				|| game.getPlayableMapArea().contains(location.getX(), location.getY()))) {
			// It finds its place when it comes: trees will have gone by then and units have come.
			unit.setPoint(location.getX(), location.getY(), game.getWorldCollision(), game.getRegionManager());
		}
		localStore.put(ABLocalStoreKeys.LASTCREATEDUNIT, unit);
		unit.addClassification(CUnitClassification.SUMMONED);
		game.unitSummoned(caster, unit);
	}

	@Override
	public String generateJassEquivalent(final JassTextGenerator jassTextGenerator) {
		return "JASSTODO";
	}
}
