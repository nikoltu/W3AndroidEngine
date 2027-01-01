package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CGroupMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandLog;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;

/** Faults that the search of {@link RandomGamesTest} found, each with the least that still shows it. */
class FoundByRandomGamesTest {
	private final List<CPlayerCommandLog.Entry> commands = new ArrayList<>();

	private void at(final int step, final int player, final Consumer<CPlayerUnitOrderListener> command) {
		this.commands.addAll(RandomGames.commands(step, player, command));
	}

	/** A script that does something when a unit is ordered to a point (39) or when a unit has gone aboard (51). */
	private static RandomWorld answering(final RandomWorld.Kind kind, final int event, final Consumer<ContinuedGame> order,
			final String... lines) {
		final String answer = "function Answer takes nothing returns nothing\nlocal unit u = GetTriggerUnit()\n"
				+ "if not busy then\nset busy = true\n" + String.join("\n", lines) + "\nset busy = false\nendif\nendfunction\n"
				+ "function Hear takes nothing returns nothing\nlocal trigger t = CreateTrigger()\n"
				+ "call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent(" + event
				+ "), null)\ncall TriggerAddAction(t, function Answer)\nendfunction\n";
		return new RandomWorld(kind, answer, "call Hear()") {
			@Override
			void before(final int step, final ContinuedGame game) {
				super.before(step, game);
				if (step == 5) {
					order.accept(game);
				}
			}
		};
	}

	@Test
	void anAuraLetsGoOfWhatIsRemoved() {
		at(70, 1, to -> to.chatMessage(0, 0, "-d02012826"));
		at(76, 0, to -> to.chatMessage(0, 0, "-d07008323"));
		assertEquals("", RandomGames.play(new RandomWorld(RandomWorld.Kind.SPELLS, this.commands)).fault);
	}

	/** The site is in reach at once, and a script sends the worker for a walk in the event of the build order. */
	@Test
	void aBuildingIsPaidThoughAScriptMovesTheWorkerInItsOrder() throws IOException {
		final ContinuedGame game = new ContinuedGame(answering(RandomWorld.Kind.TOWN, 39, played -> {
			final CUnit worker = played.unit("x002", 0, 0);
			played.order(worker, "CAbilityHumanBuild", RandomWorld.id("x0b5").getValue(),
					128 * Math.round(worker.getX() / 128), 128 * (1 + Math.round(worker.getY() / 128)), false);
		}, "call IssuePointOrder(u, \"move\", 3000, 3000)"));
		game.playTo(5);
		assertEquals(3000, game.game.getPlayer(0).getGold());
		game.playTo(8);
		assertEquals(true, game.unit("x0b5", 0, 1).isConstructing());
		assertEquals(2940, game.game.getPlayer(0).getGold());
		game.close();
	}

	/** The unit has gone aboard and the transport has yet to look for it: then a script shows it again. */
	@Test
	void aUnitIsAboardOnceThoughAScriptShowsIt() throws IOException {
		final ContinuedGame game = new ContinuedGame(answering(RandomWorld.Kind.TRANSPORTS, 51, played -> {
			final CUnit passenger = played.unit("x001", 0, 0);
			final CUnit carrier = played.unit("x0z1", 0, 0);
			passenger.setPoint(carrier.getX() + 60, carrier.getY(), played.game.getWorldCollision(),
					played.game.getRegionManager());
			played.order(passenger, "CAbilityMove", OrderIds.smart, carrier.getHandleId(), false);
		}, "call ShowUnit(u, true)"));
		game.playTo(8);
		final CUnit carrier = game.unit("x0z1", 0, 0);
		assertSame(carrier, game.unit("x001", 0, 0).getLoadedIn());
		assertEquals(1, carrier.getCargoData().getCargoCount());
		game.close();
	}

	/** A script gives a caster away when its spell ends (276), here because it dies. */
	@Test
	void aUnitGivenAwayWhileItDiesIsCountedByNobody() throws IOException {
		final ContinuedGame game = new ContinuedGame(answering(RandomWorld.Kind.SPELLS, 276, played -> {
		}, "call SetUnitOwner(u, Player(1), true)"));
		game.playTo(5);
		final CUnit caster = game.unit("x00c", 0, 0);
		final int others = game.game.getPlayer(1).getTechtreeUnlocked(caster.getTypeId());
		final int own = game.game.getPlayer(0).getTechtreeUnlocked(caster.getTypeId());
		caster.order(game.game, OrderIds.slow, game.unit("x001", 0, 0));
		game.playTo(8);
		caster.kill(game.game);
		assertEquals(1, caster.getPlayerIndex());
		assertEquals(own - 1, game.game.getPlayer(0).getTechtreeUnlocked(caster.getTypeId()));
		assertEquals(others, game.game.getPlayer(1).getTechtreeUnlocked(caster.getTypeId()));
		game.close();
	}

