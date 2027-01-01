package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** The order scripts read on workers that a rally point or a player sent to a tree. */
class WispRallyOrderTest {
	private static final String WISP = "x005";
	private static final String PEASANT = "x002";

	private static class Grove extends ContinuedGame.Story {
		@Override
		String units() {
			final String worker = "\n" + OldSaveWorld.FIGHTER.replace("bldtm=20", "bldtm=1")
					+ "\nacquire=0\ntype=peon\nabilList=";
			return "[" + PEASANT + "]" + worker + "Ahar\n[" + WISP + "]" + worker + "Awha\n[x0b1]\nisbldg=1\ndefType=fort\n"
					+ "collision=72\nsight=900\nnsight=600\ntargType=structure\ntype=mechanical\npathTex=own4\nrace=human\n"
					+ "death=2\nHP=1500\nfmade=50\nTrains=" + WISP + "," + PEASANT + "\n";
		}

		@Override
		String destructables() {
			return "[xt01]\nHP=300\ntargType=tree\npathTex=own4";
		}

		@Override
		String abilities() {
			return "[Awha]\ncode=Awha\nlevels=1\nDataA1=5\nDur1=5\nRng1=2000\ntargs1=tree\n"
					+ "[Ahar]\ncode=Ahar\nlevels=1\nDataA1=1\nDataB1=10\nDataC1=5\nRng1=116\nDur1=0.5\ntargs1=ground,tree,structure\n";
		}

		@Override
		String script() {
			return "native GetUnitCurrentOrder takes unit u returns integer\n"
					+ "native IssueImmediateOrderById takes unit u, integer id returns boolean\n"
					+ "native IssuePointOrderById takes unit u, integer id, real x, real y returns boolean\n";
		}

		@Override
		void placed(final ContinuedGame story) {
			for (int i = 0; i < 4; i++) {
				story.game.createDestructable(War3ID.fromString("xt01"), 2000 + (i * 256), 1300, 0, 1, 0);
			}
		}

		@Override
		void before(final int step, final ContinuedGame story) {
			if (step == 1) {
				final CUnit tree = story.place("x0b1", 0, 1300, 1300);
				story.game.getPlayer(0).setUnitFoodMade(tree, 50);
				story.game.getPlayer(0).setGold(1000);
				story.game.getPlayer(0).setLumber(1000);
			}
		}
	}

	private static ContinuedGame begun() throws IOException {
		final ContinuedGame story = new ContinuedGame(new Grove());
		story.playTo(2);
		return story;
	}

	private static void live(final ContinuedGame story, final int steps) {
		story.playTo(story.game.getGameTurnTick() + steps);
	}

	private static int read(final ContinuedGame story, final CUnit unit) {
		return ((IntegerJassValue) story.call("GetUnitCurrentOrder", unit)).getValue();
	}

