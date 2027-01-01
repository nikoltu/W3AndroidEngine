package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.SingleOrderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellItems;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellUnits;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandCodec;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandLog;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;

/**
 * Two players who press at random what the buttons of their units offer, in one kind of world. All that happens comes
 * from their commands: what a map does to the units it does when a player says so. So the commands of a game are all
 * there is to it, and any part of them is a game too.
 */
class RandomWorld extends ContinuedGameTest.Scripted {
	enum Kind {
		HEROES, TRANSPORTS, BURROWS, MINES, NIGHT, TAVERN, TOWN, GIVEN, SPELLS, LISTENER, LUA, SHORES, EDGE, SIGHT, FORMS, FIELDS, COMPUTER,
		COMPUTER_ORC, COMPUTER_UNDEAD, COMPUTER_ELF;

		boolean hasComputer() {
			return ordinal() >= COMPUTER.ordinal();
		}
	}

	private static final int PASSIVE = 15;
	private static final int CREEPS = 12;
	private static final int MOST_UNITS = 90;
	private static final int SHORE = 56;
	private static final short DEEP = 0x0A;
	private static final short LAND = 0x40;

	private static final String[] CASTS = { "AHtb", "AHbz", "AOcl", "AHwe", "Arai", "Aslo", "Abrf", "AEme", "AHfs", "AOeq" };
	private static final int[] PLAIN = { OrderIds.smart, OrderIds.attack, OrderIds.move, OrderIds.patrol };
	private static final int DEEDS = 18;
	/** And those that change what a unit or a player is, in the kinds that came later. */
	private static final int ALL_DEEDS = 42;
	/** Spells of a target, a point or none that hide, show or change, besides those of {@link #CASTS}. */
	private static final String[] HIDES = { "Aivs", "AOwk", "Afae", "Aeye", "Agho" };
	private static final String[] CHANGES = { "Aply", "AOhx", "Aetf", "Acyc", "Aens", "AIil" };

	/** The deeds from 18 on; those of the players' number come first. */
	private static final String CHANGE_SCRIPT = String.join("\n", "type unitstate extends handle",
			"type unitrealfield extends handle", "type unitintegerfield extends handle", "type ability extends handle",
			"type abilityreallevelfield extends handle", "type attacktype extends handle", "type damagetype extends handle",
			"type weapontype extends handle", "native ConvertUnitState takes integer i returns unitstate",
			"native ConvertUnitRealField takes integer i returns unitrealfield",
			"native ConvertUnitIntegerField takes integer i returns unitintegerfield",
			"native ConvertAbilityRealLevelField takes integer i returns abilityreallevelfield",
			"native ConvertAttackType takes integer i returns attacktype",
			"native ConvertDamageType takes integer i returns damagetype",
			"native ConvertWeaponType takes integer i returns weapontype",
			"native SetUnitMoveSpeed takes unit u, real r returns nothing",
			"native SetPlayerHandicap takes player p, real r returns nothing",
			"native SetPlayerHandicapXP takes player p, real r returns nothing",
			"native SetPlayerTechResearched takes player p, integer i, integer level returns nothing",
			"native SetUnitAcquireRange takes unit u, real r returns nothing",
			"native BlzSetUnitMaxHP takes unit u, integer i returns nothing",
			"native BlzSetUnitMaxMana takes unit u, integer i returns nothing",
			"native BlzSetUnitArmor takes unit u, real r returns nothing",
			"native BlzSetUnitBaseDamage takes unit u, integer i, integer w returns nothing",
			"native BlzSetUnitAttackCooldown takes unit u, real r, integer w returns nothing",
			"native BlzSetUnitRealField takes unit u, unitrealfield f, real r returns boolean",
			"native BlzSetUnitIntegerField takes unit u, unitintegerfield f, integer i returns boolean",
			"native BlzGetUnitAbilityByIndex takes unit u, integer i returns ability",
			"native BlzSetAbilityRealLevelField takes ability a, abilityreallevelfield f, integer level, real r returns boolean",
			"native BlzUnitDisableAbility takes unit u, integer i, boolean b, boolean h returns nothing",
			"native SetPlayerAbilityAvailable takes player p, integer i, boolean b returns nothing",
			"native SetUnitPathing takes unit u, boolean b returns nothing",
			"native SetUnitFlyHeight takes unit u, real h, real rate returns nothing",
			"native SetUnitX takes unit u, real x returns nothing", "native SetUnitY takes unit u, real y returns nothing",
			"native UnitDamageTarget takes unit u, widget w, real r, boolean a, boolean b, attacktype t, damagetype d, weapontype k returns boolean",
			"native SetHeroLevel takes unit u, integer level, boolean show returns nothing",
			"native SetUnitAbilityLevel takes unit u, integer i, integer level returns integer",
			"native SetUnitState takes unit u, unitstate s, real r returns nothing",
			"native UnitShareVision takes unit u, player p, boolean b returns nothing",
			"native SetUnitTimeScale takes unit u, real r returns nothing",
			"native SetUnitTurnSpeed takes unit u, real r returns nothing",
			"function Spell takes integer n returns integer", "if n == 0 then", "return 'Apiv'", "elseif n == 1 then",
			"return 'Atru'", "elseif n == 2 then", "return 'Ashm'", "elseif n == 3 then", "return 'Aply'",
			"elseif n == 4 then", "return 'AEme'", "elseif n == 5 then", "return 'Abrf'", "elseif n == 6 then",
			"return 'AHad'", "elseif n == 7 then", "return 'AOwk'", "endif", "return 'AHtb'", "endfunction", //
			"function GiveAway takes nothing returns nothing",
			"if GetOwningPlayer(GetEnumUnit()) == Player(wanted) then", "call SetUnitOwner(GetEnumUnit(), Player(1 - wanted), true)",
			"endif", "endfunction", //
			"function Change takes integer deed, unit u, integer n returns nothing",
			"local boolean even = (n / 2) * 2 == n", "local integer of = n - (n / 9) * 9", "local group g = null",
			"if deed == 18 then", "call SetUnitMoveSpeed(u, n)", "elseif deed == 19 then",
			"call SetPlayerHandicap(GetOwningPlayer(u), 0.5 + n * 0.001)", "elseif deed == 20 then",
			"call SetPlayerTechResearched(GetOwningPlayer(u), 'Rx01', n - (n / 4) * 4)", "elseif deed == 21 then",
			"call SetUnitAcquireRange(u, n)", "elseif deed == 22 then", "call BlzSetUnitMaxHP(u, 50 + n)",
			"elseif deed == 23 then", "if of < 3 then", "call BlzSetUnitRealField(u, ConvertUnitRealField('uhpr'), of)",
			"elseif of < 6 then", "call BlzSetUnitRealField(u, ConvertUnitRealField('ufyh'), n)", "else",
			"call BlzSetUnitRealField(u, ConvertUnitRealField('udfc'), of)", "endif", "elseif deed == 24 then", "if of < 5 then",
			"call BlzSetUnitIntegerField(u, ConvertUnitIntegerField('udty'), of)", "else",
			"call BlzSetUnitIntegerField(u, ConvertUnitIntegerField('uhrt'), of - 5)", "endif", "elseif deed == 25 then",
			"call BlzSetUnitMaxMana(u, n)", "elseif deed == 26 then", "call BlzSetUnitArmor(u, of - 3)",
			"elseif deed == 27 then", "call BlzSetUnitBaseDamage(u, of * 5, 0)", "elseif deed == 28 then",
			"call BlzSetUnitAttackCooldown(u, 0.2 + of * 0.2, 0)", "elseif deed == 29 then",
			"if BlzGetUnitAbilityByIndex(u, of) != null then", "if even then",
			"call BlzSetAbilityRealLevelField(BlzGetUnitAbilityByIndex(u, of), ConvertAbilityRealLevelField('acdn'), 0, of * 0.3)",
			"else",
			"call BlzSetAbilityRealLevelField(BlzGetUnitAbilityByIndex(u, of), ConvertAbilityRealLevelField('adur'), 0, of * 0.3)",
			"endif", "endif", "elseif deed == 30 then", "call BlzUnitDisableAbility(u, Spell(of), even, false)",
			"elseif deed == 31 then", "call SetPlayerAbilityAvailable(GetOwningPlayer(u), Spell(of), even)",
			"elseif deed == 32 then", "set wanted = n - (n / 2) * 2", "set g = CreateGroup()",
			"call GroupEnumUnitsInRect(g, Rect(-9999, -9999, 9999, 9999), null)", "call ForGroup(g, function GiveAway)",
			"call DestroyGroup(g)", "elseif deed == 33 then", "call SetUnitPathing(u, even)", "elseif deed == 34 then",
			"call SetUnitFlyHeight(u, n * 0.5, of * 100)", "elseif deed == 35 then", "call SetUnitX(u, -200 + n * 5)",
			"call SetUnitY(u, -200 + (n - (n / 30) * 30) * 150)", "elseif deed == 36 then",
			"if lastOne != null then",
			"call UnitDamageTarget(lastOne, u, n * 0.3, even, false, ConvertAttackType(of - (of / 7) * 7), ConvertDamageType(4), null)",
			"endif", "elseif deed == 37 then", "call SetHeroLevel(u, 1 + of, true)",
			"call SetUnitAbilityLevel(u, 'AHtb', of)", "elseif deed == 38 then",
			"call SetUnitState(u, ConvertUnitState(2), n)", "elseif deed == 39 then",
			"call UnitShareVision(u, Player(of - (of / 2) * 2), n < 450)", "elseif deed == 40 then", "if even then",
			"call UnitAddAbility(u, Spell(of))", "else", "call UnitRemoveAbility(u, Spell(of))", "endif",
			"elseif deed == 41 then", "if of < 3 then", "call SetUnitTurnSpeed(u, 0.1 + of * 0.3)", "else",
			"call SetPlayerHandicapXP(GetOwningPlayer(u), of * 0.2)", "endif", "endif", "set lastOne = u", "endfunction", "");

