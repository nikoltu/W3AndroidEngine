package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.AbilityGenericSingleIconPassiveAbility;

/** Which abilities of a unit are called each step, and in what order, while the calls give and take abilities. */
class SteppingAbilitiesTest extends SimulationTestWorld {
	private final List<String> called = new ArrayList<>();
	private CUnit unit;
	private int sizeBefore;

	/** An ability whose own onTick does nothing, as the class it extends. */
	private static class Idle extends AbilityGenericSingleIconPassiveAbility {
		Idle(final int handleId) {
			super(War3ID.fromString("Asal"), War3ID.fromString("Asal"), handleId);
		}
	}

	private final class Noting extends Idle {
		private final String name;
		private Runnable then = () -> {
		};

		Noting(final String name, final int handleId) {
			super(handleId);
			this.name = name;
		}

		@Override
		public void onTick(final CSimulation game, final CUnit unit) {
			SteppingAbilitiesTest.this.called.add(this.name);
			this.then.run();
		}
	}

	@BeforeEach
	void aUnit() {
		this.unit = create(GNOLL, OWNER, 2560, 2560);
	}

	private Noting give(final String name) {
		final Noting ability = new Noting(name, this.game.getHandleIdAllocator().createId());
		this.unit.add(this.game, ability);
		return ability;
	}

	private String step() {
		this.called.clear();
		this.unit.update(this.game);
		return String.join(" ", this.called);
	}

	@Test
	void theLastOneIsCalledFirstAndOneThatDoesNothingIsNotKept() {
		give("a");
		this.unit.add(this.game, new Idle(this.game.getHandleIdAllocator().createId()));
		give("b");
		assertEquals("b a", step());
		assertEquals(2, this.unit.getSteppingAbilities(this.game).length);
		assertEquals("b a", step());
	}

	@Test
	void oneTakenAwayInTheStepIsNotCalledAnyMore() {
		final Noting a = give("a");
		give("b");
		final Noting c = give("c");
		c.then = () -> {
			if (this.unit.getAbilities().contains(a)) {
				this.unit.remove(this.game, a);
			}
		};
		assertEquals("c b", step());
		assertEquals("c b", step());
	}

	@Test
	void oneGivenInTheStepIsCalledFromTheNextOn() {
		final Noting a = give("a");
		give("b");
		a.then = () -> {
			if (this.unit.getAbilities().size() == this.sizeBefore) {
				give("new");
			}
		};
		this.sizeBefore = this.unit.getAbilities().size();
		assertEquals("b a", step());
		assertEquals("new b a", step());
	}

	/** The mark takes the call away, so nothing may be in a method that has it. */
	@Test
	void everyMarkedMethodIsEmpty() throws IOException {
		final Pattern marked = Pattern.compile("@NothingEachStep\\s+public void onTick\\([^)]*\\)\\s*\\{([^}]*)\\}");
		int found = 0;
		final List<Path> files;
		try (Stream<Path> all = Files.walk(Paths.get("src"))) {
			files = all.filter(path -> path.toString().endsWith(".java")).collect(Collectors.toList());
		}
		for (final Path path : files) {
			final String text = new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
			final int marks = text.split("\\s@NothingEachStep\\s", -1).length - 1;
			final Matcher matcher = marked.matcher(text);
			int empty = 0;
			while (matcher.find()) {
				assertEquals("", matcher.group(1).trim(), path.toString());
				empty++;
			}
			assertEquals(marks, empty, path.toString());
			found += empty;
		}
		assertTrue(found > 40, found + " marked");
	}
}
