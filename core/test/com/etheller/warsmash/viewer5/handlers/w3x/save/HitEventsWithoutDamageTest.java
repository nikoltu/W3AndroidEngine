package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStun;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CWidgetEvent;

/** The damaged events with no damage that spells and blows raise beside their real ones, measured on 1.29. */
class HitEventsWithoutDamageTest {
	private static final String CASTER = "u001";
	private static final String FOE = "u002";
	private static final String[] ALL = { "Rng1=900", "Area1=300", "Cool1=1", "Cost1=5", "Dur1=2", "HeroDur1=2", "BuffID1=B001",
			"targs1=ground,enemy,friend,neutral,self,organic,mechanical" };

	private final List<Integer> steps = new ArrayList<>();
	private SpellStage stage;
	private CUnit caster;
	private String weapon = "missile";

	private void start(final String id, final String code, final String parent, final String... data) throws IOException {
		final List<String> fields = new ArrayList<>(List.of(ALL));
		fields.addAll(List.of(data));
		this.stage = (parent == null ? new SpellStage() : new SpellStage(code, parent)).unitType(CASTER, "abilList=" + id, "castpt=0.3", "castbsw=0.5", "rangeN1=600",
				"weapTp1=" + this.weapon, "Missilespeed=900", "MissileHoming=1").unitType(FOE, "weapsOn=0", "regenHP=0")
				.unitType("u003", "weapsOn=0", "abilList=" + code)
				.ability(id.equals(code) && (parent != null) ? "Axxx" : id, code, fields.toArray(new String[0]));
		if (id.equals(code) && (parent != null)) {
			this.stage.with(code, fields.toArray(new String[0]));
		}
		this.stage.start();
		this.caster = this.stage.place(CASTER, 0, 1000, 1000);
	}

	private List<Float> heard(final int player, final float x, final float y) {
		final CUnit unit = this.stage.place(FOE, player, x, y);
		return heard(unit);
	}

	private List<Float> heard(final CUnit unit) {
		final List<Float> hurts = new ArrayList<>();
		unit.addEvent(new CWidgetEvent(null, unit, null, JassGameEventsWar3.EVENT_UNIT_DAMAGED, null) {
			@Override
			public void fire(final CWidget triggerWidget, final TriggerExecutionScope scope) {
				hurts.add(((CommonTriggerExecutionScope) scope).getDamageEvent().getDamage());
				HitEventsWithoutDamageTest.this.steps.add(HitEventsWithoutDamageTest.this.stage.now());
			}
		});
		return hurts;
	}

	private int effect() {
		return this.stage.steps(this.caster, SpellStage.EFFECT).get(0);
	}

	@Test
	void aDispelTellsEveryUnitOfAnotherPlayerItHits() throws IOException {
		final Object[][] spells = { { "Adis", "Adis", OrderIds.dispel, 1 }, { "Adsm", "Adis", OrderIds.dispel, 1 },
				{ "Adtn", "Adtn", OrderIds.detonate, 1 }, { "APdi", "AIdi", OrderIds.itemdispelaoe, 1 },
				{ "Adch", "Adch", OrderIds.disenchant, 0 } };
		for (final Object[] spell : spells) {
			this.steps.clear();
			start((String) spell[0], (String) spell[1], "Adis", "DataA1=0", "DataB1=300");
			final List<Float> first = heard(1, 1300, 1000);
			final List<Float> second = heard(1, 1300, 1100);
			final List<Float> own = heard(0, 1300, 900);
			final List<Float> away = heard(1, 2000, 2000);
			this.stage.play(2);
			this.stage.order(this.caster, (String) spell[0], (Integer) spell[2], 1300, 1000);
			this.stage.play(60);
			final List<Float> one = spell[3].equals(1) ? List.of(0f) : List.of();
			assertEquals(List.of(one, one, List.of(), List.of()), List.of(first, second, own, away), (String) spell[0]);
			for (final int step : this.steps) {
				assertEquals(effect(), step, 1, (String) spell[0]);
			}
			this.stage.game.close();
		}
	}

	private void onAUnit(final String id, final String code, final int order, final String... data) throws IOException {
		for (final int player : new int[] { 1, 0 }) {
			this.steps.clear();
			start(id, code, code.equals("Aams") ? null : code, data);
			final CUnit target = this.stage.place(FOE, player, 1300, 1000);
			final List<Float> hurts = heard(target);
			final List<Float> beside = heard(1, 1300, 1100);
			this.stage.play(2);
			this.stage.order(this.caster, id, order, target);
			this.stage.play(60);
			assertEquals(player == 1 ? List.of(0f, 0f) : List.of(), hurts, id);
			assertEquals(List.of(), beside, id);
			for (final int step : this.steps) {
				assertEquals(effect(), step, 1, id);
			}
			this.stage.game.close();
		}
	}

	@Test
	void anEnemyUnderAbolishMagicIsToldTwice() throws IOException {
		for (final String id : new String[] { "Aadm", "ACdm", "ACd2" }) {
			onAUnit(id, "Aadm", OrderIds.autodispel, "DataA1=0", "DataB1=0");
		}
	}

	@Test
	void anEnemyUnderAnAntiMagicShellIsToldTwice() throws IOException {
		for (final String id : new String[] { "Aams", "Aam2", "ACam" }) {
			onAUnit(id, "Aams", OrderIds.antimagicshell, "DataA1=0", "DataB1=0", "DataC1=300");
			onAUnit(id, "Aams", OrderIds.antimagicshell, "DataA1=0", "DataB1=0.5", "DataC1=0");
		}
	}

