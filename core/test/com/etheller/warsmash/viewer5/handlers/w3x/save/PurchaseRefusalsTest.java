package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellItems;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellUnits;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;

/** A hall that trains, a shipyard that sells units and a building that makes items refuse for the same reasons. */
class PurchaseRefusalsTest {
	private static final War3ID TRAINED = War3ID.fromString("x0h3");
	private static final War3ID SOLD = War3ID.fromString("x0h4");
	private static final War3ID MADE = War3ID.fromString("xs04");

	private static final class Buildings extends ContinuedGame.Story {
		@Override
		String units() {
			final String fighter = "\n" + OldSaveWorld.FIGHTER + "\nacquire=0\nHP=500\n";
			final String goods = fighter + "goldcost=100\nlumbercost=20\nfused=3\nRequires=x0rq\nstockMax=3\nstockRegen=5\n"
					+ "stockInitial=3\n";
			final String building = "\nisbldg=1\ndefType=fort\ncollision=72\nsight=900\nnsight=600\ntargType=structure"
					+ "\npathTex=own4\nHP=1500\n";
			return "[Xh01]" + fighter + "STR=22\nAGI=13\nINT=17\nPrimary=STR\nmanaN=100\nabilList=AInv\n[x0h3]" + goods
					+ "[x0h4]" + goods + "[x0b1]" + building + "Trains=x0h3\n[x0b2]" + building
					+ "abilList=Aneu,Asud\nSellunits=x0h4\n[x0b3]" + building + "abilList=Aneu\nMakeitems=xs04\n[x0rq]"
					+ building;
		}

		@Override
		String items() {
			return "[xs04]\nHP=75\nstockMax=3\nstockRegen=5\nstockInitial=3\ngoldcost=100\nlumbercost=20\nabilList=AIde\n"
					+ "Requires=x0rq\n";
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String misc() {
			return "FoodCeiling=100\n";
		}

		@Override
		String abilities() {
			return "[Aneu]\ncode=Aneu\nlevels=1\nDataA1=600\nDataB1=1\nDataC1=1\nDataD1=1\n"
					+ "[AInv]\ncode=AInv\nlevels=1\nDataA1=6\nDataB1=0\nDataC1=1\nDataD1=1\nDataE1=1\n"
					+ "[AIde]\ncode=AIde\nlevels=1\nDataA1=4\n";
		}
	}

	private static String answer(final ContinuedGame game, final CUnit building, final Class<? extends CAbility> kind,
			final War3ID what) {
		final List<String> answers = new ArrayList<>();
		final AbilityActivationReceiver receiver = (AbilityActivationReceiver) Proxy.newProxyInstance(
				PurchaseRefusalsTest.class.getClassLoader(), new Class<?>[] { AbilityActivationReceiver.class },
				(proxy, method, args) -> {
					answers.add(method.getName() + (args == null ? "" : Arrays.toString(args)));
					return method.getReturnType() == boolean.class ? Boolean.FALSE : null;
				});
		for (final CAbility ability : building.getAbilities()) {
			if (kind.isInstance(ability)) {
				ability.checkCanUse(game.game, building, 0, what.getValue(), false, receiver);
				return String.join(" ", answers);
			}
		}
		throw new IllegalStateException("no " + kind + " on " + building.getTypeId());
	}

	@Test
	void trainingSellingAndMakingRefuseAlike() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Buildings());
		try {
			game.place("Xh01", 0, 1100, 1300);
			final CUnit hall = game.place("x0b1", 0, 700, 1000);
			final CUnit shipyard = game.place("x0b2", 0, 1000, 1000);
			final CUnit workshop = game.place("x0b3", 0, 1300, 1000);
			final CUnit farm = game.place("x0b1", 0, 300, 300);
			game.playTo(100);
			final CPlayer player = game.game.getPlayer(0);
			final class Check {
				private void all(final String expected) {
					units(expected);
					assertEquals(expected, answer(game, workshop, CAbilitySellItems.class, MADE));
				}

				private void units(final String expected) {
					assertEquals(expected, answer(game, hall, CAbilityQueue.class, TRAINED));
					assertEquals(expected, answer(game, shipyard, CAbilitySellUnits.class, SOLD));
				}
			}
			final Check check = new Check();

			// What a player lacks is told in one order: the maximum, the requirement, gold, lumber, food.
			for (final War3ID id : new War3ID[] { TRAINED, SOLD, MADE }) {
				player.setTechtreeMaxAllowed(id, 0);
			}
			player.setGold(0);
			player.setLumber(0);
			check.all("techtreeMaximumReached");
			for (final War3ID id : new War3ID[] { TRAINED, SOLD, MADE }) {
				player.setTechtreeMaxAllowed(id, -1);
			}
			check.all("missingRequirement[x0rq, 1]");
			player.addTechtreeUnlocked(game.game, War3ID.fromString("x0rq"));
			player.setGold(0);
			player.setLumber(0);
			check.all("activationCheckFailed[Nogold]");
			player.setGold(100);
			player.setLumber(19);
			check.all("activationCheckFailed[Nolumber]");
			player.setLumber(20);
			check.units("activationCheckFailed[Nofood]");
			player.setUnitFoodMade(farm, 200);
			player.setUnitFoodUsed(farm, 98);
			check.units("activationCheckFailed[Maxsupply]");
			player.setUnitFoodUsed(farm, 97);
			check.all("useOk");
		}
		finally {
			game.close();
		}
	}
}
