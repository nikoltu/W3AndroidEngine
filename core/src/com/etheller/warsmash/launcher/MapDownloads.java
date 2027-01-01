package com.etheller.warsmash.launcher;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;

import com.etheller.warsmash.parsers.w3x.UnpackedMapRestore;
import com.etheller.warsmash.parsers.w3x.War3Campaign;
import com.etheller.warsmash.util.AtomicFileWrite;

import net.warsmash.util.FileReplace;

/**
 * Maps and campaigns the player gets from the map sites. What comes from there is untrusted data: it is only ever read
 * as an archive, never run, is kept under a name made safe, is limited in size and has to open as a map before it is
 * installed in the Downloaded folder of the custom maps.
 */
public final class MapDownloads {
	/** The most a downloaded map or what it unpacks to may be. */
	public static final long MAX_BYTES = 128L << 20;
	/** The most a downloaded campaign, an archive or a file of no known kind may be: campaigns carry their own models and sounds. */
	public static final long MAX_CAMPAIGN_BYTES = 2L << 30;
	/** The most folders and names a file may lie below the folder of a map that is kept unpacked. */
	private static final int MAX_MAP_FOLDER_DEPTH = 8;
	private static final String MAP_INFORMATION = "war3map.w3i";
	private static final String PART = ".part";
	/** A file of an archive that is being installed, beside the archive. */
	private static final String ENTRY = ".entry";
	/** A map that is being replaced; unlike a part it may be the only copy the player has. */
	private static final String ASIDE = ".old";
	/** The User-Agent of the launcher's own requests: the app's name, nothing about the player. */
	public static final String USER_AGENT = "WC3-Android-launcher map browser (+https://github.com/nikoltu/W3AndroidEngine)";
	private static final int MAX_REDIRECTS = 5;
	private static final int CONNECT_MILLIS = 15000;
	private static final int READ_MILLIS = 30000;
	/** How often a download whose connection was lost goes on by itself without getting a byte further. */
	private static final int MAX_TRIES = 4;
	/** The wait before the first of these tries; each one after it waits twice as long. */
	private static final long RETRY_MILLIS = 1000;
	/** How long the part of a download is kept for the player to go on with it. */
	private static final long KEEP_PART_MILLIS = 7L * 24 * 60 * 60 * 1000;

	private MapDownloads() {
	}

	/** What an install made. */
	public static final class Installed {
		public final File file;
		public final boolean campaign;

		Installed(final File file, final boolean campaign) {
			this.file = file;
			this.campaign = campaign;
		}

		public String name() {
			return this.file.getName();
		}

		/** The path the custom games list knows a downloaded map by. */
		public String gamePath() {
			return "Maps\\Custom\\Downloaded\\" + this.file.getName();
		}
	}

	/** The player stopped the download. */
	public static final class Cancelled extends IOException {
		private static final long serialVersionUID = 1L;

		public Cancelled() {
			super("cancelled");
		}
	}

	/** Reports how far a download is; total is negative when the site does not say. */
	public interface Progress {
		void bytes(long done, long total);
	}

	/** Whether a file name is one the sites' maps come as: a map, a custom campaign or an archive of them. */
	public static boolean isInstallable(final String name) {
		return (name != null) && (CustomContent.mapFileName(name) != null || CustomCampaigns.isCampaignName(name)
				|| isArchiveName(name));
	}

	/** The most a download of this name may be: a map is small, anything else may be a campaign or an archive of them. */
	public static long limitFor(final String name) {
		return (name != null) && (CustomContent.mapFileName(name) != null) ? MAX_BYTES : MAX_CAMPAIGN_BYTES;
	}

	/** Whether a name is worth fetching before anything is known of the file: ours, or with no extension to tell. */
	public static boolean isWorthFetching(final String name) {
		if (name == null) {
			return false;
		}
		return isInstallable(name) || name.isEmpty() || name.indexOf('.') < 0;
	}

	/** Whether a name is an archive kind the launcher has no way to open (the player unpacks it and picks the files). */
	public static boolean isUnsupportedArchive(final String name) {
		return (name != null) && name.toLowerCase(Locale.ROOT).endsWith(MapArchive.RAR);
	}

