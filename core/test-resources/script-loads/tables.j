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
    local integer key
    if ticks < 100 then
        loop
            exitwhen i == 1000
            set key = ticks * 1000 + i
            call SaveInteger(data, key / 100 + 5000000, Mod(key, 100), key)
            set i = i + 1
        endloop
    else
        loop
            exitwhen i == 200
            set key = Mod(ticks * 331 + i * 7919, 100000)
            set total = total + LoadInteger(data, key / 100 + 5000000, Mod(key, 100))
            call SaveInteger(data, key / 100 + 5000000, Mod(key, 100), key + ticks)
            call SaveReal(data, GetHandleId(who[Mod(i, 120)]), 1, i * 0.5)
            call SaveUnitHandle(data, GetHandleId(who[Mod(i, 120)]), 2, who[i / 2])
            if LoadUnitHandle(data, GetHandleId(who[Mod(i, 120)]), 2) != null and HaveSavedInteger(data, i, 7) then
                set total = total + 1
            endif
            set total = total + R2I(LoadReal(data, GetHandleId(who[Mod(i, 120)]), 1))
            set i = i + 1
        endloop
        call FlushChildHashtable(data, GetHandleId(who[Mod(ticks, 120)]))
    endif
    call Report()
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
    call TimerStart(CreateTimer(), 0.03, true, function Tick)
endfunction
