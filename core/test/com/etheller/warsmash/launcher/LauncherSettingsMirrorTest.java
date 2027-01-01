package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LauncherSettingsMirrorTest {
	@TempDir
	File storage;

	@Test
	public void dataFolderSurvivesWriteAndRead() throws Exception {
		final File file = LauncherSettingsMirror.file(this.storage);
		assertEquals(new File(new File(this.storage, "WC3-Android"), LauncherSettingsMirror.FILE), file);
		assertNull(LauncherSettingsMirror.readDataFolder(file));
		final String folder = "/storage/emulated/0/Download/Game installai GOG/Warcraft III";
		assertTrue(LauncherSettingsMirror.writeDataFolder(file, folder));
		assertEquals(folder, LauncherSettingsMirror.readDataFolder(file));
		assertTrue(LauncherSettingsMirror.writeDataFolder(file, "/storage/1234-ABCD/WC3"));
		assertEquals("/storage/1234-ABCD/WC3", LauncherSettingsMirror.readDataFolder(file));
		assertFalse(new File(file.getParentFile(), LauncherSettingsMirror.FILE + ".part").exists());
	}

	@Test
	public void unknownVersionAndEmptyValuesAreIgnored() throws Exception {
		final File file = LauncherSettingsMirror.file(this.storage);
		assertFalse(LauncherSettingsMirror.writeDataFolder(file, ""));
		assertFalse(LauncherSettingsMirror.writeDataFolder(file, null));
		file.getParentFile().mkdirs();
		Files.write(file.toPath(), "version=2\ndataFolder=/x\n".getBytes("UTF-8"));
		assertNull(LauncherSettingsMirror.readDataFolder(file));
		Files.write(file.toPath(), "version=1\n".getBytes("UTF-8"));
		assertNull(LauncherSettingsMirror.readDataFolder(file));
	}

	@Test
	public void theCopyOfALaterVersionStaysAsItIs() throws Exception {
		final File file = LauncherSettingsMirror.file(this.storage);
		file.getParentFile().mkdirs();
		final byte[] later = "version=2\ndataFolder=/x\nother=1\n".getBytes("UTF-8");
		Files.write(file.toPath(), later);
		assertFalse(LauncherSettingsMirror.writeDataFolder(file, "/y"));
		org.junit.jupiter.api.Assertions.assertArrayEquals(later, Files.readAllBytes(file.toPath()));
		Files.write(file.toPath(), "version=\n".getBytes("UTF-8"));
		assertTrue(LauncherSettingsMirror.writeDataFolder(file, "/y"));
	}
}
