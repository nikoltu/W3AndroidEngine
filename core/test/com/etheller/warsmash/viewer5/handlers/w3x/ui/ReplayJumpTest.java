package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.parsers.fdf.frames.SimpleCheckBoxFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.GameCameraManager;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.ReplayStates;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.replay.ReplayPanel;

/** What the watcher of a replay does while it jumps to another place, and what is left of it there. */
class ReplayJumpTest {
	@TempDir
	Path saves;

	@Test
	void whatIsPressedDuringAJumpCountsWhereItEnds() throws IOException {
		for (final boolean before : new boolean[] { false, true }) {
			for (int presses = 0; presses <= 3; presses++) {
				try (GameWindows windows = windows()) {
					final ReplayPanel card = windows.replayCard();
					final War3MapViewer viewer = windows.hud.stage.viewer;
					TestObjects.set(viewer, "fastForwardTarget", -1);
					final Object playback = TestObjects.get(card, "playback");
					TestObjects.set(playback, "viewer", viewer);
					TestObjects.set(TestObjects.get(playback, "replay"), "lastTick", 40000);
					if (before) {
						card.keyDown(Input.Keys.P);
					}
					card.seekTo(3000);
					assertTrue(viewer.isFastForwarding());
					for (int i = 0; i < presses; i++) {
						card.keyDown(Input.Keys.P);
						assertEquals(false, viewer.isGamePaused(War3MapViewer.PauseSource.REPLAY), "the jump goes on");
					}
					card.seekTo(5000);
					assertEquals(3000, TestObjects.get(viewer, "fastForwardTarget"), "one jump at a time");
					TestObjects.set(viewer, "fastForwardTarget", -1);
					whenThere(TestObjects.get(viewer, "fastForwardReached")).run();
					final boolean paused = before ^ ((presses % 2) == 1);
					assertEquals(paused, card.isPaused(), presses + " presses");
					assertEquals(paused, viewer.isGamePaused(War3MapViewer.PauseSource.REPLAY), presses + " presses");
				}
			}
		}
	}

	@Test
	void whatTheWatcherHadSetIsThereAfterAJumpBack() throws IOException {
		final ReplayStates states = new ReplayStates(new FileHandle(this.saves.resolve("states").toFile()), 100, 1 << 20);
		for (final boolean paused : new boolean[] { false, true }) {
			try (GameWindows windows = windows()) {
				final ReplayPanel card = windows.replayCard(states, false);
				final War3MapViewer viewer = windows.hud.stage.viewer;
				TestObjects.set(viewer, "fastForwardTarget", -1);
				TestObjects.set(TestObjects.get(TestObjects.get(card, "playback"), "replay"), "lastTick", 40000);
				TestObjects.set(windows.hud.stage.simulation, "gameTurnTick", 9000);
				card.changeSpeed(3);
				TestObjects.call(card, "chooseVision", new Class<?>[] { int.class }, 2);
				((SimpleCheckBoxFrame) TestObjects.get(card, "fogCheckBox")).setChecked(false);
				((SimpleCheckBoxFrame) TestObjects.get(card, "cameraCheckBox")).setChecked(true);
				assertEquals("1 true", TestObjects.get(viewer, "visionAsked"));
				TestObjects.set(viewer, "replayVisionPlayer", 1);
				camera(card).target.set(700, 800, 0);
				if (paused) {
					card.togglePause();
				}
				card.seekTo(3000);
			}
			try (GameWindows windows = windows()) {
				final ReplayPanel card = windows.replayCard(states, true);
				final War3MapViewer viewer = windows.hud.stage.viewer;
				assertEquals(4, viewer.getReplaySpeed());
				assertEquals("1 false", TestObjects.get(viewer, "visionAsked"));
				assertEquals(false, ((SimpleCheckBoxFrame) TestObjects.get(card, "fogCheckBox")).isChecked());
				assertEquals(true, ((SimpleCheckBoxFrame) TestObjects.get(card, "cameraCheckBox")).isChecked());
				assertEquals(false, viewer.isGamePaused(War3MapViewer.PauseSource.REPLAY), "it has to get there");
				// The state the replay goes on from brings the camera it was kept with.
				camera(card).target.set(0, 0, 0);
				card.arrived();
				assertEquals(new Vector3(700, 800, 0), camera(card).target);
				assertEquals(paused, viewer.isGamePaused(War3MapViewer.PauseSource.REPLAY));
				assertEquals(paused, card.isPaused());
			}
			try (GameWindows windows = windows()) {
				final ReplayPanel card = windows.replayCard(states, false);
				assertEquals(1, TestObjects.get(card, "speedIndex"), "a Restart starts anew");
				assertEquals("0 true", TestObjects.get(windows.hud.stage.viewer, "visionAsked"));
				assertEquals(false, card.isPaused());
			}
		}
	}

	/** A cinematic hides the panel: on a phone nothing else would end the pause. */
	@Test
	void aPausedJumpIntoACinematicPlaysOnWithTheScriptsCamera() throws IOException {
		final ReplayStates states = new ReplayStates(new FileHandle(this.saves.resolve("states").toFile()), 100, 1 << 20);
		for (final boolean back : new boolean[] { false, true }) {
			for (final boolean cinematic : new boolean[] { false, true }) {
				TestObjects.set(states, "view", back ? new ReplayStates.View(1, true, 0, true, false, 700, 800) : null);
				try (GameWindows windows = windows()) {
					final ReplayPanel card = windows.replayCard(states, back);
					final War3MapViewer viewer = windows.hud.stage.viewer;
					TestObjects.set(viewer, "fastForwardTarget", -1);
					final Object playback = TestObjects.get(card, "playback");
					TestObjects.set(playback, "viewer", viewer);
					TestObjects.set(TestObjects.get(playback, "replay"), "lastTick", 40000);
					if (!back) {
						card.togglePause();
						card.seekTo(3000);
						TestObjects.set(viewer, "fastForwardTarget", -1);
					}
					card.setVisible(!cinematic);
					camera(card).target.set(10, 20, 0);
					if (back) {
						TestObjects.set(playback, "arriving", false);
						card.arrived();
					}
					else {
						whenThere(TestObjects.get(viewer, "fastForwardReached")).run();
					}
					windows.updateReplayCard();
					assertEquals(!cinematic, viewer.isGamePaused(War3MapViewer.PauseSource.REPLAY));
					assertEquals(!cinematic, card.isPaused());
					assertEquals((back && !cinematic) ? 700 : 10, camera(card).target.x);
					windows.updateReplayCard();
					assertEquals(!cinematic, card.isPaused());
				}
			}
		}
	}

	private GameWindows windows() throws IOException {
		return new GameWindows(new HudStage(1920, 1080, 100, HudStage.Data.values()[0], false, 3,
				WindowFrames.all(0.4f)), 2, this.saves);
	}

	private static GameCameraManager camera(final ReplayPanel card) {
		return (GameCameraManager) TestObjects.get(card, "camera");
	}

	/** What the panel asked for, without the checksum the playback logs first: these windows have no whole game. */
	private static Runnable whenThere(final Object listener) throws IOException {
		for (final Field field : listener.getClass().getDeclaredFields()) {
			if (field.getType() == Runnable.class) {
				field.setAccessible(true);
				try {
					return (Runnable) field.get(listener);
				}
				catch (final IllegalAccessException e) {
					throw new IOException(e);
				}
			}
		}
		throw new IOException("nothing is told");
	}
}
