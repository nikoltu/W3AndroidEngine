package com.etheller.warsmash.desktop.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Files;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.desktop.KeptPreferences;
import com.etheller.warsmash.launcher.LauncherBoard;
import com.etheller.warsmash.launcher.LauncherStrings;
import com.etheller.warsmash.launcher.MatchLog;
import com.etheller.warsmash.launcher.ProfileData;
import com.etheller.warsmash.launcher.Profiles;
import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.testing.CountingDrawing;
import com.etheller.warsmash.testing.TestObjects;

/** The matches of a long history: only the rows in view are drawn, and every row can be reached. */
class ProfileMatchesListTest {
	private static final int GAMES = 3000;

	@TempDir
	Path folder;
	private final Object[] before = { Gdx.graphics, Gdx.gl, Gdx.gl20, Gdx.gl30, Gdx.files, Gdx.app };
	private final Gui gui;
	private LauncherScreen screen;
	private LauncherArt art;
	private ProfilePages pages;

	ProfileMatchesListTest() {
		GdxNativesLoader.load();
		final CountingDrawing drawing = new CountingDrawing();
		Gdx.gl = drawing;
		Gdx.gl20 = drawing;
		Gdx.gl30 = drawing;
		Gdx.app = answering(Application.class);
		Gdx.graphics = answering(Graphics.class);
		Gdx.files = answering(Files.class);
		this.gui = new Gui();
	}

	@SuppressWarnings("unchecked")
	private static <T> T answering(final Class<T> type) {
		return (T) Proxy.newProxyInstance(ProfileMatchesListTest.class.getClassLoader(), new Class<?>[] { type },
				(proxy, method, args) -> {
					final Class<?> returned = method.getReturnType();
					return method.getName().equals("equals") ? (Object) (proxy == args[0])
							: method.getName().equals("getType") ? Application.ApplicationType.Desktop
									: returned == FileHandle.class ? new FileHandle((String) args[0])
											: returned == boolean.class ? (Object) false
													: returned == int.class ? (Object) 1000
															: returned == long.class ? (Object) 0L
																	: returned == float.class ? (Object) 0f : null;
				});
	}

	@BeforeEach
	void open() throws Exception {
		final DesktopStore store = new DesktopStore(new KeptPreferences(this.folder.resolve("launcher.prefs").toFile()));
		final File saves = this.folder.resolve("Save").toFile();
		final Profiles profiles = new Profiles(store, store, saves);
		profiles.create("Player", 0, true);
		final MatchLog log = new MatchLog(profiles.folder("Player"));
		for (int i = 0; i < GAMES; i++) {
			final MatchLog.Match match = new MatchLog.Match();
			match.time = 1_700_000_000_000L + (i * 1_000_000L);
			match.kind = "melee";
			match.source = "custom";
			match.result = (i % 3) == 0 ? "defeat" : "victory";
			match.map = "Maps/Map " + i + ".w3x";
			match.mapName = "Map " + i;
			match.game = "g" + i;
			match.seconds = 900;
			assertTrue(log.append(match));
		}
		this.art = new LauncherArt(new FolderDataSource(this.folder), false);
		this.screen = TestObjects.allocate(LauncherScreen.class);
		TestObjects.set(this.screen, "gui", this.gui);
		TestObjects.set(this.screen, "art", this.art);
		TestObjects.set(this.screen, "profiles", profiles);
		TestObjects.set(this.screen, "preferences", store);
		TestObjects.set(this.screen, "glue", new HashMap<>());
		TestObjects.set(this.screen, "strings", new LauncherStrings(LauncherScreen.class.getResourceAsStream("/strings.xml")));
		this.screen.board = LauncherBoard.window(1920, 1080, 100);
		this.pages = new ProfilePages(this.screen);
		TestObjects.set(this.pages, "data", ProfileData.load(profiles, "Player", null, null));
		TestObjects.set(this.pages, "tab", ProfilePages.TAB_MATCHES);
	}

	@AfterEach
	void close() {
		if (this.art != null) {
			this.art.dispose();
		}
		Gdx.graphics = (Graphics) this.before[0];
		Gdx.gl = (GL20) this.before[1];
		Gdx.gl20 = (GL20) this.before[2];
		Gdx.gl30 = (GL30) this.before[3];
		Gdx.files = (Files) this.before[4];
		Gdx.app = (Application) this.before[5];
	}

	/** The numbers of the rows the page has for the mouse or the keyboard, first and last, and how many there are. */
	private int[] draw() {
		this.gui.begin(this.art, this.screen.board, 1920, 1080);
		this.pages.draw();
		this.gui.end();
		final int[] rows = { -1, -1, 0 };
		for (final Object id : (List<?>) TestObjects.get(this.gui, "focusIds")) {
			if (id.toString().startsWith("mrowg")) {
				rows[1] = Integer.parseInt(id.toString().substring(5));
				rows[0] = rows[2]++ == 0 ? rows[1] : rows[0];
			}
		}
		return rows;
	}

	@SuppressWarnings("unchecked")
	private void scrollTo(final float place) {
		((Map<Object, Float>) TestObjects.get(this.gui, "scrolls")).put("pmatches", place);
	}

	@Test
	void theRowsInViewAreDrawnAndNoMore() {
		int[] rows = draw();
		assertEquals(0, rows[0]);
		assertTrue((rows[2] > 5) && (rows[2] < 30), "rows drawn: " + rows[2]);
		scrollTo(3000);
		rows = draw();
		assertTrue((rows[0] > 0) && (rows[2] > 5) && (rows[2] < 30), "from " + rows[0] + " to " + rows[1]);
		scrollTo(Float.MAX_VALUE);
		rows = draw();
		assertEquals(GAMES - 1, rows[1]);
		final long bytes = AllocatedBytes.perRun(this::draw);
		assertTrue(bytes < 1_000_000, "a frame allocates " + bytes);
	}

	@Test
	void theKeyboardReachesEveryRow() {
		TestObjects.set(this.gui, "keyFocusShown", true);
		assertEquals(GAMES, draw()[2]);
	}
}
