package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;

/**
 * Items, a power up among them, made, put down and moved by scripts on free and blocked ground, under buildings, in a
 * crowd and at the edge of the map, hidden, made invulnerable and hurt there, while two heroes go for them.
 */
class ItemsOnEveryGroundTest {
	private static final int EVERY = 6;
	private static final int END = 420;
	private static final float[][] PLACES = { { 1000, 1000 }, { 1600, 1600 }, { 1590, 1650 }, { 2048, 1024 }, { 2070, 1000 },
			{ 1010, 1005 }, { 40, 40 }, { 3, 2000 }, { 1300, 700 }, { 2600, 2600 } };

	private static final class Story extends ContinuedGameTest.Scripted {
		private final int seed;
		private final List<String> faults = new ArrayList<>();
		private final Set<CItem> invulnerable = new HashSet<>();

		Story(final int seed) {
			super("native SetTerrainPathable takes real x, real y, pathingtype t, boolean b returns nothing",
					"native ConvertPathingType takes integer i returns pathingtype",
					"native SetItemPosition takes item i, real x, real y returns nothing",
					"native SetItemVisible takes item i, boolean b returns nothing",
					"native SetItemInvulnerable takes item i, boolean b returns nothing",
					"native RemoveItem takes item i returns nothing",
					"native UnitAddItem takes unit u, item i returns boolean",
					"native SetWidgetLife takes widget w, real r returns nothing",
					"function main takes nothing returns nothing", "local integer i = 0", "loop", "exitwhen i >= 64",
					"call SetTerrainPathable(1500 + 32 * ModuloInteger8(i), 1500 + 32 * (i / 8), ConvertPathingType(1), false)",
					"set i = i + 1", "endloop", "endfunction");
			this.seed = seed;
		}

		@Override
		String script() {
			return super.script().replace("function main ", "function ModuloInteger8 takes integer i returns integer\n"
					+ "return i - ((i / 8) * 8)\nendfunction\nfunction main ");
		}

		@Override
		String units() {
			return "[Xh01]\n" + OldSaveWorld.FIGHTER + "\nacquire=0\nregenHP=0\nHP=5000\nSTR=1\nAGI=1\nINT=1\nPrimary=STR"
					+ "\nPropernames=First\nnameCount=1\nabilList=AInv\n[x0t1]\n" + OldSaveWorld.FIGHTER
					+ "\nacquire=0\nweapsOn=0\n[x0b1]\nisbldg=1\ndefType=fort\ncollision=72\ntargType=structure\npathTex=own4"
					+ "\nHP=1500\n";
		}

		@Override
		String items() {
			return "[xs01]\nHP=75\ndroppable=1\nclass=Permanent\nabilList=AIde\n[xs02]\nHP=75\ndroppable=1\nusable=1\nuses=1"
					+ "\npowerup=1\nperishable=1\nclass=PowerUp\nabilList=AIhe\n";
		}

		@Override
		String abilities() {
			return "[AInv]\ncode=AInv\nlevels=1\nDataA1=6\nDataB1=0\nDataC1=1\nDataD1=1\nDataE1=1\n"
					+ "[AIhe]\ncode=AIhe\nlevels=1\nDataA1=7\n[AIde]\ncode=AIde\nlevels=1\nDataA1=4\n";
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 2) {
				game.place("x0b1", 0, 2048, 1024);
				for (int i = 0; i < 9; i++) {
					game.place("x0t1", 0, 940 + (60 * (i % 3)), 940 + (60 * (i / 3)));
				}
				game.place("Xh01", 0, 1250, 1000);
				game.place("Xh01", 0, 1250, 1300);
			}
			if (step < 4) {
				return;
			}
			if ((step % EVERY) == 0) {
				happen(game, new Random((this.seed * 7919L) + step));
			}
			check(step, game);
		}

