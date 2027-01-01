package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.Sequence;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnitType;
import com.hiveworkshop.rms.parsers.mdlx.MdlxSequence;

/** The picture under the cursor is that of the building to be placed, also of one that shares its model with others. */
class PlacedBuildingPictureTest {
	private static String placed(final SecondaryTag... stage) {
		final List<Sequence> sequences = new ArrayList<>();
		for (final String name : new String[] { "Stand", "Stand Upgrade First", "Stand Upgrade Second" }) {
			final MdlxSequence sequence = new MdlxSequence();
			sequence.name = name;
			sequence.interval = new long[] { sequences.size() * 1000, (sequences.size() * 1000) + 900 };
			sequences.add(new Sequence(sequence));
		}
		final MdxModel model = TestObjects.allocate(MdxModel.class);
		model.ok = true;
		TestObjects.set(model, "sequences", sequences);
		final MdxComplexInstance picture = TestObjects.allocate(MdxComplexInstance.class);
		TestObjects.set(picture, "model", model);
		TestObjects.set(picture, "eventObjectEmitters", Collections.emptyList());
		TestObjects.set(picture, "attachments", Collections.emptyList());
		final RenderUnitType type = TestObjects.allocate(RenderUnitType.class);
		final EnumSet<SecondaryTag> tags = EnumSet.noneOf(SecondaryTag.class);
		Collections.addAll(tags, stage);
		TestObjects.set(type, "requiredAnimationNames", tags);
		MeleeUICommands.standAs(picture, type);
		return sequences.get(picture.sequence).getName();
	}

	@Test
	void aLaterStageIsPlacedAsThatStage() {
		assertEquals("Stand", placed());
		assertEquals("Stand Upgrade First", placed(SecondaryTag.UPGRADE, SecondaryTag.FIRST));
		assertEquals("Stand Upgrade Second", placed(SecondaryTag.UPGRADE, SecondaryTag.SECOND));
		assertEquals("Stand", placed(SecondaryTag.SWIM), "a model without the stage stands");
	}
}
