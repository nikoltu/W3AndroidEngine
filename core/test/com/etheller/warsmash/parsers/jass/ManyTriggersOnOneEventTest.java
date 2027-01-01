package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.StringReader;
import java.util.Collections;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.parsers.jass.scope.CDamageEvent;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;

import net.warsmash.parsers.jass.SmashJassParser;

/**
 * Each trigger of an event finds the event as it is when the trigger runs, and itself as the triggering one, whether the
 * triggers before it ended at their conditions, changed the damage or still wait.
 */
class ManyTriggersOnOneEventTest {
	private static final String SCRIPT = String.join("\n", //
			"type playerunitevent extends handle", //
			"native Say takes string text returns nothing", //
			"native Amount takes real value returns nothing", //
			"native Soldier takes nothing returns unit", //
			"native Owner takes nothing returns player", //
			"native Damaged takes nothing returns playerunitevent", //
			"native CreateTrigger takes nothing returns trigger", //
			"native DisableTrigger takes trigger t returns nothing", //
			"native GetTriggeringTrigger takes nothing returns trigger", //
			"native GetTriggerUnit takes nothing returns unit", //
			"native GetEventDamage takes nothing returns real", //
			"native BlzSetEventDamage takes real damage returns nothing", //
			"native SubString takes string s, integer a, integer b returns string", //
			"native Condition takes code c returns conditionfunc", //
			"native TriggerAddCondition takes trigger t, conditionfunc c returns triggercondition", //
			"native TriggerAddAction takes trigger t, code c returns triggeraction", //
			"native TriggerSleepAction takes real seconds returns nothing", //
			"native TriggerRegisterPlayerUnitEvent takes trigger t, player p, playerunitevent e, boolexpr f returns event", //
			"native CreateGroup takes nothing returns group", //
			"native GroupAddUnit takes group g, unit u returns boolean", //
			"native ForGroup takes group g, code c returns nothing", //
			"native Hurt takes real amount returns nothing", //
			"globals", //
			"    trigger array tell", //
			"    unit target = null", //
			"    group one = null", //
			"endglobals", //
			"function Which takes nothing returns nothing", //
			"    local integer i = 0", //
			"    loop", //
			"        exitwhen i == 6", //
			"        if tell[i] == GetTriggeringTrigger() then", //
			"            call Say(SubString(\"abcdef\", i, i + 1))", //
			"        endif", //
			"        set i = i + 1", //
			"    endloop", //
			"    if GetTriggerUnit() != target then", //
			"        call Say(\"?\")", //
			"    endif", //
			"    call Amount(GetEventDamage())", //
			"endfunction", //
			"function Never takes nothing returns boolean", //
			"    call Which()", //
			"    return false", //
			"endfunction", //
			"function Half takes nothing returns nothing", //
			"    call BlzSetEventDamage(GetEventDamage() / 2.0)", //
			"endfunction", //
			"function HalfInGroup takes nothing returns boolean", //
			"    call Which()", //
			"    call ForGroup(one, function Half)", //
			"    return false", //
			"endfunction", //
			"function HalfHere takes nothing returns boolean", //
			"    call Which()", //
			"    call Half()", //
			"    return false", //
			"endfunction", //
			"function Wait takes nothing returns nothing", //
			"    call Which()", //
			"    call TriggerSleepAction(0.5)", //
			"    call Which()", //
			"endfunction", //
			"function Add takes integer i, code condition, code action returns nothing", //
			"    set tell[i] = CreateTrigger()", //
			"    call TriggerRegisterPlayerUnitEvent(tell[i], Owner(), Damaged(), null)", //
			"    if condition != null then", //
			"        call TriggerAddCondition(tell[i], Condition(condition))", //
			"    endif", //
			"    if action != null then", //
			"        call TriggerAddAction(tell[i], action)", //
			"    endif", //
			"endfunction", //
			"function Hit takes nothing returns nothing", //
			"    call Hurt(80.0)", //
			"    call Say(\"|\")", //
			"endfunction", //
			"function main takes nothing returns nothing", //
			"    set target = Soldier()", //
			"    set one = CreateGroup()", //
			"    call GroupAddUnit(one, target)", //
			"    call Add(0, function Never, null)", //
			"    call Add(1, function HalfInGroup, null)", //
			"    call Add(2, function HalfHere, null)", //
			"    call Add(3, null, function Wait)", //
			"    call Add(4, function Never, null)", //
			"    call Add(5, function Never, null)", //
			"    call DisableTrigger(tell[4])", //
			"    call Hit()", //
			"endfunction", //
			"");

