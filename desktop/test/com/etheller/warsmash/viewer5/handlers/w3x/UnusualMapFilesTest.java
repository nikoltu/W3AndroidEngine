package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.lang.management.ManagementFactory;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.w3x.MadeUpMapFiles;
import com.etheller.warsmash.parsers.w3x.MadeUpMapFiles.Out;
import com.etheller.warsmash.util.DataErrors;

/**
 * Maps as protectors, other tools and broken downloads leave them: one file of a small map is missing, cut or says
 * what no editor writes. A map plays without what does not read, with one line in the log for it; without a file it
 * needs it is refused with an error that names the file, which the menu shows.
 */
class UnusualMapFilesTest {
	private static final int CORNERS = 33;
	/** What a map of this size takes to load many times over. */
	private static final long MOST_BYTES = 200L << 20;
	private static final String TERRAIN = "war3map.w3e";
	private static final String[] TILE = { "Xgrs" };
	private static final String[] CLIFF = { "CXgr" };

	private static String script() throws IOException {
		return new String(Files.readAllBytes(
				Paths.get("../core/test/com/etheller/warsmash/viewer5/handlers/w3x/save/long-game.j")),
				StandardCharsets.UTF_8);
	}

	/** Loads the map with this file, plays some steps of it and gives the lines of the log that name what is asked. */
	private static List<String> play(final String file, final byte[] content, final String asked) throws Exception {
		return play(Collections.singletonMap(file, content), asked);
	}

	private static List<String> play(final Map<String, byte[]> files, final String asked) throws Exception {
		final com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory
				.getThreadMXBean();
		final long thread = Thread.currentThread().getId();
		final long before = threads.getThreadAllocatedBytes(thread);
		final ByteArrayOutputStream log = new ByteArrayOutputStream();
		final PrintStream out = System.out;
		final PrintStream err = System.err;
		final PrintStream both = new PrintStream(log, true, "UTF-8");
		System.setOut(both);
		System.setErr(both);
		// what one game has logged is logged again in the next
		DataErrors.clear();
		try {
			final DrawnGame game = new DrawnGame(script(), null, files);
			game.frames(3, 0.1f);
			game.dispose();
		}
		finally {
			System.setOut(out);
			System.setErr(err);
			final long bytes = threads.getThreadAllocatedBytes(thread) - before;
			assertTrue(bytes < MOST_BYTES, bytes + " bytes were taken");
		}
		final List<String> lines = new ArrayList<>();
		for (final String line : log.toString("UTF-8").split("\\R")) {
			if (line.contains(asked)) {
				lines.add(line);
			}
		}
		return lines;
	}

	private static void playsSilently(final String file, final byte[] content) throws Exception {
		assertEquals(Collections.emptyList(), play(file, content, file));
	}

	private static void playsAndSays(final String file, final byte[] content, final String line) throws Exception {
		assertEquals(1, play(file, content, line).size(), line);
	}

	private static void isRefused(final String file, final byte[] content, final String reason) {
		final String message = assertThrows(IOException.class, () -> play(file, content, file)).getMessage();
		assertTrue(message.contains(file) && message.contains(reason), message);
	}

	/** Flat ground of one tile, with a step of this many levels after every fifth corner. */
	private static byte[] terrain(final String[] tiles, final String[] cliffs, final int columns, final int rows,
			final float start, final int tileAndFlags, final int cliff, final int step) {
		final Out out = new Out().id("W3E!").i(11).b('L').i(0).i(tiles.length);
		for (final String tile : tiles) {
			out.id(tile);
		}
		out.i(cliffs.length);
		for (final String type : cliffs) {
			out.id(type);
		}
		out.i(columns, rows).f(start, start);
		for (int i = 0; i < (columns * rows); i++) {
			out.h(8192).h(8192).b(tileAndFlags).b(0).b((cliff << 4) | (2 + (((i / 5) % 2) * step)));
		}
		return out.build();
	}

	private static byte[] terrain(final String[] tiles, final String[] cliffs, final int tileAndFlags, final int cliff,
			final int step) {
		return terrain(tiles, cliffs, CORNERS, CORNERS, 0, tileAndFlags, cliff, step);
	}

