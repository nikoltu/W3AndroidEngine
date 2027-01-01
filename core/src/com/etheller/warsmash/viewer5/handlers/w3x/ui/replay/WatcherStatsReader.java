package com.etheller.warsmash.viewer5.handlers.w3x.ui.replay;

import java.util.Arrays;
import java.util.List;
import java.util.function.LongSupplier;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadGuard;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit.QueueItemType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.replay.WatcherStats.HeroRow;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.replay.WatcherStats.PlayerRow;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.replay.WatcherStats.ProductionEntry;

/**
 * Reads {@link WatcherStats} from the simulation; only reads it. One reader belongs to one game.
 * <p>
 * {@link #refresh} runs on the thread that runs the simulation's steps, at the end of a step (or on the render thread
 * while it holds the simulation). {@link #current} is for the render thread, which gets a copy and never waits for a
 * step.
 */
public final class WatcherStatsReader {
	private static final long REFRESH_NANOS = 250_000_000L;

	private final LongSupplier nanoClock;
	private final WatcherActions actions;
	/** Simulation side. Its entries stay between two reads: those that go on keep their place, new ones come last. */
	private final WatcherStats read = new WatcherStats();
	/** Guarded by itself. */
	private final WatcherStats handedOver = new WatcherStats();
	/** Render side. */
	private final WatcherStats shown = new WatcherStats();
	private volatile int version;
	private int shownVersion;
	private boolean readAny;
	private int lastTick;
	private long lastNanos;
	/** The row of each player index, null for a player without one. */
	private PlayerRow[] rowOfPlayer = new PlayerRow[0];
	private int revivalCount;
	private int[] revivedHandles = new int[4];
	private float[] revivalProgress = new float[4];

	public WatcherStatsReader() {
		this(System::nanoTime);
	}

	WatcherStatsReader(final WatcherActions actions) {
		this(System::nanoTime, actions);
	}

	WatcherStatsReader(final LongSupplier nanoClock) {
		this(nanoClock, WatcherActions.ofPlayedGame());
	}

	WatcherStatsReader(final LongSupplier nanoClock, final WatcherActions actions) {
		this.nanoClock = nanoClock;
		this.actions = actions;
	}

	/**
	 * Reads the game if a step has run since the last read and that was a quarter of a second ago or more.
	 *
	 * @param force read in any case: after a seek or on a pause, when no later step may come to read at
	 */
	public void refresh(final CSimulation game, final boolean force) {
		SimThreadGuard.assertSim();
		final int tick = game.getGameTurnTick();
		if (!force && this.readAny && (tick == this.lastTick)) {
			return;
		}
		final long now = this.nanoClock.getAsLong();
		if (!force && this.readAny && ((now - this.lastNanos) < REFRESH_NANOS)) {
			return;
		}
		final boolean wentBack = this.readAny && (tick < this.lastTick);
		this.readAny = true;
		this.lastTick = tick;
		this.lastNanos = now;
		this.actions.read(game);
		readPlayers(game, wentBack);
		readProduction(game);
		for (int i = 0; i < this.read.playerCount; i++) {
			final PlayerRow row = this.read.players[i];
			readHeroes(game.getPlayer(row.playerIndex), row);
		}
		synchronized (this.handedOver) {
			this.handedOver.copyFrom(this.read);
			this.version++;
		}
	}

	/** Render thread: the values read last, the same object each time; without players before the first read. */
	public WatcherStats current() {
		if (this.version != this.shownVersion) {
			synchronized (this.handedOver) {
				this.shown.copyFrom(this.handedOver);
				this.shownVersion = this.version;
			}
		}
		return this.shown;
	}

	/** A victory leaves the slot playing and a defeat makes it left, so a slot that is neither never played. */
	private static boolean hasRow(final CSimulation game, final CPlayer player) {
		return (player != null) && (player.getId() < (game.getGameData().getMaxPlayers() - 4))
				&& ((player.getSlotState() == CPlayerSlotState.PLAYING)
						|| (player.getSlotState() == CPlayerSlotState.LEFT))
				&& ((player.getController() == CMapControl.USER)
						|| (player.getController() == CMapControl.COMPUTER));
	}

