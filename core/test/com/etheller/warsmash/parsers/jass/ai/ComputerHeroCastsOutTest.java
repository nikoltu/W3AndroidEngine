package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** A computer player's hero who steps back from hits still gets his spells off. */
class ComputerHeroCastsOutTest {
	private static final War3ID SUMMON = War3ID.fromString("AHwe");
	private static final String HERO = String.join("\n", "[Xsl1]", "Name=Hero", "movetp=foot", "spd=270",
			"turnRate=0.6", "propWin=60", "collision=32", "weapsOn=1", "atkType1=normal", "weapTp1=normal", "cool1=1.4",
			"dmgpt1=0.4", "backSw1=0.4", "dmgplus1=11", "dice1=1", "sides1=3", "rangeN1=90", "targs1=ground,structure",
			"acquire=500", "targType=ground", "defType=large", "sight=1400", "nsight=800", "HP=100", "level=5",
			"castpt=0.3", "castbsw=0.5", "canFlee=1", "race=human", "STR=22", "AGI=13", "INT=17", "Primary=STR",
			"Propernames=One", "nameCount=1", "abilList=AInv", "heroAbilList=AHwe");

	private CSimulation game;
	private CUnit hero;
	private float x;
	private float y;

	@BeforeEach
	void setUp() throws Exception {
		final AIPlayersWorld world = AIPlayersWorld.on(AIPlayersWorld.Ground.OPEN, 0, 2, HERO, "");
		this.game = world.game;
		steps(60);
		final float[] start = world.start(0);
		this.x = start[0] + 500;
		this.y = start[1] + 500;
		this.hero = this.game.createUnit(War3ID.fromString("Xsl1"), 0, this.x, this.y, 0);
		this.hero.getHeroData().selectHeroSkill(this.game, this.hero, SUMMON);
		steps(20);
	}

	@Test
	void aHeroLowOnLifeCastsTheSpellThatAnswersTheHitBeforeHeStepsBack() {
		this.hero.setLife(this.game, this.hero.getMaximumLife() * 0.3f);
		final CUnit attacker = this.game.createUnit(War3ID.fromString("bFoo"), 1, this.x + 80, this.y, 180);
		attacker.order(this.game, OrderIds.attack, this.hero);
		steps(160);
		assertTrue(hasSummoned());
	}

	private boolean hasSummoned() {
		for (final CUnit unit : this.game.getUnits()) {
			if ((unit.getPlayerIndex() == 0) && unit.getTypeId().equals(War3ID.fromString("aFoo"))) {
				return true;
			}
		}
		return false;
	}

	private void steps(final int count) {
		for (int i = 0; i < count; i++) {
			this.game.update();
		}
	}
}
