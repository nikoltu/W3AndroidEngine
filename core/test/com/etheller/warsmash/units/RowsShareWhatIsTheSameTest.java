package com.etheller.warsmash.units;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;

/** A map with thousands of types holds their ids and the names of the fields they leave blank once, not in each table. */
class RowsShareWhatIsTheSameTest {
	private static DataTable table(final String txt) throws IOException {
		final DataTable table = new DataTable(null);
		table.readTXT(new ByteArrayInputStream(txt.getBytes(StandardCharsets.UTF_8)), true);
		return table;
	}

	@Test
	void anIdIsOneTextInAllTables() throws IOException {
		final DataTable first = table("[hfoo]\nName=a\n");
		assertSame(first.get("hfoo").getId(), table("[hfoo]\nArt=b\n").get("hfoo").getId());
		first.compactFields(new HashMap<>());
		final DataTable kept = ObjectTableFiles.read(ByteBuffer.wrap(ObjectTableFiles.bytesOf(first).array()));
		assertSame(first.get("hfoo").getId(), kept.get("hfoo").getId());
	}

	@Test
	void blankFieldsAreHeldOnceAndChangedForOneRowOnly() throws IOException {
		final DataTable table = table("[hfoo]\nArt=\nTip=\nName=a\n[hkni]\nArt=\nTip=\nName=b\n");
		table.compactFields(new HashMap<>());
		final Element one = table.get("hfoo");
		final Element other = table.get("hkni");
		assertSame((Object) TestObjects.get(one, "blankFields"), TestObjects.get(other, "blankFields"));
		one.setField("ART", Collections.singletonList("x"));
		one.setField("Hotkey", Collections.emptyList());
		one.setField("tip", Collections.emptyList());
		assertFalse(one.isBlankField("Art"));
		assertTrue(one.isBlankField("Tip") && one.isBlankField("hotkey"));
		assertEquals(2, one.blankFields().size());
		assertTrue(other.isBlankField("art") && other.isBlankField("Tip"));
		assertFalse(other.isBlankField("Hotkey"));
	}
}
