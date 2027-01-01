package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumSet;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttackListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerQueue;

/** What the turret of a unit that cannot walk is turned to while it attacks. */
class TurretTargetTest {
	private final CUnitTargetChoiceTest world = new CUnitTargetChoiceTest();
	private CSimulation game;
	private CUnit first;
	private CUnit second;
	private Object aimedAt;

	@BeforeEach
	void setUp() throws IOException {
		this.world.setUp();
		this.game = this.world.game;
		TestObjects.set(this.game, "timerQueue", new CTimerQueue());
		TestObjects.set(this.game, "addedTimers", new ArrayList<>());
		TestObjects.set(this.game, "timerFiringExactTime", Double.NaN);
		this.first = this.world.unitAt(CUnitTargetChoiceTest.ENEMY, 2100, 3000, CTargetType.GROUND, null, true);
		this.second = this.world.unitAt(CUnitTargetChoiceTest.ENEMY, 2000, 3100, CTargetType.GROUND, null, true);
	}

	private CUnit attacker(final boolean moves) {
		final CUnit unit = this.world.unitAt(CUnitTargetChoiceTest.OWN, 2000, 3000, CTargetType.GROUND,
				CUnitTargetChoiceTest.weapon(700, EnumSet.of(CTargetType.GROUND)), moves);
		unit.setUnitAnimationListener((CUnitAnimationListener) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { CUnitAnimationListener.class }, (proxy, method, args) -> {
					if (method.getName().equals("lockTurretFacing")) {
						this.aimedAt = args[0];
					}
					else if (method.getName().equals("clearTurretFacing")) {
						this.aimedAt = null;
					}
					return method.getReturnType() == boolean.class ? false : null;
				}));
		return unit;
	}

	private void attack(final CUnit unit, final CUnit target) {
		unit.beginBehavior(this.game, unit.getAttackBehavior().reset(this.game, OrderIds.attack,
				unit.getCurrentAttacks().get(0), target, unit.getMoveBehavior() == null,
				CBehaviorAttackListener.DO_NOTHING));
	}

	@Test
	void theTurretTurnsToTheTargetATowerTurnsToWhileItAttacks() {
		final CUnit tower = attacker(false);
		attack(tower, this.first);
		assertSame(this.first, this.aimedAt);
		attack(tower, this.second);
		assertSame(this.second, this.aimedAt);
		assertSame(this.second, tower.getAttackBehavior().getTurretTarget());
		tower.beginBehavior(this.game, tower.getStopBehavior());
		assertNull(this.aimedAt);
		assertNull(tower.getAttackBehavior().getTurretTarget());
	}

	@Test
	void theTurretOfAUnitLetGoOfInItsAttackIsFreeAfterIt() {
		final CUnit engine = attacker(true);
		engine.movement.moveDisabled = true;
		attack(engine, this.first);
		assertSame(this.first, this.aimedAt);
		engine.movement.moveDisabled = false;
		engine.beginBehavior(this.game, engine.getStopBehavior());
		assertNull(this.aimedAt);
	}
}
