package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.EnumSet;
import java.util.TreeMap;

import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CPrimaryAttribute;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CRegenType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;

/** Values of its type a script gave to one unit; null where the unit has its type's. */
final class CUnitTypeOverrides {
	Integer goldBountyBase;
	Integer goldBountyDice;
	Integer goldBountySides;
	Integer lumberBountyBase;
	Integer lumberBountyDice;
	Integer lumberBountySides;
	Float deathTime;
	Float minimumAttackRange;
	Float castPoint;
	Float castBackswingPoint;
	String armorType;
	CRegenType lifeRegenType;
	@SavedDefault("null")
	CPrimaryAttribute primaryAttribute;
	/** What the unit was targeted as before a script set it. */
	@SavedDefault("null")
	EnumSet<CTargetType> targetedAsBefore;
	/** What the unit was classified as before a script set it. */
	@SavedDefault("null")
	EnumSet<CUnitClassification> classificationsBefore;
	@SavedDefault("null")
	Integer cargoSize;
	/** Where its missiles start and those of others hit it, by the column of the unit data. */
	@SavedDefault("null")
	TreeMap<String, Float> missilePoints;
	@SavedDefault("null")
	Boolean neutralBuildingShowMinimapIcon;
	/** The row of the drawn facing's turn table. */
	@SavedDefault("null")
	Integer orientationInterpolation;
	@SavedDefault("null")
	Boolean selectionCircleOnWater;
	/** How high it stands in the way of the sight of others, once it has a ground of its own. */
	@SavedDefault("null")
	Float occluderHeight;
	/** The sight radius a script gave it, less the one it had without that then. */
	@SavedDefault("null")
	Float sightRadiusChange;
	/** What a script set of the fields that nothing in the simulation reads, by field id; see {@link CUnit#setScriptField}. */
	TreeMap<Integer, Object> scriptFields;
}