	private void readPlayers(final CSimulation game, final boolean wentBack) {
		final List<CPlayer> players = game.getPlayers();
		if (this.rowOfPlayer.length < players.size()) {
			this.rowOfPlayer = new PlayerRow[players.size()];
		}
		Arrays.fill(this.rowOfPlayer, null);
		this.read.playerCount = 0;
		for (int i = 0; i < players.size(); i++) {
			final CPlayer player = players.get(i);
			if (!hasRow(game, player)) {
				continue;
			}
			final PlayerRow row = this.read.addPlayer();
			if (wentBack || (row.playerIndex != i)) {
				row.productionCount = 0;
			}
			this.rowOfPlayer[i] = row;
			row.playerIndex = i;
			row.name = player.getName();
			row.color = player.getColor();
			row.team = player.getTeam();
			row.raceId = player.getRace() == null ? 0 : player.getRace().getId();
			row.computer = player.getController() == CMapControl.COMPUTER;
			row.gold = player.getGold();
			row.lumber = player.getLumber();
			row.foodUsed = player.getFoodUsed();
			row.foodCap = player.getFoodCapShown();
			row.upkeepLevel = game.getGameplayConstants().getUpkeepLevel(row.foodUsed);
			row.actionsPerMinute = row.computer ? -1 : this.actions.perMinute(i);
		}
	}

	private void readProduction(final CSimulation game) {
		this.revivalCount = 0;
		for (int i = 0; i < this.read.playerCount; i++) {
			final PlayerRow row = this.read.players[i];
			for (int j = 0; j < row.productionCount; j++) {
				row.production[j].count = 0;
			}
			row.knownProduction = row.productionCount;
		}
		final List<CUnit> units = game.getUnits();
		for (int i = 0, n = units.size(); i < n; i++) {
			final CUnit unit = units.get(i);
			final boolean building = unit.isConstructingOrUpgrading();
			if (!building && !unit.isBuildQueueActive()) {
				continue;
			}
			final PlayerRow row = this.rowOfPlayer[unit.getPlayerIndex()];
			if ((row == null) || unit.isDead() || unit.isRemovedFromGame()) {
				continue;
			}
			if (building) {
				final boolean upgrade = unit.isUpgrading();
				add(row, upgrade ? ProductionEntry.UPGRADE : ProductionEntry.CONSTRUCTION,
						(upgrade ? unit.getUpgradeIdType() : unit.getTypeId()).getValue(), unit,
						unit.getConstructionProgress(), unit.getConstructionDuration(game));
			}
			else {
				readQueue(game, unit, row);
			}
		}
		for (int i = 0; i < this.read.playerCount; i++) {
			settle(this.read.players[i]);
		}
	}

	private void readQueue(final CSimulation game, final CUnit unit, final PlayerRow row) {
		final War3ID[] queue = unit.getBuildQueue();
		final QueueItemType[] types = unit.getBuildQueueTypes();
		for (int i = 0; i < types.length; i++) {
			if (types[i] == null) {
				continue;
			}
			final int id = queue[i].getValue();
			final CUnit hero = types[i] == QueueItemType.HERO_REVIVE ? game.getUnit(id) : null;
			if ((types[i] == QueueItemType.HERO_REVIVE) && (hero == null)) {
				// no unit has the handle any more: there is neither a type nor a revival time to show
				continue;
			}
			final float elapsed = i == 0 ? unit.getConstructionProgress() : 0;
			final float duration = i == 0 ? unit.getBuildQueueItemTime(game, 0) : 0;
			if (hero != null) {
				addRevival(id, share(elapsed, duration));
				add(row, ProductionEntry.HERO_REVIVAL, hero.getTypeId().getValue(), unit, elapsed, duration);
			}
			else if (types[i] == QueueItemType.RESEARCH) {
				add(row, ProductionEntry.RESEARCH, id, unit, elapsed, duration)
						.level = game.getPlayer(unit.getPlayerIndex()).getTechtreeUnlocked(queue[i]);
			}
			else {
				add(row, ProductionEntry.TRAINING, id, unit, elapsed, duration);
			}
		}
	}

