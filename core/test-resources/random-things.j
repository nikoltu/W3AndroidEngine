type group extends agent
native SubString takes string s, integer a, integer b returns string
native StringHash takes string s returns integer
native R2I takes real r returns integer
type force extends agent
type rect extends agent
type region extends agent
type location extends agent
type destructable extends widget
type event extends agent
type triggercondition extends agent
type triggeraction extends handle
type conditionfunc extends boolexpr
type filterfunc extends boolexpr
type gamecache extends agent
native ExecuteFunc takes string f returns nothing
native TriggerSleepAction takes real r returns nothing
native Condition takes code c returns conditionfunc
native Filter takes code c returns filterfunc
native And takes boolexpr a, boolexpr b returns boolexpr
native Or takes boolexpr a, boolexpr b returns boolexpr
native Not takes boolexpr a returns boolexpr
native DestroyBoolExpr takes boolexpr e returns nothing
native DestroyTrigger takes trigger t returns nothing
native CreateTimer takes nothing returns timer
native TimerStart takes timer t, real r, boolean p, code c returns nothing
native CreateRegion takes nothing returns region
native RemoveRegion takes region r returns nothing
native RegionAddRect takes region r, rect x returns nothing
native RegionClearRect takes region r, rect x returns nothing
native RegionAddCell takes region r, real x, real y returns nothing
native RegionClearCell takes region r, real x, real y returns nothing
native IsUnitInRegion takes region r, unit u returns boolean
native IsPointInRegion takes region r, real x, real y returns boolean
native TriggerRegisterEnterRegion takes trigger t, region r, boolexpr f returns event
native TriggerRegisterLeaveRegion takes trigger t, region r, boolexpr f returns event
native GetTriggeringRegion takes nothing returns region
native GetEnteringUnit takes nothing returns unit
native GetLeavingUnit takes nothing returns unit
native Rect takes real a, real b, real c, real d returns rect
native RemoveRect takes rect r returns nothing
native SetRect takes rect r, real a, real b, real c, real d returns nothing
native MoveRectTo takes rect r, real x, real y returns nothing
native GetRectMinX takes rect r returns real
native GetRectMaxY takes rect r returns real
native Location takes real x, real y returns location
native MoveLocation takes location l, real x, real y returns nothing
native RemoveLocation takes location l returns nothing
native GetLocationX takes location l returns real
native GetLocationY takes location l returns real
native CreateGroup takes nothing returns group
native DestroyGroup takes group g returns nothing
native GroupAddUnit takes group g, unit u returns nothing
native GroupRemoveUnit takes group g, unit u returns nothing
native ForGroup takes group g, code c returns nothing
native GetEnumUnit takes nothing returns unit
native GetFilterUnit takes nothing returns unit
native GroupEnumUnitsInRect takes group g, rect r, boolexpr f returns nothing
native GroupEnumUnitsInRangeOfLoc takes group g, location l, real r, boolexpr f returns nothing
native GroupEnumUnitsInRangeCounted takes group g, real x, real y, real r, boolexpr f, integer n returns nothing
native CreateForce takes nothing returns force
native DestroyForce takes force f returns nothing
native ForceAddPlayer takes force f, player p returns nothing
native ForceRemovePlayer takes force f, player p returns nothing
native ForceClear takes force f returns nothing
native ForForce takes force f, code c returns nothing
native ForceEnumPlayers takes force f, boolexpr b returns nothing
native ForceEnumAllies takes force f, player p, boolexpr b returns nothing
native GetEnumPlayer takes nothing returns player
native GetFilterPlayer takes nothing returns player
native GetPlayerId takes player p returns integer
native CreateItem takes integer i, real x, real y returns item
native RemoveItem takes item i returns nothing
native SetItemPosition takes item i, real x, real y returns nothing
native SetItemUserData takes item i, integer v returns nothing
native GetItemUserData takes item i returns integer
native EnumItemsInRect takes rect r, boolexpr f, code c returns nothing
native GetEnumItem takes nothing returns item
native GetFilterItem takes nothing returns item
native CreateDestructable takes integer i, real x, real y, real f, real s, integer v returns destructable
native RemoveDestructable takes destructable d returns nothing
native KillDestructable takes destructable d returns nothing
native GetDestructableX takes destructable d returns real
native EnumDestructablesInRect takes rect r, boolexpr f, code c returns nothing
native GetEnumDestructable takes nothing returns destructable
native GetFilterDestructable takes nothing returns destructable
native CreateUnit takes player p, integer id, real x, real y, real f returns unit
native SetUnitPosition takes unit u, real x, real y returns nothing
native SetUnitUserData takes unit u, integer i returns nothing
native GetUnitUserData takes unit u returns integer
native KillUnit takes unit u returns nothing
native RemoveUnit takes unit u returns nothing
native ShowUnit takes unit u, boolean b returns nothing
native SetUnitOwner takes unit u, player p, boolean b returns nothing
native InitHashtable takes nothing returns hashtable
native SaveRegionHandle takes hashtable h, integer a, integer b, region v returns boolean
native SaveRectHandle takes hashtable h, integer a, integer b, rect v returns boolean
native SaveLocationHandle takes hashtable h, integer a, integer b, location v returns boolean
native SaveForceHandle takes hashtable h, integer a, integer b, force v returns boolean
native SaveItemHandle takes hashtable h, integer a, integer b, item v returns boolean
native LoadRegionHandle takes hashtable h, integer a, integer b returns region
native LoadRectHandle takes hashtable h, integer a, integer b returns rect
native LoadLocationHandle takes hashtable h, integer a, integer b returns location
native LoadForceHandle takes hashtable h, integer a, integer b returns force
native LoadItemHandle takes hashtable h, integer a, integer b returns item
native RemoveSavedHandle takes hashtable h, integer a, integer b returns nothing
native FlushChildHashtable takes hashtable h, integer a returns nothing
native SaveStr takes hashtable h, integer a, integer b, string v returns boolean
native LoadStr takes hashtable h, integer a, integer b returns string
native SaveReal takes hashtable h, integer a, integer b, real v returns nothing
native LoadReal takes hashtable h, integer a, integer b returns real
native InitGameCache takes string s returns gamecache
native SaveGameCache takes gamecache c returns boolean
native StoreInteger takes gamecache c, string m, string k, integer v returns nothing
native StoreReal takes gamecache c, string m, string k, real v returns nothing
native StoreBoolean takes gamecache c, string m, string k, boolean v returns nothing
native StoreString takes gamecache c, string m, string k, string v returns boolean
native StoreUnit takes gamecache c, string m, string k, unit v returns boolean
native HaveStoredInteger takes gamecache c, string m, string k returns boolean
native HaveStoredString takes gamecache c, string m, string k returns boolean
native HaveStoredUnit takes gamecache c, string m, string k returns boolean
native GetStoredInteger takes gamecache c, string m, string k returns integer
native GetStoredReal takes gamecache c, string m, string k returns real
native GetStoredBoolean takes gamecache c, string m, string k returns boolean
native GetStoredString takes gamecache c, string m, string k returns string
native RestoreUnit takes gamecache c, string m, string k, player p, real x, real y, real f returns unit
native FlushStoredInteger takes gamecache c, string m, string k returns nothing
native FlushStoredMission takes gamecache c, string m returns nothing
native FlushGameCache takes gamecache c returns nothing
globals
region array rg
rect array rc
location array lo
force array fo
group array gr
item array it
destructable array de
unit array u
boolexpr array bx
trigger array tr
hashtable h = null
gamecache gc = null
integer seed = @SEED@
integer depth = 0
integer budget = 0
integer made = 0
integer mode = 0
integer id0 = 0
string text = ""
real sum = 0
endglobals
function Rnd takes integer n returns integer
local integer r
set seed = seed * 1103515245 + 12345
set r = seed / 65536
if r < 0 then
set r = -r
endif
return r - r / n * n
endfunction
function X takes nothing returns real
return 600.0 + Rnd(12) * 50.5
endfunction
function B takes boolean b returns string
if b then
return "1"
endif
return "0"
endfunction
function RNum takes region x returns string
local integer i = 0
loop
exitwhen i > 5
if rg[i] == x then
return I2S(i)
endif
set i = i + 1
endloop
return "?"
endfunction
function Go takes string who returns nothing
set depth = depth + 1
call Say(who)
if depth < 5 then
call ExecuteFunc("Some")
endif
set depth = depth - 1
endfunction
function Enter takes nothing returns nothing
call Go("enter " + I2S(GetUnitUserData(GetEnteringUnit())) + " " + RNum(GetTriggeringRegion()))
call TriggerSleepAction(Rnd(4) * 0.05)
call Say("entered " + I2S(GetUnitUserData(GetEnteringUnit())) + " " + RNum(GetTriggeringRegion()))
endfunction
function Leave takes nothing returns nothing
call Go("leave " + I2S(GetUnitUserData(GetLeavingUnit())) + " " + RNum(GetTriggeringRegion()))
endfunction
function FU takes nothing returns boolean
if mode == 1 then
call Go("fu " + I2S(GetUnitUserData(GetFilterUnit())))
endif
return Rnd(4) > 0
endfunction
function FI takes nothing returns boolean
if mode == 1 then
call Go("fi " + I2S(GetItemUserData(GetFilterItem())))
endif
return Rnd(4) > 0
endfunction
function FD takes nothing returns boolean
if mode == 1 then
call Go("fd " + R2S(GetDestructableX(GetFilterDestructable())))
endif
return Rnd(4) > 0
endfunction
function FP takes nothing returns boolean
if mode == 1 then
call Go("fp " + I2S(GetPlayerId(GetFilterPlayer())))
endif
return Rnd(4) > 0
endfunction
function EU takes nothing returns nothing
call Go("eu " + I2S(GetUnitUserData(GetEnumUnit())))
endfunction
function EI takes nothing returns nothing
call Go("ei " + I2S(GetItemUserData(GetEnumItem())))
if Rnd(3) == 0 then
call RemoveItem(GetEnumItem())
endif
call Say("ei on " + I2S(GetItemUserData(GetEnumItem())))
endfunction
function ED takes nothing returns nothing
call Go("ed " + R2S(GetDestructableX(GetEnumDestructable())))
if Rnd(3) == 0 then
call RemoveDestructable(GetEnumDestructable())
elseif Rnd(3) == 0 then
call KillDestructable(GetEnumDestructable())
endif
endfunction
function EP takes nothing returns nothing
call Go("ep " + I2S(GetPlayerId(GetEnumPlayer())))
endfunction
function Hid takes handle x returns string
return I2S(GetHandleId(x) - id0)
endfunction
function Op takes nothing returns nothing
local integer o = Rnd(48)
local integer i = Rnd(6)
local integer k = Rnd(3)
local integer m = Rnd(10)
local integer q = Rnd(8)
local real x = X()
local real y = X()
local string key = SubString("abcdefgh", k, k + 2)
local string s
set mode = Rnd(3)
call Say("o" + I2S(o) + " " + I2S(i) + I2S(k) + I2S(m) + " q" + I2S(q))
if o == 0 then
call RemoveRegion(rg[i])
if k > 0 then
set rg[i] = CreateRegion()
endif
elseif o == 1 or o == 2 then
call RegionAddRect(rg[i], rc[q])
elseif o == 3 then
call RegionClearRect(rg[i], rc[q])
elseif o == 4 then
call RegionAddCell(rg[i], x, y)
elseif o == 5 then
call RegionClearCell(rg[i], x, y)
elseif o == 6 then
call Say("in " + B(IsUnitInRegion(rg[i], u[m])) + B(IsPointInRegion(rg[i], x, y)))
elseif o == 7 or o == 8 then
if tr[q] != null and k == 0 then
call DestroyTrigger(tr[q])
endif
set tr[q] = CreateTrigger()
if k == 1 then
call TriggerRegisterEnterRegion(tr[q], rg[i], null)
else
call TriggerRegisterEnterRegion(tr[q], rg[i], bx[k])
endif
call TriggerAddAction(tr[q], function Enter)
elseif o == 9 then
set tr[q] = CreateTrigger()
call TriggerRegisterLeaveRegion(tr[q], rg[i], bx[k])
call TriggerAddAction(tr[q], function Leave)
elseif o == 10 then
call DestroyTrigger(tr[q])
elseif o == 11 then
call RemoveRect(rc[q])
set rc[q] = Rect(x, y, x + m * 60, y + i * 80)
elseif o == 12 then
call SetRect(rc[q], x, y, x + m * 60 - 90, y + i * 80)
elseif o == 13 then
call MoveRectTo(rc[q], x, y)
elseif o == 14 then
call RemoveRect(rc[q])
elseif o == 15 then
call Say(R2S(GetRectMinX(rc[q])) + " " + R2S(GetRectMaxY(rc[q])))
elseif o == 16 then
call RemoveLocation(lo[q])
if k > 0 then
set lo[q] = Location(x, y)
endif
elseif o == 17 then
call MoveLocation(lo[q], x, y)
call Say(R2S(GetLocationX(lo[q])) + " " + R2S(GetLocationY(lo[q])))
elseif o == 18 then
call DestroyForce(fo[k])
set fo[k] = CreateForce()
elseif o == 19 then
call ForceAddPlayer(fo[k], Player(m))
elseif o == 20 then
call ForceRemovePlayer(fo[k], Player(m))
elseif o == 21 then
call ForceEnumPlayers(fo[k], Filter(function FP))
elseif o == 22 then
call ForceEnumAllies(fo[k], Player(m), Filter(function FP))
elseif o == 23 then
call ForForce(fo[k], function EP)
elseif o == 24 then
call GroupEnumUnitsInRect(gr[k], rc[q], bx[k])
elseif o == 25 then
call GroupEnumUnitsInRangeOfLoc(gr[k], lo[q], m * 40, bx[k])
elseif o == 26 then
call GroupEnumUnitsInRangeCounted(gr[k], x, y, m * 60, bx[k], i)
elseif o == 27 then
call ForGroup(gr[k], function EU)
elseif o == 28 then
if k == 0 then
call DestroyGroup(gr[i])
else
call GroupAddUnit(gr[i], u[m])
endif
set gr[k] = CreateGroup()
elseif o == 29 or o == 30 then
if it[m] == null or GetItemUserData(it[m]) == 0 then
set made = made + 1
set it[m] = CreateItem('xi01', x, y)
call SetItemUserData(it[m], made)
else
call SetItemPosition(it[m], x, y)
endif
elseif o == 31 then
call RemoveItem(it[m])
elseif o == 32 then
call EnumItemsInRect(rc[q], Filter(function FI), function EI)
elseif o == 33 then
set de[q] = CreateDestructable('xt01', x, y, 0, 1, 0)
elseif o == 34 then
if k == 0 then
call RemoveDestructable(de[q])
else
call KillDestructable(de[q])
endif
elseif o == 35 then
call EnumDestructablesInRect(rc[q], Filter(function FD), function ED)
elseif o == 36 or o == 37 then
if u[m] == null or GetUnitUserData(u[m]) == 0 then
set made = made + 1
set u[m] = CreateUnit(Player(k), 'x001', X(), X(), 0)
call SetUnitUserData(u[m], made)
endif
elseif o == 38 or o == 39 then
call SetUnitPosition(u[m], x, y)
elseif o == 40 then
if k == 0 then
call KillUnit(u[m])
elseif k == 1 then
call RemoveUnit(u[m])
else
call ShowUnit(u[m], i > 2)
endif
elseif o == 41 then
call SetUnitOwner(u[m], Player(i), true)
elseif o == 42 then
call SaveRegionHandle(h, 0, q, rg[i])
call SaveRectHandle(h, 1, q, rc[q])
call SaveLocationHandle(h, 2, q, lo[q])
call SaveForceHandle(h, 3, q, fo[k])
call SaveItemHandle(h, 4, q, it[m])
elseif o == 43 then
call Say("load " + RNum(LoadRegionHandle(h, 0, q)) + B(LoadRectHandle(h, 1, q) == rc[q]) + B(LoadRectHandle(h, 1, q) == null) + B(LoadLocationHandle(h, 2, q) == lo[q]) + B(LoadLocationHandle(h, 2, q) == null) + B(LoadForceHandle(h, 3, q) == null) + I2S(GetItemUserData(LoadItemHandle(h, 4, q))))
if m == 1 then
call FlushChildHashtable(h, k)
elseif m == 2 then
call RemoveSavedHandle(h, 4, q)
endif
elseif o == 44 then
call StoreInteger(gc, key, I2S(q), m)
call StoreReal(gc, key, I2S(q), x / 3)
call StoreString(gc, key, I2S(i), text)
call StoreBoolean(gc, "", key, k == 1)
call Say("stored " + B(StoreUnit(gc, key, "u", u[m])))
elseif o == 45 then
call Say("cache " + B(HaveStoredInteger(gc, key, I2S(q))) + I2S(GetStoredInteger(gc, key, I2S(q))) + " " + R2S(GetStoredReal(gc, key, I2S(q))) + B(GetStoredBoolean(gc, "", key)) + B(HaveStoredString(gc, key, I2S(i))) + B(GetStoredString(gc, key, I2S(i)) == null) + B(HaveStoredUnit(gc, key, "u")))
set s = GetStoredString(gc, key, I2S(i))
if s != null then
call Say(s)
endif
if m == 0 then
call FlushStoredMission(gc, key)
elseif m == 1 then
call FlushStoredInteger(gc, key, I2S(q))
elseif m == 2 then
set u[q] = RestoreUnit(gc, key, "u", Player(k), X(), X(), 0)
call Say("restored " + B(u[q] == null) + I2S(GetUnitUserData(u[q])))
elseif m == 3 then
call FlushGameCache(gc)
set gc = InitGameCache("other.w3v")
endif
elseif o == 46 then
if sum > 1000000000.0 * 1000000000.0 or sum < -1000000000.0 * 1000000000.0 then
set sum = sum / 1000000000.0 / 777777777.0
endif
set sum = sum * 1.37 + x / 7 - m * 1234567
set text = SubString(text + R2S(sum) + SubString("ä€z", k, k + m), q, 30)
call SaveStr(h, 9, q, text)
call SaveReal(h, 9, q, sum)
call Say(text + "|" + LoadStr(h, 9, i) + "|" + R2S(LoadReal(h, 9, i)) + "|" + I2S(R2I(sum)) + "|" + I2S(StringHash(text)))
elseif o == 47 then
call Say("ids " + Hid(rg[i]) + " " + Hid(rc[q]) + " " + Hid(lo[q]) + " " + Hid(fo[k]) + " " + Hid(it[m]) + " " + Hid(de[q]) + " " + Hid(u[m]) + " " + Hid(tr[q]))
endif
endfunction
function Some takes nothing returns nothing
local integer n = Rnd(3) + 1
loop
exitwhen n == 0 or budget <= 0
set budget = budget - 1
call Op()
set n = n - 1
endloop
endfunction
function Tick takes nothing returns nothing
set depth = 0
set budget = 60
call Some()
call Some()
call Some()
endfunction
function main takes nothing returns nothing
local integer i = 0
set h = InitHashtable()
set gc = InitGameCache("some.w3v")
set id0 = GetHandleId(CreateTimer())
set bx[0] = Condition(function FU)
set bx[1] = And(Condition(function FU), Not(Condition(function FU)))
set bx[2] = Or(Condition(function FU), Condition(function FU))
loop
exitwhen i > 7
if i < 6 then
set rg[i] = CreateRegion()
endif
set rc[i] = Rect(600 + i * 40, 600, 1000 + i * 30, 1300)
set lo[i] = Location(700, 700 + i * 60)
if i < 3 then
set fo[i] = CreateForce()
set gr[i] = CreateGroup()
endif
set i = i + 1
endloop
call TimerStart(CreateTimer(), 0.05, true, function Tick)
endfunction