	/** Whether a name is an archive kind the launcher opens. */
	static boolean isArchiveName(final String name) {
		if (name == null) {
			return false;
		}
		final String lower = name.toLowerCase(Locale.ROOT);
		return (lower.endsWith(MapArchive.ZIP) && (lower.length() > MapArchive.ZIP.length()))
				|| (lower.endsWith(MapArchive.SEVEN_ZIP) && (lower.length() > MapArchive.SEVEN_ZIP.length()));
	}

	/**
	 * The file name a download goes by: the Content-Disposition's, else the last part of the address. Only the name
	 * is kept, never a folder, and characters a file system dislikes are replaced.
	 */
	public static String fileName(final String url, final String contentDisposition) {
		String name = dispositionName(contentDisposition);
		if ((name == null) || name.isEmpty()) {
			name = pathName(url);
		}
		return clean(name);
	}

	static String dispositionName(final String disposition) {
		if (disposition == null) {
			return null;
		}
		final String lower = disposition.toLowerCase(Locale.ROOT);
		int at = lower.indexOf("filename*=");
		if (at >= 0) {
			String value = disposition.substring(at + "filename*=".length());
			final int end = value.indexOf(';');
			value = (end >= 0 ? value.substring(0, end) : value).trim();
			final int quote = value.indexOf("''");
			if (quote >= 0) {
				final String charset = value.substring(0, quote);
				value = value.substring(quote + 2);
				try {
					return URLDecoder.decode(value.replace("+", "%2B"), charset.isEmpty() ? "UTF-8" : charset);
				}
				catch (final IOException | RuntimeException e) {
					// Falls through to the plain name.
				}
			}
		}
		at = lower.indexOf("filename=");
		if (at < 0) {
			return null;
		}
		String value = disposition.substring(at + "filename=".length()).trim();
		if (value.startsWith("\"")) {
			final int end = value.indexOf('"', 1);
			return end > 0 ? value.substring(1, end) : value.substring(1);
		}
		final int end = value.indexOf(';');
		return (end >= 0 ? value.substring(0, end) : value).trim();
	}

	private static String pathName(final String url) {
		if (url == null) {
			return null;
		}
		try {
			final String path = new URI(url).getPath();
			if (path == null) {
				return null;
			}
			return path.substring(path.lastIndexOf('/') + 1);
		}
		catch (final URISyntaxException e) {
			return null;
		}
	}

	/** A name with no folder in it and none of the characters Windows and Android refuse in a file name. */
	public static String clean(final String name) {
		if (name == null) {
			return "";
		}
		String result = CustomContent.safeName(name);
		while (result.startsWith(".")) {
			result = result.substring(1);
		}
		return result;
	}

	/** Whether the bytes begin as a Warcraft III map archive: the map header or the archive itself, then the archive. */
	public static boolean looksLikeMap(final File file) {
		try (InputStream in = new BufferedInputStream(new FileInputStream(file))) {
			final byte[] head = new byte[8192];
			int read = 0;
			while (read < head.length) {
				final int n = in.read(head, read, head.length - read);
				if (n < 0) {
					break;
				}
				read += n;
			}
			return looksLikeMap(head, read);
		}
		catch (final IOException e) {
			return false;
		}
	}

	static boolean looksLikeMap(final byte[] head, final int length) {
		if (length < 4) {
			return false;
		}
		final boolean wrapped = head[0] == 'H' && head[1] == 'M' && head[2] == '3' && head[3] == 'W';
		// The archive starts at a multiple of 512 bytes: at the very start, or after the map's header.
		for (int at = wrapped ? 512 : 0; at + 4 <= length; at += 512) {
			if ((head[at] == 'M') && (head[at + 1] == 'P') && (head[at + 2] == 'Q') && (head[at + 3] == 0x1A)) {
				return true;
			}
			if (!wrapped) {
				return false;
			}
		}
		return false;
	}

	/**
	 * Fetches an address into a file: https only (http for this machine's own addresses), redirects followed a few
	 * times, a limit on the size, a stop when the player cancels. A lost connection is taken up again where the site
	 * can go on from the middle of a file; when it stays lost, the part is kept, also over the end of the app, and the
	 * next download of the same file goes on from it. The file is not kept when anything else fails.
	 *
	 * @return the name the answer gives the file, or null
	 * @throws MapSources.Unavailable when the site cannot be reached, the connection stays lost or the site refuses
	 */
	public static String download(final String address, final Map<String, String> headers, final File to,
			final BooleanSupplier cancelled, final Progress progress) throws IOException {
		return download(address, headers, to, cancelled, progress, MAX_BYTES);
	}

