package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.fdf.frames.TextureFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.ItemUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellItems;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/**
 * A player buys, hires, uses, carries, puts down, hands on, swaps and pawns by hand while the heroes and the shops die,
 * hide, change sides and form and the money comes and goes. What is paid is what was sold, and an item is in one place.
 */
class PlayedShopsByChanceTest {
	private static final int SEEDS = 300;
	private static final int ACTS = 150;
	private static final int PASSIVE = 15;
	private static final Map<String, Integer> GOLD = Map.of("xs11", 100, "xs12", 10, "xs14", 1, "xs15", 1000, "xi02", 100);

	@TempDir
	Path saves;

	private final Set<String> reached = new TreeSet<>();

	private final class Play {
		private final PlayedCard card;
		private final Random random;
		private final CSimulation game;
		private final List<RenderUnit> units = new ArrayList<>();
		private final List<String> done = new ArrayList<>();

		private Play(final PlayedCard card, final int seed) {
			this.card = card;
			this.random = new Random(seed);
			this.game = card.world.game();
			names();
			card.stage.viewer.things.clear();
			TestObjects.set(card.stage.viewer.worldScene.camera, "rect",
					new Rectangle(0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight()));
			TestObjects.set(card.stage.viewer.worldScene, "covered", new Rectangle());
			for (int player = 0; player < 2; player++) {
				this.game.getPlayer(player).setGold(5000);
				this.game.getPlayer(player).setLumber(700);
				this.game.getPlayer(player).setFoodCap(90);
			}
			TestObjects.set(this.game.getGameplayConstants(), "pawnItemRange", 300f);
			TestObjects.set(this.game.getGameplayConstants(), "pawnItemRate", 0.5f);
			ally(true, true);
			add("Xh01", 0, 1000, 700);
			add("Xh02", 0, 1100, 700);
			add("xs02", 0, 1200, 700);
			add("Xh01", 1, 1300, 700);
			add("Xh01", 0, 1050, 800).getSimulationUnit().makeIllusion(this.game, 1, 1, War3ID.fromString("BIil"));
			add("xm01", PASSIVE, 1000, 1000);
			add("xm02", PASSIVE, 1300, 1000);
			add("xm03", 0, 700, 1000);
			add("xm01", 1, 1300, 400);
			for (int i = 0; i < 4; i++) {
				card.world.item(new String[] { "xi02", "xi03", "xs12", "xs12" }[i], 900 + (i * 80), 650);
			}
			final QueueIcon[] queue = new QueueIcon[7];
			for (int i = 0; i < queue.length; i++) {
				queue[i] = new QueueIcon("Queue" + i, null, null, i);
				queue[i].set(TestObjects.allocate(TextureFrame.class));
			}
			TestObjects.set(card.ui, "queueIconFrames", queue);
			TestObjects.set(card.ui.minimapPanel, "pingScene", card.stage.viewer.worldScene);
			try {
				final Constructor<?> made = Class
						.forName("com.etheller.warsmash.viewer5.handlers.w3x.camera.QuickPositions").getDeclaredConstructor();
				made.setAccessible(true);
				TestObjects.set(card.ui.getCameraManager(), "quickPositions", made.newInstance());
			}
			catch (final ReflectiveOperationException exc) {
				throw new IllegalStateException(exc);
			}
		}

		/** The items are told apart by their names. */
		private void names() {
			final Object pictures = this.card.stage.viewer.getAbilityDataUI();
			final ItemUI any = this.card.stage.viewer.getAbilityDataUI().getItemUI(War3ID.fromString("xi02"));
			TestObjects.set(pictures, "rawcodeToItemUI", new HashMap<War3ID, ItemUI>() {
				@Override
				public ItemUI get(final Object type) {
					return new ItemUI(any.getIconUI(), type.toString(), "", "");
				}
			});
		}

		private void ally(final boolean allied, final boolean shared) {
			for (int player = 0; player < 2; player++) {
				this.game.getPlayer(player).setAlliance(1 - player, CAllianceType.PASSIVE, allied);
				this.game.getPlayer(player).setAlliance(1 - player, CAllianceType.SHARED_CONTROL, shared);
			}
		}

		private RenderUnit add(final String type, final int player, final float x, final float y) {
			final RenderUnit unit = this.card.seen(type, player, x, y);
			this.units.add(unit);
			return unit;
		}