	@Test
	void anOrdinaryTerrainWithCliffsIsPlayed() throws Exception {
		playsSilently(TERRAIN, terrain(TILE, CLIFF, 0, 0, 0));
		playsSilently(TERRAIN, terrain(TILE, CLIFF, 0, 0, 1));
		playsSilently(TERRAIN, terrain(TILE, CLIFF, 0x10, 0, 1));
	}

	@Test
	void theGroundOfATileThatIsNotListedIsDrawnAsAnother() throws Exception {
		playsAndSays(TERRAIN, terrain(TILE, CLIFF, 9, 0, 0), "1089 corners is not in the map's list of 1 tiles");
		playsAndSays(TERRAIN, terrain(new String[0], CLIFF, 0, 0, 0), "is not in the map's list of 0 tiles");
	}

	@Test
	void aTileTheGameDoesNotKnowKeepsItsPlace() throws Exception {
		playsAndSays(TERRAIN, terrain(new String[] { "ZZZZ", "Xgrs" }, CLIFF, 1, 0, 0), "Missing terrain tile: ZZZZ");
	}

	/** The cliff type is past the list, there is no list, or its ground is no tile of the map. */
	@Test
	void cliffsWithoutATypeOrAGroundArePlayed() throws Exception {
		for (final int flags : new int[] { 0, 0x10 }) {
			playsSilently(TERRAIN, terrain(TILE, CLIFF, flags, 5, 1));
			playsSilently(TERRAIN, terrain(TILE, CLIFF, flags, 15, 1));
			playsSilently(TERRAIN, terrain(TILE, new String[0], flags, 0, 1));
			playsSilently(TERRAIN, terrain(TILE, new String[] { "CXno" }, flags, 0, 1));
		}
	}

	@Test
	void aCliffHigherThanAnyModelIsNotDrawn() throws Exception {
		playsAndSays(TERRAIN, terrain(TILE, CLIFF, 0, 0, 3), "No model for the cliff CliffsAADD");
	}

	@Test
	void aTerrainOfAnUnknownTilesetIsPlayed() throws Exception {
		final byte[] terrain = terrain(TILE, CLIFF, 0, 0, 0);
		terrain[8] = 1;
		playsAndSays(TERRAIN, terrain, "unknown tileset 1");
	}

	@Test
	void aTerrainWithoutACornerOrAPlaceIsRefused() throws Exception {
		isRefused(TERRAIN, terrain(TILE, CLIFF, 0, CORNERS, 0, 0, 0, 0), "a terrain of 0x33 corners");
		isRefused(TERRAIN, terrain(TILE, CLIFF, CORNERS, 0, 0, 0, 0, 0), "a terrain of 33x0 corners");
		for (final float start : new float[] { Float.NaN, Float.NEGATIVE_INFINITY, 1e30f }) {
			isRefused(TERRAIN, terrain(TILE, CLIFF, CORNERS, CORNERS, start, 0, 0, 0), "a terrain that starts at");
		}
		isRefused(TERRAIN, new byte[0], "the file ends here");
		isRefused(TERRAIN, null, "is missing");
	}

	private static byte[] text(final String text) {
		return text.getBytes(StandardCharsets.UTF_8);
	}

	/** A map's table replaces the game's; cut short or in another encoding, it lacks sections the game needs. */
	@Test
	void theGamesSectionsStandInForThoseAMapsTextTableLacks() throws Exception {
		final String[][] needed = { { "Units\\MiscData.txt", "Misc", "Light", "SelectionCircle" },
				{ "Units\\UnitGlobalStrings.txt", "Categories" }, { "UI\\WorldEditData.txt", "TileSets" } };
		final byte[][] contents = { new byte[0], text("[Oth"), text("[Other]\nA=1\nA=2\n[Other]\nA="),
				"[Misc]\nA=1\nB=2\nC=3\n".getBytes(StandardCharsets.UTF_16), new byte[] { -1, -2, '=', 0, '\n', '=' } };
		for (final String[] table : needed) {
			for (final byte[] content : contents) {
				final List<String> lines = play(table[0], content, "that of the game is used");
				assertEquals(table.length - 1, lines.size(), lines.toString());
			}
		}
	}

