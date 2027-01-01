package com.etheller.warsmash.parsers.jass;

import static com.etheller.warsmash.parsers.jass.SavedFramesTest.origin;
import static com.etheller.warsmash.parsers.jass.SavedFramesTest.point;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame;
import com.etheller.warsmash.parsers.fdf.frames.EditBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.parsers.jass.SavedFramesTest.Game;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.CommandCardIcon;

/** Where the frames of a script and the game's own ones stand after the script moved, sized or raised one. */
class FrameLayoutNativesTest {
	private static final int COMMAND_BUTTON = 1;
	private static final int MINIMAP = 8;

	private static UIFrame box(final Game game, final String name, final UIFrame parent) {
		final UIFrame frame = game.frame("BlzCreateFrameByType", "FRAME", name, parent, "", 0);
		game.call("BlzFrameSetSize", frame, 0.04, 0.02);
		return frame;
	}

	private static float left(final UIFrame frame) {
		return frame.getFramePointX(FramePoint.LEFT);
	}

	private static float right(final UIFrame frame) {
		return frame.getFramePointX(FramePoint.RIGHT);
	}

	private static void after(final Game game, final UIFrame frame, final UIFrame other) {
		game.call("BlzFrameSetPoint", frame, point(FramePoint.LEFT), other, point(FramePoint.RIGHT), 0.0, 0.0);
	}

	private static void move(final Game game, final UIFrame frame, final double x) {
		game.call("BlzFrameSetAbsPoint", frame, point(FramePoint.LEFT), x, 0.3);
	}

	@Test
	void framesPlacedByAMovedFrameGoWithIt() throws IOException {
		final Game game = new Game();
		final UIFrame root = game.frame("BlzGetOriginFrame", origin(0), 0);
		// made first, so that each is placed by one made after it
		final UIFrame last = box(game, "Last", root);
		final UIFrame second = box(game, "Second", root);
		final UIFrame first = box(game, "First", root);
		final UIFrame inFirst = box(game, "InFirst", first);
		game.call("BlzFrameSetPoint", inFirst, point(FramePoint.RIGHT), first, point(FramePoint.RIGHT), 0.0, 0.0);
		move(game, first, 0.1);
		after(game, second, inFirst);
		after(game, last, second);
		game.state.flushFrames();
		assertEquals(right(first), left(second), 0.01f);

		for (final Game each : Arrays.asList(game, game.loaded())) {
			final UIFrame moved = each == game ? first : each.same(game, first);
			final UIFrame next = each == game ? second : each.same(game, second);
			final UIFrame end = each == game ? last : each.same(game, last);
			final float before = left(moved);
			move(each, moved, 0.3);
			each.state.flushFrames();
			assertTrue(left(moved) > before);
			assertEquals(right(moved), left(next), 0.01f);
			assertEquals(right(next), left(end), 0.01f);
			// a frame that grows moves what stands beside it, too
			each.call("BlzFrameSetSize", moved, 0.08, 0.02);
			each.state.flushFrames();
			assertEquals(right(moved), left(next), 0.01f);
			assertEquals(right(next), left(end), 0.01f);
		}
	}

	@Test
	void aScaledTextKeepsItsPlaceOnTheScreenButNotItsDistanceFromAFrame() throws IOException {
		final Game game = new Game();
		final UIFrame root = game.frame("BlzGetOriginFrame", origin(0), 0);
		final UIFrame holder = box(game, "Holder", root);
		move(game, holder, 0.1);
		final UIFrame text = game.frame("BlzCreateFrameByType", "TEXT", "Scaled", root, "", 0);
		game.call("BlzFrameSetSize", text, 0.04, 0.02);
		game.call("BlzFrameSetScale", text, 2.0);
		move(game, text, 0.3);
		game.state.flushFrames();
		for (final Game each : Arrays.asList(game, game.loaded())) {
			final AbstractRenderableFrame shown = (AbstractRenderableFrame) (each == game ? text : each.same(game, text));
			final UIFrame other = each == game ? holder : each.same(game, holder);
			move(each, shown, 0.3);
			each.state.flushFrames();
			assertEquals(left(shown), shown.getScalePivotX(), 0.01f);
			each.call("BlzFrameSetPoint", shown, point(FramePoint.LEFT), other, point(FramePoint.RIGHT), 0.05, 0.0);
			each.state.flushFrames();
			assertTrue(left(shown) > (right(other) + 1));
			assertEquals(right(other), shown.getScalePivotX(), 0.01f);
		}
	}

