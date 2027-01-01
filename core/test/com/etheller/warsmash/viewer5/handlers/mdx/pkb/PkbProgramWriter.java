package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

/** Writes compiled effect programs by hand, for the tests. */
final class PkbProgramWriter {
	static final int VOID = 0xFFFFFFFF;

	final List<PkbProgram.External> externals = new ArrayList<>();
	final List<PkbProgram.Call> calls = new ArrayList<>();
	private final ByteArrayOutputStream pool = new ByteArrayOutputStream();
	private final ByteArrayOutputStream code = new ByteArrayOutputStream();
	private int constantCount;

	/** A register that is no constant: scope 1. */
	static int register(final int bank, final int index) {
		return (bank << 24) | (1 << 16) | index;
	}

	int constant(final PkbValue value) {
		for (int i = 0; i < 8; i++) {
			u32(this.pool, i < 4 ? value.getBits(i) : 0);
		}
		return (value.getBank() << 24) | this.constantCount++;
	}

	int floats(final float... lanes) {
		return constant(PkbValue.ofFloats(lanes));
	}

	int ints(final int... lanes) {
		return constant(PkbValue.ofInts(lanes));
	}

	int external(final String name, final String typeName) {
		this.externals.add(new PkbProgram.External(name, typeName));
		return this.externals.size() - 1;
	}

	PkbProgramWriter u8(final int... values) {
		for (final int value : values) {
			this.code.write(value);
		}
		return this;
	}

	PkbProgramWriter u16(final int value) {
		return u8(value & 0xFF, value >> 8);
	}

	PkbProgramWriter u32(final int... values) {
		for (final int value : values) {
			u32(this.code, value);
		}
		return this;
	}

	PkbProgramWriter store(final int source, final String name) {
		return u8(0x44).u32(source).u16(external(name, "float4"));
	}

	PkbProgramWriter call(final String name, final int slot, final int target, final int... args) {
		this.calls.add(new PkbProgram.Call(name, slot));
		u8(0x53, 0).u16(0xFFFF).u16(this.calls.size() - 1).u8(args.length).u32(target);
		for (final int arg : args) {
			u8(0).u32(arg);
		}
		return this;
	}

	byte[] blob() {
		final ByteBuffer buffer = ByteBuffer.allocate(36 + this.pool.size() + this.code.size())
				.order(ByteOrder.LITTLE_ENDIAN);
		buffer.putInt(8, this.pool.size()).putInt(12, this.code.size()).position(36);
		return buffer.put(this.pool.toByteArray()).put(this.code.toByteArray()).array();
	}

	PkbProgram decode() {
		return PkbProgram.decode(blob(), this.externals, this.calls);
	}

	private static void u32(final ByteArrayOutputStream out, final int value) {
		for (int i = 0; i < 4; i++) {
			out.write(value >>> (8 * i));
		}
	}
}
