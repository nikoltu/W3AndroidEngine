package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** A point order that the original game refuses whatever ability of the unit answers to it. */
class ScriptPointOrderRefusedTest {
	private static final int ORDER = 38;
	private static final int POINT_ORDER = 39;
	private static final int TARGET_NONE = 0;
	private static final int TARGET_POINT = 2;

	private static ContinuedGame game(final int targetType, final String baseOrder) throws IOException {
		final String channel = "[ANcl]\ncode=ANcl\nlevels=1\nRng1=900\nCost1=0\nCool1=0\nDataA1=0\nDataB1=" + targetType
				+ "\nDataC1=1\nDataD1=0\nDataE1=0\nDataF1=" + baseOrder + "\ntargs1=ground,air,enemy,friend\n";
		final ContinuedGame game = new ContinuedGame(
				new MeasuredEventsTest.Heard(BehaviorSpells.type("x0a1", "abilList=ANcl"), channel, "AHds") {
					@Override
					String script() {
						return "native IssuePointOrderById takes unit u, integer o, real x, real y returns boolean\n"
								+ super.script();
					}
				});
		game.playTo(4);
		game.said.clear();
		return game;
	}

	private static boolean pointOrder(final ContinuedGame game, final CUnit unit, final int order) {
		game.said.clear();
		return ((BooleanJassValue) game.call("IssuePointOrderById", unit, order, 1300f, 1000f)).getValue();
	}

	private static void assertOrders(final ContinuedGame game, final CUnit unit, final String... orders) {
		final List<String> heard = game.said.stream().map(line -> line.split(" "))
				.filter(words -> words[1].equals("event") && words[4].equals(String.valueOf(unit.getScriptHandleId()))
						&& (words[2].equals("" + ORDER) || words[2].equals("" + POINT_ORDER)))
				.map(words -> words[2] + " " + words[6]).toList();
		assertEquals(List.of(orders), heard);
	}

	@Test
	void ambushIsRefusedAtAPointAlsoForAChannelThatTakesOne() throws IOException {
		final ContinuedGame game = game(TARGET_POINT, "ambush");
		final CUnit unit = game.place("x0a1", 0, 1000, 1000);
		assertEquals(false, pointOrder(game, unit, OrderIds.ambush));
		game.playTo(20);
		assertEquals(List.of(), game.said.stream().filter(line -> line.contains(" event ")
				&& line.contains(" unit " + unit.getScriptHandleId() + " ")).toList());
		assertEquals(unit.getStopBehavior(), unit.getCurrentBehavior());
		game.close();
	}

	@Test
	void theSameChannelTakesAnotherOrderAtAPoint() throws IOException {
		final ContinuedGame game = game(TARGET_POINT, "channel");
		final CUnit unit = game.place("x0a1", 0, 1000, 1000);
		assertEquals(true, pointOrder(game, unit, OrderIds.channel));
		assertOrders(game, unit, POINT_ORDER + " " + OrderIds.channel);
		game.close();
	}

	@Test
	void ambushIsTakenWithoutATarget() throws IOException {
		final ContinuedGame game = game(TARGET_NONE, "ambush");
		final CUnit unit = game.place("x0a1", 0, 1000, 1000);
		assertEquals(true, ((BooleanJassValue) game.call("IssueImmediateOrderById", unit, OrderIds.ambush)).getValue());
		assertOrders(game, unit, ORDER + " " + OrderIds.ambush);
		game.close();
	}
}
