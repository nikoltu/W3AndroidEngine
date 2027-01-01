package com.etheller.warsmash.viewer5.handlers.w3x;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntFunction;

import com.etheller.warsmash.viewer5.handlers.w3x.save.OldSaveWorld;
import com.google.common.io.LittleEndianDataOutputStream;

/** Data and a map as large as the largest real ones, every name and number of them made up. */
final class LargeGame {
	private static final String[] LETTERS = { "ANms", "AHtb", "AHbz", "Ablo", "Aslo", "AHds", "AHad" };
	private static final String[] LEVEL_FIELDS = { "targs", "Cast", "Dur", "HeroDur", "Cool", "Cost", "Area", "Rng",
			"DataA", "DataB", "DataC", "DataD", "DataE", "DataF", "UnitID", "BuffID" };

	final int units;
	final int changes;
	final int doodads;
	final int corners;

	/** Units on the map when its script has run, of both players. */
	int placedUnits = 60;

	LargeGame(final int units, final int changes, final int doodads, final int corners) {
		this.units = units;
		this.changes = changes;
		this.doodads = doodads;
		this.corners = corners;
	}

	static LargeGame full() {
		return new LargeGame(5000, 3000, 20000, 193);
	}

	private static String id(final char kind, final int number) {
		final String digits = Integer.toString((36 * 36 * 36) + number, 36).toLowerCase(Locale.ROOT);
		return kind + digits.substring(digits.length() - 3);
	}

	MadeUpData make() throws IOException {
		final MadeUpData data = new MadeUpData(OldSaveWorld.MISC, script(), this.corners);
		data.ownObjects = true;
		putUnits(data);
		putAbilities(data);
		putOthers(data);
		data.putInMap("war3map.wts", strings());
		data.putInMap("war3map.w3u", changes(false));
		data.putInMap("war3map.w3a", changes(true));
		data.putInMap("war3map.doo", placed());
		return data;
	}

