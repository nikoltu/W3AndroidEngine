package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;

/** Which skill of a hero the Attribute Bonus button of the Hero Arena console holds. */
class ArenaAttributeBonusTest {
	/** Skills whose name starts with S are made from the Attribute Bonus; the last figure is the count of levels. */
	private static final class Skills extends CAbilityData {
		Skills() {
			super(null, 1, null);
		}

		@Override
		public GameObject getEditorData(final String alias) {
			final Element data = new Element(alias, new DataTable(null));
			data.setField("code", alias.equals("Aamk") || alias.startsWith("S") ? "Aamk" : "ANcl");
			return data;
		}

		@Override
		public int getLevelCount(final War3ID alias) {
			return alias.asStringValue().charAt(3) - '0';
		}
	}

	private static String bonus(final String... skills) {
		final List<War3ID> ids = new ArrayList<>();
		for (final String skill : skills) {
			ids.add(War3ID.fromString(skill));
		}
		final War3ID bonus = HeroArenaHud.attributeBonus(TestObjects.allocate(Skills.class), ids);
		return bonus == null ? null : bonus.asStringValue();
	}

	@Test
	void aPassiveMadeFromTheBonusLeavesTheButtonToTheGamesOwn() {
		assertEquals("Aamk", bonus("A004", "Aamk", "A014", "A024", "SPA3"));
		assertEquals("Aamk", bonus("SPA3", "A004", "Aamk"));
	}

	@Test
	void withoutTheGamesOwnTheOneWithTheMostLevelsIsTheBonus() {
		assertEquals("STA9", bonus("SPA3", "A004", "STA9"));
		assertEquals("STA9", bonus("STA9", "STB9"));
		assertNull(bonus("A004", "A014"));
	}
}