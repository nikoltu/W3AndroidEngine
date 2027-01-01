package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;

class CGameplayConstantsMiscKeysTest {
	private static CGameplayConstants constants(final String misc) {
		final DataTable table = new DataTable(StringBundle.EMPTY);
		try {
			table.readTXT(new ByteArrayInputStream(("[Misc]\n" + misc).getBytes(StandardCharsets.UTF_8)), true);
		}
		catch (final IOException e) {
			throw new IllegalStateException(e);
		}
		return new CGameplayConstants(table);
	}

	@Test
	void keysTheGameDoesNotSetKeepTheStockBehavior() {
		final CGameplayConstants stock = constants("ReactionDelay=0.25\nEtherealHealBonus=1.66\n");
		assertTrue(stock.isItemStackingEnabled());
		assertFalse(stock.isDisplayBuildingStatus());
		assertFalse(stock.isIllusionsBestowAuras());
		assertTrue(stock.isIllusionsCanRestoreLife());
		assertFalse(stock.isAnimatedUnitsBestowAuras());
		assertFalse(stock.isMoveSpeedBonusesStack());
		assertTrue(stock.isMassTeleportCluster());
		assertTrue(stock.isTownPortalCluster());
		assertTrue(stock.isAmuletOfRecallCluster());
		assertTrue(stock.isDarkSummoningCluster());
		assertEquals(0.25f, stock.getReactionDelay(), 1e-6f);
		assertEquals(1.66f, stock.getEtherealHealBonus(), 1e-6f);
	}

	@Test
	void aMapsConstantsOverrideThem() {
		final CGameplayConstants map = constants("ReactionDelay=5\nEtherealHealBonus=3\nItemStackingEnabled=0\n"
				+ "DisplayBuildingStatus=1\nIllusionsBestowAuras=1\nIllusionsCanRestoreLife=0\nAnimatedUnitsBestowAuras=1\nMoveSpeedBonusesStack=1\n"
				+ "MassTeleportCluster=0\n");
		assertFalse(map.isItemStackingEnabled());
		assertTrue(map.isDisplayBuildingStatus());
		assertTrue(map.isIllusionsBestowAuras());
		assertFalse(map.isIllusionsCanRestoreLife());
		assertTrue(map.isAnimatedUnitsBestowAuras());
		assertTrue(map.isMoveSpeedBonusesStack());
		assertFalse(map.isMassTeleportCluster());
		assertEquals(5f, map.getReactionDelay(), 1e-6f);
		assertEquals(3f, map.getEtherealHealBonus(), 1e-6f);
	}

	@Test
	void eachClusterKeySwitchesItsOwnTeleportOnly() {
		final String[] keys = { "MassTeleportCluster", "TownPortalCluster", "AmuletOfRecallCluster",
				"DarkSummoningCluster" };
		for (int i = 0; i < keys.length; i++) {
			final CGameplayConstants map = constants(keys[i] + "=0\n");
			assertEquals(i != 0, map.isMassTeleportCluster(), keys[i]);
			assertEquals(i != 1, map.isTownPortalCluster(), keys[i]);
			assertEquals(i != 2, map.isAmuletOfRecallCluster(), keys[i]);
			assertEquals(i != 3, map.isDarkSummoningCluster(), keys[i]);
		}
	}

	@Test
	void theUpgradeConstantOverridesTheKindOfMap() {
		for (final boolean melee : new boolean[] { false, true }) {
			assertEquals(!melee, constants("ReactionDelay=1\n").isUpgradeInProgressIdChange(melee));
			assertFalse(constants("UpgradeInProgressIdChange=0\n").isUpgradeInProgressIdChange(melee));
			assertTrue(constants("UpgradeInProgressIdChange=1\n").isUpgradeInProgressIdChange(melee));
		}
	}

	/** Every attack type takes its entry by its number, however few a map's list has. */
	@Test
	void aShortListOfTheDamageToEtherealUnitsHasAnEntryForEveryAttackType() {
		final float[] few = constants("EtherealDamageBonus=0,2\n").getEtherealDamageBonus();
		final float[] all = constants("EtherealDamageBonus=0,0.5,0,1.66,0,1.66,0\n").getEtherealDamageBonus();
		assertEquals(CAttackType.VALUES.length, few.length);
		assertEquals(0, few[CAttackType.NORMAL.ordinal()]);
		assertEquals(1, few[CAttackType.HERO.ordinal()]);
		assertArrayEquals(new float[] { 1.66f, 0, 0.5f, 0, 1.66f, 0, 0, 1 }, all);
	}

	@Test
	void levelsAreReadUpToTheHighestOneAMapCanUse() {
		assertEquals(10000, constants("MaxHeroLevel=10000\n").getMaxHeroLevel());
		assertEquals(0, constants("MaxHeroLevel=10\nNeedHeroXP=,\n").getNeedHeroXP(0));
		assertEquals(0, constants("MaxHeroLevel=0\n").getNeedHeroXP(3));
	}
}
