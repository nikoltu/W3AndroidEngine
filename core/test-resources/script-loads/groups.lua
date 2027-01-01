who, data, everywhere, ticks, total, count, angle = {}, InitHashtable(), Rect(0.0, 0.0, 4000.0, 4000.0), 0, 0, {}, {}
function Report()
  ticks = ticks + 1
  total = total % 1000000
  Tell(total)
end
found, near = CreateGroup(), CreateGroup()
lives = Filter(function()
  return GetUnitState(GetFilterUnit(), ConvertUnitState(0)) > 0.405 and IsUnitEnemy(GetFilterUnit(), Player(0))
end)
function Each() total = total + GetUnitUserData(GetEnumUnit()) end
function Tick()
  GroupEnumUnitsInRect(found, everywhere, lives)
  ForGroup(found, Each)
  while true do
    local u = FirstOfGroup(found)
    if u == nil then break end
    GroupRemoveUnit(found, u)
    if GetUnitX(u) > 1000.0 then GroupAddUnit(near, u) end
  end
  GroupClear(near)
  GroupEnumUnitsInRange(found, 2000.0, 1000.0, 5000.0, nil)
  ForGroup(found, Each)
  Report()
end
for i = 0, 499 do
  who[i] = Mage(i % 2, i)
  SetUnitUserData(who[i], i)
end
TimerStart(CreateTimer(), 0.10, true, Tick)
