package com.etheller.warsmash.viewer5.handlers.w3x.ui.sound;

import java.util.HashMap;
import java.util.Map;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.viewer5.handlers.w3x.UnitSound;

public class KeyedSounds {
	private final DataTable uiSoundsTable;
	/** Where a label the first table lacks is looked up. */
	private final DataTable[] otherTables;
	private final DataSource dataSource;
	private final Map<String, UnitSound> keyToSound;

	public KeyedSounds(final DataTable uiSoundsTable, final DataSource dataSource) {
		this(uiSoundsTable, dataSource, new DataTable[0]);
	}

	public KeyedSounds(final DataTable uiSoundsTable, final DataSource dataSource, final DataTable... otherTables) {
		this.uiSoundsTable = uiSoundsTable;
		this.otherTables = otherTables;
		this.dataSource = dataSource;
		this.keyToSound = new HashMap<>();
	}

	/** The key a sound was asked for by, which is what finds it again in another run. */
	public String keyOf(final UnitSound sound) {
		for (final Map.Entry<String, UnitSound> entry : this.keyToSound.entrySet()) {
			if (entry.getValue() == sound) {
				return entry.getKey();
			}
		}
		return null;
	}

	/** {@link UnitSound#releaseUnplayedFor} of every sound. */
	public int releaseUnplayedFor(final long idleMillis) {
		int released = 0;
		for (final UnitSound sound : this.keyToSound.values()) {
			released += sound.releaseUnplayedFor(idleMillis);
		}
		return released;
	}

	public UnitSound getSound(final String key) {
		UnitSound sound = this.keyToSound.get(key);
		if (sound == null) {
			sound = UnitSound.create(this.dataSource, tableOf(key), key, "");
			this.keyToSound.put(key, sound);
		}
		return sound;
	}

	private DataTable tableOf(final String key) {
		if ((key != null) && (this.uiSoundsTable.get(key) == null)) {
			for (final DataTable table : this.otherTables) {
				if ((table != null) && (table.get(key) != null)) {
					return table;
				}
			}
		}
		return this.uiSoundsTable;
	}
}
