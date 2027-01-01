package com.etheller.warsmash.viewer5.gl;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import java.util.function.Supplier;
import java.util.zip.CRC32;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.utils.BufferUtils;
import com.etheller.warsmash.util.KeptBetweenGames;
import com.etheller.warsmash.util.Log;

/**
 * The programs as the driver built them, kept in files: compiling those of a map again takes a good part of a second
 * and more, at every start and for every map. A program is known by its sources and by the driver, so that another
 * driver, or the same after an update, builds its own.
 */
final class BuiltPrograms {
	private static final int GL_PROGRAM_BINARY_RETRIEVABLE_HINT = 0x8257;
	private static final int GL_PROGRAM_BINARY_LENGTH = 0x8741;
	private static final int GL_NUM_PROGRAM_BINARY_FORMATS = 0x87FE;
	private static final int MAGIC = 0x57505232;
	/** Past this many files most are of sources or drivers that are gone. */
	private static final int MOST_FILES = 400;
	private static final String ENDING = ".prg";
	/** There only while the first program of a run is given to the driver. */
	private static final String TRIED = "tried";

	private final File folder;
	private final ProgramBinaryExtension driver;
	private final byte[] driverName;
	private boolean tried;

	private BuiltPrograms(final File folder, final ProgramBinaryExtension driver, final byte[] driverName) {
		this.folder = folder;
		this.driver = driver;
		this.driverName = driverName;
	}

	/** @return null where the driver gives no programs out or there is no place to keep them */
	static BuiltPrograms open(final GL20 gl, final ProgramBinaryExtension driver, final File cacheFolder) {
		if ((driver == null) || (cacheFolder == null) || DesktopShaderAdapter.isMacDesktop()) {
			return null;
		}
		final IntBuffer formats = BufferUtils.newIntBuffer(16);
		gl.glGetIntegerv(GL_NUM_PROGRAM_BINARY_FORMATS, formats);
		if ((gl.glGetError() != GL20.GL_NO_ERROR) || (formats.get(0) <= 0)) {
			return null;
		}
		final File folder = new File(cacheFolder, "programs");
		if (!folder.isDirectory() && !folder.mkdirs()) {
			return null;
		}
		final byte[] driverName = (gl.glGetString(GL20.GL_VENDOR) + "|" + gl.glGetString(GL20.GL_RENDERER) + "|"
				+ gl.glGetString(GL20.GL_VERSION)).getBytes(StandardCharsets.UTF_8);
		if (new File(folder, TRIED + nameOf(driverName)).exists()) {
			Log.error("The graphics driver did not survive a program it had built; they are compiled at every start");
			return null;
		}
		final String[] files = folder.list();
		if ((files != null) && (files.length > MOST_FILES)) {
			for (final String file : files) {
				if (file.endsWith(ENDING)) {
					new File(folder, file).delete();
				}
			}
		}
		return new BuiltPrograms(folder, driver, driverName);
	}

	/**
	 * @param compile makes the program of the sources; libGDX makes the calls for it all in its constructor
	 * @return the program, built from the kept one where there is one that the driver takes
	 */
	ShaderProgram get(final String vertex, final String fragment, final Supplier<ShaderProgram> compile) {
		final File file = new File(this.folder, nameOf(this.driverName, vertex.getBytes(StandardCharsets.UTF_8),
				fragment.getBytes(StandardCharsets.UTF_8)) + ENDING);
		final Kept kept = read(file);
		if (kept != null) {
			final ShaderProgram program = compileOver(compile, kept);
			if (program.isCompiled()) {
				return program;
			}
			program.dispose();
			file.delete();
		}
		final ShaderProgram program = compileOver(compile, null);
		if (program.isCompiled()) {
			write(file, program.getHandle());
		}
		return program;
	}

