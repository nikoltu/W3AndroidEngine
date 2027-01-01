package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;

/**
 * Three heroes use potions and wands, hand them around, put them down, die and come back. Items of one group wait for
 * each other; one without charges takes its wait along, one with charges leaves it with who used it.
 */
class CoolingItemsInManyHandsTest {
	private static final int HEROES = 3;
	private static final int EVERY = 4;
	private static final int END = 400;
	private static final int WAIT = 100;
	/** Type, group ("" for none), charges. Two items of each. */
	private static final String[] TYPES = { "xs01 Gaaa 6", "xs02 Gaaa 6", "xs03 Gbbb 0", "xs04 Gbbb 0", "xs05 Gaaa 0", "xs06  0" };

	private static final class Story extends ContinuedGame.Story {
		private final int seed;
		private final List<String> faults = new ArrayList<>();
		private final List<Map<String, Integer>> waits = new ArrayList<>();
		private final Map<Integer, Integer> carried = new HashMap<>();
		private final Map<Integer, Integer> charges = new HashMap<>();
		private final boolean checked;
		private int used;
		private int refused;

		Story(final int seed, final boolean checked) {
			this.seed = seed;
			this.checked = checked;
			for (int i = 0; i < HEROES; i++) {
				this.waits.add(new HashMap<>());
			}
		}

		@Override
		String units() {
			return "[Xh01]\n" + OldSaveWorld.FIGHTER + "\nacquire=0\nregenHP=0\nHP=5000\nSTR=1\nAGI=1\nINT=1\nPrimary=STR"
					+ "\nPropernames=First\nnameCount=1\nabilList=AInv\n";
		}

		@Override
		String items() {
			final StringBuilder text = new StringBuilder();
			for (final String type : TYPES) {
				final String[] parts = type.split(" ");
				text.append("[" + parts[0] + "]\nHP=75\ndroppable=1\nusable=1\nclass=Charged\nabilList=AIhe\nuses=" + parts[2]
						+ "\nperishable=" + (parts[2].equals("0") ? 0 : 1) + "\n"
						+ (parts[1].isEmpty() ? "" : "cooldownID=" + parts[1] + "\n"));
			}
			return text.toString();
		}

		@Override
		String abilities() {
			return "[AInv]\ncode=AInv\nlevels=1\nDataA1=6\nDataB1=0\nDataC1=1\nDataD1=1\nDataE1=1\n"
					+ "[AIhe]\ncode=AIhe\nlevels=1\nDataA1=7\nCool1=" + (WAIT / 20f) + "\n";
		}

		private static CUnit hero(final ContinuedGame game, final int index) {
			int found = 0;
			for (final CUnit unit : game.game.getUnitsIncludingNew()) {
				if (unit.isHero() && (found++ == index)) {
					return unit;
				}
			}
			throw new IllegalStateException();
		}

		private static String group(final CItem item) {
			for (final String type : TYPES) {
				if (type.startsWith(item.getTypeId().toString())) {
					return type.split(" ")[1];
				}
			}
			throw new IllegalStateException();
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				for (int i = 0; i < HEROES; i++) {
					game.place("Xh01", 0, 1000, 1000 + (100 * i));
				}
			}
			if (step == 3) {
				for (int i = 0; i < (TYPES.length * 2); i++) {
					final CItem item = game.game.createItem(War3ID.fromString(TYPES[i % TYPES.length].split(" ")[0]), 1000, 1000);
					give(game, i % HEROES, item);
					this.charges.put(item.getHandleId(), item.getCharges());
				}
			}
			if ((step > 4) && ((step % EVERY) == 0)) {
				happen(step, game, new Random((this.seed * 7919L) + step));
			}
		}

		private void give(final ContinuedGame game, final int to, final CItem item) {
			final CUnit hero = hero(game, to);
			if ((hero.getInventoryData().giveItem(game.game, hero, item, false) >= 0) && (item.getCharges() == 0)) {
				final Integer end = this.carried.remove(item.getHandleId());
				if (end != null) {
					this.waits.get(to).merge(group(item), end, Math::max);
				}
			}
		}

		private void takeAway(final ContinuedGame game, final int from, final CItem item) {
			final CUnit hero = hero(game, from);
			hero.getInventoryData().dropItem(game.game, hero, item, hero.getX(), hero.getY(), false);
			final Integer end = this.waits.get(from).get(group(item));
			if ((item.getCharges() == 0) && (end != null)) {
				this.carried.put(item.getHandleId(), end);
			}
		}

