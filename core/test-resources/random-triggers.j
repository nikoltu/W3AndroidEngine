type group extends agent
type event extends agent
type triggercondition extends agent
type triggeraction extends handle
type conditionfunc extends boolexpr
type filterfunc extends boolexpr
type limitop extends handle
type unitevent extends eventid
native ConvertUnitEvent takes integer i returns unitevent
native ExecuteFunc takes string f returns nothing
native TriggerSleepAction takes real r returns nothing
native TriggerAddCondition takes trigger t, boolexpr c returns triggercondition
native Condition takes code c returns conditionfunc
native Filter takes code c returns filterfunc
native TriggerExecute takes trigger t returns nothing
native TriggerEvaluate takes trigger t returns boolean
native DestroyTrigger takes trigger t returns nothing
native EnableTrigger takes trigger t returns nothing
native DisableTrigger takes trigger t returns nothing
native TriggerRemoveAction takes trigger t, triggeraction a returns nothing
native TriggerRemoveCondition takes trigger t, triggercondition c returns nothing
native TriggerClearActions takes trigger t returns nothing
native TriggerClearConditions takes trigger t returns nothing
native GetTriggerExecCount takes trigger t returns integer
native GetTriggerEvalCount takes trigger t returns integer
native GetTriggeringTrigger takes nothing returns trigger
native TriggerRegisterTimerEvent takes trigger t, real r, boolean b returns event
native TriggerRegisterTimerExpireEvent takes trigger t, timer x returns event
native TriggerRegisterVariableEvent takes trigger t, string s, limitop o, real r returns event
native TriggerRegisterUnitEvent takes trigger t, unit u, unitevent e returns event
native ConvertLimitOp takes integer i returns limitop
native CreateTimer takes nothing returns timer
native TimerStart takes timer t, real r, boolean p, code c returns nothing
native DestroyTimer takes timer t returns nothing
native PauseTimer takes timer t returns nothing
native ResumeTimer takes timer t returns nothing
native GetExpiredTimer takes nothing returns timer
native TimerGetElapsed takes timer t returns real
native TimerGetRemaining takes timer t returns real
native TimerGetTimeout takes timer t returns real
native CreateGroup takes nothing returns group
native GroupAddUnit takes group g, unit u returns nothing
native GroupRemoveUnit takes group g, unit u returns nothing
native GroupClear takes group g returns nothing
native DestroyGroup takes group g returns nothing
native ForGroup takes group g, code c returns nothing
native GetEnumUnit takes nothing returns unit
native GetFilterUnit takes nothing returns unit
native FirstOfGroup takes group g returns unit
native GetTriggerUnit takes nothing returns unit
native GroupEnumUnitsInRange takes group g, real x, real y, real r, boolexpr f returns nothing
native GroupEnumUnitsOfPlayer takes group g, player p, boolexpr f returns nothing
native CreateUnit takes player p, integer id, real x, real y, real f returns unit
native SetUnitUserData takes unit u, integer i returns nothing
native GetUnitUserData takes unit u returns integer
native KillUnit takes unit u returns nothing
native RemoveUnit takes unit u returns nothing
native InitHashtable takes nothing returns hashtable
native SaveUnitHandle takes hashtable h, integer a, integer b, unit v returns boolean
native SaveTimerHandle takes hashtable h, integer a, integer b, timer v returns boolean
native SaveGroupHandle takes hashtable h, integer a, integer b, group v returns boolean
native LoadUnitHandle takes hashtable h, integer a, integer b returns unit
native LoadTimerHandle takes hashtable h, integer a, integer b returns timer
native LoadGroupHandle takes hashtable h, integer a, integer b returns group
native HaveSavedHandle takes hashtable h, integer a, integer b returns boolean
native FlushChildHashtable takes hashtable h, integer a returns nothing
native SaveInteger takes hashtable h, integer a, integer b, integer v returns nothing
native LoadInteger takes hashtable h, integer a, integer b returns integer

