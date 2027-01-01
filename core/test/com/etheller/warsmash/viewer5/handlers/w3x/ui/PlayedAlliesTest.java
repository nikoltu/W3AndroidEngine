package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.EnumSet;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructableType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidgetFilterFunction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;

/** The console played with units that are an ally's and shared with the player. */
class PlayedAlliesTest {
	private static final int PASSIVE = 15;
	private static final int HEAL = OrderIds.heal;

	@TempDir
	Path saves;
	private PlayedCard card;
	private CSimulation game;

	@BeforeEach
	void open() throws IOException {
		this.card = new PlayedCard(this.saves);
		this.game = this.card.world.game();
		for (int player = 0; player < 2; player++) {
			this.game.getPlayer(player).setAlliance(1 - player, CAllianceType.PASSIVE, true);
			this.game.getPlayer(player).setAlliance(1 - player, CAllianceType.SHARED_CONTROL, true);
		}
	}

	@AfterEach
	void close() {
		this.card.close();
	}

	private CUnit allied(final String type, final float x, final float y) {
		final CUnit unit = this.card.world.unit(type, 1, x, y);
		this.card.ui.input.selectUnits(Arrays.asList(this.card.shown(unit)));
		this.card.steps(1);
		this.card.sounds.clear();
		return unit;
	}

	private String heard() {
		return this.card.told() + " " + this.card.sounds.size();
	}

	@Test
	void aSpellOfAnAllysUnitAimedAtNothingSaysWhy() {
		allied("xs02", 1000, 1000);
		this.card.press(this.card.button(HEAL));
		this.card.ui.input.useActiveCommandOnGround(false, 1500, 1000);
		assertEquals("Targetunit 1", heard());
	}

	@Test
	void anOrderToAnAllysUnitThatTheGameRefusesSaysWhy() {
		final CUnit priest = allied("xs02", 1000, 1000);
		final CUnit wounded = this.card.world.unit("xf04", 1, 1100, 1000);
		wounded.setLife(this.game, 100);
		this.card.press(this.card.button(HEAL));
		priest.setMana(0);
		this.card.ui.commands.useActiveCommandOnUnit(false, this.card.shown(wounded));
		this.card.sounds.clear();
		this.card.steps(1);
		assertEquals("Nomana 1", heard());
	}

	@Test
	void aRefusedOrderOfTheAllyIsNotToldToTheOwner() {
		final CUnit priest = this.card.with("xs02", 1000, 1000);
		final CUnit wounded = this.card.world.unit("xf04", 1, 1100, 1000);
		wounded.setLife(this.game, 100);
		priest.setMana(0);
		this.card.sounds.clear();
		new CPlayerUnitOrderExecutor(this.game, 1).issueTargetOrder(priest.getHandleId(),
				priest.getAbilities().stream().filter(ability -> War3ID.fromString("Ahea").equals(ability.getAlias()))
						.findFirst().get().getHandleId(), HEAL, wounded.getHandleId(), false);
		this.card.steps(1);
		assertEquals("[]", this.card.sounds.toString());
	}

	/** The gold is spent between the press and the step that would buy. */
	@Test
	void aPurchaseTheNeutralShopRefusesIsToldToTheBuyer() {
		this.card.world.unit("Xh02", 0, 1000, 700);
		this.game.getPlayer(0).setGold(3000);
		final CUnit shop = this.card.world.unit("xm01", PASSIVE, 1000, 1000);
		this.card.ui.input.selectUnits(Arrays.asList(this.card.shown(shop)));
		this.card.steps(110);
		this.card.press(this.card.button("xs11"));
		this.game.getPlayer(0).setGold(0);
		this.card.sounds.clear();
		this.card.steps(1);
		assertEquals("Nogold 1", heard());
	}

	private String gold() {
		return this.game.getPlayer(0).getGold() + " " + this.game.getPlayer(1).getGold();
	}

	private void money(final int own, final int allied) {
		for (int player = 0; player < 2; player++) {
			this.game.getPlayer(player).setGold(player == 0 ? own : allied);
			this.game.getPlayer(player).setLumber(player == 0 ? own : allied);
			this.game.getPlayer(player).setFoodCap(player == 0 ? 0 : 90);
		}
		this.card.steps(1);
	}

	/** The ally pays, by its own gold and food the button is grey or not, and it gets back what is called off. */
	@Test
	void anAllysHallTrainsForTheMoneyOfTheAlly() {
		final CUnit hall = allied("xb03", 1000, 1000);
		final int type = War3ID.fromString("xf01").getValue();
		money(0, 2000);
		this.card.press(this.card.button(type));
		this.card.steps(1);
		assertEquals(War3ID.fromString("xf01"), hall.getBuildQueue()[0]);
		final int left = this.game.getPlayer(1).getGold();
		assertEquals("0 " + left, gold());
		assertTrue(left < 2000);
		this.card.orders.unitCancelTrainingItem(hall.getHandleId(), 0);
		this.card.steps(1);
		assertEquals("0 2000", gold());
		money(2000, 0);
		this.card.press(this.card.button(type));
		this.card.steps(1);
		assertNull(hall.getBuildQueue()[0]);
		assertEquals("2000 0", gold());
	}

