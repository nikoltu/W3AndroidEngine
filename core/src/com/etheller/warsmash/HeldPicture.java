package com.etheller.warsmash;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.GLOnlyTextureData;
import com.badlogic.gdx.math.Matrix4;
import com.etheller.warsmash.util.GraphicsContext;

/**
 * The last picture of a game while it skips ahead without drawing. The screen has two to four buffers which it shows in
 * turn, drawn into or not: left alone they show what each of them held before, one after the other.
 */
final class HeldPicture {
	private static final Matrix4 PROJECTION = new Matrix4().setToOrtho2D(0, 0, 1, 1);

	private Texture picture;
	private int generation;

	/** Whether there is a picture of this size in the graphics context of now. */
	boolean isTaken() {
		return (this.picture != null) && (this.generation == GraphicsContext.generation())
				&& (this.picture.getWidth() == Gdx.graphics.getBackBufferWidth())
				&& (this.picture.getHeight() == Gdx.graphics.getBackBufferHeight());
	}

	/** Keeps what has been drawn in this frame. */
	void take() {
		release();
		final int width = Gdx.graphics.getBackBufferWidth();
		final int height = Gdx.graphics.getBackBufferHeight();
		if ((width <= 0) || (height <= 0)) {
			return;
		}
		// RGB, as a copy into a format with alpha fails from a screen without it.
		this.picture = new Texture(
				new GLOnlyTextureData(width, height, 0, GL20.GL_RGB, GL20.GL_RGB, GL20.GL_UNSIGNED_BYTE));
		this.picture.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
		this.generation = GraphicsContext.generation();
		this.picture.bind();
		Gdx.gl.glCopyTexSubImage2D(GL20.GL_TEXTURE_2D, 0, 0, 0, 0, 0, width, height);
	}

	void draw(final SpriteBatch batch) {
		Gdx.gl.glViewport(0, 0, this.picture.getWidth(), this.picture.getHeight());
		batch.setProjectionMatrix(PROJECTION);
		batch.setColor(1, 1, 1, 1);
		batch.disableBlending();
		batch.begin();
		batch.draw(this.picture, 0, 0, 1, 1, 0, 0, 1, 1);
		batch.end();
		batch.enableBlending();
	}

	void release() {
		if ((this.picture != null) && (this.generation == GraphicsContext.generation())) {
			this.picture.dispose();
		}
		this.picture = null;
	}
}
