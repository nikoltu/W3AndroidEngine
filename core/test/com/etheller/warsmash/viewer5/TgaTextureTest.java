package com.etheller.warsmash.viewer5;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.tga.TgaTexture;

/** A TGA picture follows the texture quality and is decoded by the helper thread where a BLP is. */
class TgaTextureTest {
	private static final class TestViewer extends ModelViewer {
		private boolean defers;
		private LongSupplier prepare;
		private BooleanSupplier finish;

		private TestViewer() {
			super(null, null);
		}

		@Override
		public SceneLightManager createLightManager(final boolean simple) {
			return null;
		}

		@Override
		public boolean deferTextureLoad(final LongSupplier prepare, final BooleanSupplier finish,
				final Runnable discard) {
			this.prepare = prepare;
			this.finish = finish;
			return this.defers;
		}
	}

	private GL20 before;
	private TestViewer viewer;
	private int uploads;
	private byte[] firstPixels;

	@BeforeEach
	void setUp() {
		this.before = Gdx.gl;
		Gdx.gl = (GL30) Proxy.newProxyInstance(GL30.class.getClassLoader(), new Class<?>[] { GL30.class },
				(proxy, method, args) -> {
					if (method.getName().equals("glTexImage2D")) {
						this.uploads++;
						this.firstPixels = new byte[8];
						((ByteBuffer) args[8]).duplicate().get(this.firstPixels);
					}
					return method.getReturnType() == int.class ? (Object) 1
							: method.getReturnType() == boolean.class ? (Object) false : null;
				});
		this.viewer = TestObjects.allocate(TestViewer.class);
		this.viewer.gl = Gdx.gl;
	}

	@AfterEach
	void tearDown() {
		Gdx.gl = this.before;
	}

	/** Columns of blue 10 and 30 in turn, from the top. */
	private static InputStream tga(final int width, final int height) {
		final byte[] file = new byte[18 + (width * height * 4)];
		file[2] = 2;
		file[12] = (byte) width;
		file[13] = (byte) (width >> 8);
		file[14] = (byte) height;
		file[15] = (byte) (height >> 8);
		file[16] = 32;
		file[17] = 0x28;
		for (int i = 0; i < (width * height); i++) {
			file[18 + (i * 4)] = (byte) ((i & 1) == 0 ? 10 : 30);
			file[18 + (i * 4) + 3] = (byte) 200;
		}
		return new ByteArrayInputStream(file);
	}

	private TgaTexture load(final int width, final int height) {
		final TgaTexture texture = new TgaTexture(this.viewer, null, ".tga", null, "a.tga");
		texture.loadData(tga(width, height), null);
		return texture;
	}

	@Test
	void theFullQualityLeavesThePictureAsItIs() {
		final TgaTexture texture = load(512, 256);
		assertEquals(512, texture.getWidth());
		assertArrayEquals(new byte[] { 0, 0, 10, (byte) 200, 0, 0, 30, (byte) 200 }, this.firstPixels);
	}

	@Test
	void aLowerQualityHalvesItAsItDoesABlp() {
		TestObjects.set(this.viewer, "textureSkippedLevels", 1);
		final TgaTexture texture = load(512, 256);
		assertEquals(256, texture.getWidth());
		assertEquals(128, texture.getHeight());
		assertArrayEquals(new byte[] { 0, 0, 20, (byte) 200, 0, 0, 20, (byte) 200 }, this.firstPixels);
		assertEquals(64, load(64, 64).getWidth(), "an icon stays");
	}

	@Test
	void theSizeLimitHolds() {
		TestObjects.set(this.viewer, "textureSizeLimit", 128);
		final TgaTexture texture = load(1000, 300);
		assertEquals(125, texture.getWidth());
		assertEquals(37, texture.getHeight());
	}

	@Test
	void theHelperDecodesAndTheGameThreadUploads() {
		this.viewer.defers = true;
		final TgaTexture texture = load(256, 256);
		assertTrue(texture.isPending());
		assertEquals(0, this.uploads);
		assertEquals(256 * 256 * 4, this.viewer.prepare.getAsLong());
		assertEquals(0, this.uploads);
		assertTrue(this.viewer.finish.getAsBoolean());
		assertFalse(texture.isPending());
		assertEquals(1, this.uploads);
		assertEquals(256, texture.getWidth());
	}
}
