package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.Buffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.BiPredicate;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.datasources.LayeredDataSource;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.RecordedContext;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.ModelInstance;
import com.etheller.warsmash.viewer5.RenderScaler;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GameOptions;

/** The pictures the world is drawn into on its way to the screen, as settings change and as the memory runs out. */
class WorldTargetsTest extends WorldFrameRig {
	/** A driver that has no memory for some of the pictures without data. */
	private static final class Memory extends NoDrawing {
		private final List<String> made = new ArrayList<>();
		private BiPredicate<Integer, Integer> refuses = (format, pixels) -> false;
		private int error;
		private int status = GL20.GL_FRAMEBUFFER_COMPLETE;

		private void make(final int format, final int width, final int height) {
			final boolean refused = this.refuses.test(format, width * height);
			this.made.add(width + "x" + height + (refused ? " refused" : ""));
			if (refused) {
				this.error = GL20.GL_OUT_OF_MEMORY;
			}
		}

		@Override
		public void glTexImage2D(final int target, final int level, final int internalformat, final int width,
				final int height, final int border, final int format, final int type, final Buffer pixels) {
			if (pixels == null) {
				make(internalformat, width, height);
			}
		}

		@Override
		public void glRenderbufferStorage(final int target, final int internalformat, final int width, final int height) {
			make(internalformat, width, height);
		}

		@Override
		public int glCheckFramebufferStatus(final int target) {
			return this.status;
		}

		@Override
		public int glGetError() {
			final int error = this.error;
			this.error = 0;
			return error;
		}
	}

	private static RecordedContext context;
	/** What the picture of the world is drawn into. */
	private int others;
	private static Memory memory;

	@Override
	NoDrawing driver() {
		if (context == null) {
			memory = new Memory();
			context = new RecordedContext(memory);
		}
		return context;
	}

	@AfterEach
	void forgetTheContext() {
		GameOptions.get().setUnitShadowMode(GameOptions.UNIT_SHADOWS_FULL);
		GameOptions.get().setEdgeSmoothing(false);
		GameOptions.get().setAmbientOcclusion(false);
		GameOptions.get().setDepthOfField(false);
		context = null;
	}

	private DynamicShadowManager castShadows() {
		frame();
		final DynamicShadowManager shadows = this.map.getDynamicShadowManager();
		shadows.setModelShadows(true);
		shadows.setReceiveShadows(true);
		GameOptions.get().setUnitShadowMode(GameOptions.UNIT_SHADOWS_FULL);
		for (final ModelInstance instance : this.map.worldScene.instances) {
			((MdxComplexInstance) instance).groundShadow = true;
		}
		memory.made.clear();
		this.others = targets();
		return shadows;
	}

	private int targets() {
		return context.alive().getOrDefault("Framebuffer", 0) - this.others;
	}

	@Test
	void shadowsSwitchedOffHoldNoTargets() {
		final DynamicShadowManager shadows = castShadows();
		frame();
		assertEquals(2, targets());
		assertTrue(shadows.groundShadowMask() != 0);
		GameOptions.get().setUnitShadowMode(GameOptions.UNIT_SHADOWS_OFF);
		frame();
		assertEquals(0, targets());
		assertEquals(0, shadows.groundShadowMask());
		GameOptions.get().setUnitShadowMode(GameOptions.UNIT_SHADOWS_FULL);
		frame();
		assertEquals(2, targets());
		assertEquals(Collections.emptyList(), context.faults);
	}

	@Test
	void theShadowsAreMadeSmallerUntilTheMemoryDoes() {
		final DynamicShadowManager shadows = castShadows();
		final Rectangle world = this.map.worldScene.camera.rect;
		final int width = (int) world.width;
		final int height = (int) world.height;
		memory.refuses = (format, pixels) -> pixels > (format == GL20.GL_DEPTH_COMPONENT16 ? 1 << 20
				: (width * height) / 5);
		for (int i = 0; i < 5; i++) {
			frame();
		}
		assertEquals(Arrays.asList(width + "x" + height + " refused",
				((width + 1) / 2) + "x" + ((height + 1) / 2) + " refused", ((width + 3) / 4) + "x" + ((height + 3) / 4),
				"2048x2048 refused", "1024x1024"), memory.made);
		assertEquals(2, targets());
		assertTrue(shadows.isReceiving());
		assertTrue(shadows.groundShadowMask() != 0);
		assertEquals(Collections.emptyList(), context.faults);
	}

