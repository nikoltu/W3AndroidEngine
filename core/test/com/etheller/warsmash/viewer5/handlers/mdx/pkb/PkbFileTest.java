package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

/** Reads hand-made baked particle effects. */
class PkbFileTest {
	private static final String CURVE = "CParticleNodeSamplerData_Curve";
	private static final String EFFECT = "CParticleEffect";
	private static final String CACHE = "CLayerCompileCache";
	private static final String BLOB = "CCompilerBlobCache";
	private static final int TIMES = 16;
	private static final int NULL = 0xFFFFFFFF;

	private static ByteBuffer little(final int size) {
		return ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
	}

	private static byte[] bytes(final Object... values) {
		final ByteBuffer out = little(1 << 17);
		for (final Object value : values) {
			if (value instanceof Integer) {
				out.putInt((Integer) value);
			}
			else if (value instanceof Float) {
				out.putFloat((Float) value);
			}
			else if (value instanceof Boolean) {
				out.put((byte) ((Boolean) value ? 1 : 0));
			}
			else {
				out.put((byte[]) value);
			}
		}
		return Arrays.copyOf(out.array(), out.position());
	}

	static byte[] field(final int id, final Object... values) {
		final byte[] value = bytes(values);
		return little(2 + value.length).putShort((short) id).put(value).array();
	}

	static final class Builder {
		private final List<String> strings = new ArrayList<>();
		private final List<String> types = new ArrayList<>();
		private final List<byte[]> bodies = new ArrayList<>();

		int string(final String value) {
			this.strings.add(value);
			return this.strings.size() - 1;
		}

		Builder object(final String className, final byte[]... fields) {
			if (!this.types.contains(className)) {
				this.types.add(className);
			}
			final byte[] all = bytes((Object[]) fields);
			this.bodies.add(little(7 + all.length).put((byte) 0).putInt(this.types.indexOf(className))
					.putShort((short) fields.length).put(all).array());
			return this;
		}

		ByteBuffer build() {
			final ByteBuffer out = little(1 << 21);
			out.putInt(0xCA000B11).put(new byte[] { 2, 5, 1, 0 }).putInt(7);
			out.putInt(this.bodies.size()).putInt(this.types.size()).putInt(0).putInt(0);
			for (final String type : this.types) {
				out.putInt(string(type)).putInt(0);
			}
			for (final byte[] body : this.bodies) {
				out.putInt(body.length).put(body);
			}
			out.putInt(0x14, out.position());
			out.putInt(this.strings.size());
			for (final String string : this.strings) {
				if (string.length() > 127) {
					out.put((byte) (0x80 | (string.length() >> 8)));
				}
				out.put((byte) string.length()).put(string.getBytes(StandardCharsets.ISO_8859_1));
			}
			out.flip();
			return out;
		}
	}

	private static Builder curve() {
		return new Builder().object(CURVE, field(TIMES, 2, 0f, 1f));
	}

	private static int firstBody(final int typeCount) {
		return 0x1C + (typeCount * 8) + 4;
	}

	@Test
	void theTimesOfACurveAreRead() {
		final PkbFile file = PkbFile.read(curve().build());

		assertEquals(1, file.objects(CURVE).size());
		final PkbObject curve = file.byId(1);
		assertSame(curve, file.objects(CURVE).get(0));
		assertEquals(CURVE, curve.className());
		assertEquals(1, curve.id());
		assertArrayEquals(new float[] { 0, 1 }, curve.getFloats("Times", null));
		assertNull(file.byId(0));
		assertNull(file.byId(2));
		assertNull(file.byId(NULL));
		assertTrue(file.objects(EFFECT).isEmpty());
	}

