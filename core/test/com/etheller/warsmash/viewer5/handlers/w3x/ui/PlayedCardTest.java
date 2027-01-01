package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Input;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;

/** The buttons of the command card and the keys of the items, pressed in a game that goes on. */
class PlayedCardTest {
	private static final int HEAL = 852063;

	@TempDir
	Path saves;
	private PlayedCard card;

	@BeforeEach
	void open() throws IOException {
		this.card = new PlayedCard(this.saves);
		this.card.player().setGold(5000);
		this.card.player().setLumber(5000);
		this.card.player().setFoodCap(90);
	}

	@AfterEach
	void close() {
		this.card.close();
	}

	private void press(final int order) {
		this.card.press(this.card.button(order));
	}

	private void press(final String code) {
		this.card.press(this.card.button(code));
	}

	private void aimAt(final CUnit unit) {
		this.card.ui.commands.useActiveCommandOnUnit(this.card.shift, this.card.shown(unit));
	}

	private CUnit wounded() {
		final CUnit unit = this.card.world.unit("xf04", 0, 1100, 1000);
		unit.setLife(this.card.world.game(), 100);
		return unit;
	}

	private void order(final CUnit unit, final String ability, final int order, final CUnit target) {
		for (final CAbility with : unit.getAbilities()) {
			if (War3ID.fromString(ability).equals(with.getAlias())) {
				if (target == null) {
					this.card.orders.issueImmediateOrder(unit.getHandleId(), with.getHandleId(), order, false);
				}
				else {
					this.card.orders.issueTargetOrder(unit.getHandleId(), with.getHandleId(), order, target.getHandleId(),
							false);
				}
				return;
			}
		}
		throw new AssertionError(ability);
	}

	/** The new form has other abilities to move and to attack than the ones the cursor was opened with. */
	@Test
	void aMoveAimedDuringAChangeOfFormIsGivenByTheNewForm() {
		final CUnit druid = this.card.with("xf02", 1000, 1000);
		press(OrderIds.move);
		order(druid, "Abrf", OrderIds.bearform, null);
		this.card.steps(60);
		assertEquals(War3ID.fromString("xf03"), druid.getTypeId());
		assertEquals(OrderIds.move, this.card.ui.activeCommandOrderId);
		this.card.ui.input.useActiveCommandOnGround(false, 1500, 1000);
		assertNull(this.card.ui.activeCommand);
		this.card.steps(1);
		assertEquals(OrderIds.move, druid.getCurrentOrderId());
	}

	@Test
	void anAncientToldToUprootAndToTrainAtOnceDoesNotDoBoth() {
		final CUnit ancient = this.card.with("xr01", 700, 700);
		this.card.press(this.card.button(OrderIds.unroot));
		this.card.press(this.card.button(War3ID.fromString("xf01").getValue()));
		this.card.steps(1);
		this.card.steps(40);
		assertFalse(ancient.isUprooted() && ancient.isBuildQueueActive());
	}

	@Test
	void aGroupWithoutManaTellsItOnce() {
		final CUnit first = this.card.with("xs02", 1000, 1000);
		final CUnit second = this.card.with("xs02", 1000, 1200);
		press(HEAL);
		first.setMana(0);
		second.setMana(0);
		aimAt(wounded());
		this.card.sounds.clear();
		this.card.steps(1);
		assertEquals("Nomana", this.card.told());
		assertEquals(1, this.card.sounds.size());
		this.card.ui.messages.updateMessages(0);
		press(HEAL);
		assertEquals(2, this.card.sounds.size());
	}

	@Test
	void buildingsTheMoneyDoesNotReachForTellItOnce() {
		for (int i = 0; i < 3; i++) {
			this.card.with("xb02", 1000, 1000 + (300 * i));
		}
		this.card.player().setGold(150);
		press("xf01");
		this.card.steps(1);
		assertEquals(50, this.card.player().getGold());
		assertEquals("Nogold", this.card.told());
		assertEquals(1, this.card.sounds.size());
	}

	/** The one that is healing the unit already cannot be told to again; the other waits for its cooldown. */
	@Test
	void aClickTheShownUnitIsRefusedForGivesOneReason() {
		this.card.with("xs02", 1000, 1000);
		this.card.with("xs02", 1000, 1200);
		final CUnit wounded = this.card.world.unit("xf01", 0, 1100, 1000);
		wounded.setLife(this.card.world.game(), 100);
		press(HEAL);
		aimAt(wounded);
		this.card.steps(20);
		this.card.sounds.clear();
		press(HEAL);
		aimAt(wounded);
		this.card.steps(1);
		assertEquals(1, this.card.sounds.size(), this.card.told());
	}

