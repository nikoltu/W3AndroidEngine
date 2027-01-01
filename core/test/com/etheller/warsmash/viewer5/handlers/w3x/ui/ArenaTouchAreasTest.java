package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.etheller.warsmash.input.touch.TouchHudLayout;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.input.touch.TouchSettings;
import com.etheller.warsmash.testing.TestObjects;

/** Under the Hero Arena scheme everything a finger can press has its place to itself, on either side of the screen. */
class ArenaTouchAreasTest {
	static {
		GdxNativesLoader.load();
	}

	private static final int[][] SCREENS = { { 1280, 720 }, { 1600, 720 }, { 1920, 1080 }, { 2340, 1080 },
			{ 2560, 1600 } };
	private static final String ROUND = "arena (attack|deny|attribute|spell .*|minion .*)";

	private static HudStage.Part round(final HudStage hud, final String name, final float[] circle) {
		final ArenaHudLayout at = hud.arenaHud().hudLayout();
		final Rectangle screen = hud.screen();
		final float perX = screen.width / at.width;
		final float perY = screen.height / at.height;
		final float radius = circle[2];
		return new HudStage.Part(name, new Rectangle(screen.x + ((circle[0] - radius) * perX),
				screen.y + ((circle[1] - radius) * perY), 2 * radius * perX, 2 * radius * perY), true, true);
	}

	private static List<HudStage.Part> roundButtons(final HudStage hud, final boolean outer) {
		final ArenaHudLayout at = hud.arenaHud().hudLayout();
		final List<HudStage.Part> buttons = new ArrayList<>();
		buttons.add(round(hud, "attack", at.attack));
		buttons.add(round(hud, "deny", at.deny));
		buttons.add(round(hud, "last hit", at.lastHit));
		buttons.add(round(hud, "heroes only", at.heroes));
		buttons.add(round(hud, "attribute bonus", at.attribute));
		buttons.add(round(hud, "courier", at.courier));
		for (int i = 0; i < (outer ? ArenaHudLayout.ABILITY_SLOTS : ArenaHudLayout.INNER_SLOTS); i++) {
			buttons.add(round(hud, "spell " + i, at.abilities[i]));
		}
		for (int i = 0; i < ArenaHudLayout.MINION_SLOTS; i++) {
			buttons.add(round(hud, "minion " + i, (outer ? at.minionsFar : at.minions)[i]));
		}
		return buttons;
	}

	/** What is no round button: the group buttons in use, the console, the portraits of both teams, the menu buttons. */
	private static List<HudStage.Part> others(final HudStage hud, final int rows) {
		final ControlGroupBar bar = ArenaCourierPlaceTest.groups(hud, rows);
		final List<HudStage.Part> others = new ArrayList<>();
		for (final HudStage.Part part : hud.parts()) {
			final boolean pressed = part.touchable || part.name.equals("arena bars") || part.name.equals("arena heroes");
			if (pressed && !part.name.startsWith("group ") && !part.name.matches(ROUND)) {
				others.add(part);
			}
		}
		final float size = (float) TestObjects.get(bar, "rowSize");
		for (int row = 0; row < rows; row++) {
			final float x = (float) TestObjects.call(bar, "rowX", new Class<?>[] { int.class }, row);
			final float y = (float) TestObjects.call(bar, "rowBottom", new Class<?>[] { int.class }, row);
			others.add(new HudStage.Part("group button " + row, hud.toDesign(new Rectangle(x, y, size, size)), true,
					false));
		}
		return others;
	}

	private static void look(final HudStage hud, final boolean outer, final int rows, final String at,
			final Set<String> faults) {
		final List<HudStage.Part> others = others(hud, rows);
		final List<HudStage.Part> all = roundButtons(hud, outer);
		all.addAll(others);
		for (int i = 0; i < all.size(); i++) {
			for (int j = 0; j < i; j++) {
				if (hud.overlap(all.get(i), all.get(j)) > HudPartsTest.SLACK) {
					faults.add(all.get(j).name + " and " + all.get(i).name + at + " by "
							+ hud.overlap(all.get(i), all.get(j)));
				}
			}
		}
		TestObjects.set(hud.stage.ui, "subMenuOrderIdStack", new ArrayList<Integer>());
		hud.showArenaButtons();
		for (final String slot : new String[] { "attackSlot", "attributeSlot", "courierSlot" }) {
			TestObjects.set(TestObjects.get(hud.arenaHud(), slot), "shown", true);
		}
		ArenaMinionPlacesTest.showOuterSpells(hud, outer);
		for (final HudStage.Part other : others) {
			if (other.name.startsWith("group ") && isTakenByTheConsole(hud, other.at)) {
				faults.add("the finger's slack of a round button and " + other.name + at);
			}
		}
	}

	/** The console is asked first for a finger, and takes it a little beside its round buttons too. */
	private static boolean isTakenByTheConsole(final HudStage hud, final Rectangle at) {
		final ArenaHudLayout layout = hud.arenaHud().hudLayout();
		final Rectangle screen = hud.screen();
		for (int column = 0; column <= 8; column++) {
			for (int row = 0; row <= 8; row++) {
				final float x = (((at.x - screen.x) + (at.width * (0.01f + (0.1225f * column)))) * layout.width)
						/ screen.width;
				final float y = (((at.y - screen.y) + (at.height * (0.01f + (0.1225f * row)))) * layout.height)
						/ screen.height;
				if (hud.arenaHud().partAt(x, y) != HeroArenaHud.Part.NONE) {
					return true;
				}
			}
		}
		return false;
	}

	private static Set<String> everywhere(final boolean mirrored) throws IOException {
		final Set<String> faults = new TreeSet<>();
		for (final int[] screen : SCREENS) {
			for (final int percent : new int[] { 100, 150 }) {
				for (final HudStage.Data data : HudStage.Data.values()) {
					for (final int heroes : new int[] { 1, 3, 7 }) {
						try (HudStage hud = new HudStage(screen[0], screen[1], percent, data, true, heroes)) {
							for (final float scale : new float[] { 1, 1.5f, TouchSettings.MAX_GROUP_BUTTON_SCALE }) {
								final TouchHudLayout sides = new TouchHudLayout();
								sides.setMirrored(mirrored);
								for (final boolean outer : new boolean[] { false, true }) {
									ArenaMinionPlacesTest.showOuterSpells(hud, outer);
									hud.setGroupButtons(scale, sides);
									for (final int rows : new int[] { 1, 4, 10 }) {
										look(hud, outer, rows, ": " + rows + " group buttons of size " + scale + ", "
												+ heroes + " heroes, " + (outer ? 7 : 4) + " spells at " + screen[0] + "x"
												+ screen[1] + ", " + percent + " %, " + data, faults);
									}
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
		}
		return faults;
	}

	@Test
	void noTwoOverlapInTheUsualLayout() throws IOException {
		HudPartsTest.none(everywhere(false));
	}

	@Test
	void noTwoOverlapInTheMirroredLayout() throws IOException {
		HudPartsTest.none(everywhere(true));
	}
}
