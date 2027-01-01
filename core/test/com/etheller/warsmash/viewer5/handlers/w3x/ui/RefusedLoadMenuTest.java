package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.datasources.GameLanguage;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;

/** A save picked in the game menu that cannot be loaded after all. */
class RefusedLoadMenuTest {
	@TempDir
	Path saves;

	@Test
	void theFailedSavesOfAMapAreToldOnceAndThoseOfThePlayerAlways() throws ReflectiveOperationException, IOException {
		final HudStage hud = new HudStage(1600, 1200, 100, HudStage.Data.WIDE, false, 3,
				WindowFrames.all(0.432f));
		try (GameWindows windows = new GameWindows(hud, 2, this.saves)) {
			final MeleeUI ui = hud.stage.ui;
			final MeleeMessageLog log = TestObjects.allocate(MeleeMessageLog.class);
			final ArrayDeque<String> lines = new ArrayDeque<>();
			TestObjects.set(log, "lines", lines);
			TestObjects.set(ui, "messageLog", log);
			final Object menus = TestObjects.get(ui, "menus");
			final Set<String> asked = new HashSet<>();
			TestObjects.set(menus, "savesFromMenu", asked);
			final Method saved = MeleeUIMenus.class.getDeclaredMethod("onGameSaved", FileHandle.class,
					CSaveStorage.Written.class);
			saved.setAccessible(true);
			final FileHandle auto = new FileHandle(this.saves.resolve("auto.w3z").toFile());
			final FileHandle own = new FileHandle(this.saves.resolve("own.w3z").toFile());
			for (int i = 0; i < 10; i++) {
				saved.invoke(menus, auto, CSaveStorage.Written.STORAGE_FULL);
			}
			assertEquals(1, lines.size());
			assertTrue(lines.getLast().contains("the storage is full"), lines.getLast());
			asked.add(own.path());
			saved.invoke(menus, auto, CSaveStorage.Written.STORAGE_FULL);
			assertEquals(1, lines.size(), "the end of another save is not the end of the player's");
			saved.invoke(menus, own, CSaveStorage.Written.NOT_WRITABLE);
			assertEquals(2, lines.size());
			assertTrue(lines.getLast().contains("cannot be written"), lines.getLast());
			// It works again and fails later: that is news.
			saved.invoke(menus, auto, CSaveStorage.Written.DONE);
			assertEquals(2, lines.size());
			saved.invoke(menus, auto, CSaveStorage.Written.FAILED);
			assertEquals(3, lines.size());
		}
	}

	@Test
	void theMenuClosesInsteadOfStayingEmpty() throws ReflectiveOperationException, IOException {
		final HudStage hud = new HudStage(1600, 1200, 100, HudStage.Data.WIDE, false, 3,
				WindowFrames.all(0.432f));
		try (GameWindows windows = new GameWindows(hud, 2, this.saves)) {
			final MeleeUI ui = hud.stage.ui;
			// the log window's frames are not part of this stage: only what it keeps of a line is needed
			final MeleeMessageLog log = TestObjects.allocate(MeleeMessageLog.class);
			TestObjects.set(log, "lines", new ArrayDeque<String>());
			TestObjects.set(ui, "messageLog", log);
			final SimpleFrame menu = TestObjects.allocate(SimpleFrame.class);
			TestObjects.set(menu, "visible", true);
			TestObjects.set(ui, "smashEscMenu", menu);
			final int[] closed = { 0 };
			final Object menus = TestObjects.get(ui, "menus");
			TestObjects.set(menus, "closeMenuAction", (Runnable) () -> closed[0]++);
			final DataTable ini = new DataTable(null);
			GameLanguage.apply(ini, "deDE");
			GameLanguage.useInGame(ini);
			hud.stage.root.getTemplates().putOverride("SAVE_ERROR_BAD_SAVE", "damaged");
			hud.stage.root.getTemplates().putOverride("SAVE_ERROR_BAD_SAVE_DEDE", "beschädigt");
			final Method load = MeleeUIMenus.class.getDeclaredMethod("loadSavedGame", FileHandle.class, boolean.class,
					boolean.class);
			load.setAccessible(true);
			load.invoke(menus, new FileHandle(this.saves.resolve("gone.w3z").toFile()), false, false);
			assertEquals(1, closed[0]);
			assertTrue(TestObjects.get(log, "lines").toString().contains("beschädigt"), "the reason is in the game's language");
		}
		finally {
			GameLanguage.useInGame(new DataTable(null));
		}
	}
}
