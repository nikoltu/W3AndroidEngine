package com.etheller.warsmash.parsers.w3x.objectdata;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.atomic.AtomicInteger;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.ObjectData;
import com.etheller.warsmash.units.StandardObjectData;
import com.etheller.warsmash.units.StandardObjectData.WarcraftData;
import com.etheller.warsmash.units.collapsed.CollapsedObjectData;
import com.etheller.warsmash.units.custom.WTS;
import com.etheller.warsmash.units.custom.WTSFile;
import com.etheller.warsmash.units.manager.MutableObjectData.WorldEditorDataType;
import com.etheller.warsmash.util.WorldEditStrings;

public final class Warcraft3MapRuntimeObjectData {
	private final ObjectData units;
	private final ObjectData items;
	private final ObjectData destructibles;
	private final ObjectData doodads;
	private final ObjectData abilities;
	private final ObjectData buffs;
	private final ObjectData upgrades;
	private final DataTable standardUpgradeEffectMeta;
	private final List<ObjectData> datas;
	private transient Map<WorldEditorDataType, ObjectData> typeToData = new HashMap<>();
	private final WTS wts;

	public Warcraft3MapRuntimeObjectData(final ObjectData units, final ObjectData items, final ObjectData destructibles,
			final ObjectData doodads, final ObjectData abilities, final ObjectData buffs, final ObjectData upgrades,
			final DataTable standardUpgradeEffectMeta, final WTS wts) {
		this.units = units;
		this.items = items;
		this.destructibles = destructibles;
		this.doodads = doodads;
		this.abilities = abilities;
		this.buffs = buffs;
		this.upgrades = upgrades;
		this.standardUpgradeEffectMeta = standardUpgradeEffectMeta;
		this.datas = new ArrayList<>();
		this.datas.add(units);
		this.typeToData.put(WorldEditorDataType.UNITS, units);
		this.datas.add(items);
		this.typeToData.put(WorldEditorDataType.ITEM, items);
		this.datas.add(destructibles);
		this.typeToData.put(WorldEditorDataType.DESTRUCTIBLES, destructibles);
		this.datas.add(doodads);
		this.typeToData.put(WorldEditorDataType.DOODADS, doodads);
		this.datas.add(abilities);
		this.typeToData.put(WorldEditorDataType.ABILITIES, abilities);
		this.datas.add(buffs);
		this.typeToData.put(WorldEditorDataType.BUFFS_EFFECTS, buffs);
		this.datas.add(upgrades);
		this.typeToData.put(WorldEditorDataType.UPGRADES, upgrades);
		for (final ObjectData data : this.datas) {
		}
		this.wts = wts;
	}

	public ObjectData getDataByType(final WorldEditorDataType type) {
		return this.typeToData.get(type);
	}

	public ObjectData getUnits() {
		return this.units;
	}

	public ObjectData getItems() {
		return this.items;
	}

	public ObjectData getDestructibles() {
		return this.destructibles;
	}

	public ObjectData getDoodads() {
		return this.doodads;
	}

	public ObjectData getAbilities() {
		return this.abilities;
	}

	public ObjectData getBuffs() {
		return this.buffs;
	}

	public ObjectData getUpgrades() {
		return this.upgrades;
	}

	public DataTable getStandardUpgradeEffectMeta() {
		return this.standardUpgradeEffectMeta;
	}

	public List<ObjectData> getDatas() {
		return this.datas;
	}

	public WTS getWts() {
		return this.wts;
	}

	public static WTS loadWTS(final DataSource dataSource) throws IOException {
		return WTSFile.read(dataSource, "war3map.wts");
	}

	public static WTS loadCampaignWTS(final DataSource dataSource) throws IOException {
		return WTSFile.read(dataSource, "war3campaign.wts");
	}

	public static Warcraft3MapRuntimeObjectData load(final DataSource dataSource, final boolean inlineWTS)
			throws IOException {
		final WTS wts = loadWTS(dataSource);
		return load(dataSource, inlineWTS, wts);
	}

	public static Warcraft3MapRuntimeObjectData load(final DataSource dataSource, final boolean inlineWTS,
			final WTS wts) throws IOException {
		final WTS campaignWTS = loadCampaignWTS(dataSource);
		return load(dataSource, inlineWTS, wts, campaignWTS);
	}

	public static Warcraft3MapRuntimeObjectData load(final DataSource dataSource, final boolean inlineWTS,
			final WTS wts, final WTS campaignWTS) throws IOException {
		return load(dataSource, inlineWTS, wts, campaignWTS, GraphicsSet.CLASSIC);
	}

	public static Warcraft3MapRuntimeObjectData load(final DataSource dataSource, final boolean inlineWTS,
			final WTS wts, final WTS campaignWTS, final GraphicsSet graphics) throws IOException {
		return load(dataSource, inlineWTS, wts, campaignWTS, graphics, false);
	}

