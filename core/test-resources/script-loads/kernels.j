globals
    unit array who
    hashtable data = null
    integer ticks = 0
    integer total = 0
    integer kind = 0
    integer array list
    integer array cost
    integer array queue
    integer array parent
    integer array wall
    real array angle
    group found = null
    trigger asked = null
    unit source = null
    unit target = null
    real amount = 0.0
    integer damageType = 0
    integer array shield
    real array armor
    boolean array immune
endglobals
function Mod takes integer a, integer b returns integer
    return a - (a / b) * b
endfunction
function Numbers takes nothing returns integer
    local integer i = 0
    local integer sum = ticks
    local real x = 1.0
    local real y = 0.5
    loop
        exitwhen i >= 1000
        set sum = sum + i * 3 - sum / 7
        if sum > 100000 then
            set sum = sum - 100000
        endif
        set x = x * 0.5 + y * 0.25
        set y = y + 0.125
        if y > 64.0 then
            set y = y - 64.0
        endif
        set i = i + 1
    endloop
    return sum + R2I(x + y)
endfunction
function Arrays takes nothing returns integer
    local integer i = 0
    local integer sum = 0
    loop
        exitwhen i == 1000
        set list[i] = list[i] + i + ticks
        if list[i] > 5000 then
            set list[i] = list[i] - 5000
        endif
        set angle[i] = angle[i] + 0.5
        set sum = sum + list[i]
        set i = i + 1
    endloop
    return sum
endfunction
function Texts takes nothing returns integer
    local integer i = 0
    local integer sum = 0
    local string s
    loop
        exitwhen i == 100
        set s = "|cffffcc00Level " + I2S(ticks + i) + "|r damage " + I2S(i * 25) + "/" + I2S(i)
        set sum = sum + StringLength(s)
        if SubString(s, 0, 2) == "|c" then
            set sum = sum + 1
        endif
        set i = i + 1
    endloop
    return sum
endfunction
function Third takes integer a, integer b returns integer
    return a * 2 + b
endfunction
function Second takes integer a, integer b returns integer
    local integer c = Third(a, b)
    return c + 1
endfunction
function First takes integer a returns integer
    return Second(a, 5) + Third(a, 1)
endfunction
function Calls takes nothing returns integer
    local integer i = 0
    local integer sum = 0
    loop
        exitwhen i == 500
        set sum = sum + First(i)
        set i = i + 1
    endloop
    return sum
endfunction
function Tables takes nothing returns integer
    local integer i = 0
    local integer sum = 0
    local integer id
    loop
        exitwhen i == 300
        set id = GetHandleId(who[Mod(i, 120)])
        set sum = sum + LoadInteger(data, id, 1)
        if HaveSavedInteger(data, id, 2) then
            set sum = sum + LoadInteger(data, id, 2)
        endif
        call SaveInteger(data, id, 1, i)
        set i = i + 1
    endloop
    return sum
endfunction
function Lives takes nothing returns boolean
    return GetUnitState(GetFilterUnit(), ConvertUnitState(0)) > 0.405 and GetUnitUserData(GetFilterUnit()) > 9
endfunction
function Units takes nothing returns integer
    local integer sum = 0
    local unit u
    call GroupEnumUnitsInRange(found, 2000.0, 1000.0, 5000.0, Filter(function Lives))
    loop
        set u = FirstOfGroup(found)
        exitwhen u == null
        call GroupRemoveUnit(found, u)
        if GetUnitX(u) > 1000.0 and u != target then
            set sum = sum + GetUnitUserData(u)
        endif
    endloop
    set u = null
    return sum
endfunction
function Is0 takes nothing returns boolean
    return damageType != 20
endfunction
function Is1 takes nothing returns boolean
    return GetUnitUserData(target) == 1 and damageType != 3
endfunction
function Is2 takes nothing returns boolean
    if source == target then
        return false
    endif
    return amount >= 0.0
endfunction
function Conditions takes nothing returns integer
    local integer i = 0
    local integer sum = 0
    loop
        exitwhen i == 20
        set damageType = i
        if TriggerEvaluate(asked) then
            set sum = sum + 1
        endif
        set i = i + 1
    endloop
    return sum
