package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.jass.Jass2;
import com.etheller.warsmash.parsers.w3x.War3Map;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;

/**
 * The script of the map a launcher asks for, compiled on a thread of its own while the menu that starts the map is
 * built. The start finds it where the lobby leaves the scripts it compiled for the game (JassParseCache); whatever goes
 * wrong here goes wrong again there, where the player is told.
 */
public final class MapScriptAhead {
	/** Beside the menu that is built, a big map's script may not fit a smaller heap. */
	private static final long LEAST_HEAP = 256L << 20;

	private final String map;
	private final FutureTask<Void> compiling;

	private MapScriptAhead(final DataSource gameData, final String map) {
		this.map = map;
		this.compiling = new FutureTask<>(() -> {
			compile(gameData, map);
			return null;
		});
	}

	/** @return the script on its way, or null where the memory is too small for it */
	public static MapScriptAhead start(final DataSource gameData, final String map) {
		if (Runtime.getRuntime().maxMemory() < LEAST_HEAP) {
			return null;
		}
		final MapScriptAhead ahead = new MapScriptAhead(gameData, map);
		final Thread thread = new Thread(ahead.compiling, "map-script");
		thread.setDaemon(true);
		thread.start();
		return ahead;
	}

	private static void compile(final DataSource gameData, final String mapFilename) throws Exception {
		final War3Map map = War3MapViewer.beginLoadingMap(gameData, mapFilename);
		try {
			if (map.hasJassScript()) {
				Jass2.loadConfig(map, null, null, null, new War3MapConfig(WarsmashConstants.MAX_PLAYERS),
						WarsmashConstants.JASS_FILE_LIST).close();
			}
		}
		finally {
			map.close();
		}
	}

	/** Waits for the script of this map, which the caller would otherwise compile a second time. */
	void await(final String mapFilename) {
		if (!this.map.equals(mapFilename)) {
			return;
		}
		try {
			this.compiling.get();
		}
		catch (final InterruptedException e) {
			Thread.currentThread().interrupt();
		}
		catch (final ExecutionException e) {
			Log.warn("The script of " + mapFilename + " was not compiled ahead: " + e.getCause());
		}
	}
}
