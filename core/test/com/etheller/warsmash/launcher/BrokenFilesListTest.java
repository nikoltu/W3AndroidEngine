package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.testing.TestArchive;
import com.etheller.warsmash.testing.Waiting;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.GameReplays;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.mapsetup.MapListContainer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CCampaignProgress;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignMission;

/** What the launcher's lists make of files that are named like the player's and are none, or only half of one. */
class BrokenFilesListTest {
	/** Android's half-copied and deleted files, and what macOS writes beside a file on a foreign disk. */
	private static final String[] HIDDEN = { ".pending-1700000000-", ".trashed-1700000000-", "._" };
	@TempDir
	File temp;
	private File content;
	private GameCatalog catalog;
	private DataTable ini;
	private com.badlogic.gdx.Files filesBefore;

	@BeforeEach
	void open() throws IOException {
		this.content = new File(this.temp, "content");
		final File data = new File(this.temp, "data");
		write(new File(data, "UI/war3skins.txt"), "[Main]\r\nSkins=Human\r\n[Default]\r\nCampaignFile=UI\\List.txt\r\n[Human]\r\n"
				.getBytes(StandardCharsets.UTF_8));
		write(new File(data, "UI/List.txt"), ("[Index]\r\nCampaignList=\"Human\"\r\n[Human]\r\nHeader=\"One\"\r\n"
				+ "Name=\"One\"\r\nDefaultOpen=1\r\nMission0=\"One\",\"One\",\"One.w3m\"\r\n")
						.getBytes(StandardCharsets.UTF_8));
		this.ini = new DataTable(StringBundle.EMPTY);
		this.ini.readTXT(new ByteArrayInputStream(("[DataSources]\nCount=1\nType00=Folder\nPath00=" + data.getPath()
				+ "\n[CustomContent]\nFolder=" + this.content.getPath() + "\n").getBytes(StandardCharsets.UTF_8)),
				true);
		this.filesBefore = Gdx.files;
		Gdx.files = (com.badlogic.gdx.Files) Proxy.newProxyInstance(BrokenFilesListTest.class.getClassLoader(),
				new Class<?>[] { com.badlogic.gdx.Files.class }, (proxy, method, args) -> new FileHandle((String) args[0]));
		StorageRoot.set(this.temp);
		openCatalog();
	}

	/** As a start of the launcher does. */
	private void openCatalog() throws IOException {
		this.catalog = new GameCatalog(this.ini, GameCatalog.dataKey(this.ini), new File(this.temp, "Save"),
				() -> "Player", new File(this.temp, "maps.txt"), Runnable::run,
				new FolderDataSource(new File(this.temp, "data").toPath()));
	}

	@AfterEach
	void close() {
		this.catalog.close();
		StorageRoot.set(null);
		Gdx.files = this.filesBefore;
	}

	private static <T> T answer(final Consumer<Consumer<T>> question) throws InterruptedException {
		final AtomicReference<T> answer = new AtomicReference<>();
		question.accept(answer::set);
		Waiting.until(() -> answer.get() != null);
		assertNotNull(answer.get());
		return answer.get();
	}

	private void write(final File file, final byte[] bytes) throws IOException {
		file.getParentFile().mkdirs();
		Files.write(file.toPath(), bytes);
	}

	@Test
	void hiddenFilesAreNoSaves() throws Exception {
		final File folder = new File(this.temp, "Save/Player");
		write(new File(folder, "Mine.w3z"), new byte[20]);
		for (final String hidden : HIDDEN) {
			write(new File(folder, hidden + "Mine.w3z"), new byte[20]);
		}
		final List<GameCatalog.SaveEntry> saves = answer(this.catalog::saves);
		assertEquals(1, saves.size());
		assertEquals("Mine", saves.get(0).name);
		CSaveStorage.setProfile("Player");
		assertEquals(Arrays.asList("Mine"), CSaveStorage.savedGameNames());
	}

	/** A dot in front of a name does not make a file somebody else's. */
	@Test
	void thePlayersOwnFilesWithADotInFrontAreListed() throws Exception {
		write(new File(this.temp, "Save/Player/.Mine.w3z"), new byte[20]);
		write(new File(this.temp, GameReplays.FOLDER + "/.Mine" + GameReplays.EXTENSION), new byte[20]);
		write(new File(this.content, "Maps/Custom/.x.w3x"), new byte[20]);
		write(new File(this.content, "Campaigns/.c.w3n"), new byte[20]);
		assertEquals(1, answer(this.catalog::saves).size());
		assertEquals(1, answer(this.catalog::replays).size());
		assertEquals(1, MapListContainer.listedMaps(new FolderDataSource(this.content.toPath())).size());
		assertEquals(1, CustomCampaigns.list(this.content).size());
	}

