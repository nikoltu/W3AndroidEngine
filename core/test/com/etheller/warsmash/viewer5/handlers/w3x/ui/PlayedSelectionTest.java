package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.GameCameraManager;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Units selected with the mouse, the keys and the groups in a game that goes on. */
class PlayedSelectionTest {
	private static final int LEFT = 1;
	private static final int RIGHT = 2;

	@TempDir
	Path saves;
	private PlayedCard card;
	private MeleeUI ui;

	@BeforeEach
	void open() throws IOException {
		this.card = new PlayedCard(this.saves);
		this.ui = this.card.ui;
		this.card.stage.viewer.things.clear();
		TestObjects.set(this.card.stage.viewer.worldScene.camera, "rect",
				new Rectangle(0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight()));
		TestObjects.set(this.card.stage.viewer.worldScene, "covered", new Rectangle());
	}

	@AfterEach
	void close() {
		this.card.close();
	}

	private RenderUnit own(final String type, final float x, final float y) {
		return this.card.seen(type, 0, x, y);
	}

	private void mouse(final float x, final float y, final int buttons) {
		this.card.stage.fingers.mouse(this.card.pixel(x, y), buttons);
	}

	private void click(final RenderUnit unit) {
		mouse(unit.getX(), unit.getY(), 0);
		mouse(unit.getX(), unit.getY(), LEFT);
		mouse(unit.getX(), unit.getY(), 0);
	}

	private void box(final float x0, final float y0, final float x1, final float y1) {
		mouse(x0, y0, 0);
		mouse(x0, y0, LEFT);
		mouse(x1, y1, LEFT);
		mouse(x1, y1, 0);
	}

	/** What is selected, in any order, and has its circle. */
	private void assertSelected(final RenderUnit... units) {
		final Set<RenderUnit> expected = new HashSet<>(List.of(units));
		assertEquals(expected, new HashSet<>(this.ui.selectedUnits));
		assertEquals(units.length, this.ui.selectedUnits.size());
		assertEquals(expected, new HashSet<>(this.card.stage.viewer.chosen));
		assertEquals(units.length, this.card.stage.viewer.chosen.size());
	}

	@Test
	void aClickSelectsOneAndShiftAddsAndTakesAway() {
		final RenderUnit first = own("xf04", 500, 700);
		final RenderUnit second = own("xf04", 700, 700);
		click(first);
		assertSelected(first);
		this.card.shift = true;
		click(second);
		assertSelected(first, second);
		click(first);
		assertSelected(second);
	}

	@Test
	void unitsThatDieInTheSameStepAllLeaveTheSelection() {
		for (int living = 0; living < 2; living++) {
			final List<RenderUnit> units = new ArrayList<>();
			for (int i = 0; i < (2 + living); i++) {
				units.add(own("xf04", 500 + (200 * i), 700));
			}
			this.card.grid();
			this.ui.input.selectUnits(new ArrayList<>(units));
			this.card.steps(1);
			units.get(0).getSimulationUnit().kill(this.card.world.game());
			units.get(1).getSimulationUnit().kill(this.card.world.game());
			this.card.steps(2);
			assertEquals(units.subList(2, units.size()), this.ui.selectedUnits);
			assertEquals(living == 0 ? null : units.get(2), this.ui.selectedUnit);
		}
	}

	@Test
	void aDoubleClickAndCtrlSelectAllOfTheType() {
		final RenderUnit first = own("xf04", 500, 700);
		final RenderUnit second = own("xf04", 700, 700);
		final RenderUnit other = own("xs02", 900, 700);
		click(first);
		click(first);
		assertSelected(first, second);
		click(other);
		assertSelected(other);
		this.card.control = true;
		click(second);
		assertSelected(first, second);
	}

	@Test
	void aDoubleClickWithShiftAddsAllOfTheTypeTheClickedOneToo() {
		final RenderUnit first = own("xf04", 500, 700);
		final RenderUnit second = own("xf04", 700, 700);
		final RenderUnit other = own("xs02", 900, 700);
		click(other);
		this.card.shift = true;
		click(first);
		click(first);
		assertSelected(first, second, other);
	}

