package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.graphics.Color;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.launcher.LauncherText;
import com.etheller.warsmash.launcher.MapIssue;
import com.etheller.warsmash.parsers.fdf.frames.GlueTextButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.ListBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.AbstractListItemProperty;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SaveFile;
import com.etheller.warsmash.viewer5.handlers.w3x.save.TestSaves;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;

/** The game menu's list of saves tells the ones whose map or custom campaign is gone from the ones it can load. */
class SavedMapGoneTest {
	@TempDir
	Path folder;

	private static void save(final String name, final String map, final String customCampaign) throws IOException {
		SaveFile.write(CSaveStorage.savedGame(name).file(), map, customCampaign);
	}

	private static void choose(final ListBoxFrame list, final int row, final String name) {
		list.setSelectedIndex(row);
		((ListBoxFrame.ListBoxSelelectionListener) TestObjects.get(list, "selectionListener")).onSelectionChanged(row, name);
	}

	@Test
	void aSaveWhoseMapIsGoneIsGreyAndSaysWhy() throws IOException {
		final File data = new File(this.folder.toFile(), "data");
		final File map = new File(data, "Maps/Here.w3x");
		map.getParentFile().mkdirs();
		Files.write(map.toPath(), new byte[] { 1 });
		final DataTable ini = new DataTable(StringBundle.EMPTY);
		ini.readTXT(new ByteArrayInputStream("[CustomContent]\nFolder=\n".getBytes(StandardCharsets.UTF_8)), true);
		final HudStage hud = new HudStage(1920, 1080, 100, HudStage.Data.WIDE, false, 3, WindowFrames.all(0.4f));
		try (GameWindows windows = new GameWindows(hud, 4, this.folder)) {
			TestObjects.set(hud.stage.viewer, "dataSource", new FolderDataSource(data.toPath()));
			final MeleeUI ui = (MeleeUI) TestObjects.get(windows, "ui");
			windows.menu();
			ui.setConfiguration(ini);
			save("Here", "Maps\\Here.w3x", null);
			save("Gone", "Maps\\Gone.w3x", null);
			save("Mission", "One.w3x", new File(data, "Tale.w3n").getPath());
			windows.openMenu();
			windows.press("LoadGameButton");

			final Object dialog = TestObjects.get(ui.gameMenu, "savedGames");
			lookAtAll((SavedGameDialog) dialog);
			final ListBoxFrame list = (ListBoxFrame) TestObjects.get(dialog, "fileList");
			final List<String> names = new ArrayList<>(CSaveStorage.savedGameNames());
			assertEquals(3, names.size());
			assertEquals(3, ((List<?>) TestObjects.get(list, "listItems")).size());
			for (final String name : names) {
				final boolean here = name.equals("Here");
				final AbstractListItemProperty item = (AbstractListItemProperty) ((List<?>) TestObjects.get(list,
						"listItems")).get(names.indexOf(name));
				assertEquals(here ? null : Color.GRAY, TestObjects.get(item, "color"), name);
				choose(list, names.indexOf(name), name);
				assertEquals(here, ((GlueTextButtonFrame) TestObjects.get(dialog, "loadButton")).isEnabled(), name);
				final String why = ((StringFrame) TestObjects.get(dialog, "reasonText")).getText();
				if (here) {
					assertEquals("", why);
				}
				else {
					assertTrue(why.contains(LauncherText.inGame(MapIssue.MISSING.message)), why);
				}
			}
			// and deletes it as any other
			windows.press("LoadGameCancelButton");
			windows.press("SaveGameButton");
			choose(list, names.indexOf("Gone"), "Gone");
			windows.press("SaveGameDeleteButton");
			windows.press("DeleteDeleteButton");
			assertEquals(Arrays.asList("Here", "Mission"), sorted(CSaveStorage.savedGameNames()));
		}
	}

	private static boolean isLooking(final SavedGameDialog dialog) {
		return !((List<?>) TestObjects.get(dialog, "unchecked")).isEmpty();
	}

	private static int lookAtAll(final SavedGameDialog dialog) {
		int frames = 0;
		while (isLooking(dialog)) {
			dialog.update();
			frames++;
		}
		return frames;
	}

