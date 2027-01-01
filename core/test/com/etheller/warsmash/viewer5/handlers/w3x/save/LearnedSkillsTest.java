package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.SingleOrderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * Hero skills over a game: learned, cast, retrained, set to another level, taken away, given by a script, replaced by
 * another skill, hidden, switched off and forbidden to the player, in one order or another. The game goes on the same
 * from saves, and when the skills are gone the hero is as one that never learned any. A part is played; the environment
 * variable BEHAVIOR_CASES=all plays every skill in several orders.
 */
class LearnedSkillsTest {
	private static final int SLOTS = 8;
	private static final int FIRST = 5;
	private static final int APART = 9;
	private static final int ACTS = 20;
	private static final int TAKEN = FIRST + (APART * ACTS);
	private static final int END = TAKEN + 160;
	private static final String OTHER = "Qo01";
	private static final String STRICT = "warsmash.abilityBuilderStrict";

	/** Which unit it is, what it was hurt or paid, and what a revival changes. */
	private static final String NOT_OF_SKILLS = ".*(mana|life|Mana|Life|handleId|scriptHandleId|creationOrder|slot|itemAbilityArt|foodUsed|takesNoBuffs)";

	private enum Act {
		LEARN, LEARN_AGAIN, CAST, CAST_AGAIN, RETRAIN, HIGHER, LOWER, TAKE, GIVE, REPLACE, DELETE, HIDE, SHOW, SWITCH_OFF, SWITCH_ON, FORBID, ALLOW,
		KILL_AND_REVIVE
	}

	private static final class Told extends BehaviorSpells {
		private final List<String> skills;
		private final Act[][] acts = new Act[SLOTS][ACTS];
		private final int[] heroes = new int[SLOTS];
		private final int[] twins = new int[SLOTS];
		private final int[] foes = new int[SLOTS];

		Told(final List<String> skills, final int seed) {
			super(skills.stream().sorted().toArray(String[]::new));
			this.skills = skills;
			for (int i = 0; i < skills.size(); i++) {
				final Random random = new Random((seed * 1000003L) + skills.get(i).hashCode());
				this.acts[i][0] = Act.LEARN;
				for (int act = 1; act < ACTS; act++) {
					this.acts[i][act] = Act.values()[random.nextInt(Act.values().length)];
				}
			}
		}

		@Override
		String script() {
			return String.join("\n", "native SelectHeroSkill takes unit u, integer id returns nothing",
					"native SetHeroLevel takes unit u, integer n, boolean b returns nothing",
					"native IncUnitAbilityLevel takes unit u, integer id returns integer",
					"native DecUnitAbilityLevel takes unit u, integer id returns integer",
					"native UnitAddAbility takes unit u, integer id returns boolean",
					"native UnitRemoveAbility takes unit u, integer id returns boolean",
					"native BlzDeleteHeroAbility takes unit u, integer id returns nothing",
					"native BlzUnitHideAbility takes unit u, integer id, boolean b returns nothing",
					"native BlzUnitDisableAbility takes unit u, integer id, boolean b, boolean c returns nothing",
					"native SetPlayerAbilityAvailable takes player p, integer id, boolean b returns nothing",
					"native ReviveHero takes unit u, real x, real y, boolean b returns boolean",
					"native UnitAddItem takes unit u, item i returns boolean", "native RemoveItem takes item i returns nothing", "function main takes nothing returns nothing", "endfunction", "");
		}

		@Override
		String units() {
			final StringBuilder text = new StringBuilder(super.units());
			for (int i = 0; i < this.skills.size(); i++) {
				text.append(type("Vh0" + i, "abilList=AInv", "heroAbilList=" + this.skills.get(i) + "," + OTHER, "STR=22", "AGI=13", "INT=17",
						"Primary=STR", "Propernames=First", "nameCount=1", "propWin=180", "castpt=0.1", "castbsw=0.1", "weapsOn=0"));
			}
			return text.append(type("vt01", "weapsOn=0")).toString();
		}

		@Override
		String items() {
			return "[xret]\nHP=75\ndroppable=1\nusable=1\nclass=Charged\nuses=1\nperishable=1\nabilList=Aret\n";
		}

