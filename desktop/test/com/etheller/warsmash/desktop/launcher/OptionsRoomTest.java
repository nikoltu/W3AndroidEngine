package com.etheller.warsmash.desktop.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.desktop.KeptPreferences;
import com.etheller.warsmash.input.touch.ControlScheme;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.launcher.CustomKeys;
import com.etheller.warsmash.launcher.DiskWork;
import com.etheller.warsmash.launcher.EngineSettings;
import com.etheller.warsmash.launcher.HotkeyCatalog;
import com.etheller.warsmash.launcher.KeyEditor;
import com.etheller.warsmash.launcher.LauncherBoard;
import com.etheller.warsmash.launcher.LauncherKeys;
import com.etheller.warsmash.launcher.LauncherLanguage;
import com.etheller.warsmash.launcher.LauncherOptions;
import com.etheller.warsmash.launcher.PerformanceProfile;
import com.etheller.warsmash.launcher.Profiles;
import com.etheller.warsmash.testing.CountingDrawing;
import com.etheller.warsmash.testing.LetterWidths;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;

/** Every tab of the launcher's Options, laid out in every language, window and interface scale. */
class OptionsRoomTest {
	private static final int[][] SCREENS = { { 1280, 720 }, { 1600, 720 }, { 1920, 1080 }, { 2340, 1080 }, { 800, 600 }, { 2048, 1536 }, { 5120, 1440 },
		{ 2560, 1600 } };
	/** The scale a window 720 high starts with is the largest of the tablet layout. */
	private static final int[] SCALES = { 100, LauncherBoard.UI_TABLET_MAX, 150 };
	private static final String LIST = "options";

	@TempDir
	Path folder;
	private final Object[] before = { Gdx.app, Gdx.graphics, Gdx.gl, Gdx.gl20, Gdx.gl30 };
	private final String languageBefore = LauncherLanguage.current();
	private final int[] window = new int[2];
	private final List<Written> written = new ArrayList<>();
	private final Map<String, TreeSet<String>> faults = new TreeMap<>();
	private final TreeSet<String> tips = new TreeSet<>();
	private Gui gui;
	private LauncherArt art;
	private LauncherScreen screen;
	private DesktopStore store;
	private String at;
	private int menus;
	/** How much wider the letters are than usual, as those of another system's font can be. */
	private float wider = 1;

	/** A text as it was drawn, in design pixels. */
	private static final class Written {
		private String text;
		private float left, right, top, bottom;
		private float[] clip;
	}

