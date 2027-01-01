package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CBuffEnsnare;

/** Measured on 1.29: a net brings a flyer down to the lowest height of its type; a script still reads the old one. */
class SnaredFlyerHeightTest {
	private static final float LOWER_SECONDS = 0.6f;

	@Test
	void aFlyerAtItsOwnHeightComesDownSlowly() throws Exception {
		comesDown(240, 36, false);
	}

	@Test
	void aRaisedFlyerComesDownInTheTimeOfTheAbility() throws Exception {
		comesDown(500, 12, false);
	}

	@Test
	void aPausedFlyerComesDownToo() throws Exception {
		comesDown(500, 12, true);
	}

	private static void comesDown(final float from, final int steps, final boolean paused) throws Exception {
		final SpellStage stage = new SpellStage()
				.unitType("u001", "movetp=fly", "targType=air", "moveHeight=240", "moveFloor=90").start();
		final CUnit gryphon = stage.place("u001", 0, 1000, 1000);
		gryphon.setFlyHeight(from);
		if (paused) {
			gryphon.pauseByScript(true, stage.game.game);
		}
		gryphon.add(stage.game.game, new CBuffEnsnare(stage.game.game.getHandleIdAllocator().createId(),
				War3ID.fromString("Bena"), 10, true, 200, LOWER_SECONDS));
		stage.play(steps / 2);
		assertEquals((from + 90) / 2, gryphon.getFlyHeight(), (from - 90) * 0.12f);
		stage.play((steps / 2) + 2);
		assertEquals(90, gryphon.getFlyHeight(), 0.01f);
		assertTrue(CBuffEnsnare.getFlyingSnare(gryphon).getScriptFlyHeight() == from);
		stage.game.close();
	}
}
