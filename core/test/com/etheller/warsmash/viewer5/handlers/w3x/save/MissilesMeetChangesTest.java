package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Collection;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerScore;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityLoad;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Whom a missile in the air hits when something becomes of its target or of the one that sent it. */
class MissilesMeetChangesTest {
	private static final int END = 140;
	private static final int ORDERED = 4;
	/** Steps after the launch; the way takes 17. */
	private static final int CHANGED_AFTER = 5;

	static final String MAN = OldSaveWorld.FIGHTER + "\nbountyplus=" + AttackInItsEventsTest.BOUNTY
			+ "\nregenHP=0\nacquire=0\nHP=1000\ndef=0\ndefType=large\ntype=\nabilList=AInv\nsight=3000\nnsight=3000\n";
	/** It hurts the target with 100, and others by its kind. */
	static final String SHOT = "cool1=60\ndmgpt1=0.2\ndmgplus1=99\ndice1=1\nsides1=1\natkType1=normal\nrangeN1=900\nMissilespeed=700\ntargs1=ground,air,structure\n"
			+ "Farea1=50\nHarea1=110\nQarea1=200\nHfact1=0.5\nQfact1=0.25\nspillDist1=300\nspillRadius1=60\ndamageLoss1=0.2\n"
			+ "splashTargs1=ground,air,structure,enemy,neutral\n";

	enum Weapon {
		MISSILE("missile", 1), MISSILE_STRAIGHT("missile", 0), SPLASH("msplash", 1), SPLASH_STRAIGHT("msplash", 0), BOUNCE("mbounce", 1),
		LINE("mline", 1), LINE_STRAIGHT("mline", 0), ARTILLERY("artillery", 1), ARTILLERY_LINE("aline", 1), SPELL(null, 1);

		private final String type;
		private final int homing;

		Weapon(final String type, final int homing) {
			this.type = type;
			this.homing = homing;
		}

		String id() {
			return "x0w" + (char) ('a' + ordinal());
		}
	}

	enum Change {
		NONE, DIES, REMOVED, HIDDEN, SHOWN_AGAIN, ABOARD, MOVED, OWN_SIDE, THIRD_SIDE, OTHER_TYPE, FLIES, INVULNERABLE, IMMUNE, ETHEREAL,
		INVISIBLE, UNSEEN, RAISED,
		BY_DIES, BY_REMOVED, BY_HIDDEN, BY_MOVED, BY_THIRD_SIDE, BY_TARGETS_SIDE, BY_OTHER_TYPE, BY_NO_WEAPON, BY_STRONGER
	}

	private static final class Scene extends AttackInItsEventsTest.Fight {
		private final Weapon weapon;
		private final Change change;
		private final float life;
		private int changeStep;

		Scene(final Weapon weapon, final Change change, final float life) {
			this.weapon = weapon;
			this.change = change;
			this.life = life;
		}

		@Override
		String units() {
			final StringBuilder text = new StringBuilder(super.units());
			for (final Weapon weapon : Weapon.values()) {
				text.append("[").append(weapon.id()).append("]\n")
						.append(this.change == Change.UNSEEN ? MAN.replace("sight=3000", "sight=700") : MAN);
				if (weapon.type == null) {
					text.append("weapsOn=0\nmanaN=100\nmana0=100\nabilList=AHtb\n");
				}
				else {
					// The fog follows the sight only after a while.
					text.append(this.change == Change.UNSEEN ? SHOT.replace("Missilespeed=700", "Missilespeed=350") : SHOT).append("weapTp1=").append(weapon.type).append("\nMissileHoming=").append(weapon.homing).append('\n')
							.append(weapon == Weapon.BOUNCE ? "Farea1=700\ntargCount1=3\n" : "");
				}
			}
			return text + "[x0v1]\n" + MAN + "weapsOn=0\ncargoSize=1\n[x0v2]\n" + MAN + "weapsOn=0\ndefType=fort\n[x0v3]\n" + MAN
					+ "weapsOn=0\ncargoSize=1\n[x0v4]\n" + MAN + "weapsOn=0\nabilList=Acar\n";
		}