	@Test
	void ofTwoAltarsOneTrainsTheHeroThatMayStandOnce() {
		for (final String limited : new String[] { "Xh02", "HERO" }) {
			this.card.player().setTechtreeMaxAllowed(War3ID.fromString("Xh02"), -1);
			this.card.player().setTechtreeMaxAllowed(War3ID.fromString(limited), limited.equals("HERO") ? 2 : 1);
			this.card.ui.input.selectUnits(List.of());
			final CUnit first = this.card.with("xb03", 1000, 1000);
			final CUnit second = this.card.with("xb03", 1000, 1400);
			press("Xh02");
			this.card.steps(1);
			assertEquals(War3ID.fromString("Xh02"), first.getBuildQueue()[0]);
			assertNull(second.getBuildQueue()[0]);
			assertEquals(List.of(), this.card.sounds);
		}
	}

	@Test
	void twoAltarsTrainTwoHeroesWhereTheyMayStandTwice() {
		final CUnit first = this.card.with("xb03", 1000, 1000);
		final CUnit second = this.card.with("xb03", 1000, 1400);
		this.card.player().setTechtreeMaxAllowed(War3ID.fromString("Xh02"), 2);
		press("Xh02");
		this.card.steps(1);
		assertNotNull(first.getBuildQueue()[0]);
		assertNotNull(second.getBuildQueue()[0]);
	}

	@Test
	void aBuildingWithRoomInItsQueueTakesTheResearch() {
		final CUnit full = this.card.with("xb02", 1000, 1000);
		for (int i = 0; i < full.getBuildQueue().length; i++) {
			press("xf01");
		}
		this.card.steps(1);
		assertNotNull(full.getBuildQueue()[full.getBuildQueue().length - 1]);
		final CUnit free = this.card.with("xb02", 1000, 1400);
		press("Rx01");
		this.card.steps(1);
		assertEquals(War3ID.fromString("Rx01"), free.getBuildQueue()[0]);
	}

	@Test
	void aHeroLearnsUntilTheLastPointWhichClosesTheMenu() {
		final CUnit hero = this.card.with("Xh02", 1000, 1000);
		final CUnit other = this.card.with("Xh02", 1000, 1200);
		hero.getHeroData().setSkillPoints(2);
		this.card.draw();
		press(OrderIds.skillmenu);
		press("AHtb");
		this.card.steps(1);
		assertEquals(List.of(OrderIds.skillmenu), this.card.ui.subMenuOrderIdStack);
		assertFalse(this.card.button("AHtb").answers());
		press("AHhb");
		this.card.steps(1);
		assertEquals(List.of(), this.card.ui.subMenuOrderIdStack);
		assertEquals(0, hero.getHeroData().getSkillPoints());
		assertEquals(1, other.getHeroData().getSkillPoints());
		assertEquals(0, other.getAbilityLevel(War3ID.fromString("AHtb")));
	}

	@Test
	void tabLeavesTheMenuOfTheOtherKind() {
		this.card.with("Xh02", 1000, 1000);
		this.card.with("xf01", 1000, 1200);
		press(OrderIds.skillmenu);
		assertTrue(this.card.ui.keyDown(Input.Keys.TAB));
		assertEquals(List.of(), this.card.ui.subMenuOrderIdStack);
		assertFalse(this.card.card().contains("AHtb"));
	}

	@Test
	void escapeGoesFromThePlaceToTheMenuAndFromThereToTheCard() {
		this.card.with("xw02", 1000, 1000);
		press(OrderIds.humanbuild);
		press("xb01");
		assertNotNull(this.card.ui.activeCommand);
		this.card.ui.keyDown(Input.Keys.ESCAPE);
		assertNull(this.card.ui.activeCommand);
		assertTrue(this.card.card().contains("xb01"));
		this.card.ui.keyDown(Input.Keys.ESCAPE);
		assertFalse(this.card.card().contains("xb01"));
		assertEquals(5000, this.card.player().getGold());
	}

