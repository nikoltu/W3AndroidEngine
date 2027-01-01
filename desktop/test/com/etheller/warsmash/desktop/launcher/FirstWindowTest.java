package com.etheller.warsmash.desktop.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.etheller.warsmash.launcher.GameSetup;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.testing.Waiting;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.StringBundle;

/** The first window of a computer without game data tells what is wrong with what the player chose. */
class FirstWindowTest {
	@TempDir
	Path temp;
	private LauncherStage stage;

	@BeforeEach
	void open() throws Exception {
		this.stage = new LauncherStage(this.temp);
		this.stage.startWithoutGame();
		this.stage.set("setupSearched", true);
		this.stage.set("setupEmblem", new TextureRegion(new Texture(1, 1, Pixmap.Format.RGBA8888)));
	}

	@AfterEach
	void close() throws Exception {
		this.stage.close();
	}

	private void choose(final File chosen) {
		TestObjects.call(this.stage.screen, "useDataFolder", new Class<?>[] { File.class }, chosen);
	}

	private String shown() {
		// The letters are there from the second frame on.
		this.stage.frame();
		this.stage.frame();
		return this.stage.written.stream().map(one -> one.text).collect(Collectors.joining(" "));
	}

	private void assertShows(final String... parts) {
		final String shown = shown();
		for (final String part : parts) {
			assertTrue(shown.contains(part), part + " in: " + shown);
		}
		assertTrue(this.stage.isShown("setup:CHOOSE_FOLDER"), "A way on");
	}

	@Test
	void withoutAnyDataItAsksForTheFolder() {
		assertShows("Warcraft III not found");
	}

	@Test
	void escLeadsBackFromAFolderWithoutAGameAndNowhereFromTheFirstWindow() throws Exception {
		Files.createDirectories(this.temp.resolve("empty"));
		choose(this.temp.resolve("empty").toFile());
		((GameSetup) this.stage.get("gameSetup")).await();
		assertShows("No Warcraft III here");
		this.stage.key(Input.Keys.ESCAPE);
		assertShows("Warcraft III not found");
		this.stage.key(Input.Keys.ESCAPE);
		assertShows("Warcraft III not found");
	}

	@Test
	void aFolderThatWasChosenAndIsGoneIsToldAsSuch() throws Exception {
		final DataTable ini = new DataTable(StringBundle.EMPTY);
		ini.readTXT(new ByteArrayInputStream(("[DataSources]\nCount=1\nType00=Folder\nPath00=" + this.temp.resolve("drive/Game")
				+ "\n").getBytes(StandardCharsets.UTF_8)), true);
		this.stage.set("ini", ini);
		this.stage.set("iniFile", new File(LauncherScreen.USER_INI));
		TestObjects.call(this.stage.screen, "openData", new Class<?>[0]);
		Waiting.until(() -> this.stage.<Boolean> get("dataFailed"));
		assertShows("The game is not where it was. Choose its folder again.");
	}

	@Test
	void anInstalledGameTooOldIsNamed() throws Exception {
		this.stage.write("old/.build.info",
				"Active!DEC:1|Build Key!HEX:16|Version!STRING:0\n1|abcdef|1.29.2.9231\n");
		this.stage.write("old/Data/config/ab/cd/abcdef", "x");
		this.stage.write("old/Data/data/0100000001.idx", "x");
		this.stage.write("old/Data/data/data.000", "x");
		choose(this.temp.resolve("old").toFile());
		assertShows("1.30 or newer");
	}

	@Test
	void dataThatDoNotFitInTheMemoryAreToldAsSuch() throws Exception {
		this.stage.set("ini", new DataTable(StringBundle.EMPTY) {
			@Override
			public Element get(final String id) {
				throw new OutOfMemoryError("Made up");
			}
		});
		TestObjects.call(this.stage.screen, "openData", new Class<?>[0]);
		Waiting.until(() -> shown().contains("Out of memory"));
		assertShows("Out of memory", "Close other programs");
	}

