package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.CAutocastAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.SingleOrderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStun;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * Spells that often meet in played maps: two casters who channel on one place, summoned units that summon, transports
 * and teleports, orders given to an invisible unit, and hero attacks together with the orbs a hero carries.
 */
class SpellsMeetTest {
	private static final int ORDERED = 60;
	private static final int END = 330;

	private abstract static class Met extends BehaviorSpells {
		private final String[] spells;
		final Map<String, Integer> handles = new TreeMap<>();

		Met(final String... spells) {
			super(spells);
			this.spells = spells;
		}

		@Override
		String abilities() {
			final StringBuilder text = new StringBuilder(super.abilities());
			for (final String id : this.spells) {
				if (!KINDS.containsKey(id)) {
					text.append(BuiltInSpells.row(id));
				}
			}
			return text.append("[AInv]\ncode=AInv\nlevels=1\nDataA1=6\nDataB1=1\nDataC1=1\nDataD1=1\nDataE1=1\n").toString();
		}

		void place(final ContinuedGame game, final String name, final String type, final int player, final float x, final float y) {
			this.handles.put(name, game.place(type, player, x, y).getHandleId());
		}

		abstract String result(ContinuedGame game);

		CUnit unit(final ContinuedGame game, final String name) {
			final CUnit unit = game.game.getUnit(this.handles.get(name));
			return (unit == null) || unit.isRemovedFromGame() || unit.isDead() ? null : unit;
		}

		/** Orders the spell at the point if it takes one, else at the unit or at nothing. */
		String cast(final ContinuedGame game, final String caster, final String id, final float x, final float y, final CUnit... targets) {
			final CUnit unit = unit(game, caster);
			final CAbility ability = ability(unit, id);
			return BuiltInSpells.orderAt(game, unit, ability, ability instanceof AbilityBuilderActiveAbility
					? ((AbilityBuilderActiveAbility) ability).getUICastOrderId() : ((SingleOrderAbility) ability).getBaseOrderId(), x, y, targets);
		}

		static String hero(final String id, final String... more) {
			return type(id, "STR=22", "AGI=13", "INT=17", "Primary=STR", "Propernames=First", "nameCount=1", "propWin=180", String.join("\n", more));
		}
	}

	private static final int[] SAVED = { 62, 70, 81, 95, 130 };

	/** Two who channel the same spell on one place; something happens to the second. */
	private static final class Channels extends Met {
		private final String id;
		private final String what;
		private String refused;

		Channels(final String id, final String what) {
			super(id);
			this.id = id;
			this.what = what;
		}

		@Override
		String units() {
			return super.units() + type("vc01", "abilList=" + this.id, "acquire=0", "propWin=180") + type("vt01", "acquire=0", "weapsOn=0", "HP=9000", "regenHP=0");
		}

		@Override
		String abilities() {
			return super.abilities().replaceAll("Dur1=\\d+", "Dur1=6");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				place(game, "first", "vc01", 0, 1000, 1000);
				place(game, "second", "vc01", 0, 1000, 1400);
				for (int i = 0; i < 4; i++) {
					place(game, "foe" + i, "vt01", 2, 1350 + (100 * (i % 2)), 1150 + (100 * (i / 2)));
				}
			}
			else if (step == ORDERED) {
				this.refused = cast(game, "first", this.id, 1400, 1200, unit(game, "foe0"));
				if (!this.what.equals("ALONE")) {
					cast(game, "second", this.id, 1400, 1200, unit(game, "foe0"));
				}
			}
			else if (step == (ORDERED + 30)) {
				final CUnit second = unit(game, "second");
				switch (this.what) {
				case "STUNNED":
					second.add(game.game, new CBuffStun(game.game.getHandleIdAllocator().createId(), War3ID.fromString("BPSE"), 1));
					break;
				case "MOVED":
					game.order(second, "CAbilityMove", OrderIds.move, 600, 1500, false);
					break;
				default:
					happen(game, second, this.what);
					break;
				}
			}
		}

