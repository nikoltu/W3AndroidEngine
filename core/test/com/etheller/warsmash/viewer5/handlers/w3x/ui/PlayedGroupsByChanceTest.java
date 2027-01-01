package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;

/**
 * Groups set, added to, called and called twice by their keys and by the buttons of the touch bar, and Tab through
 * their kinds, while the units die, are taken over, board and change form and heroes rise again: a group gives who was
 * put in it and can still be commanded, and Tab comes to each kind once in the order of the group panel.
 */
class PlayedGroupsByChanceTest {
	private static final int SEEDS = 150;
	private static final int ACTS = 150;
	private static final String[] TYPES = { "xf04", "xf04", "xf04", "xs02", "xs02", "Xh01", "Xh02", "xt01", "xw02" };

	@TempDir
	Path saves;

	private final Set<String> reached = new TreeSet<>();

	private final class Play {
		private final PlayedCard card;
		private final MeleeUI ui;
		private final Random random;
		private final CSimulation game;
		private final List<RenderUnit> units = new ArrayList<>();
		private final List<List<RenderUnit>> groups = new ArrayList<>();
		private final List<String> done = new ArrayList<>();

		private Play(final PlayedCard card, final int seed) {
			this.card = card;
			this.ui = card.ui;
			this.random = new Random(seed);
			this.game = card.world.game();
			card.grid();
			this.game.getPlayer(0).setAlliance(1, CAllianceType.PASSIVE, true);
			this.game.getPlayer(1).setAlliance(0, CAllianceType.PASSIVE, true);
			card.stage.viewer.things.clear();
			TestObjects.set(card.stage.viewer.worldScene.camera, "rect",
					new Rectangle(0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight()));
			TestObjects.set(card.stage.viewer.worldScene, "covered", new Rectangle());
			for (int i = 0; i < 16; i++) {
				this.units.add(card.seen(TYPES[this.random.nextInt(TYPES.length)], 0, 400 + ((i % 8) * 110),
						550 + ((i / 8) * 110)));
			}
			for (int i = 0; i < 10; i++) {
				this.groups.add(new ArrayList<>());
			}
		}

		private boolean commanded(final RenderUnit shown) {
			final CUnit unit = shown.getSimulationUnit();
			return !unit.isDead() && !unit.isRemovedFromGame() && !unit.isRemovalPending() && !unit.isLoaded()
					&& (unit.getPlayerIndex() == 0);
		}

		private void key(final int key) {
			this.ui.keyDown(key);
			this.ui.keyUp(key);
		}

		private int slot(final int group) {
			for (int slot = 0; slot < ControlGroupBar.SLOT_COUNT; slot++) {
				if (ControlGroupBar.groupOfSlot(slot) == group) {
					return slot;
				}
			}
			throw new AssertionError(group);
		}

		private String act() {
			final int group = 1 + this.random.nextInt(3);
			final boolean bar = this.random.nextBoolean();
			final List<RenderUnit> members = this.groups.get(group);
			switch (this.random.nextInt(7)) {
			case 0: {
				final List<RenderUnit> chosen = new ArrayList<>(this.units);
				chosen.removeIf(unit -> !commanded(unit) || this.random.nextBoolean());
				this.ui.input.selectWidgets(new ArrayList<RenderWidget>(chosen));
				return "chosen " + chosen.size();
			}
			case 1:
				if (bar) {
					this.ui.assignControlGroupSlot(slot(group), false);
				}
				else {
					this.card.control = true;
					key(Input.Keys.NUM_0 + group);
					this.card.control = false;
				}
				members.clear();
				members.addAll(this.ui.selectedUnits);
				members.removeIf(unit -> unit.getSimulationUnit().getPlayerIndex() != 0);
				return "set " + group;
			case 2:
				if (bar) {
					this.ui.assignControlGroupSlot(slot(group), true);
				}
				else {
					this.card.shift = true;
					key(Input.Keys.NUM_0 + group);
					this.card.shift = false;
				}
				for (final RenderUnit unit : this.ui.selectedUnits) {
					if (!members.contains(unit) && (unit.getSimulationUnit().getPlayerIndex() == 0)) {
						members.add(unit);
					}
				}
				return "add " + group;
			case 3: {
				members.removeIf(unit -> unit.getSimulationUnit().isDead() || unit.getSimulationUnit().isRemovedFromGame()
						|| unit.getSimulationUnit().isRemovalPending());
				final Set<RenderUnit> there = new HashSet<>(members);
				there.removeIf(unit -> !commanded(unit));
				final List<RenderUnit> before = new ArrayList<>(this.ui.selectedUnits);
				if (bar) {
					this.ui.selectControlGroupSlot(slot(group));
				}
				else {
					key(Input.Keys.NUM_0 + group);
				}
				final Set<RenderUnit> called = new HashSet<>(this.ui.selectedUnits);
				if (there.isEmpty()) {
					check(before.equals(this.ui.selectedUnits), "an empty group changed the selection");
				}
				else {
					check(called.equals(there), "called " + called.size() + " of " + there.size());
				}
				if (!there.isEmpty()) {
					check(this.ui.selectedUnits.get(0) == this.ui.selectedUnit, "another than the first leads");
				}
				return "call " + group;
			}
			case 4:
				return tab();
			default:
				return befall(this.units.get(this.random.nextInt(this.units.size())).getSimulationUnit());
			}
		}