	@Test
	void aFileThatIsNoPackageIsNamed() throws Exception {
		this.stage.write("Game.zip", "nothing");
		choose(this.temp.resolve("Game.zip").toFile());
		Waiting.until(() -> shown().contains("not imported"));
		assertShows("not imported", "Game.zip is not a ZIP file");
		// Another choice takes its place.
		TestObjects.call(this.stage.screen, "startSetup", new Class<?>[] { File.class }, this.temp.toFile());
		((GameSetup) this.stage.get("gameSetup")).await();
		assertFalse(shown().contains("Game.zip"));
	}

	@Test
	void aPackageThatDoesNotFitInTheMemoryIsToldAsSuch() throws Exception {
		final String opening = "DataImport";
		final File zip = new File(this.temp.resolve("Huge.zip").toString()) {
			private boolean thrown;

			@Override
			public Path toPath() {
				return read(super.toPath());
			}

			@Override
			public String getPath() {
				return read(super.getPath());
			}

			private <T> T read(final T path) {
				if (!this.thrown && Thread.currentThread().getName().equals(opening)) {
					this.thrown = true;
					throw new OutOfMemoryError("Made up");
				}
				return path;
			}
		};
		TestObjects.call(this.stage.screen, "importPackage", new Class<?>[] { File.class }, zip);
		Waiting.until(() -> this.stage.get("packageImport") == null);
		assertShows("Out of memory", "Close other programs");
	}

	@Test
	void aPackageShowsHowFarItIsAndCanBeStopped() throws Exception {
		final Object job = TestObjects.allocate(Class.forName(LauncherScreen.class.getName() + "$PackageImport"));
		TestObjects.set(job, "this$0", this.stage.screen);
		TestObjects.set(job, "name", "w3-data.zip");
		TestObjects.set(job, "opened", true);
		TestObjects.set(job, "bytes", 25L);
		TestObjects.set(job, "totalBytes", 100L);
		TestObjects.set(job, "files", 3);
		TestObjects.set(job, "totalFiles", 9);
		this.stage.set("packageImport", job);
		final String shown = shown();
		assertTrue(shown.contains("w3-data.zip") && shown.contains("25 %") && shown.contains("3 / 9"), shown);
		this.stage.press("setup:CANCEL");
		assertEquals(true, TestObjects.get(job, "cancelled"));
	}

	@Test
	void extractedDataThatLacksAFileIsRefusedWithItsName() throws Exception {
		final File written = new File(LauncherScreen.USER_INI);
		assertFalse(written.exists(), written.getAbsolutePath());
		try {
			this.stage.gameData("First");
			Files.delete(this.temp.resolve("data/Units/UnitUI.slk"));
			choose(this.temp.resolve("data").toFile());
			Waiting.until(() -> written.exists() || shown().contains("UnitUI.slk"));
			assertShows("This game cannot be used yet", "Units\\UnitUI.slk");
			assertFalse(written.exists());
		}
		finally {
			written.delete();
			new File(LauncherScreen.USER_INI + ".bak").delete();
		}
	}

	@Test
	void theWindowOverTheLauncherClosesOnceOtherGameDataIsTaken() throws Exception {
		final File written = new File(LauncherScreen.USER_INI);
		assertFalse(written.exists(), written.getAbsolutePath());
		try {
			// As after a search in Options that found no installed game; a real search would find one where there is one.
			this.stage.set("setupSearched", true);
			for (final Object dialog : Class.forName(LauncherScreen.class.getName() + "$Dialog").getEnumConstants()) {
				if ("GAME_SETUP".equals(String.valueOf(dialog))) {
					this.stage.set("dialog", dialog);
				}
			}
			assertEquals("GAME_SETUP", String.valueOf(this.stage.<Object> get("dialog")));
			this.stage.gameData("First");
			choose(this.temp.resolve("data").toFile());
			Waiting.until(() -> {
				this.stage.frame();
				return written.exists();
			});
			assertEquals("NONE", String.valueOf(this.stage.<Object> get("dialog")));
		}
		finally {
			written.delete();
			new File(LauncherScreen.USER_INI + ".bak").delete();
		}
	}
}
