package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityGenericDoNothing;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/** Maps have a trigger for each of their spells, which hears every cast of a player and ends at its condition. */
class ManySpellTriggersTest {
	private static final JassGameEventsWar3 EFFECT = JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_EFFECT;
	private static final JassGameEventsWar3 UNIT_EFFECT = JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT;
	private static final int TRIGGERS = 200;

	private final Trigger[] triggers = new Trigger[TRIGGERS];
	private final CUnit caster = TestObjects.allocate(CUnit.class);
	private final CUnit target = TestObjects.allocate(CUnit.class);
	private final CItem item = TestObjects.allocate(CItem.class);
	private final CDestructable tree = TestObjects.allocate(CDestructable.class);
	private final AbilityPointTarget point = new AbilityPointTarget(30f, 40f);
	private final War3ID alias = War3ID.fromString("AHbz");
	private final CAbility spell = new CAbilityGenericDoNothing(this.alias, this.alias, 3);
	private CPlayer player;
	private Object expectedTarget;
	private int asked;
	private CommonTriggerExecutionScope kept;

	@BeforeEach
	void aPlayerWithManySpellTriggers() {
		this.player = TestObjects.allocate(CPlayer.class);
		TestObjects.set(this.player, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		final GlobalScope globals = new JassProgram().getGlobalScope();
		for (int i = 0; i < TRIGGERS; i++) {
			final int place = i;
			this.triggers[i] = new Trigger();
			this.triggers[i].addCondition((globalScope, triggerScope) -> {
				look(place, (CommonTriggerExecutionScope) triggerScope);
				return false;
			});
			this.player.addEvent(globals, this.triggers[i], EFFECT);
		}
		this.triggers[7].setEnabled(false);
	}

	private void look(final int place, final CommonTriggerExecutionScope scope) {
		this.asked++;
		assertSame(this.triggers[place], scope.getTriggeringTrigger());
		assertSame(this.caster, scope.getSpellAbilityUnit());
		assertSame(this.caster, scope.getTriggeringUnit());
		assertSame(this.spell, scope.getSpellAbility());
		assertSame(this.alias, scope.getSpellAbilityId());
		assertSame(this.expectedTarget == this.target ? this.target : null, scope.getSpellTargetUnit());
		assertSame(this.expectedTarget == this.item ? this.item : null, scope.getSpellTargetItem());
		assertSame(this.expectedTarget == this.tree ? this.tree : null, scope.getSpellTargetDestructable());
		assertSame(this.expectedTarget == this.point ? this.point : null, scope.getSpellTargetPoint());
		if (place == 20) {
			// as a thread that waits does
			scope.keep();
			this.kept = scope;
		}
	}

	private void cast(final Object on, final Runnable event) {
		this.expectedTarget = on;
		this.asked = 0;
		event.run();
		assertEquals(TRIGGERS - 1, this.asked);
		assertSame(this.triggers[20], this.kept.getTriggeringTrigger());
	}

	private List<Runnable> casts() {
		return Arrays.asList(
				() -> cast(this.target,
						() -> this.player.fireAbilityEffectEventsTarget(this.spell, this.caster, this.target, this.alias)),
				() -> cast(this.point,
						() -> this.player.fireAbilityEffectEventsPoint(this.spell, this.caster, this.point, this.alias)),
				() -> cast(null, () -> this.player.fireSpellEventsNoTarget(EFFECT, this.spell, this.caster)),
				() -> cast(this.point,
						() -> this.player.fireSpellEventsPointTarget(EFFECT, this.spell, this.caster, this.point)),
				() -> cast(this.target,
						() -> this.player.fireSpellEventsUnitTarget(EFFECT, this.spell, this.caster, this.target)),
				() -> cast(this.item,
						() -> this.player.fireSpellEventsItemTarget(EFFECT, this.spell, this.caster, this.item)),
				() -> cast(this.tree, () -> this.player.fireSpellEventsDestructableTarget(EFFECT, this.spell, this.caster,
						this.tree)));
	}

	@Test
	void theTriggersOfACastShareWhatTheEventTells() {
		assertShared(casts());
	}

	@Test
	void theTriggersOfTheCasterAndOfTheGameDoToo() {
		final CSimulation game = aGameWhoseTriggersHearTheCaster();
		assertShared(castsOf(game));
	}

	/** The first half of the triggers hears the unit, the other one the game, and none the player. */
	private CSimulation aGameWhoseTriggersHearTheCaster() {
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		final Map<JassGameEventsWar3, List<CGlobalEvent>> ofTheGame = new EnumMap<>(JassGameEventsWar3.class);
		TestObjects.set(game, "eventTypeToEvents", ofTheGame);
		TestObjects.set(this.player, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		TestObjects.set(game, "players", new ArrayList<>(List.of(this.player)));
		TestObjects.set(this.caster, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		final GlobalScope globals = new JassProgram().getGlobalScope();
		final List<CGlobalEvent> events = new ArrayList<>();
		for (int i = 0; i < TRIGGERS; i++) {
			if (i < (TRIGGERS / 2)) {
				this.caster.addEvent(globals, this.triggers[i], UNIT_EFFECT);
			}
			else {
				events.add(new CGlobalWidgetEvent(game, globals, this.triggers[i], UNIT_EFFECT, null));
			}
		}
		ofTheGame.put(UNIT_EFFECT, events);
		return game;
	}

	private List<Runnable> castsOf(final CSimulation game) {
		return Arrays.asList(
				() -> cast(null, () -> this.caster.fireSpellEventsNoTarget(game, UNIT_EFFECT, this.spell)),
				() -> cast(this.point,
						() -> this.caster.fireSpellEventsPointTarget(game, UNIT_EFFECT, this.spell, this.point)),
				() -> cast(this.target,
						() -> this.caster.fireSpellEventsUnitTarget(game, UNIT_EFFECT, this.spell, this.target)),
				() -> cast(this.item,
						() -> this.caster.fireSpellEventsItemTarget(game, UNIT_EFFECT, this.spell, this.item)),
				() -> cast(this.tree, () -> this.caster.fireSpellEventsDestructableTarget(game, UNIT_EFFECT, this.spell,
						this.tree)));
	}

	private static void assertShared(final List<Runnable> casts) {
		for (final Runnable cast : casts) {
			cast.run();
			final long bytes = AllocatedBytes.perRun(cast);
			assertTrue(bytes < 16_000, "a cast of " + TRIGGERS + " triggers takes " + bytes);
		}
	}

	public static void main(final String[] args) {
		final ManySpellTriggersTest test = new ManySpellTriggersTest();
		test.aPlayerWithManySpellTriggers();
		print("of the player", test.casts());
		print("of the unit and the game", test.castsOf(test.aGameWhoseTriggersHearTheCaster()));
	}

	private static void print(final String whose, final List<Runnable> casts) {
		long best = Long.MAX_VALUE;
		for (int round = 0; round < 5; round++) {
			final long start = System.nanoTime();
			for (int i = 0; i < 3000; i++) {
				for (final Runnable cast : casts) {
					cast.run();
				}
			}
			best = Math.min(best, (System.nanoTime() - start) / (3000 * casts.size()));
		}
		System.out.println("a cast with " + TRIGGERS + " triggers " + whose + ": " + best + " ns, "
				+ AllocatedBytes.perRun(casts.get(0)) + " bytes");
	}
}
