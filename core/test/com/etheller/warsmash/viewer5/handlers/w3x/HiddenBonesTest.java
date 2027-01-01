package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.GenericNode;
import com.etheller.warsmash.viewer5.SkeletalNode;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.SequenceLoopMode;
import com.hiveworkshop.rms.parsers.mdlx.AnimationMap;
import com.hiveworkshop.rms.parsers.mdlx.InterpolationType;
import com.hiveworkshop.rms.parsers.mdlx.MdlxBone;
import com.hiveworkshop.rms.parsers.mdlx.MdlxGeoset;
import com.hiveworkshop.rms.parsers.mdlx.MdlxGeosetAnimation;
import com.hiveworkshop.rms.parsers.mdlx.MdlxLayer;
import com.hiveworkshop.rms.parsers.mdlx.MdlxMaterial;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxTexture;
import com.hiveworkshop.rms.parsers.mdlx.timeline.MdlxFloatArrayTimeline;
import com.hiveworkshop.rms.parsers.mdlx.timeline.MdlxFloatTimeline;

/** The mesh on a hidden bone is drawn together where the nearest shown node above the bone carries its pivot. */
class HiddenBonesTest extends WorldFrameRig {
	private static final int BONES = 9;

	private static MdlxBone bone(final MdlxModel file, final int parent) {
		final MdlxBone bone = new MdlxBone();
		final int id = file.getBones().size();
		bone.setName("Bone" + id);
		bone.setObjectId(id);
		bone.setParentId(parent);
		file.getBones().add(bone);
		file.getPivotPoints().add(new float[] { id * 3, 5, id * 7 });
		return bone;
	}

	private static void turn(final MdlxBone bone) {
		final MdlxFloatArrayTimeline turning = new MdlxFloatArrayTimeline(4);
		turning.name = AnimationMap.KGRT.getWar3id();
		turning.interpolationType = InterpolationType.LINEAR;
		turning.frames = new long[] { 0, 500, 1000 };
		turning.values = new float[][] { { 0, 0, 0, 1 }, { 0, 0.6f, 0, 0.8f }, { 0, 0, 0, 1 } };
		bone.timelines.add(turning);
	}

	/** A bone whose geoset is seen in the times between. */
	private static void showIn(final MdlxModel file, final MdlxBone bone, final long... changes) {
		final int geoset = file.getGeosets().size();
		final MdlxGeoset mesh = new MdlxGeoset();
		mesh.setVertices(new float[] { 0, 0, 0, 50, 0, 0, 0, 0, 50 });
		mesh.setNormals(new float[9]);
		mesh.setFaces(new short[] { 0, 1, 2 });
		mesh.setFaceTypeGroups(new long[] { 4 });
		mesh.setFaceGroups(new long[] { 3 });
		mesh.setVertexGroups(new short[3]);
		mesh.setMatrixGroups(new long[] { 1 });
		mesh.setMatrixIndices(new long[] { file.getBones().size() - 1 });
		mesh.setUvSets(new float[][] { new float[6] });
		file.getGeosets().add(mesh);
		final MdlxFloatTimeline alpha = new MdlxFloatTimeline();
		alpha.name = AnimationMap.KGAO.getWar3id();
		alpha.interpolationType = InterpolationType.DONT_INTERP;
		alpha.frames = changes;
		alpha.values = new float[changes.length][];
		for (int i = 0; i < changes.length; i++) {
			alpha.values[i] = new float[] { i % 2 };
		}
		final MdlxGeosetAnimation shows = new MdlxGeosetAnimation();
		shows.setGeosetId(geoset);
		shows.timelines.add(alpha);
		file.getGeosetAnimations().add(shows);
		bone.setGeosetId(geoset);
		bone.setGeosetAnimationId(geoset);
	}

