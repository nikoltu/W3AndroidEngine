package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * What the actions of the editor's trigger menus do to units, items, groups, players, places and tables, asked back by the
 * script: those no other test asks for by name.
 */
class EditorMenuAnswersTest {
	private static ScriptAnswers answers(final String variables) {
		return new ScriptAnswers("player p, unit u, unit v, unit w, unit gone, unit none" + variables).giving(
				"player: GetOwningPlayer GetItemPlayer", "location: GetUnitLoc Location",
				"mapcontrol: GetPlayerController");
	}

	@Test
	void placesAndRects() throws IOException {
		answers(", location a, location b, rect r, rect s, region g, unit made").assertAnswers("set p = Player(0)",
				"set a = Location(900.0, 1100.0)", "set b = Location(700.0, 1500.0)", "set r = RectFromLoc(a, b)",
				"GetRectMinX(r) = 700.000", "GetRectMaxX(r) = 900.000", "GetRectMinY(r) = 1100.000", "GetRectMaxY(r) = 1500.000",
				"call SetRectFromLoc(r, Location(700.0, 1100.0), Location(900.0, 1500.0))", "GetRectCenterX(r) = 800.000",
				"GetRectCenterY(r) = 1300.000", "GetRectMaxY(r) = 1500.000", "call MoveRectToLoc(r, a)", "GetRectMinX(r) = 800.000",
				"GetRectMaxX(r) = 1000.000", "GetRectMinY(r) = 900.000", "GetRectMaxY(r) = 1300.000",
				"set g = CreateRegion()", "call RegionAddRect(g, r)", "IsLocationInRegion(g, a) = true",
				"IsLocationInRegion(g, b) = false", "call RegionClearRect(g, r)", "IsLocationInRegion(g, a) = false",
				"set made = CreateUnitAtLoc(p, 'x001', a, 90.0)", "GetUnitX(made) = 900.000", "GetUnitY(made) = 1100.000",
				"GetUnitFacing(made) = 90.000", "GetWidgetX(made) = 900.000", "GetLocationY(GetUnitLoc(made)) = 1100.000", "---",
				"GetRectMaxY(r) = 1300.000", "IsLocationInRegion(g, a) = false", "GetLocationX(GetUnitLoc(made)) = 900.000");
	}

	@Test
	void ordersToGroupsAndLocations() throws IOException {
		answers(", group g, location a, integer i").units("[x002]\n" + OldSaveWorld.FIGHTER + "\n").assertAnswers(
				"set p = Player(0)", "set u = CreateUnit(p, 'x001', 900.0, 900.0, 0.0)",
				"set v = CreateUnit(p, 'x001', 1100.0, 900.0, 0.0)", "set w = CreateUnit(Player(1), 'x001', 900.0, 1300.0, 0.0)",
				"set a = Location(900.0, 2000.0)", "set g = CreateGroup()", "call GroupAddUnit(g, u)", "call GroupAddUnit(g, v)",
				"GroupPointOrderLoc(g, \"move\", a) = true", "GetUnitCurrentOrder(u) = 851986", "GetUnitCurrentOrder(v) = 851986",
				"GroupPointOrderById(g, 851983, 900.0, 2000.0) = true", "GetUnitCurrentOrder(u) = 851983",
				"GroupPointOrderByIdLoc(g, 851990, a) = true", "GetUnitCurrentOrder(v) = 851991",
				"GroupTargetOrderById(g, 851971, w) = true", "GetUnitCurrentOrder(v) = 851971",
				"IssuePointOrderLoc(u, \"attack\", a) = true", "GetUnitCurrentOrder(u) = 851983",
				"IssuePointOrderByIdLoc(u, 851986, a) = true", "GetUnitCurrentOrder(u) = 851986",
				"IssuePointOrderLoc(u, \"nothing\", a) = false", "GetUnitCurrentOrder(u) = 851986", "---",
				"GetUnitCurrentOrder(u) = 851986", "GetUnitCurrentOrder(v) = 851971");
	}