	@Test
	void aRightClickGivesThePlaceUpAndOrdersNothing() {
		final CUnit builder = this.card.with("xw02", 1000, 1000);
		press(OrderIds.humanbuild);
		press("xb01");
		final float[] ground = this.card.stage.spot(5);
		this.card.stage.fingers.mouse(ground, 0);
		this.card.stage.fingers.mouse(ground, 2);
		this.card.stage.fingers.mouse(ground, 0);
		assertNull(this.card.ui.activeCommand);
		this.card.steps(1);
		assertEquals(0, builder.getCurrentOrderId());
		assertTrue(this.card.card().contains("xb01"));
	}

	@Test
	void shiftPlacesSeveralBuildingsAndOnlyTheKindThatCanBuildsThem() {
		final CUnit builder = this.card.with("xw02", 1000, 1000);
		final CUnit other = this.card.with("xw03", 1000, 1200);
		press(OrderIds.humanbuild);
		press("xb01");
		this.card.shift = true;
		this.card.ui.input.useActiveCommandOnGround(true, 1400, 1000);
		this.card.steps(1);
		this.card.ui.input.useActiveCommandOnGround(true, 1400, 1600);
		this.card.steps(1);
		assertEquals(War3ID.fromString("xb01").getValue(), builder.getCurrentOrderId());
		assertEquals(1, builder.getOrderQueue().size());
		assertEquals(0, other.getCurrentOrderId());
		assertNotNull(this.card.ui.activeCommand);
	}

	@Test
	void thePlaceEndsWithItsBuilder() {
		final CUnit builder = this.card.with("xw02", 1000, 1000);
		this.card.with("xw02", 1000, 1200);
		press(OrderIds.humanbuild);
		press("xb01");
		this.card.steps(1);
		builder.kill(this.card.world.game());
		this.card.steps(1);
		assertNull(this.card.ui.activeCommand);
		assertEquals(1, this.card.ui.selectedUnits.size());
	}

	private void give(final CUnit hero, final String item) {
		hero.getInventoryData().giveItem(this.card.world.game(), hero, this.card.world.item(item, 1000, 1000), false);
	}

	@Test
	void theKeyOfAnItemUsesItOnceAndThenTellsOfTheCooldown() {
		final CUnit hero = this.card.with("Xh01", 1000, 1000);
		give(hero, "xi02");
		hero.setLife(this.card.world.game(), 50);
		this.card.ui.reloadSelectedUnitUI();
		assertTrue(this.card.ui.keyDown(Input.Keys.NUMPAD_7));
		this.card.steps(1);
		assertEquals(200, hero.getLife(), 1);
		assertEquals(List.of(), this.card.sounds);
		this.card.ui.keyDown(Input.Keys.NUMPAD_7);
		assertEquals("Cooldown", this.card.told());
		assertFalse(this.card.ui.keyDown(Input.Keys.NUMPAD_8));
		assertEquals(1, this.card.sounds.size());
	}

	@Test
	void anItemWithATargetIsAimedByItsKeyAndNotWhileOneIsCarried() {
		final CUnit hero = this.card.with("Xh01", 1000, 1000);
		give(hero, "xi03");
		this.card.ui.reloadSelectedUnitUI();
		this.card.ui.inventoryIcons[0][0].onClick(Input.Buttons.RIGHT);
		assertNotNull(this.card.ui.draggingItem);
		assertFalse(this.card.ui.keyDown(Input.Keys.NUMPAD_7));
		this.card.ui.commands.cancelCarriedItem();
		assertTrue(this.card.ui.keyDown(Input.Keys.NUMPAD_7));
		final CUnit wounded = wounded();
		aimAt(wounded);
		this.card.steps(40);
		assertEquals(300, wounded.getLife(), 2);
	}

	@Test
	void anItemIsPutBackWhenItsBearerGoesToAnotherPlayer() {
		final CUnit hero = this.card.with("Xh01", 1000, 1000);
		give(hero, "xi03");
		this.card.ui.reloadSelectedUnitUI();
		this.card.ui.inventoryIcons[0][0].onClick(Input.Buttons.RIGHT);
		assertNotNull(this.card.ui.draggingItem);
		hero.changeOwner(this.card.world.game(), 1, true);
		this.card.steps(1);
		this.card.ui.infoPanel.updateBuildTimeIndicators();
		assertNull(this.card.ui.draggingItem);
		assertNull(this.card.ui.activeCommand);
	}