	/** Like {@link #download(String, Map, File, BooleanSupplier, Progress)} with the limit on the size given. */
	public static String download(final String address, final Map<String, String> headers, final File to,
			final BooleanSupplier cancelled, final Progress progress, final long limit) throws IOException {
		return download(address, headers, to, cancelled, progress, limit, RETRY_MILLIS);
	}

	static String download(final String address, final Map<String, String> headers, final File to,
			final BooleanSupplier cancelled, final Progress progress, final long limit, final long retryMillis)
			throws IOException {
		final File parent = to.getAbsoluteFile().getParentFile();
		if (!parent.isDirectory() && !parent.mkdirs() && !parent.isDirectory()) {
			throw new IOException("No folder " + parent);
		}
		final DownloadPart part = new DownloadPart(to);
		int tries = 0;
		boolean gained = false;
		while (true) {
			final long before = part.length();
			try {
				return fetch(address, headers, part, cancelled, progress, limit);
			}
			catch (final Cancelled e) {
				part.delete();
				throw e;
			}
			catch (final Lost e) {
				if (part.length() > before) {
					gained = true;
					tries = 0;
				}
				if (!part.canGoOn()) {
					part.delete();
					throw new MapSources.Unavailable(MapSources.Why.NETWORK, e.getMessage(), e);
				}
				// Without a byte since the player asked for it there is no connection yet that could come back.
				if (!gained || (tries == MAX_TRIES)) {
					throw new MapSources.Unavailable(MapSources.Why.NETWORK, e.getMessage(), e);
				}
				LauncherLog.w("The connection was lost after " + part.length() + " bytes", e);
				if (!pause(retryMillis << tries++, cancelled)) {
					part.delete();
					throw new Cancelled();
				}
			}
		}
	}

	/** The connection could not be made or ended before the file did. */
	private static final class Lost extends IOException {
		private static final long serialVersionUID = 1L;

		Lost(final String message, final Throwable cause) {
			super(message, cause);
		}
	}

	/** @return false when the player cancelled meanwhile */
	private static boolean pause(final long millis, final BooleanSupplier cancelled) throws IOException {
		try {
			for (long left = millis; left > 0; left -= 100) {
				if ((cancelled != null) && cancelled.getAsBoolean()) {
					return false;
				}
				Thread.sleep(Math.min(left, 100));
			}
		}
		catch (final InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IOException("interrupted", e);
		}
		return true;
	}

	private static String fetch(final String address, final Map<String, String> headers, final DownloadPart part,
			final BooleanSupplier cancelled, final Progress progress, final long limit) throws IOException {
		String current = address;
		final String host = checked(address).getHost();
		boolean goOn = part.canGoOn() && part.isFrom(host);
		for (int hops = 0; hops <= MAX_REDIRECTS; hops++) {
			final URL url = checked(current);
			final HttpURLConnection connection = (HttpURLConnection) url.openConnection();
			try {
				connection.setInstanceFollowRedirects(false);
				connection.setConnectTimeout(CONNECT_MILLIS);
				connection.setReadTimeout(READ_MILLIS);
				connection.setRequestProperty("User-Agent", USER_AGENT);
				if (headers != null) {
					for (final Map.Entry<String, String> header : headers.entrySet()) {
						if (header.getValue() != null) {
							connection.setRequestProperty(header.getKey(), header.getValue());
						}
					}
				}
				// Android asks for a packed answer by itself, whose length says nothing about the file.
				connection.setRequestProperty("Accept-Encoding", "identity");
				if (goOn) {
					part.ask(connection);
				}
				final int code;
				try {
					code = connection.getResponseCode();
				}
				catch (final IOException e) {
					throw new Lost("No answer", e);
				}
				if ((code >= 300) && (code < 400)) {
					final String next = connection.getHeaderField("Location");
					if (next == null) {
						throw new IOException("Redirect without a place");
					}
					current = new URL(url, next).toString();
					continue;
				}
				final String named = fileName(current, connection.getHeaderField("Content-Disposition"));
				if (goOn && ((code == 416) || ((code == 206) && !part.isAnswer(connection, named)))) {
					// Another file than the one the part is of.
					goOn = false;
					current = address;
					continue;
				}
				final boolean rest = goOn && (code == 206);
				if (!rest && (code != 200)) {
					if (goOn && (code >= 500)) {
						throw new Lost("HTTP " + code, null);
					}
					throw new MapSources.Unavailable(MapSources.Why.REFUSED, "HTTP " + code, null);
				}
				if (!rest) {
					part.delete();
				}
				final long total = rest ? part.total() : connection.getContentLengthLong();
				if (total > limit) {
					part.delete();
					throw new IOException("Too large: " + total);
				}
				if (total > 0) {
					final long free = part.free();
					if (free < (total - part.length())) {
						final long needed = total - part.length();
						part.delete();
						throw new CustomContent.ImportException(CustomContent.Problem.NO_SPACE, null, needed, free);
					}
				}
				if (!rest) {
					part.begin(host, named, connection);
				}
				copy(connection, part, total, cancelled, progress, limit);
				part.finished();
				return named.isEmpty() ? null : named;
			}
			finally {
				connection.disconnect();
			}
		}
		throw new IOException("Too many redirects");
	}

