package com.etheller.warsmash;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.util.PerfStats;

class SlownessLogTest {
	@TempDir
	File folder;

	private void clock(final int cpu, final String most, final String allowed) throws Exception {
		final File at = new File(this.folder, "cpu" + cpu + "/cpufreq");
		at.mkdirs();
		Files.write(new File(at, "cpuinfo_max_freq").toPath(), most.getBytes(StandardCharsets.US_ASCII));
		Files.write(new File(at, "scaling_max_freq").toPath(), allowed.getBytes(StandardCharsets.US_ASCII));
	}

	@Test
	void theProcessorHeldBackMostIsTold() throws Exception {
		assertEquals(-1, SlownessLog.clockPercent(this.folder));
		clock(0, "2000000\n", "2000000\n");
		clock(4, "3000000\n", "1500000\n");
		clock(7, "unreadable", "1");
		assertEquals(50, SlownessLog.clockPercent(this.folder));
	}

	@Test
	void theRecordOfAGameIsInItsFileAndWrittenAgainOnlyAfterNewPictures() throws Exception {
		final File file = new File(this.folder, "slowness.txt");
		final SlownessLog log = new SlownessLog(file, this.folder);
		PerfStats.gameNamed("Some.w3x");
		PerfStats.showDone(0, new long[7], 0, 0);
		PerfStats.frameStart();
		PerfStats.frameStart();
		PerfStats.frameStart();
		log.look(System.nanoTime());
		final String text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
		assertTrue(text.startsWith("Game: Some.w3x"), text);
		assertTrue(file.delete());
		log.write();
		assertFalse(file.exists());
	}
}
