package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import static com.etheller.warsmash.viewer5.handlers.mdx.pkb.PkbProgramWriter.VOID;
import static com.etheller.warsmash.viewer5.handlers.mdx.pkb.PkbProgramWriter.register;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** Decoding and running the small programs of effect files. */
class PkbMachineTest {
	private static final float NAN = Float.NaN;
	private static final float INFINITY = Float.POSITIVE_INFINITY;

	private final PkbMachine machine = new PkbMachine();
	private final Map<String, PkbValue> state = new HashMap<>();
	private final PkbProgramWriter writer = new PkbProgramWriter();
	private int seenSlot;
	private final PkbCalls calls = new PkbCalls() {
		@Override
		public void begin(final PkbProgram program, final float dt, final float age) {
		}

		@Override
		public boolean call(final String name, final int slot, final PkbValue[] args, final int argCount,
				final PkbValue result) {
			PkbMachineTest.this.seenSlot = slot;
			if (name.equals("unknown")) {
				result.setUnknown(true);
			}
			else if (name.equals("last")) {
				result.setBits(0, args[argCount - 1].getBits(0));
			}
			else {
				return false;
			}
			return true;
		}
	};

	private boolean run(final PkbProgramWriter writer) {
		final PkbProgram program = writer.decode();
		assertNotNull(program);
		return this.machine.run(program, this.calls, 0.5f, 3, 0.25f, this.state);
	}

	/** Runs one instruction that writes the register and gives what it wrote. */
	private PkbValue result(final PkbProgramWriter writer, final int register) {
		writer.store(register, "result");
		assertTrue(run(writer));
		return this.machine.getStoredValue(this.machine.getStoredCount() - 1);
	}

	private static void assertFloats(final PkbValue value, final float... lanes) {
		assertEquals(lanes.length, value.getLaneCount());
		for (int i = 0; i < lanes.length; i++) {
			assertEquals(lanes[i], value.getFloat(i), 1e-5f, "lane " + i + " of " + value);
		}
	}

	private static void assertInts(final PkbValue value, final int... lanes) {
		assertEquals(lanes.length, value.getLaneCount());
		for (int i = 0; i < lanes.length; i++) {
			assertEquals(lanes[i], value.getBits(i), "lane " + i + " of " + value);
		}
	}

	private PkbValue math(final int function, final int bank, final PkbValue x, final PkbValue y) {
		final PkbProgramWriter program = new PkbProgramWriter();
		final int target = register(bank, 0);
		program.u8(0x4E, function).u32(target, program.constant(x), program.constant(y));
		return result(program, target);
	}

	private PkbValue one(final int function, final int bank, final PkbValue x) {
		final PkbProgramWriter program = new PkbProgramWriter();
		final int target = register(bank, 0);
		program.u8(0x4F, function).u32(target, program.constant(x));
		return result(program, target);
	}

	private PkbValue two(final int function, final int bank, final PkbValue x, final PkbValue y) {
		final PkbProgramWriter program = new PkbProgramWriter();
		final int target = register(bank, 0);
		program.u8(0x50, function).u32(target, program.constant(x), program.constant(y));
		return result(program, target);
	}

	private PkbValue three(final int function, final int bank, final float... xyz) {
		final PkbProgramWriter program = new PkbProgramWriter();
		final int target = register(bank, 0);
		program.u8(0x51, function).u32(target, program.floats(xyz[0]), program.floats(xyz[1]), program.floats(xyz[2]));
		return result(program, target);
	}

	private static PkbValue f(final float... lanes) {
		return PkbValue.ofFloats(lanes);
	}

	private static PkbValue n(final int... lanes) {
		return PkbValue.ofInts(lanes);
	}

	@Test
	void theProductOfTwoConstantsIsStored() {
		final int target = register(PkbValue.FLOAT, 7);
		this.writer.u8(0x73).u32(target, this.writer.floats(2), this.writer.floats(3)).store(target, "self.invLife");
		assertTrue(run(this.writer));
		assertEquals(1, this.machine.getStoredCount());
		assertEquals("self.invLife", this.machine.getStoredName(0));
		assertFloats(this.machine.getStoredValue(0), 6);
		assertFloats(this.state.get("self.invLife"), 6);
	}

