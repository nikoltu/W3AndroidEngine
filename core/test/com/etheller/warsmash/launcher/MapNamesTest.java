package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.testing.TestArchive;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.ListItemEnum;
import com.etheller.warsmash.util.ListItemMapProperty;

/** The names the lists of maps show, and the files that are named like maps and are none. */
class MapNamesTest {
	private static final String COLOURED_BLANK = "|cffff0000 |r";
	@TempDir
	File temp;

	private static byte[] information(final byte[] name) throws IOException {
		final byte[] nameless = MapDownloadsTest.information();
		final ByteArrayOutputStream out = new ByteArrayOutputStream();
		out.write(nameless, 0, 12);
		out.write(name);
		out.write(nameless, 12, nameless.length - 12);
		return out.toByteArray();
	}

	private void map(final String name, final byte[] information) throws IOException {
		final File file = new File(this.temp, "Maps/Custom/" + name + "/war3map.w3i");
		file.getParentFile().mkdirs();
		Files.write(file.toPath(), information);
	}

	private MapListCache.Listing scan() throws IOException {
		return MapListCache.scan(new FolderDataSource(this.temp.toPath()), null, "x");
	}

	@Test
	void halfADownloadIsDamagedAndNotAMapWithoutInformation() throws IOException {
		final java.util.Map<String, byte[]> files = new java.util.LinkedHashMap<>();
		files.put("war3map.w3i", MapDownloadsTest.information());
		files.put("war3map.w3e", new byte[5000]);
		final byte[] whole = TestArchive.archive(files);
		final File folder = new File(this.temp, "Maps/Custom");
		assertTrue(folder.mkdirs());
		Files.write(new File(folder, "whole.w3x").toPath(), whole);
		Files.write(new File(folder, "half.w3x").toPath(), Arrays.copyOf(whole, whole.length / 2));
		files.remove("war3map.w3i");
		Files.write(new File(folder, "other.w3x").toPath(), TestArchive.archive(files));
		final MapListCache.Listing listing = scan();
		assertEquals(1, listing.maps.size());
		assertEquals(2, listing.skipped.size());
		assertEquals(MapListCache.Problem.UNREADABLE, listing.skipped.get(0).problem);
		assertEquals(MapListCache.Problem.NO_INFORMATION, listing.skipped.get(1).problem);
	}

	/** The launcher's list and the engine's menu: colour codes and capitals are no letters of a name. */
	@Test
	void mapsAreListedByTheirNamesAsTheyRead() throws IOException {
		final String[] names = { "|cffff0000alpha|r", "Beta", "|cff00ff00Castle|r", "castle siege", "\u00c9clair", "echo",
			"Zebra", "|c00ffffff\u0410\u043d\u043d\u0430|r", "\u0431\u0430\u0448\u043d\u044f", "\u0412\u043e\u043b\u043a", "\uc804\uc7c1" };
		for (int i = 0; i < names.length; i++) {
			map("m" + (names.length - i) + ".w3x", information(names[i].getBytes(StandardCharsets.UTF_8)));
		}
		final List<String> expected = new ArrayList<>(Arrays.asList(names));
		// "echo" and "eclair" as they are without the accent.
		Collections.swap(expected, 4, 5);
		assertEquals(expected, names(scan().maps));
		final List<ListItemMapProperty> menu = new ArrayList<>();
		for (final GameCatalog.MapEntry entry : scan().maps) {
			menu.add(0, new ListItemMapProperty(entry.path, entry.name, entry.players, entry.melee));
		}
		menu.sort(ListItemMapProperty::compare);
		final List<String> shown = new ArrayList<>();
		for (final ListItemMapProperty item : menu) {
			shown.add(item.mapName);
		}
		assertEquals(expected, shown);

		// A list that an earlier build kept in its own order.
		final File list = new File(this.temp, "maps.txt");
		final MapListCache.Listing old = scan();
		Collections.reverse(old.maps);
		MapListCache.write(list, "header", old);
		assertEquals(expected, names(MapListCache.read(list, "header").maps));
	}

	private static List<String> names(final List<GameCatalog.MapEntry> maps) {
		final List<String> names = new ArrayList<>();
		for (final GameCatalog.MapEntry entry : maps) {
			names.add(entry.name);
		}
		return names;
	}

	/** The entry of the engine's own menu for the same map. */
	private ListItemMapProperty inTheMenu(final String path) {
		return new ListItemMapProperty(ListItemEnum.ITEM_MAP, path, TestObjects.allocate(GameUI.class),
				new FolderDataSource(this.temp.toPath()));
	}

