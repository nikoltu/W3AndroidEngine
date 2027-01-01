package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import jdk.jfr.Recording;
import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordedFrame;
import jdk.jfr.consumer.RecordedMethod;
import jdk.jfr.consumer.RecordingFile;

/**
 * Where the time and the memory of the steps of a {@link BigFightScenes} go, by what the step does there, for all steps
 * and for the slowest twentieth. Run {@link #main} in the core folder: "scene steps rounds [frames]"; every round plays
 * the same game, and the time of a step is its shortest of all rounds.
 */
final class StepCosts {
	private static final com.sun.management.ThreadMXBean THREADS = (com.sun.management.ThreadMXBean) ManagementFactory
			.getThreadMXBean();
	private static final int SHOWN = 20;
	private static final int WARM_UP = 2;
	/** Most of what comes again, comes again after a divisor of this many steps. */
	private static final int BEAT = 20;
	/** What the inner most frame that names one of these belongs to; the first that fits counts. */
	private static final String[][] PARTS = { //
			{ "frame for the drawing side", ".simthread.", ".rendersim." }, //
			{ "ways", ".pathing.", "CRepulsion", "FootprintUnits" }, //
			{ "seeing and fog", "FogOfWar", "FogModifier", "FogOfWarQuery", "isVisible", "isDetected", "updateFog",
					"checkVisib", "Detect" }, //
			{ "regeneration", "regen", "Regen" }, //
			{ "buffs and auras", ".abilitybuilder.", ".buff.", "CUnitStats", "StateMod", "StatBuff" }, //
			{ "computer players", "CComputerCasting", ".ai.", "CCreepCamps" }, //
			{ "choosing targets", "CUnitAcquisition", "AutoAttack", "AutocastTarget", ".targeting." }, //
			{ "attacks and missiles", ".combat.", ".projectile", "CBehaviorAttack", "CUnitDamage", "CUnitDefense" }, //
			{ "events and scripts", ".interpreter.", ".parsers.jass.", ".trigger", "Event" }, //
			{ "behaviors and orders", ".behaviors.", "CUnitOrders", "CBehavior", ".abilities." }, //
			{ "timers", ".timers." } };

	private final Map<String, Long> parts = new TreeMap<>();
	private final Map<String, Long> places = new HashMap<>();
	private long total;

	private StepCosts() {
	}

	static String partOf(final List<RecordedFrame> frames) {
		for (final RecordedFrame frame : frames) {
			final RecordedMethod method = frame.getMethod();
			final String name = method.getType().getName() + "." + method.getName();
			if (name.startsWith("com.etheller")) {
				for (final String[] part : PARTS) {
					for (int i = 1; i < part.length; i++) {
						if (name.contains(part[i])) {
							return part[0];
						}
					}
				}
			}
		}
		return "the rest of the units' own step";
	}

	private void add(final RecordedEvent event, final long weight) {
		final List<RecordedFrame> frames = event.getStackTrace().getFrames();
		this.total += weight;
		this.parts.merge(partOf(frames), weight, Long::sum);
		for (final RecordedFrame frame : frames) {
			final String type = frame.getMethod().getType().getName();
			if (type.startsWith("com.etheller")) {
				this.places.merge(type.substring(type.lastIndexOf('.') + 1) + "." + frame.getMethod().getName(), weight,
						Long::sum);
				break;
			}
		}
	}

	private String text(final double whole, final String unit) {
		final StringBuilder text = new StringBuilder();
		for (final Map<String, Long> counts : List.of(this.parts, this.places)) {
			final List<Map.Entry<String, Long>> sorted = new ArrayList<>(counts.entrySet());
			sorted.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
			for (final Map.Entry<String, Long> entry : sorted.subList(0, Math.min(SHOWN, sorted.size()))) {
				final double share = entry.getValue() / (double) this.total;
				text.append(String.format("  %5.1f%% %8.1f %s  %s%n", 100 * share, whole * share, unit, entry.getKey()));
			}
			text.append('\n');
		}
		return text.toString();
	}

	private String line(final int step, final double whole) {
		final StringBuilder text = new StringBuilder(String.format("  %4d %6.0f us:", step, whole));
		final List<Map.Entry<String, Long>> sorted = new ArrayList<>(this.parts.entrySet());
		sorted.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
		for (final Map.Entry<String, Long> entry : sorted.subList(0, Math.min(4, sorted.size()))) {
			text.append(String.format(" %s %.0f,", entry.getKey(), (whole * entry.getValue()) / this.total));
		}
		return text.substring(0, text.length() - 1);
	}