	@Test
	void fieldsWithoutASectionAreToldOfOnce() throws Exception {
		playsAndSays("war3mapMisc.txt", "[Misc]\nA=1\nB=2\nC=3\n".getBytes(StandardCharsets.UTF_16),
				"a field before the first section is skipped");
	}

	@Test
	void gameplayConstantsThatAreNoNumbersOrFarTooLargeArePlayed() throws Exception {
		final String misc = "war3mapMisc.txt";
		playsAndSays(misc, text("[Misc]\nDamageBonusNormal=1,x,1,1,1,1,1,1,1,1,1,1\n"),
				"DamageBonusNormal has \"x\", which is no number");
		playsAndSays(misc, text("[Misc]\nMaxHeroLevel=2147483647\nNeedHeroXP=,\n"), "MaxHeroLevel is 2147483647");
		playsAndSays(misc, text("[Misc]\nMaxUnitLevel=-5\nGrantNormalXP=,,\n"), "MaxUnitLevel is -5");
		playsSilently(misc, text("[Misc]\nMaxHeroLevel=0\nMaxUnitLevel=0\nUpkeepUsage=,\nHeroFactorXP=,\n"));
	}

	/** The models of the daylight are in no scene, where their particles have no place. */
	@Test
	void aDaylightModelWithParticlesIsPlayed() throws Exception {
		playsSilently("UI\\WorldEditData.txt",
				text("[TileSets]\nL=Own,own\\blight\n[TerrainLights]\nL=own\\fire.mdx\n[UnitLights]\nL=own\\fire.mdx\n"));
	}

	/** The rows of a sheet, whose cells are separated by commas. */
	private static byte[] sheet(final String... rows) {
		return MadeUpData.table(rows);
	}

	@Test
	void aWaterOfFarTooManyPicturesIsPlayed() throws Exception {
		for (final String count : new String[] { "2147483647", "-3" }) {
			playsSilently("TerrainArt\\Water.slk",
					sheet("waterID,height,texFile,numTex,texRate", "LSha,-0.7,own\\water," + count + ",1"));
		}
	}

	@Test
	void theGroundOfABuildingOfFarTooLargeASizeIsNotDrawn() throws Exception {
		playsSilently("Splats\\UberSplatData.slk", sheet("Name,Dir,file,BlendMode,Scale,BirthTime,PauseTime,Decay",
				"XSPL,own,uber,0,2147483647,1,2,3"));
	}

	private static byte[] placedUnit(final String id, final int player, final float at) {
		return new Out().id("W3do").i(8, 11, 1).id(id).i(0).f(at, at, 0).f(0).f(1, 1, 1).b(2).i(player).h(0)
				.i(-1, -1, -1, 0, 0).f(1).i(1, 0, 0, 0).b(1, 0, 0, 0).i(-1, 0, 0).build();
	}

	@Test
	void placedUnitsOfPlayersThereAreNotAreLeftOut() throws Exception {
		playsSilently("war3mapUnits.doo", placedUnit("x001", 1, 500));
		for (final int player : new int[] { 23, 28, 99, -1, Integer.MIN_VALUE, Integer.MAX_VALUE }) {
			playsAndSays("war3mapUnits.doo", placedUnit("x001", player, 500), "1 dropped (1 unknown player ");
		}
	}

	/** Its ground picture is left out as it is too far away, and is still moved with the building. */
	@Test
	void aBuildingPlacedFarOutsideTheMapIsPlayed() throws Exception {
		for (final float at : new float[] { 1e30f, Float.NaN, Float.POSITIVE_INFINITY, -1e9f }) {
			playsSilently("war3mapUnits.doo", placedUnit("x0b1", 0, at));
		}
	}

	@Test
	void cliffDoodadsOverTheEdgeOfTheMapOrWithoutAPathTextureArePlayed() throws Exception {
		for (final String paths : new String[] { "own\\four.tga", "_", "own\\none.tga" }) {
			final Map<String, byte[]> files = new HashMap<>();
			files.put("Doodads\\Doodads.slk", sheet("doodID,file,numVar,pathTex", "DTsh,own\\tree,1," + paths));
			for (final int cell : new int[] { 3, -1, -5, 32, 1000, Integer.MAX_VALUE, Integer.MIN_VALUE }) {
				files.put("war3map.doo", new Out().id("W3do").i(8, 11, 0, 0, 1).id("DTsh").i(0, cell, cell).build());
				assertEquals(Collections.emptyList(), play(files, "war3map.doo"));
			}
		}
	}

