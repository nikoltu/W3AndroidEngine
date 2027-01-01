package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.definition.JassDefinitionBlock;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassParseCache;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.warsmash.parsers.lua.LuaCodeJassValue;
import com.etheller.warsmash.parsers.lua.LuaEnvironment;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashUI;

import net.warsmash.parsers.jass.SmashJassParser;

/**
 * A script as large as the largest maps have: what reading, compiling and its first run take. Run {@link #main} in the
 * core folder with "jass|lua lines rounds".
 */
class LargeScriptTest {
	private static final int LINES = 100_000;
	/** Of one trigger of {@link #trigger}. */
	private static final int TRIGGER_LINES = 74;

	/** As the editor and the spell systems of a map write them. */
	private static void trigger(final Text out, final int n) {
		out.function("Trig_Spell_" + n + "_Conditions", "", "boolean");
		out.line("    if ( not ( GetUnitTypeId(GetTriggerUnit()) == " + out.code("h" + name(n)) + " ) ) then");
		out.line("        return false");
		out.line("    end" + out.end("if"));
		out.line("    return true");
		out.end();
		out.function("Trig_Spell_" + n + "_Filter", "", "boolean");
		out.line("    return ( GetUnitState(GetFilterUnit(), life) > 0.405 ) and ( GetUnitUserData(GetFilterUnit()) "
				+ out.unequal() + " " + n + " )");
		out.end();
		out.function("Trig_Spell_" + n + "_Damage", "unit caster, unit target, real amount, integer level", "real");
		out.local("real", "dx", "GetUnitX(target) - GetUnitX(caster)");
		out.local("real", "dy", "GetUnitY(target) - GetUnitY(caster)");
		out.local("real", "far", "SquareRoot(( dx * dx ) + ( dy * dy ))");
		out.line("    if ( far < 128.00 ) then");
		out.set("        ", "amount", "amount * ( 1.00 + ( 0.15 * level ) )");
		out.line("    elseif ( far < 512.00 ) then");
		out.set("        ", "amount", "amount * 0.75 - ( far / 64.00 )");
		out.line("    else");
		out.set("        ", "amount", "0.00");
		out.line("    end" + out.end("if"));
		out.call("    ", "SaveReal(stored, GetHandleId(target), " + out.code("A" + name(n)) + ", amount)");
		out.line("    return amount");
		out.end();
		out.function("Trig_Spell_" + n + "_Actions", "", "nothing");
		out.local("unit", "caster", "GetTriggerUnit()");
		out.local("group", "near", "CreateGroup()");
		out.local("unit", "first", null);
		out.local("integer", "i", "0");
		out.local("integer", "level", "LoadInteger(stored, GetHandleId(caster), " + n + ") + 1");
		out.comment("    // everything around the caster");
		out.call("    ", "GroupEnumUnitsInRange(near, GetUnitX(caster), GetUnitY(caster), " + (200 + (n % 300))
				+ ".00, filters[" + (n % 1000) + "])");
		out.loop();
		out.set("        ", "first", "FirstOfGroup(near)");
		out.exitWhen("        ", "first == " + out.none());
		out.call("        ", "GroupRemoveUnit(near, first)");
		out.set("        ", "total[" + (n % 500) + "]",
				"total[" + (n % 500) + "] + Trig_Spell_" + n + "_Damage(caster, first, " + (50 + n) + ".00, level)");
		out.set("        ", "hits", "hits + 1");
		out.line("    end" + out.end("loop"));
		out.loop();
		out.exitWhen("        ", "i >= " + (3 + (n % 5)));
		out.set("        ", "texts[i]", "\"|cffffcc00Level \" " + out.join() + " I2S(level) " + out.join() + " \"|r - Spell " + n
				+ " deals \" " + out.join() + " R2S(total[" + (n % 500) + "]) " + out.join() + " \" damage\"");
		out.set("        ", "i", "i + 1");
		out.line("    end" + out.end("loop"));
		out.call("    ", "SaveInteger(stored, GetHandleId(caster), " + n + ", level)");
		out.call("    ", "DestroyGroup(near)");
		out.set("    ", "near", out.none());
		out.set("    ", "caster", out.none());
		out.end();
		out.function("InitTrig_Spell_" + n, "", "nothing");
		out.local("integer", "i", "0");
		out.set("    ", "gg_trg_Spell_" + n, "CreateTrigger()");
		out.loop();
		out.call("        ", "TriggerRegisterPlayerUnitEvent(gg_trg_Spell_" + n + ", Player(i), spell, " + out.none() + ")");
		out.set("        ", "i", "i + 1");
		out.exitWhen("        ", "i == 4");
		out.line("    end" + out.end("loop"));
		out.call("    ", "TriggerAddCondition(gg_trg_Spell_" + n + ", Condition(" + out.function("Trig_Spell_" + n
				+ "_Conditions") + "))");
		out.call("    ", "TriggerAddAction(gg_trg_Spell_" + n + ", " + out.function("Trig_Spell_" + n + "_Actions") + ")");
		out.set("    ", "filters[" + (n % 1000) + "]", "Filter(" + out.function("Trig_Spell_" + n + "_Filter") + ")");
		out.set("    ", "names[" + n + "]", "\"Spell number " + n + " of the map\"");
		out.end();
	}

