package com.etheller.warsmash.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.nio.ByteBuffer;

import org.junit.jupiter.api.Test;

/** The buffer textures are uploaded through goes once the uploads of a loading map are over. */
class UploadStagingTest {
	@Test
	void theBufferStaysWhileTexturesComeAndGoesAfterwards() {
		final ByteBuffer first = UploadStaging.of(new byte[] { 1, 2, 3 });
		UploadStaging.releaseIdle();
		assertSame(first, UploadStaging.of(new byte[] { 4 }), "used since the last look");
		UploadStaging.releaseIdle();
		UploadStaging.releaseIdle();
		final ByteBuffer again = UploadStaging.of(new byte[] { 5, 6 });
		assertNotSame(first, again);
		assertEquals(2, again.remaining());
		assertEquals(5, again.get(0));
	}
}
