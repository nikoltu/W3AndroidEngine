package com.etheller.warsmash.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RunLogsTest {
	@TempDir
	File folder;

	private void file(final String name) throws IOException {
		Files.write(new File(this.folder, name).toPath(), new byte[] { 1 });
	}

	@Test
	void onlyTheLogsOfTheNewestRunsStay() throws IOException {
		file("my notes.out.log");
		file("007.txt");
		file("5000.jass.log");
		file("9000.out.log");
		for (int run = 1; run <= (RunLogs.KEEP + 5); run++) {
			RunLogs.begin(this.folder, 1000 + run, RunLogs.OUT).close();
			RunLogs.begin(this.folder, 1000 + run, RunLogs.ERR).close();
		}
		assertEquals(3 + (2 * RunLogs.KEEP), this.folder.list().length);
		assertFalse(new File(this.folder, "9000.out.log").exists(), "from before the clock was set back");
		assertFalse(new File(this.folder, "1005.out.log").exists());
		assertTrue(new File(this.folder, "1006.out.log").exists());
		assertTrue(new File(this.folder, "1025.err.log").exists());
		assertTrue(new File(this.folder, "my notes.out.log").exists());
	}
}
