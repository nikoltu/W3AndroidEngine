who, place, ticks, total = {}, {}, 0, 0
function Report()
  ticks = ticks + 1
  total = total % 1000000
  Tell(total)
end
function Mine()
  return GetPlayerId(GetOwningPlayer(GetEnteringUnit())) == 0
end
function Enters()
  total = total + GetUnitUserData(GetEnteringUnit())
  if GetTriggeringRegion() == place[7] then
    total = total + 1000
  end
end
function Tick()
  for i = 0, 119 do
    SetUnitX(who[i], 200.0 + (i * 331 + ticks * 24) % 3600)
  end
  Report()
end
for i = 0, 199 do
  local x, y = 200.0 + (i % 20) * 180.0, 150.0 + (i // 20) * 60.0
  place[i] = CreateRegion()
  RegionAddRect(place[i], Rect(x, y, x + 128.0, y + 64.0))
  local t = CreateTrigger()
  TriggerRegisterEnterRegion(t, place[i], nil)
  TriggerAddCondition(t, Condition(Mine))
  TriggerAddAction(t, Enters)
end
for i = 0, 119 do
  who[i] = Mage(i % 2, i)
  SetUnitUserData(who[i], i)
end
-- JASS reads 0.03 as the float above the one that Lua takes, and SetUnitX depends on when in a step the timer expired
TimerStart(CreateTimer(), 0.030000001, true, Tick)
