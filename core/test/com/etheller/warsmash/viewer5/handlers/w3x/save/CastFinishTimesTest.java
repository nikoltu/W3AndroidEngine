package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CWidgetEvent;

/** When the effect and the end of a few casts come, measured on 1.29. */
class CastFinishTimesTest {
	@Test
	void aReplenishTakesEffectAtTheOrder() throws IOException {
		final Object[][] spells = { { "Arpl", OrderIds.replenishlife }, { "Arpm", OrderIds.replenishmana },
				{ "Arpb", OrderIds.replenish } };
		for (final Object[] spell : spells) {
			final String code = (String) spell[0];
			final SpellStage stage = new SpellStage(code)
					.unitType("u001", "abilList=" + code, "castpt=0.5", "castbsw=0.5", "manaN=400", "mana0=300").start();
			final CUnit statue = stage.place("u001", 0, 1000, 1000);
			stage.place("u001", 0, 1100, 1000).setLife(stage.game.game, 50);
			stage.play(2);
			stage.order(statue, code, (Integer) spell[1]);
			stage.play(60);
			assertEquals(1, stage.steps(statue, SpellStage.EFFECT).size(), code);
			assertEquals(stage.steps(statue, SpellStage.CHANNEL), stage.steps(statue, SpellStage.EFFECT), code);
			assertEquals(stage.steps(statue, SpellStage.ORDER).get(0), stage.steps(statue, SpellStage.EFFECT).get(0), 1, code);
			stage.game.close();
		}
	}

	private static final Object[][] REPLENISH = { { "Arpl", OrderIds.replenishlife }, { "Arpm", OrderIds.replenishmana },
			{ "Arpb", OrderIds.replenish } };

	private static SpellStage noTarget(final String code) throws IOException {
		return new SpellStage("Arpl", "Arpm", "Arpb", "AOws").unitType("u001", "abilList=" + code, "castpt=0.4",
				"castbsw=0.5", "manaN=400", "mana0=300").start();
	}

	private static void assertHeldAfterEffect(final double seconds, final SpellStage stage, final CUnit caster,
			final String message) {
		assertEquals(1, stage.steps(caster, SpellStage.EFFECT).size(), message);
		assertEquals(1, stage.steps(caster, SpellStage.FINISH).size(), message);
		assertEquals(seconds, stage.seconds(caster, SpellStage.EFFECT, SpellStage.FINISH), 0.051, message);
		assertEquals(seconds, stage.seconds(caster, SpellStage.EFFECT, SpellStage.ENDCAST), 0.051, message);
	}

	@Test
	void aReplenishEndsOneAndAHalfSecondsAfterItsEffect() throws IOException {
		for (final Object[] spell : REPLENISH) {
			for (final boolean saved : new boolean[] { false, true }) {
				final String code = (String) spell[0];
				final SpellStage stage = noTarget(code);
				CUnit statue = stage.place("u001", 0, 1000, 1000);
				final CUnit hurt = stage.place("u001", 0, 1100, 1000);
				hurt.setLife(stage.game.game, 50);
				stage.play(2);
				stage.order(statue, code, (Integer) spell[1]);
				stage.play(15);
				if (saved) {
					final int handle = statue.getHandleId();
					stage.reload();
					statue = stage.game.game.getUnit(handle);
				}
				stage.play(45);
				assertHeldAfterEffect(1.5, stage, statue, code + (saved ? " saved" : ""));
				stage.game.close();
			}
		}
	}

	@Test
	void aWarStompStillEndsWithItsCastersOwnBackswing() throws IOException {
		final SpellStage stage = noTarget("AOws");
		final CUnit chieftain = stage.place("u001", 0, 1000, 1000);
		stage.play(2);
		stage.order(chieftain, "AOws", OrderIds.stomp);
		stage.play(60);
		assertEquals(0.4, stage.seconds(chieftain, SpellStage.CAST, SpellStage.EFFECT), 0.051);
		assertHeldAfterEffect(0.5, stage, chieftain, "AOws");
		stage.game.close();
	}

	/** The arrow of a caster that cannot attack, so that nothing but the ordered arrow hits. */
	private static SpellStage arrow(final String code, final String... data) throws IOException {
		return new SpellStage("AHfa", code, "Adef").with(code, "Missileart=arrow.mdx").with(code, data)
				.unitType("u001", "abilList=" + code, "castpt=0.4", "castbsw=0.5", "rangeN1=600", "weapTp1=missile",
						"Missilespeed=900", "MissileHoming=1", "cool1=60")
				.unitType("u002", "weapsOn=0", "regenHP=0").start();
	}

