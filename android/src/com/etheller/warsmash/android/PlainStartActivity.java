package com.etheller.warsmash.android;

import java.io.File;
import java.io.IOException;
import java.time.ZoneId;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.etheller.warsmash.launcher.LauncherKeys;
import com.etheller.warsmash.launcher.LauncherStarts;
import com.etheller.warsmash.launcher.LauncherStrings;
import com.etheller.warsmash.launcher.ProblemReport;

/**
 * What shows instead of a launcher that crashed at its last starts: the system's own widgets, and nothing of the game
 * data, the profiles or the launcher's art is read.
 */
public class PlainStartActivity extends Activity {
	private static final String TAG = "Warsmash";
	private final LanguageResources languageResources = new LanguageResources();
	private Button report;

	/** Opens the plain page in place of an activity of the launcher when it is due; the caller then stops starting. */
	static boolean showIfDue(final Activity activity) {
		if (!WarsmashApplication.launcherStarts(activity).isPlainPageDue()) {
			return false;
		}
		activity.startActivity(new Intent(activity, PlainStartActivity.class));
		activity.finish();
		return true;
	}

	/** The texts are in the launcher's language, as the launcher's are. */
	@Override
	public Resources getResources() {
		final Resources plain = super.getResources();
		return getBaseContext() == null ? plain : this.languageResources.get(this, plain);
	}

	@Override
	protected void onCreate(final Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		final int gap = Math.round(24 * getResources().getDisplayMetrics().density);
		final LinearLayout page = new LinearLayout(this);
		page.setOrientation(LinearLayout.VERTICAL);
		page.setGravity(Gravity.CENTER);
		page.setPadding(gap, gap, gap, gap);
		final TextView title = new TextView(this);
		title.setText(getString(R.string.plain_start_title));
		title.setTextSize(20);
		title.setGravity(Gravity.CENTER);
		title.setPadding(0, 0, 0, gap);
		page.addView(title);
		this.report = button(page, R.string.options_report, this::makeReport);
		button(page, R.string.plain_start_usual, this::startLauncher);
		button(page, R.string.plain_start_reset, () -> {
			final SharedPreferences.Editor editor = getSharedPreferences(LauncherKeys.PREFERENCES, MODE_PRIVATE).edit();
			for (final String key : LauncherStarts.lookKeys()) {
				editor.remove(key);
			}
			// Not apply: the launcher may crash again before that is written.
			editor.commit();
			startLauncher();
		});
		final ScrollView scroll = new ScrollView(this);
		scroll.setFillViewport(true);
		scroll.addView(page);
		setContentView(scroll);
	}

	private Button button(final LinearLayout page, final int text, final Runnable action) {
		final Button button = new Button(this);
		button.setText(getString(text));
		button.setAllCaps(false);
		button.setOnClickListener(view -> action.run());
		page.addView(button, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
				LinearLayout.LayoutParams.WRAP_CONTENT));
		return button;
	}

	private void startLauncher() {
		WarsmashApplication.launcherStarts(this).plainPageAnswered();
		startActivity(new Intent(this, DataFolderActivity.class));
		finish();
	}

	private void makeReport() {
		this.report.setEnabled(false);
		new Thread(() -> {
			ProblemReport.Result made = null;
			String copy = null;
			try {
				final File folder = CrashLogs.privateFolder(this);
				folder.mkdirs();
				made = ProblemReport.write(CrashLogs.reportRequest(this), folder, ZoneId.systemDefault());
				copy = CrashLogs.publish(this, made.file);
			}
			catch (final IOException | RuntimeException e) {
				Log.e(TAG, "The report could not be made or copied for the player", e);
			}
			final ProblemReport.Result result = made;
			final String shown = copy;
			runOnUiThread(() -> {
				if (!isDestroyed()) {
					this.report.setEnabled(true);
					reportMade(result, shown);
				}
			});
		}, "problem-report").start();
	}

	/** @param copy where the player finds the report, or null when it could not be copied there */
	private void reportMade(final ProblemReport.Result result, final String copy) {
		final AlertDialog.Builder dialog = new AlertDialog.Builder(this).setTitle(getString(R.string.options_report))
				.setPositiveButton(getString(R.string.options_report_ok), null);
		if (result == null) {
			dialog.setMessage(getString(R.string.options_report_failed)).show();
			return;
		}
		dialog.setMessage(copy == null
				? getString(R.string.options_report_not_copied, CrashLogs.reportLocation(this))
				: getString(R.string.options_report_done, copy,
						LauncherStrings.size(result.size)));
		dialog.setNeutralButton(getString(R.string.options_report_copy),
				(shown, which) -> ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE))
						.setPrimaryClip(ClipData.newPlainText(getString(R.string.options_report), result.issueText)));
		dialog.setNegativeButton(getString(R.string.options_report_share),
				(shown, which) -> CrashLogs.share(this, result.file, getString(R.string.options_report)));
		dialog.show();
	}
}
