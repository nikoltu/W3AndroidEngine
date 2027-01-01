package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

/** How long Cluster Rockets hold their caster, and that a Pocket Factory summons nothing for scripts; measured on 1.29. */
class ChannelTimesTest {
	private static void rockets(final String id, final double end, final double cooldownLeft) throws IOException {
		final SpellStage stage = new SpellStage().ability(id, "ANcs", "Rng1=900", "Area1=200", "Cost1=10", "Dur1=1", "HeroDur1=1",
				"Cool1=6", "targs1=ground,enemies", "DataA1=35", "DataB1=0.25", "DataC1=6", "DataD1=500", "DataE1=1",
				"DataF1=1.01", "BuffID1=BNcs", "Missilespeed=900").unitType("u001", "abilList=" + id)
				.unitType("u002", "weapsOn=0", "regenHP=0").start();
		final CUnit tinker = stage.place("u001", 0, 1000, 1000);
		final CUnit foe = stage.place("u002", 1, 1400, 1000);
		stage.play(2);
		stage.order(tinker, id, OrderIds.clusterrockets, 1400, 1000);
		int hits = 0;
		float life = foe.getLife();
		int cooldown = -1;
		for (int i = 0; i < 120; i++) {
			stage.play(1);
			if (foe.getLife() < life) {
				hits++;
				life = foe.getLife();
			}
			if ((cooldown < 0) && !stage.steps(tinker, SpellStage.ENDCAST).isEmpty()) {
				cooldown = tinker.getCooldownRemainingTicks(stage.game.game, War3ID.fromString(id));
			}
		}
		assertEquals(4, hits, id);
		assertEquals(end, stage.seconds(tinker, SpellStage.EFFECT, SpellStage.FINISH), 0.051, id);
		assertEquals(end, stage.seconds(tinker, SpellStage.EFFECT, SpellStage.ENDCAST), 0.051, id);
		assertEquals(cooldownLeft * CTimer.wholeSteps(1), cooldown, 1.5, id);
		stage.game.close();
	}

	@Test
	void clusterRocketsHoldTheirCasterAfterTheLastWave() throws IOException {
		rockets("ANcs", 2.25, 3.75);
		rockets("ANc1", 3.43, 2.57);
		rockets("ANc2", 3.43, 2.57);
		rockets("ANc3", 3.43, 2.57);
	}

	/** The factory is one unit, its goblins come every 4 s. */
	private static SpellStage factory() throws IOException {
		return new SpellStage("AHwe").ability("ANsy", "ANsy", "Rng1=600", "Dur1=40", "HeroDur1=40", "Cool1=40", "Cost1=10",
				"UnitID1=u002", "BuffID1=BNfy,BNcg", "DataA1=4", "DataB1=u003", "DataC1=10", "DataD1=100", "DataE1=500",
				"Missilespeed=900").unitType("u001", "abilList=ANsy,AHwe")
				.unitType("u002", "weapsOn=0").unitType("u003", "weapsOn=0").start();
	}

	private static int summons(final SpellStage stage) {
		int summons = 0;
		for (final CUnit unit : stage.game.game.getUnits()) {
			summons += stage.steps(unit, SpellStage.SUMMON).size();
		}
		return summons;
	}

	private static CUnit unit(final SpellStage stage, final String type) {
		return stage.game.game.getUnits().stream().filter(unit -> unit.getTypeId().equals(War3ID.fromString(type)))
				.findFirst().orElseThrow();
	}

	private static long count(final SpellStage stage, final String type) {
		return stage.game.game.getUnits().stream().filter(unit -> unit.getTypeId().equals(War3ID.fromString(type))).count();
	}

	@Test
	void aPocketFactoryIsNoSummonForScripts() throws IOException {
		final SpellStage stage = factory();
		final CUnit tinker = stage.place("u001", 0, 1000, 1000);
		stage.play(2);
		stage.order(tinker, "ANsy", OrderIds.summonfactory, 1300, 1000);
		stage.play(60);
		assertEquals(1, count(stage, "u002"));
		assertEquals(List.of(), stage.steps(unit(stage, "u002"), SpellStage.SUMMON));
		stage.game.close();
	}

	@Test
	void theGoblinsOfAPocketFactoryAreNoSummonsForScripts() throws IOException {
		final SpellStage stage = factory();
		final CUnit tinker = stage.place("u001", 0, 1000, 1000);
		stage.play(2);
		stage.order(tinker, "ANsy", OrderIds.summonfactory, 1300, 1000);
		stage.play(400);
		assertTrue(count(stage, "u003") >= 2);
		assertEquals(0, summons(stage));
		stage.order(tinker, "AHwe", OrderIds.waterelemental);
		stage.play(40);
		assertEquals(1, summons(stage));
		stage.game.close();
	}
}