		private boolean isThere(final RenderUnit unit) {
			final CUnit there = unit.getSimulationUnit();
			return !there.isDead() && !there.isRemovedFromGame() && !there.isHidden();
		}

		private RenderUnit any() {
			for (final CUnit unit : this.game.getUnitsIncludingNew()) {
				if (this.units.stream().noneMatch(shown -> shown.getSimulationUnit() == unit)) {
					this.units.add(this.card.shown(unit));
				}
			}
			final List<RenderUnit> there = new ArrayList<>(this.units);
			there.removeIf(unit -> !isThere(unit));
			return there.isEmpty() ? null : there.get(this.random.nextInt(there.size()));
		}

		private float near(final int from, final int to) {
			return from + (this.random.nextInt(8) * ((to - from) / 8f));
		}

		private String act() {
			final MeleeUI ui = this.card.ui;
			this.card.shift = this.random.nextInt(6) == 0;
			final RenderUnit unit = any();
			if (unit == null) {
				return "nothing";
			}
			final int chance = this.random.nextInt(100);
			if (chance < 18) {
				final List<RenderUnit> chosen = new ArrayList<>();
				chosen.add(unit);
				final RenderUnit second = any();
				if ((this.random.nextInt(4) == 0) && (second != unit)) {
					chosen.add(second);
				}
				ui.input.selectUnits(chosen);
				return "select " + unit.getSimulationUnit().getTypeId();
			}
			if (chance < 42) {
				final List<CommandCardIcon> buttons = new ArrayList<>();
				for (final CommandCardIcon[] row : ui.commandCard) {
					for (final CommandCardIcon icon : row) {
						if (icon.isVisible() && icon.answers()) {
							buttons.add(icon);
						}
					}
				}
				if (buttons.isEmpty()) {
					return "no button";
				}
				final CommandCardIcon button = buttons.get(this.random.nextInt(buttons.size()));
				final int command = (int) TestObjects.get(button, "command");
				this.card.press(button);
				return "press " + (command > 0x20000000 ? new War3ID(command).toString() : command);
			}
			if (chance < 60) {
				final int row = this.random.nextInt(3);
				final int column = this.random.nextInt(2);
				final CommandCardIcon icon = ui.inventoryIcons[row][column];
				if (!icon.isVisible()) {
					return "no item";
				}
				final boolean right = this.random.nextBoolean();
				if (right) {
					icon.onClick(Input.Buttons.RIGHT);
				}
				else {
					ui.input.press(icon);
					if (this.random.nextInt(8) == 0) {
						this.done.add("held " + befall(ui.selectedUnit == null ? unit : ui.selectedUnit));
						step();
					}
					ui.input.release(icon, icon, Input.Buttons.LEFT);
				}
				return (right ? "carry " : "slot ") + ((row * 2) + column);
			}
			if (chance < 78) {
				if (ui.activeCommand == null) {
					return "no aim";
				}
				final String what = ui.draggingItem != null ? "put " : "aim ";
				PlayedShopsByChanceTest.this.reached.add(what);
				if (this.random.nextInt(3) == 0) {
					ui.input.useActiveCommandOnGround(this.card.shift, near(700, 1500), near(400, 1000));
					return what + "ground";
				}
				ui.commands.useActiveCommandOnUnit(this.card.shift, unit);
				return what + unit.getSimulationUnit().getTypeId();
			}
			if (chance < 82) {
				final int key = new int[] { Input.Keys.ESCAPE, Input.Keys.NUMPAD_7, Input.Keys.NUMPAD_8, Input.Keys.TAB }[this.random
						.nextInt(4)];
				ui.keyDown(key);
				ui.keyUp(key);
				return "key " + Input.Keys.toString(key);
			}
			return befall((this.random.nextInt(3) == 0) || (ui.selectedUnit == null) ? unit : ui.selectedUnit);
		}

