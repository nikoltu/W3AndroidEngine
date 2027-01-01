package com.etheller.warsmash.viewer5;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.utils.BufferUtils;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.ArgbImage;

/** The pixels of an uncompressed picture wait for the graphics card outside the Java heap and go once it has them. */
class PlainPictureUploadTest {
	private static final class TestViewer extends ModelViewer {
		private TestViewer() {
			super(null, null);
		}

		@Override
		public SceneLightManager createLightManager(final boolean simple) {
			return null;
		}
	}

	private static final class Picture extends RawOpenGLTextureResource {
		private Picture(final ModelViewer viewer) {
			super(viewer, ".tga", null, "a.tga", null);
		}

		@Override
		protected void load(final InputStream src, final Object options) {
		}

		@Override
		protected void lateLoad() {
		}
	}

	@Test
	void theUploadedPixelsAreFreedAtOnce() {
		GdxNativesLoader.load();
		final GL20 glBefore = Gdx.gl;
		final Application appBefore = Gdx.app;
		final byte[] uploaded = new byte[8];
		final int[] outside = new int[1];
		final int before = BufferUtils.getAllocatedBytesUnsafe();
		Gdx.app = (Application) Proxy.newProxyInstance(Application.class.getClassLoader(),
				new Class<?>[] { Application.class }, (proxy, method, args) -> method.getName().equals("getType")
						? Application.ApplicationType.Android : null);
		Gdx.gl = (GL30) Proxy.newProxyInstance(GL30.class.getClassLoader(), new Class<?>[] { GL30.class },
				(proxy, method, args) -> {
					if (method.getName().equals("glTexImage2D")) {
						outside[0] = BufferUtils.getAllocatedBytesUnsafe() - before;
						((ByteBuffer) args[8]).duplicate().get(uploaded);
					}
					return method.getReturnType() == int.class ? 1 : null;
				});
		try {
			final ModelViewer viewer = TestObjects.allocate(TestViewer.class);
			viewer.gl = Gdx.gl;
			final Picture picture = new Picture(viewer);
			picture.update(new ArgbImage(2, 1, new int[] { 0x01020304, 0x05060708 }), false);
			assertEquals(2, picture.getWidth());
		}
		finally {
			Gdx.gl = glBefore;
			Gdx.app = appBefore;
		}
		assertArrayEquals(new byte[] { 2, 3, 4, 1, 6, 7, 8, 5 }, uploaded);
		assertTrue(outside[0] >= 8, "outside the heap: " + outside[0]);
		assertEquals(before, BufferUtils.getAllocatedBytesUnsafe());
	}
}
