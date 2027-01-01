package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderItem;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderItemType;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderItemTypeData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItemType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;

/** What a script gave a destructable or an item shows on its model, in a loaded game too. */
class ScriptLooksShownTest extends WorldFrameRig {
	private static final War3ID SWORD = War3ID.fromString("xi01");
	private static final War3ID SHIELD = War3ID.fromString("xi02");

	private MdxModel sword;
	private MdxModel shield;

	@BeforeEach
	void models() throws Exception {
		this.sword = model();
		this.shield = model();
		TestObjects.set(this.map, "observerFogOfWar", this.map.simulation.getPlayer(0).getFogOfWar());
		if (this.map.getDynamicShadowManager() == null) {
			TestObjects.set(this.map, "dynamicShadowManager", TestObjects.allocate(DynamicShadowManager.class));
		}
		final RenderItemTypeData types = TestObjects.allocate(RenderItemTypeData.class);
		final Map<War3ID, RenderItemType> known = new HashMap<>();
		known.put(SWORD, new RenderItemType(this.sword, this.sword, null, new Vector3(1, 1, 1), 1));
		known.put(SHIELD, new RenderItemType(this.shield, this.shield, null, new Vector3(0.5f, 1, 1), 2));
		TestObjects.set(types, "unitIdToTypeData", known);
		this.map.renderItemTypeData = types;
		TestObjects.set(this.map, "itemToRenderPeer", new HashMap<>());
	}

	private MdxModel model() throws Exception {
		final MdlxModel file = new MdlxModel();
		file.getSequences().add(sequence("Stand", 0));
		return build(file);
	}

	private MdxComplexInstance destructable(final float facing, final float roll, final float pitch) {
		final CDestructable destructable = TestObjects.allocate(CDestructable.class);
		final RenderDestructable shown = new RenderDestructable(this.map, this.sword, this.sword,
				new Element("LTba", new DataTable(null)), new float[] { 100, 100, 0 }, new float[] { 1, 1, 1 }, facing,
				1, 0, 0, 100, null, destructable, 0);
		destructable.setScriptTilt(roll, pitch);
		shown.showScriptTilt();
		return shown.getInstance();
	}

	private static Vector3 turned(final MdxComplexInstance instance, final Vector3 way) {
		return new Quaternion(instance.localRotation).transform(way);
	}

	private static void assertNear(final Vector3 expected, final Vector3 was) {
		assertArrayEquals(new float[] { expected.x, expected.y, expected.z }, new float[] { was.x, was.y, was.z },
				0.001f);
	}

	@Test
	void aDestructableStandsTilted() {
		assertNear(new Vector3(0, 0, 1), turned(destructable(0, 0, 0), new Vector3(0, 0, 1)));
		// a pitch lifts the front, a roll the left side
		assertNear(new Vector3(0.866f, 0, 0.5f), turned(destructable(0, 0, 30), new Vector3(1, 0, 0)));
		assertNear(new Vector3(0, 0.866f, 0.5f), turned(destructable(0, 30, 0), new Vector3(0, 1, 0)));
		// the front is where it faces
		assertNear(new Vector3(0, 0.866f, 0.5f), turned(destructable((float) Math.PI / 2, 0, 30), new Vector3(1, 0, 0)));
	}

	@Test
	void aDestructableIsTinted() {
		final Element row = new Element("LTba", new DataTable(null));
		row.setField("colorR", "255");
		row.setField("colorG", "102");
		row.setField("colorB", "51");
		final CDestructable destructable = TestObjects.allocate(CDestructable.class);
		final RenderDestructable shown = new RenderDestructable(this.map, this.sword, this.sword, row,
				new float[] { 100, 100, 0 }, new float[] { 1, 1, 1 }, 0, 1, 0, 0, 100, null, destructable, 0);
		// the tint the map gave the type
		assertArrayEquals(new float[] { 1, 0.4f, 0.2f, 1 }, shown.getInstance().vertexColor, 0.001f);
		// and the one of a script, which a loaded game gives again
		destructable.setScriptVertexColor(new float[] { 0.2f, 1, 0.4f, 0.6f });
		MapViewerUnits.applyScriptLooks(destructable, shown::setAnimationSpeed, shown::setPlayerColor,
				color -> shown.setScriptColor(color[0], color[1], color[2], color[3]), shown::setHidden);
		assertArrayEquals(new float[] { 0.2f, 1, 0.4f, 0.6f }, shown.getInstance().vertexColor, 0.001f);
	}

