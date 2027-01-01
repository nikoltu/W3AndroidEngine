package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.unit.CAbilityCloud;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponent;

/** Spells at a point show the art and play the sound of the effect object their data names. */
class AreaSpellArtTest {
	private static DrawnStage cloud() throws Exception {
		final DrawnStage stage = new DrawnStage();
		stage.ability("Ax01", "Aclf", "DataA1=1", "Dur1=2", "HeroDur1=2", "Rng1=800", "Area1=300", "BuffID1=Bx01",
				"EfctID1=Xx01", "targs1=ground,structure,enemy").unitType("u001", "abilList=Ax01").start();
		return stage;
	}

	/** Casts the spell at 1200, 1000 and returns the effects shown there. */
	private static List<String> at(final DrawnStage stage, final CUnit caster, final int order, final int steps) {
		stage.order(caster, "Ax01", order, 1200, 1000);
		stage.play(steps);
		return stage.drawn.stream().filter(art -> art.endsWith(" at 1200 1000")).toList();
	}

	@Test
	void aCloudShowsAndPlaysItsEffectObject() throws Exception {
		final DrawnStage stage = cloud();
		final CUnit caster = stage.place("u001", 0, 1000, 1000);
		assertEquals(List.of("EFFECT of Xx01 at 1200 1000"), at(stage, caster, OrderIds.cloudoffog, 60));
		assertEquals(1, stage.sounds.stream().filter(("loop of Xx01 on " + caster.getHandleId())::equals).count(),
				stage.sounds::toString);
		stage.game.close();
	}

	@Test
	void theSoundOfACloudEndsWithTheChannel() throws Exception {
		final DrawnStage stage = cloud();
		final CUnit caster = stage.place("u001", 0, 1000, 1000);
		at(stage, caster, OrderIds.cloudoffog, 30);
		final int[] stopped = new int[1];
		TestObjects.set(caster.getFirstAbilityOfType(CAbilityCloud.class), "sound",
				(SimulationRenderComponent) () -> stopped[0]++);
		stage.play(5);
		assertEquals(OrderIds.cloudoffog, caster.getCurrentOrderId());
		assertEquals(0, stopped[0]);
		stage.play(60);
		assertEquals(0, caster.getCurrentOrderId());
		assertEquals(1, stopped[0]);
		stage.game.close();
	}

	@Test
	void aFlareShowsItsEffectObject() throws Exception {
		final DrawnStage stage = new DrawnStage();
		stage.ability("Ax01", "Afla", "DataA1=3", "DataB1=0.2", "Area1=600", "Rng1=9000", "Dur1=5", "HeroDur1=5",
				"EfctID1=Xx01").unitType("u001", "abilList=Ax01").start();
		final CUnit caster = stage.place("u001", 0, 1000, 1000);
		assertEquals(List.of("EFFECT of Xx01 at 1200 1000"), at(stage, caster, OrderIds.flare, 60));
		assertTrue(stage.drawn.contains("CASTER of Ax01 on " + caster.getHandleId()), stage.drawn::toString);
		stage.game.close();
	}

	@Test
	void farSightShowsItsEffectObject() throws Exception {
		final DrawnStage stage = new DrawnStage();
		stage.ability("Ax01", "AOfs", "DataA1=3", "Area1=600", "Rng1=9000", "Dur1=5", "HeroDur1=5", "EfctID1=Xx01")
				.unitType("u001", "abilList=Ax01").start();
		final CUnit caster = stage.place("u001", 0, 1000, 1000);
		assertEquals(List.of("EFFECT of Xx01 at 1200 1000"), at(stage, caster, OrderIds.farsight, 60));
		assertTrue(stage.drawn.contains("CASTER of Ax01 on " + caster.getHandleId()), stage.drawn::toString);
		stage.game.close();
	}

	@Test
	void neutralDetectionShowsItsEffectObject() throws Exception {
		final DrawnStage stage = new DrawnStage();
		stage.ability("Ax01", "Andt", "DataA1=0", "DataB1=0", "DataC1=3", "Area1=600", "Rng1=9000", "Dur1=5",
				"HeroDur1=5", "EfctID1=Xx01").unitType("u001", "abilList=Ax01").start();
		final CUnit caster = stage.place("u001", 0, 1000, 1000);
		assertEquals(List.of("EFFECT of Xx01 at 1200 1000"), at(stage, caster, OrderIds.neutraldetectaoe, 20));
		stage.game.close();
	}

	/** Without an effect object in its data a spell shows the effect art of its own. */
	@Test
	void aSpellWithoutAnEffectObjectShowsItsOwnArt() throws Exception {
		final DrawnStage stage = new DrawnStage();
		stage.ability("Ax01", "AOfs", "DataA1=3", "Area1=600", "Rng1=9000", "Dur1=5", "HeroDur1=5")
				.unitType("u001", "abilList=Ax01").start();
		final CUnit caster = stage.place("u001", 0, 1000, 1000);
		assertEquals(List.of("EFFECT of Ax01 at 1200 1000"), at(stage, caster, OrderIds.farsight, 60));
		stage.game.close();
	}

	/** Every wave is the ability the data names, with the art of that one. */
	@Test
	void rainOfChaosShowsTheArtOfTheAbilityItsDataNames() throws Exception {
		final DrawnStage stage = new DrawnStage("ANrc", "ANin");
		stage.ability("Ax01", "ANrc", "DataA1=Ax02", "DataB1=2", "Dur1=0.5", "HeroDur1=0.5", "Area1=300", "Rng1=800")
				.ability("Ax02", "ANin", "DataA1=0", "DataB1=20", "DataC1=0.1", "Dur1=1", "HeroDur1=1", "Area1=200",
						"UnitID1=u002", "BuffID1=Bx02,Bx03", "targs1=ground,enemy")
				.unitType("u001", "abilList=Ax01").unitType("u002").start();
		final CUnit caster = stage.place("u001", 0, 1000, 1000);
		assertEquals(List.of("EFFECT of Ax01 at 1200 1000"), at(stage, caster, OrderIds.rainofchaos, 100));
		assertEquals(2, stage.drawn.stream().filter(art -> art.startsWith("EFFECT of Ax02 at ")).count(),
				stage.drawn::toString);
		stage.game.close();
	}
}
