package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.Test;

/** Maps give units Defend to hear when they go: the undefend of a unit that no longer has the ability. */
class UnitLeavesTheMapTest {
	private static final String SCRIPT = String.join("\n", "native Filter takes code func returns filterfunc",
			"native CreateUnit takes player p, integer id, real x, real y, real face returns unit",
			"native GetFilterUnit takes nothing returns unit", "native GetWidgetLife takes widget w returns real",
			"native KillUnit takes unit u returns nothing", "native RemoveUnit takes unit u returns nothing",
			"native GetUnitUserData takes unit u returns integer",
			"native SetUnitUserData takes unit u, integer data returns nothing",
			"native GetUnitAbilityLevel takes unit u, integer id returns integer",
			"native GetUnitTypeId takes unit u returns integer", "native UnitAddAbility takes unit u, integer id returns boolean",
			"native CreateTimer takes nothing returns timer",
			"native TimerStart takes timer t, real seconds, boolean periodic, code func returns nothing", "globals",
			"unit array who", "endglobals", "function Hears takes nothing returns boolean",
			"local integer i = GetUnitUserData(GetFilterUnit())", "if GetIssuedOrderId() == 852056 then",
			"if GetUnitTypeId(GetFilterUnit()) != 'x001' or who[i] != GetFilterUnit() then", "call Say(\"not itself\")", "endif",
			"if GetUnitAbilityLevel(GetFilterUnit(), 'Adef') == 0 then", "call Say(I2S(i) + \" leaves\")",
			"call RemoveUnit(GetFilterUnit())", "if i == 1 then", "call Make(4, true)", "endif", "else",
			"call Say(I2S(i) + \" dies\")", "endif", "endif", "return false", "endfunction",
			"function Go takes nothing returns nothing", "call RemoveUnit(who[1])", "call Say(\"removed\")",
			"call KillUnit(who[2])", "call RemoveUnit(who[3])", "endfunction", "function main takes nothing returns nothing",
			"local trigger t = CreateTrigger()",
			"call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent(38), Filter(function Hears))",
			"call Make(1, true)", "call Make(2, true)", "call Make(3, false)",
			"call TimerStart(CreateTimer(), 0.5, false, function Go)", "endfunction", "");
	private static final String MAKE = String.join("\n", "type filterfunc extends boolexpr",
			"function Make takes integer i, boolean hears returns nothing",
			"set who[i] = CreateUnit(Player(0), 'x001', 600.0 + 200.0 * i, 600.0, 0.0)", "call SetUnitUserData(who[i], i)",
			"if hears then", "call UnitAddAbility(who[i], 'Adef')", "endif", "endfunction", "");

	private static SameScriptBothWays.Told story() {
		final int functions = SCRIPT.indexOf("function Hears");
		final String types = MAKE.substring(0, MAKE.indexOf('\n') + 1);
		return new SameScriptBothWays.Told(
				types + SCRIPT.substring(0, functions) + MAKE.substring(types.length()) + SCRIPT.substring(functions)) {
			@Override
			boolean needsDescribedSpells() {
				return true;
			}

			@Override
			String abilities() {
				return "[Adef]\ncode=Adef\nlevels=1\nDataA1=0.5\nDataB1=0\nDataC1=0.3\nDataD1=0.1\nBuffID1=Bdef\n";
			}

			@Override
			String misc() {
				return "[Misc]\nDecayTime=1\nBoneDecayTime=2\n";
			}
		};
	}

	@Test
	void aRemovedUnitAndACorpseThatIsGoneGiveUndefendWithoutTheAbility() throws IOException {
		final ContinuedGame game = new ContinuedGame(story());
		game.playTo(400);
		assertEquals(List.of("10: removed", "10: 2 dies", "10: 1 leaves", "113: 2 leaves"), game.said);
		game.close();
	}

	@Test
	void inJassInLuaAndOverASaveTheSame() throws IOException {
		SameScriptBothWays.assertAlike(UnitLeavesTheMapTest::story, 200, 9, 10, 11, 40);
	}
}
