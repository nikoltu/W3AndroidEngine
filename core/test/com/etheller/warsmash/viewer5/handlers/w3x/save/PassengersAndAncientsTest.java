package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityLoad;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** What a unit brings out of a transport, and ancients, rooted and walking, that are ordered together with others. */
class PassengersAndAncientsTest {
	private static final class Scene extends ContinuedGame.Story {
		@Override
		String units() {
			final String unit = "\n" + OldSaveWorld.FIGHTER + "\nacquire=0\ncargoSize=1\nregenHP=0\nregenMana=0\nmanaN=100\nmana0=50\n";
			return "[x001]" + unit + "[x0z1]" + unit + "abilList=Acar,Aloa,Adro\n[x0r1]" + unit
					+ "isbldg=1\ntype=ancient\npathTex=own4\ncollision=72\nabilList=Aro9\nTrains=x001\n"
					+ "weapsOn=2\natkType2=siege\nweapTp2=missile\ncool2=1\ndmgplus2=20\ndice2=1\nsides2=1\nrangeN2=700\ntargs2=ground\n";
		}

		@Override
		String abilities() {
			return "[Acar]\ncode=Acar\nlevels=1\nDataA1=8\nDur1=0.1\nRng1=150\ntargs1=ground,friend,player\n"
					+ "[Aloa]\ncode=Aloa\nlevels=1\nRng1=500\ntargs1=ground,friend,player\n[Adro]\ncode=Adro\nlevels=1\nRng1=500\n"
					+ "[Aro9]\ncode=Aroo\nlevels=1\nDataA1=2\nDataB1=1\nDataC1=1\nDataD1=1\nDur1=0.6\nHeroDur1=0.6\n";
		}
	}

	private static int cooldown(final ContinuedGame game, final CUnit unit, final War3ID key) {
		return unit.getCooldownRemainingTicks(game.game, key);
	}

	@ParameterizedTest
	@ValueSource(booleans = { false, true })
	void aPassengerComesOutAsItWentInButForItsCooldown(final boolean saved) throws IOException {
		final War3ID key = War3ID.fromString("AHtb");
		ContinuedGame game = new ContinuedGame(new Scene());
		game.playTo(2);
		final CUnit before = game.place("x001", 0, 1000, 1000);
		final CUnit ship = game.place("x0z1", 0, 1100, 1000);
		before.setLife(game.game, 333);
		before.setMana(44);
		before.beginCooldown(game.game, key, 10);
		game.playTo(4);
		final int left = cooldown(game, before, key);
		assertTrue(CAbilityLoad.loadUnit(game.game, ship, before, false));
		game.playTo(54);
		if (saved) {
			game = game.savedAndLoaded();
		}
		game.playTo(104);
		final CUnit unit = game.game.getUnit(before.getHandleId());
		final CUnit carrier = game.game.getUnit(ship.getHandleId());
		assertTrue(unit.isLoaded());
		carrier.getCargoData().dropUnitByIndex(game.game, carrier, 0);
		assertFalse(unit.isLoaded());
		assertEquals(333, unit.getLife());
		assertEquals(44, unit.getMana());
		assertEquals(left - 100, cooldown(game, unit, key));
		assertTrue(unit.order(game.game, OrderIds.stop, null));
		game.close();
	}

	@Test
	void ofAGroupOnlyTheRootedAncientStays() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Scene());
		game.playTo(2);
		final CUnit[] group = { game.place("x0r1", 0, 1000, 1000), game.place("x0r1", 0, 1500, 1000), game.place("x001", 0, 1300, 1300),
				game.place("x001", 0, 1100, 1300) };
		assertTrue(group[1].order(game.game, OrderIds.unroot, null));
		game.playTo(60);
		assertTrue(group[0].isBuilding());
		assertFalse(group[1].isBuilding());
		final int[] handles = new int[group.length];
		final int[] abilities = new int[group.length];
		final float[] from = new float[group.length];
		for (int i = 0; i < group.length; i++) {
			handles[i] = group[i].getHandleId();
			from[i] = group[i].getY();
			for (final CAbility ability : group[i].getAbilities()) {
				if (ability.getAlias().toString().equals("Amov")) {
					abilities[i] = ability.getHandleId();
				}
			}
		}
		game.game.getDefaultPlayerUnitOrderExecutor(0).issueGroupPointOrder(handles, abilities, OrderIds.move,
				new float[] { 1100, 1200, 1400, 1500 }, new float[] { 2500, 2500, 2500, 2500 }, false);
		game.playTo(400);
		assertEquals(from[0], group[0].getY());
		for (int i = 1; i < group.length; i++) {
			assertTrue(group[i].getY() > (from[i] + 700), "number " + i);
		}
		game.close();
	}

	/** Rooted it throws from afar, walking it strikes with its roots. */
	@Test
	void anAncientHasTheAttackOfItsForm() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Scene());
		game.playTo(2);
		final CUnit tree = game.place("x0r1", 0, 1000, 1000);
		game.playTo(4);
		assertEquals(700, tree.getCurrentAttacks().get(0).getRange());
		assertEquals(1, tree.getCurrentAttacks().size());
		tree.order(game.game, OrderIds.unroot, null);
		game.playTo(60);
		assertEquals(90, tree.getCurrentAttacks().get(0).getRange());
		assertEquals(1, tree.getCurrentAttacks().size());
		game.close();
	}
}
