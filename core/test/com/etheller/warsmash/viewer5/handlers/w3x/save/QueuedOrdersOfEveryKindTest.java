package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStun;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ResourceType;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandErrorListener;

/**
 * Orders given with the queue key, of every kind behind every other: each begins in its turn, once, at its own cost, and
 * what cannot begin any more leaves the turn to the next.
 */
class QueuedOrdersOfEveryKindTest {
	private static final int FIRST = 5;

	enum Kind {
		MOVE, ATTACK, ATTACK_MOVE, PATROL, HOLD, STOP, ON_UNIT, ON_POINT, ON_NOTHING, ITEM, GIVE, DROP,
		PICK_UP, BUILD, REPAIR, HARVEST, RETURN, BOARD, AUTOCAST;
	}

	/** With -Dwarsmash.queues=2000 in JAVA_TOOL_OPTIONS as many. */
	private static final int GAMES = Integer.getInteger("warsmash.queues", 60);

	private static final class Scene extends ContinuedGame.Story {
		private static final String BUILDING = "\nisbldg=1\ndefType=fort\ncollision=72\nsight=900\nnsight=900\n"
				+ "targType=structure\ntype=mechanical\npathTex=own4\nHP=900\nrace=human\npreventPlace=unbuildable\ndeath=2\n";

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		private static String hero(final String id) {
			return "[" + id + "]\n" + OldSaveWorld.FIGHTER
					+ "\nrace=human\nacquire=0\nregenHP=0\nHP=900\nSTR=22\nAGI=13\nINT=0\nPrimary=STR\nmanaN=500\nmana0=500\n"
					+ "cargoSize=1\nBuilds=x0b1\nabilList=Aslo,Asl2,Abli,Atcl,Arep,Ahar,AInv\n";
		}

		@Override
		String units() {
			final String still = OldSaveWorld.FIGHTER.replace("weapsOn=1", "weapsOn=0") + "\nregenHP=0\nacquire=0\n";
			return hero("Xh01") + hero("Xh02") + "[x0e1]\n" + still + "HP=30\n[x0e2]\n"
					+ still + "HP=900\n[x0b1]" + BUILDING + "goldcost=10\nbldtm=2\nreptm=2\n[x0b2]" + BUILDING
					+ "abilList=Artn\n[x0b3]" + BUILDING + "Trains=x0t1\nResearches=Rx01\n[x0t1]\n" + still
					+ "HP=100\ngoldcost=30\nbldtm=1\nfused=0\n[x0z1]\n" + still.replace("movetp=foot", "movetp=fly")
					+ "\nmoveHeight=200\nabilList=Acar,Aloa,Adro\n";
		}

		@Override
		String upgrades() {
			return "[Rx01]\nclass=melee\nmaxlevel=3\ngoldbase=30\ngoldmod=0\nlumberbase=0\nlumbermod=0\ntimebase=2\n"
					+ "race=human\neffect1=ratx\nbase1=2\nmod1=2";
		}

		@Override
		String items() {
			return "[xi01]\nHP=75\ndroppable=1\nabilList=AIhe\nusable=1\nuses=3\n";
		}

		@Override
		String destructables() {
			return "[xt01]\nHP=5\ntargType=tree\npathTex=own4\n";
		}

		@Override
		void placed(final ContinuedGame game) {
			game.game.createDestructable(War3ID.fromString("xt01"), 1088, 1728, 0, 1, 0);
			game.game.createDestructable(War3ID.fromString("xt01"), 1088, 1344, 0, 1, 0);
		}

		@Override
		String abilities() {
			final String cargo = "targs1=ground,air,friend,player,organic,mechanical,vuln,invu\n";
			final String slow = "code=Aslo\nlevels=1\nRng1=400\nDur1=2\nHeroDur1=2\ntargs1=ground,enemy\nDataA1=0.6\n"
					+ "DataB1=0.25\nBuffID1=Bslo\n";
			return "[Aslo]\nCost1=5\n" + slow + "[Asl2]\nCost1=5000\n" + slow
					+ "[Abli]\ncode=AHfs\nlevels=1\nRng1=500\nCost1=15\nArea1=100\nDur1=1\n"
					+ "HeroDur1=1\nDataA1=1\nDataB1=1\nDataC1=1\nDataD1=1\nDataF1=9\ntargs1=ground,enemy\nBuffID1=BHfs\n"
					+ "[Atcl]\ncode=AHtc\nlevels=1\nCost1=7\nCool1=0\nArea1=50\nDur1=1\nHeroDur1=1\nDataA1=5\nDataC1=0.5\n"
					+ "DataD1=0.5\ntargs1=ground,enemy\nBuffID1=BHtc\n[Arep]\ncode=Arep\nlevels=1\nRng1=100\n"
					+ "DataA1=0.35\nDataB1=1.5\nDataC1=0.15\nDataD1=0.6\ntargs1=ground,structure,mechanical,friend,player\n"
					+ "[Ahar]\ncode=Ahar\nlevels=1\nDataA1=1\nDataB1=10\nDataC1=5\nRng1=116\nDur1=0.5\n"
					+ "targs1=ground,tree,structure\n[Artn]\ncode=Artn\nlevels=1\nDataA1=1\nDataB1=1\n"
					+ "[AInv]\ncode=AInv\nlevels=1\nDataA1=6\nDataB1=0\nDataC1=1\nDataD1=1\nDataE1=1\n"
					+ "[AIhe]\ncode=AIhe\nlevels=1\nDataA1=1\nCool1=0\n"
					+ "[Acar]\ncode=Acar\nlevels=1\nDataA1=8\nDur1=0.4\nRng1=150\n" + cargo
					+ "[Aloa]\ncode=Aloa\nlevels=1\nRng1=250\n" + cargo + "[Adro]\ncode=Adro\nlevels=1\nRng1=250\n" + cargo;
		}
	}

