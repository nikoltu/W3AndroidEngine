package com.etheller.warsmash.viewer5.gl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.glutils.GLVersion;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.RecordedContext;
import com.etheller.warsmash.viewer5.gl.GpuTimes.Part;

class GpuTimesTest {
	/** A card whose queries take the time the test says, and are answered when it says. */
	private static final class Card extends NoDrawing {
		private final Map<Integer, Integer> times = new HashMap<>();
		private final List<Integer> asked = new ArrayList<>();
		private int answered;
		private int bits = 32;
		private int now;
		private int running;
		private boolean disjoint;

		@Override
		public void glGetQueryiv(final int target, final int name, final IntBuffer into) {
			into.put(0, this.bits);
		}

		@Override
		public void glGetIntegerv(final int name, final IntBuffer into) {
			if (name == GpuTimes.GPU_DISJOINT) {
				into.put(0, this.disjoint ? 1 : 0);
				this.disjoint = false;
			}
		}

		@Override
		public void glEndQuery(final int target) {
			assertEquals(GpuTimes.TIME_ELAPSED, target);
			assertTrue(this.running != 0, "ended without a begin");
			this.times.put(this.running, this.now);
			this.now = 0;
			this.running = 0;
		}

		@Override
		public void glGetQueryObjectuiv(final int query, final int name, final IntBuffer into) {
			final int place = this.asked.lastIndexOf(query);
			assertTrue(place >= 0);
			final boolean there = place < this.answered;
			if (name == GL30.GL_QUERY_RESULT_AVAILABLE) {
				into.put(0, there ? 1 : 0);
			}
			else {
				assertTrue(there, "waited for a result");
				into.put(0, this.times.get(query));
			}
		}
	}

	private final Card card = new Card();
	private RecordedContext context;
	private Runnable restore;
	private final GpuTimes times = new GpuTimes();

	@BeforeEach
	void install() {
		this.context = new RecordedContext(this.card);
		this.restore = this.context.install();
		listen(this.context);
	}

	/** The recorded context answers itself what names an object, so the card hears of the begins from here. */
	private void listen(final RecordedContext context) {
		context.listener = (name, args) -> {
			if (name.equals("glBeginQuery")) {
				assertEquals(GpuTimes.TIME_ELAPSED, args[0]);
				assertEquals(0, this.card.running, "two at a time");
				this.card.running = (Integer) args[1];
				this.card.asked.add((Integer) args[1]);
			}
		};
	}

	@AfterEach
	void restore() {
		assertEquals(Collections.emptyList(), this.context.faults);
		this.restore.run();
	}

	private static void version(final Application.ApplicationType type, final String version, final String extension) {
		final GLVersion gl = new GLVersion(type, version, "", "");
		Gdx.graphics = (Graphics) Proxy.newProxyInstance(GpuTimesTest.class.getClassLoader(),
				new Class<?>[] { Graphics.class }, (proxy, method, args) -> {
					switch (method.getName()) {
					case "getGLVersion":
						return gl;
					case "supportsExtension":
						return args[0].equals(extension);
					default:
						throw new IllegalStateException(method.getName());
					}
				});
	}

	private static void phone() {
		version(Application.ApplicationType.Android, "OpenGL ES 3.2", "GL_EXT_disjoint_timer_query");
	}

	private void draw(final Part part, final double millis) {
		this.times.part(part);
		this.card.now += (int) (long) (millis * 1e6);
	}

	private void frame(final double ground, final double models) {
		this.times.beginFrame();
		draw(Part.GROUND, ground);
		draw(Part.MODELS, models);
		this.times.endFrame();
	}

	private void answerAll() {
		this.card.answered = this.card.asked.size();
	}

	/** Takes up what is there and says it, without a frame of its own. */
	private Map<String, String> result() {
		this.times.beginFrame();
		this.times.endFrame();
		final StringBuilder line = new StringBuilder();
		this.times.append(line);
		final Map<String, String> values = new HashMap<>();
		for (final String pair : line.toString().split(" ")) {
			final String[] sides = pair.split("=");
			assertEquals(2, sides.length, pair);
			values.put(sides[0], sides[1]);
		}
		return values;
	}

	@Test
	void theAverageAndTheGreatestOfEachPart() {
		frame(1, 2);
		frame(3, 4);
		answerAll();
		final Map<String, String> result = result();
		assertEquals("3", result.get("frames"));
		assertEquals("2", result.get("measured"));
		assertEquals("2.000", result.get("ground_avg"));
		assertEquals("3.000", result.get("ground_max"));
		assertEquals("3.000", result.get("models_avg"));
		assertEquals("4.000", result.get("models_max"));
		assertEquals("5.000", result.get("total_avg"));
		assertEquals("7.000", result.get("total_max"));
		assertEquals("0.000", result.get("water_avg"));
		this.times.restart();
		assertEquals("none", result().get("ground_avg"));
	}

	/** The see-through parts of models and particles take turns. */
	@Test
	void aPartInPiecesIsTheirSum() {
		this.times.beginFrame();
		for (int i = 0; i < 100; i++) {
			draw(Part.MODELS, 0.25);
			draw(Part.PARTICLES, 0.5);
			draw(Part.PARTICLES, 0.5);
		}
		this.times.endFrame();
		assertEquals(200, this.card.asked.size());
		answerAll();
		final Map<String, String> result = result();
		assertEquals("25.000", result.get("models_max"));
		assertEquals("100.000", result.get("particles_max"));
	}

	/** More than 2^31 nanoseconds do not turn negative. */
	@Test
	void aVeryLongTimeIsKept() {
		frame(3000, 1);
		answerAll();
		assertEquals("3000.000", result().get("ground_max"));
	}