	private void putUnits(final MadeUpData data) {
		final int count = this.units;
		data.put("Units\\UnitData.slk", rows(count, "unitID,race,prio,threat,type,valid,deathType,death,canSleep,"
				+ "movetp,moveHeight,moveFloor,turnRate,propWin,orientInterp,formation,targType,pathTex,fatLOS,points,buffRadius",
				i -> id('u', i) + ",human,5,1,mechanical,1,3,2,1," + "foot,0,0,0.6,60,0," + (i % 5) + ",ground,_,0,100,0"));
		data.put("Units\\UnitBalance.slk", rows(count, "unitBalanceID,level,goldcost,lumbercost,goldRep,lumberRep,"
				+ "fmade,fused,bountydice,bountysides,bountyplus,stockMax,stockRegen,stockStart,HP,realHP,regenHP,"
				+ "regenType,manaN,realM,mana0,regenMana,def,defUp,realdef,defType,spd,minSpd,maxSpd,bldtm,reptm,"
				+ "sight,nsight,STR,INT,AGI,STRplus,INTplus,AGIplus,Primary,upgrades,isbldg,collision",
				i -> id('u', i) + "," + ((i % 9) + 1) + ",100,0,100,0,0,2,1,3,10,3,30,0," + (400 + (i % 300))
						+ ",600,0.25,always,0,0,0,0,2,2,2,large,270,0,0,20,20,1400,800,_,_,_,_,_,_,_,_,0," + (16 + ((i % 3) * 16))));
		data.put("Units\\UnitUI.slk", rows(count, "unitUIID,file,unitSound,tilesets,tilesetSpecific,name,unitClass,"
				+ "special,campaign,inEditor,hiddenInEditor,hostilePal,dropItems,nbrandom,nbmmIcon,useClickHelper,"
				+ "hideHeroBar,hideHeroMinimap,hideHeroDeathMsg,hideOnMinimap,blend,scale,scaleBull,maxPitch,maxRoll,"
				+ "elevPts,elevRad,fogRad,walk,run,selZ,weap1,weap2,teamColor,customTeamColor,armor,modelScale,red,"
				+ "green,blue,uberSplat,unitShadow,buildingShadow,shadowW,shadowH,shadowX,shadowY,occH",
				i -> id('u', i) + ",own\\" + id('m', i) + ",Own,*,0,name" + i + ",Unit" + i + ",0,0,1,0,_,1,_,0,0,0,0,0,0,"
						+ "0.15,1,1,10,10,0,50,0,200,200,0,_,_,-1,0,Metal,1,255,255,255,_,OwnShadow,_,120,120,50,50,0"));
		data.put("Units\\UnitWeapons.slk", rows(count, "unitWeapID,weapsOn,acquire,minRange,castpt,castbsw,launchX,"
				+ "launchY,launchZ,launchSwimZ,impactZ,impactSwimZ,weapType1,targs1,showUI1,rangeN1,RngBuff1,atkType1,"
				+ "weapTp1,cool1,mincool1,dice1,sides1,dmgplus1,dmgUp1,mindmg1,avgdmg1,maxdmg1,dmgpt1,backSw1,Farea1,"
				+ "Harea1,Qarea1,Hfact1,Qfact1,splashTargs1,targCount1,damageLoss1,spillDist1,spillRadius1",
				i -> id('u', i) + ",1,600,0,0.3,0.5,0,0,60,0,60,0,_,ground\"\"structure,1,90,250,normal,normal,1.4,0,1,3,"
						+ (10 + (i % 40)) + ",0,0,0,0,0.4,0.4,0,0,0,0,0,_,1,0,0,0"));
		data.put("Units\\UnitAbilities.slk", rows(count, "unitAbilID,auto,abilList,heroAbilList",
				i -> id('u', i) + ",_," + id('A', i % 1200) + ",_"));
		final String[] races = { "Campaign", "Human", "Neutral", "NightElf", "Orc", "Undead" };
		for (int r = 0; r < races.length; r++) {
			final StringBuilder functions = new StringBuilder("// made up\r\n");
			final StringBuilder texts = new StringBuilder();
			for (int i = r; i < count; i += races.length) {
				functions.append('[').append(id('u', i)).append("]\r\nArt=ReplaceableTextures\\CommandButtons\\BTN").append(i)
						.append(".blp\r\nButtonpos=").append(i % 4).append(",0\r\nMissileart=own\\missile.mdl\r\nMissilespeed=900\r\n"
								+ "Missilearc=0.15\r\nSpecialart=own\\special.mdl\r\nRequires=\r\nTrains=").append(id('u', (i + 7) % count))
						.append(',').append(id('u', (i + 8) % count)).append("\r\nCasterUpgradeart=\r\nScoreScreenIcon=UI\\own")
						.append(i).append(".blp\r\nanimProps=\r\nAttachmentanimprops=\r\n\r\n");
				texts.append('[').append(id('u', i)).append("]\r\nName=Made Up ").append(i).append("\r\nTip=Train the Made Up ")
						.append(i).append("\r\nUbertip=\"A unit that nobody has ever seen, with number ").append(i)
						.append(" of a long list. |n|nAttacks land units.\"\r\nHotkey=A\r\nEditorSuffix= (made)\r\nDescription=")
						.append("Nothing to tell.\r\n\r\n");
			}
			data.put("Units\\" + races[r] + "UnitFunc.txt", MadeUpData.bytes(functions.toString()));
			data.put("Units\\" + races[r] + "UnitStrings.txt", MadeUpData.bytes(texts.toString()));
		}
		data.put("Units\\UnitMetaData.slk", rows(300, "ID,field,slk,index,repeat,data,appendIndex,category,displayName,sort,type", i -> {
			final String[] known = { "unam,Name,Profile,0", "uhpm,HP,UnitBalance,-1", "umvs,spd,UnitBalance,-1",
					"ua1b,dmgplus1,UnitWeapons,-1", "umdl,file,UnitUI,-1", "utub,Ubertip,Profile,0", "ugol,goldcost,UnitBalance,-1",
					"uabi,abilList,UnitAbilities,-1", "usca,modelScale,UnitUI,-1", "ucol,collision,UnitBalance,-1" };
			return (i < known.length ? known[i] : id('x', i) + ",field" + i + ",UnitData,-1") + ",0,0,_,text,name,a,string";
		}));
	}

