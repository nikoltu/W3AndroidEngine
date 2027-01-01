package mpq;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Archives with files as they are, for tests of what reads them. */
public final class TestArchives {
	private TestArchives() {
	}

	public static byte[] of(final Map<String, byte[]> files) {
		final List<DamagedArchiveTest.Stored> stored = new ArrayList<>();
		for (final Map.Entry<String, byte[]> file : files.entrySet()) {
			stored.add(new DamagedArchiveTest.Stored(file.getKey(), file.getValue(), file.getValue(),
					file.getValue().length, DamagedArchiveTest.SINGLE_UNIT, 0));
		}
		final DamagedArchiveTest.Plain plain = DamagedArchiveTest.archive(stored, 0, 3);
		return plain.encrypted(plain.bytes);
	}
}