		/** Tab comes to each kind of the selection once before it starts again. */
		private String tab() {
			if (this.ui.selectedUnits.size() < 2) {
				return "no tab";
			}
			final Set<War3ID> kinds = new LinkedHashSet<>();
			for (final RenderUnit unit : this.ui.selectedUnits) {
				kinds.add(unit.getSimulationUnit().getTypeId());
			}
			final List<War3ID> shown = new ArrayList<>();
			this.card.shift = this.random.nextInt(3) == 0;
			for (int i = 0; i < kinds.size(); i++) {
				key(Input.Keys.TAB);
				this.card.steps(1);
				check(this.ui.commands.frameState(true).activeUnit == this.ui.selectedUnit.getSimulationUnit()
						.getHandleId(), "the card is another's");
				shown.add(this.ui.selectedUnit.getSimulationUnit().getTypeId());
			}
			this.card.shift = false;
			check(new HashSet<>(shown).size() == shown.size(), "tab " + shown + " of " + kinds);
			return "tab " + kinds.size();
		}

		private String befall(final CUnit unit) {
			final String who = " " + unit.getTypeId();
			if (unit.isDead()) {
				if (unit.isHero()) {
					unit.reviveHeroAtPoint(this.game, 800, 800, false);
					return "revive" + who;
				}
				return "nothing";
			}
			switch (this.random.nextInt(6)) {
			case 0:
				unit.kill(this.game);
				return "kill" + who;
			case 1:
				unit.changeOwner(this.game, 1 - unit.getPlayerIndex(), true);
				return "give" + who;
			case 2:
			case 3:
				if (unit.isHero() || unit.getTypeId().toString().equals("xt01")) {
					return "nothing";
				}
				unit.setTypeId(this.game, War3ID.fromString(this.random.nextBoolean() ? "xs02" : "xf04"), true);
				return "change" + who;
			case 4:
				for (final RenderUnit other : this.units) {
					final CUnit transport = other.getSimulationUnit();
					if (commanded(other) && transport.getTypeId().toString().equals("xt01")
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
				return "nothing";
			}
		}

		private void check(final boolean right, final String wrong) {
			if (!right) {
				throw new AssertionError(wrong);
			}
		}

		private String run() {
			this.ui.input.selectUnit(null);
			this.card.steps(1);
			for (int i = 0; i < ACTS; i++) {
				try {
					final String act = act();
					this.done.add(act);
					PlayedGroupsByChanceTest.this.reached.add(act.split(" ")[0]);
					this.card.steps(1 + this.random.nextInt(4));
					this.ui.infoPanel.updateBuildTimeIndicators();
				}
				catch (final RuntimeException | AssertionError exc) {
					final StringBuilder at = new StringBuilder(exc.toString());
					for (int j = 0; (j < 5) && (j < exc.getStackTrace().length); j++) {
						at.append(" < ").append(exc.getStackTrace()[j].getFileName()).append(':')
								.append(exc.getStackTrace()[j].getLineNumber());
					}
					return at + " after " + this.done.subList(Math.max(0, this.done.size() - 12), this.done.size());
				}
			}
			return "";
		}
	}

	@Test
	void aGroupIsWhoWasPutInItAndTabComesToEachKindOnce() throws IOException {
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
		assertEquals("[add, board, call, change, chosen, give, kill, no, nothing, revive, set, tab]", this.reached.toString());
	}
}
