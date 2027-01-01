package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.Test;

/** A leaderboard that a map displays before the game has begun stays hidden until it is displayed again. */
class LeaderboardShownWhileLoadingTest {
	private static List<String> shown(final String inMain) throws IOException {
		final ContinuedGame game = new ContinuedGame(new ContinuedGame.Story() {
			@Override
			boolean hasScreen() {
				return true;
			}

			@Override
			boolean showsAtOnce() {
				return true;
			}

			@Override
			String script() {
				return String.join("\n", "type leaderboard extends agent",
						"native CreateLeaderboard takes nothing returns leaderboard",
						"native LeaderboardDisplay takes leaderboard b, boolean show returns nothing",
						"native IsLeaderboardDisplayed takes leaderboard b returns boolean",
						"native CreateTimer takes nothing returns timer",
						"native TimerStart takes timer t, real time, boolean periodic, code c returns nothing",
						"globals", "leaderboard board", "endglobals", "function Display takes nothing returns nothing",
						"call LeaderboardDisplay(board, true)", "endfunction",
						"function main takes nothing returns nothing", "set board = CreateLeaderboard()", inMain,
						"if IsLeaderboardDisplayed(board) then", "call Say(\"displayed\")", "endif", "endfunction", "");
			}
		});
		game.playTo(40);
		final List<String> shown = game.shown.stream().filter(line -> line.endsWith("Leaderboard")).toList();
		assertEquals(inMain.contains("call Display()") ? 1 : 0,
				game.said.stream().filter(line -> line.endsWith("displayed")).count());
		game.close();
		return shown;
	}

	@Test
	void displayedWhileTheMapLoadsItIsNotShown() throws IOException {
		assertEquals(List.of(), shown("call Display()"));
	}

	@Test
	void displayedAgainWhenTheGameBeginsItIsShown() throws IOException {
		assertEquals(List.of("1: setLeaderboard"),
				shown("call Display()\ncall TimerStart(CreateTimer(), 0.0, false, function Display)"));
	}

	@Test
	void displayedLaterItIsShown() throws IOException {
		assertEquals(List.of("20: setLeaderboard"),
				shown("call TimerStart(CreateTimer(), 1.0, false, function Display)"));
	}
}
