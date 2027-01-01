package com.etheller.warsmash.parsers.lua;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.lua.LuaState;

/**
 * Lua as map tools and programmers write it, put together by chance: bit operators, whole division, goto, operators of
 * metatables, modules behind a loader of the map's own, patterns, and no more spaces and lines than needed. Each
 * statement is worked out here too, in the 32 bits of the game's numbers.
 */
class OddLuaByChanceTest {
	private static final int SCRIPTS = 400;
	private static final int STATEMENTS = 40;
	private static final String[] NAMES = { "a", "_", "_A", "l1I" };
	/** The modules are found by a loader, as tools that join many files write them. */
	private static final String START = "local a,_,_A,l1I=1,2,3,4;local __m,__l={},{}"
			+ "local function require(n)local m=__l[n]if m==nil then m=__m[n](n)or true;__l[n]=m end;return m end;"
			+ "__m['box']=function(...)local M={}M.__index=M;M.__add=function(x,y)return M.of(x.v+y.v)end;"
			+ "M.__idiv=function(x,y)return M.of(x.v//y.v)end;M.__band=function(x,y)return M.of(x.v&y.v)end;"
			+ "M.__unm=function(x)return M.of(-x.v)end;M.__call=function(s,y)return s.v~y end;"
			+ "M.__len=function(s)return s.v end;function M.of(v)return setmetatable({v=v},M)end;"
			+ "function M:get()return self.v end;return M end;"
			+ "__m['text']=function(name)local B=require'box'return{turn=function(n)"
			+ "return(('%d'):format(n):gsub('%-',''):gsub('(%d)(%d)','%2%1'))end,box=B,name=name}end;";

	private static final class Maker {
		private final Random random;
		private final int[] values = { 1, 2, 3, 4 };
		private final List<String> statements = new ArrayList<>();
		/** The variables after each statement. */
		private final List<String> expected = new ArrayList<>();
		private int labels;

		Maker(final Random random) {
			this.random = random;
		}

		/** An expression and what it is worth. */
		private static final class Worth {
			private final String text;
			private final int value;

			private Worth(final String text, final int value) {
				this.text = text;
				this.value = value;
			}
		}

		private Worth leaf() {
			if (this.random.nextBoolean()) {
				final int which = this.random.nextInt(NAMES.length);
				return new Worth(NAMES[which], this.values[which]);
			}
			final int value = this.random.nextInt(4) == 0 ? this.random.nextInt() & Integer.MAX_VALUE : this.random.nextInt(40);
			switch (this.random.nextInt(3)) {
			case 0:
				return new Worth("0x" + Integer.toHexString(value), value);
			case 1:
				return new Worth("0X" + Integer.toHexString(value).toUpperCase(), value);
			default:
				return new Worth(String.valueOf(value), value);
			}
		}

		private static int shiftLeft(final int value, final int by) {
			if (by <= -32) {
				return 0;
			}
			return by < 0 ? value >>> -by : by >= 32 ? 0 : value << by;
		}

		private Worth expression(final int depth) {
			if (depth == 0) {
				return leaf();
			}
			final Worth left = expression(depth - 1);
			final Worth right = expression(depth - 1);
			final int x = left.value;
			final int y = right.value;
			final String l = "(" + left.text + ")";
			final String r = "(" + right.text + ")";
			switch (this.random.nextInt(17)) {
			case 0:
				return new Worth(l + "+" + r, x + y);
			case 1:
				return new Worth(l + "-" + r, x - y);
			case 2:
				return new Worth(l + "*" + r, x * y);
			case 3:
				return y == 0 ? left : new Worth(l + "//" + r, Math.floorDiv(x, y));
			case 4:
				return y == 0 ? right : new Worth(l + "%" + r, y == -1 ? 0 : Math.floorMod(x, y));
			case 5:
				return new Worth(l + "&" + r, x & y);
			case 6:
				return new Worth(l + "|" + r, x | y);
			case 7:
				return new Worth(l + "~" + r, x ^ y);
			case 8:
				return new Worth(l + "<<" + (y & 63), shiftLeft(x, y & 63));
			case 9:
				return new Worth(l + ">>" + (y & 63) + "- 32", shiftLeft(x, 32 - (y & 63)));
			case 10:
				return new Worth("~" + l, ~x);
			case 11:
				return new Worth("-" + l, -x);
			case 12:
				return new Worth(l + "<" + r + " and " + l + " or " + r, Math.min(x, y));
			case 13:
				return new Worth("#(B.of(" + left.text + ")+B.of(" + right.text + "))", x + y);
			case 14:
				return y == 0 ? left
						: new Worth("(B.of(" + left.text + ")//B.of(" + right.text + ")):get()", Math.floorDiv(x, y));
			case 15:
				return new Worth("(-B.of(" + left.text + ")&B.of(" + right.text + ")).v", -x & y);
			default:
				return new Worth("B.of(" + left.text + ")(" + right.text + ")", x ^ y);
			}
		}

