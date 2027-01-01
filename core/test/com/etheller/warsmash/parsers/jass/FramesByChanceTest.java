package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.regex.Pattern;
import java.util.regex.Matcher;
import java.util.Set;
import java.util.HashSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import com.etheller.interpreter.ast.function.ConvertedConstant;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.FramePointAssignment;
import com.etheller.warsmash.parsers.fdf.frames.PopupMenuFrame;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleStatusBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.parsers.jass.SavedFramesTest.Game;

/** A script that does anything to frames of every kind, in any order and with odd arguments, in a game and in its save. */
class FramesByChanceTest {
	private static final int GAMES = 1000;
	private static final int OF_THE_GAME = 3;
	private static final List<String> FOR_ONE_PLAYER = Arrays.asList("BlzFrameSetVisible", "BlzFrameSetText",
			"BlzFrameSetAlpha", "BlzFrameSetTextColor", "BlzFrameSetVertexColor", "BlzFrameSetTexture", "BlzFrameSetModel",
			"BlzFrameSetScale", "BlzFrameSetFont", "BlzFrameSetValue", "BlzFrameSetEnable", "BlzFrameSetFocus",
			"BlzFrameSetSize", "BlzFrameSetTooltip");
	private static final Pattern POINT_OF_GONE = Pattern.compile(" ([A-Z]+)[~=]null\\.");
	/** Without LISTBOX, whose picture needs the library of a real screen. */
	private static final String[] TYPES = { "FRAME", "BACKDROP", "TEXT", "BUTTON", "GLUEBUTTON", "GLUETEXTBUTTON",
			"CHECKBOX", "EDITBOX", "SLIDER", "TEXTAREA", "POPUPMENU", "MENU", "SPRITE", "STATUSBAR", "DIALOG", "TIMERTEXT",
			"HIGHLIGHT", "MODEL", "SCROLLBAR", "CHATDISPLAY", "CONTROL", "SIMPLEFRAME", "SIMPLEBUTTON",
			"SIMPLESTATUSBAR", "SIMPLECHECKBOX", "NOSUCHTYPE", "" };
	private static final String[] TEMPLATES = { "OwnWindow", "OwnCheck", "OwnEdit", "OwnSlider", "OwnArea", "OwnLog",
			"OwnPopup", "OwnSweep", "NoSuchTemplate", "" };
	private static final String[] TEXTS = { "", "a", "|cffff0000red|r", "|n|n|n", "|c", "long ", "\u00e4\ud83d\ude00", null };
	private static final double[] REALS = { 0, 0.05, 0.4, -0.3, 1, 2.5, 50, 1e9, -1e9, 1e-9, Double.NaN,
			Double.POSITIVE_INFINITY };
	private static final int[] INTEGERS = { 0, 1, 2, 5, 12, 100, 255, 256, -1, Integer.MAX_VALUE, Integer.MIN_VALUE };

	/** One game and the variables of its script. */
	private static final class Played {
		final Game game;
		final List<UIFrame> frames = new ArrayList<>();

		Played(final Game game) {
			this.game = game;
		}
	}

	private static double real(final Random random) {
		return random.nextInt(3) == 0 ? REALS[random.nextInt(REALS.length)] : random.nextInt(80) / 100.0;
	}

	private static int whole(final Random random) {
		return INTEGERS[random.nextInt(INTEGERS.length)];
	}

	private static UIFrame any(final Played played, final Random random) {
		final int index = random.nextInt(played.frames.size() + 1);
		return index == played.frames.size() ? null : played.frames.get(index);
	}


	private static Object point(final Random random) {
		return SavedFramesTest.point(FramePoint.values()[random.nextInt(FramePoint.values().length)]);
	}

	private static Object text(final Random random) {
		final String text = TEXTS[random.nextInt(TEXTS.length)];
		return text == null ? (Object) new ConvertedNull() : text;
	}

	/** A null where a string is asked for. */
	private static final class ConvertedNull {
	}