	/** Adds what the connection still brings to the part. */
	private static void copy(final HttpURLConnection connection, final DownloadPart part, final long total,
			final BooleanSupplier cancelled, final Progress progress, final long limit) throws IOException {
		boolean keep = false;
		try (OutputStream out = new FileOutputStream(part.file, true)) {
			final byte[] buffer = new byte[32768];
			long count = part.length();
			long reported = 0;
			while (true) {
				final int n;
				try {
					n = connection.getInputStream().read(buffer);
				}
				catch (final IOException e) {
					throw new Lost("The connection was lost", e);
				}
				if ((cancelled != null) && cancelled.getAsBoolean()) {
					throw new Cancelled();
				}
				if (n < 0) {
					break;
				}
				count += n;
				if (count > limit) {
					throw new IOException("Too large");
				}
				out.write(buffer, 0, n);
				if ((progress != null) && ((count - reported) >= 65536)) {
					reported = count;
					progress.bytes(count, total);
				}
			}
			if ((total > 0) && (count < total)) {
				throw new Lost("The answer ended after " + count + " of " + total + " bytes", null);
			}
			if (progress != null) {
				progress.bytes(count, total >= 0 ? total : count);
			}
			keep = true;
		}
		catch (final Lost e) {
			keep = true;
			throw e;
		}
		catch (final Cancelled e) {
			throw e;
		}
		catch (final IOException e) {
			final long free = part.free();
			if (free < CustomContent.MIN_FREE_UNKNOWN) {
				throw new CustomContent.ImportException(CustomContent.Problem.NO_SPACE, e, Math.max(0, total), free);
			}
			throw e;
		}
		finally {
			if (!keep) {
				part.delete();
			}
		}
	}

	static URL checked(final String address) throws IOException {
		final URL url = new URL(address);
		final String protocol = url.getProtocol().toLowerCase(Locale.ROOT);
		final String host = url.getHost().toLowerCase(Locale.ROOT);
		final boolean own = host.equals("localhost") || host.equals("127.0.0.1") || host.equals("[::1]");
		if (!(protocol.equals("https") || (protocol.equals("http") && own)) || host.isEmpty()) {
			throw new IOException("Not a web address the launcher fetches: " + protocol);
		}
		return url;
	}

	/**
	 * Installs a downloaded file: a map goes to the Downloaded folder of the custom maps, a custom campaign to the
	 * Campaigns folder, and an archive gives the maps and campaigns in it by their names only (no folder of the archive
	 * is ever made, but the one of a map kept unpacked as a folder). Each has to open as what it claims to be.
	 *
	 * @param name the name the file was downloaded under
	 */
	public static List<Installed> install(final File root, final File downloaded, final String name)
			throws CustomContent.ImportException, IOException {
		return install(root, downloaded, name, () -> false);
	}

