package com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.lang.reflect.Proxy;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.launcher.StorageRoot;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog;

/** Custom campaigns that name their game cache alike, as most do, played in turn. */
class CustomCampaignCachesTest {
	private static final String CACHE = "Campaigns.w3v";
	private static final String FIRST = "first.w3n";
	private static final String SECOND = "вторая кампания.w3n";

	@TempDir
	File temp;

	@BeforeEach
	void profile() {
		Gdx.files = (com.badlogic.gdx.Files) Proxy.newProxyInstance(CustomCampaignCachesTest.class.getClassLoader(),
				new Class[] { com.badlogic.gdx.Files.class }, (proxy, method, arguments) -> {
					if ("absolute".equals(method.getName()) || "local".equals(method.getName())) {
						return new FileHandle((String) arguments[0]);
					}
					throw new UnsupportedOperationException(method.getName());
				});
		Gdx.app = (com.badlogic.gdx.Application) Proxy.newProxyInstance(CustomCampaignCachesTest.class.getClassLoader(),
				new Class[] { com.badlogic.gdx.Application.class }, (proxy, method, arguments) -> "getType"
						.equals(method.getName()) ? com.badlogic.gdx.Application.ApplicationType.HeadlessDesktop : null);
		StorageRoot.set(new File(this.temp, "root"));
		restartProgram();
	}

	@AfterEach
	void restore() {
		CCampaignProgress.setCustomCampaign(null);
		restartProgram();
		CSaveStorage.setProfile("");
		StorageRoot.set(null);
		Gdx.app = null;
		Gdx.files = null;
	}

	private static void restartProgram() {
		CSaveStorage.finishSmallWrites();
		CGameCache.forgetLoaded();
		CCampaignProgress.forgetLoaded();
	}

	private static CGameCache mission(final String campaign) {
		CGameCache.dropUnsaved();
		if (campaign == null) {
			CCampaignProgress.setCustomCampaign(null);
		}
		else {
			CCampaignProgress.startCustomCampaign(campaign);
		}
		CGameCache.gameStarts(false);
		return new CGameCache(CACHE);
	}

	private static void endMission(final CGameCache cache, final int level) {
		cache.storeInteger("heroes", "level", level);
		assertTrue(cache.save());
		cache.storeInteger("heroes", "level", 99);
	}

	private static Integer level(final String campaign) {
		return mission(campaign).getInteger("heroes", "level");
	}

	@Test
	void aCampaignThatHasSavedItsHeroesNeverFindsThoseOfAnother() {
		endMission(mission(null), 1);
		assertNull(level(FIRST), "the game's own campaigns hand nothing on");
		endMission(mission(FIRST), 2);
		endMission(mission(SECOND), 3);
		for (int run = 0; run < 2; run++) {
			assertEquals(1, level(null));
			assertEquals(2, level(FIRST));
			assertEquals(3, level(SECOND));
			restartProgram();
		}
	}

	/** The files are told apart by when they were written. */
	private static void written(final String campaign, final long time) {
		CSaveStorage.finishSmallWrites();
		assertTrue(CSaveStorage.profileFile(CGameCache.customStoreFile(campaign)).file().setLastModified(time));
	}

	@Test
	void theNextFileOfAStoryFindsTheHeroesOfTheOnePlayedLastUntilItSavesItsOwn() {
		endMission(mission(FIRST), 2);
		endMission(mission("other.w3n"), 7);
		written("other.w3n", 1_000_000);
		written(FIRST, 2_000_000);
		restartProgram();
		assertEquals(2, level(SECOND));
		written(FIRST, 1_000_000);
		written("other.w3n", 2_000_000);
		assertEquals(7, level(SECOND), "nothing of its own is saved yet");

		// Another cache is saved; the one it has not asked for is still the other campaign's.
		CGameCache.dropUnsaved();
		CCampaignProgress.startCustomCampaign(SECOND);
		CGameCache.gameStarts(false);
		final CGameCache own = new CGameCache("Own.w3v");
		own.storeInteger("m", "k", 1);
		assertTrue(own.save());
		endMission(mission("other.w3n"), 8);
		assertEquals(8, level(SECOND));

		endMission(mission(SECOND), 9);
		endMission(mission("other.w3n"), 10);
		restartProgram();
		assertEquals(9, level(SECOND));
		assertEquals(10, level("other.w3n"));
		assertEquals(2, level(FIRST));
	}

	@Test
	void aCacheSavedWithNothingInItIsNoneYet() {
		assertTrue(mission(SECOND).save());
		endMission(mission(FIRST), 2);
		assertEquals(2, level(SECOND));
	}

	@Test
	void aCacheThatWasFlushedIsNotFoundAgain() {
		endMission(mission(FIRST), 2);
		mission(SECOND).flush();
		final CGameCache other = new CGameCache("Own.w3v");
		assertTrue(other.save());
		assertNull(level(SECOND));
		restartProgram();
		assertNull(level(SECOND));
	}

	@Test
	void aRepeatedMissionStartsWithTheHeroesItLeftLast() {
		endMission(mission(FIRST), 2);
		endMission(mission(FIRST), 3);
		restartProgram();
		final CGameCache again = mission(FIRST);
		assertEquals(3, again.getInteger("heroes", "level"));
		again.flushMission("heroes");
		assertEquals(3, level(FIRST), "left without saving");
	}

	@Test
	void aLoadedGameGoesOnInItsOwnCampaign() throws Exception {
		endMission(mission(FIRST), 2);
		final CGameCache playing = mission(FIRST);
		final ByteArrayOutputStream save = new ByteArrayOutputStream();
		CGameCache.writeAll(new DataOutputStream(save));
		endMission(mission(SECOND), 5);
		// Picked in the running game of the other campaign, whose end still writes its own.
		final CGameCache other = mission(SECOND);
		CCampaignProgress.startCustomCampaign(FIRST);
		endMission(other, 6);
		CGameCache.dropUnsaved();
		CGameCache.gameStarts(false);
		CGameCache.restoreAll(new DataInputStream(new ByteArrayInputStream(save.toByteArray())));
		assertEquals(2, playing.getInteger("heroes", "level"));
		endMission(playing, 3);
		restartProgram();
		assertEquals(3, level(FIRST));
		assertEquals(6, level(SECOND));
	}

	@Test
	void aCampaignPlayedWhileAllSharedOneFileGoesOnWithItsHeroes() {
		CCampaignProgress.startCustomCampaign(FIRST);
		CCampaignProgress.setCustomMissionWon(CampaignCatalog.CUSTOM_CAMPAIGN, 0, "m0.w3x", 1);
		CCampaignProgress.setCustomCampaign(null);
		restartProgram();
		endMission(mission(null), 4);
		restartProgram();
		final File own = CSaveStorage.profileFile(CGameCache.customStoreFile(FIRST)).file();
		assertTrue(own.delete());
		assertEquals(4, level(FIRST));
		endMission(mission(null), 7);
		assertEquals(4, level(FIRST), "taken over once");
	}

	@Test
	void eachProfileHasItsOwnHeroesOfACampaign() {
		CSaveStorage.setProfile("One");
		endMission(mission(FIRST), 2);
		CSaveStorage.setProfile("Two");
		assertNull(level(FIRST));
		endMission(mission(FIRST), 8);
		CSaveStorage.setProfile("One");
		assertEquals(2, level(FIRST));
	}
}
