package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.etheller.warsmash.input.touch.TouchHudLayout;
import com.etheller.warsmash.input.touch.TouchHudLayout.Element;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.testing.TestObjects;

/** The courier's button stands at the edge of the screen over the group buttons, on nothing else of the console. */
class ArenaCourierPlaceTest {
	static {
		GdxNativesLoader.load();
	}

	/** 20:9, 19.5:9, 16:9 on a phone and as a small tablet, 16:10 and 4:3. */
	private static final int[][] SCREENS = { { 2400, 1080 }, { 2340, 1080 }, { 1920, 1080 }, { 1280, 800 },
			{ 2960, 1848 }, { 1024, 768 } };
	private static final float SLACK = 0.5f;

	/** The column of the groups as the game last drew it, with this many buttons, the plus on top. */
	static ControlGroupBar groups(final HudStage hud, final int rows) {
		final MeleeUI ui = hud.stage.ui;
		final ControlGroupBar bar = new ControlGroupBar(hud.stage.viewport, () -> hud.data.reforged, () -> true,
				ui::arenaTopLimit, ui::consoleRightTop, null, null, null);
		TestObjects.set(ui.groups, "controlGroupBar", bar);
		bar.columnLeft();
		TestObjects.call(bar, "arrange", new Class<?>[] { int.class }, rows);
		TestObjects.set(bar, "rowCount", rows);
		hud.arenaHud().layout();
		return bar;
	}

	static HudStage.Part courier(final HudStage hud) {
		final ArenaHudLayout at = hud.arenaHud().hudLayout();
		final Rectangle screen = hud.screen();
		final float perX = screen.width / at.width;
		final float perY = screen.height / at.height;
		final float radius = at.courier[2];
		return new HudStage.Part("courier", new Rectangle(screen.x + ((at.courier[0] - radius) * perX),
				screen.y + ((at.courier[1] - radius) * perY), 2 * radius * perX, 2 * radius * perY), true, true);
	}

	private static void check(final HudStage hud, final int rows, final String at, final List<String> faults) {
		final ControlGroupBar bar = groups(hud, rows);
		final ArenaHudLayout layout = hud.arenaHud().hudLayout();
		final float[] courier = layout.courier;
		if (!ArenaMinionPlacesTest.fits(hud, courier)) {
			faults.add("off the screen" + at);
		}
		final List<float[]> buttons = new ArrayList<>(List.of(layout.attack, layout.deny, layout.lastHit, layout.heroes,
				layout.attribute));
		buttons.addAll(List.of(layout.abilities));
		buttons.addAll(List.of(layout.minions));
		buttons.addAll(List.of(layout.minionsFar));
		for (final float[] button : buttons) {
			if (Math.hypot(button[0] - courier[0], button[1] - courier[1]) < ((button[2] + courier[2]) - SLACK)) {
				faults.add("on a round button" + at);
			}
		}
		final HudStage.Part part = courier(hud);
		for (final HudStage.Part square : hud.buildingGrid()) {
			if (hud.overlap(part, square) > HudPartsTest.SLACK) {
				faults.add("on " + square.name + at);
			}
		}
		for (final HudStage.Part other : hud.parts()) {
			if (!other.name.startsWith("group ") && (hud.overlap(part, other) > HudPartsTest.SLACK)) {
				faults.add("on " + other.name + at);
			}
		}
		final float size = (float) TestObjects.get(bar, "rowSize");
		for (int row = 0; row < rows; row++) {
			final float x = (float) TestObjects.call(bar, "rowX", new Class<?>[] { int.class }, row);
			final float y = (float) TestObjects.call(bar, "rowBottom", new Class<?>[] { int.class }, row);
			if (hud.overlap(part, new HudStage.Part("group", hud.toDesign(new Rectangle(x, y, size, size)), true,
					false)) > HudPartsTest.SLACK) {
				faults.add("on group button " + row + at);
			}
		}
	}

	@Test
	void itIsOnTheScreenAndOnNothingElse() throws IOException {
		everywhere(false);
	}

	/** The hero buttons and the idle worker button then stand at the edge the groups have. */
	@Test
	void inAMirroredLayoutItIsOnNothingElseEither() throws IOException {
		everywhere(true);
	}