		private void happen(final int step, final ContinuedGame game, final Random random) {
			random.nextInt();
			final int who = random.nextInt(HEROES);
			final int other = random.nextInt(HEROES);
			final int slot = random.nextInt(6);
			final CUnit hero = hero(game, who);
			final CAbilityInventory bag = hero.getInventoryData();
			final CItem item = bag.getItemInSlot(slot);
			switch (random.nextInt(8)) {
			case 0:
				if (hero.isDead()) {
					hero.reviveHeroAtPoint(game.game, 1000, 1000 + (100 * who), false);
				}
				else if (random.nextBoolean()) {
					hero.kill(game.game);
				}
				break;
			case 1:
				if (item != null) {
					takeAway(game, who, item);
				}
				break;
			case 2:
				if (item != null) {
					takeAway(game, who, item);
					if (!hero(game, other).isDead()) {
						give(game, other, item);
					}
				}
				break;
			case 3:
				if (item != null) {
					bag.moveItemToSlot(item, random.nextInt(6));
				}
				break;
			case 4:
				for (final CItem lying : new ArrayList<>(game.game.getItems())) {
					if (!lying.isHidden() && !lying.isDead() && !hero.isDead()) {
						give(game, who, lying);
						break;
					}
				}
				break;
			default:
				if ((item != null) && !hero.isDead()) {
					use(step, game, who, slot, item);
				}
				break;
			}
			for (int i = 0; i < HEROES; i++) {
				if (!hero(game, i).isDead() && this.checked) {
					look(step, game, i);
				}
			}
		}

		private void use(final int step, final ContinuedGame game, final int who, final int slot, final CItem item) {
			final CUnit hero = hero(game, who);
			hero.setLife(game.game, 1000);
			final int before = item.getCharges();
			new CPlayerUnitOrderExecutor(game.game, 0).issueImmediateOrder(hero.getHandleId(),
					ContinuedGame.ability(hero, "AInv"), OrderIds.itemuse00 + slot, false);
			final boolean isUsed = hero.getLife() > 1003;
			if (!this.checked) {
				return;
			}
			final Integer end = this.waits.get(who).get(group(item));
			final boolean cooling = (end != null) && (end > step);
			if (isUsed == cooling) {
				this.faults.add(step + ": hero " + who + (isUsed ? " used " : " did not use ") + item.getTypeId() + " " + end);
			}
			if (isUsed) {
				this.used++;
				this.waits.get(who).put(group(item), step + WAIT);
			}
			else {
				this.refused++;
			}
			if ((before > 0) && (item.getCharges() != (before - (isUsed ? 1 : 0)))) {
				this.faults.add(step + ": " + item.getTypeId() + " has " + item.getCharges() + " of " + before);
			}
		}

		private void look(final int step, final ContinuedGame game, final int who) {
			final CUnit hero = hero(game, who);
			for (int slot = 0; slot < 6; slot++) {
				final CItem item = hero.getInventoryData().getItemInSlot(slot);
				if (item == null) {
					continue;
				}
				final War3ID key = CAbilityInventory.cooldownKey(item, hero.getInventoryData().getUsedAbility(game.game, OrderIds.itemuse00 + slot));
				final int left = hero.getCooldownRemainingTicks(game.game, key);
				final Integer end = this.waits.get(who).get(group(item));
				final int expected = end == null ? 0 : Math.max(0, end - step);
				if (Math.abs(left - expected) > 1) {
					this.faults.add(step + ": " + item.getTypeId() + " of hero " + who + " waits " + left + ", not " + expected);
				}
			}
		}
	}

	@Test
	void everyItemWaitsForItsGroupWhereverItGoes() throws IOException {
		final List<String> faults = new ArrayList<>();
		int used = 0;
		int refused = 0;
		for (int seed = 0; seed < 60; seed++) {
			final Story story = new Story(seed, true);
			final ContinuedGame game = new ContinuedGame(story);
			game.playTo(END);
			game.close();
			if (!story.faults.isEmpty()) {
				faults.add(seed + ": " + story.faults.get(0) + " and " + (story.faults.size() - 1) + " more");
			}
			used += story.used;
			refused += story.refused;
		}
		assertEquals("", String.join("\n", faults));
		assertEquals(true, (used > 300) && (refused > 150), used + " used, " + refused + " refused");
	}

	@Test
	void theSameAfterASaveAtAnyMoment() throws IOException {
		for (int seed = 100; seed < 110; seed++) {
			assertEquals("", ContinuedGame.differencesSavedAt(new Story(seed, false), END, 50, 131, 202, 333), "story " + seed);
		}
	}
}