globals
trigger array t
timer array c
group array g
unit array u
hashtable h = null
triggeraction array acts
triggercondition array conds
integer seed = @SEED@
integer depth = 0
integer budget = 0
integer made = 0
real watched = 0
integer id0 = 0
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
function B takes boolean b returns string
if b then
return "1"
endif
return "0"
endfunction
function TNum takes trigger x returns string
local integer i = 0
loop
exitwhen i > 7
if t[i] == x then
return I2S(i)
endif
set i = i + 1
endloop
return "?"
endfunction
function CNum takes timer x returns string
local integer i = 0
loop
exitwhen i > 5
if c[i] == x then
return I2S(i)
endif
set i = i + 1
endloop
return "?"
endfunction
function Go takes string who returns nothing
set depth = depth + 1
call Say(who)
if depth < 6 then
call ExecuteFunc("Some")
endif
set depth = depth - 1
endfunction
function A1 takes nothing returns nothing
call Go("A1 " + TNum(GetTriggeringTrigger()))
endfunction
function A2 takes nothing returns nothing
local trigger me = GetTriggeringTrigger()
local integer w = Rnd(6)
call Go("A2 " + TNum(me))
call TriggerSleepAction(w * 0.05)
call Go("A2 on " + TNum(me) + TNum(GetTriggeringTrigger()) + " " + I2S(GetUnitUserData(GetTriggerUnit())) + CNum(GetExpiredTimer()))
call TriggerSleepAction(0)
call Say("A2 end")
endfunction
function A3 takes nothing returns nothing
call Go("A3 " + CNum(GetExpiredTimer()) + I2S(GetUnitUserData(GetTriggerUnit())))
endfunction
function Q1 takes nothing returns boolean
call Go("Q1 " + TNum(GetTriggeringTrigger()))
return Rnd(3) > 0
endfunction
function Q2 takes nothing returns boolean
call Say("Q2")
return true
endfunction
function Q3 takes nothing returns boolean
call Go("Q3 " + I2S(GetUnitUserData(GetFilterUnit())))
return Rnd(4) > 0
endfunction
function E1 takes nothing returns nothing
call Go("E1 " + I2S(GetUnitUserData(GetEnumUnit())))
endfunction
function E2 takes nothing returns nothing
call Say("E2 " + I2S(GetUnitUserData(GetEnumUnit())))
endfunction
function E3 takes nothing returns nothing
local integer i = 0
loop
set i = i + 1
endloop
endfunction
function K1 takes nothing returns nothing
call Go("K1 " + CNum(GetExpiredTimer()))
endfunction
function K2 takes nothing returns nothing
call Go("K2 " + CNum(GetExpiredTimer()))
call TriggerSleepAction(0)
call Say("never")
endfunction
function State takes integer i returns string
return CNum(c[i]) + " " + R2S(TimerGetElapsed(c[i])) + " " + R2S(TimerGetRemaining(c[i])) + " " + R2S(TimerGetTimeout(c[i]))
endfunction
function Hid takes handle x returns string
return I2S(GetHandleId(x) - id0)
endfunction
function Op takes nothing returns nothing
local integer o = Rnd(44)
local integer i = Rnd(8)
local integer j = Rnd(6)
local integer k = Rnd(4)
local integer m = Rnd(10)
local integer q = Rnd(16)
local boolean b = Rnd(2) == 0
call Say("o" + I2S(o) + " " + I2S(i) + I2S(j) + I2S(k) + I2S(m))
if o == 0 then
call DestroyTrigger(t[i])
set t[i] = CreateTrigger()
elseif o == 1 then
call DestroyTrigger(t[i])
elseif o == 2 then
set acts[q] = TriggerAddAction(t[i], function A1)
elseif o == 3 then
set acts[q] = TriggerAddAction(t[i], function A2)
elseif o == 4 then
set acts[q] = TriggerAddAction(t[i], function A3)
elseif o == 5 then
call TriggerRemoveAction(t[i], acts[q])
elseif o == 6 then
if k == 0 then
call TriggerClearActions(t[i])
endif
elseif o == 7 then
set conds[q] = TriggerAddCondition(t[i], Condition(function Q1))
elseif o == 8 then
set conds[q] = TriggerAddCondition(t[i], Condition(function Q2))
elseif o == 9 then
call TriggerRemoveCondition(t[i], conds[q])
elseif o == 10 then
call TriggerClearConditions(t[i])
elseif o == 11 then
call DisableTrigger(t[i])
elseif o == 12 or o == 13 then
call EnableTrigger(t[i])
elseif o == 14 then
call TriggerExecute(t[i])
elseif o == 15 then
call Say("ev " + B(TriggerEvaluate(t[i])))
elseif o == 16 then
if TriggerEvaluate(t[i]) then
call TriggerExecute(t[i])
endif
elseif o == 17 then
call TriggerRegisterTimerEvent(t[i], m * 0.03, b)
elseif o == 18 or o == 19 then
call TriggerRegisterTimerExpireEvent(t[i], c[j])
elseif o == 20 then
call TriggerRegisterUnitEvent(t[i], u[m], ConvertUnitEvent(53))
elseif o == 21 then
call TriggerRegisterVariableEvent(t[i], "watched", ConvertLimitOp(j), k)
elseif o == 22 then
call TimerStart(c[j], m * 0.04, b, function K1)
elseif o == 23 then
call TimerStart(c[j], m * 0.017, b, function K2)
elseif o == 24 then
call TimerStart(c[j], m * 0.1, b, null)
elseif o == 25 then
call PauseTimer(c[j])
elseif o == 26 or o == 27 then
call ResumeTimer(c[j])
elseif o == 28 then
call DestroyTimer(c[j])
if b then
set c[j] = CreateTimer()
endif
elseif o == 29 or o == 30 then
call Say(State(j))
elseif o == 31 or o == 32 then
set watched = k
elseif o == 33 then
call KillUnit(u[m])
elseif o == 34 then
call RemoveUnit(u[m])
elseif o == 35 then
if u[m] == null or GetUnitUserData(u[m]) == 0 then
set made = made + 1
set u[m] = CreateUnit(Player(0), 'x001', 600 + m * 100, 700, 0)
call SetUnitUserData(u[m], made)
endif
elseif o == 36 then
call GroupAddUnit(g[k], u[m])
call GroupAddUnit(g[k], u[i])
elseif o == 37 then
call GroupRemoveUnit(g[k], u[m])
elseif o == 38 then
if b then
call DestroyGroup(g[k])
set g[k] = CreateGroup()
else
call GroupClear(g[k])
endif
elseif o == 39 then
if b then
call ForGroup(g[k], function E1)
else
call ForGroup(g[k], function E2)
endif
elseif o == 40 then
if b then
call GroupEnumUnitsInRange(g[k], 1000, 700, i * 60, Filter(function Q3))
else
call GroupEnumUnitsOfPlayer(g[k], Player(0), Filter(function Q3))
endif
elseif o == 41 then
call SaveUnitHandle(h, 0, m, u[m])
call SaveTimerHandle(h, 1, j, c[j])
call SaveGroupHandle(h, 2, k, g[k])
call Say("first " + I2S(GetUnitUserData(FirstOfGroup(g[k]))))
elseif o == 42 then
call Say("h " + I2S(GetUnitUserData(LoadUnitHandle(h, 0, m))) + CNum(LoadTimerHandle(h, 1, j)) + B(LoadGroupHandle(h, 2, k) == g[k]) + B(LoadGroupHandle(h, 2, k) == null) + B(HaveSavedHandle(h, 0, m)))
if q == 0 then
call FlushChildHashtable(h, 1)
endif
elseif o == 43 then
if q == 1 then
call ExecuteFunc("E3")
endif
call Say("n " + I2S(GetTriggerExecCount(t[i])) + " " + I2S(GetTriggerEvalCount(t[i])) + " id " + Hid(t[i]) + " " + Hid(c[j]) + " " + Hid(g[k]) + " " + Hid(u[m]))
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
endfunction
function main takes nothing returns nothing
local integer i = 0
set h = InitHashtable()
set id0 = GetHandleId(CreateTimer())
loop
exitwhen i > 9
if i < 8 then
set t[i] = CreateTrigger()
endif
if i < 6 then
set c[i] = CreateTimer()
endif
if i < 4 then
set g[i] = CreateGroup()
endif
set i = i + 1
endloop
set budget = 200
set i = 0
loop
exitwhen i > 40
call Op()
set i = i + 1
endloop
call TimerStart(CreateTimer(), 0.05, true, function Tick)
endfunction
