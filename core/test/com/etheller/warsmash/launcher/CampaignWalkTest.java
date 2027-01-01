package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CCampaignProgress;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignMission;

/** Two made-up campaigns from the first mission to the last, as their scripts open what follows. */
class CampaignWalkTest {
	private static final int MISSIONS = 4;

	@TempDir
	File temp;

	private CampaignCatalog catalog;

	@BeforeEach
	void start() throws IOException {
		Gdx.files = (com.badlogic.gdx.Files) Proxy.newProxyInstance(CampaignWalkTest.class.getClassLoader(),
				new Class[] { com.badlogic.gdx.Files.class },
				(proxy, method, arguments) -> new FileHandle((String) arguments[0]));
		Gdx.app = (com.badlogic.gdx.Application) Proxy.newProxyInstance(CampaignWalkTest.class.getClassLoader(),
				new Class[] { com.badlogic.gdx.Application.class }, (proxy, method, arguments) -> "getType"
						.equals(method.getName()) ? com.badlogic.gdx.Application.ApplicationType.HeadlessDesktop : null);
		StorageRoot.set(new File(this.temp, "root"));
		CCampaignProgress.setCampaignList(CCampaignProgress.CampaignList.COMBINED);
		final StringBuilder list = new StringBuilder("[Index]\r\nCampaignList=\"Human\",\"Orc\"\r\n");
		for (final String name : new String[] { "Human", "Orc" }) {
			list.append("[" + name + "]\r\nHeader=\"H\"\r\nName=\"N\"\r\nDefaultOpen=" + ("Human".equals(name) ? 1 : 0)
					+ "\r\n");
			for (int i = 0; i < MISSIONS; i++) {
				list.append("Mission" + i + "=\"C" + i + "\",\"M" + i + "\",\"" + name + i + ".w3m\"\r\n");
			}
		}
		final File file = new File(this.temp, "UI/CampaignInfoClassic.txt");
		file.getParentFile().mkdirs();
		Files.write(file.toPath(), list.toString().getBytes(StandardCharsets.UTF_8));
		this.catalog = CampaignCatalog.load(new FolderDataSource(this.temp.toPath()), "UI\\CampaignInfo.txt");
		CSaveStorage.setProfile("One");
	}

	@AfterEach
	void restore() {
		CSaveStorage.finishSmallWrites();
		CSaveStorage.setProfile("");
		CSaveStorage.finishSmallWrites();
		StorageRoot.set(null);
		Gdx.app = null;
		Gdx.files = null;
	}

	/** What the launcher reads from the profile's file, as after a start of the program. */
	private static CCampaignProgress.Snapshot read(final String profile) {
		return CCampaignProgress.readSnapshot(
				CSaveStorage.profileFile("").file().getParentFile().toPath().resolve(profile).toFile(),
				CCampaignProgress.CampaignList.COMBINED);
	}

	private String shown(final int campaign, final CCampaignProgress.Snapshot progress) {
		final CampaignCatalog.Entry entry = this.catalog.getEntry(campaign);
		final StringBuilder shown = new StringBuilder(CampaignCatalog.isOpen(entry, progress) ? "" : "closed ");
		for (int i = 0; i < MISSIONS; i++) {
			shown.append(!CampaignCatalog.isMissionOpen(entry, i, progress) ? "-"
					: !CampaignCatalog.isMissionWon(entry, i, progress) ? "o"
							: Integer.toString(progress.getMissionWonDifficulty(campaign, i)));
		}
		return shown.toString();
	}

	private int next(final int mission, final CCampaignProgress.Snapshot progress) {
		return CampaignResult.continueMission(this.catalog.getEntry(0), progress, mission, true, false);
	}

