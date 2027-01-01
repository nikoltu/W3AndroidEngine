package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.SingleOrderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;

/** Whom an area spell of a radius of 300 reaches, and the jumps of chains while something happens to those they meet. */
class AreaSpellReachTest {
	private static final float X = 1800;
	private static final float Y = 1500;
	private static final float AREA = 300;
	private static final int PLAYED = 160;

	private static SpellStage stage(final String id, final String... data) throws IOException {
		final SpellStage stage = new SpellStage(id);
		final String row = BuiltInSpells.row(id);
		if (BehaviorSpells.KINDS.containsKey(id)) {
			stage.with(id, data);
		}
		else {
			stage.ability(id, id, row.substring(row.indexOf("levels=1\n") + "levels=1\n".length()));
		}
		stage.unitType("t0ca", "regenHP=0", "weapsOn=0", "castpt=0", "castbsw=0", "propWin=180", "abilList=" + id);
		stage.unitType("t0sm", "regenHP=0", "weapsOn=0");
		stage.unitType("t0bg", "regenHP=0", "weapsOn=0", "collision=48");
		stage.unitType("t0ai", "regenHP=0", "weapsOn=0", "movetp=fly", "moveHeight=200", "targType=air");
		return stage.start();
	}

	private static String look(final CUnit unit) {
		final StringBuilder look = new StringBuilder().append(unit.getLife()).append(' ').append(unit.getMana());
		for (final CAbility ability : unit.getAbilities()) {
			look.append(' ').append(ability.getAlias());
		}
		return look.toString();
	}

	private static int order(final CUnit caster, final String id) {
		final CAbility ability = BehaviorSpells.ability(caster, id);
		return ability instanceof AbilityBuilderActiveAbility
				? ((AbilityBuilderActiveAbility) ability).getUICastOrderId()
				: ((SingleOrderAbility) ability).getBaseOrderId();
	}

	/** The body of a unit counts: a big one is reached from farther, one in the air like any other. */
	@ParameterizedTest
	@ValueSource(strings = { "AHbz", "ANrf", "ANmo", "ANdh", "ANhs", "AUfn", "AHtc", "AOws", "ANin", "ANsi", "AHcr", "AEtq",
			"AIha", "ANse" })
	void theRimIsReachedWithTheBody(final String id) throws IOException {
		final boolean atUnit = id.equals("ANdh") || id.equals("AUfn");
		final boolean atPoint = id.matches("AHbz|ANrf|ANmo|ANhs|ANin|ANsi|ANse");
		final boolean onFriends = id.matches("AHcr|AEtq|AIha|ANse");
		final SpellStage stage = stage(id);
		try {
			final int player = onFriends ? 0 : 1;
			final CUnit caster = stage.place("t0ca", 0, atPoint || atUnit ? X - 500 : X, Y);
			final CUnit middle = atUnit ? stage.place("t0sm", player, X, Y) : null;
			final CUnit[] units = { stage.place("t0sm", player, X, Y + AREA + 12), stage.place("t0sm", player, X, Y - AREA - 22),
					stage.place("t0bg", player, X + AREA + 44, Y), stage.place("t0bg", player, X - 250, Y - 250),
					stage.place("t0ai", player, X + 150, Y + 150) };
			stage.play(3);
			caster.setMana(500);
			final String[] before = new String[units.length];
			final StringBuilder expected = new StringBuilder();
			for (int i = 0; i < units.length; i++) {
				units[i].setLife(stage.game.game, 4000);
				units[i].setMana(300);
				before[i] = look(units[i]);
				expected.append(units[i].distance(X, Y) <= AREA ? "reached " : "spared ");
			}
			assertEquals("reached spared reached spared reached ", expected.toString());
			if (atUnit) {
				stage.order(caster, id, order(caster, id), middle);
			}
			else if (atPoint) {
				stage.order(caster, id, order(caster, id), X, Y);
			}
			else {
				stage.order(caster, id, order(caster, id));
			}
			final boolean[] reached = new boolean[units.length];
			for (int step = 0; step < PLAYED; step++) {
				stage.play(1);
				for (int i = 0; i < units.length; i++) {
					reached[i] |= !before[i].equals(look(units[i]));
				}
			}
			final StringBuilder told = new StringBuilder();
			for (final boolean one : reached) {
				told.append(one ? "reached " : "spared ");
			}
			assertEquals(expected.toString(), told.toString());
		}
		finally {
			stage.game.close();
		}
	}

	/** The life each of a row of four loses or wins; the bolt reaches the first a quarter of a second after the effect. */
	@ParameterizedTest
	@CsvSource({ "AOcl, NOTHING, 0, '30 22.5 16.9 0'", "AOcl, KILLED, 0, 'dead 22.5 16.9 0'", "AOcl, REMOVED, 0, 'gone 0 0 0'",
			"AOcl, INVULNERABLE, 0, '0 22.5 16.9 0'", "AOcl, INVULNERABLE, 1, '30 0 22.5 16.9'",
			"AOcl, KILLED, 1, '30 dead 22.5 16.9'", "AOcl, CASTER_KILLED, 0, '30 22.5 16.9 0'",
			"AOhw, NOTHING, 0, '-30 -22.5 -16.9 0'", "AOhw, KILLED, 0, 'dead -22.5 -16.9 0'", "AOhw, REMOVED, 0, 'gone 0 0 0'",
			"AOhw, KILLED, 1, '-30 dead -22.5 -16.9'" })
	void aChainGoesOnPastWhomItCannotHit(final String id, final String what, final int whom, final String told)
			throws IOException {
		final SpellStage stage = stage(id, "DataA1=30", "DataB1=3", "DataC1=0.25", "Area1=190", "Rng1=600", "Cast1=0");
		try {
			final CUnit caster = stage.place("t0ca", 0, 1000, Y);
			// A jump needs a target that the player sees, also when the caster no longer looks.
			stage.place("t0sm", 0, 1400, Y - 500);
			final CUnit[] units = new CUnit[4];
			for (int i = 0; i < units.length; i++) {
				units[i] = stage.place("t0sm", id.equals("AOcl") ? 1 : 0, 1300 + (100 * i), Y);
			}
			stage.play(3);
			caster.setMana(500);
			for (int i = 0; i < units.length; i++) {
				units[i].setLife(stage.game.game, 4000 + (100 * i));
			}
			stage.order(caster, id, order(caster, id), units[0]);
			for (int i = 0; (i < 30) && stage.steps(caster, SpellStage.EFFECT).isEmpty(); i++) {
				stage.play(1);
			}
			if (what.equals("KILLED")) {
				units[whom].kill(stage.game.game);
			}
			else if (what.equals("REMOVED")) {
				stage.game.game.removeUnit(units[whom]);
			}
			else if (what.equals("INVULNERABLE")) {
				units[whom].setInvulnerable(stage.game.game, true);
			}
			else if (what.equals("CASTER_KILLED")) {
				caster.kill(stage.game.game);
			}
			stage.play(40);
			final StringBuilder lost = new StringBuilder();
			for (int i = 0; i < units.length; i++) {
				final float change = Math.round(((4000 + (100 * i)) - units[i].getLife()) * 10) / 10f;
				lost.append(i == 0 ? "" : " ").append(units[i].isRemovedFromGame() ? "gone" : units[i].isDead() ? "dead"
						: change == Math.round(change) ? String.valueOf(Math.round(change)) : String.valueOf(change));
			}
			assertEquals(told, lost.toString());
		}
		finally {
			stage.game.close();
		}
	}
}
