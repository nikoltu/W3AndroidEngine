package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;

/**
 * A hero gains and loses levels, items, tomes, an aura, what a script sets and another form of a hero in any order. Its
 * life, mana, armour, speed, damage, attack speed and regeneration are always what its attributes make of its type, and
 * its current life and mana keep their share, or rise with the maximum at a level and where a script sets an attribute.
 */
class AttributesByChanceTest {
	private static final int STEPS = 300;
	/** Life, mana, armour, speed, damage, primary attribute and regeneration of the two forms. */
	private static final float[][] FORMS = { { 600, 100, 2, 270, 11, 0, 0.25f, 0.7f }, { 900, 250, 5, 300, 19, 1, 1, 0.1f } };
	private static final String[] PRIMARY = { "STR", "AGI" };
	private static final int[] START = { 22, 13, 17 };
	private static final float[] GAIN = { 2.7f, 1.5f, 1.8f };
	private static final int[][] ITEMS = { { 6, 5, 4 }, { -3, -2, -1 }, { 0, 0, 9 } };
	private static final int[] TOME = { 2, 1, 3 };
	private static final int[] AURA = { 5, 3, 4 };

	private static final class Changing extends ContinuedGame.Story {
		private final int seed;
		private final List<String> faults = new ArrayList<>();

		private Changing(final int seed) {
			this.seed = seed;
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			final StringBuilder units = new StringBuilder();
			for (int i = 0; i < 2; i++) {
				final float[] form = FORMS[i];
				units.append("[Xh0").append(i + 1).append("]\n").append(OldSaveWorld.FIGHTER)
						.append(String.join("\n", "", "acquire=0", "STR=22", "AGI=13", "INT=17", "STRplus=2.7", "AGIplus=1.5",
								"INTplus=1.8", "nameCount=1", "Propernames=First", "abilList=AInv", "heroAbilList=AHs1",
								"Primary=" + PRIMARY[i], "HP=" + (int) form[0], "manaN=" + (int) form[1], "def=" + (int) form[2],
								"spd=" + (int) form[3], "dmgplus1=" + (int) form[4], "regenHP=" + form[6], "regenMana=" + form[7], ""));
			}
			return units.toString();
		}

		@Override
		String items() {
			final StringBuilder items = new StringBuilder();
			for (int i = 0; i < ITEMS.length; i++) {
				items.append("[xi0").append(i).append("]\nHP=75\ndroppable=1\nclass=Permanent\nabilList=AI0").append(i).append('\n');
			}
			return items + "[xito]\nHP=75\ndroppable=1\nabilList=AIto\nclass=PowerUp\npowerup=1\nusable=1\nuses=1\nperishable=1\n";
		}

		@Override
		String abilities() {
			final StringBuilder abilities = new StringBuilder("[AInv]\ncode=AInv\nlevels=1\nDataA1=6\nDataB1=1\nDataC1=1\nDataD1=1\nDataE1=1\n"
					+ "[AHs1]\ncode=AIab\nhero=1\nlevels=3\nreqLevel=1\nlevelSkip=1\n");
			for (int i = 0; i < ITEMS.length; i++) {
				abilities.append("[AI0").append(i).append("]\ncode=AIab\n").append(numbers(ITEMS[i]));
			}
			return abilities + "[AIto]\ncode=AIxm\n" + numbers(TOME) + "[Aamk]\ncode=Aamk\n" + numbers(AURA);
		}

		private static String numbers(final int[] of) {
			return "levels=1\nDataA1=" + of[1] + "\nDataB1=" + of[2] + "\nDataC1=" + of[0] + "\n";
		}

		@Override
		String misc() {
			return "AgiMoveBonus=1\nHeroReviveLifeFactor=1";
		}

