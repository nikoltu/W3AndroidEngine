package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/** All that a script is told of units that die, fall apart, come back and are summoned, and what it reads in it. */
class WhatDeathTellsTest {
	private static final int END = 720;
	private static final String[] KINDS = { "x001", "x002", "x003", "x004", "x0b1", "Xh01", "Xh02" };

	/** The step, the event, its unit by number, the other units it names, then what the natives say of its unit and its player. */
	private static final String[] TOLD = {
			"10: widget death of #0",
			"10: player_death #0 dying #0 life 0 dead counts 0 food 10",
			"10: unit_death #0 dying #0 life 0 dead counts 0 food 10",
			"14:   after player_death #0 life 0 dead counts 0 food 10",
			"14:   after unit_death #0 life 0 dead counts 0 food 10",
			"30: widget death of #0",
			"30: player_death #0 dying #0 life 0 dead counts 0 food 10",
			"30: unit_death #0 dying #0 life 0 dead counts 0 food 10",
			"34:   after player_death #0 life 0 dead counts 0 food 10",
			"34:   after unit_death #0 life 0 dead counts 0 food 10",
			"40: widget death of #2",
			"40: player_death #2 dying #2 life 0 dead counts 0 food 8",
			"40: unit_death #2 dying #2 life 0 dead counts 0 food 8",
			"40: widget death of #3",
			"40: player_death #3 dying #3 life 0 dead counts 0 food 6",
			"40: unit_death #3 dying #3 life 0 dead counts 0 food 6",
			"44:   after player_death #2 life 0 dead counts 0 food 6",
			"44:   after unit_death #2 life 0 dead counts 0 food 6",
			"44:   after player_death #3 life 0 dead counts 0 food 6",
			"44:   after unit_death #3 life 0 dead counts 0 food 6",
			"71: unit_decay #0 decaying #0 life 0 dead counts 0 food 6",
			"71: player_decay #0 decaying #0 life 0 dead counts 0 food 6",
			"75:   after unit_decay #0 life 0 dead counts 0 food 6",
			"75:   after player_decay #0 life 0 dead counts 0 food 6",
			"200: widget death of #1",
			"200: player_death #1 dying #1 life 0 dead counts 0 food 4",
			"200: unit_death #1 dying #1 life 0 dead counts 0 food 4",
			"204:   after player_death #1 life 0 dead counts 0 food 4",
			"204:   after unit_death #1 life 0 dead counts 0 food 4",
			"210: widget death of #5",
			"210: player_death #5 dying #5 life 0 dead counts 0 food 2",
			"210: unit_death #5 dying #5 life 0 dead counts 0 food 2",
			"214:   after player_death #5 life 0 dead counts 0 food 2",
			"214:   after unit_death #5 life 0 dead counts 0 food 2",
			"215: player_hero_revive_start #5 reviving #5 life 0 dead counts 0 food 2",
			"215: unit_hero_revive_start #5 reviving #5 life 0 dead counts 0 food 2",
			"215: player_hero_revive_finish #5 reviving #5 life 1150 counts 1 food 4",
			"215: unit_hero_revive_finish #5 reviving #5 life 1150 counts 1 food 4",
			"219:   after player_hero_revive_start #5 life 1150 counts 1 food 4",
			"219:   after unit_hero_revive_start #5 life 1150 counts 1 food 4",
			"219:   after player_hero_revive_finish #5 life 1150 counts 1 food 4",
			"219:   after unit_hero_revive_finish #5 life 1150 counts 1 food 4",
			"220: widget death of #5",
			"220: player_death #5 dying #5 life 0 dead counts 0 food 2",
			"220: unit_death #5 dying #5 life 0 dead counts 0 food 2",
			"224:   after player_death #5 life 0 dead counts 0 food 2",
			"224:   after unit_death #5 life 0 dead counts 0 food 2",
			"241: unit_decay #1 decaying #1 life 0 dead counts 0 food 2",
			"241: player_decay #1 decaying #1 life 0 dead counts 0 food 2",
			"245:   after unit_decay #1 life 0 dead counts 0 food 2",
			"245:   after player_decay #1 life 0 dead counts 0 food 2",
			"383: player_hero_revivable #5 revivable #5 life 0 dead hidden counts 0 food 2",
			"383: unit_hero_revivable #5 revivable #5 life 0 dead hidden counts 0 food 2",
			"387:   after player_hero_revivable #5 life 0 dead hidden counts 0 food 2",
			"387:   after unit_hero_revivable #5 life 0 dead hidden counts 0 food 2",
			"400: player_hero_revive_start #5 reviving #5 life 0 dead hidden counts 0 food 4",
			"400: unit_hero_revive_start #5 reviving #5 life 0 dead hidden counts 0 food 4",
			"404:   after player_hero_revive_start #5 life 0 dead hidden counts 0 food 4",
			"404:   after unit_hero_revive_start #5 life 0 dead hidden counts 0 food 4",
			"410: player_hero_revive_cancel #5 reviving #5 life 0 dead hidden counts 0 food 4",
			"410: unit_hero_revive_cancel #5 reviving #5 life 0 dead hidden counts 0 food 4",
			"414:   after player_hero_revive_cancel #5 life 0 dead hidden counts 0 food 2",
			"414:   after unit_hero_revive_cancel #5 life 0 dead hidden counts 0 food 2",
			"420: player_hero_revive_start #5 reviving #5 life 0 dead hidden counts 0 food 4",
			"420: unit_hero_revive_start #5 reviving #5 life 0 dead hidden counts 0 food 4",
			"424:   after player_hero_revive_start #5 life 0 dead hidden counts 0 food 4",
			"424:   after unit_hero_revive_start #5 life 0 dead hidden counts 0 food 4",
			"460: player_hero_revive_finish #5 reviving #5 life 1150 counts 1 food 4",
			"460: unit_hero_revive_finish #5 reviving #5 life 1150 counts 1 food 4",
			"464:   after player_hero_revive_finish #5 life 1150 counts 1 food 4",
			"464:   after unit_hero_revive_finish #5 life 1150 counts 1 food 4",
			"506: unit_summon #6 of #6 life 1150 counts 1 food 6",
			"506: player_summon new summoned new of #6 life 600 counts 1 food 6",
			"510:   after unit_summon #6 life 1150 counts 1 food 4",
			"510:   after player_summon new life 600 counts 1 food 4",
			"536: player_death new dying new life 0 dead counts 0 food 4",
			"536: unit_summon #6 of #6 life 1150 counts 1 food 6",
			"536: player_summon new summoned new of #6 life 600 counts 1 food 6",
			"540:   after player_death new life 0 dead counts 1 food 4",
			"540:   after unit_summon #6 life 1150 counts 1 food 4",
			"540:   after player_summon new life 600 counts 1 food 4",
			"636: player_death new dying new life 0 dead counts 0 food 4",
			"640:   after player_death new life 0 dead counts 0 food 4",
			"650: widget death of #4",
			"650: player_death #4 dying #4 life 0 dead counts 0 food 4",
			"650: unit_death #4 dying #4 life 0 dead counts 0 food 4",
			"654:   after player_death #4 life 0 dead counts 0 food 4",
			"654:   after unit_death #4 life 0 dead counts 0 food 4" };

