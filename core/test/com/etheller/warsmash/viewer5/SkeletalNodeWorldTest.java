package com.etheller.warsmash.viewer5;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Random;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.util.RenderMathUtils;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxNode;

class SkeletalNodeWorldTest {
	private static void assertSameBits(final float expected, final float actual, final String what) {
		assertEquals(Float.floatToIntBits(expected), Float.floatToIntBits(actual), what);
	}

	@Test
	void matrixProductIsBitIdenticalToMatrix4Mul() {
		final Random random = new Random(11);
		final float[] a = new float[20];
		final float[] b = new float[20];
		final float[] out = new float[20];
		for (int round = 0; round < 2000; round++) {
			for (int i = 0; i < 20; i++) {
				a[i] = (random.nextFloat() - 0.5f) * 300;
				b[i] = (random.nextFloat() - 0.5f) * 3;
			}
			final Matrix4 expected = new Matrix4();
			System.arraycopy(a, 2, expected.val, 0, 16);
			final Matrix4 right = new Matrix4();
			System.arraycopy(b, 3, right.val, 0, 16);
			expected.mul(right);
			RenderMathUtils.mulMatrices(a, 2, b, 3, out, 1);
			for (int i = 0; i < 16; i++) {
				assertSameBits(expected.val[i], out[1 + i], "element " + i);
			}
		}
	}

	@Test
	void chainOfNodesGetsTheWorldTransformTheOldWayWorkedItOut() {
		final Random random = new Random(5);
		final int count = 12;
		final float[] matrices = new float[count * SkeletalNode.MATRIX_STRIDE];
		final float[] extras = new float[count * SkeletalNode.EXTRA_STRIDE];
		final MdxNode[] nodes = new MdxNode[count];
		for (int i = 0; i < count; i++) {
			nodes[i] = new MdxNode(matrices, i * SkeletalNode.MATRIX_STRIDE, extras, i * SkeletalNode.EXTRA_STRIDE);
		}
		final MdxNode root = new MdxNode(new float[16], 0, new float[7], 0);
		final Matrix4[] worlds = new Matrix4[count];
		final Quaternion[] rotations = new Quaternion[count];
		final Vector3[] scales = new Vector3[count];
		final Matrix4 local = new Matrix4();
		for (int i = 0; i < count; i++) {
			// a tree: node i hangs on a node before it
			final int parentIndex = i == 0 ? -1 : random.nextInt(i);
			final SkeletalNode node = nodes[i];
			node.parent = parentIndex == -1 ? root : nodes[parentIndex];
			node.pivot = new Vector3(random.nextFloat() * 20, random.nextFloat() * 20, random.nextFloat() * 20);
			node.localLocation = new Vector3(random.nextFloat() * 50, random.nextFloat() * 50, random.nextFloat() * 50);
			node.localRotation = new Quaternion(random.nextFloat(), random.nextFloat(), random.nextFloat(),
					random.nextFloat()).nor();
			node.localScale = new Vector3(0.5f + random.nextFloat(), 0.5f + random.nextFloat(),
					0.5f + random.nextFloat());
			node.recalculateTransformation(null, Float.NaN, SceneUpdateWorkers.heaps());

			final Matrix4 parentWorld = parentIndex == -1 ? new Matrix4() : worlds[parentIndex];
			final Quaternion parentRotation = parentIndex == -1 ? new Quaternion(0, 0, 0, 1) : rotations[parentIndex];
			final Vector3 parentScale = parentIndex == -1 ? new Vector3(1, 1, 1) : scales[parentIndex];
			RenderMathUtils.fromRotationTranslationScaleOrigin(node.localRotation, node.localLocation,
					node.localScale, local, node.pivot);
			worlds[i] = new Matrix4(parentWorld).mul(local);
			rotations[i] = new Quaternion(parentRotation).mul(node.localRotation);
			scales[i] = new Vector3(parentScale.x * node.localScale.x, parentScale.y * node.localScale.y,
					parentScale.z * node.localScale.z);
			for (int k = 0; k < 16; k++) {
				assertSameBits(worlds[i].val[k], matrices[(i * SkeletalNode.MATRIX_STRIDE) + k], "matrix " + i + "/" + k);
			}
			assertSameBits(rotations[i].x, node.worldRotationX(), "rotation x " + i);
			assertSameBits(rotations[i].w, node.worldRotationW(), "rotation w " + i);
			assertSameBits(scales[i].x, node.worldScaleX(), "scale x " + i);
			assertSameBits(scales[i].z, node.worldScaleZ(), "scale z " + i);
		}
	}

	/** The short way for a node that takes all from its parent, and the general one, also below a mirrored or flat one. */
	@Test
	void mirroredAndFlatNodesStandAsTheGeneralWayPutsThem() {
		final Random random = new Random(8);
		for (int round = 0; round < 3000; round++) {
			final float[] matrices = new float[2 * SkeletalNode.MATRIX_STRIDE];
			final float[] extras = new float[2 * SkeletalNode.EXTRA_STRIDE];
			final MdxNode parent = new MdxNode(matrices, 0, extras, 0);
			parent.parent = new MdxNode(new float[16], 0, new float[7], 0);
			final MdxNode node = new MdxNode(matrices, SkeletalNode.MATRIX_STRIDE, extras, SkeletalNode.EXTRA_STRIDE);
			node.parent = parent;
			for (final MdxNode one : new MdxNode[] { parent, node }) {
				one.pivot = new Vector3(random.nextFloat() * 20, random.nextFloat() * 20, 0);
				one.localLocation = new Vector3(random.nextFloat() * 50, 0, random.nextFloat() * -50);
				one.localRotation = new Quaternion(random.nextFloat() - 0.5f, random.nextFloat() - 0.5f,
						random.nextFloat() - 0.5f, random.nextFloat() - 0.5f).nor();
				one.localScale = new Vector3(random.nextInt(3) - 1, (random.nextFloat() * 2) - 1, 1);
				one.recalculateTransformation(null, 0, SceneUpdateWorkers.heaps());
			}
			final Matrix4 local = new Matrix4();
			RenderMathUtils.fromRotationTranslationScaleOrigin(node.localRotation, node.localLocation, node.localScale,
					local, node.pivot);
			final Matrix4 world = parent.getWorldMatrix(new Matrix4()).mul(local);
			for (int k = 0; k < 16; k++) {
				assertEquals(world.val[k], matrices[SkeletalNode.MATRIX_STRIDE + k], 0f, "matrix " + k);
			}
			final Quaternion rotation = parent.getWorldRotation(new Quaternion()).mul(node.localRotation);
			assertSameBits(rotation.x, node.worldRotationX(), "x");
			assertSameBits(rotation.y, node.worldRotationY(), "y");
			assertSameBits(rotation.z, node.worldRotationZ(), "z");
			assertSameBits(rotation.w, node.worldRotationW(), "w");
			final Vector3 scale = parent.getWorldScale(new Vector3());
			assertEquals(scale.x * node.localScale.x, node.worldScaleX(), 0f);
			assertEquals(scale.y * node.localScale.y, node.worldScaleY(), 0f);
			assertEquals(scale.z * node.localScale.z, node.worldScaleZ(), 0f);
		}
	}
}
