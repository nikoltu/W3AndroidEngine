who, data, everywhere, ticks, total, count, angle = {}, InitHashtable(), Rect(0.0, 0.0, 4000.0, 4000.0), 0, 0, {}, {}
function Report()
  ticks = ticks + 1
  total = total % 1000000
  Tell(total)
end
local function bar(n)
  local s = ''
  for i = 0, 19 do
    if i < n then s = s .. '|cff00ff00I|r' else s = s .. '|cff808080I|r' end
  end
  return s
end
function Tick()
  local s
  for i = 0, 9 do
    s = bar((ticks + i) % 21) .. ' ' .. I2S(ticks * 10 + i) .. '/' .. R2SW(ticks * 0.5, 1, 1)
    local k = StringLength(s) - 1
    while SubString(s, k, k + 1) ~= ' ' do k = k - 1 end
    total = total + k + S2I(SubString(s, k + 1, k + 3))
  end
  total = total + StringHash(s) % 1000
  Report()
end
for i = 0, 119 do
  who[i] = Mage(i % 2, i)
  SetUnitUserData(who[i], i)
end
TimerStart(CreateTimer(), 0.03, true, Tick)
