package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.lang.reflect.Proxy;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.viewer5.Texture;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;

/** Blight that reaches a tree in play shows on it with every set of graphics. */
class BlightedTreeTest extends WorldFrameRig {
	private static final int TEXTURE = 31;

	@Test
	void aTreeOfTheHdGraphicsTurnsDark() throws Exception {
		final MdlxModel file = new MdlxModel();
		file.getSequences().add(sequence("Stand", 0));
		final MdxModel model = build(file);
		model.hd = true;
		final CPlayerFogOfWar fog = this.map.simulation.getPlayer(0).getFogOfWar();
		fog.revealAll();
		TestObjects.set(this.map, "observerFogOfWar", fog);
		TestObjects.set(this.map, "dataSource", Proxy.newProxyInstance(DataSource.class.getClassLoader(),
				new Class<?>[] { DataSource.class }, (proxy, method, args) -> {
					if (method.getReturnType() == boolean.class) {
						return args[0].toString().contains("Blight");
					}
					return method.getReturnType() == int.class ? (Object) 0 : null;
				}));
		if (this.map.getDynamicShadowManager() == null) {
			TestObjects.set(this.map, "dynamicShadowManager", TestObjects.allocate(DynamicShadowManager.class));
		}
		final CDestructable tree = TestObjects.allocate(CDestructable.class);
		TestObjects.set(tree, "life", 50f);
		TestObjects.set(tree, "maxLifeOverride", 50f);
		final RenderDestructable shown = new RenderDestructable(this.map, model, model,
				new Element("LTlt", new DataTable(null)), new float[] { 100, 100, 0 }, new float[] { 1, 1, 1 }, 0, 1, 0, 0,
				50, null, null, false, true, tree, 0);
		TestObjects.set(shown, "replaceableTextureId", TEXTURE);
		TestObjects.set(shown, "replaceableTextureFile", "Trees\\Ashen.blp");
		shown.getInstance().loadNow();
		TestObjects.set(tree, "blighted", true);
		shown.updateAnimations(this.map);
		assertEquals("Trees\\AshenBlight.blp", file(shown, "replaceableTextures"));
		assertEquals("Trees\\AshenBlight_diffuse.dds", file(shown, "replaceableTextures_diffuse"));
	}

	private static String file(final RenderDestructable shown, final String textures) {
		final Texture texture = ((Texture[]) TestObjects.get(shown.getInstance(), textures))[TEXTURE];
		assertNotNull(texture);
		return texture.fetchUrl;
	}
}
