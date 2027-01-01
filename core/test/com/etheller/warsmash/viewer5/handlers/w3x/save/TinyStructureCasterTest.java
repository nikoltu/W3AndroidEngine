package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Arrays;
import java.util.Map;

import org.junit.jupiter.api.Test;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Who uses a tiny structure item on the ground it stands on does not end up shut in the structure. */
class TinyStructureCasterTest {
	private static final int END = 170;

	@Test
	void theCasterStepsOffTheGroundOfItsStructure() throws IOException {
		final float[] asked = new float[2];
		final CUnit[] used = new CUnit[1];
		final ContinuedGame game = new ContinuedGame(new OddAbilityDataTest.Told("AIbl", "plain", Arrays.asList("plain")) {
			@Override
			String units() {
				return super.units() + type("v0b9", "isbldg=1", "pathTex=own4", "collision=72", "movetp=", "spd=0");
			}

			@Override
			void change(final Map<String, String> made, final String field) {
				made.put("UnitID1", "v0b9,v0b9,v0b9,v0b9");
			}

			@Override
			void cast(final ContinuedGame game, final CUnit carrier, final int i) {
				final CAbility ability = BehaviorSpells.ability(carrier, alias(i));
				used[0] = carrier;
				asked[0] = carrier.getX();
				asked[1] = carrier.getY();
				BuiltInSpells.orderAt(game, carrier, ability, OrderIds.itemtinystructures, asked[0], asked[1]);
			}
		});
		game.playTo(END);
		CUnit structure = null;
		for (final CUnit unit : game.game.getUnits()) {
			if (unit.isBuilding()) {
				structure = unit;
			}
		}
		assertNotNull(structure, "the structure stands");
		final CUnit caster = used[0];
		assertTrue(game.game.getPathingGrid().isPathable(caster.getX(), caster.getY(), caster.getMovementType(),
				caster.getUnitType().getCollisionSize()), "caster stands on closed ground at "
						+ (caster.getX() - structure.getX()) + "," + (caster.getY() - structure.getY()));
		game.close();
	}
}
