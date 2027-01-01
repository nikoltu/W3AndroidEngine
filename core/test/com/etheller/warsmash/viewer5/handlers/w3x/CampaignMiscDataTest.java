package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.CompoundDataSource;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.DataErrors;
import com.etheller.warsmash.util.StringBundle;

/** The game constants of a mission: the game's, then its campaign's, then its own map's. */
class CampaignMiscDataTest {
	private static void write(final Path folder, final String name, final String text) throws IOException {
		final Path file = folder.resolve(name);
		Files.createDirectories(file.getParent());
		Files.write(file, text.getBytes(StandardCharsets.UTF_8));
	}

	@Test
	void campaignConstantsComeBeforeTheMapsOwn(@TempDir final Path folder) throws IOException {
		for (final String name : new String[] { "UI\\MiscData.txt", "Units\\MiscData.txt", "Units\\MiscGame.txt",
				"UI\\MiscUI.txt", "UI\\SoundInfo\\MiscData.txt" }) {
			write(folder, name.replace('\\', '/'), "[Misc]\nGameKey=game\n");
		}
		write(folder, "war3campaignMisc.txt", "[Misc]\nItemStackingEnabled=1\nShared=campaign\n");
		write(folder, "war3mapMisc.txt", "[Misc]\nShared=map\n");
		final DataTable misc = MapViewerLoading.readMiscData(new FolderDataSource(folder), null);
		assertEquals("1", misc.get("Misc").getField("ItemStackingEnabled"));
		assertEquals("map", misc.get("Misc").getField("Shared"));
		assertEquals("game", misc.get("Misc").getField("GameKey"));
	}

	/** The files share a section, so one the map brings without it is not seen by what the others leave out. */
	@Test
	void aMapsFileWithoutConstantsTakesNoneOfTheGamesAway(@TempDir final Path folder) throws IOException {
		final Path game = folder.resolve("game");
		write(game, "UI/MiscData.txt", "[Misc]\nInterface=game\nShared=interface\n");
		write(game, "Units/MiscData.txt", "[Misc]\nUnits=game\nShared=units\n");
		write(game, "Units/MiscGame.txt", "[Misc]\nGame=game\nShared=game\nList=1,2,3\n");
		write(game, "UI/MiscUI.txt", "[Misc]\nLast=game\n");
		write(game, "UI/SoundInfo/MiscData.txt", "");
		final String[] names = { "UI/MiscData.txt", "Units/MiscData.txt", "Units/MiscGame.txt" };
		final String[] keys = { "Interface", "Units", "Game" };
		for (int i = 0; i < names.length; i++) {
			for (final String own : new String[] { "", "[Other]\nA=1\n", "[Misc]\nOwn=map\n" }) {
				final Path map = folder.resolve("map" + i + own.length());
				write(map, names[i], own);
				write(map, "war3mapMisc.txt", "[Misc]\nLast=map\n");
				DataErrors.clear();
				final Element misc = MapViewerLoading.readMiscData(new CompoundDataSource(
						Arrays.asList(new FolderDataSource(game), new FolderDataSource(map))), null).get("Misc");
				final boolean holdsConstants = own.startsWith("[Misc]");
				for (final String key : keys) {
					assertEquals(holdsConstants && key.equals(keys[i]) ? "" : "game", misc.getField(key),
							names[i] + " " + own + key);
				}
				assertEquals(holdsConstants ? "map" : "", misc.getField("Own"));
				assertEquals("map", misc.getField("Last"));
				// the constant of a file that is there stays, also where the one left out would come after it
				assertEquals(i == 2 ? "units" : "game", misc.getField("Shared"));
				assertEquals((i == 2) && holdsConstants ? "" : "1,2,3", misc.getField("List"));
			}
		}
	}
}