	private String listedName(final byte[] name) throws IOException {
		map("The File.w3x", information(name));
		final MapListCache.Listing listing = scan();
		assertEquals(1, listing.maps.size());
		final String path = listing.maps.get(0).path;
		assertEquals(listing.maps.get(0).name,
				inTheMenu(path).mapName);
		return listing.maps.get(0).name;
	}

	private String listedName(final String name) throws IOException {
		return listedName(name.getBytes(StandardCharsets.UTF_8));
	}

	/** Protected maps clear their information and still play: the script tells that there is a map. */
	@Test
	void informationOfZerosBesideAScriptIsAMapUnderItsFileName() throws IOException {
		final String[] scripts = { "war3map.j", "Scripts/war3map.j", "war3map.lua" };
		for (int i = 0; i < scripts.length; i++) {
			map("protected" + i + ".w3x", new byte[4096]);
			final File script = new File(this.temp, "Maps/Custom/protected" + i + ".w3x/" + scripts[i]);
			script.getParentFile().mkdirs();
			Files.write(script.toPath(), "function main takes nothing returns nothing\nendfunction\n"
					.getBytes(StandardCharsets.UTF_8));
		}
		final MapListCache.Listing listing = scan();
		assertEquals(scripts.length, listing.maps.size());
		assertEquals(0, listing.skipped.size());
		for (int i = 0; i < scripts.length; i++) {
			assertEquals("protected" + i + ".w3x", listing.maps.get(i).name);
			assertEquals(MapIssue.NO_TERRAIN, listing.maps.get(i).issue);
			assertEquals("protected" + i + ".w3x", inTheMenu(listing.maps.get(i).path).mapName);
		}
	}

	@Test
	void informationOfZerosWithoutAScriptIsNoMap() throws IOException {
		map("a real map.w3x", information("Real".getBytes(StandardCharsets.UTF_8)));
		map("half copied.w3x", new byte[4096]);
		map("empty.w3x", new byte[0]);
		map("cut.w3x", Arrays.copyOf(MapDownloadsTest.information(), 40));
		final MapListCache.Listing listing = scan();
		assertEquals(1, listing.maps.size());
		assertEquals("Real", listing.maps.get(0).name);
		assertEquals(3, listing.skipped.size());
		for (final MapListCache.Skipped skipped : listing.skipped) {
			assertEquals(MapListCache.Problem.NO_INFORMATION, skipped.problem, skipped.path);
			assertTrue(assertThrows(RuntimeException.class, () -> inTheMenu(skipped.path), skipped.path)
					.getCause() instanceof IOException, skipped.path);
		}
	}

	@Test
	void aMapWhoseNameCannotBeReadShowsItsFile() throws IOException {
		for (final String name : new String[] { "", "  ", COLOURED_BLANK, "TRIGSTR_007", "\u0001\u0002" }) {
			assertEquals("The File.w3x", listedName(name), "[" + name + "]");
		}
		assertEquals("The File.w3x", listedName(new byte[] { (byte) 0xFF, (byte) 0xFE }));
	}

	/** Spaces that do not break, that are wide or that have no width: the row of such a name looks empty. */
	@Test
	void aNameOfInvisibleCharactersShowsItsFile() throws IOException {
		for (final String name : new String[] { "\u00a0", "\u3000\u3000", "\u200b", "\ufeff", "|cffff0000\u200e\u00a0|r" }) {
			assertEquals("The File.w3x", listedName(name));
		}
		Files.write(new File(this.temp, "Maps/Custom/The File.w3x/war3map.wts").toPath(),
				"STRING 7\r\n{\r\n \r\n}\r\n".getBytes(StandardCharsets.UTF_8));
		assertEquals("The File.w3x", listedName("TRIGSTR_007"));
	}

	@Test
	void aNameThatCanBeReadStays() throws IOException {
		for (final String name : new String[] { "0", "(2) Isle", "|cffff0000Red|r", "\u5730\u56fe", "\uFFFDsland" }) {
			assertEquals(name, listedName(name));
		}
		Files.write(new File(this.temp, "Maps/Custom/The File.w3x/war3map.wts").toPath(),
				"STRING 7\r\n{\r\nFrom the table\r\n}\r\n".getBytes(StandardCharsets.UTF_8));
		assertEquals("From the table", listedName("TRIGSTR_007"));
	}

	@Test
	void aNameForALineInOneColourHasNoCodes() {
		assertEquals("DotA v6.78c AI 1.4e \"Farewell\"",
				MapNames.withoutColours("DotA v6.78c |c00dd8dffAI 1.4e|r |c00fff864\"Farewell\"|r"));
	}
}
