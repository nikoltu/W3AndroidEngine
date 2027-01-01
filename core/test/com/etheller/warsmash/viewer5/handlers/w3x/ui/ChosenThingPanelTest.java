package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderItem;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconTexture;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.ItemUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;

/** What the panel says of an item or a gate the player chose, and that it says nothing once the thing is gone. */
class ChosenThingPanelTest {
	@TempDir
	Path saves;

	private static RenderItem lying(final PlayedCard card) {
		final Map<War3ID, ItemUI> looks = new HashMap<>();
		looks.put(War3ID.fromString("xi02"), new ItemUI(
				new IconUI(new IconTexture(null, "a"), new IconTexture(null, "b"), 0, 0, "", "", 'A'), "Flask", "Heals.", ""));
		TestObjects.set(card.stage.viewer.getAbilityDataUI(), "rawcodeToItemUI", looks);
		final RenderItem shown = TestObjects.allocate(RenderItem.class);
		TestObjects.set(shown, "simulationItem", card.world.item("xi02", 700, 550));
		TestObjects.set(shown, "location", new float[] { 700, 550, 0 });
		return shown;
	}

	private static String panel(final PlayedCard card) {
		card.steps(1);
		card.ui.input.dropGoneWidgetSelection();
		card.ui.infoPanel.updateBuildTimeIndicators();
		final List<String> shown = new ArrayList<>();
		if (card.ui.simpleInfoPanelItemDetail.isVisible()) {
			shown.add("item " + card.ui.simpleItemNameValue.getText() + ": " + card.ui.simpleItemDescriptionValue.getText());
		}
		if (card.ui.simpleInfoPanelDestructableDetail.isVisible()) {
			shown.add("thing " + card.ui.simpleDestructableNameValue.getText());
		}
		if (card.ui.simpleInfoPanelUnitDetail.isVisible()) {
			shown.add("unit");
		}
		return String.join(" and ", shown);
	}

	@Test
	void anItemIsNamedUntilSomebodyTakesIt() throws IOException {
		try (PlayedCard card = new PlayedCard(this.saves)) {
			final RenderItem shown = lying(card);
			final CItem item = shown.getSimulationItem();
			final RenderUnit hero = card.seen("Xh02", 0, 680, 550);
			card.ui.input.selectWidgets(Collections.singletonList(hero));
			assertEquals("unit", panel(card));
			card.ui.input.selectWidgets(Collections.singletonList(shown));
			assertEquals("item Flask: Heals.", panel(card));
			assertEquals(0, card.ui.selectedUnits.size());
			hero.getSimulationUnit().getInventoryData().giveItem(card.world.game(), hero.getSimulationUnit(), item, false);
			assertEquals("", panel(card));
		}
	}

	@Test
	void anItemTheMapNamedKeepsThatNameAndLeavesWithIt() throws IOException {
		try (PlayedCard card = new PlayedCard(this.saves)) {
			final RenderItem shown = lying(card);
			shown.getSimulationItem().setNameOverride("Blade");
			card.ui.input.selectWidgets(Collections.singletonList(shown));
			assertEquals("item Blade: Heals.", panel(card));
			card.world.game().removeItem(shown.getSimulationItem());
			assertEquals("", panel(card));
		}
	}

	@Test
	void anItemBrokenOnTheGroundIsLetGoOf() throws IOException {
		try (PlayedCard card = new PlayedCard(this.saves)) {
			final RenderItem shown = lying(card);
			card.ui.input.selectWidgets(Collections.singletonList(shown));
			shown.getSimulationItem().setLife(card.world.game(), 0);
			card.steps(3);
			assertEquals("", panel(card));
		}
	}

	@Test
	void aGateIsNamedUntilItBreaksAndAUnitTakesItsPlace() throws IOException {
		try (PlayedCard card = new PlayedCard(this.saves)) {
			final CDestructable gate = card.world.game().createDestructable(War3ID.fromString("xd01"), 1100, 550, 0, 1, 0);
			final RenderDestructable shown = TestObjects.allocate(RenderDestructable.class);
			TestObjects.set(shown, "simulationDestructable", gate);
			card.ui.input.selectWidgets(Collections.singletonList(shown));
			assertEquals("thing " + gate.getDestType().getName(), panel(card));
			card.ui.input.selectWidgets(Collections.singletonList(card.seen("xf01", 0, 680, 550)));
			assertEquals("unit", panel(card));
			card.ui.input.selectWidgets(Collections.singletonList(shown));
			gate.setLife(card.world.game(), 0);
			assertEquals("", panel(card));
		}
	}
}
