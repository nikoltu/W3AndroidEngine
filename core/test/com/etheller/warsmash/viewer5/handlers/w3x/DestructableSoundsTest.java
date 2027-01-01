package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.viewer5.AudioContext;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.sound.KeyedSounds;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;

/** The sounds the data gives a destructable: one while it stands and one when it falls. */
class DestructableSoundsTest extends WorldFrameRig {
	private final List<String> played = new ArrayList<>();
	private final Element type = new Element("LTlt", new DataTable(null));
	private MdxModel model;

	/** Says which label was asked for, and has no files for any. */
	private final class Sounds extends KeyedSounds {
		private Sounds() {
			super(null, null);
		}

		@Override
		public UnitSound getSound(final String key) {
			DestructableSoundsTest.this.played.add(key);
			return new UnitSound(null, 0, 0, 0, 0, 0, 0, false);
		}
	}

	@BeforeEach
	void sounds() throws Exception {
		final MdlxModel file = new MdlxModel();
		file.getSequences().add(sequence("Stand", 0));
		file.getSequences().add(sequence("Death", 2000));
		this.model = build(file);
		final CPlayerFogOfWar fog = this.map.simulation.getPlayer(0).getFogOfWar();
		fog.setFogStateRadius(this.map.simulation.getPathingGrid(), 100, 100, 1000, CFogState.VISIBLE);
		TestObjects.set(this.map, "observerFogOfWar", fog);
		if (this.map.getDynamicShadowManager() == null) {
			TestObjects.set(this.map, "dynamicShadowManager", TestObjects.allocate(DynamicShadowManager.class));
		}
		this.map.worldScene.audioContext = TestObjects.allocate(AudioContext.class);
		TestObjects.set(this.map, "fastForwardTarget", -1);
		this.map.uiSounds = new Sounds();
		this.type.setField("deathSnd", "Crash");
	}

	private void tick(final int tick) {
		TestObjects.set(this.map.simulation, "gameTurnTick", tick);
	}

	private RenderDestructable standing() {
		final CDestructable simulated = TestObjects.allocate(CDestructable.class);
		TestObjects.set(simulated, "life", 50f);
		TestObjects.set(simulated, "maxLifeOverride", 50f);
		return new RenderDestructable(this.map, this.model, this.model, this.type, new float[] { 100, 100, 0 },
				new float[] { 1, 1, 1 }, 0, 1, 0, 0, 100, null, simulated, 0);
	}

	private void falls(final RenderDestructable shown) {
		TestObjects.set(shown.getSimulationDestructable(), "life", 0f);
		shown.updateAnimations(this.map);
	}

	private void frameAt(final int tick) {
		tick(tick);
		this.map.getWorldSounds().update(0.05f, 0.05f);
	}

	@Test
	void oneThatFallsInSightIsHeardOnce() {
		tick(100);
		final RenderDestructable shown = standing();
		frameAt(200);
		tick(201);
		falls(shown);
		shown.updateAnimations(this.map);
		assertEquals(List.of("Crash"), this.played);
	}

	@Test
	void oneThatFellBeforeTheGameWasLoadedOrIsMadeDeadIsNotHeard() {
		tick(100);
		final RenderDestructable shown = standing();
		frameAt(100);
		tick(5000);
		falls(shown);
		frameAt(5000);
		tick(5001);
		falls(standing());
		this.type.setField("deathSnd", "_");
		final RenderDestructable silent = standing();
		frameAt(5030);
		falls(silent);
		assertEquals(List.of(), this.played);
	}

	@Test
	void itsLastingSoundEndsWhenItFallsOrIsRemoved() {
		this.type.setField("loopSound", "Hum");
		tick(100);
		final RenderDestructable shown = standing();
		assertTrue(shown.isSoundSource());
		final WorldSounds sounds = this.map.getWorldSounds();
		final List<?> sources = (List<?>) TestObjects.get(sounds, "doodads");
		assertEquals(1, sources.size());
		falls(shown);
		assertFalse(shown.isSoundSource());
		shown.release(this.map);
		assertEquals(0, sources.size());
	}
}
