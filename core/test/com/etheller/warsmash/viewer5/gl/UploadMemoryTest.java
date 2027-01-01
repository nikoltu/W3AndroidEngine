package com.etheller.warsmash.viewer5.gl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.nio.Buffer;
import java.nio.FloatBuffer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Application.ApplicationType;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.utils.BufferUtils;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.etheller.warsmash.testing.NoDrawing;

/** On a phone a direct buffer is an array in the Java heap: what the frames are sent from is kept outside of it. */
class UploadMemoryTest {
	private static final int ROW_BYTES = BoneAtlas.WIDTH * 16;

	private Application app;
	private int before;

	@BeforeEach
	void onAPhone() {
		GdxNativesLoader.load();
		this.app = Gdx.app;
		Gdx.app = (Application) Proxy.newProxyInstance(Application.class.getClassLoader(),
				new Class<?>[] { Application.class },
				(proxy, method, args) -> method.getName().equals("getType") ? ApplicationType.Android : null);
		this.before = BufferUtils.getAllocatedBytesUnsafe();
	}

	@AfterEach
	void offThePhone() {
		Gdx.app = this.app;
	}

	private int outside() {
		return BufferUtils.getAllocatedBytesUnsafe() - this.before;
	}

	@Test
	void theBonesOfAFrameAreSentFromOutsideTheHeapAndOnlyOnce() {
		final BoneAtlas atlas = new BoneAtlas(new NoDrawing());
		final BoneAtlas.Place place = new BoneAtlas.Place(atlas);
		for (int rows = 1; rows <= 64; rows *= 2) {
			final float[] matrices = new float[rows * BoneAtlas.WIDTH * 4];
			atlas.begin();
			assertTrue(!atlas.keeps(place, matrices.length, true));
			atlas.add(place, matrices);
			atlas.upload();
			assertEquals(rows * ROW_BYTES, outside());
		}
		atlas.dispose();
		assertEquals(0, outside());
	}

	@Test
	void aBufferThatGrowsLetsGoOfTheSmallerOne() {
		final ClientBuffer buffer = new ClientBuffer(new NoDrawing());
		buffer.reserve(1000);
		buffer.reserve(100000);
		assertEquals(100000, outside());
		buffer.staging[24999] = 3f;
		buffer.commitStaging(25000);
		assertEquals(3f, buffer.floatView.get(24999));
	}

	@Test
	void aNewTextureIsMadeOfZeros() {
		final int[] made = new int[1];
		new DataTexture(new NoDrawing() {
			@Override
			public void glTexImage2D(final int target, final int level, final int internalformat, final int width,
					final int height, final int border, final int format, final int type, final Buffer pixels) {
				assertEquals(width * height * 4, pixels.remaining());
				final FloatBuffer floats = (FloatBuffer) pixels;
				while (floats.hasRemaining()) {
					assertEquals(0f, floats.get());
				}
				made[0]++;
			}
		}, 4, 1000, 3);
		assertEquals(1, made[0]);
		assertEquals(0, outside());
	}
}
