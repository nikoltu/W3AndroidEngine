package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/** Which of its two weapons a unit takes, and from how far it shoots while both sides move. */
class WeaponChoiceTest {
	private static final String[] TARGETS = { "ground", "air", "structure", "debris" };
	/** The targets of the first and of the second weapon. */
	private static final String[][] WEAPONS = { { "ground", "ground" }, { "ground", "air" }, { "ground,structure", "air" },
			{ "ground", "structure,debris" }, { "structure,debris", "ground,air" }, { "ground,air,structure,debris", "ground,air" },
			{ "air", "ground,air,structure,debris" } };

	/** How the weapons came to be on: by the type, an upgrade, a script; the bits the type has, and those there are at last. */
	private enum Way {
		FIRST(1, 1), SECOND(2, 2), BOTH(3, 3), FIRST_UPGRADED(1, 3), SECOND_UPGRADED(2, 3), UPGRADE_LOST(1, 1),
		SCRIPT_FIRST_OFF(3, 2), SCRIPT_SECOND_OFF(3, 1), SCRIPT_SECOND_ON(1, 3), SCRIPT_FIRST_ON(2, 3), SCRIPT_OFF_AND_ON(3, 3),
		SCRIPT_OFF_THEN_UPGRADED(1, 1);

		private final int type;
		private final int bits;

		Way(final int type, final int bits) {
			this.type = type;
			this.bits = bits;
		}
	}

	private static final class Scene extends AttackInItsEventsTest.Fight {
		private final String[] weapons;
		private final Way way;

		Scene(final String[] weapons, final Way way) {
			this.weapons = weapons;
			this.way = way;
		}

		@Override
		String script() {
			return super.script().replace("native KillUnit ",
					"native SetPlayerTechResearched takes player p, integer id, integer level returns nothing\nnative KillUnit ");
		}

		@Override
		String upgrades() {
			return super.upgrades() + "\n[Rxw2]\nName=Second\nclass=melee\nmaxlevel=1\nrace=human\neffect1=renw\nbase1=" + (this.way == Way.SECOND_UPGRADED ? 1 : 2)
					+ "\n";
		}

		@Override
		String destructables() {
			return "[xd01]\nName=Test Barrel\nHP=1000\ntargType=debris\narmor=Wood\n";
		}

		@Override
		String units() {
			final String man = MissilesMeetChangesTest.MAN;
			final StringBuilder text = new StringBuilder(super.units()).append("[x0w1]\n").append(man).append("upgrades=Rxw2\nweapsOn=").append(this.way.type)
					.append('\n');
			for (int i = 1; i < 3; i++) {
				text.append("cool").append(i).append("=60\ndmgpt").append(i).append("=0.2\ndmgplus").append(i).append('=').append((i * 100) - 1).append("\ndice")
						.append(i).append("=1\nsides").append(i).append("=1\natkType").append(i).append("=normal\nweapTp").append(i).append("=instant\nrangeN")
						.append(i).append("=900\ntargs").append(i).append('=').append(this.weapons[i - 1]).append('\n');
			}
			return text + "[x0v1]\n" + man + "weapsOn=0\n[x0v5]\n" + man + "weapsOn=0\nmovetp=fly\ntargType=air\nmoveHeight=200\n[x0v6]\n" + man
					+ "weapsOn=0\nisbldg=1\nmovetp=\nspd=0\ntargType=structure\n";
		}

		@Override
		void placed(final ContinuedGame game) {
			game.game.createDestructable(War3ID.fromString("xd01"), 1600, 1408, 0, 1, 0);
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				for (int i = 0; i < TARGETS.length; i++) {
					ShopsInTheirEventsTest.put(game, "x0w1", 0, 1000, 700 + (i * 200));
				}
				ShopsInTheirEventsTest.put(game, "x0v1", 1, 1600, 700);
				ShopsInTheirEventsTest.put(game, "x0v5", 1, 1600, 900);
				ShopsInTheirEventsTest.put(game, "x0v6", 1, 1600, 1152);
			}
			if (step == 3) {
				for (int i = 0; i < TARGETS.length; i++) {
					final CUnit by = game.game.getUnits().get(i);
					if (this.way == Way.SCRIPT_OFF_THEN_UPGRADED) {
						enable(game, by, 1, false);
					}
					if ((this.way == Way.SCRIPT_FIRST_OFF) || (this.way == Way.SCRIPT_OFF_AND_ON)) {
						enable(game, by, 0, false);
					}
					if (this.way == Way.SCRIPT_SECOND_OFF) {
						enable(game, by, 1, false);
					}
					if (this.way == Way.SCRIPT_SECOND_ON) {
						enable(game, by, 1, true);
					}
					if ((this.way == Way.SCRIPT_FIRST_ON) || (this.way == Way.SCRIPT_OFF_AND_ON)) {
						enable(game, by, 0, true);
					}
				}
				if (this.way.name().contains("UPGRADE")) {
					game.call("SetPlayerTechResearched", game.game.getPlayer(0), War3ID.fromString("Rxw2").getValue(), 1);
				}
				if (this.way == Way.UPGRADE_LOST) {
					game.call("SetPlayerTechResearched", game.game.getPlayer(0), War3ID.fromString("Rxw2").getValue(), 0);
				}
			}
			if (step == 5) {
				for (int i = 0; i < TARGETS.length; i++) {
					final int target = i == 3 ? game.game.getDestructables().get(0).getHandleId() : game.game.getUnits().get(4 + i).getHandleId();
					game.order(game.game.getUnits().get(i), "CAbilityAttack", OrderIds.attack, target, false);
				}
			}
		}