		@Override
		String abilities() {
			final StringBuilder text = new StringBuilder(super.abilities());
			for (final String id : this.skills) {
				if (!KINDS.containsKey(id)) {
					text.append(EverySpellSavedTest.Told.twoLevels(BuiltInSpells.row(id)));
				}
			}
			return text.toString().replace("levels=2", "hero=1\nreqLevel=1\nlevelSkip=1\nlevels=2")
					+ String.join("\n", "[" + OTHER + "]", "code=AIab", "hero=1", "reqLevel=1", "levelSkip=1", "levels=2", "DataA1=3", "DataB1=4",
							"DataC1=5", "DataA2=6", "DataB2=8", "DataC2=10", "[Aret]", "code=Aret", "levels=1", "[AInv]", "code=AInv", "levels=1",
							"DataA1=6", "DataB1=1", "DataC1=1", "DataD1=1", "DataE1=1", "");
		}

		@Override
		String misc() {
			return "HeroReviveLifeFactor=1";
		}

		private static float x(final int i) {
			return 500 + ((i % 4) * 950);
		}

		private static float y(final int i) {
			return 500 + ((i / 4) * 1900);
		}

		private static int id(final String id) {
			return War3ID.fromString(id).getValue();
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			for (int i = 0; i < this.skills.size(); i++) {
				if (step == 1) {
					final CUnit hero = game.place("Vh0" + i, 0, x(i), y(i));
					// Out of the reach of auras.
					final CUnit twin = game.place("Vh0" + i, 0, x(i), y(i) + 950);
					final CUnit foe = game.place("vt01", 1, x(i) + 250, y(i));
					this.heroes[i] = hero.getHandleId();
					this.twins[i] = twin.getHandleId();
					this.foes[i] = foe.getHandleId();
					game.call("SetHeroLevel", hero, 10, false);
					game.call("SetHeroLevel", twin, 10, false);
				}
				final CUnit hero = game.game.getUnit(this.heroes[i]);
				if (hero == null) {
					continue;
				}
				if ((step >= FIRST) && (step < TAKEN) && (((step - FIRST) % APART) == 0)) {
					act(game, hero, i, this.acts[i][(step - FIRST) / APART]);
				}
				if (step == (FIRST + 1)) {
					assertEquals(1, hero.getAbilityLevel(War3ID.fromString(this.skills.get(i))), this.skills.get(i));
				}
				if (step == TAKEN) {
					final String skill = this.skills.get(i);
					act(game, hero, i, Act.ALLOW);
					act(game, hero, i, Act.SWITCH_ON);
					game.call("UnitRemoveAbility", hero, id(skill));
					game.call("UnitRemoveAbility", hero, id(OTHER));
					for (int slot = 0; slot < 6; slot++) {
						// One without a skill to forget keeps the tome.
						final CItem tome = hero.getInventoryData() == null ? null : hero.getInventoryData().getItemInSlot(slot);
						if (tome != null) {
							game.call("RemoveItem", tome);
						}
					}
				}
				if (step == (TAKEN + 100)) {
					if (hero.isDead()) {
						game.call("ReviveHero", hero, x(i), y(i), false);
					}
					hero.order(game.game, OrderIds.stop, null);
				}
			}
		}

		private void act(final ContinuedGame game, final CUnit hero, final int i, final Act act) {
			final String skill = this.skills.get(i);
			final CAbility ability = ability(hero, skill);
			switch (act) {
			case LEARN:
			case LEARN_AGAIN:
				game.call("SelectHeroSkill", hero, id(skill));
				break;
			case CAST:
			case CAST_AGAIN:
				if ((ability != null) && !hero.isDead()) {
					hero.setMana(200);
					final int order = ability instanceof AbilityBuilderActiveAbility ? ((AbilityBuilderActiveAbility) ability).getUICastOrderId()
							: ability instanceof SingleOrderAbility ? ((SingleOrderAbility) ability).getBaseOrderId() : 0;
					final CUnit foe = game.game.getUnit(this.foes[i]);
					if (order != 0) {
						BuiltInSpells.orderAt(game, hero, ability, order, x(i) + 250, y(i), foe == null ? hero : foe, hero);
					}
				}
				break;
			case RETRAIN:
				if (!hero.isDead() && (hero.getInventoryData() != null)) {
					final CItem item = game.game.createItem(War3ID.fromString("xret"), hero.getX(), hero.getY());
					game.call("UnitAddItem", hero, item);
					final CAbilityInventory inventory = hero.getInventoryData();
					if (inventory.getSlot(item) >= 0) {
						BuiltInSpells.orderAt(game, hero, inventory, OrderIds.itemuse00 + inventory.getSlot(item), x(i), y(i));
					}
				}
				break;
			case HIGHER:
				game.call("IncUnitAbilityLevel", hero, id(skill));
				break;
			case LOWER:
				game.call("DecUnitAbilityLevel", hero, id(skill));
				break;
			case TAKE:
				game.call("UnitRemoveAbility", hero, id(skill));
				break;
			case DELETE:
				game.call("BlzDeleteHeroAbility", hero, id(skill));
				break;
			case GIVE:
				game.call("UnitAddAbility", hero, id(skill));
				break;
			case REPLACE:
				game.call("UnitRemoveAbility", hero, id(skill));
				game.call("SelectHeroSkill", hero, id(OTHER));
				break;
			case HIDE:
			case SHOW:
				game.call("BlzUnitHideAbility", hero, id(skill), act == Act.HIDE);
				break;
			case SWITCH_OFF:
			case SWITCH_ON:
				game.call("BlzUnitDisableAbility", hero, id(skill), act == Act.SWITCH_OFF, false);
				break;
			case FORBID:
			case ALLOW:
				game.call("SetPlayerAbilityAvailable", game.game.getPlayer(0), id(skill), act == Act.ALLOW);
				break;
			default:
				if (!hero.isDead()) {
					hero.kill(game.game);
				}
				game.call("ReviveHero", hero, x(i), y(i), false);
				break;
			}
		}

