package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.w3x.objectdata.Warcraft3MapRuntimeObjectData;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.units.StandardObjectData;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityDataUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.EffectAttachmentUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;

/** The models of a spell's art and the attachment points its data puts them on. */
class SpellArtPointsTest {
	private static DataTable table(final String text) {
		final DataTable table = new DataTable(StringBundle.EMPTY);
		try {
			table.readTXT(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)), true);
		}
		catch (final IOException e) {
			throw new IllegalStateException(e);
		}
		return table;
	}

	private static AbilityUI spell(final String fields) {
		final GameUI gameUI = TestObjects.allocate(GameUI.class);
		final DataTable skins = table("");
		final Element skin = new Element("Default", skins);
		skin.setField("CommandButtonDisabledArtPath", "Disabled\\");
		TestObjects.set(gameUI, "skin", skin);
		TestObjects.set(gameUI, "skinData", skins);
		final StandardObjectData.WarcraftData spells = new StandardObjectData.WarcraftData(null);
		spells.add(table("[Aspl]\n" + fields), "Profile", true);
		return new AbilityDataUI(new Warcraft3MapRuntimeObjectData(table(""), table(""), table(""), table(""),
				spells, table(""), table(""), table(""), null), gameUI, null)
						.getUI(War3ID.fromString("Aspl"));
	}

	private static String drawn(final List<EffectAttachmentUI> art, final CEffectType kind) {
		final List<String> drawn = new ArrayList<>();
		for (int i = 0; i < MapViewerEffects.pointsOfArt(art, kind); i++) {
			drawn.add(art.get(i).getModelPath() + "@" + String.join(" ", art.get(i).getAttachmentPoint()));
		}
		return String.join(", ", drawn);
	}

	@Test
	void theArtOfTheCasterOnBothHands() {
		final AbilityUI spell = spell(
				"CasterArt=glow.mdl\nCasterattachcount=2\nCasterattach=hand,left\nCasterattach1=hand,right\n");
		assertEquals("glow.mdl@hand left, glow.mdl@hand right", drawn(spell.getCasterArt(), CEffectType.CASTER));
	}

	@Test
	void aModelForEachPointOfTheTarget() {
		final AbilityUI spell = spell("TargetArt=a.mdl,b.mdl,c.mdl\nTargetattachcount=3\nTargetattach=chest\n"
				+ "Targetattach1=hand,left\nTargetattach2=overhead\n");
		assertEquals("a.mdl@chest, b.mdl@hand left, c.mdl@overhead", drawn(spell.getTargetArt(), CEffectType.TARGET));
	}

	@Test
	void oneModelWhereTheDataNamesOnePoint() {
		assertEquals("a.mdl@origin", drawn(spell("CasterArt=a.mdl\nCasterattach=origin\n").getCasterArt(),
				CEffectType.CASTER));
		// A second model or a count without a point of its own does not stand on the first a second time.
		assertEquals("a.mdl@origin", drawn(
				spell("TargetArt=a.mdl,b.mdl\nTargetattachcount=2\nTargetattach=origin\n").getTargetArt(),
				CEffectType.TARGET));
	}

	@Test
	void theFirstModelOfTheOtherArts() {
		final AbilityUI spell = spell("SpecialArt=a.mdl,b.mdl\nSpecialattach=chest\nEffectArt=c.mdl,d.mdl\n");
		assertEquals("a.mdl@chest", drawn(spell.getSpecialArt(), CEffectType.SPECIAL));
		assertEquals("c.mdl@", drawn(spell.getEffectArt(), CEffectType.EFFECT));
	}
}
