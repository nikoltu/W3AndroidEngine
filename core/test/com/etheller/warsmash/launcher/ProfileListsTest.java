package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog;

/** The lists the desktop pages ask for in every frame are made once and are those of the games. */
class ProfileListsTest {
	@Test
	void theListsAreMadeOnceForEachFilter() {
		final List<ProfileGame> games = new ArrayList<>();
		for (int i = 0; i < 60; i++) {
			final ProfileGame game = new ProfileGame();
			game.time = (i * 7) % 60;
			game.source = i % 3 == 0 ? ProfileGame.SOURCE_LAN : i % 5 == 0 ? ProfileGame.SOURCE_CAMPAIGN
					: ProfileGame.SOURCE_CUSTOM;
			game.kind = i % 4 == 0 ? ProfileGame.KIND_CUSTOM : ProfileGame.KIND_MELEE;
			game.result = i % 7 == 0 ? "tie" : i % 2 == 0 ? "victory" : "defeat";
			game.race = i % 5;
			games.add(game);
		}
		final ProfileData data = new ProfileData("Anna", 0, games,
				ProfileProgress.rebuild(games, new ProfileProgress.Inputs(), null));
		for (int filter = 0; filter < 5; filter++) {
			assertEquals(ProfileLogic.filtered(games, filter), data.listed(filter));
			assertSame(data.listed(filter), data.listed(filter));
			assertArrayEquals(ProfileLogic.count(games, null, filter), data.counted(null, filter));
			for (int race = 0; race < 5; race++) {
				assertArrayEquals(ProfileLogic.count(games, race, filter), data.counted(race, filter));
				assertSame(data.counted(race, filter), data.counted(race, filter));
			}
		}
	}

	private static ProfileGame mission(final int number) {
		final ProfileGame game = new ProfileGame();
		game.time = number;
		game.source = ProfileGame.SOURCE_CAMPAIGN;
		game.result = "victory";
		game.mapKey = "reforged:Human:01";
		game.difficulty = "hard";
		game.totalScore = 1000 + number;
		return game;
	}

	@Test
	void aMissionsVictoriesArePlayedAgainOnceForItsRow(@TempDir final File temp) throws IOException {
		final List<ProfileGame> games = new ArrayList<>();
		for (int i = 0; i < 30; i++) {
			games.add(mission(i));
		}
		final ProfileData data = new ProfileData("Anna", 0, games,
				ProfileProgress.rebuild(games, new ProfileProgress.Inputs(), null));
		data.count();
		final CampaignCatalog.Entry human = CampaignKeysTest.catalog(temp).entryOfProgressSection("Human");
		final ProfileData.MissionRow row = data.mission(human, 0, true);
		assertEquals(30, row.state.victories());
		assertSame(row, data.mission(human, 0, true));
		assertSame(row, data.mission(human, 0, false));
		assertNull(data.mission(human, 1, true));
	}

	@Test
	void aMissionWonAgainDoesNotLookThroughTheAchievementsAgain() {
		final List<ProfileGame> games = new ArrayList<>();
		for (int i = 0; i < 500; i++) {
			games.add(mission(i));
		}
		final ProfileProgress.Inputs inputs = new ProfileProgress.Inputs();
		final long without = AllocatedBytes.perRun(() -> ProfileProgress.rebuild(games, inputs, null));
		inputs.achievements = AchievementDefs.classic();
		final long with = AllocatedBytes.perRun(() -> ProfileProgress.rebuild(games, inputs, null));
		assertTrue((with - without) < 1_000_000, "the achievements took " + (with - without) + " bytes");
	}
}
