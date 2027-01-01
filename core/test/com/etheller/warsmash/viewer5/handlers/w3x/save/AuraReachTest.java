package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/** A unit that comes into an aura joins it at the distance one that goes away leaves it at, on every side of the carrier. */
class AuraReachTest {
	private static final float[][] SIDES = { { 1, 0 }, { 0, 1 }, { -1, 0 }, { 0, -1 }, { 0.6f, 0.8f } };

	private static boolean has(final CUnit unit, final String aura) {
		return unit.getAbilityByRawcode(War3ID.fromString("B" + aura.substring(1))) != null;
	}

	@ParameterizedTest
	@ValueSource(strings = { "AHad", "AHas" })
	void joinsWhereItWouldStay(final String aura) throws IOException {
		final ContinuedGame game = new ContinuedGame(new ContinuedGame.Story() {
			@Override
			boolean needsDescribedSpells() {
				return true;
			}

			@Override
			String units() {
				final String unit = OldSaveWorld.FIGHTER + "\nacquire=0\n";
				return "[u001]\n" + unit + "abilList=" + aura + "\n[u002]\n" + unit;
			}

			@Override
			String abilities() {
				return "[" + aura + "]\ncode=" + aura + "\nlevels=1\nArea1=600\nBuffID1=B" + aura.substring(1)
						+ "\nDataA1=1\nDataB1=0\ntargs1=ground,friend,self,vuln,invu\n";
			}
		});
		game.playTo(1);
		game.place("u001", 0, 1600, 1600);
		final CUnit[] near = new CUnit[SIDES.length];
		final CUnit[] far = new CUnit[SIDES.length];
		final CUnit[] gone = new CUnit[SIDES.length];
		for (int i = 0; i < SIDES.length; i++) {
			near[i] = game.place("u002", 0, 1600 + (625 * SIDES[i][0]), 1600 + (625 * SIDES[i][1]));
			far[i] = game.place("u002", 0, 1600 + (680 * SIDES[i][0]), 1600 + (680 * SIDES[i][1]));
			gone[i] = game.place("u002", 0, 1600 + (300 * SIDES[i][0]), 1600 + (300 * SIDES[i][1]));
		}
		game.playTo(40);
		for (int i = 0; i < SIDES.length; i++) {
			// beside the one that was there from the start
			gone[i].setPoint(1600 + (625 * SIDES[i][0]) + (40 * SIDES[i][1]), 1600 + (625 * SIDES[i][1]) - (40 * SIDES[i][0]),
					game.game.getWorldCollision(), game.game.getRegionManager());
		}
		game.playTo(240);
		for (int i = 0; i < SIDES.length; i++) {
			assertEquals(true, has(gone[i], aura), "gone to side " + i);
			assertEquals(true, has(near[i], aura), "stands on side " + i);
			assertEquals(false, has(far[i], aura), "too far on side " + i);
		}
		game.close();
	}
}
