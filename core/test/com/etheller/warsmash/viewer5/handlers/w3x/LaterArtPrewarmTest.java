package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.TreeSet;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.datasources.LayeredDataSource;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.w3x.objectdata.Warcraft3MapRuntimeObjectData;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.units.StandardObjectData;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityDataUI;

/** The models a fight shows for the first time are known before it: those of the units, of what they cast and burn with. */
class LaterArtPrewarmTest {
	@TempDir
	File temp;
	private final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
	private final MapViewerArtPrewarm prewarm = new MapViewerArtPrewarm();

	@BeforeEach
	void gameData() throws Exception {
		write("UI/WorldEditGameStrings.txt", "[WorldEditStrings]\r\n");
		write("Units/UnitUI.slk", slk("unitUIID,name", "work,work", "Hero,hero", "bear,bear", "tent,tent", "late,late"));
		write("Units/UnitData.slk", slk("unitID,race", "work,orc", "Hero,orc", "bear,orc", "tent,undead", "late,orc"));
		write("Units/UnitBalance.slk", slk("unitBalanceID,isbldg", "work,0", "Hero,0", "bear,0", "tent,1", "late,0"));
		write("Units/UnitAbilities.slk", slk("unitAbilID,abilList,heroAbilList", "work,_,_", "Hero,_,Acal", "bear,_,_", "tent,_,_",
				"late,Abit,_"));
		write("Units/UnitSkin.txt", "[bear]\r\nMissileart=claw.mdl\r\n[work]\r\nBuilds=tent\r\n");
		write("Units/AbilitySkin.txt", "[AHer]\r\nCasterart=levelup.mdl\r\n[Acal]\r\nCasterart=call.mdl\r\n"
				+ "[Abit]\r\nMissileart=bite.mdl\r\n[Bcal]\r\nTargetart=called.mdl\r\n[Xcal]\r\nEffectart=ground.mdl\r\n"
				+ "[Xfus]\r\nTargetart=small.mdl\r\n[Xful]\r\nTargetart=large.mdl\r\n[Xfos]\r\nTargetart=orcfire.mdl\r\n");
		write("Units/AbilityData.slk", slk("alias,code,levels,UnitID1,UnitID2,BuffID1,EfctID1", "AHer,AHer,1,_,_,_,_",
				"Acal,Acal,2,bear,bear,Bcal,Xcal", "Abit,Abit,1,_,_,_,_"));
		write("Units/AbilityBuffData.slk", slk("alias,code", "Bcal,Bcal", "Xcal,Xcal", "Xfus,Xfus", "Xful,Xful",
				"Xfos,Xfos"));
		write("Units/AbilityMetaData.slk", slk("ID,field,slk,index,type", "aart,Art,Profile,0,icon"));
		final DataSource files = new FolderDataSource(this.temp.toPath());
		final StandardObjectData data = new StandardObjectData(files, GraphicsSet.CLASSIC);
		final GameUI gameUI = TestObjects.allocate(GameUI.class);
		final DataTable skins = new DataTable(StringBundle.EMPTY);
		final Element skin = new Element("Default", skins);
		skin.setField("CommandButtonDisabledArtPath", "Disabled\\");
		TestObjects.set(gameUI, "skin", skin);
		TestObjects.set(gameUI, "skinData", skins);
		final Warcraft3MapRuntimeObjectData all = new Warcraft3MapRuntimeObjectData(data.getStandardUnits(),
				new DataTable(StringBundle.EMPTY), new DataTable(StringBundle.EMPTY), new DataTable(StringBundle.EMPTY),
				data.getStandardAbilities(), data.getStandardAbilityBuffs(), new DataTable(StringBundle.EMPTY), null, null);
		TestObjects.set(this.viewer, "allObjectData", all);
		TestObjects.set(this.viewer, "abilityDataUI", new AbilityDataUI(all, gameUI, null));
	}

	private void write(final String path, final String text) throws Exception {
		final File file = new File(this.temp, path);
		Files.createDirectories(file.getParentFile().toPath());
		Files.write(file.toPath(), text.getBytes(StandardCharsets.UTF_8));
	}

