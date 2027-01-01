package com.etheller.warsmash.launcher;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.GraphicsSettings.MemoryTier;
import com.etheller.warsmash.datasources.MpqDataSource;
import com.etheller.warsmash.parsers.w3x.War3Campaign;
import com.etheller.warsmash.parsers.w3x.War3Map;
import com.etheller.warsmash.viewer5.handlers.blp.MipLevels;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignMission;

/**
 * About how much memory the models and textures a map brings along take, told from the starts of the files in its
 * archive. It counts what is certain (each texture once with its smaller levels, each model once on the heap and once
 * for the GPU), so that a map it calls too big is one: the game's own data comes on top.
 */
public final class MapMemory {
	/** Up to the FourCC of a DDS header. */
	private static final int START = 88;
	private static final int BLP1 = 0x31504C42;
	private static final int BLP2 = 0x32504C42;
	private static final int DDS = 0x20534444;
	private static final int DXT1 = 0x31545844;
	private static final int MDLX = 0x584C444D;
	/** The decoders refuse larger pictures. */
	private static final long MOST_PIXELS = 1 << 24;
	/** The part of the heap limit the models of a map can have beside the game's data, its script and the units. */
	private static final int HEAP_SHARE = 2;

	/** Memory a map needs and there is not. */
	public static final class Shortage {
		public final long needed;
		public final long available;

		Shortage(final long needed, final long available) {
			this.needed = needed;
			this.available = available;
		}
	}

	private static final class Texture {
		private final int width;
		private final int height;
		private final int bitsPerPixel;

		Texture(final int width, final int height, final int bitsPerPixel) {
			this.width = width;
			this.height = height;
			this.bitsPerPixel = bitsPerPixel;
		}
	}

	private final List<Texture> textures = new ArrayList<>();
	private long modelBytes;

	MapMemory() {
	}

	/** What the map of the game takes with the files of its custom campaign; null when the map cannot be read. */
	static MapMemory of(final DataSource data, final LaunchRequest request) {
		if ((request.mapFile == null) || request.mapFile.isEmpty() || CampaignMission.isModelEntry(request.mapFile)) {
			return null;
		}
		final MapMemory memory = new MapMemory();
		try {
			if (request.customCampaign == null) {
				memory.addMap(data, request.mapFile);
			}
			else {
				try (War3Campaign campaign = War3Campaign.open(new File(request.customCampaign))) {
					memory.add(campaign.getArchive());
					memory.addMap(campaign.over(data), request.mapFile);
				}
			}
		}
		catch (final IOException | RuntimeException e) {
			// The engine's own start tells why it cannot be played.
			LauncherLog.w("The memory of " + request.mapFile + " cannot be told", e);
			return null;
		}
		return memory;
	}

	private void addMap(final DataSource data, final String path) throws IOException {
		final War3Map map = War3MapViewer.beginLoadingMap(data, path);
		try {
			final DataSource contents = map.getInternalContentsDataSource();
			// The game's own maps, which some versions keep unpacked, bring no models along.
			if (contents instanceof MpqDataSource) {
				add((MpqDataSource) contents);
			}
		}
		finally {
			map.close();
		}
	}

	void add(final MpqDataSource archive) {
		archive.readStarts(START, this::add);
	}

	private void add(final int size, final ByteBuffer start) {
		if (start.remaining() < 20) {
			return;
		}
		final int magic = start.getInt(0);
		if (magic == MDLX) {
			this.modelBytes += size;
		}
		else if ((magic == BLP1) || (magic == BLP2)) {
			add(start.getInt(12), start.getInt(16), 32);
		}
		else if ((magic == DDS) && (start.remaining() >= START)) {
			add(start.getInt(16), start.getInt(12), start.getInt(84) == DXT1 ? 4 : 8);
		}
	}

	private void add(final int width, final int height, final int bitsPerPixel) {
		if ((width > 0) && (height > 0) && (((long) width * height) <= MOST_PIXELS)) {
			this.textures.add(new Texture(width, height, bitsPerPixel));
		}
	}

	/** The bytes of the textures as the game loads them under a size limit (0 for none) on a device of the tier. */
	long textureBytes(final int sizeLimit, final MemoryTier tier) {
		final int rule = MipLevels.sizeRule(sizeLimit, tier.skippedLevels());
		long bytes = 0;
		for (final Texture texture : this.textures) {
			final int levels = 32 - Integer.numberOfLeadingZeros(Math.max(texture.width, texture.height));
			final int first = MipLevels.firstWithin(texture.width, texture.height, rule, levels);
			final long pixels = (long) MipLevels.size(texture.width, first) * MipLevels.size(texture.height, first);
			bytes += ((pixels * texture.bitsPerPixel) / 8 / 3) * 4;
		}
		// Past the budget the game lets go of the textures it has not drawn for a while.
		return tier.textureBudget() > 0 ? Math.min(bytes, tier.textureBudget()) : bytes;
	}

	long modelBytes() {
		return this.modelBytes;
	}

	/**
	 * @param heapLimit the largest the heap can grow
	 * @param freeMemory the memory of the device programs can still have, 0 when it is not known
	 * @param sizeLimit the texture size limit played with, 0 for none
	 * @return what is missing for the map, or null when it fits
	 */
	public Shortage shortage(final long heapLimit, final long freeMemory, final int sizeLimit, final MemoryTier tier) {
		final long heap = heapLimit / HEAP_SHARE;
		if (this.modelBytes > heap) {
			return new Shortage(this.modelBytes, heap);
		}
		final long needed = (2 * this.modelBytes) + textureBytes(sizeLimit, tier);
		return (freeMemory > 0) && (needed > freeMemory) ? new Shortage(needed, freeMemory) : null;
	}
}
