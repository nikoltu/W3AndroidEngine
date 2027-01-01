globals
    unit array who
    hashtable data = null
    rect everywhere = null
    integer ticks = 0
    integer total = 0
    integer array count
    real array angle
    texttag array tag
    multiboard array board
    group found = null
    group near = null
    string text = ""
    unit seeker = null
endglobals
function Mod takes integer a, integer b returns integer
    return a - (a / b) * b
endfunction
function Report takes nothing returns nothing
    set ticks = ticks + 1
    set total = Mod(total, 1000000)
    call Tell(total)
endfunction
function Lives takes nothing returns boolean
    return GetUnitState(GetFilterUnit(), ConvertUnitState(0)) > 0.405 and IsUnitEnemy(GetFilterUnit(), Player(0))
endfunction
function Each takes nothing returns nothing
    set total = total + GetUnitUserData(GetEnumUnit())
endfunction
function Tick takes nothing returns nothing
    local unit u
    call GroupEnumUnitsInRect(found, everywhere, Filter(function Lives))
    call ForGroup(found, function Each)
    loop
        set u = FirstOfGroup(found)
        exitwhen u == null
        call GroupRemoveUnit(found, u)
        if GetUnitX(u) > 1000.0 then
            call GroupAddUnit(near, u)
        endif
    endloop
    call GroupClear(near)
    call GroupEnumUnitsInRange(found, 2000.0, 1000.0, 5000.0, null)
    call ForGroup(found, function Each)
    call Report()
endfunction
function main takes nothing returns nothing
    local integer i = 0
    set everywhere = Rect(0.0, 0.0, 4000.0, 4000.0)
    set data = InitHashtable()
    loop
        exitwhen i == 500
        set who[i] = Mage(Mod(i, 2), i)
        call SetUnitUserData(who[i], i)
        set i = i + 1
    endloop
    set found = CreateGroup()
    set near = CreateGroup()
    call TimerStart(CreateTimer(), 0.10, true, function Tick)
endfunction
