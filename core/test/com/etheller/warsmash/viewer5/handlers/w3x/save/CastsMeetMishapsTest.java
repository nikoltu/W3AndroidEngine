package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.SingleOrderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;

/**
 * Every spell of the engine and of the behaviour files, with something happening to its target, its mana or the spell itself
 * in each phase of the cast. It is paid for and cools down when and only when it takes effect, its events come once and in
 * their order and always end, and the caster goes on with its next order. A seventh of all cases is played; the environment
 * variable BEHAVIOR_CASES=all plays them all, which takes about a minute and a half.
 */
class CastsMeetMishapsTest {
	enum Mishap {
		NONE, SILENCE, MANA, ABILITY_GONE, ABILITY_LEVEL, TARGET_DEAD, TARGET_REMOVED, TARGET_HIDDEN, TARGET_GIVEN, TARGET_INVULNERABLE, TARGET_IMMUNE, TARGET_UNSEEN, TARGET_FAR
	}

	enum Phase {
		WALKING, TURNING, CHANNEL_EVENT, POINT, CAST_EVENT, EFFECT_EVENT, AFTER, LATER, FINISH_EVENT, ENDCAST_EVENT
	}

	static final class Case {
		final String id;
		final Mishap mishap;
		final Phase phase;
		final boolean walks;
		final List<String> wrong = new ArrayList<>();
		final List<Integer> events = new ArrayList<>();
		String refused;
		boolean happened;
		boolean paid;
		boolean cooled;
		boolean arrived;
		/** Not for the spells that are no magic and those of items. */
		boolean silenced;
		CUnit caster;
		CWidget target;
		ContinuedGame game;
		BuiltInSpells spells;
		CAbility ability;
		StateModBuff state;
		StateModBuffType type;
		Map<String, String> before, after;
		double mana = 1000;

		Case(final String id, final Mishap mishap, final Phase phase) {
			this.id = id;
			this.mishap = mishap;
			this.phase = phase;
			this.walks = phase == Phase.WALKING;
		}

		void state(final CUnit unit, final StateModBuffType type) {
			this.type = type;
			this.state = new StateModBuff(type, 1);
			unit.addStateModBuff(this.state);
			unit.computeUnitState(this.game.game, type);
		}

		void heard(final String what) {
			final String[] words = what.split(" ");
			if (!words[0].equals("event") || !words[3].equals(String.valueOf(this.caster.getScriptHandleId()))) {
				return;
			}
			final int event = Integer.parseInt(words[1]);
			final int at = SpellStage.OF_A_CAST.indexOf(event);
			if (at < 0) {
				return;
			}
			look();
			this.events.add(at);
			if (this.phase == new Phase[] { Phase.CHANNEL_EVENT, Phase.CAST_EVENT, Phase.EFFECT_EVENT, Phase.FINISH_EVENT,
					Phase.ENDCAST_EVENT }[at]) {
				happen();
			}
		}

		void look() {
			if (this.caster.getMana() < this.mana) {
				this.paid = true;
			}
			this.cooled |= this.caster.getCooldownRemainingTicks(this.game.game, War3ID.fromString(this.id)) > 0;
		}

