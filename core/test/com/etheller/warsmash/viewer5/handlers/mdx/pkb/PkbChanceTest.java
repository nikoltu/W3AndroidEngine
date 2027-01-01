package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import static com.etheller.warsmash.viewer5.handlers.mdx.pkb.PkbEffectTest.links;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;

/** Nothing that a file may hold keeps an effect from being read. */
class PkbChanceTest {
	private static final int EFFECTS = 3000;

	private static void check(final PkbEffect effect) throws Exception {
		effect.whyUnfit();
		effect.getNotes();
		if (effect.fitsBillboardEngine() || effect.fitsPartly()) {
			PkbDrawn.write(PkbDrawn.of(effect.getLayers()), new DataOutputStream(new ByteArrayOutputStream()));
		}
		for (final PkbLayer layer : effect.getLayers()) {
			if (layer.ways != null) {
				layer.ways.withSpeed(2);
			}
		}
	}

	private static PkbLayer oneOfTwo(final boolean broken, final String program) {
		final PkbEffectTest file = new PkbEffectTest();
		file.layer(-1, links(8, file.billboard()), links(10, file.storesInverseLifetime(0, 0.5f), file.emits(10)));
		final PkbLayer layer = new PkbLayer(file.effect().getLayers().get(0));
		if (broken) {
			TestObjects.set(layer, program, TestObjects.allocate(PkbProgram.class));
		}
		return layer;
	}

	/** Whatever it may be, here a program that is not there as it should. */
	@Test
	void aFaultInOneLayerCostsNoOther() {
		for (final String program : new String[] { "initProgram", "fixedStepProgram", "varyingProgram" }) {
			final PkbEffect effect = new PkbEffect(Arrays.asList(oneOfTwo(false, program), oneOfTwo(true, program)), true);
			assertTrue(effect.fitsBillboardEngine(), () -> effect.whyUnfit().toString());
			assertEquals(1, PkbDrawn.of(effect.getLayers()).size());
			assertEquals(1, effect.getFailures().size());
			assertFalse(new PkbEffect(Arrays.asList(oneOfTwo(true, program)), true).fitsBillboardEngine());
		}
	}

	/** As a damaged file has it, which links to an object of a class that cannot be there. */
	@Test
	void aLinkToSomethingElseCostsOnlyItsLayer() {
		for (final int field : new int[] { 7, 8, 10 }) {
			final PkbEffectTest file = new PkbEffectTest();
			file.layer(-1, links(8, file.billboard()), links(10, file.storesInverseLifetime(0, 0.5f), file.emits(10)));
			file.layer(-1, links(field, file.event("something else")));
			final PkbEffect effect = file.effect();
			assertTrue(effect.fitsBillboardEngine() || effect.fitsPartly(), () -> field + " " + effect.whyUnfit());
			assertEquals(1, PkbDrawn.of(effect.getLayers()).size(), "" + field);
			assertEquals(1, effect.getFailures().size(), "" + field);
		}
	}

	@Test
	void anyEffectIsRead() {
		final List<Exception> failures = new ArrayList<>();
		int shown = 0;
		int ways = 0;
		for (int seed = 0; seed < EFFECTS; seed++) {
			try {
				final PkbEffect effect = PkbChanceEffect.of(seed).effect();
				check(effect);
				effect.getFailures().forEach(failures::add);
				shown += effect.fitsBillboardEngine() || effect.fitsPartly() ? 1 : 0;
				ways += effect.getLayers().stream().anyMatch(layer -> layer.ways != null) ? 1 : 0;
			}
			catch (final Exception e) {
				failures.add(e);
			}
		}
		final StringWriter traces = new StringWriter();
		failures.stream().limit(5).forEach(failure -> failure.printStackTrace(new PrintWriter(traces)));
		assertEquals("", traces.toString());
		assertTrue(shown > (EFFECTS / 4), "only " + shown + " are shown");
		assertTrue(ways > (EFFECTS / 10), "only " + ways + " go ways of their own");
	}
}
