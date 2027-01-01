package com.etheller.warsmash.parsers.lua;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.CodeJassValue;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.warsmash.lua.LuaRandomSource;

import net.warsmash.parsers.jass.SmashJassParser;

/** The functions that triggers, conditions and filters take as code leave the tables when their owner is destroyed. */
class LuaCodeReleaseTest {
	private static final String COMMON = String.join("\n",
			"type trigger extends handle",
			"type boolexpr extends handle",
			"type triggeraction extends handle",
			"type triggercondition extends handle",
			"native CreateTrigger takes nothing returns trigger",
			"native DestroyTrigger takes trigger t returns nothing",
			"native Condition takes code c returns boolexpr",
			"native DestroyBoolExpr takes boolexpr b returns nothing",
			"native TriggerAddAction takes trigger t, code c returns triggeraction",
			"native TriggerRemoveAction takes trigger t, triggeraction a returns nothing",
			"native TriggerAddCondition takes trigger t, boolexpr b returns triggercondition",
			"native TriggerClearActions takes trigger t returns nothing",
			"native TriggerClearConditions takes trigger t returns nothing",
			"native ForForce takes trigger t, code c returns nothing",
			"native Pass takes nothing returns nothing",
			"");

	private double time;
	private LuaEnvironment passing;

	private LuaEnvironment.Host host() {
		return new LuaEnvironment.Host() {
			@Override
			public LuaRandomSource random() {
				return () -> 4;
			}

			@Override
			public void print(final String text) {
			}

			@Override
			public double gameSeconds() {
				return LuaCodeReleaseTest.this.time;
			}

			@Override
			public long startTimeSeconds() {
				return 1_000_000;
			}
		};
	}

	private LuaEnvironment environment(final JassProgram program) throws Exception {
		final GlobalScope globals = program.getGlobalScope();
		final HandleJassType trigger = globals.registerHandleType("trigger");
		final HandleJassType boolexpr = globals.registerHandleType("boolexpr");
		final HandleJassType action = globals.registerHandleType("triggeraction");
		final HandleJassType condition = globals.registerHandleType("triggercondition");
		final var natives = program.getJassNativeManager();
		natives.createNative("CreateTrigger", (arguments, scope, t) -> new HandleJassValue(trigger, new Object()));
		natives.createNative("DestroyTrigger", (arguments, scope, t) -> null);
		natives.createNative("Condition", (arguments, scope, t) -> new HandleJassValue(boolexpr, new Object()));
		natives.createNative("DestroyBoolExpr", (arguments, scope, t) -> null);
		natives.createNative("TriggerAddAction", (arguments, scope, t) -> new HandleJassValue(action, new Object()));
		natives.createNative("TriggerRemoveAction", (arguments, scope, t) -> null);
		natives.createNative("TriggerAddCondition", (arguments, scope, t) -> new HandleJassValue(condition,
				new Object()));
		natives.createNative("TriggerClearActions", (arguments, scope, t) -> null);
		natives.createNative("TriggerClearConditions", (arguments, scope, t) -> null);
		natives.createNative("ForForce", (arguments, scope, t) -> {
			((CodeJassValue) arguments.get(1)).callAndExecuteCapturingReturnValue(scope, TriggerExecutionScope.EMPTY,
					"ForForce", null);
			return null;
		});
		natives.createNative("Pass", (arguments, scope, t) -> {
			this.time += 0.05;
			this.passing.updateClock();
			return null;
		});
		new SmashJassParser(new StringReader(COMMON)).scanAndParse("common.j", program);
		program.initialize();
		this.passing = new LuaEnvironment(globals, host());
		return this.passing;
	}

	/** What is kept a step later: the triggers that run in a step still find the code they started with. */
	private int codes(final LuaEnvironment lua) {
		this.time += 0.05;
		lua.updateClock();
		lua.runEngineChunk("_G.__n = 0 for _ in pairs(__wc.codes) do _G.__n = _G.__n + 1 end");
		lua.lua().getGlobal("__n");
		final int n = (int) lua.lua().toInteger(-1);
		lua.lua().pop(1);
		return n;
	}

