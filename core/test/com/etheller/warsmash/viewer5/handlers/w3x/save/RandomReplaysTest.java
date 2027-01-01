package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.function.BiFunction;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;

/**
 * Two players who press everything at random, also what they may not, in each kind of world: the replay ends every step
 * in the state of the recorded game, watched and skipped ahead, on the simulation's own thread and without it.
 */
class RandomReplaysTest {
	private static final int SEEDS = 3;
	private static final int STEPS = 160;
	private static final int[] ORDERS = { OrderIds.smart, OrderIds.attack, OrderIds.move, OrderIds.patrol, OrderIds.stop,
			OrderIds.holdposition, OrderIds.repair, OrderIds.dropitem, OrderIds.harvest };
	private static final String[] CHEATS = { "greedisgood 500", "whosyourdaddy", "iseedeadpeople", "warpten",
			"pointbreak", "thereisnospoon", "nothing at all" };
	private static final JassGameEventsWar3[] MOUSE = { JassGameEventsWar3.EVENT_PLAYER_MOUSE_DOWN,
			JassGameEventsWar3.EVENT_PLAYER_MOUSE_UP, JassGameEventsWar3.EVENT_PLAYER_MOUSE_MOVE };

	private static Random random(final int seed, final int step) {
		return new Random(((seed * 1000L) + step) * 0x9E3779B97F4A7C15L);
	}

	private static CUnit unit(final Random random, final ContinuedGame game) {
		final List<CUnit> units = game.game.getUnits();
		return units.isEmpty() ? null : units.get(random.nextInt(units.size()));
	}

	private static int abilityOf(final Random random, final CUnit unit) {
		final List<CAbility> abilities = unit.getAbilities();
		return (abilities.isEmpty() || (random.nextInt(4) == 0)) ? 0
				: abilities.get(random.nextInt(abilities.size())).getHandleId();
	}

	private static float place(final Random random) {
		return 300 + (random.nextFloat() * 1800);
	}

	static void press(final int seed, final int step, final ContinuedGame game) {
		if (step < 2) {
			return;
		}
		final Random random = random(seed, step);
		for (int presses = random.nextInt(4); presses > 0; presses--) {
			pressOnce(random, step, game);
		}
	}

	private static void pressOnce(final Random random, final int step, final ContinuedGame game) {
		final int player = random.nextInt(2);
		final int other = random.nextInt(4);
		final boolean flag = random.nextBoolean();
		final int kind = random.nextInt(30);
		final CUnit unit = unit(random, game);
		final CUnit second = unit(random, game);
		if (unit == null) {
			return;
		}
		// Most often one's own unit, now and then another's, which is refused.
		final int by = random.nextInt(5) == 0 ? player : Math.min(1, unit.getPlayerIndex());
		final int handle = unit.getHandleId();
		final int target = second.getHandleId();
		final int with = abilityOf(random, unit);
		final int alsoWith = abilityOf(random, second);
		final int order = ORDERS[random.nextInt(ORDERS.length)];
		final float x = place(random);
		final float y = place(random);
		final int number = random.nextInt(6);
		switch (kind) {
		case 0:
		case 1:
		case 2:
		case 3:
			game.command(by, to -> to.issuePointOrder(handle, with, order, x, y, flag));
			break;
		case 4:
		case 5:
		case 6:
		case 7:
			game.command(by, to -> to.issueTargetOrder(handle, with, order, target, flag));
			break;
		case 8:
		case 9:
			game.command(by, to -> to.issueImmediateOrder(handle, with, order, flag));
			break;
		case 10:
			game.command(by, to -> to.issueGroupPointOrder(new int[] { handle, target }, new int[] { with, alsoWith },
					order, new float[] { x, x + 90 }, new float[] { y, y }, flag));
			break;
		case 11:
			game.command(by, to -> to.issueDropItemAtPointOrder(handle, with, OrderIds.dropitem, target, x, y, flag));
			break;
		case 12:
			game.command(by, to -> to.issueDropItemAtTargetOrder(handle, with, OrderIds.dropitem, target, target, flag));
			break;
		case 13:
			game.command(by, to -> to.unitCancelTrainingItem(handle, number));
			break;
		case 14:
			game.command(player, to -> to.issueGuiPlayerEvent(261 + number));
			break;
		case 15:
			game.command(player, to -> to.selectUnits(new int[] { target }, new int[] { handle }));
			break;
		case 16:
			game.command(player, to -> to.chatMessage(number % 4, other, "-go \u0436\u6218 " + step));
			break;
		case 17:
			game.command(player, to -> to.clickDialogButton(handle, target));
			break;
		case 18:
			game.command(player, to -> to.setAlliance(other,
					CAllianceType.values()[random(number, step).nextInt(CAllianceType.values().length)].ordinal(), flag));
			break;
		case 19:
			game.command(player, to -> to.setAlliedVictory(flag));
			break;
		case 20:
			game.command(player, to -> to.transferResources(other, 40 * number, 30 * number));
			break;
		case 21:
			game.command(player, to -> to.fireGameEvent(JassGameEventsWar3.EVENT_GAME_SAVE.getEventId()));
			break;
		case 22:
			game.command(player, to -> to.saveGame("mine " + number));
			break;
		case 23:
			game.command(player, to -> to.cheat(CHEATS[(number + step) % CHEATS.length]));
			break;
		case 24:
			game.command(player, to -> to.setGamePaused(true));
			game.command(player, to -> to.setGamePaused(false));
			break;
		case 25:
			game.command(player, to -> to.minimapSignal(x, y));
			break;
		case 26:
			game.command(player, to -> to.trackableEvent(handle, flag));
			break;
		case 27:
			game.command(player, to -> to.mouseEvent(MOUSE[number % MOUSE.length].getEventId(), x, y, number));
			break;
		case 28:
			game.command(player, to -> to.syncData("own", flag ? "" : "\u0436 " + step));
			break;
		default:
			game.command(player, to -> to.keyEvent(60 + number, number % 4, flag));
			break;
		}
	}

