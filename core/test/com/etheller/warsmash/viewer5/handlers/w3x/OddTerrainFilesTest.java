package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Proxy;
import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.w3x.w3e.War3MapW3e;
import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3i;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.WorldEditStrings;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.Terrain;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.TerrainTables;
import com.hiveworkshop.rms.parsers.mdlx.MdlxGeoset;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;

/** The ground of a map that brings pictures and cliff models of its own, of any shape or damaged. */
class OddTerrainFilesTest extends WorldFrameRig {
	private static final int CORNERS = 9;
	private static final String[] PICTURES = { "Tiles\\Dirt.blp", "Tiles\\Grass.blp", "Tiles\\Cliff.blp",
			"Water\\W00.blp", "Water\\W01.blp", "Blight.blp" };

	private final Map<String, byte[]> files = new TreeMap<>();
	private byte[] cliffModel = cliffModel(3, 1);
	private int width;
	private int height;
	private int layersFilled;

	/** Knows the size of the array texture made last, which each is filled right after. */
	@Override
	NoDrawing driver() {
		return new NoDrawing() {
			@Override
			public void glTexImage3D(final int target, final int level, final int format, final int width,
					final int height, final int depth, final int border, final int from, final int type,
					final Buffer pixels) {
				OddTerrainFilesTest.this.width = width;
				OddTerrainFilesTest.this.height = height;
			}

			@Override
			public void glTexSubImage3D(final int target, final int level, final int x, final int y, final int z,
					final int width, final int height, final int depth, final int format, final int type,
					final Buffer pixels) {
				assertEquals(OddTerrainFilesTest.this.width, width);
				assertEquals(OddTerrainFilesTest.this.height, height);
				assertTrue(pixels.remaining() >= (width * height * depth * 4), width + "x" + height + ": " + pixels);
				// the layers of the ground are cleared many at a time first
				OddTerrainFilesTest.this.layersFilled += depth == 1 ? 1 : 0;
			}
		};
	}

	@BeforeEach
	void theFilesOfTheGame() {
		this.files.put("UI\\WorldEditGameStrings.txt", new byte[0]);
		this.files.put("TerrainArt\\Terrain.slk", table("tileID,dir,file", "Ldrt,Tiles,Dirt", "Lgrs,Tiles,Grass"));
		this.files.put("TerrainArt\\CliffTypes.slk", table("cliffID,cliffModelDir,rampModelDir,texDir,texFile,groundTile",
				"CLdi,Cliffs,CliffTrans,Tiles,Cliff,Ldrt"));
		this.files.put("TerrainArt\\Water.slk", table("waterID,texFile,numTex", "LSha,Water\\W,2"));
		for (final String picture : PICTURES) {
			this.files.put(picture, picture(128, 128));
		}
	}

	private static byte[] table(final String... rows) {
		final StringBuilder table = new StringBuilder(
				"ID;PWXL;N;E\nB;X" + rows[0].split(",").length + ";Y" + rows.length + ";D0\n");
		for (int y = 0; y < rows.length; y++) {
			final String[] cells = rows[y].split(",");
			for (int x = 0; x < cells.length; x++) {
				table.append("C;X" + (x + 1) + ";Y" + (y + 1) + ";K\"" + cells[x] + "\"\n");
			}
		}
		return table.append("E\n").toString().getBytes(StandardCharsets.UTF_8);
	}

	private static byte[] picture(final int width, final int height) {
		final ByteBuffer file = ByteBuffer.allocate(156 + 1024 + (width * height)).order(ByteOrder.LITTLE_ENDIAN);
		file.put("BLP1".getBytes(StandardCharsets.US_ASCII)).putInt(1).putInt(0).putInt(width).putInt(height).putInt(5)
				.putInt(0);
		file.putInt(28, 156 + 1024).putInt(92, width * height);
		return file.array();
	}

	private static byte[] cliffModel(final int points, final int uvSets) {
		final MdlxModel model = new MdlxModel();
		model.setVersion(800);
		final MdlxGeoset geoset = new MdlxGeoset();
		geoset.setVertices(new float[points * 3]);
		geoset.setNormals(new float[points * 3]);
		geoset.setFaceTypeGroups(new long[] { 4 });
		geoset.setFaceGroups(new long[] { 3 });
		geoset.setFaces(new short[] { 0, 1, 2 });
		geoset.setVertexGroups(new short[points]);
		geoset.setMatrixGroups(new long[] { 1 });
		geoset.setMatrixIndices(new long[] { 0 });
		geoset.setUvSets(new float[uvSets][points * 2]);
		model.getGeosets().add(geoset);
		final ByteBuffer file = model.saveMdx();
		file.rewind();
		final byte[] bytes = new byte[file.remaining()];
		file.get(bytes);
		return bytes;
	}

