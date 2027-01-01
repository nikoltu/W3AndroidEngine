package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.input.touch.VirtualCursor;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.ScrollBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.quest.CQuest;

/** The lists of the quest log have a frame for each row on the screen, not for each quest. */
class QuestDialogRowsTest {
	private static List<?> items(final Object list) {
		return (List<?>) TestObjects.get(list, "items");
	}

	private static List<String> shown(final Object list) {
		final List<String> titles = new ArrayList<>();
		for (final Object item : items(list)) {
			if (((UIFrame) TestObjects.get(item, "frame")).isVisible()) {
				titles.add(((StringFrame) TestObjects.get(item, "title")).getText());
			}
		}
		return titles;
	}

	@Test
	void theRowsShowTheQuestsScrolledTo() {
		try (InterfaceStage stage = new InterfaceStage(1600, 1200, 1f)) {
			final MeleeQuestDialog dialog = stage.questDialog();
			for (int i = 1; i <= 12; i++) {
				final CQuest quest = stage.simulation.getQuestLog().createQuest();
				quest.setTitle("Quest " + i);
				quest.setIconPath(InterfaceStage.ICON);
				quest.setRequired(true);
				quest.setDiscovered(true);
				quest.setEnabled(true);
			}
			dialog.setVisible(true);
			final Object list = TestObjects.get(dialog, "mainList");
			assertEquals(Arrays.asList("Quest 1", "Quest 2", "Quest 3"), shown(list));
			final ScrollBarFrame bar = (ScrollBarFrame) TestObjects.get(list, "scrollBar");
			bar.setValue(stage.root, stage.viewport, 0);
			assertEquals(Arrays.asList("Quest 10", "Quest 11", "Quest 12"), shown(list));
			bar.setValue(stage.root, stage.viewport, 100);
			assertEquals(Arrays.asList("Quest 1", "Quest 2", "Quest 3"), shown(list));
			assertEquals(3, items(list).size());
		}
	}

	@Test
	void theBarsSpanTheirListsAndFollowADrag() {
		try (InterfaceStage stage = new InterfaceStage(1600, 1200, 1f)) {
			final MeleeQuestDialog dialog = stage.questDialog();
			for (int i = 1; i <= 8; i++) {
				final CQuest quest = stage.simulation.getQuestLog().createQuest();
				quest.setTitle("Quest " + i);
				quest.setIconPath(InterfaceStage.ICON);
				quest.setRequired(true);
				quest.setDiscovered(true);
				quest.setEnabled(true);
			}
			dialog.setVisible(true);
			final Object list = TestObjects.get(dialog, "mainList");
			final ScrollBarFrame bar = (ScrollBarFrame) TestObjects.get(list, "scrollBar");
			final Rectangle bounds = bar.getRenderBounds();
			final Rectangle container = ((AbstractRenderableFrame) TestObjects.get(list, "listContainer"))
					.getRenderBounds();
			assertEquals(container.height, bounds.height, 0.001f);
			assertEquals(container.y, bounds.y, 0.001f);
			final ScrollBarFrame requirements = (ScrollBarFrame) TestObjects.get(dialog, "requirementsScrollBar");
			assertEquals(((AbstractRenderableFrame) TestObjects.get(dialog, "requirementsContainer"))
					.getAssignedHeight(), requirements.getAssignedHeight(), 0.001f);
			// a finger lands beside the narrow bar and drags down
			final UIFrame pressed = bar.touchDown(bounds.x - (bounds.width / 4), bounds.y + (bounds.height / 2),
					Input.Buttons.LEFT);
			assertTrue(ScrollBarFrame.isSliderPart(pressed));
			bar.mouseDragged(stage.root, stage.viewport, bounds.x, bounds.y);
			assertEquals(Arrays.asList("Quest 6", "Quest 7", "Quest 8"), shown(list));
		}
	}

	/** The screen has 320 pixels to the inch, so half a finger tip is 44 of them. */
	@Test
	void aFingerBesideTheBarTakesItAndOneOnAQuestTheQuest() {
		final Object cursor = TestObjects.allocate(VirtualCursor.class);
		final boolean fingerBefore = VirtualCursor.isFingerInput();
		try (InterfaceStage stage = new InterfaceStage(1600, 1200, 1f)) {
			Gdx.graphics = (Graphics) Proxy.newProxyInstance(Graphics.class.getClassLoader(),
					new Class<?>[] { Graphics.class }, (proxy, method, arguments) -> method.getName().equals("getDensity")
							? (Object) 2f : method.invoke(InterfaceStage.nothing(Graphics.class), arguments));
			final MeleeQuestDialog dialog = stage.questDialog();
			for (int i = 1; i <= 8; i++) {
				final CQuest quest = stage.simulation.getQuestLog().createQuest();
				quest.setTitle("Quest " + i);
				quest.setIconPath(InterfaceStage.ICON);
				quest.setRequired(true);
				quest.setDiscovered(true);
				quest.setEnabled(true);
			}
			dialog.setVisible(true);
			final Object list = TestObjects.get(dialog, "mainList");
			final ScrollBarFrame bar = (ScrollBarFrame) TestObjects.get(list, "scrollBar");
			final UIFrame container = (UIFrame) TestObjects.get(dialog, "container");
			final Rectangle bounds = bar.getRenderBounds();
			final Rectangle drawn = new Rectangle(bounds);
			final float middle = bounds.x + (bounds.width / 2);
			final float halfUp = bounds.y + (bounds.height / 2);

			TestObjects.set(cursor, "fingerInput", false);
			assertNull(container.touchDown(middle + 40, halfUp, Input.Buttons.LEFT), "a mouse has the narrow margin");
			TestObjects.set(cursor, "fingerInput", true);
			assertSame(bar, container.touchDown(middle + 40, halfUp, Input.Buttons.LEFT));
			assertNull(container.touchDown(middle + 48, halfUp, Input.Buttons.LEFT), "further than half a finger tip");
			assertSame(bar, container.touchDown(middle + 40, bounds.y - 8, Input.Buttons.LEFT), "at the very bottom");
			assertSame(bar, container.touchDown(middle + 40, bounds.y + bounds.height + 8, Input.Buttons.LEFT),
					"at the very top");
			bar.mouseDragged(stage.root, stage.viewport, middle + 40, bounds.y);
			assertEquals(Arrays.asList("Quest 6", "Quest 7", "Quest 8"), shown(list));

			final Object row = items(list).get(1);
			final GlueButtonFrame button = (GlueButtonFrame) TestObjects.get(row, "button");
			assertSame(button, container.touchDown(middle - 40, halfUp, Input.Buttons.LEFT));
			button.mouseDown(stage.root, stage.viewport);
			button.mouseUp(stage.root, stage.viewport);
			button.onClick(Input.Buttons.LEFT);
			assertEquals("Quest 7", ((CQuest) TestObjects.get(dialog, "selected")).getTitle());
			assertEquals(drawn, bar.getRenderBounds());
		}
		finally {
			TestObjects.set(cursor, "fingerInput", fingerBefore);
		}
	}
}