	private static String act(final Played played, final Random random) {
		final Game game = played.game;
		final Object[] arguments;
		final String name;
		switch (random.nextInt(39)) {
		case 0:
		case 1:
		case 2:
			name = "BlzCreateFrameByType";
			arguments = new Object[] { TYPES[random.nextInt(TYPES.length)], "Made" + random.nextInt(4), any(played, random),
					random.nextInt(3) == 0 ? TEMPLATES[random.nextInt(TEMPLATES.length)] : "", random.nextInt(3) };
			break;
		case 3:
		case 4:
			name = "BlzCreateFrame";
			arguments = new Object[] { TEMPLATES[random.nextInt(TEMPLATES.length)], any(played, random), whole(random),
					random.nextInt(3) };
			break;
		case 5:
			name = "BlzCreateSimpleFrame";
			arguments = new Object[] { TEMPLATES[random.nextInt(TEMPLATES.length)], any(played, random), random.nextInt(3) };
			break;
		case 6:
			name = "BlzGetFrameByName";
			arguments = new Object[] { random.nextBoolean() ? "Made" + random.nextInt(4) : "OwnTitle", random.nextInt(3) };
			break;
		case 7:
			name = "BlzFrameGetChild";
			arguments = new Object[] { any(played, random), random.nextInt(5) - 1 };
			break;
		case 8:
			name = "BlzFrameGetParent";
			arguments = new Object[] { any(played, random) };
			break;
		case 9:
			name = "BlzDestroyFrame";
			arguments = new Object[] { any(played, random) };
			break;
		case 10:
		case 11:
			name = "BlzFrameSetPoint";
			arguments = new Object[] { any(played, random), point(random), any(played, random), point(random), real(random),
					real(random) };
			break;
		case 12:
			name = "BlzFrameSetAbsPoint";
			arguments = new Object[] { any(played, random), point(random), real(random), real(random) };
			break;
		case 13:
			name = "BlzFrameClearAllPoints";
			arguments = new Object[] { any(played, random) };
			break;
		case 14:
			name = "BlzFrameSetAllPoints";
			arguments = new Object[] { any(played, random), any(played, random) };
			break;
		case 15:
			name = "BlzFrameSetSize";
			arguments = new Object[] { any(played, random), real(random), real(random) };
			break;
		case 16:
		case 17:
			name = "BlzFrameSetParent";
			arguments = new Object[] { any(played, random), any(played, random) };
			break;
		case 18:
			name = "BlzFrameSetLevel";
			arguments = new Object[] { any(played, random), whole(random) };
			break;
		case 19:
			name = "BlzFrameSetText";
			arguments = new Object[] { any(played, random), text(random) };
			break;
		case 20:
			name = "BlzFrameAddText";
			arguments = new Object[] { any(played, random), text(random) };
			break;
		case 21:
			name = "BlzFrameSetTextSizeLimit";
			arguments = new Object[] { any(played, random), whole(random) };
			break;
		case 22:
			name = random.nextBoolean() ? "BlzFrameSetTextColor" : "BlzFrameSetVertexColor";
			arguments = new Object[] { any(played, random), whole(random) };
			break;
		case 23:
			name = "BlzFrameSetTexture";
			arguments = new Object[] { any(played, random), text(random), whole(random), random.nextBoolean() };
			break;
		case 24:
			name = "BlzFrameSetModel";
			arguments = new Object[] { any(played, random), text(random), whole(random) };
			break;
		case 25:
			name = "BlzFrameSetVisible";
			arguments = new Object[] { any(played, random), random.nextBoolean() };
			break;
		case 26:
			name = "BlzFrameSetEnable";
			arguments = new Object[] { any(played, random), random.nextBoolean() };
			break;
		case 27:
			name = "BlzFrameSetAlpha";
			arguments = new Object[] { any(played, random), whole(random) };
			break;
		case 28:
			name = random.nextBoolean() ? "BlzFrameSetValue" : "BlzFrameSetStepSize";
			arguments = new Object[] { any(played, random), real(random) };
			break;
		case 29:
			name = "BlzFrameSetMinMaxValue";
			arguments = new Object[] { any(played, random), real(random), real(random) };
			break;
		case 30:
			name = "BlzFrameSetScale";
			arguments = new Object[] { any(played, random), real(random) };
			break;
		case 31:
			name = "BlzFrameSetFont";
			arguments = new Object[] { any(played, random), text(random), real(random), whole(random) };
			break;
		case 32:
			name = "BlzFrameSetTooltip";
			arguments = new Object[] { any(played, random), any(played, random) };
			break;
		case 33:
			name = "BlzHideOriginFrames";
			arguments = new Object[] { random.nextBoolean() };
			break;
		case 34:
			name = "BlzFrameSetSpriteAnimate";
			arguments = new Object[] { any(played, random), whole(random), whole(random) };
			break;
		case 35:
			name = "BlzFrameClick";
			// An open list is closed in a loaded game
			final Object clicked = any(played, random);
			arguments = new Object[] { clicked instanceof PopupMenuFrame ? null : clicked };
			break;
		case 36:
			name = "BlzFrameSetTextAlignment";
			final int vertical = random.nextInt(4) - 1;
			arguments = new Object[] { any(played, random),
					new ConvertedConstant("textaligntype", vertical), new ConvertedConstant("textaligntype",
							vertical < 0 ? 9 : 3 + random.nextInt(3)) };
			break;
		case 37:
			name = random.nextBoolean() ? "BlzFrameGetText" : "BlzFrameGetValue";
			arguments = new Object[] { any(played, random) };
			break;
		default:
			name = "BlzFrameSetFocus";
			arguments = new Object[] { any(played, random), random.nextBoolean() };
			break;
		}
		for (int i = 0; i < arguments.length; i++) {
			if (arguments[i] instanceof ConvertedNull) {
				arguments[i] = null;
			}
		}
		if (isLeftOut(played, name, arguments)) {
			return "nothing";
		}
		final JassValue result = game.call(name, arguments);
		if ((name.startsWith("BlzCreate") || name.startsWith("BlzGetFrame") || name.startsWith("BlzFrameGet"))
				&& (result instanceof HandleJassValue)) {
			final UIFrame made = (UIFrame) ((HandleJassValue) result).getJavaValue();
			if ((made != null) && !played.frames.contains(made)) {
				played.frames.add(made);
			}
		}
		return name + Arrays.asList(arguments).stream().map(argument -> argument instanceof UIFrame
				? "#" + played.frames.indexOf(argument) + ((UIFrame) argument).getName() : String.valueOf(argument))
				.collect(java.util.stream.Collectors.toList());
	}

