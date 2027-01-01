package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input.Keys;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.GameCameraManager;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;

import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandErrorListener;

/** The keys that jump to what happened and to who stands idle, while units are hurt, come, go and change hands. */
class PlayedAlertsTest {
	private static final int SEEDS = 200;
	private static final int ACTS = 150;
	private static final Rectangle BOUNDS = new Rectangle(0, 0, 4000, 4000);

	@TempDir
	Path saves;

	private final Set<String> reached = new TreeSet<>();

	private final class Play {
		private final PlayedCard card;
		private final MeleeUI ui;
		private final CSimulation game;
		private final Random random;
		private final Vector3 eye;
		private final List<RenderUnit> units = new ArrayList<>();
		private final List<float[]> places = new ArrayList<>();
		private final List<String> done = new ArrayList<>();
		private String wrong = "";

		private Play(final PlayedCard card, final int seed) {
			this.card = card;
			this.ui = card.ui;
			this.game = card.world.game();
			this.random = new Random(seed);
			final GameCameraManager camera = this.ui.getCameraManager();
			this.eye = camera.target;
			card.jumpPlaces();
			TestObjects.set(camera, "cameraBounds", BOUNDS);
			TestObjects.set(card.stage.viewer.worldScene.camera, "rect",
					new Rectangle(0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight()));
			TestObjects.set(card.stage.viewer, "units", this.units);
			TestObjects.set(this.ui.minimapPanel, "pingScene", card.stage.viewer.worldScene);
			card.grid();
			final Object before = TestObjects.get(this.game, "commandErrorListener");
			TestObjects.set(this.game, "commandErrorListener", Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[] { CommandErrorListener.class }, (proxy, method, arguments) -> {
						if (method.getName().equals("noteAlertPosition")) {
							note((int) arguments[0], (float) arguments[1], (float) arguments[2]);
							return null;
						}
						return method.invoke(before, arguments);
					}));
			for (int i = 0; i < 3; i++) {
				this.units.add(card.seen("xp01", 0, 600 + (i * 300), 700));
			}
			this.units.add(card.seen("Xh02", 0, 2000, 2000));
			this.units.add(card.seen("xb05", 0, 3000, 800));
			this.units.add(card.seen("xb05", 0, 3000, 2600));
			this.units.add(card.seen("xf04", 1, 2600, 2600));
			step(2);
		}

		private void note(final int player, final float x, final float y) {
			if (player == 0) {
				this.places.add(new float[] { x, y });
				PlayedAlertsTest.this.reached.add("finished");
			}
			this.ui.noteAlertPosition(player, x, y);
		}

		private void step(final int steps) {
			for (int i = 0; i < steps; i++) {
				this.card.steps(1);
				this.units.removeIf(unit -> unit.getSimulationUnit().isRemovedFromGame());
				for (final RenderUnit unit : this.units) {
					unit.location[0] = unit.getSimulationUnit().getX();
					unit.location[1] = unit.getSimulationUnit().getY();
				}
				this.ui.commands.frames().inputsChanged();
				this.ui.groups.updateIdleWorkers();
				this.ui.infoPanel.updateBuildTimeIndicators();
			}
		}

		private CUnit unit() {
			return this.units.get(this.random.nextInt(this.units.size())).getSimulationUnit();
		}

		private boolean idle(final CUnit unit) {
			return !unit.isDead() && !unit.isHidden() && !unit.isRemovedFromGame() && (unit.getPlayerIndex() == 0)
					&& unit.getTypeId().toString().equals("xp01") && (unit.getCurrentBehavior() == unit.getStopBehavior());
		}

		private boolean looksAt(final float x, final float y) {
			return (Math.abs(this.eye.x - within(x)) < 1) && (Math.abs(this.eye.y - within(y)) < 1);
		}

		private float within(final float value) {
			return Math.max(0, Math.min(4000, value));
		}

		private String space(final int presses) {
			for (int i = 0; i < presses; i++) {
				final float x = this.eye.x;
				final float y = this.eye.y;
				this.ui.keyDown(Keys.SPACE);
				if (this.places.isEmpty()) {
					if ((x != this.eye.x) || (y != this.eye.y)) {
						this.wrong = "space jumped to nowhere";
					}
					continue;
				}
				final int known = Math.min(8, this.places.size());
				final float[] place = this.places.get(this.places.size() - 1 - (i % known));
				if (!looksAt(place[0], place[1])) {
					this.wrong = "press " + i + " of space looks at " + this.eye + " and not at " + Arrays.toString(place);
				}
				PlayedAlertsTest.this.reached.add(i == 0 ? "space" : "space again");
			}
			// A later press begins at the newest again.
			TestObjects.set(TestObjects.get(this.ui.getCameraManager(), "quickPositions"), "stepping", false);
			return "space " + presses;
		}

