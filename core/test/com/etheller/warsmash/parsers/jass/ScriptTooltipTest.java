package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;

/** The tooltip a script gives a frame shows while the pointer is over the frame, whatever kind of frame it is. */
class ScriptTooltipTest {
	private static final double[] PLACE = { 0.3, 0.3 };

	private SavedFramesTest.Game game = new SavedFramesTest.Game();

	private UIFrame make(final String type, final double x) {
		final UIFrame frame = this.game.frame("BlzCreateFrameByType", type, type + "Own", this.game.ui, "", 0);
		this.game.call("BlzFrameSetSize", frame, 0.04, 0.04);
		this.game.call("BlzFrameSetAbsPoint", frame, SavedFramesTest.point(FramePoint.BOTTOMLEFT), x, PLACE[1]);
		this.game.state.flushFrames();
		return frame;
	}

	private void tooltip(final UIFrame frame, final UIFrame tooltip) {
		this.game.call("BlzFrameSetTooltip", frame, tooltip);
		this.game.state.flushFrames();
	}

	private FrameNatives natives() {
		return (FrameNatives) TestObjects.get(this.game.state.getFrameSaver(), "natives");
	}

	/** The pointer goes to a point given in parts of the frame, over nothing that takes a click. */
	private void point(final UIFrame frame, final float partX) {
		final Rectangle at = ((AbstractRenderableFrame) frame).getRenderBounds();
		natives().pointerAt(null, at.x + (at.width * partX), at.y + (at.height / 2));
	}

	@Test
	void framesThatTakeNoClickHaveTheirTooltip() {
		final UIFrame tip = make("TEXT", 0.6);
		for (final String type : new String[] { "FRAME", "TEXT", "BACKDROP" }) {
			final UIFrame frame = make(type, PLACE[0]);
			tooltip(frame, tip);
			assertFalse(tip.isVisible(), type);
			point(frame, 0.5f);
			assertTrue(tip.isVisible(), type);
			point(frame, 1.5f);
			assertFalse(tip.isVisible(), type);
			point(frame, 0.5f);
			natives().pointerGone();
			assertFalse(tip.isVisible(), type);
			this.game.call("BlzFrameSetVisible", frame, false);
			this.game.state.flushFrames();
			point(frame, 0.5f);
			assertFalse(tip.isVisible(), type + " out of sight");
			this.game.call("BlzDestroyFrame", frame);
			this.game.state.flushFrames();
		}
	}

	@Test
	void theFrameIsFoundWhereItsScaleDrawsIt() {
		final UIFrame tip = make("TEXT", 0.6);
		final UIFrame frame = make("FRAME", PLACE[0]);
		tooltip(frame, tip);
		this.game.call("BlzFrameSetScale", frame, 2.0);
		this.game.state.flushFrames();
		// it grows from the corner that places it
		point(frame, 1.9f);
		assertTrue(tip.isVisible());
		point(frame, 2.1f);
		assertFalse(tip.isVisible());
	}

	@Test
	void aTooltipLeavesWithItsFrame() {
		final UIFrame tip = make("TEXT", 0.6);
		final UIFrame button = make("BUTTON", PLACE[0]);
		tooltip(button, tip);
		natives().mouseEnter(button);
		assertTrue(tip.isVisible());
		this.game.call("BlzDestroyFrame", button);
		this.game.state.flushFrames();
		assertFalse(tip.isVisible());
	}

	@Test
	void anotherTooltipTakesThePlaceOfTheOneThatShows() {
		final UIFrame first = make("TEXT", 0.6);
		final UIFrame second = make("TEXT", 0.7);
		final UIFrame button = make("BUTTON", PLACE[0]);
		tooltip(button, first);
		natives().mouseEnter(button);
		tooltip(button, second);
		assertFalse(first.isVisible());
		assertTrue(second.isVisible());
		tooltip(button, second);
		assertTrue(second.isVisible(), "given again");
		tooltip(button, null);
		assertFalse(second.isVisible());
	}

	@Test
	void theTooltipIsThereInALoadedGame() throws IOException {
		final UIFrame tip = make("TEXT", 0.6);
		final UIFrame frame = make("FRAME", PLACE[0]);
		tooltip(frame, tip);
		point(frame, 0.5f);
		final SavedFramesTest.Game saved = this.game;
		this.game = saved.loaded();
		final UIFrame same = this.game.same(saved, tip);
		assertFalse(same.isVisible());
		point(this.game.same(saved, frame), 0.5f);
		assertTrue(same.isVisible());
	}
}
