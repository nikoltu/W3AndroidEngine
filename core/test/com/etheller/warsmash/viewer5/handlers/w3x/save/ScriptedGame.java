package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.IOException;
import java.util.List;

import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/** A {@link ContinuedGame} of made-up data and a script, for the tests of other packages. */
public final class ScriptedGame implements AutoCloseable {
	/** The fields every fighting unit of the made-up data has; what a type gives after them counts. */
	public static final String FIGHTER = OldSaveWorld.FIGHTER;
	/** Steps in a second of the game. */
	public static final int SECOND = 20;

	/** The tables and the script of a map. */
	public static final class Data {
		private String units = "";
		private String items = "";
		private String abilities = "";
		private String upgrades = "";
		private String script = "";

		public Data units(final String... lines) {
			this.units = String.join("\n", lines);
			return this;
		}

		public Data items(final String... lines) {
			this.items = String.join("\n", lines);
			return this;
		}

		public Data abilities(final String... lines) {
			this.abilities = String.join("\n", lines);
			return this;
		}

		public Data upgrades(final String... lines) {
			this.upgrades = String.join("\n", lines);
			return this;
		}

		/** Comes after the types and natives of {@link ContinuedGame#SCRIPT}, which has "Say". */
		public Data script(final String... lines) {
			this.script = String.join("\n", lines) + "\n";
			return this;
		}
	}

	private static final class Map extends ContinuedGame.Story {
		private final Data data;

		private Map(final Data data) {
			this.data = data;
		}

		@Override
		String units() {
			return this.data.units;
		}

		@Override
		String items() {
			return this.data.items;
		}

		@Override
		String abilities() {
			return this.data.abilities;
		}

		@Override
		String upgrades() {
			return this.data.upgrades;
		}

		@Override
		String script() {
			return this.data.script;
		}

		@Override
		boolean needsDescribedSpells() {
			return !this.data.abilities.isEmpty();
		}
	}

	private final ContinuedGame game;
	public final CSimulation simulation;

	public ScriptedGame(final Data data) throws IOException {
		this.game = new ContinuedGame(new Map(data));
		this.simulation = this.game.game;
	}

	/** Runs to the end of the step with that number; the main of the script runs in the first. */
	public void playTo(final int step) {
		this.game.playTo(step);
	}

	public void step(final int steps) {
		playTo(this.simulation.getGameTurnTick() + steps);
	}

	/** Calls a native the script declares. */
	public JassValue call(final String name, final Object... arguments) {
		return this.game.call(name, arguments);
	}

	/** What the script said, each with its step. */
	public List<String> said() {
		return this.game.said;
	}

	/** Made as a script makes it: it counts and it eats. */
	public CUnit unit(final String type, final int player, final float x, final float y) {
		return this.simulation.createUnitSimple(War3ID.fromString(type), player, x, y, 270);
	}

	@Override
	public void close() {
		this.game.close();
	}
}
