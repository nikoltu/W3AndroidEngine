package com.etheller.warsmash.input.touch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.input.touch.PointerEvent.Action;

/** What a hand does without meaning it: a palm beside the pen, a finger that rolls, a target that is gone by the lift. */
class SlipsOfAHandTest {
	private final TouchStage stage = new TouchStage();
	private long time = 1000;

	@AfterEach
	void tearDown() {
		this.stage.end();
	}

	private void start(final TouchLayout layout) {
		this.stage.start(TouchSettings.defaults(1f, ControlScheme.TOUCH), layout);
		this.stage.clicks.clear();
	}

	private void finger(final int id, final Action action, final float x, final float y) {
		this.time += 20;
		this.stage.finger(id, action, x, y, this.time);
		this.stage.frame(this.time);
	}

	private void wait(final int millis) {
		this.time += millis;
		this.stage.frame(this.time);
	}

	@Test
	void aPenWorksThoughThePalmCameDownFirst() {
		for (final TouchLayout layout : TouchLayout.values()) {
			for (final int rested : new int[] { 20, 200, 800 }) {
				start(layout);
				this.stage.world = PointKind.OWN_UNIT;
				finger(0, Action.DOWN, 1000, 700);
				wait(rested);
				// Held still on the ground, a palm gives the order of the Classic layout as a finger does.
				this.stage.clicks.clear();
				pen(Action.DOWN, 500, 300);
				finger(0, Action.MOVE, 1003, 704);
				pen(Action.UP, 500, 300);
				finger(0, Action.UP, 1003, 704);
				wait(1000);
				assertEquals(List.of("L 500,300"), this.stage.clicks, layout + " " + rested);
				assertEquals(0, this.stage.cameraX, layout + " " + rested);
				this.stage.end();
			}
		}
	}

	private void pen(final Action action, final float x, final float y) {
		this.time += 20;
		this.stage.router.post(new PointerEvent(9, PointerEvent.Tool.STYLUS, action, x, y, 0, 1, 10, 0, this.time));
		this.stage.frame(this.time);
	}

	@Test
	void aTapThatRollsOntoTheNextButtonIsForTheOneItCameDownOn() {
		for (final TouchLayout layout : TouchLayout.values()) {
			start(layout);
			final int edge = TouchStage.CARD_LEFT + TouchStage.BUTTON;
			finger(0, Action.DOWN, edge - 3, 900);
			finger(0, Action.MOVE, edge + 2, 900);
			finger(0, Action.UP, edge + 2, 900);
			assertEquals(List.of("button 1"), this.stage.clicks, layout.toString());
			this.stage.end();
		}
	}

	@Test
	void aTargetWhoseCommandIsGoneByTheLiftIsNoOrderAndNoSelection() {
		for (final TouchLayout layout : TouchLayout.values()) {
			for (final PointKind kind : new PointKind[] { PointKind.GROUND, PointKind.ENEMY }) {
				for (final int held : new int[] { 20, 800 }) {
					for (final int moved : new int[] { 0, 100 }) {
						start(layout);
						this.stage.world = kind;
						this.stage.selection = true;
						this.stage.command = true;
						finger(0, Action.DOWN, 500, 300);
						this.stage.command = false;
						wait(held);
						finger(0, Action.MOVE, 500 + moved, 300);
						finger(0, Action.UP, 500 + moved, 300);
						wait(1000);
						assertEquals(List.of(), this.stage.clicks, layout + " " + kind + " " + held + " " + moved);
						this.stage.end();
					}
				}
			}
		}
	}

	private void together(final float x, final float y, final float otherX, final float otherY) {
		this.time += 20;
		this.stage.finger(0, Action.MOVE, x, y, this.time);
		this.stage.finger(1, Action.MOVE, otherX, otherY, this.time);
		this.stage.frame(this.time);
		wait(20);
	}

	@Test
	void aFingerThatIsPutDownAgainGoesOnWithThePinch() {
		for (final TouchLayout layout : TouchLayout.values()) {
			final float[] zoomed = new float[1];
			final TouchStage zooming = new TouchStage() {
				@Override
				public boolean scrolled(final float right, final float down) {
					zoomed[0] += down;
					return true;
				}
			};
			zooming.start(TouchSettings.defaults(1f, ControlScheme.TOUCH), layout);
			pinch(zooming, 1000);
			final float once = zoomed[0];
			assertEquals(true, once != 0);
			pinch(zooming, 3000);
			zooming.finger(1, Action.DOWN, 700, 300, 3500);
			zooming.finger(0, Action.MOVE, 200, 300, 3520);
			zooming.finger(1, Action.MOVE, 800, 300, 3520);
			zooming.frame(3540);
			zooming.finger(0, Action.MOVE, 100, 300, 3560);
			zooming.finger(1, Action.MOVE, 900, 300, 3560);
			zooming.frame(3580);
			assertTrue(Math.abs(zoomed[0]) > (2.1f * Math.abs(once)), layout + " " + zoomed[0] + " " + once);
			zooming.end();
		}
	}

