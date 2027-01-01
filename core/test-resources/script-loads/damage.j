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
function Is0 takes nothing returns boolean
    return GetUnitTypeId(GetTriggerUnit()) == 'n000'
endfunction
function Is1 takes nothing returns boolean
    return GetUnitTypeId(GetTriggerUnit()) == 'n001'
endfunction
function Is2 takes nothing returns boolean
    return GetUnitTypeId(GetTriggerUnit()) == 'n002'
endfunction
function Is3 takes nothing returns boolean
    return GetUnitTypeId(GetTriggerUnit()) == 'n003'
endfunction
function Is4 takes nothing returns boolean
    return GetUnitTypeId(GetTriggerUnit()) == 'n004'
endfunction
function Is5 takes nothing returns boolean
    return GetUnitTypeId(GetTriggerUnit()) == 'n005'
endfunction
function Is6 takes nothing returns boolean
    return GetUnitTypeId(GetTriggerUnit()) == 'n006'
endfunction
function Is7 takes nothing returns boolean
    return GetUnitTypeId(GetTriggerUnit()) == 'n007'
endfunction
function Is8 takes nothing returns boolean
    return GetUnitTypeId(GetTriggerUnit()) == 'n008'
endfunction
function Is9 takes nothing returns boolean
    return GetUnitTypeId(GetTriggerUnit()) == 'n009'
endfunction
function Is10 takes nothing returns boolean
    return GetUnitTypeId(GetTriggerUnit()) == 'n010'
endfunction
function Is11 takes nothing returns boolean
    return GetUnitTypeId(GetTriggerUnit()) == 'n011'
endfunction
function Is12 takes nothing returns boolean
    return GetUnitTypeId(GetTriggerUnit()) == 'n012'
endfunction
function Is13 takes nothing returns boolean
    return GetUnitTypeId(GetTriggerUnit()) == 'n013'
endfunction
function Is14 takes nothing returns boolean
    return GetUnitTypeId(GetTriggerUnit()) == 'n014'
endfunction
function Is15 takes nothing returns boolean
    return GetUnitTypeId(GetTriggerUnit()) == 'n015'
endfunction
function Is16 takes nothing returns boolean
    return GetUnitTypeId(GetTriggerUnit()) == 'n016'
endfunction
function Is17 takes nothing returns boolean
    return GetUnitTypeId(GetTriggerUnit()) == 'n017'
endfunction
function Is18 takes nothing returns boolean
    return GetUnitTypeId(GetTriggerUnit()) == 'n018'
endfunction
function Is19 takes nothing returns boolean
    return GetUnitTypeId(GetTriggerUnit()) == 'n019'