	@Test
	void aFullFolderOpensAtOnceAndTellsOnTheWayWhatIsWrong() throws IOException {
		final File data = new File(this.folder.toFile(), "data");
		final File map = new File(data, "Maps/Here.w3x");
		map.getParentFile().mkdirs();
		Files.write(map.toPath(), new byte[] { 1 });
		final DataTable ini = new DataTable(StringBundle.EMPTY);
		ini.readTXT(new ByteArrayInputStream("[CustomContent]\nFolder=\n".getBytes(StandardCharsets.UTF_8)), true);
		final HudStage hud = new HudStage(1920, 1080, 100, HudStage.Data.WIDE, false, 3, WindowFrames.all(0.4f));
		try (GameWindows windows = new GameWindows(hud, 4, this.folder)) {
			TestObjects.set(hud.stage.viewer, "dataSource", new FolderDataSource(data.toPath()));
			final MeleeUI ui = (MeleeUI) TestObjects.get(windows, "ui");
			windows.menu();
			ui.setConfiguration(ini);
			final Map<String, String> reasons = new HashMap<>();
			for (int i = 0; i < 500; i++) {
				final String name = String.format("Save %03d", i);
				final File file = CSaveStorage.savedGame(name).file();
				TestSaves.write(file, (i % 5) == 0 ? "Maps\\Gone.w3x" : "Maps\\Here.w3x", 5, 6000);
				if ((i % 5) == 0) {
					reasons.put(name, LauncherText.inGame(MapIssue.MISSING.message));
				}
				else if ((i % 5) == 1) {
					try (RandomAccessFile bytes = new RandomAccessFile(file, "rw")) {
						bytes.setLength(bytes.length() / 2);
					}
					reasons.put(name, "SAVE_ERROR_BAD_SAVE");
				}
				else if ((i % 5) == 2) {
					try (RandomAccessFile bytes = new RandomAccessFile(file, "rw")) {
						bytes.seek(4);
						bytes.writeInt(1);
					}
					reasons.put(name, "SAVE_ERROR_OTHER_VERSION");
				}
			}
			TestSaves.forgetChecked();
			windows.openMenu();
			final SavedGameDialog dialog = (SavedGameDialog) TestObjects.get(ui.gameMenu, "savedGames");
			final ListBoxFrame list = (ListBoxFrame) TestObjects.get(dialog, "fileList");
			final GlueTextButtonFrame load = (GlueTextButtonFrame) TestObjects.get(dialog, "loadButton");
			windows.press("LoadGameButton");
			assertEquals(500, list.getItemCount());
			assertTrue(isLooking(dialog), "all 500 files were read in the frame that opened the list");
			// One chosen before its turn is looked at there and then.
			choose(list, 496, "Save 496");
			assertFalse(load.isEnabled());
			assertTrue(((StringFrame) TestObjects.get(dialog, "reasonText")).getText().contains("SAVE_ERROR_BAD_SAVE"));
			choose(list, 498, "Save 498");
			assertTrue(load.isEnabled());
			assertTrue(lookAtAll(dialog) > 1);
			assertEquals("Save 498", list.getSelectedItem());
			assertTrue(load.isEnabled());
			final Map<?, ?> told = (Map<?, ?>) TestObjects.get(dialog, "loadProblems");
			assertEquals(reasons.keySet(), told.keySet());
			for (final Map.Entry<String, String> reason : reasons.entrySet()) {
				assertTrue(told.get(reason.getKey()).toString().contains(reason.getValue()), reason.getKey());
			}
			final List<?> items = (List<?>) TestObjects.get(list, "listItems");
			for (int i = 0; i < 500; i++) {
				assertEquals((i % 5) < 3 ? Color.GRAY : null, TestObjects.get(items.get(i), "color"));
			}
			// Left half way, nothing goes on behind the menu.
			windows.press("LoadGameCancelButton");
			TestSaves.forgetChecked();
			windows.press("LoadGameButton");
			windows.press("LoadGameCancelButton");
			assertFalse(isLooking(dialog));
			dialog.update();
		}
		finally {
			TestSaves.forgetChecked();
		}
	}

	private static List<String> sorted(final List<String> names) {
		final List<String> all = new ArrayList<>(names);
		all.sort(null);
		return all;
	}
}
