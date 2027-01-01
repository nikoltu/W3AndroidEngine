package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.save.PickupWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.ReplayPlayback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;

/**
 * The player leads units of their own, of a computer ally that leads them as well, and of a neutral player, while the
 * control is given, taken back, and switched between shared and advanced in the middle of an order.
 */
class PlayedSharedByChanceTest {
	private static final int SEEDS = 200;
	private static final int ACTS = 150;
	private static final int ALLY = 1;
	private static final int PASSIVE = 15;

	@TempDir
	Path saves;

	private final Set<String> reached = new TreeSet<>();

	private enum Kind {
		PLAYED, LOADED, REPLAY, OBSERVER
	}

	/** The units of the three players, some of them on their way. */
	private static PickupWorld world(final Random random) throws IOException {
		final PickupWorld world = PlayedCard.world();
		final CSimulation game = world.game();
		game.getPlayer(ALLY).setController(CMapControl.COMPUTER);
		for (final int other : new int[] { ALLY, PASSIVE }) {
			game.getPlayer(0).setAlliance(other, CAllianceType.PASSIVE, true);
			game.getPlayer(other).setAlliance(0, CAllianceType.PASSIVE, true);
			game.getPlayer(other).setAlliance(0, CAllianceType.SHARED_CONTROL, true);
			game.getPlayer(other).setGold(5000);
			game.getPlayer(other).setLumber(5000);
		}
		int row = 0;
		for (final int player : new int[] { 0, ALLY, PASSIVE }) {
			int place = 0;
			for (final String type : new String[] { "Xh02", "xs02", "xw04", "xf04", "xb03" }) {
				final CUnit unit = world.unit(type, player, 600 + (place++ * 180), 550 + (row * 130));
				final CAbilityMove move = unit.getFirstAbilityOfType(CAbilityMove.class);
				if ((move != null) && random.nextBoolean()) {
					new CPlayerUnitOrderExecutor(game, player).issuePointOrder(unit.getHandleId(), move.getHandleId(),
							OrderIds.move, 600 + random.nextInt(800), 450 + random.nextInt(400), false);
				}
			}
			row++;
		}
		world.steps(10);
		return world;
	}

	private final class Play {
		private final PlayedCard card;
		private final MeleeUI ui;
		private final CSimulation game;
		private final Random random;
		private final List<RenderUnit> units = new ArrayList<>();
		private final List<String> done = new ArrayList<>();
		private String wrong = "";
		private boolean changed;
		private final Kind kind;

		private Play(final PlayedCard card, final int seed, final Kind kind) {
			this.kind = kind;
			this.card = card;
			this.ui = card.ui;
			this.game = card.world.game();
			this.random = new Random(seed);
			TestObjects.set(card.stage.viewer, "units", this.units);
			TestObjects.set(card.stage.viewer.worldScene.camera, "rect",
					new Rectangle(0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight()));
			TestObjects.set(card.stage.viewer.worldScene, "covered", new Rectangle());
			TestObjects.set(this.ui.minimapPanel, "pingScene", card.stage.viewer.worldScene);
			card.grid();
			for (final CUnit unit : new ArrayList<>(this.game.getUnits())) {
				this.units.add(card.shown(unit));
			}
			if (kind == Kind.REPLAY) {
				TestObjects.set(card.stage.viewer, "replaySession", TestObjects.allocate(ReplayPlayback.class));
			}
			else if (kind == Kind.OBSERVER) {
				// An observer has no units and nobody shares any.
				TestObjects.set(this.game.getPlayer(0), "observer", true);
				this.game.getPlayer(ALLY).setAlliance(0, CAllianceType.SHARED_CONTROL, false);
				this.game.getPlayer(PASSIVE).setAlliance(0, CAllianceType.SHARED_CONTROL, false);
				for (final RenderUnit unit : this.units) {
					if (unit.getSimulationUnit().getPlayerIndex() == 0) {
						unit.getSimulationUnit().changeOwner(this.game, ALLY, true);
					}
				}
			}
			final Object takesOrders = kind == Kind.REPLAY ? TestObjects.allocate(type("replay.ReplayViewerCommands"))
					: card.orders;
			TestObjects.set(this.ui, "unitOrderListener", Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[] { CPlayerUnitOrderListener.class }, (proxy, method, arguments) -> {
						if (method.getName().startsWith("issue") && (arguments[0] instanceof Integer)) {
							given((int) arguments[0], method.getName());
						}
						return method.invoke(takesOrders, arguments);
					}));
			step(1);
		}

		private boolean mine(final CUnit unit) {
			return (unit.getPlayerIndex() == 0)
					|| this.game.getPlayer(unit.getPlayerIndex()).hasAlliance(0, CAllianceType.SHARED_CONTROL);
		}

