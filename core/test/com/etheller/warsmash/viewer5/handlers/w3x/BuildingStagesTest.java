package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.EnumSet;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;

/** A building that goes up shows as much of its birth as is built, and then stands. */
class BuildingStagesTest extends WorldFrameRig {
	private static final int BIRTH = 1;
	private static final int BIRTH_START = 2000;

	private CUnit building;
	private RenderUnit shown;

	@BeforeEach
	void foundation() throws Exception {
		final MdlxModel file = new MdlxModel();
		file.getSequences().add(sequence("Stand", 0));
		file.getSequences().add(sequence("Birth", BIRTH_START));
		final RenderUnitType type = new RenderUnitType(build(file), null, null, null, null, 0, 0, 0, 0, false, 0, 270, 200,
				1, null, null, 0, EnumSet.noneOf(AnimationTokens.SecondaryTag.class),
				EnumSet.noneOf(AnimationTokens.SecondaryTag.class), null, null, new Vector3(1, 1, 1), 1, 0, 0, 0.15f);
		this.building = this.units.get(0);
		TestObjects.set(this.building.getUnitType(), "buildTime", 60);
		this.shown = new RenderUnit(this.map, 0, 0, 0, 0, 0, false, 0, this.building, type, null, 100, 200, 270, 1);
		TestObjects.set(production(), "constructing", true);
		this.building.getUnitAnimationListener().playAnimation(true, PrimaryTag.BIRTH, SequenceUtils.EMPTY, 0.0f, true);
	}

	private Object production() {
		return TestObjects.get(this.building, "production");
	}

	private void assertBuilt(final float progress, final float part) {
		TestObjects.set(production(), "constructionProgress", progress);
		this.shown.updateAnimations(this.map);
		assertEquals(BIRTH, this.shown.instance.sequence);
		assertEquals(BIRTH_START + (1000 * part), this.shown.instance.frame, 1);
	}

	@Test
	void asMuchOfTheBirthIsShownAsIsBuilt() {
		assertBuilt(0, 0);
		assertBuilt(15, 0.25f);
		assertBuilt(15, 0.25f);
		assertBuilt(45, 0.75f);
		TestObjects.set(production(), "constructing", false);
		this.building.getUnitAnimationListener().playAnimation(false, PrimaryTag.STAND, SequenceUtils.EMPTY, 1, true);
		this.shown.updateAnimations(this.map);
		assertEquals(0, this.shown.instance.sequence);
	}

	@Test
	void oneMadeByAnItemGoesUpInTheTimeOfTheItem() {
		this.building.setBuildTimeOverride(20);
		assertBuilt(10, 0.5f);
		assertBuilt(20, 1);
	}
}
