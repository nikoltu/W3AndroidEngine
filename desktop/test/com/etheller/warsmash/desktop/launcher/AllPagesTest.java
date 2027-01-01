package com.etheller.warsmash.desktop.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Input;
import com.etheller.warsmash.launcher.GameImport;
import com.etheller.warsmash.launcher.GameImportRunner;
import com.etheller.warsmash.launcher.GameSetup;
import com.etheller.warsmash.launcher.LauncherKeys;
import com.etheller.warsmash.launcher.LauncherLanguage;
import com.etheller.warsmash.launcher.ProblemReport;
import com.etheller.warsmash.launcher.UpdateCheck;
import com.etheller.warsmash.testing.TestObjects;

/**
 * Every page and dialog of the launcher on every kind of screen with the longest names: nothing is cut off, covered or
 * too small to be pressed. All sizes and languages with WARSMASH_ALL_PAGES=1 in the environment.
 */
class AllPagesTest {
	private static final boolean ALL = "1".equals(System.getenv("WARSMASH_ALL_PAGES"));
	private static final int[][] SCREENS = { { 1280, 720 }, { 1920, 1080 }, { 5120, 1440 }, { 800, 600 }, { 2048, 1536 },
		{ 2160, 1440 }, { 2560, 1600 }, { 2400, 1080 }, { 2520, 1080 }, { 960, 1080 }, { 1280, 1440 }, { 3840, 2160 },
		{ 1366, 768 } };
	private static final int SAMPLE = 3;
	private static final String PLAYER = "WWWWWWWWWWWWWWW";
	private static final String[] LANGUAGES = { "enUS", "deDE", "esES", "ruRU" };

	@TempDir
	Path folder;
	private final Map<String, TreeSet<String>> faults = new TreeMap<>();
	private final Map<String, Runnable> views = new LinkedHashMap<>();
	private LauncherStage stage;
	private String at;
	/** Goes through the pages by the keyboard instead of looking at them in every language. */
	private boolean keys;

	private void fault(final String kind, final String what) {
		this.faults.computeIfAbsent(kind + ": " + what, key -> new TreeSet<>()).add(this.at);
	}

	/** Whether a text is, or has in it, a name somebody gave, which may be cut. */
	private static boolean isGiven(final String text) {
		return text.contains("WWW") || text.contains("MMM");
	}

	/** The list of everything the game data lacks is told whole by its tip. */
	private static boolean hasTip(final String text) {
		return text.startsWith("\u2717");
	}

	private void open(final String view) {
		if (view.startsWith("dialog") && (this.stage.screen.dialog == LauncherScreen.Dialog.NONE)) {
			fault("not open", view);
		}
	}

	/** Looks at what another test's launcher shows now; answers the faults by what they are. */
	static Set<String> faultsOf(final LauncherStage stage) {
		final AllPagesTest looker = new AllPagesTest();
		looker.stage = stage;
		looker.at = "";
		looker.look();
		return looker.faults.keySet();
	}

	private void look() {
		final float width = this.stage.screen.board.width;
		final float height = this.stage.screen.board.height;
		final List<LauncherStage.Written> written = this.stage.written;
		for (int i = 0; i < written.size(); i++) {
			final LauncherStage.Written one = written.get(i);
			// Letters are never drawn smaller than six pixels, which a window of 800 to 600 reaches.
			if (one.cut && (one.pixels > 6) && !isGiven(one.text) && !hasTip(one.text)) {
				fault("cut", one.text);
			}
			final float left = one.clip == null ? 0 : one.clip[0];
			final float right = one.clip == null ? width : one.clip[2];
			// A long text that is being typed moves behind the edges of its field.
			final boolean typed = isGiven(one.text) && ((Float) TestObjects.get(this.stage.screen.gui, "fieldShift") > 0);
			if (!typed && ((one.left < (left - 1)) || (one.right > (right + 1)))) {
				fault("over the side", one.text);
			}
			if ((one.clip == null) && ((one.top < 0) || (one.bottom > height))) {
				fault("above or below the window", one.text);
			}
			for (final LauncherStage.Written other : written.subList(i + 1, written.size())) {
				if ((other.layer == one.layer) && (overlap(one, other) > 1)) {
					fault("over each other", one.text + " / " + other.text);
				}
			}
		}
		final List<Object> ids = this.stage.widgets();
		final List<float[]> places = this.stage.places();
		for (int i = 0; i < ids.size(); i++) {
			final float[] place = places.get(i);
			if ((place[0] < -1) || ((place[0] + place[2]) > (width + 1))) {
				fault("widget over the side", ids.get(i).toString());
			}
			if ((place[2] < 40) || (place[3] < 33)) {
				fault("widget too small", ids.get(i) + " " + Math.round(place[2]) + "x" + Math.round(place[3]));
			}
		}
	}