	@Test
	void damagedProgramsAreRefused() {
		this.writer.u8(0x73).u32(register(PkbValue.FLOAT, 0), this.writer.floats(2), this.writer.floats(3));
		final byte[] blob = this.writer.blob();
		assertNull(PkbProgram.decode(new byte[35], Collections.emptyList(), Collections.emptyList()));
		assertNull(PkbProgram.decode(Arrays.copyOf(blob, blob.length - 1), Collections.emptyList(),
				Collections.emptyList()));
		blob[12]--;
		assertNull(PkbProgram.decode(blob, Collections.emptyList(), Collections.emptyList()), "operands past the end");
		blob[12]++;
		blob[11] = (byte) 0xFF;
		assertNull(PkbProgram.decode(blob, Collections.emptyList(), Collections.emptyList()), "a pool past the end");
		assertNotNull(PkbProgram.decode(new byte[36], Collections.emptyList(), Collections.emptyList()));
	}

	@Test
	void everyInstructionCutShortIsRefused() {
		for (int op = 0; op < 256; op++) {
			final byte[] blob = new PkbProgramWriter().u8(op).blob();
			final boolean complete = PkbProgram.decode(blob, Collections.emptyList(), Collections.emptyList()) != null;
			assertEquals((op == 0x42) || (op == 0x7D), complete, "opcode " + op);
		}
		assertNull(new PkbProgramWriter().u8(0x42, 0x45, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0).decode());
	}

	@Test
	void instructionsWithoutEffectAndTheirOperandsArePassedOver() {
		final int target = register(PkbValue.FLOAT, 0);
		this.writer.u8(0x42, 0x7D, 0x7C, 0x99).u8(0x76).u32(target, this.writer.floats(4), VOID, VOID);
		assertFloats(result(this.writer, target), 4);
	}

	@Test
	void writingAConstantOrAMissingExternalEndsTheRun() {
		final int constant = this.writer.floats(2);
		this.writer.store(constant, "before").u8(0x4A).u32(constant, constant);
		assertFalse(run(this.writer));
		assertEquals(1, this.machine.getStoredCount());
		assertTrue(this.state.isEmpty());
		assertFalse(run(new PkbProgramWriter().u8(0x6B).u16(0)));
		assertFalse(run(new PkbProgramWriter().u8(0x69).u32(register(PkbValue.FLOAT, 0)).u16(4)));
	}

	@Test
	void anUnknownCallKeepsWhatWasStoredBefore() {
		this.writer.store(this.writer.floats(2), "before").call("nothing", 0, VOID).store(VOID, "after");
		assertFalse(run(this.writer));
		assertEquals(1, this.machine.getStoredCount());
		assertEquals("before", this.machine.getStoredName(0));
		assertFloats(this.machine.getStoredValue(0), 2);
		assertFalse(run(new PkbProgramWriter().u8(0x53, 0).u16(0).u16(0).u8(0).u32(VOID)), "a call of no list entry");
	}

	@Test
	void aCallGetsItsArgumentsAndSlot() {
		final int target = register(PkbValue.FLOAT, 0);
		this.writer.call("last", 5, target, this.writer.floats(1), this.writer.floats(8));
		assertFloats(result(this.writer, target), 8);
		assertEquals(5, this.seenSlot);
		assertTrue(run(new PkbProgramWriter().call("last", PkbProgram.Call.NO_SLOT, VOID, VOID)));
		assertEquals(0xFFFF, this.seenSlot);
	}

	@Test
	void registersOfDifferentScopesAreDifferentAndStartAsZero() {
		final int target = register(PkbValue.FLOAT3, 0);
		final int one = this.writer.floats(1);
		final int shifted = (PkbValue.FLOAT << 24) | (0x40 << 16);
		final int plain = (PkbValue.FLOAT << 24) | (2 << 16);
		final int other = (PkbValue.FLOAT << 24) | (3 << 16);
		this.writer.u8(0x4A).u32(shifted, one).u8(0x4C, 2).u32(target, plain, other, one);
		assertFloats(result(this.writer, target), 1, 0, 1);
		final PkbProgramWriter again = new PkbProgramWriter();
		assertFloats(result(again, plain), 0);
	}

