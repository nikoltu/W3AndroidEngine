package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStun;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/**
 * Every spell the engine knows, used from an item: with charges left, with the last one, with a second item of the kind,
 * with a full bag, and with the item or its hero lost before and after the spell takes effect. A charge is spent once and
 * only by a spell that took effect, one that did not costs nothing, the last charge changes nothing of the spell, and
 * afterwards the hero is what one is that never used it. A few are played; the environment variable BEHAVIOR_CASES=all
 * plays them all, ODD_ONLY those that match it, and ITEM_CHANGE makes that change to the data of each.
 */
class SpellsOfItemsTest {
	private static final int GIVEN = 3;
	private static final int ORDERED = 8;
	/** In the casting time of half a second. */
	private static final int EARLY = 13;
	private static final int LATE = 14;
	private static final int ORDERED_AGAIN = 40;
	private static final int END = 330;
	private static final int SLOTS = 10;
	private static final String STRICT = "warsmash.abilityBuilderStrict";

	enum Story {
		TWO, LAST, LASTING, PAIR, FULL, DROPPED, HANDED, REMOVED, STUNNED_DROPPED, SOLD, KILLED, STUNNED, OTHER_TYPE, NO_MANA, TARGET_GONE,
		DROPPED_LATE, HANDED_LATE, REMOVED_LATE, SOLD_LATE, KILLED_LATE, STUNNED_LATE, OTHER_TYPE_LATE, UNUSED;

		boolean isLate() {
			return name().endsWith("_LATE");
		}

		/** Whether it happens before the spell takes effect, which then has a casting time. */
		boolean isEarly() {
			return (compareTo(DROPPED) >= 0) && (compareTo(TARGET_GONE) <= 0) && (this != NO_MANA);
		}

		boolean hasOneCharge() {
			return (this == LAST) || (this == LASTING) || (this == PAIR);
		}
	}

	private static final class Told extends CustomSpellDataTest.Told {
		private final List<Story> stories;
		private final boolean used;
		private final String change;
		private final int[] heroes = new int[SLOTS];
		private final CItem[] items = new CItem[SLOTS];
		private final CItem[] seconds = new CItem[SLOTS];
		private final int[] effects = new int[SLOTS];
		private final int[] uses = new int[SLOTS];
		private final String[] refused = new String[SLOTS];

		private Told(final String id, final String change, final List<Story> stories, final boolean used) {
			super(id, new ArrayList<>(Collections.nCopies(stories.size(), "plain")));
			this.stories = stories;
			this.used = used;
			this.change = change;
		}

		@Override
		String units() {
			final String hero = "castpt=0.1\ncastbsw=0.1\npropWin=180\nturnrate=3\nabilList=AInv\nSTR=22\nAGI=13\nINT=17\nPrimary=STR\n"
					+ "Propernames=First\nnameCount=1";
			return (super.units() + type("Vh01", hero) + type("Vh02", hero) + type("Vh03", hero)
					+ type("v0p1", "isbldg=1", "abilList=Apit", "movetp=none")).replace("weapsOn=1", "weapsOn=0");
		}

		@Override
		String misc() {
			return "ItemStackingEnabled=0\nPawnItemRange=300\nPawnItemRate=0.5\nGiveItemRange=150";
		}

		@Override
		String items() {
			final StringBuilder text = new StringBuilder("[xi00]\nHP=75\ndroppable=1\nclass=Permanent\n");
			for (int i = 0; i < this.stories.size(); i++) {
				final Story story = this.stories.get(i);
				text.append("[xj").append(String.format("%02d", i)).append("]\nHP=75\ndroppable=1\nsellable=1\npawnable=1\nLevel=1\n"
						+ "goldcost=100\nusable=1\nclass=Charged\nabilList=").append(alias(i)).append("\nuses=")
						.append(story.hasOneCharge() ? 1 : 2).append("\nperishable=").append(story == Story.LASTING ? 0 : 1).append('\n');
			}
			return text.toString();
		}

		private int row;

