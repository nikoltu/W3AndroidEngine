package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.StatDetailsModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CHeroStatistic;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityBackpack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityEquipment;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityStatDetails;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;

/** The statistics of a hero that carries the item with the Stat Details ability. */
class HeroStatDetailsTest extends HeroSystemsWorld {
	private CItem pack;

	@BeforeEach
	void begin() throws IOException {
		start(new Story() {
			@Override
			String units() {
				return super.units().replace("STR=22", "STR=0").replace("AGI=13", "AGI=0").replace("INT=17", "INT=0")
						.replace("regenHP=0.25", "regenHP=1");
			}

			@Override
			String abilities() {
				return super.abilities() + String.join("\n", "\n[ASde]", "code=ASde", "levels=1",
						"DataA1=AS11,AS01,AS03,AS04,AS05,AS07,AS0A,AS0F,AS06", "[AXcr]", "code=AIxr", "levels=1", "DataA1=15",
						"DataB1=40", "[AXcd]", "code=AIcr", "levels=1", "DataA1=0.95", "[AXls]", "code=AIvx", "levels=1",
						"DataA1=0.1", "[AXmr]", "code=AIss", "levels=1", "DataA1=0.2");
			}

			@Override
			String items() {
				return super.items().replace("abilList=AEqu,AInx", "abilList=AEqu,AInx,ASde")
						+ "\n[xs02]\nHP=75\ndroppable=1\nclass=Permanent\nabilList=AXcr,AXcd,AXls,AXmr\n";
			}
		});
		this.pack = carried("xb01");
		steps(1);
	}

	private StatDetailsModel shown() {
		final StatDetailsModel model = new StatDetailsModel();
		TestObjects.call(model, "write", new Class<?>[] { CSimulation.class, CUnit.class }, this.game.game, this.hero);
		return model;
	}

	private void assertShown(final float expected, final CHeroStatistic statistic) {
		assertEquals(expected, shown().values[statistic.ordinal()], 0.001f, statistic.name());
	}

	private void buff(final NonStackingStatBuffType type, final float value) {
		both(played -> played.unit(HERO, 0, 0).addNonStackingStatBuff(played.game,
				new NonStackingStatBuff(type, "test", value)));
		steps(1);
	}

	@Test
	void theItemBringsTheListOfItsDataAndTakesItAway() {
		assertEquals(this.hero.getHandleId(), shown().unit);
		int listed = 0;
		for (final CHeroStatistic statistic : new CHeroStatistic[] { CHeroStatistic.SPELL_CRITICAL_DAMAGE,
				CHeroStatistic.HEALTH_REGEN, CHeroStatistic.ATTACK_SPEED, CHeroStatistic.CRITICAL_CHANCE,
				CHeroStatistic.CRITICAL_DAMAGE, CHeroStatistic.ABILITY_SPEED_PERCENTAGE, CHeroStatistic.LIFESTEAL,
				CHeroStatistic.MAGIC_RESISTANCE, CHeroStatistic.ABILITY_SPEED_FLAT }) {
			listed |= 1 << statistic.ordinal();
		}
		assertEquals(listed, shown().listed);
		assertNotNull(CAbilityEquipment.of(this.hero));
		assertEquals(30, CAbilityBackpack.placesOf(this.hero));
		both(played -> played.call("UnitRemoveItem", played.unit(HERO, 0, 0),
				played.game.getWidget(this.pack.getHandleId())));
		assertNull(CAbilityStatDetails.of(this.hero));
		assertEquals(0, shown().unit);
	}

	@Test
	void regenerationAndAttackSpeedAreWithTheirBuffs() {
		assertShown(1, CHeroStatistic.HEALTH_REGEN);
		assertShown(100, CHeroStatistic.ATTACK_SPEED);
		buff(NonStackingStatBuffType.HPGEN, 2);
		buff(NonStackingStatBuffType.ATKSPD, 0.3f);
		assertShown(3, CHeroStatistic.HEALTH_REGEN);
		assertShown(130, CHeroStatistic.ATTACK_SPEED);
	}

	@Test
	void theRestIsWhatTheGameGoesBy() {
		assertShown(0, CHeroStatistic.CRITICAL_CHANCE);
		assertShown(200, CHeroStatistic.CRITICAL_DAMAGE);
		assertShown(0, CHeroStatistic.LIFESTEAL);
		assertShown(0, CHeroStatistic.MAGIC_RESISTANCE);
		carried("xs02");
		buff(NonStackingStatBuffType.HPSTEAL, 0.15f);
		assertShown(15, CHeroStatistic.CRITICAL_CHANCE);
		assertShown(240, CHeroStatistic.CRITICAL_DAMAGE);
		assertShown(200, CHeroStatistic.SPELL_CRITICAL_DAMAGE);
		assertShown(25, CHeroStatistic.LIFESTEAL);
		assertShown(20, CHeroStatistic.MAGIC_RESISTANCE);
		assertShown(80, CHeroStatistic.ABILITY_SPEED_PERCENTAGE);
		assertShown(0, CHeroStatistic.ABILITY_SPEED_FLAT);
	}

	@Test
	void theGameTakesNoOrderFromTheButton() {
		final BooleanAbilityTargetCheckReceiver<Void> taken = BooleanAbilityTargetCheckReceiver.<Void>getInstance().reset();
		CAbilityStatDetails.of(this.hero).checkCanTargetNoTarget(this.game.game, this.hero, 0, OrderIds.statDetails(),
				false, taken);
		assertFalse(taken.isTargetable());
	}

	@Test
	void itIsTheSameAfterLoading() throws IOException {
		final int listed = shown().listed;
		saveAndLoad();
		assertEquals(listed, shown().listed);
		assertTrue(CAbilityStatDetails.of(this.hero).hasButton());
		assertShown(1, CHeroStatistic.HEALTH_REGEN);
	}
}
