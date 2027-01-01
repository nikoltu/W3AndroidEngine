package com.etheller.warsmash.viewer5.handlers.w3x;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.StreamBytes;
import com.etheller.warsmash.viewer5.gl.TextureUnits;
import com.etheller.warsmash.viewer5.handlers.blp.DdsDecoder;

/**
 * The environment map the HD materials reflect and are lit by. The graphics packages ship it as cube maps of a
 * tileset's day and night, chosen by the tables of the world editor data; the cube is laid out once as the
 * latitude / longitude picture the material shader samples, and the night map fades in over the day map as the
 * night comes.
 */
public final class HdEnvironmentMaps {
	/** The texture unit the HD material shader reads the map from. */
	public static final int UNIT = 5;
	private static final int WIDTH = 512;
	private static final int HEIGHT = 256;
	/** The picture's smallest level, a single texel. */
	public static final int LAST_LEVEL = 31 - Integer.numberOfLeadingZeros(WIDTH);
	/** The probe's second level: its sharpest one is more detail than the picture keeps. */
	private static final int FACE_LEVEL = 1;
	private static final int BLEND_STEPS = 16;
	private static final int DX10_DATA_OFFSET = 148;
	private static final int FACES = 6;
	/** The side of the faces the light of the surroundings is read from; it changes slowly with the direction. */
	private static final int LIGHT_FACE_SIZE = 16;
	/** How many numbers a colour of the surroundings' light has, see {@link #basis}. */
	public static final int LIGHT_TERMS = 9;

	private final byte[] day;
	private final byte[] night;
	private final float[] dayLight;
	private final float[] nightLight;
	private final float[] light = new float[LIGHT_TERMS * 3];
	private int lightStep = -1;
	private final float[] sun = new float[3];
	private final float[] frame = new float[9];
	private final float[] uprightFrame = uprightFrameOf(0, 0, new float[9]);
	private int stamp;
	private Texture texture;
	private Pixmap pixmap;
	private int shownStep = -1;

	private HdEnvironmentMaps(final Probe day, final Probe night) {
		this.day = day.picture;
		this.night = night.picture;
		this.dayLight = day.light;
		this.nightLight = night.light;
	}

	/** A file's reflections as the picture the shader samples, and the light its surroundings give a surface. */
	private static final class Probe {
		private final byte[] picture;
		private final float[] light;

		private Probe(final byte[] picture, final float[] light) {
			this.picture = picture;
			this.light = light;
		}
	}

	/**
	 * The maps of the world of a tileset, or of the portraits (the editor data's portrait table); null when the data
	 * has no map to name or the files are not there.
	 */
	public static HdEnvironmentMaps forWorld(final DataSource data, final DataTable editorData, final char tileset) {
		return load(data, editorData, "DayEnvironmentMap", "NightEnvironmentMap", tileset);
	}

	public static HdEnvironmentMaps forPortraits(final DataSource data, final DataTable editorData) {
		return load(data, editorData, "PortraitEnvironmentMap", "PortraitEnvironmentMap", '\0');
	}

	private static HdEnvironmentMaps load(final DataSource data, final DataTable editorData, final String dayTable,
			final String nightTable, final char tileset) {
		if ((data == null) || (editorData == null)) {
			return null;
		}
		final Probe day = readProbe(data, entry(editorData, dayTable, tileset));
		if (day == null) {
			return null;
		}
		final Probe night = dayTable.equals(nightTable) ? day : readProbe(data, entry(editorData, nightTable, tileset));
		return new HdEnvironmentMaps(day, night == null ? day : night);
	}

	private static String entry(final DataTable editorData, final String table, final char tileset) {
		final Element element = editorData.get(table);
		if (element == null) {
			return null;
		}
		String path = tileset == '\0' ? null : element.getField(String.valueOf(tileset));
		if ((path == null) || path.isEmpty()) {
			path = element.getField("Default");
		}
		return path;
	}

	private static Probe readProbe(final DataSource data, final String configured) {
		if ((configured == null) || configured.isEmpty()) {
			return null;
		}
		String path = configured.replace('/', '\\');
		final int dot = path.lastIndexOf('.');
		if (dot > path.lastIndexOf('\\')) {
			path = path.substring(0, dot);
		}
		path += ".dds";
		try {
			if (!data.has(path)) {
				return null;
			}
			final byte[] file;
			try (InputStream stream = data.getResourceAsStream(path)) {
				file = StreamBytes.readAll(stream);
			}
			return probeOf(file);
		}
		catch (final IOException | RuntimeException e) {
			return null;
		}
	}