	private static String slk(final String... rows) {
		final StringBuilder text = new StringBuilder("ID;PWXL;N;E\r\nB;X" + rows[0].split(",").length + ";Y" + rows.length
				+ ";D0\r\n");
		for (int y = 0; y < rows.length; y++) {
			final String[] cells = rows[y].split(",");
			for (int x = 0; x < cells.length; x++) {
				text.append("C;X").append(x + 1).append(";Y").append(y + 1).append(";K\"").append(cells[x]).append("\"\r\n");
			}
		}
		return text.append("E\r\n").toString();
	}

	private void lookAtAll() throws Exception {
		final Method look = MapViewerArtPrewarm.class.getDeclaredMethod("lookAtNextType", War3MapViewer.class);
		look.setAccessible(true);
		while (!((Collection<?>) TestObjects.get(this.prewarm, "otherTypes")).isEmpty()) {
			look.invoke(this.prewarm, this.viewer);
		}
	}

	private List<String> queued(final String name) {
		final TreeSet<String> all = new TreeSet<>();
		for (final Object one : (Collection<?>) TestObjects.get(this.prewarm, name)) {
			all.add(one.toString());
		}
		return new ArrayList<>(all);
	}

	private void comes(final String type) {
		this.prewarm.addType(War3ID.fromString(type));
	}

	@Test
	void aHeroBringsItsLevelsItsBuffsAndWhatItSummons() throws Exception {
		comes("Hero");
		lookAtAll();
		assertEquals(Collections.singletonList("call.mdl"), queued("effects"));
		assertEquals(Collections.singletonList("claw.mdl"), queued("missiles"), "of the bear");
		assertEquals(Arrays.asList("called.mdl", "ground.mdl", "levelup.mdl"), queued("laterEffects"));
		assertEquals(Collections.singletonList("bear"), queued("summoned"));
	}

	@Test
	void aWorkerOfThePlayerBringsTheModelsOfItsBuildings() throws Exception {
		comes("work");
		lookAtAll();
		assertEquals(Collections.emptyList(), queued("summoned"), "of another player");
		final Collection<War3ID> own = new java.util.ArrayDeque<>(Collections.singletonList(War3ID.fromString("work")));
		TestObjects.set(this.prewarm, "ownTypes", own);
		final Method look = MapViewerArtPrewarm.class.getDeclaredMethod("lookAtNextType", War3MapViewer.class);
		look.setAccessible(true);
		look.invoke(this.prewarm, this.viewer);
		assertEquals(Collections.singletonList("tent"), queued("summoned"));
	}

	@Test
	void aBuildingBringsTheFireOfItsRace() throws Exception {
		comes("tent");
		lookAtAll();
		assertEquals(Arrays.asList("large.mdl", "small.mdl"), queued("laterEffects"));
	}

	@Test
	void aTypeThatComesLaterIsLookedAtToo() throws Exception {
		comes("tent");
		lookAtAll();
		TestObjects.set(this.prewarm, "done", true);
		comes("late");
		assertFalse((Boolean) TestObjects.get(this.prewarm, "done"));
		lookAtAll();
		assertEquals(Collections.singletonList("bite.mdl"), queued("missiles"));
	}

	@Test
	void theHdGraphicsHaveTheSummonedModelsToo() throws Exception {
		final LayeredDataSource data = TestObjects.allocate(LayeredDataSource.class);
		TestObjects.set(data, "graphics", GraphicsSet.REFORGED);
		TestObjects.set(this.viewer, "gameDataSource", data);
		comes("Hero");
		lookAtAll();
		assertEquals(Collections.singletonList("bear"), queued("summoned"));
		assertEquals(3, queued("laterEffects").size());
	}

	@Test
	void theHdGraphicsPrepareAsMuchAsTheDeviceHasRoomFor() {
		final long mb = 1L << 20;
		assertEquals(4 * mb, MapViewerArtPrewarm.laterBudget(false, 128 * mb));
		assertEquals(64 * mb, MapViewerArtPrewarm.laterBudget(true, 128 * mb));
		assertEquals(8 * mb, MapViewerArtPrewarm.laterBudget(true, 16 * mb));
		assertEquals(4 * mb, MapViewerArtPrewarm.laterBudget(true, 2 * mb));
	}

	@Test
	void nothingIsPreparedAnyMoreOnceTheMemoryRanLow() {
		comes("Hero");
		this.prewarm.stop();
		comes("late");
		assertTrue((Boolean) TestObjects.get(this.prewarm, "done"));
		assertEquals(Collections.emptyList(), queued("otherTypes"));
	}
}