	@Test
	void anAllysWorkerBuildsForTheAlly() {
		allied("xw02", 1000, 1000);
		money(0, 3000);
		this.card.press(this.card.button(OrderIds.humanbuild));
		this.card.press(this.card.button("xb01"));
		this.card.ui.input.useActiveCommandOnGround(false, 1200, 1000);
		CUnit site = null;
		for (int i = 0; (i < 200) && (site == null); i++) {
			this.card.world.steps(1);
			this.card.orders.publishDelayedActions();
			for (final CUnit unit : this.game.getUnits()) {
				site = unit.isBuilding() ? unit : site;
			}
		}
		assertEquals(1, site.getPlayerIndex());
		assertEquals(0, this.game.getPlayer(0).getGold());
		assertTrue(this.game.getPlayer(1).getGold() < 3000);
	}

	@Test
	void anAllysHeroLearnsUntilItIsTakenBack() {
		final CUnit hero = allied("Xh02", 1000, 1000);
		hero.getHeroData().setSkillPoints(1);
		this.card.steps(1);
		this.card.press(this.card.button(OrderIds.skillmenu));
		this.card.steps(1);
		// a point more while the menu is open
		hero.getHeroData().setSkillPoints(2);
		this.card.steps(1);
		this.card.press(this.card.button("AHtb"));
		this.card.steps(1);
		assertEquals(1, hero.getHeroData().getSkillPoints());
		this.game.getPlayer(1).setAlliance(0, CAllianceType.SHARED_CONTROL, false);
		this.card.steps(1);
		this.card.ui.infoPanel.updateBuildTimeIndicators();
		assertEquals("[]", this.card.card().toString());
		assertTrue(this.card.ui.subMenuOrderIdStack.isEmpty());
	}

	@Test
	void unitsTakenBackLeaveTheSelectionToThePlayersOwn() {
		TestObjects.call(this.card.ui.messages, "watchSharedControl", new Class<?>[] {});
		for (int lead = 0; lead < 2; lead++) {
			this.game.getPlayer(1).setAlliance(0, CAllianceType.SHARED_CONTROL, true);
			final RenderUnit first = this.card.shown(this.card.world.unit("xf04", lead, 1000, 1000 + (300 * lead)));
			final RenderUnit second = this.card.shown(this.card.world.unit("xf04", 1 - lead, 1200, 1000 + (300 * lead)));
			this.card.ui.input.selectUnits(Arrays.asList(first, second));
			this.card.steps(1);
			this.game.getPlayer(1).setAlliance(0, CAllianceType.SHARED_CONTROL, false);
			this.card.steps(1);
			assertEquals(Arrays.asList(lead == 0 ? first : second), this.card.ui.selectedUnits);
			assertTrue(this.card.ui.input.hasOrderableSelection(), "the player's own unit takes no order");
		}
		final CUnit alone = allied("xf04", 1000, 2000);
		this.game.getPlayer(1).setAlliance(0, CAllianceType.SHARED_CONTROL, true);
		this.game.getPlayer(1).setAlliance(0, CAllianceType.SHARED_CONTROL, false);
		this.card.steps(1);
		assertEquals(alone, this.card.ui.getSelectedUnit().getSimulationUnit());
	}

	/** A finger near a tree means the tree for whoever gathers and is the player's to order. */
	@Test
	void anAllysSharedWorkerGathersFromTheTreeAFingerIsNear() {
		final CUnit worker = this.card.world.unit("xw02", 1, 1000, 1000);
		final War3ID id = War3ID.fromString("Ahar");
		worker.add(this.game, new CAbilityHarvest(this.game.getHandleIdAllocator().createId(), id, id, 1, 10, 10, 100f, 1f));
		this.card.ui.input.selectUnits(Arrays.asList(this.card.shown(worker)));
		this.card.steps(1);
		final CDestructable tree = new CDestructable(this.game.getHandleIdAllocator().createId(), 1100, 1000, 50,
				new CDestructableType(id, "tree", 50, EnumSet.of(CTargetType.TREE), "Wood", 0, 0, 0, 0, 0, null, null), null, null);
		final CWidgetFilterFunction gathers = (CWidgetFilterFunction) TestObjects.get(this.card.ui.input,
				"selectionHarvestsTreeFilter");
		assertTrue(gathers.call(tree));
		assertTrue(this.card.ui.commands.frameState(true).selectionHarvests);
		this.game.getPlayer(1).setAlliance(0, CAllianceType.SHARED_CONTROL, false);
		assertFalse(gathers.call(tree));
	}
}
