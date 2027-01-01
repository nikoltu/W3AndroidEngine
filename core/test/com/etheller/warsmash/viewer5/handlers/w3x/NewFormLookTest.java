package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.lightning.LightningEffectModel;
import com.etheller.warsmash.viewer5.handlers.w3x.lightning.LightningEffectModelHandler;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderLightningEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderSpellEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnitTypeData;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedUnitLook;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.hiveworkshop.rms.parsers.mdlx.MdlxAttachment;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;

/** What a unit looks like once it has taken the model of another type, and that a loaded game shows it the same. */
class NewFormLookTest extends WorldFrameRig {
	private static final War3ID FORM = War3ID.fromString("x002");
	private static final int FORMS_COLOR = 7;
	private static final String[] NAMES = { "Stand", "Death", "Stand Swim", "Stand Alternate", "Decay Flesh", "Birth" };

	private RenderUnit unit;
	private CUnit simulated;
	private War3MapRenderController controller;

	@BeforeEach
	void form() throws Exception {
		this.unit = this.map.units.get(0);
		this.simulated = this.unit.getSimulationUnit();
		TestObjects.set(this.simulated, "teamColorOverride", -1);
		this.map.unitToRenderPeer.put(this.simulated, this.unit);
		this.controller = new War3MapRenderController(this.map);
		TestObjects.set(this.map, "observerFogOfWar", this.map.simulation.getPlayer(0).getFogOfWar());
		this.map.projectiles = new ArrayList<>();
		takeColorOfForm(-1);
	}

	private static MdlxModel pointed(final String... points) {
		final MdlxModel file = new MdlxModel();
		for (int i = 0; i < points.length; i++) {
			final MdlxAttachment point = new MdlxAttachment();
			point.name = points[i];
			point.objectId = i;
			file.getAttachments().add(point);
		}
		return file;
	}

	private void takeColorOfForm(final int color) throws Exception {
		form(color, new MdlxModel());
	}

	private void form(final int color, final MdlxModel file) throws Exception {
		for (int i = 0; i < NAMES.length; i++) {
			file.getSequences().add(sequence(NAMES[i], i * 2000));
		}
		final MdxModel model = build(file);
		final RenderUnitType type = new RenderUnitType(model, null, null, null, null, 0, 0, 0, 0, false, color, 270, 200,
				1, null, null, 0, EnumSet.noneOf(SecondaryTag.class), EnumSet.noneOf(SecondaryTag.class), null, null,
				new Vector3(1, 1, 1), 1, 0, 0, 0.15f);
		final RenderUnitTypeData types = TestObjects.allocate(RenderUnitTypeData.class);
		TestObjects.set(types, "unitIdToTypeData", new HashMap<>(Map.of(FORM, type)));
		this.map.renderUnitTypeData = types;
	}

	private void takeForm() {
		this.controller.unitUpdatedType(this.simulated, FORM, true);
	}

	private RenderUnit loaded() {
		TestObjects.set(this.simulated, "typeId", FORM);
		MapViewerUnits.createRenderUnitForSavedGame(this.map, this.simulated);
		return this.map.unitToRenderPeer.get(this.simulated);
	}

	private String shown() {
		return NAMES[this.unit.instance.sequence];
	}

	private static int color(final RenderUnit unit) {
		return (int) TestObjects.get(unit, "shownTeamColor");
	}

	@Test
	void aFormWithAColorOfItsOwnShowsIt() throws Exception {
		takeColorOfForm(FORMS_COLOR);
		takeForm();
		assertEquals(FORMS_COLOR, color(this.unit));
		assertEquals(FORMS_COLOR, color(loaded()));
		// unless the game gave the unit another
		this.simulated.setTeamColorOverride(3);
		this.map.unitToRenderPeer.put(this.simulated, this.unit);
		takeForm();
		assertEquals(3, color(this.unit));
		assertEquals(3, color(loaded()));
	}

	@Test
	void aSwimmingUnitGoesOnSwimming() {
		TestObjects.set(this.unit, "swimming", true);
		takeForm();
		assertEquals("Stand Swim", shown());
	}

	@Test
	void aDeadUnitLiesInItsNewSkin() {
		TestObjects.set(this.simulated, "life", 0f);
		this.unit.updateAnimations(this.map);
		takeForm();
		this.unit.updateAnimations(this.map);
		assertEquals("Death", shown());
		TestObjects.set(TestObjects.get(this.simulated, "death"), "corpse", true);
		takeForm();
		this.unit.updateAnimations(this.map);
		assertEquals("Decay Flesh", shown());
	}