	private static ProductionEntry add(final PlayerRow row, final int kind, final int typeId, final CUnit producer,
			final float elapsed, final float duration) {
		final int producerTypeId = producer.getTypeId().getValue();
		final float progress = share(elapsed, duration);
		ProductionEntry entry = null;
		for (int i = 0; (i < row.productionCount) && (entry == null); i++) {
			final ProductionEntry other = row.production[i];
			if ((other.typeId == typeId) && (other.producerTypeId == producerTypeId) && (other.kind == kind)) {
				entry = other;
			}
		}
		if (entry == null) {
			entry = row.addProduction();
			entry.kind = kind;
			entry.typeId = typeId;
			entry.producerTypeId = producerTypeId;
			entry.count = 0;
		}
		if ((entry.count == 0) || (progress > entry.progress)) {
			entry.producerHandle = producer.getHandleId();
			entry.progress = progress;
			entry.elapsed = elapsed;
		}
		entry.count++;
		return entry;
	}

	/** Takes out what is no longer in work and puts what is new in the order it was begun. */
	private static void settle(final PlayerRow row) {
		final ProductionEntry[] entries = row.production;
		int kept = 0;
		int keptKnown = 0;
		for (int i = 0; i < row.productionCount; i++) {
			final ProductionEntry entry = entries[i];
			if (entry.count == 0) {
				continue;
			}
			entries[i] = entries[kept];
			entries[kept++] = entry;
			if (i < row.knownProduction) {
				keptKnown = kept;
			}
		}
		row.productionCount = kept;
		for (int i = keptKnown + 1; i < kept; i++) {
			final ProductionEntry entry = entries[i];
			int at = i;
			while ((at > keptKnown) && (entries[at - 1].elapsed < entry.elapsed)) {
				entries[at] = entries[at - 1];
				at--;
			}
			entries[at] = entry;
		}
	}

	private void addRevival(final int heroHandle, final float progress) {
		if (this.revivalCount == this.revivedHandles.length) {
			this.revivedHandles = Arrays.copyOf(this.revivedHandles, this.revivalCount * 2);
			this.revivalProgress = Arrays.copyOf(this.revivalProgress, this.revivalCount * 2);
		}
		this.revivedHandles[this.revivalCount] = heroHandle;
		this.revivalProgress[this.revivalCount++] = progress;
	}

	private void readHeroes(final CPlayer player, final PlayerRow row) {
		row.heroCount = 0;
		final List<CUnit> heroes = player.getHeroes();
		for (int i = 0; i < heroes.size(); i++) {
			final CUnit hero = heroes.get(i);
			if (hero.isHideHeroBar()) {
				continue;
			}
			final HeroRow out = row.addHero();
			out.handle = hero.getHandleId();
			out.typeId = hero.getTypeId().getValue();
			out.level = hero.getHeroData().getHeroLevel();
			out.dead = hero.isDead();
			out.life = out.dead ? 0 : share(hero.getLife(), hero.getMaximumLife());
			out.mana = out.dead ? 0 : share(hero.getMana(), hero.getMaximumMana());
			out.reviving = false;
			out.reviveProgress = 0;
			for (int j = 0; j < this.revivalCount; j++) {
				if (this.revivedHandles[j] == out.handle) {
					out.reviving = true;
					out.reviveProgress = this.revivalProgress[j];
				}
			}
		}
	}

	private static float share(final float part, final float whole) {
		return whole > 0 ? Math.max(0, Math.min(1, part / whole)) : 0;
	}
}
