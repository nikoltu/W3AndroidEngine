package com.etheller.warsmash.parsers.jass;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

import net.warsmash.parsers.jass.SmashJassParser;

/** A small game that runs the main function of a script at once and writes down what the script tells, and when. */
final class TimedScript {
	private static final String TOLD = String.join("\n", //
			"type unitevent extends eventid", //
			"native Say takes string text returns nothing", //
			"native Mark takes string name returns nothing", //
			"native Number takes string name, integer value returns nothing", //
			"native Length takes string name, real value returns nothing", //
			"native Soldier takes nothing returns unit", //
			"native Tree takes integer number returns destructable", //
			"native TreeNumber takes destructable tree returns integer", //
			"native Owner takes integer number returns player", //
			"native OwnerNumber takes player whichPlayer returns integer", //
			"native UnitDeath takes nothing returns unitevent", //
			"");

	private final NativeTestWorld world = new NativeTestWorld(true);
	private final double start;
	private final StringBuilder said = new StringBuilder();
	private final List<String> names = new ArrayList<>();
	private final List<Double> values = new ArrayList<>();

	TimedScript(final String... script) throws Exception {
		this.world.program.getJassNativeManager().createNative("Say", (arguments, globals, scope) -> {
			this.said.append(arguments.get(0).visit(StringJassValueVisitor.getInstance()));
			return null;
		});
		this.world.program.getJassNativeManager().createNative("Mark", (arguments, globals, scope) -> {
			note(arguments.get(0).visit(StringJassValueVisitor.getInstance()), now());
			return null;
		});
		this.world.program.getJassNativeManager().createNative("Number", (arguments, globals, scope) -> {
			note(arguments.get(0).visit(StringJassValueVisitor.getInstance()),
					arguments.get(1).visit(IntegerJassValueVisitor.getInstance()));
			return null;
		});
		this.world.program.getJassNativeManager().createNative("Length", (arguments, globals, scope) -> {
			note(arguments.get(0).visit(StringJassValueVisitor.getInstance()),
					arguments.get(1).visit(RealJassValueVisitor.getInstance()));
			return null;
		});
		this.world.program.getJassNativeManager().createNative("Soldier",
				(arguments, globals, scope) -> new HandleJassValue(globals.getHandleType("unit"),
						this.world.game.createUnit(War3ID.fromString("x001"), 0, 600, 600, 270)));
		this.world.program.getJassNativeManager().createNative("Tree", (arguments, globals, scope) -> {
			final CDestructable tree = this.world.tree();
			tree.setLife(this.world.game, arguments.get(0).visit(IntegerJassValueVisitor.getInstance()));
			this.world.game.getWorldCollision().addDestructable(tree);
			return new HandleJassValue(globals.getHandleType("destructable"), tree);
		});
		this.world.program.getJassNativeManager().createNative("TreeNumber", (arguments, globals, scope) -> {
			final CDestructable tree = arguments.get(0).visit(ObjectJassValueVisitor.<CDestructable>getInstance());
			return IntegerJassValue.of(tree == null ? 0 : (int) tree.getLife());
		});
		this.world.program.getJassNativeManager().createNative("Owner",
				(arguments, globals, scope) -> new HandleJassValue(globals.getHandleType("player"),
						this.world.game.getPlayer(arguments.get(0).visit(IntegerJassValueVisitor.getInstance()))));
		this.world.program.getJassNativeManager().createNative("OwnerNumber",
				(arguments, globals, scope) -> IntegerJassValue
						.of(arguments.get(0).visit(ObjectJassValueVisitor.<CPlayer>getInstance()).getId()));
		this.world.program.getJassNativeManager().createNative("UnitDeath",
				(arguments, globals, scope) -> new HandleJassValue(globals.getHandleType("unitevent"),
						JassGameEventsWar3.EVENT_UNIT_DEATH));
		new SmashJassParser(new StringReader(TOLD + String.join("\n", script) + "\n")).scanAndParse("test.j",
				this.world.program);
		this.world.program.initialize();
		this.start = CTimer.currentTime(this.world.game);
		final GlobalScope globals = this.world.program.getGlobalScope();
		globals.runThreadUntilSleep(globals.createThread("main", Collections.emptyList(), TriggerExecutionScope.EMPTY));
	}

	private double now() {
		return CTimer.currentTime(this.world.game) - this.start;
	}

	private void note(final String name, final double value) {
		this.names.add(name);
		this.values.add(value);
	}

	/** Lets that many seconds of the game pass. */
	TimedScript run(final double seconds) {
		final long steps = Math.round(seconds / WarsmashConstants.SIMULATION_STEP_TIME);
		for (long i = 0; i < steps; i++) {
			this.world.game.update();
		}
		return this;
	}

	/** All that was given to Say so far, in one line. */
	String said() {
		return this.said.toString();
	}

	/** The times of each Mark and the values of each Number and Length of this name so far. */
	double[] noted(final String name) {
		final List<Double> found = new ArrayList<>();
		for (int i = 0; i < this.names.size(); i++) {
			if (this.names.get(i).equals(name)) {
				found.add(this.values.get(i));
			}
		}
		return found.stream().mapToDouble(Double::doubleValue).toArray();
	}
}
