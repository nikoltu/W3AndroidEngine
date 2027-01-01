package com.etheller.warsmash.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.InputAdapter;

/** How far a list or the camera goes for what the wheel was turned. */
class WheelStepsTest {
	private float moved;
	private final WheelSteps wheel = new WheelSteps();

	/** One turn of the program with the messages the mouse sent since the one before; libGDX tells a step for each. */
	private float turn(final int... messages) {
		this.moved = 0;
		int all = 0;
		for (final int message : messages) {
			all += message;
		}
		this.wheel.begin(new InputAdapter() {
			@Override
			public boolean scrolled(final float amountX, final float amountY) {
				WheelStepsTest.this.moved += amountY;
				return true;
			}
		}, all, () -> {
		});
		for (final int message : messages) {
			this.wheel.scrolled(0, -Math.signum(message));
		}
		return this.moved;
	}

	@Test
	void whatHandlesAnEventFindsTheProcessorOfTheGameInPlace() {
		final StringBuilder order = new StringBuilder();
		this.wheel.begin(new InputAdapter() {
			@Override
			public boolean keyDown(final int keycode) {
				order.append(" key");
				return true;
			}
		}, 0, () -> order.append("back"));
		this.wheel.keyDown(1);
		this.wheel.keyDown(2);
		assertEquals("back key key", order.toString());
	}

	@Test
	void aNotchIsAStep() {
		assertEquals(-1, turn(120));
		assertEquals(1, turn(-120));
		assertEquals(3, turn(-120, -120, -120));
		assertEquals(0, turn());
		assertEquals(0, turn(120, -120));
	}

	@Test
	void aFastWheelTellsSeveralNotchesAtOnce() {
		assertEquals(4, turn(-480));
	}

	@Test
	void aFineWheelTellsPartsOfANotch() {
		float all = 0;
		for (int i = 0; i < 8; i++) {
			all += turn(-15);
		}
		assertEquals(1, all, 0.0001f);
	}
}
