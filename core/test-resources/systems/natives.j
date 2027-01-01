type event extends agent
type group extends agent
type rect extends agent
type region extends agent
type sound extends agent
type hashtable extends agent
type destructable extends widget
type ability extends agent
type multiboard extends agent
type multiboarditem extends agent
type conditionfunc extends boolexpr
type filterfunc extends boolexpr
type triggercondition extends agent
type attacktype extends handle
type damagetype extends handle
type weapontype extends handle
type playerevent extends eventid
type unitevent extends eventid
type abilityreallevelfield extends handle
type abilityintegerlevelfield extends handle
type alliancetype extends handle
type button extends agent
type camerafield extends handle
type camerasetup extends agent
type dialog extends agent
type location extends agent
type playergameresult extends handle
type playerslotstate extends handle
type playerstate extends handle
type texttag extends agent
type timerdialog extends agent
type unittype extends handle
native Condition takes code func returns conditionfunc
native Filter takes code func returns filterfunc
native TriggerAddCondition takes trigger t, boolexpr c returns triggercondition
native TriggerRegisterPlayerEvent takes trigger t, player p, playerevent e returns event
native TriggerRegisterEnterRegion takes trigger t, region r, boolexpr f returns event
native TriggerRegisterUnitEvent takes trigger t, unit u, unitevent e returns event
native TriggerSleepAction takes real seconds returns nothing
native DestroyTrigger takes trigger t returns nothing
native GetTriggeringTrigger takes nothing returns trigger
native GetTriggerPlayer takes nothing returns player
native ConvertPlayerEvent takes integer i returns playerevent
native ConvertUnitEvent takes integer i returns unitevent
native ConvertAttackType takes integer i returns attacktype
native ConvertDamageType takes integer i returns damagetype
native ConvertAbilityRealLevelField takes integer i returns abilityreallevelfield
native ConvertAbilityIntegerLevelField takes integer i returns abilityintegerlevelfield
native UnitDamageTarget takes unit source, widget target, real amount, boolean attack, boolean ranged, attacktype a, damagetype d, weapontype w returns boolean
native GetEventDamage takes nothing returns real
native GetEventDamageSource takes nothing returns unit
native BlzSetEventDamage takes real amount returns nothing
native BlzSetEventAttackType takes attacktype a returns boolean
native BlzSetEventDamageType takes damagetype d returns boolean
native BlzGetEventDamageType takes nothing returns damagetype
native BlzGetEventIsAttack takes nothing returns boolean
native BlzGetEventDamageTarget takes nothing returns unit
native BlzGetUnitAbility takes unit u, integer id returns ability
native BlzSetAbilityRealLevelField takes ability a, abilityreallevelfield f, integer level, real value returns boolean
native BlzGetAbilityRealLevelField takes ability a, abilityreallevelfield f, integer level returns real
native GetWidgetLife takes widget w returns real
native SetWidgetLife takes widget w, real life returns nothing
native GetUnitUserData takes unit u returns integer
native SetUnitUserData takes unit u, integer data returns nothing
native CreateUnit takes player p, integer id, real x, real y, real face returns unit
native KillUnit takes unit u returns nothing
native RemoveUnit takes unit u returns nothing
native ShowUnit takes unit u, boolean show returns nothing
native PauseUnit takes unit u, boolean pause returns nothing
native IsUnitPaused takes unit u returns boolean
native GetUnitX takes unit u returns real
native GetUnitY takes unit u returns real
native SetUnitX takes unit u, real x returns nothing
native SetUnitY takes unit u, real y returns nothing
native SetUnitPosition takes unit u, real x, real y returns nothing
native SetUnitFacing takes unit u, real face returns nothing
native SetUnitFlyHeight takes unit u, real height, real rate returns nothing
native GetUnitFlyHeight takes unit u returns real
native GetUnitTypeId takes unit u returns integer
native GetUnitAbilityLevel takes unit u, integer id returns integer
native SetUnitAbilityLevel takes unit u, integer id, integer level returns integer
native UnitAddAbility takes unit u, integer id returns boolean
native UnitRemoveAbility takes unit u, integer id returns boolean
native UnitMakeAbilityPermanent takes unit u, boolean permanent, integer id returns boolean
native UnitApplyTimedLife takes unit u, integer buff, real seconds returns nothing
native GetOwningPlayer takes unit u returns player
native GetPlayerId takes player p returns integer
native GetLocalPlayer takes nothing returns player
native ReviveHero takes unit u, real x, real y, boolean eyes returns boolean
native IssueTargetOrder takes unit u, string order, widget target returns boolean
native IssuePointOrder takes unit u, string order, real x, real y returns boolean
native IssueImmediateOrder takes unit u, string order returns boolean
native GetSpellAbilityId takes nothing returns integer
native CreateGroup takes nothing returns group
native DestroyGroup takes group g returns nothing
native GroupAddUnit takes group g, unit u returns boolean
native GroupRemoveUnit takes group g, unit u returns boolean
native GroupClear takes group g returns nothing
native GroupEnumUnitsInRange takes group g, real x, real y, real radius, boolexpr f returns nothing
native GroupEnumUnitsOfPlayer takes group g, player p, boolexpr f returns nothing
native FirstOfGroup takes group g returns unit
native ForGroup takes group g, code callback returns nothing
native IsUnitInGroup takes unit u, group g returns boolean
native GetEnumUnit takes nothing returns unit
native GetFilterUnit takes nothing returns unit
native CreateTimer takes nothing returns timer
native DestroyTimer takes timer t returns nothing
native PauseTimer takes timer t returns nothing
native TimerStart takes timer t, real seconds, boolean periodic, code func returns nothing
native GetExpiredTimer takes nothing returns timer
native Rect takes real a, real b, real c, real d returns rect
native CreateRegion takes nothing returns region
native RegionAddRect takes region r, rect a returns nothing
native CreateItem takes integer id, real x, real y returns item
native SetItemPosition takes item i, real x, real y returns nothing
native SetItemVisible takes item i, boolean show returns nothing
native GetItemX takes item i returns real
native GetItemY takes item i returns real
native CreateDestructable takes integer id, real x, real y, real face, real scale, integer variation returns destructable
native InitHashtable takes nothing returns hashtable
native SaveInteger takes hashtable h, integer a, integer b, integer value returns nothing
native SaveReal takes hashtable h, integer a, integer b, real value returns nothing
native SaveUnitHandle takes hashtable h, integer a, integer b, unit value returns boolean
native LoadInteger takes hashtable h, integer a, integer b returns integer
native LoadReal takes hashtable h, integer a, integer b returns real
native LoadUnitHandle takes hashtable h, integer a, integer b returns unit
native HaveSavedInteger takes hashtable h, integer a, integer b returns boolean
native HaveSavedHandle takes hashtable h, integer a, integer b returns boolean
native FlushChildHashtable takes hashtable h, integer a returns nothing
native CreateMultiboard takes nothing returns multiboard
native MultiboardDisplay takes multiboard m, boolean show returns nothing
native MultiboardSetTitleText takes multiboard m, string title returns nothing
native MultiboardSetRowCount takes multiboard m, integer count returns nothing
native MultiboardSetColumnCount takes multiboard m, integer count returns nothing
native MultiboardGetItem takes multiboard m, integer row, integer column returns multiboarditem
native MultiboardSetItemValue takes multiboarditem i, string value returns nothing
native MultiboardReleaseItem takes multiboarditem i returns nothing
native PanCameraToTimed takes real x, real y, real seconds returns nothing
native NewSound takes nothing returns sound
native StartSound takes sound s returns nothing
native ExecuteFunc takes string name returns nothing
native GetRandomInt takes integer a, integer b returns integer
native GetRandomReal takes real a, real b returns real
native SquareRoot takes real r returns real
native Atan2 takes real y, real x returns real
native Cos takes real r returns real
native Sin takes real r returns real
native I2R takes integer i returns real
native R2I takes real r returns integer
native GetPlayerState takes player p0, playerstate p1 returns integer
native ConvertPlayerState takes integer p0 returns playerstate
native UnitItemInSlot takes unit p0, integer p1 returns item
native GetItemTypeId takes item p0 returns integer
native GetItemCharges takes item p0 returns integer
native SetItemCharges takes item p0, integer p1 returns nothing
native UnitAddItemById takes unit p0, integer p1 returns item
native GetManipulatedItem takes nothing returns item
native GetOrderTargetItem takes nothing returns item
native GetEnumItem takes nothing returns item
native EnumItemsInRect takes rect p0, boolexpr p1, code p2 returns nothing
native UnitRemoveItemFromSlot takes unit p0, integer p1 returns item
native SetTextTagPosUnit takes texttag p0, unit p1, real p2 returns nothing
native SetTextTagColor takes texttag p0, integer p1, integer p2, integer p3, integer p4 returns nothing
native SetTextTagVelocity takes texttag p0, real p1, real p2 returns nothing
native SetTextTagPermanent takes texttag p0, boolean p1 returns nothing
native SetTextTagLifespan takes texttag p0, real p1 returns nothing
native SetTextTagVisibility takes texttag p0, boolean p1 returns nothing
native GetKillingUnit takes nothing returns unit
native SetPlayerState takes player p0, playerstate p1, integer p2 returns nothing
native SetPlayerAlliance takes player p0, player p1, alliancetype p2, boolean p3 returns nothing
native ConvertAllianceType takes integer p0 returns alliancetype
native IsUnitEnemy takes unit p0, player p1 returns boolean
native SetUnitPathing takes unit p0, boolean p1 returns nothing
native SetPlayerAbilityAvailable takes player p0, integer p1, boolean p2 returns nothing
native SubString takes string p0, integer p1, integer p2 returns string
native StringLength takes string p0 returns integer
native StringHash takes string p0 returns integer
native GetHeroXP takes unit p0 returns integer
native GetHeroLevel takes unit p0 returns integer
native IssueNeutralImmediateOrderById takes player p0, unit p1, integer p2 returns boolean
native GetSoldUnit takes nothing returns unit
native GetSellingUnit takes nothing returns unit
native IsUnitType takes unit p0, unittype p1 returns boolean
native ConvertUnitType takes integer p0 returns unittype
native AddHeroXP takes unit p0, integer p1, boolean p2 returns nothing
native SelectHeroSkill takes unit p0, integer p1 returns nothing
native AddUnitToStock takes unit p0, integer p1, integer p2, integer p3 returns nothing
native DisplayTimedTextToPlayer takes player p0, real p1, real p2, real p3, string p4 returns nothing
native GetEventPlayerChatString takes nothing returns string
native DialogDisplay takes player p0, dialog p1, boolean p2 returns nothing
native RemovePlayer takes player p0, playergameresult p1 returns nothing
native ConvertPlayerGameResult takes integer p0 returns playergameresult
native GetPlayerSlotState takes player p0 returns playerslotstate
native GetClickedDialog takes nothing returns dialog
native GetClickedButton takes nothing returns button
native DialogSetMessage takes dialog p0, string p1 returns nothing
native TimerDialogSetTitle takes timerdialog p0, string p1 returns nothing
native GetUnitLoc takes unit p0 returns location
native SetCameraField takes camerafield p0, real p1, real p2 returns nothing
native ConvertCameraField takes integer p0 returns camerafield
native GetLocationZ takes location p0 returns real
native GetUnitFacing takes unit p0 returns real
native SetCameraTargetController takes unit p0, real p1, real p2, boolean p3 returns nothing
native CameraSetTargetNoise takes real p0, real p1 returns nothing
native CameraSetupApplyForceDuration takes camerasetup p0, boolean p1, real p2 returns nothing
native ResetToGameCamera takes real p0 returns nothing
native TriggerRegisterDialogEvent takes trigger p0, dialog p1 returns event
native CreateCameraSetup takes nothing returns camerasetup
native CameraSetupSetField takes camerasetup p0, camerafield p1, real p2, real p3 returns nothing
native CameraSetupSetDestPosition takes camerasetup p0, real p1, real p2, real p3 returns nothing
native TriggerRegisterPlayerChatEvent takes trigger p0, player p1, string p2, boolean p3 returns event
native RemoveItem takes item i returns nothing
native GetItemUserData takes item i returns integer
native SetItemUserData takes item i, integer data returns nothing
native RemoveRect takes rect r returns nothing
native CreateTextTag takes nothing returns texttag
native SetTextTagText takes texttag t, string s, real height returns nothing
native RemoveLocation takes location l returns nothing
native DialogCreate takes nothing returns dialog
native DialogClear takes dialog d returns nothing
native DialogAddButton takes dialog d, string text, integer hotkey returns button
native CreateTimerDialog takes timer t returns timerdialog
native TimerDialogDisplay takes timerdialog d, boolean show returns nothing
native GetLocationY takes location p0 returns real
native GetUnitCurrentOrder takes unit p0 returns integer
native R2SW takes real p0, integer p1, integer p2 returns string
native S2I takes string p0 returns integer
native GetLocationX takes location l returns real
native SetUnitInvulnerable takes unit p0, boolean p1 returns nothing
