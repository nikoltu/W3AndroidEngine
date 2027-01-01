package com.etheller.warsmash.parsers.jass;

/**
 * What the script of a large hero map draws and stores: a multiboard of 14 x 8 cells written anew every second, a
 * leaderboard sorted, a dialog filled, a hundred texts over the map that move and fade, 300 timers, 50,000 entries in a
 * hashtable, 200 dummy units a second, special effects, and texts put together for ten players.
 */
final class ScriptCostDrawing {
	/** Steps until the hashtable is full; it is filled bit by bit, as a thread may not do it all. */
	static final int FILLING_STEPS = 100;

	static final String DECLARED = String.join("\n", //
			"native S2I takes string s returns integer", //
			"native StringCase takes string source, boolean upper returns string", //
			"native GetLocalPlayer takes nothing returns player", //
			"native CreateMultiboard takes nothing returns multiboard", //
			"native MultiboardSetRowCount takes multiboard lb, integer count returns nothing", //
			"native MultiboardSetColumnCount takes multiboard lb, integer count returns nothing", //
			"native MultiboardSetTitleText takes multiboard lb, string label returns nothing", //
			"native MultiboardDisplay takes multiboard lb, boolean show returns nothing", //
			"native MultiboardGetItem takes multiboard lb, integer row, integer column returns multiboarditem", //
			"native MultiboardReleaseItem takes multiboarditem mbi returns nothing", //
			"native MultiboardSetItemValue takes multiboarditem mbi, string val returns nothing", //
			"native MultiboardSetItemValueColor takes multiboarditem mbi, integer red, integer green, integer blue,"
					+ " integer alpha returns nothing", //
			"native MultiboardSetItemIcon takes multiboarditem mbi, string iconFileName returns nothing", //
			"native CreateLeaderboard takes nothing returns leaderboard", //
			"native LeaderboardAddItem takes leaderboard lb, string label, integer value, player p returns nothing", //
			"native LeaderboardGetPlayerIndex takes leaderboard lb, player p returns integer", //
			"native LeaderboardSetItemValue takes leaderboard lb, integer whichItem, integer val returns nothing", //
			"native LeaderboardSetItemLabel takes leaderboard lb, integer whichItem, string val returns nothing", //
			"native LeaderboardSortItemsByValue takes leaderboard lb, boolean ascending returns nothing", //
			"native CreateTextTag takes nothing returns texttag", //
			"native DestroyTextTag takes texttag t returns nothing", //
			"native SetTextTagText takes texttag t, string s, real height returns nothing", //
			"native SetTextTagPos takes texttag t, real x, real y, real heightOffset returns nothing", //
			"native SetTextTagColor takes texttag t, integer red, integer green, integer blue, integer alpha"
					+ " returns nothing", //
			"native SetTextTagVelocity takes texttag t, real xvel, real yvel returns nothing", //
			"native SetTextTagVisibility takes texttag t, boolean flag returns nothing", //
			"native SetTextTagPermanent takes texttag t, boolean flag returns nothing", //
			"native SetTextTagLifespan takes texttag t, real lifespan returns nothing", //
			"native CreateForce takes nothing returns force", //
			"native ForceAddPlayer takes force whichForce, player whichPlayer returns nothing", //
			"native ForForce takes force whichForce, code callback returns nothing", //
			"native GetEnumPlayer takes nothing returns player", //
			"native Rect takes real minx, real miny, real maxx, real maxy returns rect", //
			"native EnumItemsInRect takes rect r, boolexpr filter, code actionFunc returns nothing", //
			"native EnumDestructablesInRect takes rect r, boolexpr filter, code actionFunc returns nothing", //
			"native GetEnumItem takes nothing returns item", //
			"native GetEnumDestructable takes nothing returns destructable", //
			"native GetItemX takes item i returns real", //
			"native GetDestructableLife takes destructable d returns real", //
			"native AddSpecialEffect takes string modelName, real x, real y returns effect", //
			"native AddSpecialEffectTarget takes string modelName, widget targetWidget, string attachPointName"
					+ " returns effect", //
			"native DestroyEffect takes effect whichEffect returns nothing", //
			"native DialogCreate takes nothing returns dialog", //
			"native DialogClear takes dialog whichDialog returns nothing", //
			"native DialogSetMessage takes dialog whichDialog, string messageText returns nothing", //
			"native DialogAddButton takes dialog whichDialog, string buttonText, integer hotkey returns button", //
			"native DialogDisplay takes player whichPlayer, dialog whichDialog, boolean flag returns nothing", //
			"native Location takes real x, real y returns location", //
			"native GetLocationX takes location whichLocation returns real", //
			"native CreateUnit takes player id, integer unitid, real x, real y, real face returns unit", //
			"native IssuePointOrder takes unit whichUnit, string order, real x, real y returns boolean", //
			"native RemoveUnit takes unit whichUnit returns nothing", //
			"");