		private String befall(final RenderUnit shown) {
			final CUnit unit = shown.getSimulationUnit();
			final String who = " " + unit.getTypeId();
			switch (this.random.nextInt(16)) {
			case 0:
				unit.kill(this.game);
				return "kill" + who;
			case 1:
				this.game.removeUnit(unit);
				if (unit.getInventoryData() != null) {
					unit.getInventoryData().removeItemsWithUnit(this.game, unit);
				}
				this.card.ui.removedUnit(unit);
				return "remove" + who;
			case 2:
				unit.changeOwner(this.game, this.random.nextInt(2), true);
				return "give" + who + " " + unit.getPlayerIndex();
			case 3:
				unit.setPaused(!unit.isPaused(), this.game);
				return "pause" + who;
			case 4:
				unit.setHidden(!unit.isHidden());
				return "hide" + who;
			case 5:
				ally(this.random.nextInt(3) != 0, this.random.nextBoolean());
				return "ally";
			case 6:
				if (unit.isBuilding()) {
					return "nothing";
				}
				unit.setTypeId(this.game, War3ID.fromString(this.random.nextBoolean() ? "Xh02" : "xs02"), true);
				return "change" + who;
			case 7:
				this.game.getPlayer(0).setGold(this.random.nextInt(4) * 105);
				this.game.getPlayer(0).setLumber(this.random.nextInt(2) * 70);
				return "money";
			case 8:
				this.game.getPlayer(0).setFoodCap(this.random.nextInt(2) * 90);
				return "food";
			case 9:
				if (unit.isBuilding() || unit.isHidden()) {
					return "nothing";
				}
				unit.setPointAndCheckUnstuck(near(200, 1500), near(400, 1000), this.game);
				return "move" + who;
			case 10:
				final CAbilityInventory bag = unit.getInventoryData();
				if (bag == null) {
					return "nothing";
				}
				unit.remove(this.game, bag);
				return "no bag" + who;
			case 11:
				final CAbilityInventory held = unit.getInventoryData();
				final CItem lost = held == null ? null : held.getItemInSlot(this.random.nextInt(held.getItemCapacity()));
				if (lost == null) {
					return "nothing";
				}
				if (this.random.nextBoolean()) {
					lost.setDroppable(!lost.isDroppable());
					return "droppable " + lost.isDroppable() + " " + lost.getTypeId();
				}
				this.game.removeItem(lost);
				return "lose " + lost.getTypeId();
			case 12:
				for (int i = 0; i < 6; i++) {
					if ((unit.getInventoryData() != null) && !unit.isDead()) {
						unit.getInventoryData().giveItem(this.game, unit,
								this.card.world.item("xs12", unit.getX(), unit.getY()), false);
					}
				}
				return "fill" + who;
			case 13:
			case 14:
				final StateModBuffType state = new StateModBuffType[] { StateModBuffType.STUN, StateModBuffType.SLEEPING,
						StateModBuffType.DISABLE_SPELLS, StateModBuffType.INVULNERABLE }[this.random.nextInt(4)];
				unit.addStateModBuff(new StateModBuff(state, 1));
				unit.computeUnitState(this.game, state);
				return state + who;
			default:
				add(new String[] { "xm01", "xm02", "xm03", "Xh01" }[this.random.nextInt(4)],
						this.random.nextInt(3) == 0 ? PASSIVE : 0, near(700, 1500), near(400, 1000));
				return "new";
			}
		}

		private int[] stock() {
			final int[] stock = new int[5];
			for (final RenderUnit unit : this.units) {
				final CUnit shop = unit.getSimulationUnit();
				for (final CAbility ability : shop.getAbilities()) {
					for (int i = 1; (i < 5) && (ability instanceof CAbilitySellItems); i++) {
						stock[i - 1] += ((CAbilitySellItems) ability).getStock(War3ID.fromString("xs1" + i));
					}
				}
				if (this.game.getUnitStock(shop, false) != null) {
					stock[4] += this.game.getUnitStock(shop, false).getStock(War3ID.fromString("xs15"));
				}
			}
			return stock;
		}

		private Map<CItem, Integer> places() {
			final Map<CItem, Integer> places = new IdentityHashMap<>();
			for (final CItem item : this.game.getItems()) {
				places.put(item, 0);
			}
			for (final CUnit unit : this.game.getUnitsIncludingNew()) {
				final CAbilityInventory bag = unit.getInventoryData();
				if (bag == null) {
					continue;
				}
				for (int i = 0; i < bag.getItemCapacity(); i++) {
					if (bag.getItemInSlot(i) != null) {
						places.merge(bag.getItemInSlot(i), 1, Integer::sum);
					}
				}
			}
			return places;
		}