		@Override
		String abilities() {
			this.row = 0;
			return super.abilities() + "[AInv]\ncode=AInv\nlevels=1\nDataA1=6\nDataB1=1\nDataC1=1\nDataD1=1\nDataE1=1\n"
					+ "[Apit]\ncode=Apit\nlevels=1\n";
		}

		@Override
		void change(final Map<String, String> made, final String change) {
			super.change(made, this.change);
			made.put("Cast1", this.stories.get(this.row++).isEarly() ? "0.5" : "0");
		}

		@Override
		String script() {
			final StringBuilder main = new StringBuilder("function main takes nothing returns nothing\nlocal trigger t\n");
			final StringBuilder told = new StringBuilder(super.script());
			told.append("native GetManipulatedItem takes nothing returns item\nnative UnitAddItem takes unit u, item i returns boolean\n"
					+ "native UnitRemoveItem takes unit u, item i returns nothing\nnative RemoveItem takes item i returns nothing\n"
					+ "native UnitDropItemTarget takes unit u, item i, widget t returns boolean\n"
					+ "native RemoveUnit takes unit u returns nothing\n");
			for (final JassGameEventsWar3 event : new JassGameEventsWar3[] { JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_EFFECT,
					JassGameEventsWar3.EVENT_PLAYER_UNIT_USE_ITEM }) {
				told.append("function On").append(event).append(" takes nothing returns nothing\ncall Say(\"").append(event)
						.append(" \" + I2S(GetHandleId(GetTriggerUnit())))\nendfunction\n");
				main.append("set t = CreateTrigger()\ncall TriggerAddAction(t, function On").append(event)
						.append(")\ncall TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent(").append(event.getEventId())
						.append("), null)\n");
			}
			return told.append(main).append("set t = null\nendfunction\n").toString();
		}

		@Override
		void whileSaid(final String what, final ContinuedGame game) {
			final String[] said = what.split(" ");
			for (int i = 0; i < this.stories.size(); i++) {
				if ((said.length == 2) && said[1].equals("" + this.heroes[i])) {
					(said[0].endsWith("USE_ITEM") ? this.uses : this.effects)[i]++;
				}
			}
		}

		private CUnit hero(final ContinuedGame game, final int i) {
			return (CUnit) game.told(this.heroes[i]);
		}

		private static CItem give(final ContinuedGame game, final CUnit unit, final String type) {
			final CItem item = game.game.createItem(War3ID.fromString(type), unit.getX(), unit.getY());
			game.call("UnitAddItem", unit, item);
			return item;
		}

		private static CUnit near(final ContinuedGame game, final int player, final int i) {
			return unit(game, PLAIN, player, i);
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			for (int i = 0; i < this.stories.size(); i++) {
				final Story story = this.stories.get(i);
				if (step == 1) {
					for (int player = 0; player < 2; player++) {
						game.game.getPlayer(player).setGold(100000);
						game.game.getPlayer(player).setLumber(100000);
					}
					final CUnit hero = game.place("Vh01", 0, x(i), y(i));
					this.heroes[i] = hero.getScriptHandleId();
					game.place(PLAIN, 1, x(i) + 100, y(i)).setMana(500);
					final CUnit friend = game.place(PLAIN, 0, x(i), y(i) + 100);
					friend.setLife(game.game, 4000);
					friend.setMana(100);
					game.place(PLAIN, 1, x(i) - 100, y(i)).kill(game.game);
					game.place(PLAIN, 0, x(i), y(i) - 100).kill(game.game);
					if (story.name().startsWith("HANDED")) {
						game.place("Vh02", 0, x(i) + 80, y(i) + 80);
					}
					if (story.name().startsWith("SOLD")) {
						game.place("v0p1", 0, x(i) - 150, y(i) - 150);
					}
				}
				final CUnit hero = hero(game, i);
				if (hero == null) {
					continue;
				}
				if (step == GIVEN) {
					this.items[i] = give(game, hero, "xj" + String.format("%02d", i));
					if (story == Story.PAIR) {
						this.seconds[i] = give(game, hero, "xj" + String.format("%02d", i));
					}
					for (int more = 0; (story == Story.FULL) && (more < 5); more++) {
						give(game, hero, "xi00");
					}
					hero.setLife(game.game, 4000);
					hero.setMana(story == Story.NO_MANA ? 5 : 500);
				}
				if (step == ORDERED) {
					if (this.used && (story != Story.UNUSED)) {
						this.refused[i] = use(game, hero, i, this.items[i]);
					}
				}
				if ((step == ORDERED_AGAIN) && this.used && (story == Story.PAIR) && this.seconds[i].isHidden()
						&& !this.seconds[i].isRemoved()) {
					use(game, hero, i, this.seconds[i]);
				}
				if ((story.isEarly() && (step == EARLY)) || (story.isLate() && (step == LATE))) {
					meet(game, story, hero, i);
				}
			}
		}

