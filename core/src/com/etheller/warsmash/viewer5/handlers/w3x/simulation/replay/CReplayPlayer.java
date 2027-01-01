package com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.ChecksumSteps;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameCache;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandCheck;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandCodec;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;

/**
 * Plays a replay on a game started from its header: the recorded commands are applied in the steps they were
 * applied in, through the same executor as in the game, the AI and the scripts run again, and the game's checksum is
 * compared with the recorded one wherever there is one. The first step where they differ is the desync step.
 */
public final class CReplayPlayer {
	private static final int MOST_NARROWINGS = 5;
	private static final int MOST_TOLD = 12;
	private static final int LONGEST_TOLD = 300;

	private final CReplay replay;
	private final CSimulation game;
	private final ChecksumSteps checksum;
	private final CPlayerUnitOrderListener[] executors;
	private final List<CPlayerUnitOrderExecutor> players = new ArrayList<>();
	private final CPlayerCommandCheck check;
	private int nextCommand;
	private int nextChecksum;
	private int nextCacheRead;
	private int nextLocalValue;
	private int nextLocalInt;
	private int nextLocalText;
	private int nextLocalFile;
	private boolean localValuesRanOut;
	private ChatListener chatListener;
	private int checksumsCompared;
	private int desyncTick = -1;
	private int desyncs;
	/** The last step whose checksum was the recorded one. */
	private int lastSameTick;
	/** What may have gone another way first, until the next checksums leave little of it; null when it is told. */
	private SimulationChecksum.Suspects suspects;
	private int narrowings;

	/** A player that makes the game's checksum all at once, as the replays of format 7 and before have it. */
	public CReplayPlayer(final CReplay replay, final CSimulation game, final ToIntFunction<CSimulation> checksum) {
		this(replay, game, ChecksumSteps.whole(replay.getHeader().getChecksumInterval(), checksum));
	}

	public CReplayPlayer(final CReplay replay, final CSimulation game, final ChecksumSteps checksum) {
		this.replay = replay;
		this.game = game;
		this.executors = new CPlayerUnitOrderListener[game.getGameData().getMaxPlayers()];
		this.checksum = checksum;
		this.check = new CPlayerCommandCheck(game.getGameData().getMaxPlayers());
	}

	/** Told of each chat line a recorded player sent, as the playback applies it. */
	public interface ChatListener {
		void chat(int senderIndex, int recipient, int recipientPlayerIndex, String message);
	}

	public void setChatListener(final ChatListener chatListener) {
		this.chatListener = chatListener;
	}

	/** How far a playback has read the replay, for a game that goes on from a save made there. */
	public static final class Position {
		private final int command;
		private final int checksum;
		private final int cacheRead;
		private final int localValue;
		private final int localInt;
		private final int localText;
		private final int localFile;
		private final boolean localValuesRanOut;
		private final int checksumsCompared;
		private final int desyncTick;
		private final int desyncs;
		private final int lastSameTick;

		private Position(final CReplayPlayer player) {
			this.command = player.nextCommand;
			this.checksum = player.nextChecksum;
			this.cacheRead = player.nextCacheRead;
			this.localValue = player.nextLocalValue;
			this.localInt = player.nextLocalInt;
			this.localText = player.nextLocalText;
			this.localFile = player.nextLocalFile;
			this.localValuesRanOut = player.localValuesRanOut;
			this.checksumsCompared = player.checksumsCompared;
			this.desyncTick = player.desyncTick;
			this.desyncs = player.desyncs;
			this.lastSameTick = player.lastSameTick;
		}
	}

	/** Between two steps, when {@link #isWhole}. */
	public Position position() {
		return new Position(this);
	}

	/**
	 * Goes on from there; before the first step. Loading a save starts the scripts, which read some values anew: only
	 * now is the reading put where it was.
	 */
	public void goOnFrom(final Position position) {
		this.nextCommand = position.command;
		this.nextChecksum = position.checksum;
		this.nextCacheRead = position.cacheRead;
		this.nextLocalValue = position.localValue;
		this.nextLocalInt = position.localInt;
		this.nextLocalText = position.localText;
		this.nextLocalFile = position.localFile;
		this.localValuesRanOut = position.localValuesRanOut;
		this.checksumsCompared = position.checksumsCompared;
		this.desyncTick = position.desyncTick;
		this.desyncs = position.desyncs;
		this.lastSameTick = position.lastSameTick;
	}