		/** One step, whose sales are those of the money and of the stock. */
		private String step() {
			final Set<Object> before = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
			before.addAll(this.game.getItems());
			this.game.getUnitsIncludingNew().forEach(before::add);
			final Map<CItem, CUnit> kept = new IdentityHashMap<>();
			for (final CItem item : this.game.getItems()) {
				if (!item.isDroppable() && (item.getContainedUnit() != null)) {
					kept.put(item, item.getContainedUnit());
				}
			}
			final int[] stock = stock();
			final int gold = this.game.getPlayer(0).getGold() + this.game.getPlayer(1).getGold();
			final int lumber = this.game.getPlayer(0).getLumber() + this.game.getPlayer(1).getLumber();
			this.card.orders.publishDelayedActions();
			this.card.world.steps(1);
			this.card.ui.runSimulationCalls();
			for (final Map.Entry<CItem, CUnit> item : kept.entrySet()) {
				PlayedShopsByChanceTest.this.reached.add("not to be dropped");
				if (!item.getValue().isDead() && (item.getKey().getContainedUnit() != item.getValue())
						&& this.game.getItems().contains(item.getKey())) {
					return item.getKey().getTypeId() + " was let go though it may not be dropped";
				}
			}
			int paid = 0;
			final int[] sold = new int[5];
			for (final CItem item : this.game.getItems()) {
				if (!before.contains(item)) {
					paid += GOLD.getOrDefault(item.getTypeId().toString(), 0);
					sold[item.getTypeId().toString().charAt(3) - '1']++;
				}
			}
			for (final CUnit unit : this.game.getUnitsIncludingNew()) {
				if (!before.contains(unit)) {
					paid += GOLD.get(unit.getTypeId().toString());
					sold[4]++;
				}
			}
			final int[] now = stock();
			for (final int kind : new int[] { 0, 1, 3, 4 }) {
				if ((stock[kind] - now[kind]) != sold[kind]) {
					return "of xs1" + (kind + 1) + " " + sold[kind] + " sold and " + (stock[kind] - now[kind]) + " taken";
				}
			}
			final Set<Integer> pawned = new HashSet<>(Set.of(0));
			for (final Object thing : before) {
				if ((thing instanceof CItem) && !this.game.getItems().contains(thing)) {
					final int price = GOLD.getOrDefault(((CItem) thing).getTypeId().toString(), 0) / 2;
					for (final int sum : List.copyOf(pawned)) {
						for (int value = 0; value <= price; value++) {
							pawned.add(sum + value);
						}
					}
				}
			}
			final int income = (this.game.getPlayer(0).getGold() + this.game.getPlayer(1).getGold() + paid) - gold;
			if (!pawned.contains(income)) {
				return "sold for " + paid + " and " + income + " gold too much";
			}
			if (paid > 0) {
				PlayedShopsByChanceTest.this.reached.add("bought");
			}
			if (income > 0) {
				PlayedShopsByChanceTest.this.reached.add("pawned");
			}
			final int runes = lumber - (this.game.getPlayer(0).getLumber() + this.game.getPlayer(1).getLumber());
			if ((runes < 0) || ((runes % 7) != 0)) {
				return "lumber " + runes;
			}
			if (runes > 0) {
				PlayedShopsByChanceTest.this.reached.add("rune");
			}
			return "";
		}

		private List<String> bag() {
			final List<String> bag = new ArrayList<>();
			for (final CommandCardIcon[] row : this.card.ui.inventoryIcons) {
				for (final CommandCardIcon icon : row) {
					if (icon != null) {
						bag.add(icon.isVisible() + " " + TestObjects.get(icon, "command") + " "
								+ TestObjects.get(icon, "autoCastOrderId"));
					}
				}
			}
			return bag;
		}

		/** What the unit holds, or nothing where its bag is not shown to the player. */
		private List<String> held() {
			final List<String> held = new ArrayList<>();
			final CUnit unit = this.card.ui.selectedUnit.getSimulationUnit();
			final CAbilityInventory bag = unit.getInventoryData();
			for (int i = 0; (bag != null) && (i < bag.getItemCapacity()); i++) {
				final CItem item = bag.getItemInSlot(i);
				if (item != null) {
					held.add(i + " " + item.getTypeId() + " " + item.getCharges());
				}
			}
			return held;
		}

		private List<String> drawn() {
			final List<String> drawn = new ArrayList<>();
			int place = 0;
			for (final CommandCardIcon[] row : this.card.ui.inventoryIcons) {
				for (final CommandCardIcon icon : row) {
					if (this.card.ui.inventoryBarFrame.isVisible() && icon.isVisible() && (icon.getToolTip() != null)) {
						drawn.add(place + " " + icon.getToolTip() + " "
								+ Math.max(0, (int) TestObjects.get(icon, "numberOverlay")));
					}
					place++;
				}
			}
			return drawn;
		}