	private static List<Integer> readAll(final ContinuedGame story, final String type, final int count) {
		final List<Integer> read = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			read.add(read(story, story.unit(type, 0, i)));
		}
		return read;
	}

	private static boolean yes(final Object answer) {
		return ((BooleanJassValue) answer).getValue();
	}

	private static void train(final ContinuedGame story, final String type) {
		assertTrue(yes(story.call("IssueImmediateOrderById", story.unit("x0b1", 0, 0), War3ID.fromString(type).getValue())));
	}

	private static CDestructable tree(final ContinuedGame story, final int index) {
		return story.game.getDestructables().get(index);
	}

	private static void rallyOn(final ContinuedGame story, final CWidget target) {
		assertTrue(story.unit("x0b1", 0, 0).order(story.game, OrderIds.setrally, target));
	}

	@Test
	void theWispOfTheRallyTreeAndThoseThatGoOnReadTheirOwnOrders() throws IOException {
		final ContinuedGame story = begun();
		rallyOn(story, tree(story, 0));
		for (int i = 0; i < 3; i++) {
			train(story, WISP);
		}
		live(story, 25);
		assertEquals(List.of(OrderIds.smartvariant), readAll(story, WISP, 1), "on its way");
		live(story, 300);
		assertTrue(story.game.isTreeOwned(tree(story, 0)));
		final List<Integer> expected = List.of(OrderIds.smartvariant, OrderIds.harvest, OrderIds.harvest);
		assertEquals(expected, readAll(story, WISP, 3));
		assertEquals(OrderIds.smart, story.unit(WISP, 0, 0).getCurrentOrderId());
		final ContinuedGame loaded = story.savedAndLoaded();
		assertEquals(expected, readAll(loaded, WISP, 3));
		live(loaded, 5);
		assertEquals(expected, readAll(loaded, WISP, 3));
		loaded.close();
		story.close();
	}

	@Test
	void aWispWhoseRallyTreeIsTakenOnItsWayReadsHarvest() throws IOException {
		final ContinuedGame story = begun();
		rallyOn(story, tree(story, 0));
		final CUnit other = story.place(WISP, 0, 1980, 1100);
		train(story, WISP);
		live(story, 21);
		final CUnit made = story.unit(WISP, 0, 1);
		assertEquals(OrderIds.smartvariant, read(story, made));
		assertTrue(other.order(story.game, OrderIds.smart, tree(story, 0)));
		live(story, 300);
		assertEquals(OrderIds.smart, read(story, other));
		assertEquals(OrderIds.harvest, read(story, made));
		story.close();
	}

	@Test
	void aWispOrderedByHandReadsSmart() throws IOException {
		final ContinuedGame story = begun();
		rallyOn(story, tree(story, 0));
		train(story, WISP);
		live(story, 25);
		final CUnit wisp = story.unit(WISP, 0, 0);
		assertEquals(OrderIds.smartvariant, read(story, wisp));
		assertTrue(wisp.order(story.game, OrderIds.smart, tree(story, 1)));
		live(story, 1);
		assertEquals(OrderIds.smart, read(story, wisp));
		live(story, 300);
		assertTrue(story.game.isTreeOwned(tree(story, 1)));
		assertEquals(OrderIds.smart, read(story, wisp));
		story.close();
	}

	@Test
	void otherRallyOrdersReadSmart() throws IOException {
		final ContinuedGame story = begun();
		rallyOn(story, tree(story, 0));
		train(story, PEASANT);
		live(story, 25);
		assertEquals(OrderIds.smart, read(story, story.unit(PEASANT, 0, 0)));
		assertTrue(yes(story.call("IssuePointOrderById", story.unit("x0b1", 0, 0), OrderIds.setrally, 1300f, 2300f)));
		train(story, WISP);
		live(story, 25);
		assertEquals(OrderIds.smart, read(story, story.unit(WISP, 0, 0)));
		rallyOn(story, story.unit(PEASANT, 0, 0));
		train(story, WISP);
		live(story, 25);
		assertEquals(OrderIds.smart, read(story, story.unit(WISP, 0, 1)));
		story.close();
	}

	/** A map may give a Wisp the repair of another worker. */
	@Test
	void aWispThatRepairsByASmartOrderReadsRepairAsOtherWorkersDo() throws IOException {
		final SpellStage stage = new SpellStage("AOws") {
			@Override
			String script() {
				return super.script() + "native GetUnitCurrentOrder takes unit u returns integer\n"
						+ "native IssueTargetOrderById takes unit u, integer id, widget w returns boolean\n";
			}
		};
		stage.unitType("u001", "abilList=Awha,Arep", "type=peon");
		stage.unitType("u002", "abilList=Arep", "type=peon");
		stage.unitType("u003", "isbldg=1", "defType=fort", "collision=72", "targType=structure", "type=mechanical", "HP=1500",
				"goldRep=100", "lumberRep=50", "reptm=60", "pathTex=own4", "weapsOn=0");
		stage.ability("Awha", "Awha", "DataA1=5", "Dur1=5", "Rng1=2000", "targs1=tree");
		stage.ability("Arep", "Arep", "Rng1=100", "DataA1=0.5", "DataB1=1.5", "targs1=ground,structure,mechanical,friend");
		stage.start();
		stage.game.game.getPlayer(0).setGold(1000);
		stage.game.game.getPlayer(0).setLumber(1000);
		final CUnit house = stage.place("u003", 0, 1500, 1500);
		house.setLife(stage.game.game, 300);
		for (final String type : new String[] { "u002", "u001" }) {
			final CUnit worker = stage.place(type, 0, 1200, 1500);
			stage.play(2);
			assertTrue(yes(stage.game.call("IssueTargetOrderById", worker, OrderIds.smart, house)));
			stage.play(60);
			assertEquals(OrderIds.repair, read(stage.game, worker), type);
		}
		stage.game.close();
	}
}
