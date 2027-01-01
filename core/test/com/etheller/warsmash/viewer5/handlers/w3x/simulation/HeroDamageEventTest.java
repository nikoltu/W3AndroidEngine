package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CWeaponType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackNormal;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackEffectListenerStacking;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListenerPriority;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/** The picture is told of the hits that units deal and take, with the damage that is left of them, and of the life they are healed. */
class HeroDamageEventTest extends BuildingTestWorld {
	private static final int OTHER = OWNER + 1;

	private final List<String> told = new ArrayList<>();
	private CUnit first;
	private CUnit second;

	private void start() throws IOException {
		newGame();
		TestObjects.set(this.game.getGameplayConstants(), "grantNormalXp", new int[] { 25 });
		this.first = unit(FOOTMAN, OWNER, SITE_X, SITE_Y);
		this.second = unit(KNIGHT, OTHER, SITE_X + 300, SITE_Y);
		run(1);
		final SimulationRenderController before = (SimulationRenderController) TestObjects.get(this.game,
				"simulationRenderController");
		TestObjects.set(this.game, "simulationRenderController",
				Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { SimulationRenderController.class },
						(proxy, method, args) -> {
							if (method.getName().equals("unitHurt")) {
								this.told.add((args[0] == this.first ? "first" : "second") + " " + args[1] + " " + args[2]
										+ " " + args[3] + ((Boolean) args[4] ? " critical" : ""));
							}
							else if (method.getName().equals("unitHealed")) {
								this.told.add((args[0] == this.first ? "first" : "second") + " " + args[1] + " healed "
										+ args[2]);
							}
							return before == null ? null : method.invoke(before, args);
						}));
	}

	private static void makeHero(final CUnit unit) {
		final CAbilityHero hero = TestObjects.allocate(CAbilityHero.class);
		unit.getAbilities().add(hero);
		unit.onAbilityListChanged(hero);
	}

	private void hit(final CUnit target, final CUnit source, final float damage) {
		target.damage(this.game, source, new CGenericDamageFlags(true, false), CAttackType.UNKNOWN, CDamageType.UNKNOWN,
				null, damage);
	}

	@Test
	void hitsAreToldWithBothPlayers() throws IOException {
		start();
		makeHero(this.first);
		final float before = this.second.getLife();
		hit(this.second, this.first, 10);
		assertEquals(List.of("second " + OTHER + " " + OWNER + " " + (before - this.second.getLife())), this.told);
		this.told.clear();
		hit(this.first, this.second, 7);
		hit(this.first, null, 3);
		assertEquals(List.of("first " + OWNER + " " + OTHER + " 7.0", "first " + OWNER + " -1 3.0"), this.told);
	}

	@Test
	void nothingIsToldOfAHitThatDoesNoHarm() throws IOException {
		start();
		makeHero(this.first);
		hit(this.first, this.second, 0);
		hit(this.first, this.second, -20);
		this.first.setInvulnerable(this.game, true);
		hit(this.first, this.second, 20);
		assertEquals(List.of(), this.told);
	}

	@Test
	void theLifeReallyGotBackIsTold() throws IOException {
		start();
		this.first.heal(this.game, 30);
		assertEquals(List.of(), this.told, "it has all its life");
		this.first.setLife(this.game, this.first.getMaximumLife() - 20);
		this.first.heal(this.game, 15);
		this.first.heal(this.game, 50);
		assertEquals(List.of("first " + OWNER + " healed 15.0", "first " + OWNER + " healed 5.0"), this.told);
	}

	@Test
	void onlyTheCriticalHitItselfIsToldAsOne() throws IOException {
		start();
		this.second.setMaximumLife(5000);
		this.second.setLife(this.game, 5000);
		final boolean[] critical = { true };
		this.first.addPreDamageListener(CUnitAttackPreDamageListenerPriority.values()[0],
				(game, attacker, target, place, attack, settings, result) -> {
					result.setDamageMultiplier(critical[0] ? 2 : 1);
					return new CUnitAttackEffectListenerStacking();
				});
		final CUnitAttack attack = new CUnitAttackNormal(0.3f, 0.3f, CAttackType.NORMAL, 1.5f, 5, 1, 1, 0, 100, 0, true,
				EnumSet.of(CTargetType.GROUND), "", CWeaponType.NORMAL, EnumSet.noneOf(SecondaryTag.class));
		attack.launch(this.game, this.first, this.second, 50, CUnitAttackListener.DO_NOTHING);
		assertEquals(1, this.told.size());
		assertTrue(this.told.get(0).endsWith(" critical"), this.told.toString());
		critical[0] = false;
		attack.launch(this.game, this.first, this.second, 50, CUnitAttackListener.DO_NOTHING);
		hit(this.second, this.first, 10);
		assertEquals(3, this.told.size());
		assertFalse(this.told.get(1).contains("critical"));
		assertFalse(this.told.get(2).contains("critical"));
		critical[0] = true;
		this.second.setInvulnerable(this.game, true);
		attack.launch(this.game, this.first, this.second, 50, CUnitAttackListener.DO_NOTHING);
		hit(this.first, this.second, 10);
		assertEquals(4, this.told.size());
		assertFalse(this.told.get(3).contains("critical"), "the mark of a hit that did nothing is gone");
	}
}