	/**
	 * Whether a saved game and a {@link Position} hold everything at this step: no checksum is under way, and no
	 * player's data has come in part.
	 */
	public boolean isWhole() {
		if (this.checksum.isUnderWay()) {
			return false;
		}
		for (final CPlayerUnitOrderExecutor player : this.players) {
			if (player.isDataIncomplete()) {
				return false;
			}
		}
		return true;
	}

	/** Whether the game may make its next step. */
	public boolean canStep() {
		return this.game.getGameTurnTick() < this.replay.getLastTick();
	}

	public boolean isFinished() {
		return !canStep();
	}

	/** Applies the commands recorded after the step the game is at, just before its next step. */
	public void beforeStep() {
		final int tick = this.game.getGameTurnTick();
		final List<CReplay.Command> commands = this.replay.getCommands();
		while ((this.nextCommand < commands.size()) && (commands.get(this.nextCommand).getTick() <= tick)) {
			final CReplay.Command command = commands.get(this.nextCommand++);
			final CPlayerUnitOrderListener executor = executor(command.getPlayerIndex());
			if (executor == null) {
				continue;
			}
			if (!this.check.accepts(command.bytes())) {
				// As the host of a network game: a command no interface makes is nobody's.
				Log.error("Replay: broken command at step " + command.getTick());
				continue;
			}
			final boolean before = this.game.setAtWork(true);
			try {
				CPlayerCommandCodec.decode(command.bytes(), executor);
			}
			finally {
				this.game.setAtWork(before);
			}
		}
	}

	/** Compares the game with the replay after a step. */
	public void afterStep() {
		final boolean finished = this.checksum.afterStep(this.game);
		final int tick = this.game.getGameTurnTick();
		final CReplay.Checksum last = this.replay.getFinalChecksum();
		if ((last != null) && (last.getTick() == tick) && this.checksum.canFinish()) {
			compare(tick, last.getValue(), this.checksum.finalValue(this.game));
		}
		final List<CReplay.Checksum> checksums = this.replay.getChecksums();
		while ((this.nextChecksum < checksums.size()) && (checksums.get(this.nextChecksum).getTick() < tick)) {
			this.nextChecksum++;
		}
		if (finished && (this.nextChecksum < checksums.size()) && (checksums.get(this.nextChecksum).getTick() == tick)) {
			final CReplay.Checksum recorded = checksums.get(this.nextChecksum++);
			final boolean first = this.desyncTick < 0;
			compare(tick, recorded.getValue(), this.checksum.value());
			if (this.desyncTick < 0) {
				this.lastSameTick = tick;
			}
			else if (first || (this.suspects != null)) {
				tellDifference(tick, recorded.marks(), this.checksum.marks(), first);
			}
		}
	}

	private void compare(final int tick, final int recorded, final int now) {
		this.checksumsCompared++;
		if (now != recorded) {
			this.desyncs++;
			if (this.desyncTick < 0) {
				this.desyncTick = tick;
				Log.warn("Replay desync at step " + tick + ": recorded " + Integer.toHexString(recorded) + ", played "
						+ Integer.toHexString(now));
			}
		}
	}

	/** In the log, which is in the file a problem report makes, beside the replay. */
	private void tellDifference(final int tick, final byte[] recorded, final byte[] played, final boolean first) {
		if ((recorded == null) || (played == null) || (recorded.length != played.length)) {
			return;
		}
		final int turn = tick / this.replay.getHeader().getChecksumInterval();
		if (first) {
			this.suspects = new SimulationChecksum.Suspects(this.game, recorded, played, turn);
			final StringBuilder text = new StringBuilder("Replay desync: the same at step ").append(this.lastSameTick)
					.append(", another game at step ").append(tick).append(", different: ")
					.append(String.join(", ", SimulationChecksum.differentParts(recorded, played)));
			addCommands(text);
			addObjects(text);
			Log.warn(text.toString());
		}
		else if (this.suspects.narrow(recorded, played, turn)) {
			final StringBuilder text = new StringBuilder("Replay desync: by the checksum of step ").append(tick);
			addObjects(text);
			Log.warn(text.toString());
		}
		if ((this.suspects.objects().size() <= 1) || (++this.narrowings > MOST_NARROWINGS)) {
			this.suspects = null;
		}
	}

	private void addCommands(final StringBuilder text) {
		int told = 0;
		for (int i = this.nextCommand - 1; (i >= 0) && (told <= MOST_TOLD); i--) {
			final CReplay.Command command = this.replay.getCommands().get(i);
			if (command.getTick() < (this.lastSameTick - this.replay.getHeader().getChecksumInterval())) {
				break;
			}
			told++;
			text.append("\n  before it, at step ").append(command.getTick()).append(", player ")
					.append(command.getPlayerIndex() + 1).append(": command ")
					.append(command.bytes().length == 0 ? -1 : command.bytes()[0]);
		}
	}

