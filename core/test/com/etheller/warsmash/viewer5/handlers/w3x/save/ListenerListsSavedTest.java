package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListenerPriority;

/** The listeners of a unit by priority, which every unit has lists for, are in a save as they were. */
class ListenerListsSavedTest extends LifeWorld {
	private static final String[] MAPS = { "preDamageListeners", "deathReplacementEffects" };

	private void checkLoaded(final CUnit unit, final Class<?> kind) throws Exception {
		final CUnit loaded = this.world.savedAndLoaded().game.getUnit(unit.getHandleId());
		assertNotSame(unit, loaded);
		for (final String name : MAPS) {
			assertEquals(kind, TestObjects.get(loaded, name).getClass());
		}
		for (final CUnitAttackPreDamageListenerPriority priority : CUnitAttackPreDamageListenerPriority.values()) {
			final List<CUnitAttackPreDamageListener> listeners = loaded.getPreDamageListenersForPriority(priority);
			assertEquals(unit.getPreDamageListenersForPriority(priority).size(), listeners.size());
			assertEquals(priority == CUnitAttackPreDamageListenerPriority.ACCURACY, !listeners.isEmpty());
		}
	}

	@Test
	void theListsOfAUnitAndThoseOfAnOlderSaveAreKept() throws Exception {
		newWorld(Arrays.asList("AHbn"));
		final CUnit unit = this.world.place("x003", 0, 0, 0);
		checkLoaded(unit, EnumMap.class);
		// as the units of older saves have them
		for (final String name : MAPS) {
			TestObjects.set(unit, name, new HashMap<>((Map<?, ?>) TestObjects.get(unit, name)));
		}
		checkLoaded(unit, HashMap.class);
	}
}