	static void people(final int step, final ContinuedGame game) {
		if (step == 1) {
			for (int i = 0; i < 2; i++) {
				game.game.getPlayer(i).setController(CMapControl.USER);
				game.game.getPlayer(i).setSlotState(CPlayerSlotState.PLAYING);
			}
		}
	}

	@Test
	void fight() throws IOException {
		for (int seed = 1; seed <= SEEDS; seed++) {
			final int game = seed;
			ReplayedGameTest.playsTheSame(new ContinuedGameTest.Fight() {
				@Override
				void before(final int step, final ContinuedGame of) {
					super.before(step, of);
					people(step, of);
					press(game, step, of);
				}
			}, STEPS);
		}
	}

	@Test
	void harvest() throws IOException {
		for (int seed = 1; seed <= SEEDS; seed++) {
			final int game = seed;
			ReplayedGameTest.playsTheSame(new ContinuedGameTest.Harvest() {
				@Override
				void before(final int step, final ContinuedGame of) {
					super.before(step, of);
					people(step, of);
					press(game, step, of);
				}
			}, STEPS);
		}
	}

	@Test
	void town() throws IOException {
		for (int seed = 1; seed <= SEEDS; seed++) {
			final int game = seed;
			ReplayedGameTest.playsTheSame(new ContinuedGameTest.Town() {
				@Override
				void before(final int step, final ContinuedGame of) {
					super.before(step, of);
					people(step, of);
					if (step > 60) {
						// what the story itself has built by then is there
						press(game, step, of);
					}
				}
			}, STEPS);
		}
	}

	@Test
	void walks() throws IOException {
		for (int seed = 1; seed <= SEEDS; seed++) {
			final int game = seed;
			ReplayedGameTest.playsTheSame(new ContinuedGameTest.Walks() {
				@Override
				void before(final int step, final ContinuedGame of) {
					super.before(step, of);
					people(step, of);
					press(game, step, of);
				}
			}, STEPS);
		}
	}

	@Test
	void creeps() throws IOException {
		for (int seed = 1; seed <= SEEDS; seed++) {
			final int game = seed;
			ReplayedGameTest.playsTheSame(new ContinuedGameTest.Creeps() {
				@Override
				void before(final int step, final ContinuedGame of) {
					super.before(step, of);
					people(step, of);
					press(game, step, of);
				}
			}, STEPS);
		}
	}

