package com.etheller.warsmash.viewer5.handlers.w3x.simthread;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityEntangledMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityGoldMinable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityOverlayedMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.AllyColorFilter;

/**
 * The rows of the units of a frame, every column of every unit read from the running game: what {@link SimFrameWriter}
 * has to write, however it comes by it.
 */
public final class FullUnitRows {
	private final int localPlayerIndex;
	private final boolean fogShown;

	/** @param fogShown whether the player sees what the fog lets through, and not the whole map */
	public FullUnitRows(final int localPlayerIndex, final boolean fogShown) {
		this.localPlayerIndex = localPlayerIndex;
		this.fogShown = fogShown;
	}

	public UnitFrameState read(final CSimulation game) {
		final List<CUnit> units = new ArrayList<>(game.getUnits());
		units.addAll(game.getPendingNewUnits());
		units.sort(Comparator.comparingInt(CUnit::getHandleId));
		final CPlayer local = game.getPlayer(this.localPlayerIndex);
		final UnitFrameState state = new UnitFrameState();
		for (final CUnit unit : units) {
			writeUnit(game, state, state.addRow(), unit, local, local.getFogOfWar(), game.getPathingGrid());
		}
		for (final CUnit unit : units) {
			if (unit.getPlayerIndex() == this.localPlayerIndex) {
				addWorkers(state, MineWorkers.mineOf(unit), 1);
				addWorkers(state, unit, MineWorkers.comingIn(game, unit));
			}
		}
		return state;
	}

	private static void addWorkers(final UnitFrameState state, final CUnit mine, final int count) {
		final int row = mine == null ? -1 : state.indexOf(mine.getHandleId(), mine.getCreationSerial());
		if (row >= 0) {
			state.mineWorkers[row] += count;
		}
	}

	private boolean isVisible(final CSimulation game, final CUnit unit, final boolean dead, final float x,
			final float y, final CPlayerFogOfWar fog, final PathingGrid grid) {
		return !this.fogShown
				|| (dead ? fog.isVisible(game, grid, x, y) : unit.isVisible(game, this.localPlayerIndex));
	}

	/** The unit's owner shares control with the local player (1.29: the green circle, as for the player's own). */
	private boolean sharesControl(final CSimulation game, final int ownerIndex) {
		return game.getPlayer(ownerIndex).hasAlliance(this.localPlayerIndex, CAllianceType.SHARED_CONTROL);
	}

