package com.etheller.warsmash.desktop;

import java.io.File;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.lang.management.OperatingSystemMXBean;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** The memory of the computer programs can still have, with what the system would give up for them. */
public final class FreeMemory {
	private FreeMemory() {
	}

	/** @return the bytes, or 0 where the system does not tell */
	public static long bytes() {
		final String system = System.getProperty("os.name", "");
		if (system.startsWith("Linux")) {
			try {
				return available(new String(Files.readAllBytes(new File("/proc/meminfo").toPath()), StandardCharsets.US_ASCII));
			}
			catch (final IOException e) {
				return 0;
			}
		}
		// On macOS this leaves out what the system only keeps in case it is wanted again, which is most of the memory.
		final OperatingSystemMXBean bean = ManagementFactory.getOperatingSystemMXBean();
		return system.startsWith("Windows") && (bean instanceof com.sun.management.OperatingSystemMXBean)
				? ((com.sun.management.OperatingSystemMXBean) bean).getFreeMemorySize()
				: 0;
	}

	static long available(final String meminfo) {
		for (final String line : meminfo.split("\n")) {
			if (line.startsWith("MemAvailable:")) {
				return Long.parseLong(line.replaceAll("[^0-9]", "")) << 10;
			}
		}
		return 0;
	}
}
