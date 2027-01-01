package com.etheller.warsmash.viewer5.handlers.w3x.ui.replay;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.WatchedTestWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandCodec;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandLog;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.replay.WatcherStats.HeroRow;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.replay.WatcherStats.PlayerRow;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.replay.WatcherStats.ProductionEntry;
import com.sun.management.ThreadMXBean;

class WatcherStatsReaderTest extends WatchedTestWorld {
	private static final float EXACT = 1e-4f;
	private static final long MILLISECOND = 1_000_000L;

	private long now;
	private final WatcherStatsReader reader = new WatcherStatsReader(() -> this.now);

	private PlayerRow row(final int index) {
		this.reader.refresh(game(), true);
		return this.reader.current().players[index];
	}

	private static void assertEntry(final ProductionEntry entry, final int kind, final War3ID type, final int count,
			final float progress, final CUnit producer) {
		assertEquals(type.getValue(), entry.typeId);
		assertEquals(kind, entry.kind);
		assertEquals(count, entry.count);
		assertEquals(progress, entry.progress, EXACT);
		assertEquals(producer.getHandleId(), entry.producerHandle);
	}

	@Test
	void aQueueOfOneTypeIsOneEntryWithTheProgressOfItsFirst() {
		final CUnit barracks = place(BARRACKS, 0);
		for (int i = 0; i < 3; i++) {
			train(barracks, FOOTMEN);
		}
		steps(WORK / 2);
		final PlayerRow row = row(0);
		assertEquals(1, row.productionCount);
		assertEntry(row.production[0], ProductionEntry.TRAINING, FOOTMEN, 3, 0.5f, barracks);
	}

	@Test
	void twoBuildingsOfAKindShareAnEntryWithTheHigherProgress() {
		final CUnit first = place(BARRACKS, 0);
		final CUnit second = place(BARRACKS, 0);
		train(first, FOOTMEN);
		train(second, FOOTMEN);
		worked(first, 0.25f);
		worked(second, 0.75f);
		PlayerRow row = row(0);
		assertEquals(1, row.productionCount);
		assertEntry(row.production[0], ProductionEntry.TRAINING, FOOTMEN, 2, 0.75f, second);
		worked(first, 0.875f);
		row = row(0);
		assertEntry(row.production[0], ProductionEntry.TRAINING, FOOTMEN, 2, 0.875f, first);
	}

	@Test
	void producersOfDifferentTypesDoNotShareAnEntry() {
		train(place(BARRACKS, 0), FOOTMEN);
		train(place(TOWN_HALL, 0), FOOTMEN);
		train(place(BARRACKS, 1), FOOTMEN);
		assertEquals(2, row(0).productionCount);
		assertEquals(1, row(1).productionCount);
	}

	@Test
	void aHalfBuiltFarmAnUpgradeAndAResearchAreInWork() {
		final CUnit farm = site(FARM, 0);
		final CUnit hall = place(TOWN_HALL, 0);
		final CUnit barracks = place(BARRACKS, 0);
		hall.beginUpgrade(game(), KEEP);
		research(barracks, SWORDS);
		worked(farm, 0.5f);
		worked(hall, 0.25f);
		worked(barracks, 0.125f);
		final PlayerRow row = row(0);
		assertEquals(3, row.productionCount);
		assertEntry(row.production[0], ProductionEntry.CONSTRUCTION, FARM, 1, 0.5f, farm);
		assertEntry(row.production[1], ProductionEntry.UPGRADE, KEEP, 1, 0.25f, hall);
		assertEntry(row.production[2], ProductionEntry.RESEARCH, SWORDS, 1, 0.125f, barracks);
	}

	@Test
	void aResearchIsOfTheLevelItLeadsTo() {
		final CUnit barracks = place(BARRACKS, 0);
		research(barracks, SWORDS);
		worked(barracks, 0.5f);
		assertEquals(0, row(0).production[0].level);
		barracks.cancelBuildQueueItem(game(), 0);
		game().getPlayer(0).setTechtreeUnlocked(game(), SWORDS, 1);
		research(barracks, SWORDS);
		worked(barracks, 0.5f);
		assertEquals(1, row(0).production[0].level);
	}

