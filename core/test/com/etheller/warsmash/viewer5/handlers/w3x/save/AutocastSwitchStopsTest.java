package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.CAutocastAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** An order that switches an autocast ends what the unit does; one that changes nothing, or no order, does not. */
class AutocastSwitchStopsTest {
	private static final String PRIEST = "u001";
	private static final String SORCERESS = "u002";
	private static final String RANGER = "u003";
	private static final String PEASANT = "u004";
	private static final int STOP = 851972;

	private static class Scene extends BehaviorSpells {
		Scene() {
			super("Ahea", "Aslo", "ANba");
		}

		@Override
		String units() {
			return super.units() + type(PRIEST, "abilList=Ahea") + type(SORCERESS, "abilList=Aslo")
					+ type(RANGER, "abilList=ANba") + type(PEASANT, "abilList=Ahrp");
		}

		@Override
		String abilities() {
			return super.abilities() + "\n[Ahrp]\ncode=Arep\nlevels=1\nRng1=100\nDataA1=0.5\nDataB1=1.5\n"
					+ "targs1=ground,structure,mechanical,friend\n";
		}

		@Override
		String script() {
			return "native GetUnitCurrentOrder takes unit u returns integer\n"
					+ "native IssueImmediateOrderById takes unit u, integer o returns boolean\n"
					+ "native IssuePointOrderById takes unit u, integer id, real x, real y returns boolean\n"
					+ "native IssueTargetOrderById takes unit u, integer o, widget w returns boolean\n";
		}
	}

	private final ContinuedGame game;

	AutocastSwitchStopsTest() throws IOException {
		this.game = new ContinuedGame(new Scene());
		this.game.playTo(2);
	}

	@AfterEach
	void close() {
		this.game.close();
	}

	private void live(final int steps) {
		this.game.playTo(this.game.game.getGameTurnTick() + steps);
	}

	private boolean call(final String name, final Object... arguments) {
		return ((BooleanJassValue) this.game.call(name, arguments)).getValue();
	}

	private int read(final CUnit unit) {
		return ((IntegerJassValue) this.game.call("GetUnitCurrentOrder", unit)).getValue();
	}

	private static CAutocastAbility autocast(final CUnit unit) {
		for (final CAbility ability : unit.getAbilities()) {
			if (ability instanceof final CAutocastAbility autocast) {
				return autocast;
			}
		}
		throw new IllegalStateException();
	}

	private CUnit walking(final String type, final int order) {
		final CUnit unit = this.game.place(type, 0, 1000, 1000);
		live(2);
		assertTrue(call("IssuePointOrderById", unit, order, 2600f, 1000f));
		live(10);
		assertTrue(unit.getX() > 1000, type);
		assertFalse(read(unit) == 0, type);
		return unit;
	}

	private void standsAfter(final CUnit unit, final int order, final boolean on, final String when) {
		this.game.said.clear();
		assertTrue(call("IssueImmediateOrderById", unit, order), when);
		assertEquals(on, autocast(unit).isAutoCastOn(), when);
		assertEquals(0, read(unit), when);
		assertEquals(0, unit.getCurrentOrderId(), when);
		assertTrue(this.game.said.stream().noneMatch(line -> line.endsWith(" " + STOP)), when + this.game.said);
		live(1);
		final float x = unit.getX();
		live(20);
		assertEquals(x, unit.getX(), when);
		assertEquals(0, read(unit), when);
		unit.kill(this.game.game);
	}

	@Test
	void aSwitchEndsEveryKindOfWalk() {
		for (final int order : new int[] { OrderIds.move, OrderIds.attack, OrderIds.patrol }) {
			standsAfter(walking(PRIEST, order), OrderIds.healon, true, "on " + order);
			final CUnit priest = walking(PRIEST, order);
			autocast(priest).setAutoCastOn(this.game.game, priest, true, true);
			standsAfter(priest, OrderIds.healoff, false, "off " + order);
		}
	}

	@Test
	void aSwitchEndsTheWalkToTheTargetOfAnAttack() {
		final CUnit priest = this.game.place(PRIEST, 0, 1000, 1000);
		final CUnit foe = this.game.place(BehaviorSpells.PLAIN, 1, 2200, 1000);
		live(2);
		assertTrue(call("IssueTargetOrderById", priest, OrderIds.attack, foe));
		live(10);
		assertEquals(OrderIds.attack, read(priest));
		standsAfter(priest, OrderIds.healon, true, "attack");
	}

