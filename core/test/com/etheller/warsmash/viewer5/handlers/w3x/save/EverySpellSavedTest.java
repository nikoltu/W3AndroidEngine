package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.CAutocastAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.SingleOrderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStun;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * Every spell of the engine and of the behaviour files at its lowest and highest level, on autocast and from an item,
 * while something happens to its caster or its target: the game goes on the same from saves before, in and after the
 * cast, and in its replay. One case in several is played; the environment variable BEHAVIOR_CASES=all plays them all,
 * ODD_ONLY those whose name matches it, and ODD_LIST names a file that gets the spells that cannot be used that way.
 */
class EverySpellSavedTest {
	private static final int ORDERED = 60;
	private static final int END = 240;
	private static final int SLOTS = 8;
	/** While it turns, in the casting time, right after the effect and while missiles, channels and buffs last. */
	private static final int[] MOMENTS = { 1, 7, 14, 30 };
	private static final int[] SAVED = { 61, 66, 71, 75, 82, 91, 102, 134 };

	enum Way {
		LOWEST, HIGHEST, AUTOCAST, ITEM
	}

	enum What {
		NOTHING, KILLED, REMOVED, ABOARD, GIVEN_AWAY, OTHER_TYPE, STUNNED, ORDERED_AWAY, HIDDEN
	}

	static final class Case {
		final String id;
		final Way way;
		final What what;
		final boolean onCaster;
		final int moment;

		Case(final String id, final Way way, final What what, final boolean onCaster, final int moment) {
			this.id = id;
			this.way = way;
			this.what = what;
			this.onCaster = onCaster;
			this.moment = moment;
		}

		@Override
		public String toString() {
			return this.id + " " + this.way + " " + (this.onCaster ? "CASTER " : "TARGET ") + this.what + " " + this.moment;
		}
	}

	static final class Told extends BehaviorSpells {
		private final List<Case> cases;
		private final int[][] handles = new int[SLOTS][];
		private final CItem[] items = new CItem[SLOTS];
		/** Why a case has no order, or null. */
		final String[] refused = new String[SLOTS];

		Told(final List<Case> cases) {
			super(cases.stream().map(one -> one.id).sorted().toArray(String[]::new));
			this.cases = cases;
		}

		private static float x(final int i) {
			return 500 + ((i % 4) * 950);
		}

		private static float y(final int i) {
			return 500 + ((i / 4) * 1200);
		}

		@Override
		String script() {
			return "native SetUnitAbilityLevel takes unit u, integer i, integer l returns integer\n"
					+ "native UnitAddItem takes unit u, item i returns boolean\n"
					+ "function main takes nothing returns nothing\nendfunction\n";
		}

		@Override
		String units() {
			final StringBuilder text = new StringBuilder(super.units());
			text.append(type(BuiltInSpells.UNDEAD, "type=undead,summoned", "race=undead"));
			for (int i = 0; i < this.cases.size(); i++) {
				final Case one = this.cases.get(i);
				final String list = one.way == Way.ITEM ? "AInv" : one.id + (one.id.matches("Adev|ACdv") ? ",Advc" : "");
				text.append(type((one.way == Way.ITEM ? "Vc0" : "vc0") + i, "abilList=" + list, "acquire=0", "propWin=180", "castpt=0.2",
						"castbsw=0.2", one.way == Way.ITEM ? "STR=22\nAGI=13\nINT=17\nPrimary=STR\nPropernames=First\nnameCount=1" : ""));
			}
			return text.toString();
		}

		@Override
		String items() {
			final StringBuilder text = new StringBuilder();
			for (int i = 0; i < this.cases.size(); i++) {
				text.append("[xj0" + i + "]\nHP=75\ndroppable=1\nusable=1\nclass=Charged\nuses=2\nperishable=1\nabilList="
						+ this.cases.get(i).id + "\n");
			}
			return text.toString();
		}

		@Override
		String destructables() {
			return super.destructables() + "[xt01]\nHP=50\ntargType=tree\npathTex=own4\n";
		}