	/** What a player says for the map to do: "-d", the deed, the unit's place among all units, and a number. */
	private static final String SCRIPT = String.join("\n", "type alliancetype extends handle",
			"type fgamestate extends handle", "native ConvertAllianceType takes integer i returns alliancetype",
			"native ConvertFGameState takes integer i returns fgamestate",
			"native SetFloatGameState takes fgamestate s, real r returns nothing",
			"native SetPlayerAlliance takes player p, player o, alliancetype a, boolean b returns nothing",
			"native TriggerRegisterPlayerChatEvent takes trigger t, player p, string s, boolean exact returns event",
			"native GetEventPlayerChatString takes nothing returns string",
			"native SubString takes string s, integer a, integer b returns string", "native S2I takes string s returns integer",
			"native SetUnitOwner takes unit u, player p, boolean b returns nothing",
			"native PauseUnit takes unit u, boolean b returns nothing", "native ShowUnit takes unit u, boolean b returns nothing",
			"native SetUnitPosition takes unit u, real x, real y returns nothing",
			"native SetWidgetLife takes widget w, real r returns nothing",
			"native UnitAddItemById takes unit u, integer i returns item",
			"native CreateItem takes integer i, real x, real y returns item",
			"native UnitApplyTimedLife takes unit u, integer b, real t returns nothing",
			"native SetUnitInvulnerable takes unit u, boolean b returns nothing",
			"native ReviveHero takes unit u, real x, real y, boolean b returns boolean",
			"native IssueImmediateOrder takes unit u, string o returns boolean",
			"native IssueTargetOrder takes unit u, string o, widget w returns boolean",
			"native UnitRemoveItem takes unit u, item i returns nothing", "native RemoveItem takes item i returns nothing",
			"native UnitItemInSlot takes unit u, integer s returns item",
			"native UnitRemoveBuffs takes unit u, boolean a, boolean b returns nothing",
			"native UnitAddAbility takes unit u, integer a returns boolean",
			"native UnitRemoveAbility takes unit u, integer a returns boolean",
			"native GetUnitY takes unit u returns real", "native UnitWakeUp takes unit u returns nothing",
			"native SetUnitExploded takes unit u, boolean b returns nothing", "globals", "integer at = 0", "integer wanted = 0",
			"unit found = null", "unit lastOne = null", "integer heard = 0", "boolean busy = false", "integer waiting = 0",
			"endglobals", "function Count takes nothing returns nothing", "if at == wanted then", "set found = GetEnumUnit()",
			"endif", "set at = at + 1", "endfunction", //
			"function Pick takes integer number returns unit", "local group g = CreateGroup()", "set at = 0",
			"set wanted = number", "set found = null", "call GroupEnumUnitsInRect(g, Rect(0, 0, 4096, 4096), null)",
			"call ForGroup(g, function Count)", "call DestroyGroup(g)", "set g = null", "return found", "endfunction", //
			"function Deed takes integer deed, unit u, integer n returns nothing",
			"local boolean even = (n / 2) * 2 == n", "local real x = 300 + n * 3", "local real y = 300 + (n - (n / 30) * 30) * 100",
			"local integer side = n - (n / 3) * 3", "if side == 2 then", "set side = 12", "endif", //
			"if deed == 7 then", "call SetFloatGameState(ConvertFGameState(2), n - (n / 24) * 24)", "return",
			"elseif deed == 9 then",
			"call SetPlayerAlliance(Player(n - (n / 2) * 2), Player(1 - (n - (n / 2) * 2)), ConvertAllianceType(n / 4 - (n / 32) * 8), (n / 2 - (n / 4) * 2) == 1)",
			"return", "elseif deed == 16 then", "call CreateItem('xi01' + n - (n / 3) * 3, x, y)", "return", "endif",
			"if u == null then", "return", "endif", //
			"if deed == 0 then", "call SetUnitOwner(u, Player(side), true)", "elseif deed == 1 then", "call KillUnit(u)",
			"elseif deed == 2 then", "call RemoveUnit(u)", "elseif deed == 3 then", "call PauseUnit(u, even)",
			"elseif deed == 4 then", "call ShowUnit(u, even)", "elseif deed == 5 then", "call SetUnitPosition(u, x, y)",
			"elseif deed == 6 then", "call SetWidgetLife(u, 5)", "elseif deed == 8 then",
			"call UnitAddItemById(u, 'xi01' + n - (n / 3) * 3)", "elseif deed == 10 then",
			"call UnitApplyTimedLife(u, 'BTLF', 0.5 + n * 0.004)", "elseif deed == 11 then",
			"set lastOne = CreateUnit(GetOwningPlayer(u), 'x001', x, y, 0)", "elseif deed == 12 then",
			"call SetUnitInvulnerable(u, even)", "elseif deed == 13 then", "call ReviveHero(u, x, y, false)",
			"elseif deed == 14 then", "call RemoveItem(UnitItemInSlot(u, side))", "elseif deed == 15 then",
			"call UnitRemoveBuffs(u, true, true)", "elseif deed == 17 then", "if even then", "call UnitAddAbility(u, 'Aslo')",
			"else", "call UnitRemoveAbility(u, 'Aslo')", "endif", "endif", "endfunction", //
			"function Told takes nothing returns nothing", "local string s = GetEventPlayerChatString()",
			"call Deed(S2I(SubString(s, 2, 4)), Pick(S2I(SubString(s, 4, 7))), S2I(SubString(s, 7, 10)))",
			"call Say(\"did \" + s)", "endfunction", //
			"function Later takes unit u, integer n returns nothing", "set waiting = waiting + 1",
			"call TriggerSleepAction(0.1 + (n - (n / 7) * 7) * 0.15)", "set waiting = waiting - 1",
			"call IssuePointOrder(u, \"move\", GetUnitX(u) + 100, GetUnitY(u) + 60)", "endfunction", //
			"function OrderBack takes nothing returns nothing", "local unit u = GetTriggerUnit()", "local integer n",
			"local integer what", "set heard = heard + 1", "set n = heard", "set what = n - (n / 41) * 41", "if not busy then",
			"set busy = true", "if what > 11 and what < 37 then", "call Say(\"did back \" + I2S(what))", "endif", "if what == 1 then", "call IssueImmediateOrder(u, \"stop\")", "elseif what == 5 then",
			"call IssuePointOrder(u, \"move\", 300 + (n - (n / 90) * 90) * 30, 900)", "elseif what == 9 then",
			"call IssueTargetOrder(u, \"attack\", lastOne)", "elseif what == 12 then", "call KillUnit(u)",
			"elseif what == 15 then", "call RemoveUnit(u)", "elseif what == 18 then",
			"call Deed(0, u, n - (n / 900) * 900)", "elseif what == 21 then", "call Deed(3, u, n)", "elseif what == 24 then",
			"call Deed(4, u, n)", "elseif what == 27 then", "call Deed(5, u, n - (n / 900) * 900)", "elseif what == 30 then",
			"call IssueTargetOrder(u, \"smart\", lastOne)", "elseif what == 33 then", "call Deed(8, u, n)",
			"elseif what == 36 then", "call Deed(11, u, n - (n / 900) * 900)", "endif", "set lastOne = u", "set busy = false",
			"if what == 39 and waiting < 20 then", "call Later(u, n)", "endif", "endif", "set u = null", "endfunction", //
			"function HearBack takes integer first, integer last returns nothing", "local trigger t = CreateTrigger()",
			"loop", "exitwhen first > last",
			"call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent(first), null)",
			"call TriggerRegisterPlayerUnitEvent(t, Player(1), ConvertPlayerUnitEvent(first), null)",
			"set first = first + 1", "endloop", "call TriggerAddAction(t, function OrderBack)", "set t = null", "endfunction", //
			"function main takes nothing returns nothing", "local trigger t = CreateTrigger()",
			"call TriggerRegisterPlayerChatEvent(t, Player(0), \"-d\", false)",
			"call TriggerRegisterPlayerChatEvent(t, Player(1), \"-d\", false)", "call TriggerAddAction(t, function Told)",
			"call HearAllUnits()", "set t = CreateTrigger()",
			"call TriggerRegisterPlayerUnitEvent(t, Player(15), ConvertPlayerUnitEvent(269), null)",
			"call TriggerRegisterPlayerUnitEvent(t, Player(15), ConvertPlayerUnitEvent(271), null)",
			"call TriggerRegisterPlayerUnitEvent(t, Player(15), ConvertPlayerUnitEvent(20), null)",
			"call TriggerAddAction(t, function SaidUnitEvent)", "//LISTEN", "set t = null", "endfunction");

