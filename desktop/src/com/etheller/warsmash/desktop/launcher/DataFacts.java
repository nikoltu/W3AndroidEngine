package com.etheller.warsmash.desktop.launcher;

import java.util.List;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.launcher.DataFolderCheck;
import com.etheller.warsmash.units.DataTable;

/** What the Options tell of the game data and ask its files for; read away from the window. */
final class DataFacts {
	private final DataTable ini;
	private final DataSource data;
	/** The language the game is played in, empty when the data does not say. */
	final String played;
	final List<String> languages;
	/** The program that made the data folder, empty when it does not say. */
	final String packer;
	private final boolean[] graphics = new boolean[GraphicsSet.values().length];

	/** @param data null while no game data is open */
	DataFacts(final DataTable ini, final DataSource data) {
		this.ini = ini;
		this.data = data;
		this.played = DataFolderCheck.playedLanguage(ini);
		this.languages = DataFolderCheck.playableLanguages(ini);
		this.packer = LauncherScreen.dataFolder(ini) == null ? "" : DataFolderCheck.packerTool(LauncherScreen.dataFolder(ini));
		for (final GraphicsSet set : GraphicsSet.values()) {
			this.graphics[set.ordinal()] = (data != null) && set.isAvailable(data);
		}
	}

	boolean of(final DataTable otherIni, final DataSource otherData) {
		return (this.ini == otherIni) && (this.data == otherData);
	}

	boolean has(final GraphicsSet set) {
		return this.graphics[set.ordinal()];
	}
}
