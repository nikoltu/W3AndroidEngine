package com.etheller.warsmash.android;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;

import com.etheller.warsmash.launcher.LauncherLanguage;

/**
 * The app's resources in the launcher's language, made once for each language. The system's language never chooses
 * them: English is read from the plain resources under an English locale too.
 */
final class LanguageResources {
	private Resources resources;
	private String language = "";
	/** The configuration the resources were made from: the display and its density can change while a window stays. */
	private Configuration madeFrom;

	/** @param plain the resources of the context, whose configuration the language's ones copy */
	synchronized Resources get(final Context context, final Resources plain) {
		final String chosen = LauncherLanguage.current();
		if ((this.resources == null) || !chosen.equals(this.language)
				|| !plain.getConfiguration().equals(this.madeFrom)) {
			this.madeFrom = new Configuration(plain.getConfiguration());
			final Configuration configuration = new Configuration(plain.getConfiguration());
			configuration.setLocale(LauncherLanguage.locale(chosen));
			this.resources = context.createConfigurationContext(configuration).getResources();
			this.language = chosen;
		}
		return this.resources;
	}
}
