package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStun;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimedLife;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorStun;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;

/** A unit whose time is over dies then, once, whatever it is doing and whatever has become of it. */
class EndOfTimedLifeTest {
	private static final int GIVEN = 5;
	private static final int STATE_FROM = 20;
	private static final int SAVED = 45;
	/** Three seconds after the time was given. */
	private static final int OVER = GIVEN + 60;

	private enum State {
		NOTHING, WALKS, AT_ITS_CAST_POINT, CHANNELS, STUNNED, HEXED, CYCLONED, ASLEEP, PAUSED, HIDDEN, INVULNERABLE, TAKEN_OVER, OTHER_FORM,
		CARRIES_ONE, HOLDS_AN_ITEM, HARVESTS, SUMMONER_DEAD, SUMMONER_GONE, SUMMONER_GIVEN, KILLED_BEFORE
	}

	private static final class Scene extends ContinuedGame.Story {
		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			final String man = OldSaveWorld.FIGHTER.replace("weapsOn=1", "weapsOn=0").replace("castpt=0.3", "castpt=6")
					.replace("type=mechanical", "type=") + "\nregenHP=0\nacquire=0\nHP=900\nmanaN=900\nmana0=900\ncargoSize=1\n";
			return "[x0m1]\n" + man + "abilList=AHtb,AHbz,AInv,Ahar\n[x0m2]\n" + man + "[x0m3]\n" + man.replace("castpt=6", "castpt=0") + "abilList=AHbz\n[x0e1]\n"
					+ man.replace("castpt=6", "castpt=0") + "abilList=AOhx,Acyc,AUsl\n[x0z1]\n" + man + "abilList=Acar,Aloa,Adro\n[x0w1]\n"
					+ man.replace("castpt=6", "castpt=0") + "abilList=AOsf\n[x0s1]\n" + man + "abilList=AHtb,AHbz,AInv,Ahar\n";
		}

		@Override
		String items() {
			return "[xi01]\nHP=75\ndroppable=1\nabilList=\n";
		}

		@Override
		String destructables() {
			return "[xt01]\nHP=500\ntargType=tree\npathTex=own4\n";
		}

		@Override
		String abilities() {
			final String all = "targs1=ground,air,friend,enemy,player,organic,mechanical,vuln,invu\n";
			final String holds = "levels=1\nCost1=10\nRng1=900\nDur1=20\nHeroDur1=20\n" + all;
			return "[AHtb]\ncode=AHtb\nDataA1=1\n" + holds + "[AHbz]\ncode=AHbz\nDataA1=9\nDataB1=1\nDataC1=1\nDataF1=1\nArea1=200\nCast1=1\n"
					+ holds + "[AOhx]\ncode=AOhx\nDataA1=0\nDataB1=x0m2\nDataC1=x0m2\nDataD1=x0m2\nDataE1=x0m2\nBuffID1=BOhx\n" + holds + "[Acyc]\ncode=Acyc\nBuffID1=Bcyc\n" + holds
					+ "[AUsl]\ncode=AUsl\nBuffID1=BUsl\n" + holds + "[AInv]\ncode=AInv\nlevels=1\nDataA1=6\nDataB1=0\nDataC1=1\nDataD1=1\nDataE1=1\n"
					+ "[Ahar]\ncode=Ahar\nlevels=1\nDataA1=1\nDataB1=100\nDataC1=5\nRng1=116\nDur1=0.5\ntargs1=ground,tree,structure\n"
					+ "[Acar]\ncode=Acar\nlevels=1\nDataA1=8\nDur1=0.1\nRng1=900\n" + all + "[Aloa]\ncode=Aloa\nlevels=1\nRng1=900\n" + all
					+ "[Adro]\ncode=Adro\nlevels=1\nRng1=900\n" + all
					+ "[AOsf]\ncode=AOsf\nlevels=1\nDataB1=2\nUnitID1=x0s1\nBuffID1=BOsf\nDur1=3\nHeroDur1=3\n";
		}

