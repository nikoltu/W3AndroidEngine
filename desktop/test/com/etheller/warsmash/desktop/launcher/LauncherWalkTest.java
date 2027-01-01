package com.etheller.warsmash.desktop.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.etheller.warsmash.launcher.LauncherKeys;
import com.etheller.warsmash.launcher.LauncherLanguage;
import com.etheller.warsmash.launcher.SkinArt;
import com.etheller.warsmash.testing.CountingDrawing;
import com.etheller.warsmash.testing.TestObjects;

/**
 * A player who presses anything anywhere while files are read, come and go, the window changes and the language and the
 * look are changed: the launcher goes on, always has a way back to its first page and leaves nothing behind. How many
 * steps are walked, and from which seed on, is told by WARSMASH_LAUNCHER_STEPS and WARSMASH_LAUNCHER_SEED.
 */
class LauncherWalkTest {
	private static final int STEPS = Integer.parseInt(System.getenv().getOrDefault("WARSMASH_LAUNCHER_STEPS", "1500"));
	private static final long SEED = Long.parseLong(System.getenv().getOrDefault("WARSMASH_LAUNCHER_SEED", "1"));
	/** What asks the internet, writes beside the program or changes the real window. */
	private static final String[] LEFT_ALONE = { "mapSearch", "mapget", "consentYes", "reportMake", "sessionLogs", "window",
		"updates", "skippedUpdate", "find", "change", "vsync", "frameCap", "logo", "importMap",
		"campImport", "deleteImported", "customFolder", "backup" };
	private static final int[] KEYS = { Input.Keys.ESCAPE, Input.Keys.ESCAPE, Input.Keys.TAB, Input.Keys.TAB, Input.Keys.ENTER,
		Input.Keys.SPACE, Input.Keys.UP, Input.Keys.DOWN, Input.Keys.LEFT, Input.Keys.RIGHT, Input.Keys.PAGE_DOWN,
		Input.Keys.PAGE_UP, Input.Keys.HOME, Input.Keys.END, Input.Keys.BACKSPACE, Input.Keys.C, Input.Keys.L,
		Input.Keys.O, Input.Keys.Q };
	private static final int[][] SIZES = { { 1280, 720 }, { 1920, 1080 }, { 2400, 1080 }, { 800, 600 }, { 1280, 1440 },
		{ 3840, 2160 } };

	@TempDir
	Path folder;
	private LauncherStage stage;
	private LauncherScreen screen;
	private final Set<Integer> textures = new HashSet<>();
	private final Deque<String> done = new ArrayDeque<>();
	private final Set<String> seen = new TreeSet<>();
	private final Set<Object> pressed = new HashSet<>();

	private final class Textures extends CountingDrawing {
		@Override
		public int glGenTexture() {
			final int made = super.glGenTexture();
			LauncherWalkTest.this.textures.add(made);
			return made;
		}

		@Override
		public void glDeleteTexture(final int texture) {
			assertTrue(LauncherWalkTest.this.textures.remove(texture), "deleted twice: " + texture);
		}
	}

	private void open() throws Exception {
		this.stage = new LauncherStage(this.folder, new Textures());
		this.stage.gameData("Human", "Orc", "Undead");
		this.stage.maps(60, "Map");
		for (int i = 0; i < 30; i++) {
			this.stage.save("Walker", "Save " + i);
			this.stage.replay("Replay " + i);
		}
		this.stage.games("Walker", 60, "Map");
		this.stage.player = "Walker";
		this.stage.start(false);
		this.screen = this.stage.screen;
		this.stage.set("reforgedData", true);
		this.stage.set("setupEmblem", new TextureRegion(new Texture(1, 1, Pixmap.Format.RGBA8888)));
	}

	private void note(final String what) {
		this.done.addLast(what);
		if (this.done.size() > 25) {
			this.done.removeFirst();
		}
	}

	private static boolean leftAlone(final Object id) {
		for (final String name : LEFT_ALONE) {
			if (id.toString().contains(name)) {
				return true;
			}
		}
		return false;
	}