	@Test
	void ctrlWithShiftAddsTheRestOfTheTypeWithoutTakingOneAway() {
		final RenderUnit first = own("xf04", 500, 700);
		final RenderUnit second = own("xf04", 700, 700);
		click(first);
		this.card.shift = true;
		this.card.control = true;
		click(second);
		assertSelected(first, second);
	}

	@Test
	void ofMoreUnitsThanFitOnlyTheSelectedOnesHaveCircles() {
		final List<RenderUnit> units = new ArrayList<>();
		for (int i = 0; i < 30; i++) {
			units.add(own("xf04", 400 + ((i % 10) * 60), 600 + ((i / 10) * 60)));
		}
		box(350, 550, 1100, 800);
		assertEquals(WarsmashConstants.MAX_SELECTION_SIZE, this.ui.selectedUnits.size());
		assertSelected(this.ui.selectedUnits.toArray(new RenderUnit[0]));
		mouse(300, 850, 0);
		this.card.stage.fingers.pass(1000);
		click(units.get(0));
		click(units.get(0));
		assertEquals(WarsmashConstants.MAX_SELECTION_SIZE, this.ui.selectedUnits.size());
		assertSelected(this.ui.selectedUnits.toArray(new RenderUnit[0]));
	}

	@Test
	void anItemClickedWithShiftHasNoCircleBesideTheUnits() {
		final RenderUnit unit = own("xf04", 500, 700);
		click(unit);
		final float[] at = this.card.stage.spot(3);
		this.card.stage.viewer.things.put(this.card.stage.things.get("item"),
				new Vector2(at[0], Gdx.graphics.getHeight() - at[1]));
		this.card.shift = true;
		this.card.stage.fingers.mouse(at, 0);
		this.card.stage.fingers.mouse(at, LEFT);
		this.card.stage.fingers.mouse(at, 0);
		assertSelected(unit);
	}

	@Test
	void aBoxTakesTheOwnUnitsBeforeBuildingsAndOthers() {
		final RenderUnit unit = own("xf04", 500, 700);
		own("xb02", 700, 700);
		this.card.seen("xf04", 1, 900, 700);
		box(400, 600, 1000, 800);
		assertSelected(unit);
	}

	@Test
	void theRightButtonLetGoLateDoesNotEndTheBox() {
		final RenderUnit unit = own("xf04", 700, 700);
		mouse(400, 600, 0);
		mouse(400, 600, RIGHT);
		mouse(400, 600, RIGHT | LEFT);
		mouse(500, 650, RIGHT | LEFT);
		mouse(500, 650, LEFT);
		mouse(900, 800, LEFT);
		mouse(900, 800, 0);
		assertSelected(unit);
	}

	@Test
	void theActiveSubgroupStaysWhenItsLeadDies() {
		final RenderUnit hero = this.card.shown(this.card.with("Xh01", 500, 700));
		this.ui.selectedUnits.clear();
		final RenderUnit lead = own("xf01", 700, 700);
		final RenderUnit next = own("xf01", 900, 700);
		this.ui.input.selectUnits(new ArrayList<>(List.of(hero, lead, next)));
		this.card.steps(1);
		this.ui.reloadSelectedUnitUI();
		assertTrue(this.ui.keyDown(Input.Keys.TAB));
		assertSame(lead, this.ui.selectedUnit);
		this.card.steps(1);
		this.ui.reloadSelectedUnitUI();
		lead.getSimulationUnit().kill(this.card.world.game());
		this.card.steps(1);
		assertSame(next, this.ui.selectedUnit);
		assertEquals(List.of(hero, next), this.ui.selectedUnits);
	}

	private void group(final int group, final RenderUnit... units) {
		this.ui.input.selectUnits(new ArrayList<>(List.of(units)));
		this.card.control = true;
		this.ui.keyDown(Input.Keys.NUM_0 + group);
		this.card.control = false;
	}

	@Test
	void groupsAreSetAddedToAndCalled() {
		final RenderUnit first = own("xf04", 500, 700);
		final RenderUnit second = own("xf04", 700, 700);
		group(1, first);
		group(2, second);
		this.card.shift = true;
		this.ui.keyDown(Input.Keys.NUM_1);
		this.card.shift = false;
		this.ui.keyDown(Input.Keys.NUM_1);
		assertSelected(first, second);
		this.ui.keyDown(Input.Keys.NUM_2);
		assertSelected(second);
	}

