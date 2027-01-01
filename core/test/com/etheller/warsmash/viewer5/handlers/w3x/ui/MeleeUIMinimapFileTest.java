package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.graphics.Texture;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.testing.ClosingStream;
import com.etheller.warsmash.testing.NoDrawing;

class MeleeUIMinimapFileTest {
	@Test
	void aDamagedMinimapPictureIsLeftOutAndItsFileClosed() {
		for (final byte[] damaged : new byte[][] { new byte[0], new byte[5], new byte[40] }) {
			final ClosingStream stream = ClosingStream.of(damaged);
			assertNull(MeleeUIMinimapPanel.mapPicture(stream.everyFile()));
			assertTrue(stream.closed);
		}
	}

	@Test
	void everyKindOfPictureServesTheMinimap(@TempDir final Path map) throws IOException {
		final Runnable takeDown = new NoDrawing().install();
		try {
			final byte[] tga = new byte[18 + (8 * 8 * 3)];
			tga[2] = 2;
			tga[12] = tga[14] = 8;
			tga[16] = 24;
			final byte[] dds = new byte[128 + 32];
			ByteBuffer.wrap(dds).order(ByteOrder.LITTLE_ENDIAN).putInt(0, 0x20534444).putInt(12, 8).putInt(16, 8)
					.putInt(28, 1).putInt(80, 4).putInt(84, 'D' | ('X' << 8) | ('T' << 16) | ('1' << 24));
			assertNull(MeleeUIMinimapPanel.mapPicture(new FolderDataSource(map)));
			for (final String name : new String[] { "war3mapMap.tga", "war3mapMap.dds" }) {
				final Path file = Files.write(map.resolve(name), name.endsWith("tga") ? tga : dds);
				final Texture picture = MeleeUIMinimapPanel.mapPicture(new FolderDataSource(map));
				assertNotNull(picture, name);
				assertEquals(8, picture.getWidth(), name);
				Files.delete(file);
			}
		}
		finally {
			takeDown.run();
		}
	}
}
