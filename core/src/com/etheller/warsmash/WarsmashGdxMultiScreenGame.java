package com.etheller.warsmash;

import com.badlogic.gdx.Game;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Screen;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.movie.GdxMoviePlayer;
import com.etheller.warsmash.movie.Movies;
import com.etheller.warsmash.util.GraphicsContext;
import com.etheller.warsmash.util.LastDeeds;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.viewer5.CanvasProvider;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadGuard;

public class WarsmashGdxMultiScreenGame extends Game implements CanvasProvider {

	@Override
	public void create() {
		GraphicsContext.contextCreated();
	}

	/**
	 * A map screen left by setScreen disposes itself on the next frame. A game that ends back to the launcher leaves
	 * it for no screen and closes the activity at once, so that frame may never come; dispose() then still has it.
	 */
	private WarsmashGdxMapScreen leftMapScreen;
	/**
	 * The menu of a game that ended back to the launcher, leaving no screen. The map disposes itself, the menu is
	 * disposed with the game; held until then, its textures and sounds kept the finished activity reachable.
	 */
	private WarsmashGdxMenuScreen endedMenuScreen;
	private GdxMoviePlayer moviePlayer;
	private boolean closing;
	private boolean graphicsLost;
	private volatile boolean deviceAsleep;
	private GameWatch watch;
	private SlownessLog slownessLog;

	/**
	 * Whether the app left the screen because the device went to sleep, not because the player went to another app.
	 * A sleeping device comes back to the same picture within seconds, so what is drawn stays in memory.
	 */
	public boolean isDeviceAsleep() {
		return this.deviceAsleep;
	}

	public void setDeviceAsleep(final boolean deviceAsleep) {
		this.deviceAsleep = deviceAsleep;
	}

	/** Whether the game is being disposed, when screens left now will get no further frame to finish in. */
	public boolean isClosing() {
		return this.closing;
	}

	/** Plays the movies in this window, in place of the screen while they play. */
	public void setMoviePlayer(final GdxMoviePlayer moviePlayer) {
		if (this.moviePlayer != null) {
			Movies.removePlayer(this.moviePlayer);
			this.moviePlayer.dispose();
		}
		this.moviePlayer = moviePlayer;
		if (moviePlayer != null) {
			Movies.setPlayer(moviePlayer);
		}
	}

	@Override
	public void setScreen(final Screen screen) {
		final Screen previous = getScreen();
		if (previous != screen) {
			LastDeeds.note(screen instanceof WarsmashGdxMapScreen ? "the game's screen"
					: screen instanceof WarsmashGdxMenuScreen ? "the menu's screen" : "no screen");
		}
		super.setScreen(screen);
		if ((previous instanceof WarsmashGdxMapScreen) && (previous != screen)) {
			this.leftMapScreen = (WarsmashGdxMapScreen) previous;
		}
		if (screen != null) {
			this.endedMenuScreen = null;
		}
		else if (previous instanceof WarsmashGdxMapScreen) {
			this.endedMenuScreen = ((WarsmashGdxMapScreen) previous).getMenuScreen();
		}
	}

	/**
	 * A map screen that is disposed is not kept as the one left: the next game of the same activity starts loading
	 * before the next frame would drop it, and its script program and models held the old game on the heap beside the
	 * new one.
	 */
	public void mapScreenDisposed(final WarsmashGdxMapScreen disposed) {
		if (this.leftMapScreen == disposed) {
			this.leftMapScreen = null;
		}
	}

	/** Where the record of a game's slowness is kept for the bug report; before the first picture. */
	public void keepSlowness(final java.io.File file) {
		this.slownessLog = new SlownessLog(file);
	}

	@Override
	public void pause() {
		LastDeeds.note("the app left the screen");
		if (this.watch != null) {
			this.watch.away();
		}
		PerfStats.skipPicture();
		if (this.slownessLog != null) {
			this.slownessLog.write();
		}
		super.pause();
	}

	@Override
	public void resume() {
		LastDeeds.note("the app is back on the screen");
		super.resume();
	}