	@Test
	void hiddenFilesAreNoReplays() throws Exception {
		final File folder = new File(this.temp, GameReplays.FOLDER);
		for (final String extension : new String[] { GameReplays.EXTENSION, ".w3g" }) {
			write(new File(folder, "Mine" + extension), new byte[20]);
			for (final String hidden : HIDDEN) {
				write(new File(folder, hidden + "Mine" + extension), new byte[20]);
			}
		}
		final List<GameCatalog.ReplayEntry> replays = answer(this.catalog::replays);
		assertEquals(2, replays.size());
		for (final GameCatalog.ReplayEntry entry : replays) {
			assertEquals("Mine", entry.name);
		}
	}

	@Test
	void hiddenFilesAreNoMapsAndNoCampaigns() throws Exception {
		for (final String name : new String[] { "", HIDDEN[0], HIDDEN[1], HIDDEN[2] }) {
			write(new File(this.content, "Maps/Custom/" + name + "a.w3x"), new byte[20]);
			write(new File(this.content, "Maps/Custom/" + name + "b.w3x/war3map.w3i"), new byte[20]);
			write(new File(this.content, "Campaigns/" + name + "c.w3n"), new byte[20]);
		}
		assertEquals(2, MapListContainer.listedMaps(new FolderDataSource(this.content.toPath())).size());
		assertEquals(1, CustomCampaigns.list(this.content).size());
	}

	private static byte[] campaign(final String name, final boolean mission) throws IOException {
		return campaign(name, mission, "", null);
	}

	private static byte[] campaign(final String name, final boolean mission, final String pictureName,
			final byte[] picture) throws IOException {
		final ByteArrayOutputStream info = new ByteArrayOutputStream();
		info.write(new byte[] { 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0 });
		info.write(name.getBytes(StandardCharsets.UTF_8));
		// the end of the name, no difficulty, author and description, the picture, then all the fields up to the lists
		info.write(new byte[4 + 8 + 1]);
		info.write(pictureName.getBytes(StandardCharsets.UTF_8));
		info.write(new byte[1 + 4 + 1 + 16 + 4 + 4]);
		info.write(new byte[] { (byte) (mission ? 1 : 0), 0, 0, 0 });
		if (mission) {
			info.write("\1\0\0\0One\0Start\0One.w3x\0".getBytes(StandardCharsets.UTF_8));
		}
		info.write(new byte[4]);
		final Map<String, byte[]> files = new LinkedHashMap<>();
		files.put("war3campaign.w3f", info.toByteArray());
		if (picture != null) {
			files.put(pictureName, picture);
		}
		return TestArchive.archive(files);
	}

	@Test
	void aFullFolderOfCampaignsKeepsItsOrder() throws Exception {
		final File folder = new File(this.content, "Campaigns");
		final List<String> names = new ArrayList<>();
		for (int i = 0; i < 100; i++) {
			final String name = "Campaign " + (100 + i);
			names.add(name);
			write(new File(folder, name + ".w3n"), campaign(name, true));
		}
		write(new File(folder, "Damaged.w3n"), campaign("Unread picture", true, "own.blp", new byte[40]));
		write(new File(folder, "Plain.w3n"), campaign("Plain", true));
		names.add("Unread picture");
		names.add("Plain");
		assertEquals(names, campaignNames());
	}

	private List<String> campaignNames() throws Exception {
		final GameCatalog.Campaigns campaigns = answer(this.catalog::campaigns);
		final List<String> names = new ArrayList<>();
		for (final CampaignCatalog.Entry entry : campaigns.custom) {
			names.add(entry.getData().getName());
		}
		return names;
	}

	@Test
	void aCampaignWithoutMissionsIsLeftOutAndOneWithoutANameShowsItsFile() throws Exception {
		final File folder = new File(this.content, "Campaigns");
		write(new File(folder, "a.w3n"), campaign("Named", true));
		write(new File(folder, "b.w3n"), campaign("Nothing to play", false));
		write(new File(folder, "c.w3n"), campaign("", true));
		write(new File(folder, "d.w3n"), campaign("TRIGSTR_001", true));
		write(new File(folder, "e.w3n"), new byte[2000]);
		assertEquals(Arrays.asList("Named", "c.w3n", "d.w3n"), campaignNames());
	}