	@Test
	void itemsOfAMap() throws IOException {
		answers(", item i, item j, item k").units("[Xh01]\n" + OldSaveWorld.FIGHTER
				+ "\nSTR=22\nAGI=13\nINT=17\nPrimary=STR\nmanaN=0\nPropernames=First\nnameCount=1\nabilList=AInv\n")
				.abilities("[AInv]\ncode=AInv\nlevels=1\nDataA1=6\nDataB1=0\nDataC1=1\nDataD1=1\nDataE1=1\n")
				.items("sellable=1\ndrop=0\npawnable=1\n[xi02]\nHP=75\nclass=PowerUp\npowerup=1\n[xi03]\nHP=75\nclass=Permanent\n")
				.assertAnswers("set p = Player(0)", "set u = CreateUnit(p, 'Xh01', 900.0, 900.0, 0.0)",
						"set i = CreateItem('xi01', 900.0, 900.0)", "set j = CreateItem('xi02', 1500.0, 900.0)",
						"set k = CreateItem('xi03', 1600.0, 900.0)", "IsItemPowerup(j) = true", "IsItemPowerup(i) = false",
						"IsItemSellable(i) = true",
						"call SetItemPlayer(k, Player(1), false)", "GetPlayerId(GetItemPlayer(k)) = 1", "UnitAddItem(u, i) = true",
						"UnitAddItem(u, k) = true", "call SetItemDropOnDeath(i, true)", "call SetItemDropOnDeath(k, false)",
						"call SetItemDroppable(k, false)", "UnitHasItem(u, k) = true", "UnitDropItemPoint(u, k, 900.0, 900.0) = false",
						"===", "UnitHasItem(u, i) = true", "UnitHasItem(u, k) = true");
	}

	@Test
	void playersAndForces() throws IOException {
		answers(", force f, trigger t").assertAnswers("set p = Player(0)", "set f = CreateForce()", "call ForceAddPlayer(f, p)",
				"set u = CreateUnit(p, 'x001', 900.0, 900.0, 0.0)", "set v = CreateUnit(Player(1), 'x001', 1100.0, 900.0, 0.0)",
				"IsPlayerInForce(p, f) = true", "IsPlayerInForce(Player(1), f) = false", "IsUnitInForce(u, f) = true",
				"IsUnitInForce(v, f) = false", "call SetUnitOwner(v, p, true)", "IsUnitInForce(v, f) = true",
				"call SetPlayerController(Player(3), ConvertMapControl(1))",
				"GetHandleId(GetPlayerController(Player(3))) = 1", "set t = CreateTrigger()", "IsTriggerEnabled(t) = true",
				"call DisableTrigger(t)", "IsTriggerEnabled(t) = false", "---", "IsTriggerEnabled(t) = false",
				"IsUnitInForce(v, f) = true");
	}

	@Test
	void groundOfABlight() throws IOException {
		answers(", rect r").assertAnswers("set p = Player(0)", "set r = Rect(1024.0, 1024.0, 1536.0, 1536.0)",
				"IsPointBlighted(1280.0, 1280.0) = false", "call SetBlightRect(p, r, true)", "IsPointBlighted(1280.0, 1280.0) = true",
				"IsPointBlighted(2048.0, 1280.0) = false", "call SetBlightLoc(p, Location(2560.0, 2560.0), 200.0, true)",
				"IsPointBlighted(2560.0, 2560.0) = true", "call SetBlightRect(p, r, false)", "---",
				"IsPointBlighted(1280.0, 1280.0) = false", "IsPointBlighted(2560.0, 2560.0) = true");
	}