		private static void enable(final ContinuedGame game, final CUnit unit, final int weapon, final boolean on) {
			unit.getUnitSpecificAttacks().get(weapon).setScriptEnabled(on);
			unit.computeUnitState(game.game, StateModBuffType.ENABLE_ATTACK);
		}
	}

	@Test
	void theFirstWeaponThatIsOnAndCanHitTheTargetIsTaken() throws IOException {
		final StringBuilder wrong = new StringBuilder();
		for (final String[] weapons : WEAPONS) {
			for (final Way way : Way.values()) {
				final ContinuedGame game = new ContinuedGame(new Scene(weapons, way));
				game.playTo(4);
				final List<CUnit> units = List.copyOf(game.game.getUnits());
				final CDestructable barrel = game.game.getDestructables().get(0);
				game.playTo(40);
				for (int i = 0; i < TARGETS.length; i++) {
					final int bits = way.bits;
					final int expected = ((bits & 1) != 0) && List.of(weapons[0].split(",")).contains(TARGETS[i]) ? 100
							: ((bits & 2) != 0) && List.of(weapons[1].split(",")).contains(TARGETS[i]) ? 200 : 0;
					final float lost = 1000 - (i == 3 ? barrel.getLife() : units.get(4 + i).getLife());
					if (lost != expected) {
						wrong.append(String.join(" | ", weapons)).append(' ').append(way).append(' ').append(TARGETS[i]).append(": ").append(lost)
								.append(" for ").append(expected).append('\n');
					}
				}
				game.close();
			}
		}
		assertEquals("", wrong.toString());
	}

	/** Where the target goes while it is shot at; the units it covers in all, away from the attacker and across. */
	private enum Walk {
		STANDS(0, 0), COMES(-1400, 0), GOES(1500, 0), CROSSES(0, 900), PASSES(-2000, 200);

		private final float x;
		private final float y;

		Walk(final float x, final float y) {
			this.x = x;
			this.y = y;
		}
	}

	private static final class Chase extends AttackInItsEventsTest.Fight {
		private final Walk walk;
		private final int least;
		private final int speed;
		private final float distance;

		Chase(final Walk walk, final int least, final int speed, final float distance) {
			this.walk = walk;
			this.least = least;
			this.speed = speed;
			this.distance = distance;
		}

		@Override
		String units() {
			return super.units() + "[x0w1]\n" + MissilesMeetChangesTest.MAN
					+ "cool1=1\ndmgpt1=0.3\nbackSw1=0.3\ndmgplus1=9\ndice1=1\nsides1=1\natkType1=normal\nweapTp1=instant\nrangeN1=500\nRngBuff1=250\ntargs1=ground\nspd=250\nminRange="
					+ this.least + "\n[x0v1]\n" + MissilesMeetChangesTest.MAN + "weapsOn=0\nspd=" + this.speed + '\n';
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				ShopsInTheirEventsTest.put(game, "x0w1", 0, 1000, 1000);
				ShopsInTheirEventsTest.put(game, "x0v1", 1, 1000 + this.distance, 1000);
			}
			if (step == 4) {
				final CUnit target = game.game.getUnits().get(1);
				game.order(game.game.getUnits().get(0), "CAbilityAttack", OrderIds.attack, target.getHandleId(), false);
				if (this.walk != Walk.STANDS) {
					game.order(target, "CAbilityMove", OrderIds.move, target.getX() + this.walk.x, target.getY() + this.walk.y, false);
				}
			}
		}
	}

	@Test
	void whileBothMoveItShootsFromItsRangeAndNeverAtWhatIsTooNear() throws IOException {
		final StringBuilder wrong = new StringBuilder();
		for (final Walk walk : Walk.values()) {
			for (final int least : new int[] { 0, 250 }) {
				for (final int speed : new int[] { 150, 350 }) {
					for (final float distance : new float[] { 150, 400, 900 }) {
						final String name = walk + " least " + least + " speed " + speed + " from " + distance + ": ";
						final ContinuedGame game = new ContinuedGame(new Chase(walk, least, speed, distance));
						game.playTo(4);
						final CUnit by = game.game.getUnits().get(0);
						final CUnit target = game.game.getUnits().get(1);
						// What it may have walked in the step of the swing.
						final float step = (speed + 250) * 0.05f;
						float life = target.getLife();
						int cooldown = by.getCooldownEndTime();
						int hits = 0;
						for (int i = 5; i < 200; i++) {
							game.playTo(i);
							final double now = by.distance(target);
							if (by.getCooldownEndTime() > (cooldown + 5)) {
								if ((now < (least - step)) || (now > (500 + step))) {
									wrong.append(name).append("swings at ").append(now).append('\n');
								}
							}
							cooldown = by.getCooldownEndTime();
							if (target.getLife() != life) {
								hits++;
								// It may go out of the range during the swing, 0.3 seconds.
								if ((now < (least - step)) || (now > (500 + step + (speed * 0.3f)))) {
									wrong.append(name).append("hits at ").append(now).append('\n');
								}
								life = target.getLife();
							}
						}
						if (hits < 2) {
							wrong.append(name).append(hits).append(" hits\n");
						}
						game.close();
					}
				}
			}
		}
		assertEquals("", wrong.toString());
	}
}
