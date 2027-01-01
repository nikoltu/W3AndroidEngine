package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.FieldSpace;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.testing.TestObjects;

/** Every bar over a unit is checked against the board of a map in every picture. */
class BarsBesideABoardTest {
	@Test
	void aBoardOfAMapAtALargerInterfaceIsAskedWithoutGarbage() {
		final HudViewport viewport = new HudViewport(1600, 1200, new OrthographicCamera());
		TestObjects.set(viewport, "fieldZoom", 2f);
		final GameUI root = TestObjects.allocate(GameUI.class);
		TestObjects.set(root, "childFrames", new ArrayList<>());
		TestObjects.set(root, "fieldSpace", new FieldSpace(viewport));
		final SimpleFrame title = part("title", root, 400);
		final SimpleFrame body = part("body", root, 200);
		assertTrue(body.isOnField());
		final MeleeUIMultiboard board = new MeleeUIMultiboard(null);
		TestObjects.set(board, "boardFrame", body);
		TestObjects.set(board, "titleBackdrop", title);
		TestObjects.set(board, "bodyBackdrop", body);

		final Rectangle under = body.getHudBounds(new Rectangle());
		assertEquals(100, under.y);
		final Rectangle beside = new Rectangle(under.x, 0, 20, 90);
		assertTrue(board.overlaps(under));
		assertFalse(board.overlaps(beside));
		assertEquals(0, AllocatedBytes.perRun(() -> {
			board.overlaps(under);
			board.overlaps(beside);
		}));
	}

	private static SimpleFrame part(final String name, final GameUI root, final float y) {
		final SimpleFrame part = new SimpleFrame(name, root);
		part.setScriptMade();
		part.getRenderBounds().set(300, y, 100, 50);
		return part;
	}
}
