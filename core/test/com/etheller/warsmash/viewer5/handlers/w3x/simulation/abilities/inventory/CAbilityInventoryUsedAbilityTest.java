package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory;

import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Arrays;
import java.util.Collections;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemChestOfGold;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemStatBonus;
import com.etheller.warsmash.testing.TestObjects;

class CAbilityInventoryUsedAbilityTest {
	@Test
	void aBonusListedBeforeTheSpellDoesNotTakeItsPlace() {
		final CAbility bonus = TestObjects.allocate(CAbilityItemStatBonus.class);
		final CAbility spell = TestObjects.allocate(CAbilityItemChestOfGold.class);
		assertSame(spell, CAbilityInventory.usedAbility(Arrays.asList(bonus, spell)));
		assertSame(bonus, CAbilityInventory.usedAbility(Collections.singletonList(bonus)));
	}
}