		private String use(final ContinuedGame game, final CUnit hero, final int i, final CItem item) {
			final CAbilityInventory inventory = hero.getInventoryData();
			if ((inventory == null) || (inventory.getSlot(item) < 0)) {
				return "not held";
			}
			final List<CWidget> targets = new ArrayList<>();
			for (final CUnit unit : new CUnit[] { near(game, 1, i), near(game, 0, i), hero }) {
				if (unit != null) {
					targets.add(unit);
				}
			}
			for (final CUnit unit : game.game.getUnits()) {
				if (unit.isDead() && (Math.hypot(unit.getX() - x(i), unit.getY() - y(i)) < 200)) {
					targets.add(unit);
				}
			}
			return BuiltInSpells.orderAt(game, hero, inventory, OrderIds.itemuse00 + inventory.getSlot(item), x(i) + 100, y(i),
					targets.toArray(new CWidget[0]));
		}

		private static void stun(final ContinuedGame game, final CUnit hero) {
			hero.add(game.game, new CBuffStun(game.game.getHandleIdAllocator().createId(), War3ID.fromString("Bx07"), 2));
		}

		private void meet(final ContinuedGame game, final Story story, final CUnit hero, final int i) {
			final CItem item = this.items[i];
			final boolean held = (hero.getInventoryData() != null) && (hero.getInventoryData().getSlot(item) >= 0);
			switch (story.name().replace("_LATE", "")) {
			case "DROPPED":
				if (held) {
					game.call("UnitRemoveItem", hero, item);
				}
				break;
			case "HANDED":
				if (held) {
					game.call("UnitAddItem", unit(game, "Vh02", 0, i), item);
				}
				break;
			case "REMOVED":
				if (!item.isRemoved()) {
					game.call("RemoveItem", item);
				}
				break;
			case "SOLD":
				if (held) {
					game.call("UnitDropItemTarget", hero, item, unit(game, "v0p1", 0, i));
				}
				break;
			case "KILLED":
				hero.kill(game.game);
				break;
			case "STUNNED_DROPPED":
				stun(game, hero);
				game.call("UnitRemoveItem", hero, item);
				break;
			case "STUNNED":
				stun(game, hero);
				break;
			case "OTHER_TYPE":
				hero.setTypeId(game.game, War3ID.fromString("Vh03"), true);
				break;
			case "TARGET_GONE":
				for (int player = 0; player < 2; player++) {
					if (near(game, player, i) != null) {
						game.call("RemoveUnit", near(game, player, i));
					}
				}
				break;
			default:
				break;
			}
		}
	}

	/** What became of a hero, its item and the units around it. */
	private static final class Outcome {
		private String error;
		private String refused;
		private int effects;
		private int uses;
		private int spent;
		private boolean cooled;
		private String place;
		private Map<String, String> hero = Collections.emptyMap();
		private final List<String> around = new ArrayList<>();
		private final Map<String, String> left = new TreeMap<>();
	}