	/**
	 * The interface itself is as large as the screen and nothing places it again; the picture of a texture needs a
	 * screen.
	 */
	private static boolean isLeftOut(final Played played, final String name, final Object[] arguments) {
		final UIFrame frame = (UIFrame) (arguments[0] instanceof UIFrame ? arguments[0] : null);
		switch (name) {
		case "BlzFrameGetChild":
		case "BlzFrameGetParent":
			return (frame != null) && played.game.state.getFrameSaver().isGone(frame);
		case "BlzFrameSetParent":
			if (moved(played, frame)) {
				return true;
			}
		case "BlzFrameSetPoint":
		case "BlzFrameSetAllPoints":
		case "BlzFrameSetAbsPoint":
		case "BlzFrameClearAllPoints":
		case "BlzFrameSetSize":
			return frame == played.game.ui;
		case "BlzFrameSetTooltip":
			return (arguments[1] != null) && (played.frames.indexOf(arguments[1]) < OF_THE_GAME);
		case "BlzFrameSetText":
		case "BlzFrameAddText":
		case "BlzFrameSetFont":
			// it goes to the first text in the frame, which may be another frame's later
			return played.frames.indexOf(frame) < OF_THE_GAME;
		case "BlzFrameSetTexture":
			return (frame instanceof TextureFrame) || (frame instanceof SimpleStatusBarFrame);
		default:
			return false;
		}
	}

	/** What is under what is told by the order; the closed list of a popup menu stands elsewhere in it after a load. */
	private static boolean moved(final Played played, final UIFrame frame) {
		return (played.frames.indexOf(frame) == (OF_THE_GAME - 1))
				|| played.frames.stream().anyMatch(any -> (any instanceof PopupMenuFrame)
						&& !played.game.state.getFrameSaver().isGone(any));
	}

	/** One placed by a frame that is gone stays there, which a save keeps as a place on the screen. */
	private static String withoutPointsOfGone(final String line, final String was) {
		String left = line;
		final Matcher gone = POINT_OF_GONE.matcher(was);
		while (gone.find()) {
			left = left.replaceAll(" " + gone.group(1) + "[~=]\\S+", "");
		}
		return left;
	}

	private static Game newGame() {
		final Game game = new Game();
		game.call("BlzLoadTOCFile", "war3mapImported\\Own.toc");
		return game;
	}