	static final String JASS = String.join("\n", //
			"globals", //
			"    hashtable data = null", //
			"    hashtable timers = null", //
			"    integer filled = 0", //
			"    integer round = 0", //
			"    integer total = 0", //
			"    integer ticks = 0", //
			"    unit array who", //
			"    unit array dummy", //
			"    player array user", //
			"    string array name", //
			"    integer array gold", //
			"    force users = null", //
			"    multiboard board = null", //
			"    leaderboard scores = null", //
			"    dialog choice = null", //
			"    texttag array tag", //
			"    real array tagX", //
			"    real array tagY", //
			"    integer array tagAge", //
			"    effect array kept", //
			"    rect everywhere = null", //
			"    player me = null", //
			"endglobals", //
			"function Mod takes integer a, integer b returns integer", //
			"    return a - (a / b) * b", //
			"endfunction", //
			"function Colored takes integer i, string s returns string", //
			"    if Mod(i, 3) == 0 then", //
			"        return \"|cffff0303\" + s + \"|r\"", //
			"    elseif Mod(i, 3) == 1 then", //
			"        return \"|cff0042ff\" + s + \"|r\"", //
			"    endif", //
			"    return \"|cff1ce6b9\" + s + \"|r\"", //
			"endfunction", //
			"function Cell takes integer row, integer column, string value returns nothing", //
			"    local multiboarditem cell = MultiboardGetItem(board, row, column)", //
			"    call MultiboardSetItemValue(cell, value)", //
			"    call MultiboardSetItemValueColor(cell, 255, 200 - column, 100 + row, 255)", //
			"    if column == 0 then", //
			"        call MultiboardSetItemIcon(cell, \"ReplaceableTextures\\\\CommandButtons\\\\BTNHero\" + I2S(row) + \".blp\")", //
			"    endif", //
			"    call MultiboardReleaseItem(cell)", //
			"    set cell = null", //
			"endfunction", //
			"function Board takes nothing returns nothing", //
			"    local integer row = 0", //
			"    local integer column", //
			"    loop", //
			"        exitwhen row == 14", //
			"        set column = 0", //
			"        loop", //
			"            exitwhen column == 8", //
			"            if column == 0 then", //
			"                call Cell(row, column, Colored(row, name[Mod(row, 10)]))", //
			"            else", //
			"                call Cell(row, column, I2S(Mod(round * (row + 1) * column, 997)))", //
			"            endif", //
			"            set column = column + 1", //
			"        endloop", //
			"        set row = row + 1", //
			"    endloop", //
			"    call MultiboardSetTitleText(board, \"Time \" + I2S(round / 60) + \":\" + I2S(Mod(round, 60)))", //
			"endfunction", //
			"function EachPlayer takes nothing returns nothing", //
			"    local player p = GetEnumPlayer()", //
			"    local integer i = GetPlayerId(p)", //
			"    local integer place = LeaderboardGetPlayerIndex(scores, p)", //
			"    set gold[i] = Mod(gold[i] * 7 + 13 + i, 5003)", //
			"    call LeaderboardSetItemValue(scores, place, gold[i])", //
			"    call LeaderboardSetItemLabel(scores, place, Colored(i, name[i]) + \" (\" + I2S(gold[i]) + \")\")", //
			"    if p == me then", //
			"        set total = total + 0", //
			"    endif", //
			"    set p = null", //
			"endfunction", //
			"function Choices takes nothing returns nothing", //
			"    local integer i = 0", //
			"    call DialogClear(choice)", //
			"    call DialogSetMessage(choice, \"Choose, \" + StringCase(name[Mod(round, 10)], true))", //
			"    loop", //
			"        exitwhen i == 6", //
			"        call DialogAddButton(choice, Colored(i, \"Hero \" + I2S(i)), 65 + i)", //
			"        set i = i + 1", //
			"    endloop", //
			"    call DialogDisplay(user[Mod(round, 10)], choice, Mod(round, 2) == 0)", //
			"endfunction", //
			"function Second takes nothing returns nothing", //
			"    set round = round + 1", //
			"    set me = GetLocalPlayer()", //
			"    call Board()", //
			"    call ForForce(users, function EachPlayer)", //
			"    call LeaderboardSortItemsByValue(scores, false)", //
			"    call Choices()", //
			"endfunction", //
			"function OnTimer takes nothing returns nothing", //
			"    local timer t = GetExpiredTimer()", //
			"    local integer id = GetHandleId(t)", //
			"    local integer times = LoadInteger(timers, id, 0) + 1", //
			"    call SaveInteger(timers, id, 0, times)", //
			"    set total = total + LoadInteger(timers, id, 1)", //
			"    set t = null", //
			"endfunction", //
			"function Entries takes nothing returns nothing", //
			"    local integer i = 0", //
			"    local integer key", //
			"    loop", //
			"        exitwhen i == 500", //
			"        set key = Mod(ticks * 500 + i * 7, 50000)", //
			"        if filled < 50000 then", //
			"            call SaveInteger(data, filled / 100, Mod(filled, 100), filled)", //
			"            set filled = filled + 1", //
			"        elseif Mod(i, 2) == 0 then", //
			"            set total = total + Mod(LoadInteger(data, key / 100, Mod(key, 100)), 7)", //
			"        else", //
			"            call SaveInteger(data, key / 100, Mod(key, 100), key + ticks)", //
			"        endif", //
			"        set i = i + 1", //
			"    endloop", //
			"endfunction", //
			"function Texts takes nothing returns nothing", //
			"    local integer i = 0", //
			"    loop", //
			"        exitwhen i == 100", //
			"        if tagAge[i] == 40 then", //
			"            call DestroyTextTag(tag[i])", //
			"            set tag[i] = null", //
			"            set tagAge[i] = 0", //
			"        endif", //
			"        if tag[i] == null then", //
			"            set tag[i] = CreateTextTag()", //
			"            set tagX[i] = 300.0 + i * 20.0", //
			"            set tagY[i] = 500.0", //
			"            call SetTextTagText(tag[i], \"|cffffcc00+\" + I2S(Mod(ticks * 31 + i, 300)) + \"|r\", 0.023)", //
			"            call SetTextTagVelocity(tag[i], 0.0, 0.03)", //
			"            call SetTextTagPermanent(tag[i], true)", //
			"            call SetTextTagVisibility(tag[i], GetLocalPlayer() == user[Mod(i, 10)])", //
			"        endif", //
			"        set tagY[i] = tagY[i] + 4.0", //
			"        call SetTextTagPos(tag[i], tagX[i], tagY[i], 30.0)", //
			"        call SetTextTagColor(tag[i], 255, 200, 0, 255 - tagAge[i] * 6)", //
			"        set tagAge[i] = tagAge[i] + 1", //
			"        set i = i + 1", //
			"    endloop", //
			"endfunction", //
			"function Dummies takes nothing returns nothing", //
			"    local integer i = Mod(ticks, 20) * 10", //
			"    local integer last = i + 10", //
			"    loop", //
			"        exitwhen i == last", //
			"        if dummy[i] != null then", //
			"            call RemoveUnit(dummy[i])", //
			"        endif", //
			"        set dummy[i] = CreateUnit(user[Mod(i, 2)], 'x005', 400.0 + Mod(i, 20) * 130.0, 2300.0 + (i / 20) * 150.0, 90.0)", //
			"        call IssuePointOrder(dummy[i], \"move\", 400.0 + Mod(i, 20) * 130.0, 2300.0 + (i / 20) * 150.0 + 60.0)", //
			"        set i = i + 1", //
			"    endloop", //
			"endfunction", //
			"function Effects takes nothing returns nothing", //
			"    local integer i = 0", //
			"    local integer place = Mod(ticks, 50)", //
			"    loop", //
			"        exitwhen i == 5", //
			"        call DestroyEffect(AddSpecialEffect(\"Abilities\\\\Spells\\\\Nova.mdl\", 300.0 + i * 50.0, 700.0))", //
			"        set i = i + 1", //
			"    endloop", //
			"    if kept[place] != null then", //
			"        call DestroyEffect(kept[place])", //
			"    endif", //
			"    set kept[place] = AddSpecialEffectTarget(\"Abilities\\\\Spells\\\\Aura.mdl\", who[place], \"origin\")", //
			"endfunction", //
			"function EachItem takes nothing returns nothing", //
			"    if GetItemX(GetEnumItem()) > 1000.0 then", //
			"        set total = total + 1", //
			"    endif", //
			"endfunction", //
			"function EachTree takes nothing returns nothing", //
			"    if GetDestructableLife(GetEnumDestructable()) > 0.0 then", //
			"        set total = total + 1", //
			"    endif", //
			"endfunction", //
			"function Read takes nothing returns nothing", //
			"    local string line = \"-gold \" + I2S(Mod(ticks, 4000)) + \" \" + name[Mod(ticks, 10)]", //
			"    local integer i = 0", //
			"    local integer start = 0", //
			"    loop", //
			"        exitwhen i > StringLength(line)", //
			"        if SubString(line, i, i + 1) == \" \" or i == StringLength(line) then", //
			"            set total = total + S2I(SubString(line, start, i))", //
			"            set start = i + 1", //
			"        endif", //
			"        set i = i + 1", //
			"    endloop", //
			"endfunction", //
			"function Tick takes nothing returns nothing", //
			"    set ticks = ticks + 1", //
			"    call Entries()", //
			"    call Texts()", //
			"    call Dummies()", //
			"    call Effects()", //
			"    call Read()", //
			"    call EnumItemsInRect(everywhere, null, function EachItem)", //
			"    call EnumDestructablesInRect(everywhere, null, function EachTree)", //
			"    set total = Mod(total, 1000000)", //
			"    call Tell(total)", //
			"endfunction", //
			"function main takes nothing returns nothing", //
			"    local integer i = 0", //
			"    local timer t", //
			"    set data = InitHashtable()", //
			"    set timers = InitHashtable()", //
			"    set everywhere = Rect(0.0, 0.0, 4000.0, 4000.0)", //
			"    set users = CreateForce()", //
			"    set scores = CreateLeaderboard()", //
			"    set choice = DialogCreate()", //
			"    set board = CreateMultiboard()", //
			"    call MultiboardSetColumnCount(board, 8)", //
			"    call MultiboardSetRowCount(board, 14)", //
			"    call MultiboardDisplay(board, true)", //
			"    loop", //
			"        exitwhen i == 10", //
			"        set user[i] = Player(i)", //
			"        set name[i] = \"Player\" + I2S(i)", //
			"        set gold[i] = i * 100", //
			"        call ForceAddPlayer(users, user[i])", //
			"        call LeaderboardAddItem(scores, name[i], gold[i], user[i])", //
			"        set i = i + 1", //
			"    endloop", //
			"    set i = 0", //
			"    loop", //
			"        exitwhen i == 120", //
			"        set who[i] = Mage(Mod(i, 2), i)", //
			"        set i = i + 1", //
			"    endloop", //
			"    set i = 0", //
			"    loop", //
			"        exitwhen i == 300", //
			"        set t = CreateTimer()", //
			"        call SaveInteger(timers, GetHandleId(t), 1, Mod(i, 5))", //
			"        call TimerStart(t, 0.05 + Mod(i, 10) * 0.05, true, function OnTimer)", //
			"        set i = i + 1", //
			"    endloop", //
			"    call TimerStart(CreateTimer(), 1.0, true, function Second)", //
			"    call TimerStart(CreateTimer(), 0.05, true, function Tick)", //
			"    set t = null", //
			"endfunction", //
			"");

