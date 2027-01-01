package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.lang.management.BufferPoolMXBean;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.BufferUtils;
import com.etheller.warsmash.lan.LanGameStart;
import com.etheller.warsmash.lan.LanSession;
import com.etheller.warsmash.networking.GameTurnManager;
import com.etheller.warsmash.parsers.jass.Jass2;
import com.etheller.warsmash.viewer5.SoundLoops;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.GameReplays;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.ReplayPlayback;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.ReplayRecording;
import com.etheller.warsmash.viewer5.handlers.w3x.save.OldSaveWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameCache;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerGameResult;

import net.warsmash.lan.LanGameSetup;
import net.warsmash.lan.client.LanClient;
import net.warsmash.lan.host.LanHost;
import net.warsmash.lan.protocol.LanMessages;
import net.warsmash.lan.protocol.LanProtocol;
import net.warsmash.lan.protocol.LanTimings;

/** One evening in one program: twenty and more games of every kind, and what the program holds after each of them. */
class EveningOfGamesTest {
	private static final float FRAME = 0.15f;
	private static final int ROUNDS = 4;
	private static final String DRAWN = "test/com/etheller/warsmash/viewer5/handlers/w3x/long-drawn-game.j";
	private static final String LONG = "../core/test/com/etheller/warsmash/viewer5/handlers/w3x/save/long-game.j";

	@TempDir
	Path folder;

	private interface Played {
		void play() throws Exception;
	}

	private static String read(final String file) throws IOException {
		return new String(Files.readAllBytes(Paths.get(file)), StandardCharsets.UTF_8);
	}

	private static DrawnGame game(final String script, final FileHandle saved) throws Exception {
		return new DrawnGame(new MadeUpData(OldSaveWorld.MISC, script), saved, false, game -> {
		});
	}

	/** The game with more natives, and these lines after ten seconds of it. */
	private static String withEvent(final String natives, final String... lines) throws IOException {
		return read(DRAWN).replace("native Player takes", natives + "\nnative Player takes")
				.replace("function Clear takes", "function Event takes nothing returns nothing\n    "
						+ String.join("\n    ", lines) + "\nendfunction\n\nfunction Clear takes")
				.replace("    set area = Rect(1000.0",
						"    call TimerStart(CreateTimer(), 10.0, false, function Event)\n    set area = Rect(1000.0");
	}

	private static final class Held {
		private final long heap;
		private final long unsafe;
		private final long direct;
		private final Map<String, Integer> graphics;
		private final List<String> threads;
		private final List<String> files;

		private Held() throws Exception {
			for (int i = 0; i < 5; i++) {
				System.gc();
				Thread.sleep(40);
			}
			this.heap = (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1024;
			this.unsafe = BufferUtils.getAllocatedBytesUnsafe() / 1024;
			long buffers = 0;
			for (final BufferPoolMXBean pool : ManagementFactory.getPlatformMXBeans(BufferPoolMXBean.class)) {
				buffers += pool.getMemoryUsed();
			}
			this.direct = buffers / 1024;
			this.graphics = DrawnGame.driver.counts();
			this.threads = TenGamesTest.threads();
			this.files = TenGamesTest.files();
		}
	}