	/** @return what differs between a game with these calls and its save, null when nothing does */
	private static String difference(final List<Long> calls, final List<Long> further) {
		final List<String> log = new ArrayList<>();
		try {
			final Played first = new Played(newGame());
			first.frames.add(first.game.frame("BlzGetOriginFrame", SavedFramesTest.origin(0), 0));
			first.frames.add(first.game.frame("BlzGetOriginFrame", SavedFramesTest.origin(1), 3));
			first.frames.add(first.game.frame("BlzGetFrameByName", "Console", 0));
			for (final long call : calls) {
				log.add("before this");
				log.set(log.size() - 1, act(first, new Random(call)));
			}
			final Played second = new Played(first.game.loaded());
			for (final UIFrame frame : first.frames) {
				if (first.game.state.getFrameSaver().isGone(frame)) {
					// what a loaded script's variable holds then
					final UIFrame gone = new SimpleFrame("gone", null);
					second.game.state.getFrameSaver().addGone(gone);
					second.frames.add(gone);
				}
				else {
					second.frames.add(second.game.same(first.game, frame));
				}
			}
			String difference = difference(first.game, second.game);
			for (int i = 0; (i < further.size()) && (difference == null); i++) {
				log.add("loaded " + act(first, new Random(further.get(i))));
				act(second, new Random(further.get(i)));
				difference = difference(first.game, second.game);
			}
			return difference == null ? null : String.join("\n", log) + "\n" + difference;
		}
		catch (final IOException | RuntimeException | StackOverflowError exc) {
			return String.join("\n", log) + "\n" + exc + " " + Arrays.asList(exc.getStackTrace()).subList(0,
					Math.min(6, exc.getStackTrace().length));
		}
	}

	private static String difference(final Game first, final Game second) {
		final List<String> was = first.tree();
		final List<String> is = second.tree();
		for (int i = 0; i < Math.max(was.size(), is.size()); i++) {
			final String line = i < was.size() ? was.get(i) : "nothing";
			final String other = i < is.size() ? is.get(i) : "nothing";
			if (!withoutPointsOfGone(line, line).equals(withoutPointsOfGone(other, line))) {
				return i + " was " + line + "\n" + i + " is  " + other;
			}
		}
		return null;
	}

	/** The fewest of the calls that still show a difference, which tell what is wrong. */
	private static String shortest(final List<Long> calls, final List<Long> further) {
		final List<Long> left = new ArrayList<>(calls);
		String found = difference(left, further);
		for (boolean shorter = true; shorter;) {
			shorter = false;
			for (int i = left.size() - 1; i >= 0; i--) {
				final List<Long> without = new ArrayList<>(left);
				without.remove(i);
				final String difference = difference(without, further);
				if (difference != null) {
					left.remove(i);
					found = difference;
					shorter = true;
				}
			}
		}
		return found;
	}

