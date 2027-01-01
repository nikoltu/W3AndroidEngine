package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class TimedPanDurationTest {
	@Test
	void aPanLastsUntilTheStepAScriptCanCallAgain() {
		assertEquals(0.05f, CameraNatives.wholeSteps(0.03f), 0.0001f);
		assertEquals(0.15f, CameraNatives.wholeSteps(0.12f), 0.0001f);
		assertEquals(0.1f, CameraNatives.wholeSteps(0.1f), 0.0001f);
		assertEquals(2f, CameraNatives.wholeSteps(2f), 0.0001f);
		assertEquals(0f, CameraNatives.wholeSteps(0f), 0);
	}
}
