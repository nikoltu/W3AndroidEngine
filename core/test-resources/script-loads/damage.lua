who, data, everywhere, ticks, total, count, angle = {}, InitHashtable(), Rect(0.0, 0.0, 4000.0, 4000.0), 0, 0, {}, {}
function Report()
  ticks = ticks + 1
  total = total % 1000000
  Tell(total)
end
local H = {}
for k = 0, 29 do H[k] = FourCC(string.format('h%03d', k)) end
function OnHit()
  local source, id = GetEventDamageSource(), GetUnitUserData(GetTriggerUnit())
  if GetUnitTypeId(GetEventDamageSource()) == H[0] then total = total + 0
  elseif GetUnitTypeId(GetEventDamageSource()) == H[1] then total = total + 1
  elseif GetUnitTypeId(GetEventDamageSource()) == H[2] then total = total + 2
  elseif GetUnitTypeId(GetEventDamageSource()) == H[3] then total = total + 3
  elseif GetUnitTypeId(GetEventDamageSource()) == H[4] then total = total + 4
  elseif GetUnitTypeId(GetEventDamageSource()) == H[5] then total = total + 5
  elseif GetUnitTypeId(GetEventDamageSource()) == H[6] then total = total + 6
  elseif GetUnitTypeId(GetEventDamageSource()) == H[7] then total = total + 7
  elseif GetUnitTypeId(GetEventDamageSource()) == H[8] then total = total + 8
  elseif GetUnitTypeId(GetEventDamageSource()) == H[9] then total = total + 9
  elseif GetUnitTypeId(GetEventDamageSource()) == H[10] then total = total + 10
  elseif GetUnitTypeId(GetEventDamageSource()) == H[11] then total = total + 11
  elseif GetUnitTypeId(GetEventDamageSource()) == H[12] then total = total + 12
  elseif GetUnitTypeId(GetEventDamageSource()) == H[13] then total = total + 13
  elseif GetUnitTypeId(GetEventDamageSource()) == H[14] then total = total + 14
  elseif GetUnitTypeId(GetEventDamageSource()) == H[15] then total = total + 15
  elseif GetUnitTypeId(GetEventDamageSource()) == H[16] then total = total + 16
  elseif GetUnitTypeId(GetEventDamageSource()) == H[17] then total = total + 17
  elseif GetUnitTypeId(GetEventDamageSource()) == H[18] then total = total + 18
  elseif GetUnitTypeId(GetEventDamageSource()) == H[19] then total = total + 19
  elseif GetUnitTypeId(GetEventDamageSource()) == H[20] then total = total + 20
  elseif GetUnitTypeId(GetEventDamageSource()) == H[21] then total = total + 21
  elseif GetUnitTypeId(GetEventDamageSource()) == H[22] then total = total + 22
  elseif GetUnitTypeId(GetEventDamageSource()) == H[23] then total = total + 23
  elseif GetUnitTypeId(GetEventDamageSource()) == H[24] then total = total + 24
  elseif GetUnitTypeId(GetEventDamageSource()) == H[25] then total = total + 25
  elseif GetUnitTypeId(GetEventDamageSource()) == H[26] then total = total + 26
  elseif GetUnitTypeId(GetEventDamageSource()) == H[27] then total = total + 27
  elseif GetUnitTypeId(GetEventDamageSource()) == H[28] then total = total + 28
  elseif GetUnitTypeId(GetEventDamageSource()) == H[29] then total = total + 29
  else
    count[id] = (count[id] or 0) + R2I(GetEventDamage())
    total = total + GetUnitUserData(source)
  end
end
function Tick()
  for i = 0, 39 do
    UnitDamageTarget(who[i], who[i + 60], 5.0 + i, true, false, ConvertAttackType(0), ConvertDamageType(4), ConvertWeaponType(0))
    SetUnitState(who[i + 60], ConvertUnitState(0), 600.0)
  end
  Report()
end
function Listen(condition, action)
  local t = CreateTrigger()
  for i = 0, 119 do TriggerRegisterUnitEvent(t, who[i], ConvertUnitEvent(52)) end
  TriggerAddCondition(t, Condition(condition))
  TriggerAddAction(t, action)
end
for i = 0, 119 do
  who[i] = Mage(i % 2, i)
  SetUnitUserData(who[i], i)
end
Listen(function() return GetEventDamage() > 0.0 end, OnHit)
for k = 0, 19 do
  local kind = FourCC(string.format('n%03d', k))
  Listen(function() return GetUnitTypeId(GetTriggerUnit()) == kind end, function() total = total + 1 end)
end
TimerStart(CreateTimer(), 0.03, true, Tick)