	private static List<Outcome> played(final String id, final String change, final List<Story> stories,
			final boolean used) throws IOException {
		final Told told = new Told(id, change, stories, used);
		final List<Outcome> outcomes = new ArrayList<>();
		for (int i = 0; i < stories.size(); i++) {
			outcomes.add(new Outcome());
		}
		final ContinuedGame game = new ContinuedGame(told);
		int step = 0;
		try {
			final CUnit[][] around = new CUnit[stories.size()][];
			final Map<CUnit, Map<String, String>> before = new HashMap<>();
			final CUnit[] heroes = new CUnit[stories.size()];
			for (step = 1; step <= END; step++) {
				game.playTo(step);
				for (int i = 0; i < stories.size(); i++) {
					if (step == ORDERED - 1) {
						heroes[i] = told.hero(game, i);
						around[i] = new CUnit[] { Told.near(game, 1, i), Told.near(game, 0, i) };
						for (final CUnit unit : around[i]) {
							before.put(unit, BehaviorSpells.state(unit));
						}
					}
					if ((step >= ORDERED) && ((step % 4) == 0)) {
						final StringBuilder now = new StringBuilder();
						for (final CUnit unit : around[i]) {
							now.append(Math.round(unit.getLife())).append('/').append(Math.round(unit.getMana())).append('/')
									.append(BehaviorSpells.state(unit).get("abilities")).append(unit.isRemovedFromGame() ? "gone" : "").append(' ');
						}
						outcomes.get(i).around.add(now.toString());
						final CAbilityInventory inventory = heroes[i].getInventoryData();
						final CItem item = told.items[i];
						if ((inventory != null) && (inventory.getSlot(item) >= 0)) {
							for (final CAbility ability : inventory.getItemAbilities(item)) {
								outcomes.get(i).cooled |= heroes[i].getCooldownRemainingTicks(game.game, ability,
										CAbilityInventory.cooldownKey(item, ability)) > 0;
							}
						}
					}
				}
			}
			for (int i = 0; i < stories.size(); i++) {
				final Outcome outcome = outcomes.get(i);
				outcome.refused = told.refused[i];
				outcome.effects = told.effects[i];
				outcome.uses = told.uses[i];
				final CItem item = told.items[i];
				final int had = stories.get(i).hasOneCharge() ? 1 : 2;
				outcome.spent = item.isRemoved() && (item.getCharges() == had) ? 0 : had - item.getCharges();
				if (told.seconds[i] != null) {
					outcome.spent += 1 - told.seconds[i].getCharges();
				}
				outcome.place = item.isRemoved() ? "gone" : item.isHidden() ? "held" : "lies";
				outcome.hero = heroes[i].isRemovedFromGame() ? new TreeMap<>(Map.of("removed", "true")) : BehaviorSpells.state(heroes[i]);
				outcome.hero.computeIfPresent("abilities", (key, value) -> value.replaceAll(", Q\\d+[-.]*", ""));
				outcome.hero.replaceAll((key, value) -> value.replaceAll("Q\\d+ ", ""));
				// filled when a building or a unit comes or goes with whatever is switched off just then
				outcome.hero.remove("disabledAbilities");
				outcome.hero.put("dead", "" + heroes[i].isDead());
				outcome.hero.put("mana", "" + Math.round(heroes[i].getMana()));
				for (final CUnit unit : around[i]) {
					if (!unit.isDead() && !unit.isRemovedFromGame()) {
						final String whose = unit == around[i][0] ? "enemy " : "friend ";
						for (final Map.Entry<String, String> entry : BehaviorSpells.state(unit).entrySet()) {
							final String was = before.get(unit).get(entry.getKey());
							if (!Objects.equals(entry.getValue(), was)) {
								outcome.left.put(whose + entry.getKey(), was + " -> " + entry.getValue());
							}
						}
					}
				}
			}
			final String fault = placeFault(game);
			if (fault != null) {
				outcomes.get(0).error = fault;
			}
		}
		catch (final RuntimeException | StackOverflowError exc) {
			final int at = step;
			outcomes.forEach(outcome -> outcome.error = "step " + at + " " + OddAbilityDataTest.stack(exc));
		}
		finally {
			game.close();
		}
		return outcomes;
	}