	@Test
	void anImpaledUnitIsToldTwiceTwoSecondsAfterTheDamage() throws IOException {
		start("AUim", "AUim", "AUim", "Area1=250", "DataA1=600", "DataB1=0.5", "DataC1=75", "DataD1=1", "Dur1=2");
		final List<Float> near = heard(1, 1200, 1000);
		final List<Integer> all = new ArrayList<>();
		final List<Float> far = heard(1, 1500, 1000);
		final List<Float> own = heard(0, 1300, 1000);
		this.stage.play(2);
		this.stage.order(this.caster, "AUim", OrderIds.impale, 1600, 1000);
		this.stage.play(120);
		assertEquals(3, near.size(), near.toString());
		assertTrue(near.get(0) > 0);
		assertEquals(List.of(0f, 0f), near.subList(1, 3));
		assertEquals(near, far);
		assertEquals(own.isEmpty() ? List.of() : own.subList(0, 1), own);
		// Damage, damage, and each unit's two, 2 s after its own damage.
		all.addAll(this.steps);
		if (!own.isEmpty()) {
			all.remove(1);
		}
		assertEquals(List.of(40, 40, 40, 40), List.of(all.get(2) - all.get(0), all.get(3) - all.get(0), all.get(4) - all.get(1),
				all.get(5) - all.get(1)));
		this.stage.game.close();
	}

	private static boolean stunned(final CUnit unit) {
		return unit.getAbilities().stream().anyMatch(CBuffStun.class::isInstance);
	}

	@Test
	void anEnemyStunnedByClusterRocketsIsToldOnceWhenTheStunEnds() throws IOException {
		startRockets();
		final CUnit target = this.stage.place(FOE, 1, 1400, 1000);
		final List<Float> first = heard(target);
		final List<Float> second = heard(1, 1400, 1100);
		final List<Float> own = heard(0, 1400, 900);
		this.stage.play(2);
		this.stage.order(this.caster, "ANcs", OrderIds.clusterrockets, 1400, 1000);
		this.stage.play(46);
		assertEquals(List.of(5f, 5f, 5f, 5f), first);
		assertTrue(stunned(target));
		while (stunned(target)) {
			this.stage.play(1);
		}
		final int end = this.stage.now();
		this.stage.play(60);
		assertEquals(List.of(5f, 5f, 5f, 5f, 0f), first);
		assertEquals(first, second);
		assertEquals(List.of(5f, 5f, 5f, 5f), own);
		assertEquals(end, this.steps.get(this.steps.size() - 1), 1);
		this.stage.game.close();
	}

	@Test
	void theEndOfTheRocketsStunIsToldInALoadedGameToo() throws IOException {
		startRockets();
		final CUnit target = this.stage.place(FOE, 1, 1400, 1000);
		this.stage.play(2);
		this.stage.order(this.caster, "ANcs", OrderIds.clusterrockets, 1400, 1000);
		this.stage.play(46);
		this.stage.reload();
		final CUnit loaded = this.stage.game.game.getUnit(target.getHandleId());
		assertTrue(stunned(loaded));
		final List<Float> hurts = heard(loaded);
		this.stage.play(60);
		assertEquals(List.of(0f), hurts);
		this.stage.game.close();
	}

	private void startRockets() throws IOException {
		start("ANcs", "ANcs", null, "Area1=200", "targs1=ground,enemy,friend", "DataA1=5", "DataB1=0.25", "DataC1=6",
				"DataD1=500", "DataE1=1", "DataF1=1");
	}

	@Test
	void aBlackArrowTellsOfASecondHit() throws IOException {
		start("ANba", "ANba", "AHfa", "DataA1=10", "DataB1=1", "DataC1=3", "Missileart=arrow.mdx", "UnitID1=x001");
		final CUnit target = this.stage.place(FOE, 1, 1300, 1000);
		final List<Float> hurts = heard(target);
		this.stage.play(2);
		this.stage.order(this.caster, "ANba", OrderIds.blackarrow, target);
		this.stage.play(30);
		assertEquals(2, hurts.size(), hurts.toString());
		assertTrue(hurts.get(0) > 0, hurts.toString());
		assertEquals(0f, hurts.get(1));
		assertEquals(this.steps.get(0), this.steps.get(1));
		this.stage.game.close();
	}

	@Test
	void aFrostBlowTellsOfASecondHit() throws IOException {
		start("Afrc", "Afrb", "Afrb");
		final CUnit target = this.stage.place(FOE, 1, 1300, 1000);
		final List<Float> hurts = heard(target);
		this.stage.play(2);
		assertTrue(this.caster.order(this.stage.game.game, OrderIds.attack, target));
		this.stage.play(25);
		assertEquals(2, hurts.size(), hurts.toString());
		assertTrue(hurts.get(0) > 0, hurts.toString());
		assertEquals(0f, hurts.get(1));
		assertEquals(this.steps.get(0), this.steps.get(1));
		this.stage.game.close();
	}

	@Test
	void aSplashMissileThatFollowsItsTargetTellsOfTheSecondHitOfAFrostBlowToo() throws IOException {
		this.weapon = "msplash";
		start("Afrc", "Afrb", "Afrb");
		final CUnit target = this.stage.place(FOE, 1, 1300, 1000);
		final List<Float> hurts = heard(target);
		this.stage.play(2);
		assertTrue(this.caster.order(this.stage.game.game, OrderIds.attack, target));
		this.stage.play(25);
		assertEquals(2, hurts.size(), hurts.toString());
		assertTrue(hurts.get(0) > 0, hurts.toString());
		assertEquals(0f, hurts.get(1));
		this.stage.game.close();
	}
}
