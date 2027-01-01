package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import static com.etheller.warsmash.viewer5.handlers.mdx.pkb.PkbProgramWriter.VOID;
import static com.etheller.warsmash.viewer5.handlers.mdx.pkb.PkbProgramWriter.register;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

/** A part of a program gives what it is for as the whole program does, and leaves out the rest. */
class PkbProgramPartTest {
	private static final int NONE = PkbProgram.Call.NO_SLOT;

	private final PkbProgram program = program();

	private static PkbProgram program() {
		final PkbProgramWriter writer = new PkbProgramWriter();
		final int a = register(PkbValue.FLOAT, 0);
		final int first = register(PkbValue.FLOAT, 1);
		final int second = register(PkbValue.FLOAT, 2);
		final int started = register(PkbValue.INT3, 3);
		final int built = register(PkbValue.FLOAT4, 4);
		writer.u8(0x43).u32(a).u16(writer.external("a", "float"));
		writer.call("rand", NONE, first, writer.floats(1), writer.floats(2)).store(first, "first");
		writer.call("rand", NONE, second, writer.floats(1), writer.floats(2)).store(second, "second");
		// the register is used again for something else
		writer.u8(0x73).u32(a, a, writer.floats(3)).store(a, "product");
		writer.u8(0x43).u32(first).u16(writer.externals.size() - 1);
		writer.u8(0x4C, 3).u32(built, first, writer.floats(5), a, second).store(built, "built");
		writer.u8(0x75).u32(a, first, writer.floats(2), writer.floats(1)).store(a, "sum");
		final int slot = writer.external("born", "event");
		writer.call("trigger", NONE, started, writer.ints(1)).call("initPayload", slot, VOID, VOID, started).call("kick",
				slot, VOID);
		writer.call("effect.age", NONE, a).u8(0x4F, 5).u32(a, a).store(a, "age");
		return writer.decode();
	}

	private static Map<String, PkbValue> run(final PkbProgram program, final PkbFunctions functions) {
		final Map<String, PkbValue> state = new HashMap<>();
		state.put("a", PkbValue.ofFloats(7));
		assertTrue(new PkbMachine().run(program, functions, 1, 2, 0, state));
		return state;
	}

	@Test
	void eachPartGivesWhatTheWholeGives() {
		final Map<String, PkbValue> whole = run(this.program, new PkbFunctions());
		for (final String name : new String[] { "first", "second", "product", "built", "sum", "age" }) {
			final PkbProgram part = this.program.only(name::equals, false);
			assertTrue(part.codeLength < this.program.codeLength);
			assertEquals(whole.get(name).toString(), run(part, new PkbFunctions()).get(name).toString(), name);
		}
	}

	@Test
	void onlyWhatDependsOnThemDrawsRandomNumbers() {
		assertTrue(this.program.only("built"::equals, false).drawsRandom);
		assertFalse(this.program.only("sum"::equals, false).drawsRandom);
	}

	@Test
	void whatOnlyBoundsAnUnneededRandomNumberIsLeftOut() {
		final PkbProgramWriter writer = new PkbProgramWriter();
		final int bound = register(PkbValue.FLOAT, 0);
		final int unneeded = register(PkbValue.FLOAT, 1);
		final int needed = register(PkbValue.FLOAT, 2);
		final int place = register(PkbValue.FLOAT3, 3);
		writer.u8(0x43).u32(bound).u16(writer.external("a", "float"));
		writer.call("xform_l2w_f_masked", NONE, place, writer.floats(1, 2, 3), writer.ints(17)).store(place, "place");
		writer.call("rand", NONE, unneeded, writer.floats(1), bound).store(unneeded, "unneeded");
		writer.call("rand", NONE, needed, writer.floats(1), writer.floats(2)).store(needed, "needed");
		final PkbProgram whole = writer.decode();
		final PkbProgram part = whole.only("needed"::equals, false);
		final Set<String> read = new HashSet<>();
		part.addRead(read);
		assertTrue(read.isEmpty(), read.toString());
		assertFalse(part.asksForWay());
		assertTrue(whole.only("place"::equals, false).asksForWay());
		assertEquals(run(whole, new PkbFunctions()).get("needed").toString(),
				run(part, new PkbFunctions()).get("needed").toString());
	}

	@Test
	void eventsAreCountedWhenAskedFor() {
		final PkbFunctions functions = new PkbFunctions();
		run(this.program.only(name -> false, true), functions);
		assertEquals(1, functions.getSent("born").getCount());
		final PkbFunctions others = new PkbFunctions();
		run(this.program.only(name -> false, false), others);
		assertTrue(others.getSent().isEmpty());
	}

	@Test
	void whatIsReadIsNamed() {
		final Set<String> read = new HashSet<>();
		this.program.only("product"::equals, false).addRead(read);
		assertEquals(new HashSet<>(java.util.Arrays.asList("a")), read);
	}
}
