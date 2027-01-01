package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;

/**
 * The one picture the grass is drawn with: how bright the blades are and where there are any, in red and alpha, and
 * between them, in green and blue, the noise its gusts follow, which goes on without a seam at the edges.
 */
final class GrassPicture {
	static final int SIZE = 64;
	private static final int BLADES = 7;
	/** Points of the noise along a side. */
	private static final int NOISE = 8;

	private GrassPicture() {
	}

	static int upload(final GL30 gl) {
		final ByteBuffer pixels = ByteBuffer.allocateDirect(SIZE * SIZE * 4).order(ByteOrder.nativeOrder());
		pixels.put(pixels()).flip();
		final int texture = gl.glGenTexture();
		gl.glActiveTexture(GL20.GL_TEXTURE0);
		gl.glBindTexture(GL20.GL_TEXTURE_2D, texture);
		gl.glTexImage2D(GL20.GL_TEXTURE_2D, 0, GL30.GL_RGBA8, SIZE, SIZE, 0, GL20.GL_RGBA, GL20.GL_UNSIGNED_BYTE, pixels);
		gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MAG_FILTER, GL20.GL_LINEAR);
		gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MIN_FILTER, GL20.GL_LINEAR_MIPMAP_LINEAR);
		// Blades smaller than this would fade away under the alpha test.
		gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL30.GL_TEXTURE_MAX_LEVEL, 2);
		gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_S, GL20.GL_REPEAT);
		gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_T, GL20.GL_REPEAT);
		gl.glGenerateMipmap(GL20.GL_TEXTURE_2D);
		return texture;
	}

	/** Red, green, blue and alpha of each pixel, the row at the roots first. */
	static byte[] pixels() {
		final byte[] pixels = new byte[SIZE * SIZE * 4];
		for (int y = 0; y < SIZE; y++) {
			final float up = (y + 0.5f) / SIZE;
			for (int x = 0; x < SIZE; x++) {
				final float across = (x + 0.5f) / SIZE;
				float cover = 0;
				for (int blade = 0; blade < BLADES; blade++) {
					cover = Math.max(cover, blade(blade, across, up));
				}
				final int at = ((y * SIZE) + x) * 4;
				pixels[at] = part(up);
				pixels[at + 1] = part(noise(across, up, 1));
				pixels[at + 2] = part(noise(across, up, 2));
				pixels[at + 3] = part(cover);
			}
		}
		return pixels;
	}

	/** Whether the blade covers the point, with an edge about two pixels soft: narrower upwards, and bent to a side. */
	private static float blade(final int blade, final float across, final float up) {
		final float tall = 0.6f + (0.35f * random(blade, 0, 3));
		if (up >= tall) {
			return 0;
		}
		final float along = up / tall;
		final float root = 0.18f + ((0.64f * blade) / (BLADES - 1));
		final float lean = ((root - 0.5f) * 0.25f) + (0.1f * (random(blade, 1, 3) - 0.5f));
		final float half = 0.055f * (1 - (along * along));
		final float away = Math.abs(across - (root + (lean * along * along)));
		return Math.max(0, Math.min(1, ((half - away) * SIZE * 0.5f) + 0.5f));
	}

	private static float noise(final float across, final float up, final int seed) {
		final float x = across * NOISE;
		final float y = up * NOISE;
		final int column = (int) x;
		final int row = (int) y;
		final float partX = smooth(x - column);
		final float partY = smooth(y - row);
		final float bottom = mix(random(column, row, seed), random((column + 1) % NOISE, row, seed), partX);
		final float top = mix(random(column, (row + 1) % NOISE, seed),
				random((column + 1) % NOISE, (row + 1) % NOISE, seed), partX);
		return mix(bottom, top, partY);
	}

	private static float smooth(final float part) {
		return part * part * (3 - (2 * part));
	}

	private static float mix(final float from, final float to, final float part) {
		return from + ((to - from) * part);
	}

	/** From 0 to 1, always the same for the same numbers. */
	private static float random(final int x, final int y, final int seed) {
		int hash = (x * 73856093) ^ (y * 19349663) ^ (seed * 83492791);
		hash = (hash ^ (hash >>> 16)) * 0x45D9F3B;
		hash = (hash ^ (hash >>> 16)) * 0x45D9F3B;
		return ((hash ^ (hash >>> 16)) & 0xFFFF) / 65535f;
	}

	private static byte part(final float value) {
		return (byte) Math.round(value * 255);
	}
}
