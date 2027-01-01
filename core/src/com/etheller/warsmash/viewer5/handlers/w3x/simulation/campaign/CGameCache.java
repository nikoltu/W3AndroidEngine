package com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.etheller.interpreter.ast.util.CHandle;
import com.etheller.warsmash.util.KeptFile;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;

/**
 * A game cache handle. Measured on 1.29: every InitGameCache call makes a new handle, handles of one file name share
 * the data, keys ignore case and each value type has its own keys; FlushGameCache empties the file and leaves the
 * handle dead (stores through it are lost).
 *
 * Measured on 1.29, on disk: SaveGameCache writes every cache as it is at that moment, not only the one it names, and
 * returns false for a dead handle; nothing else writes (a store or a flush after the last save is lost at exit);
 * ReloadGameCachesFromDisk puts every cache back to the last save, and a new game starts from it. The file drops the
 * spaces of mission names and keys: a cache read back holds {@code "key two"} as {@code "keytwo"} and reads 0 for the
 * name with the space, while the cache in memory keeps the spaces until it is reloaded.
 *
 * Unlike the original, each custom campaign has a file of its own: many name their cache alike, and would lose their
 * heroes to another. A story of several campaign files hands its heroes on, so a campaign without a cache of a name
 * finds the one another campaign wrote last, until it writes its own.
 */
public final class CGameCache implements CHandle {
	static final String STORE_FILE = "GameCaches.w3v";
	/** Before what tells a custom campaign: its name may have letters that a file name cannot. */
	static final String CUSTOM_STORE_PREFIX = "GameCaches-";
	private static final int STORE_VERSION = 1;
	/** Begins what stands for a text that writeUTF cannot write: no text of a script has this character. */
	private static final char ODD_TEXT = '\uDC00';
	/** The most characters that writeUTF surely takes at once. */
	private static final int TEXT_PIECE = 65535 / 3;
	private static final Map<String, Data> FILES = new HashMap<>();
	private static boolean loadedFromDisk;
	private static Disk disk = ProfileDisk.INSTANCE;

	private final String fileName;
	private Data data;
	private boolean flushed;
	/** Unnumbered in a save from before it was kept here: the allocator knows the number, if a script asked for it. */
	@SavedDefault("-2147483648")
	private int handleId = HandleIdAllocator.UNNUMBERED;

	public CGameCache(final String fileName) {
		loadFromDiskOnce();
		this.fileName = fileName.toLowerCase(Locale.ROOT);
		this.data = opened(this.fileName);
	}

	private static Data opened(final String fileName) {
		final Data data = FILES.computeIfAbsent(fileName, key -> new Data());
		data.opened = true;
		return data;
	}

	@Override
	public int getHandleId() {
		return this.handleId;
	}

	public void setHandleId(final int handleId) {
		this.handleId = handleId;
	}

	String getFileName() {
		return this.fileName;
	}

	public void flush() {
		if (FILES.remove(this.fileName) != null) {
			ProfileDisk.INSTANCE.flushed.add(this.fileName);
		}
		this.data = null;
		this.flushed = true;
	}

	public boolean save() {
		return live() && saveAllToDisk();
	}

	public static boolean saveAllToDisk() {
		final byte[] bytes;
		try {
			bytes = toBytes(true);
		}
		catch (final IOException e) {
			Log.error(e);
			return false;
		}
		return disk.write(bytes);
	}

	public static void reloadAllFromDisk() {
		final Map<String, Data> saved = new HashMap<>();
		final byte[] bytes = disk.read();
		if (bytes != null) {
			try {
				readAll(new DataInputStream(new ByteArrayInputStream(bytes)), saved);
			}
			catch (final IOException e) {
				Log.error(e);
			}
		}
		FILES.clear();
		FILES.putAll(saved);
		loadedFromDisk = true;
	}

	/**
	 * Where the caches are saved to and read from. A replay records what the game read and plays it back from there,
	 * since the profile's file may have changed in between.
	 */
	public interface Disk {
		/** The saved file's bytes, or null without one. */
		byte[] read();

