globals
    unit array who
    integer ticks = 0
    integer total = 0
    texttag array tag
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
    local sound s
    local texttag t
    loop
        exitwhen i == 20
        set s = CreateSound("Sound\\Hit" + I2S(Mod(i, 5)) + ".wav", false, true, true, 10, 10, "")
        call SetSoundVolume(s, 100)
        call SetSoundPosition(s, i * 100.0, 500.0, 0.0)
        call StartSound(s)
        call KillSoundWhenDone(s)
        set i = i + 1
    endloop
    set i = 0
    loop
        exitwhen i == 50
        call DestroyTextTag(tag[i])
        set t = CreateTextTag()
        call SetTextTagText(t, "+" + I2S(Mod(ticks + i, 50)), 0.023)
        call SetTextTagPos(t, i * 50.0, 500.0, 0.0)
        call SetTextTagVelocity(t, 0.0, 0.03)
        call SetTextTagPermanent(t, false)
        call SetTextTagLifespan(t, 1.0)
        set tag[i] = t
        set i = i + 1
    endloop
    set total = total + i
    set s = null
    set t = null
    call Report()
endfunction
function main takes nothing returns nothing
    local integer i = 0
    loop
        exitwhen i == 120
        set who[i] = Mage(Mod(i, 2), i)
        set i = i + 1
    endloop
    call TimerStart(CreateTimer(), 0.03, true, function Tick)
endfunction
