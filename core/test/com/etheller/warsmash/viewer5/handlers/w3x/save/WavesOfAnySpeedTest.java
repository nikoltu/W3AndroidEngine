package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;

/** A wave hits everybody on its way, however fast the map lets it go; with the speed 0 it is there at once. */
class WavesOfAnySpeedTest {
	private static final int ORDERED = 5;

	private static final class Wave extends ContinuedGame.Story {
		private final String spell;
		private final String speed;

		Wave(final String spell, final String speed) {
			this.spell = spell;
			this.speed = speed;
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			final String still = OldSaveWorld.FIGHTER.replace("weapsOn=1", "weapsOn=0") + "\nregenHP=0\nacquire=0\nHP=900\n";
			return "[x0c1]\n" + still + "manaN=500\nmana0=500\nabilList=" + this.spell + "\n[x0e1]\n" + still;
		}

		@Override
		String abilities() {
			return "[" + this.spell + "]\ncode=" + this.spell + "\nlevels=1\nRng1=700\nCost1=10\nArea1=125\nDataA1=75\n"
					+ "DataB1=10000\nDataC1=800\nDataD1=200\ntargs1=ground,enemy\nMissilespeed=" + this.speed + "\n";
		}
	}

	/** What those on the way, beside it, behind its end and behind the caster have lost after the wave is over. */
	private static List<Integer> lost(final String spell, final String speed) throws IOException {
		final ContinuedGame game = new ContinuedGame(new Wave(spell, speed));
		game.playTo(1);
		final CUnit caster = game.place("x0c1", 0, 1000, 1000);
		final List<CUnit> enemies = new ArrayList<>();
		for (final int[] at : new int[][] { { 1150, 1000 }, { 1300, 1050 }, { 1450, 950 }, { 1600, 1000 }, { 1750, 1100 },
				{ 1150, 1300 }, { 1750, 1350 }, { 1000, 600 } }) {
			enemies.add(game.place("x0e1", 1, at[0], at[1]));
		}
		game.playTo(ORDERED);
		new CPlayerUnitOrderExecutor(game.game, 0).issuePointOrder(caster.getHandleId(), ContinuedGame.ability(caster, spell),
				spell.equals("AOsh") ? OrderIds.shockwave : OrderIds.carrionswarm, 1700, 1000, false);
		game.playTo(ORDERED + 200);
		final List<Integer> lost = new ArrayList<>();
		for (final CUnit enemy : enemies) {
			lost.add(900 - Math.round(enemy.getLife()));
		}
		game.close();
		return lost;
	}

	@ParameterizedTest
	@ValueSource(strings = { "AOsh", "AUcs" })
	void aWaveHitsThoseOnItsWayAtAnySpeed(final String spell) throws IOException {
		final List<Integer> expected = List.of(75, 75, 75, 75, 75, 0, 0, 0);
		for (final String speed : new String[] { "300", "1050", "3000", "9000", "100000", "0", "-5" }) {
			assertEquals(expected, lost(spell, speed), "speed " + speed);
		}
	}
}
