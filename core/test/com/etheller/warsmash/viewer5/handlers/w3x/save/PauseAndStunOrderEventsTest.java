package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStun;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CWidgetEvent;

/** The order events of a unit that a script pauses or a spell stuns, and of the end of either. */
class PauseAndStunOrderEventsTest {
	private static final String FOOTMAN = BehaviorSpells.caster("Adef");
	private static final String STUN = "point " + OrderIds.stunned + " 0 0";
	private static final String UNDEFEND = "none " + OrderIds.undefend;
	private static final String WALK = "point " + OrderIds.move + " 1800 1000";

	private static class Scene extends BehaviorSpells {
		Scene() {
			super("Adef", "AOws");
		}

		@Override
		String script() {
			return "native IssueImmediateOrderById takes unit u, integer o returns boolean\n"
					+ "native IssueTargetOrderById takes unit u, integer o, widget w returns boolean\n"
					+ "native IssuePointOrderById takes unit u, integer id, real x, real y returns boolean\n"
					+ "native PauseUnit takes unit u, boolean b returns nothing\n";
		}
	}

	private final ContinuedGame game;
	private final List<String> heard = new ArrayList<>();

	PauseAndStunOrderEventsTest() throws IOException {
		this.game = new ContinuedGame(new Scene());
		this.game.playTo(2);
	}

	private CUnit listened(final String type, final int player) {
		final CUnit unit = this.game.place(type, player, 1000, 1000);
		this.game.playTo(4);
		listen(unit, JassGameEventsWar3.EVENT_UNIT_ISSUED_ORDER, "none ");
		listen(unit, JassGameEventsWar3.EVENT_UNIT_ISSUED_POINT_ORDER, "point ");
		listen(unit, JassGameEventsWar3.EVENT_UNIT_ISSUED_TARGET_ORDER, "target ");
		return unit;
	}

	private void listen(final CUnit unit, final JassGameEventsWar3 event, final String kind) {
		unit.addEvent(new CWidgetEvent(null, unit, null, event, null) {
			@Override
			public void fire(final CWidget widget, final TriggerExecutionScope scope) {
				final CommonTriggerExecutionScope told = (CommonTriggerExecutionScope) scope;
				String line = kind + told.getIssuedOrderId();
				if (kind.startsWith("point")) {
					line += " " + Math.round(told.getOrderPointX()) + " " + Math.round(told.getOrderPointY());
				}
				else if (kind.startsWith("target")) {
					line += " " + told.getOrderTargetUnit().getHandleId();
				}
				PauseAndStunOrderEventsTest.this.heard.add(line);
			}
		});
	}

	private List<String> heard() {
		final List<String> heard = new ArrayList<>(this.heard);
		this.heard.clear();
		return heard;
	}

	@Test
	void aStandingUnit() {
		final CUnit footman = listened(FOOTMAN, 0);
		this.game.call("PauseUnit", footman, true);
		assertEquals(List.of(STUN, UNDEFEND), heard());
		this.game.call("PauseUnit", footman, false);
		assertEquals(List.of(UNDEFEND), heard());
		final CUnit peasant = listened(BehaviorSpells.PLAIN, 0);
		this.game.call("PauseUnit", peasant, true);
		assertEquals(List.of(STUN), heard());
		this.game.call("PauseUnit", peasant, false);
		assertEquals(List.of(), heard());
	}

	@Test
	void aWalkingUnitTellsOfItsWayAgain() {
		for (final int order : new int[] { OrderIds.move, OrderIds.smart }) {
			final CUnit footman = listened(FOOTMAN, 0);
			this.game.call("IssuePointOrderById", footman, order, 1800f, 1000f);
			this.game.playTo(this.game.game.getGameTurnTick() + 10);
			heard();
			this.game.call("PauseUnit", footman, true);
			assertEquals(List.of(STUN, UNDEFEND), heard());
			this.game.playTo(this.game.game.getGameTurnTick() + 10);
			this.game.call("PauseUnit", footman, false);
			assertEquals(List.of(UNDEFEND, WALK), heard());
			final float x = footman.getX();
			this.game.playTo(this.game.game.getGameTurnTick() + 10);
			assertEquals(true, footman.getX() > x);
			footman.kill(this.game.game);
			heard();
		}
	}

	@Test
	void anAttackingUnitTellsOfNoOrderAgain() {
		final CUnit footman = listened(FOOTMAN, 0);
		final CUnit foe = this.game.place(BehaviorSpells.PLAIN, 1, 1100, 1000);
		this.game.call("IssueTargetOrderById", footman, OrderIds.attack, foe);
		this.game.playTo(20);
		heard();
		this.game.call("PauseUnit", footman, true);
		assertEquals(List.of(STUN, UNDEFEND), heard());
		this.game.call("PauseUnit", footman, false);
		assertEquals(List.of(UNDEFEND), heard());
	}

	@Test
	void aStompedUnitTellsWhoStunnedItAndThenOfItsWay() {
		final CUnit peasant = listened(BehaviorSpells.PLAIN, 0);
		final CUnit chieftain = this.game.place(BehaviorSpells.caster("AOws"), 1, 1100, 1100);
		this.game.playTo(6);
		this.game.call("IssuePointOrderById", peasant, OrderIds.move, 1800f, 1000f);
		this.game.playTo(8);
		heard();
		this.game.call("IssueImmediateOrderById", chieftain, OrderIds.stomp);
		this.game.playTo(40);
		assertEquals(List.of("target " + OrderIds.stunned + " " + chieftain.getHandleId()), heard());
		this.game.playTo(100);
		assertFalse(peasant.isStunnedBySpell());
		assertEquals(List.of(WALK), heard());
	}

	@Test
	void aUnitStunnedByABoltTellsWhoThrewIt() {
		final CUnit peasant = listened(BehaviorSpells.PLAIN, 0);
		final CUnit king = this.game.place(BehaviorSpells.PLAIN, 1, 1400, 1000);
		this.game.playTo(6);
		heard();
		final int handleId = this.game.game.getHandleIdAllocator().createId();
		peasant.add(this.game.game, new CBuffStun(handleId, War3ID.fromString("BPSE"), 1, king));
		assertEquals(List.of("target " + OrderIds.stunned + " " + king.getHandleId()), heard());
	}

	@Test
	void anOrderGivenDuringTheStunIsToldOnce() {
		final CUnit peasant = listened(BehaviorSpells.PLAIN, 0);
		final CUnit chieftain = this.game.place(BehaviorSpells.caster("AOws"), 1, 1100, 1100);
		this.game.playTo(6);
		this.game.call("IssueImmediateOrderById", chieftain, OrderIds.stomp);
		this.game.playTo(40);
		heard();
		this.game.call("IssuePointOrderById", peasant, OrderIds.move, 1800f, 1000f);
		this.game.playTo(100);
		assertEquals(List.of(WALK), heard());
	}
}
