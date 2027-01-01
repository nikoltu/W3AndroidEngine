package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.CRC32;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.viewer5.handlers.mdx.AxisSpread;
import com.etheller.warsmash.viewer5.handlers.mdx.HeadShape;
import com.etheller.warsmash.viewer5.handlers.mdx.HeadTurn;
import com.etheller.warsmash.viewer5.handlers.mdx.ParticleLook;

/** What was found out about an effect file is there again in the next run. */
class PkbResultsTest {
	/** Of the sources that decide what is found out and how it is written, line ends aside. */
	private static final long SOURCES = 504217328L;

	@TempDir
	File folder;

	private static ByteBuffer effect() {
		return ByteBuffer.wrap(PkbEffectFiles.burst("fire.dds"));
	}

	private static byte[] bytes(final List<PkbDrawn> drawn) throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		PkbDrawn.write(drawn, new DataOutputStream(bytes));
		return bytes.toByteArray();
	}

	private static List<PkbDrawn> drawn() {
		final List<PkbDrawn> drawn = PkbDrawn.of(PkbEffect.readToShow(effect()).getLayers());
		assertFalse(drawn.isEmpty());
		return drawn;
	}

	@Test
	void aResultIsReadAsItWasWritten() throws IOException {
		final List<PkbDrawn> drawn = drawn();
		final File file = PkbResults.fileFor(effect(), this.folder);
		assertNull(PkbResults.read(file));
		PkbResults.write(file, new PkbResults.Result(drawn, " is shown"));
		final PkbResults.Result read = PkbResults.read(file);
		assertEquals(" is shown", read.note);
		assertArrayEquals(bytes(drawn), bytes(read.drawn));
		assertEquals(drawn.get(0).texture, read.drawn.get(0).texture);
		assertEquals(drawn.get(0).lifetime, read.drawn.get(0).lifetime);
		assertEquals(drawn.get(0).bursts.size(), read.drawn.get(0).bursts.size());
	}

	@Test
	void renderersOfALayerShareTheirLookAgain() throws IOException {
		final PkbDrawn one = drawn().get(0);
		final byte[] written = bytes(java.util.Arrays.asList(one, one));
		final List<PkbDrawn> read = PkbDrawn.read(new DataInputStream(new ByteArrayInputStream(written)));
		assertSame(read.get(0).look, read.get(1).look);
	}

	@Test
	void shapesOfAllKindsAreReadAsTheyWereWritten() throws IOException {
		final float[][] axis = { { 1, 2, 3 }, { 4, 5, 6 } };
		final HeadTurn turn = new HeadTurn(1, 2, 3, 4, 5, 6);
		final ParticleLook.Course length = new ParticleLook.Course(new float[] { 0, 0.3f, 1 },
				new float[][] { { 1 }, { 2 }, { 3 } }, 0.5f, 2);
		for (final HeadShape shape : new HeadShape[] { HeadShape.turned(turn), HeadShape.turned(null),
				HeadShape.of(HeadShape.Kind.PLANE, axis, axis, turn),
				HeadShape.alongWay(HeadShape.Kind.CAPSULE, new float[] { 7, 8 }),
				HeadShape.scattered(HeadShape.Kind.AXIAL, new AxisSpread(axis, length)),
				HeadShape.chosen(HeadShape.Kind.HALF_AXES, new float[][][] { axis, axis }, new float[][][] { axis, axis },
						null) }) {
			final byte[] written = bytes(shape);
			final HeadShape read = HeadShape.read(new DataInputStream(new ByteArrayInputStream(written)));
			assertEquals(shape.getKind(), read.getKind());
			assertArrayEquals(written, bytes(read));
		}
	}

	private static byte[] bytes(final HeadShape shape) throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		shape.write(new DataOutputStream(bytes));
		return bytes.toByteArray();
	}

	@Test
	void aDamagedOrOlderResultIsNotUsed() throws IOException {
		final File file = PkbResults.fileFor(effect(), this.folder);
		for (final int place : new int[] { 7, 30, -1 }) {
			PkbResults.write(file, new PkbResults.Result(drawn(), ""));
			final byte[] bytes = Files.readAllBytes(file.toPath());
			if (place >= 0) {
				bytes[place]++;
			}
			Files.write(file.toPath(), place >= 0 ? bytes : java.util.Arrays.copyOf(bytes, bytes.length / 2));
			assertNull(PkbResults.read(file));
		}
	}

	/** The first run writes what it finds out, and the next one, for which it was made empty here, believes it. */
	@Test
	void theNextRunTakesTheResultOfTheFirst() {
		// a file of the same bytes at any path
		final DataSource dataSource = (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(),
				new Class<?>[] { DataSource.class }, (proxy, method, args) -> {
					switch (method.getName()) {
					case "findFirst":
						return ((String[]) args[0])[0];
					case "originOf":
						return "test";
					case "read":
						return effect();
					case "opener":
						return null;
					default:
						throw new UnsupportedOperationException(method.getName());
					}
				});
		assertEquals(1, new PkbCache(() -> this.folder).find("fx/kept1.pkfx", dataSource, GraphicsSet.DE).size());
		final File file = PkbResults.fileFor(effect(), this.folder);
		assertEquals(1, PkbResults.read(file).drawn.size());
		PkbResults.write(file, new PkbResults.Result(Collections.emptyList(), ""));
		assertEquals(0, new PkbCache(() -> this.folder).find("fx/kept2.pkfx", dataSource, GraphicsSet.DE).size());
	}

	@Test
	void withoutAFolderNothingIsKept() {
		assertNull(PkbResults.fileFor(effect(), null));
		assertNull(PkbResults.read(null));
		PkbResults.write(null, new PkbResults.Result(Collections.emptyList(), ""));
	}

	/**
	 * When this fails, the way effects are found out or written may have changed: raise {@link PkbResults#VERSION}
	 * unless every result stays the same, and put the number told here into {@link #SOURCES}.
	 */
	@Test
	void theVersionGoesWithTheSources() throws IOException {
		Path root = Paths.get("src/com/etheller/warsmash/viewer5/handlers/mdx");
		if (!Files.isDirectory(root)) {
			root = Paths.get("core").resolve(root);
		}
		final List<Path> sources;
		try (Stream<Path> files = Files.list(root.resolve("pkb"))) {
			sources = files.sorted().collect(Collectors.toList());
		}
		for (final String name : new String[] { "AxisSpread", "HeadShape", "HeadTurn", "ParticleLook",
				"ParticleWays" }) {
			sources.add(root.resolve(name + ".java"));
		}
		final CRC32 crc = new CRC32();
		for (final Path source : sources) {
			crc.update(new String(Files.readAllBytes(source), StandardCharsets.UTF_8).replace("\r", "")
					.getBytes(StandardCharsets.UTF_8));
		}
		assertTrue(sources.size() > 20);
		assertEquals(SOURCES, crc.getValue(), "raise PkbResults.VERSION if results change, then put the new number here");
	}
}
