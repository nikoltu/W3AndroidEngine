package com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero.HeroStatValue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;

/**
 * The damage, armor and attribute texts of the info panel, kept by their numbers: they are asked for in every step, for
 * every hero of the hero bar too, and the numbers seldom change.
 */
final class NumberTexts {
	private static final int DAMAGE = 1;
	private static final int ARMOR = 2;
	private static final int ATTRIBUTE = 3;
	/** A power of two, well above what twelve heroes and the chosen unit show at once. */
	private static final int PLACES = 128;

	private final TooltipModelBuilder builder;
	private final int[] kinds = new int[PLACES];
	private final int[] firsts = new int[PLACES];
	private final int[] seconds = new int[PLACES];
	private final int[] thirds = new int[PLACES];
	private final String[] texts = new String[PLACES];

	NumberTexts(final TooltipModelBuilder builder) {
		this.builder = builder;
	}

	String damage(final CUnitAttack attack) {
		final int place = find(DAMAGE, attack.getMinDamageDisplay(), attack.getMaxDamageDisplay(),
				attack.getTotalTemporaryDamageBonus());
		if (this.texts[place] == null) {
			this.texts[place] = TooltipModelBuilder.damageText(attack);
		}
		return this.texts[place];
	}

	String armor(final CUnit unit) {
		if (unit.isInvulnerable()) {
			return this.builder.defenseText(unit);
		}
		final int place = find(ARMOR, unit.getCurrentDefenseDisplay(),
				Float.floatToIntBits(unit.getTotalTemporaryDefenseBonus()), 0);
		if (this.texts[place] == null) {
			this.texts[place] = this.builder.defenseText(unit);
		}
		return this.texts[place];
	}

	String attribute(final HeroStatValue value) {
		final int place = find(ATTRIBUTE, value.getCurrentBase(), value.getBonus() + value.getBuffBonus(), 0);
		if (this.texts[place] == null) {
			this.texts[place] = value.getDisplayText();
		}
		return this.texts[place];
	}

	/** The place of these numbers, which has no text yet when they are new there. */
	private int find(final int kind, final int first, final int second, final int third) {
		int hash = (((((kind * 31) + first) * 31) + second) * 31) + third;
		hash *= 0x9E3779B9;
		final int place = (hash >>> 16) & (PLACES - 1);
		if ((this.kinds[place] != kind) || (this.firsts[place] != first) || (this.seconds[place] != second)
				|| (this.thirds[place] != third)) {
			this.kinds[place] = kind;
			this.firsts[place] = first;
			this.seconds[place] = second;
			this.thirds[place] = third;
			this.texts[place] = null;
		}
		return place;
	}
}
