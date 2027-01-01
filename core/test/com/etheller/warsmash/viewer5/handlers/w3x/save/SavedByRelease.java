package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Makes a save look as if v0.7.405 had written it: the fields the classes got since are there under names no class
 * knows, so that loading passes over their values and has to find its own.
 */
public final class SavedByRelease {
	/** A class and the fields it got since the last state of the game before that version. */
	private static final List<String> ADDED = Arrays.asList( //
			"ABActionTransformUnit onlyOwnForms",
			"AIController heroesBuyItems",
			"AbstractCBehaviorRepair walkedToWork",
			"CAbilityAreaDetection effectId",
			"CAbilityCloud effectId",
			"CAbilityClusterRockets channelEndTick",
			"CAbilityDeathAndDecay effectId nextArtTick sound",
			"CAbilityFarSight effectId",
			"CAbilityHealingSpray castEndTick",
			"CAbilityNeutralDetection effectId",
			"CAttackProjectileMissile targetLossesAtLaunch",
			"CBehaviorAbilityBuilderBase orderedTick",
			"CBehaviorAttack backOffX backOffY backingOff nextBackOffTick once",
			"CBehaviorFinishTransformation autocastBefore",
			"CBehaviorMove comesNoFurther marching onPiece searchedOnCells searchesLeft",
			"CBehaviorTargetSpellBase orderedTick",
			"CBuffEnsnare targetHeight",
			"CBuffStun sourceUnit",
			"CDestructable scriptPitch scriptRoll",
			"CGameplayConstants amuletOfRecallCluster darkSummoningCluster lowGoldAmount townPortalCluster upgradeInProgressIdChange",
			"CGroupMove hasPoint marches pointX pointY",
			"CPathfindingProcessor$PathfindingJob bestFoundAt chainDistance chainLast closedSpotRadius closedSpotX closedSpotY leastLeft leastLeftAt longSearch pastFreeGround",
			"CPathfindingProcessor$SharedGraph map",
			"CPlayerUnitOrderExecutor forScript",
			"CSimulation humanPathfindingGraph meleeMap",
			"CSoundParameters facialAnimationLabel facialAnimationSetPath",
			"CUnit pauseTold repulseRest repulseX repulseY timesLostToMissiles woundHealingFactor",
			"CUnitAcquisition$AutoAttackTargetFinderEnum mindsLifeAndSpeed",
			"CUnitAggroState lastHitterId",
			"CUnitAttack scriptEnabled",
			"PathingGrid$RemovablePathingMapInstance structure",
			"TwoStagePathing$Player begun",
			"TwoStagePathing$Search straightTried");

	private SavedByRelease() {
	}

	static Set<String> addedFields() {
		final Set<String> fields = new HashSet<>();
		for (final String line : ADDED) {
			final String[] names = line.split(" ");
			for (int i = 1; i < names.length; i++) {
				fields.add(names[0] + "#" + names[i]);
			}
		}
		return fields;
	}

	/** The table of the save without the names of the added fields. */
	public static byte[] table(final byte[] table) throws IOException {
		final Set<String> added = addedFields();
		final DataInputStream in = new DataInputStream(new ByteArrayInputStream(table));
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream(table.length);
		final DataOutputStream out = new DataOutputStream(bytes);
		out.writeInt(in.readInt());
		final int classes = in.readInt();
		out.writeInt(classes);
		for (int i = 0; i < classes; i++) {
			out.writeUTF(in.readUTF());
			final int fields = in.readInt();
			out.writeInt(fields);
			for (int j = 0; j < fields; j++) {
				final String[] key = in.readUTF().split("#", 3);
				final boolean isNew = added.contains(key[0].substring(key[0].lastIndexOf('.') + 1) + "#" + key[1]);
				out.writeUTF(key[0] + "#" + (isNew ? "since:" : "") + key[1] + "#" + key[2]);
			}
		}
		in.transferTo(out);
		out.flush();
		return bytes.toByteArray();
	}
}
