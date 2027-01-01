package com.etheller.warsmash.android;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;

/** Android's own screens the launcher sends the player to; a device can lack each, or have it turned off. */
final class SystemScreens {
	private static final String TAG = "Warsmash";

	private SystemScreens() {
	}

	/** @return whether the picker opened */
	static boolean pick(final Activity activity, final Intent picker, final int request) {
		try {
			activity.startActivityForResult(picker, request);
			return true;
		}
		catch (final RuntimeException e) {
			// ActivityNotFoundException, or SecurityException from the pickers of some makers.
			Log.w(TAG, "No picker for " + picker, e);
			return false;
		}
	}

	/** The switch of "All files access" (Android 11 and newer), else the list of apps that have it, else the app's page. */
	static void allFilesAccess(final Activity activity) {
		final Uri app = Uri.parse("package:" + activity.getPackageName());
		if ((Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
				&& (open(activity, new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, app))
						|| open(activity, new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)))) {
			return;
		}
		appPage(activity);
	}

	/** The app's own page in Android's settings. */
	static void appPage(final Activity activity) {
		open(activity, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
				Uri.parse("package:" + activity.getPackageName())));
	}

	private static boolean open(final Activity activity, final Intent intent) {
		try {
			activity.startActivity(intent);
			return true;
		}
		catch (final RuntimeException e) {
			Log.w(TAG, "No screen for " + intent, e);
			return false;
		}
	}
}