	final Kind kind;
	private final int seed;
	private final int lastPress;
	private final List<CPlayerCommandLog.Entry> commands;
	private boolean hasScreen;
	private int looks;
	private ContinuedGame game;

	/** A game whose players press until that step, each number its own game. */
	RandomWorld(final Kind kind, final int seed, final int lastPress) {
		this(kind, seed, lastPress, null);
	}

	/** The game of these commands. */
	RandomWorld(final Kind kind, final List<CPlayerCommandLog.Entry> commands) {
		this(kind, 0, 0, commands);
	}

	/** A game of a found fault that needs a script of its own: more functions, and what main calls. */
	RandomWorld(final Kind kind, final String functions, final String start) {
		super(SCRIPT.replace("function main ", functions + "\nfunction main ").replace("//LISTEN", start));
		this.kind = kind;
		this.seed = 0;
		this.lastPress = 0;
		this.commands = null;
	}

	/**
	 * The same game before a screen, with more functions in its script and more that main calls.
	 *
	 * @param looks the number of the texts and pictures of the map, which change nothing of the game
	 */
	RandomWorld(final Kind kind, final List<CPlayerCommandLog.Entry> commands, final String functions,
			final String start, final int looks) {
		this(kind, 0, 0, commands, scriptOf(kind).replace("function main ",
				functions + "\nfunction main ").replaceFirst("(?s)set t = null\\s*endfunction\\s*$", start + "\nendfunction"));
		this.hasScreen = true;
		this.looks = looks;
	}

	private RandomWorld(final Kind kind, final int seed, final int lastPress,
			final List<CPlayerCommandLog.Entry> commands) {
		this(kind, seed, lastPress, commands, scriptOf(kind));
	}

	private RandomWorld(final Kind kind, final int seed, final int lastPress,
			final List<CPlayerCommandLog.Entry> commands, final String script) {
		super(script);
		this.kind = kind;
		this.seed = seed;
		this.lastPress = lastPress;
		this.commands = commands;
	}

	private static String scriptOf(final Kind kind) {
		if (listens(kind)) {
			return SCRIPT.replace("//LISTEN", "call HearBack(18, 51)\ncall HearBack(269, 277)");
		}
		if (kind.ordinal() < Kind.SHORES.ordinal()) {
			return SCRIPT;
		}
		return SCRIPT.replace("function Deed ", CHANGE_SCRIPT + "function Deed ").replace("if deed == 0 then",
				"if deed > 17 then\ncall Change(deed, u, n)\nelseif deed == 0 then");
	}

	private static boolean listens(final Kind kind) {
		return (kind == Kind.LISTENER) || (kind == Kind.LUA);
	}

	@Override
	boolean inLua() {
		return this.kind == Kind.LUA;
	}

	@Override
	boolean needsDescribedSpells() {
		return true;
	}

	@Override
	OldSaveWorld.Ground ground() {
		// Water in the west for the ships.
		return (this.kind == Kind.TRANSPORTS) || (this.kind == Kind.SHORES) ? (x, y) -> x < SHORE ? DEEP : LAND : super.ground();
	}

	@Override
	boolean hasScreen() {
		return this.hasScreen;
	}

