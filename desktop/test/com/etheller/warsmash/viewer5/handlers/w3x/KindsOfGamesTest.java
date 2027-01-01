package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.files.FileHandle;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.warsmash.lua.LuaState;
import com.etheller.warsmash.networking.GameTurnManager;
import com.etheller.warsmash.parsers.jass.Jass2;
import com.etheller.warsmash.parsers.jass.triggers.TriggerCondition;
import com.etheller.warsmash.units.HashedGameObject;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.GameReplays;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.ReplayPlayback;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.ReplayRecording;
import com.etheller.warsmash.viewer5.handlers.w3x.save.OldSaveWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.save.ReachableObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;

/** Games of every kind, one after another in one process, each left in the way its kind is: nothing of them stays. */
class KindsOfGamesTest {
	private static final float FRAME = 0.15f;
	private static final String DRAWN = "test/com/etheller/warsmash/viewer5/handlers/w3x/long-drawn-game.j";
	private static final String LONG = "../core/test/com/etheller/warsmash/viewer5/handlers/w3x/save/long-game.j";
	private static final int FAILURES = 12;

	@TempDir
	Path folder;
	private final Map<String, WeakReference<Object>> parts = new LinkedHashMap<>();
	private final Map<String, Map<String, Integer>> graphics = new TreeMap<>();

	/** Each game has a method of its own, whose variables are gone when it is over. */
	private interface Played {
		void play() throws Exception;
	}

	private static String read(final String file) throws IOException {
		return new String(Files.readAllBytes(Paths.get(file)), StandardCharsets.UTF_8);
	}

	/** The map with two players of the computer, which run scripts of their own. */
	static MadeUpData twoComputers() throws IOException {
		final String script = read(DRAWN)
				.replace("native Player takes",
						"native StartMeleeAI takes player num, string script returns nothing\nnative Player takes")
				.replace("    set area = Rect(1000.0", "    call StartMeleeAI(Player(0), \"own.ai\")\n"
						+ "    call StartMeleeAI(Player(1), \"own.ai\")\n    set area = Rect(1000.0");
		final MadeUpData data = new MadeUpData(OldSaveWorld.MISC, script);
		data.put("Scripts\\common.ai", MadeUpData.bytes(String.join("\n",
				"native Sleep takes real seconds returns nothing", "native StartThread takes code func returns nothing",
				"native SetMeleeAI takes nothing returns nothing", "native CreateCaptains takes nothing returns nothing",
				"native GetUnitCount takes integer unitid returns integer", "")));
		data.put("Scripts\\own.ai", MadeUpData.bytes(String.join("\n", "globals", "integer turns = 0", "endglobals",
				"function Other takes nothing returns nothing", "loop", "set turns = turns + GetUnitCount('x001')",
				"call Sleep(1.0)", "endloop", "endfunction", "function main takes nothing returns nothing",
				"call SetMeleeAI()", "call CreateCaptains()", "call StartThread(function Other)", "loop",
				"set turns = turns + 1", "call Sleep(0.5)", "endloop", "endfunction", "")));
		return data;
	}

	/** The map with a script in Lua that calls Round once a second. */
	static MadeUpData lua(final String... round) throws IOException {
		final MadeUpData data = new MadeUpData(OldSaveWorld.MISC, read(LONG));
		data.drop(MadeUpData.MAP + "\\war3map.j");
		data.put("Scripts\\Blizzard.j", MadeUpData.bytes(
				"globals\nendglobals\nfunction InitBlizzard takes nothing returns nothing\nendfunction\n"));
		data.put(MadeUpData.MAP + "\\war3map.lua",
				MadeUpData.bytes("rounds = 0\nfunction config() end\nfunction Round()\n  rounds = rounds + 1\n  "
						+ String.join("\n  ", round)
						+ "\nend\nfunction main()\n  TimerStart(CreateTimer(), 1.0, true, Round)\nend\n"));
		return data;
	}

	private static DrawnGame game(final MadeUpData data, final FileHandle saved, final boolean onlyComputers)
			throws Exception {
		return new DrawnGame(data, saved, onlyComputers, game -> {
		});
	}

	private void leave(final String kind, final DrawnGame game) {
		note(kind, game);
		game.dispose();
	}

	private void note(final String kind, final DrawnGame game) {
		for (final Object part : new Object[] { game.viewer, game.viewer.simulation, game.viewer.terrain,
				game.viewer.worldScene, game.viewer.dataSource, game.scope }) {
			if (part != null) {
				this.parts.put(kind + ": " + part.getClass().getSimpleName(), new WeakReference<>(part));
			}
		}
	}

