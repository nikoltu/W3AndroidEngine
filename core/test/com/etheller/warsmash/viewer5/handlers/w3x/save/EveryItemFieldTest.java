package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.function.ConvertedConstant;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.save.EveryUnitFieldTest.Probe;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;

/**
 * Every value a script may set on one item, and on an ability of one item: no other item of the type has it, it reads
 * back, and it stays with the item through what happens to its carrier, as one that has it from the data.
 */
class EveryItemFieldTest {
	/** All the numbers of the abilities, not only the first. */
	private static final boolean ALL = "all".equals(System.getenv("BEHAVIOR_CASES"));

	private enum Way {
		FROM_THE_DATA, SET_ON_THE_GROUND, SET_WHEN_CARRIED, NOT_SET
	}

	private static final String FORM_ID = "Xh02";

	private static final class World extends ContinuedGame.Story {
		private final String id;
		private final String field;

		World(final String id, final String field) {
			this.id = id;
			this.field = field;
		}

		@Override
		String assets() {
			return this.id == null ? super.assets() : new ScriptedAbilities(this.id).assets();
		}

		@Override
		String units() {
			final String hero = OldSaveWorld.FIGHTER + "\nacquire=0\nSTR=22\nAGI=13\nINT=17\nSTRplus=2\nAGIplus=1\nINTplus=1\n"
					+ "Primary=STR\nmanaN=200\nmana0=100\nregenMana=0.5\nPropernames=First\nnameCount=1\nabilList=AInv\n";
			return "[Xh01]\n" + hero + "[Xh02]\n" + hero + "HP=700\ndef=4\nspd=300\ndmgplus1=31\n[x001]\n" + OldSaveWorld.FIGHTER
					+ "\nacquire=0\n";
		}

		@Override
		String items() {
			final String usual = "\nHP=75\ndroppable=1\npawnable=1\nLevel=1\nclass=Permanent\nName=Ring\n";
			return "[xi01]" + usual + "abilList=" + (this.id == null ? "" : "q001") + "\n[xi02]" + usual + "abilList="
					+ (this.id == null ? "" : "q002") + "\n[xi03]" + usual + "usable=1\nuses=3\nperishable=1\n";
		}

		@Override
		String abilities() {
			final StringBuilder text = new StringBuilder(
					"[AInv]\ncode=AInv\nlevels=1\nDataA1=6\nDataB1=1\nDataC1=1\nDataD1=1\nDataE1=1\n");
			if (this.id != null) {
				final Map<String, String> row = ScriptedAbilities.row(this.id);
				row.put("levels", "1");
				write(text, "q001", row);
				row.put(this.field, String.valueOf(twice(row.get(this.field))));
				write(text, "q002", row);
			}
			return text.toString();
		}

		private static void write(final StringBuilder text, final String id, final Map<String, String> row) {
			text.append('[').append(id).append("]\n");
			row.forEach((name, value) -> text.append(name).append('=').append(value).append('\n'));
		}

		@Override
		String script() {
			return "type ability extends handle\nfunction main takes nothing returns nothing\nendfunction\n";
		}
	}

	private static float twice(final String value) {
		return 2 * Float.parseFloat(value);
	}

	private static ContinuedGame begun(final World world) throws IOException {
		final ContinuedGame game = ScriptedAbilities.withFields(new ContinuedGame(world));
		game.playTo(2);
		return game;
	}

	/** What the hero is with what it carries. */
	private static String state(final CUnit unit) {
		final StringBuilder text = new StringBuilder();
		text.append(unit.getMaximumLife()).append(' ').append(unit.getMaximumMana()).append(' ').append(unit.getSpeed()).append(' ')
				.append(unit.getDefense()).append(' ').append(unit.getHeroData().getStrength().getCurrent()).append(' ')
				.append(unit.getHeroData().getAgility().getCurrent()).append(' ')
				.append(unit.getHeroData().getIntelligence().getCurrent()).append(' ').append(unit.getLifeRegenBonus()).append(' ')
				.append(unit.getManaRegenBonus());
		for (final CUnitAttack attack : unit.getUnitSpecificAttacks()) {
			text.append(' ').append(attack.getMinDamageDisplay()).append('-').append(attack.getMaxDamageDisplay()).append('+')
					.append(attack.getTotalTemporaryDamageBonus()).append('/').append(attack.getCooldownTime());
		}
		return text.toString();
	}

	private static float read(final ContinuedGame game, final CItem item, final String ability, final String field) {
		final CAbility found = EveryUnitFieldTest
				.call(game, "BlzGetItemAbility", List.of(item, EveryUnitFieldTest.id(ability).getValue()))
				.visit(ObjectJassValueVisitor.<CAbility>getInstance());
		return found == null ? Float.NaN
				: EveryUnitFieldTest.call(game, "BlzGetAbilityRealLevelField", List.of(found, constant(field), 0))
						.visit(RealJassValueVisitor.getInstance()).floatValue();
	}

