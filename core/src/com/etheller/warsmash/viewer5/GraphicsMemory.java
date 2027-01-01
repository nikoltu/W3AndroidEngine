package com.etheller.warsmash.viewer5;

import java.util.List;
import java.util.Locale;

import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;

/** What the textures and meshes of a viewer's models take of the graphics memory, as they were uploaded. */
public final class GraphicsMemory {
	/** The smallest limit the player can set the textures to; each further one is twice the one before. */
	private static final int SMALLEST_LIMIT = 512;
	private static final int LIMITS = 3;

	private int textures;
	private int letGo;
	private long textureBytes;
	private long unshownBytes;
	private long meshBytes;
	/** What the same textures would take at each limit. */
	private final long[] atLimit = new long[LIMITS];
	private int largest;

	private GraphicsMemory() {
	}

	/** @param unshownFrames a texture that nothing drew for this many frames counts as not shown */
	static GraphicsMemory of(final List<Resource> resources, final int frame, final int unshownFrames) {
		final GraphicsMemory memory = new GraphicsMemory();
		for (int i = 0, n = resources.size(); i < n; i++) {
			final Resource resource = resources.get(i);
			if (resource instanceof RawOpenGLTextureResource) {
				memory.add((RawOpenGLTextureResource) resource, frame - unshownFrames);
			}
			else if (resource instanceof MdxModel) {
				memory.meshBytes += ((MdxModel) resource).meshBytes;
			}
		}
		return memory;
	}

	private void add(final RawOpenGLTextureResource texture, final int shownSince) {
		final long bytes = texture.getUploadedBytes();
		this.textures++;
		this.textureBytes += bytes;
		if (texture.isEvicted()) {
			// only its small picture is left, which no limit makes smaller
			this.letGo++;
			for (int i = 0; i < LIMITS; i++) {
				this.atLimit[i] += bytes;
			}
			return;
		}
		if (texture.getLastUsedFrame() < shownSince) {
			this.unshownBytes += bytes;
		}
		final int size = Math.max(texture.getWidth(), texture.getHeight());
		this.largest = Math.max(this.largest, size);
		for (int i = 0; i < LIMITS; i++) {
			long within = bytes;
			for (int side = size; side > (SMALLEST_LIMIT << i); side /= 2) {
				// each level has a quarter of the pixels of the one before
				within /= 4;
			}
			this.atLimit[i] += within;
		}
	}

	/** @param groundBytes what the ground, the cliffs and the water take */
	public String describe(final long groundBytes, final long textureBudget) {
		final StringBuilder text = new StringBuilder("Graphics memory, estimated: ");
		text.append(megabytes(this.textureBytes + this.meshBytes + groundBytes)).append(" MB; model textures ")
				.append(megabytes(this.textureBytes)).append(" MB in ").append(this.textures).append(" (")
				.append(megabytes(this.unshownBytes)).append(" MB not shown lately, ").append(this.letGo)
				.append(" let go, budget ")
				.append(textureBudget == 0 ? "none" : megabytes(textureBudget) + " MB").append("), meshes ")
				.append(megabytes(this.meshBytes)).append(" MB, ground ").append(megabytes(groundBytes)).append(" MB");
		for (int i = LIMITS - 1; i >= 0; i--) {
			final int limit = SMALLEST_LIMIT << i;
			if (limit < this.largest) {
				text.append("; textures up to ").append(limit).append(": ").append(megabytes(this.atLimit[i]))
						.append(" MB");
			}
		}
		return text.toString();
	}

	private static String megabytes(final long bytes) {
		return String.format(Locale.ROOT, "%.1f", bytes / (double) (1 << 20));
	}
}