	private void after(final String kind, final Played played) throws Exception {
		played.play();
		assertFalse(this.parts.isEmpty());
		collect();
		final List<String> left = new ArrayList<>();
		this.parts.forEach((name, part) -> {
			if (part.get() != null) {
				left.add(name);
			}
		});
		assertEquals(List.of(), left);
		this.parts.clear();
		for (final String shared : new String[] { "SHARED_VALUES", "SHARED_SINGLE_LISTS", "SHARED_LISTS" }) {
			final Field table = HashedGameObject.class.getDeclaredField(shared);
			table.setAccessible(true);
			assertEquals(0, ((Map<?, ?>) table.get(null)).size(), kind + " " + shared);
		}
		final Map<String, Integer> before = this.graphics.put(kind, DrawnGame.driver.counts());
		if (before != null) {
			assertEquals(before, this.graphics.get(kind), kind);
		}
	}

	private static void collect() throws InterruptedException {
		for (int i = 0; i < 3; i++) {
			System.gc();
			Thread.sleep(30);
		}
	}

	@Test
	void nothingOfAGameOfAnyKindIsLeft() throws Exception {
		final FileHandle save = new FileHandle(this.folder.resolve("game.w3z").toFile());
		final FileHandle replay = GameReplays.lastReplay();
		for (int round = 0; round < 2; round++) {
			after("two computers", () -> {
				final DrawnGame game = game(twoComputers(), null, true);
				game.frames(200, FRAME);
				assertNotNull(game.viewer.simulation.getPlayer(0).getAiScript());
				assertNotNull(game.viewer.simulation.getPlayer(1).getAiScript());
				leave("two computers", game);
			});
			after("Lua", () -> {
				final DrawnGame game = game(lua("KillUnit(CreateUnit(Player(0), FourCC('x001'), 1800.0, 3000.0, 0.0))"),
						null, false);
				game.frames(200, FRAME);
				assertNotNull(((Jass2.CommonEnvironment) game.viewer.getScriptEnvironment()).getLuaEnvironment());
				leave("Lua", game);
			});
			after("recorded", () -> recordAndSave(save));
			after("replay", () -> {
				final DrawnGame game = game(new MadeUpData(OldSaveWorld.MISC, read(LONG)), null, false);
				final ReplayPlayback playback = new ReplayPlayback(GameReplays.load(replay), replay, game.viewer, 0);
				game.viewer.setGameTurnManager(playback);
				game.frames(200, FRAME);
				assertFalse(playback.isEnded());
				leave("replay", game);
			});
			after("saved", () -> {
				final DrawnGame game = game(new MadeUpData(OldSaveWorld.MISC, read(LONG)), save, false);
				game.frames(200, FRAME);
				leave("saved", game);
			});
			after("not played", () -> leave("not played", game(new MadeUpData(OldSaveWorld.MISC, read(DRAWN)), null, false)));
		}
	}

	private void recordAndSave(final FileHandle save) throws Exception {
		final DrawnGame game = game(new MadeUpData(OldSaveWorld.MISC, read(LONG)), null, false);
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
		leave("recorded", game);
	}

	@Test
	void nothingOfAGameThatFailedToLoadIsLeft() throws Exception {
		final MadeUpData whole = new MadeUpData(OldSaveWorld.MISC, read(DRAWN));
		after("whole", () -> leave("whole", game(whole, null, false)));
		final int reads = whole.reads;
		assertTrue(reads > FAILURES, reads + " files are read");
		int failed = 0;
		for (int round = 0; round < 2; round++) {
			for (int i = 0; i < FAILURES; i++) {
				final int at = (i * reads) / FAILURES;
				final boolean[] cutOff = new boolean[1];
				after("failed at " + at, () -> cutOff[0] = failToLoad(at));
				failed += cutOff[0] ? 1 : 0;
			}
		}
		System.out.println(failed + " of " + (2 * FAILURES) + " games failed to load, " + reads + " files are read");
		assertTrue(failed >= 4, failed + " games failed to load");
	}

	/** @return whether the game was cut off; some files it does without */
	private boolean failToLoad(final int read) throws Exception {
		final MadeUpData data = new MadeUpData(OldSaveWorld.MISC, read(DRAWN));
		data.failAt(read);
		final DrawnGame[] made = new DrawnGame[1];
		boolean cutOff = false;
		try {
			new DrawnGame(data, null, false, game -> made[0] = game);
		}
		catch (final RuntimeException e) {
			cutOff = true;
		}
		leave("failed at " + read, made[0]);
		return cutOff;
	}

