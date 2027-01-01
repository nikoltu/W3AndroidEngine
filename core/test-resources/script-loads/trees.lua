who, everywhere, ticks, total = {}, Rect(0.0, 0.0, 4000.0, 4000.0), 0, 0
function Report()
  ticks = ticks + 1
  total = total % 1000000
  Tell(total)
end
function Stands()
  return GetDestructableLife(GetFilterDestructable()) > 0.4
end
function Look()
  if GetDestructableX(GetEnumDestructable()) > 2000.0 then
    total = total + 1
  end
end
function Tick()
  EnumDestructablesInRect(everywhere, Condition(Stands), Look)
  Report()
end
for i = 0, 119 do
  who[i] = Mage(i % 2, i)
end
for i = 0, 2999 do
  Tree(100.0 + (i * 37) % 3800, 100.0 + (i * 91) % 3800)
end
TimerStart(CreateTimer(), 0.03, true, Tick)