	@Test
	void aNewFormKeepsWhatAScriptGaveTheAnimations() {
		this.simulated.recordScriptAnimationProperties("alternate", true);
		this.simulated.setScriptBlendTime(0.5f);
		takeForm();
		assertEquals("Stand Alternate", shown());
		assertEquals(500, this.unit.instance.getBlendTime());
		final RenderUnit loaded = loaded();
		assertEquals("Stand Alternate", NAMES[loaded.instance.sequence]);
		assertEquals(500, loaded.instance.getBlendTime());
	}

	private RenderSpellEffect effectOn(final String point) throws Exception {
		final MdlxModel file = new MdlxModel();
		file.getSequences().add(sequence("Stand", 0));
		final MdxComplexInstance model = (MdxComplexInstance) build(file).addInstance();
		model.setScene(this.map.worldScene);
		final RenderSpellEffect effect = new RenderSpellEffect(model, this.map, 0,
				RenderSpellEffect.DEFAULT_ANIMATION_QUEUE, EnumSet.noneOf(SecondaryTag.class));
		effect.setHostUnit(this.unit, List.of(point));
		effect.moveToForm(this.unit, this.unit.instance, this.map.worldScene);
		this.map.projectiles.add(effect);
		return effect;
	}

	private void assertOn(final int point, final RenderSpellEffect effect) {
		final MdxComplexInstance model = effect.getModelInstance();
		assertSame(point == -1 ? null : this.unit.instance.getAttachment(point), model.parent);
		assertSame(point == -1 ? null : this.map.worldScene, model.scene);
	}

	@Test
	void theEffectsOnAUnitGoOnToItsNewForm() throws Exception {
		form(-1, pointed("Chest Ref", "Hand Left Ref"));
		takeForm();
		final RenderSpellEffect chest = effectOn("chest");
		final RenderSpellEffect hand = effectOn("hand");
		assertOn(0, chest);
		assertOn(1, hand);
		// one without hands
		form(-1, pointed("Overhead Ref", "Origin Ref", "Chest Ref"));
		takeForm();
		assertOn(2, chest);
		assertOn(-1, hand);
		form(-1, pointed("Hand Left Ref", "Chest Ref"));
		takeForm();
		assertOn(1, chest);
		assertOn(0, hand);
	}

	@Test
	void aLightningGoesOnFromTheNewForm() throws Exception {
		final LightningEffectModel model = new LightningEffectModel(new LightningEffectModelHandler(), this.map, "",
				this.map.wc3PathSolver, "", "DRAL", "", 50, 10, new float[] { 1, 1, 1, 1 }, 0, 1, 2, 0);
		this.map.lightningTypeToModel = Map.of("DRAL", model);
		final RenderUnit other = this.map.units.get(1);
		for (final RenderUnit[] ends : new RenderUnit[][] { { this.unit, other }, { other, this.unit } }) {
			final RenderLightningEffect lightning = (RenderLightningEffect) MapViewerEffects.createLightning(this.map,
					"DRAL", ends[0], ends[1], -1f, 60, 70);
			takeForm();
			assertFalse(lightning.isRemoved());
			assertSame(ends[0].instance, lightning.getSource().parent);
			assertSame(ends[1].instance, lightning.getSource().getOtherEnd().parent);
			assertSame(this.map.worldScene, lightning.getSource().getOtherEnd().scene);
		}
	}

	@Test
	void aBuildingUnderConstructionGoesOnRisingInItsNewSkin() {
		takeForm();
		this.simulated.getUnitAnimationListener().playAnimation(true, PrimaryTag.BIRTH, SequenceUtils.EMPTY, 0, true);
		takeForm();
		assertEquals("Birth", shown());
		this.simulated.getUnitAnimationListener().playAnimation(false, PrimaryTag.STAND, SequenceUtils.EMPTY, 1, true);
		takeForm();
		assertEquals("Stand", shown());
	}

