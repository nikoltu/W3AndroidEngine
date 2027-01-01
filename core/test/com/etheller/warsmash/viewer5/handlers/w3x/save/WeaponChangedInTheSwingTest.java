package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackMissile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackMissileBounce;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Orders and changes of the weapon before the blow, with the missile in the air and while the next attack is waited for. */
class WeaponChangedInTheSwingTest {
	private static final int ORDERED = 5;
	private static final int END = 120;
	private static final String[] WEAPONS = { "normal", "instant", "missile", "msplash", "artillery", "mline", "mbounce" };
	private static final int[] MOMENTS = { 2, 7, 11, 19, 27 };

	enum Change {
		NONE, STOP, HOLD, OTHER_TARGET, MOVE, ONCE, FASTEST, SLOWEST, LONG_COOLDOWN, NO_DAMAGE_POINT, MORE_DAMAGE, SLOW_MISSILE, SWITCHED_OFF
	}

	private static final class Scene extends AttackInItsEventsTest.Fight {
		private final String weapon;
		private final Change change;
		private final int moment;

		Scene(final String weapon, final Change change, final int moment) {
			this.weapon = weapon;
			this.change = change;
			this.moment = moment;
		}

		@Override
		String units() {
			final String man = MissilesMeetChangesTest.MAN.replace("HP=1000", "HP=90000");
			final String shot = MissilesMeetChangesTest.SHOT.replace("cool1=60", "cool1=1.4").replace("dmgpt1=0.2",
					"dmgpt1=0.4\nbackSw1=0.4");
			return super.units() + "[x0w1]\n" + man + shot + "MissileHoming=1\nweapTp1=" + this.weapon + "\n"
					+ (this.weapon.equals("normal") ? "rangeN1=90\n" : "")
					+ (this.weapon.equals("mbounce") ? "Farea1=700\ntargCount1=3\n" : "") + "[x0v1]\n" + man + "weapsOn=0\n";
		}

		private void attack(final ContinuedGame game, final int order, final int target) {
			game.order(game.game.getUnits().get(0), "CAbilityAttack", order,
					game.game.getUnits().get(target).getHandleId(), false);
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				final float away = this.weapon.equals("normal") ? 80 : 500;
				ShopsInTheirEventsTest.put(game, "x0w1", 0, 1000, 1000);
				ShopsInTheirEventsTest.put(game, "x0v1", 1, 1000 + away, 1000);
				ShopsInTheirEventsTest.put(game, "x0v1", 1, 1000, 1000 + away);
			}
			if (step == ORDERED) {
				attack(game, OrderIds.attack, 1);
			}
			if (step == (ORDERED + this.moment)) {
				change(game, game.game.getUnits().get(0));
			}
		}

