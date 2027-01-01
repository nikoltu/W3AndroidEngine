package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * Measured on 1.29 with the thrown daggers of Jungle Trolls: a script orders a unit to attack once. The order is taken,
 * also out of range, and is over after one swing.
 */
class AttackOnceTest {
	private static class Fighters extends ContinuedGame.Story {
		@Override
		String script() {
			return "type destructable extends widget\n"
					+ "native IssueTargetOrderById takes unit u, integer o, widget w returns boolean\n"
					+ "native IssuePointOrderById takes unit u, integer o, real x, real y returns boolean\n"
					+ "native IssueInstantTargetOrderById takes unit u, integer o, widget w, widget i returns boolean\n"
					+ "function main takes nothing returns nothing\nendfunction\nfunction config takes nothing returns nothing\nendfunction\n";
		}

		@Override
		String units() {
			// The first does not take up a fight by itself, the second cannot strike back.
			return "[x001]\n" + OldSaveWorld.FIGHTER + "\nacquire=0\n[x005]\n" + OldSaveWorld.FIGHTER
					+ "\nregenHP=0\nweapsOn=0\ncanFlee=0\n[x0f1]\n"
					+ OldSaveWorld.FIGHTER.replace("movetp=foot", "movetp=fly").replace("targType=ground", "targType=air")
					+ "\nregenHP=0\nweapsOn=0\ncanFlee=0\nmoveHeight=200\n";
		}
	}

	private static final class FightersAndTrees extends Fighters {
		@Override
		String destructables() {
			return OldSaveWorld.TREES;
		}
	}

	private static String fight(final int orderId, final float distance) throws IOException {
		final ContinuedGame game = new ContinuedGame(new Fighters());
		game.playTo(2);
		final CUnit helper = game.place("x001", 0, 1000, 1000);
		final CUnit target = game.place("x005", 1, 1000 + distance, 1000);
		assertTrue(ItemsInTheirEventsTest.flag(game.call("IssueTargetOrderById", helper, orderId, target)));
		assertEquals(orderId, helper.getCurrentOrderId());
		int swings = 0;
		float life = target.getLife();
		for (int i = 0; i < 200; i++) {
			game.playTo(game.game.getGameTurnTick() + 1);
			if (target.getLife() < life) {
				swings++;
				life = target.getLife();
			}
		}
		final String seen = (swings > 1 ? "many" : swings) + " swings, order " + helper.getCurrentOrderId();
		game.close();
		return seen;
	}

	@Test
	void itIsOverAfterOneSwing() throws IOException {
		assertEquals("1 swings, order 0", fight(OrderIds.attackonce, 60));
	}

	@Test
	void theUnitWalksToATargetOutOfRange() throws IOException {
		assertEquals("1 swings, order 0", fight(OrderIds.attackonce, 500));
	}

	/** The swing under way is kept by the new order, the number of swings is that of the new one. */
	private static String reorderedInSwing(final int first, final int then) throws IOException {
		final ContinuedGame game = new ContinuedGame(new Fighters());
		game.playTo(2);
		final CUnit helper = game.place("x001", 0, 1000, 1000);
		final CUnit target = game.place("x005", 1, 1060, 1000);
		assertTrue(ItemsInTheirEventsTest.flag(game.call("IssueTargetOrderById", helper, first, target)));
		for (int i = 0; (i < 40) && !helper.getAttackBehavior().isAttackBegun(); i++) {
			game.playTo(game.game.getGameTurnTick() + 1);
		}
		assertTrue(helper.getAttackBehavior().isAttackBegun());
		assertTrue(ItemsInTheirEventsTest.flag(game.call("IssueTargetOrderById", helper, then, target)));
		game.playTo(game.game.getGameTurnTick() + 200);
		final int order = helper.getCurrentOrderId();
		game.close();
		return order == 0 ? "over" : "goes on";
	}

	@Test
	void theNewerOrderDecidesInASwingUnderWay() throws IOException {
		assertEquals("over", reorderedInSwing(OrderIds.attack, OrderIds.attackonce));
		assertEquals("goes on", reorderedInSwing(OrderIds.attackonce, OrderIds.attack));
	}

	@Test
	void itIsTakenAtAPoint() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Fighters());
		game.playTo(2);
		final CUnit helper = game.place("x001", 0, 1000, 1000);
		final CUnit unarmed = game.place("x005", 0, 1000, 1500);
		assertTrue(ItemsInTheirEventsTest.flag(game.call("IssuePointOrderById", helper, OrderIds.attackonce, 1400f, 1000f)));
		assertFalse(ItemsInTheirEventsTest.flag(game.call("IssuePointOrderById", unarmed, OrderIds.attackonce, 1400f, 1500f)));
		game.playTo(150);
		assertEquals(1400, helper.getX(), 20);
		assertEquals(0, helper.getCurrentOrderId());
		game.close();
	}

	@Test
	void itIsTakenAsAnInstantTargetOrder() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Fighters());
		game.playTo(2);
		final CUnit helper = game.place("x001", 0, 1000, 1000);
		final CUnit target = game.place("x005", 1, 1060, 1000);
		assertFalse(ItemsInTheirEventsTest
				.flag(game.call("IssueInstantTargetOrderById", helper, OrderIds.attack, target, target)));
		assertEquals(0, helper.getCurrentOrderId());
		assertTrue(ItemsInTheirEventsTest
				.flag(game.call("IssueInstantTargetOrderById", helper, OrderIds.attackonce, target, target)));
		assertEquals(OrderIds.attackonce, helper.getCurrentOrderId());
		game.close();
	}

	@Test
	void whatNoWeaponHitsIsNotDamaged() throws IOException {
		for (final boolean flying : new boolean[] { true, false }) {
			final ContinuedGame game = new ContinuedGame(new FightersAndTrees());
			game.playTo(2);
			final CUnit helper = game.place("x001", 0, 1000, 1000);
			final CWidget target = flying ? game.place("x0f1", 1, 1400, 1000)
					: game.game.createDestructable(War3ID.fromString("xt01"), 1400, 1000, 0, 1, 0);
			final float life = target.getLife();
			assertTrue(ItemsInTheirEventsTest.flag(game.call("IssueTargetOrderById", helper, OrderIds.attackonce, target)));
			game.playTo(200);
			assertEquals(life, target.getLife());
			assertTrue(helper.getX() > 1200, "at " + helper.getX());
			assertEquals(0, helper.getCurrentOrderId());
			game.close();
		}
	}

	@Test
	void anAttackOrderGoesOn() throws IOException {
		assertEquals("many swings, order " + OrderIds.attack, fight(OrderIds.attack, 60));
	}
}
