package com.etheller.warsmash.units;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.StringBundle;

/**
 * The object tables of the test worlds, read once for each text. Every world gets rows of its own, as a game gets them of
 * the files kept between games: what it writes into them stays with it.
 */
public final class TextTables {
	private static final Map<String, DataTable> READ = new LinkedHashMap<String, DataTable>(16, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(final Map.Entry<String, DataTable> eldest) {
			return size() > 64;
		}
	};

	private TextTables() {
	}

	public static synchronized DataTable table(final String text) throws IOException {
		DataTable read = READ.get(text);
		if (read == null) {
			read = new DataTable(null);
			read.readTXT(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)), true);
			read.compactFields(new HashMap<>());
			READ.put(text, read);
		}
		final DataTable table = new DataTable(StringBundle.EMPTY);
		TestObjects.call(table, "takeRows", new Class<?>[] { DataTable.class }, read);
		return table;
	}
}
