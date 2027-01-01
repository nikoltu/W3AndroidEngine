package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/** A right click on an item with a full inventory, seen in the original game (1.29.2) with a map that stacks items. */
class FullInventoryOrderTest {
	private static final class Orders extends ItemsInTheirEventsTest.Bag {
		private final List<String> heard = new ArrayList<>();
		private final boolean mapSendsIt;

		private Orders(final boolean mapSendsIt) {
			this.mapSendsIt = mapSendsIt;
		}

		@Override
		String script() {
			final String script = super.script();
			final int main = script.indexOf("function main takes");
			final int end = script.lastIndexOf("set t = null");
			return script.substring(0, main) + String.join("\n", "native GetOrderTargetItem takes nothing returns item",
					"native GetIssuedOrderId takes nothing returns integer", "native GetItemX takes item i returns real",
					"native GetItemY takes item i returns real",
					"native IssuePointOrderById takes unit u, integer o, real x, real y returns boolean",
					"function OnOrder takes nothing returns nothing",
					"call Say(\"ORDER \" + I2S(GetIssuedOrderId()) + \" \" + I2S(GetHandleId(GetOrderTargetItem())))",
					this.mapSendsIt ? "call IssuePointOrderById(GetTriggerUnit(), " + OrderIds.move
							+ ", GetItemX(GetOrderTargetItem()), GetItemY(GetOrderTargetItem()))" : "",
					"endfunction", "") + script.substring(main, end)
					+ "set t = CreateTrigger()\ncall TriggerAddAction(t, function OnOrder)\n"
					+ "call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent("
					+ JassGameEventsWar3.EVENT_PLAYER_UNIT_ISSUED_TARGET_ORDER.getEventId() + "), null)\n"
					+ script.substring(end);
		}

		@Override
		void whileSaid(final String what, final ContinuedGame game) {
			if (what.startsWith("ORDER ")) {
				this.heard.add(what);
			}
		}
	}

	private static void clickWithFullBag(final boolean mapSendsIt) throws IOException {
		final Orders story = new Orders(mapSendsIt);
		final ContinuedGame game = new ContinuedGame(story);
		game.playTo(2);
		final CUnit hero = game.place("Xh02", 0, 600, 1000);
		for (int i = 0; i < 2; i++) {
			assertTrue(ItemsInTheirEventsTest.flag(
					game.call("UnitAddItem", hero, game.game.createItem(War3ID.fromString("xi01"), 600, 1000))));
		}
		final CItem lying = game.game.createItem(War3ID.fromString("xi01"), 1000, 1000);
		game.playTo(5);
		new CPlayerUnitOrderExecutor(game.game, 0).issueTargetOrder(hero.getHandleId(),
				hero.getInventoryData().getHandleId(), OrderIds.smart, lying.getHandleId(), false);
		game.playTo(120);
		assertEquals(List.of("ORDER " + OrderIds.smart + " " + lying.getScriptHandleId()), story.heard);
		assertEquals(mapSendsIt ? 1000 : 600, hero.getX(), 40);
		assertNull(lying.getContainedUnit());
		assertNull(ItemsInTheirEventsTest.fault(game, false));
		game.close();
	}

	@Test
	void theScriptsHearOfItAndTheUnitStays() throws IOException {
		clickWithFullBag(false);
	}

	@Test
	void theUnitDoesWhatAScriptTellsItThen() throws IOException {
		clickWithFullBag(true);
	}
}