	@Test
	void vectorsAreBuiltFromLanes() {
		final int target = register(PkbValue.FLOAT4, 0);
		this.writer.u8(0x4C, 2).u32(target, this.writer.floats(1), this.writer.floats(2, 3), this.writer.floats(4));
		assertFloats(result(this.writer, target), 1, 2, 3, 4);
		final PkbProgramWriter single = new PkbProgramWriter();
		single.u8(0x6D, 0).u32(target, single.floats(5));
		assertFloats(result(single, target), 5, 5, 5, 5);
		final PkbProgramWriter broadcast = new PkbProgramWriter();
		broadcast.u8(0x6F).u32(target, broadcast.floats(6, 7));
		assertFloats(result(broadcast, target), 6, 6, 6, 6);
	}

	@Test
	void lanesAreSwizzled() {
		final int target = register(PkbValue.FLOAT3, 0);
		this.writer.u8(0x4D, 0, 2 | (1 << 3), 0).u32(target, this.writer.floats(1, 2, 3));
		assertFloats(result(this.writer, target), 3, 2, 1);
		final int packed = 1 | (4 << 3) | (5 << 6) | (3 << 9);
		final int wide = register(PkbValue.FLOAT4, 0);
		final PkbProgramWriter constants = new PkbProgramWriter();
		constants.u8(0x4D, 0, packed & 0xFF, (packed >> 4) & 0xF0).u32(wide, constants.floats(6, 7, 8, 9));
		assertFloats(result(constants, wide), 7, 0, 1, 9);
		final int bool = register(PkbValue.BOOL, 0);
		assertInts(result(new PkbProgramWriter().u8(0x4D, 0, 5, 0).u32(bool, VOID), bool), -1);
	}

	@Test
	void valuesAreCopiedAndConverted() {
		assertInts(move(0x4B, PkbValue.INT2, f(-1.75f, 2.5f)), -1, 2);
		assertFloats(move(0x4B, PkbValue.FLOAT, n(-3)), -3);
		assertFloats(move(0x4B, PkbValue.FLOAT, f(1.5f)), 1.5f);
		assertInts(move(0x4A, PkbValue.INT, f(1)), 0x3F800000);
		final PkbValue quaternion = move(0x4B, PkbValue.QUATERNION, f(0.5f, 0, 0, 1));
		assertFloats(quaternion, 0.5f, 0, 0, 1);
		assertFloats(move(0x4B, PkbValue.FLOAT4, quaternion), 0.5f, 0, 0, 1);
	}

	private PkbValue move(final int op, final int bank, final PkbValue value) {
		final PkbProgramWriter program = new PkbProgramWriter();
		final int target = register(bank, 0);
		program.u8(op).u32(target, program.constant(value));
		return new PkbValue().set(result(program, target));
	}

	@Test
	void integerMath() {
		assertInts(math(3, PkbValue.INT, n(7), n(0)), 0);
		assertInts(math(4, PkbValue.INT, n(7), n(0)), 0);
		assertInts(math(0, PkbValue.INT2, n(7, 1), n(2, 3)), 9, 4);
		assertInts(math(1, PkbValue.INT, n(7), n(9)), -2);
		assertInts(math(2, PkbValue.INT, n(7), n(9)), 63);
		assertInts(math(3, PkbValue.INT, n(-7), n(2)), -3);
		assertInts(math(4, PkbValue.INT, n(7), n(4)), 3);
		assertInts(math(5, PkbValue.INT, n(7), n(0)), -7);
		assertInts(math(6, PkbValue.INT, n(1), n(33)), 2);
		assertInts(math(7, PkbValue.INT, n(8), n(34)), 2);
		assertInts(math(8, PkbValue.INT, n(6), n(3)), 2);
		assertInts(math(9, PkbValue.INT, n(6), n(3)), 7);
		assertInts(math(10, PkbValue.INT, n(6), n(3)), 5);
		assertInts(math(11, PkbValue.INT, n(6), n(0)), -7);
	}

	@Test
	void floatMath() {
		assertFloats(math(0, PkbValue.FLOAT, f(1), f(2)), 3);
		assertFloats(math(1, PkbValue.FLOAT, f(1), f(2)), -1);
		assertFloats(math(4, PkbValue.FLOAT, f(5.5f), f(2)), 1.5f);
		assertFloats(math(5, PkbValue.FLOAT, f(1), f(0)), -1);
		assertFloats(math(3, PkbValue.FLOAT3, f(0, 1, -1), f(0, 0, 0)), NAN, INFINITY, -INFINITY);
		final PkbProgramWriter program = new PkbProgramWriter();
		final int target = register(PkbValue.FLOAT, 0);
		program.u8(0x75).u32(target, program.floats(2), program.floats(3), program.floats(4));
		assertFloats(result(program, target), 10);
	}

