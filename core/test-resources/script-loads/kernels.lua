who, data, ticks, total, kind = {}, InitHashtable(), 0, 0, 0
list, cost, queue, parent, wall, angle, shield, armor, immune = {}, {}, {}, {}, {}, {}, {}, {}, {}
found, asked, amount, damageType = CreateGroup(), CreateTrigger(), 0.0, 0
function Div(a, b)
  if a < 0 then return -(-a // b) end
  return a // b
end
function Mod(a, b) return a - Div(a, b) * b end
function Numbers()
  local sum, x, y = ticks, 1.0, 0.5
  for i = 0, 999 do
    sum = sum + i * 3 - Div(sum, 7)
    if sum > 100000 then sum = sum - 100000 end
    x = x * 0.5 + y * 0.25
    y = y + 0.125
    if y > 64.0 then y = y - 64.0 end
  end
  return sum + R2I(x + y)
end
function Arrays()
  local sum = 0
  for i = 0, 999 do
    list[i] = list[i] + i + ticks
    if list[i] > 5000 then list[i] = list[i] - 5000 end
    angle[i] = angle[i] + 0.5
    sum = sum + list[i]
  end
  return sum
end
function Texts()
  local sum = 0
  for i = 0, 99 do
    local s = "|cffffcc00Level " .. I2S(ticks + i) .. "|r damage " .. I2S(i * 25) .. "/" .. I2S(i)
    sum = sum + StringLength(s)
    if SubString(s, 0, 2) == "|c" then sum = sum + 1 end
  end
  return sum
end
function Third(a, b) return a * 2 + b end
function Second(a, b)
  local c = Third(a, b)
  return c + 1
end
function First(a) return Second(a, 5) + Third(a, 1) end
function Calls()
  local sum = 0
  for i = 0, 499 do sum = sum + First(i) end
  return sum
end
function Tables()
  local sum = 0
  for i = 0, 299 do
    local id = GetHandleId(who[i % 120])
    sum = sum + LoadInteger(data, id, 1)
    if HaveSavedInteger(data, id, 2) then sum = sum + LoadInteger(data, id, 2) end
    SaveInteger(data, id, 1, i)
  end
  return sum
end
function Lives()
  return GetUnitState(GetFilterUnit(), ConvertUnitState(0)) > 0.405 and GetUnitUserData(GetFilterUnit()) > 9
end
function Units()
  local sum = 0
  GroupEnumUnitsInRange(found, 2000.0, 1000.0, 5000.0, Filter(Lives))
  while true do
    local u = FirstOfGroup(found)
    if u == nil then break end
    GroupRemoveUnit(found, u)
    if GetUnitX(u) > 1000.0 and u ~= target then sum = sum + GetUnitUserData(u) end
  end
  return sum
end
function Is0() return damageType ~= 20 end
function Is1() return GetUnitUserData(target) == 1 and damageType ~= 3 end
function Is2()
  if source == target then return false end
  return amount >= 0.0
end
function Conditions()
  local sum = 0
  for i = 0, 19 do
    damageType = i
    if TriggerEvaluate(asked) then sum = sum + 1 end
  end
  return sum
end
function Path()
  local head, tail, goal = 0, 1, 399
  for i = 0, 399 do cost[i] = -1 end
  queue[0], cost[0] = 0, 0
  while head ~= tail do
    local at = queue[head]
    head = head + 1
    if at == goal then break end
    for side = 0, 3 do
      local next = -1
      if side == 0 and at % 20 < 19 then
        next = at + 1
      elseif side == 1 and at % 20 > 0 then
        next = at - 1
      elseif side == 2 and at < 380 then
        next = at + 20
      elseif side == 3 and at > 19 then
        next = at - 20
      end
      if next >= 0 and cost[next] < 0 and wall[next] == 0 then
        cost[next] = cost[at] + 1
        parent[next] = at
        queue[tail] = next
        tail = tail + 1
      end
    end
  end
  return cost[goal] + tail
end
function Sort()
  local value = ticks
  for i = 0, 99 do
    value = Mod(value * 75 + 74, 65537)
    if value < 0 then value = value + 65537 end
    queue[i] = value
  end
  for i = 1, 99 do
    value = queue[i]
    local k = i - 1
    while k >= 0 and queue[k] > value do
      queue[k + 1] = queue[k]
      k = k - 1
    end
    queue[k + 1] = value
  end
  return queue[0] + queue[50] + queue[99]
end
function Critical(id)
  if (ticks + id) % 5 == 0 then amount = amount * 2.0 end
end
function Armor(id)
  local a = armor[id]
  if damageType == 1 and a > 0.0 then amount = amount * (1.0 - (a * 0.0625) / (1.0 + a * 0.0625)) + 0.01 end
end
function Shield(id)
  local left = shield[id]
  if left > 0 then
    if left >= R2I(amount) then
      shield[id] = left - R2I(amount)
      amount = 0.0
    else
      amount = amount - left
      shield[id] = 0
    end
  end
end
function Hit(from, to, damage, damageKind)
  local oldSource, oldTarget, id = source, target, GetUnitUserData(to)
  source, target, amount, damageType = from, to, damage, damageKind
  if not immune[id] then
    Critical(id)
    Armor(id)
    Shield(id)
  else
    amount = 0.0
  end
  source, target = oldSource, oldTarget
  return R2I(amount)
end
function Damage()
  local sum = 0
  for i = 0, 99 do
    sum = sum + Hit(who[i], who[119 - i], 25.25 + i, i % 2)
    shield[119 - i] = 40
  end
  return sum
end
local kernels = {Numbers, Arrays, Texts, Calls, Tables, Units, Conditions, Path, Sort, Damage}
function Tick()
  local kernel = kernels[kind]
  if kernel then total = total + kernel() end
  ticks = ticks + 1
  total = Mod(total, 1000000)
  Tell(total)
end
for i = 0, 119 do
  who[i] = Mage(i % 2, i)
  SetUnitUserData(who[i], i)
  SaveInteger(data, GetHandleId(who[i]), 2, i)
  armor[i], immune[i], shield[i] = (i % 7) * 1.0, i % 11 == 0, 0
end
source, target = who[0], who[1]
for i = 0, 999 do list[i], angle[i] = 0, 0.0 end
for i = 0, 399 do wall[i] = i % 3 == 1 and i % 7 < 4 and 1 or 0 end
for i = 0, 4 do
  TriggerAddCondition(asked, Condition(Is0))
  TriggerAddCondition(asked, Condition(Is1))
  TriggerAddCondition(asked, Condition(Is2))
end
TimerStart(CreateTimer(), 0.01, true, Tick)
