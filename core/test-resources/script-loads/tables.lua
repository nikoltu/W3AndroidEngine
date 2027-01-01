who, data, everywhere, ticks, total, count, angle = {}, InitHashtable(), Rect(0.0, 0.0, 4000.0, 4000.0), 0, 0, {}, {}
function Report()
  ticks = ticks + 1
  total = total % 1000000
  Tell(total)
end
function Tick()
  if ticks < 100 then
    for i = 0, 999 do
      local key = ticks * 1000 + i
      SaveInteger(data, key // 100 + 5000000, key % 100, key)
    end
  else
    for i = 0, 199 do
      local key = (ticks * 331 + i * 7919) % 100000
      total = total + LoadInteger(data, key // 100 + 5000000, key % 100)
      SaveInteger(data, key // 100 + 5000000, key % 100, key + ticks)
      SaveReal(data, GetHandleId(who[i % 120]), 1, i * 0.5)
      SaveUnitHandle(data, GetHandleId(who[i % 120]), 2, who[i // 2])
      if LoadUnitHandle(data, GetHandleId(who[i % 120]), 2) ~= nil and HaveSavedInteger(data, i, 7) then
        total = total + 1
      end
      total = total + R2I(LoadReal(data, GetHandleId(who[i % 120]), 1))
    end
    FlushChildHashtable(data, GetHandleId(who[ticks % 120]))
  end
  Report()
end
for i = 0, 119 do
  who[i] = Mage(i % 2, i)
  SetUnitUserData(who[i], i)
end
TimerStart(CreateTimer(), 0.03, true, Tick)
