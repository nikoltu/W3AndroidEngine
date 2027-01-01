package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/** A building a script makes does not stand on the pathing cells a unit holds. */
class BuildingMadeOverUnitTest {
	@Test
	void theBuildingKeepsOffTheCellsOfAUnit() throws IOException {
		final ContinuedGame game = new ContinuedGame(new ContinuedGame.Story() {
			@Override
			String units() {
				return BehaviorSpells.type("v0f1")
						+ BehaviorSpells.type("v0b9", "isbldg=1", "pathTex=own4", "collision=72", "movetp=", "spd=0");
			}
		});
		// its two by two cells reach into the building's square, the small square it collides with does not
		final CUnit footman = game.place("v0f1", 0, 600, 512);
		final CUnit building = game.game.createUnitByScript(War3ID.fromString("v0b9"), 0, 512, 512, 270);
		assertTrue(Math.abs(building.getX() - footman.getX()) >= 96 || Math.abs(building.getY() - footman.getY()) >= 96,
				"building at " + building.getX() + "," + building.getY() + " over the unit at " + footman.getX() + ","
						+ footman.getY());
		game.close();
	}
}