	static final String LUA = String.join("\n", //
			"data, timers = InitHashtable(), InitHashtable()", //
			"local filled, round, total, ticks = 0, 0, 0, 0", //
			"local who, dummy, user, name, gold, tag, kept = {}, {}, {}, {}, {}, {}, {}", //
			"local everywhere, users, scores = Rect(0.0, 0.0, 4000.0, 4000.0), CreateForce(), CreateLeaderboard()", //
			"local choice, board = DialogCreate(), CreateMultiboard()", //
			"MultiboardSetColumnCount(board, 8)", //
			"MultiboardSetRowCount(board, 14)", //
			"MultiboardDisplay(board, true)", //
			"local colors = { '|cffff0303', '|cff0042ff', '|cff1ce6b9' }", //
			"local function colored(i, s) return colors[i % 3 + 1] .. s .. '|r' end", //
			"for i = 0, 9 do", //
			"  user[i], name[i], gold[i] = Player(i), 'Player' .. i, i * 100", //
			"  ForceAddPlayer(users, user[i])", //
			"  LeaderboardAddItem(scores, name[i], gold[i], user[i])", //
			"end", //
			"for i = 0, 119 do who[i] = Mage(i % 2, i) end", //
			"for i = 0, 299 do", //
			"  local t = CreateTimer()", //
			"  local times = 0", //
			"  SaveInteger(timers, GetHandleId(t), 1, i % 5)", //
			"  TimerStart(t, 0.05 + (i % 10) * 0.05, true, function()", //
			"    times = times + 1", //
			"    total = total + LoadInteger(timers, GetHandleId(GetExpiredTimer()), 1)", //
			"  end)", //
			"end", //
			"local function cell(row, column, value)", //
			"  local item = MultiboardGetItem(board, row, column)", //
			"  MultiboardSetItemValue(item, value)", //
			"  MultiboardSetItemValueColor(item, 255, 200 - column, 100 + row, 255)", //
			"  if column == 0 then", //
			"    MultiboardSetItemIcon(item, 'ReplaceableTextures\\\\CommandButtons\\\\BTNHero' .. row .. '.blp')", //
			"  end", //
			"  MultiboardReleaseItem(item)", //
			"end", //
			"TimerStart(CreateTimer(), 1.0, true, function()", //
			"  round = round + 1", //
			"  local me = GetLocalPlayer()", //
			"  for row = 0, 13 do", //
			"    cell(row, 0, colored(row, name[row % 10]))", //
			"    for column = 1, 7 do cell(row, column, tostring(round * (row + 1) * column % 997)) end", //
			"  end", //
			"  MultiboardSetTitleText(board, string.format('Time %d:%02d', round // 60, round % 60))", //
			"  ForForce(users, function()", //
			"    local p = GetEnumPlayer()", //
			"    local i = GetPlayerId(p)", //
			"    local place = LeaderboardGetPlayerIndex(scores, p)", //
			"    gold[i] = (gold[i] * 7 + 13 + i) % 5003", //
			"    LeaderboardSetItemValue(scores, place, gold[i])", //
			"    LeaderboardSetItemLabel(scores, place, colored(i, name[i]) .. ' (' .. gold[i] .. ')')", //
			"    if p == me then total = total + 0 end", //
			"  end)", //
			"  LeaderboardSortItemsByValue(scores, false)", //
			"  DialogClear(choice)", //
			"  DialogSetMessage(choice, 'Choose, ' .. name[round % 10]:upper())", //
			"  for i = 0, 5 do DialogAddButton(choice, colored(i, 'Hero ' .. i), 65 + i) end", //
			"  DialogDisplay(user[round % 10], choice, round % 2 == 0)", //
			"end)", //
			"local function entries()", //
			"  for i = 0, 499 do", //
			"    local key = (ticks * 500 + i * 7) % 50000", //
			"    if filled < 50000 then", //
			"      SaveInteger(data, filled // 100, filled % 100, filled)", //
			"      filled = filled + 1", //
			"    elseif i % 2 == 0 then", //
			"      total = total + LoadInteger(data, key // 100, key % 100) % 7", //
			"    else", //
			"      SaveInteger(data, key // 100, key % 100, key + ticks)", //
			"    end", //
			"  end", //
			"end", //
			"local function texts()", //
			"  for i = 0, 99 do", //
			"    local t = tag[i]", //
			"    if t and t.age == 40 then", //
			"      DestroyTextTag(t.tag)", //
			"      t = nil", //
			"    end", //
			"    if not t then", //
			"      t = { tag = CreateTextTag(), x = 300.0 + i * 20.0, y = 500.0, age = 0 }", //
			"      tag[i] = t", //
			"      SetTextTagText(t.tag, '|cffffcc00+' .. (ticks * 31 + i) % 300 .. '|r', 0.023)", //
			"      SetTextTagVelocity(t.tag, 0.0, 0.03)", //
			"      SetTextTagPermanent(t.tag, true)", //
			"      SetTextTagVisibility(t.tag, GetLocalPlayer() == user[i % 10])", //
			"    end", //
			"    t.y = t.y + 4.0", //
			"    SetTextTagPos(t.tag, t.x, t.y, 30.0)", //
			"    SetTextTagColor(t.tag, 255, 200, 0, 255 - t.age * 6)", //
			"    t.age = t.age + 1", //
			"  end", //
			"end", //
			"local function dummies()", //
			"  local first = ticks % 20 * 10", //
			"  for i = first, first + 9 do", //
			"    if dummy[i] then RemoveUnit(dummy[i]) end", //
			"    dummy[i] = CreateUnit(user[i % 2], FourCC('x005'), 400.0 + i % 20 * 130.0, 2300.0 + i // 20 * 150.0, 90.0)", //
			"    IssuePointOrder(dummy[i], 'move', 400.0 + i % 20 * 130.0, 2300.0 + i // 20 * 150.0 + 60.0)", //
			"  end", //
			"end", //
			"local function effects()", //
			"  for i = 0, 4 do", //
			"    DestroyEffect(AddSpecialEffect('Abilities\\\\Spells\\\\Nova.mdl', 300.0 + i * 50.0, 700.0))", //
			"  end", //
			"  local place = ticks % 50", //
			"  if kept[place] then DestroyEffect(kept[place]) end", //
			"  kept[place] = AddSpecialEffectTarget('Abilities\\\\Spells\\\\Aura.mdl', who[place], 'origin')", //
			"end", //
			"local function read()", //
			"  local line = '-gold ' .. ticks % 4000 .. ' ' .. name[ticks % 10]", //
			"  for word in line:gmatch('%S+') do total = total + S2I(word) end", //
			"end", //
			"TimerStart(CreateTimer(), 0.05, true, function()", //
			"  ticks = ticks + 1", //
			"  entries()", //
			"  texts()", //
			"  dummies()", //
			"  effects()", //
			"  read()", //
			"  EnumItemsInRect(everywhere, nil, function()", //
			"    if GetItemX(GetEnumItem()) > 1000.0 then total = total + 1 end", //
			"  end)", //
			"  EnumDestructablesInRect(everywhere, nil, function()", //
			"    if GetDestructableLife(GetEnumDestructable()) > 0.0 then total = total + 1 end", //
			"  end)", //
			"  total = total % 1000000", //
			"  Tell(total)", //
			"end)", //
			"");