	/** The rows with texts, pictures and sounds of their own, each in a language and a size. */
	private String look(final String rows) {
		if (this.looks == 0) {
			return rows;
		}
		final StringBuilder text = new StringBuilder(rows).append('\n');
		final Matcher row = Pattern.compile("(?m)^\\[(\\w{4})\\]").matcher(rows);
		final String[] words = { "Soldat \u00df", "\u58eb\u5175", "\u0421\u043e\u043b\u0434\u0430\u0442", "I\u0307\u0131" };
		while (row.find()) {
			final String name = words[(this.looks + row.start()) % words.length] + " " + this.looks;
			text.append('[').append(row.group(1)).append("]\nName=").append(name).append("\nEditorSuffix=").append(name)
					.append("\nTip=").append(name).append("\nUbertip=").append(name).append(" |cffffcc00").append(name)
					.append("|r\nUntip=").append(name).append("\nDescription=").append(name).append("\nHotkey=")
					.append((char) ('A' + this.looks)).append("\nButtonpos=").append(this.looks % 4).append(",1\nArt=own")
					.append(this.looks).append(".blp\nfile=own").append(this.looks).append("\nscale=").append(1 + this.looks)
					.append("\nmodelScale=").append(0.5f * this.looks).append("\nred=").append(20 * this.looks)
					.append("\nunitSound=Own").append(this.looks).append("\nunitShadow=Own").append(this.looks)
					.append("\nshadowW=").append(50 * this.looks).append("\nselZ=").append(this.looks).append("\nwalk=")
					.append(100 + this.looks).append("\nrun=").append(200 + this.looks).append("\nblend=0.").append(this.looks)
					.append("\nTargetArt=own").append(this.looks).append(".mdl\nCasterArt=own").append(this.looks)
					.append(".mdl\nEffectsound=Own").append(this.looks).append('\n');
		}
		return text.toString();
	}

	@Override
	String units() {
		return look(ownUnits());
	}

	private String ownUnits() {
		final String unit = "\n" + OldSaveWorld.FIGHTER
				+ "\nHP=300\nlumbercost=10\nstockMax=2\nstockRegen=2\nstockStart=0\nbldtm=1\ncargoSize=1\n";
		final String quiet = unit + "acquire=0\n";
		final String missile = "rangeN1=500\nweapTp1=missile\nMissilespeed=600\nMissilearc=0.1\nlaunchZ=60\nMissileHoming=1\n";
		final String worker = (quiet + "type=peon\nBuilds=x0b2,x0b5" + (this.kind.hasComputer() ? ",x0b1,x0b4,x0h1" : "")
				+ "\nabilList=").replace("race=human", "race=" + raceOfWorkers());
		final String hero = quiet + "STR=22\nAGI=13\nINT=17\nSTRplus=2\nAGIplus=1.5\nINTplus=1.7\nPrimary=STR\nmanaN=100"
				+ "\nPropernames=First\nnameCount=1\nabilList=AInv\nheroAbilList=AHtb,AHbz,AHfs\nfused=5\nstockMax=1\n";
		final String building = "\nisbldg=1\ndefType=fort\ncollision=72\nsight=900\nnsight=600\ntargType=structure"
				+ "\ntype=mechanical\npathTex=own4\nHP=700\nrace=human\ndeath=2\nregenType=always\nregenHP=0.5\ngoldcost=60"
				+ "\nlumbercost=20\nbldtm=2\nreptm=2\ngoldRep=60\nlumberRep=20\npreventPlace=unbuildable\n";
		return "[x001]" + unit + "upgrades=Rx01\n[x00s]" + unit + "fused=0\n[x00f]" + quiet + "manaN=2000\n[x002]" + worker + "Ahar,Arep\n[x003]" + worker + "Aaha\n[x004]" + unit + missile
				+ "[x005]" + worker + "Awha\n[x006]" + unit + "movetp=fly\nmoveHeight=200\nfused=3\n[x00c]" + quiet
				+ "manaN=2000\nmana0=2000\nregenMana=5\nabilList=AHad," + String.join(",", CASTS) + "\n[x00w]" + unit
				+ "canSleep=1\nregenHP=2\nbountydice=2\nbountysides=3\nbountyplba=10\n[x0t1]" + quiet.replace("movetp=foot", "movetp=float")
				+ "collision=32\nabilList=Acar,Aloa,Adro\n[x0z1]" + quiet.replace("movetp=foot", "movetp=fly")
				+ "moveHeight=200\nabilList=Acar,Aloa,Adro\n[Xh01]" + hero + "[Xh02]" + hero + "[x0h1]" + building
				+ "type=townhall\nfmade=40\nTrains=x002,x003,x005\nabilList=Artn,Abtl\n[x0b1]" + building
				+ "Trains=x001,x004,x006,x00c\nResearches=Rx01,Rx02\nUpgrade=x0b3\n[x0b2]" + building
				+ "weapsOn=1\natkType1=pierce\ncool1=1\ndmgpt1=0.3\ndmgplus1=20\ndice1=1\nsides1=5\ntargs1=ground\nacquire=700\n"
				+ missile + "[x0b3]" + building + "goldcost=110\nlumbercost=50\nTrains=x001,x004\nResearches=Rx01,Rx02\n[x0b4]" + building
				+ "Trains=Xh01,Xh02\nRevive=1\n[x0b5]" + building + "fmade=4\n[x0u1]" + building
				+ "weapsOn=1\nabilList=Abun,Astd\nrangeN1=700\ncool1=2\ndmgplus1=20\ndice1=1\nsides1=3\ntargs1=ground\nacquire=700\n"
				+ "[x0r1]" + building + "type=ancient\nTrains=x001,x005\nabilList=Aro9,Aent\nmovetp=foot\nspd=100\nturnRate=0.5\n"
				+ "[x0m1]" + building + "abilList=Agld\nrace=commoner\n[x0m2]" + building + "abilList=Abgm\n[x0m3]" + building
				+ "abilList=Aegm,Aenc,Aloa\n[x0s1]" + building
				+ "abilList=Aneu,Apit\nSellitems=xi01,xi02,xi03,xi04\nSellunits=x001,x006\n[x0s2]" + building
				+ "abilList=Aneu,Asud,Aawa\nSellunits=Xh01,Xh02,x004\n[x0s3]" + building
				+ "abilList=Aneu,Asid\n[x0s4]" + building + "abilList=Aneu,Asud\nSellunits=x006,x00c,x0z1\n[x0f1]" + building
				+ "abilList=Xfou\n" + laterUnits(quiet, unit, missile, building);
	}

	private String laterUnits(final String quiet, final String unit, final String missile, final String building) {
		if (this.kind.ordinal() < Kind.SHORES.ordinal()) {
			return "";
		}
		final String caster = quiet + "manaN=2000\nmana0=2000\nregenMana=5\nabilList=";
		final String text = "[x0a1]" + unit.replace("movetp=foot", "movetp=amph") + "[x0a2]"
				+ unit.replace("movetp=foot", "movetp=float") + missile + "collision=32\ntargs1=ground,structure,air\n[x0a3]"
				+ unit.replace("movetp=foot", "movetp=hover") + "[x0i1]" + caster + "Apiv," + String.join(",", HIDES) + "\n[x0i2]"
				+ unit + "abilList=Atru\n[x0i3]" + unit + "abilList=Ashm\nrace=nightelf\n[x0i4]" + caster
				+ String.join(",", CHANGES) + ",Abrf,AEme\n[x0b6]" + building
				+ "weapsOn=1\ntargs1=ground,air\nrangeN1=600\nabilList=Atru\n";
		return text;
	}