		@Override
		String result(final ContinuedGame game) {
			float damage = 0;
			for (int i = 0; i < 4; i++) {
				final CUnit foe = game.game.getUnit(this.handles.get("foe" + i));
				damage += 9000 - foe.getLife();
				assertEquals(List.of(), LifeWorld.buffs(foe), this.id + " " + this.what);
			}
			return this.refused != null ? this.refused : String.valueOf(damage);
		}
	}

	/** A summoner whose unit summons as well; something happens to the unit in the middle. */
	private static final class Summons extends Met {
		private final String what;

		Summons(final String what) {
			super("Amim");
			this.what = what;
		}

		@Override
		String units() {
			return super.units() + type("vc01", "abilList=Aw01", "propWin=180", "acquire=0") + type("vs01", "abilList=Aw02", "propWin=180", "acquire=0")
					+ type("vs02", "abilList=Aw03", "propWin=180", "acquire=0") + type("vs03", "acquire=0");
		}

		@Override
		String abilities() {
			final StringBuilder text = new StringBuilder(super.abilities());
			for (int i = 1; i <= 3; i++) {
				text.append(BuiltInSpells.row("AHwe").replace("[AHwe]", "[Aw0" + i + "]").replace("UnitID1=x001", "UnitID1=vs0" + i)
						.replaceAll("Dur1=\\d+", "Dur1=6"));
			}
			return text.toString();
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				place(game, "first", "vc01", 0, 1000, 1000);
			}
			else if (step == ORDERED) {
				cast(game, "first", "Aw01", 1100, 1000);
			}
			else if (step == (ORDERED + 25)) {
				summon(game, "vs01", "Aw02");
			}
			else if (step == (ORDERED + 50)) {
				summon(game, "vs02", "Aw03");
			}
			else if (step == (ORDERED + 60)) {
				for (final CUnit unit : new ArrayList<>(game.game.getUnits())) {
					if (unit.getTypeId().toString().equals("vs01") && !unit.isDead()) {
						happen(game, unit, this.what);
					}
				}
			}
		}

		private void summon(final ContinuedGame game, final String type, final String id) {
			for (final CUnit unit : new ArrayList<>(game.game.getUnits())) {
				if (unit.getTypeId().toString().equals(type)) {
					this.handles.put(type, unit.getHandleId());
					cast(game, type, id, unit.getX() + 100, unit.getY());
				}
			}
		}

		@Override
		String result(final ContinuedGame game) {
			final StringBuilder text = new StringBuilder();
			for (final CUnit unit : game.game.getUnits()) {
				if (!unit.isDead()) {
					text.append(unit.getTypeId()).append(unit.getPlayerIndex()).append(' ');
				}
			}
			return text.toString();
		}
	}

	private static void happen(final ContinuedGame game, final CUnit unit, final String what) {
		switch (what) {
		case "KILLED":
			unit.kill(game.game);
			break;
		case "REMOVED":
			game.game.removeUnit(unit);
			break;
		case "GIVEN":
			unit.changeOwner(game.game, 1, true);
			break;
		default:
			break;
		}
	}

	/** A Mass Teleport that takes a transport along, while units go aboard, are aboard or come out. */
	private static final class Ships extends Met {
		private final String what;
		private String refused;

		Ships(final String what) {
			super("AHmt");
			this.what = what;
		}

		@Override
		String units() {
			return super.units() + type("vc01", "abilList=AHmt", "propWin=180", "acquire=0");
		}

		@Override
		String abilities() {
			return super.abilities().replaceAll("(\\[AHmt\\]\\ncode=AHmt\\nlevels=1\\n)DataA1=1\\nDataB1=1", "$1DataA1=9\nDataB1=1").replace("Rng1=600", "Rng1=9000");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				place(game, "first", "vc01", 0, 1000, 1000);
				place(game, "ship", TRANSPORT, 0, 1100, 1100);
				place(game, "one", PLAIN, 0, 1100, 900);
				place(game, "two", PLAIN, 0, 1000, 1150);
				place(game, "hall", BUILDING, 0, 3000, 3000);
				place(game, "goal", PLAIN, 0, 3000, 2700);
				place(game, "far", TRANSPORT, 0, 3100, 2700);
			}
			if (step == (this.what.equals("ABOARD") || this.what.equals("OUT") ? 20 : this.what.equals("BOARDING") ? 78 : -1)) {
				game.order(unit(game, "ship"), "Aloa", OrderIds.load, unit(game, "one").getHandleId(), false);
				game.order(unit(game, "ship"), "Aloa", OrderIds.load, unit(game, "two").getHandleId(), true);
			}
			if ((step == 70) && this.what.equals("GOAL_BOARDS")) {
				game.order(unit(game, "far"), "Aloa", OrderIds.load, unit(game, "goal").getHandleId(), false);
			}
			if ((step == 70) && this.what.equals("CASTER_BOARDS")) {
				game.order(unit(game, "ship"), "Aloa", OrderIds.load, unit(game, "first").getHandleId(), false);
			}
			if ((step == 79) && this.what.equals("OUT")) {
				game.order(unit(game, "ship"), "Adro", OrderIds.unloadall, 1100, 1100, false);
			}
			if (step == ORDERED) {
				this.refused = cast(game, "first", "AHmt", 3000, 2700, unit(game, "goal"));
			}
			if (step == 180) {
				for (final String ship : new String[] { "ship", "far" }) {
					final CUnit unit = unit(game, ship);
					game.order(unit, "Adro", OrderIds.unloadall, unit.getX(), unit.getY(), false);
				}
			}
		}

		@Override
		String result(final ContinuedGame game) {
			assertEquals(null, this.refused);
			final StringBuilder text = new StringBuilder();
			for (final String name : new String[] { "first", "ship", "one", "two", "goal", "far" }) {
				final CUnit unit = unit(game, name);
				text.append(name + (unit == null ? " gone" : (unit.isLoaded() ? " aboard" : "") + (unit.isHidden() ? " hidden" : "") + (unit.getX() > 2000 ? " there " : " here ")));
			}
			return text.toString();
		}
	}

	/** An order given to a unit that a spell made invisible. */
	private static final class Unseen extends Met {
		private final String what;
		private final StringBuilder seen = new StringBuilder();

		Unseen(final String what) {
			super("Aivs", "AHtb", "AHwe");
			this.what = what;
		}

		@Override
		String units() {
			return super.units() + type("vc01", "abilList=Aivs", "propWin=180", "acquire=0") + hero("Vc02", "abilList=AInv,AHtb,AHwe", "acquire=600");
		}

		@Override
		String items() {
			return "[xj01]\nHP=75\ndroppable=1\nclass=Permanent\n";
		}

		@Override
		String abilities() {
			return super.abilities().replaceAll("Dur(\\d)=\\d+", "Dur$1=12").replaceAll("HeroDur(\\d)=\\d+", "HeroDur$1=12");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				place(game, "first", "vc01", 0, 1000, 1000);
				place(game, "hero", "Vc02", 0, 1200, 1000);
				place(game, "friend", PLAIN, 0, 1200, 1500);
				place(game, "foe", PLAIN, 1, 1700, 1000);
				place(game, "ship", TRANSPORT, 0, 1200, 700);
				final CItem item = game.game.createItem(War3ID.fromString("xj01"), 1300, 1250);
				this.handles.put("item", item.getHandleId());
			}
			else if (step == ORDERED) {
				cast(game, "first", "Aivs", 0, 0, unit(game, "hero"));
			}
			else if (step == 100) {
				final CUnit hero = unit(game, "hero");
				switch (this.what) {
				case "ATTACK":
					game.order(hero, "CAbilityAttack", OrderIds.attack, unit(game, "foe").getHandleId(), false);
					break;
				case "ATTACK_MOVE":
					game.order(hero, "CAbilityAttack", OrderIds.attack, 2000, 1000, false);
					break;
				case "MOVE":
					game.order(hero, "CAbilityMove", OrderIds.move, 1200, 1300, false);
					break;
				case "FOLLOW":
					game.order(hero, "CAbilityMove", OrderIds.move, unit(game, "friend").getHandleId(), false);
					break;
				case "PATROL":
					game.order(hero, "CAbilityMove", OrderIds.patrol, 1200, 1300, false);
					break;
				case "HOLD":
					game.order(hero, "CAbilityMove", OrderIds.holdposition, false);
					break;
				case "STOP":
					game.order(hero, "CAbilityMove", OrderIds.stop, false);
					break;
				case "BOLT":
					cast(game, "hero", "AHtb", 0, 0, unit(game, "foe"));
					break;
				case "SUMMON":
					cast(game, "hero", "AHwe", 0, 0);
					break;
				case "PICK_UP":
					game.order(hero, "AInv", OrderIds.getitem, this.handles.get("item"), false);
					break;
				case "BOARD":
					game.order(unit(game, "ship"), "Aloa", OrderIds.load, hero.getHandleId(), false);
					break;
				default:
					break;
				}
			}
			if ((step > 80) && (step < 200) && (step % 20 == 0)) {
				this.seen.append(isUnseen(unit(game, "hero")) ? '-' : '!');
			}
		}

		private static boolean isUnseen(final CUnit unit) {
			return (unit != null) && LifeWorld.buffs(unit).stream().anyMatch(buff -> buff.getAlias().toString().equals("Bivs"));
		}

		@Override
		String result(final ContinuedGame game) {
			final CUnit hero = unit(game, "hero");
			assertEquals(this.what.equals("BOARD"), hero.isLoaded());
			return this.seen.toString();
		}
	}

	/** A hero whose attack skill is switched on and who carries an orb. */
	private static final class Orbs extends Met {
		private final String skill;
		private final String orb;

		Orbs(final String skill, final String orb) {
			super(skill, orb);
			this.skill = skill;
			this.orb = orb;
		}

		@Override
		String script() {
			return "native UnitAddItem takes unit u, item i returns boolean\nnative UnitRemoveItem takes unit u, item i returns nothing\n"
					+ "function main takes nothing returns nothing\nendfunction\n";
		}

		@Override
		String units() {
			return super.units() + hero("Vc01", "abilList=AInv," + this.skill, "acquire=600", "weapTp1=missile", "rangeN1=600", "Missilespeed=900", "regenMana=0")
					+ type("vt01", "acquire=0", "weapsOn=0", "HP=9000", "regenHP=0");
		}

		@Override
		String items() {
			return "[xj01]\nHP=75\ndroppable=1\nclass=Permanent\nabilList=" + this.orb + "\n";
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				place(game, "hero", "Vc01", 0, 1000, 1000);
				place(game, "foe", "vt01", 1, 1300, 1000);
				place(game, "other", "vt01", 1, 1350, 1100);
				final CItem item = game.game.createItem(War3ID.fromString("xj01"), 1000, 1000);
				this.handles.put("item", item.getHandleId());
				game.call("UnitAddItem", unit(game, "hero"), item);
			}
			else if (step == 5) {
				final CAbility ability = ability(unit(game, "hero"), this.skill);
				if (ability instanceof CAutocastAbility) {
					game.order(unit(game, "hero"), this.skill, (Integer) TestObjects.call(ability, "getAutoCastOnOrderId", new Class<?>[0]), false);
				}
				game.order(unit(game, "hero"), "CAbilityAttack", OrderIds.attack, unit(game, "foe").getHandleId(), false);
			}
			else if (step == 200) {
				game.call("UnitRemoveItem", unit(game, "hero"), game.game.getItems().get(0));
			}
			else if (step == 260) {
				game.order(unit(game, "hero"), "CAbilityMove", OrderIds.stop, false);
				game.order(unit(game, "hero"), "CAbilityMove", OrderIds.move, 600, 1000, false);
			}
		}

		@Override
		String result(final ContinuedGame game) {
			final CUnit foe = unit(game, "foe");
			final CUnit other = unit(game, "other");
			return Math.round(9000 - foe.getLife()) + " " + Math.round(9000 - other.getLife()) + " " + Math.round(unit(game, "hero").getMana());
		}
	}

	private static String played(final Met story, final int end) throws IOException {
		final ContinuedGame game = new ContinuedGame(story);
		game.playTo(end);
		final String result = story.result(game);
		game.close();
		return result;
	}

	@Test
	void aChannelDoesItsWholeWorkWhateverBecomesOfAnotherOnItsPlace() throws IOException {
		for (final String id : new String[] { "AHbz", "ANrf", "AEtq", "AUdd", "AEsf", "ANmo", "ANvc", "AOeq", "Aclf", "AOvd", "ANcs", "ANst" }) {
			final float alone = Float.parseFloat(played(new Channels(id, "ALONE"), END));
			for (final String what : new String[] { "NOTHING", "KILLED", "REMOVED", "GIVEN", "STUNNED", "MOVED" }) {
				final Channels story = new Channels(id, what);
				final float both = Float.parseFloat(played(story, END));
				assertTrue(both >= alone, id + " " + what + " " + alone + " " + both);
				assertEquals("", ContinuedGame.differencesSavedAt(story, END, 62, 81, 95), id + " " + what);
			}
		}
	}

	@Test
	void summonedSummonersAndTheirUnitsLastEachItsOwnTime() throws IOException {
		final Map<String, String> left = Map.of("NOTHING", "vs010 vs020 vs030 ", "KILLED", "vs020 vs030 ", "REMOVED", "vs020 vs030 ", "GIVEN", "vs011 vs020 vs030 ");
		for (final String what : new TreeMap<>(left).keySet()) {
			final Summons story = new Summons(what);
			assertEquals("vc010 " + left.get(what), played(story, 140), what);
			assertEquals("vc010 vs020 vs030 ", played(story, 200), what);
			assertEquals("vc010 vs030 ", played(story, 222), what);
			assertEquals("vc010 ", played(story, 260), what);
			assertEquals("", ContinuedGame.differencesSavedAt(story, 260, 75, 90, 115, 122, 150, 205), what);
		}
	}

	@Test
	void aTeleportedTransportTakesItsPassengersAlong() throws IOException {
		for (final String what : new String[] { "NOTHING", "ABOARD", "BOARDING", "OUT", "GOAL_BOARDS", "CASTER_BOARDS" }) {
			final Ships story = new Ships(what);
			// A caster that is taken aboard ends its spell.
			final String place = what.equals("CASTER_BOARDS") ? " here " : " there ";
			assertEquals("first" + place + "ship" + place + "one" + place + "two" + place + "goal there far there ", played(story, 260), what);
			assertEquals("", ContinuedGame.differencesSavedAt(story, 260, 62, 71, 77, 81, 95, 185), what);
		}
	}

	@Test
	void ordersThatHarmOrCastEndTheInvisibilityAndNoOthers() throws IOException {
		for (final String what : new String[] { "NOTHING", "MOVE", "FOLLOW", "PATROL", "HOLD", "STOP", "PICK_UP", "BOARD", "ATTACK", "BOLT", "SUMMON" }) {
			final Unseen story = new Unseen(what);
			final boolean ends = List.of("ATTACK", "BOLT", "SUMMON").contains(what);
			assertEquals(ends ? "-!!!!" : "-----", played(story, 220), what);
			assertEquals("", ContinuedGame.differencesSavedAt(story, 220, 75, 101, 110, 125), what);
		}
	}

	@Test
	void anAttackSkillAndAnOrbGoOnTheSameAfterALoad() throws IOException {
		final Map<String, String> results = new TreeMap<>();
		int number = 0;
		for (final String skill : new String[] { "Amim", "AHca", "AHfa", "ANba", "AEpa", "ANia", "ANca", "AHbh", "AOcr", "ANic", "Afbk" }) {
			for (final String orb : new String[] { "Amim", "AIfb", "AIsb", "AIlb", "AIcb", "AIpb", "AIob", "AIva" }) {
				final Orbs story = new Orbs(skill, orb);
				results.put(skill + " " + orb, played(story, 300));
				if ((number++ % 3) == 0) {
					assertEquals("", ContinuedGame.differencesSavedAt(story, 300, 20, 47, 90, 205), skill + " " + orb);
				}
			}
		}
		for (final String skill : new String[] { "AHca", "AHfa", "ANba", "AEpa", "ANia" }) {
			for (final String orb : new String[] { "AIfb", "AIsb", "AIlb", "AIcb", "AIpb", "AIob" }) {
				// The arrow of the skill takes the place of what the orb does at a hit; its bonus damage stays.
				final String[] both = results.get(skill + " " + orb).split(" ");
				final String[] alone = results.get(skill + " Amim").split(" ");
				assertTrue(Integer.parseInt(both[0]) > Integer.parseInt(alone[0]), skill + " " + orb);
				assertEquals("0", both[1], skill + " " + orb);
				assertEquals(alone[2], both[2], skill + " " + orb);
			}
		}
	}
}