	@Test
	void comparisonsGiveAllOnes() {
		final int[] less = { -1, -1, 0, 0, 0, -1 };
		final int[] equal = { 0, -1, 0, -1, -1, 0 };
		for (int i = 0; i < 6; i++) {
			assertInts(math(12 + i, PkbValue.BOOL, f(1), f(2)), less[i]);
			assertInts(math(12 + i, PkbValue.BOOL, n(-1), n(2)), less[i]);
			assertInts(math(12 + i, PkbValue.BOOL, f(2), f(2)), equal[i]);
			assertInts(math(12 + i, PkbValue.BOOL, n(2), n(2)), equal[i]);
		}
		final PkbProgramWriter unsupported = new PkbProgramWriter().u8(0x4E, 18).u32(VOID, VOID, VOID);
		assertFalse(run(unsupported));
	}

	@Test
	void functionsOfOne() {
		final float[][] cases = { { 0, 9, 3 }, { 1, 4, 0.5f }, { 2, 27, 3 }, { 5, 1, 0.841471f }, { 6, 1, 0.540302f },
				{ 8, 1, 1.557408f }, { 9, 2, 1.570796f }, { 10, 2, 0 }, { 11, 1, 0.785398f }, { 13, 1, 2.718282f },
				{ 14, 3, 8 }, { 15, 2.718282f, 1 }, { 16, 8, 3 }, { 17, 4, 0.25f }, { 18, -2, 2 }, { 19, -2, -1 },
				{ 20, 1.2f, 2 }, { 21, -1.2f, -2 }, { 22, -1.25f, 0.75f }, { 23, -1.25f, -0.25f }, { 24, 3, 1 },
				{ 24, -3, 0 }, { 51, 1, 1 }, { 51, NAN, 0 }, { 51, INFINITY, 0 }, { 52, INFINITY, 1 }, { 52, NAN, 0 } };
		for (final float[] row : cases) {
			assertFloats(one((int) row[0], PkbValue.FLOAT, f(row[1])), row[2]);
			if (row[0] <= 17) {
				assertFloats(one((int) row[0] + 31, PkbValue.FLOAT, f(row[1])), row[2]);
			}
		}
		assertFloats(one(3, PkbValue.FLOAT, f(3, 0, 4)), 5);
		assertFloats(one(4, PkbValue.FLOAT3, f(3, 0, 4)), 0.6f, 0, 0.8f);
		assertFloats(one(35, PkbValue.FLOAT3, f(0, 0, 0)), 0, 0, 0);
		assertFloats(one(7, PkbValue.FLOAT4, f(0, 1)), 0, 1, 0.841471f, 0.540302f);
		assertFloats(one(49, PkbValue.FLOAT, f(1, 0)), 0);
		assertFloats(one(49, PkbValue.FLOAT, f(1, 2)), 1);
		assertFloats(one(50, PkbValue.FLOAT, n(0, 2)), 1);
		assertFloats(one(50, PkbValue.FLOAT, n(0, 0)), 0);
		for (final int function : new int[] { 12, 25, 30, 43, 53 }) {
			assertFalse(run(new PkbProgramWriter().u8(0x4F, function).u32(VOID, VOID)), "function " + function);
		}
	}

	@Test
	void functionsOfTwoAndThree() {
		assertFloats(two(12, PkbValue.FLOAT, f(1), f(0)), 1.570796f);
		assertFloats(two(25, PkbValue.FLOAT3, f(1, 1, 1), f(0, 1, 2)), 0, 1, 1);
		assertFloats(two(26, PkbValue.FLOAT, f(-7), f(2)), -6);
		assertFloats(two(27, PkbValue.FLOAT, f(1), f(2)), 1);
		assertFloats(two(28, PkbValue.FLOAT, f(1), f(2)), 2);
		assertFloats(two(29, PkbValue.FLOAT, f(1, 2, 3), f(4, 5, 6)), 32);
		assertFloats(two(30, PkbValue.FLOAT3, f(1, 2, 3), f(4, 5, 6)), -3, 6, -3);
		assertFloats(three(0, PkbValue.FLOAT, 2, 4, 0.25f), 2.5f);
		assertFloats(three(1, PkbValue.FLOAT, 9, 1, 5), 5);
		assertFloats(three(1, PkbValue.FLOAT, 0, 1, 5), 1);
		assertInts(three(2, PkbValue.INT, 3, 1, 5), -1);
		assertInts(three(2, PkbValue.INT, 6, 1, 5), 0);
		assertFalse(run(new PkbProgramWriter().u8(0x50, 0).u32(VOID, VOID, VOID)));
		assertFalse(run(new PkbProgramWriter().u8(0x51, 3).u32(VOID, VOID, VOID, VOID)));
	}