	/** A file that lacks something stays in the list, which says what; only a game can be started of none of it. */
	@Test
	void aCampaignThatCannotBePlayedTellsWhyInItsPlace() throws Exception {
		final File folder = new File(this.content, "Campaigns");
		write(new File(folder, "a.w3n"), campaign("Named", true));
		write(new File(folder, "b.w3n"), campaign("Nothing to play", false));
		final byte[] whole = campaign("Cut", true);
		write(new File(folder, "c.w3n"), java.util.Arrays.copyOf(whole, whole.length / 2));
		final com.etheller.warsmash.parsers.w3x.MadeUpMapFiles.Out info = new com.etheller.warsmash.parsers.w3x.MadeUpMapFiles.Out()
				.i(1, 3, 6059).s("Short").s("").s("").s("").i(0, -1).s("").s("").i(-1).s("").i(0).f(0, 0, 0)
				.b(0, 0, 0, 0).i(0, 2).i(1).s("One").s("Start").s("One.w3x").i(1).s("Chapter Two").s("The E");
		write(new File(folder, "d.w3n"),
				TestArchive.archive(java.util.Collections.singletonMap("war3campaign.w3f", info.build())));
		write(new File(folder, "Old/d.w3n"), new byte[0]);
		final List<String> expected = Arrays.asList("section", "folder old 1", "Named null",
				"Nothing to play campaign_problem_no_missions", "c.w3n campaign_problem_unreadable",
				"Short campaign_problem_incomplete");
		for (int start = 0; start < 2; start++) {
			final GameCatalog.Campaigns campaigns = answer(this.catalog::campaigns);
			assertEquals(expected, lines(campaigns, ""));
			assertEquals(Arrays.asList("section", "path", "up", "d.w3n campaign_problem_unreadable"),
					lines(campaigns, "old").stream().map(line -> line.replaceFirst("^folder .*", "path"))
							.collect(java.util.stream.Collectors.toList()));
			assertEquals(2, campaigns.custom.size());
			assertTrue(campaigns.isImported(campaigns.customFolders.view("").get(3).item));
			this.catalog.close();
			openCatalog();
		}
	}

	private static List<String> lines(final GameCatalog.Campaigns campaigns, final String open) {
		final List<String> lines = new ArrayList<>();
		for (final CampaignChoice.ListLine line : CampaignChoice.customCampaignList(campaigns.customFolders, open)) {
			lines.add(line.entry != null ? line.entry.getData().getName() + " " + line.entry.getProblem()
					: line.folder == null ? "section" : line.folder.kind == MapFolders.Kind.UP ? "up"
							: "folder " + line.folder.target + " " + line.folder.count);
		}
		return lines;
	}

	/** Other bytes of the same size and time are noticed only by a list that opens the file. */
	private static void scramble(final File file) throws IOException {
		final long time = file.lastModified();
		Files.write(file.toPath(), new byte[(int) file.length()]);
		assertTrue(file.setLastModified(time));
	}

	@Test
	void campaignsAreReadOnceForAllStarts() throws Exception {
		final File folder = new File(this.content, "Campaigns");
		write(new File(folder, "a.w3n"), campaign("First", true));
		write(new File(folder, "b.w3n"), campaign("Second", true));
		write(new File(folder, "c.w3n"), campaign("No missions", false));
		final List<String> names = Arrays.asList("First", "Second");
		assertEquals(names, campaignNames());
		final MapIssue issue = answer(this.catalog::campaigns).issue(answer(this.catalog::campaigns).custom.get(0), 0,
				LaunchRequest.CAMPAIGN_MAPS_REFORGED);
		for (final String name : new String[] { "a.w3n", "b.w3n", "c.w3n" }) {
			scramble(new File(folder, name));
		}
		this.catalog.close();
		openCatalog();
		assertEquals(names, campaignNames());
		final CampaignCatalog.Entry entry = answer(this.catalog::campaigns).custom.get(0);
		assertEquals("Start", entry.getData().getMissions().get(0).getMissionName());
		assertEquals("One", entry.getData().getMissions().get(0).getHeader());
		assertEquals("One.w3x", entry.getData().getMissions().get(0).getMapFilename());
		assertEquals(issue, answer(this.catalog::campaigns).issue(entry, 0,
				LaunchRequest.CAMPAIGN_MAPS_REFORGED));

		// Another size or another time: the file is asked again.
		write(new File(folder, "a.w3n"), campaign("First, longer", true));
		final byte[] other = campaign("Sevond", true);
		final File second = new File(folder, "b.w3n");
		assertEquals(second.length(), other.length);
		final long time = second.lastModified();
		write(second, other);
		assertTrue(second.setLastModified(time + 2000));
		this.catalog.close();
		openCatalog();
		assertEquals(Arrays.asList("First, longer", "Sevond"), campaignNames());

		// A damaged index is made again from the files.
		final File index = new File(this.temp, "launcher-campaigns.dat");
		final byte[] kept = Files.readAllBytes(index.toPath());
		kept[kept.length / 2] ^= 1;
		Files.write(index.toPath(), kept);
		this.catalog.close();
		openCatalog();
		assertEquals(Arrays.asList("First, longer", "Sevond"), campaignNames());
		assertFalse(Arrays.equals(kept, Files.readAllBytes(index.toPath())));
	}

