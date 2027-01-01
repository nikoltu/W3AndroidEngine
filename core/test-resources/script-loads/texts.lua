who, data, everywhere, ticks, total, count, angle = {}, InitHashtable(), Rect(0.0, 0.0, 4000.0, 4000.0), 0, 0, {}, {}
function Report()
  ticks = ticks + 1
  total = total % 1000000
  Tell(total)
end
local tag = {}
function Tick()
  for i = 0, 299 do
    if (ticks + i) % 40 == 0 then
      DestroyTextTag(tag[i])
      tag[i] = CreateTextTag()
      SetTextTagText(tag[i], '|cffffcc00' .. (ticks * 31 + i) % 300 .. '|r', 0.023)
      SetTextTagPermanent(tag[i], true)
      SetTextTagVisibility(tag[i], true)
    end
    SetTextTagPos(tag[i], GetUnitX(who[i % 120]), GetUnitY(who[i % 120]) + ticks, 30.0)
    SetTextTagColor(tag[i], 255, 200, 0, 255 - (ticks + i) % 40 * 6)
  end
  Report()
end
for i = 0, 119 do
  who[i] = Mage(i % 2, i)
  SetUnitUserData(who[i], i)
end
for i = 0, 299 do tag[i] = CreateTextTag() end
TimerStart(CreateTimer(), 0.03, true, Tick)