		private static long turned(final int value) {
			final StringBuilder digits = new StringBuilder(String.valueOf(value).replace("-", ""));
			for (int i = 0; (i + 1) < digits.length(); i += 2) {
				final char first = digits.charAt(i);
				digits.setCharAt(i, digits.charAt(i + 1));
				digits.setCharAt(i + 1, first);
			}
			return Long.parseLong(digits.toString());
		}

		private String one(final String... choices) {
			return choices[this.random.nextInt(choices.length)];
		}

		private String statement() {
			final int to = this.random.nextInt(NAMES.length);
			final String name = NAMES[to];
			final Worth worth = expression(1 + this.random.nextInt(3));
			switch (this.random.nextInt(7)) {
			case 0: {
				// a loop of gotos
				final int rounds = this.random.nextInt(5);
				final String label = "L" + this.labels++;
				final String step = "k" + label;
				this.values[to] = worth.value;
				for (int i = 0; i < rounds; i++) {
					this.values[to] = (this.values[to] * 3) ^ i;
				}
				return name + "=" + worth.text + ";do local " + step + "=0::" + label + "::if " + step + "<" + rounds
						+ " then " + name + "=" + name + "*3~" + step + ";" + step + "=" + step + "+1 goto " + label
						+ " end end";
			}
			case 1: {
				// what continue is in other languages
				final String label = "L" + this.labels++;
				this.values[to] = 0;
				for (int i = 1; i <= 7; i++) {
					if ((i % 3) != 0) {
						this.values[to] += worth.value >> i;
					}
				}
				// an arithmetic shift, which Lua has none of
				return "do local w,s=" + worth.text + ",0 for i=1,7 do if i%3==0 then goto " + label + " end s=s+w//(1<<i)::"
						+ label + "::end " + name + "=s end";
			}
			case 2: {
				final long turned = turned(worth.value);
				this.values[to] = turned > Integer.MAX_VALUE ? 0 : (int) turned;
				return "do local s=T.turn(" + worth.text + ")if #s>9 then " + name + "=" + this.values[to] + " else " + name
						+ "=math.tointeger(tonumber(s))end end";
			}
			case 3: {
				this.values[to] = worth.value;
				return "(function(...)local x=... " + name + "=x end)(" + worth.text + ")";
			}
			case 4: {
				final int other = (to + 1) % NAMES.length;
				final int before = this.values[to];
				this.values[to] = worth.value;
				this.values[other] = before;
				return name + "," + NAMES[other] + "=" + worth.text + "," + name;
			}
			default:
				this.values[to] = worth.value;
				return name + "=" + worth.text;
			}
		}

		private String script() {
			final StringBuilder script = new StringBuilder(START).append("local T=require[[text]]local B=T.box;");
			for (int i = 0; i < STATEMENTS; i++) {
				this.statements.add(statement());
				this.expected.add(this.values[0] + " " + this.values[1] + " " + this.values[2] + " " + this.values[3]);
				script.append("do local _ENV=_ENV;").append(this.statements.get(i)).append(one(" ", ";", ";;", "\n", "\r\n", "--[==[ ]] end ]==]",
						"-- end\n", "\t")).append("end;said=(said or'')..a..' '.._..' '.._A..' '..l1I..'\\n'");
			}
			return script.append("return said").toString();
		}
	}

	@Test
	void eachStatementDoesWhatItSays() {
		for (int seed = 0; seed < SCRIPTS; seed++) {
			final Maker maker = new Maker(new Random(seed));
			final String script = maker.script();
			try (LuaState lua = new LuaState(0)) {
				lua.load(script, "=odd");
				lua.call(0, 1);
				final String[] said = lua.toStringValue(-1).split("\n");
				for (int i = 0; i < STATEMENTS; i++) {
					final int statement = i;
					assertEquals(maker.expected.get(i), said[i], () -> maker.statements.get(statement));
				}
			}
		}
	}
}
