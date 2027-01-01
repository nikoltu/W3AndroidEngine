package com.etheller.warsmash.viewer5;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;

/** What the log tells of the graphics memory a map takes. */
class GraphicsMemoryTest {
	private Runnable restoreDriver;
	private TestViewer viewer;

	private static final class TestViewer extends ModelViewer {
		TestViewer() {
			super(null, null);
		}

		@Override
		public SceneLightManager createLightManager(final boolean simple) {
			return null;
		}
	}

	private static final class TestTexture extends RawOpenGLTextureResource {
		TestTexture(final ModelViewer viewer, final String name) {
			super(viewer, ".tga", null, name, null);
			this.ok = true;
		}

		@Override
		protected void load(final InputStream src, final Object options) {
		}

		@Override
		protected void lateLoad() {
		}
	}

	@BeforeEach
	void aViewer() {
		this.restoreDriver = new NoDrawing().install();
		this.viewer = TestObjects.allocate(TestViewer.class);
		this.viewer.gl = Gdx.gl;
		this.viewer.resources = new ArrayList<>();
	}

	@AfterEach
	void restore() {
		this.restoreDriver.run();
	}

	private TestTexture texture(final String name, final int side) {
		final TestTexture texture = new TestTexture(this.viewer, name);
		texture.update(side, side, ByteBuffer.allocateDirect(side * side * 4).order(ByteOrder.nativeOrder()), false);
		this.viewer.resources.add(texture);
		return texture;
	}

	@Test
	void whatIsHeldShownAndLetGoIsToldWithWhatSmallerTexturesWouldTake() {
		final TestTexture shown = texture("shown.tga", 2048);
		texture("unshown.tga", 1024);
		final MdxModel model = TestObjects.allocate(MdxModel.class);
		model.meshBytes = 3 << 20;
		this.viewer.resources.add(model);
		this.viewer.frame = 2000;
		shown.markDrawn();
		assertEquals("Graphics memory, estimated: 28.0 MB; model textures 20.0 MB in 2 (4.0 MB not shown lately, 0 let go, "
				+ "budget none), meshes 3.0 MB, ground 5.0 MB; textures up to 1024: 8.0 MB; textures up to 512: 2.0 MB",
				this.viewer.describeGraphicsMemory(5 << 20));
	}

	@Test
	void whatWasLetGoTakesNothing() {
		final TestTexture texture = texture("gone.tga", 1024);
		this.viewer.setTextureBudget(192L << 20);
		texture.evict();
		final String text = this.viewer.describeGraphicsMemory(0);
		assertTrue(text.contains("model textures 0.0 MB in 1 (0.0 MB not shown lately, 1 let go, budget 192.0 MB)"), text);
		assertFalse(text.contains("512"), text);
	}
}
