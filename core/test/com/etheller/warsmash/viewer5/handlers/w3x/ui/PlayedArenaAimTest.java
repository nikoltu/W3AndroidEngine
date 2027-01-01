package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** A skill aimed at a unit by the wheel of its button, in every direction and wherever the hero stands on the screen. */
class PlayedArenaAimTest {
	private static final float RANGE = 600;
	private static final String CAST = "cast flashes 1 sounds 0 waits false";
	private static final String REFUSED = "none flashes 0 sounds 1 waits false";

	@TempDir
	Path saves;

	private String aim(final float heroY, final double way, final float far, final String fate)
			throws IOException {
		try (PlayedCard card = new PlayedCard(this.saves, TouchLayout.HERO_ARENA)) {
			card.stage.viewer.things.clear();
			TestObjects.set(card.stage.viewer.worldScene.camera, "rect",
					new Rectangle(0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight()));
			TestObjects.set(card.stage.viewer.worldScene, "covered", new Rectangle());
			final RenderUnit hero = card.seen("Xh02", 0, 900, heroY);
			final CUnit unit = hero.getSimulationUnit();
			PlayedTouchTest.ready(card, hero);
			card.ui.input.selectUnits(new ArrayList<>(List.of(hero)));
			final RenderUnit enemy = card.seen("xf04", 1, 900 + (float) (Math.cos(way) * far),
					heroY + (float) (Math.sin(way) * far));
			if (fate.equals("friend before")) {
				card.seen("xf04", 0, 900 + (float) (Math.cos(way) * RANGE), heroY + (float) (Math.sin(way) * RANGE));
			}
			card.steps(1);
			card.ui.reloadSelectedUnitUI();
			card.frame();
			final GameFingers fingers = card.stage.fingers;
			final float[] skill = fingers.middle(fingers.windows.hud.part("arena spell 0").at);
			fingers.down(0, skill);
			// the finger goes that way as far as the glass does
			final float[] end = { skill[0], skill[1] };
			for (int i = 0; (i < 600) && (end[0] > 1) && (end[1] > 1) && (end[0] < (Gdx.graphics.getWidth() - 1))
					&& (end[1] < (Gdx.graphics.getHeight() - 1)); i++) {
				end[0] += (float) Math.cos(way);
				end[1] -= (float) Math.sin(way);
			}
			fingers.glide(0, skill, end);
			fingers.pass(50);
			if (fate.equals("dies")) {
				enemy.getSimulationUnit().kill(card.world.game());
				card.stage.viewer.things.remove(enemy);
			}
			card.sounds.clear();
			card.stage.viewer.flashed.clear();
			fingers.up(0, end);
			card.steps(1);
			return (unit.getCurrentOrderId() == OrderIds.thunderbolt ? "cast" : "none") + " flashes "
					+ card.stage.viewer.flashed.size() + " sounds " + card.sounds.size() + " waits "
					+ (card.ui.activeCommand != null)
					+ (card.stage.viewer.flashed.isEmpty() ? "" : " " + (card.stage.viewer.flashed.get(0) == enemy));
		}
	}

	/** The button stands close to the corner of the screen: the whole range is reached towards it as well. */
	@Test
	void theRimOfTheWheelCastsAtTheEndOfTheRangeInEveryDirection() throws IOException {
		for (final float heroY : new float[] { 500, 950 }) {
			for (int i = 0; i < 8; i++) {
				final double way = (i * Math.PI) / 4;
				final String at = heroY + " " + (i * 45);
				assertEquals(CAST + " true", aim(heroY, way, RANGE, "stays"), at);
				assertEquals(REFUSED, aim(heroY, way, RANGE * 1.3f, "stays"), at + " out of range");
				assertEquals(REFUSED, aim(heroY, way, RANGE, "dies"), at + " dead");
			}
		}
	}

	/** An own unit close by the aimed point is not in the way of a skill against enemies. */
	@Test
	void aSkillTakesTheNearestUnitItCanBeCastOn() throws IOException {
		for (int i = 0; i < 4; i++) {
			assertEquals(CAST + " true", aim(500, (i * Math.PI) / 2, RANGE - 40, "friend before"));
		}
	}
}
