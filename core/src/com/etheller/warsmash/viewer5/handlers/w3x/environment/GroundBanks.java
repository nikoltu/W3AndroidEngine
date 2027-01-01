package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.Map;

import com.badlogic.gdx.graphics.GL30;
import com.etheller.warsmash.util.ImageUtils.RgbaImage;

/**
 * The ground tile images of a map, packed into a few texture arrays. A map can carry dozens of ground images (the tile
 * types of a Reforged map and the blight), but a fragment shader may read only 16 textures on most phone GPUs, and the
 * ground shader also needs the shadow and fog maps: one array per image left the images past the thirteenth with no
 * sampler. A tile's image id has six bits, as the tile types of a map saved by the Reforged editor do (a map can have
 * more than forty), and the all ones id is kept for "no image".
 */
final class GroundBanks {
	/** Layers one image takes: the 4x4 tiles of the plain image, 4x8 of an extended one. */
	static final int LAYERS_PER_SLOT = 32;
	/** Bits of a tile's image id; the variation or corner mask is above them. */
	static final int ID_BITS = 6;
	static final int SLOTS_PER_BANK = 6;
	static final int MAX_BANKS = 11;
	/** The id a corner gives a layer that shows no image. */
	static final int NO_IMAGE = 63;
	static final int MAX_SLOTS = Math.min(SLOTS_PER_BANK * MAX_BANKS, NO_IMAGE);
	private static final int DEFAULT_TILE_SIZE = 64;
	private static final int CLEARED_BYTES = 1 << 18;
	private static final String HOLE_TILE = "Maph";
	/** Not among the names of libGDX. */
	private static final int GL_READ_FRAMEBUFFER_BINDING = 0x8CAA;

	private final int[] banks = new int[MAX_BANKS];
	private long bytes;
	private int tileSize;
	private int slotCount;
	/** The images the map starts with; the array of the last ones has no room for more. */
	private int expectedSlots;
	/** Where the slots of that array end, 0 while every array is a full one. */
	private int shortBankEnd;

	/** @return the image of the see-through tile type, with which a Reforged map cuts holes in its ground, or -1 */
	static int holeImage(final Map<String, Integer> imageByTile) {
		final Integer image = imageByTile.get(HOLE_TILE);
		return image == null ? -1 : image;
	}

	/** Up to this many images a map keeps its last array to what it needs; one with more may need every slot. */
	private static final int MAX_FITTED_SLOTS = 40;

	/** To be called before the images of a map are loaded, with how many there are. */
	void expect(final int slots) {
		this.expectedSlots = slots <= MAX_FITTED_SLOTS ? slots : 0;
	}

	/** @return the slot of the next image, or -1 when the arrays are full */
	int allocateSlot() {
		if ((this.slotCount == this.shortBankEnd) && ((this.slotCount % SLOTS_PER_BANK) != 0)) {
			// a script gives the map another ground: it goes into the next array
			this.slotCount += SLOTS_PER_BANK - (this.slotCount % SLOTS_PER_BANK);
		}
		return this.slotCount < MAX_SLOTS ? this.slotCount++ : -1;
	}

	long getBytes() {
		return this.bytes;
	}

	int bankCount() {
		return Math.min(MAX_BANKS, (this.slotCount + SLOTS_PER_BANK - 1) / SLOTS_PER_BANK);
	}

	int bankTexture(final GL30 gl, final int bank) {
		ensureBank(gl, bank);
		return this.banks[bank];
	}

	private void ensureBank(final GL30 gl, final int bank) {
		if (this.banks[bank] != 0) {
			return;
		}
		if (this.tileSize == 0) {
			this.tileSize = DEFAULT_TILE_SIZE;
		}
		final int id = gl.glGenTexture();
		this.banks[bank] = id;
		gl.glBindTexture(GL30.GL_TEXTURE_2D_ARRAY, id);
		int slots = SLOTS_PER_BANK;
		if ((this.slotCount <= this.expectedSlots) && (bank == ((this.expectedSlots - 1) / SLOTS_PER_BANK))) {
			slots = this.expectedSlots - (bank * SLOTS_PER_BANK);
			this.shortBankEnd = this.expectedSlots;
		}
		final int layers = slots * LAYERS_PER_SLOT;
		gl.glTexImage3D(GL30.GL_TEXTURE_2D_ARRAY, 0, GL30.GL_RGBA8, this.tileSize, this.tileSize, layers, 0,
				GL30.GL_RGBA, GL30.GL_UNSIGNED_BYTE, null);
		this.bytes += Terrain.pictureBytes(this.tileSize, layers);
		// Zeroed rather than left undefined: an image that failed to load must not show whatever the driver gave. A few
		// layers at a time, as an array of HD tiles is tens of megabytes, which a phone would have to find in its heap.
		final int layerBytes = this.tileSize * this.tileSize * 4;
		final int part = Math.max(1, Math.min(layers, CLEARED_BYTES / layerBytes));
		final ByteBuffer empty = ByteBuffer.allocateDirect(part * layerBytes).order(ByteOrder.nativeOrder());
		for (int layer = 0; layer < layers; layer += part) {
			final int count = Math.min(part, layers - layer);
			empty.limit(count * layerBytes);
			gl.glTexSubImage3D(GL30.GL_TEXTURE_2D_ARRAY, 0, 0, 0, layer, this.tileSize, this.tileSize, count,
					GL30.GL_RGBA, GL30.GL_UNSIGNED_BYTE, empty);
		}
		gl.glTexParameteri(GL30.GL_TEXTURE_2D_ARRAY, GL30.GL_TEXTURE_MIN_FILTER, GL30.GL_LINEAR_MIPMAP_LINEAR);
		gl.glTexParameteri(GL30.GL_TEXTURE_2D_ARRAY, GL30.GL_TEXTURE_WRAP_S, GL30.GL_CLAMP_TO_EDGE);
		gl.glTexParameteri(GL30.GL_TEXTURE_2D_ARRAY, GL30.GL_TEXTURE_WRAP_T, GL30.GL_CLAMP_TO_EDGE);
		gl.glGenerateMipmap(GL30.GL_TEXTURE_2D_ARRAY);
	}

