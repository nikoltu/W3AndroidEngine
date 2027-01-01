package com.etheller.warsmash.parsers.jass.ai;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilityNeutralBuilding;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellItems;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellUnits;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;

/**
 * What a computer player's heroes buy in the shops they come to, and the units it hires at neutral camps.
 */
final class AIShops {
	private static final War3ID SCROLL_OF_REGENERATION = War3ID.fromString("sreg");
	private static final War3ID HEALING_SALVE = War3ID.fromString("hslv");
	private static final War3ID TOWN_PORTAL = War3ID.fromString("stwp");
	private static final War3ID ROD_OF_NECROMANCY = War3ID.fromString("rnec");
	private static final War3ID HEALING_POTION = War3ID.fromString("phea");
	private static final War3ID MANA_POTION = War3ID.fromString("pman");
	/** Fire, lightning, venom and corruption: a hero has only one of them. */
	private static final Set<War3ID> ORBS = new LinkedHashSet<>(Arrays.asList(War3ID.fromString("ofir"),
			War3ID.fromString("oli2"), War3ID.fromString("oven"), War3ID.fromString("ocor")));
	/** In the order they are bought in. The clarity potion is not bought (measured, also without any mana). */
	private static final War3ID[] WANTED = { SCROLL_OF_REGENERATION, HEALING_SALVE, TOWN_PORTAL,
			War3ID.fromString("ofir"), War3ID.fromString("oli2"), War3ID.fromString("oven"), War3ID.fromString("ocor"),
			ROD_OF_NECROMANCY, HEALING_POTION, MANA_POTION };
	private static final int MISSING_MANA = 100;
	private static final int BEGINNER_LEVEL = 2;
	private static final float HURT_RANGE = 600;

	private AIShops() {
	}

	/**
	 * A hero with a free place buys the first thing of the list that it needs and the shop can sell now, one for each
	 * time it comes. What it holds already it does not buy again.
	 */
	static void heroAtShop(final AIController ai, final CUnit shop) {
		if (!ai.heroesBuyItems) {
			return;
		}
		final CAbilityNeutralBuilding reach = shop.getNeutralBuildingData();
		final CUnit hero = reach == null ? null : reach.getPatron(ai.playerIndex);
		if ((hero == null) || !hasFreePlace(hero)) {
			return;
		}
		for (final CAbility ability : shop.getAbilities()) {
			if (ability instanceof CAbilitySellItems) {
				final CAbilitySellItems seller = (CAbilitySellItems) ability;
				for (final War3ID item : WANTED) {
					if (seller.getItemsSold().contains(item) && !holds(hero, item) && needs(ai, hero, item)
							&& canSell(ai, shop, seller, item)) {
						shop.order(ai.simulation,
								new COrderNoTarget(ai.playerIndex, seller.getHandleId(), item.getValue(), false), false);
						return;
					}
				}
			}
		}
	}

	private static boolean needs(final AIController ai, final CUnit hero, final War3ID item) {
		if (ORBS.contains(item)) {
			for (final War3ID orb : ORBS) {
				if (holds(hero, orb)) {
					return false;
				}
			}
			return true;
		}
		if (item.equals(ROD_OF_NECROMANCY)) {
			return hero.getHeroData().getHeroLevel() <= BEGINNER_LEVEL;
		}
		if (item.equals(MANA_POTION)) {
			return (hero.getMaximumMana() - hero.getMana()) >= MISSING_MANA;
		}
		if (item.equals(HEALING_SALVE)) {
			return hurtAround(ai, hero, 300) >= 1;
		}
		if (item.equals(SCROLL_OF_REGENERATION)) {
			return hurtAround(ai, hero, 150) >= 3;
		}
		return true;
	}

	/** Heroes and workers of ours that miss much life; the soldiers around do not count (measured). */
	private static int hurtAround(final AIController ai, final CUnit hero, final float missingLife) {
		final int[] hurt = { 0 };
		ai.simulation.getWorldCollision().enumUnitsInRange(hero.getX(), hero.getY(), HURT_RANGE, (unit) -> {
			if (ai.isOurs(unit) && !unit.isDead() && !unit.isHidden() && !unit.isIllusion()
					&& ((unit.getHeroData() != null) || AIUnits.isWorkerType(unit))) {
				final float missing = unit.getMaximumLife() - unit.getLife();
				if ((missing >= missingLife) || ((missing >= 50) && (unit.getLife() <= 200))) {
					hurt[0]++;
				}
			}
			return false;
		});
		return hurt[0];
	}

	/**
	 * Units nobody of ours trains come from the neutral camps near our towns, as many as are in stock there. Somebody of
	 * ours has to stand at the camp, as for any buyer; nobody is sent.
	 */
	static boolean hire(final AIController ai, final int qty, final War3ID type, final int town) {
		int hired = 0;
		for (final CUnit camp : ai.simulation.getUnits()) {
			if (camp.isDead() || camp.isHidden() || (camp.getNeutralBuildingData() == null)) {
				continue;
			}
			final CAbilitySellUnits seller = camp.getFirstAbilityOfType(CAbilitySellUnits.class);
			if ((seller == null) || !seller.getUnitsSold().contains(type)) {
				continue;
			}
			final int campTown = AITowns.townOf(ai, camp.getX(), camp.getY());
			if ((campTown == -1) || ((town != -1) && (campTown != town))) {
				continue;
			}
			for (; (hired < qty) && canSell(ai, camp, seller, type); hired++) {
				camp.order(ai.simulation,
						new COrderNoTarget(ai.playerIndex, seller.getHandleId(), type.getValue(), false), false);
			}
		}
		if (hired > 0) {
			ai.countCache.clear();
		}
		return hired > 0;
	}

	private static boolean canSell(final AIController ai, final CUnit shop, final CAbility seller, final War3ID type) {
		final BooleanAbilityActivationReceiver receiver = new BooleanAbilityActivationReceiver();
		seller.checkCanUse(ai.simulation, shop, ai.playerIndex, type.getValue(), false, receiver);
		return receiver.isOk();
	}

	private static boolean hasFreePlace(final CUnit hero) {
		final CAbilityInventory inventory = hero.getInventoryData();
		if (inventory == null) {
			return false;
		}
		for (int i = 0; i < inventory.getItemCapacity(); i++) {
			if (inventory.getItemInSlot(i) == null) {
				return true;
			}
		}
		return false;
	}

	private static boolean holds(final CUnit hero, final War3ID type) {
		final CAbilityInventory inventory = hero.getInventoryData();
		for (int i = 0; i < inventory.getItemCapacity(); i++) {
			final CItem item = inventory.getItemInSlot(i);
			if ((item != null) && item.getTypeId().equals(type)) {
				return true;
			}
		}
		return false;
	}
}
