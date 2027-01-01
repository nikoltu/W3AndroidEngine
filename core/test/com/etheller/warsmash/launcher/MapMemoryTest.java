package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.datasources.GraphicsSettings.MemoryTier;
import com.etheller.warsmash.testing.TestArchive;

/** What the models and textures of a map take is told from its archive, and only a map that cannot fit is asked about. */
class MapMemoryTest {
	private static final long MB = 1 << 20;
	/** A picture of 1024 by 1024 pixels with its smaller levels, four bytes a pixel. */
	private static final long LARGE = (4 * MB * 4) / 3;

	@TempDir
	File folder;
	private final Map<String, byte[]> files = new LinkedHashMap<>();

	@BeforeEach
	void map() {
		this.files.put("war3map.w3e", new byte[50]);
	}

	private static byte[] picture(final String magic, final int size, final int widthAt, final int heightAt, final int width,
			final int height, final String fourCC) {
		final ByteBuffer file = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
		file.put(magic.getBytes(StandardCharsets.US_ASCII));
		file.putInt(widthAt, width).putInt(heightAt, height);
		if (fourCC != null) {
			file.position(84);
			file.put(fourCC.getBytes(StandardCharsets.US_ASCII));
		}
		return file.array();
	}

	private static byte[] blp(final int width, final int height) {
		return picture("BLP1", 200, 12, 16, width, height, null);
	}

	private static byte[] model(final int size) {
		final byte[] file = new byte[size];
		System.arraycopy("MDLXVERS".getBytes(StandardCharsets.US_ASCII), 0, file, 0, 8);
		return file;
	}

	private MapMemory memory(final byte[] archive) throws IOException {
		final File map = new File(this.folder, "map.w3x");
		Files.write(map.toPath(), archive);
		final LaunchRequest request = new LaunchRequest();
		request.mapFile = map.getAbsolutePath();
		return MapMemory.of(new FolderDataSource(this.folder.toPath()), request);
	}

	private MapMemory memory() throws IOException {
		return memory(TestArchive.archive(this.files));
	}

	private static void near(final long expected, final long actual) {
		assertEquals(expected / 1024, actual / 1024, 1);
	}

	@Test
	void theTexturesCountAsTheyAreDrawnNotAsTheyArePacked() throws IOException {
		this.files.put("a.blp", blp(1024, 1024));
		this.files.put("b.dds", picture("DDS ", 200, 16, 12, 1024, 1024, "DXT5"));
		this.files.put("c.dds", picture("DDS ", 200, 16, 12, 1024, 1024, "DXT1"));
		final MapMemory memory = memory();
		near(LARGE + (LARGE / 4) + (LARGE / 8), memory.textureBytes(0, MemoryTier.UNLIMITED));
		near((LARGE + (LARGE / 4) + (LARGE / 8)) / 4, memory.textureBytes(512, MemoryTier.UNLIMITED));
		near((LARGE + (LARGE / 4) + (LARGE / 8)) / 4, memory.textureBytes(0, MemoryTier.LOW));
	}

	@Test
	void theGameKeepsNoMoreTexturesThanTheBudgetOfTheDevice() throws IOException {
		for (int i = 0; i < 100; i++) {
			this.files.put("t" + i + ".blp", blp(2048, 2048));
		}
		assertEquals(MemoryTier.MEDIUM.textureBudget(), memory().textureBytes(0, MemoryTier.MEDIUM));
	}

	/** Protected maps have none. */
	@Test
	void aMapWithoutAListOfItsFilesIsToldToo() throws IOException {
		this.files.put("a.blp", blp(1024, 1024));
		this.files.put("m.mdx", model(5000));
		final byte[] archive = TestArchive.archive(this.files);
		final String text = new String(archive, StandardCharsets.ISO_8859_1);
		final byte[] list = "a.blp\r\nm.mdx".getBytes(StandardCharsets.ISO_8859_1);
		final int at = text.indexOf(new String(list, StandardCharsets.ISO_8859_1));
		java.util.Arrays.fill(archive, at, at + list.length, (byte) 0);
		final MapMemory memory = memory(archive);
		near(LARGE, memory.textureBytes(0, MemoryTier.UNLIMITED));
		assertEquals(5000, memory.modelBytes());
	}

	@Test
	void onlyAMapThatCannotFitIsAskedAbout() throws IOException {
		this.files.put("a.blp", blp(1024, 1024));
		this.files.put("m.mdx", model(1 << 20));
		final MapMemory memory = memory();
		assertNull(memory.shortage(2 * MB, 8 * MB, 0, MemoryTier.UNLIMITED));
		assertNull(memory.shortage(2 * MB, 0, 0, MemoryTier.UNLIMITED), "the free memory is not known");
		final MapMemory.Shortage heap = memory.shortage((2 * MB) - 2, 8 * MB, 0, MemoryTier.UNLIMITED);
		assertEquals(MB, heap.needed);
		assertEquals(MB - 1, heap.available);
		final MapMemory.Shortage free = memory.shortage(2 * MB, 7 * MB, 0, MemoryTier.UNLIMITED);
		near(LARGE + (2 * MB), free.needed);
		assertEquals(7 * MB, free.available);
		assertNull(memory.shortage(2 * MB, 7 * MB, 512, MemoryTier.UNLIMITED), "smaller textures fit");
	}

	@Test
	void aPictureNoDecoderTakesDoesNotCount() throws IOException {
		this.files.put("a.blp", blp(100000, 100000));
		this.files.put("b.blp", blp(-1, 5));
		assertEquals(0, memory().textureBytes(0, MemoryTier.UNLIMITED));
	}

	@Test
	void aMapThatIsNotThereIsLeftToTheEngine() throws IOException {
		final LaunchRequest request = new LaunchRequest();
		request.mapFile = "nowhere.w3x";
		assertNull(MapMemory.of(new FolderDataSource(this.folder.toPath()), request));
	}
}
