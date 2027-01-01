package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static com.etheller.warsmash.viewer5.handlers.w3x.save.ScriptedWorld.id;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.save.ScriptedWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/** What the natives for the level and the experience of a hero do, on the curve of 200, 500, 900, 1400 up to 5400. */
class HeroLevelNativesTest {
	private static final String NEW_HERO = "level 1 xp 0 points 1 attributes 22/13/17 life 1150/1150 mana 355/355";

	private ScriptedWorld world;
	private CUnit hero;

	@BeforeEach
	void open() throws IOException {
		final ScriptedWorld.Data data = new ScriptedWorld.Data();
		data.units = String.join("\n", "[Xh01]", ScriptedWorld.FIGHTER, "acquire=0", "HP=600", "regenHP=0", "STR=22",
				"AGI=13", "INT=17", "STRplus=2.7", "AGIplus=1.5", "INTplus=1.8", "Primary=STR", "manaN=100",
				"Propernames=First", "nameCount=1", "mana0=100", "heroAbilList=AHs1,AHs2,AHs3,AHs4");
		// Ten levels to learn, as a hero has no more points than that.
		final String skill = "]\ncode=AIab\nhero=1\nlevels=3\nreqLevel=1\nlevelSkip=2\nDataA1=1\nDataA2=2\nDataA3=3\n";
		data.abilities = "[AHs1" + skill + "[AHs2" + skill + "[AHs3" + skill
				+ "[AHs4]\ncode=AIab\nhero=1\nlevels=1\nreqLevel=6\nDataA1=5";
		data.misc = "NeedHeroXP=200\nNeedHeroXPFormulaA=1\nNeedHeroXPFormulaB=100\nMaxHeroLevel=10\n"
				+ "StrHitPointBonus=25\nIntManaBonus=15";
		data.script = String.join("\n", "type unitevent extends eventid",
				"native ConvertUnitEvent takes integer i returns unitevent",
				"native TriggerRegisterUnitEvent takes trigger t, unit u, unitevent e returns event",
				"native CreateUnit takes player p, integer id, real x, real y, real face returns unit",
				"native GetLevelingUnit takes nothing returns unit", "native GetLearningUnit takes nothing returns unit",
				"native GetLearnedSkill takes nothing returns integer",
				"native GetLearnedSkillLevel takes nothing returns integer",
				"native SetHeroLevel takes unit u, integer n, boolean b returns nothing",
				"native SetHeroXP takes unit u, integer n, boolean b returns nothing",
				"native AddHeroXP takes unit u, integer n, boolean b returns nothing",
				"native SelectHeroSkill takes unit u, integer id returns nothing",
				"native GetHeroLevel takes unit u returns integer", "native GetHeroXP takes unit u returns integer",
				"native GetHeroSkillPoints takes unit u returns integer",
				"native GetHeroStr takes unit u, boolean b returns integer",
				"native GetHeroAgi takes unit u, boolean b returns integer",
				"native GetHeroInt takes unit u, boolean b returns integer",
				"function Id takes unit u returns string", "if u == null then", "return \"none\"", "endif",
				"return I2S(GetHandleId(u))", "endfunction", "function Leveled takes string what returns nothing",
				"call Say(what + \" leveling \" + Id(GetLevelingUnit()) + \" to \" + I2S(GetHeroLevel(GetLevelingUnit())))",
				"endfunction", "function PlayerLevel takes nothing returns nothing", "call Leveled(\"player\")",
				"endfunction", "function UnitLevel takes nothing returns nothing", "call Leveled(\"unit\")", "endfunction",
				"function Skill takes nothing returns nothing",
				"call Say(\"learning \" + Id(GetLearningUnit()) + \" skill \" + I2S(GetLearnedSkill()) + \" at \""
						+ " + I2S(GetLearnedSkillLevel()) + \" leveling \" + Id(GetLevelingUnit()))",
				"endfunction", "function main takes nothing returns nothing", "local trigger t = CreateTrigger()",
				// The trigger of the unit is made first: the order does not come from that.
				"call TriggerRegisterUnitEvent(t, CreateUnit(Player(0), 'Xh01', 1000, 1000, 0), ConvertUnitEvent("
						+ JassGameEventsWar3.EVENT_UNIT_HERO_LEVEL.getEventId() + "))",
				"call TriggerAddAction(t, function UnitLevel)", "set t = CreateTrigger()",
				"call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent("
						+ JassGameEventsWar3.EVENT_PLAYER_HERO_LEVEL.getEventId() + "), null)",
				"call TriggerAddAction(t, function PlayerLevel)", "set t = CreateTrigger()",
				"call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent("
						+ JassGameEventsWar3.EVENT_PLAYER_HERO_SKILL.getEventId() + "), null)",
				"call TriggerAddAction(t, function Skill)", "set t = null", "endfunction", "");
		this.world = new ScriptedWorld(data);
		this.hero = this.world.game().getUnitsIncludingNew().get(0);
	}