		private void given(final int handle, final String order) {
			if (this.kind == Kind.OBSERVER) {
				this.wrong = order + " by one who watches";
			}
			final CUnit unit = this.game.getUnit(handle);
			if (unit == null) {
				return;
			}
			if (!mine(unit) && !this.changed && (this.ui.selectedUnits.size() == 1)) {
				this.wrong = order + " to a unit of " + unit.getPlayerIndex();
			}
			PlayedSharedByChanceTest.this.reached.add("order of " + unit.getPlayerIndex());
		}

		private void step(final int steps) {
			for (int i = 0; i < steps; i++) {
				this.card.steps(1);
				this.changed = false;
				this.ui.commands.frames().inputsChanged();
				this.ui.infoPanel.updateBuildTimeIndicators();
				this.units.removeIf(unit -> unit.getSimulationUnit().isRemovedFromGame());
				this.card.stage.viewer.things.clear();
				for (final RenderUnit unit : this.units) {
					unit.location[0] = unit.getSimulationUnit().getX();
					unit.location[1] = unit.getSimulationUnit().getY();
					this.card.stage.viewer.things.put(unit, new Vector2(unit.location[0], unit.location[1]));
				}
			}
			final RenderUnit lead = this.ui.selectedUnit;
			if ((lead != null) && ((this.kind == Kind.REPLAY) || (this.kind == Kind.OBSERVER))) {
				PlayedSharedByChanceTest.this.reached.add("a unit is looked at");
			}
			if ((lead != null) && !mine(lead.getSimulationUnit())) {
				PlayedSharedByChanceTest.this.reached.add("looks at " + lead.getSimulationUnit().getPlayerIndex());
				if (!this.card.card().isEmpty()) {
					this.wrong = "buttons of a unit that is not shared: " + this.card.card();
				}
				if (this.ui.activeCommand != null) {
					this.wrong = "a command waits for a unit that is not shared";
				}
			}
		}

		private int owner() {
			return new int[] { 0, ALLY, PASSIVE }[this.random.nextInt(3)];
		}

		private CUnit unit() {
			return this.units.get(this.random.nextInt(this.units.size())).getSimulationUnit();
		}

		/** What the one who watches a replay does with the console, which leaves every unit and its player alone. */
		private String watched(final Supplier<String> act) {
			final String before = orders() + " " + gold();
			final String what = act.get();
			this.card.orders.publishDelayedActions();
			if ((this.kind == Kind.REPLAY) && !(orders() + " " + gold()).equals(before)) {
				this.wrong = "the replay was changed";
			}
			return what;
		}

		private String gold() {
			return this.game.getPlayer(0).getGold() + " " + this.game.getPlayer(ALLY).getGold() + " "
					+ this.game.getPlayer(PASSIVE).getGold();
		}

		private String select() {
			final List<RenderUnit> chosen = new ArrayList<>();
			final int owner = owner();
			for (int i = this.random.nextInt(3); i >= 0; i--) {
				final RenderUnit unit = this.units.get(this.random.nextInt(this.units.size()));
				if (!chosen.contains(unit) && !unit.getSimulationUnit().isDead()
						&& (chosen.isEmpty() || (unit.getSimulationUnit().getPlayerIndex() == owner))) {
					chosen.add(unit);
				}
			}
			this.ui.input.selectUnits(chosen);
			return "select " + chosen.size();
		}

		private String press() {
			final List<CommandCardIcon> buttons = new ArrayList<>();
			for (final CommandCardIcon[] row : this.ui.commandCard) {
				for (final CommandCardIcon icon : row) {
					if (icon.isVisible() && icon.answers()) {
						buttons.add(icon);
					}
				}
			}
			if (buttons.isEmpty()) {
				return "no button";
			}
			final CommandCardIcon button = buttons.get(this.random.nextInt(buttons.size()));
			this.card.press(button);
			return "press " + button.getOrderId();
		}

		private String point() {
			final boolean ground = this.random.nextBoolean();
			final CUnit unit = unit();
			final float[] place = ground ? this.card.pixel(600 + this.random.nextInt(800), 450 + this.random.nextInt(400))
					: this.card.pixel(unit.getX(), unit.getY());
			this.card.stage.fingers.mouse(place, 0);
			this.card.stage.fingers.mouse(place, this.ui.activeCommand != null ? 1 : 2);
			if (this.random.nextInt(3) == 0) {
				this.done.add(share());
			}
			this.card.stage.fingers.mouse(place, 0);
			this.card.stage.fingers.mouseTaken();
			return "point at " + (ground ? "ground" : unit.getTypeId() + " of " + unit.getPlayerIndex());
		}

		/** A switch of the control changes no order that is under way. */
		private String share() {
			if (this.kind == Kind.OBSERVER) {
				return "";
			}
			final int owner = this.random.nextBoolean() ? ALLY : PASSIVE;
			final CAllianceType type = this.random.nextBoolean() ? CAllianceType.SHARED_CONTROL
					: CAllianceType.SHARED_ADVANCED_CONTROL;
			final List<Integer> before = orders();
			final boolean on = this.random.nextInt(3) > 0;
			this.game.getPlayer(owner).setAlliance(0, type, on);
			this.changed = true;
			if (!before.equals(orders())) {
				this.wrong = "an order ended with a switch of the control";
			}
			PlayedSharedByChanceTest.this.reached.add(type + " " + on);
			return type + " of " + owner + " " + on;
		}