	private static final class Scene extends ContinuedGame.Story {
		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			final String unit = OldSaveWorld.FIGHTER + "\nacquire=0\nweapsOn=0\nregenHP=0\n";
			final String hero = unit + "type=\nSTR=22\nAGI=13\nINT=17\nPrimary=STR\nPropernames=First\nnameCount=1\ngoldcost=400\nbldtm=2\nmanaN=300\n";
			return "[x001]\n" + unit + "type=\n[x002]\n" + unit + "[x003]\n" + unit + "type=\nmovetp=fly\nmoveHeight=200\ntargType=air\ndeathType=2\n[x004]\n"
					+ unit + "type=\ndeathType=0\n[x0b1]\n" + unit + "isbldg=1\ndeathType=2\nRevive=1\nfmade=50\nfused=0\n[Xh01]\n" + hero
					+ "[Xh02]\n" + hero + "abilList=Aspl\n[ysum]\n" + unit + "type=\ndeathType=0\n";
		}

		@Override
		String abilities() {
			return "[Aspl]\ncode=AOsf\nlevels=1\nCost1=10\nCool1=1\nArea1=100\nDur1=5\nHeroDur1=5\nUnitID1=ysum\nBuffID1=Bsum\nDataB1=1\n";
		}

		@Override
		String misc() {
			return String.join("\n", "ReviveBaseFactor=1", "ReviveTimeFactor=1", "ReviveMaxTimeFactor=2", "HeroMaxReviveTime=120",
					"ReviveMaxFactor=4", "FoodCeiling=100", "ReviveRefundRate=1", "HeroReviveLifeFactor=1", "DecayTime=3", "BoneDecayTime=4",
					"DissipateTime=3");
		}

