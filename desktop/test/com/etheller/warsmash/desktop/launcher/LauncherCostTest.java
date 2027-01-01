package com.etheller.warsmash.desktop.launcher;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.testing.AllocatedBytes;

/**
 * What a frame of each page makes anew once the page stands, with long lists behind it. A good part of the numbers is
 * the letters and the driver of the test itself.
 */
class LauncherCostTest {
	private static final int PAGE = 140_000;
	private static final int SCROLLED_MAPS = 80_000;

	@TempDir
	Path folder;

	@Test
	void aStandingPageMakesLittleAnew() throws Exception {
		final LauncherStage stage = new LauncherStage(this.folder);
		stage.gameData("Human", "Orc", "Undead");
		stage.maps(2000, "Map");
		for (int i = 0; i < 200; i++) {
			stage.save("Player", "Save " + i);
			stage.replay("Replay " + i);
		}
		stage.games("Player", 300, "Map");
		stage.player = "Player";
		stage.keeping = false;
		stage.start(false);
		final StringBuilder dear = new StringBuilder();
		for (final LauncherScreen.Page page : LauncherScreen.Page.values()) {
			final int tabs = page == LauncherScreen.Page.OPTIONS ? 7 : page == LauncherScreen.Page.PROFILE ? 5 : 1;
			for (int tab = 0; tab < tabs; tab++) {
				if (page == LauncherScreen.Page.OPTIONS) {
					stage.set("optionsTab", tab);
				}
				stage.screen.showPage(page);
				if (page == LauncherScreen.Page.PROFILE) {
					stage.screen.profilePages.open(tab);
				}
				stage.settle();
				check(dear, page + " " + tab, PAGE, stage::frame);
				if (page == LauncherScreen.Page.CUSTOM) {
					final float[] row = stage.places().get(stage.widgets().indexOf("importMap"));
					stage.screen.mouseMoved(stage.pixel(row[0] + 50), 600);
					check(dear, "2,000 maps scrolled", SCROLLED_MAPS, () -> {
						stage.screen.scrolled(0, 1);
						stage.frame();
					});
				}
			}
		}
		stage.close();
		assertTrue(dear.length() == 0, dear.toString());
	}

	/** The facts of the Debugging tab are fitted once, however long a path among them is. */
	@Test
	void aLongPathIsNotFittedInEveryFrame() throws Exception {
		final Path deep = this.folder.resolve("Users/A player with a long name")
				.resolve("Documents/Games of all the years/Warcraft III");
		Files.createDirectories(deep);
		final LauncherStage stage = new LauncherStage(deep);
		stage.keeping = false;
		stage.gameData("Human", "Orc", "Undead");
		stage.start(false);
		stage.set("optionsTab", 6);
		stage.screen.showPage(LauncherScreen.Page.OPTIONS);
		stage.settle();
		final StringBuilder dear = new StringBuilder();
		check(dear, "Debugging", PAGE, stage::frame);
		stage.close();
		assertTrue(dear.length() == 0, dear.toString());
	}

	private static void check(final StringBuilder dear, final String what, final int most, final Runnable frame) {
		final long bytes = AllocatedBytes.perRun(frame, 50, 30);
		if (bytes > most) {
			dear.append(what).append(": ").append(bytes).append(" bytes; ");
		}
	}
}