	@Test
	void cancelledTrainingIsGone() {
		final CUnit barracks = place(BARRACKS, 0);
		train(barracks, FOOTMEN);
		train(barracks, KNIGHTS);
		assertEquals(2, row(0).productionCount);
		barracks.cancelBuildQueueItem(game(), 0);
		final PlayerRow row = row(0);
		assertEquals(1, row.productionCount);
		assertEntry(row.production[0], ProductionEntry.TRAINING, KNIGHTS, 1, 0, barracks);
		barracks.cancelBuildQueueItem(game(), 0);
		assertEquals(0, row(0).productionCount);
	}

	@Test
	void whatIsNewComesLastAndWhatGoesOnKeepsItsPlace() {
		final CUnit first = place(BARRACKS, 0);
		final CUnit second = place(TOWN_HALL, 0);
		final CUnit third = place(HERO_ALTAR, 0);
		train(second, FOOTMEN);
		row(0);
		train(first, KNIGHTS);
		worked(first, 0.9f);
		PlayerRow row = row(0);
		assertEquals(FOOTMEN.getValue(), row.production[0].typeId);
		assertEquals(KNIGHTS.getValue(), row.production[1].typeId);
		train(third, FOOTMEN);
		second.cancelBuildQueueItem(game(), 0);
		row = row(0);
		assertEquals(2, row.productionCount);
		assertEquals(first.getHandleId(), row.production[0].producerHandle);
		assertEquals(third.getHandleId(), row.production[1].producerHandle);
	}

	@Test
	void whatIsFirstSeenTogetherIsInTheOrderItWasBegun() {
		final CUnit late = place(BARRACKS, 0);
		final CUnit early = place(TOWN_HALL, 0);
		train(late, FOOTMEN);
		train(early, FOOTMEN);
		worked(late, 0.25f);
		worked(early, 0.5f);
		final PlayerRow row = row(0);
		assertEquals(early.getHandleId(), row.production[0].producerHandle);
		assertEquals(late.getHandleId(), row.production[1].producerHandle);
	}

	@Test
	void aHeroBroughtBackIsInItsRowAndInWork() {
		final CUnit hero = place(HERO, 0);
		final CUnit second = place(HERO, 0);
		final CUnit altar = place(HERO_ALTAR, 0);
		hero.setLife(game(), hero.getMaximumLife() / 4f);
		hero.setMana(hero.getMaximumMana() / 2f);
		PlayerRow row = row(0);
		assertEquals(2, row.heroCount);
		final HeroRow alive = row.heroes[0];
		assertEquals(hero.getHandleId(), alive.handle);
		assertEquals(HERO.getValue(), alive.typeId);
		assertEquals(1, alive.level);
		assertEquals(0.25f, alive.life, EXACT);
		assertEquals(0.5f, alive.mana, EXACT);
		assertFalse(alive.dead || alive.reviving);
		hero.kill(game());
		second.kill(game());
		steps(1);
		row = row(0);
		assertTrue(row.heroes[0].dead);
		assertFalse(row.heroes[0].reviving);
		assertEquals(0, row.heroes[0].life);
		altar.queueRevivingHero(game(), hero);
		altar.queueRevivingHero(game(), second);
		worked(altar, 0.25f);
		row = row(0);
		assertTrue(row.heroes[0].dead && row.heroes[0].reviving);
		assertEquals(0.25f, row.heroes[0].reviveProgress, EXACT);
		assertTrue(row.heroes[1].reviving);
		assertEquals(0, row.heroes[1].reviveProgress);
		assertEquals(1, row.productionCount);
		assertEntry(row.production[0], ProductionEntry.HERO_REVIVAL, HERO, 2, 0.25f, altar);
	}

