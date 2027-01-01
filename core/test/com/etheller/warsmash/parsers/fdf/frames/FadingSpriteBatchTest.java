package com.etheller.warsmash.parsers.fdf.frames;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Mesh.VertexDataType;
import com.badlogic.gdx.graphics.Texture;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.TestObjects;

/** What the drawing of the interface sends to the graphics chip. */
class FadingSpriteBatchTest {
	private static final int INDICES = 1000 * 6;

	private final List<Integer> sentIndices = new ArrayList<>();
	private final List<String> draws = new ArrayList<>();
	private int lastIndex;
	private Runnable restoreDriver;

	@BeforeEach
	void install() {
		this.restoreDriver = new NoDrawing() {
			@Override
			public void glBufferData(final int target, final int size, final Buffer data, final int usage) {
				sent(target, size, data);
				super.glBufferData(target, size, data, usage);
			}

			@Override
			public void glBufferSubData(final int target, final int offset, final int size, final Buffer data) {
				sent(target, size, data);
				super.glBufferSubData(target, offset, size, data);
			}

			@Override
			public void glDrawElements(final int mode, final int count, final int type, final int indices) {
				FadingSpriteBatchTest.this.draws.add(count + " from " + indices);
			}
		}.install();
	}

	private void sent(final int target, final int size, final Buffer data) {
		if ((target == GL20.GL_ELEMENT_ARRAY_BUFFER) && (data != null)) {
			this.sentIndices.add(size / 2);
			this.lastIndex = ((ByteBuffer) data).asShortBuffer().get((size / 2) - 2);
		}
	}

	@AfterEach
	void restore() {
		this.restoreDriver.run();
	}

	/** Which corners make a sprite never changes. */
	@Test
	void theCornersOfTheSpritesAreSentOnce() {
		for (final VertexDataType kind : new VertexDataType[] { VertexDataType.VertexBufferObject,
				VertexDataType.VertexBufferObjectWithVAO }) {
			this.sentIndices.clear();
			this.draws.clear();
			final FadingSpriteBatch batch = new FadingSpriteBatch(kind);
			final Texture picture = TestObjects.allocate(Texture.class);
			for (final int sprites : new int[] { 3, 1000, 1 }) {
				batch.begin();
				for (int i = 0; i < sprites; i++) {
					batch.draw(picture, i, 0, 10, 10);
				}
				batch.end();
			}
			assertEquals(Arrays.asList("18 from 0", "6000 from 0", "6 from 0"), this.draws);
			// the first six are those of the batch it extends, which draws nothing
			assertEquals(Arrays.asList(6, INDICES), this.sentIndices);
			assertEquals((999 * 4) + 3, this.lastIndex, "the last corner but one of the last sprite");
			batch.dispose();
		}
	}
}
