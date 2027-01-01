package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.management.ManagementFactory;
import java.util.Collections;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.glutils.GLOnlyTextureData;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.ImageUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CLeaderboard;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CMultiboard;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CTimerDialog;
import com.sun.management.ThreadMXBean;

/** What the player sees of a map's boards and timers while the map changes them. */
class ShownBoardsTest {
	private final InterfaceStage stage = new InterfaceStage(1600, 1200, 1);

	@BeforeEach
	void nameTheDefaultIcon() {
		skin().setField("MultiboardDefaultIcon", ImageUtils.DEFAULT_ICON_PATH);
	}

	private Element skin() {
		return (Element) TestObjects.get(this.stage.root, "skin");
	}

	@AfterEach
	void close() {
		this.stage.close();
	}

	private CMultiboard shownBoard(final int rows, final int columns) {
		final CMultiboard board = new CMultiboard();
		board.setRowCount(rows);
		board.setColumnCount(columns);
		board.setDisplayed(true);
		this.stage.simulation.setShownMultiboard(board);
		return board;
	}

	/** Measured on 1.29: the first row gives the board its width, and each row has the widths of its own cells. */
	@Test
	void aWideCellInALaterRowDoesNotWidenTheBoard() {
		final CMultiboard board = shownBoard(2, 2);
		board.setItemsWidth(0.05f);
		this.stage.frame();
		final float width = this.stage.multiboard.getWidth();
		final CMultiboard.Item wide = board.getRows().get(1).get(0);
		wide.width = 1.0f;
		wide.value = "a text that runs across the board";
		board.getRows().get(1).get(1).value = "beyond";
		board.getRows().get(0).get(1).value = "second";
		board.setTitle("changed");
		this.stage.frame();
		assertEquals(width, this.stage.multiboard.getWidth(), 0.001f);
		assertTrue(this.stage.root.getFrameByName("SmashMultiboardCell1", 0).isVisible());
		final UIFrame beyond = this.stage.root.getFrameByName("SmashMultiboardCell3", 0);
		assertTrue((beyond == null) || !beyond.isVisible(), "a cell past the board's edge is not drawn");
	}

	private float drawnWidth(final StringFrame cell, final String text) {
		final GlyphLayout layout = new GlyphLayout();
		layout.setText(cell.getFrameFont(), text);
		return layout.width;
	}

	/** The text the only cell of a board shows, which is that many times as wide as the text. */
	private String shownIn(final String text, final float share) {
		final CMultiboard board = shownBoard(1, 1);
		board.setItemsWidth(0.1f);
		board.setItemsValue("0");
		this.stage.frame();
		final StringFrame cell = (StringFrame) this.stage.root.getFrameByName("SmashMultiboardCell0", 0);
		board.setItemsWidth((drawnWidth(cell, text) * share) / GameUI.convertX(this.stage.viewport, 1f));
		board.setItemsValue(text);
		this.stage.frame();
		return cell.getText();
	}

	@Test
	void theTextOfAVeryWideCellEndsWithItsCell() {
		final String digits = "0123456789".repeat(5);
		assertEquals(digits, shownIn(digits, 1.01f), "it fits");
		final String shown = shownIn(digits, 1 / 1.07f);
		final StringFrame cell = (StringFrame) this.stage.root.getFrameByName("SmashMultiboardCell0", 0);
		final float width = drawnWidth(cell, digits) / 1.07f;
		assertTrue(digits.startsWith(shown), shown);
		assertTrue(drawnWidth(cell, shown.substring(0, shown.length() - 1)) < width, "the last digit starts in the cell");
		assertTrue(drawnWidth(cell, shown) > (width - drawnWidth(cell, "0")), "and the cell is full");
	}

	@Test
	void theDigitsOfACellOfUsualWidthStayWhole() {
		assertEquals("12345", shownIn("12345", 1.01f));
		assertEquals("12345", shownIn("12345", 1 / 1.07f));
	}

