package com.etheller.warsmash.desktop.launcher;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.Net;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Clipboard;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.desktop.KeptPreferences;
import com.etheller.warsmash.launcher.CustomContent;
import com.etheller.warsmash.launcher.GameCatalog;
import com.etheller.warsmash.launcher.LaunchRequest;
import com.etheller.warsmash.launcher.LauncherKeys;
import com.etheller.warsmash.launcher.LauncherLanguage;
import com.etheller.warsmash.launcher.LauncherStarts;
import com.etheller.warsmash.launcher.MatchLog;
import com.etheller.warsmash.launcher.Profiles;
import com.etheller.warsmash.launcher.SharedDataSource;
import com.etheller.warsmash.testing.CountingDrawing;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.GameReplays;
import com.etheller.warsmash.viewer5.handlers.w3x.save.TestSaves;
import com.google.common.io.LittleEndianDataOutputStream;

import net.warsmash.lan.FileRejoinStore;
import net.warsmash.lan.maps.LanMapIndex;
import net.warsmash.lan.transport.LanNetwork;

/**
 * The whole launcher over made-up game data and a player's folder in a temporary place: its window has any size, its
 * frames are drawn by a driver that draws nothing, and what they write and where they can be pressed is kept.
 */
final class LauncherStage implements AutoCloseable {
	static final String LONG_NAME = "WWWarchief of the Northern Frozen Wastes MMMMMMMMMMMM";
	private static final String SKINS = "[Main]\r\nSkins=Orc,Human\r\n"
			+ "[Default]\r\nCampaignFile_V0=\"UI\\CampaignStrings.txt\"\r\n"
			+ "CampaignFile_V1=\"UI\\CampaignStrings_exp.txt\"\r\n[Orc]\r\n[Human]\r\n";

	/** A text as it was written, in the units of the board. */
	static final class Written {
		String text;
		float left, right, top, bottom;
		float[] clip;
		int layer;
		boolean cut;
		int pixels;

		@Override
		public String toString() {
			return "\"" + this.text + "\"";
		}
	}

	/** The launcher, whose window has the focus when it is told so and whose games do not start. */
	static final class Launcher extends LauncherScreen {
		private boolean active = true;
		private LaunchRequest started;

		private Launcher(final DataTable ini, final String iniPath, final LauncherStarts starts) {
			super(null, ini, iniPath, starts);
		}

		@Override
		boolean windowActive() {
			return this.active;
		}

		// The system's windows that ask for a file do not come up.
		@Override
		void importMap() {
		}

		@Override
		void chooseBackup() {
		}

		@Override
		void chooseBackupTarget() {
		}

		@Override
		void chooseFolder() {
		}

		@Override
		void chooseCustomFolder() {
		}

		@Override
		void startGame(final LaunchRequest request) {
			this.started = request;
			TestObjects.set(this, "launching", false);
		}
	}

	final Path folder;
	final CountingDrawing drawing;
	final int[] window = { 1920, 1080 };
	final List<Written> written = new ArrayList<>();
	final List<Integer> held = new ArrayList<>();
	final List<String> opened = new ArrayList<>();
	private final Object[] before = { Gdx.app, Gdx.graphics, Gdx.gl, Gdx.gl20, Gdx.gl30, Gdx.input, Gdx.files, Gdx.net };
	private final String languageBefore = LauncherLanguage.current();
	private final List<Runnable> posted = new ArrayList<>();
	private String clipboard = "";
	int exits;
	private boolean resizing;
	/** The profile a start makes and chooses. */
	String player;
	private LauncherArt lettered;
	/** Whether the texts are kept; what a frame costs is measured without. */
	boolean keeping = true;
	DataTable ini;
	Launcher screen;