		void happen() {
			if (this.happened) {
				return;
			}
			this.happened = true;
			final CUnit unit = this.target instanceof CUnit ? (CUnit) this.target : null;
			switch (this.mishap) {
			case SILENCE:
				state(this.caster, StateModBuffType.DISABLE_SPELLS);
				this.silenced = this.ability.isDisabled();
				break;
			case MANA:
				look();
				this.mana = 0;
				this.caster.setMana(0);
				break;
			case ABILITY_GONE:
				this.game.call("UnitRemoveAbility", this.caster, this.ability.getAlias().getValue());
				break;
			case ABILITY_LEVEL:
				((CLevelingAbility) this.ability).setLevel(this.game.game, this.caster, 2);
				break;
			case TARGET_DEAD:
				unit.kill(this.game.game);
				break;
			case TARGET_REMOVED:
				this.game.game.removeUnit(unit);
				break;
			case TARGET_HIDDEN:
				unit.setHidden(true);
				break;
			case TARGET_GIVEN:
				unit.changeOwner(this.game.game, unit.getPlayerIndex() == 0 ? 1 : 0, true);
				break;
			case TARGET_INVULNERABLE:
				state(unit, StateModBuffType.INVULNERABLE);
				break;
			case TARGET_IMMUNE:
				state(unit, StateModBuffType.MAGIC_IMMUNE);
				break;
			case TARGET_UNSEEN:
				state(unit, StateModBuffType.INVISIBLE);
				break;
			case TARGET_FAR:
				unit.setX(2600, this.game.game.getWorldCollision(), this.game.game.getRegionManager());
				break;
			default:
				break;
			}
		}

		CWidget chosen(final int order, final CWidget... targets) {
			final BooleanAbilityTargetCheckReceiver<CWidget> check = BooleanAbilityTargetCheckReceiver.getInstance();
			for (final CWidget target : targets) {
				this.ability.checkCanTarget(this.game.game, this.caster, 0, order, false, target, check.reset());
				if (check.isTargetable()) {
					return target;
				}
			}
			return null;
		}

		void run() throws IOException {
			this.spells = new BuiltInSpells(this.id) {
				@Override
				String script() {
					return super.script() + "native UnitRemoveAbility takes unit whichUnit, integer id returns boolean\n";
				}

				@Override
				String abilities() {
					return super.abilities().replaceAll("(?m)^(?<n>[A-Za-z]+)1=(.*)$", "${n}1=$2\n${n}2=$2").replace("levels=1\n", "levels=2\n");
				}
			};
			this.game = new ContinuedGame(this.spells);
			this.game.listener = this::heard;
			this.caster = this.game.place(BuiltInSpells.CASTER, 0, this.walks ? 100 : 1000, 1000);
			final CUnit enemy = this.game.place(BehaviorSpells.PLAIN, 1, 1100, 1300);
			final CUnit friend = this.game.place(BehaviorSpells.PLAIN, 0, 1200, 1100);
			final CUnit body = this.game.place(BehaviorSpells.PLAIN, 1, 900, 1100);
			final CUnit creep = this.game.place(BehaviorSpells.PLAIN, 12, 900, 1300);
			final CUnit undead = this.game.place(BuiltInSpells.UNDEAD, 0, 800, 1000);
			final CUnit hall = this.game.place(BuiltInSpells.HALL, 0, 700, 1200);
			try {
				this.game.playTo(2);
				body.kill(this.game.game);
				this.caster.setLife(this.game.game, 4000);
				for (final CUnit unit : new CUnit[] { enemy, friend }) {
					unit.setMana(500);
					unit.setLife(this.game.game, 5000);
				}
				this.game.playTo(60);
				this.ability = BehaviorSpells.ability(this.caster, this.id);
				if (!(this.ability instanceof SingleOrderAbility) && !(this.ability instanceof AbilityBuilderActiveAbility)) {
					this.refused = "no order";
					return;
				}
				final int order = this.ability instanceof AbilityBuilderActiveAbility
						? ((AbilityBuilderActiveAbility) this.ability).getUICastOrderId()
						: ((SingleOrderAbility) this.ability).getBaseOrderId();
				this.target = chosen(order, enemy, friend, body, creep, undead, hall);
				if (this.mishap.name().startsWith("TARGET") && !(this.target instanceof CUnit)) {
					this.refused = "no target";
					return;
				}
				if ((this.mishap == Mishap.ABILITY_LEVEL) && !(this.ability instanceof CLevelingAbility)) {
					this.refused = "no level";
					return;
				}
				this.before = BehaviorSpells.state(this.caster);
				this.spells.orders.add(() -> {
					this.refused = this.target == null ? BuiltInSpells.order(this.game, this.caster, this.ability, order)
							: BuiltInSpells.order(this.game, this.caster, this.ability, order, this.target);
					this.game.order(this.caster, "CAbilityMove", OrderIds.move, 600, 700, true);
				});
				int since = 0;
				int seen = -1;
				int held = 0;
				for (int step = 61; step < 330; step++) {
					this.game.playTo(step);
					look();
					final int stage = this.events.contains(2) ? 2 : this.events.contains(0) ? 1 : 0;
					since = stage == seen ? since + 1 : 0;
					seen = stage;
					if (((stage == 0) && (since == 1) && (this.phase == Phase.TURNING || this.phase == Phase.WALKING))
							|| ((stage == 1) && (since == 3) && (this.phase == Phase.POINT))
							|| ((stage == 2) && (since == 1) && (this.phase == Phase.AFTER))
							|| ((stage == 2) && (since == 12) && (this.phase == Phase.LATER))) {
						happen();
					}
					this.arrived |= Math.hypot(this.caster.getX() - 600, this.caster.getY() - 700) < 40;
					if ((this.state != null) && (held++ == (this.mishap == Mishap.SILENCE ? 200 : 40))) {
						final CUnit unit = this.mishap == Mishap.SILENCE ? this.caster : (CUnit) this.target;
						unit.removeStateModBuff(this.state);
						unit.computeUnitState(this.game.game, this.type);
					}
				}
				this.after = this.caster.isDead() || this.caster.isRemovedFromGame() ? null : BehaviorSpells.state(this.caster);
				if (this.refused == null) {
					judge();
				}
			}
			catch (final RuntimeException | StackOverflowError exc) {
				final StringBuilder text = new StringBuilder("threw " + exc);
				for (int i = 0; i < Math.min(5, exc.getStackTrace().length); i++) {
					text.append(" < ").append(exc.getStackTrace()[i]);
				}
				this.wrong.add(text.toString());
			}
			finally {
				this.game.close();
			}
		}

