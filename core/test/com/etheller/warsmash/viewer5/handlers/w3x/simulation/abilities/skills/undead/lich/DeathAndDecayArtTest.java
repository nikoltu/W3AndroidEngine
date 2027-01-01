package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.lich;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.AreaSpellGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.NoRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentModel;

/** A Death and Decay shows the art of its effect object in waves over the whole area, and sounds as it does. */
class DeathAndDecayArtTest {
	private static final float AREA = 600;

	private final AreaSpellGame world = new AreaSpellGame();
	private final List<float[]> patches = new ArrayList<>();
	private final List<War3ID> art = new ArrayList<>();
	private int removedPatches;
	private int soundsLooping;

	private final class Picture extends NoRenderController {
		private Picture() {
			super(null);
		}

		@Override
		public SimulationRenderComponentModel spawnSpellEffectOnPoint(final float x, final float y, final float facing,
				final War3ID alias, final CEffectType effectType, final int index) {
			DeathAndDecayArtTest.this.patches.add(new float[] { x, y });
			DeathAndDecayArtTest.this.art.add(alias);
			return new SimulationRenderComponentModel() {
				@Override
				public void remove() {
					DeathAndDecayArtTest.this.removedPatches++;
				}

				@Override
				public void setHeight(final float height) {
				}
			};
		}

		@Override
		public SimulationRenderComponent loopAbilitySoundEffect(final CUnit caster, final War3ID alias) {
			DeathAndDecayArtTest.this.soundsLooping++;
			return () -> DeathAndDecayArtTest.this.soundsLooping--;
		}
	}

	@Test
	void theArtOfTheEffectObjectCoversTheAreaUntilTheSpellEnds() {
		TestObjects.set(this.world.game, "simulationRenderController", new Picture());
		this.world.cast(new CAbilityDeathAndDecay(1, War3ID.fromString("A0B2")), this.world.unit(3000),
				"Area1=" + AREA + "\nDur1=11\nEfctID1=X005\n");
		assertTrue(this.patches.size() >= 2, "first wave " + this.patches.size());
		assertEquals(1, this.soundsLooping);
		this.world.run(12);
		// a wave of 2 to 20 patches at least once a second
		assertTrue(this.patches.size() > 40, "patches " + this.patches.size());
		assertEquals(this.patches.size(), this.removedPatches, "each plays once");
		float farthest = 0;
		final boolean[] quarters = new boolean[4];
		for (final float[] patch : this.patches) {
			final float distance = (float) Math.hypot(patch[0], patch[1]);
			farthest = Math.max(farthest, distance);
			quarters[(patch[0] < 0 ? 1 : 0) + (patch[1] < 0 ? 2 : 0)] = true;
		}
		assertTrue((farthest > (AREA * 0.4f)) && (farthest < (AREA * 0.8f)), "farthest " + farthest);
		assertTrue(quarters[0] && quarters[1] && quarters[2] && quarters[3]);
		assertTrue(this.art.stream().allMatch(War3ID.fromString("X005")::equals), "art " + this.art);
		assertEquals(0, this.soundsLooping);
		final int atEnd = this.patches.size();
		this.world.run(3);
		assertEquals(atEnd, this.patches.size());
	}
}