		@Override
		String abilities() {
			return super.abilities() + "\n[Acar]\ncode=Acar\nlevels=1\nDataA1=8\nCast1=300\n";
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				put(game, this.weapon.id(), 0, 1000, 1000);
				put(game, "x0v1", 1, 1600, 1000).setLife(game.game, this.life);
				put(game, "x0v3", 1, 1600, 1100);
				put(game, "x0v3", 1, 1750, 1000);
				put(game, "x0v4", 1, 1600, 930);
			}
			if (step == ORDERED) {
				game.order(shooter(game), this.weapon.type == null ? "AHtb" : "CAbilityAttack",
						this.weapon.type == null ? OrderIds.thunderbolt : OrderIds.attack, victim(game).getHandleId(), false);
			}
		}
	}

	private static CUnit put(final ContinuedGame game, final String type, final int owner, final float x, final float y) {
		return ShopsInTheirEventsTest.put(game, type, owner, x, y);
	}

	static CUnit shooter(final ContinuedGame game) {
		return game.game.getUnits().get(0);
	}

	static CUnit victim(final ContinuedGame game) {
		return game.game.getUnits().get(1);
	}

	private static int flying(final ContinuedGame game) {
		return ((Collection<?>) TestObjects.get(game.game, "projectiles")).size()
				+ ((Collection<?>) TestObjects.get(game.game, "newProjectiles")).size();
	}

	private static void change(final ContinuedGame game, final Change change, final CUnit by, final CUnit target) {
		switch (change) {
		case DIES:
		case RAISED:
			game.call("KillUnit", target);
			break;
		case REMOVED:
			game.game.removeUnit(target);
			break;
		case HIDDEN:
			game.call("ShowUnit", target, false);
			break;
		case SHOWN_AGAIN:
			game.call("ShowUnit", target, false);
			game.call("ShowUnit", target, true);
			break;
		case MOVED:
			game.call("SetUnitPosition", target, 1400f, 1700f);
			break;
		case OWN_SIDE:
			game.call("SetUnitOwner", target, game.game.getPlayer(0), true);
			break;
		case THIRD_SIDE:
			game.call("SetUnitOwner", target, game.game.getPlayer(2), true);
			break;
		case OTHER_TYPE:
			target.setTypeId(game.game, War3ID.fromString("x0v2"), false);
			break;
		case INVULNERABLE:
			game.call("SetUnitInvulnerable", target, true);
			break;
		case BY_DIES:
			game.call("KillUnit", by);
			break;
		case BY_REMOVED:
			game.game.removeUnit(by);
			break;
		case BY_HIDDEN:
			game.call("ShowUnit", by, false);
			break;
		case BY_MOVED:
			game.call("SetUnitPosition", by, 1600f, 400f);
			break;
		case BY_THIRD_SIDE:
			game.call("SetUnitOwner", by, game.game.getPlayer(2), true);
			break;
		case BY_TARGETS_SIDE:
			game.call("SetUnitOwner", by, game.game.getPlayer(1), true);
			break;
		case BY_OTHER_TYPE:
			by.setTypeId(game.game, War3ID.fromString("x0v2"), false);
			break;
		case ABOARD:
			CAbilityLoad.loadUnit(game.game, game.game.getUnits().get(4), target, false);
			break;
		case FLIES:
			target.setFlyHeight(300);
			break;
		case IMMUNE:
			mark(game, target, StateModBuffType.MAGIC_IMMUNE);
			break;
		case ETHEREAL:
			mark(game, target, StateModBuffType.ETHEREAL);
			break;
		case INVISIBLE:
			mark(game, target, StateModBuffType.INVISIBLE);
			break;
		case UNSEEN:
			by.setScriptSightRadius(game.game, 1);
			break;
		case BY_NO_WEAPON:
			by.getUnitSpecificAttacks().forEach(attack -> attack.setScriptEnabled(false));
			by.computeUnitState(game.game, StateModBuffType.DISABLE_ATTACK);
			break;
		case BY_STRONGER:
			by.getUnitSpecificAttacks().forEach(attack -> attack.setDamageBase(500));
			break;
		default:
			break;
		}
	}

	static void mark(final ContinuedGame game, final CUnit unit, final StateModBuffType type) {
		unit.addStateModBuff(new StateModBuff(type, 1));
		unit.computeUnitState(game.game, type);
	}

	/** What each lost and when the last missile was over, and the kills of the players. */
	static String play(final Weapon weapon, final Change change, final float life, final boolean saved) throws IOException {
		final Scene scene = new Scene(weapon, change, life);
		ContinuedGame game = new ContinuedGame(scene);
		try {
			game.playTo(2);
			for (int player = 1; player < 3; player++) {
				game.game.getPlayer(player).setPlayerState(game.game, CPlayerState.GIVES_BOUNTY, 1);
			}
			final int[] handles = game.game.getUnits().stream().mapToInt(CUnit::getHandleId).toArray();
			int step = 2;
			while ((flying(game) == 0) && (step < END)) {
				game.playTo(++step);
			}
			final int launched = step;
			step += CHANGED_AFTER;
			game.playTo(step);
			change(game, change, shooter(game), victim(game));
			final float[] before = new float[handles.length];
			for (int i = 0; i < before.length; i++) {
				before[i] = life(game, handles[i]);
			}
			final StringBuilder text = new StringBuilder();
			int over = -1;
			while (step < END) {
				if (saved && (step == (launched + CHANGED_AFTER + 1))) {
					final ContinuedGame loaded = ContinuedGame.load(scene, game.save());
					game.close();
					game = loaded;
				}
				if ((change == Change.RAISED) && (step == (launched + CHANGED_AFTER + 2))) {
					game.game.getUnit(handles[1]).resurrect(game.game);
					before[1] = life(game, handles[1]);
				}
				final boolean unseen = !victim(game).isVisible(game.game, 0);
				game.playTo(++step);
				if ((change == Change.UNSEEN) && (weapon != Weapon.SPELL) && (victim(game).getLife() < before[1])) {
					assertTrue(unseen);
				}
				for (int i = 0; i < before.length; i++) {
					final float now = life(game, handles[i]);
					if (now < before[i]) {
						text.append(' ').append("STBHC".charAt(i)).append(Math.round(before[i] - now));
					}
					before[i] = now;
				}
				if ((over < 0) && (flying(game) == 0)) {
					over = step - launched;
				}
			}
			for (int player = 0; player < 3; player++) {
				text.append(player == 0 ? " kills " : ",").append(game.game.getPlayer(player).getScore(CPlayerScore.UNITS_KILLED));
			}
			text.append(" gold ").append(game.game.getPlayer(0).getGold()).append(',').append(game.game.getPlayer(2).getGold());
			return text.append(" over ").append(over).toString();
		}
		finally {
			game.close();
		}
	}

	/** Of one that left the game nothing is left to lose. */
	private static float life(final ContinuedGame game, final int handle) {
		final CUnit unit = game.game.getUnit(handle);
		return unit == null ? 0 : unit.getLife();
	}

	/** Whom the missile hits, or null where it is not known whether the original does the same. */
	private static String hits(final Weapon weapon, final Change change) {
		final boolean straight = (weapon.homing == 0) || (weapon == Weapon.ARTILLERY) || (weapon == Weapon.ARTILLERY_LINE);
		final boolean splash = (weapon == Weapon.SPLASH) || (weapon == Weapon.SPLASH_STRAIGHT) || (weapon == Weapon.ARTILLERY);
		final boolean line = (weapon == Weapon.LINE) || (weapon == Weapon.LINE_STRAIGHT) || (weapon == Weapon.ARTILLERY_LINE);
		final String others = splash ? " B50 H25 C50" : line ? " H80" : weapon == Weapon.BOUNCE ? " B80 H64" : "";
		switch (change) {
		case REMOVED:
		case HIDDEN:
		case SHOWN_AGAIN:
		case ABOARD:
			if ((change == Change.SHOWN_AGAIN) && (weapon == Weapon.SPELL)) {
				return " T100";
			}
			return straight ? others : others.isEmpty() ? "" : null;
		case DIES:
			return others;
		case INVULNERABLE:
			return others;
		case ETHEREAL:
			return weapon == Weapon.SPELL ? " T160" : others;
		case IMMUNE:
			return weapon == Weapon.SPELL ? "" : " T100" + others;
		case OTHER_TYPE:
			return (weapon == Weapon.SPELL ? " T100" : " T70") + others;
		case MOVED:
			if (straight) {
				return splash ? others : null;
			}
			return " T100" + (weapon == Weapon.BOUNCE ? others : "");
		case BY_TARGETS_SIDE:
			return " T100";
		default:
			return " T100" + others;
		}
	}

	/** The player whose kill it is, or -1. */
	private static int killer(final Change change, final String hits) {
		if (!hits.contains(" T") || (change == Change.OWN_SIDE) || (change == Change.BY_TARGETS_SIDE) || (change == Change.RAISED)) {
			return -1;
		}
		return change == Change.BY_THIRD_SIDE ? 2 : 0;
	}

	private static String expected(final Weapon weapon, final Change change, final float life) {
		final String hits = hits(weapon, change);
		if (hits == null) {
			return null;
		}
		final int killer = life < 100 ? killer(change, hits) : -1;
		return (change == Change.BY_REMOVED ? " S1000" : "") + (change == Change.REMOVED ? " T" + Math.round(life) : "")
				+ ((life < 100) && (change != Change.RAISED) ? hits.replaceFirst("T\\d+", "T" + Math.round(life)) : hits) + " kills "
				+ (killer == 0 ? 1 : 0) + ",0," + (killer == 2 ? 1 : 0) + " gold " + (killer == 0 ? 10 : 0) + "," + (killer == 2 ? 10 : 0);
	}

	@Test
	void aMissileHitsWhatIsThereWhenItLands() throws IOException {
		final StringBuilder wrong = new StringBuilder();
		for (final Change change : Change.values()) {
			for (final Weapon weapon : Weapon.values()) {
				for (final float life : new float[] { 1000, 60 }) {
					final String expected = expected(weapon, change, life);
					final String whole = play(weapon, change, life, false);
					if ((expected != null) && !whole.startsWith(expected + " over ") || whole.endsWith("-1")) {
						wrong.append(change).append(' ').append(weapon).append(' ').append(life).append(':').append(whole).append(" instead of ")
								.append(expected).append('\n');
					}
					final String loaded = life < 100 ? whole : play(weapon, change, life, true);
					if (!loaded.equals(whole)) {
						wrong.append(change).append(' ').append(weapon).append(':').append(whole).append(" but loaded").append(loaded).append('\n');
					}
				}
			}
		}
		assertEquals("", wrong.toString());
	}
}
