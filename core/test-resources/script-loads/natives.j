type filterfunc extends boolexpr
type conditionfunc extends boolexpr
native GroupEnumUnitsInRect takes group whichGroup, rect r, filterfunc filter returns nothing
native FlushChildHashtable takes hashtable table, integer parentKey returns nothing
native R2SW takes real r, integer width, integer precision returns string
native MultiboardSetItemWidth takes multiboarditem mbi, real width returns nothing
native MultiboardSetItemStyle takes multiboarditem mbi, boolean showValue, boolean showIcon returns nothing
native Tree takes real x, real y returns destructable
native CreateItem takes integer id, real x, real y returns item
native RemoveItem takes item whichItem returns nothing
native SetItemPosition takes item whichItem, real x, real y returns nothing
native GetItemUserData takes item whichItem returns integer
native SetItemUserData takes item whichItem, integer data returns nothing
native GetFilterItem takes nothing returns item
native GetDestructableX takes destructable d returns real
native GetFilterDestructable takes nothing returns destructable
native CreateRegion takes nothing returns region
native RegionAddRect takes region whichRegion, rect r returns nothing
native TriggerRegisterEnterRegion takes trigger whichTrigger, region whichRegion, boolexpr filter returns event
native GetEnteringUnit takes nothing returns unit
native GetTriggeringRegion takes nothing returns region
native CreateSound takes string fileName, boolean looping, boolean is3D, boolean stopwhenoutofrange, integer fadeInRate, integer fadeOutRate, string eaxSetting returns sound
native SetSoundVolume takes sound soundHandle, integer volume returns nothing
native SetSoundPosition takes sound soundHandle, real x, real y, real z returns nothing
native StartSound takes sound soundHandle returns nothing
native KillSoundWhenDone takes sound soundHandle returns nothing
native DestroyTimer takes timer whichTimer returns nothing
native DestroyTrigger takes trigger whichTrigger returns nothing
native TriggerRemoveAction takes trigger whichTrigger, triggeraction whichAction returns nothing
native TriggerRegisterTimerEvent takes trigger whichTrigger, real timeout, boolean periodic returns event
native DestroyBoolExpr takes boolexpr e returns nothing
native RemoveLocation takes location whichLocation returns nothing
native RemoveRect takes rect whichRect returns nothing
native RemoveRegion takes region whichRegion returns nothing
native DestroyForce takes force whichForce returns nothing
native DialogDestroy takes dialog whichDialog returns nothing
native DestroyMultiboard takes multiboard lb returns nothing
native DestroyLeaderboard takes leaderboard lb returns nothing
native SaveGroupHandle takes hashtable table, integer parentKey, integer childKey, group whichGroup returns boolean
native LoadGroupHandle takes hashtable table, integer parentKey, integer childKey returns group
native CreateImage takes string file, real sizeX, real sizeY, real sizeZ, real posX, real posY, real posZ, real originX, real originY, real originZ, integer imageType returns image
native DestroyImage takes image whichImage returns nothing
native AddLightning takes string codeName, boolean checkVisibility, real x1, real y1, real x2, real y2 returns lightning
native DestroyLightning takes lightning whichBolt returns boolean