		/** What the heroes are that their twins are not. */
		Map<String, String> left(final ContinuedGame game) {
			final Map<String, String> left = new TreeMap<>();
			for (int i = 0; i < this.skills.size(); i++) {
				final CUnit hero = game.game.getUnit(this.heroes[i]);
				final CUnit twin = game.game.getUnit(this.twins[i]);
				final StringBuilder text = new StringBuilder();
				if ((hero == null) || hero.isDead()) {
					text.append("is gone");
				}
				else {
					final Map<String, String> state = state(hero);
					final Map<String, String> usual = state(twin);
					usual.forEach((key, value) -> {
						if (!value.equals(String.valueOf(state.get(key))) && !key.matches(NOT_OF_SKILLS)) {
							text.append(key).append(' ').append(value).append(" -> ").append(state.get(key)).append("; ");
						}
					});
				}
				if (text.length() > 0) {
					left.put(this.skills.get(i), text + " after " + Arrays.toString(this.acts[i]));
				}
			}
			return left;
		}
	}

	private static List<String> skills() throws IOException {
		final List<String> ids = new ArrayList<>(BuiltInSpells.codes());
		ids.addAll(BehaviorSpells.KINDS.keySet());
		ids.removeIf(id -> !id.matches("A[HEOUN][a-z][a-z0-9]") || BehaviorSpells.FORMS.contains(id));
		return ids;
	}

	private static String faults(final List<String> skills, final int seed, final boolean saved) throws IOException {
		final Told story = new Told(skills, seed);
		final StringBuilder text = new StringBuilder();
		try {
			final ContinuedGame game = new ContinuedGame(story);
			game.playTo(END);
			story.left(game).forEach((skill, what) -> text.append(skill).append(' ').append(seed).append(": ").append(what).append('\n'));
			game.close();
			if (saved) {
				final String differences = ContinuedGame.differencesSavedAt(story, END, 16, 43, 80, 117, 150, 182, TAKEN + 3);
				if (!differences.isEmpty()) {
					text.append(skills).append(' ').append(seed).append(": ").append(differences);
				}
			}
		}
		catch (final RuntimeException | StackOverflowError exc) {
			text.append(skills).append(' ').append(seed).append(": ").append(exc);
			Arrays.stream(exc.getStackTrace()).limit(6).forEach(at -> text.append(" < ").append(at));
			text.append('\n');
		}
		return text.toString();
	}

	@Test
	void whateverHappensToTheSkillsOfAHeroNothingIsLeftOfThem() throws IOException {
		final boolean all = "all".equals(System.getenv("BEHAVIOR_CASES"));
		final String before = System.setProperty(STRICT, "true");
		final StringBuilder found = new StringBuilder();
		try {
			final List<String> skills = skills();
			for (int seed = 0; seed < (all ? 12 : 2); seed++) {
				for (int from = 0; from < skills.size(); from += SLOTS) {
					found.append(faults(skills.subList(from, Math.min(from + SLOTS, skills.size())), seed, all || (((from / SLOTS) % 3) == seed)));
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
		assertEquals("", found.toString());
	}
}
