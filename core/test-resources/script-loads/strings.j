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
function Bar takes integer n returns string
    local string s = ""
    local integer i = 0
    loop
        exitwhen i == 20
        if i < n then
            set s = s + "|cff00ff00I|r"
        else
            set s = s + "|cff808080I|r"
        endif
        set i = i + 1
    endloop
    return s
endfunction
function Tick takes nothing returns nothing
    local integer i = 0
    local string s
    local integer k
    loop
        exitwhen i == 10
        set s = Bar(Mod(ticks + i, 21)) + " " + I2S(ticks * 10 + i) + "/" + R2SW(ticks * 0.5, 1, 1)
        set k = StringLength(s) - 1
        loop
            exitwhen SubString(s, k, k + 1) == " "
            set k = k - 1
        endloop
        set total = total + k + S2I(SubString(s, k + 1, k + 3))
        set i = i + 1
    endloop
    set total = total + Mod(Mod(StringHash(s), 1000) + 1000, 1000)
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
