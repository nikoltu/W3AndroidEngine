package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellUnits;

/** Ships and a walker hired by two players from a neutral shipyard at a shore. */
class ShipyardTest {
	private static final int PASSIVE = 15;
	/** The first column of cells under water. */
	private static final int SHORE = 34;
	private static final int END = 260;

	private static final class Yard extends ContinuedGame.Story {
		@Override
		OldSaveWorld.Ground ground() {
			return (cellX, cellY) -> (short) (cellX >= SHORE ? PathingFlags.UNWALKABLE | PathingFlags.UNBUILDABLE
					: PathingFlags.UNSWIMABLE);
		}

		@Override
		String units() {
			final String goods = "\nacquire=0\nstockMax=3\nstockRegen=2\nstockStart=0\n";
			return "[x0h1]\n" + OldSaveWorld.FIGHTER.replace("movetp=foot", "movetp=float").replace("collision=16", "collision=48")
					+ goods + "[x0h2]\n" + OldSaveWorld.FIGHTER + goods + "[x0b9]\nisbldg=1\ndefType=fort\ncollision=72\nHP=1500\n"
					+ "targType=structure\npathTex=own4\n[x0s1]\nisbldg=1\ndefType=fort\ncollision=72\ntargType=structure"
					+ "\npathTex=own4\nHP=1500\nabilList=Aneu,Asud\nSellunits=x0h1,x0h2\n";
		}

		@Override
		String abilities() {
			return "[Aneu]\ncode=Aneu\nlevels=1\nDataA1=600\nDataB1=2\nDataC1=1\nDataD1=1\n";
		}

		@Override
		String misc() {
			return "FoodCeiling=100\n";
		}

		@Override
		String script() {
			return "function main takes nothing returns nothing\ncall HearAllUnits()\nendfunction\n";
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("x0s1", PASSIVE, (SHORE * 32) - 64, 1024);
				for (int player = 0; player < 2; player++) {
					game.game.getPlayer(player).setGold(5000);
					game.game.getPlayer(player).setUnitFoodMade(game.place("x0b9", player, 200, 400 + (player * 800)), 50);
					game.place("x0h2", player, 700, 900 + (player * 200));
				}
			}
			else if ((step > 45) && ((step % 5) == 0)) {
				final CUnit yard = game.unit("x0s1", PASSIVE, 0);
				final int goods = War3ID.fromString((step % 10) == 0 ? "x0h1" : "x0h2").getValue();
				for (int player = 0; player < 2; player++) {
					game.command(player, orders -> orders.issueImmediateOrder(yard.getHandleId(),
							yard.getFirstAbilityOfType(CAbilitySellUnits.class).getHandleId(), goods, false));
				}
			}
		}
	}

	@Test
	void everyShipIsInTheWaterAndEveryWalkerOnLand() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Yard());
		game.playTo(END);
		final int[] hired = new int[2];
		for (final CUnit unit : game.game.getUnits()) {
			final String type = unit.getTypeId().toString();
			final boolean ship = type.equals("x0h1");
			if (ship || type.equals("x0h2")) {
				hired[ship ? 1 : 0]++;
				assertEquals(ship, unit.getX() >= (SHORE * 32), unit.getTypeId() + " at " + unit.getX() + "," + unit.getY());
				for (final CUnit other : game.game.getUnits()) {
					final double apart = Math.hypot(unit.getX() - other.getX(), unit.getY() - other.getY());
					assertTrue((other == unit) || (apart >= 32),
							unit.getTypeId() + " and " + other.getTypeId() + " are " + apart + " apart");
				}
			}
		}
		assertTrue((hired[0] > 4) && (hired[1] > 4), hired[0] + " walkers, " + hired[1] + " ships");
		game.close();
	}

	@Test
	void theSameAfterASaveAtAnyStep() throws IOException {
		assertEquals("", ContinuedGame.differences(new Yard(), 40, 200, 13, END));
	}
}