	@AfterEach
	void close() {
		this.world.close();
	}

	private String state() {
		return "level " + this.world.integer("GetHeroLevel", this.hero) + " xp "
				+ this.world.integer("GetHeroXP", this.hero) + " points "
				+ this.world.integer("GetHeroSkillPoints", this.hero) + " attributes "
				+ this.world.integer("GetHeroStr", this.hero, true) + "/"
				+ this.world.integer("GetHeroAgi", this.hero, true) + "/"
				+ this.world.integer("GetHeroInt", this.hero, true) + " life " + Math.round(this.hero.getLife()) + "/"
				+ this.hero.getMaximumLife() + " mana " + Math.round(this.hero.getMana()) + "/"
				+ this.hero.getMaximumMana();
	}

	private void assertProgress(final int level, final int xp, final int points) {
		assertEquals(level + " " + xp + " " + points, this.world.integer("GetHeroLevel", this.hero) + " "
				+ this.world.integer("GetHeroXP", this.hero) + " "
				+ this.world.integer("GetHeroSkillPoints", this.hero));
	}

	private void setLevel(final int level) {
		this.world.call("SetHeroLevel", this.hero, level, false);
	}

	@Test
	void aLevelGivesTheGainsOfTheData() {
		assertEquals(NEW_HERO, state());
		setLevel(2);
		assertEquals("level 2 xp 200 points 2 attributes 24/14/18 life 1200/1200 mana 370/370", state());
	}

	/** The measured rule in the native: level 1 counts as level 2. */
	@Test
	void levelOneIsTakenForLevelTwo() {
		setLevel(1);
		assertProgress(2, 200, 2);
	}

	@Test
	void theLevelAHeroHasChangesNothing() {
		for (final int level : new int[] { 2, 6, 10 }) {
			setLevel(level);
			final String before = state();
			this.world.said();
			setLevel(level);
			assertEquals(before, state());
			assertEquals(List.of(), this.world.said());
		}
	}

	@Test
	void eachLevelTakesTheExperienceOfTheCurve() {
		final int[] needed = { 200, 500, 900, 1400 };
		for (int i = 0; i < needed.length; i++) {
			this.world.call("SetHeroXP", this.hero, needed[i] - 1, false);
			assertProgress(i + 1, needed[i] - 1, i + 1);
			this.world.call("AddHeroXP", this.hero, 1, false);
			assertProgress(i + 2, needed[i], i + 2);
		}
	}

	@Test
	void levelAndExperienceDoNotGoDown() {
		setLevel(5);
		assertProgress(5, 1400, 5);
		final String before = state();
		for (final int level : new int[] { 3, 5, 1, 0 }) {
			setLevel(level);
			assertEquals(before, state(), "SetHeroLevel " + level);
		}
		for (final int xp : new int[] { 0, 100 }) {
			this.world.call("SetHeroXP", this.hero, xp, false);
			assertEquals(before, state(), "SetHeroXP " + xp);
		}
	}

	@Test
	void theLastLevelKeepsTheExperienceItStartsAt() {
		setLevel(9);
		assertProgress(9, 4400, 9);
		this.world.call("AddHeroXP", this.hero, 1500, false);
		assertProgress(10, 5400, 10);
		this.world.call("AddHeroXP", this.hero, 300, false);
		assertProgress(10, 5400, 10);
		this.world.call("SetHeroXP", this.hero, 9000, false);
		assertProgress(10, 5400, 10);
	}

	@Test
	void theTriggerOfThePlayerHearsOfALevelBeforeThatOfTheUnit() {
		this.world.said();
		setLevel(2);
		final int id = this.hero.getScriptHandleId();
		assertEquals(List.of("player leveling " + id + " to 2", "unit leveling " + id + " to 2"), this.world.said());
	}

	@Test
	void theSkillEventNamesTheHeroAsLearningOnly() {
		this.world.said();
		this.world.call("SelectHeroSkill", this.hero, id("AHs1"));
		assertEquals(List.of("learning " + this.hero.getScriptHandleId() + " skill " + id("AHs1") + " at 1 leveling none"),
				this.world.said());
	}
}
