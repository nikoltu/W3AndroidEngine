package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIdUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;

/** An item cannot be used for an ability that casts by itself; a unit that has the ability casts it as ever. */
class AutocastItemsTest {
	private static final class Items extends ContinuedGame.Story {
		@Override
		String units() {
			final String hero = String.join("\n", "", OldSaveWorld.FIGHTER, "acquire=0", "STR=22", "AGI=13", "INT=17",
					"Primary=STR", "manaN=100", "mana0=100", "Propernames=First", "nameCount=1", "abilList=AInv");
			return "[Xh01]" + hero + "\n[Xh02]" + hero + ",Aslo\n[Xh03]" + hero + ",Ahea\n[Xh04]" + hero + ",Ablo\n[Xh05]" + hero
					+ ",Ainf\n[x001]\n" + OldSaveWorld.FIGHTER + "\nacquire=0\n";
		}

		@Override
		String items() {
			final StringBuilder items = new StringBuilder();
			for (final String ability : new String[] { "Aslo", "Ahea", "Ablo", "Ainf", "Acri", "Aens", "AIwb" }) {
				items.append("[i").append(ability.substring(1)).append("]\nHP=75\ndroppable=1\nLevel=1\nusable=1\nuses=3\nperishable=1\n"
						+ "class=Charged\nabilList=").append(ability).append('\n');
			}
			return items.toString();
		}

		@Override
		String abilities() {
			final String spell = "\nlevels=1\nRng1=600\nDur1=20\nHeroDur1=20\nCost1=0\nCool1=1\n";
			final String enemies = spell + "targs1=ground,air,enemies,neutral\n";
			final String friends = spell + "targs1=ground,air,friend,self\n";
			return "[AInv]\ncode=AInv\nlevels=1\nDataA1=6\nDataB1=1\nDataC1=1\nDataD1=1\nDataE1=1\n" //
					+ "[Aslo]\ncode=Aslo" + enemies + "DataA1=0.6\nDataB1=0.25\nBuffID1=Bslo\ncheckDep=1\nRequires=Rx01\n" //
					+ "[Ahea]\ncode=Ahea" + friends + "DataA1=25\nBuffID1=Bhea\n" //
					+ "[Ablo]\ncode=Ablo" + friends + "DataA1=0.4\nDataB1=0.25\nBuffID1=Bblo\n" //
					+ "[Ainf]\ncode=Ainf" + friends + "DataA1=0.1\nDataB1=5\nBuffID1=Binf\n" //
					+ "[Acri]\ncode=Acri" + enemies + "DataA1=0.5\nDataB1=0.5\nDataC1=0.5\nBuffID1=Bcri\ncheckDep=1\nRequires=Rx01\n" //
					+ "[Aens]\ncode=Aens" + enemies + "BuffID1=Beng\nMissilespeed=900\ncheckDep=1\nRequires=Rx01\n" //
					+ "[AIwb]\ncode=AIwb" + spell + "targs1=air,enemies\nBuffID1=Bweb\nMissilespeed=900\n";
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String upgrades() {
			return "[Rx01]\nmaxlevel=1\n";
		}

		@Override
		String script() {
			return "native UnitAddItem takes unit u, item i returns boolean\n"
					+ "native UnitUseItemTarget takes unit u, item i, widget t returns boolean\n"
					+ "native SetPlayerTechResearched takes player p, integer id, integer level returns nothing\n"
					+ "function main takes nothing returns nothing\nendfunction\n";
		}
	}

	private static ContinuedGame start(final boolean researched) throws IOException {
		final ContinuedGame game = new ContinuedGame(new Items());
		game.playTo(2);
		if (researched) {
			game.call("SetPlayerTechResearched", game.game.getPlayer(0), War3ID.fromString("Rx01").getValue(), 1);
		}
		return game;
	}

	@ParameterizedTest
	@CsvSource({ "islo, 1, false", "islo, 1, true", "ihea, 0, false", "iblo, 0, false", "iinf, 0, true" })
	void anItemOfAnAutocastAbilityIsNotUsed(final String type, final int targetPlayer, final boolean researched)
			throws IOException {
		final ContinuedGame game = start(researched);
		final CUnit hero = game.place("Xh01", 0, 600, 600);
		final CUnit target = game.place("x001", targetPlayer, 900, 600);
		target.setLife(game.game, 50);
		final CItem item = game.game.createItem(War3ID.fromString(type), 600, 600);
		assertTrue(ItemsInTheirEventsTest.flag(game.call("UnitAddItem", hero, item)));
		final int abilities = target.getAbilities().size();
		assertFalse(ItemsInTheirEventsTest.flag(game.call("UnitUseItemTarget", hero, item, target)));
		for (int i = 0; i < 20; i++) {
			game.playTo(game.game.getGameTurnTick() + 1);
			assertEquals(abilities, target.getAbilities().size());
			assertTrue(target.getLife() < 60, "life " + target.getLife());
		}
		assertEquals(3, item.getCharges());
		game.close();
	}

	@ParameterizedTest
	@CsvSource({ "icri", "iens" })
	void anItemOfAnotherSpellNeedsNoResearch(final String type) throws IOException {
		final ContinuedGame game = start(false);
		final CUnit hero = game.place("Xh01", 0, 600, 600);
		final CUnit target = game.place("x001", 1, 900, 600);
		final CItem item = game.game.createItem(War3ID.fromString(type), 600, 600);
		game.call("UnitAddItem", hero, item);
		final int abilities = target.getAbilities().size();
		assertTrue(ItemsInTheirEventsTest.flag(game.call("UnitUseItemTarget", hero, item, target)));
		game.playTo(game.game.getGameTurnTick() + 40);
		assertTrue(target.getAbilities().size() > abilities, "the spell is on it");
		assertEquals(2, item.getCharges());
		game.close();
	}

	@Test
	void theSpiderSilkBroachIsUsed() throws IOException {
		final ContinuedGame game = start(false);
		final CUnit hero = game.place("Xh01", 0, 600, 600);
		final CItem item = game.game.createItem(War3ID.fromString("iIwb"), 600, 600);
		game.call("UnitAddItem", hero, item);
		assertTrue(canUse(game, hero));
		game.close();
	}

	private static boolean canUse(final ContinuedGame game, final CUnit hero) {
		final BooleanAbilityActivationReceiver receiver = BooleanAbilityActivationReceiver.INSTANCE.reset();
		hero.getInventoryData().checkCanUse(game.game, hero, 0, OrderIds.itemuse00, false, receiver);
		return receiver.isOk();
	}

	@ParameterizedTest
	@CsvSource({ "Xh02, 1, slow", "Xh03, 0, heal", "Xh04, 0, bloodlust", "Xh05, 0, innerfire" })
	void aUnitCastsTheSameAbility(final String type, final int targetPlayer, final String order) throws IOException {
		final ContinuedGame game = start(true);
		final CUnit caster = game.place(type, 0, 600, 600);
		final CUnit target = game.place("x001", targetPlayer, 900, 600);
		target.setLife(game.game, 50);
		final int abilities = target.getAbilities().size();
		assertTrue(caster.order(game.game, OrderIdUtils.getOrderId(order), target));
		game.playTo(game.game.getGameTurnTick() + 20);
		assertTrue((target.getAbilities().size() > abilities) || (target.getLife() > 60), "it is cast");
		game.close();
	}
}
