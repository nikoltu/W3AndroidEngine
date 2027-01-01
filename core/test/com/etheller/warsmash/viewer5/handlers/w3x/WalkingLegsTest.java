package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.Sequence;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWidget.UnitAnimationListenerImpl;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.PresentationClock;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UnitFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;

/** The legs of a unit go as far as its picture does, and it stands when its picture has come to a stop. */
class WalkingLegsTest extends WorldFrameRig {
	private static final int WALK = 3;
	private static final float SPEED = 270;
	private static final float FRAME_SECONDS = 1 / 60f;
	private static final float BLOCKED_STEP_SECONDS = 0.25f;

	private final SimFrame before = new SimFrame();
	private final SimFrame after = new SimFrame();
	private float interpolation;
	private boolean late;
	private RenderUnit unit;

	@BeforeEach
	void oneUnit() {
		final RenderUnitType type = this.map.units.get(0).getTypeData();
		for (final RenderUnit other : this.map.units) {
			other.instance.detach();
		}
		this.map.projectiles.clear();
		this.map.units.clear();
		this.map.widgets.clear();
		final CUnit simulationUnit = this.units.get(0);
		TestObjects.set(simulationUnit, "handleId", 100);
		this.unit = new RenderUnit(this.map, simulationUnit.getX(), simulationUnit.getY(), 0, 0, 0, false, 0,
				simulationUnit, type, null, 100, SPEED, SPEED, 1);
		final MdxModel model = (MdxModel) this.unit.instance.model;
		model.sequences.set(WALK, new Sequence(sequence("Walk", 6000)));
		this.map.widgets.add(this.unit);
		this.map.units.add(this.unit);
	}

