package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.units.DataTable;

class ReplacedCameraFileTest {
	private static DataTable table(final String text) throws IOException {
		final DataTable table = new DataTable(null);
		table.readTXT(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)), true);
		return table;
	}

	@Test
	void theMapsFieldsStayAndTheMissingOnesComeFromTheGame() throws IOException {
		final DataTable map = table("[Camera]\nAOA=300\n");
		MapViewerLoading.fillMissingCameraFields(map, table("[Camera]\nAOA=304\nRotation=90,90\n"));
		assertEquals(300, map.get("Camera").getFieldFloatValue("AOA", 0), 0);
		assertEquals(90, map.get("Camera").getFieldFloatValue("Rotation", 1), 0);
	}
}
