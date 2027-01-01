package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;

/**
 * Clicks, boxes, double clicks, Ctrl, Shift, Tab and the groups in any order while the units die, board, hide, change
 * form and sides. The console shows one of the chosen, each of them stands in the world and has its circle.
 */
class PlayedSelectionsByChanceTest {
	private static final int SEEDS = 200;
	private static final int ACTS = 120;
	private static final int LEFT = 1;
	private static final String[] TYPES = { "xf04", "xf04", "xf04", "xf04", "xs02", "xs02", "xw02", "Xh01", "xt01",
			"xb02", "xb03" };

	@TempDir
	Path saves;

	private final Set<String> reached = new TreeSet<>();

	private final class Play {
		private final PlayedCard card;
		private final MeleeUI ui;
		private final Random random;
		private final CSimulation game;
		private final List<RenderUnit> units = new ArrayList<>();
		private final List<String> done = new ArrayList<>();

		private Play(final PlayedCard card, final int seed) {
			this.card = card;
			this.ui = card.ui;
			this.random = new Random(seed);
			this.game = card.world.game();
			card.grid();
			// Nobody fights, so nothing but the acts themselves ends a unit.
			this.game.getPlayer(0).setAlliance(1, CAllianceType.PASSIVE, true);
			this.game.getPlayer(1).setAlliance(0, CAllianceType.PASSIVE, true);
			card.stage.viewer.things.clear();
			TestObjects.set(card.stage.viewer.worldScene.camera, "rect",
					new Rectangle(0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight()));
			TestObjects.set(card.stage.viewer.worldScene, "covered", new Rectangle());
			for (int i = 0; i < 36; i++) {
				final RenderUnit unit = card.seen(TYPES[this.random.nextInt(TYPES.length)], i < 30 ? 0 : 1,
						400 + ((i % 9) * 110), 550 + ((i / 9) * 110));
				if (i == 5) {
					unit.getSimulationUnit().makeIllusion(this.game, 1, 1, War3ID.fromString("BIil"));
				}
				this.units.add(unit);
			}
		}

		private boolean isThere(final RenderUnit unit) {
			final CUnit there = unit.getSimulationUnit();
			return !there.isDead() && !there.isRemovedFromGame() && !there.isRemovalPending() && !there.isHidden();
		}

		private RenderUnit any() {
			final List<RenderUnit> there = new ArrayList<>(this.units);
			there.removeIf(unit -> !isThere(unit));
			return there.isEmpty() ? null : there.get(this.random.nextInt(there.size()));
		}

		private void mouse(final float x, final float y, final int buttons) {
			this.card.stage.fingers.mouse(this.card.pixel(x, y), buttons);
		}

		private void click(final RenderUnit unit) {
			mouse(unit.getX(), unit.getY(), 0);
			mouse(unit.getX(), unit.getY(), LEFT);
			mouse(unit.getX(), unit.getY(), 0);
		}

		/** The frame draws and picks only who is there. */
		private void see() {
			for (final RenderUnit unit : this.units) {
				if (isThere(unit)) {
					this.card.stage.viewer.things.put(unit, new Vector2(unit.getX(), unit.getY()));
				}
				else {
					this.card.stage.viewer.things.remove(unit);
				}
			}
		}

		private String act() {
			see();
			this.card.shift = this.random.nextInt(4) == 0;
			this.card.control = this.random.nextInt(6) == 0;
			final int chance = this.random.nextInt(100);
			final RenderUnit unit = any();
			if (unit == null) {
				return "nothing";
			}
			final String keys = (this.card.shift ? " shift" : "") + (this.card.control ? " ctrl" : "");
			if (chance < 15) {
				click(unit);
				if (this.random.nextInt(3) == 0) {
					click(unit);
					return "double " + unit.getSimulationUnit().getTypeId() + keys;
				}
				return "click " + unit.getSimulationUnit().getTypeId() + keys;
			}
			if (chance < 27) {
				final float x = 350 + this.random.nextInt(900);
				final float y = 500 + this.random.nextInt(400);
				mouse(x, y, 0);
				mouse(x, y, LEFT);
				mouse(1450, 950, LEFT);
				final String meanwhile = this.random.nextInt(4) == 0 ? befall(unit) : "";
				see();
				mouse(350 + this.random.nextInt(900), 500 + this.random.nextInt(400), LEFT);
				mouse(350 + this.random.nextInt(900), 500 + this.random.nextInt(400), 0);
				return "box " + meanwhile + keys;
			}
			if (chance < 50) {
				final int group = 1 + this.random.nextInt(3);
				this.ui.keyDown(Input.Keys.NUM_0 + group);
				this.ui.keyUp(Input.Keys.NUM_0 + group);
				return "group " + group + keys;
			}
			if (chance < 62) {
				this.ui.keyDown(Input.Keys.TAB);
				this.ui.keyUp(Input.Keys.TAB);
				return "tab" + keys;
			}
			if (chance < 70) {
				final MultiSelectionIcon icon = this.ui.selectedUnitFrames[this.random
						.nextInt(Math.max(1, this.ui.selectedUnits.size()))];
				if (!icon.isVisible()) {
					return "no picture";
				}
				this.ui.input.press(icon);
				final String meanwhile = this.random.nextInt(4) == 0 ? befall(unit) : "";
				this.ui.input.release(icon, icon, Input.Buttons.LEFT);
				return "picture " + meanwhile + keys;
			}
			if (chance < 73) {
				this.card.stage.fingers.pass(1000);
				return "wait";
			}
			return befall((this.random.nextInt(3) == 0) || (this.ui.selectedUnit == null) ? unit
					: this.random.nextBoolean() ? this.ui.selectedUnit
							: this.ui.selectedUnits.get(this.random.nextInt(this.ui.selectedUnits.size())));
		}

