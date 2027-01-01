package com.etheller.warsmash.testing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderParser;

/** The spells one test world has are those of the files, and nothing it does to them is seen by the next. */
class BehaviorsAheadTest {
	private static void assertAlike(final List<Object> first, final List<Object> second) {
		assertEquals(first.size(), second.size());
		final Map<Object, Integer> places = new IdentityHashMap<>();
		final Map<Object, Integer> otherPlaces = new IdentityHashMap<>();
		for (int i = 0; i < first.size(); i++) {
			places.put(first.get(i), i);
			otherPlaces.put(second.get(i), i);
		}
		for (int i = 0; i < first.size(); i++) {
			assertSame(first.get(i).getClass(), second.get(i).getClass());
			final List<Object> held = OwnCopy.heldBy(first.get(i));
			final List<Object> otherHeld = OwnCopy.heldBy(second.get(i));
			assertEquals(held.size(), otherHeld.size(), () -> "in a " + held);
			for (int j = 0; j < held.size(); j++) {
				if (OwnCopy.isFixed(held.get(j))) {
					assertEquals(held.get(j), otherHeld.get(j));
				}
				else {
					assertEquals(places.get(held.get(j)), otherPlaces.get(otherHeld.get(j)));
				}
			}
		}
	}

	@Test
	void eachCopyIsWhatIsInTheFilesAndSharesNothingThatCanBeChanged() {
		final List<Object> first = OwnCopy.changeable(BehaviorsAhead.copy(BehaviorsAhead.FILES));
		final List<Object> second = OwnCopy.changeable(BehaviorsAhead.copy(BehaviorsAhead.FILES));
		assertTrue(first.size() > 1000, "objects: " + first.size());
		assertAlike(OwnCopy.changeable(BehaviorsAhead.read(BehaviorsAhead.FILES)), first);
		assertAlike(first, second);
		final Map<Object, Object> all = new IdentityHashMap<>();
		first.forEach(object -> all.put(object, object));
		for (final Object object : second) {
			assertFalse(all.containsKey(object), () -> "shared: " + object.getClass());
		}
	}

	/** What a described spell takes over from has to be there as well. */
	@Test
	void aWorldHasTheSpellsItsRowsNameAndTheirParents() {
		final List<String> ids = new ArrayList<>();
		final Set<String> parents = new HashSet<>();
		String child = null;
		for (final AbilityBuilderParser behavior : BehaviorsAhead.copy(BehaviorsAhead.FILES)) {
			if (behavior.getParentId() != null) {
				child = behavior.getIds().get(0).getId();
			}
		}
		assertNotNull(child);
		for (final AbilityBuilderParser behavior : BehaviorsAhead.copy(BehaviorsAhead.FILES,
				"[Xdef]\ncode=Adef\n[" + child + "]\nlevels=1")) {
			behavior.getIds().forEach(id -> ids.add(id.getId()));
			if (behavior.getParentId() != null) {
				parents.add(behavior.getParentId());
			}
		}
		assertTrue(ids.contains("Adef") && ids.contains(child), () -> "" + ids);
		assertFalse(parents.isEmpty());
		assertTrue(ids.containsAll(parents), () -> ids + " without one of " + parents);
		assertTrue(ids.size() < 20, () -> "" + ids);
		assertEquals(List.of(), BehaviorsAhead.copy(BehaviorsAhead.FILES, "[Xdef]\ncode=Xdef"));
	}

	@Test
	void afterAChangeOfAFileItIsReadAgain(@TempDir final Path folder) throws IOException {
		final Path file = folder.resolve("spell.json");
		for (final String id : new String[] { "Aone", "Atwo" }) {
			Files.write(file, ("{\"abilityList\":[{\"ids\":[{\"id\":\"" + id + "\"}],\"type\":\"HIDDEN\"}]}").getBytes(StandardCharsets.UTF_8));
			assertEquals(id, BehaviorsAhead.copy(folder.toFile()).get(0).getIds().get(0).getId());
		}
	}
}
