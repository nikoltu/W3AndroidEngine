package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Two states one on the other on a unit with an order: what it does meanwhile, and what it goes on with after. */
class StatesOnAnOrderTest extends StatesWorld {
	private static final State[] STATES = { State.STUNNED, State.ASLEEP, State.HEXED, State.ENSNARED, State.CYCLONED, State.BANISHED, State.SILENCED,
			State.INVISIBLE, State.IMMUNE, State.PAUSED };
	private static final Set<State> HOLDING = EnumSet.of(State.STUNNED, State.ASLEEP, State.ENSNARED, State.CYCLONED, State.PAUSED);
	private static final Set<State> UNARMING = EnumSet.of(State.HEXED, State.BANISHED, State.SILENCED);
	private static final int FIRST = 12;
	private static final int SECOND = 28;
	private static final int END = 330;

	private static final class Case {
		private final State first;
		private final State second;
		private final boolean firstEndsFirst;
		private int unit;
		private int target;
		private float x;
		private int arrived;
		private int lastHit;
		private final StringBuilder wrong = new StringBuilder();
		private float y;

		Case(final State first, final State second, final boolean firstEndsFirst) {
			this.first = first;
			this.second = second;
			this.firstEndsFirst = firstEndsFirst;
		}

		float seconds(final boolean second) {
			return second ? (this.firstEndsFirst ? 4 : 1.5f) : this.firstEndsFirst ? 1.7f : 4.5f;
		}

		int end(final boolean second) {
			if (!second && (this.first == State.ASLEEP) && (this.second == State.STUNNED)) {
				// the damage of the bolt wakes it
				return SECOND;
			}
			if (!second && (this.first == State.HEXED) && (this.second == State.PAUSED)) {
				// the changed form waits for the pause to end
				return FIRST + (int) ((seconds(false) + seconds(true)) * 20);
			}
			return (second ? SECOND : FIRST) + (int) (seconds(second) * 20);
		}

		/**
		 * Whether the second one comes on the unit at all: nothing reaches one in the air, no magic an immune one, and no
		 * enemy one it cannot see.
		 */
		boolean secondLands() {
			if (this.first == State.INVISIBLE) {
				return (this.second == State.PAUSED) || (this.second == State.IMMUNE);
			}
			return (this.second == State.PAUSED) || ((this.first != State.CYCLONED) && ((this.first != State.IMMUNE) || (this.second == State.ENSNARED)));
		}

		/** Surely in one of the states: not in the steps in which it comes and goes. */
		boolean is(final Set<State> states, final int step) {
			return (states.contains(this.first) && (step > (FIRST + 3)) && (step < (end(false) - 1)))
					|| (states.contains(this.second) && secondLands() && (step > (SECOND + 3)) && (step < (end(true) - 1)));
		}

		boolean arrivedBeforeTheEndOfHex() {
			return has(State.HEXED) && (this.arrived <= (end(this.second == State.HEXED) + 1));
		}

		private boolean has(final State state) {
			return (this.first == state) || ((this.second == state) && secondLands());
		}

		/**
		 * The end of Hex ends an order. An attack goes as soon as the unit is without a weapon, and one that turns
		 * invisible on its way does not strike in the end.
		 */
		boolean keepsOrder(final boolean attack) {
			if (has(State.HEXED)) {
				return false;
			}
			if (!attack) {
				return true;
			}
			return !has(State.SILENCED) && !has(State.BANISHED);
		}
	}

	private static String alias(final int i, final boolean second) {
		return String.format(second ? "Z%03d" : "Y%03d", i);
	}

	private static BehaviorSpells told(final List<Case> cases) {
		return new BehaviorSpells(DESCRIBED) {
			@Override
			String units() {
				final StringBuilder text = new StringBuilder(super.units()).append(casterTypes())
						.append(type("aim0", "weapsOn=0", "spd=0", "movetp="));
				for (int i = 0; i < cases.size(); i++) {
					final List<String> own = new ArrayList<>(List.of("Xblo"));
					text.append(type(String.format("t%03d", i), "abilList=" + String.join(",", own), "acquire=0", "manaN=100", "mana0=100"));
				}
				return text.toString().replace("regenHP=0.25", "regenHP=0");
			}

			@Override
			String abilities() {
				final StringBuilder text = new StringBuilder(super.abilities());
				for (int i = 0; i < cases.size(); i++) {
					final Case one = cases.get(i);
					for (final boolean second : new boolean[] { false, true }) {
						final State state = second ? one.second : one.first;
						if (state.code != null) {
							text.append(row(alias(i, second), state, one.seconds(second), String.format("t%03d", i), String.format("t%03d", i)));
						}
					}
				}
				return text + "[Xblo]\ncode=Ablo\nlevels=1\nCast1=0\nCool1=0\nCost1=0\nRng1=500\nDur1=0.2\nHeroDur1=0.2\nBuffID1=Bblo\n" + ALL;
			}
		};
	}