	private static String name(final int n) {
		final String digits = "00" + Integer.toString(n, 36);
		return digits.substring(digits.length() - 3);
	}

	static String script(final boolean lua, final int lines) {
		final Text out = new Text(lua);
		final int triggers = lines / TRIGGER_LINES;
		out.globals(triggers);
		for (int n = 0; n < triggers; n++) {
			trigger(out, n);
		}
		for (int part = 0; (part * 100) < triggers; part++) {
			out.function("InitCustomTriggers_" + part, "", "nothing");
			for (int n = part * 100; n < Math.min(triggers, (part + 1) * 100); n++) {
				out.call("    ", "InitTrig_Spell_" + n + "()");
			}
			out.end();
		}
		out.function("main", "", "nothing");
		out.set("    ", "stored", "InitHashtable()");
		out.set("    ", "life", "ConvertUnitState(0)");
		out.set("    ", "spell", "ConvertPlayerUnitEvent(274)");
		for (int part = 0; (part * 100) < triggers; part++) {
			out.call("    ", "InitCustomTriggers_" + part + "()");
		}
		out.set("    ", "hits", "hits + 7");
		out.end();
		out.function("config", "", "nothing");
		out.call("    ", "Tell(" + triggers + ")");
		out.end();
		return out.text.toString();
	}

	/** Writes the same script in either language. */
	private static final class Text {
		private final StringBuilder text = new StringBuilder();
		private final boolean lua;

		Text(final boolean lua) {
			this.lua = lua;
		}

		void line(final String line) {
			this.text.append(line).append(this.lua ? "\n" : "\r\n");
		}

		void comment(final String line) {
			line(this.lua ? line.replace("//", "--") : line);
		}

		void globals(final int triggers) {
			if (this.lua) {
				line("stored, life, spell, hits = nil, nil, nil, 0");
				line("texts, names, filters = {}, {}, {}");
				line("total = setmetatable({}, {__index = function() return 0.0 end})");
				return;
			}
			line("globals");
			line("    hashtable stored = null");
			line("    unitstate life = null");
			line("    playerunitevent spell = null");
			line("    integer hits = 0");
			line("    string array texts");
			line("    string array names");
			line("    filterfunc array filters");
			line("    real array total");
			for (int n = 0; n < triggers; n++) {
				line("    trigger gg_trg_Spell_" + n + " = null");
			}
			line("endglobals");
		}

		void function(final String name, final String parameters, final String returns) {
			if (this.lua) {
				line("function " + name + "(" + parameters.replaceAll("\\w+ (\\w+)", "$1") + ")");
			}
			else {
				line("function " + name + " takes " + (parameters.isEmpty() ? "nothing" : parameters) + " returns " + returns);
			}
		}

		void end() {
			line(this.lua ? "end" : "endfunction");
			line("");
		}

		String end(final String of) {
			return this.lua ? "" : of;
		}

		void local(final String type, final String name, final String value) {
			line("    local " + (this.lua ? "" : type + " ") + name + (value == null ? "" : " = " + value));
		}

		void set(final String indent, final String variable, final String value) {
			line(indent + (this.lua ? "" : "set ") + variable + " = " + value);
		}

		void call(final String indent, final String call) {
			line(indent + (this.lua ? "" : "call ") + call);
		}

		void loop() {
			line(this.lua ? "    while true do" : "    loop");
		}

		void exitWhen(final String indent, final String condition) {
			line(this.lua ? indent + "if " + condition + " then break end" : indent + "exitwhen " + condition);
		}

		String code(final String id) {
			return this.lua ? "FourCC('" + id + "')" : "'" + id + "'";
		}

		String function(final String name) {
			return this.lua ? name : "function " + name;
		}

		String none() {
			return this.lua ? "nil" : "null";
		}

		String unequal() {
			return this.lua ? "~=" : "!=";
		}

		String join() {
			return this.lua ? ".." : "+";
		}
	}

	/** Loads the script as the game does and notes what each part takes. */
	private static final class Loading implements AutoCloseable {
		private final NativeTestWorld world = new NativeTestWorld(true);
		private final StringBuilder parts = new StringBuilder();
		private LuaEnvironment lua;
		private int told;
		private final boolean heap;
		private long time;
		private long bytes;