	@Test
	void everyTypeOfFieldIsRead() {
		final Builder builder = new Builder();
		final int name = builder.string("Gr\u00f6\u00dfe");
		builder.object(EFFECT, field(0, 2), field(1, NULL), field(2, 3, 2, 99, 1), field(4, -3),
				field(5, 1f, 2f, 3f), field(7, name), field(8, NULL));
		builder.object(CACHE, field(0, 2, 1, 2, 3, 4, 5, 6, 7, 8), field(14, true), field(22, 0.5f));
		builder.object("CLayerCompileCacheAttrib", field(1, 2, new byte[16]), field(2, 9));
		builder.object(BLOB, field(2, 2, 0x04030201, 0x08070605));
		final PkbFile file = PkbFile.read(builder.build());

		final PkbObject effect = file.byId(1);
		final PkbObject cache = file.byId(2);
		assertSame(cache, effect.getLink("LayerGraph"));
		assertNull(effect.getLink("LayerGraphCompileCache"));
		assertNull(effect.getLink("AttributeFlatList"));
		assertEquals(Arrays.asList(cache, null, effect), effect.getLinks("Templates"));
		assertEquals(-3, effect.getInt("BoundsMode", 0));
		assertArrayEquals(new float[] { 1, 2, 3 }, effect.getFloats("StaticBoundsMin", null));
		assertEquals("Gr\u00f6\u00dfe", effect.getString("BoundScaleAttributeX", null));
		assertEquals("none", effect.getString("BoundScaleAttributeY", "none"));

		assertArrayEquals(new int[] { 1, 2, 3, 4, 5, 6, 7, 8 }, cache.getInts("ConstantData", null));
		assertTrue(cache.getBool("HasEvolutionSideEffects", false));
		assertEquals(0.5f, cache.getFloat("LODDistanceMin", 0));
		assertEquals(9, file.byId(3).getInt("AttrType", 0), "after a localized string");

		final ByteBuffer blob = file.byId(4).getBlob("Blob");
		assertEquals(8, blob.remaining());
		assertEquals(1, blob.get(0));
		assertEquals(0x08070605, blob.getInt(4));
	}

	@Test
	void aFieldThatIsLeftOutHasTheDefault() {
		final PkbFile file = PkbFile.read(new Builder().object(CACHE).object(EFFECT).object(BLOB).build());
		final PkbObject cache = file.byId(1);
		final int[] ints = { 5 };

		assertFalse(cache.has("RandomSeedModifier"));
		assertEquals(4, cache.getInt("RandomSeedModifier", 4));
		assertEquals(2.5f, cache.getFloat("LODDistanceMax", 2.5f));
		assertTrue(cache.getBool("DeterminismEnabled", true));
		assertSame(ints, cache.getInts("RangeData", ints));
		assertTrue(cache.getLinks("Fields").isEmpty());
		assertEquals("x", file.byId(2).getString("BoundScaleAttributeX", "x"));
		assertNull(file.byId(3).getBlob("Blob"));
		assertThrows(IllegalArgumentException.class, () -> cache.getInt("NoSuchField", 0));
		assertThrows(IllegalArgumentException.class, () -> cache.getInt("LODDistanceMax", 0));
	}

	@Test
	void longStringsAreReadWhole() {
		for (final int length : new int[] { 127, 128, 300, 32767 }) {
			final Builder builder = new Builder();
			final String text = "abcdefghij".repeat(length / 10 + 1).substring(0, length);
			final int index = builder.string(text);
			builder.object(BLOB, field(0, index));
			assertEquals(text, PkbFile.read(builder.build()).byId(1).getString("ClassName", null));
		}
	}

	@Test
	void anObjectOfAnUnknownClassIsSkipped() {
		final PkbFile file = PkbFile.read(curve().object("CSomethingElse", field(500, 1, 2, 3))
				.object(CURVE, field(TIMES, 1, 4f)).build());

		assertEquals(2, file.objects(CURVE).size());
		assertNull(file.byId(2));
		assertTrue(file.objects("CSomethingElse").isEmpty());
		assertArrayEquals(new float[] { 4 }, file.byId(3).getFloats("Times", null));
	}

	@Test
	void aBodyThatDoesNotFitMakesTheFileUnreadable() {
		final int sizeAt = firstBody(1) - 4;
		for (final int size : new int[] { 0, 6, 7, 20, 22, 1000, 0x7FFFFFFF, 0x80000000, NULL }) {
			final ByteBuffer data = curve().build();
			assertEquals(21, data.getInt(sizeAt));
			data.putInt(sizeAt, size);
			assertNull(PkbFile.read(data), "size " + size);
		}
	}