	@Test
	void aFramePlacedByOneOfTheGamesOwnGoesWithIt() {
		final Game game = new Game();
		final UIFrame root = game.frame("BlzGetOriginFrame", origin(0), 0);
		final UIFrame minimap = game.frame("BlzGetOriginFrame", origin(MINIMAP), 0);
		final UIFrame beside = box(game, "Beside", root);
		after(game, beside, minimap);
		game.state.flushFrames();
		move(game, minimap, 0.25);
		game.state.flushFrames();
		assertEquals(right(minimap), left(beside), 0.01f);
	}

	@Test
	void aFramePlacedElsewhereSinceStays() {
		final Game game = new Game();
		final UIFrame root = game.frame("BlzGetOriginFrame", origin(0), 0);
		final UIFrame first = box(game, "First", root);
		final UIFrame second = box(game, "Second", root);
		move(game, first, 0.1);
		after(game, second, first);
		game.state.flushFrames();
		game.call("BlzFrameClearAllPoints", second);
		move(game, second, 0.5);
		game.state.flushFrames();
		final float there = left(second);
		move(game, first, 0.2);
		game.state.flushFrames();
		assertEquals(there, left(second), 0f);
		// and one placed by a destroyed frame stays where it is
		after(game, second, first);
		game.state.flushFrames();
		final float beside = left(second);
		game.call("BlzDestroyFrame", first);
		game.state.flushFrames();
		assertEquals(beside, left(second), 0f);
	}

	@Test
	void twoFramesPlacedByEachOtherAreLaidOutAndLeft() {
		final Game game = new Game();
		final UIFrame root = game.frame("BlzGetOriginFrame", origin(0), 0);
		final UIFrame first = box(game, "First", root);
		final UIFrame second = box(game, "Second", root);
		after(game, first, second);
		after(game, second, first);
		game.state.flushFrames();
		game.state.flushFrames();
	}

	/** A button as the game's command card has them: its parts stand beside it in the interface. */
	private static final class Button {
		final CommandCardIcon icon;
		final TextureFrame picture;
		final TextureFrame highlight;
		final TextureFrame number;
		final SpriteFrame sweep;

		Button(final Game game) {
			this.icon = new CommandCardIcon("Button", game.console, null);
			this.picture = new TextureFrame("Picture", game.ui, false, null);
			this.highlight = new TextureFrame("Highlight", game.ui, false, null);
			this.number = new TextureFrame("Number", game.ui, false, null);
			this.sweep = (SpriteFrame) game.ui.createFrameByType("SPRITE", "Sweep", game.ui, "", 0);
			this.icon.addSetPoint(new SetPoint(FramePoint.BOTTOMLEFT, game.console, FramePoint.BOTTOMLEFT, 10, 10));
			for (final AbstractRenderableFrame part : Arrays.asList(this.icon, this.picture, this.highlight, this.sweep)) {
				if (part != this.icon) {
					part.addSetPoint(new SetPoint(FramePoint.CENTER, this.icon, FramePoint.CENTER, 0, 0));
				}
				part.setWidth(40);
				part.setHeight(40);
			}
			this.number.addSetPoint(new SetPoint(FramePoint.BOTTOMRIGHT, this.icon, FramePoint.BOTTOMRIGHT, 0, 0));
			this.number.setWidth(16);
			this.number.setHeight(16);
			this.icon.set(this.picture, this.highlight, this.sweep, null, this.number, null);
			game.console.remove(game.buttons.get(0));
			game.console.add(this.icon);
			this.icon.positionBounds(game.ui, game.screen.viewport);
		}

		void assertFits() {
			final float width = right(this.icon) - left(this.icon);
			for (final UIFrame part : Arrays.asList(this.picture, this.highlight, this.sweep)) {
				assertEquals(left(this.icon), left(part), 0.01f);
				assertEquals(width, right(part) - left(part), 0.01f);
			}
			assertEquals(right(this.icon), right(this.number), 0.01f);
			assertEquals(width * 0.4f, right(this.number) - left(this.number), 0.01f);
			assertEquals(width / 40f, (Float) TestObjects.get(this.sweep, "modelScale"), 0.001f);
		}
	}

	private static Button button(final Game game) {
		final Button button = new Button(game);
		game.firstButton = button.icon;
		return button;
	}

	@Test
	void aCommandButtonIsDrawnAtTheSizeOfTheScript() {
		final Game game = new Game();
		final Button button = button(game);
		final UIFrame icon = game.frame("BlzGetOriginFrame", origin(COMMAND_BUTTON), 0);
		button.assertFits();
		game.call("BlzFrameSetSize", icon, 0.08, 0.08);
		game.state.flushFrames();
		assertTrue((right(icon) - left(icon)) > 50);
		button.assertFits();

		button.icon.mouseDown(game.ui, game.screen.viewport);
		assertEquals((right(icon) - left(icon)) * 0.95f, right(button.picture) - left(button.picture), 0.01f);
		button.icon.mouseUp(game.ui, game.screen.viewport);
		button.assertFits();

		// nothing of a button without a size is left to see
		game.call("BlzFrameSetSize", icon, 0.0, 0.0);
		game.state.flushFrames();
		assertEquals(0, right(button.picture) - left(button.picture), 0f);
		game.call("BlzFrameSetSize", icon, 0.02, 0.02);
		game.state.flushFrames();
		button.assertFits();
	}