		@Override
		String script() {
			final StringBuilder text = new StringBuilder(String.join("\n", "globals", "unit array all", "integer count = 0", "endglobals",
					"native GetUnitTypeId takes unit u returns integer", "native GetWidgetLife takes widget w returns real",
					"native IsUnitType takes unit u, unittype t returns boolean", "native ConvertUnitType takes integer i returns unittype",
					"native GetOwningPlayer takes unit u returns player", "native GetPlayerId takes player p returns integer",
					"native GetPlayerTechCount takes player p, integer id, boolean b returns integer",
					"native GetPlayerState takes player p, playerstate s returns integer",
					"native ConvertPlayerState takes integer i returns playerstate", "native GetUnitCurrentOrder takes unit u returns integer",
					"native IsUnitHidden takes unit u returns boolean", "native GetKillingUnit takes nothing returns unit",
					"native TriggerSleepAction takes real r returns nothing", "native GetDyingUnit takes nothing returns unit", "native GetDecayingUnit takes nothing returns unit",
					"native GetRevivableUnit takes nothing returns unit", "native GetRevivingUnit takes nothing returns unit",
					"native GetSummonedUnit takes nothing returns unit", "native GetSummoningUnit takes nothing returns unit",
					"native TriggerRegisterUnitEvent takes trigger t, unit u, unitevent e returns event",
					"native TriggerRegisterDeathEvent takes trigger t, widget w returns event", "native ConvertUnitEvent takes integer i returns unitevent",
					"native CreateUnit takes player p, integer id, real x, real y, real f returns unit", "native R2I takes real r returns integer", "function Name takes unit u returns string", "local integer i = 0",
					"loop", "exitwhen i == count", "if all[i] == u then", "return \"#\" + I2S(i)",
					"endif", "set i = i + 1", "endloop", "return \"new\"", "endfunction",
					"function Role takes string role, unit u returns string", "if u == null then", "return \"\"", "endif", "return role + Name(u)",
					"endfunction", "function Look takes unit u returns string", "local string s = \" life \" + I2S(R2I(GetWidgetLife(u)))",
					"if IsUnitType(u, ConvertUnitType(1)) then", "set s = s + \" dead\"", "endif", "if IsUnitHidden(u) then",
					"set s = s + \" hidden\"", "endif",
					"set s = s + \" counts \" + I2S(GetPlayerTechCount(GetOwningPlayer(u), GetUnitTypeId(u), true)) + \" food \" + I2S(GetPlayerState(GetOwningPlayer(u), ConvertPlayerState(5)))",
					"return s", "endfunction", "function Both takes string what returns nothing", "local unit u = GetTriggerUnit()",
					"call Say(what + Name(u) + Role(\" by \", GetKillingUnit()) + Role(\" dying \", GetDyingUnit()) + Role(\" decaying \", GetDecayingUnit()) + Role(\" revivable \", GetRevivableUnit()) + Role(\" reviving \", GetRevivingUnit()) + Role(\" summoned \", GetSummonedUnit()) + Role(\" of \", GetSummoningUnit()) + Look(u))",
					"call TriggerSleepAction(0.01)", "call Say(\"  after \" + what + Name(u) + Look(u))", "set u = null", "endfunction", ""));
			final JassGameEventsWar3[] events = { JassGameEventsWar3.EVENT_PLAYER_UNIT_DEATH, JassGameEventsWar3.EVENT_PLAYER_UNIT_DECAY,
					JassGameEventsWar3.EVENT_PLAYER_HERO_REVIVABLE, JassGameEventsWar3.EVENT_PLAYER_HERO_REVIVE_START,
					JassGameEventsWar3.EVENT_PLAYER_HERO_REVIVE_CANCEL, JassGameEventsWar3.EVENT_PLAYER_HERO_REVIVE_FINISH,
					JassGameEventsWar3.EVENT_PLAYER_UNIT_SUMMON, JassGameEventsWar3.EVENT_UNIT_DEATH, JassGameEventsWar3.EVENT_UNIT_DECAY,
					JassGameEventsWar3.EVENT_UNIT_HERO_REVIVABLE, JassGameEventsWar3.EVENT_UNIT_HERO_REVIVE_START,
					JassGameEventsWar3.EVENT_UNIT_HERO_REVIVE_CANCEL, JassGameEventsWar3.EVENT_UNIT_HERO_REVIVE_FINISH,
					JassGameEventsWar3.EVENT_UNIT_SUMMON };
			for (int i = 0; i < events.length; i++) {
				text.append("function On" + i + " takes nothing returns nothing\ncall Both(\"" + events[i].name().replace("EVENT_", "").replace("PLAYER_UNIT", "PLAYER").toLowerCase()
						+ " \")\nendfunction\n");
			}
			text.append("function OnW takes nothing returns nothing\ncall Say(\"widget death of \" + Name(GetTriggerUnit()))\nendfunction\n");
			text.append("function Watch takes unit u returns nothing\nlocal trigger t\nset all[count] = u\nset count = count + 1\n");
			for (int i = 7; i < events.length; i++) {
				text.append("set t = CreateTrigger()\ncall TriggerRegisterUnitEvent(t, u, ConvertUnitEvent(" + events[i].getEventId()
						+ "))\ncall TriggerAddAction(t, function On" + i + ")\n");
			}
			text.append("set t = CreateTrigger()\ncall TriggerRegisterDeathEvent(t, u)\ncall TriggerAddAction(t, function OnW)\nendfunction\n");
			text.append("function main takes nothing returns nothing\nlocal trigger t\n");
			for (int i = 0; i < 7; i++) {
				text.append("set t = CreateTrigger()\ncall TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent(" + events[i].getEventId()
						+ "), null)\ncall TriggerAddAction(t, function On" + i + ")\n");
			}
			for (int i = 0; i < KINDS.length; i++) {
				text.append("call Watch(CreateUnit(Player(0), '" + KINDS[i] + "', " + (500 + (300 * i)) + ", 1000, 0))\n");
			}
			return text.append("set t = null\nendfunction\n").toString();
		}