	private void showFrames() {
		for (final SimFrame frame : new SimFrame[] { this.before, this.after }) {
			final int row = frame.units.addRow();
			frame.units.handle[row] = 100;
			frame.units.flags[row] = UnitFrameState.VISIBLE_TO_LOCAL;
			frame.units.speed[row] = SPEED;
		}
		this.after.sequence = 1;
		this.after.gameTimeMillis = 50;
		this.map.setPresentation((PresentationClock) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { PresentationClock.class }, (proxy, method, args) -> {
					switch (method.getName()) {
					case "frameBefore":
						return this.before;
					case "frameAfter":
						return this.late ? null : this.after;
					case "interpolation":
						return this.interpolation;
					case "extrapolatedMillis":
						return this.late ? (long) (this.interpolation * 50) : 0L;
					case "presentationMillis":
						return 0L;
					case "presentationMillisExact":
						return 0f;
					default:
						return null;
					}
				}));
		draw(3);
	}

	private UnitAnimationListenerImpl animations() {
		return (UnitAnimationListenerImpl) TestObjects.get(this.unit, "unitAnimationListenerImpl");
	}

	private void draw(final int frames) {
		for (int i = 0; i < frames; i++) {
			this.map.update();
			this.map.render();
		}
	}

	private void walk(final boolean force, final float speed) {
		animations().playWalkAnimation(force, speed, true);
	}

	private void stand() {
		animations().playAnimation(false, PrimaryTag.STAND, SequenceUtils.EMPTY, 1, true);
	}

	private boolean isWalkShown() {
		return this.unit.instance.sequence == WALK;
	}

	/** How much ground a second of the legs covers in this frame, in the walk of a model made for the speed. */
	private float legs() {
		return this.unit.instance.getAnimationSpeed() * SPEED * this.unit.instance.localScale.x;
	}

	private void assertLegsGoAsFarAsThePicture(final float way) {
		draw(1);
		final float x = this.unit.location[0];
		this.interpolation += way;
		draw(1);
		assertEquals(Math.abs(this.unit.location[0] - x), legs() * FRAME_SECONDS, 0.02f * SPEED * FRAME_SECONDS);
	}

	@Test
	void theLegsFollowThePictureWhateverTheClockDoes() {
		showFrames();
		walk(true, SPEED);
		this.after.units.x[0] = 13.5f;
		assertLegsGoAsFarAsThePicture(0.33f);
		// twice as fast a game, a clock that waits for the next step, one that stands still
		assertLegsGoAsFarAsThePicture(0.5f);
		assertLegsGoAsFarAsThePicture(0.1f);
		assertLegsGoAsFarAsThePicture(0);
		assertEquals(0, legs());
	}

	@Test
	void theLegsGoOnWithAUnitWhoseNextStepIsLate() {
		showFrames();
		walk(true, SPEED);
		draw(2);
		assertEquals(0, legs());
		this.before.units.pathCount[0] = 1;
		this.before.units.path[0] = 1000;
		this.late = true;
		for (int i = 0; i < 4; i++) {
			this.interpolation += 0.4f;
			draw(1);
		}
		assertEquals((0.4f * 0.05f * SPEED) / FRAME_SECONDS, legs(), 0.02f * SPEED);
	}

	@Test
	void aUnitThatIsPutElsewhereDoesNotRunThere() {
		showFrames();
		walk(true, SPEED);
		final float speed = this.unit.instance.getAnimationSpeed();
		this.before.units.x[0] = 1000;
		this.after.units.x[0] = 1000;
		draw(1);
		assertEquals(speed, this.unit.instance.getAnimationSpeed());
	}

	@Test
	void aUnitBlockedForAMomentKeepsItsStep() {
		showFrames();
		walk(true, SPEED);
		this.after.units.x[0] = 13.5f;
		this.interpolation = 0.33f;
		draw(1);
		for (int i = 0; i < 5; i++) {
			stand();
			draw(10);
			assertTrue(isWalkShown());
			assertEquals(0, legs());
			walk(false, SPEED);
			this.interpolation = (this.interpolation + 0.33f) % 1;
			draw(1);
			assertTrue(isWalkShown());
			assertTrue(legs() > 0);
		}
	}

	@Test
	void aUnitBlockedForLongerStands() {
		showFrames();
		walk(true, SPEED);
		stand();
		draw((int) (BLOCKED_STEP_SECONDS / FRAME_SECONDS) - 2);
		assertTrue(isWalkShown());
		stand();
		draw(4);
		assertFalse(isWalkShown());
		assertEquals(1, this.unit.instance.getAnimationSpeed());
	}

	@Test
	void aUnitAtTheEndOfItsOrderStandsAtOnce() {
		showFrames();
		walk(true, SPEED);
		this.before.units.speed[0] = 0;
		this.after.units.speed[0] = 0;
		stand();
		draw(1);
		assertFalse(isWalkShown());
	}

	@Test
	void whatIsPlayedAfterTheStandIsNotTakenBack() {
		showFrames();
		walk(true, SPEED);
		stand();
		animations().playAnimation(true, PrimaryTag.ATTACK, SequenceUtils.EMPTY, 1, true);
		final int attack = this.unit.instance.sequence;
		draw(30);
		assertEquals(attack, this.unit.instance.sequence);
		walk(true, SPEED);
		stand();
		animations().queueAnimation(PrimaryTag.DEATH, SequenceUtils.EMPTY, true);
		assertFalse(isWalkShown());
		draw(90);
		assertEquals(DEATH, this.unit.instance.sequence);
	}

	@Test
	void aUnitThatIsSlowedOrHastedGoesOnInItsStep() {
		showFrames();
		walk(true, SPEED);
		this.after.units.x[0] = 13.5f;
		for (int i = 0; i < 20; i++) {
			this.interpolation = (this.interpolation + 0.33f) % 1;
			draw(1);
		}
		final int frame = this.unit.instance.frame;
		assertTrue(frame > 6050);
		walk(true, SPEED / 2);
		assertEquals(frame, this.unit.instance.frame);
		assertEquals(SPEED / 2, legs(), 0.01f);
	}

	/** Without frames the picture is one and a half steps behind the game: the legs go and stop with the picture. */
	@Test
	void withoutTheThreadTheLegsGoAndStopWithThePicture() throws ClassNotFoundException {
		this.map.setPresentation(null);
		final CUnit simulationUnit = this.unit.getSimulationUnit();
		final Object orders = TestObjects.allocate(
				Class.forName(CUnit.class.getPackage().getName() + ".CUnitOrderState"));
		TestObjects.set(simulationUnit, "orders", orders);
		TestObjects.set(orders, "currentBehavior", TestObjects.allocate(CBehaviorMove.class));
		TestObjects.set(simulationUnit, "finalSpeed", SPEED);
		walk(true, SPEED);
		float legsWay = 0;
		float pictureWay = 0;
		for (int step = 1; step <= 12; step++) {
			TestObjects.set(this.map.simulation, "gameTurnTick", step);
			if (step <= 6) {
				TestObjects.set(simulationUnit, "atX", step * 13.5f);
			}
			else if (step == 7) {
				TestObjects.set(orders, "currentBehavior", null);
				stand();
			}
			for (int i = 0; i < 3; i++) {
				TestObjects.set(this.map, "updateTime", (i * WarsmashConstants.SIMULATION_STEP_TIME) / 3);
				final float x = this.unit.location[0];
				this.map.update();
				final float way = Math.abs(this.unit.location[0] - x);
				if ((way > 0) && (way < 100)) {
					pictureWay += way;
					legsWay += isWalkShown() ? legs() * FRAME_SECONDS : 0;
				}
			}
		}
		assertEquals(pictureWay, legsWay, 0.02f * pictureWay);
		assertFalse(isWalkShown());
	}
}
