package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.NothingEachStep;

/** Tells which abilities have something to do each step, by whether their onTick is {@link NothingEachStep}. */
final class SteppingAbilities {
	private final Map<Class<?>, Boolean> stepping = new IdentityHashMap<>();

	/** Those of the list, in its order. */
	CAbility[] of(final List<CAbility> abilities) {
		int count = 0;
		for (int i = 0; i < abilities.size(); i++) {
			count += isStepping(abilities.get(i)) ? 1 : 0;
		}
		final CAbility[] found = new CAbility[count];
		int next = 0;
		for (int i = 0; next < count; i++) {
			final CAbility ability = abilities.get(i);
			if (isStepping(ability)) {
				found[next++] = ability;
			}
		}
		return found;
	}

	private boolean isStepping(final CAbility ability) {
		final Class<?> type = ability.getClass();
		Boolean known = this.stepping.get(type);
		if (known == null) {
			try {
				known = !type.getMethod("onTick", CSimulation.class, CUnit.class)
						.isAnnotationPresent(NothingEachStep.class);
			}
			catch (final NoSuchMethodException e) {
				throw new IllegalStateException(e);
			}
			this.stepping.put(type, known);
		}
		return known;
	}
}