	private static void run(final LuaEnvironment lua, final String... lines) {
		lua.runNow(lua.loadChunk(String.join("\n", lines).getBytes(StandardCharsets.UTF_8), "test"));
	}

	@Test
	void destroyedTriggersAndConditionsFreeTheirCode() throws Exception {
		try (LuaEnvironment lua = environment(new JassProgram())) {
			final int before = codes(lua);
			run(lua,
					"for i = 1, 40 do",
					"  local t = CreateTrigger()",
					"  local c = Condition(function() return true end)",
					"  TriggerAddCondition(t, c)",
					"  TriggerAddAction(t, function() end)",
					"  DestroyBoolExpr(c)",
					"  DestroyTrigger(t)",
					"end");
			assertEquals(before, codes(lua));
		}
	}

	@Test
	void aTriggerKeepsTheCodeOfItsConditionUntilItIsDestroyedEvenIfTheConditionObjectIsNot() throws Exception {
		try (LuaEnvironment lua = environment(new JassProgram())) {
			final int before = codes(lua);
			run(lua,
					"t = CreateTrigger()",
					"local c = Condition(function() return true end)",
					"TriggerAddCondition(t, c)",
					"DestroyBoolExpr(c)");
			assertEquals(before + 1, codes(lua));
			run(lua, "DestroyTrigger(t)");
			assertEquals(before, codes(lua));
		}
	}

	@Test
	void removedAndClearedActionsAndConditionsFreeTheirCode() throws Exception {
		try (LuaEnvironment lua = environment(new JassProgram())) {
			final int before = codes(lua);
			run(lua,
					"local t = CreateTrigger()",
					"local a = TriggerAddAction(t, function() end)",
					"TriggerAddAction(t, function() end)",
					"TriggerRemoveAction(t, a)",
					"TriggerClearActions(t)",
					"local c = Condition(function() return true end)",
					"TriggerAddCondition(t, c)",
					"DestroyBoolExpr(c)",
					"TriggerClearConditions(t)");
			assertEquals(before, codes(lua));
		}
	}

	@Test
	void codeOfAnObjectThatIsNotDestroyedStays() throws Exception {
		try (LuaEnvironment lua = environment(new JassProgram())) {
			final int before = codes(lua);
			run(lua,
					"t = CreateTrigger()",
					"TriggerAddAction(t, function() end)");
			assertEquals(before + 1, codes(lua));
		}
	}

	/** A function runs to its end whatever lets go of it meanwhile, and leaves the tables with the last that held it. */
	@Test
	void aRunningFunctionStaysUntilNothingHoldsIt() throws Exception {
		try (LuaEnvironment lua = environment(new JassProgram())) {
			final int before = codes(lua);
			lua.runEngineChunk("function _G.seen(f) return __wc.ids[f] and 'y' or 'n' end _G.log = ''");
			run(lua,
					"local none = CreateTrigger()",
					"function look(f) log = log .. seen(f) end",
					// only the call holds it, also inside itself
					"local once, depth = nil, 0",
					"once = function() depth = depth + 1 look(once)",
					"  if depth < 3 then ForForce(none, once) look(once) end end",
					"ForForce(none, once) look(once)",
					// a trigger that holds it goes while it runs, and time goes on
					"local t, f = CreateTrigger(), nil",
					"f = function() TriggerAddAction(t, f) DestroyTrigger(t) look(f) Pass() look(f) end",
					"ForForce(none, f) look(f)",
					// what it was added to while it ran holds it from then on
					"local kept",
					"local u = CreateTrigger()",
					"kept = function() TriggerAddAction(u, kept) Pass() look(kept) end",
					"ForForce(none, kept) look(kept) ForForce(none, function() look(kept) end) look(kept)",
					"DestroyTrigger(u) look(kept) Pass() look(kept)");
			lua.lua().getGlobal("log");
			assertEquals("yyyyynyynyyyyyn", lua.lua().toStringValue(-1));
			lua.lua().pop(1);
			assertEquals(before, codes(lua));
		}
	}

