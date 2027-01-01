package com.etheller.warsmash.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** The memory a program can have on Linux is what the system calls available, not what lies idle. */
class FreeMemoryTest {
	@Test
	void theAvailableMemoryIsRead() {
		assertEquals(9000L << 10, FreeMemory.available("MemTotal:  16000 kB\nMemFree:   100 kB\nMemAvailable:   9000 kB\n"));
		assertEquals(0, FreeMemory.available("MemTotal:  16000 kB\n"));
	}
}
