package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellItems;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;

/** The stock start delay of an item holds where a shop sells it, not where a building makes it. */
class RaceShopStockTest {
	private static final War3ID DELAYED = War3ID.fromString("xs05");

	private static final class Shops extends ContinuedGame.Story {
		@Override
		String units() {
			final String building = "\nisbldg=1\ndefType=fort\ncollision=72\nsight=900\nnsight=600\ntargType=structure"
					+ "\npathTex=own4\nHP=1500\n";
			return "[Xh01]\n" + OldSaveWorld.FIGHTER + "\nacquire=0\nHP=500\nSTR=22\nAGI=13\nINT=17\nPrimary=STR\n"
					+ "manaN=100\nabilList=AInv\n[x0b3]" + building + "abilList=Aneu\nMakeitems=xs05\n[x0b4]" + building
					+ "abilList=Aneu\nSellitems=xs05\n";
		}

		@Override
		String items() {
			return "[xs05]\nHP=75\nstockMax=3\nstockRegen=120\nstockStart=440\nstockInitial=1\ngoldcost=100\n"
					+ "abilList=AIde\n";
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String abilities() {
			return "[Aneu]\ncode=Aneu\nlevels=1\nDataA1=600\nDataB1=1\nDataC1=1\nDataD1=1\n"
					+ "[AInv]\ncode=AInv\nlevels=1\nDataA1=6\nDataB1=0\nDataC1=1\nDataD1=1\nDataE1=1\n"
					+ "[AIde]\ncode=AIde\nlevels=1\nDataA1=4\n";
		}
	}

	private static List<String> answers(final ContinuedGame game, final CUnit shop) {
		final List<String> answers = new ArrayList<>();
		final AbilityActivationReceiver receiver = (AbilityActivationReceiver) Proxy.newProxyInstance(
				RaceShopStockTest.class.getClassLoader(), new Class<?>[] { AbilityActivationReceiver.class },
				(proxy, method, args) -> {
					answers.add(method.getName());
					return method.getReturnType() == boolean.class ? Boolean.FALSE : null;
				});
		for (final CAbility ability : shop.getAbilities()) {
			if (ability instanceof CAbilitySellItems) {
				ability.checkCanUse(game.game, shop, 0, DELAYED.getValue(), false, receiver);
				return answers;
			}
		}
		throw new IllegalStateException("no shop on " + shop.getTypeId());
	}

	@Test
	void aMadeItemIsThereAtOnceAndASoldOneWaits() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Shops());
		try {
			game.place("Xh01", 0, 1100, 1300);
			final CUnit maker = game.place("x0b3", 0, 1300, 1000);
			final CUnit seller = game.place("x0b4", 0, 900, 1000);
			game.playTo(100);
			game.game.getPlayer(0).setGold(1000);

			assertEquals(List.of("useOk"), answers(game, maker));
			assertEquals(List.of("noChargesRemaining", "cooldownNotYetReady"), answers(game, seller));
		}
		finally {
			game.close();
		}
	}
}