		void judge() {
			final boolean effect = this.events.contains(2);
			if (!this.events.isEmpty() && (this.paid != effect) && ((this.mishap != Mishap.MANA) || this.paid)) {
				this.wrong.add(this.paid ? "paid without an effect" : "an effect without paying");
			}
			if (!this.events.isEmpty() && (this.cooled != effect) && (this.mishap != Mishap.ABILITY_GONE)) {
				this.wrong.add(this.cooled ? "cools down without an effect" : "an effect without a cooldown");
			}
			for (int i = 1; i < this.events.size(); i++) {
				if (this.events.get(i) <= this.events.get(i - 1)) {
					this.wrong.add("events out of order");
					break;
				}
			}
			if (this.events.contains(0) && !this.events.contains(4)) {
				this.wrong.add("never ends");
			}
			if ((this.after != null) && !this.arrived) {
				this.wrong.add("did not go on, " + (this.caster.getCurrentOrder() == null ? "idle"
						: "still on order " + this.caster.getCurrentOrder().getOrderId()));
			}
		}
	}

	/** What a cast tells that is stopped like a cast by another order: as far as it has come, and its end. */
	private static List<Integer> stoppedIn(final Phase phase, final List<Integer> heard) {
		switch (phase) {
		case WALKING:
		case TURNING:
			return List.of();
		case CHANNEL_EVENT:
			return List.of(0, 4);
		case CAST_EVENT:
			return List.of(0, 1, 4);
		case POINT:
			// The cast event is before or after the casting time.
			return heard.contains(1) ? List.of(0, 1, 4) : List.of(0, 4);
		default:
			return null;
		}
	}

	/** Cast in the moment of the order, so that nothing comes between its events. */
	private static final Set<String> AT_ONCE = Set.of("AEim", "AIam", "AIem", "AIim", "AIlm", "AImi", "AIrb", "AIsm", "AIxm",
			"AHds", "ANms", "AOwk", "Absk");
	/** Unstable Concoction flies its caster into the target, whatever happens to it. */
	private static final String DIVES = "Auco";

