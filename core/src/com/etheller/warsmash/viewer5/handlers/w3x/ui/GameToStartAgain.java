package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.io.File;

import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CMapDifficulty;

/**
 * A game that was loading, or a replay that was watched, when the graphics context was lost, for the menu that is made
 * in the new one. It need not be the game the program was asked for: a map's script changes to another map, and a save
 * is loaded in the game.
 */
public final class GameToStartAgain {
	final String map;
	String computerSlots;
	FileHandle savedGame;
	boolean savedGameByScript;
	/** The replay, or null for a game that is played; and the step it is watched on from. */
	FileHandle replay;
	int replayStep;
	boolean replayForced;
	int campaign = -1;
	boolean reforgedCampaign;
	/** See the menu's: null leaves it to the map's folder. */
	Boolean campaignGame;
	/** The custom campaign's file, or null. */
	File customCampaign;
	CMapDifficulty difficulty = CMapDifficulty.NORMAL;

	GameToStartAgain(final String map) {
		this.map = map;
	}

	public static GameToStartAgain replay(final String map, final FileHandle replay, final int step,
			final boolean forced) {
		final GameToStartAgain again = new GameToStartAgain(map);
		again.replay = replay;
		again.replayStep = step;
		again.replayForced = forced;
		return again;
	}

	public static GameToStartAgain save(final String map, final FileHandle savedGame) {
		final GameToStartAgain again = new GameToStartAgain(map);
		again.savedGame = savedGame;
		return again;
	}

	public String getMap() {
		return this.map;
	}

	/** The save that is put in place of the map's start, or null. */
	public FileHandle getSavedGame() {
		return this.savedGame;
	}

	@Override
	public String toString() {
		return this.map + (this.savedGame != null ? " save=" + this.savedGame : "")
				+ (this.replay != null ? " replay=" + this.replay + " step=" + this.replayStep : "");
	}
}
