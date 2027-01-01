package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static com.etheller.warsmash.viewer5.handlers.w3x.save.ScriptedWorld.id;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.save.ScriptedWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerState;

/** The food a player may use, and what orders to train, build and upgrade take and give back. */
class FoodAndPaymentsTest {
	private static final int START = 1000;
	private static final int SECOND = 20;
	private static final String SOLDIER = "x001";
	private static final String GUARD = "x003";
	private static final String WARD = "x004";
	private static final String TOWER = "x0b2";
	private static final String KEEP = "x0b3";

	private ScriptedWorld world;
	private CPlayer player;

	@BeforeEach
	void open() throws IOException {
		final String unit = "]\n" + ScriptedWorld.FIGHTER + "\nacquire=0\ngoldcost=100\nlumbercost=20\nbldtm=5\nfused=";
		final String building = "]\nisbldg=1\ndefType=fort\ncollision=72\nsight=900\nnsight=600\ntargType=structure"
				+ "\ntype=mechanical\npathTex=own4\nrace=human\ndeath=2\npreventPlace=unbuildable\nHP=1500\nbldtm=20\n";
		final ScriptedWorld.Data data = new ScriptedWorld.Data();
		data.units = "[x001" + unit + "2\n[x003" + unit + "1\n[x004" + unit + "0\n[x002" + unit + "1\nBuilds=" + TOWER
				+ "\n[Xh01" + unit + "5\nSTR=22\nAGI=13\nINT=17\nPrimary=STR\nmanaN=100\nPropernames=First\nnameCount=1\n"
				+ "[x0b1" + building + "Trains=x001,x003,x004\nUpgrade=" + KEEP + "\n[" + KEEP + building
				+ "goldcost=320\nlumbercost=210\n[" + TOWER + building + "goldcost=80\nlumbercost=20\n[x0f1" + building
				+ "fmade=12\n[x0f2" + building + "fmade=168\n";
		// The game's own constants name no ceiling.
		data.misc = "ConstructionRefundRate=0.75\nUpgradeRefundRate=0.75\nHeroReviveLifeFactor=1";
		data.script = String.join("\n", "native CreateUnit takes player p, integer id, real x, real y, real face returns unit",
				"native GetPlayerState takes player p, playerstate s returns integer",
				"native SetPlayerState takes player p, playerstate s, integer v returns nothing",
				"native IssueBuildOrderById takes unit u, integer id, real x, real y returns boolean",
				"native IssuePointOrderById takes unit u, integer id, real x, real y returns boolean",
				"native IssueImmediateOrderById takes unit u, integer id returns boolean",
				"native KillUnit takes unit u returns nothing",
				"native ReviveHero takes unit u, real x, real y, boolean b returns boolean",
				"function main takes nothing returns nothing", "endfunction", "");
		this.world = new ScriptedWorld(data);
		this.player = this.world.game().getPlayer(0);
		this.player.setGold(START);
		this.player.setLumber(START);
	}

	@AfterEach
	void close() {
		this.world.close();
	}

	/** As a script makes it: its food counts. */
	private CUnit make(final String type, final float x, final float y) {
		this.world.call("CreateUnit", this.player, id(type), x, y, 270f);
		CUnit made = null;
		for (final CUnit unit : this.world.game().getUnitsIncludingNew()) {
			if ((made == null) || (unit.getHandleId() > made.getHandleId())) {
				made = unit;
			}
		}
		assertNotNull(made);
		assertEquals(id(type), made.getTypeId().getValue());
		return made;
	}

	private int read(final CPlayerState state) {
		return this.world.integer("GetPlayerState", this.player, state);
	}

	private void set(final CPlayerState state, final int value) {
		this.world.call("SetPlayerState", this.player, state, value);
	}

	private void assertMoney(final int gold, final int lumber, final String when) {
		assertEquals(gold + "/" + lumber, this.player.getGold() + "/" + this.player.getLumber(), when);
	}

	@Test
	void theCapIsWhatTheFarmsGiveWhateverTheCeiling() {
		assertEquals(100, read(CPlayerState.FOOD_CAP_CEILING));
		for (int i = 0; i < 8; i++) {
			make("x0f1", 300 + (400 * i), 300);
		}
		assertEquals(96, read(CPlayerState.RESOURCE_FOOD_CAP));
		set(CPlayerState.FOOD_CAP_CEILING, 50);
		assertEquals(50, read(CPlayerState.FOOD_CAP_CEILING));
		assertEquals(96, read(CPlayerState.RESOURCE_FOOD_CAP));
	}

