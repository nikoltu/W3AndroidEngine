package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.input.touch.ScreenEdges;
import com.etheller.warsmash.launcher.LauncherLanguage;
import com.etheller.warsmash.launcher.LauncherText;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame;
import com.etheller.warsmash.parsers.fdf.frames.SingleStringFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.OwnWords;
import com.etheller.warsmash.testing.TestObjects;

/**
 * The tool tips of the console as long as they get in each language: every word is drawn, without a mark of the colors,
 * inside the box and on the screen, and the box leaves the button free that is pointed at.
 */
class TipsInEveryLanguageTest {
	private static final int[][] SCREENS = { { 1024, 768 }, { 1280, 720 }, { 2400, 1080 } };
	private static final String[] WORDS = { "options_health_bars_damaged", "options_goldmine_counter",
			"replay_broke_off", "game_not_saved_full" };
	private static final float SLACK = HudPartsTest.SLACK + 0.0005f;

	private static void letters(final UIFrame frame, final StringBuilder out) {
		if (frame instanceof SingleStringFrame) {
			out.append(TestObjects.get(frame, "text"));
		}
		else if (frame instanceof AbstractUIFrame) {
			for (final UIFrame child : ((AbstractUIFrame) frame).getChildFrames()) {
				letters(child, out);
			}
		}
	}

	/** What is drawn of a text, without the spaces a line can end with. */
	private static String drawn(final StringFrame text) {
		final StringBuilder out = new StringBuilder();
		letters((UIFrame) TestObjects.get(text, "internalFramesContainer"), out);
		return out.toString().replaceAll("\\s", "");
	}

	private static String plain(final String text) {
		return text.replaceAll("(?i)\\|c[0-9a-f]{8}|\\|r|\\|n|\\s", "");
	}

	@Test
	void everyTipIsWholeAndBesideItsButton() throws IOException {
		assertEquals(12, LauncherLanguage.codes().length);
		final Set<String> faults = new TreeSet<>();
		int looked = 0;
		for (final String language : LauncherLanguage.codes()) {
			final LauncherText.Source words = OwnWords.of(language);
			final List<String> sentences = new ArrayList<>();
			for (final String key : WORDS) {
				sentences.add(words.get(key));
			}
			final String title = sentences.get(0) + " (|cffffcc00W|r) - [|CFFFFCC00" + sentences.get(1) + " 3|R]";
			final String text = "|cffc3dbff" + sentences.get(2) + "|r|n|n|cffffcc00" + sentences.get(1) + "|r - "
					+ sentences.get(3) + "|N" + sentences.get(0) + " 50%.";
			for (final int[] screen : SCREENS) {
				for (final int size : new int[] { 80, 150 }) {
					try (HudStage hud = new HudStage(screen[0], screen[1], size, HudStage.Data.WIDE, false, 3)) {
						hud.stage.useLettersOfManyWidths();
						final MeleeUI ui = hud.stage.ui;
						final List<UIFrame> buttons = new ArrayList<>();
						for (final CommandCardIcon[] row : ui.commandCard) {
							for (final CommandCardIcon icon : row) {
								buttons.add(icon);
							}
						}
						for (final CommandCardIcon[] row : ui.inventoryIcons) {
							for (final CommandCardIcon icon : row) {
								buttons.add(icon);
							}
						}
						buttons.removeIf(button -> button == null);
						assertTrue(buttons.size() > 11, "only " + buttons.size());
						for (final UIFrame button : buttons) {
							final Rectangle place = ((AbstractRenderableFrame) button).getRenderBounds();
							ui.tooltips.setPointer(place.x + (place.width / 2));
							for (final boolean enhanced : new boolean[] { true, false }) {
								final String shown = enhanced ? text
										: hud.stage.root.getTemplates().getDecoratedString("REQUIRESTOOLTIP")
												+ sentences.get(1) + "|n|r";
								final Rectangle box = hud.toolTip(enhanced, title, shown, button);
								final Rectangle over = hud.toDesign(place);
								final String at = language + " " + screen[0] + "x" + screen[1] + " " + size + " % "
										+ (enhanced ? "box " : "name ");
								looked++;
								if (HudPartsTest.outside(hud.screen(), box) > SLACK) {
									faults.add(at + "leaves the screen");
								}
								if ((Math.min(box.x + box.width, over.x + over.width) - Math.max(box.x, over.x) > SLACK)
										&& (Math.min(box.y + box.height, over.y + over.height)
												- Math.max(box.y, over.y) > SLACK)) {
									faults.add(at + "lies over its button");
								}
								final StringFrame name = (StringFrame) TestObjects.get(ui.tooltips, "tooltipText");
								final StringFrame body = (StringFrame) TestObjects.get(ui.tooltips, "tooltipUberTipText");
								if (!plain(title).equals(drawn(name))) {
									faults.add(at + "title " + drawn(name));
								}
								if (!plain(enhanced ? text : shown.substring(0, shown.length() - 4)).equals(drawn(body))) {
									faults.add(at + "text " + drawn(body));
								}
								for (final StringFrame part : new StringFrame[] { name, body }) {
									final Rectangle letters = hud.toDesign(((AbstractRenderableFrame) TestObjects.get(part,
											"internalFramesContainer")).getRenderBounds());
									if (HudPartsTest.outside(box, letters) > SLACK) {
										faults.add(at + part.getName() + " leaves the box");
									}
								}
							}
						}
					}
				}
			}
		}
		assertTrue(looked > 1000, "only " + looked);
		HudPartsTest.none(faults);
	}

