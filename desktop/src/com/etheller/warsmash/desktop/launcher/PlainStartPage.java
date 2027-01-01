package com.etheller.warsmash.desktop.launcher;

import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.io.IOException;
import java.time.ZoneId;

import javax.swing.JOptionPane;

import com.badlogic.gdx.Preferences;
import com.etheller.warsmash.launcher.LauncherLanguage;
import com.etheller.warsmash.launcher.LauncherLog;
import com.etheller.warsmash.launcher.LauncherStarts;
import com.etheller.warsmash.launcher.LauncherStrings;
import com.etheller.warsmash.launcher.ProblemReport;

/**
 * What shows instead of a launcher that crashed at its last starts. A window of the system, before the game's own one
 * is opened: neither the graphics card nor the game data nor the profiles, any of which may be the cause, are touched.
 */
public final class PlainStartPage {
	private static final int REPORT = 0;
	private static final int START = 1;
	private static final int RESET = 2;

	private final Preferences preferences;
	private final String title;
	private final LauncherStrings strings;

	/** @param preferences the launcher's own ({@link LauncherScreen#PREFERENCES}) */
	public PlainStartPage(final Preferences preferences, final String title) {
		this.preferences = preferences;
		this.title = title;
		LauncherLanguage.use(preferences.getString(LauncherLanguage.KEY, LauncherLanguage.ENGLISH));
		this.strings = LauncherScreen.readTexts();
	}

	/** Waits for the player; false when the page was closed. */
	public boolean show() {
		while (true) {
			switch (ask(s("plain_start_title"), START, s("options_report"), s("plain_start_usual"),
					s("plain_start_reset"))) {
			case REPORT:
				report();
				break;
			case START:
				return true;
			case RESET:
				resetLook(this.preferences);
				return true;
			default:
				return false;
			}
		}
	}

	static void resetLook(final Preferences preferences) {
		for (final String key : LauncherStarts.lookKeys()) {
			preferences.remove(key);
		}
		preferences.remove(LauncherScreen.KEY_UI_SCALE);
		preferences.flush();
	}

	private void report() {
		final ProblemReport.Result made;
		try {
			made = ProblemReport.write(LauncherScreen.reportRequest(), LauncherScreen.reportFolder(),
					ZoneId.systemDefault());
		}
		catch (final IOException e) {
			LauncherLog.w("The problem report could not be written", e);
			ask(s("options_report_failed"), 0, s("options_report_ok"));
			return;
		}
		final String line = s("options_report_done").replace("%1$s", ProblemReport.shownPath(made.file)).replace("%2$s",
				LauncherStrings.size(made.size));
		final int choice = ask(line, 0, s("options_report_ok"), s("options_report_copy"), s("options_report_show"));
		if (choice == 1) {
			Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(made.issueText), null);
		}
		else if (choice == 2) {
			LauncherScreen.revealReport(made.file);
		}
	}

	private int ask(final String message, final int first, final String... answers) {
		return JOptionPane.showOptionDialog(null, message, this.title, JOptionPane.DEFAULT_OPTION,
				JOptionPane.PLAIN_MESSAGE, null, answers, answers[first]);
	}

	private String s(final String name) {
		return this.strings.get(name);
	}
}
