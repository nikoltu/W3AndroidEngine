package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.nio.file.Path;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.graphics.Color;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThread;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UiFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.PlayerPanelWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.StepBenchWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/** The gold, lumber, food and upkeep over the game, with the simulation on its own thread: read from the frames it writes. */
class ResourceBarTest {
	@TempDir
	Path saves;

	/** Amounts of custom maps too: nothing at all, no food, more used than there is, and the largest. */
	@Test
	void theBarShowsWhatThePlayerHasAfterEveryChange() throws Exception {
		final int[] amounts = { 0, 0, 1, 60, 999999, Integer.MAX_VALUE };
		final int[] foods = { 0, 0, 5, 12, 60, 95 };
		final Random random = new Random(3);
		try (GestureEndTest.World world = new GestureEndTest.World(this.saves, HudStage.Data.WIDE, TouchLayout.values()[0])) {
			final MeleeUI ui = world.ui;
			final CSimulation game = new StepBenchWorld(20).game;
			final CPlayer player = game.getPlayer(0);
			onItsOwnThread(world);
			final PlayerPanelWriter writer = new PlayerPanelWriter();
			for (int i = 0; i < 2000; i++) {
				switch (random.nextInt(4)) {
				case 0:
					TestObjects.set(player, "gold", amounts[random.nextInt(amounts.length)]);
					break;
				case 1:
					TestObjects.set(player, "lumber", amounts[random.nextInt(amounts.length)]);
					break;
				case 2:
					TestObjects.set(player, "foodUsed", foods[random.nextInt(foods.length)]);
					break;
				default:
					TestObjects.set(player, "foodCap", foods[random.nextInt(foods.length)]);
					break;
				}
				final UiFrameState state = new UiFrameState();
				writer.write(game, player, 0, state.panel);
				world.frame.ui.copyFrom(state);
				ui.menus.pollResourceBar();
				final String at = "change " + i;
				assertEquals(Integer.toString(player.getGold()), ui.resourceBarGoldText.getText(), at);
				assertEquals(Integer.toString(player.getLumber()), ui.resourceBarLumberText.getText(), at);
				final int used = player.getFoodUsed();
				final int cap = player.getFoodCapShown();
				assertEquals(cap == 0 ? Integer.toString(used) : used + "/" + cap, ui.resourceBarSupplyText.getText(), at);
				assertEquals((cap > 0) && (used > cap) ? Color.RED : Color.WHITE, ui.resourceBarSupplyText.getColor(), at);
				assertEquals(ui.rootFrame.getTemplates().getDecoratedString(
						MeleeUIMenus.upkeepKey(game.getGameplayConstants().getUpkeepLevel(used))), ui.resourceBarUpkeepText.getText(), at);
				final String gold = ui.resourceBarGoldText.getText();
				final String food = ui.resourceBarSupplyText.getText();
				ui.menus.pollResourceBar();
				assertSame(gold, ui.resourceBarGoldText.getText(), "nothing changed");
				assertSame(food, ui.resourceBarSupplyText.getText(), "nothing changed");
			}
		}
	}

	private static void onItsOwnThread(final GestureEndTest.World world) throws ClassNotFoundException {
		final MeleeUI ui = world.ui;
		final Object thread = TestObjects.allocate(Class.forName(War3MapViewer.class.getPackage().getName() + ".MapViewerSimThread"));
		TestObjects.set(thread, "free", TestObjects.allocate(SimThread.class));
		TestObjects.set(world.viewer, "simThread", thread);
		for (final String shown : new String[] { "shownGold", "shownLumber", "shownFoodUsed", "shownFoodCap" }) {
			TestObjects.set(ui.menus, shown, Integer.MIN_VALUE);
		}
		for (final String text : new String[] { "Gold", "Lumber", "Supply", "Upkeep" }) {
			TestObjects.set(ui, "resourceBar" + text + "Text", ui.rootFrame.createStringFrame("Shown" + text, ui.rootFrame,
					Color.WHITE, TextJustify.LEFT, TextJustify.MIDDLE, 0.01f));
		}
	}

	/** Two players of a replay who have the same at its start: the bar of the one looked at again is not empty. */
	@Test
	void thePlayerLookedAtAgainHasTheirResources() throws Exception {
		try (GestureEndTest.World world = new GestureEndTest.World(this.saves, HudStage.Data.WIDE, TouchLayout.values()[0])) {
			final MeleeUI ui = world.ui;
			final CSimulation game = new StepBenchWorld(20).game;
			onItsOwnThread(world);
			TestObjects.set(world.viewer, "localPlayerIndex", 0);
			for (int i = 0; i < 2; i++) {
				TestObjects.set(game.getPlayer(i), "gold", 500);
				TestObjects.set(game.getPlayer(i), "lumber", 150);
				TestObjects.set(game.getPlayer(i), "foodUsed", 5);
				TestObjects.set(game.getPlayer(i), "foodCap", 12);
			}
			final PlayerPanelWriter writer = new PlayerPanelWriter();
			final Random random = new Random(8);
			for (int i = 0; i < 300; i++) {
				final int watched = random.nextInt(2);
				// the menu of Replay Vision; the frames played by now are still those of the player before
				TestObjects.set(world.viewer, "replayVisionPlayer", watched);
				ui.menus.refreshResourceBar();
				ui.menus.pollResourceBar();
				if (random.nextInt(3) == 0) {
					continue;
				}
				final UiFrameState state = new UiFrameState();
				writer.write(game, game.getPlayer(watched), 0, state.panel);
				world.frame.ui.copyFrom(state);
				ui.menus.pollResourceBar();
				assertEquals("500 150 5/12", ui.resourceBarGoldText.getText() + " " + ui.resourceBarLumberText.getText()
						+ " " + ui.resourceBarSupplyText.getText(), "change " + i);
			}
		}
	}
}