	@Test
	void theCasterOfABlackArrowIsHeldForASecondLonger() throws IOException {
		final SpellStage stage = arrow("ANba");
		final CUnit ranger = stage.place("u001", 0, 1000, 1000);
		final CUnit foe = stage.place("u002", 1, 1400, 1000);
		stage.play(2);
		stage.order(ranger, "ANba", OrderIds.blackarrow, foe);
		stage.play(60);
		assertEquals(0.4, stage.seconds(ranger, SpellStage.CAST, SpellStage.EFFECT), 0.051);
		assertEquals(1.05, stage.seconds(ranger, SpellStage.EFFECT, SpellStage.FINISH), 0.051);
		assertEquals(1.05, stage.seconds(ranger, SpellStage.EFFECT, SpellStage.ENDCAST), 0.051);
		assertTrue(foe.getLife() < foe.getMaximumLife());
		stage.game.close();
	}

	@Test
	void aPoisonArrowOrderedByHandDoesNotPoison() throws IOException {
		final SpellStage stage = arrow("AEpa", "DataA1=10", "DataB1=4", "Dur1=10", "HeroDur1=10");
		final CUnit archer = stage.place("u001", 0, 1000, 1000);
		final CUnit foe = stage.place("u002", 1, 1400, 1000);
		stage.play(2);
		final List<Float> hurts = new ArrayList<>();
		foe.addEvent(new CWidgetEvent(null, foe, null, JassGameEventsWar3.EVENT_UNIT_DAMAGED, null) {
			@Override
			public void fire(final CWidget triggerWidget, final TriggerExecutionScope scope) {
				hurts.add(((CommonTriggerExecutionScope) scope).getDamageEvent().getDamage());
			}
		});
		stage.order(archer, "AEpa", OrderIds.poisonarrowstarg, foe);
		for (int i = 0; i < 240; i++) {
			stage.play(1);
			assertFalse(foe.getAbilities().stream().anyMatch(CBuff.class::isInstance), "marked at step " + i);
		}
		assertEquals(1, hurts.size(), hurts.toString());
		assertTrue(hurts.get(0) > 10, hurts.toString());
		// The arrows shot by themselves after it poison as before.
		archer.order(stage.game.game, OrderIds.poisonarrows, null);
		archer.order(stage.game.game, OrderIds.attack, foe);
		hurts.clear();
		stage.play(1300);
		assertTrue(hurts.size() > 5, hurts.toString());
		assertTrue(hurts.contains(0f), hurts.toString());
		stage.game.close();
	}

	@Test
	void aRiderComesApartAtTheOrder() throws IOException {
		final SpellStage stage = new SpellStage().ability("Adec", "Adec", "DataA1=x001", "DataB1=x001")
				.unitType("u001", "abilList=Adec").start();
		final CUnit rider = stage.place("u001", 0, 1000, 1000);
		stage.play(2);
		stage.order(rider, "Adec", OrderIds.decouple);
		stage.play(40);
		final List<Integer> effect = stage.steps(rider, SpellStage.EFFECT);
		assertEquals(1, effect.size());
		assertEquals(stage.steps(rider, SpellStage.CHANNEL), effect);
		assertEquals(stage.steps(rider, SpellStage.CAST), effect);
		assertEquals(stage.steps(rider, SpellStage.ENDCAST), effect);
		assertEquals(List.of(), stage.steps(rider, SpellStage.FINISH));
		assertEquals(stage.steps(rider, SpellStage.ORDER).get(0), effect.get(0), 1);
		assertTrue(rider.isDead());
		stage.game.close();
	}

	private static SpellStage devour() throws IOException {
		return new SpellStage("Adef").ability("Adev", "Adev", "Rng1=600", "DataA1=9", "targs1=ground,enemy")
				.ability("Advc", "Advc", "DataA1=1", "DataB1=5", "DataC1=9")
				.unitType("u001", "abilList=Adev,Advc").unitType("u002", "abilList=Adef", "regenHP=0").start();
	}

	@Test
	void aDevourIsOverRightAfterItsEffect() throws IOException {
		final SpellStage stage = devour();
		final CUnit kodo = stage.place("u001", 0, 1000, 1000);
		final CUnit foe = stage.place("u002", 1, 1100, 1000);
		stage.play(2);
		stage.order(kodo, "Adev", OrderIds.devour, foe);
		stage.play(40);
		assertTrue(foe.isHidden());
		assertEquals(0, stage.seconds(kodo, SpellStage.EFFECT, SpellStage.FINISH), 0.051);
		assertEquals(0, stage.seconds(kodo, SpellStage.EFFECT, SpellStage.ENDCAST), 0.051);
		stage.game.close();
	}

	@Test
	void aDevouredUnitWithDefendTellsOfUndefendAfterTheStop() throws IOException {
		final SpellStage stage = devour();
		final CUnit kodo = stage.place("u001", 0, 1000, 1000);
		final CUnit foe = stage.place("u002", 1, 1100, 1000);
		stage.play(2);
		stage.order(kodo, "Adev", OrderIds.devour, foe);
		stage.play(40);
		assertEquals(List.of(OrderIds.stop, OrderIds.undefend), stage.orders(foe, SpellStage.ORDER));
		stage.game.close();
	}
}
