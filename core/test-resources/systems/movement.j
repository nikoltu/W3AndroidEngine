// Units moved by the script 32 times a second: pushed, thrown and shot at, against trees and the edge of the map.
globals
unit array moved
unit array aim
integer array kind
real array vx
real array vy
real array left
real array whole
integer count = 0
item probe = null
group near = null
group done = null
unit shooter = null
integer pushes = 0
integer stopped = 0
integer jumps = 0
integer shots = 0
integer struck = 0
integer lostAim = 0
integer killed = 0
integer walked = 0
integer place = 0
endglobals
function IsAlive takes nothing returns boolean
return GetUnitAbilityLevel(GetFilterUnit(), 'Aloc') == 0 and GetWidgetLife(GetFilterUnit()) > 0.405
endfunction
function Inside takes real v returns real
if v < 64.0 then
return 64.0
elseif v > 4032.0 then
return 4032.0
endif
return v
endfunction
function IsFree takes real x, real y returns boolean
local real dx = 0.0
local real dy = 0.0
call SetItemVisible(probe, true)
call SetItemPosition(probe, x, y)
set dx = GetItemX(probe) - x
set dy = GetItemY(probe) - y
call SetItemVisible(probe, false)
return dx * dx + dy * dy < 100.0
endfunction
function Take takes integer i returns nothing
set count = count - 1
set moved[i] = moved[count]
set aim[i] = aim[count]
set kind[i] = kind[count]
set vx[i] = vx[count]
set vy[i] = vy[count]
set left[i] = left[count]
set whole[i] = whole[count]
set moved[count] = null
set aim[count] = null
endfunction
function Add takes unit u, unit at, integer what, real x, real y, real seconds returns nothing
set moved[count] = u
set aim[count] = at
set kind[count] = what
set vx[count] = x
set vy[count] = y
set left[count] = seconds
set whole[count] = seconds
set count = count + 1
endfunction
// A unit on its way is a hair beside the place it was given.
function IsFar takes real a, real b returns boolean
return a - b > 0.01 or b - a > 0.01
endfunction
function MoveTo takes unit u, real x, real y returns nothing
call SetUnitX(u, x)
call SetUnitY(u, y)
if IsFar(GetUnitX(u), x) or IsFar(GetUnitY(u), y) then
call Say("WRONG place " + R2S(GetUnitX(u)) + " for " + R2S(x) + ", " + R2S(GetUnitY(u)) + " for " + R2S(y))
endif
endfunction
function Pushed takes integer i returns boolean
local real x = Inside(GetUnitX(moved[i]) + vx[i])
local real y = Inside(GetUnitY(moved[i]) + vy[i])
if GetWidgetLife(moved[i]) <= 0.405 then
return true
endif
if not IsFree(x, y) then
set stopped = stopped + 1
return true
endif
call MoveTo(moved[i], x, y)
set vx[i] = vx[i] * 0.95
set vy[i] = vy[i] * 0.95
return left[i] <= 0.0
endfunction
function Jumping takes integer i returns boolean
local real part = 1.0 - left[i] / whole[i]
local real height = 1200.0 * part * (1.0 - part)
if left[i] <= 0.0 or GetWidgetLife(moved[i]) <= 0.405 then
call SetUnitFlyHeight(moved[i], 0.0, 0.0)
call PauseUnit(moved[i], false)
call SetUnitPosition(moved[i], GetUnitX(moved[i]), GetUnitY(moved[i]))
call IssuePointOrder(moved[i], "attack", 2000.0, 2000.0)
return true
endif
call MoveTo(moved[i], Inside(GetUnitX(moved[i]) + vx[i]), Inside(GetUnitY(moved[i]) + vy[i]))
call SetUnitFlyHeight(moved[i], height, 0.0)
if GetUnitFlyHeight(moved[i]) - height > 0.01 or height - GetUnitFlyHeight(moved[i]) > 0.01 then
call Say("WRONG height " + R2S(GetUnitFlyHeight(moved[i])) + " for " + R2S(height))
endif
if not IsUnitPaused(moved[i]) then
call Say("WRONG jumps unpaused")
endif
return false
endfunction
function Flying takes integer i returns boolean
local real dx = 0.0
local real dy = 0.0
local real far = 0.0
if GetUnitTypeId(aim[i]) == 0 or GetWidgetLife(aim[i]) <= 0.405 then
set lostAim = lostAim + 1
call RemoveUnit(moved[i])
return true
endif
set dx = GetUnitX(aim[i]) - GetUnitX(moved[i])
set dy = GetUnitY(aim[i]) - GetUnitY(moved[i])
set far = SquareRoot(dx * dx + dy * dy)
if far < 25.0 then
set struck = struck + 1
call UnitDamageTarget(shooter, aim[i], 60.0, true, true, ConvertAttackType(5), ConvertDamageType(26), null)
call KillUnit(moved[i])
return true
endif
call MoveTo(moved[i], GetUnitX(moved[i]) + dx / far * 20.0, GetUnitY(moved[i]) + dy / far * 20.0)
call SetUnitFacing(moved[i], Atan2(dy, dx) * 57.29578)
return false
endfunction
function Move takes nothing returns nothing
local integer i = 0
local boolean ends = false
loop
exitwhen i >= count
set left[i] = left[i] - 0.03125
if kind[i] == 1 then
set ends = Pushed(i)
elseif kind[i] == 2 then
set ends = Jumping(i)
else
set ends = Flying(i)
endif
if ends then
call Take(i)
else
set i = i + 1
endif
endloop
endfunction
function PushOne takes nothing returns nothing
local real angle = Atan2(GetUnitY(GetEnumUnit()) - GetUnitY(shooter), GetUnitX(GetEnumUnit()) - GetUnitX(shooter))
set pushes = pushes + 1
call Add(GetEnumUnit(), null, 1, 25.0 * Cos(angle), 25.0 * Sin(angle), 1.0)
endfunction
function Push takes nothing returns nothing
call SetUnitPosition(shooter, GetRandomReal(100.0, 4000.0), GetRandomReal(100.0, 4000.0))
call GroupEnumUnitsInRange(near, GetUnitX(shooter), GetUnitY(shooter), 700.0, Filter(function IsAlive))
call GroupRemoveUnit(near, shooter)
call ForGroup(near, function PushOne)
endfunction
function Jump takes nothing returns nothing
local unit u = null
call GroupEnumUnitsOfPlayer(near, Player(0), Filter(function IsAlive))
call GroupRemoveUnit(near, shooter)
set u = FirstOfGroup(near)
if u != null and not IsUnitPaused(u) then
set jumps = jumps + 1
call UnitAddAbility(u, 'Amrf')
call UnitRemoveAbility(u, 'Amrf')
call PauseUnit(u, true)
call Add(u, null, 2, GetRandomReal(-15.0, 15.0), GetRandomReal(-15.0, 15.0), 1.0)
endif
set u = null
endfunction
function Shoot takes nothing returns nothing
local unit u = null
local integer i = 0
call GroupEnumUnitsInRange(near, 2000.0, 2000.0, 1800.0, Filter(function IsAlive))
call GroupRemoveUnit(near, shooter)
loop
set u = FirstOfGroup(near)
exitwhen u == null or i == 6
call GroupRemoveUnit(near, u)
set shots = shots + 1
call Add(CreateUnit(Player(0), 'x0d1', GetUnitX(shooter), GetUnitY(shooter), 0.0), u, 3, 0.0, 0.0, 0.0)
set i = i + 1
endloop
set u = null
endfunction
function WalkOne takes nothing returns nothing
local unit u = GetEnumUnit()
if IsUnitInGroup(u, done) then
call Say("WRONG twice in one walk")
endif
call GroupAddUnit(done, u)
set walked = walked + 1
if GetRandomInt(1, 4) == 1 then
if GetRandomInt(1, 2) == 1 and GetWidgetLife(u) > 0.405 then
call KillUnit(u)
endif
set killed = killed + 1
call RemoveUnit(u)
endif
set u = null
endfunction
function Walk takes nothing returns nothing
call GroupEnumUnitsInRange(near, 2000.0, 2000.0, 900.0, Filter(function IsAlive))
call GroupRemoveUnit(near, shooter)
call ForGroup(near, function WalkOne)
call GroupClear(done)
endfunction
function ModuloPlace takes integer i returns integer
if i >= 7 then
return 0
endif
return i
endfunction
function Fill takes nothing returns nothing
local integer side = 0
local integer have = 0
local unit u = null
loop
exitwhen side == 2
set have = 0
call GroupEnumUnitsOfPlayer(near, Player(side), Filter(function IsAlive))
loop
set u = FirstOfGroup(near)
exitwhen u == null
call GroupRemoveUnit(near, u)
set have = have + 1
endloop
loop
exitwhen have >= 12
set place = ModuloPlace(place + 1)
set u = CreateUnit(Player(side), 'x001', 600.0 + 400.0 * place, 800.0 + 2400.0 * side, 0.0)
call IssuePointOrder(u, "attack", 2000.0, 2000.0)
set have = have + 1
endloop
set side = side + 1
endloop
set u = null
endfunction
function Report takes nothing returns nothing
call Say("pushes " + I2S(pushes) + " stopped " + I2S(stopped) + " jumps " + I2S(jumps) + " shots " + I2S(shots) + " struck " + I2S(struck))
call Say("lost " + I2S(lostAim) + " walked " + I2S(walked) + " killed " + I2S(killed) + " moving " + I2S(count))
endfunction
function main takes nothing returns nothing
local integer i = 0
set near = CreateGroup()
set done = CreateGroup()
set probe = CreateItem('xi01', 100.0, 100.0)
call SetItemVisible(probe, false)
loop
exitwhen i == 16
call CreateDestructable('xt01', 1024.0, 1088.0 + 128.0 * i, 0.0, 1.0, 0)
call CreateDestructable('xt01', 3072.0, 1088.0 + 128.0 * i, 0.0, 1.0, 0)
set i = i + 1
endloop
set shooter = CreateUnit(Player(0), 'x0p1', 2000.0, 2000.0, 0.0)
call Fill()
call TimerStart(CreateTimer(), 0.03125, true, function Move)
call TimerStart(CreateTimer(), 1.7, true, function Push)
call TimerStart(CreateTimer(), 0.9, true, function Jump)
call TimerStart(CreateTimer(), 0.7, true, function Shoot)
call TimerStart(CreateTimer(), 6.0, true, function Walk)
call TimerStart(CreateTimer(), 2.0, true, function Fill)
call TimerStart(CreateTimer(), 10.0, true, function Report)
endfunction