	/**
	 * A turning bone (0) with a chain of three that hide at times of their own (1 to 3) and one without a
	 * time of its own at its end (4), a hiding one on no node but the model with one on it (5, 6), and two bones that stay (7, 8).
	 */
	private MdxModel model() throws Exception {
		final MdlxModel file = new MdlxModel();
		file.getSequences().add(sequence("Stand", 0));
		final MdlxTexture texture = new MdlxTexture();
		texture.setPath("skin.blp");
		file.getTextures().add(texture);
		final MdlxLayer layer = new MdlxLayer();
		layer.setTextureId(0);
		final MdlxMaterial material = new MdlxMaterial();
		material.getLayers().add(layer);
		file.getMaterials().add(material);
		turn(bone(file, -1));
		showIn(file, bone(file, 0), 0, 400, 700);
		showIn(file, bone(file, 1), 0, 300, 500, 600);
		showIn(file, bone(file, 2), 0, 200, 800);
		bone(file, 3);
		showIn(file, bone(file, -1), 0, 450, 900);
		turn(bone(file, 5));
		bone(file, 0);
		bone(file, 7);
		return build(file);
	}

	private MdxComplexInstance raise(final MdxModel model) {
		final MdxComplexInstance instance = (MdxComplexInstance) model.addInstance();
		instance.setLocation(40, 30, 20);
		instance.setLocalRotation(new Quaternion(new Vector3(0, 0, 1), 40));
		instance.setSequenceLoopMode(SequenceLoopMode.ALWAYS_LOOP);
		instance.setSequence(0);
		instance.setScene(this.map.worldScene);
		return instance;
	}

	private static float[] drawnWith(final MdxComplexInstance instance) {
		return (float[]) TestObjects.call(instance, "boneMatrices", new Class<?>[] { int.class },
				BONES * SkeletalNode.MATRIX_STRIDE);
	}

	/** Worked out bone by bone from the nodes above it. */
	private static float[] expected(final MdxComplexInstance instance) {
		final float[] matrices = new float[BONES * SkeletalNode.MATRIX_STRIDE];
		for (int i = 0; i < BONES; i++) {
			final SkeletalNode node = instance.nodes[i];
			final Matrix4 matrix = new Matrix4();
			if (node.visible) {
				node.getWorldMatrix(matrix);
			}
			else {
				GenericNode carrier = node.parent;
				while ((carrier != instance) && !carrier.visible) {
					carrier = ((SkeletalNode) carrier).parent;
				}
				final Vector3 at = new Vector3(node.pivot).mul(carrier.getWorldMatrix(new Matrix4()));
				Arrays.fill(matrix.val, 0);
				matrix.val[Matrix4.M03] = at.x;
				matrix.val[Matrix4.M13] = at.y;
				matrix.val[Matrix4.M23] = at.z;
				matrix.val[Matrix4.M33] = 1;
			}
			System.arraycopy(matrix.val, 0, matrices, i * SkeletalNode.MATRIX_STRIDE, SkeletalNode.MATRIX_STRIDE);
		}
		return matrices;
	}

	@Test
	void hiddenBonesLieAtTheNearestShownNodeAboveThem() throws Exception {
		final MdxModel model = model();
		final MdxComplexInstance instance = raise(model);
		boolean wholeChain = false;
		int kinds = 0;
		for (int frame = 0; frame < 300; frame++) {
			if (frame == 100) {
				instance.setLocation(-7, 8, 9);
			}
			this.map.frame++;
			this.map.worldScene.update(1 / 60f);
			int hidden = 0;
			for (int i = 1; i < 4; i++) {
				hidden |= instance.nodes[i].visible ? 0 : 1 << i;
			}
			kinds |= 1 << (hidden >> 1);
			wholeChain |= !instance.nodes[1].visible && !instance.nodes[2].visible && !instance.nodes[3].visible;
			assertArrayEquals(expected(instance), Arrays.copyOf(drawnWith(instance),
					BONES * SkeletalNode.MATRIX_STRIDE), "frame " + frame);
		}
		assertTrue(wholeChain, "the three hide together");
		assertTrue(Integer.bitCount(kinds) > 2, "kinds " + Integer.toBinaryString(kinds));
	}
}
