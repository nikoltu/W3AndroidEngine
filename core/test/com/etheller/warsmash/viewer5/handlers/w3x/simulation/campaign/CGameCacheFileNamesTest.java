package com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.util.JassStrings;

/** The file a cache is saved to drops the spaces of mission names and keys; the cache in memory keeps them. */
class CGameCacheFileNamesTest {
	private byte[] file;

	@BeforeEach
	void memoryDisk() {
		this.file = null;
		CGameCache.setDisk(new CGameCache.Disk() {
			@Override
			public byte[] read() {
				return CGameCacheFileNamesTest.this.file;
			}

			@Override
			public boolean write(final byte[] bytes) {
				CGameCacheFileNamesTest.this.file = bytes;
				return true;
			}
		});
		CGameCache.dropUnsaved();
	}

	@AfterEach
	void profileDisk() {
		CGameCache.dropUnsaved();
		CGameCache.setDisk(null);
	}

	@Test
	void spacesSurviveInMemoryButNotTheFile() {
		final CGameCache cache = new CGameCache("spaces.w3v");
		cache.storeInteger("mission one", "key two", 5);
		cache.storeString("mission one", "s p", "v");
		cache.storeReal("beta", "r p", 2.5f);
		cache.storeBoolean("beta", "b p", true);
		assertEquals(5, cache.getInteger("mission one", "key two"));
		assertNull(cache.getInteger("missionone", "keytwo"));
		assertTrue(cache.save());
		assertEquals(5, cache.getInteger("mission one", "key two"));

		CGameCache.reloadAllFromDisk();
		assertNull(cache.getInteger("mission one", "key two"));
		assertEquals(5, cache.getInteger("missionone", "keytwo"));
		assertEquals("v", cache.getString("missionone", "sp"));
		assertEquals(2.5f, cache.getReal("beta", "rp"));
		assertEquals(Boolean.TRUE, cache.getBoolean("beta", "bp"));
		assertNull(cache.getString("mission one", "s p"));
	}

	@Test
	void bothSlashesNameTheSameEntry() {
		final CGameCache cache = new CGameCache("slashes.w3v");
		cache.storeInteger("a/b", "c\\d", 3);
		assertEquals(3, cache.getInteger("a\\b", "c/d"));
		assertTrue(cache.save());
		CGameCache.reloadAllFromDisk();
		assertEquals(3, cache.getInteger("a/b", "c/d"));
	}

	@Test
	void textsOfAnyLengthAreSaved() {
		final StringBuilder text = new StringBuilder();
		while (text.length() < (JassStrings.LONGEST - 2)) {
			text.append("a\u00e4\u4e2d\uD83D\uDE00\uDCFF");
		}
		final String longest = JassStrings.cut(text.toString());
		final CGameCache cache = new CGameCache("long.w3v");
		cache.storeString("m", "k", longest);
		cache.storeInteger(longest, longest, 4);
		cache.storeInteger("m", "after", 5);
		new CGameCache(longest).storeInteger("m", "k", 6);
		assertTrue(cache.save());
		CGameCache.reloadAllFromDisk();
		assertEquals(longest, cache.getString("m", "k"));
		assertEquals(4, cache.getInteger(longest, longest));
		assertEquals(5, cache.getInteger("m", "after"));
		assertEquals(6, new CGameCache(longest).getInteger("m", "k"));
	}

	@Test
	void aTextStoredAsNullIsNullInASavedGameAndAReplay() throws Exception {
		final CGameCache cache = new CGameCache("null.w3v");
		cache.storeString("m", "null", null);
		cache.storeString("m", "empty", "");
		CGameCache.restoreSnapshot(CGameCache.snapshot());
		assertNull(cache.getString("m", "null"));
		assertTrue(cache.hasString("m", "null"));
		assertEquals("", cache.getString("m", "empty"));
	}

	@Test
	void aSavedGameKeepsTheSpaces() throws Exception {
		final CGameCache cache = new CGameCache("spaces2.w3v");
		cache.storeInteger("mission one", "key two", 7);
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (DataOutputStream out = new DataOutputStream(bytes)) {
			CGameCache.writeAll(out);
		}
		CGameCache.dropUnsaved();
		CGameCache.restoreAll(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
		assertNotNull(new CGameCache("spaces2.w3v").getInteger("mission one", "key two"));
		assertEquals(7, new CGameCache("spaces2.w3v").getInteger("mission one", "key two"));
	}
}
