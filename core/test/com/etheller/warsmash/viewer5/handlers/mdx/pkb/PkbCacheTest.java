package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.GraphicsSet;

/** The effect files read for one map are not read again for the next, but not every one of every map stays. */
class PkbCacheTest {
	private byte[] effect = PkbEffectFiles.billboards("own/texture.dds");
	/** Has every file it is asked for. */
	private final DataSource files = (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(),
			new Class<?>[] { DataSource.class }, (proxy, method, args) -> {
				switch (method.getName()) {
				case "findFirst":
					return ((String[]) args[0])[0];
				case "originOf":
					return "own map";
				case "read":
					return ByteBuffer.wrap(this.effect);
				default:
					return null;
				}
			});

	private int read(final int first, final int count) {
		final PkbCache cache = new PkbCache();
		for (int i = first; i < (first + count); i++) {
			cache.find("own/effect" + i + ".pkfx", this.files, GraphicsSet.DE);
		}
		return cache.getReadCount();
	}

	@Test
	void anEffectThatDrawsNothingIsNotTakenForOneThatIsNotShown() {
		final PkbFileTest.Builder builder = new PkbFileTest.Builder();
		builder.object("CLayerCompileCache");
		this.effect = builder.build().array();
		assertTrue(new PkbCache(() -> null).isEmptyEffect("own/empty.pkfx", this.files, GraphicsSet.DE));
		this.effect = new byte[4];
		assertFalse(new PkbCache(() -> null).isEmptyEffect("own/damaged.pkfx", this.files, GraphicsSet.DE));
	}

	@Test
	void theFilesOfManyMapsAreKeptUpToALimit() {
		assertEquals(PkbCache.MAX_ANALYSED, read(0, PkbCache.MAX_ANALYSED));
		assertEquals(0, read(0, 100));
		assertEquals(200, read(PkbCache.MAX_ANALYSED, 200));
		assertEquals(0, read(0, 100));
		assertEquals(200, read(100, 200));
	}
}
