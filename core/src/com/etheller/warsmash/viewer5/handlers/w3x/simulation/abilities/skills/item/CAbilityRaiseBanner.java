package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.item;

import java.util.List;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityNoTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion.CAbilityLendAbilities;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion.CBuffLentAbilities;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CSpellArea;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIdUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;

/** Gives the units around the caster the abilities of the list in Data B for the duration. */
public class CAbilityRaiseBanner extends CAbilityNoTargetSpellBase {
	private int orderId;
	private float area;
	private List<War3ID> abilityIds;
	private War3ID buffId;

	public CAbilityRaiseBanner(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return this.orderId;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.orderId = OrderIdUtils.getOrderId(worldEditorAbility.getField("Order").trim());
		this.area = worldEditorAbility.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0);
		this.abilityIds = CAbilityLendAbilities.abilityIds(worldEditorAbility, AbilityFields.DATA_B + level);
		this.buffId = AbstractCAbilityTypeDefinition.getBuffId(worldEditorAbility, level);
	}

	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		simulation.createTemporarySpellEffectOnUnit(caster, getAlias(), CEffectType.CASTER);
		for (final CUnit unit : CSpellArea.unitsIn(simulation, caster, caster.getX(), caster.getY(), this.area,
				getTargetsAllowed())) {
			simulation.createTemporarySpellEffectOnUnit(unit, getAlias(), CEffectType.TARGET);
			CBuffStatChanges.renew(simulation, unit, new CBuffLentAbilities(
					simulation.getHandleIdAllocator().createId(), this.buffId, getDurationForTarget(unit), this.abilityIds));
		}
		return false;
	}
}
