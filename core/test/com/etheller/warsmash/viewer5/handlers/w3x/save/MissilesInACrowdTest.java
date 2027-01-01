package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/** Whom a shot hits beside its target and how hard, and what is left of it when it misses. */
class MissilesInACrowdTest {
	private static final int END = 90;

	enum Weapon {
		MELEE("normal", ""), INSTANT("instant", ""), MISSILE("missile", ""), SPLASH("msplash", ""), BOUNCE("mbounce", "Farea1=700\ntargCount1=3\n"),
		LINE("mline", ""), ARTILLERY("artillery", ""), ARTILLERY_LINE("aline", "");

		private final String type;
		private final String more;

		Weapon(final String type, final String more) {
			this.type = type;
			this.more = more;
		}

		String id() {
			return "x0w" + (char) ('a' + ordinal());
		}
	}

	enum Miss {
		NONE, EVASION, UPHILL, CURSE, HAZE
	}

	private static final String[] EFFECTS = { "AInv", "AOcr", "AHbh", "AIva", "AIfb", "AIob" };

	private static final class Scene extends AttackInItsEventsTest.Fight {
		private final Weapon weapon;
		private final Miss miss;
		private final String effect;

		Scene(final Weapon weapon, final Miss miss, final String effect) {
			this.weapon = weapon;
			this.miss = miss;
			this.effect = effect;
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		OldSaveWorld.Ground ground() {
			return this.miss != Miss.UPHILL ? super.ground() : new OldSaveWorld.Ground() {
				@Override
				public short pathing(final int cellX, final int cellY) {
					return 0;
				}

				@Override
				public int layer(final int column, final int row) {
					return column < 10 ? 2 : 3;
				}
			};
		}

		@Override
		String misc() {
			return super.misc() + "\nChanceToMiss=1\nMissDamageReduction=0.5";
		}

		@Override
		String units() {
			final StringBuilder text = new StringBuilder(super.units());
			for (final Weapon weapon : Weapon.values()) {
				text.append("[").append(weapon.id()).append("]\n").append(MissilesMeetChangesTest.MAN).append(MissilesMeetChangesTest.SHOT)
						.append("cool1=60\nweapTp1=").append(weapon.type).append("\nMissileHoming=1\n").append(weapon.more).append("abilList=")
						.append(this.effect).append('\n');
			}
			return text + "[x0v1]\n" + MissilesMeetChangesTest.MAN + "weapsOn=0\n" + (this.miss == Miss.EVASION ? "abilList=AEev\n" : "") + "[x0v3]\n"
					+ MissilesMeetChangesTest.MAN + "weapsOn=0\n[x0c1]\n" + MissilesMeetChangesTest.MAN + "weapsOn=0\nmanaN=100\nmana0=100\nabilList=Acrs,ANdh\n";
		}

		@Override
		String abilities() {
			return super.abilities() + spell("AOcr", "DataA1=100\nDataB1=2") + spell("AHbh", "DataA1=100\nDataC1=25\nDur1=9\nHeroDur1=9")
					+ spell("AIva", "DataA1=0.5") + spell("AIfb", "DataA1=5") + spell("AIob", "DataA1=5\nDataE1=1\nDur1=9\nHeroDur1=9")
					+ spell("AEev", "DataA1=1") + spell("Acrs", "DataA1=1\nDur1=60\nHeroDur1=60")
					+ spell("ANdh", "DataA1=0\nDataB1=1\nDataD1=0\nArea1=50\nDur1=60\nHeroDur1=60\nMissilespeed=2000");
		}

		private static String spell(final String code, final String data) {
			return "\n[" + code + "]\ncode=" + code + "\nlevels=1\nRng1=900\nCast1=0\ntargs1=ground,enemy,neutral\nBuffID1=B" + code.substring(1)
					+ "\nEfctID1=X" + code.substring(1) + "\n" + data;
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				final float x = this.weapon == Weapon.MELEE ? 1520 : 1000;
				ShopsInTheirEventsTest.put(game, this.weapon.id(), 0, x, 1000).setLife(game.game, 500);
				ShopsInTheirEventsTest.put(game, "x0v1", 1, 1600, 1000);
				ShopsInTheirEventsTest.put(game, "x0v3", 1, 1600, 1100);
				ShopsInTheirEventsTest.put(game, "x0v3", 1, 1750, 1000);
				ShopsInTheirEventsTest.put(game, "x0c1", 1, x, 1500);
				// For the sight of the height.
				ShopsInTheirEventsTest.put(game, "x0v3", 0, 1700, 1600);
			}
			final CUnit by = step < 3 ? null : game.game.getUnits().get(0);
			final CUnit curser = step < 3 ? null : game.game.getUnits().get(4);
			if (step == 4) {
				// It does not shoot back at the one that curses it.
				by.getUnitSpecificAttacks().forEach(attack -> attack.setScriptEnabled(false));
				by.computeUnitState(game.game, StateModBuffType.ENABLE_ATTACK);
			}
			if (step == 28) {
				by.getUnitSpecificAttacks().forEach(attack -> attack.setScriptEnabled(true));
				by.computeUnitState(game.game, StateModBuffType.ENABLE_ATTACK);
			}
			if ((step == 4) && (this.miss == Miss.CURSE)) {
				game.order(curser, "Acrs", OrderIds.curse, by.getHandleId(), false);
			}
			if ((step == 4) && (this.miss == Miss.HAZE)) {
				game.order(curser, "ANdh", OrderIds.drunkenhaze, by.getHandleId(), false);
			}
			if (step == 30) {
				game.order(by, "CAbilityAttack", OrderIds.attack, game.game.getUnits().get(1).getHandleId(), false);
			}
		}
	}

