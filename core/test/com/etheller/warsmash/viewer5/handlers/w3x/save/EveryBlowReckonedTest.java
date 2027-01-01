package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackDamageTakenListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

/**
 * Random fights of units with every kind of weapon and armor, in which each blow is reckoned anew from the data of the
 * two units, and no unit strikes more often than its cooldown lets it.
 */
class EveryBlowReckonedTest {
	private static final String[] WEAPONS = { "normal", "instant", "missile", "msplash", "mbounce", "mline", "artillery", "aline" };
	private static final String[] ATTACKS = { "normal", "pierce", "siege", "magic", "chaos", "hero" };
	private static final String[] ARMORS = { "small", "medium", "large", "fort", "normal", "hero", "divine", "none" };
	/** The rows of the game constants of {@link OldSaveWorld#MISC}, in the order of ATTACKS. */
	private static final double[][] RATIOS = { { 1, 1.5, 1, 0.7, 1, 1, 0.05, 1 }, { 2, 0.75, 1, 0.35, 1, 0.5, 0.05, 1.5 },
			{ 1, 0.5, 1, 1.5, 1, 0.5, 0.05, 1.5 }, { 1.25, 0.75, 2, 0.35, 1, 0.5, 0.05, 1 }, { 1, 1, 1, 1, 1, 1, 1, 1 },
			{ 1, 1, 1, 0.5, 1, 1, 0.05, 1 } };
	private static final int TYPES = 24;
	private static final int UNITS = 40;
	private static final int ORDERED_EVERY = 25;
	private static final double LOSS = 0.25;
	private static final double MEDIUM = 0.5;
	private static final double SMALL = 0.25;

	private static final class Fight extends ContinuedGame.Story {
		private final int seed;
		private final int[] weapon = new int[TYPES];
		private final int[] attack = new int[TYPES];
		private final int[] armor = new int[TYPES];
		private final int[] defense = new int[TYPES];
		private final int[] damage = new int[TYPES];
		private final double[] cooldown = new double[TYPES];

		Fight(final int seed) {
			this.seed = seed;
			final Random random = new Random(seed);
			for (int i = 0; i < TYPES; i++) {
				this.weapon[i] = i % WEAPONS.length;
				this.attack[i] = random.nextInt(ATTACKS.length);
				this.armor[i] = random.nextInt(ARMORS.length);
				this.defense[i] = random.nextInt(12);
				this.damage[i] = 1 + random.nextInt(60);
				this.cooldown[i] = (6 + random.nextInt(30)) / 10.0;
			}
		}

		private static String id(final int type) {
			return String.format("f%03d", type);
		}

		@Override
		String units() {
			final StringBuilder text = new StringBuilder();
			for (int i = 0; i < TYPES; i++) {
				final boolean melee = this.weapon[i] == 0;
				text.append("[").append(id(i)).append("]\n").append(OldSaveWorld.FIGHTER).append("\nregenHP=0\nHP=700\nsight=3000\nnsight=3000\ntype=\nweapTp1=")
						.append(WEAPONS[this.weapon[i]]).append("\natkType1=").append(ATTACKS[this.attack[i]]).append("\ndefType=")
						.append(ARMORS[this.armor[i]]).append("\ndef=").append(this.defense[i]).append("\ndmgplus1=").append(this.damage[i] - 1)
						.append("\ndice1=1\nsides1=1\ncool1=").append(this.cooldown[i]).append("\ndmgpt1=0.2\nbackSw1=0.2\nrangeN1=")
						.append(melee ? 90 : 300 + (20 * i)).append("\nMissilespeed=").append(400 + (40 * i)).append("\nMissileHoming=").append((i / 8) % 2)
						.append("\nFarea1=").append(WEAPONS[this.weapon[i]].equals("mbounce") ? 400 : 50)
						.append("\nHarea1=100\nQarea1=200\nHfact1=").append(MEDIUM).append("\nQfact1=").append(SMALL)
						.append("\nspillDist1=300\nspillRadius1=60\ntargCount1=3\ndamageLoss1=").append(LOSS)
						.append("\nsplashTargs1=ground,enemy\n");
			}
			return text.toString();
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				for (int i = 0; i < UNITS; i++) {
					game.place(id(i % TYPES), i & 1, 1800 + ((i & 1) * 500) + ((i % 3) * 60), 1100 + ((i / 2) * 90));
				}
			}
			else if ((step % ORDERED_EVERY) == 4) {
				final Random random = new Random((this.seed * 1000L) + step);
				final List<CUnit> units = game.game.getUnits();
				for (int i = 0; i < (units.size() / 3); i++) {
					final CUnit unit = units.get(random.nextInt(units.size()));
					final CUnit other = units.get(random.nextInt(units.size()));
					final int order = random.nextInt(4);
					if (unit.isDead()) {
						continue;
					}
					if ((order == 0) && !other.isDead() && (other.getPlayerIndex() != unit.getPlayerIndex())) {
						game.order(unit, "CAbilityAttack", OrderIds.attack, other.getHandleId(), false);
					}
					else if (order == 1) {
						game.order(unit, "CAbilityMove", OrderIds.move, 1700 + random.nextInt(700), 1200 + random.nextInt(1500), false);
					}
					else {
						game.order(unit, "CAbilityAttack", OrderIds.attack, 1700 + random.nextInt(700), 1200 + random.nextInt(1500), false);
					}
				}
			}
		}

