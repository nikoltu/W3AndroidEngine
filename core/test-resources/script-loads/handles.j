globals
    unit array who
    integer ticks = 0
    integer total = 0
    hashtable data = null
    unitevent died = null
endglobals
function Mod takes integer a, integer b returns integer
    return a - (a / b) * b
endfunction
function Report takes nothing returns nothing
    set total = Mod(total, 1000000)
    call Tell(total)
endfunction
function Yes takes nothing returns boolean
    set total = total + 1
    return true
endfunction
function Act takes nothing returns nothing
    set total = total + 2
endfunction
function Late takes nothing returns nothing
    set total = total + 1000
endfunction
function Count takes nothing returns nothing
    if GetEnumUnit() != null then
        set total = total + 3
    endif
endfunction
function Tick takes nothing returns nothing
    local timer t = CreateTimer()
    local trigger g = CreateTrigger()
    local conditionfunc c = Condition(function Yes)
    local triggeraction a = null
    local group u = CreateGroup()
    local location l = Location(ticks, 0.0)
    local rect r = Rect(0.0, 0.0, 64.0, 64.0)
    local region e = CreateRegion()
    local force f = CreateForce()
    local dialog d = DialogCreate()
    local item i = CreateItem('I000', 300.0, 300.0)
    local unit w = CreateUnit(Player(1), 'x006', 2500.0, 2500.0, 0.0)
    local effect s = AddSpecialEffect("a.mdx", 100.0, 200.0)
    local texttag x = CreateTextTag()
    local sound n = CreateSound("Sound\\Hit.wav", false, true, true, 10, 10, "")
    local multiboard m = null
    local leaderboard b = null
    local image p = CreateImage("a.blp", 64.0, 64.0, 0.0, 300.0, 300.0, 0.0, 0.0, 0.0, 0.0, 1)
    local lightning h = AddLightning("CLPB", false, 100.0, 100.0, 500.0, 500.0)
    local integer k = GetHandleId(t)
    set ticks = ticks + 1
    call TimerStart(t, 5.0, false, function Late)
    call TriggerRegisterUnitEvent(g, who[0], died)
    call TriggerAddCondition(g, c)
    set a = TriggerAddAction(g, function Act)
    call GroupAddUnit(u, who[0])
    call GroupAddUnit(u, w)
    call ForGroup(u, function Count)
    call SaveInteger(data, k, 1, ticks)
    call SaveGroupHandle(data, k, 2, u)
    call RegionAddRect(e, r)
    call TriggerRegisterEnterRegion(g, e, null)
    call ForceAddPlayer(f, Player(1))
    call DialogAddButton(d, "Yes", 0)
    call TriggerEvaluate(g)
    call TriggerExecute(g)
    set total = total + LoadInteger(data, k, 1) + R2I(GetLocationX(l)) - ticks
    call SetTextTagText(x, "a", 0.02)
    call SetTextTagPermanent(x, false)
    call SetTextTagLifespan(x, 1.0)
    call KillSoundWhenDone(n)
    if Mod(ticks, 20) == 0 then
        set m = CreateMultiboard()
        call MultiboardSetRowCount(m, 2)
        call MultiboardSetColumnCount(m, 2)
        call DestroyMultiboard(m)
        set b = CreateLeaderboard()
        call DestroyLeaderboard(b)
    endif
    call Report()
    call GroupRemoveUnit(u, w)
    call FlushChildHashtable(data, k)
    call TriggerRemoveAction(g, a)
    call DestroyTrigger(g)
    call DestroyBoolExpr(c)
    call DestroyGroup(u)
    call RemoveLocation(l)
    call RemoveRegion(e)
    call RemoveRect(r)
    call DestroyForce(f)
    call DialogDestroy(d)
    call RemoveItem(i)
    call RemoveUnit(w)
    call DestroyEffect(s)
    call DestroyImage(p)
    call DestroyLightning(h)
    call DestroyTimer(t)
    set t = null
    set g = null
    set c = null
    set a = null
    set u = null
    set l = null
    set r = null
    set e = null
    set f = null
    set d = null
    set i = null
    set w = null
    set s = null
    set x = null
    set n = null
    set m = null
    set b = null
    set p = null
    set h = null
endfunction
function main takes nothing returns nothing
    local integer i = 0
    loop
        exitwhen i == 120
        set who[i] = Mage(Mod(i, 2), i)
        set i = i + 1
    endloop
    set data = InitHashtable()
    set died = ConvertUnitEvent(53)
    call TimerStart(CreateTimer(), 0.03, true, function Tick)
endfunction
