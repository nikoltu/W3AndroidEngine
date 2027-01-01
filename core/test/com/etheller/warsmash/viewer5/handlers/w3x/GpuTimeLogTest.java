package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.GL30;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.datasources.LayeredDataSource;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.RecordedContext;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.gl.GpuTimes.Part;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GameOptions;

/** The lines of a run that measures the graphics card, in a world drawn by a driver that answers its queries. */
class GpuTimeLogTest extends WorldFrameRig {
	private static final long SECOND = 1_000_000_000L;

	private static RecordedContext context;
	private final List<String> lines = new ArrayList<>();

	@Override
	NoDrawing driver() {
		if (context == null) {
			context = new RecordedContext(new NoDrawing() {
				@Override
				public void glGetIntegerv(final int name, final IntBuffer into) {
					if ((name == GL30.GL_MAX_TEXTURE_IMAGE_UNITS) || (name == GL30.GL_MAX_COMBINED_TEXTURE_IMAGE_UNITS)) {
						into.put(0, 64);
					}
				}

				@Override
				public void glGetQueryiv(final int target, final int name, final IntBuffer into) {
					into.put(0, 32);
				}

				@Override
				public void glGetQueryObjectuiv(final int query, final int name, final IntBuffer into) {
					into.put(0, name == GL30.GL_QUERY_RESULT_AVAILABLE ? 1 : 500_000);
				}
			});
		}
		return context;
	}

	@AfterEach
	void end() {
		GameOptions.get().endMeasuring();
		GameOptions.get().setAmbientOcclusion(false);
		GameOptions.get().setEdgeSmoothing(false);
		assertEquals(Collections.emptyList(), context.faults);
		context = null;
	}

	private void packageGraphics() {
		this.map.setRenderScale(1f);
		final LayeredDataSource data = TestObjects.allocate(LayeredDataSource.class);
		TestObjects.set(data, "graphics", GraphicsSet.DE);
		TestObjects.set(this.map, "gameDataSource", data);
	}

	private GpuTimeLog measure(final String plan) {
		final GpuTimeLog log = new GpuTimeLog(this.map, plan, this.lines::add);
		this.map.measureGpu(log);
		return log;
	}

	private List<String> callsOfAFrame() {
		final List<String> calls = new ArrayList<>();
		context.listener = (name, args) -> calls.add(name);
		frame();
		if (this.map.gpuTimes != null) {
			this.map.gpuTimes.endFrame();
		}
		context.listener = null;
		return calls;
	}

	private void warmUp() {
		for (int i = 0; i < 12; i++) {
			frame();
		}
	}

	/** Measuring asks the queries between what is drawn anyway; without it there is none. */
	@Test
	void aMeasuredFrameIsDrawnLikeAnyOther() {
		measureAFrame(1000, "particles", "mixed");
	}

	/** In a crowd, a query for every turn would cost more than what it asks for. */
	@Test
	void modelsAndParticlesThatTakeTooManyTurnsAreMeasuredTogether() {
		assertTrue(measureAFrame(64, "mixed", "particles") < 40);
	}

	private int measureAFrame(final int mostTurns, final String drawn, final String notDrawn) {
		packageGraphics();
		GameOptions.get().setAmbientOcclusion(true);
		GameOptions.get().setEdgeSmoothing(true);
		final GpuTimeLog log = measure(null);
		TestObjects.set(log.getTimes(), "mostTurns", mostTurns);
		warmUp();
		this.map.gpuTimes.endFrame();
		final List<String> with = callsOfAFrame();
		// the next frame is close enough to need the same calls
		this.map.gpuTimes = null;
		final List<String> without = callsOfAFrame();
		assertFalse(without.stream().anyMatch(call -> call.contains("Quer")));
		assertEquals(Collections.frequency(with, "glBeginQuery"), Collections.frequency(with, "glEndQuery"));
		final StringBuilder line = new StringBuilder();
		log.getTimes().append(line);
		for (final String part : new String[] { "ground", "models", drawn, "ambient_occlusion", "edge_smoothing",
				"interface" }) {
			assertFalse(line.toString().contains(part + "_max=0.000"), part + " in " + line);
		}
		assertTrue(line.toString().contains("depth_of_field_max=0.000"), line.toString());
		assertTrue(line.toString().contains(notDrawn + "_max=0.000"), line.toString());
		for (final String call : new String[] { "glDrawArrays", "glDrawElements", "glDrawElementsInstanced",
				"glUseProgram", "glBindFramebuffer", "glBindTexture" }) {
			assertEquals(Collections.frequency(without, call), Collections.frequency(with, call), call);
		}
		return Collections.frequency(with, "glBeginQuery");
	}

