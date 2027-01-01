package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.SingleOrderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/**
 * Every spell of the engine and of the behaviour files at every kind of target: the game goes on the same from saves made
 * in the cast, right after the effect and while missiles, channels and buffs last. One case in several is played; the
 * environment variable BEHAVIOR_CASES=all plays them all, ODD_ONLY those whose name matches it.
 */
class SpellsAtEveryTargetSavedTest {
	private static final int CHANGED = 3;
	private static final int ORDERED = 60;
	private static final int END = 170;
	private static final int SLOTS = 8;
	private static final int[] SAVED = { 62, 70, 76, 90, 115 };
	/** Shares no factor with the number of kinds, so that every kind and every spell has its turn. */
	private static final int ONE_IN = 43;

	enum Kind {
		GROUND, AIR, HERO, RESISTANT, MACHINE, BUILDING, WARD, ILLUSION, SUMMONED, ETHEREAL, INVULNERABLE, IMMUNE, SLEEPING, BURROWED
	}

	private static final class Case {
		private final String id;
		private final Kind kind;

		private Case(final String id, final Kind kind) {
			this.id = id;
			this.kind = kind;
		}

		@Override
		public String toString() {
			return this.id + " " + this.kind;
		}
	}

	private static final class Told extends BehaviorSpells {
		private final List<Case> cases;
		private final int[][] handles = new int[SLOTS][];
		private int ordered;

		private Told(final List<Case> cases) {
			super(java.util.stream.Stream.concat(cases.stream().map(one -> one.id), java.util.stream.Stream.of("Abur"))
					.sorted().toArray(String[]::new));
			this.cases = cases;
		}

		private static float x(final int i) {
			return 500 + ((i % 4) * 950);
		}

		private static float y(final int i) {
			return 500 + ((i / 4) * 1200);
		}

		@Override
		String units() {
			final StringBuilder text = new StringBuilder(super.units());
			text.append(type("t0ai", "movetp=fly", "moveHeight=200", "targType=air")).append(type("t0re", "abilList=Arsk"))
					.append(type("t0wa", "type=ward", "targType=ward")).append(type("t0su", "type=summoned"))
					.append(type("t0bu", "abilList=Ab0r")).append(type("t0bf", "abilList=Ab0r"));
			for (int i = 0; i < this.cases.size(); i++) {
				final String id = this.cases.get(i).id;
				text.append(type("vc0" + i, "abilList=" + id + (id.matches("Adev|ACdv") ? ",Advc" : ""), "acquire=0",
						"propWin=180", "castpt=0.2", "castbsw=0.2"));
			}
			return text.toString();
		}

		@Override
		String destructables() {
			return super.destructables() + "[xt01]\nHP=50\ntargType=tree\npathTex=own4\n";
		}

		@Override
		String abilities() {
			final StringBuilder text = new StringBuilder(super.abilities());
			text.append("[Advc]\ncode=Advc\nlevels=1\nDataA1=1\n[Arsk]\ncode=Arsk\nlevels=1\n[Ab0r]\ncode=Abur\nlevels=1\n"
					+ "DataA1=t0bu\nDataB1=0\nUnitID1=t0bf\nDur1=0\nHeroDur1=0\n");
			for (final Case one : this.cases) {
				if (!KINDS.containsKey(one.id) && (text.indexOf("\n[" + one.id + "]\n") < 0)) {
					text.append(BuiltInSpells.row(one.id).replace("Cast1=0", "Cast1=0.3"));
				}
			}
			return text.toString().replace("Missilespeed=900", "Missilespeed=300");
		}