		private static int typeOf(final CUnit unit) {
			return Integer.parseInt(unit.getTypeId().toString().substring(1));
		}

		/** What a blow of the type may bring before the armor. */
		private List<Double> parts(final int type) {
			final double whole = this.damage[type];
			switch (WEAPONS[this.weapon[type]]) {
			case "msplash":
			case "artillery":
				return List.of(whole, whole * MEDIUM, whole * SMALL);
			case "mbounce":
				return List.of(whole, whole * (1 - LOSS), whole * (1 - LOSS) * (1 - LOSS));
			case "mline":
			case "aline":
				return List.of(whole, whole * (1 - LOSS));
			default:
				return List.of(whole);
			}
		}

		private double afterArmor(final double blow, final int by, final int target) {
			final double reduced = (blow * RATIOS[this.attack[by]][this.armor[target]]) / (1 + (0.06 * this.defense[target]));
			return Math.max(reduced, Math.min(1, blow));
		}
	}

	/** Of each unit: what hit it in the step, and when it struck with its whole blow last. */
	private static final class Judge implements CUnitAttackDamageTakenListener {
		private final Fight fight;
		private final Map<CUnit, Double> lost = new HashMap<>();
		private final Map<CUnit, Double> struck = new HashMap<>();
		private final StringBuilder wrong = new StringBuilder();
		private final int[] blows = new int[WEAPONS.length];
		private final int[] parts = new int[WEAPONS.length];

		private Judge(final Fight fight) {
			this.fight = fight;
		}

		@Override
		public void onDamage(final CSimulation simulation, final CUnit attacker, final CUnit target, final CDamageFlags flags,
				final CDamageType damageType, final float damage, final float bonusDamage, final float trueDamage) {
			final int by = Fight.typeOf(attacker);
			final double blow = damage + bonusDamage;
			int part = -1;
			final List<Double> parts = this.fight.parts(by);
			for (int i = 0; i < parts.size(); i++) {
				part = (part < 0) && (Math.abs(parts.get(i) - blow) < 0.001) ? i : part;
			}
			final double expected = this.fight.afterArmor(blow, by, Fight.typeOf(target));
			if ((part < 0) || (Math.abs(expected - trueDamage) > 0.001) || (attacker.getPlayerIndex() == target.getPlayerIndex())) {
				this.wrong.append(attacker.getTypeId()).append(" hits ").append(target.getTypeId()).append(" with ").append(blow).append(" for ")
						.append(trueDamage).append(" instead of ").append(expected).append('\n');
			}
			this.lost.merge(target, (double) trueDamage, Double::sum);
			final int weapon = this.fight.weapon[by];
			this.parts[weapon] += part > 0 ? 1 : 0;
			if (part == 0) {
				this.blows[weapon]++;
				if (weapon < 2) {
					final double now = CTimer.currentTime(simulation);
					final Double before = this.struck.put(attacker, now);
					if ((before != null) && ((now - before) < (this.fight.cooldown[by] - 0.002))) {
						this.wrong.append(attacker.getTypeId()).append(" strikes again after ").append(now - before).append('\n');
					}
				}
			}
		}
	}

	@ParameterizedTest
	@ValueSource(ints = { 1, 2, 3, 4, 5, 6 })
	void everyBlowIsWhatItsWeaponAndTheArmorMakeOfIt(final int seed) throws IOException {
		final Fight fight = new Fight(seed);
		final Judge judge = new Judge(fight);
		final ContinuedGame game = new ContinuedGame(fight);
		try {
			game.playTo(2);
			assertEquals(UNITS, game.game.getUnits().size());
			final List<CUnit> units = new ArrayList<>(game.game.getUnits());
			final Map<CUnit, Float> life = new HashMap<>();
			for (final CUnit unit : units) {
				unit.addDamageTakenListener(judge);
				life.put(unit, unit.getLife());
			}
			for (int step = 3; step <= 700; step++) {
				judge.lost.clear();
				game.playTo(step);
				for (final CUnit unit : units) {
					final double left = Math.max(0, life.get(unit) - judge.lost.getOrDefault(unit, 0.0));
					if (Math.abs(left - unit.getLife()) > 0.5) {
						judge.wrong.append(step).append(": ").append(unit.getTypeId()).append(" has ").append(unit.getLife()).append(" instead of ")
								.append(left).append('\n');
					}
					life.put(unit, unit.getLife());
				}
			}
		}
		finally {
			game.close();
		}
		assertEquals("", judge.wrong.toString());
		for (int i = 0; i < WEAPONS.length; i++) {
			assertTrue(judge.blows[i] > 0, WEAPONS[i]);
			assertTrue((i < 3) || (judge.parts[i] > 0), "the others near a target of " + WEAPONS[i]);
		}
	}

	@Test
	void theFightGoesOnTheSameFromItsSaves() throws IOException {
		assertEquals("", ContinuedGame.differencesSavedAt(new Fight(7), 320, 30, 77, 140, 211));
	}
}