	/** Prices, grey lines and texts of any length, on any screen, with a hole or round corners, at any size. */
	@Test
	void aTipOfAnyLengthKeepsItsPartsApartAndOnTheScreen() throws IOException {
		final Random random = new Random(87);
		final String[] codes = LauncherLanguage.codes();
		final Set<String> faults = new TreeSet<>();
		for (int i = 0; i < 400; i++) {
			final int h = 720 + (20 * random.nextInt(50));
			final int w = Math.round(h * (random.nextInt(5) == 0 ? 0.9f + (random.nextFloat() * 0.4f)
					: 1.3f + (random.nextFloat() * (random.nextInt(4) == 0 ? 2.25f : 1.05f))));
			final int percent = 80 + random.nextInt(71);
			final int hole = random.nextInt(3) == 0 ? 0 : h / 12;
			final int left = random.nextBoolean() ? 0 : w - hole;
			final int down = random.nextInt(h - hole);
			ScreenEdges.show(ScreenEdges.of(w, h, random.nextInt(h / 11), left, down, left + hole, down + hole));
			final LauncherText.Source words = OwnWords.of(codes[random.nextInt(codes.length)]);
			try (HudStage hud = new HudStage(w, h, percent,
					HudStage.Data.values()[random.nextInt(HudStage.Data.values().length)], random.nextInt(3) == 0, 3)) {
				hud.stage.useLettersOfManyWidths();
				final MeleeUITooltips tips = hud.stage.ui.tooltips;
				for (int k = 0; k < 6; k++) {
					final boolean enhanced = random.nextInt(3) != 0;
					final int[] costs = new int[4];
					for (int c = 0; c < 4; c++) {
						costs[c] = random.nextInt(3) == 0 ? 0 : random.nextInt((int) Math.pow(10, 1 + random.nextInt(c < 2 ? 7 : 4)));
					}
					final String title = sentences(random, words, 1 + random.nextInt(2));
					final String info = random.nextBoolean() ? null : sentences(random, words, 1 + random.nextInt(3));
					final String text = sentences(random, words, random.nextInt(k == 0 ? 40 : 8));
					final UIFrame over = hud.stage.ui.commandCard[random.nextInt(3)][random.nextInt(4)];
					tips.setPointer(((AbstractRenderableFrame) over).getRenderBounds().x);
					GameOptions.get().setEnhancedTooltips(enhanced);
					TestObjects.call(tips, "showTooltip",
							new Class<?>[] { String.class, String.class, String.class, int.class, int.class, int.class,
									int.class, UIFrame.class },
							title, info, enhanced ? text : decorated(hud) + text + "|n|r", costs[0], costs[1], costs[2],
							costs[3], over);
					final Rectangle box = hud.toDesign(((AbstractRenderableFrame) hud.stage.ui.tooltipFrame).getRenderBounds());
					final String at = " of " + title.length() + "/" + (info == null ? 0 : info.length()) + "/" + text.length()
							+ " letters, costs " + Arrays.toString(costs) + " at " + w + "x" + h + " " + percent + " % "
							+ (enhanced ? "box" : "name");
					if (HudPartsTest.outside(hud.screen(), box) > SLACK) {
						faults.add("leaves the screen: tip" + at);
					}
					final List<HudStage.Part> parts = new ArrayList<>();
					for (final String part : new String[] { "tooltipText", "tooltipInfoText", "tooltipUberTipText" }) {
						final StringFrame frame = (StringFrame) TestObjects.get(tips, part);
						if (frame.isVisible() && !drawn(frame).isEmpty()) {
							parts.add(new HudStage.Part(part, hud.toDesign(((AbstractRenderableFrame) TestObjects.get(frame,
									"internalFramesContainer")).getRenderBounds()), false, false));
						}
					}
					final UIFrame[] prices = (UIFrame[]) TestObjects.get(tips, "tooltipResourceFrames");
					final StringFrame[] numbers = (StringFrame[]) TestObjects.get(tips, "tooltipResourceTextFrames");
					for (int c = 0; c < prices.length; c++) {
						if (prices[c].isVisible()) {
							parts.add(new HudStage.Part("price " + c,
									hud.toDesign(((AbstractRenderableFrame) numbers[c]).getRenderBounds()), false, false));
						}
					}
					for (int a = 0; a < parts.size(); a++) {
						if (HudPartsTest.outside(box, parts.get(a).at) > SLACK) {
							faults.add(parts.get(a).name + " leaves the box by " + HudPartsTest.outside(box, parts.get(a).at) + at);
						}
						for (int b = 0; b < a; b++) {
							if (hud.overlap(parts.get(a), parts.get(b)) > SLACK) {
								faults.add(parts.get(a).name + " over " + parts.get(b).name + at);
							}
						}
					}
				}
			}
			finally {
				ScreenEdges.show(ScreenEdges.NONE);
			}
		}
		HudPartsTest.none(faults);
	}

	private static String decorated(final HudStage hud) {
		return hud.stage.root.getTemplates().getDecoratedString("REQUIRESTOOLTIP") + "|n";
	}

	private static String sentences(final Random random, final LauncherText.Source words, final int count) {
		final StringBuilder text = new StringBuilder();
		for (int i = 0; i < count; i++) {
			text.append(i == 0 ? "" : random.nextInt(3) == 0 ? "|n" : " ").append("|cffffcc00")
					.append(words.get(WORDS[random.nextInt(WORDS.length)])).append("|r");
		}
		return text.toString();
	}
}
