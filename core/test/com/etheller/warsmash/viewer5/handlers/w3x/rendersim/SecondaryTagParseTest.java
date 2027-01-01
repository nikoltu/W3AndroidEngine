package com.etheller.warsmash.viewer5.handlers.w3x.rendersim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.mdx.Sequence;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;

/** The animation tags a unit type's data lists, separated by commas. */
class SecondaryTagParseTest {
	@Test
	void blanksAroundATagAreNotPartOfIt() {
		assertEquals(EnumSet.of(SecondaryTag.ALTERNATE, SecondaryTag.UPGRADE),
				RenderUnitTypeData.parseSecondaryTags("alternate, upgrade"));
		assertEquals(EnumSet.of(SecondaryTag.UPGRADE, SecondaryTag.FIRST),
				RenderUnitTypeData.parseSecondaryTags(" upgrade ,\tfirst "));
	}

	@Test
	void tagsWithoutBlanksAreReadAsBefore() {
		assertEquals(EnumSet.of(SecondaryTag.UPGRADE, SecondaryTag.SECOND),
				RenderUnitTypeData.parseSecondaryTags("upgrade,SECOND"));
		assertEquals(EnumSet.of(SecondaryTag.UPGRADE), RenderUnitTypeData.parseSecondaryTags("upgrade,unknown"));
	}

	@Test
	void noTextIsNoTags() {
		assertEquals(EnumSet.noneOf(SecondaryTag.class), RenderUnitTypeData.parseSecondaryTags(null));
		assertEquals(EnumSet.noneOf(SecondaryTag.class), RenderUnitTypeData.parseSecondaryTags(""));
	}

	@Test
	void theNameOfAnAnimationHasBlanksAndCommas() {
		final EnumSet<PrimaryTag> primary = EnumSet.noneOf(PrimaryTag.class);
		final EnumSet<SecondaryTag> secondary = EnumSet.noneOf(SecondaryTag.class);
		for (final String name : new String[] { "stand,channel,first", "Stand, Channel, First", " stand channel  first " }) {
			assertTrue(Sequence.populateTags(primary, secondary, name), name);
			assertEquals(EnumSet.of(PrimaryTag.STAND), primary, name);
			assertEquals(EnumSet.of(SecondaryTag.CHANNEL, SecondaryTag.FIRST), secondary, name);
		}
		assertFalse(Sequence.populateTags(primary, secondary, ""));
	}

	@Test
	void theNumberOfAVariantMayFollowWithoutABlank() {
		final EnumSet<PrimaryTag> primary = EnumSet.noneOf(PrimaryTag.class);
		final EnumSet<SecondaryTag> secondary = EnumSet.noneOf(SecondaryTag.class);
		for (final String name : new String[] { "Stand Ready - 2", "Stand Ready -2", "Stand Ready- 2", "Stand Ready-2" }) {
			assertFalse(Sequence.populateTags(primary, secondary, name), name);
			assertEquals(EnumSet.of(PrimaryTag.STAND), primary, name);
			assertEquals(EnumSet.of(SecondaryTag.READY), secondary, name);
		}
		assertFalse(Sequence.populateTags(primary, secondary, "Attack-1"));
		assertEquals(EnumSet.of(PrimaryTag.ATTACK), primary);
	}
}