		private String fault() {
			if ((this.card.ui.selectedUnit != null)
					&& (this.card.ui.selectedUnit.getSimulationUnit().getInventoryData() != null)) {
				final List<String> held = held();
				if (!held.equals(drawn())) {
					return "held " + held + " drawn " + drawn();
				}
				if (!held.isEmpty()) {
					PlayedShopsByChanceTest.this.reached.add("drawn" + (this.card.ui.selectedUnits.size() > 1 ? " of two" : ""));
				}
			}
			final MeleeUI ui = this.card.ui;
			for (final Map.Entry<CItem, Integer> place : places().entrySet()) {
				final CItem item = place.getKey();
				final boolean held = place.getValue() == 1;
				if (!held && item.isDead()) {
					continue;
				}
				if ((place.getValue() > 1) || (held != (item.getContainedInventory() != null))) {
					return item.getTypeId() + " is in " + place.getValue() + " bags and says " + item.getContainedUnit();
				}
				if (!this.game.getItems().contains(item)) {
					return item.getTypeId() + " is held and gone";
				}
				if (held != item.isHidden()) {
					return item.getTypeId() + " held " + held + " hidden " + item.isHidden();
				}
			}
			final List<String> shown = this.card.card();
			final List<String> bag = bag();
			ui.reloadSelectedUnitUI();
			this.card.draw();
			if (!shown.equals(this.card.card())) {
				return "the card shows " + shown + " and not " + this.card.card();
			}
			if ((ui.selectedUnit != null) && !bag.equals(bag())) {
				return "the bag shows " + bag + " and not " + bag();
			}
			if ((ui.selectedUnit != null)
					&& (ui.selectedUnit.getSimulationUnit().isDead() || !ui.selectedUnits.contains(ui.selectedUnit))) {
				return "a unit that is gone is shown";
			}
			if (ui.draggingItem != null) {
				PlayedShopsByChanceTest.this.reached.add("carried");
				if ((ui.activeCommandUnit != ui.selectedUnit)
						|| (ui.draggingItem.getContainedUnit() != ui.selectedUnit.getSimulationUnit())) {
					return "a carried " + ui.draggingItem.getTypeId() + " its hero has not";
				}
			}
			return "";
		}

		private String run() {
			this.card.ui.input.selectUnit(null);
			this.card.draw();
			for (int i = 0; i < 45; i++) {
				this.card.world.steps(1);
			}
			for (int i = 0; i < ACTS; i++) {
				try {
					this.done.add(act());
					if (this.random.nextBoolean()) {
						for (int steps = this.random.nextInt(8); steps >= 0; steps--) {
							final String wrong = step();
							if (!wrong.isEmpty()) {
								return wrong + told();
							}
						}
						this.done.add("step");
						this.card.ui.infoPanel.updateBuildTimeIndicators();
						final String fault = fault();
						if (!fault.isEmpty()) {
							return fault + told();
						}
					}
				}
				catch (final RuntimeException | AssertionError exc) {
					final StringBuilder at = new StringBuilder(exc.toString());
					for (int j = 0; (j < 8) && (j < exc.getStackTrace().length); j++) {
						at.append(" < ").append(exc.getStackTrace()[j].getFileName()).append(':')
								.append(exc.getStackTrace()[j].getLineNumber());
					}
					return at + told();
				}
			}
			return "";
		}

		private String told() {
			return " after " + this.done.subList(Math.max(0, this.done.size() - 14), this.done.size());
		}
	}

	@Test
	void whatIsPaidIsWhatWasSoldAndAnItemIsInOnePlace() throws IOException {
		final List<String> faults = new ArrayList<>();
		for (int seed = 0; seed < SEEDS; seed++) {
			try (PlayedCard card = new PlayedCard(this.saves)) {
				final String fault = new Play(card, seed).run();
				if (!fault.isEmpty()) {
					faults.add(seed + ": " + fault);
				}
			}
		}
		assertEquals("", String.join("\n", faults));
		assertEquals("[aim , bought, carried, drawn, drawn of two, not to be dropped, pawned, put , rune]", this.reached.toString());
	}
}