	/** The edge of the board, not the cell, ends the text, and all that has room there is shown. */
	@Test
	void theTextOfACellCutByTheBoardReachesItsEdge() {
		final CMultiboard board = shownBoard(2, 1);
		board.setItemsWidth(0.4f);
		board.setItemsValue("0");
		this.stage.frame();
		final StringFrame cell = (StringFrame) this.stage.root.getFrameByName("SmashMultiboardCell0", 0);
		final float digit = drawnWidth(cell, "00") - drawnWidth(cell, "0");
		final CMultiboard.Item wide = board.getRows().get(1).get(0);
		wide.width = 1.0f;
		wide.value = "0".repeat(200);
		board.setTitle("changed");
		this.stage.frame();
		final float room = GameUI.convertX(this.stage.viewport, 0.4f);
		final float shown = drawnWidth(cell, text("SmashMultiboardCell1"));
		assertTrue(shown > (room - digit), shown + " of " + room);
		assertTrue(shown < (room + (2 * digit)), shown + " of " + room);
	}

	private String text(final String name) {
		return ((StringFrame) this.stage.root.getFrameByName(name, 0)).getText();
	}

	@Test
	void aWhiteTitleIsWhiteAndOneWithoutAColorIsGold() {
		final CMultiboard board = shownBoard(1, 1);
		this.stage.frame();
		final StringFrame title = (StringFrame) this.stage.root.getFrameByName("MultiboardTitle", 0);
		assertEquals(new Color(0xFFCC00FF), title.getColor());
		board.setTitleColor(0xFFFFFFFF);
		this.stage.frame();
		assertEquals(Color.WHITE, title.getColor());
	}

	@Test
	void anOlderSaveKeepsTheTitleColorItHas() {
		final CMultiboard colored = new CMultiboard();
		colored.setTitleColor(0xFF0000FF);
		TestObjects.set(colored, "titleColorSet", false);
		colored.initAddedFields(Collections.singleton("titleColorSet"));
		assertTrue(colored.isTitleColorSet());
		final CMultiboard plain = new CMultiboard();
		plain.initAddedFields(Collections.singleton("titleColorSet"));
		assertFalse(plain.isTitleColorSet());
	}

	@Test
	void aCellLeftEmptyBeforeAFilledOneShowsNothing() {
		final CMultiboard board = shownBoard(1, 3);
		this.stage.frame();
		board.getItem(0, 2).value = "First to";
		board.getItem(0, 2).width = 0.05f;
		// a change the board counts, so that it is laid out again
		board.setTitle("Title");
		this.stage.frame();
		assertFalse(this.stage.root.getFrameByName("SmashMultiboardCell0", 0).isVisible());
		assertFalse(this.stage.root.getFrameByName("SmashMultiboardCell1", 0).isVisible());
		assertTrue(this.stage.root.getFrameByName("SmashMultiboardCell2", 0).isVisible());
	}

	@Test
	void aCellShowsTheDefaultIconUntilTheMapGivesItsOwnOrTurnsIconsOff() {
		final Map<String, Texture> pictures = (Map<String, Texture>) TestObjects.get(this.stage.root, "pathToTexture");
		final Texture picture = TestObjects.allocate(Texture.class);
		TestObjects.set(picture, "data", new GLOnlyTextureData(64, 64, 0, 0, 0, 0));
		pictures.put(ImageUtils.DEFAULT_ICON_PATH, picture);
		final CMultiboard board = shownBoard(1, 2);
		board.setItemsWidth(0.08f);
		board.setItemsValue("a");
		this.stage.frame();
		final UIFrame icon = this.stage.root.getFrameByName("SmashMultiboardIcon0", 0);
		final StringFrame text = (StringFrame) this.stage.root.getFrameByName("SmashMultiboardCell0", 0);
		assertTrue(icon.isVisible());
		assertTrue(this.stage.root.getFrameByName("SmashMultiboardIcon1", 0).isVisible());
		final float besideIcon = text.getFramePointX(FramePoint.LEFT);

		board.setItemsStyle(true, false);
		this.stage.frame();
		assertFalse(icon.isVisible());
		assertTrue(text.getFramePointX(FramePoint.LEFT) < besideIcon);

		board.setItemsStyle(true, true);
		board.setItemsIcon("no such picture");
		pictures.put("no such picture", null);
		((Map<String, String>) TestObjects.get(this.stage.root, "missingTextures")).put("no such picture", null);
		this.stage.frame();
		assertFalse(icon.isVisible(), "the default one does not stand in for a wrong path");
	}

