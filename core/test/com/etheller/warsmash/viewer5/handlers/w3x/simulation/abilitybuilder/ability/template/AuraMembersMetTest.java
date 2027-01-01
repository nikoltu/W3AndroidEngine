package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.template;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

class AuraMembersMetTest {
	private final List<CUnit> around = new ArrayList<>();
	private final Set<CUnit> group = Collections.newSetFromMap(new java.util.IdentityHashMap<>());
	private final AuraMembersMet met = new AuraMembersMet();

	/** One look as the aura does it; returns how often the group was asked. */
	private int look(final Set<CUnit> enemies, final CUnit leavesMeanwhile) {
		int asked = 0;
		this.met.beginLook(this.group.size());
		for (final CUnit unit : this.around) {
			if (this.met.isNext(unit)) {
				assertTrue(this.group.contains(unit), "a unit that left counts as one of the aura");
				this.met.met(unit);
			}
			else {
				asked++;
				if (!enemies.contains(unit)) {
					this.group.add(unit);
					this.met.met(unit);
				}
			}
			if ((leavesMeanwhile != null) && (unit == this.around.get(this.around.size() / 2))) {
				leave(leavesMeanwhile);
			}
		}
		this.met.endLook(this.group.size());
		return asked;
	}

	private void leave(final CUnit unit) {
		if (this.group.remove(unit)) {
			this.met.forget();
		}
	}

	@Test
	void onlyUnitsInTheGroupAreKnownWhateverMovesJoinsAndLeaves() {
		final Random random = new Random(7);
		final Set<CUnit> enemies = new HashSet<>();
		for (int i = 0; i < 60; i++) {
			final CUnit unit = TestObjects.allocate(CUnit.class);
			this.around.add(unit);
			if ((i % 4) == 0) {
				enemies.add(unit);
			}
		}
		for (int i = 0; i < 2000; i++) {
			switch (random.nextInt(4)) {
			case 0:
				this.around.add(random.nextInt(60), this.around.remove(random.nextInt(60)));
				break;
			case 1:
				leave(this.around.get(random.nextInt(60)));
				break;
			case 2:
				look(enemies, this.around.get(random.nextInt(60)));
				break;
			default:
				look(enemies, null);
			}
		}
		look(enemies, null);
		assertTrue(look(enemies, null) <= enemies.size(), "units that stand still are asked for again");
	}

	@Test
	void unitThatLeftIsNotKnown() {
		for (int i = 0; i < 3; i++) {
			this.around.add(TestObjects.allocate(CUnit.class));
		}
		look(Collections.<CUnit>emptySet(), null);
		leave(this.around.get(1));
		this.met.beginLook(this.group.size());
		assertFalse(this.met.isNext(this.around.get(1)));
	}

	@Test
	void theGroupIsKnownAsAWholeOnlyWhileTheLookMetAllOfIt() {
		for (int i = 0; i < 40; i++) {
			this.around.add(TestObjects.allocate(CUnit.class));
		}
		assertFalse(this.met.isWhole(3));
		look(Collections.<CUnit>emptySet(), null);
		assertTrue(this.met.isWhole(40));
		for (int i = 0; i < 40; i++) {
			assertSame(this.around.get(i), this.met.get(i));
		}
		final CUnit away = this.around.remove(7);
		look(Collections.<CUnit>emptySet(), null);
		assertFalse(this.met.isWhole(this.group.size()), "one of the group was out of reach");
		this.around.add(away);
		look(Collections.<CUnit>emptySet(), null);
		assertTrue(this.met.isWhole(40));
		leave(this.around.get(3));
		assertFalse(this.met.isWhole(this.group.size()), "one left since the look");
	}

	@Test
	void theLentGroupIsInItsOwnOrderAndTheNextLookIsNotDisturbed() {
		for (int i = 0; i < 40; i++) {
			this.around.add(TestObjects.allocate(CUnit.class));
		}
		look(Collections.<CUnit>emptySet(), null);
		Collections.reverse(this.around);
		look(Collections.<CUnit>emptySet(), null);
		final CUnit[] lent = this.met.lend(this.group);
		int place = 0;
		for (final CUnit unit : this.group) {
			assertSame(unit, lent[place++]);
		}
		this.met.giveBack(place);
		assertEquals(0, look(Collections.<CUnit>emptySet(), null));
		assertTrue(this.met.isWhole(40));
	}
}
