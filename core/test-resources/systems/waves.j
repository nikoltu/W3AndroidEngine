// A defence map: waves walk from region to region past towers, a hero comes back, a board shows it all.
globals
integer wave = 0
integer spawned = 0
integer killed = 0
integer leaked = 0
integer turned = 0
integer alive = 0
integer lives = 0
integer revived = 0
integer falls = 0
integer views = 0
integer ticks = 0
integer leftBy = -1
integer toSpawn = 0
unit hero = null
multiboard board = null
sound horn = null
timer spawner = null
real array stopX
real array stopY
region array stops
endglobals
function Order takes unit u, integer to returns nothing
call SetUnitUserData(u, to)
if not IssuePointOrder(u, "move", stopX[to], stopY[to]) then
call Say("WRONG order refused at " + I2S(to))
endif
endfunction
function IsOnTheWay takes nothing returns boolean
return GetUnitTypeId(GetFilterUnit()) == 'x0c1'
endfunction
function AtStop takes nothing returns nothing
local unit u = GetTriggerUnit()
local integer to = GetUnitUserData(u)
local real dx = GetUnitX(u) - stopX[to]
local real dy = GetUnitY(u) - stopY[to]
if dx * dx + dy * dy < 40000.0 then
set turned = turned + 1
if to == 4 then
set leaked = leaked + 1
set alive = alive - 1
call RemoveUnit(u)
else
call Order(u, to + 1)
endif
endif
set u = null
endfunction
function Died takes nothing returns nothing
if GetUnitTypeId(GetTriggerUnit()) == 'x0c1' then
set killed = killed + 1
set alive = alive - 1
elseif GetTriggerUnit() == hero then
set falls = falls + 1
call TriggerSleepAction(8.0)
if not ReviveHero(hero, 2000.0, 2000.0, true) then
call Say("WRONG hero not revived")
endif
set revived = revived + 1
if GetLocalPlayer() == Player(0) then
call PanCameraToTimed(2000.0, 2000.0, 0.5)
call StartSound(horn)
set views = views + 1
endif
endif
endfunction
function SpawnOne takes nothing returns nothing
if toSpawn == 0 then
call PauseTimer(spawner)
else
set toSpawn = toSpawn - 1
set spawned = spawned + 1
set alive = alive + 1
call Order(CreateUnit(Player(1), 'x0c1', stopX[0], stopY[0], 0.0), 1)
endif
endfunction
function NextWave takes nothing returns nothing
set wave = wave + 1
set toSpawn = toSpawn + 12
call TimerStart(spawner, 0.4, true, function SpawnOne)
if GetWidgetLife(hero) > 0.405 then
call IssuePointOrder(hero, "attack", stopX[1], stopY[1])
endif
endfunction
function Cell takes integer row, integer column, string value returns nothing
local multiboarditem i = MultiboardGetItem(board, row, column)
call MultiboardSetItemValue(i, value)
call MultiboardReleaseItem(i)
set i = null
endfunction
function Ambush takes nothing returns nothing
local integer i = 0
local unit u = null
if GetWidgetLife(hero) > 0.405 then
loop
exitwhen i == 5
set u = CreateUnit(Player(1), 'x001', GetUnitX(hero) + 150.0, GetUnitY(hero) + 60.0 * i, 180.0)
call IssueTargetOrder(u, "attack", hero)
call UnitApplyTimedLife(u, 'BTLF', 15.0)
set i = i + 1
endloop
endif
set u = null
endfunction
function Board takes nothing returns nothing
set ticks = ticks + 1
call MultiboardSetTitleText(board, "Wave " + I2S(wave))
call Cell(0, 1, I2S(killed))
call Cell(1, 1, I2S(leaked))
call Cell(2, 1, I2S(alive))
call Cell(3, 1, I2S(revived))
if GetLocalPlayer() == Player(1) then
call MultiboardDisplay(board, false)
else
call MultiboardDisplay(board, true)
endif
if ticks == 20 then
call Ambush()
set ticks = 0
endif
endfunction
function Leaves takes nothing returns nothing
set leftBy = GetPlayerId(GetTriggerPlayer())
call Say("left " + I2S(leftBy))
endfunction
function Report takes nothing returns nothing
if spawned != killed + leaked + alive then
call Say("WRONG count of the waves")
endif
call Say("wave " + I2S(wave) + " spawned " + I2S(spawned) + " killed " + I2S(killed) + " leaked " + I2S(leaked) + " turned " + I2S(turned))
call Say("alive " + I2S(alive) + " falls " + I2S(falls) + " revived " + I2S(revived) + " views " + I2S(views))
endfunction
function Stop takes integer i, real x, real y returns nothing
set stopX[i] = x
set stopY[i] = y
set stops[i] = CreateRegion()
call RegionAddRect(stops[i], Rect(x - 100.0, y - 100.0, x + 100.0, y + 100.0))
endfunction
function main takes nothing returns nothing
local trigger t = CreateTrigger()
local integer i = 1
call Stop(0, 400.0, 400.0)
call Stop(1, 3600.0, 400.0)
call Stop(2, 3600.0, 3600.0)
call Stop(3, 400.0, 3600.0)
call Stop(4, 400.0, 1200.0)
loop
exitwhen i > 4
call TriggerRegisterEnterRegion(t, stops[i], Filter(function IsOnTheWay))
set i = i + 1
endloop
call TriggerAddAction(t, function AtStop)
set t = CreateTrigger()
call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent(20), null)
call TriggerRegisterPlayerUnitEvent(t, Player(1), ConvertPlayerUnitEvent(20), null)
call TriggerAddAction(t, function Died)
set t = CreateTrigger()
call TriggerRegisterPlayerEvent(t, Player(0), ConvertPlayerEvent(15))
call TriggerRegisterPlayerEvent(t, Player(1), ConvertPlayerEvent(15))
call TriggerAddAction(t, function Leaves)
call CreateUnit(Player(0), 'x0b2', 1600.0, 704.0, 270.0)
call CreateUnit(Player(0), 'x0b2', 3264.0, 2048.0, 270.0)
call CreateUnit(Player(0), 'x0b2', 2048.0, 3264.0, 270.0)
set hero = CreateUnit(Player(0), 'Xh01', 2000.0, 2000.0, 0.0)
set horn = NewSound()
set board = CreateMultiboard()
call MultiboardSetColumnCount(board, 2)
call MultiboardSetRowCount(board, 4)
call Cell(0, 0, "Killed")
call Cell(1, 0, "Leaked")
call Cell(2, 0, "Alive")
call Cell(3, 0, "Revived")
set spawner = CreateTimer()
call NextWave()
call TimerStart(CreateTimer(), 15.0, true, function NextWave)
call TimerStart(CreateTimer(), 1.0, true, function Board)
call TimerStart(CreateTimer(), 10.0, true, function Report)
set t = null
endfunction