		private String befall(final RenderUnit shown) {
			final CUnit unit = shown.getSimulationUnit();
			final String who = " " + unit.getTypeId();
			switch (this.random.nextInt(8)) {
			case 0:
				// A death is told within the step it happens in; what a script does between two steps is not.
				unit.kill(this.game);
				this.card.steps(1);
				return "kill" + who;
			case 1:
				this.game.removeUnit(unit);
				this.ui.removedUnit(unit);
				return "remove" + who;
			case 2:
				unit.changeOwner(this.game, 1 - unit.getPlayerIndex(), true);
				return "give" + who;
			case 3:
				unit.setPaused(!unit.isPaused(), this.game);
				return "pause" + who;
			case 4:
				unit.setHidden(!unit.isHidden());
				return "hide" + who;
			case 5:
			case 6:
				if (unit.isBuilding()) {
					return "nothing";
				}
				if (this.random.nextBoolean()) {
					unit.setTypeId(this.game, War3ID.fromString(this.random.nextBoolean() ? "xs02" : "xf04"), true);
					return "change" + who;
				}
				for (final RenderUnit other : this.units) {
					final CUnit transport = other.getSimulationUnit();
					if (isThere(other) && transport.getTypeId().toString().equals("xt01")
							&& (transport.getPlayerIndex() == unit.getPlayerIndex()) && (transport != unit)) {
						transport.setPointAndCheckUnstuck(unit.getX() + 60, unit.getY(), this.game);
						for (final CAbility ability : transport.getAbilities()) {
							if (ability.getAlias().toString().equals("Aloa")) {
								this.card.orders.issueTargetOrder(transport.getHandleId(), ability.getHandleId(),
										OrderIds.load, unit.getHandleId(), false);
							}
						}
						return "board" + who;
					}
				}
				return "nothing";
			default:
				for (final RenderUnit other : this.units) {
					if (other.getSimulationUnit().isHidden() && !other.getSimulationUnit().isLoaded()
							&& !other.getSimulationUnit().isRemovalPending()) {
						other.getSimulationUnit().setHidden(false);
					}
				}
				return "show all";
			}
		}

		private String fault() {
			final List<RenderUnit> chosen = this.ui.selectedUnits;
			if (chosen.size() > 12) {
				PlayedSelectionsByChanceTest.this.reached.add("many");
			}
			if (chosen.isEmpty() != (this.ui.selectedUnit == null)) {
				return "chosen " + chosen.size() + " shown " + this.ui.selectedUnit;
			}
			if (!chosen.isEmpty() && !chosen.contains(this.ui.selectedUnit)) {
				return "the shown unit is not one of the chosen";
			}
			if ((new HashSet<>(chosen).size() != chosen.size()) || (chosen.size() > WarsmashConstants.MAX_SELECTION_SIZE)) {
				return "chosen twice or too many: " + chosen.size();
			}
			for (final RenderUnit unit : chosen) {
				final CUnit there = unit.getSimulationUnit();
				if (there.isDead() || there.isRemovedFromGame() || there.isRemovalPending()) {
					return "a unit that is gone is chosen: " + there.getTypeId();
				}
				if (there.isLoaded()) {
					return "a passenger is chosen: " + there.getTypeId();
				}
				if (there.isHidden() && (there.getPlayerIndex() != 0)) {
					return "a hidden unit of another is chosen: " + there.getTypeId();
				}
				if (there.isIllusion()) {
					PlayedSelectionsByChanceTest.this.reached.add("illusion");
				}
			}
			final List<?> circles = this.card.stage.viewer.chosen;
			if ((circles.size() != chosen.size()) || !new HashSet<>(circles).equals(new HashSet<>(chosen))) {
				return "circles " + circles.size() + " chosen " + chosen.size();
			}
			return "";
		}

		private String run() {
			this.ui.input.selectUnit(null);
			this.card.stage.viewer.chosen.clear();
			this.card.steps(1);
			for (int i = 0; i < ACTS; i++) {
				try {
					this.done.add(act());
					if (this.random.nextBoolean()) {
						this.card.steps(1 + this.random.nextInt(6));
						this.done.add("step");
						this.ui.infoPanel.updateBuildTimeIndicators();
						final String fault = fault();
						if (!fault.isEmpty()) {
							return fault + told();
						}
					}
				}
				catch (final RuntimeException | AssertionError exc) {
					final StringBuilder at = new StringBuilder(exc.toString());
					for (int j = 0; (j < 8) && (j < exc.getStackTrace().length); j++) {
						at.append(" < ").append(exc.getStackTrace()[j].getFileName()).append(':')
								.append(exc.getStackTrace()[j].getLineNumber());
					}
					return at + told();
				}
			}
			return "";
		}

		private String told() {
			return " after " + this.done.subList(Math.max(0, this.done.size() - 14), this.done.size());
		}
	}

	@Test
	void theConsoleShowsOneOfTheChosenAndTheyAreThere() throws IOException {
		final List<String> faults = new ArrayList<>();
		for (int seed = 0; seed < SEEDS; seed++) {
			try (PlayedCard card = new PlayedCard(this.saves)) {
				final String fault = new Play(card, seed).run();
				if (!fault.isEmpty()) {
					faults.add(seed + ": " + fault);
				}
			}
		}
		assertEquals("", String.join("\n", faults));
		assertEquals("[illusion, many]", this.reached.toString());
	}
}