	@Test
	@Timeout(value = 300, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
	void aSaveAtAnyMomentIsTheSameGameAndGoesOnTheSame() {
		final Set<String> all = new LinkedHashSet<>();
		for (int seed = 0; seed < GAMES; seed++) {
			final Random random = new Random(seed);
			final List<Long> calls = new ArrayList<>();
			for (int i = random.nextInt(60); i >= 0; i--) {
				calls.add(random.nextLong());
			}
			final List<Long> further = new ArrayList<>();
			for (int i = random.nextInt(10); i >= 0; i--) {
				further.add(random.nextLong());
			}
			if (difference(calls, further) != null) {
				all.add(shortest(calls, further));
			}
		}
		assertEquals("", String.join("\n\n", all));
	}

	/** Everything a script made is destroyed again, in any order and however it was moved about. */
	@Test
	@Timeout(value = 300, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
	void nothingIsLeftOfFramesThatAreDestroyed() {
		int whole = 0;
		final int untouched = newGame().tree().size();
		for (int seed = 0; seed < GAMES; seed++) {
			final Random random = new Random(seed);
			final Played played = new Played(newGame());
			played.frames.add(played.game.frame("BlzGetOriginFrame", SavedFramesTest.origin(0), 0));
			played.frames.add(played.game.frame("BlzGetOriginFrame", SavedFramesTest.origin(1), 3));
			final List<String> log = new ArrayList<>();
			final Set<UIFrame> ofTheGame = new LinkedHashSet<>();
			FrameKeep.collect(played.game.ui, ofTheGame);
			for (int i = random.nextInt(60); i >= 0; i--) {
				log.add(act(played, new Random(random.nextLong())));
			}
			final FrameKeep keep = ((FrameNatives) TestObjects.get(played.game.state.getFrameSaver(), "natives")).keep();
			// a part of a window that was put elsewhere stays when its window goes
			final Set<UIFrame> there = new LinkedHashSet<>();
			FrameKeep.collect(played.game.ui, there);
			there.removeAll(ofTheGame);
			final List<UIFrame> made = new ArrayList<>(there);
			Collections.shuffle(made, random);
			for (final UIFrame frame : made) {
				played.game.call("BlzDestroyFrame", frame);
			}
			if (ofTheGame.stream().anyMatch(keep::isGone)) {
				// the script destroyed a part of the game's interface too, or put it into a frame of its own
				continue;
			}
			whole++;
			final List<String> left = played.game.tree();
			assertEquals(untouched, left.size(), "seed " + seed + "\n" + String.join("\n", log) + "\n" + String.join("\n", left));
			assertEquals(0, keep.scriptFrames.size() + keep.journal.made.size(), "seed " + seed);
			final Set<UIFrame> kept = new HashSet<>(keep.textSizeLimits.keySet());
			kept.addAll(keep.values.keySet());
			kept.addAll(keep.ranges.keySet());
			kept.addAll(keep.disabled);
			kept.addAll(keep.layoutDirty);
			kept.addAll(keep.followers.keySet());
			kept.addAll(keep.tooltips.keySet());
			kept.addAll(keep.tooltips.values());
			kept.addAll(keep.hiddenByScript);
			kept.addAll(keep.journal.settings.keySet());
			kept.addAll(keep.journal.routes.keySet());
			kept.removeIf(frame -> !keep.isGone(frame));
			assertEquals(Collections.emptySet(), kept, "seed " + seed + "\n" + String.join("\n", log));
		}
		assertTrue(whole > (GAMES / 4), whole + " games");
	}

	private static void layOutAgain(final Game game) {
		final FrameNatives natives = (FrameNatives) TestObjects.get(game.state.getFrameSaver(), "natives");
		final Set<UIFrame> there = new LinkedHashSet<>();
		FrameKeep.collect(game.ui, there);
		there.remove(game.ui);
		natives.keep().layoutDirty.addAll(there);
		natives.flushLayout();
	}

	@Test
	void aFramePlacedByItselfGoesTheWayOnce() {
		final Game game = newGame();
		final UIFrame root = game.frame("BlzGetOriginFrame", SavedFramesTest.origin(0), 0);
		final UIFrame frame = game.frame("BlzCreateFrameByType", "FRAME", "Own", root, "", 0);
		game.call("BlzFrameSetSize", frame, 0.1, 0.1);
		game.call("BlzFrameSetAbsPoint", frame, SavedFramesTest.point(FramePoint.CENTER), 0.3, 0.3);
		layOutAgain(game);
		final float[] was = placesOf(Arrays.asList(frame));
		game.call("BlzFrameSetPoint", frame, SavedFramesTest.point(FramePoint.CENTER), frame,
				SavedFramesTest.point(FramePoint.CENTER), 0.1, 0.0);
		layOutAgain(game);
		final float way = frame.getFramePointX(FramePoint.LEFT) - was[0];
		assertEquals(was[1] - was[0], way, 0.1f, "as far as the frame is wide");
		for (int i = 0; i < 10; i++) {
			layOutAgain(game);
		}
		assertEquals(way, frame.getFramePointX(FramePoint.LEFT) - was[0], 0.1f);
		assertEquals(was[2], frame.getFramePointY(FramePoint.BOTTOM), 0.1f);
	}

	private static float[] placesOf(final List<UIFrame> frames) {
		final float[] places = new float[frames.size() * 4];
		for (int i = 0; i < places.length; i += 4) {
			final UIFrame frame = frames.get(i / 4);
			places[i] = frame.getFramePointX(FramePoint.LEFT);
			places[i + 1] = frame.getFramePointX(FramePoint.RIGHT);
			places[i + 2] = frame.getFramePointY(FramePoint.BOTTOM);
			places[i + 3] = frame.getFramePointY(FramePoint.TOP);
		}
		return places;
	}

	/** However frames are placed by one another and by themselves, laying them out again leaves them where they are. */
	@Test
	@Timeout(value = 300, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
	void everyFrameStandsStill() {
		final Object[][] places = { { 0, 0.05 }, { 0.1, 0 }, { -0.05, 0.02 }, { 0, 0 } };
		for (int seed = 0; seed < GAMES; seed++) {
			final Random random = new Random(seed);
			final Game game = newGame();
			final UIFrame root = game.frame("BlzGetOriginFrame", SavedFramesTest.origin(0), 0);
			final List<UIFrame> frames = new ArrayList<>();
			final List<String> log = new ArrayList<>();
			for (int i = 0; i < 5; i++) {
				final UIFrame owner = frames.isEmpty() || random.nextBoolean() ? root : frames.get(random.nextInt(i));
				frames.add(game.frame("BlzCreateFrameByType", "FRAME", "Ring" + i, owner, "", 0));
				log.add(i + " in " + frames.indexOf(owner));
			}
			for (int i = 0; i < 40; i++) {
				final int which = random.nextInt(frames.size());
				final int by = random.nextInt(frames.size() + 1);
				final UIFrame frame = frames.get(which);
				final UIFrame other = by == frames.size() ? root : frames.get(by);
				final Object[] place = places[random.nextInt(places.length)];
				final int what = random.nextInt(10);
				final int mine = random.nextInt(FramePoint.values().length);
				final int others = random.nextInt(FramePoint.values().length);
				log.add(what + ": " + which + " " + FramePoint.values()[mine] + " by " + by + " "
						+ FramePoint.values()[others] + " " + Arrays.toString(place));
				if (what < 5) {
					game.call("BlzFrameSetPoint", frame, SavedFramesTest.point(FramePoint.values()[mine]), other,
							SavedFramesTest.point(FramePoint.values()[others]), place[0], place[1]);
				}
				else if (what == 5) {
					game.call("BlzFrameSetAllPoints", frame, other);
				}
				else if (what == 6) {
					game.call("BlzFrameClearAllPoints", frame);
				}
				else if (what == 7) {
					game.call("BlzFrameSetParent", frame, other);
				}
				else if (what == 8) {
					game.call("BlzFrameSetSize", frame, place[0], place[1]);
				}
				else {
					game.call("BlzFrameSetAbsPoint", frame, SavedFramesTest.point(FramePoint.values()[mine]), 0.3, 0.2);
				}
				if (random.nextBoolean()) {
					continue;
				}
				layOutAgain(game);
				final float[] was = placesOf(frames);
				layOutAgain(game);
				layOutAgain(game);
				assertArrayEquals(was, placesOf(frames), 0.1f, "seed " + seed + "\n" + String.join("\n", log));
			}
		}
	}

	/** Only some players are shown a frame, its text, its colour: every machine knows each frame by the same number. */
	@Test
	@Timeout(value = 300, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
	void playersWhoSeeDifferentThingsHaveTheSameFrames() {
		for (int seed = 0; seed < GAMES; seed++) {
			final Random random = new Random(seed);
			final Played first = new Played(newGame());
			final Played second = new Played(newGame());
			for (final Played played : Arrays.asList(first, second)) {
				played.frames.add(played.game.frame("BlzGetOriginFrame", SavedFramesTest.origin(0), 0));
				played.frames.add(played.game.frame("BlzGetOriginFrame", SavedFramesTest.origin(1), 3));
				played.frames.add(played.game.frame("BlzGetFrameByName", "Console", 0));
			}
			final List<String> log = new ArrayList<>();
			for (int i = random.nextInt(60); i >= 0; i--) {
				final long call = random.nextLong();
				log.add(act(first, new Random(call)));
				if (!FOR_ONE_PLAYER.contains(log.get(log.size() - 1).replaceAll("\\[.*", "")) || random.nextBoolean()) {
					act(second, new Random(call));
				}
			}
			assertEquals(first.frames.size(), second.frames.size(), "seed " + seed + "\n" + String.join("\n", log));
			for (int i = 0; i < first.frames.size(); i++) {
				assertEquals(first.game.state.getFrameSaver().idOf(first.frames.get(i)),
						second.game.state.getFrameSaver().idOf(second.frames.get(i)),
						i + " seed " + seed + "\n" + String.join("\n", log));
			}
		}
	}
}
