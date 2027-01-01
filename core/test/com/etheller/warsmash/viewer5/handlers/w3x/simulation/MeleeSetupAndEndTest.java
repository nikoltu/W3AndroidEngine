package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.save.OldSaveWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.CBasePlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CPathingTextures;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapFlag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CRaceManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerGameResult;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/**
 * What the game setup's teams, races, handicaps, places and options make of the players a game starts with, and what is
 * left of them when a script takes them out of it: with two players up to twenty four, every second one a computer's.
 */
class MeleeSetupAndEndTest {
	private static final int SLOTS = 28;
	private static final CAllianceType[] MATES = { CAllianceType.PASSIVE, CAllianceType.HELP_REQUEST,
			CAllianceType.HELP_RESPONSE, CAllianceType.SHARED_XP, CAllianceType.SHARED_SPELLS,
			CAllianceType.SHARED_VISION };

	private static CRaceManager races() {
		final CRaceManager races = new CRaceManager();
		races.addRace("Human", 1, 1);
		races.addRace("Orc", 2, 2);
		races.addRace("Undead", 3, 3);
		races.addRace("NightElf", 4, 4);
		races.build();
		return races;
	}

	/** The players take every second slot, as long as there are enough: the ones between stay empty. */
	private static int slot(final int player, final int players) {
		return players <= 12 ? player * 2 : player;
	}

	private static War3MapConfig config(final int players, final int teams) {
		final War3MapConfig config = new War3MapConfig(SLOTS);
		for (int i = 0; i < SLOTS - 4; i++) {
			config.getPlayer(i).setTeam(0);
			config.getPlayer(i).setSlotState(CPlayerSlotState.EMPTY);
			config.getStartLoc(i).setX(100 * i);
			config.getStartLoc(i).setY(3000 - (100 * i));
		}
		for (int i = 0; i < players; i++) {
			final CBasePlayer player = config.getPlayer(slot(i, players));
			player.setController((i % 2) == 0 ? CMapControl.USER : CMapControl.COMPUTER);
			player.setSlotState(CPlayerSlotState.PLAYING);
			player.setTeam(i % teams);
			player.setStartLocationIndex((SLOTS - 5) - i);
			player.setHandicap(0.5f + ((i % 6) * 0.1f));
			player.setRacePref(races().getRacePreferenceById(1 + (i % 4)));
		}
		return config;
	}

	private static CSimulation game(final War3MapConfig config, final int seed) throws Exception {
		final int cells = 128;
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = cells;
		wpm.getSize()[1] = cells;
		wpm.setPathing(new short[cells * cells]);
		final Class<?> ground = Class.forName(OldSaveWorld.class.getName() + "$Ground");
		final Method terrain = OldSaveWorld.class.getDeclaredMethod("terrain", ground);
		terrain.setAccessible(true);
		final java.lang.reflect.Field flat = OldSaveWorld.class.getDeclaredField("FLAT");
		flat.setAccessible(true);
		return new CSimulation(config, 25, 1,
				new GameDataConstants(1, races(), SLOTS, null, false, false, false, 0, false, false),
				OldSaveWorld.table(OldSaveWorld.MISC + "\nFoodCeiling=90\n"), OldSaveWorld.objects(""),
				OldSaveWorld.objects(""), OldSaveWorld.objects(""), OldSaveWorld.objects(""), OldSaveWorld.objects(""),
				new DataTable(StringBundle.EMPTY), silent(SimulationRenderController.class), new CPathingTextures(null),
				new PathingGrid(wpm, new float[] { 0, 0 }), (CTerrainData) terrain.invoke(null, flat.get(null)),
				new Rectangle(0, 0, cells * 32, cells * 32), new Random(seed),
				silent(com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandErrorListener.class));
	}