	/** Every kind of thing the menus store in a table is the same one when it is loaded, under its own type. */
	@Test
	void thingsInATable() throws IOException {
		final String[][] kinds = { { "Trigger", "trigger", "CreateTrigger()" }, { "Force", "force", "CreateForce()" },
				{ "Location", "location", "Location(1.0, 2.0)" }, { "Region", "region", "CreateRegion()" },
				{ "Dialog", "dialog", "DialogCreate()" }, { "Quest", "quest", "CreateQuest()" },
				{ "UnitPool", "unitpool", "CreateUnitPool()" }, { "ItemPool", "itempool", "CreateItemPool()" },
				{ "Leaderboard", "leaderboard", "CreateLeaderboard()" }, { "Multiboard", "multiboard", "CreateMultiboard()" },
				{ "FogModifier", "fogmodifier", "CreateFogModifierRadiusLoc(p, ConvertFogState(4), Location(900.0, 900.0), 300.0, false, false)" },
				{ "Rect", "rect", "Rect(1.0, 1.0, 9.0, 9.0)" }, { "Group", "group", "CreateGroup()" },
				{ "Timer", "timer", "CreateTimer()" },
				{ "Destructable", "destructable", "CreateDeadDestructable('xt01', 1500.0, 1500.0, 0.0, 1.0, 0)" } };
		final StringBuilder variables = new StringBuilder(", hashtable h");
		final List<String> lines = new ArrayList<>(Arrays.asList("set p = Player(0)", "set h = InitHashtable()"));
		final List<String> later = new ArrayList<>(Arrays.asList("---"));
		final List<String> loads = new ArrayList<>();
		for (int i = 0; i < kinds.length; i++) {
			final String thing = "t" + i;
			final String load = "Load" + kinds[i][0] + "Handle";
			variables.append(", ").append(kinds[i][1]).append(' ').append(thing);
			loads.add(kinds[i][1] + ": " + load);
			lines.add("set " + thing + " = " + kinds[i][2]);
			lines.add(thing + " == null = false");
			lines.add("Save" + kinds[i][0] + "Handle(h, 5, " + i + ", " + thing + ") = true");
			lines.add(load + "(h, 5, " + i + ") == " + thing + " = true");
			lines.add(load + "(h, 6, " + i + ") == null = true");
			later.add(load + "(h, 5, " + i + ") == " + thing + " = true");
			later.add("HaveSavedHandle(h, 5, " + i + ") = true");
		}
		lines.addAll(later);
		answers(variables.toString()).giving(loads.toArray(new String[0])).assertAnswers(lines.toArray(new String[0]));
	}

	@Test
	void poolsTreesAndSight() throws IOException {
		answers(", unitpool pool, destructable t, fogmodifier fog, location a").assertAnswers("set p = Player(0)",
				"set pool = CreateUnitPool()", "call UnitPoolAddUnitType(pool, 'x001', 1.0)", "set u = PlaceRandomUnit(pool, p, 900.0, 900.0, 0.0)",
				"GetUnitTypeId(u) = " + (('x' << 24) | ('0' << 16) | ('0' << 8) | '1'), "call UnitPoolRemoveUnitType(pool, 'x001')",
				"PlaceRandomUnit(pool, p, 900.0, 900.0, 0.0) == null = true",
				"set t = CreateDeadDestructable('xt01', 2000.0, 2100.0, 0.0, 1.0, 0)", "GetDestructableLife(t) = 0.000",
				"GetDestructableY(t) = 2100.000", "call DestructableRestoreLife(t, 30.0, false)", "GetDestructableLife(t) = 30.000",
				"set a = Location(3000.0, 3000.0)", "set fog = CreateFogModifierRadiusLoc(p, ConvertFogState(4), a, 400.0, true, false)",
				"call FogModifierStart(fog)", "===", "IsVisibleToPlayer(3000.0, 3000.0, p) = true", "GetDestructableLife(t) = 30.000");
	}

	/** The kinds the menus name: good or bad, of magic or not, ended by time, auras, dispelled by themselves. */
	@Test
	void buffsOfAKind() throws IOException {
		answers("").describedSpells().units(OldSaveWorld.UNITS.substring(OldSaveWorld.UNITS.indexOf("[x002]"))).assertAnswers("set p = Player(0)",
				"set u = CreateUnit(p, 'x003', 900.0, 900.0, 0.0)", "set v = CreateUnit(p, 'x001', 1000.0, 900.0, 0.0)",
				"IssueTargetOrder(u, \"bloodlust\", v) = true", "UnitCountBuffsEx(v, true, true, false, false, true, true, false) = 0", "===",
				"UnitCountBuffsEx(v, true, true, false, false, true, true, false) = 1",
				"UnitHasBuffsEx(v, true, false, true, false, false, false, false) = true",
				"UnitHasBuffsEx(v, false, true, true, true, false, false, false) = false",
				"call UnitRemoveBuffsEx(v, false, true, false, false, true, true, false)",
				"UnitCountBuffsEx(v, true, true, false, false, true, true, false) = 1",
				"call UnitRemoveBuffsEx(v, true, false, true, false, false, false, false)",
				"UnitCountBuffsEx(v, true, true, false, false, true, true, false) = 0");
	}
}