	public static void main(final String[] args) throws IOException {
		final int steps = Integer.parseInt(args[1]);
		final int rounds = Integer.parseInt(args[2]);
		final long[] best = new long[steps];
		Arrays.fill(best, Long.MAX_VALUE);
		final List<Instant> starts = new ArrayList<>();
		long bytes = 0;
		int counted = 0;
		final Path file = Files.createTempFile("step-costs", ".jfr");
		try (Recording recording = new Recording()) {
			recording.enable("jdk.ExecutionSample").withPeriod(Duration.ofMillis(1));
			recording.enable("jdk.ObjectAllocationSample").with("throttle", "2000/s");
			for (int round = 0; round < (WARM_UP + rounds); round++) {
				if (round == WARM_UP) {
					recording.start();
				}
				final BigFightScenes scene = new BigFightScenes(args[0]);
				if (args.length > 3) {
					scene.writeFrames();
				}
				for (int i = 0; i < steps; i++) {
					scene.order();
					if (round >= WARM_UP) {
						starts.add(Instant.now());
					}
					final long before = THREADS.getThreadAllocatedBytes(Thread.currentThread().getId());
					final long start = System.nanoTime();
					scene.game.update();
					best[i] = Math.min(best[i], System.nanoTime() - start);
					if (round >= WARM_UP) {
						starts.add(Instant.now());
						bytes += THREADS.getThreadAllocatedBytes(Thread.currentThread().getId()) - before;
						counted++;
					}
				}
				if (round == 0) {
					System.out.println(args[0] + ": " + scene.describe());
				}
				SimulationChecksum.gameClosed(scene.game);
			}
			recording.stop();
			recording.dump(file);
		}
		final long[] sorted = best.clone();
		Arrays.sort(sorted);
		final long slow = sorted[(steps * 19) / 20];
		final StepCosts all = new StepCosts();
		final StepCosts slowest = new StepCosts();
		final StepCosts memory = new StepCosts();
		final StepCosts[] beat = new StepCosts[BEAT];
		Arrays.setAll(beat, i -> new StepCosts());
		final StepCosts[] singles = new StepCosts[steps];
		Arrays.setAll(singles, i -> new StepCosts());
		for (final RecordedEvent event : RecordingFile.readAllEvents(file)) {
			if (event.getStackTrace() == null) {
				continue;
			}
			final int at = Collections.binarySearch(starts, event.getStartTime());
			final int step = at >= 0 ? at : -at - 2;
			if ((step < 0) || ((step & 1) == 1)) {
				continue;
			}
			if (event.getEventType().getName().equals("jdk.ObjectAllocationSample")) {
				if (event.getThread().getJavaName().equals(Thread.currentThread().getName())) {
					memory.add(event, event.getLong("weight"));
				}
				continue;
			}
			all.add(event, 1);
			final int place = (step / 2) % steps;
			beat[place % BEAT].add(event, 1);
			singles[place].add(event, 1);
			if (best[place] >= slow) {
				slowest.add(event, 1);
			}
		}
		Files.delete(file);
		final double mean = Arrays.stream(best).average().getAsDouble() / 1000;
		System.out.printf("%s: mean %.0f us, median %.0f, 99%% %.0f, longest %.0f; %.1f KB a step%n", args[0], mean,
				sorted[steps / 2] / 1e3, sorted[(steps * 99) / 100] / 1e3, sorted[steps - 1] / 1e3,
				bytes / 1024.0 / counted);
		System.out.print(all.text(mean, "us"));
		System.out.printf("the slowest twentieth, above %.0f us: %s%n", slow / 1e3, slowSteps(best, slow));
		System.out.print(slowest.text(Arrays.stream(best).filter(time -> time >= slow).average().getAsDouble() / 1000,
				"us"));
		System.out.println("by the place in a beat of " + BEAT + " steps");
		for (int i = 0; i < BEAT; i++) {
			long time = 0;
			int times = 0;
			for (int step = i + BEAT; step < steps; step += BEAT) {
				time += best[step];
				times++;
			}
			System.out.println(beat[i].line(i, time / 1e3 / times));
		}
		System.out.println("the ten longest");
		for (int i = 0; i < steps; i++) {
			if (best[i] >= sorted[steps - 10]) {
				System.out.println(singles[i].line(i, best[i] / 1e3));
			}
		}
		System.out.println("memory");
		System.out.print(memory.text(bytes / 1024.0 / counted, "KB"));
	}

	private static String slowSteps(final long[] best, final long slow) {
		final StringBuilder text = new StringBuilder();
		for (int i = 0; i < best.length; i++) {
			if (best[i] >= slow) {
				text.append(i).append(':').append(best[i] / 1000).append(' ');
			}
		}
		return text.toString();
	}
}