	@Test
	void aUnitGivenToAnotherPlayerDoesNotComeWithItsGroup() {
		final RenderUnit first = own("xf04", 500, 700);
		final RenderUnit second = own("xf04", 700, 700);
		group(1, first, second);
		second.getSimulationUnit().setPlayerIndex(this.card.world.game(), 1, true);
		this.card.steps(1);
		this.ui.keyDown(Input.Keys.NUM_1);
		assertSelected(first);
		assertSame(first.getSimulationUnit(), MeleeUIControlGroups.strongestUnit(this.ui.controlGroups.get(1), 0));
		first.getSimulationUnit().setPlayerIndex(this.card.world.game(), 1, true);
		this.card.steps(1);
		assertFalse(this.ui.groups.hasLivingUnits(1));
		assertNull(MeleeUIControlGroups.strongestUnit(this.ui.controlGroups.get(1), 0));
		assertEquals(0, this.ui.commands.frameState(true).controlGroupLeader[1]);
	}

	@Test
	void aRightClickElsewhereWhileAButtonIsHeldLeavesTheButtonHeld() {
		this.card.with("xf01", 500, 700);
		final float[] at = this.card.at(this.card.button(OrderIds.move));
		this.card.stage.fingers.mouse(at, 0);
		this.card.stage.fingers.mouse(at, RIGHT);
		this.card.stage.fingers.mouse(at, RIGHT | LEFT);
		this.card.stage.fingers.mouse(at, LEFT);
		assertNull(this.ui.activeCommand);
		this.card.stage.fingers.mouse(at, 0);
		assertEquals(OrderIds.move, this.ui.activeCommandOrderId);
	}

	@Test
	void unitsThatDieOrHideWhileTheBoxIsDrawnAreNotInIt() {
		final RenderUnit stays = own("xf04", 500, 700);
		final RenderUnit dies = own("xf04", 600, 700);
		final RenderUnit hides = own("xf04", 700, 700);
		mouse(400, 600, 0);
		mouse(400, 600, LEFT);
		mouse(900, 800, LEFT);
		dies.getSimulationUnit().kill(this.card.world.game());
		hides.getSimulationUnit().setHidden(true);
		this.card.steps(1);
		mouse(900, 800, 0);
		assertSelected(stays);
	}

	@Test
	void aHiddenUnitStaysSelectedAndARemovedOneDoesNot() {
		final RenderUnit unit = own("xf04", 500, 700);
		click(unit);
		this.card.steps(1);
		this.ui.reloadSelectedUnitUI();
		unit.getSimulationUnit().setHidden(true);
		this.card.steps(1);
		assertSelected(unit);
		this.card.world.game().removeUnit(unit.getSimulationUnit());
		this.card.steps(2);
		assertSelected();
		assertNull(this.ui.selectedUnit);
	}

	@Test
	void aHiddenUnitGivenToAnotherPlayerLeavesTheSelection() {
		this.card.grid();
		final RenderUnit lead = own("xf04", 500, 700);
		final RenderUnit second = own("xf04", 600, 700);
		final RenderUnit stays = own("xf04", 700, 700);
		box(400, 600, 900, 800);
		this.card.steps(1);
		lead.getSimulationUnit().setHidden(true);
		second.getSimulationUnit().setHidden(true);
		this.card.steps(1);
		assertSelected(lead, second, stays);
		lead.getSimulationUnit().changeOwner(this.card.world.game(), 1, true);
		second.getSimulationUnit().changeOwner(this.card.world.game(), 1, true);
		this.card.steps(1);
		assertSelected(stays);
		assertSame(stays, this.ui.selectedUnit);
	}

	@Test
	void aRemovedUnitDoesNotComeWithItsGroupInTheStepItGoes() {
		final RenderUnit stays = own("xf04", 500, 700);
		final RenderUnit goes = own("xf04", 700, 700);
		group(1, stays, goes);
		this.ui.input.selectUnits(new ArrayList<>());
		this.card.world.game().removeUnit(goes.getSimulationUnit());
		this.ui.keyDown(Input.Keys.NUM_1);
		assertSelected(stays);
		this.card.steps(2);
		assertSelected(stays);
	}