	/** Plays the cases to the end, each unit with its order, and says what went against the rules. */
	private void play(final List<Case> cases, final boolean attack, final StringBuilder text) throws IOException {
		this.casters.clear();
		newWorld(told(cases));
		for (int step = 4; step < END; step++) {
			for (int i = 0; i < cases.size(); i++) {
				act(cases.get(i), i, step, attack);
			}
			steps(1);
			for (final Case one : cases) {
				look(one, step);
			}
		}
		for (final Case one : cases) {
			final boolean goesOn = attack ? one.lastHit > (END - 40) : one.arrived > 0;
			if ((!attack && one.arrivedBeforeTheEndOfHex()) || (attack && one.has(State.INVISIBLE))) {
				continue;
			}
			if (goesOn != one.keepsOrder(attack)) {
				one.wrong.append(goesOn ? " went on" : " did not go on, at " + one.x);
			}
			if (one.wrong.length() > 0) {
				text.append(attack ? "attack " : "move ").append(one.first).append('+').append(one.second).append(one.firstEndsFirst ? ", first ends first:"
						: ", first ends last:").append(one.wrong).append('\n');
			}
		}
	}

	private void act(final Case one, final int i, final int step, final boolean attack) {
		if (step == 4) {
			one.y = 300 + (i * 220);
			one.x = 500;
			one.unit = this.world.place(String.format("t%03d", i), 0, 500, one.y).getHandleId();
			if (attack) {
				one.target = this.world.place("aim0", 1, 1100, one.y).getHandleId();
			}
		}
		final CUnit unit = unit(one.unit);
		if (step == 8) {
			if (attack) {
				unit.order(this.world.game, new COrderTargetWidget(0, unit.getFirstAbilityOfType(CAbilityAttack.class).getHandleId(), OrderIds.attack,
						one.target, false), false);
			}
			else {
				unit.order(this.world.game, new COrderTargetPoint(0, unit.getFirstAbilityOfType(CAbilityMove.class).getHandleId(), OrderIds.move,
						new AbilityPointTarget(1700, one.y), false), false);
			}
		}
		if (step == FIRST) {
			give(one.first, alias(i, false), unit, 0, null, -100);
		}
		if (step == SECOND) {
			give(one.second, alias(i, true), unit, 0, null, 100);
		}
		if (((one.first == State.PAUSED) && (step == one.end(false))) || ((one.second == State.PAUSED) && (step == one.end(true)))) {
			unit.pauseByScript(false, this.world.game);
		}
	}

	private void look(final Case one, final int step) {
		final CUnit unit = unit(one.unit);
		if ((Math.abs(unit.getX() - one.x) > 0.5f) && one.is(HOLDING, step)) {
			one.wrong.append(" moved").append(step);
		}
		one.x = unit.getX();
		if ((one.arrived == 0) && (one.x > 1670)) {
			one.arrived = step;
		}
		final CUnit target = one.target == 0 ? null : unit(one.target);
		if ((target != null) && (target.getLife() < (target.getMaximumLife() - 2))) {
			if (one.is(HOLDING, step) || one.is(UNARMING, step)) {
				one.wrong.append(" struck").append(step);
			}
			one.lastHit = step;
			target.setLife(this.world.game, target.getMaximumLife());
		}
	}

	private void everyPair(final boolean attack) throws IOException {
		final StringBuilder text = new StringBuilder();
		final List<Case> cases = new ArrayList<>();
		for (final State first : STATES) {
			for (final State second : STATES) {
				if (first != second) {
					cases.add(new Case(first, second, true));
					cases.add(new Case(first, second, false));
				}
			}
		}
		for (int from = 0; from < cases.size(); from += 12) {
			play(cases.subList(from, Math.min(cases.size(), from + 12)), attack, text);
		}
		assertEquals("", text.toString());
	}

	@Test
	void aUnitOnItsWayStandsWhileOneOfTwoStatesHoldsItAndGoesOnAfterBoth() throws IOException {
		everyPair(false);
	}

	@Test
	void anAttackerStrikesOnlyWhenBothStatesLetIt() throws IOException {
		everyPair(true);
	}
}