	@Test
	void theCeilingHoldsHoweverMuchTheFarmsGive() {
		make("x0f2", 300, 300);
		final CUnit barracks = make("x0b1", 1000, 1000);
		assertEquals(168, read(CPlayerState.RESOURCE_FOOD_CAP));
		set(CPlayerState.RESOURCE_FOOD_USED, 99);
		assertFalse(this.world.flag("IssueImmediateOrderById", barracks, id(SOLDIER)));
		this.world.steps(2);
		assertMoney(START, START, "two food");
		assertNull(barracks.getBuildQueue()[0]);
		assertEquals(99, read(CPlayerState.RESOURCE_FOOD_USED));
		assertTrue(this.world.flag("IssueImmediateOrderById", barracks, id(GUARD)));
		this.world.steps(2);
		assertMoney(START - 100, START - 20, "one food");
		assertEquals(100, read(CPlayerState.RESOURCE_FOOD_USED));
	}

	@Test
	void aUnitWithoutFoodIsTrainedOverTheCap() {
		final CUnit barracks = make("x0b1", 1000, 1000);
		for (final int used : new int[] { 10, 120 }) {
			set(CPlayerState.RESOURCE_FOOD_USED, used);
			final int gold = this.player.getGold();
			assertFalse(this.world.flag("IssueImmediateOrderById", barracks, id(GUARD)));
			assertTrue(this.world.flag("IssueImmediateOrderById", barracks, id(WARD)));
			this.world.steps(1);
			assertEquals(gold - 100, this.player.getGold());
			this.world.steps(6 * SECOND);
			assertNull(barracks.getBuildQueue()[0], "it came out");
			assertEquals(used, read(CPlayerState.RESOURCE_FOOD_USED));
		}
	}

	private void build(final CUnit worker, final float x, final float y) {
		assertTrue(this.world.flag("IssueBuildOrderById", worker, id(TOWER), x, y));
	}

	@Test
	void aBuildingIsPaidWithTheOrderAndPaidBackWithTheNext() {
		final CUnit worker = make("x002", 600, 600);
		for (final boolean stop : new boolean[] { true, false }) {
			build(worker, 3000, 3000);
			assertMoney(START - 80, START - 20, "on the order");
			this.world.steps(SECOND);
			assertMoney(START - 80, START - 20, "on the way");
			if (stop) {
				this.world.flag("IssueImmediateOrderById", worker, OrderIds.stop);
			}
			else {
				this.world.flag("IssuePointOrderById", worker, OrderIds.move, 600f, 3000f);
			}
			assertMoney(START, START, stop ? "stopped" : "moved");
			this.world.steps(SECOND);
			assertMoney(START, START, "later");
		}
	}

	@Test
	void anotherOrderToBuildHoldsOnlyItsOwnPrice() {
		final CUnit worker = make("x002", 600, 600);
		for (final float y : new float[] { 1024, 3008 }) {
			build(worker, 3008, 3008);
			this.world.steps(10);
			build(worker, 3008, y);
			assertMoney(START - 80, START - 20, "ordered again to " + y);
			this.world.steps(10);
			assertMoney(START - 80, START - 20, "on the way to " + y);
			this.world.flag("IssueImmediateOrderById", worker, OrderIds.stop);
			assertMoney(START, START, "stopped");
		}
	}

	@Test
	void aCancelledUpgradeGivesThreeQuartersBackRoundedDown() {
		final CUnit barracks = make("x0b1", 1000, 1000);
		this.world.steps(1);
		assertTrue(this.world.flag("IssueImmediateOrderById", barracks, id(KEEP)));
		this.world.steps(SECOND);
		assertTrue(barracks.isUpgrading());
		assertMoney(START - 320, START - 210, "upgrading");
		this.world.flag("IssueImmediateOrderById", barracks, OrderIds.cancel);
		this.world.steps(1);
		assertFalse(barracks.isUpgrading());
		assertMoney((START - 320) + 240, (START - 210) + 157, "cancelled");
	}

	@Test
	void aScriptRevivesAHeroOnceAndForNothing() {
		final CUnit hero = make("Xh01", 1000, 1000);
		this.player.setGold(0);
		this.player.setLumber(0);
		assertFalse(this.world.flag("ReviveHero", hero, 1200f, 1200f, false), "alive");
		this.world.call("KillUnit", hero);
		this.world.steps(2 * SECOND);
		assertTrue(this.world.flag("ReviveHero", hero, 1200f, 1200f, false));
		assertFalse(hero.isDead());
		assertMoney(0, 0, "revived");
		assertFalse(this.world.flag("ReviveHero", hero, 1200f, 1200f, false), "a second time");
		this.world.steps(SECOND);
		assertFalse(this.world.flag("ReviveHero", hero, 1200f, 1200f, false), "later");
		assertMoney(0, 0, "later");
	}
}