	@Test
	void aRemovedHeroIsNoLongerInWork() {
		final CUnit hero = place(HERO, 0);
		final CUnit altar = place(HERO_ALTAR, 0);
		hero.kill(game());
		steps(1);
		altar.queueRevivingHero(game(), hero);
		game().removeUnit(hero);
		game().finishRemovals();
		final PlayerRow row = row(0);
		assertEquals(0, row.heroCount);
		assertEquals(0, row.productionCount);
	}

	@Test
	void aRevivalWhoseHeroNobodyKnowsIsPassedOver() {
		final CUnit hero = place(HERO, 0);
		final CUnit altar = place(HERO_ALTAR, 0);
		hero.kill(game());
		steps(1);
		altar.queueRevivingHero(game(), hero);
		train(altar, FOOTMEN);
		forget(hero);
		final PlayerRow row = row(0);
		assertEquals(1, row.productionCount);
		assertEntry(row.production[0], ProductionEntry.TRAINING, FOOTMEN, 1, 0, altar);
	}

	@Test
	void theProgressIsTheShareOfTheWholeTimeUntilTheEnd() {
		final CUnit barracks = place(BARRACKS, 0);
		train(barracks, FOOTMEN);
		for (int tenth = 1; tenth < 10; tenth++) {
			steps(WORK / 10);
			assertEquals(tenth / 10f, row(0).production[0].progress, EXACT);
		}
	}

	@Test
	void theRowsAreThePlayersInSlotOrderAndOneWhoLeftStays() {
		plays(5, CMapControl.USER);
		plays(4, CMapControl.NEUTRAL);
		setUpkeep(50, 80);
		final CPlayer player = game().getPlayer(5);
		player.setName("Watched");
		player.setColor(7);
		player.setTeam(2);
		player.setGold(321);
		player.setLumber(123);
		player.setFoodUsed(51);
		player.setFoodCap(60);
		player.setSlotState(CPlayerSlotState.LEFT);
		final PlayerRow row = row(2);
		final WatcherStats stats = this.reader.current();
		assertEquals(3, stats.playerCount);
		assertEquals(0, stats.players[0].playerIndex);
		assertFalse(stats.players[0].computer);
		assertEquals(1, stats.players[1].playerIndex);
		assertTrue(stats.players[1].computer);
		assertEquals(0, stats.players[1].upkeepLevel);
		assertEquals(5, row.playerIndex);
		assertEquals("Watched", row.name);
		assertEquals(7, row.color);
		assertEquals(2, row.team);
		assertEquals(321, row.gold);
		assertEquals(123, row.lumber);
		assertEquals(51, row.foodUsed);
		assertEquals(60, row.foodCap);
		assertEquals(1, row.upkeepLevel);
		assertEquals(0, row.actionsPerMinute);
		player.setFoodUsed(81);
		assertEquals(2, row(2).upkeepLevel);
	}

	private static byte[] order() {
		final CPlayerCommandCodec.Encoder encoder = new CPlayerCommandCodec.Encoder();
		encoder.issueImmediateOrder(1, 2, 3, false);
		return encoder.take();
	}

	private static byte[] line() {
		final CPlayerCommandCodec.Encoder encoder = new CPlayerCommandCodec.Encoder();
		encoder.chatMessage(0, -1, "hi");
		return encoder.take();
	}

