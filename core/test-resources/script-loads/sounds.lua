who, tag, ticks, total = {}, {}, 0, 0
function Report()
  ticks = ticks + 1
  total = total % 1000000
  Tell(total)
end
function Tick()
  for i = 0, 19 do
    local s = CreateSound("Sound\\Hit" .. I2S(i % 5) .. ".wav", false, true, true, 10, 10, "")
    SetSoundVolume(s, 100)
    SetSoundPosition(s, i * 100.0, 500.0, 0.0)
    StartSound(s)
    KillSoundWhenDone(s)
  end
  for i = 0, 49 do
    DestroyTextTag(tag[i])
    local t = CreateTextTag()
    SetTextTagText(t, "+" .. I2S((ticks + i) % 50), 0.023)
    SetTextTagPos(t, i * 50.0, 500.0, 0.0)
    SetTextTagVelocity(t, 0.0, 0.03)
    SetTextTagPermanent(t, false)
    SetTextTagLifespan(t, 1.0)
    tag[i] = t
  end
  total = total + 50
  Report()
end
for i = 0, 119 do
  who[i] = Mage(i % 2, i)
end
TimerStart(CreateTimer(), 0.03, true, Tick)
