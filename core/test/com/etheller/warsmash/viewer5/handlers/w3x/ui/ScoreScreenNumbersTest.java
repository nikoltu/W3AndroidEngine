package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerScore;

/** The score screen with one player and with many, with nothing in its columns and with more than they have room for. */
class ScoreScreenNumbersTest {
	@TempDir
	Path saves;
	private GameWindows windows;
	private MeleeScoreScreen scores;

	@BeforeEach
	void open() throws IOException {
		this.windows = new GameWindows(
				new HudStage(1600, 1200, 100, HudStage.Data.WIDE, false, 3, WindowFrames.all(0.432f)), 24,
				this.saves);
		this.windows.hud.stage.useLettersOfManyWidths();
		this.scores = this.windows.closedScoreScreen(() -> {
		});
	}

	@AfterEach
	void close() {
		this.windows.close();
	}

	private void score(final int player, final CPlayerScore score, final int value) {
		((int[]) TestObjects.get(this.windows.hud.stage.simulation.getPlayer(player), "scores"))[score.ordinal()] = value;
	}

	private void tab(final int tab) {
		TestObjects.call(this.scores, "selectTab", new Class<?>[] { int.class }, tab);
		this.windows.hud.measure();
	}

	private List<?> rows() {
		return (List<?>) TestObjects.get(this.scores, "rows");
	}

	private StringFrame value(final int row, final int column) {
		return ((StringFrame[]) TestObjects.get(rows().get(row), "values"))[column];
	}

	private int player(final int row) {
		return (int) TestObjects.get(TestObjects.get(rows().get(row), "player"), "id");
	}

	private Rectangle column(final int column) {
		return ((AbstractRenderableFrame) this.windows.hud.stage.root.getFrameByName("ScoreScreen5ColumnButton" + column,
				0)).getRenderBounds();
	}

	@Test
	void theLargestNumbersAreOrderedAndStayInTheirColumns() {
		final int most = Integer.MAX_VALUE;
		for (final CPlayerScore score : new CPlayerScore[] { CPlayerScore.GOLD_GIVEN, CPlayerScore.LUMBER_GIVEN,
				CPlayerScore.GOLD_RECEIVED, CPlayerScore.LUMBER_RECEIVED }) {
			score(3, score, most);
			score(5, score, 1000);
		}
		score(4, CPlayerScore.GOLD_GIVEN, -5);
		score(7, CPlayerScore.GOLD_MINED_TOTAL, Integer.MIN_VALUE);
		this.scores.show();
		((int[]) TestObjects.get(this.scores, "sortColumn"))[3] = 2;
		tab(3);
		assertEquals(3, player(0));
		assertEquals(5, player(1));
		assertTrue(value(0, 2).getColor().g < 1, "the best value is gold");
		assertEquals(Color.WHITE, value(1, 2).getColor());
		final float room = column(2).width;
		assertTrue(value(0, 2).getPredictedViewportWidth() <= (room + 0.5f),
				value(0, 2).getText() + " in " + room);
		assertEquals("2000/2000", value(1, 2).getText());
		((int[]) TestObjects.get(this.scores, "sortColumn"))[3] = 0;
		tab(3);
		this.scores.scroll(100);
		assertEquals(7, player(rows().size() - 1));
	}

	@Test
	void oneHeroOrManyStayInTheirColumn() throws ReflectiveOperationException {
		this.scores.show();
		final Class<?> hero = Class.forName(MeleeScoreScreen.class.getName() + "$HeroEntry");
		for (final int count : new int[] { 0, 1, 3, 6, 24 }) {
			final List<Object> heroes = new ArrayList<>();
			for (int i = 0; i < count; i++) {
				final Object one = TestObjects.allocate(hero);
				TestObjects.set(one, "level", 10);
				TestObjects.set(one, "icon", InterfaceStage.ICON);
				heroes.add(one);
			}
			tab(0);
			TestObjects.set(TestObjects.get(rows().get(0), "player"), "heroes", heroes);
			tab(2);
			final Rectangle column = column(0);
			final List<?> icons = (List<?>) TestObjects.get(rows().get(0), "heroIcons");
			final List<?> levels = (List<?>) TestObjects.get(rows().get(0), "heroLevels");
			float last = Float.NEGATIVE_INFINITY;
			int seen = 0;
			for (int i = 0; i < icons.size(); i++) {
				final AbstractRenderableFrame icon = (AbstractRenderableFrame) icons.get(i);
				final StringFrame level = (StringFrame) levels.get(i);
				if (!icon.isVisible()) {
					assertFalse(level.isVisible());
					continue;
				}
				seen++;
				// the portrait fills the left half of its texture
				final Rectangle at = icon.getRenderBounds();
				assertTrue(at.x > last, count + " heroes");
				last = at.x;
				assertTrue((at.x >= (column.x - 2)) && ((at.x + (at.width / 2)) <= (column.x + column.width)),
						count + " heroes: " + at + " in " + column);
				if (level.isVisible()) {
					final float end = level.getRenderBounds().x + level.getPredictedViewportWidth();
					assertTrue(end <= (column.x + column.width + 8), count + " heroes: " + end + " in " + column);
				}
			}
			assertEquals(count <= 6, count == 0 || ((StringFrame) levels.get(0)).isVisible(), count + " heroes");
			assertEquals(count, seen);
		}
	}

	@Test
	void aGameOfNothingShowsNoughts() {
		this.scores.show();
		for (int tab = 0; tab < 4; tab++) {
			tab(tab);
			assertEquals(12, rows().size());
			for (int row = 0; row < rows().size(); row++) {
				assertEquals(row, player(row), "the order of the players");
				for (int column = tab == 2 ? 1 : 0; column < (tab == 0 ? 4 : 5); column++) {
					assertEquals((tab == 3) && (column == 2) ? "0/0" : "0", value(row, column).getText());
					assertEquals(Color.WHITE, value(row, column).getColor());
				}
			}
		}
	}
}