		@Override
		String abilities() {
			final StringBuilder text = new StringBuilder(super.abilities());
			text.append("[Advc]\ncode=Advc\nlevels=1\nDataA1=1\n[AInv]\ncode=AInv\nlevels=1\nDataA1=6\nDataB1=1\nDataC1=1\nDataD1=1\nDataE1=1\n");
			for (final String id : new TreeSet<>(Arrays.asList(this.cases.stream().map(one -> one.id).toArray(String[]::new)))) {
				if (!KINDS.containsKey(id) && !id.equals("Advc") && !id.equals("AInv")) {
					text.append(twoLevels(BuiltInSpells.row(id).replace("Cast1=0", "Cast1=0.3")));
				}
			}
			return text.toString().replace("Missilespeed=900", "Missilespeed=300");
		}

		/** The second level lasts longer, reaches further, costs more and has twice the numbers. */
		static String twoLevels(final String row) {
			final StringBuilder text = new StringBuilder();
			for (final String line : row.replace("levels=1", "levels=2").split("\n")) {
				text.append(line).append('\n');
				final int at = line.indexOf("1=");
				if (at > 0) {
					String value = line.substring(at + 2);
					if (line.matches("(Data[A-I]|Dur|HeroDur|Area|Cost)1=[0-9.]+")) {
						value = String.valueOf(Float.parseFloat(value) * 2);
					}
					text.append(line, 0, at).append("2=").append(value).append('\n');
				}
			}
			return text.toString();
		}

		@Override
		void placed(final ContinuedGame game) {
			for (int i = 0; i < this.cases.size(); i++) {
				game.game.createDestructable(War3ID.fromString("xt01"), x(i) + 200, y(i) - 256, 0, 1, 0);
			}
		}

		private CUnit unit(final ContinuedGame game, final int i, final int which) {
			final CUnit unit = game.game.getUnit(this.handles[i][which]);
			return (unit == null) || unit.isRemovedFromGame() ? null : unit;
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			super.before(step, game);
			for (int i = 0; i < this.cases.size(); i++) {
				final Case one = this.cases.get(i);
				if (step == 1) {
					place(game, one, i);
				}
				else if (step == 2) {
					ready(game, one, i);
				}
				else if (step == ORDERED) {
					order(game, one, i);
				}
				if (step == (ORDERED + one.moment)) {
					happen(game, one, i);
				}
				if (step == 170) {
					// Whoever is still there does something else, and those aboard come out.
					final CUnit ship = unit(game, i, 5);
					game.order(ship, "Adro", OrderIds.unloadall, x(i) + 300, y(i) + 300, false);
				}
				if (step == 195) {
					final CUnit caster = unit(game, i, 0);
					if ((caster != null) && !caster.isDead() && (caster.getPlayerIndex() == 0) && !caster.isHidden() && canWalk(caster)) {
						game.order(caster, "CAbilityMove", OrderIds.move, x(i) - 200, y(i), false);
					}
				}
			}
		}

		/** One that is rooted has no such order. */
		private static boolean canWalk(final CUnit unit) {
			return unit.getFirstAbilityOfType(CAbilityMove.class) != null;
		}

		private void place(final ContinuedGame game, final Case one, final int i) {
			final float x = x(i);
			final float y = y(i);
			final CUnit caster = game.place((one.way == Way.ITEM ? "Vc0" : "vc0") + i, 0, x, y);
			final CUnit enemy = game.place(PLAIN, 1, x + 220, y);
			final CUnit friend = game.place(PLAIN, 0, x + 100, y + 220);
			final CUnit body = game.place(PLAIN, 1, x - 120, y + 100);
			final CUnit undead = game.place(BuiltInSpells.UNDEAD, 0, x - 200, y - 100);
			final CUnit carried = one.onCaster ? caster : enemy;
			final CUnit ship = game.place(TRANSPORT, carried.getPlayerIndex(), carried.getX(), y + 100);
			this.handles[i] = new int[] { caster.getHandleId(), enemy.getHandleId(), friend.getHandleId(), body.getHandleId(),
					undead.getHandleId(), ship.getHandleId() };
			if (one.way == Way.ITEM) {
				this.items[i] = game.game.createItem(War3ID.fromString("xj0" + i), x, y);
			}
		}