	private void writeUnit(final CSimulation game, final UnitFrameState state, final int row, final CUnit unit,
			final CPlayer local, final CPlayerFogOfWar fog, final PathingGrid grid) {
		final int owner = unit.getPlayerIndex();
		final float x = unit.getX();
		final float y = unit.getY();
		final boolean dead = unit.isDead() && !unit.isMadeWithoutLife();
		final MovementType movementType = unit.getMovementType();
		int flags = 0;
		if (unit.isHidden()) {
			flags |= UnitFrameState.HIDDEN;
		}
		if (dead) {
			flags |= UnitFrameState.DEAD;
		}
		if (local == null) {
			flags |= UnitFrameState.VISIBLE_TO_LOCAL;
		}
		else if (isVisible(game, unit, dead, x, y, fog, grid)) {
			flags |= UnitFrameState.VISIBLE_TO_LOCAL;
		}
		if (unit.isBuilding()) {
			flags |= UnitFrameState.BUILDING;
			if (unit.wasSeenAtStart(this.localPlayerIndex)) {
				flags |= UnitFrameState.SEEN_AT_START;
			}
		}
		final int queueFirst = unit.getQueueFirstTypeId();
		final CAbilityHero heroData = unit.getHeroData();
		final boolean hero = (heroData != null) && !heroData.isDisabled();
		if (unit.getBuildQueueTypes()[0] != null) {
			flags |= UnitFrameState.BUSY;
		}
		if (hero) {
			flags |= UnitFrameState.HERO;
		}
		if (UnitFrameState.showsHeroBar(hero, unit.isIllusion(),
				(local == null) || local.hasAlliance(owner, CAllianceType.PASSIVE))) {
			flags |= UnitFrameState.HERO_BAR;
		}
		if (unit.isPaused()) {
			flags |= UnitFrameState.PAUSED;
		}
		if (unit.isHideHeroMinimap()) {
			flags |= UnitFrameState.HIDE_HERO_MINIMAP;
		}
		if (movementType == MovementType.FLY) {
			flags |= UnitFrameState.FLYING;
		}
		if (unit.getClassifications().contains(CUnitClassification.SUMMONED)) {
			flags |= UnitFrameState.SUMMONED;
		}
		final boolean boneCorpse = unit.isBoneCorpse();
		final boolean corpse = unit.isCorpse();
		if (corpse) {
			flags |= UnitFrameState.CORPSE;
		}
		if (boneCorpse) {
			flags |= UnitFrameState.BONE_CORPSE;
		}
		if (unit.isTeamGlowShown()) {
			flags |= UnitFrameState.TEAM_GLOW;
		}
		if (unit.isIllusion() && (local != null) && local.hasAlliance(owner, CAllianceType.PASSIVE)) {
			flags |= UnitFrameState.ILLUSION_ALLY;
		}
		final CTimer fadeTimer = unit.getFadeTimer();
		final boolean fading = (fadeTimer != null) && fadeTimer.isRunning();
		if (fading) {
			flags |= UnitFrameState.FADING;
		}
		final boolean constructing = unit.isConstructingOrUpgrading();
		if (constructing) {
			flags |= UnitFrameState.CONSTRUCTING;
		}
		if (unit.isConstructing()) {
			flags |= UnitFrameState.RISING;
		}
		if (local != null) {
			final int fakePlayer = unit.getFakePlayerIndex();
			if (!local.hasAlliance(fakePlayer, CAllianceType.PASSIVE)) {
				flags |= UnitFrameState.SELECT_ENEMY;
			}
			else if (sharesControl(game, owner) || sharesControl(game, fakePlayer)) {
				flags |= UnitFrameState.SELECT_FRIEND;
			}
		}
		if (RenderUnit.isSelectionCircleAboveWater(unit)) {
			flags |= UnitFrameState.ABOVE_WATER;
		}
		if (game.isNeutralAggressive(owner)) {
			flags |= UnitFrameState.CREEP;
		}
		if (unit.isAlarmActive()) {
			flags |= UnitFrameState.ALARM;
		}
		if (unit.isHideMinimapIcon()) {
			flags |= UnitFrameState.HIDE_MINIMAP_ICON;
		}
		if (unit.isUsesAltMinimapIcon()) {
			flags |= UnitFrameState.ALT_MINIMAP_ICON;
		}
		if (unit.getMaximumMana() > 0) {
			flags |= UnitFrameState.HAS_MANA;
		}
		if (local != null) {
			if (unit.isSelectable(game, this.localPlayerIndex)) {
				flags |= UnitFrameState.SELECTABLE;
			}
			if (unit.isUntargetableBy(this.localPlayerIndex)) {
				flags |= UnitFrameState.UNTARGETABLE_BY_LOCAL;
			}
			if (local.hasAlliance(unit.getFakePlayerIndex(), CAllianceType.PASSIVE)) {
				flags |= UnitFrameState.TEAM_ALLIED;
			}
			final boolean ownerShared = sharesControl(game, owner);
			if (ownerShared) {
				flags |= UnitFrameState.CONTROL_SHARED;
			}
			if (ownerShared || sharesControl(game, unit.getFakePlayerIndex())) {
				flags |= UnitFrameState.TEAM_CONTROL_SHARED;
			}
		}
		final int maxLife = unit.getMaximumLife();
		final int maxMana = unit.getMaximumMana();
		final CPlayer ownerPlayer = game.getPlayer(owner);
		state.handle[row] = unit.getHandleId();
		state.serial[row] = unit.getCreationSerial();
		state.typeId[row] = unit.getTypeId().getValue();
		state.owner[row] = owner;
		state.x[row] = x;
		state.y[row] = y;
		state.z[row] = unit.getFlyHeight();
		state.facing[row] = unit.getFacing();
		state.speed[row] = unit.isMoving() ? unit.getSpeed() : 0;
		state.scale[row] = 1f;
		// the type's own: a unit keeps floating or flying whatever its pathing is turned off to
		state.movementType[row] = (byte) unit.getUnitType().getMovementType().ordinal();
		state.flags[row] = flags;
		state.invisLevels[row] = unit.getInvisLevels();
		state.targetClass[row] = (byte) targetClass(game, unit, owner, local);
		state.hpFraction[row] = maxLife > 0 ? unit.getLife() / maxLife : 0f;
		state.life[row] = unit.getLife();
		state.manaFraction[row] = maxMana > 0 ? unit.getMana() / maxMana : 0f;
		state.playerColor[row] = ownerPlayer == null ? owner : ownerPlayer.getColor();
		state.vertexColor[row] = SimFrameWriter.packColor(unit.getShownVertexColor());
		state.orderId[row] = unit.getCurrentOrderId();
		state.queueFirstType[row] = queueFirst;
		state.pathCount[row] = (byte) unit.copyPathPoints(state.path, row * UnitFrameState.PATH_POINTS * 2,
				UnitFrameState.PATH_POINTS);
		state.teamPlayer[row] = unit.getFakePlayerIndex();
		state.fadeRemaining[row] = fading ? Math.max(0f, fadeTimer.getTimeoutTime() - fadeTimer.getElapsed(game)) : 0f;
		state.fadeTimeout[row] = fading ? fadeTimer.getTimeoutTime() : 0f;
		float constructRatio = 0f;
		if (constructing) {
			final War3ID upgradeIdType = unit.getUpgradeIdType();
			final CUnitType constructedType = upgradeIdType != null ? game.getUnitData().getUnitType(upgradeIdType)
					: unit.getUnitType();
			constructRatio = unit.getConstructionProgress() / constructedType.getBuildTime();
		}
		state.constructRatio[row] = constructRatio;
		state.decayTime[row] = boneCorpse ? unit.getEndingDecayTime(game)
				: (corpse ? unit.getFleshDecayTime(game) : 0f);
		state.landmark[row] = (byte) landmarkKind(unit);
		state.relation[row] = (byte) (local == null ? 0
				: AllyColorFilter.relation(game, this.localPlayerIndex, state.teamPlayer[row]));
		state.level[row] = unit.getUnitType().getLevel();
		state.heroLevel[row] = heroData != null ? heroData.getHeroLevel() : 0;
		state.mineWorkers[row] = 0;
		state.collisionSize[row] = unit.getUnitType().getCollisionSize();
	}