	@Test
	void aBodyOfALoadedGameIsAsFarDecayedAsItWas() {
		takeForm();
		TestObjects.set(this.simulated, "life", 0f);
		TestObjects.set(TestObjects.get(this.simulated, "death"), "corpse", true);
		this.unit.updateAnimations(this.map);
		this.unit.instance.setFrame(this.unit.instance.frame + 300);
		final int frame = this.unit.instance.frame;
		this.simulated.getUnitAnimationListener().addSecondaryTag(SecondaryTag.GOLD);
		final SavedUnitLook look = this.unit.captureLook();
		final RenderUnit loaded = loaded();
		loaded.restoreLook(this.map, look);
		loaded.updateAnimations(this.map);
		assertEquals("Decay Flesh", NAMES[loaded.instance.sequence]);
		assertEquals(frame, loaded.instance.frame);
		assertEquals(this.unit.instance.getAnimationSpeed(), loaded.instance.getAnimationSpeed());
		assertNull(loaded.shadow);
		assertEquals(EnumSet.of(SecondaryTag.GOLD), loaded.getSecondaryAnimationTags());
	}

	private static float size(final RenderUnit unit) {
		return unit.instance.localScale.x;
	}

	@Test
	void theSizeOfASpellStaysInANewFormAndAfterLoading() {
		TestObjects.set(this.simulated, "spellScale", 1f);
		TestObjects.set(this.map.simulation, "simulationRenderController", this.controller);
		final float selected = this.unit.selectionScale;
		this.map.simulation.changeUnitScale(this.simulated, 1.5f, true);
		assertEquals(1.5f, size(this.unit));
		assertEquals(selected * 1.5f, this.unit.selectionScale);
		takeForm();
		assertEquals(1.5f, size(this.unit));
		this.unit.setScriptScale(2);
		assertEquals(3, size(this.unit));

		this.simulated.setScalingOverride(2f);
		final RenderUnit loaded = loaded();
		assertEquals(3, size(loaded));
		assertEquals(this.unit.selectionScale, loaded.selectionScale);
		this.map.simulation.changeUnitScale(this.simulated, 1 / 1.5f, true);
		assertEquals(2, size(loaded), 0.001f);
	}

	@Test
	void whatTheGamePutOnTheAnimationsStaysInANewSkinOnly() {
		TestObjects.set(this.simulated, "typeId", War3ID.fromString("x003"));
		takeForm();
		this.simulated.getUnitAnimationListener().addSecondaryTag(SecondaryTag.ALTERNATE);
		takeForm();
		assertEquals("Stand Alternate", shown());
		TestObjects.set(this.simulated, "typeId", War3ID.fromString("x004"));
		takeForm();
		assertEquals("Stand", shown());
	}

	private static RenderUnitType tagged(final RenderUnitType look, final EnumSet<SecondaryTag> tags) {
		final RenderUnitType type = TestObjects.allocate(RenderUnitType.class);
		TestObjects.set(type, "model", look.getModel());
		TestObjects.set(type, "requiredAnimationNames", tags);
		return type;
	}

	@Test
	void aBuildingUpgradedTwiceShowsTheStageItIsAt() {
		final War3ID hall = War3ID.fromString("htow");
		final War3ID keep = War3ID.fromString("hkee");
		final War3ID castle = War3ID.fromString("hcas");
		final RenderUnitType look = this.map.renderUnitTypeData.get(FORM);
		TestObjects.set(this.map.renderUnitTypeData, "unitIdToTypeData",
				new HashMap<>(Map.of(hall, tagged(look, EnumSet.noneOf(SecondaryTag.class)), keep,
						tagged(look, EnumSet.of(SecondaryTag.UPGRADE, SecondaryTag.FIRST)), castle,
						tagged(look, EnumSet.of(SecondaryTag.UPGRADE, SecondaryTag.SECOND)))));
		final EnumSet<SecondaryTag> none = EnumSet.copyOf(this.unit.getSecondaryAnimationTags());
		TestObjects.set(this.simulated, "typeId", hall);
		this.controller.unitUpgradingEvent(this.simulated, keep);
		assertEquals(EnumSet.of(SecondaryTag.UPGRADE, SecondaryTag.FIRST), this.unit.getSecondaryAnimationTags());
		this.controller.unitCancelUpgradingEvent(this.simulated, keep);
		assertEquals(none, this.unit.getSecondaryAnimationTags());
		this.controller.unitUpgradingEvent(this.simulated, keep);
		TestObjects.set(this.simulated, "typeId", keep);
		this.controller.unitUpgradingEvent(this.simulated, castle);
		assertEquals(EnumSet.of(SecondaryTag.UPGRADE, SecondaryTag.SECOND), this.unit.getSecondaryAnimationTags());
		this.controller.unitCancelUpgradingEvent(this.simulated, castle);
		assertEquals(EnumSet.of(SecondaryTag.UPGRADE, SecondaryTag.FIRST), this.unit.getSecondaryAnimationTags());
	}
}