	@Test
	void resultsAreTakenUpInOrderAsTheyArriveAndNeverWaitedFor() {
		frame(1, 0);
		frame(2, 0);
		frame(4, 0);
		assertEquals("0", result().get("measured"));
		this.card.answered = 3;
		assertEquals("1", result().get("measured"), "half of the second frame is not enough");
		assertEquals("1.000", result().get("ground_max"));
		this.card.answered = 4;
		assertEquals("2.000", result().get("ground_max"));
		answerAll();
		assertEquals("4.000", result().get("ground_max"));
	}

	@Test
	void whileTooManyFramesWaitNoMoreAreMeasured() {
		for (int i = 0; i < (GpuTimes.FRAMES + 3); i++) {
			frame(1, 1);
		}
		assertEquals(GpuTimes.FRAMES * 2, this.card.asked.size());
		answerAll();
		final Map<String, String> result = result();
		assertEquals("3", result.get("skipped"));
		assertEquals("" + GpuTimes.FRAMES, result.get("measured"));
		final int queries = this.context.made.get("Query");
		for (int i = 0; i < 50; i++) {
			frame(1, 1);
			answerAll();
		}
		assertEquals(queries, this.context.made.get("Query"), "the queries are used again");
	}

	@Test
	void aFrameOfTooManyPiecesIsLeftOut() {
		this.times.beginFrame();
		for (int i = 0; i < GpuTimes.MOST_PIECES; i++) {
			draw(Part.MODELS, 1);
			draw(Part.PARTICLES, 1);
		}
		this.times.endFrame();
		answerAll();
		final Map<String, String> result = result();
		assertEquals("0", result.get("measured"));
		assertEquals("1", result.get("spoiled"));
	}

	@Test
	void aDisturbedClockSpoilsEveryFrameThatWaited() {
		phone();
		this.card.disjoint = true;
		frame(1, 1);
		answerAll();
		assertEquals("1", result().get("measured"), "what was before the first frame does not count");
		frame(9, 9);
		answerAll();
		frame(1, 1);
		this.card.answered = this.card.asked.size() - 2;
		frame(9, 9);
		this.card.disjoint = true;
		answerAll();
		final Map<String, String> result = result();
		assertEquals("2", result.get("spoiled"));
		assertEquals("2", result.get("measured"));
		assertEquals("9.000", result.get("ground_max"));
		frame(2, 2);
		answerAll();
		assertEquals("3", result().get("measured"));
	}

	@Test
	void aDisturbedClockSpoilsFramesStillOnTheirWay() {
		phone();
		frame(1, 1);
		frame(9, 9);
		this.card.answered = 2;
		this.card.disjoint = true;
		assertEquals("0", result().get("measured"));
		answerAll();
		final Map<String, String> result = result();
		assertEquals("0", result.get("measured"));
		assertEquals("2", result.get("spoiled"));
	}

	@Test
	void theDesktopIsNotAskedForTheFlagItDoesNotHave() {
		frame(1, 1);
		answerAll();
		result();
		assertEquals(null, this.context.calls.get("glGetIntegerv"));
	}

	private void unavailable() {
		frame(1, 1);
		final Map<String, String> result = result();
		assertEquals("2", result.get("frames"));
		assertEquals("0", result.get("measured"));
		for (final Part part : Part.values()) {
			final String name = part.name().toLowerCase(java.util.Locale.ROOT);
			assertEquals("not_available", result.get(name + "_avg"));
			assertEquals("not_available", result.get(name + "_max"));
		}
		assertEquals(null, this.context.calls.get("glBeginQuery"));
		assertEquals(null, this.context.calls.get("glGenQueries"));
		this.times.dispose();
	}

	@Test
	void aPhoneWithoutTheExtensionSaysSo() {
		version(Application.ApplicationType.Android, "OpenGL ES 3.2", "none");
		unavailable();
	}

	@Test
	void anOldDesktopDriverSaysSo() {
		version(Application.ApplicationType.Desktop, "3.2", "none");
		unavailable();
	}

	@Test
	void aClockWithoutBitsIsNone() {
		this.card.bits = 0;
		unavailable();
	}

	@Test
	void anOldDesktopDriverWithTheExtensionIsMeasured() {
		version(Application.ApplicationType.Desktop, "3.2", "GL_ARB_timer_query");
		frame(1, 1);
		answerAll();
		assertEquals("1", result().get("measured"));
	}

	@Test
	void anotherContextStartsWithItsOwnQueries() {
		frame(1, 1);
		frame(1, 1);
		answerAll();
		final RecordedContext lost = this.context;
		this.context = lost.lose();
		listen(this.context);
		assertEquals("0", result().get("measured"), "what waited went with the old context");
		frame(3, 1);
		answerAll();
		assertEquals("3.000", result().get("ground_max"));
		assertEquals(Collections.emptyList(), lost.faults);
		this.times.dispose();
		assertEquals(Collections.emptyMap(), this.context.alive());
	}

	@Test
	void aContextLostBetweenTwoFramesLeavesTheDeleteAlone() {
		frame(1, 1);
		final RecordedContext lost = this.context;
		this.context = lost.lose();
		this.times.dispose();
		assertEquals(Collections.emptyList(), lost.faults);
	}

	@Test
	void aRestartWithoutWhatWaitsForgetsTheFramesBefore() {
		frame(9, 9);
		this.times.restartWithoutWaiting();
		frame(1, 1);
		answerAll();
		final Map<String, String> result = result();
		assertEquals("1", result.get("measured"));
		assertEquals("1.000", result.get("ground_max"));
	}
}
