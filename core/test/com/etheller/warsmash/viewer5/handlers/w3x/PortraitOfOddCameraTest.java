package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.Scene;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnitType;
import com.hiveworkshop.rms.parsers.mdlx.MdlxCamera;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;

/** The portrait of a model whose camera has numbers no picture can be taken with. */
class PortraitOfOddCameraTest extends WorldFrameRig {
	private static final String PORTRAIT = "com.etheller.warsmash.viewer5.handlers.w3x.ui.MeleeUIInfoPanel$Portrait";

	@BeforeEach
	void light() {
		TestObjects.set(this.map, "lightDirection", new Vector3(0, 0, -1));
		TestObjects.set(this.map, "mapPathSolver", this.map.wc3PathSolver);
	}

	@Test
	void aCameraWithOddNumbers() throws Exception {
		final float far = 1000;
		for (final float[] odd : new float[][] { { 200, 0.7f, 0, far }, { 200, 0.7f, 0, 0 }, { 200, 0.7f, -50, -50 },
				{ 200, 0, 8, far }, { 200, -1, 8, far }, { 200, 0.7f, 8, 8 }, { 0, 0.7f, 8, far }, { 1e30f, 0.7f, 8, far },
				{ -1e30f, 0.7f, 8, far }, { 200, 1e30f, 8, 1e30f } }) {
			show(odd[0], odd[1], odd[2], odd[3]);
		}
	}

	@Test
	void aNearPlaneOfNoneKeepsWhatIsInFrontInFront() throws Exception {
		final Scene scene = show(200, 0.7f, 0, 1000);
		final Vector3 front = new Vector3(50, 0, 50).prj(scene.camera.viewProjectionMatrix);
		final Vector3 behind = new Vector3(-50, 0, 50).prj(scene.camera.viewProjectionMatrix);
		assertTrue((front.z > -1) && (front.z < behind.z) && (behind.z < 1), front + " " + behind);
	}

	private Scene show(final float distance, final float angle, final float near, final float far) throws Exception {
		final Scene scene = this.map.addSimpleScene();
		scene.camera.viewport(new Rectangle(0, 0, 100, 100));
		final Constructor<?> constructor = Class.forName(PORTRAIT).getDeclaredConstructor(War3MapViewer.class,
				Scene.class);
		constructor.setAccessible(true);
		final Object portrait = constructor.newInstance(this.map, scene);
		final MdlxModel parsed = new MdlxModel();
		parsed.getSequences().add(sequence("Stand", 0));
		final MdlxCamera camera = new MdlxCamera();
		camera.position = new float[] { distance, 0, 50 };
		camera.targetPosition = new float[] { 0, 0, 50 };
		camera.fieldOfView = angle;
		camera.nearClippingPlane = near;
		camera.farClippingPlane = far;
		parsed.getCameras().add(camera);
		final RenderUnitType type = TestObjects.allocate(RenderUnitType.class);
		TestObjects.set(type, "portraitModel", build(parsed));
		TestObjects.set(type, "portraitLoaded", true);
		final RenderUnit unit = this.map.units.get(0);
		TestObjects.set(unit, "portraitType", type);
		TestObjects.call(portrait, "setSelectedUnit", new Class<?>[] { RenderUnit.class }, unit);
		TestObjects.call(portrait, "update", new Class<?>[] { float.class }, 0.05f);
		frame();
		this.map.scenes.remove(scene);
		return scene;
	}
}
