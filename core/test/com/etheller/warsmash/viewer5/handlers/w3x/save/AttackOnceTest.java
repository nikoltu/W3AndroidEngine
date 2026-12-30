package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * Measured on 1.29 with the thrown daggers of Jungle Trolls: a script orders a unit to attack once. The order is taken,
 * also out of range, and is over after one swing.
 */
class AttackOnceTest {
	private static final class Fighters extends ContinuedGame.Story {
		@Override
		String script() {
			return "native IssueTargetOrderById takes unit u, integer o, widget w returns boolean\n"
					+ "function main takes nothing returns nothing\nendfunction\nfunction config takes nothing returns nothing\nendfunction\n";
		}

		@Override
		String units() {
			// The first does not take up a fight by itself, the second cannot strike back.
			return "[x001]\n" + OldSaveWorld.FIGHTER + "\nacquire=0\n[x005]\n" + OldSaveWorld.FIGHTER
					+ "\nregenHP=0\nweapsOn=0\ncanFlee=0\n";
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
	void anAttackOrderGoesOn() throws IOException {
		assertEquals("many swings, order " + OrderIds.attack, fight(OrderIds.attack, 60));
	}
}