	public static Warcraft3MapRuntimeObjectData load(final DataSource dataSource, final boolean inlineWTS,
			final WTS wts, final WTS campaignWTS, final GraphicsSet graphics, final boolean mapAbilityData)
			throws IOException {
		return load(dataSource, inlineWTS, wts, campaignWTS, graphics, mapAbilityData, null);
	}

	/**
	 * @param mapFiles the map's own files in the data source, whose tables win over the game's skin files; or null
	 */
	public static Warcraft3MapRuntimeObjectData load(final DataSource dataSource, final boolean inlineWTS,
			final WTS wts, final WTS campaignWTS, final GraphicsSet graphics, final boolean mapAbilityData,
			final DataSource mapFiles) throws IOException {
		final Loading loading = loadInSteps(dataSource, inlineWTS, wts, campaignWTS, graphics, mapAbilityData,
				mapFiles);
		for (final Step step : loading.getSteps()) {
			step.run();
		}
		return loading.getResult();
	}

	/** A part of the loading, small enough to run in a frame of its own. */
	public interface Step {
		void run() throws IOException;
	}

	/** Steps of a round that need each other: one thread runs them in their order. */
	private static final class Chain implements Step {
		private final Step[] steps;

		private Chain(final Step... steps) {
			this.steps = steps;
		}

		@Override
		public void run() throws IOException {
			for (final Step step : this.steps) {
				step.run();
			}
		}
	}

	/** The loading in the order its steps are to run; the result is there once the last one has. */
	public static final class Loading {
		/** More threads than this wait for the largest of the steps, and each holds a file and its text. */
		private static final int MOST_THREADS = 4;
		/** Each round needs what the ones before it made; its steps have nothing to do with each other. */
		private final List<List<Step>> rounds = new ArrayList<>();
		private Warcraft3MapRuntimeObjectData result;
		private volatile boolean stopped;

		private void addRound(final Step... steps) {
			this.rounds.add(Arrays.asList(steps));
		}

		public List<Step> getSteps() {
			final List<Step> steps = new ArrayList<>();
			for (final List<Step> round : this.rounds) {
				for (final Step step : round) {
					steps.addAll(step instanceof Chain ? Arrays.asList(((Chain) step).steps)
							: Collections.singletonList(step));
				}
			}
			return steps;
		}

		public Warcraft3MapRuntimeObjectData getResult() {
			return this.result;
		}

		/**
		 * Runs all the steps on helper threads, for a caller that has other work meanwhile. They only read the data
		 * source, which threads may do together, and nothing else has what they make before the returned task is done.
		 */
		public FutureTask<Warcraft3MapRuntimeObjectData> startAhead() {
			// the caller's own thread has its work meanwhile
			return startAhead(Math.min(MOST_THREADS, Runtime.getRuntime().availableProcessors() - 1));
		}

		FutureTask<Warcraft3MapRuntimeObjectData> startAhead(final int threads) {
			final FutureTask<Warcraft3MapRuntimeObjectData> ahead = new FutureTask<>(() -> {
				for (final List<Step> round : this.rounds) {
					runTogether(round, threads);
				}
				if (this.stopped) {
					throw new InterruptedIOException("The loading was left");
				}
				return this.result;
			});
			start(ahead);
			return ahead;
		}

		/**
		 * The loading is left: the helper threads end with the step they are at. They are not interrupted, which would
		 * close the files of the game data under everyone else.
		 */
		public void stop() {
			this.stopped = true;
		}

		private static void start(final Runnable work) {
			final Thread thread = new Thread(work, "object-data");
			thread.setDaemon(true);
			thread.start();
		}

		/** The failure of the first step that has one is thrown, as if they had run one after the other. */
		private void runTogether(final List<Step> round, final int threads) throws Exception {
			final AtomicInteger next = new AtomicInteger();
			final Throwable[] failures = new Throwable[round.size()];
			final Runnable work = () -> {
				for (int i = next.getAndIncrement(); (i < failures.length) && !this.stopped; i = next.getAndIncrement()) {
					try {
						round.get(i).run();
					}
					catch (final Throwable e) {
						failures[i] = e;
					}
				}
			};
			final int helpers = Math.min(threads, round.size()) - 1;
			final CountDownLatch done = new CountDownLatch(Math.max(0, helpers));
			for (int i = 0; i < helpers; i++) {
				start(() -> {
					work.run();
					done.countDown();
				});
			}
			work.run();
			done.await();
			for (final Throwable failure : failures) {
				if (failure instanceof Error) {
					throw (Error) failure;
				}
				if (failure != null) {
					throw (Exception) failure;
				}
			}
		}
	}