	@Test
	void withoutAnyMemoryTheWorldIsDrawnWithoutThem() {
		final DynamicShadowManager shadows = castShadows();
		memory.refuses = (format, pixels) -> true;
		for (int i = 0; i < 5; i++) {
			frame();
		}
		assertEquals(3, memory.made.size(), memory.made.toString());
		assertFalse(shadows.isModelShadows());
		assertEquals(0, targets());
		assertEquals(Collections.emptyList(), context.faults);
	}

	/** Not for want of memory: a smaller one would be refused as well. */
	@Test
	void aDeviceThatCannotDrawIntoTheMaskIsNotAskedForSmallerOnes() {
		final DynamicShadowManager shadows = castShadows();
		memory.status = GL20.GL_FRAMEBUFFER_UNSUPPORTED;
		frame();
		assertEquals(2, memory.made.size(), "with one channel and with four: " + memory.made);
		assertFalse(shadows.isModelShadows());
	}

	@Test
	void aPictureTheMemoryDidNotDoForIsTriedAgainWhenItIsSmaller() {
		final RenderScaler scaler = new RenderScaler();
		memory.made.clear();
		memory.refuses = (format, pixels) -> pixels > 200_000;
		for (int i = 0; i < 3; i++) {
			assertFalse(scaler.begin(1000, 500, 0.8f));
		}
		assertEquals(Collections.singletonList("800x400 refused"), memory.made.subList(0, 1));
		final int tries = memory.made.size();
		assertTrue(tries <= 2, memory.made.toString());
		assertEquals(0, targets());
		assertTrue(scaler.begin(1000, 500, 0.5f));
		assertEquals(1, targets());
		// back to the size that failed: the one in use is let go
		assertFalse(scaler.begin(1000, 500, 0.8f));
		assertEquals(0, targets());
		assertEquals(tries + 2, memory.made.size());
		assertEquals(Collections.emptyList(), context.faults);
	}

	@Test
	void halfFloatsThatTookTooMuchGiveWayToEightBits() {
		final RenderScaler scaler = new RenderScaler();
		memory.refuses = (format, pixels) -> (format == GL30.GL_RGBA16F) && (pixels > 200_000);
		assertTrue(scaler.begin(1000, 500, 0.8f, true));
		assertFalse(scaler.isHdr());
		memory.made.clear();
		assertTrue(scaler.begin(1000, 500, 0.8f, true));
		assertEquals(Collections.emptyList(), memory.made);
		assertTrue(scaler.begin(1000, 500, 0.5f, true));
		assertTrue(scaler.isHdr());
		assertEquals(1, targets());
	}

	/** It is on the first unit from being laid over the ground, and nothing new was sent to a texture there since. */
	@Test
	void theMaskIsNotReadWhileItIsDrawn() {
		final DynamicShadowManager shadows = castShadows();
		frame();
		final int mask = shadows.groundShadowMask();
		final int maskTarget = (Integer) TestObjects.get(shadows, "maskFramebuffer");
		final int[] unit = { 0 };
		final int[] target = { 0 };
		final int[] bound = new int[32];
		final int[] draws = { 0, 0 };
		context.listener = (name, args) -> {
			if (name.equals("glActiveTexture")) {
				unit[0] = (Integer) args[0] - GL20.GL_TEXTURE0;
			}
			else if (name.equals("glBindTexture")) {
				bound[unit[0]] = (Integer) args[1];
			}
			else if (name.equals("glBindFramebuffer")) {
				target[0] = (Integer) args[1];
			}
			else if (name.startsWith("glDraw") && (target[0] == maskTarget)) {
				draws[bound[0] == mask ? 1 : 0]++;
			}
		};
		Gdx.gl30.glActiveTexture(GL20.GL_TEXTURE0);
		Gdx.gl30.glBindTexture(GL20.GL_TEXTURE_2D, mask);
		assertTrue(shadows.renderUnitShadowMask(this.map.webGL, this.map.worldScene, this.map.terrain));
		assertTrue(draws[0] > 0);
		assertEquals(0, draws[1]);
	}

	private static int textures() {
		return context.alive().getOrDefault("Texture", 0);
	}