		private static String typeOf(final Kind kind) {
			switch (kind) {
			case AIR:
				return "t0ai";
			case HERO:
				return HERO;
			case RESISTANT:
				return "t0re";
			case MACHINE:
				return MACHINE;
			case BUILDING:
				return BUILDING;
			case WARD:
				return "t0wa";
			case SUMMONED:
				return "t0su";
			case IMMUNE:
				return IMMUNE;
			case BURROWED:
				return "t0bf";
			default:
				return PLAIN;
			}
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			super.before(step, game);
			for (int i = 0; i < this.cases.size(); i++) {
				final Kind kind = this.cases.get(i).kind;
				if (step == 1) {
					final CUnit caster = game.place("vc0" + i, 0, x(i), y(i));
					final CUnit target = game.place(typeOf(kind), 1, x(i) + 220, y(i));
					final CUnit friend = game.place(PLAIN, 0, x(i) + 100, y(i) + 220);
					this.handles[i] = new int[] { caster.getHandleId(), target.getHandleId(), friend.getHandleId() };
				}
				else if (step == CHANGED) {
					change(game, game.game.getUnit(this.handles[i][1]), kind);
				}
				else if (step == ORDERED) {
					order(game, i);
				}
			}
		}

		private static void change(final ContinuedGame game, final CUnit target, final Kind kind) {
			target.setLife(game.game, 4000);
			target.setMana(300);
			switch (kind) {
			case ILLUSION:
				target.makeIllusion(game.game, 0.5f, 2f, War3ID.fromString("BIil"));
				break;
			case ETHEREAL:
				MissilesMeetChangesTest.mark(game, target, StateModBuffType.ETHEREAL);
				break;
			case SLEEPING:
				MissilesMeetChangesTest.mark(game, target, StateModBuffType.SLEEPING);
				break;
			case INVULNERABLE:
				target.setInvulnerable(game.game, true);
				break;
			case BURROWED:
				game.order(target, "Ab0r", OrderIds.burrow, false);
				break;
			default:
				break;
			}
		}

		private void order(final ContinuedGame game, final int i) {
			final CUnit caster = game.game.getUnit(this.handles[i][0]);
			final CUnit target = game.game.getUnit(this.handles[i][1]);
			if ((caster == null) || (target == null)) {
				return;
			}
			caster.setMana(500);
			final CAbility ability = ability(caster, this.cases.get(i).id);
			final int order = ability instanceof AbilityBuilderActiveAbility
					? ((AbilityBuilderActiveAbility) ability).getUICastOrderId()
					: ability instanceof SingleOrderAbility ? ((SingleOrderAbility) ability).getBaseOrderId() : 0;
			if ((order != 0) && (BuiltInSpells.orderAt(game, caster, ability, order, x(i) + 220, y(i), target) == null)) {
				this.ordered++;
			}
		}
	}

	private static List<Case> cases() throws IOException {
		final List<String> ids = new ArrayList<>(BuiltInSpells.codes());
		ids.addAll(BehaviorSpells.active());
		ids.removeAll(Arrays.asList("AInv", "Advc", "Arsk"));
		final List<Case> cases = new ArrayList<>();
		for (final String id : new TreeSet<>(ids)) {
			for (final Kind kind : Kind.values()) {
				cases.add(new Case(id, kind));
			}
		}
		final String only = System.getenv("ODD_ONLY");
		if (only != null) {
			cases.removeIf(one -> !one.toString().matches(only));
			return cases;
		}
		if ("all".equals(System.getenv("BEHAVIOR_CASES"))) {
			return cases;
		}
		final List<Case> some = new ArrayList<>();
		for (int i = 0; i < cases.size(); i += ONE_IN) {
			some.add(cases.get(i));
		}
		return some;
	}

	@Test
	void theGameGoesOnTheSame() throws IOException {
		final List<Case> cases = cases();
		final StringBuilder wrong = new StringBuilder();
		int ordered = 0;
		for (int from = 0; from < cases.size(); from += SLOTS) {
			final Told told = new Told(cases.subList(from, Math.min(from + SLOTS, cases.size())));
			String faults;
			try {
				faults = ContinuedGame.differencesSavedAt(told, END, SAVED);
			}
			catch (final RuntimeException | StackOverflowError exc) {
				faults = "threw " + exc + " at " + exc.getStackTrace()[0];
			}
			if (!faults.isEmpty()) {
				wrong.append(told.cases).append(": ").append(faults).append('\n');
			}
			ordered += told.ordered;
		}
		assertEquals("", wrong.toString());
		assertTrue((System.getenv("ODD_ONLY") != null) || (ordered >= cases.size()), "orders given: " + ordered);
	}
}
