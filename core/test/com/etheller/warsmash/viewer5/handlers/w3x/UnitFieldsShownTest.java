package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.SplatModel.SplatMover;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderShadowType;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnitTypeData;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.WorldPeerData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/** How the values a script gives one unit for the look of its type show on that unit. */
class UnitFieldsShownTest extends WorldFrameRig {
	private static final War3ID TYPE = War3ID.fromString("x001");

	private RenderUnit unit;
	private RenderUnit other;

	@BeforeEach
	void types() {
		this.unit = this.map.units.get(0);
		this.other = this.map.units.get(1);
		final DataTable table = new DataTable(StringBundle.EMPTY);
		final Element row = new Element(TYPE.asStringValue(), table);
		row.setField("unitShadow", "Shadow");
		row.setField("shadowX", "40");
		row.setField("shadowY", "50");
		row.setField("shadowW", "120");
		row.setField("shadowH", "130");
		table.put(TYPE.asStringValue(), row);
		final RenderUnitTypeData types = TestObjects.allocate(RenderUnitTypeData.class);
		TestObjects.set(types, "objectData", table);
		TestObjects.set(types, "unitIdToTypeData", new HashMap<>(Map.of(TYPE, this.unit.getTypeData())));
		TestObjects.set(types, "shadowTextures",
				new HashMap<>(Map.of("Shadow", "shadow.blp", "ShadowFlyer", "flyer.blp")));
		this.map.renderUnitTypeData = types;
		final DataTable splats = new DataTable(StringBundle.EMPTY);
		final Element splat = new Element("HMED", splats);
		splat.setField("Dir", "Splats");
		splat.setField("file", "Medium");
		splat.setField("Scale", "110");
		splats.put("HMED", splat);
		TestObjects.set(this.map.terrain, "uberSplatTable", splats);
	}

	private void set(final String field, final Object value) {
		this.unit.showScriptField(this.map, field, value);
	}

	private static float[] place(final SplatMover splat) {
		return splat.locs;
	}

	@Test
	void theShadowIsMadeOfWhatWasGivenAndTheRestOfTheType() {
		final SplatMover before = this.unit.shadow;
		final SplatMover others = this.other.shadow;
		set("ushw", 300f);
		assertTrue(before != this.unit.shadow);
		assertSame(others, this.other.shadow);
		final float x = this.unit.location[0] - 40;
		final float y = this.unit.location[1] - 50;
		assertArrayEquals(new float[] { x, y, x + 300, y + 130 }, Arrays.copyOf(place(this.unit.shadow), 4),
				0.01f);
		set("ushu", "ShadowFlyer");
		final RenderShadowType shadow = this.unit.getRenderShadowType();
		assertEquals("flyer.blp", shadow.getTexture());
		assertEquals(300f, shadow.getWidth());
		set("ushu", "");
		assertNull(this.unit.shadow);
		set("ushu", "Shadow");
		assertNotNull(this.unit.shadow);
	}

	@Test
	void theGroundTextureIsLaidUnderTheUnitAndTakenAway() {
		assertNull(this.unit.uberSplat);
		set("uubs", "HMED");
		assertEquals(this.unit.location[0] - 110, place(this.unit.uberSplat)[0], 0.01f);
		set("uubs", "_");
		assertNull(this.unit.uberSplat);
		set("uubs", "HMED");
		assertNotNull(this.unit.uberSplat);
	}

	@Test
	void theSelectionCircleHasTheGivenSize() {
		final float before = this.other.getSelectionScale();
		set("ussc", 2.5f);
		assertEquals(2.5f * this.map.selectionCircleScaleFactor, this.unit.getSelectionScale(), 0.01f);
		assertEquals(before, this.other.getSelectionScale());
	}

	@Test
	void theValuesStayWithTheSkinAndGoWithTheType() {
		final CUnit simulated = this.unit.getSimulationUnit();
		this.map.unitToRenderPeer.put(simulated, this.unit);
		simulated.setScriptField(War3ID.fromString("ushw").getValue(), 300f);
		set("ushw", 300f);
		final War3MapRenderController controller = new War3MapRenderController(this.map);
		controller.unitUpdatedType(simulated, TYPE, true, change(simulated.getScriptFields()));
		assertEquals(300f, this.unit.getRenderShadowType().getWidth());
		controller.unitUpdatedType(simulated, TYPE, true, change(null));
		assertNull(this.unit.getRenderShadowType());
	}

	private static WorldPeerData.TypeChange change(
			final Map<Integer, Object> fields) {
		return new WorldPeerData.TypeChange(null, 0, -1, 100, 100, 0, 0,
				false, null, null, null, fields, null, null);
	}

	@Test
	void aUnitLeansNoFurtherThanItWasGiven() {
		final float[] corners = (float[]) TestObjects.get(this.map.terrain, "groundCornerHeights");
		final int columns = (int) TestObjects.get(this.map.terrain, "columns");
		for (int i = 0; i < corners.length; i++) {
			corners[i] += (i % columns) * 0.5f;
		}
		set("uerd", 20f);
		draw();
		assertEquals(1, up(this.unit), 0.001f);
		set("umxp", 10f);
		set("umxr", 10f);
		draw();
		assertEquals(Math.cos(Math.toRadians(10)), up(this.unit), 0.003f);
	}

	private void draw() {
		this.unit.updateAnimations(this.map);
	}

	private static float up(final RenderUnit unit) {
		return new Quaternion(unit.instance.localRotation).transform(new Vector3(0, 0, 1)).z;
	}

	@Test
	void aLoadedGameShowsThem() {
		final CUnit simulated = this.unit.getSimulationUnit();
		TestObjects.set(simulated, "typeId", TYPE);
		simulated.setScriptField(War3ID.fromString("ushw").getValue(), 300f);
		simulated.setScriptField(War3ID.fromString("uubs").getValue(), "HMED");
		MapViewerUnits.createRenderUnitForSavedGame(this.map, simulated);
		final RenderUnit loaded = this.map.unitToRenderPeer.get(simulated);
		assertEquals(300f, loaded.getRenderShadowType().getWidth());
		assertNotNull(loaded.shadow);
		assertNotNull(loaded.uberSplat);
	}

	@Test
	void theBlendTimeOfAScriptIsInSeconds() {
		this.unit.setScriptBlendTime(0.25f);
		assertEquals(250f, this.unit.instance.getBlendTime());
		final CUnit simulated = this.unit.getSimulationUnit();
		TestObjects.set(simulated, "typeId", TYPE);
		simulated.setScriptBlendTime(0.25f);
		MapViewerUnits.createRenderUnitForSavedGame(this.map, simulated);
		assertEquals(250f, this.map.unitToRenderPeer.get(simulated).instance.getBlendTime());
	}
}