	@Test
	void aCommandButtonFillsTheFrameItIsPutOn() {
		final Game game = new Game();
		final Button button = button(game);
		final UIFrame icon = game.frame("BlzGetOriginFrame", origin(COMMAND_BUTTON), 0);
		final UIFrame place = box(game, "Place", game.frame("BlzGetOriginFrame", origin(0), 0));
		game.call("BlzFrameSetSize", place, 0.06, 0.06);
		move(game, place, 0.2);
		game.call("BlzFrameClearAllPoints", icon);
		game.call("BlzFrameSetAllPoints", icon, place);
		game.state.flushFrames();
		assertEquals(left(place), left(icon), 0.01f);
		button.assertFits();
		button.icon.mouseDown(game.ui, game.screen.viewport);
		button.icon.mouseUp(game.ui, game.screen.viewport);
		button.assertFits();
	}

	private static List<String> order(final UIFrame holder, final String prefix) {
		return ((AbstractUIFrame) holder).getChildFrames().stream().map(UIFrame::getName)
				.filter(name -> (name != null) && name.startsWith(prefix)).collect(Collectors.toList());
	}

	@Test
	void theLevelOrdersFramesUnderAButtonToo() throws IOException {
		final Game game = new Game();
		game.call("BlzLoadTOCFile", "war3mapImported\\Own.toc");
		final UIFrame root = game.frame("BlzGetOriginFrame", origin(0), 0);
		final UIFrame window = game.frame("BlzCreateFrame", "OwnWindow", root, 0, 0);
		final UIFrame button = game.frame("BlzGetFrameByName", "OwnClose", 0);
		final UIFrame low = box(game, "PartLow", button);
		final UIFrame high = box(game, "PartHigh", button);
		box(game, "PartInHigh", game.frame("BlzCreateFrameByType", "TEXT", "PartText", high, "", 0));
		assertEquals(Arrays.asList("PartLow", "PartHigh"), order(window, "Part"));
		game.call("BlzFrameSetLevel", low, 2);
		assertEquals(Arrays.asList("PartHigh", "PartLow"), order(window, "Part"));
		// one made later comes under it, as among the children of a window
		box(game, "PartNew", button);
		assertEquals(Arrays.asList("PartHigh", "PartNew", "PartLow"), order(window, "Part"));
		game.call("BlzFrameSetLevel", high, 5);
		assertEquals(Arrays.asList("PartNew", "PartLow", "PartHigh"), order(window, "Part"));
		// what is under a text goes with the frame that holds the text
		final UIFrame text = game.frame("BlzCreateFrameByType", "TEXT", "PartWords", button, "", 0);
		box(game, "PartUnderWords", text);
		assertEquals(Arrays.asList("PartNew", "PartWords", "PartUnderWords", "PartLow", "PartHigh"),
				order(window, "Part"));
		game.call("BlzFrameSetLevel", text, 3);
		assertEquals(Arrays.asList("PartNew", "PartLow", "PartWords", "PartUnderWords", "PartHigh"),
				order(window, "Part"));
		final Game loaded = game.loaded();
		assertEquals(order(window, "Part"), order(loaded.same(game, window), "Part"));
	}

	@Test
	void anEditBoxTakesNoMoreThanItsLimit() throws IOException {
		final Game game = new Game();
		game.call("BlzLoadTOCFile", "war3mapImported\\Own.toc");
		final UIFrame root = game.frame("BlzGetOriginFrame", origin(0), 0);
		final EditBoxFrame edit = (EditBoxFrame) game.frame("BlzCreateFrame", "OwnEdit", root, 0, 0);
		game.call("BlzFrameSetTextSizeLimit", edit, 3);
		game.state.flushFrames();
		type(edit, "abcde");
		assertEquals("abc", game.text(edit));
		final Game loaded = game.loaded();
		final EditBoxFrame same = (EditBoxFrame) loaded.same(game, edit);
		type(same, "x");
		assertEquals("abc", loaded.text(same));
		loaded.call("BlzFrameSetTextSizeLimit", same, 0);
		type(same, "de");
		assertEquals(5, loaded.text(same).length());
	}

	private static void type(final EditBoxFrame edit, final String text) {
		for (final char letter : text.toCharArray()) {
			edit.keyTyped(letter);
		}
	}
}
