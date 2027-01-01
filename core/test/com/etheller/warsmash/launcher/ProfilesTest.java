package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CCampaignProgress;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameCache;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.CSoundMixer;

/** A profile is renamed, switched and deleted with all that is its own, and nothing of another's. */
class ProfilesTest {
	@TempDir
	File temp;
	private final ProfileStorageTest.MemoryStore engine = new ProfileStorageTest.MemoryStore();
	private final ProfileStorageTest.MemoryStore launcher = new ProfileStorageTest.MemoryStore();
	private File saves;
	private Profiles profiles;

	@BeforeEach
	void storage() {
		Gdx.files = proxy(com.badlogic.gdx.Files.class, null);
		Gdx.app = proxy(Application.class, Application.ApplicationType.Android);
		StorageRoot.set(this.temp);
		this.saves = new File(this.temp, "Save");
		this.profiles = new Profiles(this.engine, this.launcher, this.saves);
	}

	@AfterEach
	void restore() {
		CSaveStorage.setProfile("Player");
		CSaveStorage.finishSmallWrites();
		// Setting a profile applies its options; other tests start from full volume.
		CSoundMixer.setOptionScales(1, 1, 1, 1, 1);
		Gdx.files = null;
		Gdx.app = null;
		StorageRoot.set(null);
	}

	private static <T> T proxy(final Class<T> type, final Object answer) {
		return type.cast(Proxy.newProxyInstance(ProfilesTest.class.getClassLoader(), new Class[] { type },
				(proxy, method, arguments) -> method.getReturnType() == FileHandle.class
						? new FileHandle((String) arguments[0])
						: method.getReturnType().isInstance(answer) ? answer : null));
	}

	private void write(final String path) throws IOException {
		final File file = new File(this.saves, path);
		file.getParentFile().mkdirs();
		Files.write(file.toPath(), path.getBytes(StandardCharsets.UTF_8));
	}

	private List<String> files() throws IOException {
		final List<String> found = new ArrayList<>();
		if (this.saves.isDirectory()) {
			try (java.util.stream.Stream<java.nio.file.Path> all = Files.walk(this.saves.toPath())) {
				all.filter(Files::isRegularFile)
						.forEach(file -> found.add(this.saves.toPath().relativize(file).toString().replace('\\', '/')));
			}
		}
		Collections.sort(found);
		return found;
	}

	/** The folder has the profile's name, also on a PC a backup is taken to. */
	@Test
	void namesNoFolderOfWindowsCanHaveAreRefused() {
		for (final String name : new String[] { "Anna.", "con", "NUL", "Aux.1", "LPT1" }) {
			assertEquals(Profiles.NameProblem.CHARACTERS, this.profiles.check(name, null), name);
		}
		for (final String name : new String[] { "Dr. Anna", "Конан", "소녀", "暗夜精灵", "Zoë", "العربية", "Conan", "Com10" }) {
			assertEquals(Profiles.NameProblem.NONE, this.profiles.check(name, null), name);
		}
		assertEquals(Profiles.NameProblem.NONE, this.profiles.check("Anna.", "Anna."));
	}

	/** A newer version's progress and a damaged file stay, so that only the player can lose them, who is told of them. */
	@Test
	void filesThatCannotBeReadAreToldOfByName() throws IOException {
		this.profiles.create("Anna", 0, true);
		assertEquals(null, this.profiles.unreadableText("Anna"));
		CSaveStorage.setProfile("Anna");
		CCampaignProgress.setMissionWon(0, 1, 1);
		CSaveStorage.finishSmallWrites();
		final MatchLog.Match match = new MatchLog.Match();
		match.time = 1000;
		match.result = "victory";
		assertTrue(new MatchLog(this.profiles.folder("Anna")).append(match));
		assertEquals(null, this.profiles.unreadableText("Anna"));
		final File progress = new File(this.profiles.folder("Anna"), CCampaignProgress.STORE_FILE);
		final byte[] good = Files.readAllBytes(progress.toPath());
		Files.write(progress.toPath(), new byte[good.length]);
		assertEquals(null, this.profiles.unreadableText("Anna"), "its copy is read");
		final byte[] newer = good.clone();
		newer[3] = 99;
		for (final byte[] unread : new byte[][] { newer, new byte[good.length], new byte[0] }) {
			for (final String name : new String[] { CCampaignProgress.STORE_FILE, CCampaignProgress.CUSTOM_STORE_FILE,
					"GameCaches.w3v", MatchLog.FILE }) {
				final File file = new File(this.profiles.folder("Anna"), name);
				for (final File each : new File[] { file, new File(file.getPath() + ".bak") }) {
					Files.write(each.toPath(), unread);
				}
				final String told = this.profiles.unreadableText("Anna");
				assertTrue(told != null && told.contains(name) && told.contains("Anna"), name + ": " + told);
				assertTrue(new File(file.getPath() + ".bak").delete());
				assertTrue(file.delete());
			}
		}
	}

