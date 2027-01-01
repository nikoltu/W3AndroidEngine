package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.StatDetailsModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CHeroStatistic;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityStatDetails;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/** The panel with the statistics of the selected hero, in made-up frames with the names of the game's file. */
class StatDetailsPanelTest {
	private static final int ABILITY = 700;
	private static final int REGENS = bit(CHeroStatistic.HEALTH_REGEN) | bit(CHeroStatistic.MANA_REGEN);

	@TempDir
	Path saves;
	private GameWindows windows;
	private MeleeUI ui;
	private long now;

	private static int bit(final CHeroStatistic statistic) {
		return 1 << statistic.ordinal();
	}

	static String frames(final boolean rowsInside) {
		final StringBuilder rows = new StringBuilder();
		for (int i = 0; i < CHeroStatistic.count(); i++) {
			rows.append("Frame \"SIMPLEFRAME\" \"SimpleStatDetails").append(CHeroStatistic.at(i).getFrameName())
					.append("\" { Width 0.12, Height 0.012,\n")
					.append("String \"SimpleStatDetailsItemLabel\" { Font \"MasterFont\", 0.01,"
							+ " Anchor TOPLEFT, 0, 0, Text \"label\", }\n")
					.append("String \"SimpleStatDetailsItemValue\" { Font \"MasterFont\", 0.01,"
							+ " Anchor TOPRIGHT, 0, 0, Text \"value\", } }\n");
		}
		final String panel = "Frame \"SIMPLEFRAME\" \"SimpleStatDetailsPanel\" { ";
		return rowsInside ? panel + rows + "}\n" : rows + panel + "}\n";
	}

	private static DataSource files(final String panelFile) {
		return (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(), new Class<?>[] { DataSource.class },
				(proxy, method, arguments) -> {
					final boolean there = (panelFile != null) && (arguments != null) && (arguments.length > 0)
							&& "UI\\FrameDef\\UI\\StatDetailsPanel.fdf".equals(arguments[0]);
					if (method.getName().equals("getResourceAsStream")) {
						return there ? new ByteArrayInputStream(panelFile.getBytes(StandardCharsets.UTF_8)) : null;
					}
					return method.getReturnType() == boolean.class ? (Object) there : null;
				});
	}

	private void open(final String loaded, final String file) throws IOException {
		this.windows = new GameWindows(new HudStage(1600, 900, 100, HudStage.Data.WIDE, false, 3,
				WindowFrames.all(0.4f) + loaded), 2, this.saves);
		this.ui = this.windows.hud.stage.ui;
		this.windows.hud.setHeroes(3);
		this.windows.input();
		TestObjects.set(this.ui, "unitOrderListener", this.windows.commandListener());
		TestObjects.set(this.ui.statDetailsPanel, "clock", (LongSupplier) () -> this.now);
		this.ui.statDetailsPanel.create(files(file));
		select(HudStage.FIRST_HERO);
	}

	private void select(final int hero) {
		this.windows.selectHero(hero);
		final CAbilityStatDetails ability = new CAbilityStatDetails(ABILITY, War3ID.fromString("ASde"));
		TestObjects.set(this.ui.selectedUnit.getSimulationUnit(), "abilities", new ArrayList<>(List.of(ability)));
	}

	private StatDetailsModel model() {
		return this.ui.commands.frameState(false).statDetails;
	}

	private void told(final int listed) {
		model().unit = HudStage.FIRST_HERO;
		model().listed = listed;
	}

	private void click() {
		this.ui.onClick(ABILITY, OrderIds.statDetails(), false);
	}

	private AbstractUIFrame panel() {
		return (AbstractUIFrame) this.windows.hud.stage.root.getFrameByName("SimpleStatDetailsPanel", 0);
	}

	/** The rows there are to see, from the first down. */
	private List<String> rows() {
		final List<String> rows = new ArrayList<>();
		if (!panel().isVisible()) {
			return rows;
		}
		final Rectangle all = panel().getRenderBounds();
		float top = all.y + all.height;
		for (final UIFrame row : panel().getChildFrames()) {
			if (!row.isVisible()) {
				continue;
			}
			final Rectangle at = ((AbstractRenderableFrame) row).getRenderBounds();
			assertEquals(top, at.y + at.height, 0.01f, "no gap over " + row.getName());
			assertEquals(all.x, at.x, 0.01f);
			top = at.y;
			final List<UIFrame> texts = ((AbstractUIFrame) row).getChildFrames();
			rows.add(((StringFrame) texts.get(0)).getText() + " " + ((StringFrame) texts.get(1)).getText());
		}
		assertEquals(all.y, top, 0.01f, "the panel ends with its last row");
		return rows;
	}

	@AfterEach
	void close() {
		if (this.windows != null) {
			this.windows.close();
		}
	}

	@Test
	void theButtonOpensAndClosesTheListedRows() throws IOException {
		for (final boolean inside : new boolean[] { true, false }) {
			open(frames(inside), null);
			told(REGENS);
			model().values[0] = 3;
			model().values[1] = 0.456f;
			assertEquals(List.of(), rows());
			click();
			assertEquals(List.of("Health Regeneration 3.00", "Mana Regeneration 0.46"), rows());
			final Rectangle info = this.ui.smashSimpleInfoPanel.getRenderBounds();
			final Rectangle at = panel().getRenderBounds();
			assertEquals(info.x, at.x + at.width, 0.01f);
			assertEquals(info.y, at.y, 0.01f);
			click();
			assertEquals(List.of(), rows());
			assertEquals(List.of(), this.windows.commands, "the game hears nothing of it");
			this.windows.close();
			this.windows = null;
		}
	}

