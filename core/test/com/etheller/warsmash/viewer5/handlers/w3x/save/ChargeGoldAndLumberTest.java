package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/** Charge Gold and Lumber, the button of a shop whose work a map's trigger does. */
class ChargeGoldAndLumberTest {
	@Test
	void itsOwnerPaysOnlyWhenTheDataSaySoAndHasToHaveBoth() throws IOException {
		for (final int pays : new int[] { 0, 1 }) {
			final ScriptedGame game = new ScriptedGame(new ScriptedGame.Data()
					.units("[x001]", ScriptedGame.FIGHTER, "acquire=0", "weapsOn=0", "abilList=AAns")
					.abilities("[AAns]", "code=AAns", "levels=1", "checkDep=0", "DataA1=70", "DataB1=20",
							"DataE1=berserk", "DataF1=" + pays));
			try {
				game.playTo(1);
				final CUnit shop = game.unit("x001", 0, 1000, 1000);
				game.step(2);
				final CPlayer player = game.simulation.getPlayer(0);
				player.setGold(100);
				player.setLumber(100);
				shop.order(game.simulation, OrderIds.berserk, null);
				shop.order(game.simulation, OrderIds.berserk, null);
				game.step(2);
				assertEquals(100 - (pays * 70), player.getGold());
				assertEquals(100 - (pays * 20), player.getLumber());
			}
			finally {
				game.close();
			}
		}
	}
}