	/** A program that ends at its so manieth write of the settings. */
	private static final class Ended extends RuntimeException {
		private static final long serialVersionUID = 1L;
	}

	/** The store as the disk has it: a change is there with its commit, and none after the program ended. */
	private static LauncherStore ending(final LauncherStore store, final int[] writesLeft) {
		return (LauncherStore) Proxy.newProxyInstance(ProfilesTest.class.getClassLoader(), new Class[] { LauncherStore.class },
				(proxy, method, arguments) -> {
					if (!method.getName().equals("edit")) {
						return method.invoke(store, arguments);
					}
					final List<Object[]> changes = new ArrayList<>();
					return Proxy.newProxyInstance(ProfilesTest.class.getClassLoader(),
							new Class[] { LauncherStore.Edit.class }, (edit, change, values) -> {
								if (!change.getName().equals("commit") && !change.getName().equals("apply")) {
									changes.add(new Object[] { change, values });
									return edit;
								}
								if (writesLeft[0]-- <= 0) {
									throw new Ended();
								}
								final LauncherStore.Edit made = store.edit();
								for (final Object[] one : changes) {
									((java.lang.reflect.Method) one[0]).invoke(made, (Object[]) one[1]);
								}
								made.commit();
								return null;
							});
				});
	}

	@Test
	void aProfileIsWholeWhereverTheProgramEndsInItsRename() throws IOException {
		boolean ended = true;
		for (int writes = 0; ended; writes++) {
			this.engine.values.clear();
			this.launcher.values.clear();
			this.saves = new File(this.temp, "Save" + writes);
			this.profiles = new Profiles(this.engine, this.launcher, this.saves);
			this.profiles.create("Zoe", 1, true);
			this.profiles.create("Anna", 7, true);
			write("Zoe/save");
			write("Anna/save");
			final int[] left = { writes };
			ended = false;
			try {
				assertTrue(new Profiles(ending(this.engine, left), ending(this.launcher, left), this.saves).rename("Anna", "Berta"));
			}
			catch (final Ended e) {
				ended = true;
			}
			final Profiles next = new Profiles(this.engine, this.launcher, this.saves);
			next.finishRename();
			assertEquals(2, next.names().size());
			final String name = next.names().get(1);
			assertTrue(ended || name.equals("Berta"));
			assertEquals(name, next.current(), "ended after " + writes);
			assertTrue(new File(next.folder(name), "save").isFile(), name + " has its files, ended after " + writes);
			assertEquals(7, next.portrait(name), "ended after " + writes);
			assertEquals(1, next.portrait("Zoe"));
			final java.util.Map<String, Object> kept = new java.util.HashMap<>(this.launcher.values);
			next.finishRename();
			assertEquals(kept, this.launcher.values);
		}
	}

	/** The page opened again shows what it had while the profile's files are the same, and reads them when one is not. */
	@Test
	void aProfileOpenedAgainIsReadOnlyWhenItChanged() throws IOException {
		this.profiles.create("Anna", 0, true);
		final MatchLog log = new MatchLog(this.profiles.folder("Anna"));
		final MatchLog.Match match = new MatchLog.Match();
		match.time = 1_700_000_000_000L;
		match.kind = "melee";
		match.source = "custom";
		match.result = "victory";
		match.map = "Maps/One.w3x";
		match.game = "a";
		assertTrue(log.append(match));
		// The first reading writes the progress.
		ProfileData data = ProfileData.load(this.profiles, "Anna", null, null);
		data = ProfileData.refreshed(data, this.profiles, "Anna", null, null);
		assertSame(data, ProfileData.refreshed(data, this.profiles, "Anna", null, null));
		match.time += 1000;
		match.game = "b";
		assertTrue(log.append(match));
		final ProfileData more = ProfileData.refreshed(data, this.profiles, "Anna", null, null);
		assertEquals(2, more.games.size());
		data = ProfileData.refreshed(more, this.profiles, "Anna", null, null);
		final File progress = new File(this.profiles.folder("Anna"), ProfileProgress.FILE);
		assertTrue(progress.setLastModified(progress.lastModified() - 5000));
		assertNotSame(data, ProfileData.refreshed(data, this.profiles, "Anna", null, null));
		data = ProfileData.refreshed(null, this.profiles, "Anna", null, null);
		this.profiles.setIcon("Anna", "other");
		assertEquals("other", ProfileData.refreshed(data, this.profiles, "Anna", null, null).icon);
		assertNotSame(data, ProfileData.refreshed(data, this.profiles, "Berta", null, null));
	}