	/** Like {@link #install(File, File, String)}; until a map is put in its place, a cancel leaves everything as it was. */
	public static List<Installed> install(final File root, final File downloaded, final String name,
			final BooleanSupplier cancelled) throws CustomContent.ImportException, IOException {
		return install(root, downloaded, name, MAX_CAMPAIGN_BYTES, cancelled);
	}

	/** @param limit the most an archive may unpack to */
	static List<Installed> install(final File root, final File downloaded, final String name, final long limit,
			final BooleanSupplier cancelled) throws CustomContent.ImportException, IOException {
		final List<Installed> made = new ArrayList<>();
		final String typed = typedName(downloaded, name);
		if (isUnsupportedArchive(typed)) {
			throw MapArchive.refused(new IOException("No way to open " + typed));
		}
		if (isArchiveName(typed)) {
			made.addAll(installArchive(root, downloaded, limit, cancelled));
			if (made.isEmpty()) {
				throw new CustomContent.ImportException(CustomContent.Problem.NOT_A_MAP_NAME, null);
			}
			return made;
		}
		made.add(installOne(root, downloaded, typed));
		return made;
	}

	/**
	 * The name a file is installed under: its own when that tells what it is, else (a site's download address often
	 * carries no extension) one made from what the bytes are: an archive, a campaign or a map.
	 */
	static String typedName(final File file, final String name) {
		if (isInstallable(name)) {
			return name;
		}
		final String base = (name == null) || name.isEmpty() ? "download" : name;
		if (base.indexOf('.') >= 0) {
			return name;
		}
		try {
			final String archive = MapArchive.kindOf(file);
			if (archive != null) {
				return base + archive;
			}
		}
		catch (final IOException e) {
			return name;
		}
		if (!looksLikeMap(file)) {
			return name;
		}
		try {
			CustomCampaigns.check(file);
			return base + War3Campaign.EXTENSION;
		}
		catch (final CustomContent.ImportException e) {
			return base + ".w3x";
		}
	}

	private static Installed installOne(final File root, final File file, final String name)
			throws CustomContent.ImportException, IOException {
		final long size = file.length();
		if (size > limitFor(name)) {
			throw new CustomContent.ImportException(CustomContent.Problem.IO, null);
		}
		if (CustomCampaigns.isCampaignName(name)) {
			try (InputStream in = new FileInputStream(file)) {
				return new Installed(CustomCampaigns.importCampaign(root, name, in, size), true);
			}
		}
		if (CustomContent.mapFileName(name) == null) {
			throw new CustomContent.ImportException(CustomContent.Problem.NOT_A_MAP_NAME, null);
		}
		if (!looksLikeMap(file)) {
			throw new CustomContent.ImportException(CustomContent.Problem.UNREADABLE, null);
		}
		try (InputStream in = new FileInputStream(file)) {
			return new Installed(CustomContent.importMap(root, CustomContent.DOWNLOAD_FOLDER, name, in, size), false);
		}
	}

	/** Moves the map that is to be replaced out of the way; null when there is none. */
	static File setAside(final File target) throws IOException {
		if (!target.exists()) {
			return null;
		}
		final File aside = AtomicFileWrite.temporary(target, ASIDE);
		// With the map's own date it would count at once as what a stopped process left.
		target.setLastModified(System.currentTimeMillis());
		FileReplace.replace(target, aside);
		return aside;
	}

	/** Puts back what a stopped process set aside of this map and never replaced. */
	static void restoreAside(final File target) throws IOException {
		for (final File left : AtomicFileWrite.leftovers(target.getAbsoluteFile().getParentFile(),
				Collections.singleton(target.getName()), ASIDE)) {
			dropOrRestore(left, target);
		}
	}

	/** Deletes the map that was replaced, or puts it back when nothing took its place. */
	static void dropOrRestore(final File aside, final File target) throws IOException {
		if (aside == null) {
			return;
		}
		if (target.exists()) {
			DataPackage.deleteTree(aside);
		}
		else {
			FileReplace.replace(aside, target);
		}
	}

	/** A map an archive holds as a folder of its files, while it is written. */
	private static final class MapFolder {
		/** The folder's path in the archive, with a slash at the end. */
		final String path;
		final String name;
		final File staging;
		CustomContent.ImportException refused;

		MapFolder(final File root, final String path, final String name) {
			this.path = path;
			this.name = name;
			this.staging = AtomicFileWrite.temporary(new File(new File(root, CustomContent.DOWNLOAD_FOLDER), name), PART);
		}
	}

