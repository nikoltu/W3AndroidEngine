globals
    unit array who
    integer ticks = 0
    integer total = 0
    item array thing
    rect part = null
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
function Worth takes nothing returns boolean
    return Mod(GetItemUserData(GetFilterItem()), 3) != 0
endfunction
function Look takes nothing returns nothing
    set total = total + GetItemUserData(GetEnumItem())
endfunction
function Tick takes nothing returns nothing
    local integer i = 0
    local integer n
    local integer c = Mod(ticks, 30)
    call EnumItemsInRect(part, Condition(function Worth), function Look)
    loop
        exitwhen i == 20
        set n = Mod(ticks * 20 + i, 5000)
        call RemoveItem(thing[n])
        set thing[n] = CreateItem('xi02', 100.0 + Mod(n * 37, 3800), 100.0 + Mod(n * 91, 3800))
        call SetItemUserData(thing[n], n)
        set n = Mod(n + 2500, 5000)
        call SetItemPosition(thing[n], 100.0 + Mod(n * 53 + ticks, 3800), 100.0 + Mod(n * 17, 3800))
        set i = i + 1
    endloop
    if c == 0 then
        call EnumItemsInRect(everywhere, null, function Look)
    endif
    call Report()
endfunction
function main takes nothing returns nothing
    local integer i = 0
    set everywhere = Rect(0.0, 0.0, 4000.0, 4000.0)
    set part = Rect(1500.0, 1500.0, 2500.0, 2500.0)
    loop
        exitwhen i == 120
        set who[i] = Mage(Mod(i, 2), i)
        set i = i + 1
    endloop
    set i = 0
    loop
        exitwhen i == 5000
        set thing[i] = CreateItem('xi02', 100.0 + Mod(i * 37, 3800), 100.0 + Mod(i * 91, 3800))
        call SetItemUserData(thing[i], i)
        set i = i + 1
    endloop
    call TimerStart(CreateTimer(), 0.03, true, function Tick)
endfunction
