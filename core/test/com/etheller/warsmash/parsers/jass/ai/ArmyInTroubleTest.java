package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** A computer player's attack group in places and against enemies that could leave it standing or running about. */
class ArmyInTroubleTest {
	private static final float HOME = 2000;
	private static final float Y = 6900;

	private AIPlayersWorld world;
	private CSimulation game;
	private AIController ai;
	private AICaptain group;

	@BeforeEach
	void setUp() throws Exception {
		this.world = AIPlayersWorld.withScripts(
				"function main takes nothing returns nothing\ncall StopGathering()\nendfunction\n", null);
		this.game = this.world.game;
		for (final CUnit unit : new ArrayList<>(this.game.getUnitsIncludingNew())) {
			this.game.removeUnit(unit);
		}
		this.game.update();
		this.ai = this.world.ai.get(0).getController();
		this.group = this.ai.attackCaptain;
		this.group.setHome(HOME, Y);
		this.ai.defenseCaptain.setHome(HOME, Y);
	}

	private CUnit unit(final String type, final int player, final float x, final float y) {
		return this.game.createUnit(War3ID.fromString(type), player, x, y, 0);
	}

	private List<CUnit> members(final String type, final int count, final float x, final float y) {
		final List<CUnit> members = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			final CUnit member = unit(type, 0, x + ((i % 3) * 70), y + ((i / 3) * 70));
			this.group.addMember(member);
			members.add(member);
		}
		return members;
	}

	private void seconds(final int seconds) {
		for (int i = 0; i < (seconds * 20); i++) {
			this.game.update();
		}
	}

	private void within(final int seconds, final String what, final BooleanSupplier happened) {
		for (int i = 0; i < seconds; i++) {
			seconds(1);
			if (happened.getAsBoolean()) {
				return;
			}
		}
		assertTrue(happened.getAsBoolean(), what + " within " + seconds + " seconds");
	}

	private static float away(final CUnit unit, final CUnit other) {
		return AIUnits.distance(unit.getX(), unit.getY(), other.getX(), other.getY());
	}

	/** Trees all round a place, half a side away from it. */
	private void ringOfTrees(final float x, final float y, final float half) {
		for (float along = -half; along <= half; along += 90) {
			this.world.tree(x + along, y - half);
			this.world.tree(x + along, y + half);
			this.world.tree(x - half, y + along);
			this.world.tree(x + half, y + along);
		}
	}

	@Test
	void membersCalledToTheTownOnTheirWayToAGoalGetThere() {
		final CUnit goal = unit("bFar", 1, 9500, Y);
		unit("aHal", 0, 2600, Y);
		final CUnit attacker = unit("bFoo", 1, 3000, Y);
		attacker.setMaximumLife(100000);
		attacker.setLife(this.game, 100000);
		final List<CUnit> fighters = members("aSho", 5, 9000, Y);
		final List<CUnit> marching = members("aFoo", 3, 8100, Y);
		this.game.update();
		this.ai.attackMoveXY((int) goal.getX(), (int) goal.getY());
		for (final CUnit fighter : fighters) {
			fighter.order(this.game, OrderIds.attack, goal);
		}
		seconds(1);
		AIAttack.defendTown(this.ai, attacker, new AbilityPointTarget(attacker.getX(), attacker.getY()));
		final float[] nearest = new float[marching.size()];
		Arrays.fill(nearest, Float.MAX_VALUE);
		for (int i = 0; i < 26; i++) {
			seconds(1);
			for (int j = 0; j < nearest.length; j++) {
				final float away = away(marching.get(j), attacker);
				assertTrue((away < 700) || (away < nearest[j]), "turned round " + away + " from the attacker");
				nearest[j] = Math.min(nearest[j], away);
			}
		}
		for (final CUnit unit : marching) {
			assertSame(attacker, AIAttack.targetOf(unit));
		}
	}

	private void assertGoesHome() {
		within(25, "home", () -> AIAttack.isCaptainHome(this.ai));
	}

	@Test
	void aGroupDoesNotStandBesideAnInvulnerableEnemyForEver() {
		members("aFoo", 3, 5000, Y);
		members("aSho", 3, 5000, Y + 200);
		final CUnit enemy = unit("bFoo", 1, 5300, Y);
		enemy.setInvulnerable(this.game, true);
		enemy.setPaused(true, this.game);
		assertGoesHome();
	}

	@Test
	void aGroupThatCannotStrikeUpwardsDoesNotStandBelowAFlyerForEver() {
		members("aFoo", 4, 5000, Y);
		unit("bFly", 1, 5300, Y).setDisableAttacks(true);
		assertGoesHome();
	}

	@Test
	void aGroupStaysBesideAnEnemyOneOfItCanStrike() {
		members("aFoo", 4, 5000, Y);
		members("aSho", 1, 5000, Y + 200);
		final CUnit flyer = unit("bFly", 1, 5300, Y);
		flyer.setDisableAttacks(true);
		flyer.setMaximumLife(100000);
		flyer.setLife(this.game, 100000);
		seconds(10);
		assertFalse(AIAttack.isCaptainHome(this.ai));
		assertTrue(AIAttack.isInCombat(this.ai));
	}

	@Test
	void aHeroThatHasShieldedHimselfFightsOnWithoutAGoal() {
		final CUnit hero = members("AHer", 1, 5000, Y).get(0);
		final CUnit enemy = unit("bFoo", 1, 5400, Y);
		enemy.setMaximumLife(100000);
		enemy.setLife(this.game, 100000);
		this.game.update();
		hero.order(this.game, OrderIds.attack, enemy);
		seconds(2);
		hero.getHeroData().selectHeroSkill(this.game, hero, War3ID.fromString("AHds"));
		assertTrue(hero.order(this.game, OrderIds.divineshield, null));
		this.game.update();
		assertTrue(hero.isInvulnerable());
		assertNull(AIAttack.targetOf(hero));
		seconds(3);
		assertSame(enemy, AIAttack.targetOf(hero));
	}

	@Test
	void aHallInARingOfTreesIsShotDownFromOutside() {
		final CUnit hall = unit("bHal", 1, 8000, Y);
		ringOfTrees(8000, Y, 420);
		members("aFoo", 3, HOME, Y);
		members("aSho", 5, HOME, Y + 200);
		this.game.update();
		this.ai.attackMoveKill(hall);
		within(180, "the hall falls", hall::isDead);
		within(60, "home", () -> AIAttack.isCaptainHome(this.ai));
	}

	@Test
	void aGoalNobodyCanReachOrSeeSendsTheGroupHome() {
		for (final String type : new String[] { "bFly", "xSha" }) {
			this.group.setHome(HOME, Y);
			members("aFoo", 4, HOME, Y);
			final CUnit goal = unit(type, 1, 6000, Y);
			goal.setDisableAttacks(true);
			this.game.update();
			this.ai.attackMoveKill(goal);
			within(20, "on its way to " + type, () -> this.group.getCenterX() > (HOME + 1500));
			within(90, "back from " + type, () -> !this.group.hasGoal() && AIAttack.isCaptainHome(this.ai));
			assertEquals(4, this.group.size());
			this.game.removeUnit(goal);
			for (final CUnit unit : new ArrayList<>(this.group.getMembers())) {
				this.game.removeUnit(unit);
			}
			seconds(1);
		}
	}
}
