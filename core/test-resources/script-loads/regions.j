globals
    unit array who
    integer ticks = 0
    integer total = 0
    region array place
endglobals
function Mod takes integer a, integer b returns integer
    return a - (a / b) * b
endfunction
function Report takes nothing returns nothing
    set ticks = ticks + 1
    set total = Mod(total, 1000000)
    call Tell(total)
endfunction
function Mine takes nothing returns boolean
    return GetPlayerId(GetOwningPlayer(GetEnteringUnit())) == 0
endfunction
function Enters takes nothing returns nothing
    set total = total + GetUnitUserData(GetEnteringUnit())
    if GetTriggeringRegion() == place[7] then
        set total = total + 1000
    endif
endfunction
function Tick takes nothing returns nothing
    local integer i = 0
    loop
        exitwhen i == 120
        call SetUnitX(who[i], 200.0 + Mod(i * 331 + ticks * 24, 3600))
        set i = i + 1
    endloop
    call Report()
endfunction
function main takes nothing returns nothing
    local integer i = 0
    local real x
    local real y
    local trigger t
    loop
        exitwhen i == 200
        set x = 200.0 + Mod(i, 20) * 180.0
        set y = 150.0 + (i / 20) * 60.0
        set place[i] = CreateRegion()
        call RegionAddRect(place[i], Rect(x, y, x + 128.0, y + 64.0))
        set t = CreateTrigger()
        call TriggerRegisterEnterRegion(t, place[i], null)
        call TriggerAddCondition(t, Condition(function Mine))
        call TriggerAddAction(t, function Enters)
        set i = i + 1
    endloop
    set i = 0
    loop
        exitwhen i == 120
        set who[i] = Mage(Mod(i, 2), i)
        call SetUnitUserData(who[i], i)
        set i = i + 1
    endloop
    call TimerStart(CreateTimer(), 0.03, true, function Tick)
endfunction