	private static <T> T silent(final Class<T> type) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
				(proxy, method, args) -> null));
	}

	@ParameterizedTest
	@ValueSource(ints = { 2, 4, 12, 24 })
	void theTeamsOfTheLobbyStartAlliedAndNobodyElse(final int players) throws Exception {
		for (final int teams : new int[] { 1, 2, players }) {
			for (final boolean shared : new boolean[] { false, true }) {
				final War3MapConfig config = config(players, teams);
				config.setLobbyTeams(true);
				config.setMapFlag(CMapFlag.MAP_SHARED_ADVANCED_CONTROL, shared);
				final CSimulation game = game(config, 1);
				final String of = teams + " teams, shared " + shared;
				for (int i = 0; i < SLOTS - 4; i++) {
					final CPlayer player = game.getPlayer(i);
					final boolean plays = player.getSlotState() == CPlayerSlotState.PLAYING;
					int mates = 0;
					for (int j = 0; j < SLOTS - 4; j++) {
						if (i == j) {
							continue;
						}
						final boolean mate = plays && (game.getPlayer(j).getSlotState() == CPlayerSlotState.PLAYING)
								&& (game.getPlayer(j).getTeam() == player.getTeam());
						mates += mate ? 1 : 0;
						for (final CAllianceType type : MATES) {
							assertEquals(mate, player.hasAlliance(j, type), of + ": " + i + " to " + j + " " + type);
						}
						assertEquals(mate && shared, player.hasAlliance(j, CAllianceType.SHARED_CONTROL), of);
						assertEquals(mate && shared, player.hasAlliance(j, CAllianceType.SHARED_ADVANCED_CONTROL), of);
					}
					assertEquals(mates > 0 ? 1 : 0, player.getPlayerState(game, CPlayerState.ALLIED_VICTORY), of);
				}
			}
		}
	}

	@ParameterizedTest
	@ValueSource(ints = { 2, 4, 12, 24 })
	void everyPlayerHasTheRacePlaceHandicapAndFoodOfTheSetup(final int players) throws Exception {
		final War3MapConfig config = config(players, 2);
		// A place the map does not have.
		config.getPlayer(slot(1, players)).setStartLocationIndex(-1);
		final CSimulation game = game(config, 1);
		for (int i = 0; i < players; i++) {
			final CPlayer player = game.getPlayer(slot(i, players));
			assertEquals(1 + (i % 4), player.getRace().getId());
			assertEquals(0.5f + ((i % 6) * 0.1f), player.getHandicap());
			assertEquals(i == 1 ? 0 : 100 * ((SLOTS - 5) - i), player.getStartLocation()[0]);
			assertEquals(i == 1 ? 0 : 3000 - (100 * ((SLOTS - 5) - i)), player.getStartLocation()[1]);
			assertEquals(90, player.getFoodCapCeiling());
		}
	}

	@ParameterizedTest
	@ValueSource(ints = { 2, 4, 12, 24 })
	void randomRacesDrawsEveryRaceThePlayersMayChoose(final int players) throws Exception {
		final Set<Integer> drawn = new HashSet<>();
		for (int seed = 0; seed < 12; seed++) {
			final War3MapConfig config = config(players, players);
			config.setMapFlag(CMapFlag.MAP_RANDOM_RACES, true);
			for (int i = 0; i < players; i++) {
				// The last one's is fixed by the map.
				config.getPlayer(slot(i, players)).setRaceSelectable(i != (players - 1));
			}
			// Neighbouring seeds draw nearly the same first number; a game's comes from the whole range.
			final CSimulation game = game(config, seed * 0x9E3779B9);
			final CSimulation again = game(config, seed * 0x9E3779B9);
			for (int i = 0; i < players; i++) {
				final int race = game.getPlayer(slot(i, players)).getRace().getId();
				assertEquals(race, again.getPlayer(slot(i, players)).getRace().getId(), "the seed alone decides");
				if (i == (players - 1)) {
					assertEquals(1 + (i % 4), race);
				}
				else {
					drawn.add(race);
				}
			}
		}
		assertEquals(Set.of(1, 2, 3, 4), drawn);
	}

	@ParameterizedTest
	@ValueSource(ints = { 2, 24 })
	void theVisibilityChosenSetsTheFogAndTheMask(final int players) throws Exception {
		final CMapFlag[] choices = { null, CMapFlag.MAP_FOG_HIDE_TERRAIN, CMapFlag.MAP_FOG_MAP_EXPLORED,
				CMapFlag.MAP_FOG_ALWAYS_VISIBLE };
		final boolean[] fog = { true, true, true, false };
		final boolean[] mask = { true, true, false, false };
		for (int i = 0; i < choices.length; i++) {
			final War3MapConfig config = config(players, 2);
			if (choices[i] != null) {
				config.setMapFlag(choices[i], true);
			}
			final CSimulation game = game(config, 1);
			assertEquals(fog[i], TestObjects.get(game, "fogEnabled"), "fog with " + choices[i]);
			assertEquals(mask[i], TestObjects.get(game, "fogMaskEnabled"), "mask with " + choices[i]);
		}
	}

	private static final class Heard extends CPlayerEvent {
		private final List<String> heard;
		private final JassGameEventsWar3 event;

		private Heard(final CPlayer player, final JassGameEventsWar3 event, final List<String> heard) {
			super(null, player, null, event, null);
			this.heard = heard;
			this.event = event;
		}

		@Override
		public void fire(final CPlayer player, final TriggerExecutionScope scope) {
			this.heard.add(player.getId() + " " + this.event);
		}
	}

	private static Object playerNatives(final CSimulation game, final JassProgram program, final int local)
			throws Exception {
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(viewer, "localPlayerIndex", local);
		TestObjects.set(viewer, "simulation", game);
		TestObjects.set(viewer, "mapConfig", TestObjects.get(game, "mapConfig"));
		final Class<?> environmentType = Class.forName("com.etheller.warsmash.parsers.jass.Jass2$CommonEnvironment");
		final Object environment = TestObjects.allocate(environmentType);
		TestObjects.set(environment, "jassProgramVisitor", program);
		TestObjects.set(environment, "simulation", game);
		TestObjects.set(environment, "war3MapViewer", viewer);
		final Constructor<?> natives = Class.forName("com.etheller.warsmash.parsers.jass.PlayerNatives")
				.getDeclaredConstructor(environmentType);
		natives.setAccessible(true);
		return natives.newInstance(environment);
	}

	/** The first team wins together or the game is a draw, on the machine of a winner, of a loser and of a draw. */
	@ParameterizedTest
	@ValueSource(ints = { 2, 4, 12, 24 })
	void theLosersLeaveAndTheWinnersStay(final int players) throws Exception {
		for (final boolean draw : new boolean[] { false, true }) {
			for (int local = 0; local < 2; local++) {
				final CSimulation game = game(config(players, 2), 1);
				final JassProgram program = new JassProgram();
				final Object natives = playerNatives(game, program, slot(local, players));
				final List<String> heard = new ArrayList<>();
				final List<String> expected = new ArrayList<>();
				for (int i = 0; i < players; i++) {
					final CPlayer player = game.getPlayer(slot(i, players));
					for (final JassGameEventsWar3 event : new JassGameEventsWar3[] {
							JassGameEventsWar3.EVENT_PLAYER_DEFEAT, JassGameEventsWar3.EVENT_PLAYER_VICTORY,
							JassGameEventsWar3.EVENT_PLAYER_LEAVE }) {
						player.addEvent(new Heard(player, event, heard));
					}
				}
				for (int i = players - 1; i >= 0; i--) {
					final CPlayer player = game.getPlayer(slot(i, players));
					final CPlayerGameResult result = draw ? CPlayerGameResult.TIE
							: (i % 2) == 0 ? CPlayerGameResult.VICTORY : CPlayerGameResult.DEFEAT;
					for (int again = 0; again < 2; again++) {
						CorpseTestWorld.script(program, natives, "registerPlayers", "RemovePlayer",
								CorpseTestWorld.handle(player),
								CorpseTestWorld.handle(again == 0 ? result : CPlayerGameResult.NEUTRAL));
					}
					if (i != local) {
						expected.add(player.getId() + " " + (draw ? JassGameEventsWar3.EVENT_PLAYER_LEAVE
								: result == CPlayerGameResult.VICTORY ? JassGameEventsWar3.EVENT_PLAYER_VICTORY
										: JassGameEventsWar3.EVENT_PLAYER_DEFEAT));
					}
					assertEquals(result, player.getRemovedResult());
					assertEquals(result == CPlayerGameResult.VICTORY ? CPlayerSlotState.PLAYING : CPlayerSlotState.LEFT,
							player.getSlotState());
					assertEquals(result.ordinal(), player.getPlayerState(game, CPlayerState.GAME_RESULT));
					for (int j = 0; j < i; j++) {
						assertNull(game.getPlayer(slot(j, players)).getRemovedResult(), "the others play on");
						assertEquals(CPlayerSlotState.PLAYING, game.getPlayer(slot(j, players)).getSlotState());
					}
				}
				assertEquals(expected, heard);
			}
		}
	}

	/** Each player without a hall is shown to the players told of it, and to nobody any more once it is taken back. */
	@ParameterizedTest
	@ValueSource(ints = { 2, 4, 12, 24 })
	void aCrippledPlayerIsShownToThoseToldOfIt(final int players) throws Exception {
		final CSimulation game = game(config(players, 2), 1);
		final JassProgram program = new JassProgram();
		final Object natives = playerNatives(game, program, 0);
		for (final boolean oneByOne : new boolean[] { true, false }) {
			for (int i = 0; i < players; i++) {
				cripple(game, program, natives, i, players, true, false);
				// Told twice it is still one reveal.
				cripple(game, program, natives, i, players, true, false);
			}
			for (int i = 0; i < players; i++) {
				for (int j = 0; j < SLOTS; j++) {
					final int told = players <= 12 ? j / 2 : j;
					final boolean toldOf = (told < players) && (slot(told, players) == j) && ((told % 2) != (i % 2));
					assertEquals(toldOf,
							game.getPlayer(j).getCrippledPlayerFogModifier(slot(i, players)) != null, i + " to " + j);
				}
				cripple(game, program, natives, i, players, false, !oneByOne);
				for (int j = 0; j < SLOTS; j++) {
					assertNull(game.getPlayer(j).getCrippledPlayerFogModifier(slot(i, players)));
				}
			}
		}
	}

	private static void cripple(final CSimulation game, final JassProgram program, final Object natives,
			final int player, final int players, final boolean flag, final boolean emptyForce) {
		final List<CPlayer> told = new ArrayList<>();
		for (int j = 0; !emptyForce && (j < players); j++) {
			if ((j % 2) != (player % 2)) {
				told.add(game.getPlayer(slot(j, players)));
			}
		}
		assertTrue(emptyForce || !told.isEmpty());
		CorpseTestWorld.script(program, natives, "registerPlayers", "CripplePlayer",
				CorpseTestWorld.handle(game.getPlayer(slot(player, players))), CorpseTestWorld.handle(told),
				BooleanJassValue.of(flag));
	}
}