	@Test
	void aBoardShrunkToItsContentHasNoDefaultIcons() {
		assertEquals(ImageUtils.DEFAULT_ICON_PATH,
				TestObjects.call(this.stage.multiboard, "iconPath",
				new Class<?>[] { CMultiboard.Item.class }, new CMultiboard.Item()));
		TestObjects.set(this.stage.multiboard, "narrowed", true);
		assertEquals(null, TestObjects.call(this.stage.multiboard, "iconPath",
				new Class<?>[] { CMultiboard.Item.class }, new CMultiboard.Item()));
	}

	@Test
	void dataWithoutADefaultIconLeavesTheCellEmpty() {
		TestObjects.set(this.stage.root, "skin", new Element("Skin", new DataTable(null)));
		assertEquals(null, TestObjects.call(this.stage.multiboard, "iconPath",
				new Class<?>[] { CMultiboard.Item.class }, new CMultiboard.Item()));
	}

	@Test
	void aColoredCellIsCutBetweenItsLetters() {
		final CMultiboard board = shownBoard(1, 2);
		board.getItem(0, 0).value = "|cffff0000Strength|r";
		board.getItem(0, 0).width = 0.03f;
		board.getItem(0, 1).value = "|cff00ff00W|r";
		board.getItem(0, 1).width = 0.0001f;
		this.stage.frame();
		assertEquals("|cffff0000Streng", text("SmashMultiboardCell0"));
		assertEquals("|cff00ff00W", text("SmashMultiboardCell1"));
	}

	@Test
	void aColoredLeaderboardRowIsCutBetweenItsLetters() {
		final CLeaderboard board = new CLeaderboard();
		board.addItem("|cffff0000Abcdefghijklmnopqrstuvwxyz0123456789|r", 5, -1);
		this.stage.messages.setLeaderboard(board);
		final String label = text("SmashLeaderboardLabels");
		assertTrue(label.startsWith("|cffffffff|cffff0000Abcdefghijklmnop"), label);
		assertTrue(label.length() < 58, label);
	}

	/** Letters that are as wide as this part of the screen's 0.8, or a little less. */
	private String letters(final float width) {
		final BitmapFont font = ((StringFrame) this.stage.root.getFrameByName("SmashLeaderboardLabels", 0)).getFrameFont();
		final GlyphLayout layout = new GlyphLayout();
		final StringBuilder letters = new StringBuilder();
		do {
			letters.append("iIl".charAt(letters.length() % 3));
			layout.setText(font, letters);
		} while (layout.width <= GameUI.convertX(this.stage.viewport, width));
		return letters.substring(0, letters.length() - 1);
	}

	/** Measured (1.29): "Monoliths Destroyed - 0/2", 0.137 wide, is shown whole on a board without values. */
	@Test
	void aRowWithoutAValueHasTheWholeWidth() {
		final CLeaderboard board = new CLeaderboard();
		this.stage.messages.setLeaderboard(board);
		final String label = letters(0.138f);
		assertTrue(label.length() > letters(0.134f).length());
		board.addItem(label, 5, -1);
		board.setStyle(false, true, false, false);
		this.stage.messages.setLeaderboard(board);
		assertEquals("|cffffffff" + label + "|r", text("SmashLeaderboardLabels"));
		board.setStyle(false, true, true, false);
		this.stage.messages.setLeaderboard(board);
		assertTrue(text("SmashLeaderboardLabels").length() < (label.length() + 12), "the value takes its place");
	}

