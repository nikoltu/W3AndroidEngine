package com.etheller.warsmash.viewer5.handlers.w3x.simulation.players;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.Consumer;

import org.junit.jupiter.api.Test;

public class CPlayerCommandLogTest {
	private static void log(final CPlayerCommandLog log, final int player, final Consumer<CPlayerUnitOrderListener> command) {
		log(0, log, player, command);
	}

	private static void log(final int step, final CPlayerCommandLog log, final int player,
			final Consumer<CPlayerUnitOrderListener> command) {
		final CPlayerCommandCodec.Encoder encoder = new CPlayerCommandCodec.Encoder();
		command.accept(encoder);
		log.add(step, player, encoder.take());
	}

	@Test
	public void aLongGameKeepsTheNewestCommandsAndTheNumbersOfAll() {
		final CPlayerCommandLog log = new CPlayerCommandLog();
		final CPlayerCommandCodec.Encoder encoder = new CPlayerCommandCodec.Encoder();
		final int commands = 100000;
		int asked = 0;
		for (int i = 0; i < commands; i++) {
			if ((i % 4) == 3) {
				encoder.chatMessage(0, 0, "gg");
			}
			else {
				encoder.minimapSignal(i, 0f);
			}
			log.add(i * 4, i % 2, encoder.take());
			assertEquals(i + 1, log.size());
			// a reader that comes after every step misses none
			for (; asked < log.size(); asked++) {
				assertEquals(asked * 4, log.get(asked).getGameTurnTick());
			}
		}
		assertTrue(log.getEntries().size() <= (2 * CPlayerCommandLog.KEPT), log.getEntries().size() + " kept");
		assertEquals(commands - log.getEntries().size(), log.getFirstKept());
		assertEquals(log.getFirstKept() * 4, log.getEntries().get(0).getGameTurnTick());
		assertEquals(commands / 2, log.countActions(0));
		assertEquals(commands / 4, log.countActions(1));
		assertEquals(0, log.countActions(2));
	}

	@Test
	public void theCommandsOfTheLastMinuteAreAllKept() {
		final CPlayerCommandLog log = new CPlayerCommandLog();
		for (int i = 0; i < 60000; i++) {
			log(log, 0, l -> l.minimapSignal(1f, 2f));
		}
		assertEquals(0, log.getFirstKept());
		log.add(1200, 0, log.get(0).getCommand());
		assertEquals(0, log.getFirstKept());
		log.add(1201, 0, log.get(0).getCommand());
		assertTrue(log.getEntries().size() <= (2 * CPlayerCommandLog.KEPT), log.getEntries().size() + " kept");
		assertEquals(60002, log.countActions(0));
		// six thousand a minute for an hour
		for (int i = 0; i < 360000; i++) {
			log(1202 + (i / 5), log, 0, l -> l.minimapSignal(1f, 2f));
			assertTrue((log.getFirstKept() == 0) || (log.getEntries().size() >= CPlayerCommandLog.KEPT));
		}
		assertTrue(log.getEntries().size() <= (6000 + (2 * CPlayerCommandLog.KEPT)),
				log.getEntries().size() + " kept");
		assertTrue(log.getEntries().get(0).getGameTurnTick() <= (1202 + 72000 - 1 - 1200));
		assertEquals(420002, log.countActions(0));
	}

	@Test
	public void onlyTheOrdersOfThePlayerCountAsActions() {
		final CPlayerCommandLog log = new CPlayerCommandLog();
		log(log, 0, l -> l.issuePointOrder(1, 2, 3, 4f, 5f, false));
		log(log, 0, l -> l.selectUnits(new int[0], new int[] { 7 }));
		log(log, 0, l -> l.issueImmediateOrder(9, 0, 851972, false));
		log(log, 0, l -> l.minimapSignal(1f, 2f));
		log(log, 1, l -> l.issuePointOrder(1, 2, 3, 4f, 5f, false));
		log(log, 0, l -> l.chatMessage(0, 0, "gg"));
		log(log, 0, l -> l.cheat("greedisgood"));
		log(log, 0, l -> l.keyEvent(0x41, 0, true));
		log(log, 0, l -> l.mouseEvent(1, 0f, 0f, 1));
		log(log, 0, l -> l.setGamePaused(true));
		assertEquals(4, log.countActions(0));
		assertEquals(1, log.countActions(1));
		assertEquals(0, log.countActions(2));
	}
}
