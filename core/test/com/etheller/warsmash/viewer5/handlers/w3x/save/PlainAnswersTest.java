package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.IOException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameCache;

/** What the natives that only reckon and convert, and those that keep values for the script, answer. */
class PlainAnswersTest {
	@BeforeEach
	void memoryDisk() {
		CGameCache.setDisk(new CGameCache.Disk() {
			@Override
			public byte[] read() {
				return null;
			}

			@Override
			public boolean write(final byte[] bytes) {
				return true;
			}
		});
		CGameCache.reloadAllFromDisk();
	}

	@AfterEach
	void profileDisk() {
		CGameCache.dropUnsaved();
		CGameCache.setDisk(null);
	}

	@Test
	void numbers() throws IOException {
		new ScriptAnswers("").assertAnswers("---", "Pow(2.0, 10.0) = 1024.000", "Pow(0.0, 0.0) = 1.000",
				"Deg2Rad(180.0) = 3.142", "Rad2Deg(3.14159) = 180.000", "Tan(0.785398) = 1.000",
				"Asin(1.0) = 1.571", "Acos(0.0) = 1.571", "Atan(1.0) = 0.785", "Atan2(1.0, -1.0) = 2.356",
				"Atan2(0.0, 0.0) = 0.000", "Asin(2.0) = 0.000", "Acos(2.0) = 0.000", "MathRound(2.5) = 3",
				"MathRound(-2.6) = -3", "MathRound(2.4) = 2", "BlzBitOr(12, 10) = 14", "BlzBitAnd(12, 10) = 8",
				"BlzBitXor(12, 10) = 6", "BlzBitXor(-1, 0) = -1", "BlzConvertColor(255, 1, 2, 3) = -16711165",
				"BitOr(12, 10) = 14", "BitXor(12, 10) = 6", "BitShiftL(3, 4) = 48", "BitShiftR(48, 4) = 3",
				"JNI2R(1065353216) = 1.000", "JNR2I(1.0) = 1065353216");
	}

	@Test
	void texts() throws IOException {
		new ScriptAnswers("").assertAnswers("---", "OrderId(\"smart\") = 851971", "OrderId(\"nothing of the kind\") = 0",
				"OrderId2String(851971) = \"smart\"", "UnitId(\"nobody\") = 0", "JNStringLength(\"abc\") = 3",
				"JNStringContains(\"abc\", \"bc\") = true", "JNStringContains(\"abc\", \"x\") = false",
				"JNStringPos(\"abcb\", \"b\") = 1", "JNStringPos(\"abc\", \"x\") = -1",
				"JNStringSub(\"abcdef\", 1, 3) = \"bcd\"", "JNStringCount(\"abab\", \"ab\") = 2",
				"JNStringReverse(\"abc\") = \"cba\"", "JNStringTrim(\" ab \") = \"ab\"",
				"JNStringTrimStart(\" ab \") = \"ab \"", "JNStringTrimEnd(\" ab \") = \" ab\"",
				"JNStringToBase64(\"abc\") = \"YWJj\"", "JNStringFromBase64(\"YWJj\") = \"abc\"");
	}

