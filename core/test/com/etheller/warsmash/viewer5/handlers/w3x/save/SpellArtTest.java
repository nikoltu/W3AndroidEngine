package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.SingleOrderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;

/**
 * Which art of its data every built-in spell draws, and where: test-resources/spell-art.txt has a row for each. A new
 * spell or another art needs a new row; the test writes the table as it is to build/spell-art.txt.
 */
class SpellArtTest {
	private static String drawn(final String id) throws IOException {
		final Set<String> art = new TreeSet<>();
		final CUnit[] caster = new CUnit[1];
		final BuiltInSpells spells = new BuiltInSpells(id) {
			@Override
			void shown(final String method, final Object[] args) {
				if (method.equals("spawnProjectileArt") && (args.length == 3)) {
					art.add("MISSILE of " + args[2]);
				}
				if ((args == null) || !method.contains("Effect")) {
					return;
				}
				String kind = null;
				String alias = null;
				String where = "point";
				for (final Object arg : args) {
					if (arg instanceof CEffectType) {
						kind = arg.toString();
					}
					else if (arg instanceof War3ID) {
						alias = arg.toString();
					}
					else if (arg instanceof CUnit) {
						where = arg == caster[0] ? "caster" : "unit";
					}
				}
				if (kind != null) {
					art.add(kind + " of " + alias + " " + where);
				}
			}
		};
		final ContinuedGame game = new ContinuedGame(spells);
		final Set<Integer> events = new TreeSet<>();
		try {
			caster[0] = game.place(BuiltInSpells.CASTER, 0, 1000, 1000);
			final CUnit enemy = game.place(BehaviorSpells.PLAIN, 1, 1100, 1300);
			final CUnit friend = game.place(BehaviorSpells.PLAIN, 0, 1200, 1100);
			final CUnit body = game.place(BehaviorSpells.PLAIN, 1, 900, 1100);
			final CUnit creep = game.place(BehaviorSpells.PLAIN, 12, 900, 1300);
			final CUnit fallen = game.place(BehaviorSpells.PLAIN, 0, 1000, 700);
			final CUnit undead = game.place(BuiltInSpells.UNDEAD, 0, 800, 1000);
			final CUnit hall = game.place(BuiltInSpells.HALL, 0, 700, 1200);
			final CDestructable tree = game.game.createDestructable(War3ID.fromString("xt01"), 1300, 900, 0, 1, 0);
			game.playTo(2);
			body.kill(game.game);
			fallen.kill(game.game);
			for (final CUnit unit : new CUnit[] { caster[0], enemy, friend }) {
				unit.setLife(game.game, 4000);
				unit.setMana(500);
			}
			game.playTo(60);
			final CAbility ability = BehaviorSpells.ability(caster[0], id);
			if (ability == null) {
				return "not on the unit " + art;
			}
			final String name = ability.getClass().getSimpleName();
			if (!(ability instanceof SingleOrderAbility) && !(ability instanceof AbilityBuilderActiveAbility)) {
				return name + " no order " + art;
			}
			final String[] refused = new String[1];
			game.listener = what -> {
				final String[] words = what.split(" ");
				if (words[0].equals("event") && words[3].equals(String.valueOf(caster[0].getScriptHandleId()))) {
					events.add(Integer.parseInt(words[1]));
				}
			};
			spells.orders.add(() -> refused[0] = BuiltInSpells.order(game, caster[0], ability,
					ability instanceof AbilityBuilderActiveAbility
							? ((AbilityBuilderActiveAbility) ability).getUICastOrderId()
							: ((SingleOrderAbility) ability).getBaseOrderId(),
					enemy, friend, caster[0], body, creep, tree, fallen, undead, hall));
			game.playTo(200);
			return name + (refused[0] == null ? events.contains(SpellStage.EFFECT) ? "" : " no effect " + events : " " + refused[0]) + " " + art;
		}
		finally {
			game.close();
		}
	}

	/** All built-in spells: those of the engine's classes and those of the files in abilityBehaviors. */
	private static String table() throws IOException {
		final Set<String> ids = new TreeSet<>(BuiltInSpells.codes());
		ids.addAll(BehaviorSpells.active());
		final StringBuilder table = new StringBuilder();
		for (final String id : ids) {
			// A buff without a rawcode is written as underscores.
			table.append(id).append(' ').append(drawn(id).replace((char) 0, '_')).append('\n');
		}
		return table.toString();
	}

	@Test
	void everySpellDrawsTheArtOfItsRow() throws IOException {
		final String drawn = table();
		Files.write(Paths.get("build", "spell-art.txt"), drawn.getBytes(StandardCharsets.UTF_8));
		final String expected = new String(Files.readAllBytes(Paths.get("test-resources", "spell-art.txt")),
				StandardCharsets.UTF_8).replace("\r\n", "\n");
		final List<String> rows = new ArrayList<>(Arrays.asList(drawn.split("\n")));
		final List<String> missing = new ArrayList<>(Arrays.asList(expected.split("\n")));
		missing.removeIf(row -> row.startsWith("#") || rows.remove(row));
		assertEquals("", String.join("\n", missing) + (rows.isEmpty() ? "" : "\nis now\n" + String.join("\n", rows)),
				"compare test-resources/spell-art.txt with build/spell-art.txt");
	}
}