	private static void putAbilities(final MadeUpData data) {
		final int count = 1200;
		final StringBuilder columns = new StringBuilder("alias,code,comments,version,useInEditor,hero,item,sort,race,"
				+ "checkDep,levels,reqLevel,levelSkip,priority");
		for (int level = 1; level <= 4; level++) {
			for (final String field : LEVEL_FIELDS) {
				columns.append(',').append(field).append(level);
			}
		}
		data.put("Units\\AbilityData.slk", rows(count + LETTERS.length, columns.toString(), i -> {
			final StringBuilder row = new StringBuilder();
			final String code = LETTERS[i % LETTERS.length];
			row.append(i < LETTERS.length ? code : id('A', i - LETTERS.length)).append(',').append(code)
					.append(",made,1,1,0,0,a,human,1,3,1,0,1");
			for (int level = 1; level <= 4; level++) {
				row.append(",ground,0,10,5,").append(6 + level).append(",75,200,").append(500 + (100 * level))
						.append(',').append(10 * level).append(",1,1,1,1,1,_,Bblo");
			}
			return row.toString();
		}));
		final StringBuilder functions = new StringBuilder();
		final StringBuilder texts = new StringBuilder();
		for (int i = 0; i < count; i++) {
			functions.append('[').append(id('A', i)).append("]\r\nArt=ReplaceableTextures\\CommandButtons\\BTNA").append(i)
					.append(".blp\r\nButtonpos=0,2\r\nTargetArt=own\\target.mdl\r\nTargetattach=overhead\r\nCasterArt=own\\caster.mdl\r\n")
					.append("Missileart=own\\missile.mdl\r\nMissilespeed=900\r\nOrder=thunderbolt\r\nAnimnames=spell,throw\r\n\r\n");
			texts.append('[').append(id('A', i)).append("]\r\nName=Made Spell ").append(i).append("\r\nTip=First,Second,Third\r\n")
					.append("Ubertip=\"Hurls a made up thing for <").append(id('A', i)).append(",DataA1> damage.\",\"More\",\"Most\"\r\n")
					.append("Researchtip=Learn it\r\nResearchubertip=\"At length, level by level.\"\r\nHotkey=T\r\n\r\n");
		}
		data.put("Units\\CommonAbilityFunc.txt", MadeUpData.bytes(functions.toString()));
		data.put("Units\\CommonAbilityStrings.txt", MadeUpData.bytes(texts.toString()));
		data.put("Units\\AbilityMetaData.slk", rows(400, "ID,field,slk,index,repeat,data,appendIndex,category,displayName,sort,type", i -> {
			final String[] known = { "anam,Name,Profile,0,0,0,_", "aub1,Ubertip,Profile,0,4,0,_", "acdn,Cool,AbilityData,-1,4,0,_",
					"amcs,Cost,AbilityData,-1,4,0,_", "aran,Rng,AbilityData,-1,4,0,_", "alev,levels,AbilityData,-1,0,0,_",
					"Htb1,Data,AbilityData,-1,4,1,_" };
			return (i < known.length ? known[i] : id('y', i) + ",field" + i + ",AbilityData,-1,4,0,_") + ",data,name,a,unreal";
		}));
	}

