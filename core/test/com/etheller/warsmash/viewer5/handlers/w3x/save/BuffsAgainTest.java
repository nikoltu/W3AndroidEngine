package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** What a unit has while the same buff comes to it a second time, from the same caster or another, for longer or shorter. */
class BuffsAgainTest extends LifeWorld {
	/** The second level and the other ability last twice as long. */
	private static final float SHORT = 4;
	private static final float LONG = 8;
	/** They stun or slow by a buff that each cast has once on the unit, whatever its level. */
	private static final List<String> ONE_FOR_ALL_LEVELS = Arrays.asList("AOws", "AIob", "Afra");
	/** The slow of the second cast is strong again while that of the first wears off; a hallowed ground gives and takes by itself. */
	private static final List<String> WEARS_OFF = Arrays.asList("AEsh", "AHgh");

	private enum Way {
		SAME, ANOTHER, LONGER_LEVEL, SHORTER_LEVEL, LONGER_ABILITY, SHORTER_ABILITY
	}

	/** What the unit had at one time. */
	private static final class Seen {
		private float longest;
		private String stats;
	}

	private final Seen before = new Seen();
	private final Seen after = new Seen();

	private static final class Told extends World {
		Told(final List<String> ids) {
			super(ids, SHORT);
		}

		@Override
		void write(final StringBuilder text, final String id, final String code, final int... numbers) {
			super.write(text, id, code, numbers);
			if (id.startsWith("Z")) {
				text.append("Dur1=" + LONG + "\nHeroDur1=" + LONG + "\n");
			}
			text.append("Dur2=" + LONG + "\nHeroDur2=" + LONG + "\nCool1=0\nCool2=0\n");
		}
	}

	private void see(final Seen seen, final CUnit unit) {
		seen.longest = 0;
		for (final CBuff buff : buffs(unit)) {
			seen.longest = Math.max(seen.longest, buff.getDurationRemaining(this.world.game, unit));
		}
		seen.stats = "speed " + unit.getSpeed() + " armor " + TestObjects.get(TestObjects.get(unit, "defenseState"), "currentDefense") + " damage "
				+ unit.getUnitSpecificAttacks().get(0).getMinDamageDisplay() + " rate " + unit.getUnitSpecificAttacks().get(0).getTotalAttackSpeedPercent();
	}

	private List<String> ids() throws Throwable {
		newWorld(new ArrayList<>(BehaviorSpells.KINDS.keySet()));
		final TreeSet<String> ids = new TreeSet<>();
		for (final Object id : ((Map<?, ?>) TestObjects.get(this.world.game.getAbilityData(), "codeToAbilityTypeDefinition")).keySet()) {
			if (((War3ID) id).asStringValue().startsWith("A")) {
				ids.add(((War3ID) id).asStringValue());
			}
		}
		return new ArrayList<>(ids);
	}

	/** False if the ability gives no buff to the enemy it is used on. */
	private boolean play(final String id, final Way way) throws Throwable {
		final CUnit first = this.world.place("Xh01", 0, 600, 600);
		final CUnit second = this.world.place("Xh01", 0, 600, 700);
		final CUnit target = this.world.place("x001", 1, 800, 600);
		final CAbility one = add(first, War3ID.fromString(way == Way.SHORTER_ABILITY ? twin(id) : id));
		final CAbility two = add(second, War3ID.fromString(way == Way.LONGER_ABILITY ? twin(id) : id));
		setLevel(first, one, way == Way.SHORTER_LEVEL ? 2 : 1);
		setLevel(second, two, way == Way.LONGER_LEVEL ? 2 : 1);
		if (!cast(first, one, target)) {
			first.order(this.world.game, OrderIds.attack, target);
		}
		for (int i = 0; (i < 60) && buffs(target).isEmpty(); i++) {
			steps(1);
		}
		if (buffs(target).isEmpty()) {
			clear("");
			return false;
		}
		if (way != Way.SAME) {
			first.pauseByScript(true, this.world.game);
		}
		else {
			first.order(this.world.game, OrderIds.stop, null);
		}
		steps(30);
		see(this.before, target);
		final CUnit by = way == Way.SAME ? first : second;
		if (!cast(by, way == Way.SAME ? one : two, target)) {
			by.order(this.world.game, OrderIds.attack, target);
		}
		steps(20);
		see(this.after, target);
		clear("");
		// What was cast on the ground may still come down.
		steps(60);
		return true;
	}

	@Test
	void theLongerOfTwoEqualStunsAndSlowsCounts() throws Throwable {
		newWorld(new Told(ONE_FOR_ALL_LEVELS));
		for (final String id : ONE_FOR_ALL_LEVELS) {
			for (final Way way : Way.values()) {
				assertTrue(play(id, way), id);
				final String name = id + " " + way + " " + this.before.longest + " " + this.after.longest;
				if (way.name().startsWith("LONGER")) {
					assertTrue(this.after.longest > SHORT, name);
				}
				else if (way.name().startsWith("SHORTER")) {
					assertEquals(this.before.longest - 1, this.after.longest, 0.01f, name);
				}
				else {
					assertTrue((this.after.longest > (this.before.longest - 1)) && (this.after.longest <= SHORT), name);
				}
			}
		}
	}

	@Test
	void aShorterBuffNeverRenewsALongerAndTheSameTwiceIsNotStronger() throws Throwable {
		final List<String> ids = ids();
		final StringBuilder wrong = new StringBuilder();
		final Told told = new Told(ids);
		newWorld(told);
		int giving = 0;
		for (final String id : ids) {
			for (final Way way : new Way[] { Way.ANOTHER, Way.SHORTER_LEVEL, Way.SHORTER_ABILITY }) {
				if (this.uses > 40) {
					newWorld(told);
				}
				if (!play(id, way)) {
					break;
				}
				giving += way == Way.ANOTHER ? 1 : 0;
				if ((way == Way.ANOTHER) && (this.before.longest > 1) && !WEARS_OFF.contains(id)
						&& !this.after.stats.equals(this.before.stats)) {
					wrong.append(id).append(' ').append(this.before.stats).append(" -> ").append(this.after.stats).append('\n');
				}
				if ((way != Way.ANOTHER) && (this.after.longest > Math.max(SHORT, this.before.longest))) {
					wrong.append(id).append(' ').append(way).append(' ').append(this.before.longest).append(" -> ").append(this.after.longest).append('\n');
				}
			}
		}
		assertEquals("", wrong.toString());
		assertTrue(giving >= 80, "buffs of " + giving + " abilities");
	}
}