	/** At the full size, below it and with half floats: one picture of the screen, taken once a frame and let go. */
	@Test
	void theEdgesAreSmoothedOnlyWhileThePlayerWantsIt() {
		final Rectangle world = this.map.worldScene.camera.rect;
		final int[] copies = { 0 };
		context.listener = (name, args) -> {
			if (name.startsWith("glCopyTex")) {
				copies[0]++;
				assertEquals((int) world.width, args[args.length - (name.contains("Sub") ? 2 : 3)]);
			}
		};
		for (final float scale : new float[] { 1f, 0.5f }) {
			this.map.setRenderScale(scale);
			GameOptions.get().setEdgeSmoothing(false);
			// the first frames make textures of their own
			for (int i = 0; i < 12; i++) {
				frame();
			}
			final Object alive = new java.util.TreeMap<>(context.alive());
			final int before = textures();
			copies[0] = 0;
			frame();
			assertEquals(0, copies[0]);
			GameOptions.get().setEdgeSmoothing(true);
			for (int i = 1; i <= 3; i++) {
				frame();
				assertEquals(i, copies[0]);
				assertEquals(before + 1, textures());
			}
			GameOptions.get().setEdgeSmoothing(false);
			frame();
			assertEquals(3, copies[0]);
			assertEquals(before, textures());
			assertEquals(alive.toString().replaceAll("Program=\\d+|Shader=\\d+", ""),
					new java.util.TreeMap<>(context.alive()).toString().replaceAll("Program=\\d+|Shader=\\d+", ""));
		}
		assertEquals(Collections.emptyList(), context.faults);
	}

	@Test
	void withoutMemoryForItsPictureTheEdgesStay() {
		final RenderScaler scaler = new RenderScaler();
		final Rectangle world = new Rectangle(0, 0, 800, 400);
		final int before = textures();
		context.listener = (name, args) -> {
			if (name.equals("glCopyTexImage2D")) {
				memory.error = GL20.GL_OUT_OF_MEMORY;
				memory.made.add("copy");
			}
		};
		memory.made.clear();
		scaler.smoothEdges(this.map.webGL, world, true);
		scaler.smoothEdges(this.map.webGL, world, true);
		assertEquals(Collections.singletonList("copy"), memory.made);
		assertEquals(before, textures());
		scaler.disposeAll();
		assertEquals(Collections.emptyList(), context.faults);
	}

	private void packageGraphics() {
		this.map.setRenderScale(1f);
		final LayeredDataSource data = TestObjects.allocate(LayeredDataSource.class);
		TestObjects.set(data, "graphics", GraphicsSet.DE);
		TestObjects.set(this.map, "gameDataSource", data);
	}

	private List<String> callsOfAFrame() {
		final List<String> calls = new ArrayList<>();
		context.listener = (name, args) -> calls.add(name);
		frame();
		context.listener = null;
		return calls;
	}

	private void warmUp() {
		for (int i = 0; i < 12; i++) {
			frame();
		}
	}

	/** At the full size, below it and with half floats: the depth is a texture only while the player wants it. */
	@Test
	void theCornersAreDarkenedOnlyWhileThePlayerWantsIt() {
		packageGraphics();
		for (int kind = 0; kind < 3; kind++) {
			this.map.setRenderScale(kind == 1 ? 0.5f : 1f);
			this.map.setHdrWanted(kind == 2);
			warmUp();
			final int textures = textures();
			final int targets = targets();
			final List<String> before = callsOfAFrame();
			GameOptions.get().setAmbientOcclusion(true);
			memory.made.clear();
			frame();
			final int size = kind == 1 ? 2 : 1;
			final String world = (800 / size) + "x" + (600 / size);
			assertEquals(Arrays.asList(world, world, (400 / size) + "x" + (300 / size)), memory.made.subList(0, 3));
			assertEquals(textures + 2, textures());
			assertEquals(targets + (kind == 0 ? 3 : 2), targets());
			memory.made.clear();
			final List<String> with = callsOfAFrame();
			assertEquals(Collections.emptyList(), memory.made);
			assertEquals(textures + 2, textures());
			assertTrue(Collections.frequency(with, "glDrawArrays") >= Collections.frequency(before, "glDrawArrays") + 2);
			GameOptions.get().setAmbientOcclusion(false);
			warmUp();
			assertEquals(textures, textures());
			assertEquals(targets, targets());
			final List<String> after = callsOfAFrame();
			assertTrue(before.containsAll(after));
			for (final String call : new String[] { "glDrawArrays", "glBindFramebuffer", "glUseProgram", "glViewport" }) {
				assertEquals(Collections.frequency(before, call), Collections.frequency(after, call), call);
			}
		}
		assertEquals(Collections.emptyList(), context.faults);
	}