endfunction
function OnHit takes nothing returns nothing
    local unit source = GetEventDamageSource()
    local integer id = GetUnitUserData(GetTriggerUnit())
    if GetUnitTypeId(GetEventDamageSource()) == 'h000' then
        set total = total + 0
    elseif GetUnitTypeId(GetEventDamageSource()) == 'h001' then
        set total = total + 1
    elseif GetUnitTypeId(GetEventDamageSource()) == 'h002' then
        set total = total + 2
    elseif GetUnitTypeId(GetEventDamageSource()) == 'h003' then
        set total = total + 3
    elseif GetUnitTypeId(GetEventDamageSource()) == 'h004' then
        set total = total + 4
    elseif GetUnitTypeId(GetEventDamageSource()) == 'h005' then
        set total = total + 5
    elseif GetUnitTypeId(GetEventDamageSource()) == 'h006' then
        set total = total + 6
    elseif GetUnitTypeId(GetEventDamageSource()) == 'h007' then
        set total = total + 7
    elseif GetUnitTypeId(GetEventDamageSource()) == 'h008' then
        set total = total + 8
    elseif GetUnitTypeId(GetEventDamageSource()) == 'h009' then
        set total = total + 9
    elseif GetUnitTypeId(GetEventDamageSource()) == 'h010' then
        set total = total + 10
    elseif GetUnitTypeId(GetEventDamageSource()) == 'h011' then
        set total = total + 11
    elseif GetUnitTypeId(GetEventDamageSource()) == 'h012' then
        set total = total + 12
    elseif GetUnitTypeId(GetEventDamageSource()) == 'h013' then
        set total = total + 13
    elseif GetUnitTypeId(GetEventDamageSource()) == 'h014' then
        set total = total + 14
    elseif GetUnitTypeId(GetEventDamageSource()) == 'h015' then
        set total = total + 15
    elseif GetUnitTypeId(GetEventDamageSource()) == 'h016' then
        set total = total + 16
    elseif GetUnitTypeId(GetEventDamageSource()) == 'h017' then
        set total = total + 17
    elseif GetUnitTypeId(GetEventDamageSource()) == 'h018' then
        set total = total + 18
    elseif GetUnitTypeId(GetEventDamageSource()) == 'h019' then
        set total = total + 19
    elseif GetUnitTypeId(GetEventDamageSource()) == 'h020' then
        set total = total + 20
    elseif GetUnitTypeId(GetEventDamageSource()) == 'h021' then
        set total = total + 21
    elseif GetUnitTypeId(GetEventDamageSource()) == 'h022' then
        set total = total + 22
    elseif GetUnitTypeId(GetEventDamageSource()) == 'h023' then
        set total = total + 23
    elseif GetUnitTypeId(GetEventDamageSource()) == 'h024' then
        set total = total + 24
    elseif GetUnitTypeId(GetEventDamageSource()) == 'h025' then
        set total = total + 25
    elseif GetUnitTypeId(GetEventDamageSource()) == 'h026' then
        set total = total + 26
    elseif GetUnitTypeId(GetEventDamageSource()) == 'h027' then
        set total = total + 27
    elseif GetUnitTypeId(GetEventDamageSource()) == 'h028' then
        set total = total + 28
    elseif GetUnitTypeId(GetEventDamageSource()) == 'h029' then
        set total = total + 29
    else
        set count[id] = count[id] + R2I(GetEventDamage())
        set total = total + GetUnitUserData(source)
    endif
    set source = null
endfunction
function IsHit takes nothing returns boolean
    return GetEventDamage() > 0.0
endfunction
function Never takes nothing returns nothing
    set total = total + 1
endfunction
function Hears takes trigger t returns nothing
    local integer i = 0
    loop
        exitwhen i == 120
        call TriggerRegisterUnitEvent(t, who[i], ConvertUnitEvent(52))
        set i = i + 1
    endloop
endfunction
function Listen takes conditionfunc c returns nothing
    local trigger t = CreateTrigger()
    call Hears(t)
    call TriggerAddCondition(t, c)
    call TriggerAddAction(t, function Never)
    set t = null
endfunction
function StartHits takes nothing returns nothing
    local trigger t = CreateTrigger()
    call Hears(t)
    call TriggerAddCondition(t, Condition(function IsHit))
    call TriggerAddAction(t, function OnHit)
    call Listen(Condition(function Is0))
    call Listen(Condition(function Is1))
    call Listen(Condition(function Is2))
    call Listen(Condition(function Is3))
    call Listen(Condition(function Is4))
    call Listen(Condition(function Is5))
    call Listen(Condition(function Is6))
    call Listen(Condition(function Is7))
    call Listen(Condition(function Is8))
    call Listen(Condition(function Is9))
    call Listen(Condition(function Is10))
    call Listen(Condition(function Is11))
    call Listen(Condition(function Is12))
    call Listen(Condition(function Is13))
    call Listen(Condition(function Is14))
    call Listen(Condition(function Is15))
    call Listen(Condition(function Is16))
    call Listen(Condition(function Is17))
    call Listen(Condition(function Is18))
    call Listen(Condition(function Is19))
    set t = null
endfunction
function Tick takes nothing returns nothing
    local integer i = 0
    loop
        exitwhen i == 40
        call UnitDamageTarget(who[i], who[i + 60], 5.0 + i, true, false, ConvertAttackType(0), ConvertDamageType(4), ConvertWeaponType(0))
        call SetUnitState(who[i + 60], ConvertUnitState(0), 600.0)
        set i = i + 1
    endloop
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
    call StartHits()
    call TimerStart(CreateTimer(), 0.03, true, function Tick)
endfunction
