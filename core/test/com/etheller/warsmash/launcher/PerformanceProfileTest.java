package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.datasources.GraphicsSettings;

/** A performance profile only sets options that exist, and is told from them again until one is changed by hand. */
class PerformanceProfileTest {
	private static final List<PerformanceProfile> CHOICES = Arrays.asList(PerformanceProfile.BATTERY,
			PerformanceProfile.BALANCED, PerformanceProfile.QUALITY);

	@TempDir
	File folder;
	private boolean mobile = true;
	private final Kept display = new Kept();

	private static final class Kept implements PerformanceProfile.Display {
		private int scale = 100;
		private int textures = -1;
		private int usual = 512;
		private int cap;

		@Override
		public int renderScale() {
			return this.scale;
		}

		@Override
		public void setRenderScale(final int percent) {
			this.scale = percent;
		}

		@Override
		public int textureSize() {
			return this.textures;
		}

		@Override
		public void setTextureSize(final int size) {
			this.textures = size;
		}

		@Override
		public int defaultTextureSize() {
			return this.usual;
		}

		@Override
		public int textureCap() {
			return this.cap;
		}
	}

	/** Read from the files each time, as the next page and the game do. */
	private EngineSettings engine() {
		return new EngineSettings(new File(this.folder, "Save"), "Player", new File(this.folder, "warsmash.ini")) {
			@Override
			public boolean mobile() {
				return PerformanceProfileTest.this.mobile;
			}
		};
	}

	private PerformanceProfile current() {
		return PerformanceProfile.current(engine(), this.display);
	}

	private void set(final GraphicsSet set) {
		engine().setGraphics(GraphicsSettings.KEY_SET, set.getIniName());
	}

	@Test
	void aNewPlayerHasTheBalancedProfileUnderEveryGraphicsSet() {
		for (final boolean onPhone : new boolean[] { true, false }) {
			this.mobile = onPhone;
			for (final GraphicsSet set : GraphicsSet.values()) {
				set(set);
				assertEquals(PerformanceProfile.BALANCED, current(), set + " " + onPhone);
			}
		}
	}

	@Test
	void eachProfileIsToldFromTheOptionsItSet() {
		for (final int cap : new int[] { 0, 512, 1024 }) {
			for (final int usual : new int[] { 0, 512, 1024, 2048 }) {
				this.display.cap = cap;
				this.display.usual = usual;
				for (final GraphicsSet set : GraphicsSet.values()) {
					set(set);
					for (final PerformanceProfile profile : CHOICES) {
						profile.apply(engine(), this.display);
						assertEquals(profile, current(), set + " " + usual + " " + cap);
					}
				}
			}
		}
	}

	@Test
	void anOptionChangedByHandMakesItCustomAndChangedBackEndsThat() {
		for (final PerformanceProfile profile : CHOICES) {
			for (final Consumer<EngineSettings> hand : Arrays.<Consumer<EngineSettings>>asList(
					engine -> this.display.scale = 85, engine -> this.display.textures = 0,
					engine -> engine.setNumber(LauncherOptions.KEY_FRAME_CAP, 45),
					engine -> LauncherOptions.PARTICLES.set(engine, 1),
					engine -> LauncherOptions.FIRE_QUALITY.set(engine, 2),
					engine -> LauncherOptions.SHADOW_QUALITY.set(engine, 0),
					engine -> engine.setGraphics(GraphicsSettings.KEY_HDR, "1"))) {
				profile.apply(engine(), this.display);
				hand.accept(engine());
				assertEquals(PerformanceProfile.CUSTOM, current(), profile.toString());
				PerformanceProfile.CUSTOM.apply(engine(), this.display);
				assertEquals(PerformanceProfile.CUSTOM, current(), "told, not chosen");
			}
			profile.apply(engine(), this.display);
			LauncherOptions.PARTICLES.set(engine(), 1);
			profile.apply(engine(), this.display);
			assertEquals(profile, current());
		}
	}

	/** Else a profile chosen under Classic graphics would keep their blob shadows and size limit under HD. */
	@Test
	void balancedLeavesTheDefaultsToTheGameAgain() {
		set(GraphicsSet.CLASSIC);
		PerformanceProfile.QUALITY.apply(engine(), this.display);
		PerformanceProfile.BALANCED.apply(engine(), this.display);
		assertEquals(-1, this.display.textures);
		assertEquals(1, LauncherOptions.SHADOW_QUALITY.value(engine()));
		set(GraphicsSet.REFORGED);
		assertEquals(2, LauncherOptions.SHADOW_QUALITY.value(engine()));
		assertEquals(PerformanceProfile.BALANCED, current());
	}

	@Test
	void otherOptionsStayAsTheyAre() {
		engine().setFlag(LauncherOptions.KEY_VSYNC, false);
		LauncherOptions.GAMMA.set(engine(), 70);
		engine().setGraphics(GraphicsSettings.KEY_SHARPENING, "High");
		for (final PerformanceProfile profile : CHOICES) {
			profile.apply(engine(), this.display);
			assertTrue(!engine().flag(LauncherOptions.KEY_VSYNC, true));
			assertEquals(70, LauncherOptions.GAMMA.value(engine()));
			assertEquals("High", engine().graphics(GraphicsSettings.KEY_SHARPENING, ""));
			assertEquals(profile, current());
		}
	}

	/** Classic has no limit by itself, so a step up from the default of HD would take from its textures. */
	@Test
	void qualityFollowsTheGraphicsChosenAfterIt() {
		set(GraphicsSet.CLASSIC);
		PerformanceProfile.QUALITY.apply(engine(), this.display);
		assertEquals(-1, this.display.textures);
		set(GraphicsSet.REFORGED);
		PerformanceProfile.QUALITY.graphicsChanged(engine(), this.display);
		assertEquals(1024, this.display.textures);
		assertEquals(PerformanceProfile.QUALITY, current());
	}

	@Test
	void optionsNobodyChoseAProfileForDoNotFollowTheGraphics() {
		set(GraphicsSet.CLASSIC);
		LauncherOptions.SHADOW_QUALITY.set(engine(), 1);
		final PerformanceProfile before = current();
		set(GraphicsSet.REFORGED);
		before.graphicsChanged(engine(), this.display);
		assertEquals(1, LauncherOptions.SHADOW_QUALITY.value(engine()));
	}

	@Test
	void qualityGoesOneStepUpAndNeverPastTheMemory() {
		set(GraphicsSet.REFORGED);
		PerformanceProfile.QUALITY.apply(engine(), this.display);
		assertEquals(1024, this.display.textures);
		this.display.cap = 512;
		PerformanceProfile.QUALITY.apply(engine(), this.display);
		assertEquals(512, this.display.textures);
		this.display.cap = 0;
		this.display.usual = 2048;
		PerformanceProfile.QUALITY.apply(engine(), this.display);
		assertEquals(2048, this.display.textures);
	}
}
