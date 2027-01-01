package com.etheller.warsmash.parsers.fdf.frames;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Matrix4;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.testing.TestObjects;

/** A scaled frame is hit where it is drawn, and a script's hiding is a layer over the game's own showing. */
class ScaledFrameTest {
	@Test
	void scaleMapsPointsAboutTheCenter() {
		final SimpleFrame frame = new SimpleFrame("scaled", null);
		frame.getRenderBounds().set(10, 10, 20, 20);
		assertEquals(35f, AbstractRenderableFrame.localX(frame, 35f));
		frame.setRenderScale(2f);
		assertEquals(20f, AbstractRenderableFrame.localX(frame, 20f));
		assertEquals(22.5f, AbstractRenderableFrame.localX(frame, 25f));
		assertEquals(22.5f, AbstractRenderableFrame.localY(frame, 25f));
	}

	@Test
	void scriptHidingKeepsTheGamesOwnState() {
		final SimpleFrame frame = new SimpleFrame("hidden", null);
		frame.setScriptHidden(true);
		assertFalse(frame.isVisible());
		frame.setVisible(true);
		assertFalse(frame.isVisible());
		frame.setScriptHidden(false);
		assertTrue(frame.isVisible());
	}

	@Test
	void gameShowingIsKeptUnderTheScriptsHiding() {
		final SimpleFrame frame = new SimpleFrame("board", null);
		frame.setVisible(true);
		frame.setScriptHidden(true);
		assertFalse(frame.isVisible());
		assertTrue(frame.isShownByGame());
		frame.setVisible(false);
		frame.setScriptHidden(false);
		assertFalse(frame.isShownByGame());
	}

	@Test
	void scriptPlacingReplacesThePlaceTheGameGave() {
		final SimpleFrame root = new SimpleFrame("root", null);
		final SimpleFrame frame = new SimpleFrame("board", root);
		assertTrue(frame.isPlacedOnlyBy(null));
		final SetPoint own = new SetPoint(FramePoint.TOPRIGHT, root, FramePoint.TOPRIGHT, 0, 0);
		frame.addSetPoint(own);
		assertTrue(frame.isPlacedOnlyBy(own));
		assertFalse(frame.isPlacedOnlyBy(null));
		frame.addSetPoint(new SetPoint(FramePoint.TOPLEFT, root, FramePoint.TOPLEFT, 0, 0));
		assertFalse(frame.isPlacedOnlyBy(own));
		frame.clearFramePointAssignments();
		frame.addSetPoint(new SetPoint(FramePoint.TOPRIGHT, root, FramePoint.TOPRIGHT, 0.1f, 0));
		assertFalse(frame.isPlacedOnlyBy(own));
	}

	/** Draws nothing and keeps the matrix it would be drawn with. */
	private static final class Leaf extends SimpleFrame {
		private final Matrix4 drawnWith = new Matrix4();

		Leaf(final String name, final UIFrame parent) {
			super(name, parent);
		}

		@Override
		protected void internalRender(final SpriteBatch batch, final BitmapFont baseFont, final GlyphLayout glyphLayout) {
			this.drawnWith.set(batch.getTransformMatrix());
		}
	}

	private static <T extends SimpleFrame> T scaled(final T frame, final SimpleFrame parent, final float scale,
			final float x) {
		frame.getRenderBounds().set(x, 10, 20, 20);
		frame.addSetPoint(new SetPoint(FramePoint.TOPLEFT, parent, FramePoint.TOPLEFT, x, 0));
		frame.setRenderScale(scale);
		parent.add(frame);
		return frame;
	}

	private static void assertDrawnInPlace(final Leaf leaf) {
		final Matrix4 expected = new Matrix4();
		leaf.applyScales(expected, true);
		for (int i = 0; i < 16; i++) {
			assertEquals(expected.val[i], leaf.drawnWith.val[i], 1e-3f, leaf.getName());
		}
	}

	/** Each has its own place and scale while those above it are half drawn, one among them drawn off its parents' scales. */
	@Test
	void scaledFramesWithinScaledFramesAreDrawnInPlaceWithoutGarbage() {
		final SimpleFrame root = new SimpleFrame("root", null);
		final SimpleFrame outer = scaled(new SimpleFrame("outer", root), root, 2, 10);
		final SimpleFrame inner = scaled(new SimpleFrame("inner", outer), outer, 1.5f, 30);
		final Leaf first = scaled(new Leaf("first", inner), inner, 0.5f, 40);
		final Leaf own = scaled(new Leaf("own", inner), inner, 3, 50);
		own.clearFramePointAssignments();
		own.addSetPoint(new SetPoint(FramePoint.RIGHT, root, FramePoint.RIGHT, 0, 0));
		own.addSetPoint(new SetPoint(FramePoint.BOTTOM, root, FramePoint.BOTTOM, 0, 0));
		final Leaf last = scaled(new Leaf("last", outer), outer, 1, 60);
		final SpriteBatch batch = TestObjects.allocate(SpriteBatch.class);
		TestObjects.set(batch, "transformMatrix", new Matrix4());
		root.render(batch, null, null);
		assertDrawnInPlace(first);
		assertDrawnInPlace(own);
		assertDrawnInPlace(last);
		assertEquals(3f, own.drawnWith.val[Matrix4.M00], 1e-3f, "its own scale alone");
		assertArrayEquals(new Matrix4().val, batch.getTransformMatrix().val);
		assertEquals(0, AllocatedBytes.perRun(() -> root.render(batch, null, null)));
	}
}