	@Test
	void aLineComesEveryFiveSecondsAndAtEachStepOfThePlan() {
		packageGraphics();
		warmUp();
		final GpuTimeLog log = measure("ao:on@7, hdr:on@7,window:full@7,ao:off@12,oops,edge:maybe@12,shadows:high@12");
		assertEquals(Arrays.asList("switch=oops result=refused reason=unreadable"), this.lines);
		this.lines.clear();
		long now = 40 * SECOND;
		for (int i = 0; i <= 130; i++, now += SECOND / 10) {
			log.beginFrame(now);
			this.map.gpuTimes.part(Part.MODELS);
			this.map.gpuTimes.endFrame();
			assertEquals((i >= 70) && (i < 120), GameOptions.get().isAmbientOcclusion(), "at " + i);
		}
		assertEquals(9, this.lines.size());
		assertTrue(this.lines.get(0).startsWith("at=5.0 seconds=5.0 frames=50 measured=49 skipped=0 spoiled=0 "
				+ "total_avg=0.500 total_max=0.500 sun_shadows_avg=0.000 "), this.lines.get(0));
		assertTrue(this.lines.get(0).contains(" models_avg=0.500 models_max=0.500 "));
		assertTrue(this.lines.get(0).contains(" width=800 height=600 world_width=800 world_height=600 hd=on hdr=off"
				+ " sw_scale=100 sw_ao=off "), this.lines.get(0));
		assertTrue(this.lines.get(1).startsWith("at=7.0 seconds=2.0 "));
		assertEquals("switch=ao:on@7 result=done", this.lines.get(2));
		assertEquals("switch=hdr:on@7 result=refused reason=unknown_name", this.lines.get(3));
		assertEquals("switch=window:full@7 result=refused reason=next_game", this.lines.get(4));
		assertTrue(this.lines.get(5).startsWith("at=12.0 seconds=5.0 "));
		assertTrue(this.lines.get(5).contains(" sw_ao=on "));
		assertEquals("switch=ao:off@12 result=done", this.lines.get(6));
		assertEquals("switch=edge:maybe@12 result=refused reason=unknown_value", this.lines.get(7));
		assertEquals("switch=shadows:high@12 result=refused reason=next_game", this.lines.get(8));
	}

	@Test
	void whatCannotChangeNowIsRefusedWithItsReason() {
		final GpuTimeLog log = measure(
				"ao:on@0,water:on@0,grass:on@0,pointshadows:on@0,hdparticles:on@0,shadows:high@0,scale:20@0,scale:50@0,dof:on@0,edge:on@0");
		log.beginFrame(0);
		final List<String> expected = new ArrayList<>();
		for (final String name : new String[] { "ao", "water", "grass", "pointshadows" }) {
			expected.add("switch=" + name + ":on@0 result=refused reason=needs_hd_graphics");
		}
		expected.add("switch=hdparticles:on@0 result=refused reason=next_game");
		expected.addAll(Arrays.asList("switch=shadows:high@0 result=refused reason=next_game",
				"switch=scale:20@0 result=refused reason=unknown_value", "switch=scale:50@0 result=done",
				"switch=dof:on@0 result=done", "switch=edge:on@0 result=done"));
		assertTrue(this.lines.containsAll(expected), this.lines.toString());
		assertEquals(0.5f, this.map.getRenderScale());
		log.dispose();
		assertFalse(GameOptions.get().isDepthOfField());
		assertFalse(GameOptions.get().isEdgeSmoothing());
	}

	/** A player is not offered the grass; the depth of field draws without the script that asks for it. */
	@Test
	void grassAndDepthOfFieldCanBeMeasured() {
		packageGraphics();
		this.map.setRenderScale(1f);
		final GpuTimeLog log = measure("grass:on@0,dof:on@0");
		log.beginFrame(0);
		assertEquals(Arrays.asList("switch=grass:on@0 result=done", "switch=dof:on@0 result=done"), this.lines);
		assertTrue(GameOptions.get().isGroundGrass());
		assertTrue(this.map.focusedWorld());
		assertFalse(GameOptions.availableGroundGrass());
		log.dispose();
		assertFalse(GameOptions.get().isGroundGrass());
		assertFalse(this.map.focusedWorld());
	}

