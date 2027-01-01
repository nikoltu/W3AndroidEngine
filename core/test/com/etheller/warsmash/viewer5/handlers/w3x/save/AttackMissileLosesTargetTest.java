package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CWidgetEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/** Whether the missile of an attack still finds its target when a script does something to that while it flies. */
class AttackMissileLosesTargetTest {
	private ScriptedGame scripted;
	private CUnit attacker;
	private CUnit target;
	private final List<Float> hurts = new ArrayList<>();

	@BeforeEach
	void start() throws IOException {
		this.scripted = new ScriptedGame(new ScriptedGame.Data()
				.units("[x001]", ScriptedGame.FIGHTER, "acquire=0", "rangeN1=600", "weapTp1=missile", "cool1=20",
						"Missilespeed=500", "MissileHoming=1", //
						"[x002]", ScriptedGame.FIGHTER, "acquire=0", "weapsOn=0", "regenHP=0")
				.abilities("[Agho]", "code=Agho", "levels=1", "[Apiv]", "code=Apiv", "levels=1", "Dur1=0", "HeroDur1=0")
				.script("native ShowUnit takes unit u, boolean show returns nothing",
						"native UnitAddAbility takes unit u, integer id returns boolean",
						"native PauseUnit takes unit u, boolean flag returns nothing",
						"native SetUnitInvulnerable takes unit u, boolean flag returns nothing"));
		this.scripted.playTo(1);
		this.attacker = this.scripted.unit("x001", 0, 1000, 1000);
		this.target = this.scripted.unit("x002", 1, 1500, 1000);
		this.target.addEvent(new CWidgetEvent(null, this.target, null, JassGameEventsWar3.EVENT_UNIT_DAMAGED, null) {
			@Override
			public void fire(final CWidget triggerWidget, final TriggerExecutionScope scope) {
				AttackMissileLosesTargetTest.this.hurts
						.add(((CommonTriggerExecutionScope) scope).getDamageEvent().getDamage());
			}
		});
	}

	@AfterEach
	void end() {
		this.scripted.close();
	}

	private boolean isFlying() {
		return !((Collection<?>) TestObjects.get(this.scripted.simulation, "projectiles")).isEmpty()
				|| !((Collection<?>) TestObjects.get(this.scripted.simulation, "newProjectiles")).isEmpty();
	}

	private void hitAfter(final Runnable change) {
		assertTrue(this.attacker.order(this.scripted.simulation, OrderIds.attack, this.target));
		for (int i = 0; (i < 60) && !isFlying(); i++) {
			this.scripted.step(1);
		}
		assertTrue(isFlying());
		this.scripted.step(5);
		assertTrue(isFlying());
		change.run();
		this.scripted.step(30);
		assertTrue(!isFlying());
	}

	private void assertMissed() {
		assertEquals(List.of(), this.hurts);
		assertEquals(this.target.getMaxLife(), this.target.getLife());
	}

	private void assertHit() {
		assertEquals(1, this.hurts.size());
		assertTrue(this.hurts.get(0) > 0);
		assertTrue(this.target.getLife() < this.target.getMaxLife());
	}

	private void add(final String ability) {
		this.scripted.call("UnitAddAbility", this.target, War3ID.fromString(ability).getValue());
	}

	@Test
	void aTargetThatStaysIsHit() {
		hitAfter(() -> {
		});
		assertHit();
	}

	@Test
	void aTargetHiddenForNoTimeIsMissed() {
		hitAfter(() -> {
			this.scripted.call("ShowUnit", this.target, false);
			this.scripted.call("ShowUnit", this.target, true);
		});
		assertMissed();
	}

	@Test
	void aTargetHiddenBeforeTheLaunchIsHit() {
		this.scripted.call("ShowUnit", this.target, false);
		this.scripted.call("ShowUnit", this.target, true);
		hitAfter(() -> this.scripted.call("ShowUnit", this.target, true));
		assertHit();
	}

	@Test
	void aTargetThatBecomesAGhostIsMissed() {
		hitAfter(() -> add("Agho"));
		assertMissed();
	}

	@Test
	void aTargetInvisibleInAnotherWayIsHit() {
		hitAfter(() -> add("Apiv"));
		assertHit();
	}

	@Test
	void aPausedTargetIsHit() {
		hitAfter(() -> this.scripted.call("PauseUnit", this.target, true));
		assertHit();
	}

	@Test
	void anInvulnerableTargetHearsOfNoDamage() {
		hitAfter(() -> this.scripted.call("SetUnitInvulnerable", this.target, true));
		assertEquals(List.of(0f), this.hurts);
		assertEquals(this.target.getMaxLife(), this.target.getLife());
	}
}
