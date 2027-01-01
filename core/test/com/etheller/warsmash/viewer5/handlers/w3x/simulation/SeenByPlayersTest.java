package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;

/** Every fog update marks the units a player sees then as seen by it, whatever lets the player see them. */
class SeenByPlayersTest {
	private final StepBenchWorld world = new StepBenchWorld(200);
	private final CSimulation game = this.world.game;

	SeenByPlayersTest() throws IOException {
	}

	/** Compares with what each player sees when asked one unit at a time. Returns how many units players have not seen. */
	private int assertSeen(final String when) {
		for (int i = 0; i < 60; i++) {
			this.world.step();
		}
		for (final CUnit unit : this.game.getUnits()) {
			unit.visibility.seenByPlayers = 0;
		}
		this.game.updateFogOfWar();
		int unseen = 0;
		int seen = 0;
		for (final CUnit unit : this.game.getUnits()) {
			for (int player = 0; (player < this.game.getPlayers().size()) && !unit.isDead(); player++) {
				final boolean marked = ((unit.visibility.seenByPlayers >>> player) & 1) != 0;
				assertEquals(unit.isVisible(this.game, player), marked, when + ": player " + player + ", unit " + unit.getHandleId());
				if (marked) {
					seen++;
				}
				else {
					unseen++;
				}
			}
		}
		assertTrue(seen > 0, when);
		return unseen;
	}

	@Test
	void whatAPlayerSeesIsSeen() {
		final int unseen = assertSeen("fog");
		assertTrue(unseen > 0);
		this.game.getPlayer(0).setAlliance(4, CAllianceType.SHARED_VISION, true);
		assertTrue(assertSeen("shared vision") < unseen);
		CUnit far = null;
		for (final CUnit unit : this.game.getUnits()) {
			if (!unit.isDead() && !unit.isVisible(this.game, 5)) {
				far = unit;
			}
		}
		// it lights no ground of its own
		far.visibility.sightBonus = -10000;
		this.game.setUnitSharedVision(far, this.game.getPlayer(5), true);
		assertSeen("one unit's own vision");
		assertTrue(((far.visibility.seenByPlayers >>> 5) & 1) != 0);
		this.game.setUnitSharedVision(far, this.game.getPlayer(5), false);
		assertSeen("no longer");
	}

	@Test
	void withoutFogOrMaskTheUnitsShowAsTheGroundDoes() {
		// player 6 was at a unit of player 1 once
		CUnit visited = null;
		for (final CUnit unit : this.game.getUnits()) {
			visited = (visited == null) && (unit.getPlayerIndex() == 1) ? unit : visited;
		}
		final CUnit scout = this.world.unit(StepBenchWorld.SOLDIER, 6, visited.getX(), visited.getY());
		this.game.update();
		this.game.updateFogOfWar();
		assertTrue(visited.isVisible(this.game, 6));
		this.game.removeUnit(scout);
		this.game.setFogMaskEnabled(false);
		assertTrue(assertSeen("no mask") > 0);
		this.game.setFogEnabled(false);
		assertEquals(0, assertSeen("neither"));
		this.game.setFogMaskEnabled(true);
		assertSeen("no fog");
		assertTrue(((visited.visibility.seenByPlayers >>> 6) & 1) != 0);
		this.game.setFogEnabled(true);
		this.game.getPlayer(6).getFogOfWar().revealAll();
		assertSeen("both again");
	}
}