	@Test
	void anItemOfAnotherPlayersHeroIsNotLifted() {
		final CUnit hero = this.card.with("Xh01", 1000, 1000);
		give(hero, "xi03");
		hero.changeOwner(this.card.world.game(), 1, true);
		this.card.steps(1);
		this.card.ui.reloadSelectedUnitUI();
		assertTrue(this.card.ui.inventoryIcons[0][0].isVisible());
		this.card.ui.inventoryIcons[0][0].onClick(Input.Buttons.RIGHT);
		assertNull(this.card.ui.draggingItem);
		this.card.world.game().getPlayer(1).setAlliance(0, CAllianceType.SHARED_CONTROL, true);
		this.card.ui.inventoryIcons[0][0].onClick(Input.Buttons.RIGHT);
		assertNotNull(this.card.ui.draggingItem);
	}

	@Test
	void theKeyOfAnItemIsTheShownUnitsOwn() {
		this.card.with("xf01", 1000, 1000);
		final CUnit hero = this.card.with("Xh01", 1000, 1200);
		give(hero, "xi02");
		hero.setLife(this.card.world.game(), 50);
		this.card.ui.reloadSelectedUnitUI();
		if (this.card.ui.selectedUnit.getSimulationUnit() == hero) {
			this.card.ui.keyDown(Input.Keys.TAB);
		}
		assertFalse(this.card.ui.keyDown(Input.Keys.NUMPAD_7));
		this.card.ui.keyDown(Input.Keys.TAB);
		assertTrue(this.card.ui.keyDown(Input.Keys.NUMPAD_7));
		this.card.steps(1);
		assertEquals(200, hero.getLife(), 1);
	}

	@Test
	void aUnitThatBoardsHandsItsCursorOverAndTheTransportLetsItOut() {
		final CUnit passenger = this.card.with("xs02", 1000, 1000);
		final CUnit other = this.card.with("xs02", 1000, 1200);
		final CUnit transport = this.card.world.unit("xt01", 0, 1050, 1000);
		press(HEAL);
		order(transport, "Aloa", OrderIds.load, passenger);
		this.card.steps(30);
		assertTrue(passenger.isLoaded());
		assertEquals(other, this.card.ui.activeCommandUnit.getSimulationUnit());
	}

	@Test
	void aTransportTakesAUnitInAndLetsItOutByItsButtons() {
		final CUnit transport = this.card.with("xt01", 1000, 1000);
		final CUnit passenger = this.card.world.unit("xf04", 0, 1050, 1000);
		press(OrderIds.load);
		aimAt(passenger);
		for (int i = 0; i < 30; i++) {
			this.card.world.steps(1);
			this.card.orders.publishDelayedActions();
		}
		assertTrue(passenger.isLoaded());
		this.card.draw();
		press(OrderIds.unloadall);
		this.card.ui.input.useActiveCommandOnGround(false, 1200, 1000);
		for (int i = 0; i < 100; i++) {
			this.card.orders.publishDelayedActions();
			this.card.world.steps(1);
		}
		assertFalse(passenger.isLoaded());
		assertEquals(0, transport.getCurrentOrderId());
	}

	@Test
	void aPressOnTheButtonOfAUnitThatBoardsMeanwhileGivesNothing() {
		final CUnit passenger = this.card.with("xs02", 1000, 1000);
		final CUnit transport = this.card.world.unit("xt01", 0, 1050, 1000);
		final CommandCardIcon button = this.card.button(OrderIds.move);
		this.card.ui.input.press(button);
		order(transport, "Aloa", OrderIds.load, passenger);
		this.card.steps(30);
		assertTrue(passenger.isLoaded());
		this.card.ui.input.release(button, button, Input.Buttons.LEFT);
		assertNull(this.card.ui.activeCommand);
		assertNull(this.card.ui.mouseDownUIFrame);
		assertTrue(this.card.ui.selectedUnits.isEmpty());
	}

	@Test
	void holdStopAndPatrolGoToEveryKindOfTheGroup() {
		final CUnit[] group = { this.card.with("xf01", 1000, 1000), this.card.with("xs02", 1000, 1200),
				this.card.with("xt01", 1000, 1400) };
		press(OrderIds.patrol);
		this.card.ui.input.useActiveCommandOnGround(false, 1500, 1000);
		this.card.steps(1);
		for (final CUnit unit : group) {
			assertEquals(OrderIds.patrol, unit.getCurrentOrderId());
		}
		press(OrderIds.holdposition);
		this.card.steps(1);
		for (final CUnit unit : group) {
			assertEquals(unit.getHoldPositionBehavior(), unit.getCurrentBehavior());
		}
		press(OrderIds.stop);
		this.card.steps(1);
		for (final CUnit unit : group) {
			assertEquals(unit.getStopBehavior(), unit.getCurrentBehavior());
		}
	}