	@Test
	void carriers() throws IOException {
		for (int seed = 1; seed <= SEEDS; seed++) {
			final int game = seed;
			ReplayedGameTest.playsTheSame(new ContinuedGameTest.Carriers() {
				@Override
				void before(final int step, final ContinuedGame of) {
					super.before(step, of);
					people(step, of);
					press(game, step, of);
				}
			}, STEPS);
		}
	}

	@Test
	void spells() throws IOException {
		for (int seed = 1; seed <= SEEDS; seed++) {
			final int game = seed;
			ReplayedGameTest.playsTheSame(new ContinuedGameTest.Spells() {
				@Override
				void before(final int step, final ContinuedGame of) {
					super.before(step, of);
					people(step, of);
					press(game, step, of);
				}
			}, STEPS);
		}
	}

	@Test
	void items() throws IOException {
		for (int seed = 1; seed <= SEEDS; seed++) {
			final int game = seed;
			ReplayedGameTest.playsTheSame(new ContinuedGameTest.Items() {
				@Override
				void before(final int step, final ContinuedGame of) {
					super.before(step, of);
					people(step, of);
					press(game, step, of);
				}
			}, STEPS);
		}
	}

	@Test
	void scripts() throws IOException {
		for (int seed = 1; seed <= SEEDS; seed++) {
			final int game = seed;
			ReplayedGameTest.playsTheSame(new ContinuedGameTest.Scripts() {
				@Override
				void before(final int step, final ContinuedGame of) {
					super.before(step, of);
					people(step, of);
					press(game, step, of);
				}
			}, STEPS);
		}
	}

	@Test
	void dialogsAndSounds() throws IOException {
		for (int seed = 1; seed <= SEEDS; seed++) {
			final int game = seed;
			ReplayedGameTest.playsTheSame(new ContinuedGameTest.DialogsAndSounds() {
				@Override
				void before(final int step, final ContinuedGame of) {
					super.before(step, of);
					people(step, of);
					press(game, step, of);
				}
			}, STEPS);
		}
	}

	@Test
	void commands() throws IOException {
		for (int seed = 1; seed <= SEEDS; seed++) {
			final int game = seed;
			ReplayedGameTest.playsTheSame(new ReplayedGameTest.Commands() {
				@Override
				void before(final int step, final ContinuedGame of) {
					super.before(step, of);
					people(step, of);
					press(game, step, of);
				}
			}, STEPS);
		}
	}

	@Test
	void everyCommand() throws IOException {
		for (int seed = 1; seed <= SEEDS; seed++) {
			final int game = seed;
			ReplayedGameTest.playsTheSame(new ReplayedGameTest.EveryCommand() {
				@Override
				void before(final int step, final ContinuedGame of) {
					super.before(step, of);
					people(step, of);
					press(game, step, of);
				}
			}, STEPS);
		}
	}
	@Test
	void fightSavedWhileRecordedAndGoneBackIn(@TempDir final Path dir) throws IOException {
		ReplayedGameTest.goesBackTheSame(new ContinuedGameTest.Fight() {
			@Override
			void before(final int step, final ContinuedGame of) {
				super.before(step, of);
				people(step, of);
				press(7, step, of);
			}
		}, STEPS, 23, dir);
	}

	@Test
	void itemsSavedWhileRecordedAndGoneBackIn(@TempDir final Path dir) throws IOException {
		ReplayedGameTest.goesBackTheSame(new ContinuedGameTest.Items() {
			@Override
			void before(final int step, final ContinuedGame of) {
				super.before(step, of);
				people(step, of);
				press(7, step, of);
			}
		}, STEPS, 23, dir);
	}

	@Test
	void spellsSavedWhileRecordedAndGoneBackIn(@TempDir final Path dir) throws IOException {
		ReplayedGameTest.goesBackTheSame(new ContinuedGameTest.Spells() {
			@Override
			void before(final int step, final ContinuedGame of) {
				super.before(step, of);
				people(step, of);
				press(7, step, of);
			}
		}, STEPS, 23, dir);
	}