		/** Whether the bytes were taken; the profile's file is written beside the game, which does not wait for it. */
		boolean write(byte[] bytes);
	}

	public static Disk profileDisk() {
		return ProfileDisk.INSTANCE;
	}

	/**
	 * Saved caches belong to single player: each player of a network game has others in the profile, so the game starts
	 * with none, and what it saves does not get among the profile's.
	 */
	private static final Disk NETWORK_DISK = new Disk() {
		@Override
		public byte[] read() {
			return null;
		}

		@Override
		public boolean write(final byte[] bytes) {
			return true;
		}
	};

	public static Disk diskOf(final boolean networkGame) {
		return networkGame ? NETWORK_DISK : profileDisk();
	}

	/** Before a game reads its map; the disk stays until {@link #dropUnsaved()}. */
	public static void gameStarts(final boolean networkGame) {
		if ((networkGame && (disk != NETWORK_DISK)) || ProfileDisk.INSTANCE.isOfAnotherCampaign()) {
			dropUnsaved();
		}
		setDisk(diskOf(networkGame));
	}

	/** Null puts back the profile's own file. */
	public static void setDisk(final Disk disk) {
		CGameCache.disk = disk == null ? ProfileDisk.INSTANCE : disk;
	}

	/** The caches as the game has them now, or null when none were read from the disk yet; for a replay's start. */
	public static byte[] snapshot() {
		if (!loadedFromDisk) {
			return null;
		}
		try {
			return toBytes(false);
		}
		catch (final IOException e) {
			throw new IllegalStateException(e);
		}
	}

	/** Puts back the caches of a {@link #snapshot()}. */
	public static void restoreSnapshot(final byte[] snapshot) throws IOException {
		if (snapshot == null) {
			forgetLoaded();
			return;
		}
		restore(new DataInputStream(new ByteArrayInputStream(snapshot)));
	}

