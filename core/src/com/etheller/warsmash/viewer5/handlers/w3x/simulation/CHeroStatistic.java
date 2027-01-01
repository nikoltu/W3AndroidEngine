package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.List;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;

/**
 * The statistics the Stat Details panel of a hero can show, in the order of the panel's rows, which is not that of
 * the codes the object data lists them by.
 */
public enum CHeroStatistic {
	HEALTH_REGEN("AS01", "HealthRegen", "Health Regeneration", true),
	MANA_REGEN("AS02", "ManaRegen", "Mana Regeneration", true),
	ATTACK_SPEED("AS03", "AttackSpeed", "Attack Speed", false),
	CRITICAL_CHANCE("AS04", "CriticalChance", "Critical Chance", false),
	CRITICAL_DAMAGE("AS05", "CriticalDamage", "Critical Damage", false),
	SPELL_CRITICAL_CHANCE("AS10", "SpellCriticalChance", "Spell Critical Chance", false),
	SPELL_CRITICAL_DAMAGE("AS11", "SpellCriticalDamage", "Spell Critical Damage", false),
	ABILITY_SPEED_FLAT("AS06", "AbilitySpeedFlat", "Ability Speed", true),
	ABILITY_SPEED_PERCENTAGE("AS07", "AbilitySpeedPercentage", "Ability Speed", false),
	ABILITY_AMP_FLAT("AS08", "AbilityAmpFlat", "Ability Damage", true),
	ABILITY_AMP_PERCENTAGE("AS09", "AbilityAmpPercentage", "Ability Damage", false),
	LIFESTEAL("AS0A", "Lifesteal", "Lifesteal", false),
	ABILITY_VAMP_FLAT("AS0B", "AbilityVampFlat", "Ability Lifesteal", true),
	ABILITY_VAMP_PERCENTAGE("AS0C", "AbilityVampPercentage", "Ability Lifesteal", false),
	RESOLVE_FLAT("AS0D", "ResolveFlat", "Resolve", true),
	RESOLVE_PERCENTAGE("AS0E", "ResolvePercentage", "Resolve", false),
	MAGIC_RESISTANCE("AS0F", "MagicResistance", "Magic Resistance", false);

	private static final CHeroStatistic[] VALUES = values();

	private final War3ID code;
	private final String frameName;
	private final String englishName;
	private final boolean amount;

	CHeroStatistic(final String code, final String frameName, final String englishName, final boolean amount) {
		this.code = War3ID.fromString(code);
		this.frameName = frameName;
		this.englishName = englishName;
		this.amount = amount;
	}

	public static int count() {
		return VALUES.length;
	}

	public static CHeroStatistic at(final int index) {
		return VALUES[index];
	}

	/** The statistics of the codes, one bit each at their places. */
	public static int listed(final List<War3ID> codes) {
		int listed = 0;
		for (int i = 0; i < VALUES.length; i++) {
			if (codes.contains(VALUES[i].code)) {
				listed |= 1 << i;
			}
		}
		return listed;
	}

	/** The code the object data lists it by, also the start of the name of its label. */
	public War3ID getCode() {
		return this.code;
	}

	/** What the name of its row ends with. */
	public String getFrameName() {
		return this.frameName;
	}

	public String getEnglishName() {
		return this.englishName;
	}

	/** Whether it is an amount and not in percent. */
	public boolean isAmount() {
		return this.amount;
	}

	/** What it is for the unit now, 0 for one that nothing in the game changes. */
	public float of(final CSimulation game, final CUnit unit) {
		switch (this) {
		case HEALTH_REGEN:
			return CUnitStats.lifeRegenPerSecond(unit, game);
		case MANA_REGEN:
			return unit.stats.currentManaRegenPerTick / WarsmashConstants.SIMULATION_STEP_TIME;
		case ATTACK_SPEED:
			final List<CUnitAttack> attacks = unit.getUnitSpecificAttacks();
			return (attacks == null) || attacks.isEmpty() ? 100
					: attacks.get(0).getTotalAttackSpeedPercent() * 100;
		case CRITICAL_CHANCE:
			return CUnitBonuses.get(unit, CUnitBonus.ATTACK_CRITICAL_CHANCE);
		case CRITICAL_DAMAGE:
			return CUnitBonuses.BASE_CRITICAL_DAMAGE + CUnitBonuses.get(unit, CUnitBonus.ATTACK_CRITICAL_DAMAGE);
		case SPELL_CRITICAL_CHANCE:
			return CUnitBonuses.get(unit, CUnitBonus.SPELL_CRITICAL_CHANCE);
		case SPELL_CRITICAL_DAMAGE:
			return CUnitBonuses.BASE_CRITICAL_DAMAGE + CUnitBonuses.get(unit, CUnitBonus.SPELL_CRITICAL_DAMAGE);
		case ABILITY_SPEED_PERCENTAGE:
			return Math.min(CUnitBonuses.get(unit, CUnitBonus.COOLDOWN_SHARE), CUnitBonuses.MAX_COOLDOWN_SHARE) * 100;
		case ABILITY_AMP_FLAT:
			return CUnitBonuses.get(unit, CUnitBonus.SPELL_DAMAGE);
		case ABILITY_AMP_PERCENTAGE:
			return CUnitBonuses.get(unit, CUnitBonus.SPELL_DAMAGE_SHARE) * 100;
		case LIFESTEAL:
			return ((unit.lifestealListener == null ? 0 : unit.lifestealListener.getAmount())
					+ CUnitBonuses.get(unit, CUnitBonus.ATTACK_LIFE_STEAL_SHARE)) * 100;
		case ABILITY_VAMP_PERCENTAGE:
			return CUnitBonuses.get(unit, CUnitBonus.SPELL_LIFE_STEAL_SHARE) * 100;
		case RESOLVE_PERCENTAGE:
			return Math.min(CUnitBonuses.get(unit, CUnitBonus.BAD_BUFF_TIME_SHARE),
					CUnitBonuses.MAX_BAD_BUFF_TIME_SHARE) * 100;
		case MAGIC_RESISTANCE:
			return (1 - CUnitBonuses.spellDamageTakenFactor(unit)) * 100;
		default:
			return 0;
		}
	}
}
