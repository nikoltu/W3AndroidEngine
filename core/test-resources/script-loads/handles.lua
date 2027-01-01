who = {}
ticks = 0
total = 0
data = nil
died = nil
function Mod(a, b)
    return a - (a // b) * b
end
function Report()
    total = Mod(total, 1000000)
    Tell(total)
end
function Yes()
    total = total + 1
    return true
end
function Act()
    total = total + 2
end
function Late()
    total = total + 1000
end
function Count()
    if GetEnumUnit() ~= nil then
        total = total + 3
    end
end
function Tick()
    local t = CreateTimer()
    local g = CreateTrigger()
    local c = Condition(Yes)
    local a = nil
    local u = CreateGroup()
    local l = Location(ticks, 0.0)
    local r = Rect(0.0, 0.0, 64.0, 64.0)
    local e = CreateRegion()
    local f = CreateForce()
    local d = DialogCreate()
    local i = CreateItem(FourCC('I000'), 300.0, 300.0)
    local w = CreateUnit(Player(1), FourCC('x006'), 2500.0, 2500.0, 0.0)
    local s = AddSpecialEffect("a.mdx", 100.0, 200.0)
    local x = CreateTextTag()
    local n = CreateSound("Sound\\Hit.wav", false, true, true, 10, 10, "")
    local m = nil
    local b = nil
    local p = CreateImage("a.blp", 64.0, 64.0, 0.0, 300.0, 300.0, 0.0, 0.0, 0.0, 0.0, 1)
    local h = AddLightning("CLPB", false, 100.0, 100.0, 500.0, 500.0)
    local k = GetHandleId(t)
    ticks = ticks + 1
    TimerStart(t, 5.0, false, Late)
    TriggerRegisterUnitEvent(g, who[0], died)
    TriggerAddCondition(g, c)
    a = TriggerAddAction(g, Act)
    GroupAddUnit(u, who[0])
    GroupAddUnit(u, w)
    ForGroup(u, Count)
    SaveInteger(data, k, 1, ticks)
    SaveGroupHandle(data, k, 2, u)
    RegionAddRect(e, r)
    TriggerRegisterEnterRegion(g, e, nil)
    ForceAddPlayer(f, Player(1))
    DialogAddButton(d, "Yes", 0)
    TriggerEvaluate(g)
    TriggerExecute(g)
    total = total + LoadInteger(data, k, 1) + R2I(GetLocationX(l)) - ticks
    SetTextTagText(x, "a", 0.02)
    SetTextTagPermanent(x, false)
    SetTextTagLifespan(x, 1.0)
    KillSoundWhenDone(n)
    if Mod(ticks, 20) == 0 then
        m = CreateMultiboard()
        MultiboardSetRowCount(m, 2)
        MultiboardSetColumnCount(m, 2)
        DestroyMultiboard(m)
        b = CreateLeaderboard()
        DestroyLeaderboard(b)
    end
    Report()
    GroupRemoveUnit(u, w)
    FlushChildHashtable(data, k)
    TriggerRemoveAction(g, a)
    DestroyTrigger(g)
    DestroyBoolExpr(c)
    DestroyGroup(u)
    RemoveLocation(l)
    RemoveRegion(e)
    RemoveRect(r)
    DestroyForce(f)
    DialogDestroy(d)
    RemoveItem(i)
    RemoveUnit(w)
    DestroyEffect(s)
    DestroyImage(p)
    DestroyLightning(h)
    DestroyTimer(t)
end
function main()
    local i = 0
    while true do
        if i == 120 then break end
        who[i] = Mage(Mod(i, 2), i)
        i = i + 1
    end
    data = InitHashtable()
    died = ConvertUnitEvent(53)
    TimerStart(CreateTimer(), 0.03, true, Tick)
end
main()