	private static <T> T answering(final Class<T> type, final java.util.function.Function<String, Object> answer) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, (proxy, method, args) -> {
			final Object given = answer.apply(method.getName());
			if (given != null) {
				return given;
			}
			final Class<?> returned = method.getReturnType();
			return returned == boolean.class ? (Object) false : returned == int.class ? (Object) 0
					: returned == float.class ? (Object) 0f : returned == long.class ? (Object) 0L : null;
		}));
	}

	@BeforeEach
	void open() throws Exception {
		GdxNativesLoader.load();
		final CountingDrawing drawing = new CountingDrawing();
		Gdx.gl = drawing;
		Gdx.gl20 = drawing;
		Gdx.gl30 = drawing;
		Gdx.app = answering(Application.class,
				name -> name.equals("getType") ? Application.ApplicationType.Desktop : null);
		Gdx.graphics = answering(Graphics.class,
				name -> name.equals("getWidth") || name.equals("getBackBufferWidth") ? (Object) this.window[0]
						: name.equals("getHeight") || name.equals("getBackBufferHeight") ? (Object) this.window[1] : null);
		this.gui = new Gui();
		this.art = TestObjects.allocate(LauncherArt.class);
		for (final String map : new String[] { "items", "images", "frames", "geometries", "owned", "generators" }) {
			TestObjects.set(this.art, map, new java.util.concurrent.ConcurrentHashMap<>());
		}
		TestObjects.set(this.art, "present", Collections.emptySet());
		TestObjects.set(this.art, "textFont", "language");
		TestObjects.set(this.art, "boldFont", "language");
		TestObjects.set(this.art, "fonts", new HashMap<Integer, BitmapFont>() {
			@Override
			public BitmapFont get(final Object key) {
				return computeIfAbsent((Integer) key & 0xFFF, Letters::new);
			}
		});

		this.store = new DesktopStore(new KeptPreferences(this.folder.resolve("launcher.prefs").toFile()));
		final File saves = this.folder.resolve("Save").toFile();
		this.screen = TestObjects.allocate(LauncherScreen.class);
		set("gui", this.gui);
		set("art", this.art);
		set("preferences", this.store);
		set("engineStore", this.store);
		set("saves", saves);
		set("profiles", new Profiles(this.store, this.store, saves));
		set("ini", new DataTable(StringBundle.EMPTY));
		set("iniFile", this.folder.resolve("warsmash.ini").toFile());
		set("glue", new HashMap<>());
		set("recorded", Collections.emptySet());
		set("reforgedData", true);
		set("forsakenData", true);
		set("dataStatus", "");
		set("dataVersion", "2.0.4.23745");
		set("graphicsCardRead", true);
		set("fastCard", true);
		set("markedMoments", 12);
		set("dataContent", new ArrayList<>());
		set("hotkeyBlock", new float[4]);
		set("profileDisplay", profileDisplay());
		set("keyEditor", new KeyEditor(CustomKeys.read(this.folder.resolve("CustomKeys.txt").toFile(), false),
				this.folder.resolve("CustomKeys.txt").toFile()));
		set("hotkeys", hotkeys());
		set("unlockEntries", new ArrayList<>());
	}

	private Object profileDisplay() throws ReflectiveOperationException {
		final Class<?> type = displayType();
		final java.lang.reflect.Constructor<?> made = type.getDeclaredConstructor(LauncherScreen.class);
		made.setAccessible(true);
		return made.newInstance(this.screen);
	}

	private static Class<?> displayType() throws ClassNotFoundException {
		for (int i = 1;; i++) {
			final Class<?> type = Class.forName(LauncherScreen.class.getName() + "$" + i);
			if (PerformanceProfile.Display.class.isAssignableFrom(type)) {
				return type;
			}
		}
	}

	/** As on Android: the file of the hotkeys cannot be written, here because a file stands where its folder should be. */
	@Test
	void aHotkeyThatCannotBeKeptIsTold() throws Exception {
		set("strings", LauncherScreen.readTexts());
		TestObjects.call(this.screen, "captureKey", new Class<?>[] { int.class }, Input.Keys.K);
		final HotkeyCatalog.Command move = hotkeys().races.get(0).units.get(0).cards.get(0).commands.get(0);
		set("capturing", move.id());
		TestObjects.call(this.screen, "captureKey", new Class<?>[] { int.class }, Input.Keys.K);
		assertEquals(null, TestObjects.get(this.screen, "messageLine"), "it was kept");
		final File blocked = this.folder.resolve("blocked").toFile();
		assertTrue(blocked.createNewFile());
		final File file = new File(blocked, "CustomKeys.txt");
		set("keyEditor", new KeyEditor(CustomKeys.read(file, false), file));
		set("capturing", move.id());
		TestObjects.call(this.screen, "captureKey", new Class<?>[] { int.class }, Input.Keys.L);
		assertEquals("MESSAGE", String.valueOf(TestObjects.<Object> get(this.screen, "dialog")));
		assertTrue(String.valueOf(TestObjects.<Object> get(this.screen, "messageLine")).startsWith("The hotkeys could not be saved."));
	}

	/** One race with one unit, whose card has one button. */
	private static HotkeyCatalog hotkeys() {
		final HotkeyCatalog.Command command = TestObjects.allocate(HotkeyCatalog.Command.class);
		TestObjects.set(command, "section", "CmdMove");
		TestObjects.set(command, "field", "Hotkey");
		TestObjects.set(command, "name", "Move");
		TestObjects.set(command, "dataKey", "M");
		TestObjects.set(command, "tip", "Move");
		TestObjects.set(command, "text", "Moves");
		final HotkeyCatalog.Card card = TestObjects.allocate(HotkeyCatalog.Card.class);
		TestObjects.set(card, "name", "Move");
		TestObjects.set(card, "commands", new ArrayList<>(Arrays.asList(command)));
		final HotkeyCatalog.Unit unit = TestObjects.allocate(HotkeyCatalog.Unit.class);
		TestObjects.set(unit, "id", "units");
		TestObjects.set(unit, "name", "Units");
		TestObjects.set(unit, "cards", new ArrayList<>(Arrays.asList(card)));
		final HotkeyCatalog.Race race = TestObjects.allocate(HotkeyCatalog.Race.class);
		TestObjects.set(race, "units", new ArrayList<>(Arrays.asList(unit)));
		final HotkeyCatalog catalog = TestObjects.allocate(HotkeyCatalog.class);
		TestObjects.set(catalog, "races", new ArrayList<>(Arrays.asList(race)));
		return catalog;
	}

	@AfterEach
	void close() {
		LauncherLanguage.use(this.languageBefore);
		Gdx.app = (Application) this.before[0];
		Gdx.graphics = (Graphics) this.before[1];
		Gdx.gl = (GL20) this.before[2];
		Gdx.gl20 = (GL20) this.before[3];
		Gdx.gl30 = (GL30) this.before[4];
	}

	private void set(final String field, final Object value) {
		TestObjects.set(this.screen, field, value);
	}

	private void data(final boolean allGraphics) {
		set("data", answering(DataSource.class, name -> name.equals("has") ? allGraphics : null));
	}

	/** A font whose letters are as wide as {@link LetterWidths} tells and which keeps what is written with it. */
	private final class Letters extends BitmapFont {
		private Letters(final int pixels) {
			super(data(pixels, OptionsRoomTest.this.wider), Array.with(new TextureRegion()), true);
			setUseIntegerPositions(false);
		}

		private GlyphLayout keep(final CharSequence text, final float x, final float y, final float width, final int align,
				final boolean wrap, final boolean cut) {
			// The shadow under each text is drawn before it.
			if ((getColor().r == 0) && (getColor().g == 0) && (getColor().b == 0)) {
				return null;
			}
			final Gui gui = OptionsRoomTest.this.gui;
			final GlyphLayout layout = new GlyphLayout(this, text, 0, text.length(), getColor(), width, align, wrap, null);
			final Written one = new Written();
			one.text = text.toString();
			final float wide = Math.min(layout.width, cut ? width : Float.MAX_VALUE);
			one.left = align == Align.center ? x + ((width - wide) / 2) : align == Align.right ? (x + width) - wide : x;
			one.right = one.left + wide;
			one.top = y;
			one.bottom = y + layout.height;
			one.clip = clip(gui);
			if (cut) {
				fault("cut", one.text);
			}
			OptionsRoomTest.this.written.add(one);
			return null;
		}

		@Override
		public GlyphLayout draw(final Batch batch, final CharSequence text, final float x, final float y) {
			return keep(text, x, y, 0, Align.left, false, false);
		}

		@Override
		public GlyphLayout draw(final Batch batch, final CharSequence text, final float x, final float y, final float width,
				final int align, final boolean wrap) {
			return keep(text, x, y, width, align, wrap, false);
		}

		@Override
		public GlyphLayout draw(final Batch batch, final CharSequence text, final float x, final float y, final int start,
				final int end, final float width, final int align, final boolean wrap, final String ellipsis) {
			return keep(text, x, y, width, align, wrap, true);
		}
	}

	static BitmapFont.BitmapFontData data(final int pixels) {
		return data(pixels, 1);
	}

	static BitmapFont.BitmapFontData data(final int pixels, final float wider) {
		final BitmapFont.BitmapFontData data = new BitmapFont.BitmapFontData() {
			private final Map<Character, BitmapFont.Glyph> known = new HashMap<>();

			@Override
			public BitmapFont.Glyph getGlyph(final char ch) {
				return this.known.computeIfAbsent(ch, sign -> {
					final BitmapFont.Glyph glyph = new BitmapFont.Glyph();
					glyph.id = sign;
					glyph.xadvance = Math.round(LetterWidths.of(sign) * pixels * wider);
					glyph.width = sign == ' ' ? 0 : glyph.xadvance;
					glyph.height = pixels;
					return glyph;
				});
			}
		};
		data.flipped = true;
		data.lineHeight = pixels * 1.2f;
		data.capHeight = pixels * 0.7f;
		data.ascent = -pixels * 0.2f;
		data.down = data.lineHeight;
		return data;
	}

	/** The left, top, right and bottom of what may be drawn on now, null for the whole window. */
	private static float[] clip(final Gui gui) {
		final float[] clip = (float[]) ((java.util.Deque<?>) TestObjects.get(gui, "clips")).peek();
		return clip == null ? null : new float[] { clip[0], clip[1], clip[0] + clip[2], clip[1] + clip[3] };
	}

	private void fault(final String kind, final String what) {
		this.faults.computeIfAbsent(kind + ": " + what, key -> new TreeSet<>()).add(this.at);
	}

	private void draw() {
		this.written.clear();
		this.gui.begin(this.art, this.screen.board, this.window[0], this.window[1]);
		page();
		this.gui.end();
	}

	private void page() {
		try {
			final Method page = LauncherScreen.class.getDeclaredMethod("optionsPage");
			page.setAccessible(true);
			page.invoke(this.screen);
		}
		catch (final InvocationTargetException e) {
			throw new AssertionError(this.at, e.getCause());
		}
		catch (final ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	@SuppressWarnings("unchecked")
	private void scrollTo(final float offset) {
		final Map<Object, Float> scrolls = (Map<Object, Float>) TestObjects.get(this.gui, "scrolls");
		for (int i = 0; i < LauncherOptions.Tab.values().length; i++) {
			scrolls.put(LIST + i, offset);
		}
	}

	private void look() {
		scrollTo(0);
		draw();
		final LauncherBoard b = this.screen.board;
		for (int i = 0; i < this.written.size(); i++) {
			final Written one = this.written.get(i);
			final float left = one.clip == null ? 0 : one.clip[0];
			final float right = one.clip == null ? b.width : one.clip[2];
			if ((one.left < (left - 1)) || (one.right > (right + 1))) {
				fault("outside the page", one.text);
			}
			for (final Written other : this.written.subList(i + 1, this.written.size())) {
				if ((Math.min(one.right, other.right) > (Math.max(one.left, other.left) + 1))
						&& (Math.min(one.bottom, other.bottom) > (Math.max(one.top, other.top) + 1))) {
					fault("over each other", one.text + " / " + other.text);
				}
			}
		}
		lookAtMenus(0);
		scrollTo(Float.MAX_VALUE);
		draw();
		for (final Written one : this.written) {
			if ((one.clip != null) && (one.bottom > (one.clip[3] + 1))) {
				fault("not reached by scrolling", one.text);
			}
		}
		lookAtMenus(Float.MAX_VALUE);
	}

	/** Opens every drop-down menu in view with the mouse and looks at its list. */
	private void lookAtMenus(final float offset) {
		final LauncherBoard b = this.screen.board;
		final List<Object> ids = new ArrayList<>((List<?>) TestObjects.get(this.gui, "focusIds"));
		final List<Object> places = new ArrayList<>((List<?>) TestObjects.get(this.gui, "focusPlaces"));
		for (int i = 0; i < ids.size(); i++) {
			if (!ids.get(i).toString().startsWith("drop")) {
				continue;
			}
			final float[] place = (float[]) places.get(i);
			this.gui.mouseX = place[0] + (place[2] / 2);
			this.gui.mouseY = place[1] + (place[3] / 2);
			this.gui.justPressed = true;
			this.gui.mouseDown = true;
			scrollTo(offset);
			draw();
			this.gui.mouseDown = false;
			this.gui.justReleased = true;
			draw();
			if (!this.gui.menuOpen()) {
				continue;
			}
			this.menus++;
			for (final Written one : this.written) {
				if ((one.clip == null) && ((one.left < 0) || (one.right > b.width) || (one.top < 0)
						|| (one.bottom > b.height))) {
					fault("menu outside the window", one.text);
				}
			}
			this.gui.closeMenu();
			this.gui.topLayer = 0;
		}
		this.gui.mouseX = -1;
		this.gui.mouseY = -1;
	}

	/** Passes the mouse over a window high enough for the whole page and keeps the tool tips that come up. */
	private void readTips() {
		final LauncherBoard shown = this.screen.board;
		final int height = this.window[1];
		this.window[1] = 9000;
		this.screen.board = LauncherBoard.window(this.window[0], this.window[1], 100);
		scrollTo(0);
		draw();
		final List<Written> places = new ArrayList<>(this.written);
		for (final Written place : places) {
			this.gui.mouseX = (place.left + place.right) / 2;
			this.gui.mouseY = (place.top + place.bottom) / 2;
			draw();
			final String tip = (String) TestObjects.get(this.gui, "tooltip");
			if (tip != null) {
				this.tips.add(tip);
			}
		}
		this.gui.mouseX = -1;
		this.gui.mouseY = -1;
		this.window[1] = height;
		this.screen.board = shown;
	}

	/** The box of a tool tip with the mouse at the corners and in the middle of the window. */
	private void lookAtTips() {
		final LauncherBoard b = this.screen.board;
		for (final String tip : this.tips) {
			for (final float x : new float[] { 0, b.width / 2, b.width }) {
				for (final float y : new float[] { 0, b.height / 2, b.height }) {
					this.written.clear();
					this.gui.begin(this.art, b, this.window[0], this.window[1]);
					this.gui.mouseX = x;
					this.gui.mouseY = y;
					TestObjects.call(this.gui, "drawTooltip", new Class<?>[] { String.class }, tip);
					this.gui.mouseX = -1;
					this.gui.mouseY = -1;
					this.gui.end();
					for (final Written line : this.written) {
						if ((line.left < 0) || (line.right > b.width) || (line.top < 0) || (line.bottom > b.height)) {
							fault("tool tip outside the window", line.text);
						}
					}
				}
			}
		}
	}

	private void everywhere(final LauncherOptions.Tab tab, final String what) {
		set("optionsTab", tab.ordinal());
		for (final String language : LauncherLanguage.codes()) {
			LauncherLanguage.use(language);
			set("strings", LauncherScreen.readTexts());
			this.at = language + " " + what;
			this.window[0] = 1920;
			this.window[1] = 1080;
			this.tips.clear();
			readTips();
			for (final int[] size : SCREENS) {
				for (final int scale : SCALES) {
					this.at = language + " " + what + " " + size[0] + "x" + size[1] + " " + scale + "%";
					this.window[0] = size[0];
					this.window[1] = size[1];
					this.store.edit().putInt(LauncherScreen.KEY_UI_SCALE, scale).apply();
					this.screen.board = LauncherBoard.window(size[0], size[1], scale);
					look();
					lookAtTips();
				}
			}
		}
	}

	private void assertNoFaults() {
		final StringBuilder told = new StringBuilder();
		for (final Map.Entry<String, TreeSet<String>> fault : this.faults.entrySet()) {
			told.append('\n').append(fault.getKey()).append("  ").append(fault.getValue().size()).append("x ")
					.append(fault.getValue().first());
		}
		assertEquals("", told.toString());
	}

	private EngineSettings engine() {
		return new EngineSettings(this.folder.resolve("Save").toFile(), ((Profiles) TestObjects.get(this.screen,
				"profiles")).current(), this.folder.resolve("warsmash.ini").toFile());
	}

	private void playWithTouch(final TouchLayout layout) {
		final EngineSettings engine = engine();
		engine.setExperimentalControls(true);
		engine.setControlScheme(ControlScheme.TOUCH);
		engine.setTouchLayout(layout);
	}

	/** A disk that takes its time, or a card, is not asked while the page stands. */
	@Test
	void theFilesAreAskedOnceForAPage() throws Exception {
		final List<Runnable> answers = Collections.synchronizedList(new ArrayList<>());
		final DiskWork disk = new DiskWork(answers::add);
		set("disk", disk);
		final int[] asked = { 0 };
		set("data", answering(DataSource.class, name -> {
			asked[0] += name.equals("has") ? 1 : 0;
			return name.equals("has") ? Boolean.TRUE : null;
		}));
		this.window[0] = 1920;
		this.window[1] = 1080;
		this.screen.board = LauncherBoard.window(1920, 1080, 100);
		LauncherLanguage.use(LauncherLanguage.ENGLISH);
		set("strings", LauncherScreen.readTexts());
		for (final LauncherOptions.Tab tab : LauncherOptions.Tab.values()) {
			this.at = tab.toString();
			set("optionsTab", tab.ordinal());
			engine().setNumber("FrameCap", 30);
			TestObjects.call(this.screen, "readList", new Class<?>[] { LauncherScreen.Page.class }, LauncherScreen.Page.OPTIONS);
			draw();
			asked[0] = 0;
			final Object settings = TestObjects.get(this.screen, "settings");
			assertEquals(30, ((EngineSettings) settings).number("FrameCap", 0));
			for (int i = 0; i < 5; i++) {
				draw();
			}
			assertEquals(0, asked[0], this.at);
			assertSame(settings, TestObjects.get(this.screen, "settings"), this.at);
			// The page opened again shows what is in the files then.
			engine().setNumber("FrameCap", 60);
			TestObjects.call(this.screen, "readList", new Class<?>[] { LauncherScreen.Page.class }, LauncherScreen.Page.OPTIONS);
			draw();
			final Object shown = TestObjects.get(this.screen, "settings");
			assertEquals(60, ((EngineSettings) shown).number("FrameCap", 0), this.at);
			// What was read beside the window comes too late for a page that needed it at once.
			disk.finish();
			new ArrayList<>(answers).forEach(Runnable::run);
			answers.clear();
			assertSame(shown, TestObjects.get(this.screen, "settings"), this.at);
			// A page that did not need it yet finds it read.
			TestObjects.call(this.screen, "readList", new Class<?>[] { LauncherScreen.Page.class }, LauncherScreen.Page.OPTIONS);
			assertNull(TestObjects.get(this.screen, "settings"));
			disk.finish();
			new ArrayList<>(answers).forEach(Runnable::run);
			answers.clear();
			assertEquals(60, ((EngineSettings) TestObjects.get(this.screen, "settings")).number("FrameCap", 0), this.at);
		}
	}

	@Test
	void theGeneralTab() {
		data(true);
		this.store.edit().putString(LauncherKeys.KEY_UPDATE_SKIPPED, "0.24.0-beta.12").apply();
		everywhere(LauncherOptions.Tab.GENERAL, "general");
		set("reforgedData", false);
		everywhere(LauncherOptions.Tab.GENERAL, "general, classic data");
		assertNoFaults();
	}

	@Test
	void theGameplayTab() {
		data(true);
		everywhere(LauncherOptions.Tab.GAMEPLAY, "gameplay");
		assertTrue(this.menus > 0);
		assertNoFaults();
	}

	@Test
	void theGraphicsTab() {
		this.store.edit().putInt(LauncherKeys.KEY_RENDER_SCALE, 50).apply();
		for (final boolean all : new boolean[] { true, false }) {
			data(all);
			everywhere(LauncherOptions.Tab.GRAPHICS, all ? "graphics" : "graphics, classic data");
		}
		assertNoFaults();
	}

	@Test
	void theSoundTab() {
		data(true);
		everywhere(LauncherOptions.Tab.SOUNDS, "sounds");
		assertNoFaults();
	}

	@Test
	void theControlsTab() {
		data(true);
		everywhere(LauncherOptions.Tab.CONTROLS, "controls, mouse");
		for (final TouchLayout layout : TouchLayout.selectable(true)) {
			playWithTouch(layout);
			everywhere(LauncherOptions.Tab.CONTROLS, "controls, " + layout);
		}
		assertNoFaults();
	}

	@Test
	void theAccessibilityTab() {
		data(true);
		playWithTouch(TouchLayout.HERO_ARENA);
		everywhere(LauncherOptions.Tab.ACCESSIBILITY, "accessibility");
		assertNoFaults();
	}

	@Test
	void theDebuggingTab() {
		for (final boolean all : new boolean[] { true, false }) {
			data(all);
			everywhere(LauncherOptions.Tab.DEV, all ? "debugging" : "debugging, classic data");
		}
		assertNoFaults();
	}

	/** The facts of the Debugging tab end in the build and the game's version, which no language's words may crowd out. */
	@Test
	void theDebuggingTabHasRoomForAWiderFont() {
		this.wider = 1.08f;
		data(true);
		everywhere(LauncherOptions.Tab.DEV, "debugging, wide letters");
		assertNoFaults();
	}
}