	@Test
	void aGroupIsLookedAtWhenItsKeyIsPressedTwice() {
		final RenderUnit unit = own("xf04", 700, 600);
		group(3, unit);
		this.ui.cameraManager.target.setZero();
		this.ui.keyDown(Input.Keys.NUM_3);
		assertEquals(0, this.ui.cameraManager.target.x);
		this.ui.keyDown(Input.Keys.NUM_3);
		assertEquals(700, this.ui.cameraManager.target.x);
		assertEquals(600, this.ui.cameraManager.target.y);
	}

	/** The camera that follows the hero would take the look back in the next frame. */
	@Test
	void theKeyOfTheLastEventEndsTheFollowingOfTheHero() throws ReflectiveOperationException {
		final Class<?> places = Class.forName(GameCameraManager.class.getPackageName() + ".QuickPositions");
		final Constructor<?> made = places.getDeclaredConstructor();
		made.setAccessible(true);
		TestObjects.set(this.ui.cameraManager, "quickPositions", made.newInstance());
		this.ui.arenaFollow = true;
		this.ui.keyDown(Input.Keys.SPACE);
		assertTrue(this.ui.arenaFollow);
		this.ui.cameraManager.setQuickPosition(700, 600);
		this.ui.keyDown(Input.Keys.SPACE);
		assertFalse(this.ui.arenaFollow);
		assertEquals(700, this.ui.cameraManager.target.x);
	}

	@Test
	void theKeyOfIdleWorkersComesToEachOfThem() {
		final CUnit[] workers = { own("xw02", 500, 700).getSimulationUnit(), own("xw02", 700, 700).getSimulationUnit(),
				own("xw02", 900, 700).getSimulationUnit() };
		this.ui.idleWorkers.addAll(List.of(workers));
		this.ui.keyDown(Input.Keys.F8);
		final CUnit first = this.ui.selectedUnits.get(0).getSimulationUnit();
		this.ui.idleWorkers.remove(first);
		final Set<CUnit> seen = new HashSet<>(Set.of(first));
		for (int i = 0; i < 2; i++) {
			this.ui.keyDown(Input.Keys.F8);
			final CUnit worker = this.ui.selectedUnits.get(0).getSimulationUnit();
			assertTrue(seen.add(worker));
			this.ui.idleWorkers.remove(worker);
		}
		assertEquals(Set.of(workers), seen);
	}

	@Test
	void theKeyOfIdleWorkersGoesOnInTheirOrderWhenTheyAreSentToWork() {
		final List<CUnit> workers = new ArrayList<>();
		for (int i = 0; i < 5; i++) {
			workers.add(own("xw02", 400 + (i * 100), 700).getSimulationUnit());
		}
		this.ui.idleWorkers.addAll(workers);
		final List<CUnit> reached = new ArrayList<>();
		for (int i = 0; i < workers.size(); i++) {
			this.ui.keyDown(Input.Keys.F8);
			final CUnit worker = this.ui.selectedUnits.get(0).getSimulationUnit();
			reached.add(worker);
			if (i != 1) {
				// all but one get an order
				this.ui.idleWorkers.remove(worker);
			}
		}
		assertEquals(workers, reached);
	}

	@Test
	void aRightClickInABoxLeavesNoCirclesUnderItsUnits() {
		own("xf04", 500, 700);
		own("xf04", 700, 700);
		mouse(400, 800, 0);
		mouse(400, 800, LEFT);
		mouse(800, 600, LEFT);
		mouse(800, 600, LEFT | RIGHT);
		mouse(800, 600, LEFT);
		mouse(800, 600, 0);
		assertEquals(List.of(), this.card.stage.viewer.lit);
	}

	@Test
	void aBoxThatIsCalledOffLeavesNoCirclesUnderItsUnits() {
		own("xf04", 500, 700);
		own("xf04", 700, 700);
		mouse(400, 800, 0);
		mouse(400, 800, LEFT);
		mouse(800, 600, LEFT);
		assertEquals(2, this.card.stage.viewer.lit.size());
		this.ui.cancelPointerDrag();
		assertEquals(List.of(), this.card.stage.viewer.lit);
		mouse(800, 600, 0);
		assertSelected();
	}
}
