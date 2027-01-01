package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;

/**
 * Creeps with an item table each die in every way there is; a camp led by a hero falls asleep, is hit, hunts, finds a
 * building on a place of its own and sleeps again.
 */
class CampsOfANightTest {
	private static final int SECOND = 20;
	private static final int CREEPS = 12;
	private static final int SINGLES = 12;
	private static final int FIRST_DEATH = 2 * SECOND;
	private static final int LEAVES = FIRST_DEATH + (17 * 10);
	private static final int HIT = 16 * SECOND;
	private static final int HUNTER_GONE = 20 * SECOND;
	private static final int BLOCKED = 21 * SECOND;
	private static final int END = 60 * SECOND;
	private static final int REMOVED = 5;
	private static final float CAMP_X = 3200;
	private static final float CAMP_Y = 3200;

	private static final class Night extends ContinuedGameTest.Scripted {
		Night() {
			super("type gamestate extends handle", "type fgamestate extends gamestate",
					"native SetFloatGameState takes fgamestate w, real v returns nothing",
					"native ConvertFGameState takes integer i returns fgamestate",
					"native CreateItem takes integer id, real x, real y returns item",
					"native GetUnitY takes unit u returns real", "native GetTriggeringTrigger takes nothing returns trigger",
					"native ConvertUnitEvent takes integer i returns unitevent",
					"native TriggerRegisterUnitEvent takes trigger t, unit u, unitevent e returns event",
					"native GetChangingUnit takes nothing returns unit",
					"native GetChangingUnitPrevOwner takes nothing returns player", "globals", "integer array table",
					"endglobals", "function Loot takes nothing returns nothing", "local unit u = GetTriggerUnit()",
					"local integer roll = GetRandomInt(1, 100)", "if u == null then", "set u = GetChangingUnit()", "endif",
					"call Say(\"loot \" + I2S(GetHandleId(u)))",
					"if GetChangingUnit() != null and GetChangingUnitPrevOwner() != Player(12) then",
					"call Say(\"kept\")", "return", "endif", "if roll <= 45 then",
					"call CreateItem('xs01', GetUnitX(u), GetUnitY(u))", "elseif roll <= 70 then",
					"call CreateItem('xs02', GetUnitX(u), GetUnitY(u))", "endif",
					"call DestroyTrigger(GetTriggeringTrigger())", "set u = null", "endfunction",
					"function main takes nothing returns nothing", "local integer i = 0", "local unit u", "local trigger t",
					"call HearAllUnits()", "call SetFloatGameState(ConvertFGameState(2), 17.75)", "loop",
					"exitwhen i == " + SINGLES, "set u = CreateUnit(Player(12), 'x0c1', 400 + 300 * i, 600, 270)",
					"set t = CreateTrigger()", "call TriggerRegisterUnitEvent(t, u, ConvertUnitEvent(53))",
					"call TriggerRegisterUnitEvent(t, u, ConvertUnitEvent(287))", "call TriggerAddAction(t, function Loot)",
					"set i = i + 1", "endloop", "call CreateUnit(Player(12), 'Xh02', " + CAMP_X + ", " + CAMP_Y + ", 270)",
					"call CreateUnit(Player(12), 'x0c2', " + (CAMP_X + 120) + ", " + CAMP_Y + ", 270)",
					"call CreateUnit(Player(12), 'x0c2', " + (CAMP_X - 120) + ", " + CAMP_Y + ", 270)", "endfunction");
		}

		@Override
		String units() {
			final String unit = "]\n" + OldSaveWorld.FIGHTER + "\n";
			final String hero = "STR=22\nAGI=13\nINT=17\nSTRplus=2\nAGIplus=1.5\nINTplus=1.7\nPrimary=STR\nPropernames=First"
					+ "\nnameCount=1\nmanaN=100\ncanSleep=1\nacquire=300\n";
			// stays at its place, so that the story finds it there
			final String single = unit.replace("movetp=foot", "movetp=").replace("weapsOn=1", "weapsOn=0") + "acquire=0\n";
			return "[x001" + unit + "acquire=0\n[x0c1" + single + "bountyplus=10\n[x0c3" + single
					+ "HP=300\n[x0c2" + unit + "canSleep=1\nacquire=300\n[Xh02" + unit + hero
					+ "[x0b1]\nisbldg=1\ndefType=fort\ncollision=72\ntargType=structure\npathTex=own4\nHP=1500\nsight=100\n";
		}

		@Override
		String items() {
			return "[xs01]\nHP=75\ndroppable=1\nclass=Permanent\n[xs02]\nHP=75\ndroppable=1\nclass=Permanent\n";
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.game.getPlayer(1).setAlliance(CREEPS, CAllianceType.PASSIVE, true);
				game.game.getPlayer(CREEPS).setAlliance(1, CAllianceType.PASSIVE, true);
				for (int player = 0; player < 3; player++) {
					game.place("x001", player, 2000, 1800 + (100 * player));
				}
			}
			final int late = step - FIRST_DEATH;
			if ((late >= 0) && ((late % 10) == 0) && ((late / 10) <= 18)) {
				die(game, late / 10);
			}
			if (step == LEAVES) {
				game.command(2, CPlayerUnitOrderListener::leaveGame);
			}
			if (step == (HIT - 1)) {
				game.place("x001", 0, CAMP_X, CAMP_Y - 500);
			}
			if (step == HIT) {
				final CUnit hunter = game.unit("x001", 0, 1);
				hit(game, game.unit("x0c2", CREEPS, 0), hunter, 1);
				game.order(hunter, "CAbilityMove", OrderIds.move, CAMP_X, CAMP_Y - 1400, false);
			}
			if (step == HUNTER_GONE) {
				game.game.removeUnit(game.unit("x001", 0, 1));
			}
			if (step == BLOCKED) {
				game.place("x0b1", 1, CAMP_X + 128, CAMP_Y);
			}
		}

