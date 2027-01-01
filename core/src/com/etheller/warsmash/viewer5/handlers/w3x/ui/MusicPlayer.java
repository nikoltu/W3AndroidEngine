package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import com.badlogic.gdx.audio.Music;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedMusicPlace;

public interface MusicPlayer {
	public void update();

	/** Moves the music itself, also while thematic music plays over it. */
	public void setMusicPosition(int positionMSecs);

	/** Moves the thematic music, and nothing when none plays. */
	default void setThematicMusicPosition(final int positionMSecs) {
	}

	public void stopMusic();

	public Music setDefaultMusic(String musicField, boolean random, int index);

	public Music playDefaultMusic();

	public Music playMusicEx(String musicField, boolean random, int index, int fromMSecs, int fadeInMSecs);

	public void resumeMusic();

	/** Whether the music was stopped and not started or resumed since. */
	default boolean isStopped() {
		return false;
	}

	/** Plays the track once, not remembered by the game; the default music follows it. */
	default void playMusicOnce(final String musicField) {
	}

	/** A track played once over the music, which goes on when it ends or is ended. */
	default void playThematicMusic(final String musicField, final int fromMSecs) {
	}

	default void endThematicMusic() {
	}

	/** Null without a track, or while one plays that the game does not remember. */
	default SavedMusicPlace getPlace() {
		return null;
	}

	default void goOnFrom(final SavedMusicPlace place) {
	}

	public void setVolume(int volume);

	/** The loudness of thematic music, 0 to 127, or -1 for that of the other music, as before the first call. */
	default void setThematicVolume(final int volume) {
	}

	default int getThematicVolume() {
		return -1;
	}

	public void optionsChanged();

	/** Holds the music still while the window has no focus, for a map that asked for it. */
	default void setPausedByFocus(final boolean paused) {
	}

	MusicPlayer DO_NOTHING = new MusicPlayer() {
		@Override
		public void update() {
		}

		@Override
		public void stopMusic() {
		}

		@Override
		public void setMusicPosition(int positionMSecs) {
		}

		@Override
		public Music setDefaultMusic(String musicField, boolean random, int index) {
			return null;
		}

		@Override
		public Music playDefaultMusic() {
			return null;
		}

		@Override
		public Music playMusicEx(String musicField, boolean random, int index, int fromMSecs, int fadeInMSecs) {
			return null;
		}

		@Override
		public void resumeMusic() {
		}

		@Override
		public void setVolume(int volume) {
		}

		@Override
		public void optionsChanged() {
		}
	};
}