	/** By the Tab key alone: everything is reached, and the ring around it is whole on the screen. */
	private void tab() {
		final LauncherScreen screen = this.stage.screen;
		if (this.stage.widgets().isEmpty()) {
			// a window that only waits
			return;
		}
		this.stage.key(Input.Keys.TAB);
		final Set<Object> reached = new HashSet<>();
		Object on = TestObjects.get(screen.gui, "keyFocus");
		final Object first = on;
		for (int i = 0; i < 400; i++) {
			// One frame has the list scroll to its row, the next shows it there.
			this.stage.frame();
			this.stage.frame();
			reached.add(on);
			final float[] ring = (float[]) TestObjects.get(screen.gui, "focusRing");
			if (ring == null) {
				fault("no ring", String.valueOf(on));
			}
			else if ((ring[0] < -1) || (ring[1] < -1) || ((ring[0] + ring[2]) > (screen.board.width + 1))
					|| ((ring[1] + ring[3]) > (screen.board.height + 1))) {
				fault("ring off the screen", String.valueOf(on));
			}
			this.stage.key(Input.Keys.TAB);
			on = TestObjects.get(screen.gui, "keyFocus");
			if (Objects.equals(on, first)) {
				break;
			}
		}
		for (final Object widget : this.stage.widgets()) {
			if (!reached.contains(widget)) {
				fault("not reached by Tab", widget.toString());
			}
		}
	}

	private static float overlap(final LauncherStage.Written one, final LauncherStage.Written other) {
		final float[] a = seen(one);
		final float[] b = seen(other);
		return Math.min(Math.min(a[2], b[2]) - Math.max(a[0], b[0]), Math.min(a[3], b[3]) - Math.max(a[1], b[1]));
	}

	private static float[] seen(final LauncherStage.Written one) {
		final float[] c = one.clip;
		return c == null ? new float[] { one.left, one.top, one.right, one.bottom }
				: new float[] { Math.max(one.left, c[0]), Math.max(one.top, c[1]), Math.min(one.right, c[2]),
					Math.min(one.bottom, c[3]) };
	}

	private void page(final String name, final LauncherScreen.Page page, final Runnable more) {
		this.views.put(name, () -> {
			this.stage.screen.dialog = LauncherScreen.Dialog.NONE;
			this.stage.screen.profilePages.closeModal();
			this.stage.screen.showPage(page);
			more.run();
		});
	}

	private void dialog(final LauncherScreen.Page page, final LauncherScreen.Dialog dialog, final Runnable more) {
		page("dialog " + dialog, page, () -> {
			more.run();
			this.stage.screen.dialog = dialog;
		});
	}

	private void dialog(final String kind, final LauncherScreen.Page page, final LauncherScreen.Dialog dialog,
			final Runnable more) {
		page("dialog " + dialog + " " + kind, page, () -> {
			more.run();
			this.stage.screen.dialog = dialog;
		});
	}