	private static byte[] toBytes(final boolean toDisk) throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (DataOutputStream out = new DataOutputStream(bytes)) {
			writeAll(out, toDisk);
		}
		return bytes.toByteArray();
	}

	private static byte[] contentOf(final DataInputStream in) throws IOException {
		return BackgroundStore.bytesOf(in, content -> readAll(content, new HashMap<>()));
	}

	private static final class ProfileDisk implements Disk {
		private static final ProfileDisk INSTANCE = new ProfileDisk();

		private final BackgroundStore ownStore = storeOf(STORE_FILE);
		/** By the custom campaign's key. */
		private final Map<String, BackgroundStore> campaignStores = new ConcurrentHashMap<>();
		/** The store of this game, whatever campaign is chosen before it has ended; null until it is asked for. */
		private BackgroundStore store;
		/** The custom campaign that store is of, or null. */
		private String campaign;
		/** What this game saved last, which a reload brings back whatever became of the file. */
		private byte[] saved;
		/** The game was loaded from a save: the caches it has not opened are not the profile's of now. */
		private boolean ofSavedGame;
		private final Set<String> flushed = new HashSet<>();
		/** The caches the custom campaign had of its own as they were read, and those it found of another one. */
		private final Set<String> own = new HashSet<>();
		private final Set<String> borrowed = new HashSet<>();

		@Override
		public byte[] read() {
			final byte[] bytes = this.saved != null ? this.saved : store().read();
			if (!isOfCustomCampaign()) {
				return bytes;
			}
			try {
				return withOthers(parse(bytes));
			}
			catch (final IOException e) {
				// The store has read them before.
				throw new IllegalStateException(e);
			}
		}

		private byte[] withOthers(final Map<String, Data> files) throws IOException {
			this.own.clear();
			this.own.addAll(files.keySet());
			this.borrowed.clear();
			CSaveStorage.finishSmallWrites();
			final File folder = CSaveStorage.profileFile("").file();
			final String ownFile = customStoreFile(this.campaign);
			final File[] others = folder.listFiles((in, name) -> name.startsWith(CUSTOM_STORE_PREFIX)
					&& name.endsWith(".w3v") && !name.equals(ownFile));
			if (others != null) {
				final Map<File, Long> written = new HashMap<>();
				for (final File other : others) {
					written.put(other, other.lastModified());
				}
				Arrays.sort(others, Comparator.comparing((final File other) -> written.get(other)).reversed()
						.thenComparing(File::getName));
				for (final File other : others) {
					final byte[] bytes = KeptFile.read(other, CGameCache::contentOf);
					for (final Map.Entry<String, Data> file : parse(bytes).entrySet()) {
						if (!file.getValue().isEmpty() && (files.putIfAbsent(file.getKey(), file.getValue()) == null)) {
							this.borrowed.add(file.getKey());
						}
					}
				}
			}
			return bytesOf(files);
		}

		/** What the custom campaign has written of its own: not what it only found and never asked for. */
		private byte[] withoutOthers(final byte[] bytes) throws IOException {
			final Map<String, Data> files = parse(bytes);
			files.entrySet().removeIf(file -> {
				final String name = file.getKey();
				if (this.borrowed.contains(name)) {
					final Data data = FILES.get(name);
					return (data == null) || !data.opened;
				}
				return file.getValue().isEmpty() && !this.own.contains(name);
			});
			for (final String name : this.flushed) {
				// An empty one of its own, or the other campaign's would be found again.
				if (this.borrowed.contains(name) || this.own.contains(name)) {
					files.putIfAbsent(name, new Data());
				}
			}
			this.own.addAll(files.keySet());
			this.borrowed.removeAll(files.keySet());
			return bytesOf(files);
		}

		@Override
		public boolean write(final byte[] bytes) {
			final byte[] written;
			try {
				written = this.ofSavedGame ? openedOver(bytes, store().read())
						: !isOfCustomCampaign() ? bytes : withoutOthers(bytes);
			}
			catch (final IOException e) {
				Log.error(e);
				return false;
			}
			this.saved = written;
			store().write(written);
			return true;
		}

		private static BackgroundStore storeOf(final String name) {
			return new BackgroundStore(name, CGameCache::contentOf, CGameCache::merge);
		}

		private BackgroundStore storeOfCampaign(final String campaign) {
			return campaign == null ? this.ownStore
					: this.campaignStores.computeIfAbsent(campaign, key -> storeOf(customStoreFile(key)));
		}

		private BackgroundStore store() {
			if (this.store == null) {
				this.campaign = CCampaignProgress.getCustomCampaign();
				if (this.campaign != null) {
					CCampaignProgress.startCustomCaches();
				}
				this.store = storeOfCampaign(this.campaign);
			}
			return this.store;
		}

		private boolean isOfCustomCampaign() {
			return store() != this.ownStore;
		}

		private boolean isOfAnotherCampaign() {
			return (this.store != null)
					&& (this.store != storeOfCampaign(CCampaignProgress.getCustomCampaign()));
		}

		/**
		 * Other campaigns were played on since the save was made: the loaded game writes the caches it opened, and leaves
		 * the others as the profile has them now.
		 */
		private byte[] openedOver(final byte[] own, final byte[] current) throws IOException {
			final Map<String, Data> result = parse(current);
			result.keySet().removeAll(this.flushed);
			if (isOfCustomCampaign()) {
				for (final String name : this.flushed) {
					result.put(name, new Data());
				}
			}
			for (final Map.Entry<String, Data> file : parse(own).entrySet()) {
				final Data data = FILES.get(file.getKey());
				if ((data != null) && data.opened && ((!isOfCustomCampaign()) || !data.isEmpty()
						|| result.containsKey(file.getKey()))) {
					result.put(file.getKey(), file.getValue());
				}
			}
			return bytesOf(result);
		}

		private void nextGame() {
			this.saved = null;
			this.ofSavedGame = false;
			this.flushed.clear();
			this.own.clear();
			this.borrowed.clear();
			this.store = null;
			this.ownStore.writeLeftOver();
			for (final BackgroundStore campaign : this.campaignStores.values()) {
				campaign.writeLeftOver();
			}
		}
	}

	static String customStoreFile(final String campaign) {
		return CUSTOM_STORE_PREFIX + UUID.nameUUIDFromBytes(campaign.getBytes(StandardCharsets.UTF_8)) + ".w3v";
	}

	/**
	 * Gives a custom campaign its own caches before it is played. One that was played while all campaigns shared one
	 * file goes on with what that file holds.
	 */
	static void startCampaign(final String campaign, final boolean playedBefore) {
		if (CSaveStorage.profileFile(customStoreFile(campaign)).exists()) {
			return;
		}
		final ProfileDisk profile = ProfileDisk.INSTANCE;
		final BackgroundStore store = profile.storeOfCampaign(campaign);
		if (store.read() != null) {
			return;
		}
		final byte[] shared = playedBefore ? profile.ownStore.read() : null;
		try {
			store.write(shared != null ? shared : bytesOf(Collections.emptyMap()));
		}
		catch (final IOException e) {
			throw new IllegalStateException(e);
		}
	}

	private static byte[] bytesOf(final Map<String, Data> files) throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		writeFiles(new DataOutputStream(bytes), files, false);
		return bytes.toByteArray();
	}

	/** Each value is its own: two games that store different ones in one cache keep both. */
	private static byte[] merge(final byte[] known, final byte[] own, final byte[] current) throws IOException {
		final Map<String, Data> before = parse(known);
		final Map<String, Data> after = parse(own);
		final Map<String, Data> result = parse(current);
		final Data none = new Data();
		final Set<String> names = new HashSet<>(before.keySet());
		names.addAll(after.keySet());
		for (final String name : names) {
			final Data to = after.getOrDefault(name, none);
			final Data into = result.computeIfAbsent(name, key -> new Data());
			into.merge(before.getOrDefault(name, none), to);
			if (!after.containsKey(name) && into.isEmpty()) {
				result.remove(name);
			}
		}
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		writeFiles(new DataOutputStream(bytes), result, false);
		return bytes.toByteArray();
	}

	/** Reads a profile's file for nothing but whether it can be read. */
	static Boolean check(final DataInputStream in) throws IOException {
		readAll(in, new HashMap<>());
		return true;
	}

	private static Map<String, Data> parse(final byte[] bytes) throws IOException {
		final Map<String, Data> files = new HashMap<>();
		if (bytes != null) {
			readAll(new DataInputStream(new ByteArrayInputStream(bytes)), files);
		}
		return files;
	}

	private static void loadFromDiskOnce() {
		if (!loadedFromDisk) {
			reloadAllFromDisk();
		}
	}

	/**
	 * Measured on 1.29: after ChangeLevel the next map sees only what was saved; stores after the last save and caches
	 * never saved are gone.
	 */
	public static void dropUnsaved() {
		forgetLoaded();
	}

	/** What could not be written into the folder of a profile that is renamed or deleted goes nowhere. */
	static void leaveFolder(final String folder) {
		ProfileDisk.INSTANCE.ownStore.forget(folder);
		for (final BackgroundStore campaign : ProfileDisk.INSTANCE.campaignStores.values()) {
			campaign.forget(folder);
		}
	}

	/** Another player profile has its own caches. */
	static void forgetLoaded() {
		ProfileDisk.INSTANCE.nextGame();
		FILES.clear();
		loadedFromDisk = false;
		if (disk == NETWORK_DISK) {
			disk = profileDisk();
		}
	}

	/** For a saved game: the caches as they are, and after them which of them the game has opened and flushed. */
	public static void writeAll(final DataOutputStream out) throws IOException {
		writeAll(out, false);
		final List<String> opened = new ArrayList<>();
		for (final Map.Entry<String, Data> file : FILES.entrySet()) {
			if (file.getValue().opened) {
				opened.add(file.getKey());
			}
		}
		writeNames(out, opened);
		writeNames(out, ProfileDisk.INSTANCE.flushed);
	}

	private static void writeNames(final DataOutputStream out, final Collection<String> names) throws IOException {
		out.writeInt(names.size());
		for (final String name : names) {
			writeText(out, name);
		}
	}

	private static List<String> readNames(final DataInputStream in) throws IOException {
		final List<String> names = new ArrayList<>();
		for (int left = in.readInt(); left > 0; left--) {
			names.add(readText(in));
		}
		return names;
	}

	private static void writeAll(final DataOutputStream out, final boolean toDisk) throws IOException {
		writeFiles(out, FILES, toDisk);
	}

	private static void writeFiles(final DataOutputStream out, final Map<String, Data> files, final boolean toDisk)
			throws IOException {
		out.writeInt(STORE_VERSION);
		out.writeInt(files.size());
		for (final Map.Entry<String, Data> file : files.entrySet()) {
			writeText(out, file.getKey());
			file.getValue().write(out, toDisk);
		}
	}

	private static void readAll(final DataInputStream in, final Map<String, Data> into) throws IOException {
		if (in.readInt() != STORE_VERSION) {
			throw new IOException("Unknown game cache version");
		}
		final int files = in.readInt();
		for (int i = 0; i < files; i++) {
			final String name = readText(in);
			final Data data = new Data();
			data.read(in);
			into.put(name, data);
		}
	}

	/** A saved game carries the caches of the moment it was saved. */
	public static void restoreAll(final DataInputStream in) throws IOException {
		restore(in);
		ProfileDisk.INSTANCE.nextGame();
		ProfileDisk.INSTANCE.ofSavedGame = true;
		ProfileDisk.INSTANCE.store();
		try {
			for (final String name : readNames(in)) {
				opened(name);
			}
			ProfileDisk.INSTANCE.flushed.addAll(readNames(in));
		}
		catch (final EOFException e) {
			// A save from before they were kept: a cache counts as opened once the loaded game uses it.
		}
	}

	private static void restore(final DataInputStream in) throws IOException {
		final Map<String, Data> saved = new HashMap<>();
		readAll(in, saved);
		FILES.clear();
		FILES.putAll(saved);
		loadedFromDisk = true;
	}

	public void flushMission(final String mission) {
		if (live()) {
			final String key = key(mission);
			this.data.integers.remove(key);
			this.data.reals.remove(key);
			this.data.booleans.remove(key);
			this.data.strings.remove(key);
			this.data.units.remove(key);
		}
	}

	public void storeInteger(final String mission, final String key, final int value) {
		if (live()) {
			put(this.data.integers, mission, key, value);
		}
	}

	public void storeReal(final String mission, final String key, final float value) {
		if (live()) {
			put(this.data.reals, mission, key, value);
		}
	}

	public void storeBoolean(final String mission, final String key, final boolean value) {
		if (live()) {
			put(this.data.booleans, mission, key, value);
		}
	}

	public boolean storeString(final String mission, final String key, final String value) {
		if (live()) {
			put(this.data.strings, mission, key, value);
			return true;
		}
		return false;
	}

	public boolean storeUnit(final String mission, final String key, final CStoredUnit value) {
		if (live()) {
			put(this.data.units, mission, key, value);
			return true;
		}
		return false;
	}

	public Integer getInteger(final String mission, final String key) {
		return live() ? get(this.data.integers, mission, key) : null;
	}

	public Float getReal(final String mission, final String key) {
		return live() ? get(this.data.reals, mission, key) : null;
	}

	public Boolean getBoolean(final String mission, final String key) {
		return live() ? get(this.data.booleans, mission, key) : null;
	}

	public String getString(final String mission, final String key) {
		return live() ? get(this.data.strings, mission, key) : null;
	}

	/** A string stored as null is stored: it is there, and reads back as null. */
	public boolean hasString(final String mission, final String key) {
		if (!live()) {
			return false;
		}
		final Map<String, String> missionValues = this.data.strings.get(key(mission));
		return (missionValues != null) && missionValues.containsKey(key(key));
	}

	public CStoredUnit getUnit(final String mission, final String key) {
		return live() ? get(this.data.units, mission, key) : null;
	}

	public void flushInteger(final String mission, final String key) {
		if (live()) {
			remove(this.data.integers, mission, key);
		}
	}

	public void flushReal(final String mission, final String key) {
		if (live()) {
			remove(this.data.reals, mission, key);
		}
	}

	public void flushBoolean(final String mission, final String key) {
		if (live()) {
			remove(this.data.booleans, mission, key);
		}
	}

	public void flushString(final String mission, final String key) {
		if (live()) {
			remove(this.data.strings, mission, key);
		}
	}

	public void flushUnit(final String mission, final String key) {
		if (live()) {
			remove(this.data.units, mission, key);
		}
	}

	/** A reload or a loaded game replaces the data behind every handle that was not flushed. */
	private boolean live() {
		if (this.flushed) {
			return false;
		}
		this.data = opened(this.fileName);
		return true;
	}

	private static String key(final String text) {
		return text == null ? "" : text.toLowerCase(Locale.ROOT).replace('/', '\\');
	}

	private static <T> void put(final Map<String, Map<String, T>> values, final String mission, final String key,
			final T value) {
		values.computeIfAbsent(key(mission), ignored -> new HashMap<>()).put(key(key), value);
	}

	private static <T> T get(final Map<String, Map<String, T>> values, final String mission, final String key) {
		final Map<String, T> missionValues = values.get(key(mission));
		return missionValues == null ? null : missionValues.get(key(key));
	}

	private static <T> void remove(final Map<String, Map<String, T>> values, final String mission, final String key) {
		final Map<String, T> missionValues = values.get(key(mission));
		if (missionValues != null) {
			missionValues.remove(key(key));
		}
	}

	/** A text as writeUTF has it; one that is null, or too long for that, is written as its number of pieces. */
	private static void writeText(final DataOutputStream out, final String text) throws IOException {
		if (text == null) {
			out.writeUTF(ODD_TEXT + "-1");
			return;
		}
		if (text.length() <= TEXT_PIECE) {
			out.writeUTF(text);
			return;
		}
		final int pieces = ((text.length() + TEXT_PIECE) - 1) / TEXT_PIECE;
		out.writeUTF(ODD_TEXT + Integer.toString(pieces));
		for (int i = 0; i < pieces; i++) {
			out.writeUTF(text.substring(i * TEXT_PIECE, Math.min(text.length(), (i + 1) * TEXT_PIECE)));
		}
	}

	private static String readText(final DataInputStream in) throws IOException {
		final String text = in.readUTF();
		if (text.isEmpty() || (text.charAt(0) != ODD_TEXT)) {
			return text;
		}
		final int pieces;
		try {
			pieces = Integer.parseInt(text.substring(1));
		}
		catch (final NumberFormatException e) {
			throw new IOException("Unknown text in the game caches", e);
		}
		if (pieces < 0) {
			return null;
		}
		final StringBuilder whole = new StringBuilder();
		for (int i = 0; i < pieces; i++) {
			whole.append(in.readUTF());
		}
		return whole.toString();
	}

	private static final class Data {
		/** Whether this game has made a cache of it; what no script asked for was only read along with the file. */
		private boolean opened;
		private final Map<String, Map<String, Integer>> integers = new HashMap<>();
		private final Map<String, Map<String, Float>> reals = new HashMap<>();
		private final Map<String, Map<String, Boolean>> booleans = new HashMap<>();
		private final Map<String, Map<String, String>> strings = new HashMap<>();
		private final Map<String, Map<String, CStoredUnit>> units = new HashMap<>();

		private void write(final DataOutputStream out, final boolean toDisk) throws IOException {
			writeValues(out, this.integers, DataOutputStream::writeInt, toDisk);
			writeValues(out, this.reals, DataOutputStream::writeFloat, toDisk);
			writeValues(out, this.booleans, DataOutputStream::writeBoolean, toDisk);
			writeValues(out, this.strings, (stream, text) -> writeText(stream, (text == null) && toDisk ? "" : text),
					toDisk);
			writeValues(out, this.units, (stream, unit) -> unit.write(stream), toDisk);
		}

		private void read(final DataInputStream in) throws IOException {
			readValues(in, this.integers, DataInputStream::readInt);
			readValues(in, this.reals, DataInputStream::readFloat);
			readValues(in, this.booleans, DataInputStream::readBoolean);
			readValues(in, this.strings, CGameCache::readText);
			readValues(in, this.units, CStoredUnit::read);
		}

		private boolean isEmpty() {
			return this.integers.isEmpty() && this.reals.isEmpty() && this.booleans.isEmpty() && this.strings.isEmpty()
					&& this.units.isEmpty();
		}

		/** Takes over what differs between the two. */
		private void merge(final Data before, final Data after) throws IOException {
			mergeValues(before.integers, after.integers, this.integers, DataOutputStream::writeInt);
			mergeValues(before.reals, after.reals, this.reals, DataOutputStream::writeFloat);
			mergeValues(before.booleans, after.booleans, this.booleans, DataOutputStream::writeBoolean);
			mergeValues(before.strings, after.strings, this.strings, CGameCache::writeText);
			mergeValues(before.units, after.units, this.units, (stream, unit) -> unit.write(stream));
		}
	}

	private interface ValueWriter<T> {
		void write(DataOutputStream out, T value) throws IOException;
	}

	private interface ValueReader<T> {
		T read(DataInputStream in) throws IOException;
	}

	private static <T> void writeValues(final DataOutputStream out, final Map<String, Map<String, T>> memory,
			final ValueWriter<T> writer, final boolean toDisk) throws IOException {
		final Map<String, Map<String, T>> values = toDisk ? withoutSpaces(memory) : memory;
		out.writeInt(values.size());
		for (final Map.Entry<String, Map<String, T>> mission : values.entrySet()) {
			writeText(out, mission.getKey());
			out.writeInt(mission.getValue().size());
			for (final Map.Entry<String, T> entry : mission.getValue().entrySet()) {
				writeText(out, entry.getKey());
				writer.write(out, entry.getValue());
			}
		}
	}

	private static <T> void mergeValues(final Map<String, Map<String, T>> before,
			final Map<String, Map<String, T>> after, final Map<String, Map<String, T>> into, final ValueWriter<T> writer)
			throws IOException {
		for (final Map.Entry<String, Map<String, T>> mission : after.entrySet()) {
			for (final Map.Entry<String, T> entry : mission.getValue().entrySet()) {
				final T earlier = get(before, mission.getKey(), entry.getKey());
				if ((earlier == null) || !Arrays.equals(bytesOf(earlier, writer), bytesOf(entry.getValue(), writer))) {
					put(into, mission.getKey(), entry.getKey(), entry.getValue());
				}
			}
		}
		for (final Map.Entry<String, Map<String, T>> mission : before.entrySet()) {
			for (final String key : mission.getValue().keySet()) {
				if (get(after, mission.getKey(), key) == null) {
					remove(into, mission.getKey(), key);
				}
			}
			final Map<String, T> left = into.get(mission.getKey());
			if ((left != null) && left.isEmpty() && !after.containsKey(mission.getKey())) {
				into.remove(mission.getKey());
			}
		}
	}

	private static <T> byte[] bytesOf(final T value, final ValueWriter<T> writer) throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		writer.write(new DataOutputStream(bytes), value);
		return bytes.toByteArray();
	}

	private static <T> Map<String, Map<String, T>> withoutSpaces(final Map<String, Map<String, T>> values) {
		final Map<String, Map<String, T>> kept = new HashMap<>();
		for (final Map.Entry<String, Map<String, T>> mission : values.entrySet()) {
			final Map<String, T> entries = kept.computeIfAbsent(mission.getKey().replace(" ", ""),
					ignored -> new HashMap<>());
			for (final Map.Entry<String, T> entry : mission.getValue().entrySet()) {
				entries.put(entry.getKey().replace(" ", ""), entry.getValue());
			}
		}
		return kept;
	}

	private static <T> void readValues(final DataInputStream in, final Map<String, Map<String, T>> values,
			final ValueReader<T> reader) throws IOException {
		final int missions = in.readInt();
		for (int i = 0; i < missions; i++) {
			final Map<String, T> mission = new HashMap<>();
			values.put(key(readText(in)), mission);
			final int entries = in.readInt();
			for (int j = 0; j < entries; j++) {
				final String key = readText(in);
				mission.put(key(key), reader.read(in));
			}
		}
	}
}
