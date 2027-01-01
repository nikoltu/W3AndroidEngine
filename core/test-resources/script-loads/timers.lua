who, data, everywhere, ticks, total, count, angle = {}, InitHashtable(), Rect(0.0, 0.0, 4000.0, 4000.0), 0, 0, {}, {}
function Report()
  ticks = ticks + 1
  total = total % 1000000
  Tell(total)
end
Tick = Report
for i = 0, 119 do
  who[i] = Mage(i % 2, i)
  SetUnitUserData(who[i], i)
end
for i = 0, 499 do
  local t = CreateTimer()
  SaveInteger(data, GetHandleId(t), 0, i)
  count[i] = 0
  TimerStart(t, 0.03, true, function()
    local id = LoadInteger(data, GetHandleId(GetExpiredTimer()), 0)
    count[id] = count[id] + 1
    if count[id] >= 33 then
      count[id] = 0
      total = total + id
    end
  end)
end
TimerStart(CreateTimer(), 0.03, true, Tick)