	@Test
	void everyFileGoesAlongAndNoOtherProfilesIsTouched() throws IOException {
		this.profiles.create("Bob", 1, true);
		this.profiles.create("Bobby", 2, false);
		for (final String file : new String[] { "Campaigns.w3v", "a.w3z", "Zones/Hub/z.w3z", "matches.tsv" }) {
			write("Bob/" + file);
			write("Bobby/" + file);
		}
		assertTrue(this.profiles.rename("Bob", "Rob"));
		assertEquals(Arrays.asList("Bobby/Campaigns.w3v", "Bobby/Zones/Hub/z.w3z", "Bobby/a.w3z", "Bobby/matches.tsv",
				"Rob/Campaigns.w3v", "Rob/Zones/Hub/z.w3z", "Rob/a.w3z", "Rob/matches.tsv"), files());
		assertEquals("Rob", this.profiles.current());
		this.profiles.delete("Rob");
		assertEquals(Arrays.asList("Bobby/Campaigns.w3v", "Bobby/Zones/Hub/z.w3z", "Bobby/a.w3z", "Bobby/matches.tsv"),
				files());
		assertEquals("Bobby", this.profiles.current());
		assertEquals("Bobby", GameCatalog.currentProfile(this.engine));
		this.profiles.delete("Bobby");
		assertEquals(Arrays.asList("Bobby"), this.profiles.names());
	}

	@Test
	void renamingToTheSameNameLosesNothing() {
		this.profiles.create("Bob", 3, true);
		this.profiles.setIcon("Bob", "tier2-orc");
		assertTrue(this.profiles.rename("Bob", " Bob "));
		assertEquals(3, this.profiles.portrait("Bob"));
		assertEquals("tier2-orc", this.profiles.icon("Bob"));
		assertTrue(this.profiles.created("Bob") > 0);
	}

	@Test
	void namesDifferByMoreThanTheirCaseAndAFolderThatIsThereIsNotMixedIn() throws IOException {
		this.profiles.create("Bob", 0, true);
		this.profiles.create("Žaidėjas Ą", 0, false);
		assertEquals(Profiles.NameProblem.TAKEN, this.profiles.check("bOB ", null));
		assertEquals(Profiles.NameProblem.TAKEN, this.profiles.check("žaidėjas ą", null));
		assertEquals(Profiles.NameProblem.NONE, this.profiles.check("BOB", "Bob"));
		for (final String odd : new String[] { "a/b", "..", ".x", "a:b", "x?", "a\tb" }) {
			assertEquals(Profiles.NameProblem.CHARACTERS, this.profiles.check(odd, null), odd);
		}
		write("Bob/mine");
		write("Left/other");
		assertEquals(Profiles.NameProblem.TAKEN, this.profiles.check("Left", "Bob"));
		assertTrue(this.profiles.rename("Bob", "BOB"));
		assertEquals(Arrays.asList("BOB/mine", "Left/other"), files());
	}

	@Test
	void aResultWorkedOutWhileItsProfileGoesDoesNotBringItBack() throws IOException {
		this.profiles.create("Bob", 0, true);
		this.profiles.create("Ann", 0, false);
		this.profiles.create("Eve", 0, false);
		final ProfileProgress progress = new ProfileProgress();
		final Runnable deleted = this.profiles.progressWriter("Ann", progress);
		final Runnable renamed = this.profiles.progressWriter("Bob", progress);
		final Runnable kept = this.profiles.progressWriter("Eve", progress);
		this.profiles.delete("Ann");
		this.profiles.rename("Bob", "Rob");
		deleted.run();
		renamed.run();
		kept.run();
		ProfileData.load(this.profiles, "Ann", null, null);
		assertEquals(Arrays.asList("Eve/" + ProfileProgress.FILE, "Eve/" + ProfileProgress.FILE + ".bak"), files());
		assertFalse(this.launcher.contains(Profiles.key("Ann", "unseen")));
	}

