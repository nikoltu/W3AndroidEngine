package com.etheller.warsmash.parsers.fdf.frames;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.management.ManagementFactory;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;

/** The distance of a scaled text from the one point it hangs by is scaled with the text. */
class ScaledTextOffsetTest {
	private static final float WIDTH = 40;
	private static final float HEIGHT = 8;

	private final SimpleFrame root = new SimpleFrame("root", null);
	private final SimpleFrame parent = new SimpleFrame("parent", this.root);
	private final StringFrame text = new StringFrame("text", this.parent, Color.WHITE, TextJustify.LEFT,
			TextJustify.MIDDLE, null, "", Color.WHITE, Color.WHITE);

	ScaledTextOffsetTest() {
		this.parent.getRenderBounds().set(100, 200, 300, 100);
	}

	private void place(final FramePoint point, final float x, final float y) {
		this.text.addSetPoint(new SetPoint(point, this.parent, point, x, y));
		this.text.getRenderBounds().setSize(WIDTH, HEIGHT);
		this.text.setFramePointX(point, this.parent.getFramePointX(point) + x);
		this.text.setFramePointY(point, this.parent.getFramePointY(point) + y);
	}

	/** Where a point of the frame is drawn, which has to be where the pointer finds it. */
	private void assertDrawn(final float x, final float y, final FramePoint point) {
		final Matrix4 matrix = new Matrix4();
		this.text.applyScales(matrix, true);
		final float placedX = this.text.getFramePointX(point);
		final float placedY = this.text.getFramePointY(point);
		final Vector3 drawn = new Vector3(placedX, placedY, 0).mul(matrix);
		assertEquals(x, drawn.x, 0.001f);
		assertEquals(y, drawn.y, 0.001f);
		assertEquals(placedX, AbstractRenderableFrame.localX(this.text, x), 0.001f);
		assertEquals(placedY, AbstractRenderableFrame.localY(this.text, y), 0.001f);
	}

	@Test
	void theOffsetFromACornerGrowsWithTheText() {
		place(FramePoint.TOPLEFT, 10, -5);
		this.text.setRenderScale(2);
		assertDrawn(120, 290, FramePoint.TOPLEFT);
		assertDrawn(120 + (2 * WIDTH), 290 - (2 * HEIGHT), FramePoint.BOTTOMRIGHT);
	}

	@Test
	void withoutAnOffsetTheTextGrowsAwayFromItsPoint() {
		place(FramePoint.TOPLEFT, 0, 0);
		this.text.setRenderScale(2);
		assertDrawn(100, 300, FramePoint.TOPLEFT);
		assertDrawn(100 + (2 * WIDTH), 300 - (2 * HEIGHT), FramePoint.BOTTOMRIGHT);
	}

	@Test
	void theOffsetFromTheCenterShrinksWithTheText() {
		place(FramePoint.CENTER, 0, 10);
		assertDrawn(250, 260, FramePoint.CENTER);
		this.text.setRenderScale(0.5f);
		assertDrawn(250, 255, FramePoint.CENTER);
	}

	@Test
	void aPointSetAgainIsTheOneThatCounts() {
		place(FramePoint.TOPLEFT, 10, 0);
		this.text.setRenderScale(2);
		assertDrawn(120, 300, FramePoint.TOPLEFT);
		place(FramePoint.TOPLEFT, 30, 0);
		assertDrawn(160, 300, FramePoint.TOPLEFT);
		this.text.clearFramePointAssignments();
		place(FramePoint.CENTER, 0, 10);
		assertDrawn(250, 270, FramePoint.CENTER);
	}

	/** Its scale is asked for several times a frame. */
	@Test
	void aScaledTextWithoutPointsMakesNoGarbage() {
		this.text.setRenderScale(2);
		final com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory
				.getThreadMXBean();
		final long thread = Thread.currentThread().getId();
		long least = Long.MAX_VALUE;
		for (int i = 0; i < 100; i++) {
			final long before = threads.getThreadAllocatedBytes(thread);
			this.text.getScalePivotX();
			this.text.getScalePivotY();
			least = Math.min(least, threads.getThreadAllocatedBytes(thread) - before);
		}
		assertEquals(0, least);
	}

	@Test
	void betweenTwoPointsTheOffsetsStay() {
		place(FramePoint.TOPLEFT, 10, 0);
		this.text.setRenderScale(2);
		assertDrawn(120, 300, FramePoint.TOPLEFT);
		this.text.addSetPoint(new SetPoint(FramePoint.BOTTOMRIGHT, this.parent, FramePoint.BOTTOMRIGHT, -10, 0));
		this.text.getRenderBounds().set(110, 200, 280, 100);
		assertDrawn(110, 250, FramePoint.LEFT);
	}
}