	@Override
	String computerScript() {
		if (!this.kind.hasComputer()) {
			return null;
		}
		final String worker = this.kind == Kind.COMPUTER_UNDEAD ? "x003" : this.kind == Kind.COMPUTER_ELF ? "x005" : "x002";
		final String script = new ContinuedGameTest.Computer().computerScript();
		final String loop = "call SetProduce(1, 'x002', 0)";
		return script.replace("native StartThread", "native SetUpgrade takes integer id returns boolean\n"
				+ "native SetNewHeroes takes boolean b returns nothing\nnative SetPeonsRepair takes boolean b returns nothing\n"
				+ "native SetHeroesFlee takes boolean b returns nothing\nnative SetUnitsFlee takes boolean b returns nothing\n"
				+ "native SetGroupsFlee takes boolean b returns nothing\n"
				+ "native SetDefendPlayer takes boolean b returns nothing\n"
				+ "native SetHeroesBuyItems takes boolean b returns nothing\nnative PurchaseZeppelin takes nothing returns nothing\n"
				+ "native StartThread")
				.replace("call CreateCaptains()", "call CreateCaptains()\ncall SetPeonsRepair(true)\ncall SetHeroesFlee(true)\n"
						+ "call SetUnitsFlee(true)\ncall SetGroupsFlee(true)\ncall SetDefendPlayer(true)\ncall SetHeroesBuyItems(true)")
				.replace("SetCaptainHome(1, 800, 800)", "SetCaptainHome(1, 2100, 2200)")
				.replace("SetCaptainHome(2, 800, 800)", "SetCaptainHome(2, 2100, 2200)").replace("Sleep(1.3)", "Sleep(0.8)")
				.replace(loop, "call SetProduce(1, '" + worker + "', 0)\nif GetUnitCount('x0b5') < 1 then\n"
						+ "call SetProduce(1, 'x0b5', 0)\nendif\nif GetUnitCount('Xh01') < 1 then\ncall SetProduce(1, 'Xh01', 0)\nendif\n"
						+ "call SetUpgrade('Rx01')\ncall PurchaseZeppelin()");
	}

	private String raceOfWorkers() {
		switch (this.kind) {
		case COMPUTER_ORC:
			return "orc";
		case COMPUTER_UNDEAD:
			return "undead";
		case COMPUTER_ELF:
			return "nightelf";
		default:
			return "human";
		}
	}

	@Override
	String items() {
		return look(ownItems());
	}

	private String ownItems() {
		final String item = "\nHP=75\ndroppable=1\nsellable=1\npawnable=1\nLevel=1\nstockMax=3\nstockRegen=2\ngoldcost=100\nlumbercost=5\n";
		return "[xi01]" + item + "abilList=AIhe\nusable=1\nuses=3\nperishable=1\nclass=Charged\ncooldownID=AIhe\nstackMax=5\n[xi02]" + item
				+ "abilList=AIab\nclass=Permanent\n[xi03]" + item + "abilList=AIfs\nusable=1\nuses=2\nclass=Charged\n[xi04]" + item
				+ "abilList=AIxm\nusable=1\npowerup=1\nuses=1\nperishable=1\n";
	}

	@Override
	String destructables() {
		return look(ownDestructables());
	}

	private String ownDestructables() {
		return "[xt01]\nHP=50\ntargType=tree\npathTex=own4\n";
	}

	@Override
	String upgrades() {
		return look(ownUpgrades());
	}

	private String ownUpgrades() {
		final String upgrade = "\nclass=melee\nmaxlevel=3\ngoldbase=50\ngoldmod=70\nlumberbase=10\nlumbermod=30\ntimebase=2"
				+ "\nrace=human\neffect1=ratx\nbase1=2\nmod1=2\n";
		return "[Rx01]" + upgrade + "[Rx02]" + upgrade;
	}

	@Override
	String misc() {
		return "HeroReviveLifeFactor=1\nReviveBaseFactor=0.4\nReviveTimeFactor=0.1\nReviveMaxTimeFactor=2\nHeroMaxReviveTime=120"
				+ "\nReviveMaxFactor=4\nFoodCeiling=100\nEnableItemStacking=1\nItemStacking=1\nPawnItemRate=0.5\nPawnItemRange=300"
				+ "\nItemSaleAggroRange=600\nUnitSaleAggroRange=600\nGuardDistance=300\nMaxGuardDistance=500\nGuardReturnTime=2\n";
	}

	private static String ability(final String id, final String code, final String... data) {
		return "[" + id + "]\ncode=" + code + "\nlevels=1\n" + String.join("\n", data)
				+ "\ntargs1=ground,air,structure,friend,self,player,neutral,organic,mechanical,tree,vuln,invu,enemies\n";
	}

	@Override
	String abilities() {
		return look(ownAbilities());
	}

	private String ownAbilities() {
		// What is summoned uses no food.
		return new ContinuedGameTest.Spells().abilities().replace("x001", "x00s").replace("UnitID1=x004\nDataA1=x003",
				"UnitID1=x00f\nDataA1=x00c") + new ContinuedGameTest.Items().abilities().replace("x004", "x00s") + "\n"
				+ ability("AIxm", "AIxm", "DataA1=1", "DataB1=1", "DataC1=1")
				+ ability("Agld", "Agld", "DataA1=300", "DataB1=0.6", "DataC1=1")
				+ ability("Ahar", "Ahar", "DataA1=1", "DataB1=10", "DataC1=5", "Rng1=116", "Dur1=0.5")
				+ ability("Artn", "Artn", "DataA1=1", "DataB1=1") + ability("Aaha", "Aaha", "Rng1=250", "Dur1=0.5")
				+ ability("Abgm", "Abgm", "DataA1=10", "DataB1=0.7", "DataC1=5", "DataD1=200")
				+ ability("Awha", "Awha", "DataA1=5", "Dur1=0.9", "Rng1=60")
				+ ability("Aegm", "Aegm", "DataA1=10", "DataB1=0.4")
				+ ability("Aenc", "Aenc", "DataA1=5", "Rng1=300", "Dur1=0.5")
				+ ability("Aent", "Aent", "Rng1=900", "UnitID1=x0m3")
				+ ability("Aro9", "Aroo", "DataA1=1", "DataB1=2", "DataC1=1", "DataD1=1", "Dur1=0.6", "HeroDur1=0.6")
				+ ability("Acar", "Acar", "DataA1=8", "Dur1=0.4", "Rng1=150", "Area1=250") + ability("Aloa", "Aloa", "Rng1=250")
				+ ability("Adro", "Adro", "Rng1=250", "Dur1=0.3") + ability("Abun", "Abun", "DataA1=4", "Dur1=0.4", "Rng1=300")
				+ ability("Astd", "Astd") + ability("Abtl", "Abtl", "DataA1=x0u1", "Area1=1500")
				+ ability("Arep", "Arep", "Rng1=100", "DataA1=0.35", "DataB1=1.5", "DataC1=0.15", "DataD1=0.6")
				+ ability("Aneu", "Aneu", "DataA1=600", "DataB1=4", "DataC1=1", "DataD1=1") + ability("Apit", "Apit")
				+ ability("Asud", "Asud") + ability("Asid", "Asid") + ability("Aawa", "Aawa", "Rng1=3000")
				+ ability("Xfou", "Aoar", "DataA1=0.01", "DataB1=1", "Area1=600", "BuffID1=BCnr") + laterAbilities();
	}