		private void ready(final ContinuedGame game, final Case one, final int i) {
			unit(game, i, 3).kill(game.game);
			final CUnit caster = unit(game, i, 0);
			caster.setLife(game.game, 4000);
			caster.setMana(500);
			for (int player = 0; player < 2; player++) {
				game.game.getPlayer(player).setGold(9000);
				game.game.getPlayer(player).setLumber(9000);
			}
			for (int which = 1; which < 3; which++) {
				unit(game, i, which).setLife(game.game, 5000);
				unit(game, i, which).setMana(500);
			}
			if (one.way == Way.ITEM) {
				game.call("UnitAddItem", caster, this.items[i]);
			}
			else if (one.way == Way.HIGHEST) {
				game.call("SetUnitAbilityLevel", caster, War3ID.fromString(one.id).getValue(), 2);
			}
		}

		private void order(final ContinuedGame game, final Case one, final int i) {
			final CUnit caster = unit(game, i, 0);
			final CWidget[] targets = { unit(game, i, 1), unit(game, i, 2), caster, unit(game, i, 3), unit(game, i, 4), unit(game, i, 5),
					game.game.getDestructables().get(i) };
			this.refused[i] = null;
			if (one.way == Way.ITEM) {
				final CAbilityInventory inventory = caster.getInventoryData();
				final int slot = inventory == null ? -1 : inventory.getSlot(this.items[i]);
				this.refused[i] = slot < 0 ? "not held"
						: BuiltInSpells.orderAt(game, caster, inventory, OrderIds.itemuse00 + slot, x(i) + 220, y(i), targets);
				return;
			}
			final CAbility ability = ability(caster, one.id);
			if (one.way == Way.AUTOCAST) {
				final int on = ability instanceof CAutocastAbility
						? (Integer) TestObjects.call(ability, "getAutoCastOnOrderId", new Class<?>[0]) : 0;
				if (on == 0) {
					this.refused[i] = "no autocast";
					return;
				}
				game.order(caster, one.id, on, false);
				game.order(caster, "CAbilityAttack", OrderIds.attack, targets[0].getHandleId(), false);
				return;
			}
			if (ability instanceof AbilityBuilderActiveAbility) {
				this.refused[i] = BuiltInSpells.orderAt(game, caster, ability, ((AbilityBuilderActiveAbility) ability).getUICastOrderId(),
						x(i) + 220, y(i), targets);
			}
			else if (ability instanceof SingleOrderAbility) {
				this.refused[i] = BuiltInSpells.orderAt(game, caster, ability, ((SingleOrderAbility) ability).getBaseOrderId(),
						x(i) + 220, y(i), targets);
			}
			else {
				this.refused[i] = "no single order";
			}
		}

		private void happen(final ContinuedGame game, final Case one, final int i) {
			final CUnit unit = unit(game, i, one.onCaster ? 0 : 1);
			if ((unit == null) || unit.isDead()) {
				return;
			}
			switch (one.what) {
			case KILLED:
				unit.kill(game.game);
				break;
			case REMOVED:
				game.game.removeUnit(unit);
				break;
			case ABOARD:
				if (unit(game, i, 5) != null) {
					game.order(unit(game, i, 5), "Aloa", OrderIds.load, unit.getHandleId(), false);
				}
				break;
			case GIVEN_AWAY:
				unit.changeOwner(game.game, 1 - unit.getPlayerIndex(), true);
				break;
			case OTHER_TYPE:
				unit.setTypeId(game.game, War3ID.fromString(OTHER_TYPE), true);
				break;
			case STUNNED:
				unit.add(game.game, new CBuffStun(game.game.getHandleIdAllocator().createId(), War3ID.fromString("BPSE"), 1));
				break;
			case ORDERED_AWAY:
				if (canWalk(unit) && (unit.getPlayerIndex() == (one.onCaster ? 0 : 1))) {
					game.order(unit, "CAbilityMove", OrderIds.move, x(i) - 200, y(i) + 200, false);
				}
				break;
			case HIDDEN:
				unit.setHidden(true);
				game.game.unitHiddenByScript(unit);
				break;
			default:
				break;
			}
		}
	}

	private static String faults(final List<Case> cases) {
		try {
			return ContinuedGame.differencesSavedAt(new Told(cases), END, SAVED);
		}
		catch (final IOException | RuntimeException | StackOverflowError | AssertionError exc) {
			final StringBuilder text = new StringBuilder("threw " + exc);
			for (Throwable cause = exc; cause != null; cause = cause.getCause()) {
				text.append(" / ").append(cause.getClass().getSimpleName());
				Arrays.stream(cause.getStackTrace()).limit(6).forEach(at -> text.append(" < ").append(at));
			}
			return text.append('\n').toString();
		}
	}