	/** A map or campaign file of an archive, unpacked under a name of no meaning. */
	private static final class UnpackedFile {
		final File file;
		final String name;

		UnpackedFile(final File file, final String name) {
			this.file = file;
			this.name = name;
		}
	}

	/** What is taken out of an archive before any of it is installed. */
	private static final class Unpacked {
		final List<UnpackedFile> files = new ArrayList<>();
		final List<MapFolder> folders = new ArrayList<>();
		/** The bytes unpacked so far. */
		long bytes;
		/** Why there may be a map that was not taken out: it is in an archive inside this one. */
		CustomContent.ImportException refused;

		void delete() {
			for (final UnpackedFile file : this.files) {
				file.file.delete();
			}
			for (final MapFolder folder : this.folders) {
				DataPackage.deleteTree(folder.staging);
			}
		}
	}

	/** What there is to take out of an archive, which its directory tells before anything is unpacked. */
	private static final class Directory {
		final List<MapFolder> folders = new ArrayList<>();
		/** Bytes of what is taken out of the archive, as the archive states them, and of the largest file of it. */
		long bytes;
		long largest;
	}

	/**
	 * Finds the folders named like a map that hold the map information directly. A folder inside another one is a part
	 * of that map. Where the directory cannot be read there are none; the files are then taken as they come.
	 */
	private static Directory directory(final File root, final List<MapArchive.Entry> files) {
		final Directory directory = new Directory();
		if (files == null) {
			return directory;
		}
		final List<MapFolder> found = new ArrayList<>();
		for (final MapArchive.Entry entry : files) {
			final String path = entry.path;
			final int file = path.lastIndexOf('/');
			if ((file > 0) && MAP_INFORMATION.equalsIgnoreCase(path.substring(file + 1))) {
				final String name = CustomContent.mapFileName(clean(path.substring(0, file)));
				if (name != null) {
					found.add(new MapFolder(root, path.substring(0, file + 1), name));
				}
			}
		}
		found.sort(Comparator.comparingInt(folder -> folder.path.length()));
		for (final MapFolder folder : found) {
			if (folderOf(directory.folders, folder.path) == null) {
				directory.folders.add(folder);
			}
		}
		for (final MapArchive.Entry entry : files) {
			if ((folderOf(directory.folders, entry.path) != null) || isTaken(clean(entry.path))) {
				directory.bytes += entry.size;
				directory.largest = Math.max(directory.largest, entry.size);
			}
		}
		return directory;
	}

	private static boolean isTaken(final String name) {
		return (CustomContent.mapFileName(name) != null) || CustomCampaigns.isCampaignName(name);
	}

	private static MapFolder folderOf(final List<MapFolder> folders, final String path) {
		for (final MapFolder folder : folders) {
			if (path.startsWith(folder.path)) {
				return folder;
			}
		}
		return null;
	}

	/** Where a file of a map kept as a folder goes, or null for a path that is not one below that folder. */
	private static File fileInFolder(final File folder, final String path) {
		final String[] parts = path.split("/", -1);
		if (parts.length > MAX_MAP_FOLDER_DEPTH) {
			return null;
		}
		File file = folder;
		for (final String part : parts) {
			final String name = clean(part);
			if (part.equals(".") || part.equals("..") || name.isEmpty()) {
				return null;
			}
			file = new File(file, name);
		}
		return file;
	}

	/** Checks the whole folder as a map and puts it in place of the map of the same name. */
	private static Installed place(final File root, final MapFolder folder, final String name)
			throws CustomContent.ImportException, IOException {
		if (folder.refused != null) {
			throw folder.refused;
		}
		CustomContent.check(folder.staging);
		final File target = new File(new File(root, CustomContent.DOWNLOAD_FOLDER), name);
		final File before = setAside(target);
		try {
			FileReplace.replace(folder.staging, target);
		}
		finally {
			dropOrRestore(before, target);
		}
		return new Installed(target, false);
	}

