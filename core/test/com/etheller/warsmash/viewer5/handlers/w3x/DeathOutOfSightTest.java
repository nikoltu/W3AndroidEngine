package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.utils.LongMap;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;

/** What falls in the fog is shown as far fallen as it is once it is scouted, not falling from the start. */
class DeathOutOfSightTest extends WorldFrameRig {
	/** The Death animation of the model goes from here for a second. */
	private static final int DEATH_START = 2000;

	private RenderUnit unit;
	private CPlayerFogOfWar fog;

	private void inTheFog() {
		this.unit = this.map.units.get(0);
		this.fog = this.map.simulation.getPlayer(0).getFogOfWar();
		TestObjects.set(this.map.simulation, "fogEnabled", true);
		TestObjects.set(this.map.simulation, "fogMaskEnabled", true);
		TestObjects.set(this.map.simulation, "sharedVisions", new LongMap<>());
		TestObjects.set(this.map, "replayVisionPlayer", War3MapViewer.REPLAY_VISION_NONE);
	}

	private void seen(final CFogState state) {
		this.fog.setVisible(this.map.simulation.getPathingGrid(), this.units.get(0).getX(), this.units.get(0).getY(),
				state);
	}

	private void steps(final int steps) {
		TestObjects.set(this.map.simulation, "gameTurnTick", this.map.simulation.getGameTurnTick() + steps);
		this.unit.updateAnimations(this.map);
	}

	private int shown() {
		assertEquals(DEATH, this.unit.instance.sequence);
		return this.unit.instance.frame - DEATH_START;
	}

	@Test
	void aUnitThatDiedInTheFogIsAsFarFallenAsItIs() {
		inTheFog();
		steps(0);
		TestObjects.set(this.units.get(0), "life", 0f);
		steps(0);
		steps(12);
		assertTrue(this.unit.instance.hidden());
		seen(CFogState.VISIBLE);
		steps(0);
		assertEquals(600, shown(), 2);
		steps(0);
		assertEquals(600, shown(), 2);
	}

	@Test
	void aUnitThatFellInSightGoesOnInTheFog() {
		inTheFog();
		seen(CFogState.VISIBLE);
		TestObjects.set(this.units.get(0), "life", 0f);
		steps(0);
		assertEquals(0, shown(), 2);
		seen(CFogState.FOGGED);
		steps(0);
		steps(8);
		seen(CFogState.VISIBLE);
		steps(0);
		assertEquals(400, shown(), 2);
	}

	@Test
	void whatDiesAsItIsScoutedFallsFromTheStart() {
		inTheFog();
		steps(0);
		steps(12);
		TestObjects.set(this.units.get(0), "life", 0f);
		seen(CFogState.VISIBLE);
		steps(0);
		assertEquals(0, shown(), 2);
	}
}
