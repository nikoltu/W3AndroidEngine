package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.save.PickupWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Which of several things under a finger an order, a spell or a touch takes, and what it takes beside them. */
class FingerTargetsTest {
	private static final int REACH = 20;
	private static final TouchLayout[] SCHEMES = { TouchLayout.CLASSIC, TouchLayout.DOUBLE_TAP };

	@TempDir
	Path saves;

	private PlayedCard open(final TouchLayout layout, final PickupWorld world) throws IOException {
		final PlayedCard card = new PlayedCard(this.saves, layout, world);
		card.stage.viewer.things.clear();
		TestObjects.set(card.stage.viewer.worldScene.camera, "rect",
				new Rectangle(0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight()));
		TestObjects.set(card.stage.viewer.worldScene, "covered", new Rectangle());
		return card;
	}

	private static RenderUnit hero(final PlayedCard card) {
		final RenderUnit hero = card.seen("Xh02", 0, 500, 700);
		PlayedTouchTest.ready(card, hero);
		card.ui.input.selectUnits(new ArrayList<>(List.of(hero)));
		card.steps(1);
		return hero;
	}

	private static void tap(final PlayedCard card, final float[] at) {
		card.stage.fingers.down(0, at);
		card.stage.fingers.pass(30);
		card.stage.fingers.up(0, at);
	}

	/** The order to what is there: held in the classic scheme, tapped twice in the other. */
	private static void order(final PlayedCard card, final TouchLayout layout, final float[] at) {
		if (layout == TouchLayout.CLASSIC) {
			card.stage.fingers.down(0, at);
			card.stage.fingers.pass(600);
			card.stage.fingers.up(0, at);
		}
		else {
			tap(card, at);
			card.stage.fingers.pass(60);
			tap(card, at);
		}
		card.stage.fingers.pass(700);
		card.steps(1);
	}

	private static Object target(final PlayedCard card, final RenderUnit unit) {
		final CUnit ordered = unit.getSimulationUnit();
		return ordered.getCurrentOrder() == null ? null : ordered.getCurrentOrder().getTarget(card.world.game());
	}

	/** The nearer the camera, the further the units are apart in the picture; what is nearest to the finger is in front. */
	@Test
	void anEnemyHeroIsTakenOutOfAnyCrowdOfOthers() throws IOException {
		int fromBehind = 0;
		for (final TouchLayout layout : SCHEMES) {
			for (int seed = 0; seed < 60; seed++) {
				final Random random = new Random(seed);
				try (PlayedCard card = open(layout, PlayedCard.world())) {
					final RenderUnit own = hero(card);
					final float zoom = 0.4f + (random.nextInt(4) * 0.4f);
					final List<RenderUnit> enemies = new ArrayList<>();
					for (final String type : new String[] { "xf04", "xb03", "xs02", "Xh02" }) {
						enemies.add(card.seen(type, 1, 900 + (zoom * (random.nextInt(50) - 25)),
								700 + (zoom * (random.nextInt(50) - 25))));
					}
					enemies.get(2).getSimulationUnit().kill(card.world.game());
					card.steps(1);
					RenderUnit expected = null;
					float nearest = Float.MAX_VALUE;
					final Map<RenderWidget, Vector2> things = card.stage.viewer.things;
					for (final RenderUnit enemy : enemies) {
						final float away = things.get(enemy).dst(900, 700);
						if ((away <= REACH) && (away < nearest) && !enemy.getSimulationUnit().isDead()) {
							nearest = away;
							expected = enemy;
						}
					}
					if ((things.get(enemies.get(3)).dst(900, 700) <= REACH) && (expected != enemies.get(3))) {
						fromBehind++;
						expected = enemies.get(3);
					}
					order(card, layout, card.pixel(900, 700));
					final Object taken = target(card, own);
					if (expected != null) {
						assertSame(expected.getSimulationUnit(), taken, layout + " " + seed);
					}
					else {
						assertTrue(!(taken instanceof CUnit), layout + " " + seed);
					}
				}
			}
		}
		assertTrue(fromBehind > 10, "only " + fromBehind);
	}

	@Test
	void aSpellOfAFingerMeansTheHeroAndOneOfTheMouseWhatIsInFront() throws IOException {
		for (final boolean finger : new boolean[] { true, false }) {
			try (PlayedCard card = open(TouchLayout.DOUBLE_TAP, PlayedCard.world())) {
				final RenderUnit own = hero(card);
				final RenderUnit front = card.seen("xf04", 1, 900, 700);
				final RenderUnit enemy = card.seen("Xh02", 1, 910, 700);
				card.steps(1);
				card.press(card.button(OrderIds.thunderbolt));
				if (finger) {
					tap(card, card.pixel(900, 700));
				}
				else {
					card.stage.fingers.mouse(card.pixel(900, 700), 0);
					card.stage.fingers.mouse(card.pixel(900, 700), 1);
					card.stage.fingers.mouse(card.pixel(900, 700), 0);
				}
				card.steps(1);
				assertSame((finger ? enemy : front).getSimulationUnit(), target(card, own), "finger " + finger);
			}
		}
	}

