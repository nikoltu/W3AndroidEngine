package com.etheller.interpreter.ast.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.RealJassValue;

class RealTextTest {
	/** Java writes some of these with more digits in its versions before 19. */
	@Test
	void theTextIsTheShortestThatReadsBack() {
		assertEquals("0.0", RealText.of(0.0));
		assertEquals("-0.0", RealText.of(-0.0));
		assertEquals("-3.0", RealText.of(-3f));
		assertEquals("0.1", RealText.of(0.1f));
		assertEquals("0.10000000149011612", RealText.of((double) 0.1f));
		assertEquals("0.00123", RealText.of(0.00123f));
		assertEquals("9.9E-4", RealText.of(0.00099));
		assertEquals("9999999.0", RealText.of(9999999.0));
		assertEquals("1234567.9", RealText.of(1234567.9f));
		assertEquals("1.0E7", RealText.of(1e7f));
		assertEquals("2.0E23", RealText.of(2e23));
		assertEquals("5.684342E-14", RealText.of((float) Math.pow(2, -44)));
		assertEquals("4.9E-324", RealText.of(Double.MIN_VALUE));
		assertEquals("1.4E-45", RealText.of(Float.MIN_VALUE));
		assertEquals("3.4028235E38", RealText.of(Float.MAX_VALUE));
		assertEquals("-Infinity", RealText.of(Float.NEGATIVE_INFINITY));
		assertEquals("NaN", RealText.of(Double.NaN));
		assertEquals("2.5", RealJassValue.of(2.5).toString());
	}

	@Test
	void everyTextReadsBackAsItsNumber() {
		final Random random = new Random(7);
		for (int i = 0; i < 50000; i++) {
			final float f = Float.intBitsToFloat(random.nextInt());
			final double d = Double.longBitsToDouble(random.nextLong());
			assertEquals(f, Float.parseFloat(RealText.of(f)));
			assertEquals(d, Double.parseDouble(RealText.of(d)));
			assertTrue(RealText.of(f).length() <= Float.toString(f).length(), () -> Float.toString(f));
			assertTrue(RealText.of(d).length() <= Double.toString(d).length(), () -> Double.toString(d));
		}
	}
}