	private void everywhere() throws Exception {
		if (this.keys) {
			byKeys();
			return;
		}
		final String[] languages = ALL ? LauncherLanguage.codes() : LANGUAGES;
		for (final Map.Entry<String, Runnable> view : this.views.entrySet()) {
			view.getValue().run();
			this.stage.settle();
			if (view.getKey().startsWith("dialog") || view.getKey().endsWith("card")) {
				view.getValue().run();
			}
			for (final String language : languages) {
				this.stage.language(language);
				for (int i = 0; i < (ALL ? SCREENS.length : SAMPLE); i++) {
					for (final int scale : new int[] { 100, 150 }) {
						this.at = view.getKey() + " " + language + " " + SCREENS[i][0] + "x" + SCREENS[i][1] + " " + scale;
						this.stage.window[0] = SCREENS[i][0];
						this.stage.window[1] = SCREENS[i][1];
						this.stage.scale(scale);
						this.stage.frame();
						open(view.getKey());
						look();
					}
				}
			}
		}
	}

	private void byKeys() throws Exception {
		for (final Map.Entry<String, Runnable> view : this.views.entrySet()) {
			for (final int[] screen : new int[][] { { 1280, 720, 100 }, { 800, 600, 150 }, { 960, 1080, 150 } }) {
				this.at = view.getKey() + " " + screen[0] + "x" + screen[1] + " " + screen[2];
				this.stage.window[0] = screen[0];
				this.stage.window[1] = screen[1];
				this.stage.scale(screen[2]);
				view.getValue().run();
				this.stage.settle();
				if (view.getKey().startsWith("dialog") || view.getKey().endsWith("card")) {
					view.getValue().run();
				}
				this.stage.frame();
				open(view.getKey());
				tab();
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

	private void full(final boolean reforged) throws Exception {
		this.stage = new LauncherStage(this.folder);
		this.stage.gameData(LauncherStage.LONG_NAME, "Orc", "Undead");
		this.stage.maps(6, LauncherStage.LONG_NAME);
		for (int i = 0; i < 4; i++) {
			this.stage.save(PLAYER, "Long " + LauncherStage.LONG_NAME + i);
			this.stage.replay("Replay " + LauncherStage.LONG_NAME + i);
		}
		this.stage.campaign("Campaigns/" + LauncherStage.LONG_NAME + ".w3n", LauncherStage.LONG_NAME, "One.w3x", "", "Two.w3x");
		this.stage.campaign("Campaigns/None.w3n", "No missions");
		this.stage.write("content/Campaigns/Torn.w3n", "torn");
		this.stage.games(PLAYER, 30, LauncherStage.LONG_NAME);
		this.stage.player = PLAYER;
		this.stage.start(reforged);
		this.stage.screen.preferences.edit().putString(LauncherKeys.KEY_MAP_FOLDER, "Maps\\Custom").apply();
		this.stage.settle();
	}

	private void allPages(final boolean reforged) throws Exception {
		full(reforged);
		try {
			final LauncherScreen s = this.stage.screen;
			for (int tab = 0; tab < 7; tab++) {
				final int shown = tab;
				page("options " + tab, LauncherScreen.Page.OPTIONS, () -> this.stage.set("optionsTab", shown));
			}
			for (final LauncherScreen.Page page : LauncherScreen.Page.values()) {
				if ((page != LauncherScreen.Page.OPTIONS) && (page != LauncherScreen.Page.PROFILE)) {
					page(page.toString(), page, () -> {
					});
				}
			}
			for (int tab = 0; tab < 5; tab++) {
				final int shown = tab;
				page("profile " + tab, LauncherScreen.Page.PROFILE, () -> s.profilePages.open(shown));
			}
			page("profiles", LauncherScreen.Page.PROFILE, s.profilePages::openList);
			everywhere();
		}
		finally {
			this.stage.close();
		}
		assertNoFaults();
	}

	private static com.badlogic.gdx.graphics.g2d.TextureRegion noPicture() {
		final com.badlogic.gdx.graphics.g2d.TextureRegion picture = new com.badlogic.gdx.graphics.g2d.TextureRegion();
		picture.setTexture(com.etheller.warsmash.testing.NoTexture.make());
		return picture;
	}

	private static UpdateCheck.Release release(final boolean unknown) {
		final UpdateCheck.Release release = TestObjects.allocate(UpdateCheck.Release.class);
		TestObjects.set(release, "tag", "v2027.12.31");
		TestObjects.set(release, "pageUrl", "https://example.invalid/releases/latest");
		TestObjects.set(release, "unknown", unknown);
		return release;
	}

	private ProblemReport.Result report() {
		final ProblemReport.Result made = TestObjects.allocate(ProblemReport.Result.class);
		TestObjects.set(made, "file", this.folder.resolve("Reports/report-2027-12-31-23-59-59.zip").toFile());
		TestObjects.set(made, "size", 123456789L);
		TestObjects.set(made, "leftOutShown", java.util.Arrays.asList(LauncherStage.LONG_NAME, LauncherStage.LONG_NAME));
		TestObjects.set(made, "issueText", "");
		return made;
	}

	private static <T> T idle(final Class<T> backend) {
		return backend.cast(java.lang.reflect.Proxy.newProxyInstance(AllPagesTest.class.getClassLoader(),
				new Class<?>[] { backend }, (proxy, method, arguments) -> method.getReturnType() == double.class ? (Object) 0.46 : null));
	}

	/** Every window a build of the game data shows. */
	private void imports() {
		final long gb = 1L << 30;
		final GameImport.Plan plan = new GameImport.Plan("mpq", "1.27.1.7085", "ptBR", "roc+tft", 12345, 3 * gb, 0, 0, 3 * gb);
		final Map<String, java.util.function.Consumer<GameImport>> flows = new LinkedHashMap<>();
		flows.put("planning", flow -> {
		});
		flows.put("stopped", flow -> flow.planned(
				new GameImport.Plan("mpq", "1.27.1.7085", "ptBR", "roc+tft", 12345, 3 * gb, 6789, gb, 2 * gb), 9 * gb, 4 * gb, 2));
		flows.put("no space", flow -> flow.planned(plan, gb, 4 * gb, 2));
		flows.put("no memory", flow -> flow.planned(plan, 9 * gb, 1 << 20, 0));
		flows.put("running", flow -> {
			flow.planned(plan, 9 * gb, 4 * gb, 2);
			flow.start();
			flow.progressed(new GameImport.Progress(GameImport.Progress.COPY, 0.46, 6789, gb, ""));
		});
		flows.put("paused", flow -> {
			flows.get("running").accept(flow);
			flow.device(45, false, 80);
		});
		flows.put("committing", flow -> {
			flows.get("running").accept(flow);
			flow.written();
		});
		flows.put("done", flow -> {
			flows.get("committing").accept(flow);
			flow.committed();
		});
		for (final GameImport.Failure failure : GameImport.Failure.values()) {
			if (failure != GameImport.Failure.NONE) {
				flows.put("failed " + failure, flow -> {
					flows.get("running").accept(flow);
					flow.fail(failure, "War3xLocal.mpq");
				});
			}
		}
		final GameImport.Backend none = idle(GameImport.Backend.class);
		for (final Map.Entry<String, java.util.function.Consumer<GameImport>> one : flows.entrySet()) {
			dialog(one.getKey(), LauncherScreen.Page.HOME, LauncherScreen.Dialog.GAME_IMPORT, () -> {
				final GameImport flow = new GameImport(true);
				flow.planning(new java.io.File(this.folder.toFile(), LauncherStage.LONG_NAME));
				one.getValue().accept(flow);
				this.stage.set("gameImport", new GameImportRunner(flow, none, this.folder.resolve("made").toFile(), null, null));
			});
		}
	}

	/** Every window about a folder of game data that was found or chosen. */
	private void setups() {
		final java.io.File place = new java.io.File(this.folder.toFile(), LauncherStage.LONG_NAME);
		final List<GameSetup.Problem> problems = new ArrayList<>();
		for (final GameSetup.Issue issue : GameSetup.Issue.values()) {
			problems.add(new GameSetup.Problem(issue, true, 12, LauncherStage.LONG_NAME));
		}
		for (final GameSetup.Phase phase : GameSetup.Phase.values()) {
			if ((phase == GameSetup.Phase.IDLE) || (phase == GameSetup.Phase.READY)) {
				continue;
			}
			for (final GameImport.Failure failure : GameImport.Failure.values()) {
				if ((phase == GameSetup.Phase.FAILED) != (failure != GameImport.Failure.NONE)) {
					continue;
				}
				for (final GameSetup.Problem problem : phase == GameSetup.Phase.BLOCKED ? problems : problems.subList(0, 1)) {
					dialog(phase + " " + failure + " " + problem.issue, LauncherScreen.Page.HOME, LauncherScreen.Dialog.GAME_SETUP,
							() -> {
								this.stage.set("gameImport", null);
								final GameSetup setup = new GameSetup(idle(GameSetup.Backend.class));
								TestObjects.set(setup, "phase", phase);
								TestObjects.set(setup, "failure", failure);
								TestObjects.set(setup, "problems", java.util.Collections.singletonList(problem));
								TestObjects.set(setup, "found", new GameSetup.Found("mpq", "1.27.1.7085", "roc+tft", "ptBR",
										java.util.Collections.emptyList(), 1L << 31, 1L << 31, problems, place));
								this.stage.set("gameSetup", setup);
								this.stage.set("setupChosen", place);
							});
				}
			}
		}
	}

	private void allDialogs(final boolean reforged) throws Exception {
		full(reforged);
		try {
			final LauncherScreen s = this.stage.screen;
			for (final LauncherScreen.Page page : new LauncherScreen.Page[] { LauncherScreen.Page.LOAD,
				LauncherScreen.Page.REPLAY, LauncherScreen.Page.CUSTOM }) {
				s.showPage(page);
				this.stage.settle();
			}
			s.openProfile(0);
			this.stage.settle();
			this.stage.press("sumPortrait");
			this.stage.set("messageTitle", "Warsmash");
			this.stage.set("messageLine", LauncherStage.LONG_NAME + "\n" + LauncherStage.LONG_NAME);
			this.stage.set("renamingReplay", this.stage.<List<?>>get("replayList").get(0));
			this.stage.set("triedReplay", this.stage.<List<?>>get("replayList").get(0));
			this.stage.set("deletedMap", this.stage.<List<?>>get("maps").get(0));
			this.stage.set("askedBackupMade", new java.util.Date());
			this.stage.set("reportMade", report());
			this.stage.set("setupEmblem", noPicture());
			this.stage.set("deletedCampaign", ((com.etheller.warsmash.launcher.GameCatalog.Campaigns) this.stage
					.get("campaigns")).custom.get(0));
			this.stage.set("importReplaceQuestion", LauncherStage.LONG_NAME);
			this.stage.set("profileShown", PLAYER);
			this.stage.<StringBuilder>get("renameField").append(LauncherStage.LONG_NAME);
			TestObjects.set(s.lan, "kickedName", PLAYER);
			TestObjects.set(s.lan, "noticeTitle", PLAYER);
			TestObjects.set(s.lan, "noticeLine", LauncherStage.LONG_NAME);
			for (final LauncherScreen.Dialog dialog : LauncherScreen.Dialog.values()) {
				switch (dialog) {
				case NONE:
				case LAN_MAP:
					break;
				case GAME_IMPORT:
					imports();
					break;
				case GAME_SETUP:
					setups();
					break;
				case UPDATE:
					dialog("new", LauncherScreen.Page.HOME, dialog, () -> this.stage.set("updateRelease", release(false)));
					dialog("unknown", LauncherScreen.Page.HOME, dialog, () -> this.stage.set("updateRelease", release(true)));
					break;
				case PORTRAIT:
				case RENAME:
				case DELETE_PROFILE:
					dialog(LauncherScreen.Page.PROFILE, dialog, () -> {
					});
					break;
				case DELETE_SAVE:
					dialog(LauncherScreen.Page.LOAD, dialog, () -> {
					});
					break;
				default:
					dialog(LauncherScreen.Page.REPLAY, dialog, () -> {
					});
				}
			}
			everywhere();
		}
		finally {
			this.stage.close();
		}
		assertNoFaults();
	}

	private void lobby() throws Exception {
		final LauncherScreen s = this.stage.screen;
		s.preferences.edit().putString(LauncherKeys.KEY_MAP, this.stage.<List<com.etheller.warsmash.launcher.GameCatalog.MapEntry>>get("maps").get(0).path).apply();
		this.stage.settle();
		this.stage.press("lanCreate");
		// The create page stays until the host's own player has come in over the network, which can take a while.
		final long end = System.nanoTime() + 60_000_000_000L;
		do {
			this.stage.settle();
		}
		while (((s.lan.model.mode() != com.etheller.warsmash.launcher.lan.LanLauncherModel.Mode.LOBBY)
				|| (s.lan.model.lobby() == null)) && (System.nanoTime() < end));
		assertEquals(com.etheller.warsmash.launcher.lan.LanLauncherModel.Mode.LOBBY, s.lan.model.mode());
	}

	private void allLobbies(final boolean reforged) throws Exception {
		full(reforged);
		try {
			final LauncherScreen s = this.stage.screen;
			page("lan host", LauncherScreen.Page.LAN, s.lan.model::showCreate);
			everywhere();
			this.views.clear();
			s.showPage(LauncherScreen.Page.LAN);
			s.lan.model.showCreate();
			this.stage.settle();
			lobby();
			page("lobby", LauncherScreen.Page.LAN, () -> {
			});
			dialog(LauncherScreen.Page.LAN, LauncherScreen.Dialog.LAN_MAP, () -> {
			});
			everywhere();
			assertEquals(com.etheller.warsmash.launcher.lan.LanLauncherModel.Mode.LOBBY, s.lan.model.mode());
		}
		finally {
			this.stage.close();
		}
		assertNoFaults();
	}

	private void allCards(final boolean reforged) throws Exception {
		full(reforged);
		try {
			final LauncherScreen s = this.stage.screen;
			page("match card", LauncherScreen.Page.PROFILE, () -> {
				final Object data = TestObjects.get(s.profilePages, "data");
				if (data != null) {
					TestObjects.set(s.profilePages, "matchCard", ((com.etheller.warsmash.launcher.ProfileData) data)
							.listed(com.etheller.warsmash.launcher.ProfileLogic.ALL).get(0));
				}
			});
			s.showPage(LauncherScreen.Page.PROFILE);
			this.stage.settle();
			everywhere();
		}
		finally {
			this.stage.close();
		}
		assertNoFaults();
	}

	@Test
	void theClassicDialogs() throws Exception {
		allDialogs(false);
	}

	@Test
	void theReforgedDialogs() throws Exception {
		allDialogs(true);
	}

	@Test
	void theClassicLobbies() throws Exception {
		allLobbies(false);
	}

	@Test
	void theReforgedLobbies() throws Exception {
		allLobbies(true);
	}

	@Test
	void theCards() throws Exception {
		allCards(false);
	}

	@Test
	void thePagesWithNothingInTheirLists() throws Exception {
		this.stage = new LauncherStage(this.folder);
		this.stage.gameData();
		this.stage.start(false);
		try {
			for (final LauncherScreen.Page page : LauncherScreen.Page.values()) {
				page(page.toString(), page, () -> {
				});
			}
			everywhere();
		}
		finally {
			this.stage.close();
		}
		assertNoFaults();
	}

	@Test
	void theClassicPages() throws Exception {
		allPages(false);
	}

	@Test
	void theReforgedPages() throws Exception {
		allPages(true);
	}

	@Test
	void theKeyboardReachesEverythingOnEveryPage() throws Exception {
		this.keys = true;
		allPages(false);
	}

	@Test
	void theKeyboardReachesEverythingInEveryDialog() throws Exception {
		this.keys = true;
		allDialogs(false);
	}

	/** The other pages show what is chosen at first, which is short. */
	@Test
	void whateverIsChosenIsReadableInEveryLanguage() throws Exception {
		full(false);
		try {
			final LauncherScreen s = this.stage.screen;
			s.preferences.edit().putString(LauncherKeys.KEY_MAP_FOLDER, "")
					.putString(LauncherKeys.KEY_MAP, this.stage.<List<com.etheller.warsmash.launcher.GameCatalog.MapEntry>>get("maps").get(0).path).apply();
			s.showPage(LauncherScreen.Page.CUSTOM);
			this.stage.settle();
			TestObjects.call(s, "loadMapDetails", new Class<?>[] { String.class },
					this.stage.<List<com.etheller.warsmash.launcher.GameCatalog.MapEntry>>get("maps").get(0).path);
			this.stage.settle();
			page("custom", LauncherScreen.Page.CUSTOM, () -> {
				final com.etheller.warsmash.launcher.CustomGame lobby = this.stage.get("lobby");
				for (int i = 0; i < lobby.slotRaces.length; i++) {
					lobby.slotRaces[i] = 3 + (i % 2);
				}
			});
			inEveryLanguage();
			this.views.clear();
			page("lan", LauncherScreen.Page.LAN, s.lan.model::showCreate);
			for (int i = 0; i < 4; i++) {
				if (i > 0) {
					s.lan.model.leave();
				}
				this.views.get("lan").run();
				TestObjects.set(s.lan, "speed", Math.min(i, com.etheller.warsmash.launcher.lan.LanText.speeds().length - 1));
				TestObjects.set(s.lan, "observers", Math.min(i, com.etheller.warsmash.launcher.lan.LanText.observerModes().length - 1));
				lobby();
				page("lobby", LauncherScreen.Page.LAN, () -> {
				});
				this.views.remove("lan");
				TestObjects.call(s.lan.model, "addSystem", new Class<?>[] { String.class },
						com.etheller.warsmash.launcher.lan.LanText.mapChangeFailed());
				inEveryLanguage();
				page("lan", LauncherScreen.Page.LAN, s.lan.model::showCreate);
			}
		}
		finally {
			this.stage.close();
		}
		assertNoFaults();
	}

	private void inEveryLanguage() throws Exception {
		for (final Runnable view : this.views.values()) {
			view.run();
			this.stage.settle();
			for (final String language : LauncherLanguage.codes()) {
				this.stage.language(language);
				for (final int[] screen : new int[][] { { 1280, 720, 100 }, { 800, 600, 100 }, { 1920, 1080, 100 }, { 1920, 1080, 150 }, { 3840, 2160, 100 },
					{ 1280, 720, 200 } }) {
					this.at = language + " " + screen[0] + "x" + screen[1] + " " + screen[2];
					this.stage.window[0] = screen[0];
					this.stage.window[1] = screen[1];
					this.stage.scale(screen[2]);
					this.stage.frame();
					look();
					if (this.stage.screen.page == LauncherScreen.Page.CUSTOM) {
						final String folder = com.etheller.warsmash.launcher.LauncherText.get("map_folder_own");
						assertTrue(this.stage.written.stream().anyMatch(one -> one.text.equals(folder)), this.at);
					}
				}
			}
		}
	}

	@Test
	void theKeyboardReachesEverythingInTheLobbies() throws Exception {
		this.keys = true;
		allLobbies(false);
	}

	@Test
	void theKeyboardReachesEverythingOnTheCards() throws Exception {
		this.keys = true;
		allCards(false);
	}
}