	private Map<String, Played> kinds() throws Exception {
		final FileHandle save = new FileHandle(this.folder.resolve("evening.w3z").toFile());
		final Map<String, Played> kinds = new LinkedHashMap<>();
		kinds.put("recorded and saved", () -> recordAndSave(save));
		kinds.put("replay", () -> {
			final DrawnGame game = game(read(LONG), null);
			final FileHandle replay = GameReplays.lastReplay();
			final ReplayPlayback playback = new ReplayPlayback(GameReplays.load(replay), replay, game.viewer, 0);
			game.viewer.setGameTurnManager(playback);
			game.frames(200, FRAME);
			assertFalse(playback.isEnded());
			game.dispose();
		});
		kinds.put("loaded", () -> {
			final DrawnGame game = game(read(LONG), save);
			game.frames(150, FRAME);
			game.dispose();
		});
		kinds.put("won", () -> ended(CPlayerGameResult.VICTORY, 0));
		kinds.put("lost", () -> ended(CPlayerGameResult.DEFEAT, 1));
		kinds.put("large map", () -> {
			final DrawnGame game = new DrawnGame(new LargeGame(400, 200, 500, 65).make(), null, false, made -> {
			});
			game.frames(100, FRAME);
			game.dispose();
		});
		kinds.put("left while saving", () -> {
			final DrawnGame game = game(read(DRAWN), null);
			game.frames(130, FRAME);
			final FileHandle last = new FileHandle(this.folder.resolve("last.w3z").toFile());
			assertTrue(SavedGame.save(game.viewer, last));
			game.dispose();
			CSaveStorage.finishBackgroundWrites();
			assertNotNull(SavedGame.readHeader(last));
		});
		kinds.put("left while loading", () -> {
			final MadeUpData data = new MadeUpData(OldSaveWorld.MISC, read(DRAWN));
			final int[] steps = new int[1];
			data.watcher = loader -> {
				if (++steps[0] == 12) {
					throw new IllegalStateException("left");
				}
			};
			final DrawnGame[] made = new DrawnGame[1];
			try {
				new DrawnGame(data, null, false, game -> made[0] = game);
			}
			catch (final IllegalStateException e) {
				made[0].dispose();
				return;
			}
			throw new AssertionError("the loading had " + steps[0] + " steps");
		});
		kinds.put("two missions and the movie between them", () -> {
			CGameCache.reloadAllFromDisk();
			mission("call StoreInteger(InitGameCache(\"Evening.w3v\"), \"m\", \"k\", 7)",
					"call SaveGameCache(InitGameCache(\"Evening.w3v\"))", "call PlayCinematic(\"Evening\")");
			CGameCache.dropUnsaved();
			mission("if GetStoredInteger(InitGameCache(\"Evening.w3v\"), \"m\", \"k\") == 7 then",
					"call PlayCinematic(\"Evening\")", "endif");
			CGameCache.dropUnsaved();
		});
		kinds.put("replay, jumped ahead", () -> {
			final DrawnGame game = game(read(LONG), null);
			final FileHandle replay = GameReplays.lastReplay();
			final ReplayPlayback playback = new ReplayPlayback(GameReplays.load(replay), replay, game.viewer, 300);
			game.viewer.setGameTurnManager(playback);
			for (int i = 0; (i < 400) && (game.viewer.simulation.getGameTurnTick() < 300); i++) {
				game.frames(1, FRAME);
			}
			assertTrue(game.viewer.simulation.getGameTurnTick() >= 300);
			assertFalse(game.viewer.isFastForwarding());
			game.frames(50, FRAME);
			assertFalse(playback.isEnded());
			game.dispose();
		});
		kinds.put("LAN", EveningOfGamesTest::lan);
		kinds.put("Lua map", () -> {
			final DrawnGame game = new DrawnGame(
					KindsOfGamesTest.lua("KillUnit(CreateUnit(Player(0), FourCC('x001'), 1800.0, 3000.0, 0.0))"), null, false,
					made -> {
					});
			game.frames(150, FRAME);
			assertNotNull(((Jass2.CommonEnvironment) game.viewer.getScriptEnvironment()).getLuaEnvironment());
			game.dispose();
		});
		return kinds;
	}

	/** A mission that ends with a movie: the game is over, the movie plays, and only then the game is taken apart. */
	private static void mission(final String... lines) throws Exception {
		final DrawnGame game = game(withEvent("type gamecache extends agent\n"
				+ "native InitGameCache takes string campaignFile returns gamecache\n"
				+ "native SaveGameCache takes gamecache whichCache returns boolean\n"
				+ "native StoreInteger takes gamecache cache, string missionKey, string key, integer value returns nothing\n"
				+ "native GetStoredInteger takes gamecache cache, string missionKey, string key returns integer\n"
				+ "native PlayCinematic takes string movieName returns nothing", lines), null);
		game.frames(130, FRAME);
		assertEquals(List.of("Evening"), game.viewer.simulation.takeQueuedCinematics());
		game.viewer.gameEnded();
		SharedSounds.endAll();
		game.frames(10, FRAME);
		game.dispose();
	}

	/** A player alone in a game on the network, who hosts it: the steps come from the host, over the network. */
	private static void lan() throws Exception {
		final LanSession session = new LanSession(new LanTimings());
		try {
			final LanHost.Config host = new LanHost.Config();
			host.engineVersion = "test";
			host.buildCommit = "abc";
			host.map.name = "Test.w3x";
			host.map.size = 1000;
			host.maxSlots = 2;
			host.port = 0;
			host.countdownMs = 0;
			final int port = session.openHost(host);
			final BlockingQueue<Runnable> events = new LinkedBlockingQueue<>();
			final LanClient.Config config = new LanClient.Config();
			config.engineVersion = "test";
			config.buildCommit = "abc";
			config.playerName = "Evening";
			config.events = events::add;
			final boolean[] told = new boolean[3];
			final LanGameSetup[] setup = new LanGameSetup[1];
			session.addListener(new LanClient.Listener() {
				@Override
				public void onLobby(final LanMessages.LobbyState lobby) {
					told[0] = true;
				}

				@Override
				public void onStart(final LanGameSetup started) {
					setup[0] = started;
					told[1] = true;
				}

				@Override
				public void onGo() {
					told[2] = true;
				}
			});
			final LanClient client = session.connect(config, new InetSocketAddress("127.0.0.1", port));
			await(events, () -> told[0]);
			client.requestStart();
			await(events, () -> told[1]);
			final LanGameStart start = new LanGameStart(client, setup[0], "Test.w3x");
			session.setGameListener(start.listener());
			final DrawnGame game = game(read(LONG), null);
			start.loaded();
			await(events, () -> told[2]);
			game.viewer.setGameTurnManager(start.createTurnManager(game.viewer));
			for (int i = 0; (i < 2000) && (game.viewer.simulation.getGameTurnTick() < 60); i++) {
				for (Runnable event = events.poll(); event != null; event = events.poll()) {
					event.run();
				}
				game.frames(1, 0.05f);
				Thread.sleep(5);
			}
			assertTrue(game.viewer.simulation.getGameTurnTick() >= 60);
			client.leave(LanProtocol.LEAVE_NORMAL);
			game.viewer.gameEnded();
			game.dispose();
		}
		finally {
			session.close();
			session.awaitClosed(5000);
		}
	}