		private static CUnit unit(final ContinuedGame game, final int kind) {
			return game.unit(KINDS[kind], 0, 0);
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			switch (step) {
			case 1:
				game.game.getPlayer(0).setGold(5000);
				break;
			case 10:
			case 200:
				unit(game, (step / 190)).kill(game.game);
				break;
			case 20:
				unit(game, 0).resurrect(game.game);
				break;
			case 30:
				unit(game, 0).setLife(game.game, 0);
				break;
			case 40:
				unit(game, 2).kill(game.game);
				unit(game, 3).kill(game.game);
				break;
			case 210:
				unit(game, 5).kill(game.game);
				break;
			case 215:
				unit(game, 5).reviveHeroAtPoint(game.game, 1500, 1500, false);
				break;
			case 220:
				unit(game, 5).kill(game.game);
				break;
			case 400:
			case 420:
				unit(game, 4).order(game.game, OrderIds.revive, unit(game, 5));
				break;
			case 410:
				unit(game, 4).order(game.game, OrderIds.cancel, null);
				break;
			case 500:
			case 530:
				game.order(unit(game, 6), "Aspl", OrderIds.spiritwolf, false);
				break;
			case 650:
				unit(game, 4).kill(game.game);
				break;
			default:
				break;
			}
		}
	}

	@Test
	void eachIsToldOnceAndInItsOrder() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Scene());
		game.playTo(END);
		game.close();
		assertEquals(String.join("\n", TOLD), String.join("\n", game.said));
	}

	@Test
	void theScriptHearsTheSameAfterASave() throws IOException {
		assertEquals("", ContinuedGame.differencesSavedAt(new Scene(), END, 9, 10, 25, 41, 100, 150, 210, 217, 280, 384, 401, 411, 430, 505, 532, 601, 652));
	}
}
