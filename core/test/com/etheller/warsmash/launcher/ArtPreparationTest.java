package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.units.Element;

/** When a file of the launcher's art that could not be made ends the preparation. */
class ArtPreparationTest {
	@Test
	void aPictureTheGameLacksIsNoFailureWhileTheDataIsThere(@TempDir final File folder) throws IOException {
		assertTrue(new File(folder, "UI").mkdirs());
		assertTrue(new File(folder, "Units").mkdirs());
		Files.write(new File(folder, "UI/WorldEditGameStrings.txt").toPath(), new byte[] { 1 });
		Files.write(new File(folder, "Units/UnitData.slk").toPath(), new byte[] { 1 });
		final Element sources = folder(folder);
		assertTrue(DataFolderCheck.hasGameData(sources), "the test's folder is no game data");
		ArtPreparation.check(sources, null);
		ArtPreparation.check(sources, new IllegalStateException("not a picture"));
	}

	@Test
	void dataThatWentAwayEndsIt(@TempDir final File folder) {
		final File gone = new File(folder, "gone");
		assertEquals(gone.getPath(), assertThrows(NoSuchFileException.class,
				() -> ArtPreparation.check(folder(gone), new IOException("I/O error"))).getMessage());
		assertThrows(NoSuchFileException.class, () -> ArtPreparation.check(folder(gone), null));
	}

	@Test
	void aFullDiskEndsItAndIsKnown(@TempDir final File folder) {
		final IOException full = new IOException("write failed: ENOSPC (No space left on device)");
		assertTrue(ArtPreparation.isDiskFull(assertThrows(IOException.class,
				() -> ArtPreparation.check(null, new IllegalStateException(full)))));
		assertFalse(ArtPreparation.isDiskFull(new IOException()));
		assertFalse(ArtPreparation.isDiskFull(ArtPreparation.writeFailed(folder, new IOException("Unable to encode"))));
		// A folder that is not there has no room.
		assertTrue(ArtPreparation.isDiskFull(ArtPreparation.writeFailed(new File(folder, "none"), new IOException())));
	}

	private static Element folder(final File folder) {
		final Element sources = new Element("DataSources", null);
		sources.setField("Type00", "Folder");
		sources.setField("Path00", "\"" + folder.getPath() + "\"");
		return sources;
	}
}
