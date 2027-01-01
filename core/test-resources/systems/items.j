// Items in stacks and recipes, heroes that fill and empty their hands, camps that come back and pay for each death.
globals
hashtable table = null
unit array heroes
integer array paid
integer array given
integer spent = 0
integer stacks = 0
integer fullStacks = 0
integer recipes = 0
integer picked = 0
integer droppedItems = 0
integer deaths = 0
integer bounties = 0
integer returned = 0
integer camps = 0
integer making = 0
integer tags = 0
group near = null
item found = null
endglobals
function Gold takes player p returns integer
return GetPlayerState(p, ConvertPlayerState(1))
endfunction
function FreeSlots takes unit u returns integer
local integer i = 0
local integer n = 0
loop
exitwhen i == 6
if UnitItemInSlot(u, i) == null then
set n = n + 1
endif
set i = i + 1
endloop
return n
endfunction
function SlotOf takes unit u, integer id, item but returns integer
local integer i = 0
loop
exitwhen i == 6
if UnitItemInSlot(u, i) != but and GetItemTypeId(UnitItemInSlot(u, i)) == id then
return i
endif
set i = i + 1
endloop
return -1
endfunction
function Stack takes unit u, item i returns boolean
local integer slot = SlotOf(u, GetItemTypeId(i), i)
local item have = null
local integer both = 0
if slot < 0 or GetItemCharges(i) == 0 then
return false
endif
set have = UnitItemInSlot(u, slot)
set both = GetItemCharges(have) + GetItemCharges(i)
call SetItemCharges(have, both)
call RemoveItem(i)
if GetItemCharges(have) != both then
call Say("WRONG charges of a stack")
endif
set stacks = stacks + 1
set have = null
return true
endfunction
function Combine takes unit u returns nothing
local integer one = SlotOf(u, 'xi02', null)
local integer two = SlotOf(u, 'xi03', null)
local integer free = FreeSlots(u)
local item made = null
if one < 0 or two < 0 then
return
endif
call RemoveItem(UnitItemInSlot(u, one))
if UnitItemInSlot(u, one) != null then
call Say("WRONG a removed item stays in its slot")
endif
call RemoveItem(UnitItemInSlot(u, two))
if FreeSlots(u) != free + 2 then
call Say("WRONG free slots")
endif
set making = making + 1
set made = UnitAddItemById(u, 'xi04')
set making = making - 1
if GetItemTypeId(made) != 'xi04' or SlotOf(u, 'xi04', null) < 0 then
call Say("WRONG recipe without its item")
endif
set recipes = recipes + 1
set made = null
endfunction
function Picks takes nothing returns nothing
local unit u = GetTriggerUnit()
local item i = GetManipulatedItem()
set picked = picked + 1
if GetItemTypeId(i) == 'xi04' then
if making == 0 and GetItemUserData(i) == 0 then
call Say("WRONG who made this")
endif
call SetItemUserData(i, 1)
elseif not Stack(u, i) then
call Combine(u)
endif
set i = null
set u = null
endfunction
function Drops takes nothing returns nothing
set droppedItems = droppedItems + 1
endfunction
function Ordered takes nothing returns nothing
local item i = GetOrderTargetItem()
local unit u = GetTriggerUnit()
if i != null and FreeSlots(u) == 0 and GetItemCharges(i) > 0 then
if Stack(u, i) then
set fullStacks = fullStacks + 1
call IssueImmediateOrder(u, "stop")
endif
endif
set i = null
set u = null
endfunction
function Near takes nothing returns nothing
set found = GetEnumItem()
endfunction
function Collect takes integer p returns nothing
local unit u = heroes[p]
local rect r = Rect(GetUnitX(u) - 600.0, GetUnitY(u) - 600.0, GetUnitX(u) + 600.0, GetUnitY(u) + 600.0)
local integer slot = GetRandomInt(0, 5)
set found = null
call EnumItemsInRect(r, null, function Near)
if found != null then
call IssueTargetOrder(u, "smart", found)
else
call IssuePointOrder(u, "attack", GetRandomReal(500.0, 3500.0), GetRandomReal(500.0, 3500.0))
endif
if FreeSlots(u) == 0 then
call UnitRemoveItemFromSlot(u, slot)
if UnitItemInSlot(u, slot) != null then
call Say("WRONG the slot is not empty")
endif
endif
if GetItemCharges(UnitItemInSlot(u, slot)) > 20 then
call SetItemCharges(UnitItemInSlot(u, slot), 1)
set spent = spent + 1
endif
call SetWidgetLife(u, GetWidgetLife(u) + 200.0)
call RemoveRect(r)
set r = null
set u = null
endfunction
function CollectBoth takes nothing returns nothing
call Collect(0)
call Collect(1)
endfunction
function Creep takes integer camp, real x, real y returns nothing
local unit u = CreateUnit(Player(12), 'x0r1', x, y, 270.0)
call SaveInteger(table, GetHandleId(u), 0, camp)
call SaveReal(table, GetHandleId(u), 1, x)
call SaveReal(table, GetHandleId(u), 2, y)
set u = null
endfunction
function Again takes nothing returns nothing
local timer t = GetExpiredTimer()
local integer id = GetHandleId(t)
if not HaveSavedInteger(table, id, 0) then
call Say("WRONG a camp without its number")
endif
call Creep(LoadInteger(table, id, 0), LoadReal(table, id, 1), LoadReal(table, id, 2))
call FlushChildHashtable(table, id)
call DestroyTimer(t)
set returned = returned + 1
set t = null
endfunction
function Tag takes unit u, integer gold returns nothing
local texttag t = CreateTextTag()
call SetTextTagText(t, "+" + I2S(gold), 0.024)
call SetTextTagPosUnit(t, u, 0.0)
call SetTextTagColor(t, 255, 220, 0, 255)
call SetTextTagVelocity(t, 0.0, 0.03)
call SetTextTagPermanent(t, false)
call SetTextTagLifespan(t, 2.0)
call SetTextTagVisibility(t, GetLocalPlayer() == GetOwningPlayer(GetKillingUnit()))
set tags = tags + 1
set t = null
endfunction
function Dies takes nothing returns nothing
local unit u = GetTriggerUnit()
local integer id = GetHandleId(u)
local integer p = GetPlayerId(GetOwningPlayer(GetKillingUnit()))
local integer what = GetRandomInt(1, 5)
local timer t = null
if GetUnitTypeId(u) == 'x0r1' then
set deaths = deaths + 1
if HaveSavedInteger(table, id, 0) then
set t = CreateTimer()
call SaveInteger(table, GetHandleId(t), 0, LoadInteger(table, id, 0))
call SaveReal(table, GetHandleId(t), 1, LoadReal(table, id, 1))
call SaveReal(table, GetHandleId(t), 2, LoadReal(table, id, 2))
call TimerStart(t, 12.0, false, function Again)
call FlushChildHashtable(table, id)
else
call Say("WRONG a creep without its camp")
endif
if GetKillingUnit() != null and p < 2 then
set bounties = bounties + 1
set paid[p] = paid[p] + 7
call SetPlayerState(Player(p), ConvertPlayerState(1), Gold(Player(p)) + 7)
call Tag(u, 7)
endif
if what == 1 then
call CreateItem('xi02', GetUnitX(u), GetUnitY(u))
elseif what == 2 then
call CreateItem('xi03', GetUnitX(u), GetUnitY(u))
elseif what < 5 then
call SetItemCharges(CreateItem('xi05', GetUnitX(u), GetUnitY(u)), what)
endif
endif
set t = null
set u = null
endfunction
function Back takes nothing returns nothing
local integer p = 0
loop
exitwhen p == 2
if GetWidgetLife(heroes[p]) < 0.405 then
call ReviveHero(heroes[p], 2000.0, 2000.0, false)
endif
if Gold(Player(p)) != given[p] + paid[p] then
call Say("WRONG gold " + I2S(Gold(Player(p))) + " for " + I2S(paid[p]))
endif
set p = p + 1
endloop
endfunction
function Clear takes nothing returns nothing
if GetEnumItem() != found then
call RemoveItem(GetEnumItem())
endif
endfunction
function Tidy takes nothing returns nothing
local rect r = Rect(0.0, 0.0, 4096.0, 4096.0)
call EnumItemsInRect(r, null, function Clear)
call RemoveRect(r)
set r = null
endfunction
function Report takes nothing returns nothing
call Say("deaths " + I2S(deaths) + " bounties " + I2S(bounties) + " returned " + I2S(returned) + " tags " + I2S(tags))
call Say("picked " + I2S(picked) + " dropped " + I2S(droppedItems) + " stacks " + I2S(stacks) + " full " + I2S(fullStacks) + " recipes " + I2S(recipes) + " spent " + I2S(spent))
endfunction
function OnEvent takes integer p, integer number, code c returns nothing
local trigger t = CreateTrigger()
call TriggerRegisterPlayerUnitEvent(t, Player(p), ConvertPlayerUnitEvent(number), null)
call TriggerAddAction(t, c)
set t = null
endfunction
function main takes nothing returns nothing
local integer i = 0
set table = InitHashtable()
set near = CreateGroup()
call OnEvent(0, 49, function Picks)
call OnEvent(1, 49, function Picks)
call OnEvent(0, 48, function Drops)
call OnEvent(1, 48, function Drops)
call OnEvent(0, 40, function Ordered)
call OnEvent(1, 40, function Ordered)
call OnEvent(12, 20, function Dies)
loop
exitwhen i == 2
set given[i] = Gold(Player(i))
set heroes[i] = CreateUnit(Player(i), 'Xh02', 1900.0 + 200.0 * i, 2000.0, 0.0)
call SetPlayerAlliance(Player(i), Player(1 - i), ConvertAllianceType(0), true)
set i = i + 1
endloop
set i = 0
loop
exitwhen i == 16
call Creep(i, 700.0 + 180.0 * i, 900.0)
call Creep(i, 700.0 + 180.0 * i, 3100.0)
set i = i + 1
endloop
call TimerStart(CreateTimer(), 1.0, true, function CollectBoth)
call TimerStart(CreateTimer(), 5.0, true, function Back)
call TimerStart(CreateTimer(), 60.0, true, function Tidy)
call TimerStart(CreateTimer(), 10.0, true, function Report)
endfunction
