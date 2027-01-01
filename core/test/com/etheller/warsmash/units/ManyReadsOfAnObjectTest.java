package com.etheller.warsmash.units;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Collections;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.units.StandardObjectData.WarcraftData;
import com.etheller.warsmash.util.StringBundle;

/** An object taken for many reads gives what it gives otherwise, and looks for its rows no more. */
class ManyReadsOfAnObjectTest {
	private static DataTable table(final String... rows) {
		final DataTable table = new DataTable(StringBundle.EMPTY);
		for (final String row : rows) {
			final String[] parts = row.split(" ");
			final Element element = new LMUnit(parts[0], table);
			for (int i = 1; i < parts.length; i += 2) {
				element.setField(parts[i], parts[i + 1]);
			}
			table.put(parts[0], element);
		}
		return table;
	}

	@Test
	void theFirstTableWithTheFieldAnswers() {
		final WarcraftData units = new WarcraftData(null);
		final DataTable profile = table("hfoo file a,b HP 1.5", "HFOO file c");
		units.add(profile, "Profile", true);
		units.add(table("hkni HP 3"), "UnitUI", true);
		final DataTable balance = table("hfoo HP 7 def 2", "hkni def 4");
		units.add(balance, "UnitBalance", true);
		for (final String id : units.keySet()) {
			final GameObject object = units.get(id);
			final GameObject taken = object.forManyReads();
			assertEquals(id, taken.getId());
			assertSame(object.getTable(), taken.getTable());
			for (final String field : new String[] { "file", "HP", "hp", "def", "none" }) {
				assertEquals(object.getField(field), taken.getField(field), id + " " + field);
				assertEquals(object.getField(field, 1), taken.getField(field, 1), id + " " + field);
				assertEquals(object.getFieldAsList(field), taken.getFieldAsList(field), id + " " + field);
				assertEquals(object.getFieldAsFloat(field, 0), taken.getFieldAsFloat(field, 0), id + " " + field);
				assertEquals(object.getFieldAsInteger(field, 0), taken.getFieldAsInteger(field, 0), id + " " + field);
			}
			assertSame(taken, taken.getClassic());
		}
		final GameObject taken = units.get("hkni").forManyReads();
		balance.retainRows(Collections.emptySet());
		assertEquals("4", taken.getField("def"));
		assertEquals("", units.get("hkni").getField("def"));
	}
}
