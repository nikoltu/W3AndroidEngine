package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.IOException;

import org.junit.jupiter.api.Test;

/** Empty, long, cut and foreign texts through the text natives of a map in JASS and in Lua. */
class LongTextsBothWaysTest {
	private static final String SCRIPT = String.join("\n",
			"native ExecuteFunc takes string f returns nothing", "native CreateTimer takes nothing returns timer",
			"native TimerStart takes timer t, real timeout, boolean periodic, code func returns nothing",
			"native StringLength takes string s returns integer",
			"native SubString takes string s, integer a, integer b returns string",
			"native StringCase takes string s, boolean u returns string",
			"native StringHash takes string s returns integer", "native S2I takes string s returns integer",
			"native S2R takes string s returns real", "native R2SW takes real r, integer w, integer p returns string",
			"globals", "string array odd", "integer odds = 0", "integer texts = 0", "string none = null", "endglobals",
			"function Add takes string s returns nothing", "set odd[odds] = s", "set odds = odds + 1",
			"set texts = odds", "endfunction", "function Ask takes nothing returns nothing", "local string s",
			"local integer i = odds - 1", "set odds = odds - 1", "set s = odd[i]", "if odds > 0 then",
			"call ExecuteFunc(\"Ask\")", "endif",
			"call Say(I2S(i) + \": \" + I2S(StringLength(s)) + \" \" + I2S(StringHash(s)) + \" \" + I2S(StringLength(StringCase(s, true))) + \" \" + I2S(StringHash(StringCase(s, false))))",
			"call Say(I2S(S2I(s)) + \" \" + R2SW(S2R(s), 0, 9))", "if s == none then", "call Say(\"none\")", "endif",
			"if s == \"\" then", "call Say(\"empty\")", "endif", "if SubString(s, 0, 1) == none then",
			"call Say(\"no first\")", "endif",
			"call Say(I2S(StringLength(SubString(s, 1, 2))) + \" \" + I2S(StringHash(SubString(s, 1, 2))) + \" \" + I2S(StringLength(SubString(s, -1, 3))) + \" \" + I2S(StringLength(SubString(s, 3, 1))) + \" \" + I2S(StringLength(SubString(s, 1020, 1030))) + \" \" + I2S(StringHash(SubString(s, 1020, 1030))) + \" \" + I2S(StringLength(SubString(s, 5000000, 6000000))) + \" \" + I2S(StringLength(SubString(s, -5, -2))))",
			"call Say(I2S(StringHash(SubString(s, 0, 1) + SubString(s, 1, 9999999))) + \" \" + I2S(StringLength(s + s)) + \" \" + I2S(StringHash(s + none + \"/\" + s)))",
			"if SubString(s, 0, 2) + SubString(s, 2, 99999999) == s then", "call Say(\"joined\")", "endif",
			"endfunction", "function Again takes nothing returns nothing", "set odds = texts",
			"call ExecuteFunc(\"Ask\")", "endfunction", "function main takes nothing returns nothing",
			"local string s = \"0123456789abcdef\"", "local string u = \"a\u0105\u65e5\ud83d\ude00\"",
			"local integer i = 0", "call Add(none)", "call Add(\"\")", "call Add(\" \")",
			"call Add(\"a\\\\b/c\\t\\\"\")", "call Add(u)", "loop", "exitwhen i == 7", "set s = s + s", "set u = u + u",
			"if i >= 5 then", "call Add(SubString(s, 0, 1023))", "call Add(s)", "call Add(s + \"x\")", "call Add(u)",
			"call Add(\"1\" + u)", "endif", "set i = i + 1", "endloop", "loop", "exitwhen i == 12", "set s = s + s",
			"set u = u + u", "set i = i + 1", "endloop", "call Add(s)", "call Add(u)",
			"call Add(SubString(u, 1, 99999999))", "call Add(SubString(\"\u65e5\", 0, 2))",
			"call Add(SubString(\"\u65e5\", 0, 2) + SubString(\"\u65e5\", 2, 3))", "call Add(\"-12.5e3\")",
			"call Add(\"+7.\")", "call Add(\".5\")", "call Add(\"0x1F\")", "call Add(\"  42\")",
			"call Add(\"99999999999999999999.999999999999999999\")",
			"call Add(\"-0.0000000000000000000000000000000000000000000000001\")", "call Add(\"1.2.3\")",
			"call Add(\"TRIGSTR_001\")", "call Add(\"|cffff0000x|r|n\")", "call Add(\"\u00e9\u00c9\u00df\")",
			"call Again()", "call TimerStart(CreateTimer(), 0.1, false, function Again)", "endfunction", "");

	@Test
	void theNativesSayTheSameOfEveryText() throws IOException {
		SameScriptBothWays.assertAlike(() -> new SameScriptBothWays.Told(SCRIPT), 4, 1);
	}
}