	@Test
	void pointLightShadowsChangeInTheRunningGame() {
		reforgedGraphics();
		final PointShadowManager shadows = GraphicsSwitchPlan.pointShadows(this.map);
		shadows.setOption(1);
		final GpuTimeLog log = measure("pointshadows:off@0,pointshadows:on@1");
		log.beginFrame(0);
		assertEquals(0, shadows.getOption());
		log.beginFrame(SECOND);
		assertEquals(2, shadows.getOption());
		assertEquals("switch=pointshadows:on@1 result=done", this.lines.get(this.lines.size() - 1));
		log.dispose();
		assertEquals(1, shadows.getOption(), "as the game started");
	}

	private void reforgedGraphics() {
		packageGraphics();
		TestObjects.set(TestObjects.get(this.map, "gameDataSource"), "graphics", GraphicsSet.REFORGED);
		this.map.getDynamicShadowManager().setModelShadows(true);
		GameOptions.get().noteStartedUnitShadows(GameOptions.UNIT_SHADOWS_FULL);
	}

	/** Every feature is off and on for ten seconds in turn; the card of this test takes half a millisecond per feature on. */
	@Test
	void allComparesEveryFeatureAndSaysWhatEachCosts() {
		reforgedGraphics();
		GameOptions.get().setEdgeSmoothing(true);
		final GpuTimeLog log = measure("all");
		final GameOptions options = GameOptions.get();
		for (int i = 0; i <= 1550; i++) {
			log.beginFrame((i * SECOND) / 10);
			final Part[] parts = Part.values();
			int part = 0;
			this.map.gpuTimes.part(parts[part++]);
			this.map.gpuTimes.part(parts[part++]);
			for (final boolean on : new boolean[] { options.isAmbientOcclusion(), options.isDepthOfField(),
					options.isEdgeSmoothing(), options.isHdWaterDetail(), options.isGroundGrass(),
					GraphicsSwitchPlan.pointShadows(this.map).getOption() > 0, options.isUnitShadows() }) {
				if (on) {
					this.map.gpuTimes.part(parts[part++]);
				}
			}
			this.map.gpuTimes.endFrame();
		}
		final List<String> compared = new ArrayList<>();
		final List<String> results = new ArrayList<>();
		for (final String line : this.lines) {
			if (line.startsWith("compare=")) {
				compared.add(line.substring(8));
			}
			else if (line.startsWith("feature=")) {
				results.add(line);
			}
		}
		assertEquals(Arrays.asList("ao:off", "ao:on", "dof:off", "dof:on", "edge:off", "edge:on", "water:off",
				"water:on", "grass:off", "grass:on", "pointshadows:off", "pointshadows:on", "shadows:off", "shadows:on"),
				compared);
		assertEquals(8, results.size());
		final String cost = " result=done off_avg=1.500 on_avg=2.000 diff_ms=0.500 diff_pct=33.3 frames_off=89 frames_on=89"
				+ " scale_off=100 scale_on=100 drawn=";
		assertEquals("feature=ao" + cost + "yes", results.get(0));
		assertEquals("feature=dof" + cost + "yes", results.get(1));
		assertEquals("feature=edge" + cost + "yes", results.get(2));
		assertEquals("feature=water" + cost + "yes", results.get(3));
		assertEquals("feature=grass" + cost + "yes", results.get(4));
		assertEquals("feature=hdparticles result=refused reason=next_game", results.get(5));
		assertEquals("feature=pointshadows" + cost + "no", results.get(6), "there is no light");
		assertEquals("feature=shadows result=done off_avg=1.000 on_avg=1.500 diff_ms=0.500 diff_pct=50.0 frames_off=89"
				+ " frames_on=89 scale_off=100 scale_on=100 drawn=yes", results.get(7));
		assertTrue(options.isEdgeSmoothing(), "the player's own options are back");
		assertFalse(options.isGroundGrass());
	}

	@Test
	void aRunEndedEarlySaysWhatItCompared() {
		packageGraphics();
		final GpuTimeLog log = measure("all@3");
		for (int i = 0; i <= 300; i++) {
			log.beginFrame((i * SECOND) / 10);
			this.map.gpuTimes.part(Part.MODELS);
		}
		this.lines.clear();
		log.dispose();
		assertEquals(8, this.lines.size());
		assertTrue(this.lines.get(0).startsWith("feature=ao result=done off_avg=0.500 on_avg=0.500 diff_ms=0.000 "),
				this.lines.get(0));
		assertEquals("feature=dof result=not_finished", this.lines.get(1));
		assertEquals("feature=pointshadows result=refused reason=needs_hd_graphics", this.lines.get(6));
	}

	@Test
	void aRunThatDoesNotAskIsNotMeasured() {
		GpuTimeLog.startIfAsked(this.map);
		assertNull(this.map.gpuTimes);
	}
}
