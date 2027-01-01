package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderActiveNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABCondition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderConfiguration;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilder;

/** A spell of a saved game is asked whether it may be cast by the rules of the game that loads it. */
class RenewedCastConditionsTest {
	@Test
	void aLoadedSpellTakesTheCastConditionsOfItsTypeNow() {
		final AbilityBuilderConfiguration saved = TestObjects.allocate(AbilityBuilderConfiguration.class);
		saved.setExtraCastConditions(new ArrayList<>());
		final AbilityBuilderConfiguration current = TestObjects.allocate(AbilityBuilderConfiguration.class);
		final List<ABCondition> fixed = new ArrayList<>();
		current.setExtraCastConditions(fixed);
		final CAbilityTypeAbilityBuilder type = TestObjects.allocate(CAbilityTypeAbilityBuilder.class);
		TestObjects.set(type, "parser", current);
		final CAbilityAbilityBuilderActiveNoTarget ability = TestObjects
				.allocate(CAbilityAbilityBuilderActiveNoTarget.class);
		TestObjects.set(ability, "config", saved);

		type.renewCastConditions(ability);

		assertSame(fixed, ability.getConfig().getExtraCastConditions());
	}
}
