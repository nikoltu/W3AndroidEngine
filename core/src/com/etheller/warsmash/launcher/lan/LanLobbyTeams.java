package com.etheller.warsmash.launcher.lan;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.etheller.warsmash.launcher.GameCatalog;
import com.etheller.warsmash.launcher.GlueText;

/**
 * The rows of a lobby under the names the map gives its forces (nations, tribes), as in Warcraft's own lobby. Rows
 * without such a name come first.
 */
public final class LanLobbyTeams {
	/** Rows that stand together. */
	public static final class Group {
		/** The force's name, which may be empty; null for rows without a heading. */
		public final String heading;
		public final List<LanLobbyView.Row> rows = new ArrayList<>();

		private Group(final String heading) {
			this.heading = heading;
		}
	}

	private LanLobbyTeams() {
	}

	/** @param map what the lobby's map says of itself, or null while that is not known */
	public static List<Group> of(final List<LanLobbyView.Row> rows, final GameCatalog.MapDetails map) {
		final Group unnamed = new Group(null);
		if ((map == null) || !map.customForces || (map.forces.size() <= 1)) {
			unnamed.rows.addAll(rows);
			return Collections.singletonList(unnamed);
		}
		final List<Group> groups = new ArrayList<>();
		for (int force = 0; force < map.forces.size(); force++) {
			final Group group = new Group(GlueText.plain(map.forces.get(force)));
			boolean used = false;
			for (final LanLobbyView.Row row : rows) {
				if (forceOf(row, rows.size(), map) == force) {
					group.rows.add(row);
					used |= row.kind != LanLobbyView.CLOSED;
				}
			}
			if (used) {
				groups.add(group);
			}
		}
		for (final LanLobbyView.Row row : rows) {
			boolean named = false;
			for (final Group group : groups) {
				named |= group.rows.contains(row);
			}
			if (!named) {
				unnamed.rows.add(row);
			}
		}
		if (!unnamed.rows.isEmpty()) {
			groups.add(0, unnamed);
		}
		return groups;
	}

	/** The force the map puts the slot in, unless another team was chosen for it; -1 for none. */
	private static int forceOf(final LanLobbyView.Row row, final int offered, final GameCatalog.MapDetails map) {
		int own = -1;
		for (final GameCatalog.Slot slot : map.slots) {
			if (slot.id == row.slot) {
				own = slot.force;
				break;
			}
		}
		if (row.teamIsForce) {
			return row.team;
		}
		// The lobby has a slot without a force in the first team and keeps the number of a team under that of the slots.
		final int team = Math.min(Math.max(own, 0), offered - 1);
		return row.team == team ? own : row.team;
	}
}