	@Test
	void carriersSavedWhileRecordedAndGoneBackIn(@TempDir final Path dir) throws IOException {
		ReplayedGameTest.goesBackTheSame(new ContinuedGameTest.Carriers() {
			@Override
			void before(final int step, final ContinuedGame of) {
				super.before(step, of);
				people(step, of);
				press(7, step, of);
			}
		}, STEPS, 23, dir);
	}

	@Test
	void everyCommandSavedWhileRecordedAndGoneBackIn(@TempDir final Path dir) throws IOException {
		ReplayedGameTest.goesBackTheSame(new ReplayedGameTest.EveryCommand() {
			@Override
			void before(final int step, final ContinuedGame of) {
				super.before(step, of);
				people(step, of);
				press(7, step, of);
			}
		}, STEPS, 23, dir);
	}
	/** Another unit than in the recorded game dies at each of these steps, and what it was told goes on coming. */
	private static void killSome(final int seed, final int step, final ContinuedGame game) {
		if ((step >= 30) && ((step % 10) == 0)) {
			final CUnit unit = unit(random(seed + 100, step), game);
			if (unit != null) {
				unit.kill(game.game);
			}
		}
	}

	private static ContinuedGame.Story fight(final int seed, final boolean another) {
		return new ContinuedGameTest.Fight() {
			@Override
			void before(final int step, final ContinuedGame of) {
				super.before(step, of);
				people(step, of);
				press(seed, step, of);
				if (another) {
					killSome(seed, step, of);
				}
			}
		};
	}

	private static ContinuedGame.Story harvest(final int seed, final boolean another) {
		return new ContinuedGameTest.Harvest() {
			@Override
			void before(final int step, final ContinuedGame of) {
				super.before(step, of);
				people(step, of);
				press(seed, step, of);
				if (another) {
					killSome(seed, step, of);
				}
			}
		};
	}

	private static ContinuedGame.Story creeps(final int seed, final boolean another) {
		return new ContinuedGameTest.Creeps() {
			@Override
			void before(final int step, final ContinuedGame of) {
				super.before(step, of);
				people(step, of);
				press(seed, step, of);
				if (another) {
					killSome(seed, step, of);
				}
			}
		};
	}

	private static ContinuedGame.Story walks(final int seed, final boolean another) {
		return new ContinuedGameTest.Walks() {
			@Override
			void before(final int step, final ContinuedGame of) {
				super.before(step, of);
				people(step, of);
				press(seed, step, of);
				if (another) {
					killSome(seed, step, of);
				}
			}
		};
	}

	private static ContinuedGame.Story spells(final int seed, final boolean another) {
		return new ContinuedGameTest.Spells() {
			@Override
			void before(final int step, final ContinuedGame of) {
				super.before(step, of);
				people(step, of);
				press(seed, step, of);
				if (another) {
					killSome(seed, step, of);
				}
			}
		};
	}

	private static ContinuedGame.Story scripts(final int seed, final boolean another) {
		return new ContinuedGameTest.Scripts() {
			@Override
			void before(final int step, final ContinuedGame of) {
				super.before(step, of);
				people(step, of);
				press(seed, step, of);
				if (another) {
					killSome(seed, step, of);
				}
			}
		};
	}

	/** The checksum is counted over the interval's steps, so a change is found by the end of the next whole count. */
	@Test
	void aGameThatIsAnotherOneIsNoticedSoonAndPlaysOn() throws IOException {
		final List<BiFunction<Integer, Boolean, ContinuedGame.Story>> worlds = Arrays.asList(RandomReplaysTest::fight,
				RandomReplaysTest::harvest, RandomReplaysTest::creeps, RandomReplaysTest::walks,
				RandomReplaysTest::spells, RandomReplaysTest::scripts);
		for (int seed = 1; seed <= SEEDS; seed++) {
			for (final BiFunction<Integer, Boolean, ContinuedGame.Story> world : worlds) {
				ReplayedGameTest.goesOnApart(world.apply(seed, false), world.apply(seed, true), STEPS);
				final int noticed = ReplayedGameTest.noticedAfter(world.apply(seed, false), world.apply(seed, true), STEPS,
						30);
				assertTrue(noticed <= (2 * ReplayedGameTest.CHECKSUM_INTERVAL), noticed + " steps");
			}
		}
	}
}