	private String laterAbilities() {
		if (this.kind.ordinal() < Kind.SHORES.ordinal()) {
			return "";
		}
		final String[] spell = { "Rng1=700", "Area1=300", "Dur1=2", "HeroDur1=2", "Cost1=5", "Cool1=1", "Cast1=0.2",
				"BuffID1=Bx03,Bx04", "EfctID1=Xx01", "UnitID1=x004", "DataA1=1", "DataB1=1", "DataC1=1", "DataD1=1", "DataE1=1",
				"DataF1=1" };
		final StringBuilder text = new StringBuilder();
		for (final String[] ids : new String[][] { HIDES, CHANGES, { "Apiv", "Atru", "Ashm" } }) {
			for (final String id : ids) {
				String row = ability(id, id, spell);
				if (id.equals("Aply") || id.equals("AOhx")) {
					row = row.replace("DataA1=1", "DataA1=9").replace("DataB1=1", "DataB1=x001,x006")
							.replace("DataC1=1", "DataC1=x006").replace("DataD1=1", "DataD1=x001");
				}
				else if (id.equals("Aetf") || id.equals("Aeye")) {
					row = row.replace("DataA1=1", "DataA1=x0i4").replace("UnitID1=x004", "UnitID1=x00s");
				}
				text.append(row);
			}
		}
		return text.toString();
	}

	@Override
	void placed(final ContinuedGame made) {
		if (this.kind == Kind.EDGE) {
			// Half of the units stand beyond it.
			made.game.setPlayableMapArea(new Rectangle(768, 768, 1664, 2048));
		}
		for (int i = 0; i < 4; i++) {
			made.game.createDestructable(id("xt01"), 2500 + (i * 128), 2100, 0, 1, 0);
		}
	}

	static War3ID id(final String type) {
		return War3ID.fromString(type);
	}

	private CUnit put(final String type, final int player, final float x, final float y) {
		final CUnit unit = this.game.place(type, player, x, y);
		if (player != PASSIVE) {
			final CPlayer owner = this.game.game.getPlayer(player);
			owner.setUnitFoodUsed(unit, unit.getUnitType().getFoodUsed());
			owner.setUnitFoodMade(unit, unit.getUnitType().getFoodMade());
			owner.addTechtreeUnlocked(this.game.game, unit.getTypeId());
		}
		return unit;
	}

	private void row(final int player, final float x, final float y, final float apart, final String... types) {
		for (int i = 0; i < types.length; i++) {
			put(types[i], player, x + (i * apart), y);
		}
	}

	private void build() {
		for (int player = 0; player < 2; player++) {
			final CPlayer owner = this.game.game.getPlayer(player);
			owner.setController((player == 1) && this.kind.hasComputer() ? CMapControl.COMPUTER : CMapControl.USER);
			owner.setSlotState(CPlayerSlotState.PLAYING);
			owner.setGold(3000);
			owner.setLumber(1000);
			final float y = 500 + (player * 1500);
			put("x0h1", player, 2100, y);
			switch (this.kind) {
			case HEROES:
				row(player, 2300, y + 300, 60, "Xh01", "Xh02", "Xh01", "x001", "x004");
				put("x0b4", player, 2500, y);
				break;
			case TRANSPORTS:
				row(player, 1600, y + 100, 90, "x0t1", "x0t1");
				row(player, 1850, y + 250, 60, "x001", "x004", "x001", "x002", "Xh01", "x0z1", "x0z1", "x001", "x001", "x001");
				break;
			case BURROWS:
				row(player, 2500, y, 200, "x0u1", "x0u1");
				row(player, 2300, y + 300, 50, "x002", "x002", "x002", "x002", "x002", "x002", "x001");
				break;
			case MINES: {
				put("x0m1", PASSIVE, 2600, y);
				put("x0m1", PASSIVE, 3500, y);
				final CUnit beneath = put("x0m1", PASSIVE, 3000, y);
				put("x0m2", player, 3000, y).getOverlayedGoldMineData().setParentMine(beneath, beneath.getGoldMineData());
				beneath.setHidden(true);
				beneath.setPaused(true, this.game.game);
				put("x0r1", player, 3500, y + 400);
				row(player, 2300, y + 300, 50, "x002", "x002", "x003", "x003", "x003", "x005", "x005", "x005", "x001");
				break;
			}
			case NIGHT:
				row(player, 2300, y + 300, 60, "x001", "x001", "x004", "x004", "Xh01");
				row(CREEPS, 3000, y + 200, 80, "x00w", "x00w", "x00w", "x00w");
				row(CREEPS, 1000, y + 200, 80, "x00w", "x00w");
				break;
			case TAVERN:
				row(player, 2300, y + 300, 60, "Xh01", "x001", "x001");
				break;
			case TOWN:
				row(player, 2500, y, 300, "x0b1", "x0b1", "x0b4", "x0b5");
				row(player, 2300, y + 300, 50, "x002", "x002", "x002", "x001", "x004", "Xh01");
				put("x0m1", PASSIVE, 1700, y);
				break;
			case SHORES:
				row(player, 1300, y, 130, "x0a2", "x0a2", "x0t1", "x0a1");
				row(player, 1850, y + 250, 60, "x0a1", "x0a1", "x0a3", "x0a3", "x001", "x004", "x006", "x002", "Xh01", "x00c");
				break;
			case SIGHT:
				put("x0b6", player, 2500, y + 200);
				row(player, 2300, y + 500, 60, "x0i1", "x0i1", "x0i1", "x0i2", "x0i3", "x0i3", "x001", "x004", "x006", "Xh01");
				break;
			case FORMS:
				put("x0b1", player, 2500, y);
				row(player, 2300, y + 500, 60, "x0i4", "x0i4", "x0i4", "x0i1", "x001", "x002", "x004", "x006", "Xh01", "x0z1");
				break;
			case COMPUTER:
			case COMPUTER_ORC:
			case COMPUTER_UNDEAD:
			case COMPUTER_ELF:
				towns(player, y);
				break;
			case SPELLS:
				row(player, 2300, y + 600, 60, "x00c", "x00c", "x00c", "x00c", "x001", "x001", "x004", "Xh01");
				break;
			default:
				row(player, 2500, y, 300, "x0b1", "x0b4", "x0u1", "x0r1");
				row(player, 2300, y + 300, 50, "x002", "x002", "x003", "x005", "x001", "x004", "Xh01", "x0z1", "x00c");
				put("x0m1", PASSIVE, 1700, y);
				break;
			}
		}
		if ((this.kind == Kind.TAVERN) || (this.kind == Kind.HEROES)) {
			row(PASSIVE, 2300, 1500, 350, "x0s1", "x0s2", "x0s3", "x0s4", "x0f1");
			for (final CUnit unit : units(any -> any.getTypeId().equals(id("x0s3")))) {
				this.game.game.getItemStock(unit, true).addToStock(this.game.game, id("xi02"), 1, 2);
			}
		}
		if (listens(this.kind)) {
			put("x0s1", PASSIVE, 2300, 1500);
		}
		if (this.kind == Kind.HEROES) {
			for (int i = 0; i < 9; i++) {
				this.game.game.createItem(id("xi0" + (1 + (i % 4))), 2300 + (i * 60), 1000);
			}
		}
	}

	private void towns(final int player, final float y) {
		final String worker = this.kind == Kind.COMPUTER_UNDEAD ? "x003" : this.kind == Kind.COMPUTER_ELF ? "x005" : "x002";
		row(player, 2500, y, 300, "x0b1", "x0b4");
		if (this.kind == Kind.COMPUTER_UNDEAD) {
			final CUnit beneath = put("x0m1", PASSIVE, 1700, y);
			put("x0m2", player, 1700, y).getOverlayedGoldMineData().setParentMine(beneath, beneath.getGoldMineData());
			beneath.setHidden(true);
			beneath.setPaused(true, this.game.game);
		}
		else {
			put("x0m1", PASSIVE, 1700, y);
		}
		if (this.kind == Kind.COMPUTER_ELF) {
			put("x0r1", player, 1700, y + 400);
		}
		row(player, 2000, y + 300, 50, worker, worker, worker, worker, worker, "x001", "x004", "Xh01", "x00c");
		if (player == 0) {
			row(CREEPS, 3000, 1200, 80, "x00w", "x00w");
			row(PASSIVE, 900, 1300, 300, "x0s1", "x0s4");
		}
	}