		@Override
		String script() {
			return String.join("\n", "native SetHeroLevel takes unit u, integer n, boolean b returns nothing",
					"native UnitStripHeroLevel takes unit u, integer n returns boolean",
					"native UnitAddAbility takes unit u, integer id returns boolean",
					"native UnitRemoveAbility takes unit u, integer id returns boolean",
					"native UnitMakeAbilityPermanent takes unit u, boolean b, integer id returns boolean",
					"native UnitAddItem takes unit u, item i returns boolean",
					"native RemoveItem takes item i returns nothing",
					"native SetHeroStr takes unit u, integer n, boolean b returns nothing",
					"native SetHeroAgi takes unit u, integer n, boolean b returns nothing",
					"native SetHeroInt takes unit u, integer n, boolean b returns nothing",
					"function main takes nothing returns nothing", "endfunction", "");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.game.getPlayer(0).setController(CMapControl.USER);
				game.place("Xh01", 0, 1000, 1000);
			}
			if (step >= 4) {
				act(game, step, new Random((this.seed * 1000L) + step));
			}
		}

		private void act(final ContinuedGame game, final int step, final Random random) {
			CUnit hero = null;
			for (final CUnit unit : game.game.getUnitsIncludingNew()) {
				hero = unit.isHero() ? unit : hero;
			}
			final CAbilityHero data = hero.getHeroData();
			final War3ID aura = War3ID.fromString("Aamk");
			hero.setLife(game.game, hero.getMaximumLife() * (0.3f + (random.nextFloat() * 0.7f)));
			hero.setMana(hero.getMaximumMana() * random.nextFloat());
			final float life = hero.getLife();
			final float mana = hero.getMana();
			final int mostLife = hero.getMaximumLife();
			final int mostMana = hero.getMaximumMana();
			final int form = form(hero);
			String what = "nothing";
			boolean rises = false;
			boolean inForm = false;
			final int[] base = { data.getStrength().getBase(), data.getAgility().getBase(), data.getIntelligence().getBase() };
			switch (random.nextInt(9)) {
			case 0:
				what = "level";
				game.call("SetHeroLevel", hero, data.getHeroLevel() + 1 + random.nextInt(3), false);
				rises = true;
				break;
			case 1:
				what = "levels lost";
				game.call("UnitStripHeroLevel", hero, 1 + random.nextInt(4));
				break;
			case 2:
			case 3:
				what = "item";
				game.call("UnitAddItem", hero, game.game.createItem(War3ID.fromString("xi0" + random.nextInt(3)), 1000, 1000));
				break;
			case 4:
				final CItem item = hero.getInventoryData().getItemInSlot(random.nextInt(6));
				if (item != null) {
					what = "item lost";
					game.call("RemoveItem", item);
				}
				break;
			case 5:
				what = "tome";
				game.call("UnitAddItem", hero, game.game.createItem(War3ID.fromString("xito"), 1000, 1000));
				for (int i = 0; i < 3; i++) {
					base[i] += TOME[i];
				}
				break;
			case 6:
				if (hero.getAbilityLevel(aura) > 0) {
					what = "aura gone";
					game.call("UnitRemoveAbility", hero, aura.getValue());
				}
				else {
					what = "aura";
					game.call("UnitAddAbility", hero, aura.getValue());
					game.call("UnitMakeAbilityPermanent", hero, true, aura.getValue());
				}
				break;
			case 7:
				what = "script";
				final int which = random.nextInt(3);
				final int to = 40 + random.nextInt(30);
				game.call(new String[] { "SetHeroStr", "SetHeroAgi", "SetHeroInt" }[which], hero, to, true);
				base[which] = to - (int) ((data.getHeroLevel() - 1) * GAIN[which]);
				rises = true;
				break;
			default:
				what = "form";
				hero.setTypeId(game.game, War3ID.fromString("Xh0" + (2 - form)), true);
				inForm = true;
				break;
			}
			fault(step, what, expected(hero, base), found(hero));
			final float factor = hero.getMaximumLife() / (float) mostLife;
			near(step, what + " life", rises && (factor > 1) ? (life + hero.getMaximumLife()) - mostLife : life * factor, hero.getLife());
			final float manaFactor = hero.getMaximumMana() / (float) mostMana;
			near(step, what + " mana", rises && (manaFactor > 1) ? (mana + hero.getMaximumMana()) - mostMana : mana * manaFactor,
					hero.getMana());
			if (!inForm && (form != form(hero))) {
				fault(step, what, "the same form", "another");
			}
		}

