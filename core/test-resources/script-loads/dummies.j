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
function Tick takes nothing returns nothing
    local integer i = 0
    local unit u
    local real x
    local real y
    loop
        exitwhen i == 200
        set u = who[i]
        set x = GetUnitX(u) + 8.0 * Cos(angle[i])
        set y = GetUnitY(u) + 8.0 * Sin(angle[i])
        set angle[i] = angle[i] + 0.1
        call SetUnitX(u, x)
        call SetUnitY(u, y)
        call SetUnitFacing(u, angle[i] * 57.29578)
        set i = i + 1
    endloop
    set total = total + R2I(x + y)
    set u = null
    call Report()
endfunction
function main takes nothing returns nothing
    local integer i = 0
    set everywhere = Rect(0.0, 0.0, 4000.0, 4000.0)
    set data = InitHashtable()
    loop
        exitwhen i == 200
        set who[i] = Mage(Mod(i, 2), i)
        call SetUnitUserData(who[i], i)
        set i = i + 1
    endloop
    call TimerStart(CreateTimer(), 0.03, true, function Tick)
endfunction
