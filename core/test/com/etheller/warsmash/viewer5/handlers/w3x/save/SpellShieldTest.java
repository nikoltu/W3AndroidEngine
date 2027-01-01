package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.SingleOrderAbility;

/** A spell shield (Amulet of Spell Shield) uses itself up on the first harmful spell of an enemy at its unit. */
class SpellShieldTest {
	private static final int ENOUGH = 50;

	private static SpellStage stage(final String id, final String targetType) throws IOException {
		final SpellStage stage = new SpellStage("ANss");
		stage.with("ANss", "Cool1=40");
		final String row = BuiltInSpells.row(id);
		final String fields = row.substring(row.indexOf("levels=1\n") + "levels=1\n".length())
				.replaceAll("(?m)^(targs|Dur|HeroDur|DataA|Cool)1=.*\n", "");
		stage.ability(id, id, fields, "targs1=ground,air,enemy,friend,self,neutral,vuln", "Dur1=10", "HeroDur1=10",
				"DataA1=30", "Cool1=0.1");
		stage.unitType("t0ca", "regenHP=0", "weapsOn=0", "castpt=0", "castbsw=0", "propWin=180", "abilList=" + id);
		stage.unitType("t0sh", "regenHP=0", "weapsOn=0", "type=" + targetType, "abilList=ANss");
		stage.ability("ANs2", "ANss", "Cool1=40");
		stage.unitType("t0s2", "regenHP=0", "weapsOn=0", "abilList=ANss,ANs2");
		stage.unitType("t0no", "regenHP=0", "weapsOn=0", "type=" + targetType);
		return stage.start();
	}

	/** What a spell can change of a unit; the shield itself is an ability like any other. */
	private static String look(final CUnit unit) {
		final StringBuilder look = new StringBuilder();
		look.append(Math.round(unit.getLife())).append(' ').append(Math.round(unit.getMana())).append(' ')
				.append(unit.getPlayerIndex()).append(' ').append(unit.isHidden()).append(' ').append(unit.isDead());
		for (final CAbility ability : unit.getAbilities()) {
			look.append(' ').append(ability.getAlias());
		}
		return look.toString();
	}

	private static void cast(final SpellStage stage, final CUnit caster, final String id, final CUnit target) {
		stage.order(caster, id, ((SingleOrderAbility) BehaviorSpells.ability(caster, id)).getBaseOrderId(), target);
	}


	@ParameterizedTest
	@ValueSource(strings = { "AHtb", "ACtb", "ANfb", "AUdc", "AEer", "AEmb", "Acyc", "ANch", "ANfd", "AHdr", "ANdr",
			"AIso", "Acmg", "Apos", "AHmc", "AHhs", "Aste", "AHhb", "ANtm" })
	void onlyTheFirstSpellIsHeldOff(final String id) throws IOException {
		final String type = id.equals("AHhb") ? "undead" : id.equals("Acmg") ? "summoned" : "";
		final SpellStage stage = stage(id, type);
		try {
			final CUnit first = stage.place("t0ca", 0, 1000, 1000);
			final CUnit second = stage.place("t0ca", 0, 1000, 2500);
			final CUnit shielded = stage.place("t0sh", 1, 1300, 1000);
			final CUnit plain = stage.place("t0no", 1, 1300, 2500);
			stage.play(2);
			for (final CUnit unit : new CUnit[] { first, second, shielded, plain }) {
				unit.setLife(stage.game.game, 4000);
				unit.setMana(500);
			}
			final String shieldedBefore = look(shielded);
			final String plainBefore = look(plain);
			cast(stage, first, id, shielded);
			cast(stage, second, id, plain);
			stage.play(ENOUGH);
			assertNotEquals(plainBefore, look(plain), "the spell does nothing at all");
			assertEquals(shieldedBefore, look(shielded));
			assertEquals(1, stage.steps(first, SpellStage.ENDCAST).size());

			if (!first.isDead() && !first.isRemovedFromGame()) {
				cast(stage, first, id, shielded);
				stage.play(ENOUGH);
				assertNotEquals(shieldedBefore, look(shielded), "the shield held off a second spell");
			}
		}
		finally {
			stage.game.close();
		}
	}

	@Test
	void aSpellOfAFriendIsLetThrough() throws IOException {
		final SpellStage stage = stage("AHhb", "");
		try {
			final CUnit caster = stage.place("t0ca", 0, 1000, 1000);
			final CUnit friend = stage.place("t0sh", 0, 1300, 1000);
			stage.play(2);
			caster.setMana(500);
			friend.setLife(stage.game.game, 4000);
			cast(stage, caster, "AHhb", friend);
			stage.play(ENOUGH);
			assertEquals(4030, friend.getLife(), 0.5f);
		}
		finally {
			stage.game.close();
		}
	}

	@Test
	void twoShieldsHoldOffOneSpellEach() throws IOException {
		final SpellStage stage = stage("AHtb", "");
		try {
			final CUnit caster = stage.place("t0ca", 0, 1000, 1000);
			final CUnit target = stage.place("t0s2", 1, 1300, 1000);
			stage.play(2);
			caster.setMana(500);
			target.setLife(stage.game.game, 4000);
			final StringBuilder lives = new StringBuilder();
			for (int i = 0; i < 3; i++) {
				cast(stage, caster, "AHtb", target);
				stage.play(ENOUGH);
				lives.append(Math.round(target.getLife())).append(' ');
			}
			assertEquals("4000 4000 3970 ", lives.toString());
		}
		finally {
			stage.game.close();
		}
	}
}