	/** An item in no place or two, or a spell of one that stays without it. */
	private static String placeFault(final ContinuedGame game) {
		for (final CUnit unit : game.game.getUnitsIncludingNew()) {
			final CAbilityInventory inventory = unit.getInventoryData();
			int given = 0;
			for (int slot = 0; (inventory != null) && (slot < inventory.getItemCapacity()); slot++) {
				final CItem item = inventory.getItemInSlot(slot);
				if (item != null) {
					if (item.isRemoved() || !item.isHidden() || (item.getContainedUnit() != unit)) {
						return item.getTypeId() + " in the bag of " + unit.getTypeId() + " is not there";
					}
					given += inventory.getItemAbilities(item).size();
				}
			}
			int has = 0;
			for (final CAbility ability : unit.getAbilities()) {
				has += !(ability instanceof CBuff) && (ability.getAlias() != null) && ability.getAlias().toString().matches("Q\\d+") ? 1 : 0;
			}
			if (has != given) {
				return unit.getTypeId() + " has " + has + " spells of items, its items " + given;
			}
		}
		return null;
	}

	/** Switched on and off by their orders, or without an effect event for another reason. */
	private static final List<String> SWITCHES = Arrays.asList("Adef", "Amdf", "Aatp", "Ahid", "Ashm", "Aroo");
	/**
	 * What goes on as long as its caster has the ability. It ends with the item, also when that goes with the last charge;
	 * whether the original does so then is not measured.
	 */
	private static final List<String> CHANNELS = Arrays.asList("AEsf", "AHbz", "AHdr", "AEim", "AEtq", "AHch", "ANcp",
			"AHgh", "ANcs", "ANdr", "AUbr", "AUla", "Apos", "ANmo", "ANrf", "AOvd", "Aps2", "Amls");
	/** They do something for whoever only carries them. */
	private static final List<String> CARRIED = Arrays.asList("Acpf", "Ashm");
	/**
	 * Their caster is gone, before the item is charged, or stands paused beside a target it cannot get into; the last has
	 * nothing to do here.
	 */
	private static final List<String> ELSEWHERE = Arrays.asList("Adtn", "Adec", "Auco", "Amed");

	private static void compare(final Map<String, String> faults, final String id, final Story story, final Outcome used,
			final Outcome unused, final Outcome two, final Outcome twoUnused) {
		final String name = story + ": ";
		if ((used.error != null) || (unused.error != null)) {
			faults.put(name + "error", used.error != null ? used.error : "unused " + unused.error);
			return;
		}
		if (used.refused != null) {
			if ((two.refused == null) && (story != Story.NO_MANA)) {
				faults.put(name + "refused", used.refused);
			}
		}
		if (used.spent != used.uses) {
			faults.put(name + "charges", used.spent + " charges, " + used.uses + " uses");
		}
		if ((used.effects != used.uses) && !((used.effects == 0) && SWITCHES.contains(id))) {
			faults.put(name + "effects", used.effects + " effects, " + used.uses + " uses");
		}
		if ((used.effects == 0) && (used.uses == 0)) {
			if (used.cooled) {
				faults.put(name + "cooldown", "without an effect");
			}
			if (!used.hero.get("mana").equals(unused.hero.get("mana"))) {
				faults.put(name + "mana", "without an effect " + unused.hero.get("mana") + " -> " + used.hero.get("mana"));
			}
			if (story == Story.LAST && used.place.equals("gone")) {
				faults.put(name + "item", "gone without an effect");
			}
		}
		if (((story == Story.LAST) || (story == Story.LASTING) || (story == Story.FULL)) && !((story == Story.LAST) && CHANNELS.contains(id))
				&& !used.around.equals(two.around)) {
			int at = 0;
			while (used.around.get(at).equals(two.around.get(at))) {
				at++;
			}
			faults.put(name + "spell", "step " + (8 + (at * 4)) + " " + two.around.get(at) + " -> " + used.around.get(at));
		}
		used.left.forEach((what, is) -> {
			if (!two.left.containsKey(what) && !unused.left.containsKey(what)) {
				faults.put(name + "left " + what, is);
			}
		});
		if (story.hasOneCharge() && CARRIED.contains(id)) {
			return;
		}
		final Set<String> names = new TreeSet<>(used.hero.keySet());
		names.addAll(unused.hero.keySet());
		for (final String what : names) {
			if (!Objects.equals(used.hero.get(what), unused.hero.get(what))
					&& Objects.equals(two.hero.get(what), twoUnused.hero.get(what)) && !what.equals("mana")) {
				faults.put(name + "hero " + what, unused.hero.get(what) + " -> " + used.hero.get(what));
			}
		}
	}