		Loading(final boolean heap) throws Exception {
			this.heap = heap;
			this.world.program.getJassNativeManager().createNative("Tell", (arguments, globals, scope) -> {
				this.told = arguments.get(0).visit(IntegerJassValueVisitor.getInstance());
				return null;
			});
			this.world.program.getJassNativeManager().createNative("Player",
					(arguments, globals, scope) -> new HandleJassValue(globals.getHandleType("player"),
							this.world.game.getPlayer(arguments.get(0).visit(IntegerJassValueVisitor.getInstance()))));
			ScriptCostTest.Played.registerConversions(this.world);
			new SmashJassParser(new StringReader(ScriptCostTest.DECLARED)).scanAndParse("common.j", this.world.program);
			this.world.program.initialize();
		}

		private void begin() {
			this.bytes = ScriptCostTest.allocatedBytes();
			this.time = System.nanoTime();
		}

		private long end(final String part) {
			final long took = System.nanoTime() - this.time;
			final long allocated = ScriptCostTest.allocatedBytes() - this.bytes;
			this.parts.append(String.format("%s %.0f ms %.1f MB", part, took / 1e6, allocated / 1e6));
			if (this.heap) {
				for (int i = 0; i < 3; i++) {
					System.gc();
				}
				this.parts.append(String.format(" (held %.1f)", (Runtime.getRuntime().totalMemory()
						- Runtime.getRuntime().freeMemory() + (this.lua == null ? 0 : this.lua.getLuaState().getMemoryUsed()))
						/ 1e6));
			}
			this.parts.append("; ");
			return allocated;
		}

		void run(final String function) {
			final GlobalScope globals = this.world.program.getGlobalScope();
			if (this.lua == null) {
				globals.runThreadUntilSleep(
						globals.createThread(function, Collections.emptyList(), TriggerExecutionScope.EMPTY));
			}
			else {
				this.lua.runNow(this.lua.loadChunk((function + "()").getBytes(StandardCharsets.UTF_8), "run"));
			}
		}

		/** @return the bytes that reading and compiling allocated */
		long[] jass(final byte[] script) throws Exception {
			final JassProgram program = this.world.program;
			begin();
			JassParseCache.parse("war3map.j", script, program, false);
			final long read = end("read");
			begin();
			final List<JassDefinitionBlock> blocks = new ArrayList<>(program.everythingElse);
			assertNull(Jass2.checkReturnTypes(new ArrayList<>(), blocks));
			assertNull(MapScriptNatives.refusal(new ArrayList<>(), blocks, Collections.emptySet()));
			blocks.clear();
			end("checks");
			begin();
			program.initialize();
			return new long[] { read, end("compile") };
		}

		void lua(final byte[] script) throws Exception {
			final Method host = Jass2.class.getDeclaredMethod("luaHost", War3MapViewer.class, CSimulation.class,
					WarsmashUI.class);
			host.setAccessible(true);
			this.lua = new LuaEnvironment(this.world.program.getGlobalScope(),
					(LuaEnvironment.Host) host.invoke(null, this.world.viewer, this.world.game, null));
			begin();
			final LuaCodeJassValue map = this.lua.loadChunk(script, "war3map.lua");
			end("read and compile");
			begin();
			this.lua.runNow(map);
			end("define");
		}

		void first() {
			begin();
			run("main");
			end("main");
			begin();
			run("config");
			end("config");
		}

		@Override
		public void close() {
			if (this.lua != null) {
				this.lua.close();
			}
		}
	}

	@Test
	void aScriptOfAHundredThousandLinesIsReadAndRunInBothLanguages() throws Exception {
		for (final boolean lua : new boolean[] { false, true }) {
			final byte[] script = script(lua, LINES).getBytes(StandardCharsets.UTF_8);
			try (Loading loading = new Loading(false)) {
				if (lua) {
					loading.lua(script);
				}
				else {
					final long[] bytes = loading.jass(script);
					// 21 MB each, and the trees of the text are let go of as they are compiled
					assertTrue((bytes[0] < 32_000_000) && (bytes[1] < 32_000_000), loading.parts.toString());
				}
				loading.first();
				System.out.println(loading.parts);
				assertEquals(LINES / TRIGGER_LINES, loading.told);
			}
		}
	}

	public static void main(final String[] args) throws Exception {
		final boolean lua = args[0].equals("lua");
		final byte[] script = script(lua, Integer.parseInt(args[1])).getBytes(StandardCharsets.UTF_8);
		int lines = 0;
		for (final byte letter : script) {
			lines += letter == '\n' ? 1 : 0;
		}
		System.out.println(lines + " lines, " + script.length + " bytes");
		for (int round = 0; round < Integer.parseInt(args[2]); round++) {
			try (Loading loading = new Loading(args.length > 3)) {
				if (lua) {
					loading.lua(script);
				}
				else {
					loading.jass(script);
				}
				loading.first();
				System.out.println(loading.parts);
			}
		}
	}
}