	@Override
	void before(final int step, final ContinuedGame played) {
		this.game = played;
		if (step == 1) {
			build();
		}
		if (this.commands != null) {
			for (final CPlayerCommandLog.Entry entry : this.commands) {
				if (entry.getGameTurnTick() == step) {
					played.command(entry.getPlayerIndex(), to -> CPlayerCommandCodec.decode(entry.getCommand(), to));
				}
			}
			return;
		}
		if ((step < 3) || (step > this.lastPress)) {
			return;
		}
		final Random random = new Random(((this.seed * 1000L) + step) * 0x9E3779B97F4A7C15L);
		random.nextInt();
		// In a hurry in one game, in others with time for what was begun to end.
		final int hurry = this.seed % 3;
		for (int presses = hurry == 0 ? random.nextInt(4) : random.nextInt(hurry * 3) == 0 ? 1 : 0; presses > 0; presses--) {
			press(random);
		}
	}

	private List<CUnit> units(final Predicate<CUnit> which) {
		final List<CUnit> found = new ArrayList<>();
		for (final CUnit unit : this.game.game.getUnitsIncludingNew()) {
			if (which.test(unit)) {
				found.add(unit);
			}
		}
		return found;
	}

	private static <T> T any(final Random random, final List<T> of) {
		return of.isEmpty() ? null : of.get(random.nextInt(of.size()));
	}

	private int deedsOfTen() {
		switch (this.kind) {
		case FIELDS:
			return 7;
		case SHORES:
		case EDGE:
		case SIGHT:
		case FORMS:
		case GIVEN:
			return 4;
		case NIGHT:
			return 2;
		default:
			return 1;
		}
	}

	private void press(final Random random) {
		final boolean later = this.kind.ordinal() >= Kind.SHORES.ordinal();
		// A person's ally gives orders to the units of a computer player now and then.
		final int player = this.kind.hasComputer() && (random.nextInt(4) > 0) ? 0 : random.nextInt(2);
		if (random.nextInt(10) < deedsOfTen()) {
			final int deed = random.nextInt(later ? ALL_DEEDS : DEEDS);
			final int unit = random.nextInt(Math.max(1, this.game.game.getUnits().size()));
			final int number = random.nextInt(900);
			if (((deed == 11) || (deed == 16)) && isFull()) {
				return;
			}
			this.game.command(player, to -> to.chatMessage(0, 0, String.format(Locale.ROOT, "-d%02d%03d%03d", deed, unit, number)));
			return;
		}
		final int kind = random.nextInt(30);
		if (kind == 0) {
			final int type = random.nextInt(CAllianceType.values().length);
			final boolean on = random.nextBoolean();
			this.game.command(player, to -> to.setAlliance(1 - player, type, on));
			return;
		}
		if (kind == 1) {
			final int gold = random.nextInt(200);
			this.game.command(player, to -> to.transferResources(1 - player, gold, gold / 3));
			return;
		}
		if (((kind == 2) || (kind == 3) || (kind == 4)) && buy(random, player)) {
			return;
		}
		// The two have shared control now and then, and a click comes too late for one that died.
		final CUnit unit = any(random, units(one -> (one.getPlayerIndex() == player) || (random.nextInt(40) == 0)));
		if (unit == null) {
			return;
		}
		if (kind == 5) {
			final int[] chosen = { unit.getHandleId() };
			this.game.command(player, to -> to.selectUnits(new int[0], chosen));
			return;
		}
		if ((kind == 6) && !unit.isHero()) {
			final int slot = random.nextInt(4);
			this.game.command(player, to -> to.unitCancelTrainingItem(unit.getHandleId(), slot));
			return;
		}
		use(random, player, unit);
	}

	private boolean isFull() {
		return this.game.game.getUnitsIncludingNew().size() >= MOST_UNITS;
	}

	private boolean buy(final Random random, final int player) {
		final CUnit shop = any(random, units(one -> (one.getPlayerIndex() == PASSIVE)
				&& ((this.game.game.getUnitStock(one, false) != null) || (this.game.game.getItemStock(one, false) != null))));
		if (shop == null) {
			return false;
		}
		final CAbilitySellUnits units = this.game.game.getUnitStock(shop, false);
		final CAbilitySellItems items = this.game.game.getItemStock(shop, false);
		final boolean hires = (units != null) && ((items == null) || random.nextBoolean());
		if (hires && isFull()) {
			return false;
		}
		final War3ID what = any(random, new ArrayList<>(hires ? units.getUnitsSold() : items.getItemsSold()));
		if (what != null) {
			final int with = (hires ? units : items).getHandleId();
			this.game.command(player, to -> to.issueImmediateOrder(shop.getHandleId(), with, what.getValue(), false));
		}
		return true;
	}

	/** One of the buttons of the unit, on something it may be for or on anything. */
	private void use(final Random random, final int player, final CUnit unit) {
		final boolean queued = random.nextInt(4) == 0;
		final List<War3ID> makes = new ArrayList<>(unit.getUnitType().getUnitsTrained());
		makes.addAll(unit.getUnitType().getResearchesAvailable());
		makes.addAll(unit.getUnitType().getUpgradesTo());
		if (!makes.isEmpty() && (random.nextInt(3) > 0)) {
			if (!isFull()) {
				immediate(player, unit, "CAbilityQueue", any(random, makes).getValue(), false);
			}
			return;
		}
		final List<CAbility> abilities = new ArrayList<>(unit.getAbilities());
		Collections.shuffle(abilities, random);
		for (final CAbility ability : abilities) {
			if (use(random, player, unit, ability, queued)) {
				return;
			}
		}
		final int order = PLAIN[random.nextInt(PLAIN.length)];
		if (random.nextInt(3) == 0) {
			point(random, player, unit, 0, order, queued);
		}
		else {
			target(random, player, unit, 0, order, one -> true, queued);
		}
	}