	private static void unpack(final MapArchive archive, final File to, final Unpacked unpacked, final long limit,
			final BooleanSupplier cancelled) throws IOException {
		try (OutputStream out = new FileOutputStream(to)) {
			final byte[] buffer = new byte[32768];
			int n;
			while ((n = archive.read(buffer)) >= 0) {
				if (cancelled.getAsBoolean()) {
					throw new Cancelled();
				}
				unpacked.bytes += n;
				if (unpacked.bytes > limit) {
					throw MapArchive.refused(new IOException("Unpacks too large"));
				}
				out.write(buffer, 0, n);
			}
		}
	}

	/** Takes everything out of the archive first, so that one with a damaged part changes nothing. */
	private static List<Installed> installArchive(final File root, final File file, final long limit,
			final BooleanSupplier cancelled) throws CustomContent.ImportException, IOException {
		// Of any archive: one that failed is not always tried again.
		for (final File left : AtomicFileWrite.leftovers(file.getAbsoluteFile().getParentFile(), ENTRY)) {
			discard(left);
		}
		final Unpacked unpacked = new Unpacked();
		try {
			unpack(root, file, unpacked, limit, cancelled);
			return install(root, unpacked);
		}
		catch (final CustomContent.ImportException | Cancelled e) {
			throw e;
		}
		catch (final IOException | RuntimeException e) {
			long free = file.getAbsoluteFile().getParentFile().getUsableSpace();
			if (root.isDirectory()) {
				free = Math.min(free, root.getUsableSpace());
			}
			if (free < CustomContent.MIN_FREE_UNKNOWN) {
				throw new CustomContent.ImportException(CustomContent.Problem.NO_SPACE, e, 0, free);
			}
			throw e;
		}
		finally {
			unpacked.delete();
		}
	}

	private static List<Installed> install(final File root, final Unpacked unpacked)
			throws CustomContent.ImportException, IOException {
		final List<Installed> made = new ArrayList<>();
		// Folders of an archive can hold different files of one name, and the later must not replace the earlier.
		final Map<String, File> names = new HashMap<>();
		CustomContent.ImportException last = unpacked.refused;
		for (final UnpackedFile file : unpacked.files) {
			try {
				final File same = names.get(file.name.toLowerCase(Locale.ROOT));
				if ((same == null) || !isSame(same, file.file)) {
					final String name = freeName(names, file.name);
					final Installed installed = installOne(root, file.file, name);
					names.put(name.toLowerCase(Locale.ROOT), installed.file);
					made.add(installed);
				}
			}
			catch (final CustomContent.ImportException e) {
				last = e;
			}
			file.file.delete();
		}
		for (final MapFolder folder : unpacked.folders) {
			try {
				final String name = freeName(names, folder.name);
				final Installed installed = place(root, folder, name);
				names.put(name.toLowerCase(Locale.ROOT), installed.file);
				made.add(installed);
			}
			catch (final CustomContent.ImportException e) {
				last = e;
			}
		}
		if (made.isEmpty() && (last != null)) {
			throw last;
		}
		return made;
	}

	/** The name, or "name (2)" and so on when the archive had one of that name before. */
	private static String freeName(final Map<String, File> names, final String name) {
		final int dot = name.lastIndexOf('.');
		String free = name;
		for (int i = 2; names.containsKey(free.toLowerCase(Locale.ROOT)); i++) {
			free = name.substring(0, dot) + " (" + i + ")" + name.substring(dot);
		}
		return free;
	}

	private static boolean isSame(final File a, final File b) throws IOException {
		if (!a.isFile() || (a.length() != b.length())) {
			return false;
		}
		try (InputStream first = new BufferedInputStream(new FileInputStream(a));
				InputStream second = new BufferedInputStream(new FileInputStream(b))) {
			int read;
			do {
				read = first.read();
				if (read != second.read()) {
					return false;
				}
			}
			while (read != -1);
		}
		return true;
	}