	public static Loading loadInSteps(final DataSource dataSource, final boolean inlineWTS, final WTS wts,
			final WTS campaignWTS, final GraphicsSet graphics) {
		return loadInSteps(dataSource, inlineWTS, wts, campaignWTS, graphics, false);
	}

	public static Loading loadInSteps(final DataSource dataSource, final boolean inlineWTS, final WTS wts,
			final WTS campaignWTS, final GraphicsSet graphics, final boolean mapAbilityData) {
		return loadInSteps(dataSource, inlineWTS, wts, campaignWTS, graphics, mapAbilityData, null);
	}

	public static Loading loadInSteps(final DataSource dataSource, final boolean inlineWTS, final WTS wts,
			final WTS campaignWTS, final GraphicsSet graphics, final boolean mapAbilityData,
			final DataSource mapFiles) {
		final Loading loading = new Loading();
		final StandardObjectData standardObjectData = new StandardObjectData(dataSource, graphics, mapFiles);
		final WarcraftData[] standard = new WarcraftData[7];
		final DataTable[] meta = new DataTable[7];
		final MapObjectChangesets[] changesets = new MapObjectChangesets[1];

		// one table of texts serves abilities and buffs
		final List<Step> reading = new ArrayList<>();
		for (int i = 0; i < StandardObjectData.UNIT_TABLE_COUNT; i++) {
			final int number = i;
			reading.add(() -> standardObjectData.readUnitTable(number));
		}
		reading.add(new Chain(() -> standard[4] = standardObjectData.getStandardAbilities(),
				() -> standard[5] = standardObjectData.getStandardAbilityBuffs()));
		reading.add(() -> {
			standard[1] = standardObjectData.getStandardItems();
			standard[2] = standardObjectData.getStandardDoodads();
			standard[3] = standardObjectData.getStandardDestructables();
		});
		reading.add(new Chain(() -> standard[6] = standardObjectData.getStandardUpgrades(), () -> {
			meta[0] = standardObjectData.getStandardUnitMeta();
			meta[1] = standardObjectData.getStandardDoodadMeta();
			meta[2] = standardObjectData.getStandardDestructableMeta();
			meta[3] = standardObjectData.getStandardAbilityMeta();
			meta[4] = standardObjectData.getStandardAbilityBuffMeta();
			meta[5] = standardObjectData.getStandardUpgradeMeta();
			meta[6] = standardObjectData.getStandardUpgradeEffectMeta();
		}));
		loading.rounds.add(reading);
		loading.addRound(() -> standard[0] = standardObjectData.getStandardUnits());
		loading.addRound(() -> changesets[0] = MapObjectChangesets.read(dataSource, inlineWTS, wts, campaignWTS,
				standard[0], standard[1]));

		final WorldEditStrings worldEditStrings = standardObjectData.getWorldEditStrings();
		// The item text files also hold the tech equivalents, which are read from the table: nothing of them is dropped.
		loading.addRound(
				new Chain(() -> CollapsedObjectData.applyAndRelease(worldEditStrings, WorldEditorDataType.UNITS,
						standard[0], meta[0], changesets[0].units, false), () -> pack(standard[0])),
				new Chain(() -> CollapsedObjectData.applyAndRelease(worldEditStrings, WorldEditorDataType.ABILITIES,
						standard[4], meta[3], changesets[0].abilities,
						mapAbilityData && !standardObjectData.isLeftOut("Units\\AbilityData.slk")), () -> pack(standard[4])),
				new Chain(() -> CollapsedObjectData.applyAndRelease(worldEditStrings, WorldEditorDataType.ITEM,
						standard[1], meta[0], changesets[0].items, false), () -> standard[1].compactFields()),
				new Chain(() -> CollapsedObjectData.applyAndRelease(worldEditStrings, WorldEditorDataType.DOODADS,
						standard[2], meta[1], changesets[0].doodads, false), () -> pack(standard[2])),
				new Chain(() -> CollapsedObjectData.applyAndRelease(worldEditStrings, WorldEditorDataType.DESTRUCTIBLES,
						standard[3], meta[2], changesets[0].destructables, false), () -> pack(standard[3])),
				new Chain(() -> CollapsedObjectData.applyAndRelease(worldEditStrings, WorldEditorDataType.BUFFS_EFFECTS,
						standard[5], meta[4], changesets[0].buffs, false), () -> pack(standard[5])),
				new Chain(() -> CollapsedObjectData.applyAndRelease(worldEditStrings, WorldEditorDataType.UPGRADES,
						standard[6], meta[5], changesets[0].upgrades, false), () -> pack(standard[6])));
		loading.addRound(() -> loading.result = new Warcraft3MapRuntimeObjectData(standard[0], standard[1], standard[3],
				standard[2], standard[4], standard[5], standard[6], meta[6], wts));
		return loading;
	}

	private static void pack(final WarcraftData data) {
		data.dropRowsWithoutObject();
		data.compactFields();
	}
}