	private static final String OF_THE_UNIT = SCRIPT
			.replace("native Damaged takes nothing returns playerunitevent", //
					"type unitevent extends handle\nnative Damaged takes nothing returns unitevent\n"
							+ "native TriggerRegisterUnitEvent takes trigger t, unit u, unitevent e returns event")
			.replace("TriggerRegisterPlayerUnitEvent(tell[i], Owner(), Damaged(), null)",
					"TriggerRegisterUnitEvent(tell[i], target, Damaged())");

	private final StringBuilder said = new StringBuilder();

	@Test
	void eachTriggerFindsItselfAndTheEventAsItIsThen() throws Exception {
		play(SCRIPT, false);
	}

	/** The same for triggers that hear one unit, by a hit it takes. */
	@Test
	void eachTriggerOfTheUnitFindsItselfAndTheEventAsItIsThen() throws Exception {
		play(OF_THE_UNIT, true);
	}

	private void play(final String script, final boolean ofTheUnit) throws Exception {
		final NativeTestWorld world = new NativeTestWorld(true);
		world.program.getJassNativeManager().createNative("Say", (arguments, globals, scope) -> {
			this.said.append(arguments.get(0).visit(StringJassValueVisitor.getInstance()));
			return null;
		});
		world.program.getJassNativeManager().createNative("Amount", (arguments, globals, scope) -> {
			this.said.append(arguments.get(0).visit(RealJassValueVisitor.getInstance()).intValue()).append(' ');
			return null;
		});
		final CUnit unit = world.game.createUnit(War3ID.fromString("x001"), 0, 600, 600, 270);
		world.program.getJassNativeManager().createNative("Soldier",
				(arguments, globals, scope) -> new HandleJassValue(globals.getHandleType("unit"), unit));
		world.program.getJassNativeManager().createNative("Owner",
				(arguments, globals, scope) -> new HandleJassValue(globals.getHandleType("player"),
						world.game.getPlayer(0)));
		world.program.getJassNativeManager().createNative("Damaged",
				(arguments, globals, scope) -> new HandleJassValue(globals.getHandleType(ofTheUnit ? "unitevent" : "playerunitevent"),
						ofTheUnit ? JassGameEventsWar3.EVENT_UNIT_DAMAGED
								: JassGameEventsWar3.EVENT_PLAYER_UNIT_DAMAGED));
		world.program.getJassNativeManager().createNative("Hurt", (arguments, globals, scope) -> {
			if (ofTheUnit) {
				unit.damage(world.game, unit, new CGenericDamageFlags(true, false), CAttackType.CHAOS, CDamageType.UNIVERSAL,
						"WHOKNOWS", arguments.get(0).visit(RealJassValueVisitor.getInstance()).floatValue());
				return null;
			}
			world.game.getPlayer(0).fireUnitDamageEvents(
					new CDamageEvent(unit, unit, false, true, false,
							arguments.get(0).visit(RealJassValueVisitor.getInstance()).floatValue(), CAttackType.NORMAL,
							CDamageType.NORMAL, "WHOKNOWS"),
					JassGameEventsWar3.EVENT_PLAYER_UNIT_DAMAGED);
			return null;
		});
		ConversionNatives.registerConversionAndStringNatives(world.program, world.viewer.getGameUI());
		new SmashJassParser(new StringReader(script)).scanAndParse("test.j", world.program);
		world.program.initialize();
		final GlobalScope globals = world.program.getGlobalScope();
		globals.runThreadUntilSleep(globals.createThread("main", Collections.emptyList(), TriggerExecutionScope.EMPTY));
		for (int i = 0; i < 20; i++) {
			world.game.update();
		}
		assertEquals("a80 b80 c40 d20 f20 |d20 ", this.said.toString());
	}
}
