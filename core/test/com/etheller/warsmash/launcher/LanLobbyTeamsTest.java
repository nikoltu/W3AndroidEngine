package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.launcher.lan.LanLobbyTeams;
import com.etheller.warsmash.launcher.lan.LanLobbyView;

/** Which headings the LAN lobby shows over its players. */
class LanLobbyTeamsTest {
	/** @param forceOfSlot the force of each slot of the map, -1 for none */
	private static GameCatalog.MapDetails map(final List<String> forces, final int... forceOfSlot) {
		final GameCatalog.MapDetails map = new GameCatalog.MapDetails("map.w3x");
		map.customForces = true;
		map.forces.addAll(forces);
		for (int i = 0; i < forceOfSlot.length; i++) {
			final GameCatalog.Slot slot = new GameCatalog.Slot(i, 1, 0, "");
			slot.force = forceOfSlot[i];
			map.slots.add(slot);
		}
		return map;
	}

	private static List<LanLobbyView.Row> players(final int... teams) {
		final List<LanLobbyView.Row> rows = new ArrayList<>();
		for (int i = 0; i < teams.length; i++) {
			final LanLobbyView.Row row = new LanLobbyView.Row();
			row.slot = i;
			row.team = teams[i];
			rows.add(row);
		}
		return rows;
	}

	private static String shown(final List<LanLobbyView.Row> rows, final GameCatalog.MapDetails map) {
		final StringBuilder text = new StringBuilder();
		for (final LanLobbyTeams.Group group : LanLobbyTeams.of(rows, map)) {
			text.append(group.heading == null ? "-" : "[" + group.heading + "]");
			for (final LanLobbyView.Row row : group.rows) {
				text.append(' ').append(row.slot);
			}
			text.append(' ');
		}
		return text.toString().trim();
	}

	@Test
	void playersStandUnderTheirForceInTheOrderOfTheMap() {
		assertEquals("[North] 1 3 [South] 0 2",
				shown(players(1, 0, 1, 0), map(List.of("|cffff0000North|r", "South"), 1, 0, 1, 0)));
	}

	@Test
	void mapsWithoutForcesOfTheirOwnHaveNoHeadings() {
		final GameCatalog.MapDetails melee = map(List.of("Force 1", "Force 2"), 0, 1);
		melee.customForces = false;
		assertEquals("- 0 1", shown(players(0, 1), melee));
		assertEquals("- 0 1", shown(players(0, 0), map(List.of("All"), 0, 0)));
		assertEquals("- 0 1", shown(players(0, 1), null));
	}

	@Test
	void aPlayerWhoChangesTeamMovesUnderTheOtherHeading() {
		final GameCatalog.MapDetails map = map(List.of("North", "South"), 0, 0, 1, 1);
		assertEquals("[North] 0 1 [South] 2 3", shown(players(0, 0, 1, 1), map));
		assertEquals("[North] 1 [South] 0 2 3", shown(players(1, 0, 1, 1), map));
		assertEquals("- 0 [North] 1 [South] 2 3", shown(players(3, 0, 1, 1), map), "a team the map has no force for");
	}

	@Test
	void aForceWithoutPlayersOrOpenSlotsHasNoHeading() {
		final GameCatalog.MapDetails map = map(List.of("North", "Nobody", "South"), 0, 0, 2, 2);
		final List<LanLobbyView.Row> rows = players(0, 0, 2, 2);
		assertEquals("[North] 0 1 [South] 2 3", shown(rows, map));
		rows.get(0).kind = LanLobbyView.CLOSED;
		rows.get(1).kind = LanLobbyView.OPEN;
		assertEquals("[North] 0 1 [South] 2 3", shown(rows, map));
		rows.get(1).kind = LanLobbyView.CLOSED;
		assertEquals("- 0 1 [South] 2 3", shown(rows, map));
	}

	@Test
	void aForceNumberAboveTheSlotsAndASlotWithoutForceStayWhereTheMapHasThem() {
		// Two seats: the lobby shows team 2 of the map as its highest, 1.
		assertEquals("[Middle] 0 [South] 1", shown(players(1, 1), map(List.of("Empty", "Middle", "South"), 1, 2)));
		assertEquals("- 0 [South] 1", shown(players(0, 1), map(List.of("North", "South"), -1, 1)));
	}

	@Test
	void anUnnamedForceStillHasItsHeading() {
		assertEquals("[] 0 [South] 1", shown(players(0, 1), map(List.of("", "South"), 0, 1)));
	}
}
