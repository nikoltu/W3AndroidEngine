package com.etheller.warsmash.viewer5.handlers.w3x.replay;

import java.io.File;
import java.io.IOException;
import java.util.Collections;

import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.ChecksumSteps;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayHeader;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CMapDifficulty;

/** Records games of tests in other packages, as the game records its own. */
public final class RecordedGames {
	private RecordedGames() {
	}

	/** The recording has its place at {@code file} once it is closed. */
	public static ReplayRecording record(final CSimulation game, final File file, final int checksumInterval,
			final ChecksumSteps checksum) throws IOException {
		final CReplayHeader header = new CReplayHeader("test", "abc1234", false, "Maps/Test.w3x", 0x1234abcd, 4096, 0x5eed,
				1L, 1337, 0, 1.0f, CMapDifficulty.NORMAL, checksumInterval, Collections.emptyList(), null);
		return new ReplayRecording(game, header, new FileHandle(new File(file.getPath() + ".part")), new FileHandle(file),
				checksum, null);
	}
}
