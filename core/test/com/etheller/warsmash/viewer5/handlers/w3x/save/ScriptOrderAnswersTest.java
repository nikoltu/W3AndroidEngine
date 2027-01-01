package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** What a script order answers and which order event it raises, as measured with the original game. */
class ScriptOrderAnswersTest {
	private static final int ORDER = 38;
	private static final int TARGET_ORDER = 40;
	private static final String TARGETS = "targs1=ground,air,structure,friend,enemy,neutral,organic,mechanical\n";

	private static String ability(final String code, final String more) {
		return "[" + code + "]\ncode=" + code + "\nlevels=1\nRng1=600\nDur1=2\nHeroDur1=2\nArea1=600\nCool1=0\nBuffID1=B001\n"
				+ "Missilespeed=900\nDataA1=1\nDataB1=100\nDataC1=600\nDataD1=100\nDataE1=1\n" + TARGETS + more;
	}

	private static ContinuedGame game(final String units, final String abilities, final String... ids)
			throws IOException {
		final ContinuedGame game = new ContinuedGame(new MeasuredEventsTest.Heard(units, abilities, ids));
		game.playTo(4);
		return game;
	}

	private static ContinuedGame gameOf(final String... ids) throws IOException {
		final StringBuilder abilities = new StringBuilder();
		for (final String id : ids) {
			abilities.append(ability(id, ""));
		}
		return game(BehaviorSpells.type("x0a1", "abilList=" + String.join(",", ids)), abilities.toString(), "AHds");
	}

	/** Each order event of the unit since the last look: which one, and the order. */
	private static List<String> heard(final ContinuedGame game, final CUnit unit) {
		final List<String> heard = new ArrayList<>();
		for (final String line : game.said) {
			final String[] words = line.split(" ");
			if (words[1].equals("event") && words[4].equals(String.valueOf(unit.getScriptHandleId()))) {
				heard.add(words[2] + " " + words[6]);
			}
		}
		game.said.clear();
		return heard;
	}

	private static boolean order(final ContinuedGame game, final CUnit unit, final int order) {
		game.said.clear();
		return ((BooleanJassValue) game.call("IssueImmediateOrderById", unit, order)).getValue();
	}

	private static boolean order(final ContinuedGame game, final CUnit unit, final int order, final CWidget target) {
		game.said.clear();
		return ((BooleanJassValue) game.call("IssueTargetOrderById", unit, order, target)).getValue();
	}

	private static void assertHeardAndIdle(final ContinuedGame game, final CUnit unit, final int order) {
		assertTrue(order(game, unit, order), "" + order);
		final float mana = unit.getMana();
		game.playTo(game.game.getGameTurnTick() + 10);
		assertEquals(List.of(ORDER + " " + order), heard(game, unit));
		assertSame(unit.getStopBehavior(), unit.getCurrentBehavior());
		assertEquals(mana, unit.getMana());
	}

	private static void assertRefused(final ContinuedGame game, final CUnit unit, final int order) {
		assertFalse(order(game, unit, order), "" + order);
		assertEquals(List.of(), heard(game, unit));
	}

	@Test
	void anOrderThatNeedsATargetIsHeardWithoutOne() throws IOException {
		final Object[][] cases = { { "Ahar", OrderIds.harvest }, { "Ahrl", OrderIds.harvest },
				{ "Awha", OrderIds.harvest }, { "Aaha", OrderIds.harvest }, { "Awha", OrderIds.wispharvest },
				{ "Aaha", OrderIds.acolyteharvest }, { "Arep", OrderIds.repair }, { "Aren", OrderIds.renew },
				{ "Auns", OrderIds.unsummon }, { "AHtb", OrderIds.thunderbolt }, { "AEmb", OrderIds.manaburn },
				{ "Ambt", OrderIds.recharge } };
		for (final Object[] each : cases) {
			final ContinuedGame game = gameOf((String) each[0]);
			final CUnit unit = game.place("x0a1", 0, 1000, 1000);
			final CUnit without = game.place(BehaviorSpells.PLAIN, 0, 1300, 1000);
			assertHeardAndIdle(game, unit, (Integer) each[1]);
			assertRefused(game, without, (Integer) each[1]);
			game.close();
		}
	}

	@Test
	void anOrderThatNeedsATargetIsHeardForAbilitiesOfTheBehaviorFiles() throws IOException {
		final Object[][] cases = { { "AOhx", OrderIds.hex }, { "Asac", OrderIds.sacrifice },
				{ "Acor", OrderIds.corrosivebreath }, { "Afrz", OrderIds.freezingbreath } };
		for (final Object[] each : cases) {
			final ContinuedGame game = game("", "", (String) each[0], "Alam");
			game.game.getPlayer(0).setGold(5000);
			game.game.getPlayer(0).setLumber(5000);
			game.game.getPlayer(0).setFoodCap(100);
			final CUnit unit = game.place(BehaviorSpells.caster((String) each[0]), 0, 1000, 1000);
			final CUnit without = game.place(BehaviorSpells.PLAIN, 0, 1300, 1000);
			assertHeardAndIdle(game, unit, (Integer) each[1]);
			assertRefused(game, without, (Integer) each[1]);
			game.close();
		}
	}

