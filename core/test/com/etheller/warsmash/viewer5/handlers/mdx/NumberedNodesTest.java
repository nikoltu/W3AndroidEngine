package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.hiveworkshop.rms.parsers.mdlx.InterpolationType;
import com.hiveworkshop.rms.parsers.mdlx.MdlxBone;
import com.hiveworkshop.rms.parsers.mdlx.MdlxGenericObject;
import com.hiveworkshop.rms.parsers.mdlx.MdlxGeoset;
import com.hiveworkshop.rms.parsers.mdlx.MdlxHelper;
import com.hiveworkshop.rms.parsers.mdlx.MdlxLayer;
import com.hiveworkshop.rms.parsers.mdlx.MdlxMaterial;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxSequence;
import com.hiveworkshop.rms.parsers.mdlx.MdlxTexture;
import com.hiveworkshop.rms.parsers.mdlx.timeline.MdlxFloatArrayTimeline;

/** The vertices of a mesh move with the nodes whose numbers the file gives them, however its nodes are numbered. */
class NumberedNodesTest {
	private static MdlxGeoset triangle() {
		final MdlxGeoset geoset = new MdlxGeoset();
		geoset.vertices = new float[] { 0, 0, 0, 10, 0, 0, 0, 10, 0 };
		geoset.normals = new float[] { 0, 0, 1, 0, 0, 1, 0, 0, 1 };
		geoset.faceTypeGroups = new long[] { 4 };
		geoset.faceGroups = new long[] { 3 };
		geoset.faces = new short[] { 0, 1, 2 };
		geoset.vertexGroups = new short[3];
		geoset.matrixGroups = new long[] { 1 };
		geoset.matrixIndices = new long[] { 0 };
		geoset.uvSets = new float[][] { new float[6] };
		return geoset;
	}

	private static <T extends MdlxGenericObject> T node(final T node, final int number, final int parent,
			final float height) {
		node.name = "Node" + number;
		node.objectId = number;
		node.parentId = parent;
		final MdlxFloatArrayTimeline raised = new MdlxFloatArrayTimeline(3);
		raised.name = War3ID.fromString("KGTR");
		raised.interpolationType = InterpolationType.DONT_INTERP;
		raised.frames = new long[] { 0 };
		raised.values = new float[][] { { 0, 0, height } };
		node.timelines.add(raised);
		return node;
	}

	private static MdlxModel model() {
		final MdlxModel model = new MdlxModel();
		model.version = 800;
		model.name = "Numbered";
		final MdlxSequence stand = new MdlxSequence();
		stand.name = "Stand";
		stand.interval = new long[] { 0, 1000 };
		model.sequences.add(stand);
		final MdlxTexture texture = new MdlxTexture();
		texture.path = "Textures\\Missing.blp";
		model.textures.add(texture);
		final MdlxMaterial material = new MdlxMaterial();
		final MdlxLayer layer = new MdlxLayer();
		layer.textureId = 0;
		material.layers.add(layer);
		model.materials.add(material);
		for (int i = 0; i < 4; i++) {
			model.pivotPoints.add(new float[3]);
		}
		return model;
	}

	private static float height(final MdlxModel file, final long node) {
		file.geosets.add(triangle());
		file.geosets.get(0).matrixIndices[0] = node;
		final ByteBuffer saved = file.saveMdx();
		saved.rewind();
		final byte[] bytes = new byte[saved.remaining()];
		saved.get(bytes);
		file.geosets.clear();
		try (ModelBench bench = new ModelBench()) {
			final MdxModel model = bench.load("Numbered.mdx", bytes);
			assertTrue(model.bones.stream().anyMatch(bone -> bone.objectId == node), "only bones are drawn with");
			final float[] points = ModelTop.standingPoints(model, 0);
			return points[2];
		}
	}

	@Test
	void aHelperNumberedBetweenTheBones() {
		final MdlxModel file = model();
		file.bones.add(node(new MdlxBone(), 0, -1, 10));
		file.helpers.add(node(new MdlxHelper(), 1, 0, 100));
		file.bones.add(node(new MdlxBone(), 2, 1, 1000));
		file.bones.add(node(new MdlxBone(), 3, -1, 7));
		assertEquals(10, height(file, 0));
		assertEquals(1110, height(file, 2));
		assertEquals(7, height(file, 3));
	}

	@Test
	void verticesOnAHelper() {
		final MdlxModel file = model();
		file.bones.add(node(new MdlxBone(), 0, -1, 10));
		file.bones.add(node(new MdlxBone(), 1, 2, 1000));
		file.helpers.add(node(new MdlxHelper(), 2, 0, 100));
		assertEquals(110, height(file, 2));
		assertEquals(1110, height(file, 1));
	}
}