	@Test
	void hidingABoardThatIsNotShownLeavesTheShownOne() {
		final CLeaderboard shown = new CLeaderboard();
		final CLeaderboard other = new CLeaderboard();
		this.stage.messages.setLeaderboard(other);
		this.stage.messages.setLeaderboard(shown);
		this.stage.messages.hideLeaderboard(other);
		assertTrue(this.stage.root.getFrameByName("Leaderboard", 0).isVisible());
		this.stage.messages.hideLeaderboard(shown);
		assertFalse(this.stage.root.getFrameByName("Leaderboard", 0).isVisible());
	}

	@Test
	void aRemovedTimerDialogLeavesNoFrame() {
		final int before = this.stage.root.getChildFrames().size();
		final CTimerDialog first = this.stage.messages.createTimerDialog(null);
		final CTimerDialog second = this.stage.messages.createTimerDialog(null);
		this.stage.messages.removeTimerDialog(first);
		assertEquals(second.getFrame(), this.stage.root.getFrameByName("TimerDialog", 0));
		this.stage.messages.removeTimerDialog(second);
		assertEquals(before, this.stage.root.getChildFrames().size());
	}

	@Test
	void theBoardFollowsRowsColumnsAndWidthsWhileShown() {
		final CMultiboard board = shownBoard(2, 2);
		this.stage.frame();
		final float bottom = this.stage.multiboard.getBottom();
		final float width = this.stage.multiboard.getWidth();
		board.setRowCount(30);
		board.setItemsWidth(0.05f);
		this.stage.frame();
		assertTrue(this.stage.multiboard.getBottom() < bottom);
		assertTrue(this.stage.multiboard.getWidth() > width);
		board.setRowCount(-1);
		this.stage.frame();
		assertFalse(this.stage.root.getFrameByName("MultiboardBackdrop", 0).isVisible());
		assertTrue(this.stage.multiboard.isShowing(), "the title stays");
	}

	@Test
	void aScriptAndThePlayerBothMinimize() {
		final CMultiboard board = shownBoard(2, 2);
		this.stage.frame();
		board.setMinimized(true);
		this.stage.frame();
		assertFalse(this.stage.root.getFrameByName("MultiboardBackdrop", 0).isVisible());
		((GlueButtonFrame) this.stage.root
				.getFrameByName("MultiboardMinimizeButton", 0)).onClick(0);
		assertTrue(this.stage.root.getFrameByName("MultiboardBackdrop", 0).isVisible());
		assertTrue(board.isMinimized(), "what a player does is not told to the script");
	}

	private static long garbageOf(final Runnable frames) {
		final ThreadMXBean threads = (ThreadMXBean) ManagementFactory.getThreadMXBean();
		final long thread = Thread.currentThread().getId();
		for (int i = 0; i < 200; i++) {
			frames.run();
		}
		final long before = threads.getThreadAllocatedBytes(thread);
		for (int i = 0; i < 100; i++) {
			frames.run();
		}
		return (threads.getThreadAllocatedBytes(thread) - before) / 100;
	}

	@Test
	void aChangedCellMakesOnlyThatCellAgain() {
		final CMultiboard board = shownBoard(12, 10);
		board.setItemsWidth(0.03f);
		board.setItemsValue("|cffff0000Score|r");
		this.stage.frame();
		final int[] count = new int[1];
		final long garbage = garbageOf(() -> {
			board.getItem(3, 4).value = Integer.toString(count[0]++ % 100);
			board.itemChanged();
			this.stage.frame();
		});
		assertEquals("99", text("SmashMultiboardCell34"));
		assertTrue(garbage < 8_000, garbage + " bytes for one cell of 120");
	}