	/** A file holds two cubes, the light a surface gets by its direction and after it the reflections. */
	private static Probe probeOf(final byte[] file) throws IOException {
		final ByteBuffer header = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN);
		final int size = header.getInt(16);
		final int levels = Math.max(1, header.getInt(28));
		int lightLevel = 0;
		while (((size >> lightLevel) > LIGHT_FACE_SIZE) && (lightLevel < (levels - 1))) {
			lightLevel++;
		}
		final boolean both = file.length >= (DX10_DATA_OFFSET + (2 * FACES * faceBytes(size, levels)));
		return new Probe(equirectOfCube(cubeFaces(file, both ? FACES : 0, FACE_LEVEL), size >> FACE_LEVEL),
				lightOfCube(cubeFaces(file, 0, lightLevel), size >> lightLevel));
	}

	private static long faceBytes(final int size, final int levels) {
		long bytes = 0;
		for (int level = 0; level < levels; level++) {
			final int levelSize = Math.max(1, size >> level);
			bytes += (long) Math.max(1, (levelSize + 3) / 4) * Math.max(1, (levelSize + 3) / 4) * 8;
		}
		return bytes;
	}

	/** Six faces of a block compressed file, each followed by its own smaller levels, at one of these levels. */
	private static byte[][] cubeFaces(final byte[] file, final int firstFace, final int wantedLevel) throws IOException {
		final ByteBuffer header = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN);
		final int size = header.getInt(16);
		final int levels = Math.max(1, header.getInt(28));
		final boolean cube = (header.getInt(112) & 0xFE00) == 0xFE00;
		if (!cube || (size < 4) || (header.getInt(84) != 0x30315844) || (levels <= wantedLevel)) {
			throw new IOException("Not a cube map this reader knows");
		}
		final int faceSize = size >> wantedLevel;
		final long faceBytes = faceBytes(size, levels);
		final long levelOffset = faceBytes(size, wantedLevel);
		final long faceLevelBytes = (long) Math.max(1, (faceSize + 3) / 4) * Math.max(1, (faceSize + 3) / 4) * 8;
		final byte[][] faces = new byte[FACES][];
		for (int face = 0; face < FACES; face++) {
			final ByteBuffer dds = ByteBuffer.allocate((int) (128 + faceLevelBytes)).order(ByteOrder.LITTLE_ENDIAN);
			dds.putInt(0, 0x20534444);
			dds.putInt(4, 124);
			dds.putInt(8, 0x1007);
			dds.putInt(12, faceSize);
			dds.putInt(16, faceSize);
			dds.putInt(76, 32);
			dds.putInt(80, 4);
			dds.putInt(84, 0x31545844);
			final long start = DX10_DATA_OFFSET + ((firstFace + face) * faceBytes) + levelOffset;
			System.arraycopy(file, (int) start, dds.array(), 128, (int) faceLevelBytes);
			final ByteBuffer rgba = DdsDecoder.decode(dds).getRgba();
			faces[face] = new byte[faceSize * faceSize * 4];
			rgba.duplicate().get(faces[face]);
		}
		return faces;
	}

	/** What the light of the surroundings is made of, by the direction of a surface in the space of the cube. */
	static void basis(final double x, final double y, final double z, final double[] out) {
		out[0] = 1;
		out[1] = x;
		out[2] = y;
		out[3] = z;
		out[4] = x * y;
		out[5] = y * z;
		out[6] = x * z;
		out[7] = (3 * z * z) - 1;
		out[8] = (x * x) - (y * y);
	}

	/** The nearest sums of {@link #basis} to a cube of screen colours, in linear light: red, green, blue of each term. */
	static float[] lightOfCube(final byte[][] faces, final int size) {
		final double[][] sums = new double[LIGHT_TERMS][LIGHT_TERMS + 3];
		final double[] terms = new double[LIGHT_TERMS];
		for (int face = 0; face < FACES; face++) {
			for (int row = 0; row < size; row++) {
				for (int column = 0; column < size; column++) {
					final double u = (((column + 0.5) / size) * 2) - 1;
					final double v = (((row + 0.5) / size) * 2) - 1;
					final double x = face == 0 ? 1 : (face == 1 ? -1 : (face == 5 ? -u : u));
					final double y = face == 2 ? 1 : (face == 3 ? -1 : -v);
					final double z = face == 0 ? -u : (face == 1 ? u : (face == 2 ? v : (face == 3 ? -v : (face == 4 ? 1 : -1))));
					final double length = Math.sqrt((x * x) + (y * y) + (z * z));
					basis(x / length, y / length, z / length, terms);
					final double weight = 1 / (length * length * length);
					for (int i = 0; i < LIGHT_TERMS; i++) {
						for (int j = 0; j < LIGHT_TERMS; j++) {
							sums[i][j] += weight * terms[i] * terms[j];
						}
						for (int channel = 0; channel < 3; channel++) {
							final double screen = value(faces[face], size, column, row, channel) / 255.0;
							sums[i][LIGHT_TERMS + channel] += weight * terms[i] * Math.pow(screen, 2.2);
						}
					}
				}
			}
		}
		// The terms are orthogonal but for the rounding of the grid, so the elimination needs no pivots.
		for (int i = 0; i < LIGHT_TERMS; i++) {
			for (int j = 0; j < LIGHT_TERMS; j++) {
				if (j != i) {
					final double share = sums[j][i] / sums[i][i];
					for (int k = i; k < (LIGHT_TERMS + 3); k++) {
						sums[j][k] -= share * sums[i][k];
					}
				}
			}
		}
		final float[] light = new float[LIGHT_TERMS * 3];
		for (int i = 0; i < light.length; i++) {
			light[i] = (float) (sums[i / 3][LIGHT_TERMS + (i % 3)] / sums[i / 3][i / 3]);
		}
		return light;
	}

	/** A cube as the latitude / longitude picture the shader samples. */
	private static byte[] equirectOfCube(final byte[][] faces, final int faceSize) {
		final byte[] picture = new byte[WIDTH * HEIGHT * 4];
		for (int y = 0; y < HEIGHT; y++) {
			final double elevation = Math.PI * (0.5 - ((y + 0.5) / HEIGHT));
			final double up = Math.sin(elevation);
			final double flat = Math.cos(elevation);
			for (int x = 0; x < WIDTH; x++) {
				final double around = (2 * Math.PI * ((x + 0.5) / WIDTH)) - Math.PI;
				// The world's z axis is up, and the cube's y; the cube's z points along the world's -y, which keeps the
				// cube a turned copy of the world rather than a mirrored one.
				final double wx = Math.sin(around) * flat;
				final double wy = Math.cos(around) * flat;
				sampleCube(faces, faceSize, wx, up, -wy, picture, ((y * WIDTH) + x) * 4);
			}
		}
		return picture;
	}

	private static void sampleCube(final byte[][] faces, final int size, final double x, final double y,
			final double z, final byte[] out, final int at) {
		final double ax = Math.abs(x);
		final double ay = Math.abs(y);
		final double az = Math.abs(z);
		final int face;
		final double u;
		final double v;
		if ((ax >= ay) && (ax >= az)) {
			face = x > 0 ? 0 : 1;
			u = x > 0 ? -z / ax : z / ax;
			v = -y / ax;
		}
		else if (ay >= az) {
			face = y > 0 ? 2 : 3;
			u = x / ay;
			v = y > 0 ? z / ay : -z / ay;
		}
		else {
			face = z > 0 ? 4 : 5;
			u = z > 0 ? x / az : -x / az;
			v = -y / az;
		}
		final double fx = Math.max(0, Math.min(size - 1.001, ((u + 1) * 0.5 * size) - 0.5));
		final double fy = Math.max(0, Math.min(size - 1.001, ((v + 1) * 0.5 * size) - 0.5));
		final int x0 = (int) fx;
		final int y0 = (int) fy;
		final double tx = fx - x0;
		final double ty = fy - y0;
		final byte[] pixels = faces[face];
		for (int channel = 0; channel < 3; channel++) {
			final double top = (value(pixels, size, x0, y0, channel) * (1 - tx))
					+ (value(pixels, size, x0 + 1, y0, channel) * tx);
			final double bottom = (value(pixels, size, x0, y0 + 1, channel) * (1 - tx))
					+ (value(pixels, size, x0 + 1, y0 + 1, channel) * tx);
			out[at + channel] = (byte) Math.round((top * (1 - ty)) + (bottom * ty));
		}
		out[at + 3] = (byte) 255;
	}

	private static int value(final byte[] pixels, final int size, final int x, final int y, final int channel) {
		return pixels[(((y * size) + x) * 4) + channel] & 0xFF;
	}

	/**
	 * Takes the night level and the direction towards the sun of the next draws. The files hold the surroundings as seen
	 * with the sun behind the eye: their front, where the light is, is turned to the sun.
	 */
	public void setSky(final float night, final float sunX, final float sunY, final float sunZ) {
		final int step = Math.round(Math.max(0f, Math.min(1f, night)) * BLEND_STEPS);
		final boolean turned = (sunX != this.sun[0]) || (sunY != this.sun[1]) || (sunZ != this.sun[2]);
		if ((step == this.lightStep) && !turned) {
			return;
		}
		if (step != this.lightStep) {
			final float mix = step / (float) BLEND_STEPS;
			for (int i = 0; i < this.light.length; i++) {
				this.light[i] = this.dayLight[i] + ((this.nightLight[i] - this.dayLight[i]) * mix);
			}
			this.lightStep = step;
		}
		if (turned) {
			this.sun[0] = sunX;
			this.sun[1] = sunY;
			this.sun[2] = sunZ;
			frameOf(sunX, sunY, sunZ, this.frame);
			uprightFrameOf(sunX, sunY, this.uprightFrame);
		}
		this.stamp++;
	}

	/** The rotation from the world to the cube, by columns: its z towards the sun, its y as far up as that leaves. */
	static void frameOf(final float sunX, final float sunY, final float sunZ, final float[] out) {
		final float length = (float) Math.sqrt((sunX * sunX) + (sunY * sunY) + (sunZ * sunZ));
		final float zx = length > 0 ? sunX / length : 0;
		final float zy = length > 0 ? sunY / length : 0;
		final float zz = length > 0 ? sunZ / length : 1;
		final float flat = (float) Math.sqrt((zx * zx) + (zy * zy));
		// With the sun straight above, the cube's y points north.
		final float xx = flat > 0.0001f ? -zy / flat : 1;
		final float xy = flat > 0.0001f ? zx / flat : 0;
		out[0] = xx;
		out[1] = -zz * xy;
		out[2] = zx;
		out[3] = xy;
		out[4] = zz * xx;
		out[5] = zy;
		out[6] = 0;
		out[7] = (zx * xy) - (zy * xx);
		out[8] = zz;
	}

	/** The same with the cube's y straight up: only its compass direction follows the sun, north without one. */
	static float[] uprightFrameOf(final float sunX, final float sunY, final float[] out) {
		final boolean above = ((sunX * sunX) + (sunY * sunY)) < 0.00000001f;
		frameOf(above ? 0 : sunX, above ? -1 : sunY, 0, out);
		return out;
	}

	/** Changes with the sky; 0 before the first. */
	public int getStamp() {
		return this.stamp;
	}

	/** Red, green and blue of each term of the light a surface gets. */
	public float[] getLight() {
		return this.light;
	}

	public float[] getFrame() {
		return this.frame;
	}

	/** For what mirrors the sky above and never the ground: the other frame tips the ground of the files over the horizon. */
	public float[] getUprightFrame() {
		return this.uprightFrame;
	}

	/** The picture for the given night level (0 by day, 1 at night); the texture is made here, on the render thread. */
	public Texture texture(final float night) {
		final int step = Math.round(Math.max(0f, Math.min(1f, night)) * BLEND_STEPS);
		if ((this.texture == null) || (step != this.shownStep)) {
			TextureUnits.onUnit(Gdx.gl, UNIT, () -> show(step));
		}
		return this.texture;
	}

	private void show(final int step) {
		if (this.texture == null) {
			this.pixmap = new Pixmap(WIDTH, HEIGHT, Pixmap.Format.RGBA8888);
			this.texture = new Texture(this.pixmap, true);
			this.texture.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);
			this.texture.setWrap(Texture.TextureWrap.Repeat, Texture.TextureWrap.ClampToEdge);
		}
		if (step != this.shownStep) {
			final float mix = step / (float) BLEND_STEPS;
			final ByteBuffer pixels = this.pixmap.getPixels();
			pixels.clear();
			final byte[] row = new byte[WIDTH * 4];
			for (int y = 0; y < HEIGHT; y++) {
				final int from = y * WIDTH * 4;
				for (int i = 0; i < row.length; i++) {
					final int a = this.day[from + i] & 0xFF;
					final int b = this.night[from + i] & 0xFF;
					row[i] = (byte) Math.round((a * (1 - mix)) + (b * mix));
				}
				pixels.put(row);
			}
			pixels.flip();
			this.texture.draw(this.pixmap, 0, 0);
			this.texture.bind();
			Gdx.gl.glGenerateMipmap(GL20.GL_TEXTURE_2D);
			this.shownStep = step;
		}
	}

	public void dispose() {
		if (this.texture != null) {
			this.texture.dispose();
			this.pixmap.dispose();
			this.texture = null;
		}
	}
}