	@Test
	void theActionsOfTheLastMinuteAreCountedForEveryPlayer() {
		final int start = game().getGameTurnTick();
		game().getPlayer(1).setController(CMapControl.USER);
		final CPlayerCommandLog log = game().getPlayerCommandLog();
		// one press for three units, a line that is no action, and one more press
		for (int i = 0; i < 3; i++) {
			log.add(start, 0, order());
		}
		log.add(start, 1, line());
		steps(1);
		log.add(start + 1, 0, order());
		log.add(start + 1, 1, order());
		assertEquals(2, row(0).actionsPerMinute);
		assertEquals(1, row(1).actionsPerMinute);
		assertEquals(2, row(0).actionsPerMinute, "a second look counts nothing twice");
		steps(20 * 30);
		log.add(game().getGameTurnTick(), 0, order());
		assertEquals(3, row(0).actionsPerMinute);
		steps(20 * 31);
		assertEquals(1, row(0).actionsPerMinute);
		assertEquals(0, row(1).actionsPerMinute);
		game().getPlayer(1).setController(CMapControl.COMPUTER);
		assertEquals(-1, row(1).actionsPerMinute);
	}

	@Test
	void aReplayIsCountedUpToTheStepItIsAt() {
		final int start = game().getGameTurnTick();
		final CReplay replay = TestObjects.allocate(CReplay.class);
		final List<CReplay.Command> commands = new ArrayList<>();
		for (int second = 0; second < 100; second++) {
			commands.add(new CReplay.Command(start + (second * 20), 0, order()));
		}
		TestObjects.set(replay, "commands", commands);
		final WatcherStatsReader ofReplay = new WatcherStatsReader(() -> this.now, WatcherActions.ofReplay(replay));
		ofReplay.refresh(game(), true);
		assertEquals(1, ofReplay.current().players[0].actionsPerMinute);
		steps(20 * 9);
		ofReplay.refresh(game(), true);
		assertEquals(10, ofReplay.current().players[0].actionsPerMinute);
		// a panel that was closed for long
		steps(20 * 80);
		ofReplay.refresh(game(), true);
		assertEquals(60, ofReplay.current().players[0].actionsPerMinute);
	}

	@Test
	void itIsReadFourTimesASecondAtMost() {
		final CPlayer player = game().getPlayer(0);
		player.setGold(1);
		this.reader.refresh(game(), false);
		final WatcherStats stats = this.reader.current();
		assertEquals(1, stats.players[0].gold);
		player.setGold(2);
		steps(1);
		this.now += 249 * MILLISECOND;
		this.reader.refresh(game(), false);
		assertEquals(1, this.reader.current().players[0].gold);
		this.now += MILLISECOND;
		this.reader.refresh(game(), false);
		assertSame(stats, this.reader.current());
		assertEquals(2, stats.players[0].gold);
	}

	@Test
	void theShownValuesChangeOnlyWhenTheyAreTaken() {
		final PlayerRow row = row(0);
		final int gold = row.gold;
		game().getPlayer(0).setGold(gold + 1);
		this.reader.refresh(game(), true);
		assertEquals(gold, row.gold);
		assertEquals(gold + 1, this.reader.current().players[0].gold);
	}

	@Test
	void readingChangesNothingInTheGameAndReusesItsObjects() {
		final CUnit altar = place(HERO_ALTAR, 0);
		final CUnit hero = place(HERO, 0);
		hero.kill(game());
		steps(1);
		altar.queueRevivingHero(game(), hero);
		final CUnit hall = place(TOWN_HALL, 0);
		hall.beginUpgrade(game(), KEEP);
		site(FARM, 0);
		research(place(BARRACKS, 0), SWORDS);
		for (int i = 0; i < 40; i++) {
			train(place(BARRACKS, i % 2), FOOTMEN);
		}
		final long before = stateOfGame();
		for (int i = 0; i < 5000; i++) {
			row(0);
		}
		final ThreadMXBean threads = (ThreadMXBean) ManagementFactory.getThreadMXBean();
		final long thread = Thread.currentThread().getId();
		final long allocated = threads.getThreadAllocatedBytes(thread);
		for (int i = 0; i < 1000; i++) {
			row(0);
		}
		final long bytes = (threads.getThreadAllocatedBytes(thread) - allocated) / 1000;
		assertEquals(before, stateOfGame());
		// the handle of a hero in a queue is boxed twice to look the hero up
		assertTrue(bytes <= 32, bytes + " bytes a read");
	}
}