	/** libGDX compiles in its constructor alone, so what it asks of the driver there is answered from the kept one. */
	private ShaderProgram compileOver(final Supplier<ShaderProgram> compile, final Kept kept) {
		final GL20 gl = Gdx.gl20;
		Gdx.gl20 = (GL20) Proxy.newProxyInstance(GL20.class.getClassLoader(), new Class<?>[] { GL20.class },
				(proxy, method, args) -> {
					final String name = method.getName();
					if (name.equals("glLinkProgram")) {
						final int program = (Integer) args[0];
						if (kept != null) {
							give(program, kept);
							return null;
						}
						this.driver.glProgramParameteri(program, GL_PROGRAM_BINARY_RETRIEVABLE_HINT, GL20.GL_TRUE);
					}
					else if (kept != null) {
						if (name.equals("glShaderSource") || name.equals("glCompileShader")
								|| name.equals("glAttachShader")) {
							return null;
						}
						if (name.equals("glGetShaderiv")) {
							((IntBuffer) args[2]).put(0, GL20.GL_TRUE);
							return null;
						}
					}
					try {
						return method.invoke(gl, args);
					}
					catch (final InvocationTargetException e) {
						throw e.getCause();
					}
				});
		try {
			return compile.get();
		}
		finally {
			Gdx.gl20 = gl;
		}
	}

	private void give(final int program, final Kept kept) throws IOException {
		if (this.tried) {
			this.driver.glProgramBinary(program, kept.format, kept.binary);
			return;
		}
		this.tried = true;
		final File mark = new File(this.folder, TRIED + nameOf(this.driverName));
		mark.createNewFile();
		this.driver.glProgramBinary(program, kept.format, kept.binary);
		mark.delete();
	}

	private static String nameOf(final byte[]... parts) {
		final StringBuilder name = new StringBuilder();
		final byte[] digest = KeptBetweenGames.digest(parts);
		for (int i = 0; i < 16; i++) {
			name.append(Character.forDigit((digest[i] >> 4) & 15, 16)).append(Character.forDigit(digest[i] & 15, 16));
		}
		return name.toString();
	}

	private static final class Kept {
		private final int format;
		private final ByteBuffer binary;

		private Kept(final int format, final ByteBuffer binary) {
			this.format = format;
			this.binary = binary;
		}
	}

	private static Kept read(final File file) {
		if (!file.isFile()) {
			return null;
		}
		try (DataInputStream in = new DataInputStream(new FileInputStream(file))) {
			if (in.readInt() != MAGIC) {
				return null;
			}
			final int format = in.readInt();
			final long check = in.readLong();
			final byte[] bytes = new byte[(int) Math.max(0, file.length() - 16)];
			in.readFully(bytes);
			if (checkOf(bytes) != check) {
				return null;
			}
			final ByteBuffer binary = BufferUtils.newByteBuffer(bytes.length);
			binary.put(bytes).flip();
			return new Kept(format, binary);
		}
		catch (final IOException e) {
			// it is compiled as if there were none, and written anew
			Log.error(e);
			return null;
		}
	}

	private static long checkOf(final byte[] bytes) {
		final CRC32 check = new CRC32();
		check.update(bytes, 0, bytes.length);
		return check.getValue();
	}

	private void write(final File file, final int program) {
		final IntBuffer length = BufferUtils.newIntBuffer(16);
		Gdx.gl20.glGetProgramiv(program, GL_PROGRAM_BINARY_LENGTH, length);
		final int size = length.get(0);
		if (size <= 0) {
			return;
		}
		final IntBuffer format = BufferUtils.newIntBuffer(16);
		final ByteBuffer binary = BufferUtils.newByteBuffer(size);
		length.put(0, 0);
		this.driver.glGetProgramBinary(program, length, format, binary);
		if ((length.get(0) <= 0) || (length.get(0) > size)) {
			return;
		}
		final byte[] bytes = new byte[length.get(0)];
		binary.position(0);
		binary.get(bytes);
		final File part = new File(file.getPath() + ".part");
		try (DataOutputStream out = new DataOutputStream(new FileOutputStream(part))) {
			out.writeInt(MAGIC);
			out.writeInt(format.get(0));
			out.writeLong(checkOf(bytes));
			out.write(bytes);
		}
		catch (final IOException e) {
			Log.error(e);
			part.delete();
			return;
		}
		// Windows gives no file the name of one that is there, as a damaged one is
		if (!part.renameTo(file) && !(file.delete() && part.renameTo(file))) {
			part.delete();
		}
	}
}