	/**
	 * Puts an image into its slot.
	 *
	 * @param sourceTile the tile size of the image (a quarter of its height)
	 */
	void upload(final GL30 gl, final int slot, final RgbaImage image, final int sourceTile, final boolean extended) {
		if (this.tileSize == 0) {
			this.tileSize = sourceTile;
		}
		final int bank = slot / SLOTS_PER_BANK;
		ensureBank(gl, bank);
		gl.glBindTexture(GL30.GL_TEXTURE_2D_ARRAY, this.banks[bank]);
		final int layerBase = (slot % SLOTS_PER_BANK) * LAYERS_PER_SLOT;
		final ByteBuffer pixels = image.getPixels();
		final int width = image.getWidth();
		final ByteBuffer scaled = sourceTile == this.tileSize ? null
				: ByteBuffer.allocateDirect(this.tileSize * this.tileSize * 4).order(ByteOrder.nativeOrder());
		if (scaled == null) {
			gl.glPixelStorei(GL30.GL_UNPACK_ROW_LENGTH, width);
		}
		for (int y = 0; y < 4; y++) {
			for (int x = 0; x < 4; x++) {
				for (int half = 0; half < (extended ? 2 : 1); half++) {
					final int originX = (x + (half * 4)) * sourceTile;
					final int originY = y * sourceTile;
					final int layer = layerBase + (y * 4) + x + (half * 16);
					if (scaled == null) {
						pixels.position(((originY * width) + originX) * 4);
						gl.glTexSubImage3D(GL30.GL_TEXTURE_2D_ARRAY, 0, 0, 0, layer, this.tileSize, this.tileSize, 1,
								GL30.GL_RGBA, GL30.GL_UNSIGNED_BYTE, pixels);
					}
					else {
						scaled.clear();
						for (int ty = 0; ty < this.tileSize; ty++) {
							final int sy = originY + ((ty * sourceTile) / this.tileSize);
							for (int tx = 0; tx < this.tileSize; tx++) {
								final int sx = originX + ((tx * sourceTile) / this.tileSize);
								final int from = ((sy * width) + sx) * 4;
								scaled.put(pixels.get(from)).put(pixels.get(from + 1)).put(pixels.get(from + 2))
										.put(pixels.get(from + 3));
							}
						}
						scaled.flip();
						gl.glTexSubImage3D(GL30.GL_TEXTURE_2D_ARRAY, 0, 0, 0, layer, this.tileSize, this.tileSize, 1,
								GL30.GL_RGBA, GL30.GL_UNSIGNED_BYTE, scaled);
					}
				}
			}
		}
		if (scaled == null) {
			gl.glPixelStorei(GL30.GL_UNPACK_ROW_LENGTH, 0);
		}
		gl.glGenerateMipmap(GL30.GL_TEXTURE_2D_ARRAY);
	}

	/** The middle colour of an image, of its two tiles that nothing else shows through; red, green and blue. */
	float[] averageColor(final GL30 gl, final int slot) {
		final float[] color = new float[3];
		if (slot < 0) {
			return color;
		}
		final IntBuffer bound = ByteBuffer.allocateDirect(64).order(ByteOrder.nativeOrder()).asIntBuffer();
		gl.glGetIntegerv(GL_READ_FRAMEBUFFER_BINDING, bound);
		final ByteBuffer pixel = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder());
		final int framebuffer = gl.glGenFramebuffer();
		gl.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, framebuffer);
		final int first = (slot % SLOTS_PER_BANK) * LAYERS_PER_SLOT;
		final int level = 31 - Integer.numberOfLeadingZeros(Math.max(1, this.tileSize));
		for (int layer = first; layer <= (first + 15); layer += 15) {
			gl.glFramebufferTextureLayer(GL30.GL_READ_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
					bankTexture(gl, slot / SLOTS_PER_BANK), level, layer);
			gl.glReadPixels(0, 0, 1, 1, GL30.GL_RGBA, GL30.GL_UNSIGNED_BYTE, pixel);
			for (int i = 0; i < color.length; i++) {
				color[i] += (pixel.get(i) & 0xFF) / 510f;
			}
		}
		gl.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, bound.get(0));
		gl.glDeleteFramebuffer(framebuffer);
		return color;
	}

	void dispose(final GL30 gl) {
		for (int i = 0; i < this.banks.length; i++) {
			if (this.banks[i] != 0) {
				gl.glDeleteTexture(this.banks[i]);
				this.banks[i] = 0;
			}
		}
	}
}