	private static void everywhere(final boolean mirrored) throws IOException {
		final List<String> faults = new ArrayList<>();
		for (final int[] screen : SCREENS) {
			for (final int percent : new int[] { 100, 150 }) {
				for (final HudStage.Data data : HudStage.Data.values()) {
					try (HudStage hud = new HudStage(screen[0], screen[1], percent, data, true, 3)) {
						final TouchHudLayout sides = new TouchHudLayout();
						sides.setMirrored(mirrored);
						hud.setGroupButtons(1, sides);
						for (final boolean outer : new boolean[] { false, true }) {
							ArenaMinionPlacesTest.showOuterSpells(hud, outer);
							for (int rows = 1; rows <= 10; rows++) {
								check(hud, rows, " with " + rows + " group buttons and " + (outer ? 7 : 4) + " spells at "
										+ screen[0] + "x" + screen[1] + ", " + percent + " %, " + data, faults);
							}
						}
					}
					finally {
						TouchHudLayout.install(new TouchHudLayout());
						TouchInputRouter.install(null);
					}
				}
			}
		}
		assertTrue(faults.isEmpty(), faults.size() + " faults: " + faults.stream().limit(12).toList());
	}

	/** With as many heroes as there are places, and with the hero buttons larger. */
	@Test
	void manyHeroesInAMirroredLayoutHaveTheirButtonsToThemselves() throws IOException {
		final List<String> faults = new ArrayList<>();
		for (final int[] screen : SCREENS) {
			for (final int percent : new int[] { 100, 150 }) {
				for (final int heroes : new int[] { 1, 2, 3, 5, 7 }) {
					try (HudStage hud = new HudStage(screen[0], screen[1], percent, HudStage.Data.WIDE, true, heroes)) {
						for (final float scale : new float[] { 0.7f, 1, 1.5f }) {
							final TouchHudLayout sides = new TouchHudLayout();
							sides.setMirrored(true);
							sides.set(Element.HEROES, 0, 0, scale);
							hud.setGroupButtons(1, sides);
							check(hud, 3, " with " + heroes + " heroes of size " + scale + " at " + screen[0] + "x"
									+ screen[1] + ", " + percent + " %", faults);
						}
					}
					finally {
						TouchHudLayout.install(new TouchHudLayout());
						TouchInputRouter.install(null);
					}
				}
			}
		}
		assertTrue(faults.isEmpty(), faults.size() + " faults: " + faults.stream().limit(12).toList());
	}

	@Test
	void itLeavesRoomForTwoMoreGroupsAndIsAsLargeAsAMinionsButton() throws IOException {
		for (final int[] screen : SCREENS) {
			try (HudStage hud = new HudStage(screen[0], screen[1], 100, HudStage.Data.WIDE, true, 3)) {
				final String at = " at " + screen[0] + "x" + screen[1];
				final ControlGroupBar bar = groups(hud, 1);
				final ArenaHudLayout layout = hud.arenaHud().hudLayout();
				assertEquals(layout.minions[0][2], layout.courier[2], 0.01f, "size" + at);
				final float size = (float) TestObjects.get(bar, "rowSize");
				final float third = (float) TestObjects.call(bar, "rowBottom", new Class<?>[] { int.class }, 2) + size;
				final Rectangle courier = courier(hud).at;
				final float over = hud.toDesign(new Rectangle(0, third, 0, 0)).y;
				assertTrue(courier.y >= over, courier.y + " under " + over + at);
				assertTrue(courier.y < (over + (0.15f * hud.screen().height)), "near the groups" + at);
				assertTrue((courier.x + courier.width) > (hud.screen().x + hud.screen().width - 0.01f), "at the edge" + at);
			}
		}
	}

	/** Where the player puts the spells or the stick it moves aside, and it does not go along with the spells. */
	@Test
	void theBlockOrTheStickInItsPlacePutsItAside() throws IOException {
		final List<String> faults = new ArrayList<>();
		for (final int[] screen : SCREENS) {
			try (HudStage hud = new HudStage(screen[0], screen[1], 100, HudStage.Data.WIDE, true, 3)) {
				for (final float y : new float[] { 0, 0.1f, 0.2f, 0.3f, 1 }) {
					for (final float scale : new float[] { 0.7f, 1, 1.5f }) {
						for (final boolean mirrored : new boolean[] { false, true }) {
							final TouchHudLayout moved = new TouchHudLayout();
							moved.setMirrored(mirrored);
							moved.set(Element.ABILITIES, 0, y, scale);
							hud.setGroupButtons(1, moved);
							check(hud, 3, " block " + moved.toIni() + " at " + screen[0] + "x" + screen[1], faults);
						}
					}
				}
			}
			finally {
				TouchHudLayout.install(new TouchHudLayout());
				TouchInputRouter.install(null);
			}
		}
		assertTrue(faults.isEmpty(), faults.size() + " faults: " + faults.stream().limit(12).toList());
	}
}