	/** The files whole, for the damage to be done to them. */
	private static Map<String, byte[]> wholeFiles() {
		final Map<String, byte[]> files = new LinkedHashMap<>();
		files.put("war3map.w3i", MadeUpMapFiles.information(31, 2));
		files.put(TERRAIN, terrain(TILE, CLIFF, 0, 0, 0));
		files.put("war3map.wpm", MadeUpMapFiles.pathing(CORNERS - 1));
		files.put("war3map.shd", MadeUpMapFiles.shadows(CORNERS - 1));
		files.put("war3map.doo", MadeUpMapFiles.doodads(8, true, 3, 1));
		files.put("war3mapUnits.doo", placedUnit("x0b1", 1, 500));
		files.put("war3map.wts", MadeUpMapFiles.strings(4, "\n"));
		files.put("war3map.w3r", MadeUpMapFiles.regions(5, 2));
		for (final String table : new String[] { "w3u", "w3t", "w3b", "w3d", "w3a", "w3h", "w3q" }) {
			files.put("war3map." + table, new Out().i(2, 0, 1).id("hfoox000").i(1).id("uhpm").i(0, 420, 0).build());
		}
		for (final String unread : new String[] { "war3map.imp", "war3map.w3c", "war3map.w3s", "war3map.mmp" }) {
			files.put(unread, new Out().i(1, 1).id("text").b(0).build());
		}
		return files;
	}

	/** A damage at some places of every file: the map is played or refused by an error that names the file. */
	@Test
	void aMapWithAnyOfItsFilesDamagedIsPlayedOrRefusedForIt() throws Exception {
		for (final Map.Entry<String, byte[]> file : wholeFiles().entrySet()) {
			final byte[] whole = file.getValue();
			final List<byte[]> contents = new ArrayList<>(Arrays.asList(new byte[0], text("not this file\n"),
					Arrays.copyOf(whole, whole.length + 100), "text\nin 16 bits\n".getBytes(StandardCharsets.UTF_16)));
			if (!"war3map.w3i".equals(file.getKey())) {
				// a folder without it is no map
				contents.add(null);
			}
			for (int at = 0; at < Math.min(whole.length, 64); at += 8) {
				contents.add(Arrays.copyOf(whole, at + 3));
				for (final int number : new int[] { -1, Integer.MAX_VALUE }) {
					final byte[] damaged = whole.clone();
					ByteBuffer.wrap(damaged).order(ByteOrder.LITTLE_ENDIAN).putInt(Math.min(at, whole.length - 4), number);
					contents.add(damaged);
				}
			}
			contents.add(Arrays.copyOf(whole, whole.length - 1));
			for (int i = 0; i < contents.size(); i++) {
				try {
					final List<String> lines = play(file.getKey(), contents.get(i), file.getKey());
					// a version of its own is told beside the damage
					lines.removeIf(line -> line.contains(" it is read like version "));
					assertTrue(lines.size() <= 1, file.getKey() + ", damage " + i + ": " + lines);
				}
				catch (final IOException e) {
					assertTrue(e.getMessage().contains(file.getKey()), file.getKey() + ", damage " + i + ": " + e);
				}
				catch (final RuntimeException e) {
					throw new AssertionError(file.getKey() + ", damage " + i, e);
				}
			}
		}
	}

	/** The game reads the scripts itself when the lobby did not leave it what it compiled. */
	@Test
	void aScriptWithOneBrokenFunctionIsRefused() throws Exception {
		final String broken = "function Broken takes nothing returns nothing\n    call NoSuchFunction(1, 2)\nendfunction\n";
		final Exception failure = assertThrows(IllegalStateException.class,
				() -> new DrawnGame(script() + broken, null, Collections.emptyMap()));
		final String reason = failure.getCause().getMessage();
		assertTrue(reason.matches("war3map\\.j:\\d+: Undefined function: NoSuchFunction"), reason);
	}
}
