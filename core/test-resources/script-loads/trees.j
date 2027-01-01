globals
    unit array who
    integer ticks = 0
    integer total = 0
    rect everywhere = null
endglobals
function Mod takes integer a, integer b returns integer
    return a - (a / b) * b
endfunction
function Report takes nothing returns nothing
    set ticks = ticks + 1
    set total = Mod(total, 1000000)
    call Tell(total)
endfunction
function Stands takes nothing returns boolean
    return GetDestructableLife(GetFilterDestructable()) > 0.4
endfunction
function Look takes nothing returns nothing
    if GetDestructableX(GetEnumDestructable()) > 2000.0 then
        set total = total + 1
    endif
endfunction
function Tick takes nothing returns nothing
    call EnumDestructablesInRect(everywhere, Condition(function Stands), function Look)
    call Report()
endfunction
function main takes nothing returns nothing
    local integer i = 0
    set everywhere = Rect(0.0, 0.0, 4000.0, 4000.0)
    loop
        exitwhen i == 120
        set who[i] = Mage(Mod(i, 2), i)
        set i = i + 1
    endloop
    set i = 0
    loop
        exitwhen i == 3000
        call Tree(100.0 + Mod(i * 37, 3800), 100.0 + Mod(i * 91, 3800))
        set i = i + 1
    endloop
    call TimerStart(CreateTimer(), 0.03, true, function Tick)
endfunction