	private static ConvertedConstant constant(final String field) {
		return new ConvertedConstant("abilityreallevelfield", EveryUnitFieldTest.id(ScriptedAbilities.fieldId(field)).getValue());
	}

	private static List<String> life(final String id, final String field, final Way way) throws IOException {
		ContinuedGame game = begun(new World(id, field));
		final String ability = way == Way.FROM_THE_DATA ? "q002" : "q001";
		final float value = twice(ScriptedAbilities.row(id).get(field));
		CUnit hero = game.place("Xh01", 0, 0, 0);
		CUnit other = game.place("Xh01", 0, 1500, 1500);
		CItem item = game.game.createItem(EveryUnitFieldTest.id(way == Way.FROM_THE_DATA ? "xi02" : "xi01"), -1500, -1500);
		final CItem same = game.game.createItem(EveryUnitFieldTest.id("xi01"), -1500, 1500);
		if (way == Way.SET_ON_THE_GROUND) {
			set(game, item, field, value);
		}
		EveryUnitFieldTest.call(game, "UnitAddItem", List.of(hero, item));
		if (way == Way.SET_WHEN_CARRIED) {
			set(game, item, field, value);
		}
		final List<String> said = new ArrayList<>();
		said.add("same " + read(game, same, "q001", field));
		tell(said, "carried", game, hero, item, ability, field);
		game.playTo(30);
		tell(said, "later", game, hero, item, ability, field);
		EveryUnitFieldTest.call(game, "UnitRemoveItem", List.of(hero, item));
		tell(said, "dropped", game, hero, item, ability, field);
		EveryUnitFieldTest.call(game, "UnitAddItem", List.of(other, item));
		tell(said, "taken by another", game, other, item, ability, field);
		EveryUnitFieldTest.call(game, "UnitAddItem", List.of(hero, item));
		EveryUnitFieldTest.call(game, "SetHeroLevel", List.of(hero, 3, false));
		tell(said, "level", game, hero, item, ability, field);
		hero.setTypeId(game.game, EveryUnitFieldTest.id(FORM_ID), false);
		tell(said, "form", game, hero, item, ability, field);
		hero.setTypeId(game.game, EveryUnitFieldTest.id("Xh01"), false);
		tell(said, "form over", game, hero, item, ability, field);
		EveryUnitFieldTest.call(game, "SetUnitOwner", List.of(hero, game.game.getPlayer(1), true));
		tell(said, "owner", game, hero, item, ability, field);
		final int[] handles = { hero.getHandleId(), other.getHandleId(), item.getHandleId() };
		final ContinuedGame loaded = ScriptedAbilities.withFields(game.savedAndLoaded());
		game.close();
		game = loaded;
		hero = game.game.getUnit(handles[0]);
		other = game.game.getUnit(handles[1]);
		item = (CItem) game.game.getWidget(handles[2]);
		tell(said, "loaded", game, hero, item, ability, field);
		EveryUnitFieldTest.call(game, "UnitAddItem", List.of(other, item));
		tell(said, "taken after the load", game, other, item, ability, field);
		EveryUnitFieldTest.call(game, "KillUnit", List.of(other));
		game.playTo(100);
		EveryUnitFieldTest.call(game, "ReviveHero", List.of(other, 0f, 0f, false));
		tell(said, "revived", game, other, item, ability, field);
		game.close();
		return said;
	}

	private static void set(final ContinuedGame game, final CItem item, final String field, final float value) {
		final CAbility ability = EveryUnitFieldTest
				.call(game, "BlzGetItemAbility", List.of(item, EveryUnitFieldTest.id("q001").getValue()))
				.visit(ObjectJassValueVisitor.<CAbility>getInstance());
		if (ability != null) {
			EveryUnitFieldTest.call(game, "BlzSetAbilityRealLevelField", List.of(ability, constant(field), 0, value));
		}
	}

	private static void tell(final List<String> said, final String when, final ContinuedGame game, final CUnit hero,
			final CItem item, final String ability, final String field) {
		said.add(when + ": reads " + read(game, item, ability, field) + ", " + state(hero));
	}