	/** Units of a group, timers and hits run thousands of functions a second: that asks the script's state nothing. */
	@Test
	void whatACallHoldsIsNotCountedInTheScript() throws Exception {
		try (LuaEnvironment lua = environment(new JassProgram())) {
			lua.runEngineChunk("_G.calls = 0 for _, name in ipairs({'__wc_retain', '__wc_release'}) do "
					+ "local f = _ENV[name] _ENV[name] = function(...) _G.calls = _G.calls + 1 "
					+ "return f(...) end end");
			lua.restore(lua.capture(), Collections.emptyList());
			run(lua,
					"local t = CreateTrigger()",
					"local f = function() end",
					"TriggerAddAction(t, f)",
					"calls = 0",
					"for i = 1, 1000 do ForForce(t, f) end",
					"seen = calls",
					"DestroyTrigger(t)");
			lua.lua().getGlobal("seen");
			assertEquals(0, lua.lua().toInteger(-1));
			lua.lua().pop(1);
		}
	}

	/** A save numbers the threads that wait in the order they began, whichever of them ended before. */
	@Test
	void threadsThatWaitAreSavedInTheOrderTheyBegan() throws Exception {
		try (LuaEnvironment lua = environment(new JassProgram())) {
			final int code = lua.loadChunk("return 1".getBytes(StandardCharsets.UTF_8), "test").getId();
			final LuaContinuation[] threads = new LuaContinuation[6];
			for (int i = 0; i < threads.length; i++) {
				threads[i] = new LuaContinuation(lua, code);
				if (i == 5) {
					// ends without having begun
					lua.finished(threads[i]);
					continue;
				}
				threads[i].attach(lua.newCoroutine(code));
			}
			assertEquals("1 2 3 4 5 -1", saved(lua, threads));
			lua.finished(threads[2]);
			assertEquals("1 2 3 3 4 -1", saved(lua, threads));
			lua.finished(threads[0]);
			lua.finished(threads[4]);
			lua.finished(threads[4]);
			assertEquals("1 1 3 2 4 -1", saved(lua, threads));
			lua.started(threads[0]);
			assertEquals("3 1 3 2 4 -1", saved(lua, threads));
			lua.restore(lua.capture(), Collections.emptyList());
			lua.started(threads[4]);
			assertEquals("3 1 3 2 1 -1", saved(lua, threads));
		}
	}

	private static String saved(final LuaEnvironment lua, final LuaContinuation[] threads) {
		lua.capture();
		final StringBuilder places = new StringBuilder();
		for (final LuaContinuation thread : threads) {
			places.append(places.length() == 0 ? "" : " ").append(thread.getSaveIndex());
		}
		return places.toString();
	}

	/** The functions of a script written out from JASS are always there: no call into Lua counts what holds them. */
	@Test
	void nothingIsCountedForAScriptInJass() throws Exception {
		try (LuaEnvironment lua = environment(new JassProgram())) {
			lua.setMapInJass();
			lua.runEngineChunk("_G.__calls = 0 for _, name in ipairs({'__wc_retain', '__wc_release', '__wc_track'}) do "
					+ "local f = _ENV[name] _ENV[name] = function(...) _G.__calls = _G.__calls + 1 "
					+ "return f(...) end end "
					+ "function _G.act() end local t = CreateTrigger() local a = TriggerAddAction(t, act) "
					+ "local c = Condition(act) TriggerAddCondition(t, c) TriggerRemoveAction(t, a) DestroyBoolExpr(c) "
					+ "TriggerAddAction(t, act) DestroyTrigger(t)");
			assertEquals(1, codes(lua));
			lua.lua().getGlobal("__calls");
			assertEquals(0, lua.lua().toInteger(-1));
			lua.lua().pop(1);
		}
	}
}