	private static void unpack(final File root, final File file, final Unpacked unpacked, final long limit,
			final BooleanSupplier cancelled) throws CustomContent.ImportException, IOException {
		try (MapArchive archive = MapArchive.open(file)) {
			final Directory directory = directory(root, archive.files());
			if (directory.bytes > limit) {
				throw MapArchive.refused(new IOException("Unpacks too large"));
			}
			// The files are copied into their places one by one while the unpacked ones wait.
			final long needed = directory.bytes + directory.largest;
			final long free = file.getAbsoluteFile().getParentFile().getUsableSpace();
			if (free < needed) {
				throw new CustomContent.ImportException(CustomContent.Problem.NO_SPACE, null, needed, free);
			}
			final List<MapFolder> folders = directory.folders;
			if (!folders.isEmpty()) {
				prepare(root, folders);
				unpacked.folders.addAll(folders);
			}
			String path;
			while ((path = archive.next()) != null) {
				if (cancelled.getAsBoolean()) {
					throw new Cancelled();
				}
				final MapFolder folder = folderOf(folders, path);
				if (folder != null) {
					final File to = fileInFolder(folder.staging, path.substring(folder.path.length()));
					if (to == null) {
						folder.refused = new CustomContent.ImportException(CustomContent.Problem.UNREADABLE, null);
					}
					else if (folder.refused == null) {
						Files.createDirectories(to.getParentFile().toPath());
						unpack(archive, to, unpacked, limit, cancelled);
					}
					continue;
				}
				// Only the entry's own name is used; no path of the archive reaches the file system.
				final String name = clean(path);
				if (isTaken(name)) {
					final File scratch = AtomicFileWrite.temporary(file, ENTRY);
					unpacked.files.add(new UnpackedFile(scratch, name));
					unpack(archive, scratch, unpacked, limit, cancelled);
				}
				else if (isArchiveName(name) || isUnsupportedArchive(name)) {
					unpacked.refused = MapArchive.refused(new IOException("An archive inside the archive: " + name));
				}
			}
		}
	}

	/**
	 * Makes the folder the maps go to and clears it of what stopped processes left of these maps. A map that was set
	 * aside and never replaced goes back to its place.
	 */
	private static void prepare(final File root, final List<MapFolder> folders)
			throws CustomContent.ImportException, IOException {
		final File into = new File(root, CustomContent.DOWNLOAD_FOLDER);
		if (!CustomContent.ensureStructure(root) || !(into.isDirectory() || into.mkdirs() || into.isDirectory())) {
			throw new CustomContent.ImportException(CustomContent.Problem.NO_FOLDER, null);
		}
		final List<String> names = new ArrayList<>();
		for (final MapFolder folder : folders) {
			names.add(folder.name);
		}
		for (final File left : AtomicFileWrite.leftovers(into, names, PART)) {
			DataPackage.deleteTree(left);
		}
		for (final MapFolder folder : folders) {
			restoreAside(new File(into, folder.name));
		}
	}

	/**
	 * Clears a folder of maps of the folders stopped processes left of any map, not only of one that is fetched again.
	 * A map that was set aside and never replaced goes back to its place. For the start of the launcher.
	 */
	static void sweepLeftovers(final File folder) {
		try {
			for (final String suffix : new String[] { PART, UnpackedMapRestore.STAGING }) {
				for (final File left : AtomicFileWrite.leftovers(folder, suffix)) {
					DataPackage.deleteTree(left);
				}
			}
			for (final File left : AtomicFileWrite.leftovers(folder, ASIDE)) {
				final String name = AtomicFileWrite.nameBefore(left.getName(), ASIDE);
				// a long name was cut short, and with it the ending that makes the file a map
				if (CustomContent.mapFileName(name) != null) {
					dropOrRestore(left, new File(folder, name));
				}
			}
		}
		catch (final IOException e) {
			LauncherLog.w("Unable to clear " + folder, e);
		}
	}

	/**
	 * Clears the folder downloads go to, for the start of the launcher: what the last one left half unpacked goes, and
	 * so does a half fetched file, unless the player can still go on with it.
	 */
	public static void sweepDownloads(final File download) {
		final DownloadPart part = new DownloadPart(download);
		final boolean kept = part.canGoOn()
				&& (download.lastModified() > (System.currentTimeMillis() - KEEP_PART_MILLIS));
		final File[] files = download.getAbsoluteFile().getParentFile().listFiles();
		if (files != null) {
			for (final File file : files) {
				if (!kept || !part.isOwn(file)) {
					discard(file);
				}
			}
		}
	}

	/** Removes a temporary file that has served its turn. */
	public static void discard(final File file) {
		try {
			Files.deleteIfExists(file.toPath());
		}
		catch (final IOException e) {
			LauncherLog.w("Unable to delete " + file, e);
		}
	}
}