		private void change(final ContinuedGame game, final CUnit by) {
			final CUnitAttack attack = by.getUnitSpecificAttacks().get(0);
			switch (this.change) {
			case STOP:
				game.order(by, "CAbilityMove", OrderIds.stop, false);
				break;
			case HOLD:
				game.order(by, "CAbilityMove", OrderIds.holdposition, false);
				break;
			case OTHER_TARGET:
				attack(game, OrderIds.attack, 2);
				break;
			case MOVE:
				game.order(by, "CAbilityMove", OrderIds.move, 950, 950, false);
				break;
			case ONCE:
				attack(game, OrderIds.attackonce, 1);
				break;
			case FASTEST:
				attack.setAttackSpeedBonus(100);
				break;
			case SLOWEST:
				attack.setAttackSpeedBonus(-100);
				break;
			case LONG_COOLDOWN:
				attack.setCooldownTime(5);
				break;
			case NO_DAMAGE_POINT:
				attack.setAnimationDamagePoint(0);
				break;
			case MORE_DAMAGE:
				attack.setDamageBase(500);
				break;
			case SLOW_MISSILE:
				if (attack instanceof CUnitAttackMissile) {
					((CUnitAttackMissile) attack).setProjectileSpeed(350);
				}
				break;
			case SWITCHED_OFF:
				attack.setScriptEnabled(false);
				break;
			default:
				break;
			}
		}
	}

	/** When the unit aimed at first was hit and with how much, in steps after the order, and what the attacker does at the end. */
	private static String play(final Scene scene, final int savedAt) throws IOException {
		ContinuedGame game = new ContinuedGame(scene);
		try {
			final StringBuilder hits = new StringBuilder();
			game.playTo(ORDERED - 1);
			float life = game.game.getUnits().get(1).getLife();
			for (int step = ORDERED; step < END; step++) {
				game.playTo(step);
				if (step == savedAt) {
					final ContinuedGame loaded = ContinuedGame.load(scene, game.save());
					game.close();
					game = loaded;
				}
				final float now = game.game.getUnits().get(1).getLife();
				if (now < life) {
					hits.append(step - ORDERED).append(':').append(Math.round(life - now)).append(' ');
				}
				life = now;
			}
			return hits.append(game.game.getUnits().get(0).getCurrentBehavior().getClass().getSimpleName()).toString();
		}
		finally {
			game.close();
		}
	}

	/** The hits of a weapon without a missile come as much earlier as the missile flies. */
	@ParameterizedTest
	@EnumSource(Change.class)
	void weaponsOfEveryKindAgreeAndASavedGameGoesOnTheSame(final Change change) throws IOException {
		for (final int moment : MOMENTS) {
			String atOnce = null;
			String flying = null;
			for (final String weapon : WEAPONS) {
				final String name = weapon + " " + change + " at " + moment;
				final Scene scene = new Scene(weapon, change, moment);
				final String hits = play(scene, -1);
				assertEquals(hits, play(new Scene(weapon, change, moment), ORDERED + moment + 1), name + " saved");
				if (weapon.equals("normal") || weapon.equals("instant")) {
					atOnce = atOnce == null ? hits : atOnce;
					assertEquals(atOnce, hits, name);
				}
				else if ((change != Change.OTHER_TARGET) || !weapon.equals("mbounce")) {
					flying = flying == null ? hits : flying;
					assertEquals(flying, hits, name);
				}
			}
		}
	}

	@Test
	void theTimesAreThoseOfTheData() throws IOException {
		assertEquals("11:100 39:100 67:100 95:100 CBehaviorAttack", play(new Scene("instant", Change.NONE, 2), -1));
		assertEquals("26:100 54:501 82:501 110:501 CBehaviorAttack",
				play(new Scene("missile", Change.MORE_DAMAGE, 19), -1));
		// An attack five times as fast and no faster, one that takes ten times as long and no longer.
		assertEquals("11:100 17:100 23:100", play(new Scene("instant", Change.FASTEST, 11), -1).substring(0, 20));
		assertEquals("43:100 CBehaviorAttack", play(new Scene("instant", Change.SLOWEST, 2), -1));
	}

	/** Three in a row, each in reach of the one before. */
	private static final class Chain extends AttackInItsEventsTest.Fight {
		private final int lowered;

		Chain(final int lowered) {
			this.lowered = lowered;
		}

		@Override
		String units() {
			final String man = MissilesMeetChangesTest.MAN;
			return super.units() + "[x0w1]\n" + man + MissilesMeetChangesTest.SHOT
					+ "MissileHoming=1\nweapTp1=mbounce\nFarea1=700\ntargCount1=4\n[x0v1]\n" + man + "weapsOn=0\n";
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				ShopsInTheirEventsTest.put(game, "x0w1", 0, 1000, 1000);
				for (int i = 0; i < 4; i++) {
					ShopsInTheirEventsTest.put(game, "x0v1", 1, 1500 + (i * 200), 1000);
				}
			}
			if (step == ORDERED) {
				game.order(game.game.getUnits().get(0), "CAbilityAttack", OrderIds.attack,
						game.game.getUnits().get(1).getHandleId(), false);
			}
			if ((this.lowered > 0) && (game.game.getUnits().size() > 2) && (game.game.getUnits().get(2).getLife() < 1000)) {
				((CUnitAttackMissileBounce) game.game.getUnits().get(0).getUnitSpecificAttacks().get(0))
						.setMaximumNumberOfTargets(this.lowered);
			}
		}
	}

	private static int hitByTheChain(final int lowered) throws IOException {
		final ContinuedGame game = new ContinuedGame(new Chain(lowered));
		try {
			game.playTo(END);
			return (int) game.game.getUnits().stream().filter(unit -> unit.getLife() < 1000).count();
		}
		finally {
			game.close();
		}
	}

	@Test
	void aChainThatHasHitMoreThanItsNewNumberOfTargetsEnds() throws IOException {
		assertEquals(4, hitByTheChain(0));
		// The third missile is in the air when the script says two, or one.
		assertEquals(3, hitByTheChain(2));
		assertEquals(3, hitByTheChain(1));
	}
}