	private void step(final Random random) throws Exception {
		final int what = random.nextInt(100);
		if (what < 50) {
			final List<Object> widgets = this.stage.widgets();
			if (widgets.isEmpty()) {
				this.stage.frame();
				return;
			}
			final Object id = widgets.get(random.nextInt(widgets.size()));
			final float[] place = this.stage.places().get(widgets.indexOf(id));
			// A row scrolled out of its list lies over the buttons beside the list.
			final boolean inside = (place[1] > 0) && ((place[1] + place[3]) < this.screen.board.height)
					&& !this.screen.gui.keysUsed();
			if (inside && !leftAlone(id)) {
				note("press " + id);
				this.pressed.add(id);
				this.stage.press(id);
			}
		}
		else if (what < 60) {
			final int key = KEYS[random.nextInt(KEYS.length)];
			final Object on = TestObjects.get(this.screen.gui, "keyFocus");
			if ((on == null) || !leftAlone(on) || (key == Input.Keys.ESCAPE)) {
				note("key " + Input.Keys.toString(key));
				this.stage.key(key);
			}
		}
		else if (what < 66) {
			final int x = random.nextInt(this.stage.window[0]);
			final int y = random.nextInt(this.stage.window[1]);
			note("drag");
			this.screen.touchDown(x, y, 0, Input.Buttons.LEFT);
			this.stage.frame();
			this.screen.touchDragged(x, y + 40, 0);
			this.stage.frame();
			this.screen.touchDragged(x, random.nextInt(this.stage.window[1]), 0);
			this.stage.frame();
			if (random.nextInt(4) > 0) {
				this.screen.touchUp(0, 0, 0, Input.Buttons.LEFT);
			}
		}
		else if (what < 70) {
			this.screen.mouseMoved(random.nextInt(this.stage.window[0]), random.nextInt(this.stage.window[1]));
			this.screen.scrolled(0, random.nextBoolean() ? 1 : -1);
		}
		else if (what < 73) {
			note("right button");
			final int x = random.nextInt(this.stage.window[0]);
			final int y = random.nextInt(this.stage.window[1]);
			this.screen.touchDown(x, y, 0, Input.Buttons.RIGHT);
			this.screen.touchUp(x, y, 0, Input.Buttons.RIGHT);
		}
		else if (what < 76) {
			note("type");
			this.stage.type("abc ../\u0444\u4e00");
		}
		else if (what < 79) {
			final int[] size = SIZES[random.nextInt(SIZES.length)];
			note("window " + size[0] + "x" + size[1]);
			this.stage.size(size[0], size[1]);
		}
		else if (what < 80) {
			this.stage.scale(random.nextBoolean() ? 100 : 150);
		}
		else if (what < 82) {
			final String[] codes = LauncherLanguage.codes();
			final String code = codes[random.nextInt(codes.length)];
			note("language " + code);
			this.stage.language(code);
		}
		else if (what < 84) {
			final String skin = random.nextBoolean() ? SkinArt.CLASSIC_SKIN : SkinArt.REFORGED_SKIN;
			note("skin " + skin);
			TestObjects.call(this.screen, "chooseSkin", new Class<?>[] { String.class }, skin);
		}
		else if (what < 87) {
			note("away");
			this.stage.active(false);
			this.stage.frame();
			this.stage.frame();
			this.stage.active(true);
		}
		else if (what < 90) {
			final String[] places = { "content/Maps/Custom", "Replays", "Save/Walker" };
			final File[] files = this.folder.resolve(places[random.nextInt(places.length)]).toFile().listFiles(File::isFile);
			if ((files != null) && (files.length > 3)) {
				final File file = files[random.nextInt(files.length)];
				note("gone " + file.getName());
				if (random.nextBoolean()) {
					Files.delete(file.toPath());
				}
				else {
					Files.write(file.toPath(), new byte[] { 1, 2, 3 });
				}
			}
		}
		else if (what < 92) {
			putBack();
			this.stage.maps(8, "Map");
			this.stage.save("Walker", "Save " + random.nextInt(30));
			this.stage.replay("Replay " + random.nextInt(30));
		}
		else if (what < 95) {
			final LauncherScreen.Page[] pages = LauncherScreen.Page.values();
			final LauncherScreen.Page page = pages[random.nextInt(pages.length)];
			note("page " + page);
			if (!this.screen.lan.model.inSession() && (this.screen.dialog == LauncherScreen.Dialog.NONE)) {
				this.screen.showPage(page);
			}
		}
		else if (what < 97) {
			this.stage.settle();
		}
		else if (what < 99) {
			// The card or the drive with the game or the player's maps is pulled out, or put in again.
			final Path folder = this.folder.resolve(random.nextBoolean() ? "data" : "content");
			final Path pulled = this.folder.resolve(folder.getFileName() + " pulled");
			note("pull " + folder.getFileName());
			final boolean back = Files.exists(pulled);
			try {
				Files.move(back ? pulled : folder, back ? folder : pulled);
			}
			catch (final AccessDeniedException e) {
				note("still in use"); // Windows keeps a folder in its place while one of its files is open
			}
		}
		this.stage.frame();
		this.stage.started();
		if (random.nextInt(4) == 0) {
			this.stage.settle();
			noWordIsCut();
		}
		this.seen.add(((this.screen.art == null) || !this.screen.art.reforged ? "c " : "r ") + this.screen.page + " " + this.screen.dialog);
	}

	/** The launcher's own words; what the player typed may be longer, and why a file is no map has a tip. */
	private void noWordIsCut() {
		if (this.screen.art == null) {
			return;
		}
		for (final String fault : AllPagesTest.faultsOf(this.stage)) {
			assertFalse(fault.startsWith("cut") && !fault.contains("abc")
					&& !fault.endsWith(com.etheller.warsmash.launcher.LauncherText.get("game_map_problem_unreadable")),
					fault + " in " + LauncherLanguage.current() + " " + this.stage.window[0] + "x" + this.stage.window[1] + " "
							+ this.screen.board.scale);
		}
	}