	private static void putOthers(final MadeUpData data) {
		data.put("Units\\DestructableData.slk", rows(300, "DestructableID,category,tilesets,file,lightweight,fatLOS,texID,"
				+ "texFile,comment,name,buildTime,goldRep,HP,targType,armor,cliffHeight,flyH,fixedRot,numVar,minScale,maxScale,"
				+ "pathTex,pathTexDeath,walkable,selSize,radius,fogRadius,fogVis,deathSnd,shadow,colorR,colorG,colorB,occH",
				i -> id('t', i) + ",D,*,own\\tree" + i + ",1,0,-1,_,made,Tree " + i + ",1,1,50,tree,Wood,0,0,-1,1,0.8,1.2,"
						+ "own\\four.tga,_,0,0,50,0,0,_,_,255,255,255,0"));
		data.put("Doodads\\Doodads.slk", rows(600, "doodID,category,tilesets,file,comment,name,doodClass,soundLoop,selSize,"
				+ "defScale,minScale,maxScale,maxPitch,maxRoll,visRadius,walkable,numVar,floats,shadow,showInFog,animInFog,"
				+ "fixedRot,pathTex", i -> id('d', i) + ",E,*,own\\rock" + i + ",made,Rock " + i + ",a,_,0,1,0.8,1.2,0,0,50,0,1,0,0,1,1,-1,_"));
		data.put("Units\\ItemData.slk", rows(500, "itemID,comment,class,Level,oldLevel,abilList,cooldownID,ignoreCD,uses,prio,"
				+ "stockMax,goldcost,lumbercost,HP,droppable,perishable,sellable,file,scale,colorR,colorG,colorB",
				i -> id('i', i) + ",made,Permanent,1,1," + id('A', i) + ",_,0,0,1,1,100,0,75,1,0,1,own\\ring.mdl,1,255,255,255"));
		final StringBuilder items = new StringBuilder();
		for (int i = 0; i < 500; i++) {
			items.append('[').append(id('i', i)).append("]\r\nName=Made Thing ").append(i)
					.append("\r\nTip=Buy it\r\nUbertip=\"Does something.\"\r\nDescription=A thing.\r\n\r\n");
		}
		data.put("Units\\ItemStrings.txt", MadeUpData.bytes(items.toString()));
	}

	/** Rows of a table as the game's own are written: cells that say only what changed from the one before. */
	private static byte[] rows(final int count, final String columns, final IntFunction<String> row) {
		final StringBuilder text = new StringBuilder("ID;PWXL;N;E\r\nB;X")
				.append(columns.split(",").length).append(";Y").append(count + 1).append(";D0\r\n");
		append(text, columns, 1);
		for (int i = 0; i < count; i++) {
			append(text, row.apply(i), i + 2);
		}
		return MadeUpData.bytes(text.append("E\r\n").toString());
	}

	private static void append(final StringBuilder text, final String row, final int y) {
		final String[] cells = row.split(",");
		for (int x = 0; x < cells.length; x++) {
			final char first = cells[x].charAt(0);
			final boolean number = ((first >= '0') && (first <= '9')) || ((first == '-') && (cells[x].length() > 1));
			text.append("C;X").append(x + 1);
			if (x == 0) {
				text.append(";Y").append(y);
			}
			text.append(number ? ";K" : ";K\"").append(cells[x].replace("\"\"", ",")).append(number ? "\r\n" : "\"\r\n");
		}
	}

	private byte[] strings() {
		final StringBuilder text = new StringBuilder();
		for (int i = 0; i < (this.changes * 2); i++) {
			text.append("STRING ").append(i).append("\r\n// made\r\n{\r\nA text of the map with the number ").append(i)
					.append(", long enough to be a tooltip that tells what a thing does and what it costs.\r\n}\r\n\r\n");
		}
		return text.toString().getBytes(StandardCharsets.UTF_8);
	}

	private interface Writing {
		void to(LittleEndianDataOutputStream out) throws IOException;
	}

