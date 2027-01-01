package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action;

import java.util.Map;

import com.etheller.warsmash.parsers.jass.JassTextGenerator;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffHealingWound;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.floatcallbacks.ABFloatCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.idcallbacks.ABIDCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.unitcallbacks.ABUnitCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABSingleAction;

/** Wounds the unit: it gains only the multiple of what heals and regeneration give. A new wound replaces the old. */
public class ABActionAddHealingWoundBuff implements ABSingleAction {

	private ABUnitCallback unit;
	private ABIDCallback buffId;
	private ABFloatCallback duration;
	private ABFloatCallback multiplier;

	@Override
	public void runAction(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
			final int castId) {
		final CUnit target = this.unit.callback(game, caster, localStore, castId);
		if ((target == null) || game.getPlayer(target.getPlayerIndex()).hasAlliance(caster.getPlayerIndex(),
				com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType.PASSIVE)) {
			return;
		}
		War3ID alias = this.buffId == null ? null : this.buffId.callback(game, caster, localStore, castId);
		if (alias == null) {
			alias = War3ID.fromString("BIhm");
		}
		for (final CAbility ability : target.getAbilities()) {
			if (ability instanceof CBuffHealingWound) {
				target.remove(game, (CBuffHealingWound) ability);
				break;
			}
		}
		target.add(game, new CBuffHealingWound(game.getHandleIdAllocator().createId(), alias,
				this.duration.callback(game, caster, localStore, castId),
				this.multiplier.callback(game, caster, localStore, castId)));
	}

	@Override
	public String generateJassEquivalent(final JassTextGenerator jassTextGenerator) {
		return "AddUnitAbility(" + this.unit.generateJassEquivalent(jassTextGenerator) + ", CreateHealingWoundBuffAU("
				+ this.duration.generateJassEquivalent(jassTextGenerator) + ", "
				+ this.multiplier.generateJassEquivalent(jassTextGenerator) + "))";
	}
}