	/** The first of the two fingers stays down. */
	private static void pinch(final TouchStage stage, final long from) {
		stage.finger(0, Action.UP, 500, 300, from - 500);
		stage.finger(0, Action.DOWN, 500, 300, from);
		stage.finger(1, Action.DOWN, 700, 300, from + 20);
		stage.frame(from + 20);
		stage.finger(0, Action.MOVE, 400, 300, from + 40);
		stage.finger(1, Action.MOVE, 800, 300, from + 40);
		stage.frame(from + 60);
		stage.finger(0, Action.MOVE, 300, 300, from + 80);
		stage.finger(1, Action.MOVE, 900, 300, from + 80);
		stage.frame(from + 100);
		stage.finger(1, Action.UP, 900, 300, from + 120);
		stage.frame(from + 120);
	}

	@Test
	void aFingerThatOnlyTouchesDuringAPanLeavesTheCameraWithTheOtherAndTheSpellAimed() {
		for (final TouchLayout layout : TouchLayout.values()) {
			start(layout);
			this.stage.command = true;
			finger(0, Action.DOWN, 500, 300);
			finger(1, Action.DOWN, 700, 300);
			together(500, 400, 700, 400);
			finger(1, Action.UP, 700, 400);
			finger(1, Action.DOWN, 800, 500);
			finger(1, Action.UP, 800, 500);
			finger(0, Action.MOVE, 500, 450);
			finger(0, Action.UP, 500, 450);
			assertEquals(List.of(), this.stage.clicks, layout.toString());
			assertEquals(true, this.stage.command, layout.toString());
			assertEquals(-150, this.stage.cameraY, layout.toString());
			assertEquals(-1, this.stage.dragButton, layout.toString());
			this.stage.command = false;
			this.stage.cameraY = 0;
			this.stage.end();
		}
	}

	private void tap(final float x, final float y) {
		finger(0, Action.DOWN, x, y);
		finger(0, Action.UP, x, y);
		wait(600);
	}

	@Test
	void aBuildingOfAQueueIsNotOrderedTwiceByATapTooMany() {
		for (final TouchLayout layout : TouchLayout.values()) {
			final List<String> built = new ArrayList<>();
			final TouchStage queue = new TouchStage() {
				@Override
				public boolean touchDown(final int x, final int y, final int pointer, final int button) {
					built.add(x + "," + y);
					return true;
				}
			};
			queue.start(TouchSettings.defaults(1f, ControlScheme.TOUCH), layout);
			queue.command = queue.building = true;
			VirtualModifiers.setShiftHeld(true);
			for (final int[] at : new int[][] { { 500, 300 }, { 502, 301 }, { 503, 300 }, { 800, 400 }, { 800, 400 } }) {
				this.time += 600;
				queue.finger(0, Action.DOWN, at[0], at[1], this.time);
				queue.finger(0, Action.UP, at[0], at[1], this.time + 40);
				queue.frame(this.time + 60);
			}
			queue.end();
			assertEquals(List.of("500,300", "800,400"), built, layout.toString());
		}
	}

	@Test
	void aBuildingThatCameToARestingFingerIsBuiltByOneTap() {
		for (final TouchLayout layout : TouchLayout.values()) {
			start(layout);
			this.stage.command = this.stage.building = true;
			finger(0, Action.DOWN, 500, 300);
			wait(800);
			finger(0, Action.UP, 500, 300);
			wait(600);
			assertEquals(List.of(), this.stage.clicks, layout.toString());
			tap(500, 300);
			assertEquals(List.of("build 500,300"), this.stage.clicks, layout.toString());
			this.stage.end();
		}
	}