		@Override
		void placed(final ContinuedGame game) {
			game.game.createDestructable(War3ID.fromString("xt01"), 1088, 1216, 0, 1, 0);
		}
	}

	/** What became of it, and when. */
	private static String story(final State state, final boolean saved) throws IOException {
		ContinuedGame game = new ContinuedGame(new Scene());
		game.playTo(1);
		CUnit made = game.place(state == State.CHANNELS ? "x0m3" : "x0m1", 0, 1000, 1000);
		final CUnit enemy = game.place("x0e1", 1, 1300, 1000);
		final CUnit ship = game.place("x0z1", 0, 1000, 1150);
		final CUnit summoner = game.place("x0w1", 0, 700, 1000);
		// The computer player would break the channel.
		enemy.setMana(0);
		game.playTo(GIVEN);
		final boolean summoned = state.name().startsWith("SUMMONER");
		CUnit timed = made;
		if (summoned) {
			order(game, summoner, "AOsf", OrderIds.spiritwolf);
			game.playTo(STATE_FROM);
			for (final CUnit unit : game.game.getUnits()) {
				if (unit.getTypeId().toString().equals("x0s1")) {
					timed = unit;
				}
			}
			assertEquals("x0s1", timed.getTypeId().toString(), state.toString());
		}
		else {
			timed = state == State.CARRIES_ONE ? ship : made;
			timed.add(game.game, new CBuffTimedLife(game.game.getHandleIdAllocator().createId(), War3ID.fromString("BTLF"), 3, false));
			game.playTo(STATE_FROM);
		}
		if ((state == State.HEXED) || (state == State.CYCLONED) || (state == State.ASLEEP)) {
			enemy.setMana(10);
		}
		become(game, state, made, enemy, ship, summoner);
		game.playTo(SAVED);
		check(state, made);
		if (saved) {
			final int number = timed.getScriptHandleId();
			final ContinuedGame loaded = game.savedAndLoaded();
			loaded.said.addAll(0, game.said);
			made = (CUnit) loaded.told(made.getScriptHandleId());
			game.close();
			game = loaded;
			timed = (CUnit) loaded.told(number);
		}
		int died = timed.isDead() ? game.game.getGameTurnTick() : -1;
		for (int step = SAVED + 1; step <= (OVER + 100); step++) {
			if ((step == (SAVED + 40)) && (state == State.PAUSED)) {
				timed.setPaused(false, game.game);
			}
			game.playTo(step);
			if ((died < 0) && timed.isDead()) {
				died = step;
			}
		}
		int deaths = 0;
		for (final String line : game.said) {
			deaths += line.contains("event 20 ") && line.contains("unit " + timed.getScriptHandleId() + " ") ? 1 : 0;
		}
		if (state == State.CARRIES_ONE) {
			assertFalse(made.isDead() || made.isHidden(), "the passenger of a ship whose time is over");
		}
		game.close();
		return "died " + died + " told " + deaths;
	}

	/** Without this a state that never came about would pass. */
	private static void check(final State state, final CUnit made) {
		final boolean is = switch (state) {
		case WALKS -> made.getCurrentOrderId() == OrderIds.move;
		case AT_ITS_CAST_POINT -> made.getCurrentOrderId() == OrderIds.thunderbolt;
		case CHANNELS -> (made.getCurrentOrderId() == OrderIds.blizzard) && made.getCurrentBehavior().isChanneling();
		case STUNNED, CYCLONED, ASLEEP -> made.getCurrentBehavior() instanceof CBehaviorStun;
		case HEXED -> made.getAbilityByRawcode(War3ID.fromString("BOhx")) != null;
		case CARRIES_ONE -> made.isHidden();
		case HARVESTS -> made.getCurrentOrderId() == OrderIds.harvest;
		default -> true;
		};
		assertTrue(is, state.toString());
	}

	private static void order(final ContinuedGame game, final CUnit unit, final String ability, final int order) {
		new CPlayerUnitOrderExecutor(game.game, unit.getPlayerIndex())
				.issueImmediateOrder(unit.getHandleId(), ContinuedGame.ability(unit, ability), order, false);
	}

	private static void order(final ContinuedGame game, final CUnit unit, final String ability, final int order, final int target) {
		new CPlayerUnitOrderExecutor(game.game, unit.getPlayerIndex())
				.issueTargetOrder(unit.getHandleId(), ContinuedGame.ability(unit, ability), order, target, false);
	}

	private static void become(final ContinuedGame game, final State state, final CUnit made, final CUnit enemy, final CUnit ship,
			final CUnit summoner) {
		final CSimulation g = game.game;
		switch (state) {
		case WALKS -> new CPlayerUnitOrderExecutor(g, 0).issuePointOrder(made.getHandleId(), ContinuedGame.ability(made, "CAbilityMove"),
				OrderIds.move, 2400, 1000, false);
		case AT_ITS_CAST_POINT -> order(game, made, "AHtb", OrderIds.thunderbolt, enemy.getHandleId());
		case CHANNELS -> new CPlayerUnitOrderExecutor(g, 0)
				.issuePointOrder(made.getHandleId(), ContinuedGame.ability(made, "AHbz"), OrderIds.blizzard, 1300, 1000, false);
		case STUNNED -> made.add(g, new CBuffStun(g.getHandleIdAllocator().createId(), War3ID.fromString("BPSE"), 20));
		case HEXED -> order(game, enemy, "AOhx", OrderIds.hex, made.getHandleId());
		case CYCLONED -> order(game, enemy, "Acyc", OrderIds.cyclone, made.getHandleId());
		case ASLEEP -> order(game, enemy, "AUsl", OrderIds.sleep, made.getHandleId());
		case PAUSED -> made.setPaused(true, g);
		case HIDDEN -> made.setHidden(true);
		case INVULNERABLE -> made.setInvulnerable(g, true);
		case TAKEN_OVER -> made.setPlayerIndex(g, 1, true);
		case OTHER_FORM -> made.setTypeId(g, War3ID.fromString("x0m2"), true);
		case CARRIES_ONE -> order(game, ship, "Aloa", OrderIds.load, made.getHandleId());
		case HOLDS_AN_ITEM -> made.getInventoryData().giveItem(g, made, g.createItem(War3ID.fromString("xi01"), 1000, 1000), false);
		case HARVESTS -> order(game, made, "Ahar", OrderIds.harvest, g.getDestructables().get(0).getHandleId());
		case SUMMONER_DEAD -> summoner.kill(g);
		case SUMMONER_GONE -> g.removeUnit(summoner);
		case SUMMONER_GIVEN -> summoner.setPlayerIndex(g, 1, true);
		case KILLED_BEFORE -> made.kill(g);
		default -> {
		}
		}
	}

	@Test
	void itDiesOnceWhenItsTimeIsOver() throws IOException {
		final StringBuilder wrong = new StringBuilder();
		for (final State state : State.values()) {
			// The time stands still for one that a script has paused.
			final int at = state == State.PAUSED ? OVER + 20 : state == State.KILLED_BEFORE ? SAVED : OVER;
			final String expected = "died " + at + " told 1";
			for (final boolean saved : new boolean[] { false, true }) {
				final String story = story(state, saved);
				if (!expected.equals(story)) {
					wrong.append(state).append(saved ? " saved " : " ").append(story).append(" expected ").append(expected).append('\n');
				}
			}
		}
		assertEquals("", wrong.toString());
	}
}