	@Test
	void selectionPerLaneOrForAll() {
		final int target = register(PkbValue.FLOAT2, 0);
		final int yes = this.writer.floats(1, 2);
		final int no = this.writer.floats(3, 4);
		this.writer.u8(0x52).u32(target, no, yes, this.writer.ints(0, -1));
		assertFloats(result(this.writer, target), 3, 2);
		this.writer.u8(0x7A).u32(target, no, yes, this.writer.ints(-1));
		assertFloats(result(this.writer, target), 1, 2);
	}

	@Test
	void externalsStartFromTheRunTheStateOrZero() {
		this.state.put("kept", PkbValue.ofFloats(7, 8));
		this.state.put("scene.time", PkbValue.ofFloats(9));
		final String[] names = { "scene.dt", "self.lifeRatio", "scene.time", "scene.age", "kept", "new" };
		for (int i = 0; i < names.length; i++) {
			final int target = register(PkbValue.FLOAT2, i);
			this.writer.u8(0x43).u32(target).u16(this.writer.external(names[i], "float2")).store(target, "out" + i);
		}
		assertTrue(run(this.writer));
		final float[] first = { 0.5f, 0.25f, 0, 0, 7, 0 };
		for (int i = 0; i < names.length; i++) {
			assertEquals(first[i], this.machine.getStoredValue(i).getFloat(0), names[i]);
		}
		assertFloats(this.machine.getStoredValue(4), 7, 8);
		assertFloats(this.state.get("new"), 0, 0);
	}

	@Test
	void aFlagIsLoadedAsAllOnesAndAnExternalCanBeCleared() {
		this.state.put("flag", PkbValue.ofFloats(1));
		final int flag = this.writer.external("flag", "bool");
		final int before = register(PkbValue.BOOL, 0);
		final int after = register(PkbValue.BOOL, 1);
		this.writer.u8(0x43).u32(before).u16(flag).u8(0x6B).u16(flag).u8(0x43).u32(after).u16(flag);
		this.writer.store(before, "before").store(after, "after");
		assertTrue(run(this.writer));
		assertInts(this.machine.getStoredValue(0), -1);
		assertInts(this.machine.getStoredValue(1), 0);
		assertInts(this.state.get("flag"), 0);
	}

	@Test
	void anUnknownValueMakesAllThatComesFromItUnknown() {
		final int source = register(PkbValue.FLOAT, 0);
		final int target = register(PkbValue.FLOAT, 1);
		final int[][] instructions = { { 0x4A, target, source }, { 0x4B, target, source }, { 0x6F, target, source },
				{ 0x71, target, VOID, source }, { 0x75, target, VOID, VOID, source },
				{ 0x52, target, VOID, VOID, source }, { 0x76, target, source, VOID, VOID } };
		for (final int[] instruction : instructions) {
			final PkbProgramWriter program = new PkbProgramWriter().call("unknown", 0, source).u8(instruction[0]);
			program.u32(Arrays.copyOfRange(instruction, 1, instruction.length));
			assertTrue(result(program, target).isUnknown(), "opcode " + instruction[0]);
		}
		assertTrue(result(new PkbProgramWriter().call("unknown", 0, source).u8(0x4C, 1).u32(target, source, VOID),
				target).isUnknown());
		assertTrue(result(new PkbProgramWriter().call("unknown", 0, source).call("last", 0, target, source, VOID),
				target).isUnknown());
		assertTrue(this.state.get("result").isUnknown());
		assertFalse(result(new PkbProgramWriter().call("unknown", 0, source).u8(0x4A).u32(source, VOID), source)
				.isUnknown());
	}
}