	private boolean use(final Random random, final int player, final CUnit unit, final CAbility ability,
			final boolean queued) {
		final int with = ability.getHandleId();
		final String name = ability.getClass().getSimpleName();
		switch (name) {
		case "CAbilityMove":
			if (random.nextInt(3) == 0) {
				target(random, player, unit, with, random.nextBoolean() ? OrderIds.move : OrderIds.smart, one -> true, queued);
			}
			else {
				point(random, player, unit, with, random.nextInt(4) == 0 ? OrderIds.patrol : OrderIds.move, queued);
			}
			return true;
		case "CAbilityAttack":
			if (random.nextInt(4) == 0) {
				final int order = random.nextBoolean() ? OrderIds.stop : OrderIds.holdposition;
				this.game.command(player, to -> to.issueImmediateOrder(unit.getHandleId(), with, order, queued));
			}
			else if (random.nextBoolean()) {
				point(random, player, unit, with, OrderIds.attack, queued);
			}
			else {
				target(random, player, unit, with, OrderIds.attack, one -> one.getPlayerIndex() != player, queued);
			}
			return true;
		case "CAbilityInventory":
			return items(random, player, unit, with, queued);
		case "CAbilityReviveHero":
			target(random, player, unit, with, OrderIds.revive, one -> one.isHero() && one.isDead(), false);
			return true;
		case "CAbilityRally":
			if (random.nextBoolean()) {
				point(random, player, unit, with, OrderIds.setrally, false);
			}
			else {
				target(random, player, unit, with, OrderIds.setrally, one -> true, false);
			}
			return true;
		case "CAbilityHero": {
			final int skill = id(CASTS[new int[] { 0, 1, 8 }[random.nextInt(3)]]).getValue();
			this.game.command(player, to -> to.issueImmediateOrder(unit.getHandleId(), with, skill, false));
			return true;
		}
		case "CAbilityHarvest":
			if (random.nextInt(4) == 0) {
				this.game.command(player, to -> to.issueImmediateOrder(unit.getHandleId(), with,
						OrderIds.returnresources, queued));
			}
			else if (random.nextBoolean()) {
				tree(random, player, unit, with, OrderIds.harvest, queued);
			}
			else {
				target(random, player, unit, with, OrderIds.harvest, one -> type(one, "x0m1"), queued);
			}
			return true;
		case "CAbilityAcolyteHarvest":
			target(random, player, unit, with, OrderIds.acolyteharvest, one -> type(one, "x0m2"), queued);
			return true;
		case "CAbilityWispHarvest":
			if (random.nextBoolean()) {
				tree(random, player, unit, with, OrderIds.wispharvest, queued);
			}
			else {
				target(random, player, unit, with, OrderIds.harvest, one -> type(one, "x0m3"), queued);
			}
			return true;
		case "CAbilityHumanBuild":
		case "CAbilityOrcBuild":
		case "CAbilityUndeadBuild":
		case "CAbilityNightElfBuild":
		case "CAbilityNeutralBuild": {
			if (isFull()) {
				return false;
			}
			final int what = id(random.nextBoolean() ? "x0b2" : "x0b5").getValue();
			final float x = 128 * (Math.round(unit.getX() / 128) + random.nextInt(7) - 3);
			final float y = 128 * (Math.round(unit.getY() / 128) + random.nextInt(7) - 3);
			this.game.command(player, to -> to.issuePointOrder(unit.getHandleId(), with, what, x, y, queued));
			return true;
		}
		case "CAbilityHumanRepair":
		case "CAbilityRepair":
			target(random, player, unit, with, OrderIds.repair, one -> one.isBuilding(), queued);
			return true;
		default:
			break;
		}
		switch (String.valueOf(ability.getAlias())) {
		case "Aloa":
			target(random, player, unit, with, OrderIds.load, one -> !one.isBuilding(), queued);
			return true;
		case "Adro":
			if (random.nextInt(3) == 0) {
				target(random, player, unit, with, OrderIds.unload, CUnit::isLoaded, queued);
			}
			else {
				point(random, player, unit, with, OrderIds.unloadall, queued);
			}
			return true;
		case "Abun":
			target(random, player, unit, with, OrderIds.smart, one -> type(one, "x002"), queued);
			return true;
		case "Astd":
			this.game.command(player, to -> to.issueImmediateOrder(unit.getHandleId(), with, OrderIds.standdown, false));
			return true;
		case "Abtl":
			this.game.command(player,
					to -> to.issueImmediateOrder(unit.getHandleId(), with, OrderIds.battlestations, false));
			return true;
		case "Aent":
			target(random, player, unit, with, random.nextBoolean() ? OrderIds.entangle : OrderIds.entangleinstant,
					one -> type(one, "x0m1"), queued);
			return true;
		case "Aro9":
			if (random.nextBoolean()) {
				this.game.command(player, to -> to.issueImmediateOrder(unit.getHandleId(), with, OrderIds.unroot, queued));
			}
			else {
				point(random, player, unit, with, OrderIds.root, queued);
			}
			return true;
		default:
			break;
		}
		if (ability instanceof SingleOrderAbility) {
			final int order = ((SingleOrderAbility) ability).getBaseOrderId();
			switch (random.nextInt(3)) {
			case 0:
				point(random, player, unit, with, order, queued);
				break;
			case 1:
				target(random, player, unit, with, order, one -> true, queued);
				break;
			default:
				this.game.command(player, to -> to.issueImmediateOrder(unit.getHandleId(), with, order, queued));
				break;
			}
			return true;
		}
		return false;
	}

	private static boolean type(final CUnit unit, final String type) {
		return unit.getTypeId().toString().equals(type);
	}

	private boolean items(final Random random, final int player, final CUnit unit, final int with, final boolean queued) {
		final int handle = unit.getHandleId();
		final CItem held = unit.getInventoryData().getItemInSlot(random.nextInt(6));
		final int what = random.nextInt(6);
		if ((held == null) || (what == 0)) {
			final List<CItem> lying = new ArrayList<>(this.game.game.getItems());
			lying.removeIf(item -> item.isHidden() && (random.nextInt(20) > 0));
			final CItem item = any(random, lying);
			if (item == null) {
				return false;
			}
			this.game.command(player,
					to -> to.issueTargetOrder(handle, with, OrderIds.getitem, item.getHandleId(), queued));
		}
		else if (what < 3) {
			final int slot = random.nextInt(6);
			this.game.command(player, to -> to.issueImmediateOrder(handle, with, OrderIds.itemuse00 + slot, queued));
		}
		else if (what == 3) {
			final float x = place(random);
			final float y = place(random);
			this.game.command(player, to -> to.issueDropItemAtPointOrder(handle, with, OrderIds.dropitem, held.getHandleId(),
					x, y, queued));
		}
		else if (what == 4) {
			final CUnit other = any(random, units(one -> one.isHero() || type(one, "x0s1")));
			this.game.command(player, to -> to.issueDropItemAtTargetOrder(handle, with, OrderIds.dropitem,
					held.getHandleId(), other.getHandleId(), queued));
		}
		else {
			final int slot = 852002 + random.nextInt(6);
			this.game.command(player, to -> to.issueTargetOrder(handle, with, slot, held.getHandleId(), queued));
		}
		return true;
	}

	private void immediate(final int player, final CUnit unit, final String ability, final int order, final boolean queued) {
		for (final CAbility with : unit.getAbilities()) {
			if (with.getClass().getSimpleName().equals(ability)) {
				this.game.command(player, to -> to.issueImmediateOrder(unit.getHandleId(), with.getHandleId(), order, queued));
			}
		}
	}

	private static float place(final Random random) {
		return 300 + random.nextInt(3400);
	}

	private void point(final Random random, final int player, final CUnit unit, final int with, final int order,
			final boolean queued) {
		final boolean near = random.nextInt(3) > 0;
		final float x = near ? unit.getX() + random.nextInt(800) - 400 : place(random);
		final float y = near ? unit.getY() + random.nextInt(800) - 400 : place(random);
		this.game.command(player, to -> to.issuePointOrder(unit.getHandleId(), with, order, x, y, queued));
	}

	private void target(final Random random, final int player, final CUnit unit, final int with, final int order,
			final Predicate<CUnit> which, final boolean queued) {
		CUnit target = any(random, units(which));
		if ((target == null) || (random.nextInt(8) == 0)) {
			target = any(random, units(one -> true));
		}
		final int on = target.getHandleId();
		this.game.command(player, to -> to.issueTargetOrder(unit.getHandleId(), with, order, on, queued));
	}

	private void tree(final Random random, final int player, final CUnit unit, final int with, final int order,
			final boolean queued) {
		final int on = this.game.game.getDestructables().get(random.nextInt(4)).getHandleId();
		this.game.command(player, to -> to.issueTargetOrder(unit.getHandleId(), with, order, on, queued));
	}
}