	/** The thumb holds the device and lies on the field while another finger plays. */
	@Test
	void aTapBesideARestingFingerCountsAsIfItWereAlone() {
		for (final TouchLayout layout : TouchLayout.values()) {
			for (final int rested : new int[] { 200, 800 }) {
				for (final boolean pen : new boolean[] { false, true }) {
					final String at = layout + " rested " + rested + " pen " + pen;
					final List<List<String>> heard = new ArrayList<>();
					for (final boolean thumb : new boolean[] { false, true }) {
						start(layout);
						this.stage.world = PointKind.ENEMY;
						if (thumb) {
							finger(0, Action.DOWN, 200, 700);
							wait(rested);
							finger(0, Action.MOVE, 203, 702);
							// held still on the ground the thumb gives the order of the Classic layout, as ever
							this.stage.clicks.clear();
						}
						for (int i = 0; i < 2; i++) {
							tap(pen, 800, 300 + (100 * i));
							wait(700);
						}
						tap(pen, TouchStage.CARD_LEFT + 10, 900);
						tap(pen, 800, 300);
						tap(pen, 802, 301);
						wait(600);
						heard.add(new ArrayList<>(this.stage.clicks));
						if (thumb) {
							finger(0, Action.UP, 203, 702);
							wait(600);
							assertEquals(heard.get(1), this.stage.clicks, "the thumb lifts: " + at);
						}
						assertEquals(0, this.stage.cameraX, at);
						this.stage.end();
					}
					assertEquals(heard.get(0), heard.get(1), at);
					assertTrue(heard.get(0).size() > 3, at + heard.get(0));
				}
			}
		}
	}

	private void tap(final boolean pen, final float x, final float y) {
		if (pen) {
			pen(Action.DOWN, x, y);
			pen(Action.UP, x, y);
		}
		else {
			finger(1, Action.DOWN, x, y);
			finger(1, Action.UP, x, y);
		}
	}

	@Test
	void aTapCountsBesideAThumbThatMovedTheCameraAndLiesStill() {
		start(TouchLayout.SMART);
		finger(0, Action.DOWN, 300, 400);
		finger(0, Action.MOVE, 360, 400);
		finger(0, Action.MOVE, 400, 400);
		wait(300);
		final float there = this.stage.cameraX;
		assertTrue(there != 0);
		tap(false, 800, 300);
		assertEquals(List.of("R 800,300"), this.stage.clicks);
		assertEquals(there, this.stage.cameraX);
		// and the thumb moves it on
		finger(0, Action.MOVE, 440, 400);
		finger(0, Action.MOVE, 480, 400);
		assertTrue(this.stage.cameraX != there);
		finger(0, Action.UP, 480, 400);
		assertEquals(List.of("R 800,300"), this.stage.clicks);
	}

	/** Whichever of the two moves, or both, and however long the first one has rested. */
	@Test
	void aRestingFingerAndAnotherThatMoveAreAPinch() {
		for (final TouchLayout layout : TouchLayout.values()) {
			for (int moving = 1; moving < 4; moving++) {
				for (final int rested : new int[] { 200, 800 }) {
					start(layout);
					this.stage.cameraX = 0;
					finger(0, Action.DOWN, 400, 400);
					wait(rested);
					this.stage.clicks.clear();
					finger(1, Action.DOWN, 800, 400);
					for (int i = 1; i < 8; i++) {
						if ((moving & 1) != 0) {
							finger(0, Action.MOVE, 400 - (20 * i), 400);
						}
						if ((moving & 2) != 0) {
							finger(1, Action.MOVE, 800 + (20 * i), 400);
						}
					}
					final String at = layout + " " + moving + " " + rested;
					assertTrue(this.stage.cameraX != 0 || (moving == 3), at);
					finger(1, Action.UP, (moving & 2) != 0 ? 940 : 800, 400);
					finger(0, Action.UP, (moving & 1) != 0 ? 260 : 400, 400);
					wait(600);
					assertEquals(List.of(), this.stage.clicks, at);
					this.stage.end();
				}
			}
		}
	}

	/** The pause before a pinch gives no order, and the tap after it counts again. */
	@Test
	void twoFingersThatOnlyRestMeanNothing() {
		for (final TouchLayout layout : TouchLayout.values()) {
			start(layout);
			finger(0, Action.DOWN, 400, 400);
			wait(200);
			finger(1, Action.DOWN, 800, 400);
			wait(900);
			finger(1, Action.UP, 800, 400);
			wait(600);
			assertEquals(List.of(), this.stage.clicks, layout.toString());
			tap(false, TouchStage.CARD_LEFT + 10, 900);
			assertEquals(List.of("button 1"), this.stage.clicks, layout.toString());
			finger(0, Action.UP, 400, 400);
			wait(600);
			assertEquals(List.of("button 1"), this.stage.clicks, layout.toString());
			this.stage.end();
		}
	}
}