	private static String play(final Scene scene) throws IOException {
		final ContinuedGame game = new ContinuedGame(scene);
		try {
			game.playTo(3);
			final List<CUnit> units = List.copyOf(game.game.getUnits());
			final float[] before = new float[units.size()];
			for (int i = 0; i < before.length; i++) {
				before[i] = units.get(i).getLife();
			}
			final StringBuilder text = new StringBuilder();
			final StringBuilder buffs = new StringBuilder();
			for (int step = 4; step <= END; step++) {
				game.playTo(step);
				for (int i = 0; i < before.length; i++) {
					final float now = units.get(i).getLife();
					if (now != before[i]) {
						text.append(' ').append("STBHCO".charAt(i)).append(Math.round(before[i] - now));
						before[i] = now;
					}
					if ((step == 65) && (i > 0)) {
						for (final CAbility ability : units.get(i).getAbilities()) {
							if (ability instanceof CBuff) {
								buffs.append(' ').append("STBHCO".charAt(i)).append(ability.getAlias());
							}
						}
					}
				}
			}
			return text.append(" |").append(buffs).toString();
		}
		finally {
			game.close();
		}
	}

	private static boolean blasts(final Weapon weapon) {
		return (weapon == Weapon.SPLASH) || (weapon == Weapon.ARTILLERY) || (weapon == Weapon.ARTILLERY_LINE);
	}

	@Test
	void whateverMakesABlowMissItDoesTheSame() throws IOException {
		final StringBuilder wrong = new StringBuilder();
		for (final Weapon weapon : Weapon.values()) {
			for (final String effect : EFFECTS) {
				final String curse = play(new Scene(weapon, Miss.CURSE, effect));
				final String haze = play(new Scene(weapon, Miss.HAZE, effect));
				// The others a missile bounces to do not evade.
				final String other = weapon == Weapon.MELEE ? curse
						: play(new Scene(weapon, weapon == Weapon.BOUNCE ? Miss.UPHILL : Miss.EVASION, effect));
				final String name = weapon + " " + effect + ":";
				if (!curse.equals(haze) || !curse.equals(other)) {
					wrong.append(name).append(" cursed").append(curse).append(" hazed").append(haze).append(" else").append(other).append('\n');
				}
				// An orb of fire burns what is near where its missile lands, hit or not.
				if (!blasts(weapon) && !effect.equals("AIfb") && !curse.equals((weapon == Weapon.LINE ? spilled(effect) : "") + " |")) {
					wrong.append(name).append(" missed").append(curse).append('\n');
				}
				if (blasts(weapon) && effect.equals("AInv") && !curse.equals((weapon == Weapon.ARTILLERY_LINE ? " T50 H80" : " T50 B25 H13") + " |")) {
					wrong.append(name).append(" missed").append(curse).append('\n');
				}
			}
		}
		assertEquals("", wrong.toString());
	}