	private void addObjects(final StringBuilder text) {
		final List<String> objects = this.suspects.objects();
		text.append("\n  objects that may be the first: ").append(objects.size());
		for (int i = 0; (i < objects.size()) && (i < MOST_TOLD); i++) {
			final String object = objects.get(i);
			text.append("\n  ").append(object, 0, Math.min(object.length(), LONGEST_TOLD));
		}
	}

	/** The game cache files as the recorded game read them, in the same order; nothing is written. */
	public CGameCache.Disk recordedDisk() {
		return new CGameCache.Disk() {
			@Override
			public byte[] read() {
				final List<CReplay.CacheRead> reads = CReplayPlayer.this.replay.getCacheReads();
				if (CReplayPlayer.this.nextCacheRead >= reads.size()) {
					Log.warn("Replay: the game reads the game caches more often than recorded");
					return null;
				}
				return reads.get(CReplayPlayer.this.nextCacheRead++).getBytes();
			}

			@Override
			public boolean write(final byte[] bytes) {
				return true;
			}
		};
	}

	/**
	 * The local value a script reads, as the recorded game's script read it, in the same order. Past the recorded
	 * ones the playback's own value is the best there is.
	 */
	public float localValue(final float value) {
		if (this.nextLocalValue >= this.replay.getLocalValueCount()) {
			localValuesRanOut();
			return value;
		}
		return this.replay.getLocalValue(this.nextLocalValue++);
	}

	/** As {@link #localValue}, a whole number or a flag. */
	public int localInt(final int value) {
		if (this.nextLocalInt >= this.replay.localIntCount()) {
			localValuesRanOut();
			return value;
		}
		return this.replay.localInt(this.nextLocalInt++);
	}

	/** As {@link #localValue}, a text. */
	public String localText(final String text) {
		if (this.nextLocalText >= this.replay.getLocalTexts().size()) {
			localValuesRanOut();
			return text;
		}
		return this.replay.getLocalTexts().get(this.nextLocalText++);
	}

	/** As {@link #localValue}, a file of the player's, null when there was none. */
	public byte[] localFile(final byte[] bytes) {
		if (this.nextLocalFile >= this.replay.getLocalFiles().size()) {
			localValuesRanOut();
			return bytes;
		}
		return this.replay.getLocalFiles().get(this.nextLocalFile++).getBytes();
	}

	private void localValuesRanOut() {
		if (!this.localValuesRanOut) {
			this.localValuesRanOut = true;
			Log.warn("Replay: the scripts read more local values than recorded, from step "
					+ this.game.getGameTurnTick());
		}
	}

	private CPlayerUnitOrderListener executor(final int playerIndex) {
		if ((playerIndex < 0) || (playerIndex >= this.executors.length)) {
			return null;
		}
		if (this.executors[playerIndex] == null) {
			final CPlayerUnitOrderExecutor player = new CPlayerUnitOrderExecutor(this.game, playerIndex);
			this.players.add(player);
			this.executors[playerIndex] = new CReplayCommands(player,
					(recipient, recipientPlayerIndex, message) -> {
						if (this.chatListener != null) {
							this.chatListener.chat(playerIndex, recipient, recipientPlayerIndex, message);
						}
					});
		}
		return this.executors[playerIndex];
	}

	public CReplay getReplay() {
		return this.replay;
	}

	public int getChecksumsCompared() {
		return this.checksumsCompared;
	}

	/** The first step whose checksum differs from the recorded one, or -1. */
	public int getDesyncTick() {
		return this.desyncTick;
	}

	public int getDesyncCount() {
		return this.desyncs;
	}

	public int getCommandsApplied() {
		return this.nextCommand;
	}

	/** One line for logs and test tools. */
	public String report() {
		return "result=" + (this.desyncTick < 0 ? "OK" : "DESYNC") + " steps=" + this.game.getGameTurnTick()
				+ " lastStep=" + this.replay.getLastTick() + " complete=" + this.replay.isComplete() + " commands="
				+ this.nextCommand + "/" + this.replay.getCommands().size() + " checksums=" + this.checksumsCompared
				+ "/" + (this.replay.getChecksums().size() + (this.replay.getFinalChecksum() == null ? 0 : 1))
				+ " desyncStep=" + this.desyncTick + " desyncs="
				+ this.desyncs;
	}
}