		private static CUnit creep(final ContinuedGame game, final int index) {
			for (final CUnit unit : game.game.getUnits()) {
				if ((Math.abs(unit.getX() - (400 + (300 * index))) < 100) && (Math.abs(unit.getY() - 600) < 100)) {
					return unit;
				}
			}
			throw new IllegalStateException("no creep " + index);
		}

		private static void die(final ContinuedGame game, final int way) {
			final CUnit enemy = game.unit("x001", 0, 0);
			switch (way) {
			case 0:
				hit(game, creep(game, 0), enemy, 10000);
				break;
			case 1:
				hit(game, creep(game, 1), game.unit("x001", 1, 0), 10000);
				break;
			case 2:
				hit(game, creep(game, 2), creep(game, 3), 10000);
				break;
			case 3:
				hit(game, creep(game, 3), null, 10000);
				break;
			case 4:
				final CUnit summoned = game.place("x001", 0, 2200, 1800);
				hit(game, creep(game, 4), summoned, 10000);
				game.game.removeUnit(summoned);
				break;
			case REMOVED:
				game.game.removeUnit(creep(game, REMOVED));
				break;
			case 6:
				creep(game, 6).setTypeId(game.game, War3ID.fromString("x0c3"), true);
				break;
			case 7:
				hit(game, creep(game, 6), enemy, 10000);
				hit(game, creep(game, 7), enemy, 10000);
				break;
			case 8:
				creep(game, 7).resurrect(game.game);
				break;
			case 9:
				hit(game, creep(game, 7), enemy, 10000);
				creep(game, 8).changeOwner(game.game, 0, true);
				break;
			case 10:
				creep(game, 8).changeOwner(game.game, CREEPS, true);
				break;
			case 11:
				hit(game, creep(game, 8), enemy, 10000);
				creep(game, 9).setExplodesOnDeath(true);
				hit(game, creep(game, 9), enemy, 10000);
				break;
			case 12:
				creep(game, 10).setPaused(true, game.game);
				hit(game, creep(game, 10), enemy, 10000);
				break;
			case 18:
				// its owner has left
				hit(game, creep(game, 11), game.unit("x001", 2, 0), 10000);
				break;
			default:
				break;
			}
		}

		private static void hit(final ContinuedGame game, final CUnit victim, final CUnit source, final float damage) {
			final CDamageFlags flags = new CGenericDamageFlags(true, false);
			victim.damage(game.game, source, flags, CAttackType.NORMAL, CDamageType.NORMAL, null, damage);
		}
	}

	@Test
	void everyCreepDropsOnceHoweverItDies() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Night());
		game.playTo(2);
		final List<String> creeps = game.game.getUnits().stream().filter(unit -> unit.getTypeId().toString().equals("x0c1"))
				.map(unit -> "loot " + unit.getScriptHandleId()).collect(Collectors.toList());
		assertEquals(SINGLES, creeps.size());
		creeps.remove(REMOVED);
		game.playTo(HIT);
		assertEquals(creeps, game.said.stream().map(said -> said.substring(said.indexOf(' ') + 1))
				.filter(said -> said.startsWith("loot")).collect(Collectors.toList()));
		int lying = 0;
		for (final CItem item : game.game.getItems()) {
			assertEquals(600, item.getY(), 64);
			lying++;
		}
		assertTrue((lying > 0) && (lying < creeps.size()), lying + " items");
		game.close();
	}

	@Test
	void aCampWithAHeroSleepsIsWokenHuntsAndSleepsAgain() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Night());
		game.playTo(HIT - 2);
		final CUnit[] camp = { game.unit("Xh02", CREEPS, 0), game.unit("x0c2", CREEPS, 0), game.unit("x0c2", CREEPS, 1) };
		for (final CUnit creep : camp) {
			assertTrue(creep.isNaturallyAsleep(), creep.getTypeId() + " is awake at night");
		}
		game.playTo(HUNTER_GONE);
		for (final CUnit creep : camp) {
			assertTrue(!creep.isNaturallyAsleep() && (creep.getY() < (CAMP_Y - 200)),
					creep.getTypeId() + " at " + creep.getY());
		}
		game.playTo(END);
		for (final CUnit creep : camp) {
			assertTrue(creep.isNaturallyAsleep(), creep.getTypeId() + " at " + creep.getX() + "," + creep.getY());
			assertEquals(CAMP_Y, creep.getY(), 200);
		}
		game.close();
	}

	@Test
	void theSameFromASaveAtAnyTime() throws IOException {
		assertEquals("", ContinuedGame.differencesSavedAt(new Night(), END, FIRST_DEATH + 1, FIRST_DEATH + 65,
				FIRST_DEATH + 85, FIRST_DEATH + 95, FIRST_DEATH + 105, HIT - 1, HIT + 3, HUNTER_GONE + 1, BLOCKED + 5));
	}

	@Test
	void theSameInItsReplay() throws IOException {
		ReplayedGameTest.playsTheSame(new Night(), END);
	}
}