	@Test
	void aCampaignIsPlayedThroughWithARestartAfterEachMission() {
		final int[] difficulties = { 0, 2, 1, 2 };
		final String[] shown = { "0o--", "02o-", "021o", "0212" };
		assertEquals("o---", shown(0, read("One")));
		assertEquals("closed ----", shown(1, read("One")));
		CCampaignProgress.setOpeningCinematicAvailable(0, true);
		for (int i = 0; i < MISSIONS; i++) {
			CCampaignProgress.setMissionWon(0, i, difficulties[i]);
			if (i < (MISSIONS - 1)) {
				CCampaignProgress.setMissionAvailable(0, i + 1, true);
			}
			else {
				CCampaignProgress.setEndingCinematicAvailable(0, true);
				CCampaignProgress.setCampaignAvailable(1, true);
				CCampaignProgress.setOpeningCinematicAvailable(1, true);
			}
			CSaveStorage.setProfile("Two");
			CSaveStorage.setProfile("One");
			final CCampaignProgress.Snapshot progress = read("One");
			assertEquals(shown[i], shown(0, progress));
			assertEquals(shown[i], shown(0, CCampaignProgress.currentSnapshot()));
			assertEquals(i < (MISSIONS - 1) ? i + 1 : -1, next(i, progress));
			assertEquals(i == (MISSIONS - 1), progress.isEndingCinematicAvailable(0));
			assertTrue(progress.isOpeningCinematicAvailable(0));
		}
		final CCampaignProgress.Snapshot progress = read("One");
		assertEquals(SkinArt.DIFFICULTY_EASY, CampaignResult.campaignIcon(this.catalog.getEntry(0), progress, false));
		assertEquals("o---", shown(1, progress));
		assertNull(CampaignResult.campaignIcon(this.catalog.getEntry(1), progress, false));
		assertEquals("o---", shown(0, read("Two")), "another player's");
		// Once more on a harder and on an easier difficulty.
		CCampaignProgress.setMissionWon(0, 0, 2);
		CCampaignProgress.setMissionWon(0, 1, 0);
		assertEquals("2212", shown(0, read("One")));
		assertEquals(SkinArt.DIFFICULTY_NORMAL,
				CampaignResult.campaignIcon(this.catalog.getEntry(0), read("One"), false));
	}

	/** What one profile has of one campaign: the difficulty each map was won on, and the maps that are open. */
	private static final class Reached {
		final Map<String, Integer> won = new HashMap<>();
		final Set<String> open = new HashSet<>();
	}

	/**
	 * Three players, a campaign of the game and two of their own, played by chance: won, lost, left and broken off, on
	 * any difficulty and out of order, by players that are renamed, deleted and made again, with a campaign's file
	 * renamed or its missions put in another order meanwhile. The launcher shows what was reached and nothing else.
	 */
	@Test
	void theLauncherShowsWhatWasReachedWhateverIsPlayed() {
		final Random random = new Random(11);
		final ProfileStorageTest.MemoryStore engine = new ProfileStorageTest.MemoryStore();
		final Profiles profiles = new Profiles(engine, new ProfileStorageTest.MemoryStore(), new File(this.temp, "root/Save"));
		final List<String> names = new ArrayList<>(Arrays.asList("One", "Two", "Three"));
		final Map<String, Map<String, Reached>> model = new HashMap<>();
		for (final String name : names) {
			profiles.create(name, 0, true);
			model.put(name, new HashMap<>());
		}
		final String[] files = { "a.w3n", "война.w3n" };
		final List<List<String>> maps = new ArrayList<>();
		for (int i = 0; i < files.length; i++) {
			maps.add(new ArrayList<>(Arrays.asList("m0.w3x", "", "m1.w3x", "m2.w3x")));
		}
		int fresh = 0;
		for (int step = 0; step < 1500; step++) {
			final int at = random.nextInt(names.size());
			final String name = names.get(at);
			CSaveStorage.setProfile(name);
			final int event = random.nextInt(12);
			if (event == 0) {
				final String next = "P" + fresh++;
				assertTrue(profiles.rename(name, next));
				names.set(at, next);
				model.put(next, model.remove(name));
			}
			else if (event == 1) {
				profiles.delete(name);
				profiles.create(name, 0, true);
				model.put(name, new HashMap<>());
			}
			else if (event == 2) {
				Collections.shuffle(maps.get(random.nextInt(files.length)), random);
			}
			else if (event == 3) {
				// The campaign goes by its file's name: under another one it starts anew, and back it is as it was.
				files[0] = "a.w3n".equals(files[0]) ? "b.w3n" : "a.w3n";
			}
			else {
				play(random, model.get(name), files, maps);
			}
			for (final String player : names) {
				check(step + " " + player, player, model.get(player), files, maps);
			}
		}
		CCampaignProgress.setCustomCampaign(null);
	}