	private GameCatalog.LaunchCheck check(final LaunchRequest request) throws Exception {
		return answer(done -> this.catalog.launchCheck(request, done));
	}

	private void assertChecks(final LaunchRequest request, final boolean gone, final boolean changed) throws Exception {
		final GameCatalog.LaunchCheck check = check(request);
		assertEquals(gone, check.gone);
		assertEquals(changed, check.changed);
		assertEquals(!gone && !changed, check.ready());
	}

	/** Another launcher, the running game or a file manager may have touched a file since its list was read. */
	@Test
	void whatIsStartedIsLookedAtAsItIsNow() throws Exception {
		final File save = new File(this.temp, "Save/Player/Mine.w3z");
		write(save, new byte[20]);
		final GameCatalog.SaveEntry saveEntry = answer(this.catalog::saves).get(0);
		final LaunchRequest load = LaunchRequest.load(saveEntry, null);
		assertChecks(load, false, false);
		write(save, new byte[21]);
		assertChecks(load, false, true);
		assertChecks(LaunchRequest.load(GameCatalog.saveNamed(answer(this.catalog::saves), "Mine"), null), false, false);
		assertTrue(save.delete());
		assertChecks(load, true, false);
		assertEquals(null, GameCatalog.saveNamed(answer(this.catalog::saves), "Mine"));

		final File replay = new File(this.temp, GameReplays.FOLDER + "/Game" + GameReplays.EXTENSION);
		write(replay, new byte[20]);
		final List<GameCatalog.ReplayEntry> replays = answer(this.catalog::replays);
		final LaunchRequest play = LaunchRequest.replay(replays.get(0));
		assertChecks(play, false, false);
		assertEquals(replays.get(0), GameCatalog.replayOf(replays, play.replayFile));
		assertTrue(replay.setLastModified(1_000_000_000_000L));
		assertChecks(play, false, true);
		assertTrue(replay.delete());
		assertChecks(play, true, false);
	}

	/** As some versions of Android have it, whose File tells whole seconds and whose attributes tell more. */
	private static final class CoarseFile extends File {
		private static final long serialVersionUID = 1L;

		CoarseFile(final File file) {
			super(file.getPath());
		}

		@Override
		public long lastModified() {
			return (super.lastModified() / 1000) * 1000;
		}
	}

