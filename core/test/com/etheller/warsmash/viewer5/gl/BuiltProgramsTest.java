package com.etheller.warsmash.viewer5.gl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.etheller.warsmash.testing.NoDrawing;

/** A program the driver built once is given back to it at the next start, and is never another one than the sources'. */
class BuiltProgramsTest {
	private static final int LENGTH = 0x8741;
	private static final int FORMATS = 0x87FE;

	@TempDir
	Path folder;
	private Runnable restoreDriver;
	private Driver driver;

	/** Keeps of each program the sources it was compiled from or given back with. */
	private static final class Driver extends NoDrawing implements ProgramBinaryExtension {
		private final Map<Integer, String> shaders = new HashMap<>();
		private final Map<Integer, String> programs = new HashMap<>();
		private final Map<Integer, Integer> states = new HashMap<>();
		private String version = "1";
		private int formats = 1;
		private int compiled;
		private int given;
		private boolean refuses;
		private boolean dies;

		@Override
		public void glGetIntegerv(final int pname, final IntBuffer params) {
			if (pname == FORMATS) {
				params.put(0, this.formats);
			}
			else {
				super.glGetIntegerv(pname, params);
			}
		}

		@Override
		public String glGetString(final int name) {
			return name == GL20.GL_VERSION ? this.version : "made up";
		}

		@Override
		public void glShaderSource(final int shader, final String source) {
			this.shaders.put(shader, source);
		}

		@Override
		public void glCompileShader(final int shader) {
			this.compiled++;
		}

		@Override
		public void glAttachShader(final int program, final int shader) {
			this.programs.merge(program, this.shaders.get(shader), String::concat);
		}

		@Override
		public void glLinkProgram(final int program) {
			this.states.put(program, 1);
		}

		@Override
		public void glGetProgramiv(final int program, final int pname, final IntBuffer params) {
			if (pname == GL20.GL_LINK_STATUS) {
				params.put(0, this.states.getOrDefault(program, 0));
			}
			else if (pname == LENGTH) {
				params.put(0, this.programs.get(program).length());
			}
			else {
				super.glGetProgramiv(program, pname, params);
			}
		}

		@Override
		public void glProgramParameteri(final int program, final int pname, final int value) {
		}

		@Override
		public void glGetProgramBinary(final int program, final IntBuffer length, final IntBuffer binaryFormat,
				final ByteBuffer binary) {
			final String content = this.programs.get(program);
			length.put(0, content.length());
			binaryFormat.put(0, 77);
			for (int i = 0; i < content.length(); i++) {
				binary.put(i, (byte) content.charAt(i));
			}
		}

		@Override
		public void glProgramBinary(final int program, final int binaryFormat, final ByteBuffer binary) {
			if (this.dies) {
				throw new IllegalStateException("gone");
			}
			assertEquals(77, binaryFormat);
			this.given++;
			final StringBuilder content = new StringBuilder();
			while (binary.hasRemaining()) {
				content.append((char) binary.get());
			}
			this.programs.put(program, content.toString());
			this.states.put(program, this.refuses ? 0 : 1);
		}
	}

	@BeforeEach
	void aDriver() {
		this.driver = new Driver();
		this.restoreDriver = this.driver.install();
	}

	@AfterEach
	void restore() {
		this.restoreDriver.run();
	}

	private BuiltPrograms open() {
		return BuiltPrograms.open(Gdx.gl20, this.driver, this.folder.toFile());
	}

	/** Makes the program at a new start and says how many shaders were compiled for it. */
	private int compiledFor(final String vertex, final String fragment) {
		final int before = this.driver.compiled;
		final GL20 gl = Gdx.gl20;
		final ShaderProgram program = open().get(vertex, fragment, () -> new CachedShaderProgram(vertex, fragment));
		assertSame(gl, Gdx.gl20);
		assertTrue(program.isCompiled());
		assertEquals(vertex + fragment, this.driver.programs.get(program.getHandle()));
		return this.driver.compiled - before;
	}

	private File[] files() {
		return this.folder.resolve("programs").toFile().listFiles();
	}

	@Test
	void aProgramIsCompiledOnlyAtTheFirstStart() {
		assertEquals(2, compiledFor("vertex", "fragment"));
		assertEquals(0, this.driver.given);
		assertEquals(0, compiledFor("vertex", "fragment"));
		assertEquals(1, this.driver.given);
		assertEquals(1, files().length);
	}

	@Test
	void otherSourcesAndOtherDriversHaveTheirOwn() {
		compiledFor("vertex", "fragment");
		assertEquals(2, compiledFor("vertex", "fragment2"));
		assertEquals(2, compiledFor("vertexf", "ragment"));
		this.driver.version = "2";
		assertEquals(2, compiledFor("vertex", "fragment"));
		assertEquals(0, this.driver.given);
	}

	@Test
	void oneTheDriverRefusesIsCompiled() {
		compiledFor("vertex", "fragment");
		this.driver.refuses = true;
		assertEquals(2, compiledFor("vertex", "fragment"));
		this.driver.refuses = false;
		assertEquals(0, compiledFor("vertex", "fragment"));
	}

	@Test
	void aDamagedFileIsNotGivenToTheDriver() throws IOException {
		compiledFor("vertex", "fragment");
		final Path file = files()[0].toPath();
		final byte[] bytes = Files.readAllBytes(file);
		bytes[bytes.length - 1]++;
		Files.write(file, bytes);
		assertEquals(2, compiledFor("vertex", "fragment"));
		assertEquals(0, this.driver.given);
		assertEquals(0, compiledFor("vertex", "fragment"));
	}

	@Test
	void aDriverThatDiesOfOneIsGivenNoneAgain() {
		compiledFor("vertex", "fragment");
		this.driver.dies = true;
		try {
			compiledFor("vertex", "fragment");
		}
		catch (final IllegalStateException e) {
			assertEquals("gone", e.getMessage());
		}
		assertNull(open());
		this.driver.version = "2";
		assertNotNull(open());
	}

	@Test
	void aDriverThatGivesNoneOutCompilesAsBefore() {
		this.driver.formats = 0;
		assertNull(open());
	}
}
