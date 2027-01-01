package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Constructor;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.Scene;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.SequenceLoopMode;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnitType;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;

/** Which animation the portrait of the selected unit shows while the unit changes, and after another one is selected. */
class PortraitOfAnotherFormTest extends WorldFrameRig {
	private static final String PORTRAIT = "com.etheller.warsmash.viewer5.handlers.w3x.ui.MeleeUIInfoPanel$Portrait";

	private Object portrait;
	private MdxModel face;

	@BeforeEach
	void portrait() throws Exception {
		TestObjects.set(this.map, "lightDirection", new Vector3(0, 0, -1));
		TestObjects.set(this.map, "mapPathSolver", this.map.wc3PathSolver);
		final Scene scene = this.map.addSimpleScene();
		scene.camera.viewport(new Rectangle(0, 0, 100, 100));
		final Constructor<?> constructor = Class.forName(PORTRAIT).getDeclaredConstructor(War3MapViewer.class,
				Scene.class);
		constructor.setAccessible(true);
		this.portrait = constructor.newInstance(this.map, scene);
		final MdlxModel parsed = new MdlxModel();
		parsed.getSequences().add(sequence("Portrait", 0));
		parsed.getSequences().add(sequence("Portrait Alternate", 2000));
		parsed.getSequences().add(sequence("Portrait Talk", 4000));
		this.face = build(parsed);
	}

	private MdxComplexInstance shown() {
		return (MdxComplexInstance) TestObjects.get(this.portrait, "modelInstance");
	}

	private RenderUnit select(final int index) {
		final RenderUnit unit = this.map.units.get(index);
		final RenderUnitType type = TestObjects.allocate(RenderUnitType.class);
		TestObjects.set(type, "portraitModel", this.face);
		TestObjects.set(type, "portraitLoaded", true);
		TestObjects.set(unit, "portraitType", type);
		TestObjects.call(this.portrait, "setSelectedUnit", new Class<?>[] { RenderUnit.class }, unit);
		return unit;
	}

	private void update() {
		TestObjects.call(this.portrait, "update", new Class<?>[] { float.class }, 0.05f);
	}

	@Test
	void thePortraitTakesTheOtherFormWithTheUnitAndKeepsItsAnimationWhenItHasNoneForTheChange() {
		final RenderUnit unit = select(0);
		update();
		assertEquals(0, shown().sequence);
		shown().setFrame(500);
		unit.addAnimationProperties("work", true);
		update();
		assertEquals(500, shown().frame, "nothing to show for it");
		unit.addAnimationProperties("alternate", true);
		update();
		assertEquals(1, shown().sequence);
		unit.addAnimationProperties("alternate", false);
		update();
		assertEquals(0, shown().sequence);
	}

	@Test
	void anotherUnitDoesNotGoOnForTheWordsOfTheOneBefore() {
		select(0);
		TestObjects.call(this.portrait, "talk", new Class<?>[] { UnitSound.class, float.class }, null, 3f);
		update();
		assertEquals(2, shown().sequence);
		assertSame(SequenceLoopMode.ALWAYS_LOOP, shown().sequenceLoopMode);
		select(1);
		update();
		assertEquals(0, shown().sequence);
		assertSame(SequenceLoopMode.NEVER_LOOP, shown().sequenceLoopMode);
	}
}
