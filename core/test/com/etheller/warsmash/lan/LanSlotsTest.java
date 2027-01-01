package com.etheller.warsmash.lan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.CBasePlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapFlag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapPlacement;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CRaceManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;

import net.warsmash.lan.LanGameSetup;
import net.warsmash.lan.client.LanClient;
import net.warsmash.lan.protocol.LanData;
import net.warsmash.lan.protocol.LanData.SlotInfo;
import net.warsmash.lan.protocol.LanProtocol;
import net.warsmash.lan.protocol.LanTimings;
import net.warsmash.lan.transport.LanLoop;

/** A lobby slot is the player of the same number: what the lobby says of a slot is put on that player and no other. */
class LanSlotsTest {
	private static CRaceManager races() {
		final CRaceManager manager = new CRaceManager();
		manager.addRace("Human", 1, 1);
		manager.addRace("Orc", 2, 2);
		manager.addRace("Undead", 3, 4);
		manager.addRace("NightElf", 4, 3);
		manager.build();
		return manager;
	}

	private static SlotInfo slot(final int index, final int kind, final String name, final int team, final int race) {
		final SlotInfo s = new SlotInfo();
		s.index = index;
		s.kind = kind;
		s.name = name;
		s.team = team;
		s.race = race;
		s.color = index;
		return s;
	}

	@Test
	void theSeatsOfAMapNumberedFromOneArePlayersOneAndEleven() {
		final War3MapConfig config = new War3MapConfig(28);
		final List<SlotInfo> slots = new ArrayList<SlotInfo>();
		for (int i = 0; i < 12; i++) {
			slots.add(slot(i, i == 0 || i == 6 ? LanProtocol.SLOT_UNUSED : LanProtocol.SLOT_CLOSED, "", i, 0));
		}
		slots.set(1, slot(1, LanProtocol.SLOT_HUMAN, "Host", 0, 0));
		slots.set(11, slot(11, LanProtocol.SLOT_HUMAN, "Guest", 1, 0));
		final CBasePlayer notASeat = config.getPlayer(0);
		notASeat.setController(CMapControl.NEUTRAL);

		LanGameStart.applySlots(slots, config, races());

		assertEquals(CMapControl.USER, config.getPlayer(1).getController());
		assertEquals(CPlayerSlotState.PLAYING, config.getPlayer(1).getSlotState());
		assertEquals("Host", config.getPlayer(1).getName());
		assertEquals(CMapControl.USER, config.getPlayer(11).getController());
		assertEquals("Guest", config.getPlayer(11).getName());
		assertEquals(0, config.getPlayer(1).getTeam());
		assertEquals(1, config.getPlayer(11).getTeam());
		assertEquals(CMapControl.NEUTRAL, config.getPlayer(0).getController(), "a seat the map lacks is left as it is");
		assertEquals(CMapControl.NONE, config.getPlayer(5).getController(), "a closed seat has no player");
		assertEquals(CPlayerSlotState.EMPTY, config.getPlayer(5).getSlotState());
	}

	@Test
	void whatTheMapFixesOfASeatIsNotTakenFromTheLobby() {
		final War3MapConfig config = new War3MapConfig(28);
		final CRaceManager races = races();
		config.getPlayer(2).setTeam(7);
		config.getPlayer(2).setRacePref(races.getRacePreferenceForRace(races.getRace(4)));
		config.getPlayer(3).setTeam(7);
		final SlotInfo fixed = slot(2, LanProtocol.SLOT_HUMAN, "Fixed", 0, 1);
		fixed.fixed = SlotInfo.FIXED_TEAM | SlotInfo.FIXED_RACE;
		final List<SlotInfo> slots = new ArrayList<SlotInfo>();
		slots.add(fixed);
		slots.add(slot(3, LanProtocol.SLOT_HUMAN, "Free", 0, 1));

		LanGameStart.applySlots(slots, config, races);

		assertEquals(7, config.getPlayer(2).getTeam(), "the team is the script's");
		assertTrue(config.getPlayer(2).isRacePrefSet(races.getRacePreferenceForRace(races.getRace(4))),
				"the race is the script's");
		assertEquals(0, config.getPlayer(3).getTeam(), "the lobby decides what the map leaves free");
		assertTrue(config.getPlayer(3).isRacePrefSet(races.getRacePreferenceForRace(races.getRace(1))));
	}

	@Test
	void theAdvancedOptionsOfTheLobbyAreThoseOfTheGame() throws IOException {
		final LanLoop loop = new LanLoop("test-options", new LanTimings());
		final LanClient client = new LanClient(loop, new LanClient.Config(), new LanClient.Listener() {
		});
		loop.shutdown();
		for (int i = 0; i < 16; i++) {
			final LanData.Options options = new LanData.Options();
			options.lockTeams = (i & 1) != 0;
			options.teamsTogether = (i & 2) != 0;
			options.fullSharedControl = (i & 4) != 0;
			options.randomRaces = (i & 8) != 0;
			final War3MapConfig config = new War3MapConfig(28);
			config.setPlacement(options.teamsTogether ? CMapPlacement.RANDOM : CMapPlacement.TEAMS_TOGETHER);
			config.setLobbyTeams(true);
			final LanGameSetup setup = new LanGameSetup();
			setup.options = options;
			new LanGameStart(client, setup, "Test.w3x").applyTo(config, races());
			assertEquals(options.lockTeams, config.isMapFlagSet(CMapFlag.MAP_LOCK_ALLIANCE_CHANGES), "options " + i);
			assertEquals(options.fullSharedControl, config.isMapFlagSet(CMapFlag.MAP_SHARED_ADVANCED_CONTROL),
					"options " + i);
			assertEquals(options.randomRaces, config.isMapFlagSet(CMapFlag.MAP_RANDOM_RACES), "options " + i);
			assertEquals(options.teamsTogether ? CMapPlacement.TEAMS_TOGETHER : CMapPlacement.RANDOM,
					config.getPlacement(), "options " + i);
		}
	}

	@Test
	void whatTheMapItselfLocksOrPlacesStays() {
		final War3MapConfig config = new War3MapConfig(28);
		config.setMapFlag(CMapFlag.MAP_LOCK_ALLIANCE_CHANGES, true);
		config.setPlacement(CMapPlacement.USE_MAP_SETTINGS);
		LanGameStart.applyOptions(new LanData.Options(), config);
		assertTrue(config.isMapFlagSet(CMapFlag.MAP_LOCK_ALLIANCE_CHANGES));
		assertEquals(CMapPlacement.USE_MAP_SETTINGS, config.getPlacement(), "a map without a lobby of its teams");
		config.setLobbyTeams(true);
		config.setPlacement(CMapPlacement.FIXED);
		LanGameStart.applyOptions(new LanData.Options(), config);
		assertEquals(CMapPlacement.FIXED, config.getPlacement());
	}
}
