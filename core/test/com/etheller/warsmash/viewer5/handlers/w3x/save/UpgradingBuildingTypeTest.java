package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/** Which type a script reads of a building that is becoming the next one of its line. */
class UpgradingBuildingTypeTest {
	private static final class Halls extends ContinuedGame.Story {
		private final String misc;

		private Halls(final String misc) {
			this.misc = misc;
		}

		@Override
		String units() {
			final String building = "\nisbldg=1\ndefType=fort\ncollision=72\nsight=900\nnsight=600\ntargType=structure"
					+ "\npathTex=own4\nHP=1500\nbldtm=10\ngoldcost=100\n";
			return "[htow]" + building + "Upgrade=hkee\n[hkee]" + building;
		}

		@Override
		String misc() {
			return this.misc;
		}

		@Override
		String script() {
			return "native GetUnitTypeId takes unit u returns integer\nfunction main takes nothing returns nothing\nendfunction\n";
		}
	}

	private static War3ID typeOf(final ContinuedGame game, final CUnit unit) {
		return new War3ID(((IntegerJassValue) game.call("GetUnitTypeId", unit)).getValue());
	}

	@ParameterizedTest
	@CsvSource({ "1, true, hkee", "1, false, hkee", "0, true, htow", "0, false, htow", ", true, htow", ", false, hkee" })
	void theTypeFollowsTheConstantAndWithoutItTheKindOfMap(final String constant, final boolean melee,
			final String during) throws IOException {
		final ContinuedGame game = new ContinuedGame(
				new Halls(constant == null ? "" : "UpgradeInProgressIdChange=" + constant + "\n"));
		game.game.setMeleeMap(melee);
		final CUnit hall = game.place("htow", 0, 1000, 1000);
		game.playTo(5);
		game.game.getPlayer(0).setGold(1000);
		assertEquals("htow", typeOf(game, hall).toString());
		assertTrue(hall.order(game.game, War3ID.fromString("hkee").getValue(), null));
		for (int second = 0; second <= 6; second++) {
			assertTrue(hall.isUpgrading());
			assertEquals(during, typeOf(game, hall).toString(), "after " + second + " s");
			game.playTo(game.game.getGameTurnTick() + 20);
		}
		game.playTo(game.game.getGameTurnTick() + 100);
		assertEquals("hkee", typeOf(game, hall).toString());
		game.close();
	}
}