	private final List<String> messages = new ArrayList<>();
	private ContinuedGame game;
	private CUnit actor;
	private CUnit friend;
	private final CUnit[] weak = new CUnit[2];
	private final CUnit[] strong = new CUnit[2];
	private final CUnit[] damaged = new CUnit[2];
	private CUnit ship;
	private final CItem[] onGround = new CItem[2];
	private final CItem[] held = new CItem[2];

	private void begin() throws IOException {
		this.game = new ContinuedGame(new Scene());
		this.game.playTo(1);
		this.game.game.getPlayer(0).setGold(500);
		this.game.game.getPlayer(0).setLumber(500);
		this.actor = this.game.place("Xh01", 0, 1500, 1500);
		this.actor.setLife(this.game.game, 300);
		this.friend = this.game.place("Xh01", 0, 1500, 1250);
		for (int i = 0; i < 2; i++) {
			this.weak[i] = this.game.place("x0e1", 1, 1700, 1450 + (150 * i));
			this.strong[i] = this.game.place("x0e2", 1, 1900, 1450 + (150 * i));
			this.damaged[i] = this.game.place("x0b1", 0, 1344 + (256 * i), 1088);
			this.damaged[i].setLife(this.game.game, 800);
			this.onGround[i] = this.game.game.createItem(War3ID.fromString("xi01"), 1400 + (100 * i), 1650);
			this.held[i] = this.game.game.createItem(War3ID.fromString("xi01"), 1500, 1500);
			this.actor.getInventoryData().giveItem(this.game.game, this.actor, this.held[i], false);
		}
		this.game.place("x0b2", 0, 1088, 1088);
		this.ship = this.game.place("x0z1", 0, 1300, 1400);
		TestObjects.set(this.game.game, "commandErrorListener", Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { CommandErrorListener.class }, (proxy, method, arguments) -> {
					if (method.getName().startsWith("show") && (arguments[1] instanceof String)) {
						this.messages.add((String) arguments[1]);
					}
					return null;
				}));
		this.game.playTo(FIRST);
		this.game.said.clear();
		this.messages.clear();
	}

	private CPlayerUnitOrderExecutor player() {
		return new CPlayerUnitOrderExecutor(this.game.game, 0);
	}

	private void none(final String ability, final int order, final boolean queued) {
		player().issueImmediateOrder(this.actor.getHandleId(), ContinuedGame.ability(this.actor, ability), order, queued);
	}

	private void point(final String ability, final int order, final float x, final float y, final boolean queued) {
		player().issuePointOrder(this.actor.getHandleId(), ContinuedGame.ability(this.actor, ability), order, x, y, queued);
	}

	private void unit(final String ability, final int order, final int target, final boolean queued) {
		player().issueTargetOrder(this.actor.getHandleId(), ContinuedGame.ability(this.actor, ability), order, target, queued);
	}

	private void give(final Kind kind, final int i, final boolean queued) {
		final int a = this.actor.getHandleId();
		final int inventory = ContinuedGame.ability(this.actor, "AInv");
		switch (kind) {
		case MOVE -> point("CAbilityMove", OrderIds.move, 1600, 1550 - (100 * i), queued);
		case ATTACK -> unit("CAbilityAttack", OrderIds.attack, this.weak[i].getHandleId(), queued);
		case ATTACK_MOVE -> point("CAbilityAttack", OrderIds.attack, 1400, 1550 - (100 * i), queued);
		case PATROL -> point("CAbilityMove", OrderIds.patrol, 1400, 1550 - (100 * i), queued);
		case HOLD -> none("CAbilityMove", OrderIds.holdposition, queued);
		case STOP -> player().issueImmediateOrder(a, 0, OrderIds.stop, queued);
		case ON_UNIT -> unit("Aslo", OrderIds.slow, this.strong[i].getHandleId(), queued);
		case ON_POINT -> point("Abli", OrderIds.flamestrike, 1500, 1900 - (50 * i), queued);
		case ON_NOTHING -> none("Atcl", OrderIds.thunderclap, queued);
		case ITEM -> none("AInv", OrderIds.itemuse00 + i, queued);
		case GIVE -> player().issueDropItemAtTargetOrder(a, inventory, OrderIds.dropitem, this.held[i].getHandleId(),
				this.friend.getHandleId(), queued);
		case DROP -> player().issueDropItemAtPointOrder(a, inventory, OrderIds.dropitem, this.held[i].getHandleId(), 1500,
				1700 + (50 * i), queued);
		case PICK_UP -> unit("AInv", OrderIds.getitem, this.onGround[i].getHandleId(), queued);
		case BUILD -> point("CAbilityHumanBuild", War3ID.fromString("x0b1").getValue(), 1344 + (256 * i), 1984, queued);
		case REPAIR -> unit("Arep", OrderIds.repair, this.damaged[i].getHandleId(), queued);
		case HARVEST -> unit("Ahar", OrderIds.harvest, this.game.game.getDestructables().get(i).getHandleId(), queued);
		case RETURN -> none("Ahar", OrderIds.returnresources, queued);
		case BOARD -> unit("CAbilityMove", OrderIds.smart, this.ship.getHandleId(), queued);
		case AUTOCAST -> none("Asl2", i == 0 ? OrderIds.slowon : OrderIds.slowoff, queued);
		}
	}

	private void prepare(final Kind... kinds) {
		for (final Kind kind : kinds) {
			if (kind == Kind.RETURN) {
				this.actor.getFirstAbilityOfType(CAbilityHarvest.class).setCarriedResources(ResourceType.LUMBER, 10);
			}
		}
	}

	private List<String> events() {
		return events(this.game, this.actor.getScriptHandleId());
	}

	private static List<String> events(final ContinuedGame game, final int unit) {
		final List<String> events = new ArrayList<>();
		for (final String line : game.said) {
			if (line.contains("unit " + unit + " ")) {
				events.add(line.split("event ")[1].split(" ")[0] + ":" + line.split("order ")[1]);
			}
		}
		return events;
	}

	private void toTheEnd(final boolean queued) {
		point("CAbilityMove", OrderIds.move, 1700, 1850, queued);
	}

	/** What the player and the unit have paid: gold and mana. */
	private int[] paid() {
		return new int[] { 500 - this.game.game.getPlayer(0).getGold(),
				500 - Math.round(this.actor.getMana()) };
	}

	private void check(final String name, final List<String> expected, final int[] costs, final StringBuilder wrong) {
		final List<String> events = events();
		if (!expected.equals(events)) {
			wrong.append(name).append(": ").append(events).append(" expected ").append(expected).append('\n');
		}
		if ((costs != null) && !Arrays.equals(costs, paid())) {
			wrong.append(name).append(" paid ").append(Arrays.toString(paid())).append(" expected ")
					.append(Arrays.toString(costs)).append('\n');
		}
		if (!this.actor.getOrderQueue().isEmpty() || (Math.abs(this.actor.getX() - 1700) > 20)
				|| (Math.abs(this.actor.getY() - 1850) > 20)) {
			wrong.append(name).append(" ended at ").append(this.actor.getX()).append(',').append(this.actor.getY())
					.append(" with ").append(this.actor.getOrderQueue().size()).append(" waiting\n");
		}
	}

	/** Each kind's own events and costs, for the first and the second of its targets. */
	private void eachAlone(final Map<String, List<String>> events, final Map<String, int[]> costs) throws IOException {
		for (int i = 0; i < 2; i++) {
			for (final Kind kind : Kind.values()) {
				begin();
				prepare(kind);
				give(kind, i, false);
				this.game.playTo(FIRST + 260);
				events.put(kind + " " + i, events());
				costs.put(kind + " " + i, paid());
				this.game.close();
			}
		}
	}

	/** The unit tells of the order after a cast before the cast tells that it is over. */
	private static List<String> oneAfterTheOther(final List<List<String>> parts) {
		final List<String> all = new ArrayList<>();
		boolean afterCast = false;
		for (final List<String> part : parts) {
			final int told = all.size() - (afterCast ? 2 : 0);
			// An item handed over or dropped tells of it when it is done, not when the order begins.
			all.add(part.get(0).equals("48:0") ? all.size() : told, part.get(0));
			all.addAll(part.subList(1, part.size()));
			afterCast = part.get(part.size() - 1).equals("279:0");
		}
		return all;
	}

	private static final List<String> MOVED = List.of("39:851986");

	private static boolean isInstant(final Kind kind) {
		return (kind == Kind.ITEM) || (kind == Kind.AUTOCAST);
	}

	/** Kinds that never end by themselves, or after which the unit is in the ship. */
	private static boolean isLast(final Kind kind) {
		return (kind == Kind.PATROL) || (kind == Kind.HOLD) || (kind == Kind.BOARD);
	}

	@Test
	void everyKindRunsAfterEveryOtherOnce() throws IOException {
		final Map<String, List<String>> events = new HashMap<>();
		final Map<String, int[]> costs = new HashMap<>();
		eachAlone(events, costs);
		final StringBuilder wrong = new StringBuilder();
		for (final Kind first : Kind.values()) {
			if ((first == Kind.PATROL) || (first == Kind.BOARD)) {
				continue;
			}
			for (final Kind second : Kind.values()) {
				final boolean errand = (first == Kind.HARVEST) || (first == Kind.RETURN);
				if (isLast(second) || (errand && ((second == Kind.HARVEST) || (second == Kind.RETURN)))
						|| ((first == Kind.ON_NOTHING) && (second == Kind.ITEM))) {
					// The first errand does the second along the way; a potion ends the cast point it is used in.
					continue;
				}
				begin();
				prepare(first, second);
				give(first, 0, false);
				give(second, 1, true);
				toTheEnd(true);
				this.game.playTo(FIRST + 700);
				final List<String> one = events.get(first + " 0");
				final List<String> two = events.get(second + " 1");
				final int[] paid = costs.get(first + " 0").clone();
				for (int i = 0; i < paid.length; i++) {
					paid[i] += costs.get(second + " 1")[i];
				}
				if (isInstant(second) && !isInstant(first)) {
					// It is done at once, in the middle of the first.
					final List<String> sorted = new ArrayList<>(one);
					sorted.addAll(two);
					sorted.addAll(MOVED);
					Collections.sort(sorted);
					final List<String> told = events();
					Collections.sort(told);
					if (!sorted.equals(told)) {
						wrong.append(first).append(' ').append(second).append(": ").append(told).append(" expected ")
								.append(sorted).append('\n');
					}
					check(first + " " + second, events(), paid, wrong);
				}
				else {
					check(first + " " + second,
							first == Kind.ITEM || (second == Kind.ITEM) ? join(one, two, MOVED)
									: oneAfterTheOther(List.of(one, two, MOVED)),
							paid, wrong);
				}
				if (!this.messages.isEmpty()) {
					wrong.append(first).append(' ').append(second).append(' ').append(this.messages).append('\n');
				}
				this.game.close();
			}
		}
		assertEquals("", wrong.toString());
	}

	private static List<String> join(final List<String> one, final List<String> two, final List<String> three) {
		// The item has told that it is used before anything else begins.
		final List<String> all = new ArrayList<>(one);
		all.addAll(oneAfterTheOther(List.of(two, three)));
		if (two.get(two.size() - 1).equals("50:0")) {
			all.clear();
			all.addAll(one);
			all.addAll(two);
			all.addAll(three);
		}
		return all;
	}

	/**
	 * Of these events the order events, which a stun breaks none of. Measured on 1.29: a unit tells of its walk again when
	 * it goes on after the stun.
	 */
	private static List<String> orderEvents(final List<String> events) {
		final List<String> orders = new ArrayList<>();
		for (final String event : events) {
			if (event.matches("(38|39|40):.*") && (!event.equals(MOVED.get(0)) || orders.isEmpty()
					|| !orders.get(orders.size() - 1).equals(event))) {
				orders.add(event);
			}
		}
		return orders;
	}

	/**
	 * Three to eight orders of any kinds wait for each other, each with its events and its price, once and in their turn;
	 * also in a game saved on the way. After a stun on the way the cast it broke is over and the others still come.
	 */
	@Test
	void manyOrdersByChanceRunOnceAndInTheirTurn() throws IOException {
		final Map<String, List<String>> events = new HashMap<>();
		final Map<String, int[]> costs = new HashMap<>();
		eachAlone(events, costs);
		final StringBuilder wrong = new StringBuilder();
		for (int seed = 0; seed < GAMES; seed++) {
			final Random plan = new Random(seed);
			final List<String> orders = new ArrayList<>();
			final List<Kind> kinds = new ArrayList<>();
			for (int wanted = 3 + plan.nextInt(6); kinds.size() < wanted;) {
				final Kind kind = Kind.values()[plan.nextInt(Kind.values().length)];
				final int i = plan.nextInt(2);
				final boolean errand = (kind == Kind.HARVEST) || (kind == Kind.RETURN);
				// The second time there is nothing left to take, give or hurt; one errand does the next along the way.
				if (isLast(kind) || isInstant(kind) || orders.contains(kind + " " + i) || (kind == Kind.STOP)
						|| (errand && (kinds.contains(Kind.HARVEST) || kinds.contains(Kind.RETURN)))
						|| ((kind == Kind.GIVE) && orders.contains("DROP " + i)) || ((kind == Kind.DROP) && orders.contains("GIVE " + i))) {
					continue;
				}
				orders.add(kind + " " + i);
				kinds.add(kind);
			}
			final boolean stunned = (seed % 3) == 1;
			final boolean saved = (seed % 3) == 2;
			final int when = FIRST + 2 + plan.nextInt(300);
			begin();
			prepare(kinds.toArray(new Kind[0]));
			final List<List<String>> parts = new ArrayList<>();
			final int[] paid = new int[2];
			for (int i = 0; i < orders.size(); i++) {
				final int which = orders.get(i).endsWith("1") ? 1 : 0;
				give(kinds.get(i), which, i > 0);
				parts.add(events.get(orders.get(i)));
				paid[0] += costs.get(orders.get(i))[0];
				paid[1] += costs.get(orders.get(i))[1];
			}
			parts.add(MOVED);
			toTheEnd(true);
			this.game.playTo(when);
			if (stunned) {
				final CSimulation g = this.game.game;
				this.actor.add(g, new CBuffStun(g.getHandleIdAllocator().createId(), War3ID.fromString("BPSE"), 1));
			}
			if (saved) {
				final ContinuedGame loaded = this.game.savedAndLoaded();
				loaded.said.addAll(0, this.game.said);
				final int actor = this.actor.getScriptHandleId();
				this.game.close();
				this.game = loaded;
				this.actor = (CUnit) loaded.told(actor);
			}
			this.game.playTo(FIRST + 2200);
			final String name = seed + (stunned ? " stunned at " : saved ? " saved at " : " ") + when + " " + orders;
			if (stunned) {
				final List<String> told = orderEvents(events());
				final List<String> expected = orderEvents(oneAfterTheOther(parts));
				if (!expected.equals(told)) {
					wrong.append(name).append(": ").append(told).append(" expected ").append(expected).append('\n');
				}
				check(name, events(), null, wrong);
			}
			else {
				check(name, oneAfterTheOther(parts), paid, wrong);
			}
			if (!this.messages.isEmpty()) {
				wrong.append(name).append(' ').append(this.messages).append('\n');
			}
			this.game.close();
		}
		assertEquals("", wrong.toString());
	}

	/** Each goes by its own pace through all the points, and one that cannot walk keeps nobody waiting. */
	@Test
	void aGroupOfUnlikeUnitsTakesEveryQueuedWayOnce() throws IOException {
		final StringBuilder wrong = new StringBuilder();
		for (int seed = 0; seed < 20; seed++) {
			final Random plan = new Random(seed);
			begin();
			final CUnit soldier = this.game.place("x0t1", 0, 1600, 1250);
			final CUnit tower = this.game.place("x0b3", 0, 1984, 1088);
			final List<CUnit> group = List.of(this.actor, tower, this.ship, soldier, this.friend);
			this.game.playTo(FIRST + 1);
			this.game.said.clear();
			final int[] units = new int[group.size()];
			final int[] abilities = new int[group.size()];
			final int[] scripted = new int[group.size()];
			for (int i = 0; i < units.length; i++) {
				units[i] = group.get(i).getHandleId();
				scripted[i] = group.get(i).getScriptHandleId();
				abilities[i] = group.get(i) == tower ? 0 : ContinuedGame.ability(group.get(i), "CAbilityMove");
			}
			final int ways = 2 + plan.nextInt(5);
			final List<String> expected = new ArrayList<>();
			final float[] xs = new float[units.length];
			final float[] ys = new float[units.length];
			for (int way = 0; way < ways; way++) {
				for (int i = 0; i < units.length; i++) {
					xs[i] = ((way % 2) == 0 ? 1600 : 1300) + plan.nextInt(100);
					ys[i] = 1250 + (i * 90);
				}
				player().issueGroupPointOrder(units, abilities, OrderIds.move, xs, ys, way > 0);
				expected.add("39:" + OrderIds.move);
			}
			if ((seed % 2) == 1) {
				this.game.playTo(FIRST + 2 + plan.nextInt(60));
				final ContinuedGame loaded = this.game.savedAndLoaded();
				loaded.said.addAll(0, this.game.said);
				this.game.close();
				this.game = loaded;
			}
			this.game.playTo(FIRST + 700);
			for (int i = 0; i < units.length; i++) {
				final CUnit unit = (CUnit) this.game.told(scripted[i]);
				final boolean walks = i != 1;
				if (!events(this.game, scripted[i]).equals(walks ? expected : List.of()) || !unit.getOrderQueue().isEmpty()
						|| (walks && ((Math.abs(unit.getX() - xs[i]) > 40) || (Math.abs(unit.getY() - ys[i]) > 40)))) {
					wrong.append(seed).append(' ').append(unit.getTypeId()).append(' ').append(events(this.game, scripted[i]))
							.append(" expected ").append(expected).append(" at ").append(unit.getX()).append(',')
							.append(unit.getY()).append(" for ").append(xs[i]).append(',').append(ys[i]).append('\n');
				}
			}
			this.game.close();
		}
		assertEquals("", wrong.toString());
	}

	@Test
	void aPatrolAHoldPositionAndAShipBeginInTheirTurn() throws IOException {
		for (final Kind first : new Kind[] { Kind.MOVE, Kind.ATTACK, Kind.ON_UNIT, Kind.DROP, Kind.BUILD, Kind.REPAIR,
				Kind.HARVEST }) {
			for (final Kind last : new Kind[] { Kind.PATROL, Kind.HOLD, Kind.BOARD }) {
				begin();
				give(first, 0, false);
				give(last, 1, true);
				this.game.playTo(FIRST + 1);
				assertEquals(1, this.actor.getOrderQueue().size(), first + " " + last);
				this.game.playTo(FIRST + 600);
				assertEquals(0, this.actor.getOrderQueue().size(), first + " " + last);
				final String event = last == Kind.PATROL ? "39:851990" : last == Kind.HOLD ? "38:851993" : "51:0";
				assertEquals(1, Collections.frequency(events(), event), first + " " + last + events());
				assertEquals(List.of(), this.messages);
				this.game.close();
			}
		}
	}

	@Test
	void theSameSpellTwiceIsTwoCastsWithAllTheirEvents() throws IOException {
		final StringBuilder wrong = new StringBuilder();
		for (final Kind kind : new Kind[] { Kind.ON_UNIT, Kind.ON_POINT, Kind.ON_NOTHING }) {
			final int[] once = { 0, kind == Kind.ON_UNIT ? 5 : kind == Kind.ON_POINT ? 15 : 7 };
			begin();
			give(kind, 0, false);
			this.game.playTo(FIRST + 260);
			final List<String> alone = events();
			assertArrayEquals(once, paid(), kind.toString());
			this.game.close();
			begin();
			give(kind, 0, false);
			give(kind, 0, true);
			give(kind, 0, true);
			toTheEnd(true);
			this.game.playTo(FIRST + 700);
			check(kind.toString(), oneAfterTheOther(List.of(alone, alone, alone, MOVED)), new int[] { 0, 3 * once[1] },
					wrong);
			this.game.close();
		}
		assertEquals("", wrong.toString());
	}

	/** An order given while the unit has come to a queued stop or hold position goes behind those that wait. */
	@Test
	void anOrderQueuedAtAQueuedStopOrHoldPositionLeavesTheOthersTheirTurn() throws IOException {
		final StringBuilder wrong = new StringBuilder();
		for (final Kind held : new Kind[] { Kind.HOLD, Kind.STOP }) {
			for (int later = 0; later < 4; later++) {
				begin();
				give(Kind.MOVE, 0, false);
				give(held, 0, true);
				give(Kind.MOVE, 1, true);
				int step = FIRST + 1;
				this.game.playTo(step);
				while (events().size() < 2) {
					this.game.playTo(++step);
				}
				this.game.playTo(step + later);
				give(Kind.DROP, 0, true);
				toTheEnd(true);
				this.game.playTo(FIRST + 500);
				check(held + " " + later, List.of("39:851986", held == Kind.HOLD ? "38:851993" : "38:851972", "39:851986",
						"48:0", "39:851986"), null, wrong);
				this.game.close();
			}
		}
		assertEquals("", wrong.toString());
	}

	private void meanwhile(final String what, final Kind kind) {
		final CSimulation g = this.game.game;
		final CWidget target = switch (kind) {
		case ATTACK -> this.weak[1];
		case ON_UNIT -> this.strong[1];
		case GIVE -> this.friend;
		case PICK_UP -> this.onGround[1];
		case REPAIR -> this.damaged[1];
		case HARVEST -> g.getDestructables().get(1);
		default -> this.ship;
		};
		switch (what) {
		case "dies" -> {
			if (target instanceof CUnit) {
				((CUnit) target).kill(g);
			}
			else {
				target.setLife(g, 0);
			}
		}
		case "goes" -> {
			if (target instanceof CUnit) {
				g.removeUnit((CUnit) target);
			}
			else if (target instanceof CItem) {
				g.removeItem((CItem) target);
			}
		}
		case "unseen" -> {
			if (target instanceof CUnit) {
				((CUnit) target).addStateModBuff(new StateModBuff(StateModBuffType.INVISIBLE, 1));
				((CUnit) target).computeUnitState(g, StateModBuffType.INVISIBLE);
			}
		}
		case "owner" -> {
			if (target instanceof CUnit) {
				((CUnit) target).setPlayerIndex(g, 1 - ((CUnit) target).getPlayerIndex(), true);
			}
		}
		case "taken" -> {
			if (target instanceof CItem) {
				this.friend.getInventoryData().giveItem(g, this.friend, (CItem) target, false);
			}
		}
		default -> {
		}
		}
	}

	/** The orders on something that is gone by their turn are left out, with the message of the reason at most. */
	@Test
	void anOrderWhoseTargetIsGoneIsLeftOut() throws IOException {
		final String[][] table = { { "ATTACK", "dies", "goes", "unseen" }, { "ON_UNIT", "dies", "goes", "unseen", "owner" },
				{ "GIVE", "dies", "goes", "owner" }, { "PICK_UP", "dies", "goes", "taken" },
				{ "REPAIR", "dies", "goes", "owner" }, { "HARVEST", "dies" }, { "BOARD", "dies", "goes" } };
		final StringBuilder wrong = new StringBuilder();
		for (final String[] row : table) {
			final Kind kind = Kind.valueOf(row[0]);
			for (int i = 1; i < row.length; i++) {
				begin();
				give(Kind.MOVE, 0, false);
				give(kind, 1, true);
				toTheEnd(true);
				this.game.playTo(FIRST + 4);
				meanwhile(row[i], kind);
				this.game.playTo(FIRST + 400);
				check(kind + " " + row[i], List.of("39:851986", "39:851986"), new int[2], wrong);
				if (this.messages.size() > 1) {
					wrong.append(kind).append(' ').append(row[i]).append(' ').append(this.messages).append('\n');
				}
				this.game.close();
			}
		}
		assertEquals("", wrong.toString());
	}

	@Test
	void theCostIsTakenWhenTheOrderBeginsAndWhatCannotBePaidIsRefusedOnce() throws IOException {
		final StringBuilder wrong = new StringBuilder();
		for (final Kind kind : new Kind[] { Kind.BUILD, Kind.ON_UNIT, Kind.ON_POINT, Kind.ON_NOTHING }) {
			begin();
			give(Kind.MOVE, 0, false);
			give(kind, 1, true);
			toTheEnd(true);
			this.game.playTo(FIRST + 3);
			assertEquals(2, this.actor.getOrderQueue().size());
			assertArrayEquals(new int[2], paid(), kind + " is paid while it waits");
			if (kind == Kind.BUILD) {
				this.game.game.getPlayer(0).setGold(0);
			}
			else {
				this.actor.setMana(0);
			}
			this.game.playTo(FIRST + 400);
			check(kind.toString(), List.of("39:851986", "39:851986"), null, wrong);
			assertEquals(List.of(kind == Kind.BUILD ? "Nogold" : "Nomana"), this.messages);
			this.game.close();
		}
		assertEquals("", wrong.toString());
	}

	/** Any order without the queue key forgets those that wait; a potion leaves them. */
	@Test
	void aPlainOrderForgetsTheQueue() throws IOException {
		for (final Kind kind : Kind.values()) {
			if (kind == Kind.AUTOCAST) {
				continue;
			}
			begin();
			prepare(kind);
			give(Kind.MOVE, 0, false);
			give(Kind.PICK_UP, 0, true);
			toTheEnd(true);
			this.game.playTo(FIRST + 3);
			give(kind, 1, false);
			assertEquals(isInstant(kind) ? 2 : 0, this.actor.getOrderQueue().size(), kind.toString());
			this.game.playTo(FIRST + 200);
			assertEquals(isInstant(kind), events().contains("49:0") && (kind != Kind.PICK_UP), kind + " " + events());
			this.game.close();
		}
	}

	@Test
	void aStunAPauseAndAnotherFormLeaveTheQueue() throws IOException {
		final StringBuilder wrong = new StringBuilder();
		for (final String what : new String[] { "stun", "pause", "form" }) {
			for (final Kind kind : Kind.values()) {
				if (isLast(kind)) {
					continue;
				}
				begin();
				prepare(kind);
				give(kind, 0, false);
				give(Kind.DROP, 0, true);
				give(Kind.ON_POINT, 1, true);
				toTheEnd(true);
				this.game.playTo(FIRST + 3);
				final CSimulation g = this.game.game;
				final int waiting = this.actor.getOrderQueue().size();
				if (what.equals("stun")) {
					this.actor.add(g, new CBuffStun(g.getHandleIdAllocator().createId(), War3ID.fromString("BPSE"), 1));
				}
				else if (what.equals("pause")) {
					this.actor.setPaused(true, g);
				}
				else {
					this.actor.setTypeId(g, War3ID.fromString("Xh02"), true);
				}
				assertEquals(waiting, this.actor.getOrderQueue().size(), what + " " + kind);
				this.game.playTo(FIRST + 23);
				if (what.equals("pause")) {
					assertEquals(waiting, this.actor.getOrderQueue().size(), what + " " + kind);
					this.actor.setPaused(false, g);
				}
				this.game.playTo(FIRST + 700);
				final List<String> told = events();
				final List<String> last = List.of("48:0", "39:852488", "275:0", "276:0", "277:0", "39:851986", "278:0",
						"279:0");
				check(what + " " + kind, told.contains("48:0")
						? join(told.subList(0, told.indexOf("48:0")), last) : last, null, wrong);
				this.game.close();
			}
		}
		assertEquals("", wrong.toString());
	}

	private static List<String> join(final List<String> one, final List<String> two) {
		final List<String> all = new ArrayList<>(one);
		all.addAll(two);
		return all;
	}

	@Test
	void aSavedGameKeepsTheQueue() throws IOException {
		for (final Kind kind : Kind.values()) {
			if (isLast(kind)) {
				continue;
			}
			begin();
			prepare(kind);
			give(Kind.MOVE, 0, false);
			give(kind, 1, true);
			give(Kind.DROP, 0, true);
			toTheEnd(true);
			this.game.playTo(FIRST + 3);
			final int unit = this.actor.getScriptHandleId();
			final int before = events().size();
			final ContinuedGame loaded = this.game.savedAndLoaded();
			this.game.playTo(FIRST + 700);
			loaded.playTo(FIRST + 700);
			final CUnit same = (CUnit) loaded.told(unit);
			assertEquals(events().subList(before, events().size()), events(loaded, unit), kind.toString());
			assertEquals(this.actor.getX(), same.getX(), kind.toString());
			assertEquals(this.actor.getY(), same.getY(), kind.toString());
			assertEquals(this.actor.getMana(), same.getMana(), kind.toString());
			loaded.close();
			this.game.close();
		}
	}

	/** Training, research and the rally point are done at once behind anything, are paid once and wait for each other. */
	@Test
	void aBuildingTakesItsOrdersOnce() throws IOException {
		final int soldier = War3ID.fromString("x0t1").getValue();
		final int research = War3ID.fromString("Rx01").getValue();
		for (final int[] orders : new int[][] { { soldier, soldier }, { soldier, research }, { research, soldier } }) {
			begin();
			this.actor = this.game.place("x0b3", 0, 1984, 1088);
			this.game.playTo(FIRST + 2);
			this.game.said.clear();
			none("CAbilityQueue", orders[0], false);
			none("CAbilityQueue", orders[1], true);
			point("CAbilityRally", OrderIds.setrally, 1700, 1700, true);
			this.game.playTo(FIRST + 3);
			assertEquals(List.of(), this.messages);
			final List<String> told = events();
			// the start of the first
			told.remove(orders[0] == soldier ? "32:0" : "35:0");
			assertEquals(List.of("38:" + orders[0], "38:" + orders[1], "39:" + OrderIds.setrally), told);
			assertArrayEquals(new int[] { 60, 500 }, paid());
			assertEquals(1700, this.actor.getRallyPoint().getX());
			this.game.playTo(FIRST + 300);
			int soldiers = 0;
			for (final CUnit unit : this.game.game.getUnits()) {
				soldiers += unit.getTypeId().getValue() == soldier ? 1 : 0;
			}
			assertEquals((orders[0] == soldier ? 1 : 0) + (orders[1] == soldier ? 1 : 0), soldiers);
			assertEquals(60, paid()[0]);
			assertEquals(List.of(), this.messages);
			this.game.close();
		}
	}

	/** A ship takes one on board, sails, sets it down, sails and holds its position. */
	@Test
	void aShipLoadsAndUnloadsInItsTurn() throws IOException {
		begin();
		this.actor = this.ship;
		final CUnit passenger = this.friend;
		point("CAbilityMove", OrderIds.move, 1400, 1300, false);
		unit("Aloa", OrderIds.load, passenger.getHandleId(), true);
		point("CAbilityMove", OrderIds.move, 1800, 1300, true);
		point("Adro", OrderIds.unloadall, 1800, 1700, true);
		toTheEnd(true);
		this.game.playTo(FIRST + 2);
		assertEquals(4, this.actor.getOrderQueue().size());
		this.game.playTo(FIRST + 900);
		final List<String> orders = new ArrayList<>();
		for (final String event : events()) {
			if (event.startsWith("39:") || event.startsWith("40:")) {
				orders.add(event);
			}
		}
		assertEquals(List.of("39:851986", "40:" + OrderIds.load, "39:851986", "39:" + OrderIds.unloadall, "39:851986"), orders);
		assertFalse(passenger.isHidden());
		assertTrue(Math.abs(passenger.getY() - 1700) < 200, passenger.getX() + "," + passenger.getY());
		assertEquals(1700, this.actor.getX(), 20);
		assertEquals(1850, this.actor.getY(), 20);
		this.game.close();
	}
}