	private static final String[] WATCHED_DEATH = { "local u = CreateUnit(Player(0), FourCC('x001'), 1800.0, 3000.0, 0.0)",
			"local t = CreateTrigger()", "local event = TriggerRegisterDeathEvent(t, u)",
			"local condition = TriggerAddCondition(t, Condition(function() return true end))",
			"local action = TriggerAddAction(t, function() local dead = GetTriggerUnit() RemoveUnit(dead) DestroyTrigger(t) end)",
			"KillUnit(u)" };

	private static void assertFewLeft(final DrawnGame game) throws Exception {
		final ReachableObjects reachable = new ReachableObjects(game.viewer, game.scope);
		assertTrue(reachable.instances.getOrDefault(TriggerCondition.class.getName(), 0) > 0, "the script has its numbers");
		for (final Class<?> type : new Class<?>[] { Trigger.class, CUnit.class }) {
			final int left = reachable.instances.getOrDefault(type.getName(), 0);
			assertTrue(left <= 5, left + " of " + type + ": " + reachable.ways(type, object -> true));
		}
	}

	@Test
	void aTriggerThatAScriptInLuaDestroyedIsLeftNoMoreThanItsUnit() throws Exception {
		final DrawnGame game = game(lua(WATCHED_DEATH), null, false);
		game.frames(400, FRAME);
		assertFewLeft(game);
		game.dispose();
	}

	/** Forty triggers wait for their units to die, first in one game and then in the one loaded from its save. */
	@Test
	void theTriggersOfALoadedGameInLuaAreLetGoOfToo() throws Exception {
		final String[] later = WATCHED_DEATH.clone();
		later[later.length - 1] = "units = units or {} units[rounds] = u if rounds > 40 then KillUnit(units[rounds - 40]) units[rounds - 40] = nil end if rounds > 80 then KillUnit(u) units[rounds] = nil end";
		final FileHandle save = new FileHandle(this.folder.resolve("lua.w3z").toFile());
		final DrawnGame game = game(lua(later), null, false);
		game.frames(270, FRAME);
		SavedGame.save(game.viewer, save);
		CSaveStorage.finishBackgroundWrites();
		game.dispose();
		final DrawnGame loaded = game(lua(later), save, false);
		loaded.frames(600, FRAME);
		assertFewLeft(loaded);
		loaded.dispose();
	}

	private static String notes(final DrawnGame game) {
		final LuaState lua = (LuaState) TestObjects.call(
				((Jass2.CommonEnvironment) game.viewer.getScriptEnvironment()).getLuaEnvironment(), "lua", new Class<?>[0]);
		lua.getGlobal("notes");
		final String notes = lua.toStringValue(-1);
		lua.pop(1);
		return notes;
	}

	/** The script keeps what it had of the destroyed ones, uses it as if they were there and asks for the numbers. */
	@Test
	void aLuaGameSavedAfterTriggersWereDestroyedGoesOnAsItWas() throws Exception {
		final String[] script = Arrays.copyOf(WATCHED_DEATH, WATCHED_DEATH.length + 1);
		script[WATCHED_DEATH.length] = String.join("\n  ", "old = old or {} notes = notes or ''",
				"local before = old[rounds - 1] or old[rounds]",
				"local first = old[1] or { t, action, condition, event }",
				"for _, kept in ipairs({ before or first, first }) do",
				"  TriggerRemoveAction(kept[1], kept[2])", "  TriggerExecute(kept[1])",
				"  TriggerAddAction(kept[1], function() notes = notes .. 'ran' end)",
				"  for i = 1, 4 do notes = notes .. ' ' .. GetHandleId(kept[i]) end", "end",
				"notes = notes .. ';' .. GetHandleId(u) .. ' ' .. GetHandleId(t) .. '\\n'",
				"old[rounds] = { t, action, condition, event }");
		final FileHandle save = new FileHandle(this.folder.resolve("destroyed.w3z").toFile());
		final DrawnGame game = game(lua(script), null, false);
		game.frames(200, FRAME);
		final String atSave = notes(game);
		SavedGame.save(game.viewer, save);
		CSaveStorage.finishBackgroundWrites();
		game.frames(300, FRAME);
		final String played = notes(game);
		final int checksum = SimulationChecksum.compute(game.viewer.simulation);
		game.dispose();
		assertTrue(atSave.split("\n").length > 20, atSave);
		assertTrue(played.split("\n").length > 70, played);
		final DrawnGame loaded = game(lua(script), save, false);
		assertEquals(atSave, notes(loaded));
		loaded.frames(300, FRAME);
		assertEquals(played, notes(loaded));
		assertEquals(checksum, SimulationChecksum.compute(loaded.viewer.simulation));
		assertFewLeft(loaded);
		loaded.dispose();
	}
}
