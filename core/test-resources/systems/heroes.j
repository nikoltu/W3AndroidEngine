// Before the fight: votes in dialogs, heroes from a tavern, another pick, codes that keep a hero, and a camera on him.
globals
string signs = "0123456789ABCDEFGHJKLMNPQRSTUVWXYZ-+"
unit tavern = null
unit array heroes
integer array cameraAt
integer array voteOf
integer array kinds
dialog question = null
button array answers
integer asked = 0
integer answered = 0
integer decided = 0
integer sold = 0
integer repicks = 0
integer written = 0
integer read = 0
integer refused = 0
integer kicked = 0
integer pans = 0
integer shakes = 0
integer pay = 0
integer got = 0
integer voted = 0
camerasetup view = null
timer dead = null
timerdialog shown = null
endglobals
function Div takes integer a, integer b returns integer
return a / b
endfunction
function Mod takes integer a, integer b returns integer
return a - Div(a, b) * b
endfunction
function Write takes integer value, integer length returns string
local string text = ""
local string sign = ""
loop
exitwhen length == 0
set sign = SubString(signs, Mod(value, 36), Mod(value, 36) + 1)
set text = "" + sign + text
set value = Div(value, 36)
set length = length - 1
endloop
return text
endfunction
function ReadSign takes string s returns integer
local integer i = 0
loop
exitwhen i == 36 or SubString(signs, i, i + 1) == s
set i = i + 1
endloop
return i
endfunction
function Read takes string text, integer from, integer to returns integer
local integer value = 0
loop
exitwhen from == to
set value = value * 36 + ReadSign(SubString(text, from, from + 1))
set from = from + 1
endloop
return value
endfunction
function Check takes string text returns integer
local integer i = 0
local integer sum = 7
loop
exitwhen i == StringLength(text)
set sum = Mod(sum * 31 + ReadSign(SubString(text, i, i + 1)), 46656)
set i = i + 1
endloop
set i = StringHash(text)
if i < 0 then
set i = -(i + 1)
endif
return Mod(sum + Mod(i, 46656), 46656)
endfunction
function KindOf takes integer id returns integer
local integer i = 0
loop
exitwhen i == 3 or kinds[i] == id
set i = i + 1
endloop
return i
endfunction
function Code takes unit u returns string
local string text = "" + Write(KindOf(GetUnitTypeId(u)), 1) + Write(GetHeroXP(u), 5)
set text = "" + text + Write(GetHeroLevel(u), 1)
set text = "" + text + Write(GetItemTypeId(UnitItemInSlot(u, 0)), 6)
set text = "" + text + Write(GetItemCharges(UnitItemInSlot(u, 0)), 2)
return "" + text + Write(Check(text), 3)
endfunction
function Buy takes integer p, integer kind returns nothing
if not IssueNeutralImmediateOrderById(Player(p), tavern, kinds[kind]) then
call Say("WRONG the tavern refuses " + I2S(kind))
endif
endfunction
function Hired takes nothing returns nothing
local unit u = GetSoldUnit()
local integer p = GetPlayerId(GetOwningPlayer(u))
set sold = sold + 1
if GetSellingUnit() != tavern or KindOf(GetUnitTypeId(u)) == 3 or not IsUnitType(u, ConvertUnitType(0)) then
call Say("WRONG who was sold")
endif
if heroes[p] != null then
call Say("WRONG a second hero")
endif
set heroes[p] = u
call SetUnitPosition(u, 1000.0 + 1500.0 * p, 1000.0)
call UnitAddItemById(u, 'xi05')
call SetItemCharges(UnitItemInSlot(u, 0), GetRandomInt(1, 500))
call AddHeroXP(u, GetRandomInt(0, 5000), false)
call SelectHeroSkill(u, 'AHtb')
set u = null
endfunction
function Repick takes integer p returns nothing
call RemoveItem(UnitItemInSlot(heroes[p], 0))
call RemoveUnit(heroes[p])
set heroes[p] = null
set repicks = repicks + 1
call AddUnitToStock(tavern, kinds[0], 1, 1)
endfunction
function Again takes nothing returns nothing
local integer p = 0
loop
exitwhen p == 2
if heroes[p] == null then
call Buy(p, GetRandomInt(0, 2))
endif
set p = p + 1
endloop
endfunction
function Load takes integer p, string text returns nothing
local string body = SubString(text, 0, 15)
local unit u = null
if StringLength(text) != 18 or Read(text, 15, 18) != Check(body) then
set refused = refused + 1
call DisplayTimedTextToPlayer(Player(p), 0.0, 0.0, 10.0, "No such hero")
return
endif
set u = CreateUnit(Player(p), kinds[Read(text, 0, 1)], 3000.0, 3000.0, 0.0)
call AddHeroXP(u, Read(text, 1, 6), false)
if GetHeroLevel(u) != Read(text, 6, 7) then
call Say("WRONG level " + I2S(GetHeroLevel(u)))
endif
if Read(text, 7, 13) != 0 then
call UnitAddItemById(u, Read(text, 7, 13))
call SetItemCharges(UnitItemInSlot(u, 0), Read(text, 13, 15))
endif
if Code(u) != text then
call Say("WRONG code " + Code(u) + " for " + text)
endif
set read = read + 1
call RemoveItem(UnitItemInSlot(u, 0))
call RemoveUnit(u)
set u = null
endfunction
function Chat takes nothing returns nothing
local string text = GetEventPlayerChatString()
local integer p = GetPlayerId(GetTriggerPlayer())
if SubString(text, 0, 6) == "-load " then
call Load(p, SubString(text, 6, StringLength(text)))
elseif text == "-repick" then
if heroes[p] != null then
call Repick(p)
endif
elseif text == "-save" then
if heroes[p] != null then
set written = written + 1
call Say("code " + Code(heroes[p]))
endif
endif
endfunction
function Decide takes nothing returns nothing
local integer i = 0
local integer yes = 0
loop
exitwhen i == 2
call DialogDisplay(Player(i), question, false)
if voteOf[i] == 1 then
set yes = yes + 1
endif
set voteOf[i] = -1
set i = i + 1
endloop
if yes == 2 then
set decided = decided + 1
if decided == 3 then
set kicked = kicked + 1
call RemovePlayer(Player(2), ConvertPlayerGameResult(1))
call Say("kicked slot " + I2S(GetHandleId(GetPlayerSlotState(Player(2)))))
endif
endif
set voted = 0
call TimerDialogDisplay(shown, false)
endfunction
function Votes takes nothing returns nothing
local integer i = 0
local integer p = GetPlayerId(GetTriggerPlayer())
if GetClickedDialog() != question then
call Say("WRONG dialog")
endif
loop
exitwhen i == 3 or answers[i] == GetClickedButton()
set i = i + 1
endloop
if i == 3 then
call Say("WRONG button")
endif
if voteOf[p] == -1 then
set voted = voted + 1
endif
set voteOf[p] = i
set answered = answered + 1
if voted == 2 then
call PauseTimer(dead)
call Decide()
endif
endfunction
function Ask takes nothing returns nothing
local integer i = 0
set asked = asked + 1
call DialogClear(question)
call DialogSetMessage(question, "Vote " + I2S(asked))
set answers[0] = DialogAddButton(question, "No", 78)
set answers[1] = DialogAddButton(question, "Yes", 89)
set answers[2] = DialogAddButton(question, "Later", 0)
loop
exitwhen i == 2
set voteOf[i] = -1
call DialogDisplay(Player(i), question, true)
set i = i + 1
endloop
call TimerStart(dead, 8.0, false, function Decide)
call TimerDialogSetTitle(shown, "Votes")
call TimerDialogDisplay(shown, true)
call Say("vote " + I2S(GetHandleId(question)) + " " + I2S(GetHandleId(answers[0])) + " " + I2S(GetHandleId(answers[1])))
endfunction
function Look takes nothing returns nothing
local integer p = 0
local location l = null
loop
exitwhen p == 2
if heroes[p] != null then
set l = GetUnitLoc(heroes[p])
if GetLocalPlayer() == Player(p) then
call SetCameraField(ConvertCameraField(0), 1650.0 + GetLocationZ(l), 0.5)
call SetCameraField(ConvertCameraField(5), GetUnitFacing(heroes[p]), 0.5)
call PanCameraToTimed(GetUnitX(heroes[p]), GetUnitY(heroes[p]), 0.1)
call SetCameraTargetController(heroes[p], 0.0, 0.0, false)
endif
call RemoveLocation(l)
set pans = pans + 1
endif
set p = p + 1
endloop
set l = null
endfunction
function Shake takes nothing returns nothing
set shakes = shakes + 1
if GetLocalPlayer() == Player(1) then
call CameraSetTargetNoise(20.0, 500.0)
call CameraSetupApplyForceDuration(view, true, 0.5)
else
call CameraSetTargetNoise(0.0, 0.0)
call ResetToGameCamera(0.2)
endif
endfunction
function Walk takes nothing returns nothing
local integer p = 0
loop
exitwhen p == 2
if heroes[p] != null then
call IssuePointOrder(heroes[p], "move", GetRandomReal(400.0, 3600.0), GetRandomReal(400.0, 3600.0))
endif
set p = p + 1
endloop
endfunction
function Report takes nothing returns nothing
call Say("sold " + I2S(sold) + " repicks " + I2S(repicks) + " written " + I2S(written) + " read " + I2S(read) + " refused " + I2S(refused))
call Say("asked " + I2S(asked) + " answered " + I2S(answered) + " decided " + I2S(decided) + " kicked " + I2S(kicked) + " pans " + I2S(pans) + " shakes " + I2S(shakes))
endfunction
function Start takes nothing returns nothing
call Buy(0, 0)
call Buy(1, 1)
endfunction
function main takes nothing returns nothing
local trigger t = CreateTrigger()
local trigger votes = CreateTrigger()
local trigger hired = CreateTrigger()
local integer p = 0
set kinds[0] = 'Xh02'
set kinds[1] = 'Xh03'
set kinds[2] = 'Xh04'
set tavern = CreateUnit(Player(15), 'x0t1', 2048.0, 2048.0, 270.0)
call TriggerRegisterPlayerUnitEvent(hired, Player(15), ConvertPlayerUnitEvent(269), null)
call TriggerAddAction(hired, function Hired)
set question = DialogCreate()
call TriggerRegisterDialogEvent(votes, question)
call TriggerAddAction(votes, function Votes)
set dead = CreateTimer()
set shown = CreateTimerDialog(dead)
set view = CreateCameraSetup()
call CameraSetupSetField(view, ConvertCameraField(0), 2000.0, 0.0)
call CameraSetupSetDestPosition(view, 2000.0, 2000.0, 0.0)
loop
exitwhen p == 2
call TriggerRegisterPlayerChatEvent(t, Player(p), "-", false)
call SetUnitInvulnerable(CreateUnit(Player(p), 'x0c1', 1900.0 + 300.0 * p, 1800.0, 0.0), true)
set p = p + 1
endloop
call TriggerAddAction(t, function Chat)
call TimerStart(CreateTimer(), 3.0, false, function Start)
call TimerStart(CreateTimer(), 10.0, true, function Again)
call TimerStart(CreateTimer(), 11.0, true, function Ask)
call TimerStart(CreateTimer(), 0.1, true, function Look)
call TimerStart(CreateTimer(), 5.0, true, function Shake)
call TimerStart(CreateTimer(), 3.0, true, function Walk)
call TimerStart(CreateTimer(), 10.0, true, function Report)
set t = null
set votes = null
set hired = null
endfunction