	@Test
	void anItemThatNeedsATargetIsHeardWithoutOne() throws IOException {
		for (final String code : new String[] { "AHtb", "AIhe", "AEbl" }) {
			final ContinuedGame game = game(
					BehaviorSpells.type("Xh02", "STR=22", "AGI=13", "INT=17", "Primary=STR", "Propernames=First",
							"nameCount=1", "abilList=AInv"),
					ability(code, "").replace("[" + code + "]", "[xpnt]"), "AHds");
			final CUnit hero = game.place("Xh02", 0, 1000, 1000);
			final CItem item = game.game.createItem(War3ID.fromString("xi0c"), 1000, 1000);
			game.call("UnitAddItem", hero, item);
			game.said.clear();
			final boolean used = ((BooleanJassValue) game.call("UnitUseItem", hero, item)).getValue();
			final List<String> heard = heard(game, hero);
			if (code.equals("AIhe")) {
				assertEquals(List.of(), heard, "a potion at full life");
			}
			else {
				assertTrue(used, code);
				assertEquals(List.of(ORDER + " " + OrderIds.itemUseFirst(false)), heard, code);
				assertEquals(0, hero.getInventoryData().getSlot(item), code);
			}
			game.close();
		}
	}

	@Test
	void aTransportTakesTheOrderToUnloadAnyUnit() throws IOException {
		final ContinuedGame game = game("", "", "AHds");
		final CUnit zeppelin = game.place(BehaviorSpells.TRANSPORT, 0, 1000, 1000);
		final CUnit footman = game.place(BehaviorSpells.PLAIN, 0, 1100, 1000);
		assertTrue(order(game, zeppelin, OrderIds.unload, footman));
		assertEquals(List.of(TARGET_ORDER + " " + OrderIds.unload), heard(game, zeppelin));
		assertTrue(order(game, zeppelin, OrderIds.load, footman));
		game.playTo(30);
		assertSame(zeppelin, footman.getLoadedIn());
		assertTrue(order(game, zeppelin, OrderIds.unload, footman));
		assertEquals(List.of(TARGET_ORDER + " " + OrderIds.unload), heard(game, zeppelin));
		game.playTo(60);
		assertNull(footman.getLoadedIn());
		assertFalse(order(game, footman, OrderIds.unload, zeppelin));
		game.close();
	}

	@Test
	void aScriptDoesNotLoadAPausedUnit() throws IOException {
		final ContinuedGame game = game("", "", "AHds");
		final CUnit zeppelin = game.place(BehaviorSpells.TRANSPORT, 0, 1000, 1000);
		final CUnit footman = game.place(BehaviorSpells.PLAIN, 0, 1100, 1000);
		footman.pauseByScript(true, game.game);
		assertFalse(order(game, zeppelin, OrderIds.load, footman));
		assertEquals(List.of(), heard(game, zeppelin));
		assertHeardAndIdle(game, zeppelin, OrderIds.load);
		assertNull(footman.getLoadedIn());
		footman.pauseByScript(false, game.game);
		assertTrue(order(game, zeppelin, OrderIds.load, footman));
		game.playTo(game.game.getGameTurnTick() + 30);
		assertSame(zeppelin, footman.getLoadedIn());
		game.close();
	}

	@Test
	void aMeatWagonWithoutACorpseInRangeRefusesToLoadOne() throws IOException {
		final ContinuedGame game = game(BehaviorSpells.type("x0a1", "abilList=Amtc,Amel"),
				ability("Amtc", "").replace("DataA1=1\n", "DataA1=8\n")
						+ ability("Amel", "").replace(TARGETS, "targs1=ground,dead,friend,enemy,neutral\n"),
				"AHds");
		final CUnit wagon = game.place("x0a1", 0, 1000, 1000);
		game.place(BehaviorSpells.PLAIN, 0, 1100, 1000);
		assertRefused(game, wagon, OrderIds.loadcorpse);
		assertSame(wagon.getStopBehavior(), wagon.getCurrentBehavior());
		game.close();
	}

	@Test
	void aWispDoesNotRenewAPausedFootman() throws IOException {
		for (final String targets : new String[] { TARGETS, "targs1=ground,structure,friend,mechanical\n",
				"targs1=ground,structure,friend\n" }) {
			final ContinuedGame game = game(BehaviorSpells.type("x0a1", "abilList=Aren"),
					ability("Aren", "").replace(TARGETS, targets), "AHds");
			final CUnit wisp = game.place("x0a1", 0, 1000, 1000);
			final CUnit footman = game.place(BehaviorSpells.PLAIN, 0, 1100, 1000);
			footman.pauseByScript(true, game.game);
			assertFalse(order(game, wisp, OrderIds.renew, footman), targets);
			assertEquals(List.of(), heard(game, wisp));
			assertHeardAndIdle(game, wisp, OrderIds.renew);
			final CUnit machine = game.place(BehaviorSpells.MACHINE, 0, 1200, 1000);
			machine.setLife(game.game, 100);
			assertTrue(order(game, wisp, OrderIds.renew, machine), targets);
			game.close();
		}
	}
}