	private static String spilled(final String effect) {
		return effect.equals("AIob") ? " H84" : " H80";
	}

	@Test
	void aBlowThatHitsHasItsEffects() throws IOException {
		final String[] plain = { " T100", " T100", " T100", " T100 B50 H25", " T100 B80 H64", " T100 H80", " T100 B50 H25", " T100 H80" };
		for (final Weapon weapon : Weapon.values()) {
			assertEquals(plain[weapon.ordinal()] + " |", play(new Scene(weapon, Miss.NONE, "AInv")));
			assertTrue(play(new Scene(weapon, Miss.NONE, "AOcr")).startsWith(" T200"));
			assertTrue(play(new Scene(weapon, Miss.NONE, "AHbh")).matches(" T125.*\\| TBHbh.*"));
			assertTrue(play(new Scene(weapon, Miss.NONE, "AIva")).startsWith(" S-50 T100"));
			assertTrue(play(new Scene(weapon, Miss.NONE, "AIob")).matches(" T105.*\\| TBIob.*"));
		}
	}

	private enum Near {
		ENEMY, ENEMY_AIR, ENEMY_BUILDING, OWN, THIRD, DEAD, INVULNERABLE, IMMUNE, HIDDEN, INVISIBLE, TREE
	}

	private static final class Crowd extends AttackInItsEventsTest.Fight {
		private final Weapon weapon;
		private final String fields;

		Crowd(final Weapon weapon, final String fields) {
			this.weapon = weapon;
			this.fields = fields;
		}

		@Override
		String destructables() {
			return "[xt01]\nName=Test Tree\nHP=5000\ntargType=tree\narmor=Wood\n";
		}

		@Override
		String units() {
			final String man = MissilesMeetChangesTest.MAN;
			return super.units() + "[" + this.weapon.id() + "]\n" + man + MissilesMeetChangesTest.SHOT + "weapTp1=" + this.weapon.type
					+ "\nMissileHoming=1\nFarea1=400\nHarea1=400\nQarea1=400\ntargCount1=30\ndamageLoss1=0\nspillRadius1=400\nspillDist1=800\nsplashTargs1="
					+ this.fields + "\n[x0v1]\n" + man + "weapsOn=0\n[x0v5]\n" + man + "weapsOn=0\nmovetp=fly\ntargType=air\nmoveHeight=200\n[x0v6]\n" + man
					+ "weapsOn=0\nisbldg=1\nmovetp=\nspd=0\ntargType=structure\n";
		}

		@Override
		void placed(final ContinuedGame game) {
			game.game.createDestructable(War3ID.fromString("xt01"), 1792, 1216, 0, 1, 0);
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				ShopsInTheirEventsTest.put(game, this.weapon.id(), 0, 1000, 1000);
				ShopsInTheirEventsTest.put(game, "x0v1", 1, 1600, 1000);
				for (final Near near : Near.values()) {
					if (near != Near.TREE) {
						ShopsInTheirEventsTest.put(game, near == Near.ENEMY_AIR ? "x0v5" : near == Near.ENEMY_BUILDING ? "x0v6" : "x0v1",
								near == Near.OWN ? 0 : near == Near.THIRD ? 2 : 1, 1660 + ((near.ordinal() / 5) * 60), 840 + ((near.ordinal() % 5) * 70));
					}
				}
			}
			if (step == 3) {
				game.call("KillUnit", near(game, Near.DEAD));
				game.call("SetUnitInvulnerable", near(game, Near.INVULNERABLE), true);
				game.call("ShowUnit", near(game, Near.HIDDEN), false);
				MissilesMeetChangesTest.mark(game, near(game, Near.IMMUNE), StateModBuffType.MAGIC_IMMUNE);
				MissilesMeetChangesTest.mark(game, near(game, Near.INVISIBLE), StateModBuffType.INVISIBLE);
			}
			if (step == 4) {
				game.order(game.game.getUnits().get(0), "CAbilityAttack", OrderIds.attack, game.game.getUnits().get(1).getHandleId(), false);
			}
		}

