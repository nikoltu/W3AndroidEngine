package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.utils.Array;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;

class ModelCinematicSoundsTest {
	private static DataTable miscData() throws IOException {
		final DataTable table = new DataTable(StringBundle.EMPTY);
		try (InputStream stream = new ByteArrayInputStream(
				"[ArthasIllidanFightSounds]\r\nScene1=\"FinalCinematic\"\r\n".getBytes(StandardCharsets.UTF_8))) {
			table.readTXT(stream, true);
		}
		return table;
	}

	@Test
	void aShotStartsTheLabelItsModelNamesForIt() throws IOException {
		final DataTable miscData = miscData();
		assertEquals("FinalCinematic", ModelCinematicSounds.label(miscData,
				"Doodads\\Cinematic\\ArthasIllidanFight\\ArthasIllidanFight.mdl", 0));
		assertEquals("FinalCinematic",
				ModelCinematicSounds.label(miscData, "Doodads/Cinematic/ArthasIllidanFight/ArthasIllidanFight.mdx", 0));
		assertNull(ModelCinematicSounds.label(miscData, "ArthasIllidanFight.mdl", 1));
		assertNull(ModelCinematicSounds.label(miscData, "Doodads\\Cinematic\\Other\\Other.mdl", 0));
	}

	@Test
	void theSoundOfACinematicEndsWithTheGame() {
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		final ModelCinematic cinematic = TestObjects.allocate(ModelCinematic.class);
		TestObjects.set(cinematic, "instance", TestObjects.allocate(MdxComplexInstance.class));
		final ModelCinematicSounds sounds = TestObjects.allocate(ModelCinematicSounds.class);
		final UnitSound track = TestObjects.allocate(UnitSound.class);
		TestObjects.set(track, "sounds", new ArrayList<>());
		TestObjects.set(track, "voices", new ArrayList<>());
		TestObjects.set(track, "waitingPlays", new HashMap<>());
		final Array<UnitSound> playing = Array.with(track);
		TestObjects.set(sounds, "playing", playing);
		TestObjects.set(cinematic, "sounds", sounds);
		viewer.modelCinematic = cinematic;
		viewer.gameEnded();
		assertEquals(0, playing.size);
		assertFalse(viewer.isModelCinematicPlaying());
	}
}
