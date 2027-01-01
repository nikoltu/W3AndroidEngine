package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.WarsmashGdxMapScreen;
import com.etheller.warsmash.launcher.GameResult;
import com.etheller.warsmash.launcher.LauncherText;
import com.etheller.warsmash.NoSurvivedErrors;
import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.mapsetup.CurrentNetGameMapLookupPath;

/** A map the memory does not suffice for goes back to where it was started from, saying so in plain words. */
class MapSetupOutOfMemoryTest {
	private static final class Screen extends WarsmashGdxMapScreen {
		private Throwable failure;
		private boolean disposed;

		private Screen() {
			super(null, null, null, null);
		}

		@Override
		public boolean setUpNext() {
			if (this.failure instanceof Error) {
				throw (Error) this.failure;
			}
			throw (RuntimeException) this.failure;
		}

		@Override
		public boolean isSetUp() {
			return false;
		}

		@Override
		public void dispose() {
			this.disposed = true;
		}
	}

	private final List<String> refused = new ArrayList<>();
	private MenuMapStart start;
	private Screen screen;

	private void setUp(final Throwable failure) {
		final MenuUI menu = TestObjects.allocate(MenuUI.class);
		TestObjects.set(menu, "loadingScreen", TestObjects.allocate(MenuLoadingScreen.class));
		this.start = new MenuMapStart(menu);
		this.start.setMapLoadFailureListener(this.refused::add);
		this.screen = TestObjects.allocate(Screen.class);
		this.screen.failure = failure;
		TestObjects.set(this.start, "startingScreen", this.screen);
		TestObjects.set(this.start, "loadingMapFilename", "Maps/Big.w3x");
		TestObjects.call(this.start, "showStartingScreen", new Class<?>[] { float.class }, 0f);
	}

	@Test
	@NoSurvivedErrors.Expected("The memory ran out")
	void theSetupOfAMapThatDoesNotFitEndsInTheMenu() {
		for (final Throwable failure : new Throwable[] { new OutOfMemoryError("Java heap space"),
				new IllegalStateException(new ExecutionException(new OutOfMemoryError("Java heap space"))) }) {
			this.refused.clear();
			setUp(failure);
			assertTrue(this.screen.disposed);
			assertNull(this.start.loadingMap());
			assertEquals(1, this.refused.size());
			assertEquals("Maps/Big.w3x", this.refused.get(0));
			assertEquals(LauncherText.get("map_out_of_memory"), this.start.mapLoadFailureReason());
		}
	}

	@Test
	@NoSurvivedErrors.Expected("The memory ran out")
	void aMapTooBigToBeReadAtAllEndsInTheMenu() {
		final MenuUI menu = TestObjects.allocate(MenuUI.class);
		TestObjects.set(menu, "loadingScreen", TestObjects.allocate(MenuLoadingScreen.class));
		final MenuCampaigns campaigns = TestObjects.allocate(MenuCampaigns.class);
		TestObjects.set(campaigns, "campaignFade", TestObjects.allocate(SpriteFrame.class));
		TestObjects.set(menu, "campaigns", campaigns);
		final BeginGameInformation game = new BeginGameInformation();
		game.gameMapLookup = new CurrentNetGameMapLookupPath("Maps/Big.w3x");
		TestObjects.set(menu, "beginGameInformation", game);
		this.start = new MenuMapStart(menu);
		TestObjects.set(this.start, "pendingSavedGame", new FileHandle("Big.w3z") {
			@Override
			public InputStream read() {
				throw new OutOfMemoryError("Java heap space");
			}
		});
		this.start.setMapLoadFailureListener(this.refused::add);
		assertTrue(this.start.update(0));
		assertEquals(List.of("Maps/Big.w3x"), this.refused);
		assertEquals(LauncherText.get("map_out_of_memory"), this.start.mapLoadFailureReason());
	}

	@Test
	void anotherFailureIsNotHidden() {
		final RuntimeException other = new IllegalStateException("broken");
		// the call's own exception, and in it that of the reflection
		assertSame(other, assertThrows(IllegalStateException.class, () -> setUp(other)).getCause().getCause());
	}

	@Test
	void aWrappedErrorIsSaidInPlainWords() {
		final String words = GameResult.describeFailure(new RuntimeException(new OutOfMemoryError("Java heap space")));
		assertEquals(LauncherText.get("map_out_of_memory"), words);
		assertNotEquals("map_out_of_memory", words);
	}
}