	@Test
	void aButtonThatCoolsDownTellsItAndOpensNoCursor() {
		this.card.with("xs02", 1000, 1000);
		press(HEAL);
		aimAt(wounded());
		this.card.steps(20);
		press(HEAL);
		assertEquals("Cooldown", this.card.told());
		assertEquals(1, this.card.sounds.size());
		assertNull(this.card.ui.activeCommand);
	}

	@Test
	void aFingerPressesTheButtonItLiftsFrom() {
		this.card.with("xf01", 1000, 1000);
		final float[] at = this.card.at(this.card.button(OrderIds.move));
		this.card.stage.fingers.down(0, at);
		this.card.stage.fingers.up(0, at);
		assertEquals(OrderIds.move, this.card.ui.activeCommandOrderId);
	}

	@Test
	void aFingerThatSlidesOffOrRestsForTheHintPressesNothing() {
		this.card.with("xf01", 1000, 1000);
		final float[] at = this.card.at(this.card.button(OrderIds.move));
		final float[] off = { at[0], at[1] - 600 };
		this.card.stage.fingers.down(0, at);
		this.card.stage.fingers.glide(0, at, off);
		this.card.stage.fingers.up(0, off);
		assertNull(this.card.ui.activeCommand);
		assertNull(this.card.ui.mouseDownUIFrame);
		this.card.stage.fingers.pass(1000);
		this.card.stage.fingers.down(0, at);
		this.card.stage.fingers.pass(1500);
		this.card.stage.fingers.up(0, at);
		assertNull(this.card.ui.activeCommand);
		assertNull(this.card.ui.mouseDownUIFrame);
	}

	@Test
	void theRallyPointGoesToEveryChosenBuildingWhateverItStandsOn() {
		final CUnit hall = this.card.with("xb02", 1000, 1000);
		final CUnit altar = this.card.with("xb03", 1000, 1600);
		final CUnit transport = this.card.world.unit("xt01", 0, 1500, 1000);
		final CUnit enemy = this.card.world.unit("xf04", 1, 1500, 1600);
		this.card.steps(1);
		for (final CUnit target : new CUnit[] { transport, enemy, hall }) {
			press(OrderIds.setrally);
			aimAt(target);
			this.card.steps(1);
			assertSame(target, hall.getRallyPoint(), this.card.told());
			assertSame(target, altar.getRallyPoint(), this.card.told());
		}
		press(OrderIds.setrally);
		this.card.ui.input.useActiveCommandOnGround(false, 1700, 1300);
		this.card.steps(1);
		assertEquals(1700, hall.getRallyPoint().getX());
		assertEquals(1700, altar.getRallyPoint().getX());
	}

	@Test
	void aRallyPointAimedAtAUnitThatDiesFirstIsSetForNoneOfTheBuildings() {
		final CUnit hall = this.card.with("xb02", 1000, 1000);
		final CUnit altar = this.card.with("xb03", 1000, 1600);
		final CUnit target = this.card.world.unit("xf04", 0, 1500, 1600);
		this.card.steps(1);
		press(OrderIds.setrally);
		aimAt(target);
		target.kill(this.card.world.game());
		this.card.steps(1);
		assertNotSame(target, hall.getRallyPoint());
		assertNotSame(target, altar.getRallyPoint());
	}

	/** The reason a spell is refused on the minimap is not that of the unit it was refused on before. */
	@Test
	void aSpellRefusedOnTheMinimapSaysItsOwnReason() {
		this.card.with("xs02", 1000, 1000);
		press(HEAL);
		this.card.seen("xb02", 0, 1300, 700);
		click(this.card.pixel(1300, 700));
		final String onTheHall = this.card.told();
		this.card.ui.messages.updateMessages(0);
		click(this.card.stage.fingers.middle(this.card.stage.fingers.windows.hud.part("minimap").at));
		assertEquals("Targetunit", this.card.told());
		assertNotEquals("Targetunit", onTheHall);
	}

	private void click(final float[] at) {
		this.card.stage.fingers.mouse(at, 0);
		this.card.stage.fingers.mouse(at, 1);
		this.card.stage.fingers.mouse(at, 0);
	}
}