		private List<Integer> orders() {
			final List<Integer> orders = new ArrayList<>();
			for (final RenderUnit unit : this.units) {
				orders.add(unit.getSimulationUnit().getCurrentOrderId());
			}
			return orders;
		}

		/** The ally leads its units at the same time. */
		private String allyLeads() {
			final CUnit unit = unit();
			final CAbilityMove move = unit.getFirstAbilityOfType(CAbilityMove.class);
			if ((unit.getPlayerIndex() != ALLY) || (move == null) || unit.isDead()) {
				return "the ally waits";
			}
			new CPlayerUnitOrderExecutor(this.game, ALLY).issuePointOrder(unit.getHandleId(), move.getHandleId(),
					OrderIds.move, 600 + this.random.nextInt(800), 450 + this.random.nextInt(400), false);
			if (unit.getCurrentOrderId() == OrderIds.move) {
				PlayedSharedByChanceTest.this.reached.add("the ally leads");
			}
			return "the ally leads " + unit.getTypeId();
		}

		private String befall() {
			final CUnit unit = unit();
			this.changed = true;
			switch (this.random.nextInt(4)) {
			case 0:
				if (this.units.size() > 8) {
					unit.kill(this.game);
				}
				return "dies " + unit.getTypeId();
			case 1:
				if (!unit.isDead()) {
					unit.changeOwner(this.game, this.kind == Kind.OBSERVER ? ALLY : owner(), true);
				}
				return unit.getTypeId() + " to " + unit.getPlayerIndex();
			default:
				return share();
			}
		}

		private String run() {
			try {
				for (int i = 0; (i < ACTS) && this.wrong.isEmpty(); i++) {
					final int chance = this.random.nextInt(100);
					this.done.add(chance < 15 ? select() : chance < 38 ? watched(this::press) : chance < 62 ? watched(this::point)
							: chance < 70 ? allyLeads() : chance < 80 ? befall() : "step");
					if (this.wrong.isEmpty() && (chance >= 30)) {
						step(1 + (chance >= 80 ? this.random.nextInt(25) : 0));
					}
				}
			}
			catch (final RuntimeException | AssertionError exc) {
				final StringBuilder at = new StringBuilder(exc.toString());
				for (int j = 0; (j < 9) && (j < exc.getStackTrace().length); j++) {
					at.append(" < ").append(exc.getStackTrace()[j].getFileName()).append(':')
							.append(exc.getStackTrace()[j].getLineNumber());
				}
				this.wrong = at.toString();
			}
			return this.wrong.isEmpty() ? "" : this.wrong + " after "
					+ this.done.subList(Math.max(0, this.done.size() - 12), this.done.size());
		}
	}

	private static Class<?> type(final String name) {
		try {
			return Class.forName("com.etheller.warsmash.viewer5.handlers.w3x." + name);
		}
		catch (final ClassNotFoundException exc) {
			throw new AssertionError(exc);
		}
	}

	@Test
	void onlyWhatIsSharedIsLed() throws IOException {
		play(Kind.PLAYED);
		assertTrue(this.reached.containsAll(List.of("order of 0", "order of 1", "order of 15", "looks at 1", "looks at 15",
				"the ally leads", "SHARED_ADVANCED_CONTROL true", "SHARED_ADVANCED_CONTROL false")), this.reached.toString());
	}

	@Test
	void alsoInALoadedGame() throws IOException {
		play(Kind.LOADED);
		assertTrue(this.reached.containsAll(List.of("order of 0", "order of 1", "order of 15")), this.reached.toString());
	}

	@Test
	void whoWatchesAReplayLeadsNobody() throws IOException {
		play(Kind.REPLAY);
		assertTrue(this.reached.contains("a unit is looked at"), this.reached.toString());
	}

	@Test
	void whoObservesAGameLeadsNobody() throws IOException {
		play(Kind.OBSERVER);
		assertTrue(this.reached.contains("a unit is looked at"), this.reached.toString());
	}

	private void play(final Kind kind) throws IOException {
		final List<String> faults = new ArrayList<>();
		for (int seed = 0; seed < SEEDS; seed++) {
			PickupWorld world = world(new Random(seed));
			if (kind == Kind.LOADED) {
				world = world.savedAndLoaded();
			}
			try (PlayedCard card = new PlayedCard(this.saves, TouchLayout.CLASSIC, world)) {
				final String fault = new Play(card, seed, kind).run();
				if (!fault.isEmpty()) {
					faults.add(seed + ": " + fault);
				}
			}
		}
		System.out.println("REACHED " + kind + " " + this.reached);
		assertEquals("", String.join("\n", faults));
	}
}
