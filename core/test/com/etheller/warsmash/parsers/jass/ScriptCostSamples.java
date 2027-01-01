package com.etheller.warsmash.parsers.jass;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import jdk.jfr.Recording;
import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordedFrame;
import jdk.jfr.consumer.RecordingFile;

/** Where the time of a running game goes, from samples of the Java machine itself. */
final class ScriptCostSamples {
	private static final int SHOWN = 25;

	private final Map<String, Integer> parts = new HashMap<>();
	private final Map<String, Integer> places = new HashMap<>();
	private int total;

	static String of(final Runnable run) throws Exception {
		final Path file = Files.createTempFile("script-cost", ".jfr");
		try (Recording recording = new Recording()) {
			recording.enable("jdk.ExecutionSample").withPeriod(Duration.ofMillis(5));
			recording.enable("jdk.NativeMethodSample").withPeriod(Duration.ofMillis(5));
			recording.start();
			run.run();
			recording.stop();
			recording.dump(file);
			final ScriptCostSamples time = new ScriptCostSamples();
			for (final RecordedEvent event : RecordingFile.readAllEvents(file)) {
				if ((event.getStackTrace() != null) && Thread.currentThread().getName()
						.equals(event.getThread("sampledThread").getJavaName())) {
					time.add(event.getStackTrace().getFrames());
				}
			}
			return time.text();
		}
		finally {
			Files.delete(file);
		}
	}

	private void add(final List<RecordedFrame> frames) {
		String part = "the game itself";
		for (final RecordedFrame frame : frames) {
			final String type = frame.getMethod().getType().getName();
			final String simple = type.substring(type.lastIndexOf('.') + 1);
			if (simple.startsWith("Native") || type.contains("LuaEnvironment$") || simple.contains("Natives")) {
				part = "functions";
				break;
			}
			if (simple.startsWith("Trigger") || simple.equals("CommonTriggerExecutionScope")
					|| simple.equals("BoolExprCondition") || simple.equals("CapturingThreadPool")
					|| simple.endsWith("Event") || simple.endsWith("EventLists")
					|| frame.getMethod().getName().startsWith("createThread")) {
				part = "triggers, conditions and threads";
				break;
			}
			if (type.startsWith("com.etheller.interpreter") || type.contains(".lua.")) {
				part = "interpreter";
				break;
			}
		}
		this.total++;
		this.parts.merge(part, 1, Integer::sum);
		for (final RecordedFrame frame : frames) {
			final String type = frame.getMethod().getType().getName();
			if (type.startsWith("com.etheller")) {
				this.places.merge(type.substring(type.lastIndexOf('.') + 1) + "." + frame.getMethod().getName(), 1,
						Integer::sum);
				break;
			}
		}
	}

	private String text() {
		final StringBuilder text = new StringBuilder();
		append(text, this.parts);
		append(text, this.places);
		return text.toString();
	}

	private void append(final StringBuilder text, final Map<String, Integer> counts) {
		final List<Map.Entry<String, Integer>> sorted = new ArrayList<>(counts.entrySet());
		sorted.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
		for (final Map.Entry<String, Integer> entry : sorted.subList(0, Math.min(SHOWN, sorted.size()))) {
			text.append(String.format("  %5.1f%% %s%n", (100.0 * entry.getValue()) / this.total, entry.getKey()));
		}
	}
}