	private static byte[] file(final Writing writing) throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (LittleEndianDataOutputStream out = new LittleEndianDataOutputStream(bytes)) {
			writing.to(out);
		}
		return bytes.toByteArray();
	}

	private static void number(final LittleEndianDataOutputStream out, final boolean levels, final String field, final int level,
			final int pointer, final int value) throws IOException {
		out.write(MadeUpData.bytes(field));
		out.writeInt(0);
		if (levels) {
			out.writeInt(level);
			out.writeInt(pointer);
		}
		out.writeInt(value);
		out.writeInt(0);
	}

	private static void text(final LittleEndianDataOutputStream out, final boolean levels, final String field, final int level,
			final String value) throws IOException {
		out.write(MadeUpData.bytes(field));
		out.writeInt(3);
		if (levels) {
			out.writeInt(level);
			out.writeInt(0);
		}
		out.write(MadeUpData.bytes(value));
		out.write(0);
		out.writeInt(0);
	}

	/** Half of the changed objects are units, half abilities; two thirds of each are new types. */
	private byte[] changes(final boolean abilities) throws IOException {
		final int count = this.changes / 2;
		return file(out -> {
			out.writeInt(2);
			for (int table = 0; table < 2; table++) {
				final int from = table == 0 ? 0 : count / 3;
				final int to = table == 0 ? count / 3 : count;
				out.writeInt(to - from);
				for (int i = from; i < to; i++) {
					out.write(MadeUpData.bytes(id(abilities ? 'A' : 'u', i % (abilities ? 1200 : this.units))));
					out.write(table == 0 ? new byte[4] : MadeUpData.bytes(id(abilities ? 'B' : 'v', i)));
					if (abilities) {
						out.writeInt(14);
						text(out, true, "anam", 0, "TRIGSTR_" + (this.changes + i));
						number(out, true, "alev", 0, 0, 4);
						for (int level = 1; level <= 4; level++) {
							number(out, true, "acdn", level, 0, 5 + level);
							number(out, true, "amcs", level, 0, 50 + level);
							text(out, true, "aub1", level, "TRIGSTR_" + (this.changes + i));
						}
					}
					else {
						out.writeInt(7);
						text(out, false, "unam", 0, "TRIGSTR_" + i);
						text(out, false, "utub", 0, "TRIGSTR_" + i);
						number(out, false, "uhpm", 0, 0, 500 + i);
						number(out, false, "umvs", 0, 0, 250);
						number(out, false, "ua1b", 0, 0, 12);
						number(out, false, "ugol", 0, 0, 120);
						text(out, false, "uabi", 0, id('A', i % 1200) + "," + id('A', (i + 1) % 1200));
					}
				}
			}
		});
	}

	private byte[] placed() throws IOException {
		final int side = (this.corners - 1) * 128;
		return file(out -> {
			out.write(MadeUpData.bytes("W3do"));
			out.writeInt(8);
			out.writeInt(11);
			out.writeInt(this.doodads);
			for (int i = 0; i < this.doodads; i++) {
				out.write(MadeUpData.bytes((i % 3) == 0 ? id('d', i % 600) : id('t', i % 300)));
				out.writeInt(0);
				out.writeFloat(((i * 7919L) % (side / 64)) * 64f);
				out.writeFloat(((i * 104729L) % (side / 64)) * 64f);
				out.writeFloat(0);
				out.writeFloat(4.7f);
				for (int axis = 0; axis < 3; axis++) {
					out.writeFloat(0.8f + ((i % 5) * 0.1f));
				}
				out.write(2);
				out.write(100);
				out.writeInt(-1);
				out.writeInt(0);
				out.writeInt(i);
			}
			out.writeInt(0);
			out.writeInt(0);
		});
	}

	private String script() throws IOException {
		final String small = new String(
				Files.readAllBytes(Paths.get("test/com/etheller/warsmash/viewer5/handlers/w3x/long-drawn-game.j")),
				StandardCharsets.UTF_8);
		final StringBuilder text = new StringBuilder(small.substring(0, small.indexOf("globals")));
		text.append("globals\n");
		for (int i = 0; i < 2000; i++) {
			text.append("    integer made_").append(i).append(" = ").append(i).append('\n');
		}
		text.append("endglobals\n");
		final List<String> calls = new ArrayList<>();
		for (int i = 0; i < 4000; i++) {
			final int global = i % 2000;
			text.append("function Made_").append(i).append(" takes nothing returns nothing\n    local integer i = 0\n    loop\n")
					.append("        exitwhen i > 3\n        set made_").append(global).append(" = made_").append(global)
					.append(" + i * 2\n        set i = i + 1\n    endloop\n    if made_").append(global)
					.append(" > 1000000 then\n        set made_").append(global).append(" = 0\n    endif\nendfunction\n");
			if ((i % 100) == 0) {
				calls.add("    call Made_" + i + "()\n");
			}
		}
		text.append("function main takes nothing returns nothing\n");
		calls.forEach(text::append);
		for (int i = 0; i < this.placedUnits; i++) {
			text.append("    call CreateUnit(Player(").append(i % 2).append("), '").append(id((i % 2) == 0 ? 'u' : 'v', (i % 2) == 0 ? i * 11 : 600 + i))
					.append("', ").append(1500 + ((i % 10) * 150)).append(".0, ").append(1500 + ((i / 10) * 150)).append(".0, 0.0)\n");
		}
		return text.append("endfunction\n").toString();
	}
}
