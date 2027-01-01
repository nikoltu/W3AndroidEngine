package com.etheller.warsmash.desktop;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.etheller.warsmash.launcher.LauncherStore;
import com.etheller.warsmash.util.Log;

/**
 * Which of a computer's graphics cards Windows runs this program on: the choice of its own Settings (System, Display,
 * Graphics), kept for the program's exe in the player's part of the registry. The hints the drivers look for
 * (NvOptimusEnablement, AmdPowerXpressRequestHighPerformance) must be exported by that exe, which is Java's, so they
 * cannot be given here. Nothing is written until the player asks for the fast card, and what stood there before is
 * put back when they take it back. Windows reads the choice when a program starts.
 */
public final class WindowsGraphicsChoice {
	/** The player's own values, by name. */
	interface Values {
		/** @return the value's text, or null when there is none */
		String read(String name) throws IOException;

		void write(String name, String text) throws IOException;

		void delete(String name) throws IOException;
	}

	static final String KEY_PROGRAM = "desktopGraphicsCardProgram";
	static final String KEY_BEFORE = "desktopGraphicsCardBefore";
	private static final String FOLDER = "HKCU\\Software\\Microsoft\\DirectX\\UserGpuPreferences";
	private static final String PREFERENCE = "GpuPreference=";
	private static final String FAST = PREFERENCE + "2";

	private final Values values;
	private final String program;
	private final LauncherStore store;

	WindowsGraphicsChoice(final Values values, final String program, final LauncherStore store) {
		this.values = values;
		this.program = program;
		this.store = store;
	}

	/** @return the choice for the exe this program runs in, or null where there is none to make */
	public static WindowsGraphicsChoice open(final LauncherStore store) {
		final String program = program();
		return program == null ? null : new WindowsGraphicsChoice(new Registry(), program, store);
	}

	private static String program() {
		return System.getProperty("os.name", "").startsWith("Windows")
				? ProcessHandle.current().info().command().orElse(null)
				: null;
	}

	/** Tells the log which card draws this run, and what Windows was asked for; needs the window's thread. */
	static void logCard() {
		Log.warn("Graphics card: " + Gdx.gl.glGetString(GL20.GL_RENDERER) + " (" + Gdx.gl.glGetString(GL20.GL_VENDOR)
				+ "), OpenGL " + Gdx.gl.glGetString(GL20.GL_VERSION));
		final String program = program();
		if (program == null) {
			return;
		}
		final Thread thread = new Thread(() -> {
			try {
				final String asked = new Registry().read(program);
				Log.warn("Graphics card asked of Windows for " + new File(program).getName() + ": "
						+ (asked == null ? "none" : asked));
			}
			catch (final IOException e) {
				Log.warn("The graphics card asked of Windows is not known: " + e.getMessage());
			}
		}, "graphics-card");
		thread.setDaemon(true);
		thread.start();
	}

	/** Whether Windows is asked for the fast card, by the launcher or by the player in the Settings of Windows. */
	public boolean isFast() throws IOException {
		final String text = this.values.read(this.program);
		return (text != null) && Arrays.asList(text.split(";")).contains(FAST);
	}

	public void setFast(final boolean fast) throws IOException {
		if (fast == isFast()) {
			return;
		}
		final String written = this.store.getString(KEY_PROGRAM, null);
		if (written != null) {
			// Also for the exe of a copy of the program in another folder, which was asked for before this one.
			takeBack(written, this.store.getString(KEY_BEFORE, ""));
			this.store.edit().remove(KEY_PROGRAM).remove(KEY_BEFORE).commit();
		}
		if (!fast) {
			if (isFast()) {
				// The player's own choice in the Settings of Windows.
				put(this.program, without(this.values.read(this.program)));
			}
			return;
		}
		final String before = this.values.read(this.program);
		// Kept first: a choice that is written but not known as the launcher's own could not be taken back.
		this.store.edit().putString(KEY_PROGRAM, this.program).putString(KEY_BEFORE, before == null ? "" : before)
				.commit();
		this.values.write(this.program, without(before) + FAST + ";");
	}

	private void takeBack(final String name, final String before) throws IOException {
		final String now = this.values.read(name);
		// Changed in the Settings of Windows since, it is the player's again.
		if ((without(before) + FAST + ";").equals(now)) {
			put(name, before);
		}
	}

	private void put(final String name, final String text) throws IOException {
		if (text.isEmpty()) {
			this.values.delete(name);
		}
		else {
			this.values.write(name, text);
		}
	}

	/** The other settings Windows keeps in the same text ("SwapEffectUpgradeEnable=1;"). */
	private static String without(final String text) {
		final StringBuilder kept = new StringBuilder();
		for (final String entry : (text == null ? "" : text).split(";")) {
			if (!entry.isEmpty() && !entry.startsWith(PREFERENCE)) {
				kept.append(entry).append(';');
			}
		}
		return kept.toString();
	}

	/** The registry through Windows' own reg.exe. */
	static final class Registry implements Values {
		private static final String TYPE = "REG_SZ";

		@Override
		public String read(final String name) throws IOException {
			final StringBuilder said = new StringBuilder();
			return run(said, "query", FOLDER, "/v", name) == 0 ? parse(said.toString()) : null;
		}

		/** The text in what "reg query" prints: the name, the type and the text in one line. */
		static String parse(final String said) {
			for (final String line : said.split("\r?\n")) {
				final int type = line.lastIndexOf("    " + TYPE);
				if (type >= 0) {
					return line.substring(type + 4 + TYPE.length()).trim();
				}
			}
			return null;
		}

		@Override
		public void write(final String name, final String text) throws IOException {
			change("add", FOLDER, "/v", name, "/t", TYPE, "/d", text, "/f");
		}

		@Override
		public void delete(final String name) throws IOException {
			change("delete", FOLDER, "/v", name, "/f");
		}

		private static void change(final String... arguments) throws IOException {
			final StringBuilder said = new StringBuilder();
			final int result = run(said, arguments);
			if (result != 0) {
				throw new IOException("reg " + arguments[0] + " ended with " + result + ": " + said.toString().trim());
			}
		}

		private static int run(final StringBuilder said, final String... arguments) throws IOException {
			final List<String> command = new ArrayList<>();
			final String windows = System.getenv("SystemRoot");
			command.add(windows == null ? "reg.exe" : windows + "\\System32\\reg.exe");
			command.addAll(Arrays.asList(arguments));
			final Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
			try {
				process.getOutputStream().close();
				said.append(new String(process.getInputStream().readAllBytes(), StandardCharsets.ISO_8859_1));
				if (!process.waitFor(10, TimeUnit.SECONDS)) {
					throw new IOException("reg does not end");
				}
				return process.exitValue();
			}
			catch (final InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new IOException("Interrupted while reg ran", e);
			}
			finally {
				process.destroy();
			}
		}
	}
}