	/** A script that destroys none of the groups and points it makes, and never says the same text twice. */
	static final String LEAVING = String.join("\n", //
			"globals", //
			"    integer ticks = 0", //
			"    string last = \"\"", //
			"endglobals", //
			"function Tick takes nothing returns nothing", //
			"    local integer i = 0", //
			"    local group g", //
			"    local location l", //
			"    set ticks = ticks + 1", //
			"    loop", //
			"        exitwhen i == 5", //
			"        set g = CreateGroup()", //
			"        set l = Location(300.0 * i, 300.0)", //
			"        call GroupEnumUnitsInRange(g, GetLocationX(l), 300.0, 400.0, null)", //
			"        set last = \"text \" + I2S(ticks * 5 + i) + \" of \" + I2S(StringHash(last))", //
			"        set i = i + 1", //
			"    endloop", //
			"    call Tell(StringLength(last))", //
			"endfunction", //
			"function main takes nothing returns nothing", //
			"    local integer i = 0", //
			"    loop", //
			"        exitwhen i == 120", //
			"        call Mage(i - (i / 2) * 2, i)", //
			"        set i = i + 1", //
			"    endloop", //
			"    call TimerStart(CreateTimer(), 0.05, true, function Tick)", //
			"endfunction", //
			"");

	static final String LEAVING_IN_LUA = String.join("\n", //
			"local ticks, last = 0, ''", //
			"for i = 0, 119 do Mage(i % 2, i) end", //
			"TimerStart(CreateTimer(), 0.05, true, function()", //
			"  ticks = ticks + 1", //
			"  for i = 0, 4 do", //
			"    local g, l = CreateGroup(), Location(300.0 * i, 300.0)", //
			"    GroupEnumUnitsInRange(g, GetLocationX(l), 300.0, 400.0, nil)", //
			"    last = 'text ' .. ticks * 5 + i .. ' of ' .. StringHash(last)", //
			"  end", //
			"  Tell(#last)", //
			"end)", //
			"");

	private ScriptCostDrawing() {
	}
}
