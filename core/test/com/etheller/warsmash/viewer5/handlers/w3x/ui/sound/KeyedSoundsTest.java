package com.etheller.warsmash.viewer5.handlers.w3x.ui.sound;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.viewer5.handlers.w3x.UnitSound;

/** Heard on 1.29 in Jungle Trolls: Panic, a thrown spear and a bow have sounds that AnimSounds lists, not AbilitySounds. */
class KeyedSoundsTest {
	private static DataTable table(final String label, final int volume) throws IOException {
		final DataTable table = new DataTable(StringBundle.EMPTY);
		table.readTXT(new ByteArrayInputStream(("[" + label + "]\nVolume=" + volume + "\nPitch=1\nFlags=WANT3D\n")
				.getBytes(StandardCharsets.UTF_8)), true);
		return table;
	}

	private static float volume(final UnitSound sound) {
		return ((Float) TestObjects.get(sound, "volume")) * 127f;
	}

	@Test
	void aLabelOfAnotherListIsFoundAndTheFirstListWins() throws IOException {
		final DataTable first = table("Own", 10);
		final KeyedSounds sounds = new KeyedSounds(first, null, null, table("ArrowLaunch", 20), table("Own", 30));
		assertEquals(20, volume(sounds.getSound("ArrowLaunch")), 0.01);
		assertEquals(10, volume(sounds.getSound("Own")), 0.01);
		assertEquals(0, volume(sounds.getSound("Nowhere")), 0.01);
		assertEquals(0, volume(new KeyedSounds(first, null).getSound("ArrowLaunch")), 0.01);
	}

	@Test
	void aLabelAScriptNeverAssignedIsSilent() throws IOException {
		final DataTable first = table("Own", 10);
		assertEquals(0, volume(new KeyedSounds(first, null, table("ArrowLaunch", 20)).getSound(null)), 0.01);
	}
}