	@Test
	void aSaveStillBeingWrittenGoesAlong() throws IOException {
		this.profiles.create("Bob", 0, true);
		CSaveStorage.setProfile("Bob");
		final CountDownLatch asked = new CountDownLatch(1);
		CSaveStorage.writeInBackground(CSaveStorage.profileFile("auto.w3z"), out -> {
			asked.countDown();
			try {
				Thread.sleep(200);
			}
			catch (final InterruptedException e) {
				throw new IOException(e);
			}
			out.writeInt(1);
		});
		assertTrue(this.profiles.rename("Bob", "Rob"));
		CSaveStorage.finishBackgroundWrites();
		assertEquals(0, asked.getCount());
		assertEquals(Arrays.asList("Rob/auto.w3z"), files());
	}

	/** The thread that writes progress and game caches is busy with something else for a while. */
	private static void holdSmallWrites() {
		CSaveStorage.writeSmallInBackground(() -> {
			try {
				Thread.sleep(200);
			}
			catch (final InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		});
	}

	@Test
	void progressStillToBeWrittenGoesAlongAndBringsNoDeletedProfileBack() {
		this.profiles.create("Bob", 0, true);
		this.profiles.create("Ann", 0, false);
		CSaveStorage.setProfile("Bob");
		holdSmallWrites();
		CCampaignProgress.setMissionAvailable(1, 4, true);
		final CGameCache cache = new CGameCache("One.w3v");
		cache.storeInteger("m", "gold", 5);
		cache.save();
		assertTrue(this.profiles.rename("Bob", "Rob"));
		CSaveStorage.finishSmallWrites();
		assertFalse(new File(this.saves, "Bob").exists());
		CSaveStorage.setProfile("Rob");
		assertTrue(CCampaignProgress.isMissionAvailable(1, 4));
		assertEquals(5, new CGameCache("One.w3v").getInteger("m", "gold"));

		holdSmallWrites();
		CCampaignProgress.setMissionAvailable(1, 5, true);
		this.profiles.delete("Rob");
		CSaveStorage.finishSmallWrites();
		assertFalse(new File(this.saves, "Rob").exists());
	}

	@Test
	void aNewProfileOfADeletedNameStartsWithNothingOfTheOldOne() throws IOException {
		this.profiles.create("Bob", 0, true);
		this.profiles.create("Ann", 0, false);
		this.profiles.setIcon("Bob", "tier5-orc");
		this.profiles.setCampaignMaps("Bob", LaunchRequest.CAMPAIGN_MAPS_CLASSIC);
		CSaveStorage.setProfile("Bob");
		CCampaignProgress.setMissionAvailable(1, 4, true);
		this.profiles.delete("Bob");
		this.profiles.create("Bob", 0, true);
		CSaveStorage.setProfile("Bob");
		assertFalse(CCampaignProgress.isMissionAvailable(1, 4));
		assertEquals("", this.profiles.icon("Bob"));
		assertEquals(Profiles.DEFAULT_CAMPAIGN_MAPS, this.profiles.campaignMaps("Bob"));
		assertFalse(Profiles.retired(this.saves, "Bob"));
	}

	@Test
	void aProfileTheEnginesMenuRemovedLeavesNothingToANewOneOfItsName() {
		this.profiles.create("Bob", 0, true);
		this.profiles.create("Ann", 0, false);
		this.profiles.setIcon("Ann", "tier5-orc");
		this.profiles.writeNames(Arrays.asList("Bob"));
		this.profiles.create("Ann", 0, false);
		assertEquals("", this.profiles.icon("Ann"));
	}

	@Test
	void twoNamesOfOneFolderDoNotTakeEachOthersFiles() throws IOException {
		this.profiles.writeNames(Arrays.asList("a/b", "a_b"));
		write("a_b/save.w3z");
		this.profiles.delete("a/b");
		assertEquals(Arrays.asList("a_b"), this.profiles.names());
		assertEquals(Arrays.asList("a_b/save.w3z"), files());
	}

	@Test
	void theChoicesOfAProfileAreNotTheNextOnes() {
		this.profiles.create("Bob", 0, true);
		this.profiles.create("Ann", 0, false);
		this.launcher.edit().putString(LauncherKeys.KEY_SAVE, "quick").putInt(LauncherKeys.KEY_CAMPAIGN, 3)
				.putInt(LauncherKeys.KEY_MISSION, 5).putString(LauncherKeys.KEY_CUSTOM_CAMPAIGN, "x.w3n").apply();
		this.profiles.select("Bob");
		assertEquals("quick", this.launcher.getString(LauncherKeys.KEY_SAVE, null));
		this.profiles.select("Ann");
		for (final String key : new String[] { LauncherKeys.KEY_SAVE, LauncherKeys.KEY_CAMPAIGN,
			LauncherKeys.KEY_MISSION, LauncherKeys.KEY_CUSTOM_CAMPAIGN }) {
			assertFalse(this.launcher.contains(key), key);
		}
	}

	@Test
	void thePagesReadTheProfileTheListShowsAsTheCurrentOne() {
		this.profiles.create("Bob", 0, true);
		this.engine.edit().putString("CurrentProfile", "Gone").commit();
		assertEquals("Bob", this.profiles.current());
		assertEquals("Bob", GameCatalog.currentProfile(this.engine));
	}

	/** The log could not take the game, and the profile was renamed or deleted before the next start tried again. */
	@Test
	void aGameStillToBeLoggedFollowsItsProfile() {
		this.profiles.create("Ann", 0, true);
		this.profiles.create("Bob", 0, false);
		final UnloggedGames waiting = new UnloggedGames(this.temp);
		for (final String name : new String[] { "Ann", "Bob" }) {
			final GameResult result = new GameResult();
			result.result = "victory";
			result.source = LaunchRequest.SOURCE_CUSTOM;
			result.profile = name;
			result.map = "Maps/One.w3x";
			result.finished = name.charAt(0);
			assertTrue(waiting.add(result));
		}
		assertTrue(this.profiles.rename("Ann", "Anna"));
		assertTrue(this.profiles.rename("Anna", "Anne"));
		this.profiles.delete("Bob");
		this.profiles.recordGames(null, 0, null, waiting);
		assertEquals(1, this.profiles.matches("Anne").size());
		assertEquals(0, waiting.games().size());
		assertFalse(this.profiles.folder("Ann").exists());
		assertFalse(this.profiles.folder("Bob").exists());
	}

	/** Every step of the deletion looks at the disk as a program started after an end at that place would. */
	@Test
	void aProfileDoesNotComeBackWhereverItsDeletionEnds() throws Exception {
		this.profiles.create("Ann", 0, true);
		this.profiles.create("Bob", 0, false);
		for (int i = 0; i < 40; i++) {
			write("Bob/" + i + "/save.w3z");
		}
		final java.util.concurrent.atomic.AtomicBoolean over = new java.util.concurrent.atomic.AtomicBoolean();
		final List<String> half = Collections.synchronizedList(new ArrayList<>());
		final Thread looking = new Thread(() -> {
			while (!over.get()) {
				final String[] left = new File(this.saves, "Bob").list();
				if ((left != null) && (left.length > 0) && (left.length < 40)) {
					half.add(left.length + " of 40");
				}
			}
		});
		looking.start();
		this.profiles.delete("Bob");
		over.set(true);
		looking.join();
		assertEquals(new ArrayList<String>(), half);
		write(".deleting.7/save.w3z");
		assertEquals(0, ProfileMirror.restore(this.profiles, this.temp));
		assertTrue(Profiles.retired(this.saves, "Bob"));
		this.profiles.finishDeleting();
		assertEquals(new ArrayList<String>(), files());
	}

	@Test
	void aNameDeletedTwiceMarksNoOtherName() throws IOException {
		for (int i = 0; i < 2; i++) {
			write("Bob/save.w3z");
			assertTrue(Profiles.retire(this.saves, "Bob"));
		}
		assertTrue(Profiles.retired(this.saves, "Bob"));
		assertFalse(Profiles.retired(this.saves, "Bob-2"));
		assertEquals(2, files().size());
		assertEquals(0, ProfileMirror.restore(this.profiles, this.temp));
	}
}
