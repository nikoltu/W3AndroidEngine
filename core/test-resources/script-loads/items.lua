who, thing, everywhere, part, ticks, total = {}, {}, Rect(0.0, 0.0, 4000.0, 4000.0), Rect(1500.0, 1500.0, 2500.0, 2500.0), 0, 0
function Report()
  ticks = ticks + 1
  total = total % 1000000
  Tell(total)
end
function Worth()
  return GetItemUserData(GetFilterItem()) % 3 ~= 0
end
function Look()
  total = total + GetItemUserData(GetEnumItem())
end
function Tick()
  local c = ticks % 30
  EnumItemsInRect(part, Condition(Worth), Look)
  for i = 0, 19 do
    local n = (ticks * 20 + i) % 5000
    RemoveItem(thing[n])
    thing[n] = CreateItem(FourCC("xi02"), 100.0 + (n * 37) % 3800, 100.0 + (n * 91) % 3800)
    SetItemUserData(thing[n], n)
    n = (n + 2500) % 5000
    SetItemPosition(thing[n], 100.0 + (n * 53 + ticks) % 3800, 100.0 + (n * 17) % 3800)
  end
  if c == 0 then
    EnumItemsInRect(everywhere, nil, Look)
  end
  Report()
end
for i = 0, 119 do
  who[i] = Mage(i % 2, i)
end
for i = 0, 4999 do
  thing[i] = CreateItem(FourCC("xi02"), 100.0 + (i * 37) % 3800, 100.0 + (i * 91) % 3800)
  SetItemUserData(thing[i], i)
end
TimerStart(CreateTimer(), 0.03, true, Tick)