		private String worker() {
			final List<CUnit> idle = new ArrayList<>();
			for (final RenderUnit unit : this.units) {
				if (idle(unit.getSimulationUnit())) {
					idle.add(unit.getSimulationUnit());
				}
			}
			this.ui.keyDown(Keys.F8);
			if (!idle.isEmpty()) {
				PlayedAlertsTest.this.reached.add("idle " + idle.size());
				final CUnit chosen = this.ui.selectedUnits.size() == 1 ? this.ui.selectedUnit.getSimulationUnit() : null;
				if (!idle.contains(chosen) || !looksAt(chosen.getX(), chosen.getY())) {
					this.wrong = "F8 chose " + (chosen == null ? null : chosen.getTypeId()) + " of " + idle.size() + " idle, one of them " + idle.contains(chosen) + ", and looks at " + this.eye;
				}
			}
			return "F8";
		}

		private String hall() {
			final boolean any = this.units.stream().map(RenderUnit::getSimulationUnit).anyMatch(this::hallOfPlayer);
			final float x = this.eye.x;
			this.ui.keyDown(Keys.BACKSPACE);
			final boolean there = this.units.stream().map(RenderUnit::getSimulationUnit)
					.anyMatch(unit -> hallOfPlayer(unit) && looksAt(unit.getX(), unit.getY()));
			if (any ? !there : x != this.eye.x) {
				this.wrong = "backspace looks at " + this.eye;
			}
			PlayedAlertsTest.this.reached.add(any ? "hall" : "no hall");
			return "backspace";
		}

		private boolean hallOfPlayer(final CUnit unit) {
			return unit.getTypeId().toString().equals("xb05") && !unit.isDead() && !unit.isHidden()
					&& !unit.isRemovedFromGame() && (unit.getPlayerIndex() == 0);
		}

		private String hurt() {
			final CUnit unit = unit();
			final CUnit by = unit();
			final int before = count();
			this.ui.minimapPanel.unitAttacked(unit, by);
			if (count() != before) {
				this.places.add(new float[] { unit.getX(), unit.getY() });
				PlayedAlertsTest.this.reached.add("attacked");
				if ((unit.getPlayerIndex() == by.getPlayerIndex())) {
					this.wrong = "an alert for a friend's blow";
				}
			}
			return "hurt " + unit.getTypeId();
		}

		/** Places ever noted, as the number of the newest one tells. */
		private int count() {
			return (int) TestObjects.get(TestObjects.get(this.ui.getCameraManager(), "quickPositions"), "newest");
		}

		private String befall() {
			if (this.units.size() < 3) {
				this.units.add(this.card.seen("xp01", 0, 1500, 1500));
			}
			final int index = this.random.nextInt(this.units.size());
			final CUnit unit = this.units.get(index).getSimulationUnit();
			switch (this.random.nextInt(7)) {
			case 0:
				unit.kill(this.game);
				return "dies " + unit.getTypeId();
			case 1:
				this.game.removeUnit(unit);
				this.ui.removedUnit(unit);
				return "goes " + unit.getTypeId();
			case 2:
				unit.setHidden(!unit.isHidden());
				return "hides " + unit.getTypeId();
			case 3:
				if (!unit.isDead()) {
					unit.changeOwner(this.game, 1 - unit.getPlayerIndex(), true);
				}
				return "changes hands " + unit.getTypeId();
			case 4:
				this.units.add(this.card.seen("xp01", 0, this.random.nextInt(4600) - 300, this.random.nextInt(4600) - 300));
				return "comes";
			case 5:
				this.game.getPlayer(1).setAlliance(0, CAllianceType.SHARED_CONTROL, this.random.nextBoolean());
				return "shares";
			default:
				this.game.unitConstructFinishEvent(unit);
				return "built " + unit.getTypeId();
			}
		}

		private String walk() {
			final CUnit unit = unit();
			final CAbilityMove move = unit.getFirstAbilityOfType(CAbilityMove.class);
			if ((move == null) || unit.isDead() || unit.isRemovedFromGame()) {
				return "nobody walks";
			}
			this.card.orders.issuePointOrder(unit.getHandleId(), move.getHandleId(), OrderIds.move,
					this.random.nextInt(4000), this.random.nextInt(4000), false);
			return "walk";
		}

		private String run() {
			try {
				for (int i = 0; (i < ACTS) && this.wrong.isEmpty(); i++) {
					final int chance = this.random.nextInt(100);
					this.done.add(chance < 15 ? space(1 + this.random.nextInt(10)) : chance < 27 ? worker()
							: chance < 35 ? hall() : chance < 55 ? hurt() : chance < 70 ? befall() : chance < 80 ? walk() : "step");
					if (this.wrong.isEmpty()) {
						step(1 + (chance >= 80 ? this.random.nextInt(40) : 0));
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

	@Test
	void theKeysJumpToWhatIsThere() throws IOException {
		final List<String> faults = new ArrayList<>();
		for (int seed = 0; seed < SEEDS; seed++) {
			try (PlayedCard card = new PlayedCard(this.saves)) {
				final String fault = new Play(card, seed).run();
				if (!fault.isEmpty()) {
					faults.add(seed + ": " + fault);
				}
			}
		}
		System.out.println("REACHED " + this.reached);
		assertEquals("", String.join("\n", faults));
		assertTrue(this.reached.containsAll(List.of("attacked", "finished", "space", "space again", "idle 1", "idle 3", "hall",
				"no hall")), this.reached.toString());
	}
}
