package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitBonuses;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** An item that gives everyone around its hero a list of abilities for a while, also in a game saved meanwhile. */
class RaiseBannerTest {
	private static final int CAST = 8;
	private static final int END = 200;
	private static final War3ID STRIKES = War3ID.fromString("ycrt");

	private static final class Banner extends ContinuedGame.Story {
		private final int secondCaster;
		private final int secondCast;

		private Banner(final int secondCaster, final int secondCast) {
			this.secondCaster = secondCaster;
			this.secondCast = secondCast;
		}

		@Override
		String units() {
			final String stands = OldSaveWorld.FIGHTER
					+ "\nacquire=0\nHP=2000\nregenHP=0\ndef=0\ndefType=none\ntype=\nweapsOn=0\n";
			return "[Vh01]\n" + stands + "manaN=500\nmana0=400\nregenMana=0\nabilList=AInv\nSTR=22\nAGI=13\nINT=17\n"
					+ "Primary=STR\nPropernames=First\nnameCount=1\n[yfrd]\n" + stands + "[yhut]\n" + stands + "isbldg=1\n";
		}

		@Override
		String items() {
			return "[xbnr]\nHP=75\nusable=1\nperishable=0\nuses=0\nclass=Permanent\nabilList=ybnr\n";
		}

		@Override
		String abilities() {
			return "[AInv]\ncode=AInv\nlevels=1\nDataA1=6\nDataB1=1\nDataC1=1\nDataD1=1\nDataE1=1\n"
					+ "[ybnr]\ncode=Aaga\nlevels=1\nCool1=3\nCost1=25\nArea1=500\nDur1=5\nHeroDur1=3\nAnimnames=spell,two\n"
					+ "targs1=air,ground,friend,self,vuln,invu\nBuffID1=ybuf\nDataB1=ycrt,yspc\n"
					+ "[ycrt]\ncode=AIxr\nlevels=1\nDataA1=50\n[yspc]\ncode=AIsc\nlevels=1\nDataA1=50\n";
		}

		@Override
		String script() {
			return "native UnitAddItem takes unit u, item i returns boolean\n"
					+ "function main takes nothing returns nothing\nendfunction\n";
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				for (int i = 0; i < 2; i++) {
					final CUnit hero = game.place("Vh01", 0, 1000 + (i * 200), 2000);
					final CItem item = game.game.createItem(War3ID.fromString("xbnr"), hero.getX(), hero.getY());
					game.call("UnitAddItem", hero, item);
				}
				game.place("yfrd", 0, 1000, 2300);
				game.place("yfrd", 0, 1000, 1800).setInvulnerable(game.game, true);
				game.place("yfrd", 0, 1000, 2900);
				game.place("yfrd", 1, 1100, 2100);
				game.place("yhut", 0, 700, 2000);
			}
			else if (step == CAST) {
				use(game, 0);
			}
			else if (step == this.secondCast) {
				use(game, this.secondCaster);
			}
		}

		private static void use(final ContinuedGame game, final int hero) {
			game.order(game.unit("Vh01", 0, hero), "CAbilityInventory", OrderIds.itemuse00, false);
		}
	}

	private static int after(final double seconds) {
		return CAST + (int) Math.round(seconds / WarsmashConstants.SIMULATION_STEP_TIME);
	}

	private static float strikes(final CUnit unit) {
		return CUnitBonuses.get(unit, CUnitBonus.ATTACK_CRITICAL_CHANCE);
	}

	private static float spells(final CUnit unit) {
		return CUnitBonuses.get(unit, CUnitBonus.SPELL_CRITICAL_CHANCE);
	}

	private static CUnit friend(final ContinuedGame game, final int which) {
		return game.unit("yfrd", 0, which);
	}

	private static void play(final Banner banner, final Consumer<ContinuedGame> looks) throws IOException {
		final ContinuedGame game = new ContinuedGame(banner);
		looks.accept(game);
		game.close();
	}

	@Test
	void theFriendsAroundHaveTheAbilitiesForTheTime() throws IOException {
		play(new Banner(0, -1), game -> {
			game.playTo(CAST - 1);
			final CUnit hero = game.unit("Vh01", 0, 0);
			final float mana = hero.getMana() - game.unit("Vh01", 0, 1).getMana();
			game.playTo(after(2));
			assertEquals(mana - 25, hero.getMana() - game.unit("Vh01", 0, 1).getMana(), 0.01);
			for (final CUnit unit : new CUnit[] { hero, game.unit("Vh01", 0, 1), friend(game, 0), friend(game, 1) }) {
				assertEquals(50, strikes(unit));
				assertEquals(50, spells(unit));
			}
			for (final CUnit unit : new CUnit[] { friend(game, 2), game.unit("yfrd", 1, 0), game.unit("yhut", 0, 0) }) {
				assertEquals(0, strikes(unit));
			}
			game.playTo(after(4.5));
			assertEquals(0, strikes(hero), "a hero has them for its own time");
			assertEquals(50, strikes(friend(game, 0)));
			game.playTo(after(6));
			assertEquals(0, strikes(friend(game, 0)));
			assertEquals(0, spells(friend(game, 0)));
			assertNull(friend(game, 0).getAbilityByRawcode(STRIKES));
		});
	}

	@Test
	void anotherBannerRenewsTheTimeAndDoesNotAddUp() throws IOException {
		for (int caster = 0; caster < 2; caster++) {
			play(new Banner(caster, after(4)), game -> {
				game.playTo(after(4.9));
				assertEquals(50, strikes(friend(game, 0)));
				game.playTo(after(8));
				assertEquals(50, strikes(friend(game, 0)));
				game.playTo(after(10));
				assertEquals(0, strikes(friend(game, 0)));
			});
		}
	}

	@Test
	void theDeadLoseThem() throws IOException {
		play(new Banner(0, -1), game -> {
			game.playTo(after(2));
			final CUnit friend = friend(game, 0);
			assertEquals(50, strikes(friend));
			friend.kill(game.game);
			game.playTo(after(2.5));
			assertTrue(friend.isDead());
			assertEquals(0, strikes(friend));
			game.unit("Vh01", 0, 0).kill(game.game);
			game.playTo(after(3));
			assertEquals(50, strikes(friend(game, 1)), "the others keep them without the caster");
		});
	}

	@Test
	void aSavedGameGoesOnTheSame() throws IOException {
		assertEquals("", ContinuedGame.differences(new Banner(1, after(4)), 4, 120, 9, END));
	}
}