	@Test
	void anAuraSwitchedOffAndOnBesideItsDeadHeroStillLetsGoOfTheUnitsAround() throws IOException {
		final ContinuedGame game = new ContinuedGame(new RandomWorld(RandomWorld.Kind.SHORES, List.of()));
		game.playTo(30);
		final CUnit hero = game.unit("x00c", 0, 0);
		assertTrue(aurasOf(hero, game) > 1, "units in the aura");
		final War3ID aura = War3ID.fromString("AHad");
		hero.kill(game.game);
		game.playTo(35);
		game.game.getPlayer(0).setAbilityEnabled(game.game, aura, false);
		game.playTo(40);
		game.game.getPlayer(0).setAbilityEnabled(game.game, aura, true);
		game.playTo(41);
		assertTrue(aurasOf(hero, game) > 0, "they keep it until the second check after the death");
		game.playTo(30 + (20 * 6));
		assertEquals(0, aurasOf(hero, game));
		game.close();
	}

	private static long aurasOf(final CUnit hero, final ContinuedGame game) {
		return game.game.getUnits().stream().flatMap(unit -> unit.getAbilities().stream())
				.filter(ability -> (ability instanceof ABBuff) && "BHad".equals(ability.getAlias().toString())
						&& (TestObjects.get(ability, "sourceUnit") == hero))
				.count();
	}

	@Test
	void aFighterThatHasNotStruckYetThrowsPhoenixFireAtOneThatEvadesIt() throws IOException {
		final ContinuedGame game = new ContinuedGame(
				new SpellPairs.Meeting("AEev", SpellPairs.On.CARRIED, "Apxf", SpellPairs.On.CARRIED, true));
		game.playTo(60);
		assertTrue(game.unit("x002", 0, 0).getLife() < game.unit("x002", 0, 0).getMaximumLife(), "burnt");
		game.close();
	}

	@Test
	void anOrderAtAUnitThatIsGoneWhenItArrivesIsNoOrder() throws IOException {
		final ContinuedGame game = new ContinuedGame(new RandomWorld(RandomWorld.Kind.LUA, List.of()));
		game.playTo(10);
		final CUnit target = game.unit("x001", 1, 0);
		game.game.removeUnit(target);
		game.playTo(15);
		final int told = game.said.size();
		final CUnit building = game.unit("x0u1", 0, 0);
		building.getAbilities().forEach(ability -> game.game.getDefaultPlayerUnitOrderExecutor(0).issueTargetOrder(
				building.getHandleId(), ability.getHandleId(), OrderIds.smart, target.getHandleId(), false));
		game.playTo(16);
		assertEquals(told, game.said.size());
		game.close();
	}

	@Test
	void aGroupThatAttackMovedKeepsNoneOfItsUnitsThatAreGone() throws IOException {
		final ContinuedGame game = new ContinuedGame(new RandomWorld(RandomWorld.Kind.HEROES, List.of()));
		game.playTo(5);
		final CUnit stays = game.place("x001", 0, 300, 3400);
		final CUnit killed = game.place("x001", 0, 400, 3400);
		final CUnit sentAway = game.place("x001", 0, 300, 3500);
		game.playTo(6);
		for (final CUnit unit : List.of(stays, killed, sentAway)) {
			unit.order(game.game, OrderIds.attack, new AbilityPointTarget(900, 3400));
		}
		game.playTo(7);
		CGroupMove.linkMoving(List.of(stays, killed, sentAway), false);
		final Object group = stays.getMoveBehavior().getGroup();
		assertEquals(List.of(stays, killed, sentAway), TestObjects.get(group, "members"));
		sentAway.order(game.game, OrderIds.stop, null);
		game.playTo(9);
		game.game.removeUnit(killed);
		game.game.removeUnit(sentAway);
		game.playTo(12);
		assertEquals(List.of(stays), TestObjects.get(group, "members"));
		game.close();
	}
}