	@Test
	void damagedHeadersMakeTheFileUnreadable() {
		for (final int offset : new int[] { 0x00, 0x04, 0x0C, 0x10, 0x14, 0x1C }) {
			for (final int value : new int[] { 0, 0x7FFFFFFF, 0x80000000, 0xFFFFFFF0 }) {
				final ByteBuffer data = curve().build();
				if (data.getInt(offset) != value) {
					data.putInt(offset, value);
					assertNull(PkbFile.read(data), "at " + offset + " " + value);
				}
			}
		}
	}

	@Test
	void aTypeOrFieldTheFileDoesNotHaveMakesItUnreadable() {
		final ByteBuffer data = curve().build();
		data.putInt(firstBody(1) + 1, 1);
		assertNull(PkbFile.read(data));
		assertNotNull(PkbFile.read(new Builder().object(CURVE, field(18, 0)).build()));
		assertNull(PkbFile.read(new Builder().object(CURVE, field(19, 0)).build()));
	}

	@Test
	void aTruncatedFileIsUnreadableAtEveryLength() {
		final ByteBuffer data = curve().build();
		final int whole = data.limit();
		for (int length = 0; length < whole; length++) {
			data.limit(length);
			assertNull(PkbFile.read(data), "length " + length);
		}
	}

	@Test
	void hugeCountsAreRefusedBeforeAnythingIsAllocated() {
		for (final int count : new int[] { 3, 0x40000000, 0x7FFFFFFF, 0x80000000, NULL }) {
			assertNull(PkbFile.read(new Builder().object(CURVE, field(TIMES, count, 0f, 1f)).build()));
			assertNull(PkbFile.read(new Builder().object(CURVE, field(0, count)).build()), "localized");
			final ByteBuffer data = curve().build();
			data.putInt(data.getInt(0x14), count);
			assertNull(PkbFile.read(data), "strings");
		}
	}

	@Test
	void randomDamageNeverThrows() {
		final Random random = new Random(1);
		final byte[] whole = new byte[curve().object(EFFECT, field(2, 1, 1)).build().limit()];
		curve().object(EFFECT, field(2, 1, 1)).build().get(whole);
		for (int i = 0; i < 20000; i++) {
			final byte[] damaged = whole.clone();
			for (int j = random.nextInt(3); j >= 0; j--) {
				damaged[random.nextInt(damaged.length)] = (byte) random.nextInt();
			}
			final PkbFile file = PkbFile.read(ByteBuffer.wrap(damaged));
			if (file != null) {
				for (final PkbObject effect : file.objects(EFFECT)) {
					effect.getLinks("Templates");
				}
				for (final PkbObject curve : file.objects(CURVE)) {
					curve.getFloats("Times", null);
				}
			}
		}
	}

	@Test
	void theBufferIsReadFromItsPositionAndLeftAsItWas() {
		final ByteBuffer data = curve().build();
		final ByteBuffer shifted = ByteBuffer.allocateDirect(data.limit() + 5);
		shifted.position(5);
		shifted.put(data);
		shifted.position(5);

		final PkbFile file = PkbFile.read(shifted);

		assertArrayEquals(new float[] { 0, 1 }, file.byId(1).getFloats("Times", null));
		assertEquals(5, shifted.position());
		assertEquals(ByteOrder.BIG_ENDIAN, shifted.order());
	}

	@Test
	void aFileOfTheLargestSizeIsReadQuickly() {
		final Builder builder = new Builder();
		for (int i = 0; i < 15000; i++) {
			builder.object(CURVE, field(TIMES, 20, new byte[80]));
		}
		final ByteBuffer data = builder.build();
		assertTrue(data.limit() > 1_400_000);
		long best = Long.MAX_VALUE;
		for (int i = 0; i < 20; i++) {
			final long start = System.nanoTime();
			assertEquals(15000, PkbFile.read(data).objects(CURVE).size());
			best = Math.min(best, System.nanoTime() - start);
			if (i == 0) {
				System.out.println("first read " + (best / 1000) + " us");
			}
		}
		System.out.println("best read of " + data.limit() + " bytes: " + (best / 1000) + " us");
		assertTrue(best < 200_000_000L, "read in " + best + " ns");
	}
}
