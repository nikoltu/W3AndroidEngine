package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.lang.reflect.Proxy;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CIllusions;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;

/**
 * An altar whose second hero asks for a keep and whose third asks for a castle: what its card shows and what an order to it
 * does, while heroes are trained, cancelled, lost, brought back and given away, in the game that ran on and in a loaded one.
 */
class HeroTiersTest {
	private static final String HERO = "\nSTR=22\nAGI=13\nINT=17\nPrimary=STR\nPropernames=First\nnameCount=1\nfused=0\ngoldcost=10\nbldtm=3\n"
			+ "Requires=x0b1\nRequirescount=2\nRequires1=x0h2\nRequires2=x0h3\n";

	/** What happens, and whether the next hero may be trained two steps later. */
	private static final String[][] MOMENTS = { { "an altar alone", "no x0b1" }, { "a barracks", "ok" }, { "a hero is trained", "no x0h2" },
			{ "it is cancelled", "ok" }, { "a hero is trained again", "no x0h2" }, { "it is there", "no x0h2" }, { "a hall", "no x0h2" },
			{ "it becomes a keep", "no x0h2" }, { "it is one", "ok" }, { "an illusion of the hero", "ok" }, { "the hero dies", "ok" },
			{ "the keep is gone", "no x0h2" }, { "the hero is brought back", "no x0h2" }, { "a keep of a script", "ok" },
			{ "a second hero is trained", "no x0h3" }, { "it is there", "no x0h3" }, { "a castle", "ok" }, { "the barracks is gone", "no x0b1" },
			{ "a new barracks", "ok" }, { "the castle is given away", "no x0h3" }, { "a hero is given away", "ok" },
			{ "the hero is removed", "ok" }, { "the last keep dies", "ok" } };

	private static final class Told extends ContinuedGame.Story {
		@Override
		String units() {
			final String building = OldSaveWorld.FIGHTER + "\nweapsOn=0\nisbldg=1\nbldtm=1\nfused=0\ngoldcost=10\n";
			return "[x0a1]\n" + building + "Trains=Xh01,Xh02,Xh03\n[x0b1]\n" + building + "[x0h1]\n" + building + "Upgrade=x0h2\n[x0h2]\n"
					+ building + "[x0h3]\n" + building + "[Xh01]\n" + OldSaveWorld.FIGHTER + HERO + "[Xh02]\n" + OldSaveWorld.FIGHTER + HERO
					+ "[Xh03]\n" + OldSaveWorld.FIGHTER + HERO;
		}

		@Override
		String abilities() {
			return "[BIil]\ncode=BIil\n";
		}

		@Override
		String script() {
			return "native CreateUnit takes player p, integer id, real x, real y, real f returns unit\nfunction main takes nothing returns nothing\nendfunction\n";
		}

		static CUnit unit(final ContinuedGame game, final String type) {
			for (final CUnit unit : game.game.getUnitsIncludingNew()) {
				if (unit.getTypeId().toString().equals(type) && (unit.getPlayerIndex() == 0) && !unit.isRemovedFromGame() && !unit.isIllusion()) {
					return unit;
				}
			}
			throw new IllegalStateException(type);
		}

		private static void make(final ContinuedGame game, final String type, final int step) {
			game.call("CreateUnit", game.game.getPlayer(0), War3ID.fromString(type).getValue(), 400f + (step * 8), 2200f, 0f);
		}

