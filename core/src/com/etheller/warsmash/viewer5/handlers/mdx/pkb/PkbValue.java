package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

/**
 * A value of an effect program: four lanes of 32 bits, the register bank that says how to read them, and how many of
 * them count. Writing a bank never converts the lanes.
 */
public final class PkbValue {
	public static final int BOOL = 0x02;
	public static final int BOOL3 = 0x04;
	public static final int INT = 0x08;
	public static final int INT2 = 0x09;
	public static final int INT3 = 0x1C;
	public static final int INT4 = 0x1D;
	public static final int FLOAT = 0x20;
	public static final int FLOAT2 = 0x21;
	public static final int FLOAT3 = 0x22;
	public static final int FLOAT4 = 0x23;
	public static final int QUATERNION = 0x25;
	public static final int LANES = 4;
	public static final int TRUE = 0xFFFFFFFF;

	private final int[] bits = new int[LANES];
	private int bank = FLOAT;
	private int laneCount = 1;
	private boolean unknown;

	/** How many lanes a register of the bank has. */
	public static int laneCount(final int bank) {
		switch (bank) {
		case INT2:
		case 0x1B:
		case FLOAT2:
		case 0x26:
			return 2;
		case BOOL3:
		case INT3:
		case FLOAT3:
			return 3;
		case INT4:
		case FLOAT4:
		case QUATERNION:
			return 4;
		default:
			return 1;
		}
	}

	/** Whether the bank is one of the integer banks; the quaternion bank is, although its lanes hold floats. */
	public static boolean isInteger(final int bank) {
		switch (bank) {
		case BOOL:
		case INT:
		case INT2:
		case 0x1A:
		case 0x1B:
		case INT3:
		case INT4:
		case QUATERNION:
		case 0x26:
			return true;
		default:
			return false;
		}
	}

	/** Whether the lanes of the bank are numbers of type int: an integer bank that does not hold a quaternion. */
	public static boolean holdsInts(final int bank) {
		return (bank != QUATERNION) && isInteger(bank);
	}

	public static int floatBank(final int laneCount) {
		return (FLOAT + laneCount) - 1;
	}

	public static int integerBank(final int laneCount) {
		return laneCount <= 2 ? (INT + laneCount) - 1 : (INT3 + laneCount) - 3;
	}

	/** The bank of an external's type name; what is no number, such as a sampler, reads as one float. */
	public static int bankOfType(final String typeName) {
		switch (typeName) {
		case "float4":
			return FLOAT4;
		case "float3":
			return FLOAT3;
		case "float2":
			return FLOAT2;
		case "int4":
			return INT4;
		case "int3":
			return INT3;
		case "int2":
			return INT2;
		case "int":
		case "uint":
			return INT;
		case "bool":
			return BOOL;
		default:
			return FLOAT;
		}
	}

	public static PkbValue ofFloats(final float... lanes) {
		final PkbValue value = new PkbValue().reset(floatBank(lanes.length));
		for (int i = 0; i < lanes.length; i++) {
			value.setFloat(i, lanes[i]);
		}
		return value;
	}

	public static PkbValue ofInts(final int... lanes) {
		final PkbValue value = new PkbValue().reset(integerBank(lanes.length));
		for (int i = 0; i < lanes.length; i++) {
			value.setBits(i, lanes[i]);
		}
		return value;
	}

	/** Makes this the known zero of a bank. */
	public PkbValue reset(final int bank) {
		this.bank = bank;
		this.laneCount = laneCount(bank);
		this.unknown = false;
		for (int i = 0; i < LANES; i++) {
			this.bits[i] = 0;
		}
		return this;
	}

	public PkbValue set(final PkbValue other) {
		this.bank = other.bank;
		this.laneCount = other.laneCount;
		this.unknown = other.unknown;
		System.arraycopy(other.bits, 0, this.bits, 0, LANES);
		return this;
	}

	void load(final int bank, final int[] source, final int offset, final boolean unknown) {
		this.bank = bank;
		this.laneCount = laneCount(bank);
		this.unknown = unknown;
		System.arraycopy(source, offset, this.bits, 0, LANES);
	}

	/** Writes the lanes that count; the others become zero. */
	void save(final int[] target, final int offset) {
		for (int i = 0; i < LANES; i++) {
			target[offset + i] = i < this.laneCount ? this.bits[i] : 0;
		}
	}

	public int getBank() {
		return this.bank;
	}

	public int getLaneCount() {
		return this.laneCount;
	}

	/** Whether the value came from a parent that could not be resolved, so that its lanes mean nothing. */
	public boolean isUnknown() {
		return this.unknown;
	}

	public void setUnknown(final boolean unknown) {
		this.unknown = unknown;
	}

	public int getBits(final int lane) {
		return this.bits[lane];
	}

	public float getFloat(final int lane) {
		return Float.intBitsToFloat(this.bits[lane]);
	}

	public void setBits(final int lane, final int value) {
		this.bits[lane] = value;
	}

	public void setFloat(final int lane, final float value) {
		this.bits[lane] = Float.floatToRawIntBits(value);
	}

	public boolean isNonZero(final int lane) {
		return isInteger(this.bank) ? this.bits[lane] != 0 : getFloat(lane) != 0;
	}

	@Override
	public String toString() {
		final StringBuilder text = new StringBuilder(this.unknown ? "unknown(" : "(");
		for (int i = 0; i < this.laneCount; i++) {
			text.append(i == 0 ? "" : ", ");
			if (holdsInts(this.bank)) {
				text.append(this.bits[i]);
			}
			else {
				text.append(getFloat(i));
			}
		}
		return text.append(')').toString();
	}
}