	private CItem item() {
		final CItem item = TestObjects.allocate(CItem.class);
		TestObjects.set(item, "typeId", SWORD);
		TestObjects.set(item, "itemType", TestObjects.allocate(CItemType.class));
		return item;
	}

	private MdxComplexInstance loaded(final CItem item) {
		MapViewerUnits.createRenderItemForSavedGame(this.map, item);
		final RenderItem peer = this.map.itemToRenderPeer.get(item);
		return peer.getInstance();
	}

	@Test
	void anItemOfALoadedGameShowsItsSkin() {
		final CItem plain = item();
		assertSame(this.sword, loaded(plain).model);

		final CItem skinned = item();
		skinned.setSkinId(SHIELD);
		assertSame(this.shield, loaded(skinned).model);

		final CItem painted = item();
		painted.setSkinId(SHIELD);
		TestObjects.set(painted, "tintOverride", new int[] { 51, 102, 255, 255 });
		painted.setModelScale(3);
		final MdxComplexInstance shown = loaded(painted);
		assertSame(this.shield, shown.model);
		assertArrayEquals(new float[] { 0.2f, 0.4f, 1, 1 }, shown.vertexColor, 0.001f);
		assertEquals(3f, shown.localScale.x, 0.001f);
	}

	@Test
	void anItemShowsTheModelAScriptGaveIt() throws Exception {
		final MdxModel bow = model();
		final DataTable rows = new DataTable(StringBundle.EMPTY);
		for (final War3ID type : new War3ID[] { SWORD, SHIELD }) {
			final Element row = new Element(type.asStringValue(), rows);
			for (final String color : new String[] { "colorR", "colorG", "colorB" }) {
				row.setField(color, "255");
			}
			row.setField("scale", "2");
			rows.put(type.asStringValue(), row);
		}
		final DataTable misc = new DataTable(StringBundle.EMPTY);
		misc.put("Misc", new Element("Misc", misc));
		final List<String> asked = new ArrayList<>();
		final MdxAssetLoader models = (MdxAssetLoader) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { MdxAssetLoader.class }, (proxy, method, args) -> {
					if (method.getReturnType() == boolean.class) {
						return false;
					}
					asked.add(String.valueOf(args[0]));
					return bow;
				});
		final RenderItemTypeData types = this.map.renderItemTypeData;
		TestObjects.set(types, "objectData", rows);
		TestObjects.set(types, "miscData", misc);
		TestObjects.set(types, "mapViewer", models);
		TestObjects.set(types, "dataSource", Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { DataSource.class }, (proxy, method, args) -> false));
		TestObjects.set(types, "shadowTextures", new HashMap<>());

		final CItem item = item();
		item.setSkinId(SHIELD);
		item.setModelScale(3);
		item.setScriptField(War3ID.fromString("ifil").getValue(), "Bow.mdl");
		final MdxComplexInstance shown = loaded(item);
		assertSame(bow, shown.model);
		assertEquals("Bow", asked.get(0));
		assertEquals(3f, shown.localScale.x, 0.001f);
		// a skin given later comes with its own
		item.clearModelOverride();
		assertSame(this.shield, loaded(item).model);
	}

	@Test
	void aUsedItemOfALoadedGameDoesNotDieAgain() {
		TestObjects.set(this.map, "observerFogOfWar", this.map.simulation.getPlayer(0).getFogOfWar());
		this.map.simulation.getPlayer(0).getFogOfWar().setVisible(this.map.simulation.getPathingGrid(), 0, 0,
				CFogState.VISIBLE);
		final CItem used = item();
		TestObjects.set(used, "life", 75f);
		loaded(used);
		this.map.itemToRenderPeer.get(used).updateAnimations(this.map);
		assertTrue(this.map.itemToRenderPeer.get(used).getInstance().shown());
		TestObjects.set(used, "life", 0f);
		loaded(used);
		this.map.itemToRenderPeer.get(used).updateAnimations(this.map);
		assertFalse(this.map.itemToRenderPeer.get(used).getInstance().shown());
	}
}
