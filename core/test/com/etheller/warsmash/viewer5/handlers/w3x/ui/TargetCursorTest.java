package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityView;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;

/** The cursor of a chosen command tells whether what is under it can be its target. */
class TargetCursorTest {
	private final CItem under = TestObjects.allocate(CItem.class);
	private final List<Runnable> posted = new ArrayList<>();
	private boolean takesUnits;
	private boolean takesGround;
	private final CAbilityView command = (CAbilityView) Proxy.newProxyInstance(getClass().getClassLoader(),
			new Class<?>[] { CAbilityView.class }, (proxy, method, arguments) -> {
				if (method.getName().equals("equals")) {
					return proxy == arguments[0];
				}
				@SuppressWarnings("unchecked")
				final AbilityTargetCheckReceiver<Object> receiver = (AbilityTargetCheckReceiver<Object>) arguments[6];
				if ((arguments[5] == this.under) ? this.takesUnits : this.takesGround) {
					receiver.targetOk(arguments[5]);
				}
				else {
					receiver.orderIdNotAccepted();
				}
				return null;
			});

	private String over(final TargetCursor cursor, final int tick) {
		return cursor.over(this.command, null, 1, this.under, tick, tick * 50L);
	}

	@Test
	void theCursorIsPlainOnTheGround() {
		final TargetCursor cursor = new TargetCursor(null, 0, Runnable::run);
		assertEquals("Target", cursor.over(this.command, null, 1, null, 0, 0));
	}

	@Test
	void aUnitIsATargetOrNoneOrTheGroundUnderItIs() {
		final TargetCursor cursor = new TargetCursor(null, 0, Runnable::run);
		assertEquals("InvalidTarget", over(cursor, 0));
		this.takesGround = true;
		assertEquals("Target", over(cursor, 1));
		this.takesUnits = true;
		assertEquals("TargetSelect", over(cursor, 2));
	}

	@Test
	void theCursorIsPlainUntilTheSimulationHasLooked() {
		final TargetCursor cursor = new TargetCursor(null, 0, this.posted::add);
		this.takesUnits = true;
		assertEquals("Target", over(cursor, 0));
		assertEquals("Target", over(cursor, 0));
		assertEquals(1, this.posted.size());
		this.posted.get(0).run();
		assertEquals("TargetSelect", over(cursor, 0));
	}
}
