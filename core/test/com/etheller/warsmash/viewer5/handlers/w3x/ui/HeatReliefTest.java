package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.util.FrameLimiter;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GestureEndTest.World;

class HeatReliefTest {
	private static final long SECOND = 1_000_000_000L;

	@TempDir
	Path saves;
	private World world;
	private float scale = 1f;
	private int status;
	private int questions;
	private final HeatRelief relief = new HeatRelief(new HeatRelief.World() {
		@Override
		public float getRenderScale() {
			return HeatReliefTest.this.scale;
		}

		@Override
		public void setRenderScale(final float scale) {
			HeatReliefTest.this.scale = scale;
		}
	});

	@BeforeEach
	void aDeviceThatTellsItsHeat() throws IOException {
		this.world = new World(this.saves, HudStage.Data.WIDE, TouchLayout.SMART);
		GameOptions.get().setHeatRelief(true);
		GameOptions.get().setFrameCap(60);
		FrameLimiter.setMaxFps(60);
		PerfIndicator.installProbe(new PerfIndicator.Probe() {
			@Override
			public float temperatureC() {
				return Float.NaN;
			}

			@Override
			public int thermalStatus() {
				HeatReliefTest.this.questions++;
				return HeatReliefTest.this.status;
			}

			@Override
			public long nativeBytes() {
				return -1;
			}
		});
	}

	@AfterEach
	void asBefore() {
		PerfIndicator.installProbe(null);
		GameOptions.get().setHeatRelief(false);
		GameOptions.get().setFrameCap(0);
		FrameLimiter.setMaxFps(0);
		this.world.close();
	}

	private void drawn(final float expectedScale, final int expectedCap) {
		assertEquals(expectedScale, this.scale);
		assertEquals(expectedCap, FrameLimiter.getMaxFps());
		assertEquals(expectedCap != 60, this.relief.isOn());
	}

	@Test
	void aHotDeviceDrawsLessUntilItHasCooled() {
		this.relief.update(0);
		drawn(1f, 60);
		this.status = 3;
		this.relief.update(SECOND);
		assertEquals(1, this.questions);
		this.relief.update(2 * SECOND);
		drawn(0.85f, 30);
		this.status = 1;
		this.relief.update(4 * SECOND);
		this.relief.update(33 * SECOND);
		drawn(0.85f, 30);
		this.relief.update(35 * SECOND);
		drawn(1f, 60);
	}

	/** A device that warms towards what it draws, as an exponential, and tells how far it is from too hot. */
	private final class Device {
		private final double hottest;
		private final double minutes;
		private double heat = 0.5;
		private double seconds;
		private double hotSeconds;
		/** The minutes in which the picture became smaller or larger. */
		private final List<Integer> at = new ArrayList<>();
		private double from;
		private float lastScale = 1f;

		/** @param hottest where the heat goes at 60 frames of the full size; 1 is "severe" */
		private Device(final double hottest, final double minutes) {
			this.hottest = hottest;
			this.minutes = minutes;
		}

		private void play(final int playedMinutes) {
			final double end = this.seconds + (playedMinutes * 60);
			while (this.seconds < end) {
				final int cap = FrameLimiter.getMaxFps();
				// a fight in every third minute takes longer than the cap allows
				final double frame = Math.max(1.0 / cap, ((int) (this.seconds / 60) % 3) == 0 ? 0.022 : 0.012);
				this.seconds += frame;
				final float scale = HeatReliefTest.this.scale;
				final double work = (scale * scale) / frame / 60;
				final double to = 0.3 + ((this.hottest - 0.3) * work);
				this.heat += ((to - this.heat) * frame) / (this.minutes * 60);
				HeatReliefTest.this.status = this.heat >= 1 ? 3 : this.heat >= 0.85 ? 2 : this.heat >= 0.7 ? 1 : 0;
				this.hotSeconds += this.heat >= 1.05 ? frame : 0;
				HeatReliefTest.this.relief.update((long) (this.seconds * SECOND));
				if (scale != this.lastScale) {
					this.lastScale = scale;
					this.at.add((int) ((this.seconds - this.from) / 60));
				}
			}
		}
	}

	@Test
	void twentyMinutesOnDevicesThatGrowHot() {
		double clock = 0;
		for (final double[] kind : new double[][] { { 0.9, 4 }, { 1.2, 4 }, { 1.6, 4 }, { 1.6, 1.5 }, { 2.2, 1 } }) {
			final Device device = new Device(kind[0], kind[1]);
			device.seconds = clock;
			device.from = clock;
			device.play(20);
			final String told = kind[0] + " in " + kind[1] + " minutes: " + device.at;
			assertEquals(kind[0] < 1, device.at.isEmpty(), told);
			assertTrue(device.at.size() <= 7, told);
			assertEquals(0, device.hotSeconds, told);
			assertEquals(60, GameOptions.get().getFrameCap());
			this.status = 0;
			this.relief.update((long) ((device.seconds + 10000) * SECOND));
			this.relief.update((long) ((device.seconds + 20000) * SECOND));
			drawn(1f, 60);
			clock = device.seconds + 30000;
		}
	}

	@Test
	void whatThePlayerChoosesMeanwhileCounts() {
		this.status = 4;
		this.relief.update(0);
		this.relief.restore();
		drawn(1f, 60);
		this.scale = 0.7f;
		this.relief.update(1);
		drawn(0.5f, 30);
		this.relief.restore();
		drawn(0.7f, 60);
	}

	@Test
	void withoutTheOptionOrTheStatusNothingHappens() {
		GameOptions.get().setHeatRelief(false);
		this.status = 6;
		this.relief.update(0);
		drawn(1f, 60);
		assertEquals(0, this.questions);
		GameOptions.get().setHeatRelief(true);
		this.status = -1;
		this.relief.update(2 * SECOND);
		drawn(1f, 60);
		PerfIndicator.installProbe(null);
		this.relief.update(4 * SECOND);
		drawn(1f, 60);
	}

	@Test
	void theBadgeIsShownWhileLessIsDrawnAndClearsTheHeroButtons() {
		final List<Rectangle> drawn = new ArrayList<>();
		final Batch batch = (Batch) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Batch.class },
				(proxy, method, arguments) -> {
					if (method.getName().equals("draw")) {
						drawn.add(new Rectangle((float) arguments[1], (float) arguments[2], (float) arguments[3],
								(float) arguments[4]));
					}
					return null;
				});
		final Rectangle heroes = new Rectangle(10, 500, 60, 400);
		assertEquals(8, this.relief.drawBadge(batch, 8, 800, 900, Double.NaN, 8, heroes));
		assertTrue(drawn.isEmpty());
		this.status = 3;
		this.relief.update(0);
		final float next = this.relief.drawBadge(batch, 8, 800, 900, Double.NaN, 8, heroes);
		assertEquals(1, drawn.size());
		assertEquals(78, drawn.get(0).x);
		assertEquals(792, drawn.get(0).y + drawn.get(0).height);
		assertTrue(next > (drawn.get(0).x + drawn.get(0).width));
	}
}
