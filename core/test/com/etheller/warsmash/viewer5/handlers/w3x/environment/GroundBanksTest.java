package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.GL30;
import com.etheller.warsmash.util.ImageUtils.RgbaImage;

/** What the texture arrays of the ground take of the memory while they are made and afterwards. */
class GroundBanksTest {
	private static final int TILE = 64;

	/** The arrays as the graphics card has them; what nothing was uploaded to is -1. */
	private final List<byte[]> arrays = new ArrayList<>();
	private int bound;
	private int largest;

	private final GL30 gl = (GL30) Proxy.newProxyInstance(GL30.class.getClassLoader(), new Class<?>[] { GL30.class },
			(proxy, method, args) -> {
				if (method.getName().equals("glGenTexture")) {
					this.arrays.add(null);
					return this.arrays.size();
				}
				if (method.getName().equals("glBindTexture")) {
					this.bound = (Integer) args[1] - 1;
				}
				if (method.getName().equals("glTexImage3D")) {
					assertNull(args[9]);
					final byte[] made = new byte[(Integer) args[3] * (Integer) args[4] * (Integer) args[5] * 4];
					Arrays.fill(made, (byte) -1);
					this.arrays.set(this.bound, made);
				}
				if (method.getName().equals("glTexSubImage3D")) {
					final ByteBuffer pixels = ((ByteBuffer) args[10]).duplicate();
					this.largest = Math.max(this.largest, pixels.remaining());
					pixels.get(this.arrays.get(this.bound), (Integer) args[4] * TILE * TILE * 4,
							(Integer) args[7] * TILE * TILE * 4);
				}
				return method.getReturnType() == int.class ? 0 : null;
			});

	private void add(final GroundBanks banks, final int color) {
		final int slot = banks.allocateSlot();
		final ByteBuffer pixels = ByteBuffer.allocateDirect(TILE * TILE * 16 * 4);
		while (pixels.hasRemaining()) {
			pixels.put((byte) color);
		}
		pixels.clear();
		banks.upload(this.gl, slot, new RgbaImage(TILE * 4, TILE * 4, pixels, false), TILE, false);
		final byte[] array = this.arrays.get(slot / GroundBanks.SLOTS_PER_BANK);
		final int image = TILE * TILE * 4 * 16;
		final int at = (slot % GroundBanks.SLOTS_PER_BANK) * image * 2;
		final byte[] expected = new byte[image];
		Arrays.fill(expected, (byte) color);
		assertArrayEquals(expected, Arrays.copyOfRange(array, at, at + image));
		assertArrayEquals(new byte[image], Arrays.copyOfRange(array, at + image, at + (2 * image)), "zeroed");
	}

	@Test
	void theLastArrayHasNoRoomForGroundsTheMapHasNot() {
		final GroundBanks banks = new GroundBanks();
		banks.expect(8);
		for (int i = 1; i <= 8; i++) {
			add(banks, i);
		}
		final int slotBytes = TILE * TILE * 4 * GroundBanks.LAYERS_PER_SLOT;
		assertEquals(2, this.arrays.size());
		assertEquals(6 * slotBytes, this.arrays.get(0).length);
		assertEquals(2 * slotBytes, this.arrays.get(1).length);
		assertTrue(this.largest <= (1 << 18), "at once: " + this.largest);
		// a script lays grounds the map does not start with
		for (int i = 9; i <= 15; i++) {
			add(banks, i);
		}
		assertEquals(6 * slotBytes, this.arrays.get(2).length);
		assertEquals(4, this.arrays.size());
		assertEquals(4, banks.bankCount());
	}

	@Test
	void aMapOfManyGroundsCanFillEverySlot() {
		final GL30 none = (GL30) Proxy.newProxyInstance(GL30.class.getClassLoader(), new Class<?>[] { GL30.class },
				(proxy, method, args) -> method.getReturnType() == int.class ? 1 : null);
		for (int start = 1; start <= GroundBanks.MAX_SLOTS; start++) {
			final GroundBanks banks = new GroundBanks();
			banks.expect(start);
			int count = 0;
			while (banks.allocateSlot() >= 0) {
				count++;
				if (count == start) {
					for (int bank = 0; bank < banks.bankCount(); bank++) {
						banks.bankTexture(none, bank);
					}
				}
			}
			assertTrue(count >= Math.max(start, GroundBanks.MAX_SLOTS - 5), start + ": " + count);
		}
	}
}