	@Test
	void theTimeOfAFileIsAskedInOneWayOnly() throws Exception {
		final File save = new File(this.temp, "Save/Player/Mine.w3z");
		write(save, new byte[20]);
		assertTrue(save.setLastModified(1_000_000_000_123L));
		final LaunchRequest load = LaunchRequest.load(answer(this.catalog::saves).get(0), null);
		load.chosen = new CoarseFile(save);
		assertChecks(load, false, false);

		final DataSource data = (DataSource) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { DataSource.class },
				(proxy, method, arguments) -> method.getName().equals("fileOnDisk") ? load.chosen : true);
		assertEquals(save.getPath() + "|20:1000000000123", MapListCache.fileStamp(data, "Mine.w3x", ""));
	}

	/** A file that is another one at every look, as one being written: its list is read again once for a start. */
	@Test
	void aStartIsSentBackToItsListOnlyOnce() throws Exception {
		final File save = new File(this.temp, "Save/Player/Mine.w3z");
		write(save, new byte[20]);
		final LaunchRequest load = LaunchRequest.load(answer(this.catalog::saves).get(0), null);
		write(save, new byte[21]);
		assertChecks(load, false, true);
		final LaunchRequest anew = LaunchRequest.load(answer(this.catalog::saves).get(0), null);
		write(save, new byte[22]);
		assertChecks(anew, false, false);
		assertChecks(anew, false, true);
	}

	@Test
	void aMapOrACampaignThatIsGoneOrAnotherOneIsNotStarted() throws Exception {
		final File map = new File(this.content, "Maps/Custom/A.w3x");
		final Map<String, byte[]> files = DamagedMapTest.files();
		files.put("war3map.w3e", new byte[] { 1 });
		write(map, TestArchive.archive(files));
		final GameCatalog.MapDetails details = answer(
				done -> this.catalog.mapDetails(map.getAbsolutePath(), done));
		final CustomGame lobby = new CustomGame();
		lobby.chooseSlots(details);
		final LaunchRequest custom = lobby.request(details);
		assertChecks(custom, false, false);
		assertTrue(map.setLastModified(1_000_000_000_000L));
		assertChecks(custom, false, true);
		assertTrue(map.delete());
		assertChecks(custom, true, false);

		final File campaign = new File(this.content, "Campaigns/a.w3n");
		write(campaign, campaign("Named", true, "One.w3x", new byte[40]));
		final CampaignCatalog.Entry entry = answer(this.catalog::campaigns).custom.get(0);
		final LaunchRequest mission = LaunchRequest.customMission(entry, 0, "normal");
		assertChecks(mission, false, false);
		write(campaign, campaign("Named", true));
		assertChecks(mission, false, true);
		assertTrue(campaign.delete());
		assertChecks(mission, true, false);
	}

	/** The bytes are other ones of the same size and time, which only reading the file again would notice. */
	private void spoil(final File file) throws IOException {
		final long time = file.lastModified();
		write(file, new byte[(int) file.length()]);
		assertTrue(file.setLastModified(time));
	}

	private static byte[] campaignOf(final String name, final String... buttons) throws IOException {
		final ByteArrayOutputStream info = new ByteArrayOutputStream();
		info.write(new byte[] { 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0 });
		info.write(name.getBytes(StandardCharsets.UTF_8));
		info.write(new byte[4 + 8 + 1 + 1 + 4 + 1 + 16 + 4 + 4]);
		info.write(new byte[] { (byte) buttons.length, 0, 0, 0 });
		for (final String button : buttons) {
			info.write(new byte[] { (byte) (button.startsWith("+") ? 1 : 0), 0, 0, 0 });
			info.write((button.substring(1).replace('|', '\0') + "\0").getBytes(StandardCharsets.UTF_8));
		}
		info.write(new byte[4]);
		final Map<String, byte[]> files = new LinkedHashMap<>();
		files.put("war3campaign.w3f", info.toByteArray());
		return TestArchive.archive(files);
	}

	@Test
	void aMissionWithoutATitleShowsItsMap() throws Exception {
		write(new File(this.content, "Campaigns/a.w3n"), campaignOf("No texts", "+TRIGSTR_004|TRIGSTR_005|Maps\\One.w3x",
				"+|  |Two.w3x", "+Глава|Слава 中文|Three.w3x"));
		final List<String> shown = new ArrayList<>();
		for (final CampaignMission mission : answer(this.catalog::campaigns).custom.get(0).getMissions(false)) {
			shown.add(mission.getHeader() + "/" + mission.getMissionName());
		}
		assertEquals(Arrays.asList("/One.w3x", "/Two.w3x", "Глава/Слава 中文"), shown);
	}

	private static String open(final CampaignCatalog.Entry entry) {
		final StringBuilder open = new StringBuilder();
		for (int i = 0; i < entry.getMissions(false).size(); i++) {
			open.append(!CampaignCatalog.isMissionOpen(entry, i, null) ? '-'
					: CampaignCatalog.isMissionWon(entry, i, null) ? 'w' : 'o');
		}
		return open.toString();
	}

	/** Two campaigns with the same buttons beside a broken one; one is taken away and comes back. */
	@Test
	void severalCampaignsOpenTheirMissionsEachForItselfAndOneThatComesBackGoesOn() throws Exception {
		final File folder = new File(this.content, "Campaigns");
		final byte[] first = campaignOf("First", "+One|A|a.w3x", "-Two|B|b.w3x", "-Secret|C|c.w3x");
		write(new File(folder, "a.w3n"), first);
		write(new File(folder, "b.w3n"), campaignOf("Second", "+One|A|a.w3x", "-Two|B|b.w3x", "-Secret|C|c.w3x"));
		write(new File(folder, "broken.w3n"), new byte[2000]);
		CSaveStorage.setProfile("Player");
		try {
			List<CampaignCatalog.Entry> custom = answer(this.catalog::campaigns).custom;
			assertEquals("o-- o--", open(custom.get(0)) + " " + open(custom.get(1)));
			CCampaignProgress.setCustomCampaign("a.w3n");
			CCampaignProgress.setCustomMissionWon(CampaignCatalog.CUSTOM_CAMPAIGN, 0, "a.w3x", 2);
			CCampaignProgress.setCustomCampaignButtonVisible(1, true);
			CCampaignProgress.setCustomCampaign("b.w3n");
			CCampaignProgress.setCustomCampaignButtonVisible(2, true);
			CCampaignProgress.setCustomCampaign(null);
			this.catalog.close();
			openCatalog();
			custom = answer(this.catalog::campaigns).custom;
			assertEquals(2, custom.size());
			assertEquals("wo- o-o", open(custom.get(0)) + " " + open(custom.get(1)));
			assertTrue(new File(folder, "a.w3n").delete());
			custom = answer(this.catalog::campaigns).custom;
			assertEquals("o-o", open(custom.get(0)));
			assertEquals(1, custom.size());
			write(new File(folder, "a.w3n"), first);
			assertEquals("wo-", open(answer(this.catalog::campaigns).custom.get(0)));
		}
		finally {
			CCampaignProgress.setCustomCampaign(null);
			CSaveStorage.finishSmallWrites();
		}
	}

	/** A page that is opened or comes back asks again; what is as it was is neither read nor drawn again. */
	@Test
	void whatAnotherLauncherAddsIsFoundWithoutReadingTheRestAgain() throws Exception {
		final File folder = new File(this.content, "Campaigns");
		final File first = new File(folder, "a.w3n");
		write(first, campaign("First", true));
		write(new File(folder, "broken.w3n"), new byte[2000]);
		final GameCatalog.Campaigns read = answer(this.catalog::campaigns);
		assertSame(read, answer(this.catalog::campaigns));
		spoil(first);
		write(new File(folder, "b.w3n"), campaign("Second", true));
		final GameCatalog.Campaigns added = answer(this.catalog::campaigns);
		assertEquals(2, added.custom.size());
		assertSame(read.custom.get(0), added.custom.get(0));
		assertEquals("Second", added.custom.get(1).getData().getName());
		assertTrue(new File(folder, "b.w3n").delete());
		assertEquals(1, answer(this.catalog::campaigns).custom.size());
		// The progress of the profile is part of what the page shows.
		com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CampaignUnlock
				.set(new File(this.temp, "Save/Player"), "Human", true);
		assertNotSame(added, answer(this.catalog::campaigns));

		final File save = new File(this.temp, "Save/Player/Mine.w3z");
		write(save, new byte[20]);
		final List<GameCatalog.SaveEntry> saves = answer(this.catalog::saves);
		assertTrue(GameCatalog.sameSaves(saves, answer(this.catalog::saves)));
		write(new File(this.temp, "Save/Player/Other.w3z"), new byte[20]);
		assertFalse(GameCatalog.sameSaves(saves, answer(this.catalog::saves)));
		final List<GameCatalog.ReplayEntry> replays = answer(this.catalog::replays);
		assertTrue(GameCatalog.sameReplays(replays, answer(this.catalog::replays)));
		write(new File(this.temp, GameReplays.FOLDER + "/Game" + GameReplays.EXTENSION), new byte[20]);
		assertFalse(GameCatalog.sameReplays(replays, answer(this.catalog::replays)));

		final File map = new File(this.content, "Maps/Custom/A.w3x");
		write(map, TestArchive.archive(DamagedMapTest.files()));
		final GameCatalog.MapDetails details = answer(
				done -> this.catalog.mapDetails(map.getAbsolutePath(), done));
		assertTrue(answer((Consumer<Boolean> done) -> this.catalog.holds(details, done)));
		assertTrue(map.setLastModified(1_000_000_000_000L));
		assertFalse(answer((Consumer<Boolean> done) -> this.catalog.holds(details, done)));
	}
}
