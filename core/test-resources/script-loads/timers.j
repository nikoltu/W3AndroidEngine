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
function OnTimer takes nothing returns nothing
    local timer t = GetExpiredTimer()
    local integer id = LoadInteger(data, GetHandleId(t), 0)
    set count[id] = count[id] + 1
    if count[id] >= 33 then
        set count[id] = 0
        set total = total + id
    endif
    set t = null
endfunction
function StartTimers takes nothing returns nothing
    local integer i = 0
    local timer t
    loop
        exitwhen i == 500
        set t = CreateTimer()
        call SaveInteger(data, GetHandleId(t), 0, i)
        call TimerStart(t, 0.03, true, function OnTimer)
        set i = i + 1
    endloop
    set t = null
endfunction
function main takes nothing returns nothing
    local integer i = 0
    set everywhere = Rect(0.0, 0.0, 4000.0, 4000.0)
    set data = InitHashtable()
    loop
        exitwhen i == 120
        set who[i] = Mage(Mod(i, 2), i)
        call SetUnitUserData(who[i], i)
        set i = i + 1
    endloop
    call StartTimers()
    call TimerStart(CreateTimer(), 0.03, true, function Report)
endfunction