	@Test
	void otherAutocastsDoTheSame() {
		final CUnit sorceress = walking(SORCERESS, OrderIds.attack);
		autocast(sorceress).setAutoCastOn(this.game.game, sorceress, true, true);
		standsAfter(sorceress, OrderIds.slowoff, false, "slow");
		standsAfter(walking(PEASANT, OrderIds.move), OrderIds.repairon, true, "repair");
		standsAfter(walking(RANGER, OrderIds.move), OrderIds.blackarrowon, true, "black arrow");
	}

	@Test
	void aSwitchToTheStateThereIsChangesNothing() {
		final CUnit priest = walking(PRIEST, OrderIds.move);
		assertFalse(call("IssueImmediateOrderById", priest, OrderIds.healoff));
		autocast(priest).setAutoCastOn(this.game.game, priest, true, true);
		assertFalse(call("IssueImmediateOrderById", priest, OrderIds.healon));
		final float x = priest.getX();
		live(10);
		assertTrue(priest.getX() > x, "switched by the game, not by an order");
		assertEquals(OrderIds.move, read(priest));
	}

	@Test
	void aUnitHoldingItsPositionReadsNoOrder() {
		final CUnit priest = this.game.place(PRIEST, 0, 1000, 1000);
		autocast(priest).setAutoCastOn(this.game.game, priest, true, true);
		live(2);
		call("IssueImmediateOrderById", priest, OrderIds.holdposition);
		live(2);
		assertEquals(0, read(priest));
		standsAfter(priest, OrderIds.healoff, false, "hold");
	}

	@Test
	void theOrdersWaitingBehindAreDropped() {
		final CUnit priest = walking(PRIEST, OrderIds.move);
		priest.order(this.game.game, new COrderTargetPoint(0, ContinuedGame.ability(priest, "CAbilityMove"), OrderIds.move,
				new AbilityPointTarget(1000, 1800), true), true);
		assertEquals(1, priest.getOrderQueue().size());
		standsAfter(priest, OrderIds.healon, true, "queue");
		assertTrue(priest.getOrderQueue().isEmpty());
	}

	private static void switchedInTheEndOfItsCast(final String fate) throws IOException {
		final SpellStage stage = new SpellStage("Arpl") {
			@Override
			String script() {
				return super.script() + "native KillUnit takes unit u returns nothing\n";
			}
		};
		stage.unitType("u001", "abilList=Arpl", "castpt=0.4", "castbsw=2.0", "manaN=400", "mana0=300");
		stage.unitType("u002");
		stage.start();
		final CUnit statue = stage.place("u001", 0, 1000, 1000);
		final CUnit hurt = stage.place("u002", 0, 1100, 1000);
		hurt.setLife(stage.game.game, 50);
		stage.play(2);
		stage.order(statue, "Arpl", OrderIds.replenishlife);
		stage.play(12);
		assertEquals(1, stage.orders(statue, SpellStage.EFFECT).size());
		assertEquals(0, stage.orders(statue, SpellStage.ENDCAST).size());
		final java.util.function.Consumer<String> hears = stage.game.listener;
		stage.game.listener = what -> {
			hears.accept(what);
			if (!fate.isEmpty() && what.startsWith("event " + SpellStage.ENDCAST + " ") && !statue.isDead()) {
				stage.game.call(fate, statue);
			}
		};
		stage.game.call("IssueImmediateOrderById", statue, OrderIds.replenishlifeon);
		assertEquals(1, stage.orders(statue, SpellStage.ENDCAST).size());
		assertEquals(fate.isEmpty(), stage.orders(statue, SpellStage.ORDER).contains(OrderIds.replenishlifeon), fate);
		stage.game.close();
	}

	@Test
	void aUnitThatAScriptKillsOrRemovesAsItsCastEndsReportsNoSwitch() throws IOException {
		switchedInTheEndOfItsCast("");
		switchedInTheEndOfItsCast("KillUnit");
		switchedInTheEndOfItsCast("RemoveUnit");
	}
}
