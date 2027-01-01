package com.etheller.warsmash.lan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import com.etheller.warsmash.launcher.lan.LanLobbyView;
import com.etheller.warsmash.parsers.w3x.w3i.Force;
import com.etheller.warsmash.parsers.w3x.w3i.Player;
import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3i;
import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3iFlags;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.CBasePlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CRaceManager;

import net.warsmash.lan.maps.MapSeats;
import net.warsmash.lan.protocol.LanData.MapInfo;
import net.warsmash.lan.protocol.LanData.SlotInfo;
import net.warsmash.lan.protocol.LanProtocol;

/** Every kind of force setting: what each device's lobby shows of a seat is what the game starts with. */
class LanForcesTest {
	private static final int MAPS = 80;
	private static final int USER = 1;
	private static final int COMPUTER = 2;

	/** A map whose players are of all kinds, in up to eight forces with any of the forces' settings. */
	private static War3MapW3i map(final Random random) throws Exception {
		final War3MapW3i map = new War3MapW3i(null);
		long flags = 0;
		flags |= random.nextInt(3) != 0 ? War3MapW3iFlags.USE_CUSTOM_FORCES : 0;
		flags |= random.nextInt(3) == 0 ? War3MapW3iFlags.FIXED_PLAYER_SETTINGS_FOR_CUSTOM_FORCES : 0;
		TestObjects.set(map, "flags", flags);
		final long[] masks = new long[1 + random.nextInt(8)];
		for (int id = random.nextInt(2), users = 0; (id < 12) && ((users < 2) || (random.nextInt(4) != 0)); id++) {
			final Player player = new Player();
			final int type = users < 2 && id > 6 ? USER : 1 + random.nextInt(4);
			users += type == USER ? 1 : 0;
			TestObjects.set(player, "id", id);
			TestObjects.set(player, "type", type);
			TestObjects.set(player, "race", 1 + random.nextInt(4));
			map.getPlayers().add(player);
			masks[random.nextInt(masks.length)] |= 1L << id;
		}
		for (final long mask : masks) {
			final Force force = new Force();
			TestObjects.set(force, "playerMasks", mask);
			TestObjects.set(force, "flags", (long) random.nextInt(64));
			map.getForces().add(force);
		}
		return map;
	}

	private static int forceOf(final War3MapW3i map, final int id) {
		int force = 0;
		while ((map.getForces().get(force).getPlayerMasks() & (1L << id)) == 0) {
			force++;
		}
		return force;
	}

	private static CRaceManager races() {
		final CRaceManager manager = new CRaceManager();
		manager.addRace("Human", 1, 1);
		manager.addRace("Orc", 2, 2);
		manager.addRace("Undead", 3, 4);
		manager.addRace("NightElf", 4, 3);
		manager.build();
		return manager;
	}

	@Test
	@Timeout(120)
	void theLobbyShowsTheTeamsTheGameStartsWith() throws Exception {
		final CRaceManager races = races();
		int moreForces = 0;
		for (int seed = 1; seed <= MAPS; seed++) {
			final String what = "map " + seed;
			final Random random = new Random(seed * 7919L);
			final War3MapW3i info = map(random);
			final boolean forces = info.hasFlag(War3MapW3iFlags.USE_CUSTOM_FORCES);
			final MapSeats seats = LanGameStart.seats(info);
			final int[] layout = LanGameStart.playerLayout(info);
			final LanTestGame game = new LanTestGame(seed);
			game.observers = LanProtocol.OBSERVERS_OBSERVERS;
			game.lobby(2, p -> p.machine.radio(p.number == 0 ? 0 : 3, 5, 0));
			for (int i = random.nextInt(3); i >= 0; i--) {
				final War3MapW3i other = i == 0 ? info : map(random);
				final int[] size = LanGameStart.playerLayout(other);
				final MapInfo map = new MapInfo();
				map.name = "Map" + i + ".w3x";
				map.crc32 = random.nextInt();
				assertTrue(game.host.changeMap(map, null, size[0], size[1], LanGameStart.seats(other), false), what);
				game.run(200);
			}
			if (random.nextInt(3) == 0) {
				game.player(1).client.slotRequest(LanProtocol.REQUEST_OBSERVER, 0, 0, 0, 100);
				game.run(200);
			}
			final List<String> shown = new ArrayList<>();
			for (final LanTestGame.Player p : game.players) {
				final StringBuilder rows = new StringBuilder();
				for (final LanLobbyView.Row row : LanLobbyView.of(p.lobby, p.client.participantId(), null, -1).rows) {
					if ((row.kind != LanLobbyView.PLAYER) && (row.kind != LanLobbyView.COMPUTER)) {
						continue;
					}
					rows.append(row.slot).append(" team ").append(row.team).append(" race ").append(row.race).append('\n');
				}
				shown.add(rows.toString());
			}
			assertEquals(shown.get(0), shown.get(1), what);
			game.start();
			final War3MapConfig config = new War3MapConfig(28);
			for (final Player player : info.getPlayers()) {
				// as the editor writes the map's own function for it
				config.getPlayer(player.getId()).setTeam(forces ? forceOf(info, player.getId()) : 0);
				config.getPlayer(player.getId())
						.setRacePref(races.getRacePreferenceForRace(races.getRace(player.getRace())));
				config.getPlayer(player.getId()).setController(player.getType() == USER ? CMapControl.USER
						: player.getType() == COMPUTER ? CMapControl.COMPUTER : CMapControl.NEUTRAL);
			}
			LanGameStart.applySlots(game.player(1).setup.slots, config, races);
			final StringBuilder started = new StringBuilder();
			for (final SlotInfo s : game.player(1).setup.slots) {
				if ((s.kind == LanProtocol.SLOT_HUMAN) || (s.kind == LanProtocol.SLOT_COMPUTER)) {
					started.append(s.index).append(" team ").append(config.getPlayer(s.index).getTeam()).append(" race ")
							.append(s.race).append('\n');
				}
			}
			final int mask = layout[1];
			for (final Player player : info.getPlayers()) {
				final CBasePlayer playing = config.getPlayer(player.getId());
				final boolean seat = (mask & (1 << player.getId())) != 0;
				assertEquals(!seat, playing.getController() == CMapControl.NEUTRAL, what + ": neutral players have no seat");
				if (forces) {
					assertEquals(forceOf(info, player.getId()), playing.getTeam(), what + ", player " + player.getId());
				}
			}
			assertEquals(started.toString(), shown.get(1), what);
			moreForces += forces && (info.getForces().size() > Integer.bitCount(mask)) ? 1 : 0;
			assertEquals(forces, seats.customForces);
		}
		assertTrue(moreForces > 5, "maps with more forces than seats: " + moreForces);
	}
}
