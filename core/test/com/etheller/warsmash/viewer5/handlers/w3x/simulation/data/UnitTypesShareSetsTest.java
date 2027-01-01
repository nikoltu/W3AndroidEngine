package com.etheller.warsmash.viewer5.handlers.w3x.simulation.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.units.StandardObjectData.WarcraftData;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CBuildingPathingType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;

/** A map with thousands of unit types holds the few kinds of targets and classes there are once. */
class UnitTypesShareSetsTest {
	@Test
	void typesWithTheSameSetsHoldOne() throws IOException {
		final DataTable table = new DataTable(null);
		final String fields = "weapsOn=1\nweapTp1=normal\ntargs1=ground,air\ntargType=ground\ntype=peon\n";
		table.readTXT(new ByteArrayInputStream(
				("[hfoo]\n" + fields + "[hkni]\n" + fields).getBytes(StandardCharsets.UTF_8)), true);
		final WarcraftData data = new WarcraftData(null);
		data.add(table, "UnitWeapons", true);
		final CUnitData units = new CUnitData(null, data, null, null, null, 1, 1);
		final CUnitType one = type(units, data, "hfoo");
		final CUnitType other = type(units, data, "hkni");
		assertEquals(EnumSet.of(CTargetType.GROUND, CTargetType.AIR), one.getAttacks().get(0).getTargetsAllowed());
		assertSame(one.getAttacks().get(0).getTargetsAllowed(), other.getAttacks().get(0).getTargetsAllowed());
		assertSame(one.getClassifications(), other.getClassifications());
		assertSame(one.getTargetedAs(), other.getTargetedAs());
		// the empty set of one kind equals that of another
		final EnumSet<CBuildingPathingType> prevented = EnumSet.copyOf(one.getPreventedPathingTypes());
		prevented.addAll(EnumSet.allOf(CBuildingPathingType.class));
		assertEquals(CBuildingPathingType.values().length, prevented.size());
	}

	private static CUnitType type(final CUnitData units, final WarcraftData data, final String id) {
		return (CUnitType) TestObjects.call(units, "parseUnitType",
				new Class<?>[] { War3ID.class, ArgbImage.class, GameObject.class }, War3ID.fromString(id), null,
				data.get(id));
	}
}