	@Test
	void aChangedValueMeasuresNoOtherRowAgain() {
		final CLeaderboard board = new CLeaderboard();
		for (int i = 0; i < 12; i++) {
			board.addItem("Player number " + i, i, i);
		}
		board.setLabelColor(0xFFCC00FF);
		board.setValueColor(0x01020304);
		this.stage.messages.setLeaderboard(board);
		assertTrue(text("SmashLeaderboardLabels").startsWith("|cffffcc00Player number 0|r\n"));
		assertTrue(text("SmashLeaderboardValues").startsWith("|c040102030|r\n"));
		final int[] count = new int[1];
		final long garbage = garbageOf(() -> {
			board.setItemValue(3, count[0]++ % 100);
			this.stage.frame();
		});
		assertTrue(garbage < 60_000, garbage + " bytes for one value of 12");
	}

	@Test
	void aCellShowsWhatItsPlaceShowsAfterEachChange() {
		final CMultiboard board = shownBoard(2, 2);
		board.setItemsWidth(0.05f);
		board.setItemsValue("a");
		this.stage.frame();
		final StringFrame last = (StringFrame) this.stage.root.getFrameByName("SmashMultiboardCell3", 0);
		final UIFrame first = this.stage.root.getFrameByName("SmashMultiboardCell2", 0);
		final float apart = last.getFramePointX(FramePoint.LEFT) - first.getFramePointX(FramePoint.LEFT);
		board.getItem(1, 0).width = 0.09f;
		board.getItem(1, 1).valueColor = 0x00FF00FF;
		board.itemChanged();
		this.stage.frame();
		assertTrue((last.getFramePointX(FramePoint.LEFT) - first.getFramePointX(FramePoint.LEFT)) > apart);
		assertEquals(Color.GREEN, last.getColor());
		board.getItem(1, 1).showValue = false;
		board.itemChanged();
		this.stage.frame();
		assertFalse(last.isVisible());
		board.setMinimized(true);
		board.getItem(1, 1).showValue = true;
		this.stage.frame();
		assertFalse(last.isVisible());
		board.setMinimized(false);
		this.stage.frame();
		assertTrue(last.isVisible());
		assertEquals("a", last.getText());
		final CMultiboard other = shownBoard(1, 1);
		other.getItem(0, 0).value = "b";
		this.stage.frame();
		assertEquals("b", text("SmashMultiboardCell0"));
		assertFalse(last.isVisible());
	}

	@Test
	void aCellAddedToABoardThatIsSeenThroughIsToo() {
		final CMultiboard board = shownBoard(1, 1);
		board.setTitle("A title wider than the few columns under it");
		board.setItemsWidth(0.01f);
		board.setItemsValue("a");
		this.stage.frame();
		((AbstractRenderableFrame) this.stage.root.getFrameByName("Multiboard", 0)).setRenderAlpha(0.5f);
		this.stage.frame();
		final StringFrame first = (StringFrame) this.stage.root.getFrameByName("SmashMultiboardCell0", 0);
		assertTrue(first.getRenderAlpha() < 1);
		board.setColumnCount(2);
		board.setItemsWidth(0.01f);
		board.setItemsValue("a");
		this.stage.frame();
		final StringFrame second = (StringFrame) this.stage.root.getFrameByName("SmashMultiboardCell1", 0);
		assertEquals(first.getRenderAlpha(), second.getRenderAlpha());
	}

	@Test
	void theCountdownHasTheDigitsOfTheGamesFontInEveryLocale() {
		final Locale before = Locale.getDefault();
		Locale.setDefault(Locale.forLanguageTag("ar-EG"));
		try {
			final CTimerDialog dialog = this.stage.messages.createTimerDialog(null);
			dialog.setVisible(true, Runnable::run);
			dialog.update(this.stage.root, 3725);
			assertEquals("01:02:05", text("TimerDialogValue"));
		}
		finally {
			Locale.setDefault(before);
		}
	}
}
