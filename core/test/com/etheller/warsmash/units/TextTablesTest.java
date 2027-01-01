package com.etheller.warsmash.units;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

class TextTablesTest {
	private static final String TEXT = "[hfoo]\nName=Footman\nArt=a,b\n[hkni]\nName=Knight\n";

	@Test
	void whatAWorldWritesStaysWithIt() throws Exception {
		final DataTable first = TextTables.table(TEXT);
		first.get("hfoo").setField("Name", "Other");
		first.get("hfoo").setField("Art", Arrays.asList("c"));
		first.get("hkni").setField("New", "1");
		final DataTable second = TextTables.table(TEXT);
		assertEquals("Footman", second.get("hfoo").getField("Name"));
		assertEquals(Arrays.asList("a", "b"), second.get("hfoo").getFieldAsList("Art"));
		assertEquals("", second.get("hkni").getField("New"));
		assertEquals("Other", first.get("hfoo").getField("Name"));
	}

	@Test
	void aRowAddedToOneIsNotInTheNext() throws Exception {
		final DataTable first = TextTables.table(TEXT);
		first.put("hpea", new LMUnit("hpea", first));
		assertNull(TextTables.table(TEXT).get("hpea"));
	}
}