	@Override
	public void render() {
		if (this.watch == null) {
			this.watch = new GameWatch(Log::warn, this.slownessLog);
		}
		this.watch.frame();
		TouchInputRouter.drainInstalled();
		if ((this.moviePlayer != null) && this.moviePlayer.render()) {
			return;
		}
		super.render();
		if ((this.leftMapScreen != null) && this.leftMapScreen.isDisposed()) {
			this.leftMapScreen = null;
		}
	}

	/**
	 * A closing activity (the game ended back to the launcher, Back, Exit Program) disposes the game here. The map
	 * screen's hide() leaves its dispose to the next frame, which a closing app never draws; undisposed, the finished
	 * game stayed on the heap through statics the map's dispose releases, and the next game in the same process ran
	 * out of Java heap while loading.
	 */
	@Override
	public void dispose() {
		this.closing = true;
		LastDeeds.note("the game's screens are closed");
		if (this.watch != null) {
			this.watch.end();
			this.watch = null;
		}
		if (this.slownessLog != null) {
			this.slownessLog.write();
		}
		try {
			disposeScreens();
		}
		finally {
			this.closing = false;
		}
	}

	private void disposeScreens() {
		Screen closing = getScreen();
		final WarsmashGdxMapScreen left = this.leftMapScreen;
		this.leftMapScreen = null;
		setMoviePlayer(null);
		if ((closing instanceof WarsmashGdxMapScreen) && !this.graphicsLost) {
			((WarsmashGdxMapScreen) closing).programEnds();
		}
		super.dispose();
		if ((left != null) && (left != closing)) {
			left.dispose();
			// A game that ended back to the launcher left no screen; its menu goes with it.
			if (closing == null) {
				closing = left.getMenuScreen();
			}
		}
		try {
			if (closing instanceof WarsmashGdxMapScreen) {
				final WarsmashGdxMapScreen mapScreen = (WarsmashGdxMapScreen) closing;
				mapScreen.dispose();
				if (mapScreen.getMenuScreen() != null) {
					mapScreen.getMenuScreen().dispose();
				}
			}
			else if (closing != null) {
				closing.dispose();
			}
		}
		catch (final RuntimeException e) {
			Log.error(e);
		}
		final WarsmashGdxMenuScreen endedMenu = this.endedMenuScreen;
		this.endedMenuScreen = null;
		if ((endedMenu != null) && (endedMenu != closing)) {
			try {
				endedMenu.dispose();
			}
			catch (final RuntimeException e) {
				Log.error(e);
			}
		}
		// The application object outlives this game until the next one starts: through the game's screen and the
		// input's processor it kept the finished game and its map reachable.
		this.screen = null;
		if ((Gdx.input != null) && (Gdx.input.getInputProcessor() != null)) {
			Gdx.input.setInputProcessor(null);
			TouchInputRouter.screenClosed();
		}
		// The thread guard's statics named this game's render thread, which ends with the activity.
		SimThreadGuard.reset();
	}

	/** Whether nothing is on the screen yet or a map is loading, when the player must not be able to leave. */
	public boolean isLoadingMap() {
		final Screen current = getScreen();
		return (current == null)
				|| ((current instanceof WarsmashGdxMenuScreen) && ((WarsmashGdxMenuScreen) current).isLoadingScreenShown());
	}

	/** The game on the screen, or null in the menu or while a map loads. */
	public WarsmashGdxMapScreen getRunningMapScreen() {
		final Screen current = getScreen();
		if ((current instanceof WarsmashGdxMapScreen) && !((WarsmashGdxMapScreen) current).isDisposed()) {
			return (WarsmashGdxMapScreen) current;
		}
		return null;
	}

	/**
	 * After the GL context was lost: the screens are disposed without touching the new context, and the caller sets
	 * up new ones.
	 */
	public void disposeLostScreens() {
		LastDeeds.note("the graphics were lost");
		this.graphicsLost = true;
		try {
			GraphicsContext.disposeLost(() -> {
				GammaOverlay.disposeLost();
				dispose();
			});
		}
		finally {
			this.graphicsLost = false;
		}
		this.screen = null;
	}

	@Override
	public float getWidth() {
		return Gdx.graphics.getWidth();
	}

	@Override
	public float getHeight() {
		return Gdx.graphics.getHeight();
	}

}
