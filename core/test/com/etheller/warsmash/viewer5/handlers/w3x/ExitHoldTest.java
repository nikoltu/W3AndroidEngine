package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedInterfaceState;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameExit;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashUI;

class ExitHoldTest {
	private final ExitHold hold = new ExitHold();
	private final List<String> left = new ArrayList<>();

	@Test
	void victoryAskedForDuringAFullScreenCinematicWaitsForItsEnd() {
		this.hold.leave(true, () -> this.left.add("credits"));
		assertEquals(0, this.left.size());
		this.hold.release();
		this.hold.release();
		assertEquals(1, this.left.size());
	}

	@Test
	void withoutACinematicTheMapIsLeftAtOnce() {
		this.hold.leave(false, () -> this.left.add("next"));
		assertEquals(1, this.left.size());
	}

	/** ChangeLevel and then EndGame: without a cinematic both run, and the first one has left the game. */
	@Test
	void theSecondWhichLeavesDoesNotReplaceTheFirst() {
		this.hold.leave(true, () -> this.left.add("next"));
		this.hold.leave(true, () -> this.left.add("menu"));
		this.hold.release();
		assertEquals("[next, menu]", this.left.toString());
	}

	/** The app was sent to the background and set up again, say: the save knew nothing of the next mission. */
	@Test
	void aGameSavedDuringTheCinematicGoesOnToTheNextMissionOnceLoaded() {
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(viewer, "pendingSaves", new ConcurrentLinkedQueue<>());
		TestObjects.set(viewer, "gameExit", new CGameExit());
		TestObjects.set(viewer, "exitAfterCinematic", new ExitHold());
		final WarsmashUI ui = (WarsmashUI) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { WarsmashUI.class }, (proxy, method, arguments) -> {
					this.left.add(viewer.getGameExit().getNextLevel() + " " + method.getName() + arguments[0]);
					return null;
				});
		this.hold.leave(true, new ScriptExit(viewer, ui, "next.w3x", true));
		this.hold.leave(true, new ScriptExit(viewer, ui, null, false));
		final SavedInterfaceState state = new SavedInterfaceState();
		this.hold.capture(state);
		viewer.restoreWaitingExits(ui, state);
		assertEquals("[]", this.left.toString());
		MapViewerSaves.runPendingSaveRequests(viewer);
		MapViewerSaves.runPendingSaveRequests(viewer);
		assertEquals("[next.w3x endGametrue, next.w3x endGamefalse]", this.left.toString());
		this.hold.release();
		final SavedInterfaceState later = new SavedInterfaceState();
		this.hold.capture(later);
		assertNull(later.waitingExitLevels);
	}

	@Test
	void aMapTakenDownForgetsWhatItWaitedToDo() {
		this.hold.leave(true, () -> this.left.add("credits"));
		this.hold.drop();
		this.hold.release();
		assertEquals(0, this.left.size());
	}
}