		private static int form(final CUnit hero) {
			return hero.getTypeId().toString().equals("Xh01") ? 0 : 1;
		}

		private static String expected(final CUnit hero, final int[] base) {
			final float[] form = FORMS[form(hero)];
			final int[] own = new int[3];
			final int[] more = new int[3];
			for (int i = 0; i < 3; i++) {
				own[i] = base[i] + (int) ((hero.getHeroData().getHeroLevel() - 1) * GAIN[i]);
				more[i] = hero.getAbilityLevel(War3ID.fromString("Aamk")) > 0 ? AURA[i] : 0;
				for (int slot = 0; slot < 6; slot++) {
					final CItem item = hero.getInventoryData().getItemInSlot(slot);
					if (item != null) {
						more[i] += ITEMS[item.getTypeId().toString().charAt(3) - '0'][i];
					}
				}
			}
			final int primary = (int) form[5];
			final int agility = own[1] + more[1];
			return text(own[0], more[0], own[1], more[1], own[2], more[2], form[0] + (25 * (own[0] + more[0])),
					form[1] + (15 * (own[2] + more[2])), (form[2] - 2) + (0.3f * agility), form[3] + agility,
					form[4] + own[primary] + 1, more[primary], 1.4f / (1 + (0.02f * agility)), form[6] + (0.05f * (own[0] + more[0])),
					form[7] + (0.05f * (own[2] + more[2])));
		}

		private static String found(final CUnit hero) {
			final CAbilityHero data = hero.getHeroData();
			final CUnitAttack attack = hero.getUnitSpecificAttacks().get(0);
			final Object stats = TestObjects.get(hero, "stats");
			return text(data.getStrength().getCurrentBase(), data.getStrength().getCurrent() - data.getStrength().getCurrentBase(),
					data.getAgility().getCurrentBase(), data.getAgility().getCurrent() - data.getAgility().getCurrentBase(),
					data.getIntelligence().getCurrentBase(),
					data.getIntelligence().getCurrent() - data.getIntelligence().getCurrentBase(), hero.getMaximumLife(),
					hero.getMaximumMana(), hero.getDefense(), hero.getSpeed(), attack.getMinDamageDisplay(),
					attack.getTotalTemporaryDamageBonus(), attack.getCooldownTime(),
					(Float) TestObjects.get(stats, "currentLifeRegenPerTick") * 20,
					(Float) TestObjects.get(stats, "currentManaRegenPerTick") * 20);
		}

		private static String text(final float... numbers) {
			final String[] names = { "strength", "+", "agility", "+", "intelligence", "+", "life", "mana", "armour", "speed",
					"damage", "+", "attacks every", "life again", "mana again" };
			final StringBuilder text = new StringBuilder();
			for (int i = 0; i < names.length; i++) {
				text.append(names[i]).append(' ').append(Math.round(numbers[i] * 100) / 100f).append(' ');
			}
			return text.toString();
		}

		private void near(final int step, final String what, final float expected, final float found) {
			if (Math.abs(expected - found) > 0.02f) {
				fault(step, what, String.valueOf(expected), String.valueOf(found));
			}
		}

		private void fault(final int step, final String what, final String expected, final String found) {
			if (!expected.equals(found) && (this.faults.size() < 4)) {
				this.faults.add("seed " + this.seed + " step " + step + " " + what + ": " + found + "\n  and not " + expected);
			}
		}
	}

	@Test
	void theNumbersAreThoseOfTheAttributes() throws IOException {
		final List<String> faults = new ArrayList<>();
		for (int seed = 0; seed < 20; seed++) {
			final Changing changing = new Changing(seed);
			final ContinuedGame game = new ContinuedGame(changing);
			game.playTo(STEPS);
			faults.addAll(changing.faults);
			game.close();
		}
		assertEquals("", String.join("\n", faults));
	}

	@Test
	void aSaveInBetweenChangesNothing() throws IOException {
		for (int seed = 50; seed < 54; seed++) {
			assertEquals("", ContinuedGame.differencesSavedAt(new Changing(seed), STEPS, 20, 90, 170, 260));
		}
	}
}