	@Test
	void everyRowIsInTheOrderOfTheFile() throws IOException {
		open(frames(true), null);
		told((1 << CHeroStatistic.count()) - 1);
		for (int i = 0; i < CHeroStatistic.count(); i++) {
			model().values[i] = i;
		}
		model().values[CHeroStatistic.ATTACK_SPEED.ordinal()] = 130;
		click();
		assertEquals(List.of("Health Regeneration 0.00", "Mana Regeneration 1.00", "Attack Speed 130%", "Critical Chance 3%",
				"Critical Damage 4%", "Spell Critical Chance 5%", "Spell Critical Damage 6%", "Ability Speed 7.00",
				"Ability Speed 8%", "Ability Damage 9.00", "Ability Damage 10%", "Lifesteal 11%", "Ability Lifesteal 12.00",
				"Ability Lifesteal 13%", "Resolve 14.00", "Resolve 15%", "Magic Resistance 16%"), rows());
	}

	@Test
	void theGamesOwnWordsComeFirst() throws IOException {
		open(frames(true) + "StringList { AS01_LABEL \"Life each second\", }\n", null);
		told(REGENS);
		click();
		assertEquals(List.of("Life each second 0.00", "Mana Regeneration 0.00"), rows());
	}

	@Test
	void itIsReadFromItsOwnFileAndWithoutOneTheButtonDoesNothing() throws IOException {
		open("", frames(false));
		told(REGENS);
		click();
		assertEquals(2, rows().size());
		this.windows.close();
		open("", null);
		told(REGENS);
		click();
		this.ui.statDetailsPanel.update();
		assertFalse(this.ui.statDetailsPanel.isVisible());
		assertEquals(List.of(), this.windows.commands);
	}

	@Test
	void theNumbersChangeFourTimesASecond() throws IOException {
		open(frames(true), null);
		told(bit(CHeroStatistic.HEALTH_REGEN));
		model().values[0] = 1;
		click();
		model().values[0] = 3;
		this.now = 249_000_000L;
		this.ui.statDetailsPanel.update();
		assertEquals(List.of("Health Regeneration 1.00"), rows());
		this.now = 250_000_000L;
		this.ui.statDetailsPanel.update();
		assertEquals(List.of("Health Regeneration 3.00"), rows());
	}

	@Test
	void anotherSelectionDeathAndEscapeCloseIt() throws IOException {
		open(frames(true), null);
		told(REGENS);
		click();
		this.ui.statDetailsPanel.update();
		assertTrue(this.ui.statDetailsPanel.isVisible());
		select(HudStage.FIRST_HERO + 1);
		this.ui.statDetailsPanel.update();
		assertFalse(this.ui.statDetailsPanel.isVisible());
		assertFalse(panel().isVisible());

		select(HudStage.FIRST_HERO);
		click();
		assertTrue(this.ui.statDetailsPanel.isVisible());
		// what is written of a dead hero
		model().clear();
		this.ui.statDetailsPanel.update();
		assertFalse(this.ui.statDetailsPanel.isVisible());

		told(REGENS);
		click();
		assertTrue(this.ui.statDetailsPanel.isVisible());
		assertTrue(this.ui.input.keyDown(Input.Keys.ESCAPE));
		assertFalse(this.ui.statDetailsPanel.isVisible());
		assertEquals(List.of(), this.windows.commands);
	}

	@Test
	void escapeIsForAnAimedSpellAnOpenSubmenuAndACutsceneFirst() throws IOException {
		open(frames(true), null);
		told(REGENS);
		click();
		// the stage has no command card to fill anew: that the key goes past the panel is what is looked at
		TestObjects.set(this.ui, "userControlEnabled", false);
		final String skipped = "issueGuiPlayerEvent[" + JassGameEventsWar3.EVENT_PLAYER_END_CINEMATIC.getEventId() + "]";
		TestObjects.set(this.ui, "activeCommand", new CAbilityStatDetails(ABILITY, War3ID.fromString("ASde")));
		assertTrue(this.ui.input.keyDown(Input.Keys.ESCAPE));
		assertTrue(this.ui.statDetailsPanel.isVisible());
		assertEquals(List.of(skipped), this.windows.commands);
		TestObjects.set(this.ui, "activeCommand", null);

		this.ui.subMenuOrderIdStack.add(1);
		assertTrue(this.ui.input.keyDown(Input.Keys.ESCAPE));
		assertTrue(this.ui.statDetailsPanel.isVisible());
		assertEquals(List.of(skipped, skipped), this.windows.commands);
		this.ui.subMenuOrderIdStack.clear();

		this.ui.smashSimpleInfoPanel.setVisible(false);
		assertTrue(this.ui.input.keyDown(Input.Keys.ESCAPE));
		assertEquals(List.of(skipped, skipped, skipped), this.windows.commands);

		this.ui.smashSimpleInfoPanel.setVisible(true);
		assertTrue(this.ui.input.keyDown(Input.Keys.ESCAPE));
		assertFalse(this.ui.statDetailsPanel.isVisible());
		assertEquals(3, this.windows.commands.size());
	}

	@Test
	void backClosesItWhileItIsSeen() throws IOException {
		open(frames(true), null);
		told(REGENS);
		assertFalse(this.ui.isBackTaken());
		click();
		assertTrue(this.ui.isBackTaken());
		this.ui.smashSimpleInfoPanel.setVisible(false);
		assertFalse(this.ui.isBackTaken());
		this.ui.smashSimpleInfoPanel.setVisible(true);
		assertTrue(this.ui.input.keyDown(Input.Keys.BACK));
		assertFalse(this.ui.statDetailsPanel.isVisible());
		assertFalse(this.ui.isBackTaken());
	}
}
