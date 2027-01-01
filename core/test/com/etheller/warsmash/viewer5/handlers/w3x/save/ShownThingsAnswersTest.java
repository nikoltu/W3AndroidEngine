package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.IOException;

import org.junit.jupiter.api.Test;

/**
 * The natives that only show or play something: they are taken in both languages, with a handle and with none, before and
 * after loading, leave the game the same on the machine of each player, and send the same to be shown.
 */
class ShownThingsAnswersTest {
	@Test
	void textTags() throws IOException {
		new ScriptAnswers("texttag t, texttag none").assertAnswers("set t = CreateTextTag()",
				"call SetTextTagText(t, \"words\", 0.02)", "call SetTextTagPos(t, 900.0, 900.0, 10.0)",
				"call SetTextTagColor(t, 1, 2, 300, 255)", "call SetTextTagAge(t, 1.0)", "call SetTextTagLifespan(t, 5.0)",
				"call SetTextTagFadepoint(t, 3.0)", "call SetTextTagPermanent(t, false)", "call SetTextTagSuspended(t, true)",
				"call SetTextTagSuspended(t, false)", "call SetTextTagVisibility(t, true)", "call SetTextTagVelocity(t, 0.1, 0.1)",
				"call SetTextTagColor(none, 1, 2, 3, 4)", "call SetTextTagAge(none, 1.0)", "call SetTextTagSuspended(none, true)",
				"call SetTextTagText(none, null, 0.0)", "---", "t == null = false");
	}

	@Test
	void minimapAndMessages() throws IOException {
		new ScriptAnswers("unit u, unit gone, destructable tree, item i").notSaved().assertAnswers("set u = CreateUnit(Player(0), 'x001', 900.0, 900.0, 0.0)",
						"set gone = CreateUnit(Player(0), 'x001', 1200.0, 900.0, 0.0)", "call RemoveUnit(gone)",
						"call PingMinimap(900.0, 900.0, 1.0)", "call PingMinimapEx(900.0, 900.0, 1.0, 1, 2, 3, true)",
						"call ClearTextMessages()", "call EnableMinimapFilterButtons(true, true)", "call SetAltMinimapIcon(\"own.blp\")",
						"call UnitSetUsesAltIcon(u, true)", "call UnitSetUsesAltIcon(null, true)", "call UnitAddIndicator(u, 1, 2, 3, 4)",
						"call UnitAddIndicator(gone, 1, 2, 3, 4)", "call UnitAddIndicator(null, 1, 2, 3, 4)",
						"call AddIndicator(null, 1, 2, 3, 4)", "call SetReservedLocalHeroButtons(1)", "call ForceCinematicSubtitles(true)",
						"call EnableSelect(true, false)", "call EnableDragSelect(true, true)", "call EnablePreSelect(true, true)",
						"call SetCreepCampFilterState(true)", "call EndCinematicScene()");
	}

	@Test
	void animations() throws IOException {
		new ScriptAnswers("unit u, unit none, unit gone").assertAnswers("set u = CreateUnit(Player(0), 'x001', 900.0, 900.0, 0.0)",
				"set gone = CreateUnit(Player(0), 'x001', 1200.0, 900.0, 0.0)", "call RemoveUnit(gone)",
				"call SetUnitAnimation(u, \"attack\")", "call SetUnitAnimation(u, null)", "call SetUnitAnimationByIndex(u, 1)",
				"call SetUnitAnimationByIndex(u, 999)", "call SetUnitAnimationByIndex(none, 1)", "call SetUnitAnimationByIndex(gone, 1)",
				"call SetUnitAnimationWithRarity(u, \"stand\", ConvertRarityControl(1))",
				"call SetUnitAnimationWithRarity(none, \"stand\", ConvertRarityControl(1))",
				"call SetUnitAnimationWithRarity(u, \"stand\", null)", "call QueueUnitAnimation(u, \"stand\")",
				"call QueueUnitAnimation(none, \"stand\")", "call ResetUnitAnimation(u)", "call ResetUnitAnimation(none)",
				"call ResetUnitLookAt(u)", "call ResetUnitLookAt(none)", "call BlzShowUnitTeamGlow(u, false)",
				"call BlzShowUnitTeamGlow(none, false)");
	}

	@Test
	void campaignAndMapNames() throws IOException {
		new ScriptAnswers("").notSaved().assertAnswers("call SetMapName(\"own\")", "call SetMapDescription(null)",
				"call SetEnemyStartLocPrioCount(0, 2)", "call SetEnemyStartLocPrio(0, 1, 2, ConvertStartLocPrio(1))",
				"call SetEnemyStartLocPrio(99, 1, 2, ConvertStartLocPrio(1))", "call SetEnemyStartLocPrio(0, 99, 2, null)",
				"call ForcePlayerStartLocation(Player(0), 1)", "call PreloadStart()", "call PreloadRefresh()", "call PreloadGenClear()");
	}
}
