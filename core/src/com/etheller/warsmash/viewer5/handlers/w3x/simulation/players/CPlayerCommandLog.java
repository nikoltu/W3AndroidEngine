package com.etheller.warsmash.viewer5.handlers.w3x.simulation.players;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;

/**
 * The player commands a game applied, in order, each with the step it came after. Applying them again in the same
 * steps of the same game gives the same game. Every save holds the log, so a long game lets go of its oldest commands,
 * of which only the numbers are asked for later; those of the last minute are always there.
 */
public final class CPlayerCommandLog {
	/** So many commands are kept whenever they were given, and as many at once go when all of them are old. */
	static final int KEPT = 2048;
	private static final int KEPT_STEPS = 20 * 60;

	private final List<Entry> entries = new ArrayList<>();
	/** How many commands came before the first of the entries. */
	@SavedDefault("0")
	private int gone;
	/** How many of those were actions, by player; null while there are none. */
	@SavedDefault("null")
	private int[] goneActions;

	public void add(final int gameTurnTick, final int playerIndex, final byte[] command) {
		int old = 0;
		while (((old + (2 * KEPT)) <= this.entries.size())
				&& (this.entries.get((old + KEPT) - 1).gameTurnTick < (gameTurnTick - KEPT_STEPS))) {
			old += KEPT;
		}
		if (old > 0) {
			letGoOfOldest(old);
		}
		this.entries.add(new Entry(gameTurnTick, playerIndex, command));
	}

	private void letGoOfOldest(final int count) {
		for (int i = 0; i < count; i++) {
			final Entry entry = this.entries.get(i);
			if ((entry.playerIndex < 0) || !entry.isAction()) {
				continue;
			}
			if (this.goneActions == null) {
				this.goneActions = new int[entry.playerIndex + 1];
			}
			else if (this.goneActions.length <= entry.playerIndex) {
				this.goneActions = Arrays.copyOf(this.goneActions, entry.playerIndex + 1);
			}
			this.goneActions[entry.playerIndex]++;
		}
		this.entries.subList(0, count).clear();
		this.gone += count;
	}

	/** The commands still kept; the first of them is number {@link #getFirstKept()} of the game. */
	public List<Entry> getEntries() {
		return Collections.unmodifiableList(this.entries);
	}

	public int getFirstKept() {
		return this.gone;
	}

	/** A command by its number in the game, not before {@link #getFirstKept()}. */
	public Entry get(final int number) {
		return this.entries.get(number - this.gone);
	}

	/** The number of commands of the whole game. */
	public int size() {
		return this.gone + this.entries.size();
	}

	/**
	 * The commands a player gave that are actions in the sense of an actions-per-minute count: orders, selections,
	 * dialog clicks, alliance and resource changes and minimap signals; chat, cheats, pauses, saves and the events a
	 * map's scripts read from the mouse, keyboard and frames are not.
	 */
	public int countActions(final int playerIndex) {
		int actions = (this.goneActions == null) || (playerIndex < 0) || (playerIndex >= this.goneActions.length) ? 0
				: this.goneActions[playerIndex];
		for (final Entry entry : this.entries) {
			if ((entry.playerIndex == playerIndex) && entry.isAction()) {
				actions++;
			}
		}
		return actions;
	}

	public void clear() {
		this.entries.clear();
		this.gone = 0;
		this.goneActions = null;
	}

	public static final class Entry {
		private final int gameTurnTick;
		private final int playerIndex;
		private final byte[] command;

		public Entry(final int gameTurnTick, final int playerIndex, final byte[] command) {
			this.gameTurnTick = gameTurnTick;
			this.playerIndex = playerIndex;
			this.command = command;
		}

		/** The number of steps the game had made when the command was applied. */
		public int getGameTurnTick() {
			return this.gameTurnTick;
		}

		public int getPlayerIndex() {
			return this.playerIndex;
		}

		public byte[] getCommand() {
			return this.command.clone();
		}

		/** Whether the command, by the type of its first call, counts as an action; see {@link #countActions(int)}. */
		public boolean isAction() {
			if (this.command.length == 0) {
				return false;
			}
			switch (this.command[0]) {
			case CPlayerCommandCodec.TARGET_ORDER:
			case CPlayerCommandCodec.POINT_ORDER:
			case CPlayerCommandCodec.GROUP_POINT_ORDER:
			case CPlayerCommandCodec.DROP_ITEM_AT_POINT_ORDER:
			case CPlayerCommandCodec.DROP_ITEM_AT_TARGET_ORDER:
			case CPlayerCommandCodec.IMMEDIATE_ORDER:
			case CPlayerCommandCodec.CANCEL_TRAINING:
			case CPlayerCommandCodec.GUI_PLAYER_EVENT:
			case CPlayerCommandCodec.SELECT_UNITS:
			case CPlayerCommandCodec.CLICK_DIALOG_BUTTON:
			case CPlayerCommandCodec.SET_ALLIANCE:
			case CPlayerCommandCodec.SET_ALLIED_VICTORY:
			case CPlayerCommandCodec.TRANSFER_RESOURCES:
			case CPlayerCommandCodec.MINIMAP_SIGNAL:
				return true;
			default:
				return false;
			}
		}

		public void applyTo(final CPlayerUnitOrderListener listener) {
			CPlayerCommandCodec.decode(this.command, listener);
		}
	}
}