	private void putBack() throws Exception {
		for (final String name : new String[] { "data", "content" }) {
			final Path pulled = this.folder.resolve(name + " pulled");
			if (Files.exists(pulled)) {
				Files.move(pulled, this.folder.resolve(name));
			}
		}
		if (this.stage.<Boolean> get("dataFailed")) {
			// The first window asked for the folder, which the player chooses again.
			TestObjects.call(this.screen, "openData", new Class<?>[0]);
			com.etheller.warsmash.testing.Waiting.until(() -> this.stage.<Boolean> get("dataReady"));
			this.stage.settle();
		}
	}

	private void home() throws Exception {
		putBack();
		this.stage.settle();
		final List<String> backs = new java.util.ArrayList<>();
		for (int i = 0; (i < 12) && ((this.screen.page != LauncherScreen.Page.HOME)
				|| (this.screen.dialog != LauncherScreen.Dialog.NONE) || this.screen.gui.menuOpen()); i++) {
			if (this.stage.isShown("lanLeave")) {
				this.stage.press("lanLeave");
				this.stage.frame();
				if (this.screen.dialog == LauncherScreen.Dialog.LAN_LEAVE) {
					this.stage.press("question1");
				}
			}
			else {
				final boolean over = this.screen.gui.menuOpen() || (this.screen.dialog != LauncherScreen.Dialog.NONE);
				final LauncherScreen.Page page = this.screen.page;
				final String at = page + " " + this.screen.dialog + " " + this.screen.gui.menuOpen();
				this.stage.key(Input.Keys.ESCAPE);
				this.stage.settle();
				if (over) {
					assertEquals(page, this.screen.page, "back from " + at);
				}
				else {
					backs.add(at);
				}
				assertTrue(backs.size() <= 4, "back again and again " + backs);
			}
			this.stage.settle();
		}
		assertEquals(LauncherScreen.Page.HOME, this.screen.page);
		assertEquals(LauncherScreen.Dialog.NONE, this.screen.dialog);
		assertFalse(this.screen.gui.menuOpen());
	}

	@Test
	void anythingPressedAnywhereLeavesAWayHome() throws Exception {
		open();
		final Random random = new Random(SEED);
		try {
			for (int i = 0; i < STEPS; i++) {
				step(random);
				if ((i % 100) == 99) {
					home();
				}
			}
		}
		catch (final Exception | Error e) {
			throw new AssertionError("after " + this.done + " on " + this.screen.page + " " + this.screen.dialog + ": " + e, e);
		}
		finally {
			this.stage.close();
		}
		if (System.getenv("WARSMASH_LAUNCHER_STEPS") != null) {
			System.out.println("WALKED " + this.seen + " " + this.pressed.size());
		}
	}

	private static Set<String> threads() {
		final Set<String> names = new TreeSet<>();
		for (final Thread thread : Thread.getAllStackTraces().keySet()) {
			if (thread.isAlive()) {
				names.add(thread.getName() + " " + thread.getId());
			}
		}
		return names;
	}

	@Test
	void pagesAndLooksThatComeAndGoLeaveNoTextureAndNoThread() throws Exception {
		final Set<String> before = threads();
		open();
		int textures = 0;
		int threads = 0;
		for (int round = 0; round < 6; round++) {
			for (final String skin : new String[] { SkinArt.REFORGED_SKIN, SkinArt.CLASSIC_SKIN }) {
				TestObjects.call(this.screen, "chooseSkin", new Class<?>[] { String.class }, skin);
				this.stage.frame();
				Thread.sleep(30);
				this.stage.settle();
				for (final LauncherScreen.Page page : LauncherScreen.Page.values()) {
					this.screen.showPage(page);
					this.screen.preferences.edit().putString(LauncherKeys.KEY_MAP, "Maps\\Custom\\m" + round + ".w3x")
							.putString(LauncherKeys.KEY_REPLAY, "Replay " + round).apply();
					this.stage.settle();
				}
				home();
			}
			if (round == 1) {
				textures = this.textures.size();
				threads = threads().size();
			}
		}
		assertTrue(this.textures.size() <= textures, this.textures.size() + " textures after " + textures);
		assertTrue(threads().size() <= threads, threads().toString());
		this.stage.close();
		assertEquals(Set.of(), this.textures);
		final Set<String> after = threads();
		after.removeAll(before);
		// One of each for the whole program, which ends with its launcher.
		after.removeIf(name -> name.startsWith("LauncherDisk ") || name.startsWith("SaveWriter ")
				|| name.startsWith("Off-heap release "));
		for (int i = 0; (i < 50) && !after.isEmpty(); i++) {
			Thread.sleep(50);
			after.retainAll(threads());
		}
		assertEquals(Set.of(), after);
	}
}
