package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * Measured on 1.29 with the Staff of Snaring of Bloody Pirates. It lists the armor it gives before its spell, and the
 * spell is an Ensnare, which a Raider may only throw after a research.
 */
class ItemSpellsTest {
	private static final class Staffs extends ItemsInTheirEventsTest.Bag {
		@Override
		String abilities() {
			return super.abilities() + "\n[Xnet]\ncode=Aens\nlevels=1\nRng1=600\nDur1=10\nHeroDur1=10\ntargs1=ground,enemies\n"
					+ "BuffID1=Beng\nMissilespeed=900\ncheckDep=1\nRequires=Rx01\n";
		}

		@Override
		String upgrades() {
			return "[Rx01]\nmaxlevel=1\n";
		}
	}

	private static CUnit heroWith(final ContinuedGame game, final String ability) {
		game.playTo(2);
		final CUnit hero = game.place("Xh02", 0, 600, 600);
		final CItem staff = game.game.createItem(War3ID.fromString("xi01"), 600, 600);
		assertTrue(ItemsInTheirEventsTest.flag(game.call("UnitAddItem", hero, staff)));
		hero.getInventoryData().addItemAbility(game.game, hero, staff, War3ID.fromString(ability));
		assertEquals(2, hero.getInventoryData().getItemAbilities(staff).size());
		return hero;
	}

	@Test
	void theSpellIsUsedPastABonusListedBeforeIt() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Staffs());
		final CUnit hero = heroWith(game, "AIhe");
		hero.setLife(game.game, 100);
		game.game.getDefaultPlayerUnitOrderExecutor(0).issueImmediateOrder(hero.getHandleId(),
				hero.getInventoryData().getHandleId(), OrderIds.itemuse00, false);
		game.playTo(game.game.getGameTurnTick() + 2);
		assertTrue(hero.getLife() >= 250, "life " + hero.getLife());
		game.close();
	}

	@Test
	void theSpellNeedsNoResearch() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Staffs());
		final CUnit hero = heroWith(game, "Xnet");
		final CUnit enemy = game.place("Xh02", 1, 900, 600);
		game.game.getDefaultPlayerUnitOrderExecutor(0).issueTargetOrder(hero.getHandleId(),
				hero.getInventoryData().getHandleId(), OrderIds.itemuse00, enemy.getHandleId(), false);
		game.playTo(game.game.getGameTurnTick() + 40);
		assertTrue(enemy.isSnared(), "the net is on it");
		game.close();
	}
}
