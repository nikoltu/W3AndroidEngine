package com.etheller.warsmash.viewer5.handlers.w3x.ui.replay;

import java.util.Arrays;
import java.util.List;

import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandLog;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplay;

/**
 * How many actions every player made in the last minute of the game, counted from the commands the game keeps anyway:
 * the log of a game that is played, or the commands of the replay. As for the local player's own count, what one press
 * gives (a selection and its order, the same order to every selected unit) is one action: commands of one step count
 * once.
 */
final class WatcherActions {
	/** The commands in the order they are applied in. */
	private interface Commands {
		int size(CSimulation game);

		int tick(CSimulation game, int index);

		CPlayerCommandLog.Entry get(CSimulation game, int index);

		/** The number of the oldest command that is still there; those of the last minute are. */
		default int first(final CSimulation game) {
			return 0;
		}
	}

	private static final int SECONDS = 60;
	private static final int STEPS_PER_SECOND = Math.round(1 / WarsmashConstants.SIMULATION_STEP_TIME);

	private final Commands commands;
	private int next;
	private int lastTick;
	private int[][] counts = new int[0][];
	/** The second of the game each count is of. */
	private int[][] seconds = new int[0][];
	private int[] lastActionTick = new int[0];

	private WatcherActions(final Commands commands) {
		this.commands = commands;
	}

	static WatcherActions ofPlayedGame() {
		return new WatcherActions(new Commands() {
			@Override
			public int size(final CSimulation game) {
				return game.getPlayerCommandLog().size();
			}

			@Override
			public int tick(final CSimulation game, final int index) {
				return get(game, index).getGameTurnTick();
			}

			@Override
			public CPlayerCommandLog.Entry get(final CSimulation game, final int index) {
				return game.getPlayerCommandLog().get(index);
			}

			@Override
			public int first(final CSimulation game) {
				return game.getPlayerCommandLog().getFirstKept();
			}
		});
	}

	static WatcherActions ofReplay(final CReplay replay) {
		final List<CReplay.Command> recorded = replay.getCommands();
		return new WatcherActions(new Commands() {
			@Override
			public int size(final CSimulation game) {
				return recorded.size();
			}

			@Override
			public int tick(final CSimulation game, final int index) {
				return recorded.get(index).getTick();
			}

			@Override
			public CPlayerCommandLog.Entry get(final CSimulation game, final int index) {
				final CReplay.Command command = recorded.get(index);
				return new CPlayerCommandLog.Entry(command.getTick(), command.getPlayerIndex(), command.getBytes());
			}
		});
	}

	/** Counts what was done since the last read, up to the step the game is at. */
	void read(final CSimulation game) {
		final int tick = game.getGameTurnTick();
		final int players = game.getPlayers().size();
		if ((tick < this.lastTick) || (this.counts.length != players)) {
			this.next = 0;
			this.counts = new int[players][SECONDS];
			this.seconds = new int[players][SECONDS];
			this.lastActionTick = new int[players];
			Arrays.fill(this.lastActionTick, -1);
		}
		this.lastTick = tick;
		final int size = this.commands.size(game);
		if (this.next < size) {
			this.next = firstFrom(game, tick - (SECONDS * STEPS_PER_SECOND), size);
		}
		while ((this.next < size) && (this.commands.tick(game, this.next) <= tick)) {
			count(this.commands.get(game, this.next++));
		}
	}

	/** The first command not counted yet that is of this step or a later one: nobody asks for older ones. */
	private int firstFrom(final CSimulation game, final int tick, final int size) {
		int low = Math.max(this.next, this.commands.first(game));
		int high = size;
		while (low < high) {
			final int middle = (low + high) >>> 1;
			if (this.commands.tick(game, middle) < tick) {
				low = middle + 1;
			}
			else {
				high = middle;
			}
		}
		return low;
	}

	private void count(final CPlayerCommandLog.Entry command) {
		final int player = command.getPlayerIndex();
		final int tick = command.getGameTurnTick();
		if ((player < 0) || (player >= this.counts.length) || (tick == this.lastActionTick[player])
				|| !command.isAction()) {
			return;
		}
		this.lastActionTick[player] = tick;
		final int second = tick / STEPS_PER_SECOND;
		final int slot = second % SECONDS;
		if (this.seconds[player][slot] != second) {
			this.seconds[player][slot] = second;
			this.counts[player][slot] = 0;
		}
		this.counts[player][slot]++;
	}

	int perMinute(final int player) {
		final int oldest = (this.lastTick / STEPS_PER_SECOND) - SECONDS;
		int sum = 0;
		for (int i = 0; i < SECONDS; i++) {
			if (this.seconds[player][i] > oldest) {
				sum += this.counts[player][i];
			}
		}
		return sum;
	}
}