		static CUnit near(final ContinuedGame game, final Near near) {
			return game.game.getUnits().get(2 + near.ordinal());
		}
	}

	private static boolean isHit(final Weapon weapon, final Set<String> fields, final Near near) {
		final boolean ring = (weapon == Weapon.SPLASH) || (weapon == Weapon.ARTILLERY);
		if (near == Near.TREE) {
			return ring && fields.contains("tree");
		}
		if ((near == Near.DEAD) || (near == Near.INVULNERABLE) || (near == Near.HIDDEN) || ((near == Near.INVISIBLE) && !ring)) {
			return false;
		}
		if (fields.isEmpty()) {
			return (weapon == Weapon.ARTILLERY) || (((weapon == Weapon.SPLASH) || (weapon == Weapon.BOUNCE)) && (near != Near.OWN));
		}
		final String kind = near == Near.ENEMY_AIR ? "air" : near == Near.ENEMY_BUILDING ? "structure" : "ground";
		if (!fields.contains(kind) && !Collections.disjoint(fields, Set.of("ground", "air", "structure"))) {
			return false;
		}
		return Collections.disjoint(fields, Set.of("enemy", "friend", "player", "neutral"))
				|| (near == Near.OWN ? fields.contains("friend") || fields.contains("player") : fields.contains("enemy"));
	}

	@Test
	void theFieldsSayWhoIsHitBesideTheTargetAndEachIsHitOnce() throws IOException {
		final StringBuilder wrong = new StringBuilder();
		for (final Weapon weapon : new Weapon[] { Weapon.SPLASH, Weapon.BOUNCE, Weapon.LINE, Weapon.ARTILLERY, Weapon.ARTILLERY_LINE }) {
			for (final String fields : new String[] { "", "ground,air,structure,debris,tree,enemy,neutral", "ground", "enemy", "ground,enemy",
					"air,enemy", "structure,enemy", "ground,friend", "ground,player", "ground,neutral" }) {
				final ContinuedGame game = new ContinuedGame(new Crowd(weapon, fields));
				game.playTo(3);
				final List<CUnit> units = List.copyOf(game.game.getUnits());
				final CDestructable tree = game.game.getDestructables().get(0);
				game.playTo(5);
				final float dead = near(units, Near.DEAD).getLife();
				game.playTo(150);
				final String name = weapon + " [" + fields + "] ";
				if (units.get(1).getLife() != 900) {
					wrong.append(name).append("target ").append(1000 - units.get(1).getLife()).append('\n');
				}
				for (final Near near : Near.values()) {
					final float lost = near == Near.TREE ? 5000 - tree.getLife() : (near == Near.DEAD ? dead : 1000) - near(units, near).getLife();
					if (lost != (isHit(weapon, fields.isEmpty() ? Set.of() : new HashSet<>(Arrays.asList(fields.split(","))), near) ? 100 : 0)) {
						wrong.append(name).append(near).append(' ').append(lost).append('\n');
					}
				}
				game.close();
			}
		}
		assertEquals("", wrong.toString());
	}

	private static CUnit near(final List<CUnit> units, final Near near) {
		return units.get(2 + near.ordinal());
	}

	@Test
	void aBouncingMissileGoesOnFromWhereItsNextTargetDied() throws IOException {
		for (final boolean saved : new boolean[] { false, true }) {
			final Scene scene = new Scene(Weapon.BOUNCE, Miss.NONE, "AInv");
			ContinuedGame game = new ContinuedGame(scene);
			game.playTo(3);
			int step = 3;
			while ((step < END) && (game.game.getUnits().get(1).getLife() == 1000)) {
				game.playTo(++step);
			}
			game.call("KillUnit", game.game.getUnits().get(2));
			if (saved) {
				game = game.savedAndLoaded();
			}
			final CUnit last = game.game.getUnits().get(3);
			game.playTo(END + 10);
			assertEquals(936, last.getLife());
			game.close();
		}
	}
}