	/** The spells that can be used that way. */
	private static List<String> usable(final List<String> ids, final Way way, final StringBuilder unused) throws IOException {
		final List<String> usable = new ArrayList<>();
		for (int from = 0; from < ids.size(); from += SLOTS) {
			final List<Case> cases = new ArrayList<>();
			ids.subList(from, Math.min(from + SLOTS, ids.size())).forEach(id -> cases.add(new Case(id, way, What.NOTHING, true, 1)));
			final Told told = new Told(cases);
			final ContinuedGame game = new ContinuedGame(told);
			game.playTo(ORDERED + 1);
			game.close();
			for (int i = 0; i < cases.size(); i++) {
				if (told.refused[i] == null) {
					usable.add(cases.get(i).id);
				}
				else {
					unused.append(cases.get(i).id).append(' ').append(way).append(": ").append(told.refused[i]).append('\n');
				}
			}
		}
		return usable;
	}

	private static List<String> ids() throws IOException {
		final List<String> ids = new ArrayList<>(BuiltInSpells.codes());
		ids.addAll(BehaviorSpells.KINDS.keySet());
		// What the others need: the bag for the items and the hold for what is devoured.
		ids.removeAll(List.of("AInv", "Advc"));
		return ids;
	}

	private static String played(final int apart) throws IOException {
		final String only = System.getenv("ODD_ONLY");
		final boolean all = (only != null) || "all".equals(System.getenv("BEHAVIOR_CASES"));
		final StringBuilder unused = new StringBuilder();
		final List<Case> wanted = new ArrayList<>();
		int number = 0;
		for (final Way way : Way.values()) {
			for (final String id : usable(ids(), way, unused)) {
				for (final What what : What.values()) {
					for (final boolean onCaster : what == What.NOTHING ? new boolean[] { true } : new boolean[] { true, false }) {
						for (final int moment : what == What.NOTHING ? new int[] { 1 } : MOMENTS) {
							final Case one = new Case(id, way, what, onCaster, moment);
							if ((only == null ? all || ((number++ % apart) == 0) : one.toString().matches(only))) {
								wanted.add(one);
							}
						}
					}
				}
			}
		}
		if (System.getenv("ODD_LIST") != null) {
			Files.writeString(Path.of(System.getenv("ODD_LIST")), unused + "cases " + wanted.size());
		}
		final StringBuilder found = new StringBuilder();
		final String[] part = System.getProperty("odd.part", "0/1").split("/");
		for (int from = Integer.parseInt(part[0]) * SLOTS; from < wanted.size(); from += SLOTS * Integer.parseInt(part[1])) {
			final List<Case> cases = wanted.subList(from, Math.min(from + SLOTS, wanted.size()));
			if (!faults(cases).isEmpty()) {
				final int before = found.length();
				for (final Case one : cases) {
					final String own = faults(Arrays.asList(one));
					if (!own.isEmpty()) {
						found.append(one).append(": ").append(own);
					}
				}
				if (found.length() == before) {
					found.append("only together ").append(cases).append(": ").append(faults(cases));
				}
			}
		}
		return found.toString();
	}

	/** The part of all cases that the property odd.part names, as 0/3. */
	public static void main(final String[] args) throws IOException {
		System.out.println("FOUND\n" + played(1) + "END");
		System.exit(0);
	}

	@Test
	void everySpellGoesOnTheSameAfterALoad() throws IOException {
		assertEquals("", played(61));
	}

	@Test
	void theReplayOfSuchSpellsIsTheSame() throws IOException {
		final StringBuilder unused = new StringBuilder();
		final List<Case> cases = new ArrayList<>();
		for (final Way way : Way.values()) {
			final List<String> ids = usable(ids(), way, unused);
			for (int i = 0; i < SLOTS; i++) {
				cases.add(new Case(ids.get((i * ids.size()) / SLOTS), way, What.values()[i + 1], (i % 2) == 0, MOMENTS[i % MOMENTS.length]));
			}
		}
		for (int from = 0; from < cases.size(); from += SLOTS) {
			ReplayedGameTest.playsTheSame(new Told(cases.subList(from, from + SLOTS)), END);
		}
	}
}
