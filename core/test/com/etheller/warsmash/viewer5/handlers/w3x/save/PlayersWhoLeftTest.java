package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;

/** Players who leave twice, are defeated twice or won, and the computer players a script starts in their places. */
class PlayersWhoLeftTest {
	private static final String SCRIPT = String.join("\n",
			"type mapcontrol extends handle", "type playerslotstate extends handle",
			"type playergameresult extends handle", "type playerevent extends eventid",
			"native TriggerSleepAction takes real r returns nothing", "native CreateTimer takes nothing returns timer",
			"native TimerStart takes timer t, real timeout, boolean periodic, code func returns nothing",
			"native GetPlayerController takes player p returns mapcontrol",
			"native ConvertMapControl takes integer i returns mapcontrol",
			"native SetPlayerController takes player p, mapcontrol c returns nothing",
			"native GetPlayerSlotState takes player p returns playerslotstate",
			"native ConvertPlayerGameResult takes integer i returns playergameresult",
			"native ConvertPlayerEvent takes integer i returns playerevent",
			"native TriggerRegisterPlayerEvent takes trigger t, player p, playerevent e returns event",
			"native GetTriggerPlayer takes nothing returns player", "native GetPlayerId takes player p returns integer",
			"native RemovePlayer takes player p, playergameresult r returns nothing",
			"native GetPlayerUnitCount takes player p, boolean b returns integer",
			"native CreateUnit takes player p, integer id, real x, real y, real f returns unit",
			"native SetUnitOwner takes unit u, player p, boolean c returns nothing",
			"native RemoveUnit takes unit u returns nothing",
			"native StartMeleeAI takes player p, string script returns nothing",
			"native CommandAI takes player p, integer c, integer d returns nothing", "globals", "unit array who",
			"integer steps = 0", "endglobals", "function State takes integer i returns string",
			"return \" slot \" + I2S(GetHandleId(GetPlayerSlotState(Player(i)))) + \" control \" + I2S(GetHandleId(GetPlayerController(Player(i)))) + \" units \" + I2S(GetPlayerUnitCount(Player(i), true))",
			"endfunction", "function Tell takes nothing returns nothing",
			"local integer i = GetPlayerId(GetTriggerPlayer())",
			"call Say(\"event \" + I2S(GetHandleId(GetTriggerEventId())) + \" of \" + I2S(i) + State(i))",
			"call TriggerSleepAction(0.1)",
			"call Say(\"after the event \" + I2S(GetPlayerId(GetTriggerPlayer())) + State(i))", "if i == 1 then",
			"call SetUnitOwner(who[1], Player(0), true)", "call RemoveUnit(who[3])",
			"call SetPlayerController(Player(1), ConvertMapControl(1))", "call StartMeleeAI(Player(1), \"after.ai\")",
			"endif", "endfunction", "function Watch takes nothing returns nothing", "set steps = steps + 1",
			"call Say(\"1\" + State(1) + \" 2\" + State(2))", "call CommandAI(Player(1), steps, 0)",
			"if steps == 6 then", "call RemovePlayer(Player(2), ConvertPlayerGameResult(1))",
			"call RemovePlayer(Player(2), ConvertPlayerGameResult(1))", "call Say(\"removed\" + State(2))",
			"call StartMeleeAI(Player(2), \"after.ai\")", "elseif steps == 8 then",
			"call RemovePlayer(Player(1), ConvertPlayerGameResult(1))", "elseif steps == 9 then",
			"call RemovePlayer(Player(0), ConvertPlayerGameResult(0))", "call Say(\"won\" + State(0))",
			"call RemovePlayer(Player(0), ConvertPlayerGameResult(1))", "call Say(\"lost\" + State(0))", "endif",
			"endfunction", "function main takes nothing returns nothing", "local integer i = 0",
			"local trigger t = CreateTrigger()", "loop", "exitwhen i == 6",
			"set who[i] = CreateUnit(Player(i - (i / 3) * 3), 'x001', 300.0 * i, 0, 0)", "set i = i + 1", "endloop",
			"set i = 0", "loop", "exitwhen i == 3",
			"call TriggerRegisterPlayerEvent(t, Player(i), ConvertPlayerEvent(13))",
			"call TriggerRegisterPlayerEvent(t, Player(i), ConvertPlayerEvent(14))",
			"call TriggerRegisterPlayerEvent(t, Player(i), ConvertPlayerEvent(15))", "set i = i + 1", "endloop",
			"call TriggerAddAction(t, function Tell)", "call TimerStart(CreateTimer(), 0.35, true, function Watch)",
			"endfunction", "");

	private static final class Leaving extends SameScriptBothWays.Told {
		Leaving() {
			super(SCRIPT);
		}

		@Override
		void placed(final ContinuedGame game) {
			for (int player = 0; player < 3; player++) {
				game.game.getPlayer(player).setController(CMapControl.USER);
				game.game.getPlayer(player).setSlotState(CPlayerSlotState.PLAYING);
			}
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if ((step == 10) || (step == 30)) {
				game.command(1, player -> player.leaveGame());
			}
			else if (step == 50) {
				game.command(2, player -> player.leaveGame());
			}
		}

		@Override
		Map<String, String> files() {
			return Map.of("Scripts\\common.ai",
					"native Sleep takes real seconds returns nothing\nnative GetAiPlayer takes nothing returns integer\n"
							+ "native CommandsWaiting takes nothing returns integer\n",
					"after.ai",
					"function main takes nothing returns nothing\nloop\n"
							+ "call Say(\"ai \" + I2S(GetAiPlayer()) + \" has \" + I2S(CommandsWaiting()))\n"
							+ "call Sleep(0.5)\nendloop\nendfunction\n");
		}
	}

	@Test
	void aPlayerGoesOnceAndAComputerPlayerTakesThePlace() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Leaving());
		game.playTo(60);
		assertEquals(List.of("7: 1 slot 1 control 0 units 2 2 slot 1 control 0 units 2", "10: event 15 of 1 slot 2 control 0 units 2",
				"14: 1 slot 2 control 0 units 2 2 slot 1 control 0 units 2",
				"15: after the event 1 slot 2 control 0 units 2", "15: ai 1 has 0",
				"21: 1 slot 2 control 1 units 1 2 slot 1 control 0 units 2", "25: ai 1 has 1",
				"28: 1 slot 2 control 1 units 1 2 slot 1 control 0 units 2",
				"35: 1 slot 2 control 1 units 1 2 slot 1 control 0 units 2", "35: ai 1 has 3",
				"42: 1 slot 2 control 1 units 1 2 slot 1 control 0 units 2", "42: event 13 of 2 slot 2 control 0 units 2",
				"42: removed slot 2 control 0 units 2", "42: ai 2 has 0", "45: ai 1 has 4",
				"47: after the event 2 slot 2 control 0 units 2",
				"49: 1 slot 2 control 1 units 1 2 slot 2 control 0 units 2", "52: ai 2 has 0", "55: ai 1 has 5",
				"56: 1 slot 2 control 1 units 1 2 slot 2 control 0 units 2"), game.said);
		game.close();
		SameScriptBothWays.assertAlike(Leaving::new, 90, 5, 12, 20, 45, 52);
	}
}