	private static final Set<String> TOLD_OVER_IN_THE_CHANNEL = Set.of("AUls", "AUwc");
	/** Gives back at once what it cost. */
	private static final Set<String> REPLENISHES = Set.of("Arpb", "Arpm");

	private static List<String> judged(final Case one, final Case plain) {
		final List<String> wrong = new ArrayList<>(one.wrong);
		wrong.removeAll(plain.wrong);
		if (REPLENISHES.contains(one.id)) {
			wrong.remove("an effect without paying");
		}
		if ((one.mishap == Mishap.TARGET_FAR) || one.id.equals(DIVES)) {
			// The caster goes after the target and casts anew.
			wrong.removeIf(what -> !what.startsWith("threw") && !what.contains("pay") && !what.contains("effect"));
		}
		if ((one.mishap == Mishap.ABILITY_GONE) && ((one.phase == Phase.AFTER) || (one.phase == Phase.LATER) || (one.phase == Phase.EFFECT_EVENT)
				|| TOLD_OVER_IN_THE_CHANNEL.contains(one.id))) {
			// The end of the channel is like a stop.
			wrong.removeIf(what -> what.startsWith("did not go on, idle"));
		}
		if (AT_ONCE.contains(one.id) || !one.happened || !plain.events.equals(List.of(0, 1, 2, 3, 4))) {
			return wrong;
		}
		final List<Integer> stopped = stoppedIn(one.phase, one.events);
		if ((one.mishap == Mishap.ABILITY_GONE) && (stopped != null) && !one.events.equals(stopped)) {
			wrong.add("without its spell it tells " + one.events);
		}
		if (one.silenced && (one.phase.ordinal() <= Phase.TURNING.ordinal()) && !one.events.isEmpty()) {
			wrong.add("silenced before the cast it tells " + one.events);
		}
		if (((one.mishap == Mishap.SILENCE) || (one.mishap == Mishap.MANA)) && (one.phase.ordinal() >= Phase.EFFECT_EVENT.ordinal())
				&& !one.events.equals(plain.events)) {
			wrong.add("after the effect it tells " + one.events);
		}
		if ((one.mishap == Mishap.MANA) && (one.phase.ordinal() < Phase.EFFECT_EVENT.ordinal()) && one.events.contains(2)) {
			wrong.add("an effect without mana");
		}
		return wrong;
	}

	@Test
	void theCasterPaysForWhatTakesEffectAndGoesOnWhateverHappens() throws IOException {
		final boolean all = "all".equals(System.getenv("BEHAVIOR_CASES"));
		final List<String> ids = new ArrayList<>(BuiltInSpells.codes());
		ids.addAll(BehaviorSpells.active());
		final Map<String, List<String>> found = new TreeMap<>();
		int cast = 0;
		int number = 0;
		for (final String id : ids) {
			final Case plain = new Case(id, Mishap.NONE, Phase.TURNING);
			plain.run();
			if ((plain.refused != null) || !plain.events.contains(2)) {
				continue;
			}
			cast++;
			for (final Mishap mishap : Mishap.values()) {
				for (final Phase phase : Phase.values()) {
					if ((mishap == Mishap.NONE) || (!all && ((number++ % 7) != 0))) {
						continue;
					}
					final Case one = new Case(id, mishap, phase);
					one.run();
					if ((one.refused != null) && one.wrong.isEmpty()) {
						continue;
					}
					for (final String wrong : judged(one, plain)) {
						found.computeIfAbsent(mishap + " " + phase + ": " + wrong, key -> new ArrayList<>()).add(id);
					}
				}
			}
		}
		assertEquals(Map.of(), found);
		assertTrue(cast >= 230, "spells: " + cast);
	}
}
