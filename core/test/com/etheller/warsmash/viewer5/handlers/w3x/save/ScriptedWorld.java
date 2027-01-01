package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;

/** A small game of made-up data with a map script, for tests of other packages. */
public final class ScriptedWorld implements AutoCloseable {
	/** The data of the game, as the lines of its tables. */
	public static class Data {
		public String units = "";
		public String items = "";
		public String abilities = "";
		public String upgrades = "";
		public String misc = "";
		/** What the script declares and does; its main runs in the first step. */
		public String script = "";
	}

	/** The common lines of a unit that walks and fights. */
	public static final String FIGHTER = OldSaveWorld.FIGHTER;
	private final ContinuedGame story;
	private final List<String> said = new ArrayList<>();

	public ScriptedWorld(final Data data) throws IOException {
		this.story = new ContinuedGame(new ContinuedGame.Story() {
			@Override
			String units() {
				return data.units;
			}

			@Override
			String items() {
				return data.items;
			}

			@Override
			String abilities() {
				return data.abilities;
			}

			@Override
			String upgrades() {
				return data.upgrades;
			}

			@Override
			String misc() {
				return data.misc;
			}

			@Override
			String script() {
				return data.script;
			}

			@Override
			void whileSaid(final String what, final ContinuedGame game) {
				ScriptedWorld.this.said.add(what);
			}
		});
		this.story.playTo(2);
	}

	public CSimulation game() {
		return this.story.game;
	}

	/** What the script has said since this was last asked. */
	public List<String> said() {
		final List<String> lines = new ArrayList<>(this.said);
		this.said.clear();
		return lines;
	}

	public CPlayerUnitOrderListener orders(final int player) {
		return new CPlayerUnitOrderExecutor(game(), player);
	}

	public CUnit unit(final String type, final int player, final float x, final float y) {
		return this.story.place(type, player, x, y);
	}

	public CItem item(final String type, final float x, final float y) {
		return game().createItem(War3ID.fromString(type), x, y);
	}

	public void steps(final int steps) {
		this.story.playTo(game().getGameTurnTick() + steps);
	}

	public static int id(final String id) {
		return War3ID.fromString(id).getValue();
	}

	/** Calls a native the script has declared. */
	public JassValue call(final String name, final Object... arguments) {
		final Object[] values = arguments.clone();
		for (int i = 0; i < values.length; i++) {
			if (values[i] instanceof CPlayerState) {
				values[i] = handle("playerstate", values[i]);
			}
			else if (values[i] instanceof CAllianceType) {
				values[i] = handle("alliancetype", values[i]);
			}
		}
		return this.story.call(name, values);
	}

	private HandleJassValue handle(final String type, final Object value) {
		return new HandleJassValue(game().getGlobalScope().getHandleType(type), value);
	}

	public boolean flag(final String name, final Object... arguments) {
		return ((BooleanJassValue) call(name, arguments)).getValue();
	}

	public int integer(final String name, final Object... arguments) {
		return call(name, arguments).visit(IntegerJassValueVisitor.getInstance());
	}

	public float real(final String name, final Object... arguments) {
		return call(name, arguments).visit(RealJassValueVisitor.getInstance()).floatValue();
	}

	@Override
	public void close() {
		this.story.close();
	}
}
