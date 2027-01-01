package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.util.JassParseCache;
import com.etheller.warsmash.parsers.jass.Jass2;
import com.etheller.warsmash.parsers.w3x.War3Map;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.MapScriptAhead;

/** The script of the map a launcher starts is compiled beside the building of the menu, and not again after it. */
class MapScriptAheadTest {
	private MadeUpData data;

	@BeforeEach
	void setUp() throws Exception {
		JassParseCache.takeCompiled("none");
		this.data = LargeGame.full().make();
		this.data.put("Scripts\\Blizzard.j", MadeUpData.bytes("globals\n    trigger bj_kept = null\nendglobals\n"));
	}

	@AfterEach
	void tearDown() {
		JassParseCache.takeCompiled("none");
	}

	private static void await(final MapScriptAhead ahead, final String map) throws Exception {
		final Method method = MapScriptAhead.class.getDeclaredMethod("await", String.class);
		method.setAccessible(true);
		method.invoke(ahead, map);
	}

	private Object compiled() throws Exception {
		final java.lang.reflect.Field field = JassParseCache.class.getDeclaredField("compiled");
		field.setAccessible(true);
		final Object kept = ((java.lang.ref.SoftReference<?>) field.get(null)).get();
		return kept == null ? null : TestObjects.get(kept, "scripts");
	}

	private void config() throws Exception {
		final War3Map map = War3MapViewer.beginLoadingMap(this.data, MadeUpData.MAP);
		try (Jass2.ConfigEnvironment config = Jass2.loadConfig(map, null, null, null,
				new War3MapConfig(WarsmashConstants.MAX_PLAYERS), WarsmashConstants.JASS_FILE_LIST)) {
			assertNull(config.getScriptError());
		}
		finally {
			map.close();
		}
	}

	@Test
	void theStartTakesWhatWasCompiled() throws Exception {
		await(MapScriptAhead.start(this.data, MadeUpData.MAP), MadeUpData.MAP);
		final Object compiled = compiled();
		assertNotNull(compiled);
		config();
		assertTrue(compiled == compiled(), "compiled again");
	}

	/** The start itself tells the player what is wrong with the map. */
	@Test
	void aMapThatDoesNotReadIsLeftToTheStart() throws Exception {
		await(MapScriptAhead.start(this.data, "Maps\\none.w3x"), "Maps\\none.w3x");
		assertNull(compiled());
		assertEquals(0, this.data.reads);
	}
}