endfunction
function Path takes nothing returns integer
    local integer head = 0
    local integer tail = 1
    local integer at
    local integer next
    local integer side
    local integer goal = 399
    local integer i = 0
    loop
        exitwhen i == 400
        set cost[i] = -1
        set i = i + 1
    endloop
    set queue[0] = 0
    set cost[0] = 0
    loop
        exitwhen head == tail
        set at = queue[head]
        set head = head + 1
        exitwhen at == goal
        set side = 0
        loop
            exitwhen side == 4
            set next = -1
            if side == 0 and Mod(at, 20) < 19 then
                set next = at + 1
            elseif side == 1 and Mod(at, 20) > 0 then
                set next = at - 1
            elseif side == 2 and at < 380 then
                set next = at + 20
            elseif side == 3 and at > 19 then
                set next = at - 20
            endif
            if next >= 0 and cost[next] < 0 and wall[next] == 0 then
                set cost[next] = cost[at] + 1
                set parent[next] = at
                set queue[tail] = next
                set tail = tail + 1
            endif
            set side = side + 1
        endloop
    endloop
    return cost[goal] + tail
endfunction
function Sort takes nothing returns integer
    local integer i = 0
    local integer k
    local integer value = ticks
    loop
        exitwhen i == 100
        set value = Mod(value * 75 + 74, 65537)
        if value < 0 then
            set value = value + 65537
        endif
        set queue[i] = value
        set i = i + 1
    endloop
    set i = 1
    loop
        exitwhen i == 100
        set value = queue[i]
        set k = i - 1
        loop
            exitwhen k < 0 or queue[k] <= value
            set queue[k + 1] = queue[k]
            set k = k - 1
        endloop
        set queue[k + 1] = value
        set i = i + 1
    endloop
    return queue[0] + queue[50] + queue[99]
endfunction
function Critical takes integer id returns nothing
    if Mod(ticks + id, 5) == 0 then
        set amount = amount * 2.0
    endif
endfunction
function Armor takes integer id returns nothing
    local real a = armor[id]
    if damageType == 1 and a > 0.0 then
        set amount = amount * (1.0 - (a * 0.0625) / (1.0 + a * 0.0625)) + 0.01
    endif
endfunction
function Shield takes integer id returns nothing
    local integer left = shield[id]
    if left > 0 then
        if left >= R2I(amount) then
            set shield[id] = left - R2I(amount)
            set amount = 0.0
        else
            set amount = amount - left
            set shield[id] = 0
        endif
    endif
endfunction
function Hit takes unit from, unit to, real damage, integer damageKind returns integer
    local unit oldSource = source
    local unit oldTarget = target
    local integer id = GetUnitUserData(to)
    set source = from
    set target = to
    set amount = damage
    set damageType = damageKind
    if not immune[id] then
        call Critical(id)
        call Armor(id)
        call Shield(id)
    else
        set amount = 0.0
    endif
    set source = oldSource
    set target = oldTarget
    set oldSource = null
    set oldTarget = null
    return R2I(amount)
endfunction
function Damage takes nothing returns integer
    local integer i = 0
    local integer sum = 0
    loop
        exitwhen i == 100
        set sum = sum + Hit(who[i], who[119 - i], 25.25 + i, Mod(i, 2))
        set shield[119 - i] = 40
        set i = i + 1
    endloop
    return sum
endfunction
function Tick takes nothing returns nothing
    if kind == 1 then
        set total = total + Numbers()
    elseif kind == 2 then
        set total = total + Arrays()
    elseif kind == 3 then
        set total = total + Texts()
    elseif kind == 4 then
        set total = total + Calls()
    elseif kind == 5 then
        set total = total + Tables()
    elseif kind == 6 then
        set total = total + Units()
    elseif kind == 7 then
        set total = total + Conditions()
    elseif kind == 8 then
        set total = total + Path()
    elseif kind == 9 then
        set total = total + Sort()
    elseif kind == 10 then
        set total = total + Damage()
    endif
    set ticks = ticks + 1
    set total = Mod(total, 1000000)
    call Tell(total)
endfunction
function main takes nothing returns nothing
    local integer i = 0
    set data = InitHashtable()
    set found = CreateGroup()
    loop
        exitwhen i == 120
        set who[i] = Mage(Mod(i, 2), i)
        call SetUnitUserData(who[i], i)
        call SaveInteger(data, GetHandleId(who[i]), 2, i)
        set armor[i] = Mod(i, 7) * 1.0
        set immune[i] = Mod(i, 11) == 0
        set i = i + 1
    endloop
    set source = who[0]
    set target = who[1]
    set i = 0
    loop
        exitwhen i == 400
        if Mod(i, 3) == 1 and Mod(i, 7) < 4 then
            set wall[i] = 1
        endif
        set i = i + 1
    endloop
    set asked = CreateTrigger()
    set i = 0
    loop
        exitwhen i == 5
        call TriggerAddCondition(asked, Condition(function Is0))
        call TriggerAddCondition(asked, Condition(function Is1))
        call TriggerAddCondition(asked, Condition(function Is2))
        set i = i + 1
    endloop
    call TimerStart(CreateTimer(), 0.01, true, function Tick)
endfunction
