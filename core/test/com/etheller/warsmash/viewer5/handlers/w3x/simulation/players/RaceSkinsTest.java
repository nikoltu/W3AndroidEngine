package com.etheller.warsmash.viewer5.handlers.w3x.simulation.players;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.CompoundDataSource;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.parsers.fdf.GameSkin;
import com.etheller.warsmash.parsers.fdf.GameUI;

/** Which interface a player gets: that of the script's skin, else that of the map, else that of the race played. */
class RaceSkinsTest {
	private static final int SELECTABLE = 64;
	private static final int FORSAKEN = 128;

	@TempDir
	Path folder;

	@Test
	void everySkinIsFoundByItsRacePreference() {
		assertEquals("Human", RaceSkins.section(1));
		assertEquals("Orc", RaceSkins.section(2));
		assertEquals("NightElf", RaceSkins.section(4));
		assertEquals("Undead", RaceSkins.section(8));
		assertEquals("Forsaken", RaceSkins.section(FORSAKEN));
		for (final int preference : new int[] { 1, 2, 4, 8, FORSAKEN }) {
			assertEquals(preference, RaceSkins.skin(preference).getBitMaskValue());
		}
		assertNull(RaceSkins.skin(SELECTABLE));
		assertNull(RaceSkins.skin(32));
		assertNull(RaceSkins.skin(0));
	}

	@Test
	void theSkinOfThePlayerComesBeforeThatOfTheMapAndTheRace() {
		assertEquals("Forsaken", RaceSkins.interfaceSection(RaceSkins.skin(FORSAKEN), 1, "Undead"));
		assertEquals("Forsaken", RaceSkins.interfaceSection(null, FORSAKEN, "Human"));
		assertEquals("Orc", RaceSkins.interfaceSection(null, 0, "Orc"));
		assertEquals("Orc", RaceSkins.interfaceSection(null, SELECTABLE, "Orc"));
	}

	@Test
	void dataWithoutTheSkinShowsTheInterfaceOfTheRace() throws IOException {
		final String skins = "[Main]\nSkins=Undead\n[Default]\nA=default\nB=default\n[Undead]\nA=undead\n";
		assertEquals("undead", skin(skins).getSkin().getField("A"));
		assertEquals("default", skin(skins).getSkin().getField("B"));
		assertEquals("forsaken", skin(skins + "[Forsaken]\nA=forsaken\n").getSkin().getField("A"));
	}

	/** A map's file of the skins may have only what the map changes, or nothing. */
	@Test
	void aMapWithoutTheSkinsOfTheGameShowsThem() throws IOException {
		skin("[Main]\nSkins=Undead\n[Default]\nA=default\nB=default\n[Undead]\nA=undead\n");
		for (final String own : new String[] { "", "[Undead]\nC=map\n" }) {
			final Path map = Files.createDirectories(this.folder.resolve("map" + own.length()));
			Files.createDirectories(map.resolve("UI"));
			Files.write(map.resolve("UI").resolve("war3skins.txt"), own.getBytes());
			final DataSource data = new CompoundDataSource(
					Arrays.asList(new FolderDataSource(this.folder), new FolderDataSource(map)));
			final GameSkin skin = GameUI.loadSkin(data, "Forsaken", "Undead");
			assertEquals(own.isEmpty() ? "undead" : "default", skin.getSkin().getField("A"));
			assertEquals("default", skin.getSkin().getField("B"));
			assertEquals(own.isEmpty() ? "" : "map", skin.getSkin().getField("C"));
			assertEquals("default", GameUI.loadSkin(data, 0).getSkin().getField("B"));
		}
	}

	private GameSkin skin(final String skins) throws IOException {
		Files.createDirectories(this.folder.resolve("UI"));
		Files.createDirectories(this.folder.resolve("Units"));
		Files.write(this.folder.resolve("UI").resolve("war3skins.txt"), skins.getBytes());
		Files.write(this.folder.resolve("Units").resolve("CommandFunc.txt"), new byte[0]);
		Files.write(this.folder.resolve("Units").resolve("CommandStrings.txt"), new byte[0]);
		return GameUI.loadSkin(new FolderDataSource(this.folder), "Forsaken", "Undead");
	}
}
