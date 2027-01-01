package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The lips of a cliff keep the model's normals, which darkens the edge away from the sun; only HD levels them. */
class CliffLightTest {
	@Test
	void theSlopeAtTheEdgeOfTheMapIsReadInsideTheMap() {
		for (final String vert : new String[] { TerrainShaders.Cliffs.vert(), TerrainShaders.Terrain.vert() }) {
			assertFalse(vert.contains("texelFetch(height_texture, height_pos"));
			assertEquals(5, vert.split("clamp\\(height_pos [-+] off\\.[xz][yz], ivec2\\(0\\), last\\)").length);
			assertTrue(vert.contains("ivec2 last = textureSize(height_texture, 0) - 1;"));
		}
	}

	@Test
	void onlyTheReforgedGroundLevelsTheCliffLips() {
		final String vert = TerrainShaders.Cliffs.vert();
		assertTrue(vert.contains("uniform float u_tileLips;"));
		assertTrue(vert.contains("if (u_tileLips > 0.5 && (vUV.y >= 0.5"));
	}
}