	/** The minimap landmark the unit is (see {@code RenderUnit.LANDMARK_*}), from its abilities and type. */
	private static int landmarkKind(final CUnit unit) {
		final List<CAbility> abilities = unit.getAbilities();
		CAbility overlayed = null;
		for (int i = 0, n = abilities.size(); i < n; i++) {
			final CAbility ability = abilities.get(i);
			if (CAbilityGoldMinable.isGoldMinable(ability)) {
				return 1;
			}
			if ((overlayed == null) && (ability instanceof CAbilityOverlayedMine)) {
				overlayed = ability;
			}
		}
		if (overlayed != null) {
			return overlayed instanceof CAbilityEntangledMine ? 2 : 3;
		}
		return unit.getUnitType().isNeutralBuildingShowMinimapIcon() ? 4 : 0;
	}

	private static int targetClass(final CSimulation game, final CUnit unit, final int owner, final CPlayer local) {
		int result = 0;
		if (local != null) {
			if (owner == local.getId()) {
				result |= UnitFrameState.TARGET_OWN | UnitFrameState.TARGET_ALLY;
			}
			else if (unit.isUnitAlly(local)) {
				result |= UnitFrameState.TARGET_ALLY;
			}
			else {
				result |= UnitFrameState.TARGET_ENEMY;
			}
		}
		if (game.isNeutralPlayer(owner)) {
			result |= UnitFrameState.TARGET_NEUTRAL;
		}
		if (unit.getTargetedAs().contains(CTargetType.MECHANICAL)) {
			result |= UnitFrameState.TARGET_MECHANICAL;
		}
		if (unit.isInvulnerable()) {
			result |= UnitFrameState.TARGET_INVULNERABLE;
		}
		return result;
	}
}