	private void play(final Random random, final Map<String, Reached> reached, final String[] files,
			final List<List<String>> maps) {
		final int campaign = random.nextInt(files.length + 1) - 1;
		final int mission = random.nextInt(MISSIONS);
		final boolean won = random.nextInt(3) != 0;
		final int difficulty = random.nextInt(3);
		CCampaignProgress.setCustomCampaign(campaign < 0 ? null : files[campaign]);
		final Reached own = reached.computeIfAbsent(campaign < 0 ? "" : files[campaign], key -> new Reached());
		if (campaign >= 0) {
			final String map = maps.get(campaign).get(mission);
			if (won && !map.isEmpty()) {
				CCampaignProgress.setCustomMissionWon(CampaignCatalog.CUSTOM_CAMPAIGN, mission, map, difficulty);
				own.won.merge(map, difficulty, Math::max);
			}
			return;
		}
		if ((mission > 0) && !own.open.contains(Integer.toString(mission))) {
			return;
		}
		if (won) {
			CCampaignProgress.setMissionWon(0, mission, difficulty);
			own.won.merge(Integer.toString(mission), difficulty, Math::max);
			if (mission < (MISSIONS - 1)) {
				CCampaignProgress.setMissionAvailable(0, mission + 1, true);
				own.open.add(Integer.toString(mission + 1));
			}
		}
	}

	private void check(final String message, final String player, final Map<String, Reached> model, final String[] files,
			final List<List<String>> maps) {
		CSaveStorage.finishSmallWrites();
		final Reached none = new Reached();
		final Reached own = model.getOrDefault("", none);
		final CCampaignProgress.Snapshot progress = read(player);
		final StringBuilder expected = new StringBuilder();
		for (int i = 0; i < MISSIONS; i++) {
			final String mission = Integer.toString(i);
			expected.append((i > 0) && !own.open.contains(mission) ? "-" : own.won.containsKey(mission)
					? own.won.get(mission).toString() : "o");
		}
		assertEquals(expected.toString(), shown(0, progress), message);
		final File folder = new File(this.temp, "root/Save/" + player);
		for (int campaign = 0; campaign < files.length; campaign++) {
			final Reached reached = model.getOrDefault(files[campaign], none);
			final List<CampaignMission> missions = new ArrayList<>();
			int firstToWin = -1;
			int lowest = Integer.MAX_VALUE;
			for (int i = 0; i < MISSIONS; i++) {
				final String map = maps.get(campaign).get(i);
				missions.add(new CampaignMission("C", "M" + i, map));
				if (!map.isEmpty()) {
					lowest = Math.min(lowest, reached.won.getOrDefault(map, -1));
					firstToWin = (firstToWin < 0) && !reached.won.containsKey(map) ? i : firstToWin;
				}
			}
			final CampaignCatalog.Entry entry = CampaignCatalog.customEntry(
					new com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignMenuData("", "Own", null, missions), "",
					new File(files[campaign]), new boolean[] { true, true, true, true }, CCampaignProgress
							.readCustomSnapshots(folder).getOrDefault(files[campaign], CCampaignProgress.emptySnapshot()));
			for (int i = 0; i < MISSIONS; i++) {
				assertEquals(reached.won.containsKey(missions.get(i).getMapFilename()),
						CampaignCatalog.isMissionWon(entry, i, progress), message + " " + files[campaign] + " " + i);
			}
			assertEquals(firstToWin, CampaignChoice.firstToWin(entry, progress, false), message);
			if (firstToWin < 0) {
				assertEquals(CampaignResult.chapterIcon(true, lowest), CampaignResult.campaignIcon(entry, progress, false),
						message);
			}
		}
	}

	@Test
	void missionsOpenedOutOfOrderAndByHandAreNotWon() {
		CCampaignProgress.setMissionAvailable(0, 3, true);
		assertEquals("o--o", shown(0, read("One")));
		CCampaignProgress.setMissionWon(0, 3, 1);
		final CCampaignProgress.Snapshot progress = read("One");
		assertEquals("o--1", shown(0, progress));
		assertEquals(-1, next(0, progress));
		final CCampaignProgress.Snapshot opened = progress.unlocking(Collections.singleton(1));
		assertEquals("oooo", shown(1, opened));
		assertFalse(CampaignCatalog.isCompleted(this.catalog.getEntry(1), opened));
		assertEquals("closed ----", shown(1, opened.real()));
	}
}
