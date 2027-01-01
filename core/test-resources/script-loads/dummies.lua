who, data, everywhere, ticks, total, count, angle = {}, InitHashtable(), Rect(0.0, 0.0, 4000.0, 4000.0), 0, 0, {}, {}
function Report()
  ticks = ticks + 1
  total = total % 1000000
  Tell(total)
end
function Tick()
  local x, y
  for i = 0, 199 do
    local u, a = who[i], angle[i] or 0.0
    x = GetUnitX(u) + 8.0 * Cos(a)
    y = GetUnitY(u) + 8.0 * Sin(a)
    a = a + 0.1
    angle[i] = a
    SetUnitX(u, x)
    SetUnitY(u, y)
    SetUnitFacing(u, a * 57.29578)
  end
  total = total + R2I(x + y)
  Report()
end
for i = 0, 199 do
  who[i] = Mage(i % 2, i)
  SetUnitUserData(who[i], i)
end
TimerStart(CreateTimer(), 0.03, true, Tick)
