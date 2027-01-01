package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.lua.LuaState;
import com.etheller.warsmash.testing.TestObjects;

/**
 * The natives Lua works out without a call of Java give what the game's own code for them gives, to the type and the
 * last bit. A number written as a text takes the way through Java, which the answers are compared with.
 */
class LuaPlainNativesTest {
	private static final String NATIVES = String.join("\n", "native I2S takes integer i returns string",
			"native I2R takes integer i returns real", "native R2I takes real r returns integer",
			"native StringLength takes string s returns integer",
			"native SubString takes string source, integer start, integer end returns string", "");

	private static final String COMPARED = String.join("\n", "wrong, compared = '', 0",
			"local function same(what, given, asked)",
			"  compared = compared + 1",
			"  if given ~= asked or math.type(given) ~= math.type(asked) then",
			"    wrong = wrong .. what .. ': ' .. tostring(given) .. ' for ' .. tostring(asked) .. '\\n'",
			"  end",
			"end",
			"local whole = {0, 1, -1, 9, 10, -10, 255, 65536, 16777215, 16777216, 16777217, -16777216, -16777217,",
			"    2147483647, math.mininteger}",
			"for _, i in ipairs(whole) do",
			"  same('I2S ' .. i, I2S(i), string.format('%d', i))",
			"  -- the numbers of Lua have 32 bits, so a longer text is another number",
			"  if i >= -16777216 and i <= 16777216 then",
			"    same('I2R ' .. i, I2R(i), I2R(string.format('%d', i)))",
			"    same('R2I ' .. i, R2I(i), R2I(string.format('%d', i)))",
			"  end",
			"end",
			"local reals = {0.0, -0.0, 0.5, -0.5, 1.5, -1.5, 0.99999997, 0.99999999, 2.99999999, -2.99999999, 1e-45, 1e-310,",
			"    8388607.5, 8388607.7, 16777215.4, 16777215.9, 16777216.0, 16777217.0, 1e9, -1e9, 2147483647.0, 2147483648.0,",
			"    1e30, -1e30}",
			"for _, r in ipairs(reals) do",
			"  local written = string.format('%.17g', r)",
			"  same('R2I ' .. written, R2I(r), R2I(written))",
			"end",
			"same('R2I inf', R2I(1e300), R2I('1e300'))",
			"same('R2I nan', R2I(1e300 - 1e300), 0)",
			"local texts = {'', 'a', 'abc', 'Tab', 'a\\0b', 'a\\u{105}b', '\\xff', 'ab\\u{20ac}', '12345'}",
			"for _, text in ipairs(texts) do",
			"  same('StringLength ' .. text, StringLength(text), #text)",
			"  for from = -2, 7 do",
			"    for to = -2, 7 do",
			"      same('SubString ' .. text .. ' ' .. from .. ' ' .. to, SubString(text, from, to),",
			"          SubString(text, tostring(from), tostring(to)))",
			"    end",
			"  end",
			"end",
			"for name, call in pairs({I2S = function() I2S(1.5) end, I2R = function() I2R('x') end,",
			"    R2I = function() R2I(nil) end, StringLength = function() StringLength() end,",
			"    SubString = function() SubString('abc', 1) end}) do",
			"  local done, message = pcall(call)",
			"  if done or not string.find(tostring(message), 'bad argument', 1, true) then",
			"    wrong = wrong .. name .. ' took a wrong argument: ' .. tostring(message) .. '\\n'",
			"  end",
			"end");

	@Test
	void theAnswersAreThoseOfTheGamesOwnCode() throws Exception {
		try (ScriptCostTest.Played played = new ScriptCostTest.Played(NATIVES, "Mage(0, 0)\n" + COMPARED, false, 1)) {
			final LuaState lua = (LuaState) TestObjects.get(TestObjects.get(played, "lua"), "lua");
			lua.getGlobal("wrong");
			assertEquals("", lua.toStringValue(-1));
			lua.getGlobal("compared");
			assertTrue(lua.toInteger(-1) > 900, "compared " + lua.toInteger(-1));
			lua.pop(2);
		}
	}
}