	private DataSource data() {
		return (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(), new Class<?>[] { DataSource.class },
				(proxy, method, arguments) -> {
					final byte[] file = (arguments == null) || !(arguments[0] instanceof String) ? null
							: ((String) arguments[0]).startsWith("Doodads\\") ? this.cliffModel : this.files.get(arguments[0]);
					switch (method.getName()) {
					case "has":
						return file != null;
					case "findFirst":
						for (final String path : (String[]) arguments[0]) {
							if (this.files.containsKey(path)) {
								return path;
							}
						}
						return null;
					case "getResourceAsStream":
						return file == null ? null : new ByteArrayInputStream(file);
					case "read":
						return file == null ? null : ByteBuffer.wrap(file);
					default:
						return method.getReturnType() == boolean.class ? (Object) false : null;
					}
				});
	}

	/** @return how many cliffs are drawn */
	private int load() throws Exception {
		final ByteBuffer file = ByteBuffer.allocate(1024).order(ByteOrder.LITTLE_ENDIAN);
		file.put("W3E!".getBytes(StandardCharsets.US_ASCII)).putInt(11).put((byte) 'L').putInt(0);
		file.putInt(2).put("LdrtLgrs".getBytes(StandardCharsets.US_ASCII));
		file.putInt(1).put("CLdi".getBytes(StandardCharsets.US_ASCII));
		file.putInt(CORNERS).putInt(CORNERS).putFloat(0).putFloat(0);
		for (int i = 0; i < (CORNERS * CORNERS); i++) {
			file.putShort((short) 8192).putShort((short) 8192).put((byte) (i % 2)).put((byte) 0)
					.put((byte) (i < (CORNERS * 4) ? 2 : 3));
		}
		final DataSource data = data();
		final WorldEditStrings strings = new WorldEditStrings(data);
		final DataTable world = new DataTable(strings);
		world.readTXT(new ByteArrayInputStream("[TileSets]\nL=Lordaeron,Blight\n".getBytes(StandardCharsets.US_ASCII)),
				true);
		final War3MapW3e corners = new War3MapW3e(new ByteArrayInputStream(file.array()));
		final Terrain terrain = new Terrain(corners,
				TerrainTables.read(data, strings), new War3MapWpm(32, 32, new short[32 * 32]), new War3MapW3i(null),
				this.map.webGL, data, strings, this.map, world);
		terrain.readCorners(corners);
		while (!terrain.loadNext()) {
			// the next step
		}
		terrain.endCliffLayout();
		return ((List<?>) TestObjects.get(terrain, "cliffs")).size();
	}

	@Test
	void picturesOfAnyShapeFillTheirLayers() throws Exception {
		assertEquals(8, load());
		final int filled = this.layersFilled;
		for (final int[] size : new int[][] { { 1, 1 }, { 2, 64 }, { 64, 2 }, { 64, 256 }, { 300, 256 }, { 130, 130 },
				{ 256, 256 } }) {
			for (final String path : PICTURES) {
				final byte[] whole = this.files.put(path, picture(size[0], size[1]));
				this.layersFilled = 0;
				assertEquals(8, load());
				assertTrue(this.layersFilled >= filled, path);
				this.files.put(path, whole);
			}
		}
	}

	@Test
	void aPictureThatIsMissingOrDamagedCostsItsOwnPlaceAlone() throws Exception {
		load();
		final int filled = this.layersFilled;
		for (final String path : PICTURES) {
			for (final byte[] damaged : new byte[][] { null, new byte[0], { 1, 2, 3 },
					Arrays.copyOf(picture(128, 128), 200) }) {
				final byte[] whole = damaged == null ? this.files.remove(path) : this.files.put(path, damaged);
				this.layersFilled = 0;
				assertEquals(8, load());
				// a ground without any file has always left its layers empty
				assertTrue((damaged == null) || (this.layersFilled >= filled), path);
				this.files.put(path, whole);
			}
		}
	}

	@Test
	void aCliffModelThatIsMissingOrDamagedIsNotDrawn() throws Exception {
		for (final byte[] damaged : new byte[][] { null, new byte[0], { 1, 2, 3 },
				Arrays.copyOf(cliffModel(3, 1), 60), cliffModel(3, 0), cliffModel(2, 1) }) {
			this.cliffModel = damaged;
			assertEquals(0, load());
		}
		this.cliffModel = cliffModel(3, 1);
		assertEquals(8, load());
	}
}