	@Test
	void aNumberSetOnTheAbilityOfOneItemGoesWithIt() throws IOException {
		final StringBuilder wrong = new StringBuilder();
		int changed = 0;
		for (final String id : ScriptedAbilities.everyId()) {
			if (!id.startsWith("AI")) {
				continue;
			}
			for (final Map.Entry<String, String> field : ScriptedAbilities.row(id).entrySet()) {
				if (!field.getKey().matches(ALL ? "(Data.|Cool|Cost|Area|Dur)1" : "DataA1")
						|| !field.getValue().matches("-?[0-9.]+") || (Float.parseFloat(field.getValue()) == 0)) {
					continue;
				}
				final List<String> given = life(id, field.getKey(), Way.FROM_THE_DATA);
				for (final Way way : new Way[] { Way.SET_ON_THE_GROUND, Way.SET_WHEN_CARRIED }) {
					final List<String> set = life(id, field.getKey(), way);
					for (int i = 0; i < given.size(); i++) {
						if (!given.get(i).equals(set.get(i))) {
							wrong.append(id + " " + field.getKey() + " " + way + "\n   data " + given.get(i) + "\n   set  "
									+ set.get(i) + "\n");
							break;
						}
					}
				}
				if (field.getKey().equals("DataA1") && !given.get(1).equals(life(id, field.getKey(), Way.NOT_SET).get(1))) {
					changed++;
				}
			}
		}
		assertEquals("", wrong.toString());
		// that a number that does not arrive would be seen
		assertTrue(changed > 80, "only " + changed + " of the first numbers show");
	}

	private enum Event {
		TIME, TAKEN, DROPPED, NEXT_HERO, CARRIER_FORM, CARRIER_FORM_AND_BACK, CARRIER_REVIVED, CARRIER_OWNER, ITEM_PLAYER, SAVED
	}

	@Test
	void aValueSetOnOneItemIsItsOwnAndStays() throws IOException {
		final StringBuilder text = new StringBuilder();
		for (final String type : new String[] { "xi01", "xi03" }) {
			for (final Event event : Event.values()) {
				for (final Probe probe : EveryUnitFieldTest.probes(true)) {
					ContinuedGame game = begun(new World(null, null));
					CItem item = game.game.createItem(EveryUnitFieldTest.id(type), -1000, 0);
					final CItem same = game.game.createItem(EveryUnitFieldTest.id(type), -1000, 500);
					final CUnit hero = game.place("Xh01", 0, 0, 0);
					final CUnit second = game.place("Xh01", 0, 500, 0);
					if (event != Event.TIME && event != Event.TAKEN && event != Event.SAVED) {
						EveryUnitFieldTest.call(game, "UnitAddItem", List.of(hero, item));
					}
					final Object was = probe.get(game, item);
					final Object value = probe.other(was);
					probe.set(game, item, value);
					final Object read = probe.get(game, item);
					if (event == Event.TIME) {
						final CItem later = game.game.createItem(EveryUnitFieldTest.id(type), 0, 900);
						if (!EveryUnitFieldTest.same(read, value)) {
							text.append(type + " " + probe.name + " set " + value + " reads " + read + " was " + was + "\n");
						}
						if (!EveryUnitFieldTest.same(probe.get(game, same), was) || !EveryUnitFieldTest.same(probe.get(game, later), was)) {
							text.append(type + " " + probe.name + " OTHERS change\n");
						}
					}
					switch (event) {
					case TIME:
						game.playTo(40);
						break;
					case TAKEN:
						EveryUnitFieldTest.call(game, "UnitAddItem", List.of(hero, item));
						break;
					case DROPPED:
						EveryUnitFieldTest.call(game, "UnitRemoveItem", List.of(hero, item));
						break;
					case NEXT_HERO:
						EveryUnitFieldTest.call(game, "UnitAddItem", List.of(second, item));
						break;
					case CARRIER_FORM:
						hero.setTypeId(game.game, EveryUnitFieldTest.id(FORM_ID), false);
						break;
					case CARRIER_FORM_AND_BACK:
						hero.setTypeId(game.game, EveryUnitFieldTest.id(FORM_ID), false);
						hero.setTypeId(game.game, EveryUnitFieldTest.id("Xh01"), false);
						break;
					case CARRIER_REVIVED:
						EveryUnitFieldTest.call(game, "KillUnit", List.of(hero));
						game.playTo(100);
						EveryUnitFieldTest.call(game, "ReviveHero", List.of(hero, 0f, 0f, false));
						break;
					case CARRIER_OWNER:
						EveryUnitFieldTest.call(game, "SetUnitOwner", List.of(hero, game.game.getPlayer(1), true));
						break;
					case ITEM_PLAYER:
						EveryUnitFieldTest.call(game, "SetItemPlayer", List.of(item, game.game.getPlayer(1), true));
						break;
					default:
						final int handle = item.getHandleId();
						final ContinuedGame loaded = game.savedAndLoaded();
						game.close();
						game = loaded;
						item = (CItem) game.game.getWidget(handle);
						break;
					}
					final Object now = probe.get(game, item);
					if (!EveryUnitFieldTest.same(now, value)) {
						text.append(type + " " + probe.name + " after " + event + ": set " + value + " now " + now + "\n");
					}
					game.close();
				}
			}
		}
		assertEquals("", text.toString());
	}
}
