package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.SimpleScene;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWidget.UnitAnimationListenerImpl;

/** A selected unit that is charmed, given away or given another colour by a script. */
class PortraitOwnerColorTest {
	private static final class Head extends MdxComplexInstance {
		private List<Integer> colors;

		private Head() {
			super(null);
		}

		@Override
		public MdxComplexInstance setTeamColor(final int id) {
			this.colors.add(id);
			return this;
		}
	}

	@Test
	void thePortraitTakesTheColorOfTheNewOwner() {
		final SimpleScene scene = TestObjects.allocate(SimpleScene.class);
		final Camera camera = new Camera();
		camera.viewport(new Rectangle(0, 0, 100, 100));
		TestObjects.set(scene, "camera", camera);
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(scene, "viewer", viewer);
		final MeleeUIInfoPanel.Portrait portrait = new MeleeUIInfoPanel.Portrait(viewer, scene);
		final Head head = TestObjects.allocate(Head.class);
		head.colors = new ArrayList<>();
		final RenderUnit unit = TestObjects.allocate(RenderUnit.class);
		portrait.modelInstance = head;
		TestObjects.set(portrait, "lastUnit", unit);
		TestObjects.set(portrait, "secondaryTags", SequenceUtils.EMPTY);
		final MdxModel model = TestObjects.allocate(MdxModel.class);
		TestObjects.set(portrait, "shownModel", model);
		final RenderUnitType type = TestObjects.allocate(RenderUnitType.class);
		TestObjects.set(type, "portraitModel", model);
		TestObjects.set(type, "portraitLoaded", true);
		TestObjects.set(unit, "portraitType", type);
		final UnitAnimationListenerImpl animations = TestObjects.allocate(UnitAnimationListenerImpl.class);
		TestObjects.set(animations, "secondaryAnimationTags", SequenceUtils.EMPTY);
		TestObjects.set(unit, "unitAnimationListenerImpl", animations);
		portrait.update(0.05f);
		unit.playerIndex = 3;
		TestObjects.set(unit, "shownTeamColor", 3);
		portrait.update(0.05f);
		portrait.update(0.05f);
		assertEquals(List.of(3), head.colors);
	}
}