		private void happen(final ContinuedGame game, final Random random) {
			random.nextInt();
			final float[] place = PLACES[random.nextInt(PLACES.length)];
			final CUnit hero = game.unit("Xh01", 0, random.nextInt(2));
			final List<CItem> items = new ArrayList<>(game.game.getItems());
			final CItem item = items.isEmpty() ? null : items.get(random.nextInt(items.size()));
			final int choice = random.nextInt(12);
			if ((item == null) || (choice < 2)) {
				if (items.size() < 10) {
					game.game.createItem(War3ID.fromString(random.nextInt(4) == 0 ? "xs02" : "xs01"), place[0], place[1]);
				}
				return;
			}
			final CItem held = hero.getInventoryData().getItemInSlot(random.nextInt(6));
			switch (choice) {
			case 2:
				game.call("SetItemPosition", item, place[0], place[1]);
				break;
			case 3:
				game.call("SetItemVisible", item, random.nextBoolean());
				break;
			case 4:
				final boolean safe = random.nextBoolean();
				game.call("SetItemInvulnerable", item, safe);
				if (safe) {
					this.invulnerable.add(item);
				}
				else {
					this.invulnerable.remove(item);
				}
				break;
			case 5:
				final float before = item.getLife();
				final float done = item.damage(game.game, hero, new CGenericDamageFlags(true, false), CAttackType.NORMAL,
						CDamageType.NORMAL, null, 40);
				if ((done == 0) != this.invulnerable.contains(item) || (item.getLife() != (before - done))) {
					this.faults.add("40 damage to an item with " + before + " leaves " + item.getLife());
				}
				break;
			case 6:
				if (random.nextInt(3) == 0) {
					game.call("RemoveItem", item);
				}
				else {
					game.call("UnitAddItem", hero, item);
				}
				break;
			case 7:
				if (held != null) {
					game.command(0, to -> to.issueDropItemAtPointOrder(hero.getHandleId(), ContinuedGame.ability(hero, "AInv"),
							OrderIds.dropitem, held.getHandleId(), place[0], place[1], false));
				}
				break;
			case 8:
				if (held != null) {
					hero.getInventoryData().dropItem(game.game, hero, held, place[0], place[1], false);
				}
				break;
			case 9:
				game.order(hero, "CAbilityAttack", OrderIds.attack, item.getHandleId(), false);
				break;
			default:
				game.order(hero, "AInv", OrderIds.getitem, item.getHandleId(), false);
				break;
			}
		}

		private void check(final int step, final ContinuedGame game) {
			final Set<CItem> inBags = new HashSet<>();
			for (int i = 0; i < 2; i++) {
				final CAbilityInventory bag = game.unit("Xh01", 0, i).getInventoryData();
				for (int slot = 0; slot < 6; slot++) {
					if ((bag.getItemInSlot(slot) != null) && !inBags.add(bag.getItemInSlot(slot))) {
						this.faults.add(step + ": an item twice");
					}
				}
			}
			for (final CItem item : game.game.getItems()) {
				if (inBags.contains(item) != (item.getContainedInventory() != null)) {
					this.faults.add(step + ": held by nobody or by somebody who does not know");
				}
				if (item.isDead() || item.isRemoved()) {
					continue;
				}
				final boolean found[] = new boolean[1];
				final int[] others = new int[1];
				game.game.getWorldCollision().enumItemsInRect(new Rectangle(item.getX() - 2, item.getY() - 2, 4, 4), one -> {
					found[0] |= one == item;
					return false;
				});
				game.game.getWorldCollision().enumItemsInRect(new Rectangle(0, 0, 4096, 4096), one -> {
					others[0] += one == item ? 1 : 0;
					return false;
				});
				final boolean lies = !inBags.contains(item);
				if ((found[0] != lies) || (others[0] != (lies ? 1 : 0))) {
					this.faults.add(step + ": a search at " + item.getX() + "," + item.getY() + " finds " + found[0] + ", on the map "
							+ others[0] + ", it lies there: " + lies);
				}
				if (lies && !game.game.getPathingGrid().isPathable(item.getX(), item.getY(),
						PathingGrid.PathingType.WALKABLE)) {
					this.faults.add(step + ": lies on blocked ground at " + item.getX() + "," + item.getY());
				}
			}
		}
	}

	@Test
	void everyItemLiesWhereItCanBeTakenAndIsFoundThere() throws IOException {
		final List<String> faults = new ArrayList<>();
		for (int seed = 0; seed < 40; seed++) {
			final Story story = new Story(seed);
			final ContinuedGame game = new ContinuedGame(story);
			game.playTo(END);
			game.close();
			if (!story.faults.isEmpty()) {
				faults.add(seed + ": " + story.faults.get(0) + " and " + (story.faults.size() - 1) + " more");
			}
		}
		assertEquals("", String.join("\n", faults));
	}

	@Test
	void theSameAfterASaveAtAnyMoment() throws IOException {
		for (int seed = 100; seed < 110; seed++) {
			assertEquals("", ContinuedGame.differencesSavedAt(new Story(seed), END, 51, 130, 201, 332), "story " + seed);
		}
	}
}
