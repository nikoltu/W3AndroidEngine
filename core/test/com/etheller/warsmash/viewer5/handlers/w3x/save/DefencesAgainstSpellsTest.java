package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.SingleOrderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;

/** Every spell at a hero, a resistant skin, a spell shield and magic immunity, alone and together. */
class DefencesAgainstSpellsTest {
	private static final int ORDERED = 20;
	/** From here on a spell that casts itself finds no mana for a second time. */
	private static final int CAST_ONCE = ORDERED + 50;
	/** After the longer of the two times. */
	private static final int END = ORDERED + 230;
	private static final String SKIN = "Arsk";
	private static final String SHIELD = "zsh1";
	private static final String IMMUNITY = "Amim";

	private static final class Scene extends BuiltInSpells {
		private final String id;

		Scene(final String id) {
			super(id);
			this.id = id;
		}

		@Override
		String assets() {
			return new BehaviorSpells(this.id, IMMUNITY, "Aply", SKIN, "ANss").assets();
		}

		@Override
		String units() {
			final StringBuilder text = new StringBuilder(super.units());
			for (final String abilities : List.of("", SKIN, SHIELD, IMMUNITY, SHIELD + "," + IMMUNITY, IMMUNITY + "," + SHIELD, SHIELD + "," + SKIN)) {
				text.append(type(target(abilities, false), "abilList=" + abilities)).append(type(target(abilities, true), "abilList=" + abilities,
						"STR=0", "AGI=0", "INT=0", "Primary=STR", "Propernames=First", "nameCount=1"));
			}
			return text.toString().replace("weapsOn=1", "weapsOn=0").replaceAll("regenHP=[\\d.]+", "regenHP=0");
		}

		@Override
		String abilities() {
			return super.abilities().replaceAll("(?m)^Dur(\\d)=.*$", "Dur$1=3").replaceAll("(?m)^HeroDur(\\d)=.*$", "HeroDur$1=8")
					+ "\n[" + SKIN + "]\ncode=Arsk\nlevels=1\n[" + SHIELD + "]\ncode=ANss\nlevels=1\nCool1=900\n[" + IMMUNITY
					+ "]\ncode=Amim\nlevels=1\n";
		}
	}

	private static String target(final String abilities, final boolean hero) {
		final String name = abilities.isEmpty() ? "non"
				: abilities.contains(",") ? abilities.charAt(1) + "0" + abilities.charAt(6) : abilities.substring(1);
		return (hero ? "X" : "x") + name;
	}

	private record Outcome(boolean changed, int seconds, int lost, boolean shieldUsed) {
	}

	private static String look(final CUnit unit) {
		final StringBuilder look = new StringBuilder();
		for (final CAbility ability : unit.getAbilities()) {
			look.append(ability.getAlias());
		}
		return look.append(unit.getTypeId()).append(unit.getPlayerIndex()).append(unit.isHidden()).append(unit.getSpeed())
				.append(Math.round(unit.getMana())).append(unit.getCurrentBehavior()).toString();
	}

	/** Null for a spell that is not cast at this one. */
	private static Outcome cast(final String id, final String abilities, final boolean hero) throws IOException {
		final Scene scene = new Scene(id);
		final ContinuedGame game = new ContinuedGame(scene);
		try {
			final CUnit caster = game.place(BuiltInSpells.CASTER, 0, 1000, 1000);
			final CUnit enemy = game.place(target(abilities, hero), 1, 1100, 1450);
			final CUnit friend = game.place(BehaviorSpells.PLAIN, 0, 1400, 1100);
			final CUnit body = game.place(BehaviorSpells.PLAIN, 1, 900, 1100);
			final CUnit creep = game.place(BehaviorSpells.PLAIN, 12, 900, 1300);
			final CUnit undead = game.place(BuiltInSpells.UNDEAD, 0, 800, 1000);
			game.playTo(2);
			body.kill(game.game);
			enemy.setLife(game.game, 5000);
			enemy.setMana(50);
			friend.setLife(game.game, 5000);
			game.playTo(ORDERED);
			final CAbility ability = BehaviorSpells.ability(caster, id);
			if (!(ability instanceof SingleOrderAbility) && !(ability instanceof AbilityBuilderActiveAbility)) {
				return null;
			}
			final int order = ability instanceof AbilityBuilderActiveAbility
					? ((AbilityBuilderActiveAbility) ability).getUICastOrderId()
					: ((SingleOrderAbility) ability).getBaseOrderId();
			final String[] refused = { null };
			scene.orders.add(() -> refused[0] = BuiltInSpells.order(game, caster, ability, order, enemy, friend, body, creep, undead));
			final String before = look(enemy);
			int first = 0;
			int last = 0;
			for (int step = ORDERED + 1; step <= END; step++) {
				game.playTo(step);
				if (step == CAST_ONCE) {
					caster.setMana(0);
				}
				if (!look(enemy).equals(before)) {
					first = first == 0 ? step : first;
					last = step;
				}
			}
			final int lost = Math.round(5000 - enemy.getLife());
			final boolean shieldUsed = abilities.contains(SHIELD)
					&& (enemy.getCooldownRemainingTicks(game.game, War3ID.fromString(SHIELD)) > 0);
			return refused[0] != null ? null : new Outcome((last > 0) || (lost != 0), last - first, lost, shieldUsed);
		}
		finally {
			game.close();
		}
	}

	@Test
	void theDefencesCountInTheSameOrderForEverySpell() throws IOException {
		final StringBuilder wrong = new StringBuilder();
		final List<String> ids = new ArrayList<>(BuiltInSpells.codes());
		ids.addAll(BehaviorSpells.active());
		int shielded = 0;
		int shorter = 0;
		for (final String id : ids) {
			final Outcome plain = cast(id, "", false);
			if ((plain == null) || !plain.changed()) {
				continue;
			}
			final Outcome hero = cast(id, "", true);
			final Outcome skin = cast(id, SKIN, false);
			final Outcome heroWithSkin = cast(id, SKIN, true);
			if ((hero != null) && (skin != null)) {
				shorter += hero.seconds() != plain.seconds() ? 1 : 0;
				if (hero.seconds() != skin.seconds()) {
					wrong.append(id).append(" resistant skin is no hero: ").append(plain).append(hero).append(skin).append('\n');
				}
				if (!hero.equals(heroWithSkin)) {
					wrong.append(id).append(" a hero's skin counts again: ").append(hero).append(heroWithSkin).append('\n');
				}
			}
			final Outcome immune = cast(id, IMMUNITY, false);
			final Outcome shield = cast(id, SHIELD, false);
			final Outcome both = cast(id, SHIELD + "," + IMMUNITY, false);
			if ((both != null) && !both.equals(cast(id, IMMUNITY + "," + SHIELD, false))) {
				wrong.append(id).append(" goes by which came first: ").append(both).append('\n');
			}
			// Measured on 1.29: Finger of Death is taken and paid for at an immune unit. Whether its shield goes is not.
			if (!id.equals("ANfd") && ((immune == null) || !immune.changed()) && (both != null) && both.shieldUsed()) {
				wrong.append(id).append(" uses up the shield of an immune one\n");
			}
			if ((shield != null) && shield.shieldUsed()) {
				shielded++;
				if (shield.changed()) {
					wrong.append(id).append(" gets through the shield it used up: ").append(shield).append('\n');
				}
				if (!shield.equals(cast(id, SHIELD + "," + SKIN, false))) {
					wrong.append(id).append(" shield and skin\n");
				}
			}
		}
		assertEquals("", wrong.toString());
		assertTrue((shielded >= 30) && (shorter >= 20), shielded + " " + shorter);
	}
}
