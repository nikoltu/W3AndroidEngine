package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.PathSolver;
import com.etheller.warsmash.viewer5.Resource;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.Terrain;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderShadowType;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnitTypeData;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWidgetTypeData;

/** What the first unit of a type needs is on its way before the frame that shows it. */
class MapViewerTypePrewarmTest {
	private static final War3ID TENT = War3ID.fromString("tent");

	/** Notes which files are asked for, and whether on the helper threads. */
	private static final class Asked extends War3MapViewer {
		private List<String> asked;

		private Asked() {
			super(null, null, null, null);
		}

		@Override
		public Resource load(final String src, final PathSolver pathSolver, final Object solverParams) {
			final boolean helpers = setDeferTextureLoads(false);
			setDeferTextureLoads(helpers);
			this.asked.add(src + (helpers ? " beside" : " now"));
			return null;
		}
	}

	@Test
	void theGroundUnderABuildingIsReadBesideTheGameWithItsModel() throws Exception {
		final Asked viewer = TestObjects.allocate(Asked.class);
		viewer.asked = new ArrayList<>();
		final RenderUnitType tent = TestObjects.allocate(RenderUnitType.class);
		TestObjects.set(tent, "uberSplat", "tent.blp");
		TestObjects.set(tent, "buildingShadow", "ShadowTent");
		TestObjects.set(tent, "renderShadowType", new RenderShadowType("blob.blp", 0, 0, 1, 1, false));
		TestObjects.set(viewer, "dynamicShadowManager", TestObjects.allocate(DynamicShadowManager.class));
		viewer.terrain = TestObjects.allocate(Terrain.class);
		TestObjects.set(viewer.terrain, "viewer", viewer);
		TestObjects.set(tent, "model", TestObjects.allocate(MdxModel.class));
		final Map<War3ID, RenderUnitType> types = new HashMap<>();
		types.put(TENT, tent);
		final RenderUnitTypeData data = TestObjects.allocate(RenderUnitTypeData.class);
		final java.lang.reflect.Field made = RenderWidgetTypeData.class.getDeclaredField("unitIdToTypeData");
		made.setAccessible(true);
		made.set(data, types);
		viewer.renderUnitTypeData = data;
		final MapViewerTypePrewarm prewarm = new MapViewerTypePrewarm();
		final java.lang.reflect.Method load = MapViewerTypePrewarm.class.getDeclaredMethod("loadModel", War3MapViewer.class,
				War3ID.class, boolean.class);
		load.setAccessible(true);
		load.invoke(prewarm, viewer, TENT, true);
		assertEquals(Arrays.asList("tent.blp beside", "ReplaceableTextures\\Shadows\\ShadowTent.blp beside",
				"blob.blp beside"), viewer.asked);

		// what casts the shape of its model has no picture of a shadow under it
		viewer.asked.clear();
		viewer.dynamicShadowManager.setModelShadows(true);
		viewer.dynamicShadowManager.setSceneShadows(true);
		load.invoke(prewarm, viewer, TENT, false);
		assertEquals(Collections.singletonList("tent.blp beside"), viewer.asked);
	}

	@Test
	void theCirclesOfAllSizesAreThereBeforeTheFirstTap() {
		final Asked viewer = TestObjects.allocate(Asked.class);
		viewer.asked = new ArrayList<>();
		TestObjects.set(viewer, "selectionCircleSizes",
				Arrays.asList(new War3MapViewer.SelectionCircleSize(100, "small", "s"),
						new War3MapViewer.SelectionCircleSize(300, "large.blp", "l")));
		MapViewerSelection.loadCircles(viewer);
		assertEquals(Arrays.asList("small.blp now", "large.blp now"), viewer.asked);
	}

	@Test
	void theMarksAScriptOrTheInterfaceLaysOnTheGroundAreReadBesideTheGame() {
		final Asked viewer = TestObjects.allocate(Asked.class);
		viewer.asked = new ArrayList<>();
		viewer.setDeferModelTextures(true);
		final Terrain ground = TestObjects.allocate(Terrain.class);
		TestObjects.set(ground, "viewer", viewer);
		TestObjects.set(ground, "centerOffset", new float[2]);
		TestObjects.set(ground, "uberSplatModels", new HashMap<>());
		TestObjects.set(ground, "uberSplatModelsList", new ArrayList<>());
		TestObjects.set(ground, "unitShadowSplatModels", new java.util.HashSet<>());
		ground.addUberSplat("ring.blp", 0, 0, 1, 100, true, true, true, true);
		ground.addSingleUberSplat("mark", "crater.blp", 0, 0, 100);
		ground.addImageSplat("image", "picture.blp", 0, 0, 100, 100, false, 1);
		ground.addUnitShadowSplat("blob.blp", 0, 0, 100, 100, 1, new float[4], false);
		assertEquals(Arrays.asList("ring.blp beside", "crater.blp beside", "picture.blp beside", "blob.blp beside"),
				viewer.asked);
	}
}