		private static void train(final ContinuedGame game, final String hero) {
			unit(game, "x0a1").order(game.game, War3ID.fromString(hero).getValue(), null);
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				make(game, "x0a1", 0);
				game.game.getPlayer(0).setGold(10000);
			}
			if (((step % 40) != 0) || ((step / 40) >= MOMENTS.length)) {
				return;
			}
			switch (step / 40) {
			case 1:
			case 18:
				make(game, "x0b1", step);
				break;
			case 2:
				train(game, "Xh01");
				break;
			case 3:
				unit(game, "x0a1").order(game.game, OrderIds.cancel, null);
				break;
			case 4:
				train(game, "Xh01");
				break;
			case 6:
				make(game, "x0h1", step);
				break;
			case 7:
				unit(game, "x0h1").order(game.game, War3ID.fromString("x0h2").getValue(), null);
				break;
			case 9:
				CIllusions.create(game.game, unit(game, "Xh01"), 0, 2500, 2500, 270, 0, 1, 10000, War3ID.fromString("BIil"));
				break;
			case 10:
				unit(game, "Xh01").kill(game.game);
				break;
			case 11:
				game.game.removeUnit(unit(game, "x0h2"));
				break;
			case 12:
				unit(game, "Xh01").reviveHeroAtPoint(game.game, 1500, 1500, false);
				break;
			case 13:
				make(game, "x0h2", step);
				break;
			case 14:
				train(game, "Xh02");
				break;
			case 16:
				make(game, "x0h3", step);
				break;
			case 17:
				unit(game, "x0b1").kill(game.game);
				break;
			case 19:
				unit(game, "x0h3").changeOwner(game.game, 1, true);
				break;
			case 20:
				unit(game, "Xh01").changeOwner(game.game, 1, true);
				break;
			case 21:
				game.game.removeUnit(unit(game, "Xh02"));
				break;
			case 22:
				unit(game, "x0h2").kill(game.game);
				break;
			default:
				break;
			}
		}
	}

	/** What the card of the altar tells of the third hero, and what an order to train it answers. */
	private static String found(final ContinuedGame game) {
		final CUnit altar = Told.unit(game, "x0a1");
		final int hero = War3ID.fromString("Xh03").getValue();
		final StringBuilder shown = new StringBuilder();
		final AbilityActivationReceiver receiver = (AbilityActivationReceiver) Proxy.newProxyInstance(HeroTiersTest.class.getClassLoader(),
				new Class<?>[] { AbilityActivationReceiver.class }, (proxy, method, args) -> {
					if (method.getName().equals("missingRequirement")) {
						// The card may name those that are met beside one that is not.
						if (!game.game.getPlayer(0).isRequirementMet((War3ID) args[0], (Integer) args[1])) {
							shown.append("no ").append(args[0]);
						}
					}
					else {
						shown.append(method.getName().equals("useOk") ? "ok" : method.getName());
					}
					return null;
				});
		for (final CAbility ability : altar.getAbilities()) {
			if (ability instanceof CAbilityQueue) {
				ability.checkCanUse(game.game, altar, 0, hero, false, receiver);
			}
		}
		final int gold = game.game.getPlayer(0).getGold();
		altar.order(game.game, hero, null);
		boolean taken = false;
		for (int i = 0; i < altar.getBuildQueue().length; i++) {
			if ((altar.getBuildQueue()[i] != null) && (altar.getBuildQueue()[i].getValue() == hero)) {
				taken = true;
				altar.cancelBuildQueueItem(game.game, i);
			}
		}
		assertEquals(gold, game.game.getPlayer(0).getGold());
		return shown + (taken ? ", taken" : ", refused");
	}

	@Test
	void theNextHeroAsksForWhatItsTierNeeds() throws IOException {
		final StringBuilder expected = new StringBuilder();
		final StringBuilder found = new StringBuilder();
		final ContinuedGame game = new ContinuedGame(new Told());
		for (int i = 0; i < MOMENTS.length; i++) {
			final String text = MOMENTS[i][1] + (MOMENTS[i][1].equals("ok") ? ", taken" : ", refused") + "\n";
			expected.append(MOMENTS[i][0]).append(": ").append(text).append("loaded: ").append(text);
			game.playTo(Math.max(1, i * 40) + 1);
			final ContinuedGame loaded = game.savedAndLoaded();
			game.playTo((i * 40) + 2);
			loaded.playTo((i * 40) + 2);
			found.append(MOMENTS[i][0]).append(": ").append(found(game)).append("\nloaded: ").append(found(loaded)).append('\n');
			loaded.close();
		}
		game.close();
		assertEquals(expected.toString(), found.toString());
	}
}