	private static <T> T answering(final Class<T> type, final BiFunction<String, Object[], Object> answer) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, (proxy, method, args) -> {
			final Object given = answer.apply(method.getName(), args);
			if (given != null) {
				return given;
			}
			final Class<?> returned = method.getReturnType();
			return returned == boolean.class ? (Object) false : returned == int.class ? (Object) 0
					: returned == float.class ? (Object) 0f : returned == long.class ? (Object) 0L : null;
		}));
	}

	LauncherStage(final Path folder) throws Exception {
		this(folder, new CountingDrawing());
	}

	LauncherStage(final Path folder, final CountingDrawing drawing) throws Exception {
		this.folder = folder;
		this.drawing = drawing;
		GdxNativesLoader.load();
		Gdx.gl = drawing;
		Gdx.gl20 = drawing;
		Gdx.gl30 = drawing;
		final Clipboard board = answering(Clipboard.class, (name, args) -> {
			if (name.equals("setContents")) {
				this.clipboard = (String) args[0];
			}
			return name.equals("getContents") ? this.clipboard : null;
		});
		final Map<String, KeptPreferences> stores = new HashMap<>();
		Gdx.app = answering(Application.class, (name, args) -> {
			switch (name) {
			case "postRunnable":
				synchronized (this.posted) {
					this.posted.add((Runnable) args[0]);
				}
				return null;
			case "getPreferences":
				return stores.computeIfAbsent((String) args[0],
						key -> new KeptPreferences(folder.resolve(key + ".prefs").toFile()));
			case "getType":
				return Application.ApplicationType.Desktop;
			case "getClipboard":
				return board;
			case "exit":
				this.exits++;
				return null;
			default:
				return null;
			}
		});
		final Graphics.DisplayMode mode = new Graphics.DisplayMode(7680, 4320, 60, 32) {
		};
		final com.badlogic.gdx.graphics.glutils.GLVersion version = new com.badlogic.gdx.graphics.glutils.GLVersion(
				Application.ApplicationType.Desktop, "3.3.0", "none", "none");
		Gdx.graphics = answering(Graphics.class,
				(name, args) -> name.equals("getWidth") || name.equals("getBackBufferWidth") ? (Object) this.window[0]
						: name.equals("getHeight") || name.equals("getBackBufferHeight") ? (Object) this.window[1]
								: name.equals("getGLVersion") ? version : name.equals("isFullscreen") ? (Object) this.resizing : name.equals("getDisplayMode") ? mode : name.endsWith("DeltaTime") ? (Object) (1 / 60f) : null);
		Gdx.input = answering(Input.class, (name, args) -> name.equals("isKeyPressed") ? this.held.contains(args[0]) : null);
		Gdx.files = answering(com.badlogic.gdx.Files.class, (name, args) -> name.equals("local")
				? new FileHandle(folder.resolve((String) args[0]).toFile())
				: new FileHandle((String) args[0]));
		Gdx.net = answering(Net.class, (name, args) -> {
			if (name.equals("openURI")) {
				this.opened.add((String) args[0]);
				return true;
			}
			return null;
		});
		// No window of the system may come up.
		TestObjects.set(chooser(), "open", true);
		final Object launcher = Gdx.app.getPreferences(LauncherScreen.PREFERENCES);
		((KeptPreferences) launcher).putBoolean(LauncherKeys.KEY_MUSIC, false);
		((KeptPreferences) launcher).putBoolean(LauncherKeys.KEY_ANIMATED, false);
		((KeptPreferences) launcher).putBoolean(LauncherKeys.KEY_INTROS, false);
		((KeptPreferences) launcher).putBoolean(LauncherKeys.KEY_UPDATE_CHECK, false);
	}

	private static Object chooser() throws ReflectiveOperationException {
		final java.lang.reflect.Field field = GameDataFolders.class.getDeclaredField("CHOOSER");
		field.setAccessible(true);
		return field.get(null);
	}

	// ---------------------------------------------------------------- the player's files

	File file(final String path) {
		final File file = this.folder.resolve(path).toFile();
		file.getParentFile().mkdirs();
		return file;
	}

	void write(final String path, final String text) throws IOException {
		Files.write(file(path).toPath(), text.getBytes(StandardCharsets.UTF_8));
	}

	/** Game data with campaigns of these names, whose missions have them too. */
	void gameData(final String... campaigns) throws IOException {
		write("data/Units/UnitData.slk", "ID;PWXL;N;E\nB;X1;Y1\nC;X1;Y1;K\"unitID\"\nE\n");
		write("data/UI/war3skins.txt", SKINS);
		final StringBuilder list = new StringBuilder("[Index]\r\nCampaignList=");
		final StringBuilder all = new StringBuilder();
		for (int i = 0; i < campaigns.length; i++) {
			list.append(i > 0 ? "," : "").append("\"C").append(i).append('"');
			all.append("[C").append(i).append("]\r\nHeader=\"").append(campaigns[i]).append("\"\r\nName=\"")
					.append(campaigns[i]).append("\"\r\nDefaultOpen=1\r\n");
			for (int mission = 0; mission < 12; mission++) {
				all.append("Mission").append(mission).append("=\"Chapter ").append(mission + 1).append(' ')
						.append(campaigns[i]).append("\",\"").append(campaigns[i]).append("\",\"Campaign\\C").append(i)
						.append('m').append(mission).append(".w3m\"\r\n");
			}
		}
		for (final String file : new String[] { "Scripts/common.j", "Scripts/Blizzard.j", "UI/MiscData.txt",
			"Units/CommandFunc.txt", "Units/CommandStrings.txt", "UI/FrameDef/FrameDef.toc", "UI/WorldEditData.txt",
			"Units/MiscData.txt", "Units/UnitGlobalStrings.txt", "Units/UnitUI.slk", "Units/UnitBalance.slk",
			"Units/UnitAbilities.slk", "Units/UnitWeapons.slk", "Units/AbilityData.slk",
			"Units/Human/Footman/Footman.mdx", "UI/MiniMap/minimap-gold-entangled.blp",
			"UI/MiniMap/minimap-gold-haunted.blp" }) {
			write("data/" + file, "");
		}
		write("data/UI/WorldEditGameStrings.txt", "[None]\r\n");
		write("data/UI/WorldEditStrings.txt", "[None]\r\n");
		write("data/UI/CampaignStrings.txt", list + "\r\n" + all);
		write("data/UI/CampaignStrings_exp.txt", list + "\r\n" + all);
	}

	static byte[] mapInformation(final String name, final int players) throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		final LittleEndianDataOutputStream out = new LittleEndianDataOutputStream(bytes);
		out.writeInt(18);
		out.write(new byte[8]);
		for (final String text : new String[] { name, LONG_NAME, name + " " + name + " " + name, "2-" + players + " " + name }) {
			out.write((text + "\0").getBytes(StandardCharsets.UTF_8));
		}
		out.write(new byte[(8 * 4) + (4 * 4)]);
		out.writeInt(128);
		out.writeInt(128);
		out.writeInt(0);
		out.write('L');
		out.write(new byte[4 + 1 + 1 + 1 + 4 + 3]);
		out.writeInt(players);
		for (int i = 0; i < players; i++) {
			out.writeInt(i);
			out.writeInt(i == 0 ? 1 : 2);
			out.writeInt(1 + (i % 4));
			out.writeInt(0);
			out.write((LONG_NAME + "\0").getBytes(StandardCharsets.UTF_8));
			out.write(new byte[4 * 4]);
		}
		out.writeInt(1);
		out.writeInt(0);
		out.writeInt(-1);
		out.write((LONG_NAME + "\0").getBytes(StandardCharsets.UTF_8));
		out.write(new byte[4 * 4]);
		return bytes.toByteArray();
	}

	/** A map that can be played, with players up to twelve; the ending of the path is that of its file. */
	File map(final String path, final String name, final int players) throws IOException {
		final Map<String, byte[]> files = new java.util.LinkedHashMap<>();
		files.put("war3map.w3i", mapInformation(name, players));
		files.put("war3map.j", "function main takes nothing returns nothing\nendfunction\n".getBytes(StandardCharsets.UTF_8));
		files.put("war3map.w3e", new byte[16]);
		final byte[] picture = new byte[18 + (16 * 16 * 4)];
		picture[2] = 2;
		picture[12] = 16;
		picture[14] = 16;
		picture[16] = 32;
		picture[17] = 8;
		files.put("war3mapMap.tga", picture);
		final File map = file("content/" + path);
		Files.write(map.toPath(), mpq.TestArchives.of(files));
		return map;
	}

	/** A campaign of the player's own, with one button for each of the maps; "" is a button without one. */
	File campaign(final String path, final String name, final String... maps) throws IOException {
		return campaignOf(path, name, "", false, maps);
	}

	/** @param difficulty what the campaign calls its difficulty; the player chooses one when it is variable */
	File campaignOf(final String path, final String name, final String difficulty, final boolean variable,
			final String... maps) throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		final LittleEndianDataOutputStream out = new LittleEndianDataOutputStream(bytes);
		out.write(new byte[] { 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0 });
		out.write((name + "\0").getBytes(StandardCharsets.UTF_8));
		out.write((difficulty + (difficulty.isEmpty() ? "\0\0\0" : "\0Someone\0\0")).getBytes(StandardCharsets.UTF_8));
		out.writeInt(variable ? 1 : 0);
		out.write(new byte[4 + 1 + 1 + 4 + 1 + 16 + 4 + 4]);
		out.writeInt(maps.length);
		final Map<String, byte[]> files = new java.util.LinkedHashMap<>();
		for (int i = 0; i < maps.length; i++) {
			out.writeInt(1);
			out.write(("Chapter " + i + "\0Mission " + i + "\0" + maps[i] + "\0").getBytes(StandardCharsets.UTF_8));
			if (!maps[i].isEmpty()) {
				files.put(maps[i], Files.readAllBytes(map("map.tmp", maps[i], 2).toPath()));
			}
		}
		out.writeInt(0);
		files.put("war3campaign.w3f", bytes.toByteArray());
		final File campaign = file("content/" + path);
		Files.write(campaign.toPath(), mpq.TestArchives.of(files));
		file("content/map.tmp").delete();
		return campaign;
	}

	void maps(final int count, final String name) throws IOException {
		for (int i = 0; i < count; i++) {
			map("Maps/Custom/m" + i + ".w3x", name + " " + i, 2 + (i % 11));
		}
	}

	File save(final String profile, final String name) throws IOException {
		final File save = file("Save/" + Profiles.folder(new File("Save"), profile).getName() + "/" + name + ".w3z");
		TestSaves.write(save, "Maps/Custom/m0.w3x", 123456, 10);
		return save;
	}

	File replay(final String name) throws IOException {
		final File replay = file(GameReplays.FOLDER + "/" + name + GameReplays.EXTENSION);
		final com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayHeader header = new com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayHeader(
				GameReplays.engineVersion(), com.etheller.warsmash.BuildInfo.UNKNOWN_COMMIT, false,
				"Maps\\Custom\\m0.w3x", 1, 1, 1, 5L, 7, 0, 1.0f,
				com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CMapDifficulty.NORMAL,
				GameReplays.CHECKSUM_INTERVAL, Collections.emptyList(), new byte[] { 1, 2, 3 }, 0, false,
				com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplay.SIMULATION_VERSION);
		try (java.io.OutputStream out = Files.newOutputStream(replay.toPath());
				com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayWriter writer = new com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayWriter(
						out, header)) {
			writer.checksum(60, 60);
		}
		return replay;
	}

	void games(final String profile, final int count, final String name) {
		final MatchLog log = new MatchLog(Profiles.folder(this.folder.resolve("Save").toFile(), profile));
		for (int i = 0; i < count; i++) {
			final MatchLog.Match match = new MatchLog.Match();
			match.time = 1_700_000_000_000L + (i * 10_000_000L);
			match.kind = "melee";
			match.source = "custom";
			match.result = (i % 3) == 0 ? "defeat" : "victory";
			match.map = "Maps/" + name + i + ".w3x";
			match.mapName = name + i;
			match.game = "g" + i;
			match.seconds = 100_000 + i;
			match.totalScore = 999_999;
			match.heroScore = 333_333;
			match.unitScore = 333_333;
			match.resourceScore = 333_333;
			match.actions = 123_456;
			match.race = 1 + (i % 4);
			log.append(match);
		}
	}

	// ---------------------------------------------------------------- the launcher

	/** Starts the launcher, as a start of the program does, over what was written before. */
	LauncherStage start(final boolean reforged) throws Exception {
		startWithoutGame();
		open(reforged);
		return this;
	}

	/** The first start of the program, before it knows any game data. */
	LauncherStage startWithoutGame() throws Exception {
		Files.createDirectories(this.folder.resolve("data"));
		Files.createDirectories(this.folder.resolve("content"));
		final Path file = this.folder.resolve("warsmash.ini");
		final String text = "[DataSources]\nCount=1\nType00=Folder\nPath00=" + this.folder.resolve("data")
				+ "\n[CustomContent]\nFolder=" + this.folder.resolve("content") + "\n[Emulator]\nGameVersion=1\n";
		Files.write(file, text.getBytes(StandardCharsets.UTF_8));
		// The launcher keeps its files beside the program: until they are told to be here it finds no game.
		final DataTable nothing = new DataTable(StringBundle.EMPTY);
		nothing.readTXT(new ByteArrayInputStream("[Emulator]\nGameVersion=1\n".getBytes(StandardCharsets.UTF_8)), true);
		this.screen = new Launcher(nothing, file.toString(), new LauncherStarts(this.folder.resolve("crashes").toFile()));
		com.etheller.warsmash.testing.Waiting.until(() -> (Boolean) TestObjects.get(this.screen, "dataFailed"));
		this.screen.disk.finish();
		this.ini = new DataTable(StringBundle.EMPTY);
		this.ini.readTXT(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)), true);
		CustomContent.apply(this.ini);
		final File saves = this.folder.resolve("Save").toFile();
		set("saves", saves);
		set("profiles", new Profiles((DesktopStore) TestObjects.get(this.screen, "engineStore"), this.screen.preferences,
				saves));
		if (this.player != null) {
			this.screen.profiles.create(this.player, 0, true);
		}
		this.screen.preferences.edit().putBoolean(LauncherKeys.KEY_SESSION_LOG_NOTICE, true).apply();
		set("stoppedImportOffered", true);
		set("setupPointerChecked", true);
		set("ini", this.ini);
		TestObjects.set(this.screen.lan, "network", new Alone());
		TestObjects.set(this.screen.lan, "rejoinStore", new FileRejoinStore(this.folder.resolve("Rejoin").toFile()));
		final File downloads = this.folder.resolve("LanMaps/Download").toFile();
		downloads.mkdirs();
		final LanMapIndex index = new LanMapIndex(this.folder.resolve("LanMaps/index.txt").toFile(), downloads);
		index.addRoot(this.folder.resolve("content").toFile());
		TestObjects.set(this.screen.lan, "index", index);
		return this;
	}

	/** Opens the game data, as the launcher's own thread does. */
	private void open(final boolean reforged) throws Exception {
		final DataSource shared = new SharedDataSource(com.etheller.warsmash.WarsmashGdxMapScreen.parseDataSources(this.ini));
		set("reforgedData", reforged);
		final LauncherArt art = new LauncherArt(shared, reforged);
		set("openedArt", art);
		set("openedCatalog", new GameCatalog(this.ini, GameCatalog.dataKey(this.ini), this.folder.resolve("Save").toFile(),
				() -> this.screen.profiles.current(), this.folder.resolve("cache/maps.txt").toFile(), Gdx.app::postRunnable,
				shared));
		set("dataFacts", new DataFacts(this.ini, shared));
		set("dataVersion", "2.0.4.23745");
		set("data", shared);
		set("dataFailed", false);
		set("dataReady", true);
	}

	void set(final String field, final Object value) {
		TestObjects.set(this.screen, field, value);
	}

	<T> T get(final String field) {
		@SuppressWarnings("unchecked")
		final T value = (T) TestObjects.get(this.screen, field);
		return value;
	}

	void active(final boolean active) {
		this.screen.active = active;
	}

	/** The game that would have started, once. */
	LaunchRequest started() {
		final LaunchRequest request = this.screen.started;
		this.screen.started = null;
		return request;
	}

	void language(final String code) {
		TestObjects.call(this.screen, "chooseLauncherLanguage", new Class<?>[] { String.class }, code);
	}

	void scale(final int percent) {
		if (get("art") == null) {
			return;
		}
		TestObjects.call(this.screen, "setUiScale", new Class<?>[] { int.class }, percent);
	}

	void size(final int width, final int height) {
		this.window[0] = width;
		this.window[1] = height;
		// The size of a window that fills the screen is not asked of the system, which has no window here.
		this.resizing = true;
		this.screen.resize(width, height);
		this.resizing = false;
	}

	int answersWaiting() {
		synchronized (this.posted) {
			return this.posted.size();
		}
	}

	void frame() {
		final List<Runnable> now;
		synchronized (this.posted) {
			now = new ArrayList<>(this.posted);
			this.posted.clear();
		}
		now.forEach(Runnable::run);
		letters();
		this.written.clear();
		this.screen.render(1 / 60f);
	}

	/** The art's own letters are drawn in a face of known widths, without a font file. */
	private void letters() {
		for (final String field : new String[] { "art", "openedArt", "nextArt", "waitingArt" }) {
			final LauncherArt art = get(field);
			if ((art != null) && (art != this.lettered) && !(TestObjects.get(art, "fonts") instanceof Fonts)) {
				TestObjects.set(art, "fonts", new Fonts());
				TestObjects.set(art, "textFont", "language");
				TestObjects.set(art, "boldFont", "language");
				((java.util.Set<?>) TestObjects.get(art, "generatorsAsked")).clear();
				@SuppressWarnings("unchecked")
				final java.util.Set<String> asked = (java.util.Set<String>) TestObjects.get(art, "generatorsAsked");
				asked.add("language");
			}
		}
		this.lettered = get("art");
	}

	/** Frames until everything asked for is read. */
	void settle() throws InterruptedException {
		for (int quiet = 0; quiet < 3;) {
			this.screen.disk.finish();
			final GameCatalog catalog = this.screen.catalog;
			if (catalog != null) {
				final java.util.concurrent.CountDownLatch read = new java.util.concurrent.CountDownLatch(1);
				((java.util.concurrent.Executor) TestObjects.get(catalog, "worker")).execute(read::countDown);
				read.await(60, java.util.concurrent.TimeUnit.SECONDS);
			}
			for (final String reader : new String[] { "profile-data", "profile-list", "profile-toasts" }) {
				for (final Thread thread : Thread.getAllStackTraces().keySet()) {
					if (thread.getName().equals(reader)) {
						thread.join(60_000);
					}
				}
			}
			quiet = answersWaiting() == 0 ? quiet + 1 : 0;
			frame();
		}
	}

	private final class Fonts extends HashMap<Integer, BitmapFont> {
		@Override
		public BitmapFont get(final Object key) {
			final BitmapFont font = super.get(key);
			if (font != null) {
				return font;
			}
			final BitmapFont made = new Letters((Integer) key & 0xFFF);
			put((Integer) key, made);
			return made;
		}
	}

	/** A font whose letters are as wide as those of the game and which keeps what is written with it. */
	private final class Letters extends BitmapFont {
		private final int pixels;

		private Letters(final int pixels) {
			super(OptionsRoomTest.data(pixels), Array.with(new TextureRegion()), true);
			this.pixels = pixels;
			setUseIntegerPositions(false);
		}

		private GlyphLayout keep(final CharSequence text, final float x, final float y, final float width, final int align,
				final boolean wrap, final boolean cut) {
			// The shadow under each text is drawn before it.
			if (!LauncherStage.this.keeping || ((getColor().r == 0) && (getColor().g == 0) && (getColor().b == 0))) {
				return null;
			}
			final Gui gui = LauncherStage.this.screen.gui;
			final GlyphLayout layout = new GlyphLayout(this, text, 0, text.length(), getColor(), width, align, wrap, null);
			final Written one = new Written();
			one.text = text.toString();
			final float wide = Math.min(layout.width, cut ? width : Float.MAX_VALUE);
			one.left = align == Align.center ? x + ((width - wide) / 2) : align == Align.right ? (x + width) - wide : x;
			one.right = one.left + wide;
			one.top = y;
			one.bottom = y + layout.height;
			final float[] clip = (float[]) ((java.util.Deque<?>) TestObjects.get(gui, "clips")).peek();
			one.clip = clip == null ? null : new float[] { clip[0], clip[1], clip[0] + clip[2], clip[1] + clip[3] };
			one.layer = gui.layer;
			one.cut = cut;
			one.pixels = this.pixels;
			LauncherStage.this.written.add(one);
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

	/** A machine with a network nobody else is on. */
	private static final class Alone implements LanNetwork {
		@Override
		public boolean isNetworkAvailable() {
			return true;
		}

		@Override
		public List<InetAddress> localAddresses() {
			return Collections.singletonList(InetAddress.getLoopbackAddress());
		}

		@Override
		public List<InetAddress> broadcastAddresses() {
			return Collections.emptyList();
		}

		@Override
		public void acquireDiscoveryLock() {
		}

		@Override
		public void releaseDiscoveryLock() {
		}

		@Override
		public void acquireSessionLock() {
		}

		@Override
		public void releaseSessionLock() {
		}
	}

	// ---------------------------------------------------------------- the player's hand

	List<Object> widgets() {
		return new ArrayList<>((List<?>) TestObjects.get(this.screen.gui, "focusIds"));
	}

	List<float[]> places() {
		final List<float[]> places = new ArrayList<>();
		for (final Object place : (List<?>) TestObjects.get(this.screen.gui, "focusPlaces")) {
			places.add((float[]) place);
		}
		return places;
	}

	boolean isShown(final Object id) {
		return widgets().contains(id);
	}

	int pixel(final float units) {
		return Math.round(units * this.screen.board.scale);
	}

	/** Presses a widget with the mouse, as a player does: down in one frame, up in a later one. */
	void press(final Object id) {
		final int at = widgets().indexOf(id);
		if (at < 0) {
			throw new AssertionError("no " + id + " among " + widgets());
		}
		final float[] place = places().get(at);
		tap(pixel(place[0] + (place[2] / 2)), pixel(place[1] + (place[3] / 2)));
	}

	void tap(final int x, final int y) {
		this.screen.touchDown(x, y, 0, Input.Buttons.LEFT);
		frame();
		this.screen.touchUp(x, y, 0, Input.Buttons.LEFT);
		frame();
		this.screen.mouseMoved(0, 0);
	}

	void key(final int keycode) {
		this.screen.keyDown(keycode);
		this.screen.keyUp(keycode);
		frame();
	}

	void type(final String text) {
		for (int i = 0; i < text.length(); i++) {
			this.screen.keyTyped(text.charAt(i));
		}
		frame();
	}

	@Override
	public void close() throws Exception {
		try {
			if (this.screen != null) {
				this.screen.dispose();
			}
		}
		finally {
			TestObjects.set(chooser(), "open", false);
			LauncherLanguage.use(this.languageBefore);
			Gdx.app = (Application) this.before[0];
			Gdx.graphics = (Graphics) this.before[1];
			Gdx.gl = (GL20) this.before[2];
			Gdx.gl20 = (GL20) this.before[3];
			Gdx.gl30 = (GL30) this.before[4];
			Gdx.input = (Input) this.before[5];
			Gdx.files = (com.badlogic.gdx.Files) this.before[6];
			Gdx.net = (Net) this.before[7];
		}
	}
}
