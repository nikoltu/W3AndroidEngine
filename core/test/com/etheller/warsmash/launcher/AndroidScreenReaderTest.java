package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

/**
 * What a screen reader is told of the Android launcher's own controls. The views run on a device only, so the pages' own
 * code is read.
 */
class AndroidScreenReaderTest {
	private static final File PAGES = new File("../android/src/com/etheller/warsmash/android");

	private static String page(final String name) throws IOException {
		return new String(Files.readAllBytes(new File(PAGES, name + ".java").toPath()), StandardCharsets.UTF_8)
				.replace("\r\n", "\n");
	}

	private static List<String> pages() {
		final List<String> names = new ArrayList<>();
		for (final String file : PAGES.list((dir, name) -> name.endsWith(".java"))) {
			names.add(file.replace(".java", ""));
		}
		return names;
	}

	/** A method from its head to the brace that closes it. */
	private static String method(final String page, final String head) throws IOException {
		final String source = page(page);
		final int at = source.indexOf(head);
		assertTrue(at >= 0, page + " has no " + head);
		return source.substring(at, source.indexOf("\n\t}\n", at));
	}

	/** The box drawn beside the words says nothing by itself: whoever draws one tells whether it is on. */
	@Test
	void aSwitchTellsWhetherItIsOn() throws IOException {
		assertTrue(method("LauncherViews", "\tView checkLine(").contains("Spoken.check(row, () -> on[0]"));
		assertTrue(method("OptionRow", "\tOptionRow check(").contains("Spoken.check(cell, () -> on[0], open)"));
		assertTrue(method("OptionRow", "\tOptionRow radio(final String[] choices, final boolean[] enabled")
				.contains("Spoken.radio(item, () -> current[0] == choice, active)"));
		assertTrue(method("LauncherDialogs", "\tprivate void showPalette(").contains("Spoken.radio(swatch"));
	}

	/** Without a finger on the knob it is moved by these two actions, and its name and value are one sentence. */
	@Test
	void aSliderTellsItsValueAndMovesInSteps() throws IOException {
		final String kit = page("LauncherKit");
		final String slider = kit.substring(kit.indexOf("static final class Slider extends View"));
		assertTrue(slider.contains("ACTION_SCROLL_FORWARD)") && slider.contains("ACTION_SCROLL_BACKWARD)"));
		assertTrue(slider.contains("SliderSteps.next(this.value, this.places, up)"));
		assertTrue(slider.contains("info.setContentDescription(this.caption == null ? spokenValue()"));
		final String row = page("OptionRow");
		assertTrue(row.contains("slider.setSpoken(lead >= 0 ? this.cells.get(lead).getContentDescription() : caption, shown);"));
		assertTrue(row.contains("slider.setPlaces(places);"));
		final String layout = method("OptionRow", "\tprivate void layoutSliders(");
		assertTrue(layout.contains("Spoken.silent(text);"), "the slider's name is read twice");
	}

	/** An empty view that only takes the taps for what is drawn under it is "unlabelled" unless the code names it. */
	@Test
	void everyEmptyViewThatIsTappedHasAName() throws IOException {
		final Pattern made = Pattern.compile("final View (\\w+) = new View\\(");
		final List<String> nameless = new ArrayList<>();
		int found = 0;
		for (final String page : pages()) {
			for (final String method : page(page).split("\n\t}\n")) {
				final Matcher view = made.matcher(method);
				while (view.find()) {
					final String name = view.group(1);
					final int next = method.indexOf("final View " + name + " =", view.end());
					final String after = method.substring(view.end(), next < 0 ? method.length() : next);
					if (!after.contains("onTap(" + name + ",")) {
						continue;
					}
					found++;
					if (!after.contains(name + ".setContentDescription(")
							&& !Pattern.compile("Spoken\\.over\\(\\w+, \\w+, " + name + ",").matcher(after).find()) {
						nameless.add(page + "." + name);
					}
				}
			}
		}
		assertTrue(found > 8, "only " + found + " found");
		assertEquals(new ArrayList<String>(), nameless);
	}

	/** The numbers of the teams and the names of the colours do not say what they are for. */
	@Test
	void theMenusOfALobbySayWhatTheyChoose() throws IOException {
		for (final String page : new String[] { "CustomGamePage", "LobbyPage" }) {
			final String slot = method(page, "\tprivate View slotRow(");
			for (final String key : new String[] { "RACE", "TEAM", "COLOR" }) {
				assertTrue(slot.contains("captioned(glue(\"" + key + "\"), dropdown("), page + " " + key);
			}
		}
		assertTrue(method("OptionRow", "\tprivate void layoutForms(").contains("Spoken.menu(line.menu, line.caption);"));
	}

	/** A row that says its name has no piece that says it again. */
	@Test
	void theNameOfAGroupOfOptionsIsReadOnce() throws IOException {
		final String row = method("OptionRow", "\tOptionRow(final OptionsPage page");
		assertTrue(row.contains("Spoken.silent(name);") && row.contains("Spoken.silent(mark);"));
		assertTrue(method("LanPage", "\tstatic View colorSquare(").contains("Spoken.silent(initial);"));
	}

	/** With the page under it still told, the next word after a dialog's last button is somewhere on the covered page. */
	@Test
	void anOpenDialogIsAllThatIsRead() throws IOException {
		for (final String head : new String[] { "\tvoid showChoices(", "\tFrameLayout dialogBox(", "\tprivate void closeMenu(",
				"\tvoid closeDialog(" }) {
			assertTrue(method("LauncherDialogs", head).contains("speakTop();"), head);
		}
		final String setPage = method("LauncherActivity", "\tprivate void setPage(");
		assertTrue(setPage.indexOf("this.dialogs.speakTop();") > setPage.indexOf("this.root.addView(view, at"));
		assertTrue(setPage.indexOf("Spoken.silent(previous);") > setPage.indexOf("this.dialogs.speakTop();"));
	}

	/** A tip and a notice go by themselves: they are said when they come. */
	@Test
	void whatShowsForAMomentIsSaid() throws IOException {
		assertTrue(method("LauncherViews", "\tvoid showHint(").contains("tip.announceForAccessibility(note);"));
		assertTrue(method("LauncherViews", "\tprivate boolean showHintInList(").contains("tip.announceForAccessibility(note);"));
		assertTrue(page("ProfileToasts").contains("view.announceForAccessibility(spoken);"));
	}

	@Test
	void theChosenRowOfAListTellsThatItIs() throws IOException {
		assertTrue(method("LauncherViews", "\tvoid markRow(").contains("Spoken.choice(row, () -> chosen)"));
		assertTrue(page("ProfileIconsPage").contains("Spoken.choice(hit"));
		assertTrue(page("ProfilePage").contains("Spoken.choice(item"));
		assertTrue(method("HotkeyEditorPage", "\tprivate View commandCell(").contains("Spoken.choice(cell, () -> chosen)"));
	}
}
