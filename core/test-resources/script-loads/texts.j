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
    loop
        exitwhen i == 300
        if Mod(ticks + i, 40) == 0 then
            call DestroyTextTag(tag[i])
            set tag[i] = CreateTextTag()
            call SetTextTagText(tag[i], "|cffffcc00" + I2S(Mod(ticks * 31 + i, 300)) + "|r", 0.023)
            call SetTextTagPermanent(tag[i], true)
            call SetTextTagVisibility(tag[i], true)
        endif
        call SetTextTagPos(tag[i], GetUnitX(who[Mod(i, 120)]), GetUnitY(who[Mod(i, 120)]) + ticks, 30.0)
        call SetTextTagColor(tag[i], 255, 200, 0, 255 - Mod(ticks + i, 40) * 6)
        set i = i + 1
    endloop
    call Report()
endfunction
function StartTexts takes nothing returns nothing
    local integer i = 0
    loop
        exitwhen i == 300
        set tag[i] = CreateTextTag()
        set i = i + 1
    endloop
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
    call StartTexts()
    call TimerStart(CreateTimer(), 0.03, true, function Tick)
endfunction
