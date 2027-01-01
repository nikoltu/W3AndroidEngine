package com.etheller.warsmash.viewer5.handlers.w3x.rendersim;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.Node;
import com.etheller.warsmash.viewer5.Scene;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWidget.UnitAnimationListenerImpl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;

/** Where the turret of an attacking tower points in the picture. */
class TurretAimTest {
	/** The bone of a tower in the middle of the map. */
	private static final class Turret extends Node {
		@Override
		protected void updateObject(final float dt, final Scene scene) {
		}
	}

	private final Map<CUnit, RenderUnit> peers = new HashMap<>();

	private UnitAnimationListenerImpl tower() {
		final War3MapViewer map = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(map, "unitToRenderPeer", this.peers);
		final UnitAnimationListenerImpl tower = TestObjects.allocate(UnitAnimationListenerImpl.class);
		TestObjects.set(tower, "map", map);
		return tower;
	}

	private static float angle(final UnitAnimationListenerImpl tower) {
		final Quaternion turned = new Quaternion();
		((LockTarget) TestObjects.get(tower, "turretFacingLock")).apply(new Turret(), turned);
		return turned.getAngleAroundRad(0, 0, 1);
	}

	@Test
	void theTurretFollowsItsTargetWhereItIsDrawnAndNotTheStepsOfTheGame() {
		final CUnit target = TestObjects.allocate(CUnit.class);
		TestObjects.set(target, "x", 500f);
		TestObjects.set(target, "y", 0f);
		final RenderUnit drawn = TestObjects.allocate(RenderUnit.class);
		final float[] location = { 500, 0, 0 };
		TestObjects.set(drawn, "location", location);
		this.peers.put(target, drawn);
		final UnitAnimationListenerImpl tower = tower();
		tower.lockTurretFacing(target);
		for (int step = 1; step <= 3; step++) {
			// the game is at the end of the step while the picture walks through it
			TestObjects.set(target, "y", step * 13.5f);
			for (int frame = 1; frame <= 3; frame++) {
				location[1] = ((step - 1) + (frame / 3f)) * 13.5f;
				assertEquals(Math.atan2(location[1], 500), angle(tower), 1e-4, "step " + step + " frame " + frame);
			}
		}
	}

	@Test
	void aPlaceOnTheGroundIsAimedAtAsItIs() {
		final UnitAnimationListenerImpl tower = tower();
		tower.lockTurretFacing(new AbilityPointTarget(300, 300));
		assertEquals(Math.PI / 4, angle(tower), 1e-4);
	}

	@Test
	void aGazeGoesUpToWhatIsHigherAndDownToWhatIsLower() {
		final RenderUnit target = TestObjects.allocate(RenderUnit.class);
		target.instance = TestObjects.allocate(MdxComplexInstance.class);
		TestObjects.set(target.instance, "worldLocation", new Vector3(30, 40, 0));
		for (final float height : new float[] { 120, 0, -120 }) {
			final Quaternion turned = new Quaternion();
			new LockTargetRenderGeometry(target, new Vector3(0, 0, height)).apply(new Turret(), turned);
			final Vector3 front = turned.transform(new Vector3(1, 0, 0));
			assertEquals(0, front.dst(new Vector3(30, 40, height).nor()), 1e-4, "height " + height);
		}
	}
}
