package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.io.IOException;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Array;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.ReplayPlayback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/** A replay or a game watched as an observer has no button that gives orders or makes control groups. */
class WatchedGameGroupButtonsTest {
	private static final int GROUPS = 10;

	@TempDir
	Path saves;

	private static final class NoBatch extends SpriteBatch {
		@Override
		public void setColor(final float r, final float g, final float b, final float a) {
		}

		@Override
		public void draw(final Texture texture, final float[] vertices, final int offset, final int count) {
		}
	}

	private static final class Letters extends BitmapFont.BitmapFontData {
		private Letters() {
			this.lineHeight = 20;
			this.capHeight = 20;
			this.down = -20;
		}

		@Override
		public BitmapFont.Glyph getGlyph(final char ch) {
			final BitmapFont.Glyph glyph = new BitmapFont.Glyph();
			glyph.id = ch;
			glyph.xadvance = 10;
			glyph.width = 10;
			glyph.height = 20;
			return glyph;
		}
	}

	private interface Watch {
		void set(HudStage hud);
	}

	/** The buttons of the column with one group in use, and what a tap where Shift stands hits. */
	private void buttons(final Watch watch, final int expectedButtons, final boolean shift) throws IOException {
		try (HudStage hud = new HudStage(2400, 1080, 100, HudStage.Data.WIDE, false, 3, WindowFrames.all(0.4f));
				GameFingers fingers = new GameFingers(new GameWindows(hud, 4, this.saves), TouchLayout.SMART)) {
			assertEquals(true, TouchInputRouter.shiftShown());
			fingers.useGroups();
			watch.set(hud);
			final ControlGroupBar bar = fingers.ui.groups.getControlGroupBar();
			final int[] sizes = new int[GROUPS];
			sizes[1] = 3;
			TestObjects.call(bar, "renderColumn",
					new Class<?>[] { SpriteBatch.class, BitmapFont.class, int[].class, Texture[].class },
					TestObjects.allocate(NoBatch.class),
					new BitmapFont(new Letters(), Array.with(new TextureRegion()), true), sizes, new Texture[GROUPS]);
			assertEquals(expectedButtons, ((Integer) TestObjects.get(bar, "rowCount")).intValue());
			final float[] point = fingers.point(hud.part("shift").at, 0.5f, 0.5f);
			final int slot = bar.slotAt(Math.round(point[0]), Math.round(point[1]));
			if (shift) {
				assertEquals(ControlGroupBar.SHIFT_SLOT, slot);
			}
			else {
				assertNotEquals(ControlGroupBar.SHIFT_SLOT, slot);
			}
		}
	}

	@Test
	void aPlayerHasShiftAndThePlusButton() throws IOException {
		buttons(hud -> {
		}, 2, true);
	}

	@Test
	void aReplayHasNeither() throws IOException {
		buttons(hud -> TestObjects.set(hud.stage.viewer, "replaySession", TestObjects.allocate(ReplayPlayback.class)), 1,
				false);
	}

	@Test
	void anObserverOfAGameHasNeither() throws IOException {
		buttons(hud -> {
			final CPlayer observer = TestObjects.allocate(CPlayer.class);
			TestObjects.set(observer, "observer", true);
			TestObjects.set(hud.stage.ui, "localPlayer", observer);
		}, 1, false);
	}
}