	private static void await(final BlockingQueue<Runnable> events, final BooleanSupplier there) throws Exception {
		while (!there.getAsBoolean()) {
			final Runnable event = events.poll(30, TimeUnit.SECONDS);
			assertNotNull(event, "nothing more comes");
			event.run();
		}
	}

	private static void ended(final CPlayerGameResult result, final int number) throws Exception {
		final DrawnGame game = game(withEvent("type playergameresult extends handle\n"
				+ "native ConvertPlayerGameResult takes integer i returns playergameresult\n"
				+ "native RemovePlayer takes player whichPlayer, playergameresult gameResult returns nothing",
				"call RemovePlayer(Player(0), ConvertPlayerGameResult(" + number + "))"), null);
		game.frames(130, FRAME);
		assertEquals(result, game.viewer.simulation.getPlayer(0).getRemovedResult());
		game.viewer.gameEnded();
		game.frames(10, FRAME);
		game.dispose();
	}

	private static void recordAndSave(final FileHandle save) throws Exception {
		final DrawnGame game = game(read(LONG), null);
		final ReplayRecording recording = GameReplays.startRecording(game.viewer, GameReplays.header(game.viewer.dataSource,
				MadeUpData.MAP, game.viewer, game.viewer.getMapConfig(), 0));
		game.viewer.setGameTurnManager(new GameTurnManager() {
			@Override
			public int getLatestCompletedTurn() {
				return Integer.MAX_VALUE;
			}

			@Override
			public void turnCompleted(final int gameTurnTick) {
				recording.afterStep();
			}

			@Override
			public void framesSkipped(final float skippedCount) {
			}
		});
		game.frames(200, FRAME);
		SavedGame.save(game.viewer, save);
		CSaveStorage.finishBackgroundWrites();
		game.frames(200, FRAME);
		game.viewer.gameEnded();
		game.dispose();
	}

	@Test
	void nothingGrowsFromGameToGame() throws Exception {
		final Map<String, Held> before = new TreeMap<>();
		final List<Long> heap = new ArrayList<>();
		final Set<String> threads = new TreeSet<>();
		final Map<String, Played> kinds = kinds();
		final Field placed = SoundLoops.class.getDeclaredField("PLACED");
		placed.setAccessible(true);
		for (int round = 0; round < ROUNDS; round++) {
			for (final Map.Entry<String, Played> kind : kinds.entrySet()) {
				kind.getValue().play();
				final Held held = new Held();
				System.out.println("after " + kind.getKey() + " heap " + held.heap + " unsafe " + held.unsafe + " direct "
						+ held.direct + " KB, " + held.graphics.values().stream().mapToInt(count -> count).sum()
						+ " in GL, " + held.threads.size() + " threads, files " + held.files.size());
				heap.add(held.heap);
				assertEquals(Map.of(), placed.get(null), "loops after " + kind.getKey());
				final Held last = before.put(kind.getKey(), held);
				if (round < 2) {
					threads.addAll(held.threads);
				}
				if ((last != null) && (round > 1)) {
					final String after = kind.getKey() + ", round " + round;
					assertEquals(last.graphics, held.graphics, after);
					// those that write end by themselves some seconds later
					assertTrue(threads.containsAll(held.threads), after + ": " + held.threads + ", before " + threads);
					assertEquals(last.files, held.files, after);
					assertTrue(held.unsafe <= last.unsafe, after + ": " + last.unsafe + " to " + held.unsafe + " KB unsafe");
					assertTrue(held.direct <= (last.direct + 64),
							after + ": " + last.direct + " to " + held.direct + " KB direct");
				}
			}
		}
		final int games = heap.size();
		assertTrue(heap.get(games - 1) < (heap.get(games - 1 - kinds.size()) + 1000), heap + " KB after each game");
	}

	/** Every file of the program's own folders with its time, to see that none is written by a game that is over. */
	private static Map<String, Long> written(final File folder) {
		final Map<String, Long> all = new TreeMap<>();
		final File[] files = folder.listFiles();
		for (final File file : files == null ? new File[0] : files) {
			if (file.isDirectory()) {
				all.putAll(written(file));
			}
			else {
				all.put(file.getPath(), file.lastModified() + file.length());
			}
		}
		return all;
	}

	@Test
	void nothingIsWrittenAfterTheGame() throws Exception {
		for (final Map.Entry<String, Played> kind : kinds().entrySet()) {
			kind.getValue().play();
			CSaveStorage.finishBackgroundWrites();
			CSaveStorage.finishSmallWrites();
			final File own = Gdx.files.local("").file();
			final Map<String, Long> then = written(own);
			Thread.sleep(700);
			assertEquals(then, written(own), kind.getKey());
		}
	}
}