	private static Map<String, String> faults(final String id, final String change) throws IOException {
		final Map<String, String> faults = new TreeMap<>();
		final List<Outcome> two = played(id, change, Arrays.asList(Story.TWO), true);
		if (two.get(0).error != null) {
			faults.put("TWO: error", two.get(0).error);
			return faults;
		}
		if ((two.get(0).refused != null) || ((two.get(0).effects == 0) && (two.get(0).uses == 0))) {
			if (two.get(0).refused == null) {
				faults.put("TWO: nothing", "accepted, no effect and no use");
			}
			return faults;
		}
		final List<Outcome> twoUnused = played(id, change, Arrays.asList(Story.TWO), false);
		final List<Story> all = new ArrayList<>(EnumSet.range(Story.TWO, Story.OTHER_TYPE_LATE));
		for (int from = 0; from < all.size(); from += SLOTS) {
			final List<Story> stories = all.subList(from, Math.min(all.size(), from + SLOTS));
			final List<Outcome> used = played(id, change, stories, true);
			final List<Outcome> unused = played(id, change, stories, false);
			for (int i = 0; i < stories.size(); i++) {
				Outcome one = used.get(i);
				Outcome other = unused.get(i);
				final Map<String, String> found = new TreeMap<>();
				compare(found, id, stories.get(i), one, other, two.get(0), twoUnused.get(0));
				if (!found.isEmpty()) {
					// Alone, so that nothing of another story reaches it.
					one = played(id, change, stories.subList(i, i + 1), true).get(0);
					other = played(id, change, stories.subList(i, i + 1), false).get(0);
					compare(faults, id, stories.get(i), one, other, two.get(0), twoUnused.get(0));
				}
			}
		}
		return faults;
	}

	private static List<String> found(final String id, final String change) throws IOException {
		final List<String> found = new ArrayList<>();
		if (!ELSEWHERE.contains(id)) {
			faults(id, change).forEach((story, fault) -> found.add(id + " " + change + " " + story + " " + fault));
		}
		return found;
	}

	/** One or two of each family. */
	private static final String USUAL = "AHtb|AHbz|AHbn|ANsi|AIhe|AHtc|AHds|AIrg|Adef|AIfs|AEbl";

	@Test
	void anItemsSpellCostsOneChargeAndLeavesNothingBehind() throws IOException {
		final String before = System.setProperty(STRICT, "true");
		final List<String> found = new ArrayList<>();
		try {
			final String only = System.getenv("ODD_ONLY");
			final String change = System.getenv("ITEM_CHANGE");
			for (final String id : CustomSpellDataTest.ids()) {
				if ("all".equals(System.getenv("BEHAVIOR_CASES")) || id.matches(only != null ? only : USUAL)) {
					found.addAll(found(id, change != null ? change : "plain"));
				}
			}
			if (only == null) {
				for (final String changed : new String[] { "Cool=0", "Cost=5000", "Dur,HeroDur=9999", "BuffID=" }) {
					found.addAll(found("AHtb", changed));
					found.addAll(found("AHbn", changed));
				}
			}
		}
		finally {
			if (before == null) {
				System.clearProperty(STRICT);
			}
			else {
				System.setProperty(STRICT, before);
			}
		}
		assertEquals("", String.join("\n", found));
	}

	/** The part of the table with that remainder, each fault as it is found. */
	public static void main(final String[] args) throws IOException {
		System.setProperty(STRICT, "true");
		final String change = System.getenv("ITEM_CHANGE");
		int turn = 0;
		for (final String id : CustomSpellDataTest.ids()) {
			if (((turn++ % Integer.parseInt(args[0])) == Integer.parseInt(args[1])) && id.matches(args[2])) {
				if (!ELSEWHERE.contains(id)) {
					faults(id, change != null ? change : "plain").forEach((story, fault) -> System.out
							.println("ODD\t" + id + "\t" + story + "\t" + fault.replace('\n', ' ')));
				}
				System.out.println("DONE\t" + id);
			}
		}
		System.exit(0);
	}
}