	@Test
	void classicGraphicsStayAsTheyWere() {
		this.map.setRenderScale(1f);
		warmUp();
		final int targets = targets();
		GameOptions.get().setAmbientOcclusion(true);
		frame();
		assertEquals(targets, targets());
	}

	/** The depth is read while the picture without it is drawn on, and the world goes on where it was. */
	@Test
	void theDepthIsNotReadWhileItIsDrawn() {
		packageGraphics();
		GameOptions.get().setAmbientOcclusion(true);
		warmUp();
		final RenderScaler scaler = this.map.renderScaler;
		final int world = (Integer) TestObjects.get(scaler, "framebuffer");
		final int depth = (Integer) TestObjects.get(scaler, "depthBuffer");
		final int[] target = { 0 };
		final int[] unit = { 0 };
		final int[] bound = new int[64];
		final int[] draws = { 0, 0 };
		context.listener = (name, args) -> {
			if (name.equals("glActiveTexture")) {
				unit[0] = (Integer) args[0] - GL20.GL_TEXTURE0;
			}
			else if (name.equals("glBindTexture")) {
				bound[unit[0]] = (Integer) args[1];
			}
			else if (name.equals("glBindFramebuffer")) {
				target[0] = (Integer) args[1];
			}
			else if (name.startsWith("glDraw") && Arrays.stream(bound).anyMatch(texture -> texture == depth)) {
				draws[target[0] == world ? 1 : 0]++;
			}
		};
		assertTrue(scaler.begin(800, 600, 1f, false, true));
		scaler.occlude(this.map.webGL, this.map.worldScene.camera, this.map.worldScene.fogSettings, 1f);
		assertEquals(world, target[0]);
		scaler.end(this.map.webGL, this.map.worldScene.camera.rect, 1f);
		frame();
		assertEquals(4, draws[0]);
		assertEquals(0, draws[1]);
	}

	@Test
	void withoutADepthTextureTheWorldIsDrawnAsBefore() {
		packageGraphics();
		warmUp();
		final int textures = textures();
		final int targets = targets();
		memory.refuses = (format, pixels) -> format == GL30.GL_DEPTH_COMPONENT24;
		GameOptions.get().setAmbientOcclusion(true);
		memory.made.clear();
		frame();
		final int tries = memory.made.size();
		assertEquals(2, tries, memory.made.toString());
		for (int i = 0; i < 3; i++) {
			frame();
		}
		assertEquals(tries, memory.made.size());
		assertEquals(textures, textures());
		assertEquals(targets, targets());
		assertEquals(Collections.emptyList(), context.faults);
	}

	/** What fails is found out: the half floats, or the sharpened picture, and not the depth that came with them. */
	@Test
	void theDepthIsNotBlamedForThePictureThatCannotBeMade() {
		for (int kind = 0; kind < 2; kind++) {
			final RenderScaler scaler = new RenderScaler();
			final int colour = kind == 0 ? GL30.GL_RGBA16F : GL30.GL_RGBA8;
			final int[] refused = { 0 };
			memory.refuses = (format, pixels) -> (format == colour) && (refused[0]++ < 2);
			scaler.setSharpen(kind == 0 ? 0 : 1);
			assertTrue(scaler.begin(1000, 500, 0.8f, kind == 0, true, true));
			assertFalse(scaler.isHdr());
			assertTrue(scaler.canOcclude());
			assertTrue(scaler.canFocus());
			assertEquals(true, TestObjects.get(scaler, "depthTexture"));
			memory.made.clear();
			assertTrue(scaler.begin(1000, 500, 0.8f, kind == 0, true, true));
			assertEquals(Collections.emptyList(), memory.made);
			scaler.disposeAll();
		}
		assertEquals(Collections.emptyList(), context.faults);
	}

	@Test
	void withoutMemoryForItsOwnTargetItIsSwitchedOff() {
		packageGraphics();
		warmUp();
		final int textures = textures();
		final int targets = targets();
		memory.refuses = (format, pixels) -> pixels == 400 * 300;
		GameOptions.get().setAmbientOcclusion(true);
		for (int i = 0; i < 3; i++) {
			frame();
		}
		assertFalse(this.map.renderScaler.canOcclude());
		assertFalse(GameOptions.availableAmbientOcclusion());
		assertEquals(textures, textures());
		assertEquals(targets, targets());
		assertEquals(Collections.emptyList(), context.faults);
	}