	@Test
	void aGameCache() throws IOException {
		new ScriptAnswers("gamecache c, unit u, unit back").giving("player: GetOwningPlayer", "unit: RestoreUnit", "integer: GetUnitTypeId").assertAnswers(
				"set c = InitGameCache(\"own\")", "set u = CreateUnit(Player(0), 'x001', 900.0, 900.0, 0.0)",
				"c == null = false", "call StoreInteger(c, \"m\", \"a\", 7)",
				"call StoreReal(c, \"m\", \"a\", 1.5)", "call StoreBoolean(c, \"m\", \"a\", true)",
				"StoreString(c, \"m\", \"a\", \"text\") = true", "StoreUnit(c, \"m\", \"a\", u) = true",
				"StoreUnit(c, \"m\", \"b\", null) = false", "call StoreInteger(c, \"m\", \"gone\", 1)",
				"call StoreReal(c, \"m\", \"gone\", 1.0)", "call StoreBoolean(c, \"m\", \"gone\", true)",
				"call StoreString(c, \"m\", \"gone\", \"x\")", "call StoreUnit(c, \"m\", \"gone\", u)",
				"call FlushStoredInteger(c, \"m\", \"gone\")", "call FlushStoredReal(c, \"m\", \"gone\")",
				"call FlushStoredBoolean(c, \"m\", \"gone\")", "call FlushStoredString(c, \"m\", \"gone\")",
				"call FlushStoredUnit(c, \"m\", \"gone\")", "call StoreInteger(c, \"n\", \"a\", 7)",
				"call FlushStoredMission(c, \"n\")", "call SyncStoredInteger(c, \"m\", \"a\")",
				"set back = RestoreUnit(c, \"m\", \"a\", Player(1), 700.0, 700.0, 0.0)", "GetUnitTypeId(back) == 'x001' = true",
				"GetOwningPlayer(back) == Player(1) = true", "RestoreUnit(c, \"m\", \"b\", Player(1), 700.0, 700.0, 0.0) == null = true",
				"---", "HaveStoredInteger(c, \"m\", \"a\") = true", "HaveStoredReal(c, \"m\", \"a\") = true",
				"HaveStoredBoolean(c, \"m\", \"a\") = true", "HaveStoredString(c, \"m\", \"a\") = true",
				"HaveStoredUnit(c, \"m\", \"a\") = true", "GetStoredInteger(c, \"m\", \"a\") = 7",
				"GetStoredReal(c, \"m\", \"a\") = 1.500", "GetStoredBoolean(c, \"m\", \"a\") = true",
				"GetStoredString(c, \"m\", \"a\") = \"text\"", "HaveStoredInteger(c, \"m\", \"gone\") = false",
				"HaveStoredReal(c, \"m\", \"gone\") = false", "HaveStoredBoolean(c, \"m\", \"gone\") = false",
				"HaveStoredString(c, \"m\", \"gone\") = false", "HaveStoredUnit(c, \"m\", \"gone\") = false",
				"HaveStoredInteger(c, \"n\", \"a\") = false", "GetStoredInteger(c, \"no\", \"a\") = 0",
				"HaveStoredInteger(null, \"m\", \"a\") = false", "HaveStoredUnit(null, \"m\", \"a\") = false");
		new ScriptAnswers("gamecache c").assertAnswers("set c = InitGameCache(\"own\")",
				"call StoreInteger(c, \"m\", \"a\", 7)", "call FlushGameCache(c)", "---",
				"HaveStoredInteger(c, \"m\", \"a\") = false");
	}

	@Test
	void handlesInAHashtable() throws IOException {
		new ScriptAnswers("hashtable h, hashtable inner, unit u, item i, ability a, fogstate f, player p, widget w")
				.giving("hashtable: LoadHashtableHandle", "player: LoadPlayerHandle", "widget: LoadWidgetHandle",
						"fogstate: LoadFogStateHandle", "item: LoadItemHandle", "ability: LoadAbilityHandle").assertAnswers("set h = InitHashtable()",
						"set inner = InitHashtable()", "set u = CreateUnit(Player(0), 'x001', 900.0, 900.0, 0.0)",
						"set i = CreateItem('xi01', 1200.0, 900.0)", "set f = ConvertFogState(2)", "set p = Player(1)",
						"call UnitAddAbility(u, 'ANms')", "set a = BlzGetUnitAbility(u, 'ANms')",
						"SaveHashtableHandle(h, 1, 1, inner) = true", "SavePlayerHandle(h, 1, 2, p) = true",
						"SaveWidgetHandle(h, 1, 3, u) = true", "SaveFogStateHandle(h, 1, 4, f) = true",
						"SaveAgentHandle(h, 1, 5, i) = true", "SaveAbilityHandle(h, 1, 6, a) = true",
						"SavePlayerHandle(h, 1, 7, null) = false", "SavePlayerHandle(null, 1, 7, p) = false", "---",
						"LoadHashtableHandle(h, 1, 1) == inner = true", "LoadPlayerHandle(h, 1, 2) == p = true",
						"LoadWidgetHandle(h, 1, 3) == u = true", "LoadFogStateHandle(h, 1, 4) == f = true",
						"LoadItemHandle(h, 1, 5) == i = true", "LoadAbilityHandle(h, 1, 6) == a = true",
						"LoadPlayerHandle(h, 1, 7) == null = true", "LoadPlayerHandle(null, 1, 2) == null = true",
						"HaveSavedHandle(h, 1, 7) = false");
	}
}