	@Test
	void anOwnUnitInFrontOfAnEnemyHeroStaysTheOneTouched() throws IOException {
		try (PlayedCard card = open(TouchLayout.CLASSIC, PlayedCard.world())) {
			final RenderUnit own = hero(card);
			final RenderUnit front = card.seen("xf04", 0, 900, 700);
			card.seen("Xh02", 1, 910, 700);
			card.steps(1);
			order(card, TouchLayout.CLASSIC, card.pixel(900, 700));
			assertSame(front.getSimulationUnit(), target(card, own));
		}
	}

	@Test
	void aSpellForUnitsTakesTheOneBesideTheFingerAndAnAttackTheGround() throws IOException {
		for (final int command : new int[] { OrderIds.thunderbolt, OrderIds.attack }) {
			for (final boolean finger : new boolean[] { true, false }) {
				try (PlayedCard card = open(TouchLayout.DOUBLE_TAP, PlayedCard.world())) {
					final RenderUnit own = hero(card);
					final RenderUnit enemy = card.seen("xf04", 1, 900, 700);
					card.steps(1);
					card.press(card.button(command));
					final float[] beside = card.pixel(900 + REACH + 10, 700);
					if (finger) {
						tap(card, beside);
					}
					else {
						card.stage.fingers.mouse(beside, 0);
						card.stage.fingers.mouse(beside, 1);
						card.stage.fingers.mouse(beside, 0);
					}
					card.steps(1);
					final boolean taken = finger && (command == OrderIds.thunderbolt);
					assertEquals(taken, target(card, own) == enemy.getSimulationUnit(), command + " finger " + finger);
					assertEquals(taken || (command == OrderIds.attack), card.ui.activeCommand == null);
				}
			}
		}
	}

	@Test
	void aTownPortalBesideTheHallOnTheMinimapTakesTheHall() throws IOException {
		for (final int away : new int[] { 60, 700 }) {
			for (final boolean finger : new boolean[] { true, false }) {
				final PickupWorld world = new PickupWorld(
						String.join("\n", "", "[Xh09]", "FIGHTER", "acquire=0", "STR=22", "AGI=13", "INT=17", "Primary=STR",
								"manaN=100", "mana0=100", "Propernames=First", "nameCount=1", "abilList=AInv", "[xb09]",
								"isbldg=1", "HP=900", "defType=fort", "collision=72", "sight=900", "nsight=900",
								"targType=structure", "type=mechanical,townhall", "pathTex=own4", "race=human"),
						String.join("\n", "[xi09]", "HP=75", "Level=1", "abilList=AItp", "class=Charged", "usable=1", "uses=1",
								"droppable=1", ""),
						String.join("\n", "", "[AItp]", "code=AItp", "levels=1", "DataA1=3", "DataB1=0", "Area1=20",
								"Rng1=99999", "Cast1=0.6"));
				try (PlayedCard card = open(TouchLayout.DOUBLE_TAP, world)) {
					final RenderUnit own = card.seen("Xh09", 0, 500, 700);
					PlayedTouchTest.give(card, own, "xi09");
					final RenderUnit hall = card.seen("xb09", 0, 200, 200);
					card.ui.input.selectUnits(new ArrayList<>(List.of(own)));
					card.steps(1);
					card.press(card.ui.inventoryIcons[0][0]);
					assertTrue(card.ui.activeCommand != null);
					final float[] at = minimap(card, 200 + away, 200);
					if (finger) {
						tap(card, at);
					}
					else {
						card.stage.fingers.mouse(at, 0);
						card.stage.fingers.mouse(at, 1);
						card.stage.fingers.mouse(at, 0);
					}
					card.steps(1);
					assertEquals(finger && (away == 60), target(card, own) == hall.getSimulationUnit(),
							"finger " + finger + " " + away);
				}
			}
		}
	}

	/** Where the minimap shows the world point. */
	private static float[] minimap(final PlayedCard card, final float x, final float y) {
		final Rectangle area = card.ui.meleeUIMinimap.pressedArea();
		final Vector2 low = card.ui.meleeUIMinimap.getWorldPointFromScreen(area.x, area.y);
		final Vector2 high = card.ui.meleeUIMinimap.getWorldPointFromScreen(area.x + area.width, area.y + area.height);
		final Vector2 at = card.ui.uiViewport.project(new Vector2(
				area.x + (((x - low.x) / (high.x - low.x)) * area.width),
				area.y + (((y - low.y) / (high.y - low.y)) * area.height)));
		return new float[] { at.x, Gdx.graphics.getHeight() - at.y };
	}
}