	private void focus(final float distance, final float scale) {
		this.map.scriptUiState.setCameraFocalDistance(distance);
		this.map.scriptUiState.setDepthOfFieldScale(scale);
	}

	/** With all graphics, at the full size, below it and with half floats: only a script and the player together blur. */
	@Test
	void theWorldIsBlurredOnlyWhileAScriptFocusesAndThePlayerWantsIt() {
		for (int kind = 0; kind < 3; kind++) {
			if (kind == 2) {
				packageGraphics();
			}
			this.map.setRenderScale(kind == 1 ? 0.5f : 1f);
			this.map.setHdrWanted(kind == 2);
			warmUp();
			final int textures = textures();
			final int targets = targets();
			final List<String> before = callsOfAFrame();
			final float[][] sharp = { { 1000, 500, 0 }, { 0, 0, 1 }, { 1000, 0, 1 }, { 0, 500, 1 }, { -5, 500, 1 } };
			memory.made.clear();
			for (final float[] values : sharp) {
				focus(values[0], values[1]);
				GameOptions.get().setDepthOfField(values[2] == 1);
				final List<String> calls = callsOfAFrame();
				assertTrue(before.containsAll(calls));
				assertEquals(Collections.frequency(before, "glDrawArrays"), Collections.frequency(calls, "glDrawArrays"));
				assertEquals(Collections.emptyList(), memory.made);
			}
			focus(1000, 500);
			frame();
			final String world = kind == 1 ? "400x300" : "800x600";
			assertEquals(Arrays.asList(world, world, world), memory.made.subList(0, 3));
			assertEquals(textures + 2, textures());
			assertEquals(targets + (kind == 0 ? 3 : 2), targets());
			memory.made.clear();
			final List<String> with = callsOfAFrame();
			assertEquals(Collections.emptyList(), memory.made);
			assertTrue(Collections.frequency(with, "glDrawArrays") > Collections.frequency(before, "glDrawArrays"));
			focus(1000, 0);
			warmUp();
			assertEquals(textures, textures());
			assertEquals(targets, targets());
			GameOptions.get().setDepthOfField(false);
		}
		assertEquals(Collections.emptyList(), context.faults);
	}

	@Test
	void theDepthTextureIsThereWhileEitherOfTheTwoNeedsIt() {
		packageGraphics();
		warmUp();
		final int textures = textures();
		focus(1000, 500);
		GameOptions.get().setAmbientOcclusion(true);
		GameOptions.get().setDepthOfField(true);
		frame();
		assertEquals(textures + 3, textures());
		final Object depth = TestObjects.get(this.map.renderScaler, "depthBuffer");
		GameOptions.get().setAmbientOcclusion(false);
		frame();
		assertEquals(textures + 2, textures());
		assertEquals(depth, TestObjects.get(this.map.renderScaler, "depthBuffer"));
		GameOptions.get().setAmbientOcclusion(true);
		GameOptions.get().setDepthOfField(false);
		frame();
		assertEquals(textures + 2, textures());
		assertEquals(depth, TestObjects.get(this.map.renderScaler, "depthBuffer"));
		GameOptions.get().setAmbientOcclusion(false);
		frame();
		assertEquals(textures, textures());
		assertEquals(Collections.emptyList(), context.faults);
	}

	/** One of the two that finds no memory for its own target leaves the other one alone. */
	@Test
	void withoutMemoryForItsCopyOnlyTheBlurIsSwitchedOff() {
		packageGraphics();
		GameOptions.get().setAmbientOcclusion(true);
		warmUp();
		final int textures = textures();
		final int targets = targets();
		focus(1000, 500);
		memory.refuses = (format, pixels) -> pixels == 800 * 600;
		GameOptions.get().setDepthOfField(true);
		for (int i = 0; i < 3; i++) {
			frame();
		}
		assertFalse(this.map.renderScaler.canFocus());
		assertTrue(this.map.renderScaler.canOcclude());
		assertEquals(textures, textures());
		assertEquals(targets, targets());
		assertEquals(Collections.emptyList(), context.faults);
	}
}
