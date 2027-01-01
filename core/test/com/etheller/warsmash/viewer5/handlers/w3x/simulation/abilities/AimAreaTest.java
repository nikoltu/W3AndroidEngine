package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.units.HashedGameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityPointTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.unit.CAbilityAreaDetection;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.unit.CAbilityCloud;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.farseer.CAbilityFarSight;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.lich.CAbilityDeathAndDecay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** An area spell gives the radius its circle is drawn with while it is aimed. */
class AimAreaTest {
	private static final War3ID ID = War3ID.fromString("A000");

	@Test
	void areaSpellsShowTheirAreaWhileAimed() {
		for (final CAbilityPointTargetSpellBase spell : List.of(new CAbilityCloud(1, ID),
				new CAbilityDeathAndDecay(2, ID), new CAbilityAreaDetection(3, ID, OrderIds.flare, true),
				new CAbilityFarSight(4, ID))) {
			final HashedGameObject data = new HashedGameObject(ID.asStringValue(), null) {
				@Override
				public String getLegacyName() {
					return null;
				}
			};
			data.setField(AbilityFields.AREA_OF_EFFECT + 1, "300");
			spell.populateData(data, 1);

			assertEquals(300f, spell.getUIAreaOfEffect(), spell.getClass().getSimpleName());
		}
	}
}
