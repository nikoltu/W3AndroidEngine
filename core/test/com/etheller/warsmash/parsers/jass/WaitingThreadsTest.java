package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.management.ManagementFactory;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.lua.LuaState;
import com.etheller.warsmash.testing.TestObjects;

/** Two thousand threads that wait, wake, wait again and end: what they hold and what the steps allocate. */
class WaitingThreadsTest {
	private static final int THREADS = 2000;
	private static final int STEPS = 80;
	private static final String NATIVES = String.join("\n", "native ExecuteFunc takes string name returns nothing",
			"native TriggerSleepAction takes real t returns nothing", "");
	private static final String JASS = String.join("\n", "globals", "unit u = null", "integer k = 0", "endglobals",
			"function Deep takes integer i, real r returns nothing", "local unit w = u", "local integer j = i",
			"call TriggerSleepAction(1)", "set k = k + 1", "set j = j + 1", "call TriggerSleepAction(1)",
			"set k = k + 1", "call Tell(j)", "set w = null", "endfunction", "function Wait takes nothing returns nothing",
			"local unit w = u", "call Deep(7, 1.5)", "set w = null", "endfunction",
			"function Tick takes nothing returns nothing", "local integer i = 0", "loop", "exitwhen i >= " + THREADS,
			"call ExecuteFunc(\"Wait\")", "set i = i + 1", "endloop", "endfunction",
			"function main takes nothing returns nothing", "set u = Mage(0, 0)",
			"call TimerStart(CreateTimer(), 4, true, function Tick)", "endfunction", "");
	private static final String LUA = String.join("\n", "u, k = Mage(0, 0), 0",
			"function Deep(i, r) local w, j = u, i TriggerSleepAction(1) k = k + 1 j = j + 1",
			"  TriggerSleepAction(1) k = k + 1 Tell(j) end",
			"function Wait() local w = u Deep(7, 1.5) end",
			"TimerStart(CreateTimer(), 4, true, function() for i = 1, " + THREADS + " do ExecuteFunc('Wait') end end)");

	private static ScriptCostTest.Played played(final boolean lua) throws Exception {
		return new ScriptCostTest.Played(lua ? NATIVES : NATIVES + JASS, lua ? LUA : null, false, 1);
	}

	private static long allocated() {
		return ((com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean())
				.getThreadAllocatedBytes(Thread.currentThread().getId());
	}

	private static int luaKilobytes(final ScriptCostTest.Played played) {
		final Matcher matcher = Pattern.compile("Lua (\\d+) KB").matcher(played.held());
		assertTrue(matcher.find(), played.held());
		return Integer.parseInt(matcher.group(1));
	}

	@Test
	void threadsOfLuaThatWaitHoldLittle() throws Exception {
		try (ScriptCostTest.Played played = played(true)) {
			played.run(STEPS - 5);
			final int before = luaKilobytes(played);
			played.run(20);
			final int held = luaKilobytes(played) - before;
			assertTrue((held > 500) && (held < 2700), held + " KB for " + THREADS + " threads");
		}
	}

	@Test
	void theStepsOfTheWaitsAllocateLittle() throws Exception {
		for (final boolean lua : new boolean[] { false, true }) {
			try (ScriptCostTest.Played played = played(lua)) {
				played.run(STEPS * 3);
				final long before = allocated();
				played.run(STEPS);
				final long each = (allocated() - before) / THREADS;
				assertTrue(each < 1600, (lua ? "Lua " : "JASS ") + each + " bytes a thread");
			}
		}
	}

	@Test
	void aWaitStillCountsTheHandlesOfTranspiledLocals() throws Exception {
		final String script = "u = Mage(0, 0) local function inner() local w = u local __c_w = false "
				+ "TriggerSleepAction(0.1) inside = __c_w end "
				+ "function Flagged() local __l = {v = u, __c_v = false} inner() table_ = __l.__c_v end "
				+ "TimerStart(CreateTimer(), 0.05, false, function() ExecuteFunc('Flagged') end)";
		try (ScriptCostTest.Played played = new ScriptCostTest.Played(NATIVES, script, false, 1)) {
			played.run(20);
			final LuaState lua = (LuaState) TestObjects.get(TestObjects.get(played, "lua"), "lua");
			lua.run("both = tostring(inside) .. ' ' .. tostring(table_)", "=read");
			lua.getGlobal("both");
			assertEquals("true true", lua.toStringValue(-1));
			lua.pop(1);
		}
	}
}
