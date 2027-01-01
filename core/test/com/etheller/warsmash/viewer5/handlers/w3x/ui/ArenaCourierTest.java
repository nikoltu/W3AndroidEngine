package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.TextureData;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.UnitSound;
import com.etheller.warsmash.viewer5.handlers.w3x.UnitSoundset;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.save.PickupWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UiFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.ArenaHudModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.CommandButtonModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.CommandCardModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameSource;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UnitDetailsModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimedLife;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;

/** The button of the unit that carries items for the player: which unit it is, and what a tap on it does. */
class ArenaCourierTest {
	private static final int ALLY = 1;

	@TempDir
	Path saves;

	private PickupWorld world;
	private GameFingers fingers;
	private MeleeUI ui;
	private HeroArenaHud console;
	private InterfaceStage.Viewer viewer;
	private CUnit hero;
	private final ArenaHudWriter writer = new ArenaHudWriter();

	@BeforeEach
	void aGameWithAHeroAndAWorker() throws IOException {
		this.world = new PickupWorld();
		final HudStage hud = new HudStage(2400, 1080, 100, HudStage.Data.values()[0], true, 3, WindowFrames.all(0.4f));
		this.fingers = new GameFingers(new GameWindows(hud, 24, this.saves), TouchLayout.HERO_ARENA);
		this.ui = this.fingers.ui;
		this.console = hud.arenaHud();
		this.viewer = (InterfaceStage.Viewer) hud.stage.viewer;
		this.viewer.simulation = this.world.game();
		TestObjects.set(this.viewer, "unitToRenderPeer", new HashMap<>());
		this.viewer.worldScene = TestObjects.allocate(com.etheller.warsmash.viewer5.WorldScene.class);
		this.hero = this.world.unit("Xh01", 0, 1000, 1000);
		this.world.unit("xf01", 0, 1200, 1000);
		TestObjects.set(this.ui, "localPlayer", this.world.game().getPlayer(0));
		TestObjects.set(this.ui, "simulationCalls", new java.util.concurrent.ConcurrentLinkedQueue<>());
		TestObjects.set(this.ui, "arenaHeroCheck", new ArenaHeroPick.Heroes<CUnit>() {
			@Override
			public boolean counts(final CUnit hero) {
				return true;
			}

			@Override
			public boolean dead(final CUnit hero) {
				return hero.isDead();
			}
		});
		TestObjects.set(this.ui, "unitView", new UnitFrameView(this.viewer));
		TestObjects.set(this.ui, "unitOrderListener", new ArenaOrderWatch(this.world.orders(),
				handle -> TestObjects.call(this.ui, "arenaUnitActed", new Class<?>[] { int.class }, handle),
				new ArenaOrderWatch.Orders() {
					@Override
					public void targetOrder(final int unitHandleId, final int abilityHandleId, final int orderId,
							final int targetHandleId) {
					}

					@Override
					public void otherOrder(final int unitHandleId, final int abilityHandleId, final int orderId) {
					}
				}, () -> {
				}));
		TestObjects.set(this.ui, "controlGroups", new ArrayList<>());
		TestObjects.set(this.ui, "selectedUnitFrames", new MultiSelectionIcon[0]);
		this.ui.selectedUnits = new ArrayList<>();
		this.ui.selectedUnit = null;
		this.ui.arenaFollow = false;
		TestObjects.set(this.ui, "arenaLostSelection", new ArenaLostSelection<RenderUnit>());
		TestObjects.set(this.ui, "userUIEnabled", true);
		this.writer.setLocalPlayer(0);
		this.writer.setOn(true);
	}

	@AfterEach
	void close() {
		this.fingers.close();
	}

	private CUnit carrier(final int player) {
		return this.world.unit("xc01", player, 1400, 1000);
	}

	private CSimulation game() {
		return this.world.game();
	}

	private CUnit found() {
		game().update();
		return ArenaHudWriter.courierOf(game(), 0);
	}

	private void share(final boolean shared) {
		game().getPlayer(ALLY).setAlliance(0, CAllianceType.PASSIVE, true);
		game().getPlayer(ALLY).setAlliance(0, CAllianceType.SHARED_CONTROL, shared);
	}

	/** The next frame, written from the game. */
	private ArenaHudModel frame() {
		game().update();
		final UiFrameState state = new UiFrameState();
		this.writer.fill(game(), state);
		state.arena.schemeHero = this.hero.getHandleId();
		final UiFrameSource panels = new UiFrameSource(new UiFrameWriter(null, null, null, null, 0));
		panels.present(state);
		TestObjects.set(this.ui.commands, "frames", panels);
		TestObjects.set(this.console, "courierType", state.arena.courierType);
		TestObjects.call(this.console, "buildCourier", new Class<?>[0]);
		return state.arena;
	}

	private HeroArenaHud.Slot button() {
		return (HeroArenaHud.Slot) TestObjects.get(this.console, "courierSlot");
	}

	private void tap() {
		final float[] at = new float[2];
		assertTrue(this.console.partScreenPoint("courier", 0, at));
		this.fingers.down(0, at);
		this.fingers.up(0, at);
	}

	private RenderUnit shown(final CUnit unit) {
		final RenderUnit shown = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(shown, "simulationUnit", unit);
		TestObjects.set(shown, "location", new float[] { unit.getX(), unit.getY(), 0 });
		shown.soundset = TestObjects.allocate(UnitSoundset.class);
		TestObjects.set(shown.soundset, "what", new UnitSound(null, 0, 0, 0, 0, 0, 0, false));
		TestObjects.set(shown.soundset, "pissed", new UnitSound(null, 0, 0, 0, 0, 0, 0, false));
		shown.lastUnitResponseEndTimeMillis = Long.MAX_VALUE;
		@SuppressWarnings("unchecked")
		final HashMap<CUnit, RenderUnit> peers = (HashMap<CUnit, RenderUnit>) TestObjects.get(this.viewer,
				"unitToRenderPeer");
		peers.put(unit, shown);
		return shown;
	}

	@Test
	void aHeroOrAWorkerWithoutAnInventoryIsNone() {
		assertNull(found());
		assertEquals(0, frame().courier);
		assertFalse(button().shown);
		assertFalse(this.console.partScreenPoint("courier", 0, new float[2]), "no place kept for it");
	}

	@Test
	void theFirstOfThePlayersOwnIsIt() {
		final CUnit first = carrier(0);
		carrier(0);
		assertSame(first, found());
		assertEquals(first.getHandleId(), frame().courier);
		assertEquals(first.getTypeId(), frame().courierType);
		assertTrue(button().shown);
		assertFalse(button().autoCast);
	}

	@Test
	void anAllysCountsOnlyWhileItsControlIsShared() {
		final CUnit theirs = carrier(ALLY);
		share(false);
		assertNull(found());
		share(true);
		assertSame(theirs, found());
		final CUnit own = carrier(0);
		assertSame(own, found(), "the own one before one with a lower handle");
		own.kill(game());
		assertSame(theirs, found());
		share(false);
		assertNull(found());
	}

	@Test
	void buildingsIllusionsAndUnitsWithATimedLifeAreNone() {
		final CUnit unit = carrier(0);
		assertSame(unit, found());
		TestObjects.set(unit, "structure", true);
		assertNull(found(), "a building");
		TestObjects.set(unit, "structure", false);
		assertSame(unit, found());
		unit.setHidden(true);
		assertNull(found(), "a hidden one");
		unit.setHidden(false);
		unit.add(game(), new CBuffTimedLife(game().getHandleIdAllocator().createId(), War3ID.fromString("BTLF"), 60,
				false));
		assertNull(found(), "a summoned one");
		final CUnit copy = carrier(0);
		assertSame(copy, found());
		TestObjects.set(TestObjects.get(copy, "illusionState"), "illusion", true);
		assertNull(found(), "an illusion");
	}

	@Test
	void aTapSelectsItAndASecondOneTheHeroWithTheCameraLeftAlone() {
		final CUnit unit = carrier(0);
		final RenderUnit courier = shown(unit);
		final RenderUnit hero = shown(this.hero);
		frame();
		this.ui.cameraManager.target.setZero();
		tap();
		assertEquals(List.of(courier), this.ui.selectedUnits);
		frame();
		assertTrue(button().autoCast, "the gold ring");
		tap();
		assertEquals(List.of(hero), this.ui.selectedUnits);
		frame();
		assertFalse(button().autoCast);
		assertEquals(new Vector3(), this.ui.cameraManager.target);
		assertFalse(this.ui.arenaFollow, "nothing bids the camera follow");
	}

	@Test
	void aSharedCouriersCommandsStandOnTheRoundButtons() {
		final CUnit theirs = carrier(ALLY);
		share(true);
		final ArenaHudModel model = frame();
		assertEquals(theirs.getHandleId(), model.courier);
		model.unit = theirs.getHandleId();
		assertFalse(model.owned);
		for (final CommandCardIcon[] row : this.ui.commandCard) {
			for (final CommandCardIcon icon : row) {
				icon.clear();
				TestObjects.set(icon, "autocastFrame", new SpriteFrame("Autocast", null, null, null));
			}
		}
		final CommandCardModel card = new CommandCardModel();
		final CommandButtonModel drop = card.nextButton();
		drop.slot = 9;
		drop.id = OrderIds.web;
		drop.kind = CommandButtonModel.KIND_ABILITY;
		drop.abilityHandleId = 105;
		drop.enabled = true;
		drop.iconTexture = TestObjects.allocate(Texture.class);
		TestObjects.set(drop.iconTexture, "data", InterfaceStage.nothing(TextureData.class));
		drop.charges = -1;
		this.ui.commands.showCommandCard(card, new UnitDetailsModel());
		TestObjects.call(this.console, "buildSlots",
				new Class<?>[] { ArenaHudModel.class, boolean.class, boolean.class, long.class }, model, false, false, 0L);
		assertTrue(((HeroArenaHud.Slot) TestObjects.get(this.console, "attackSlot")).shown);
		model.unit = this.hero.getHandleId();
		TestObjects.call(this.console, "buildSlots",
				new Class<?>[] { ArenaHudModel.class, boolean.class, boolean.class, long.class }, model, false, false, 0L);
		assertFalse(((HeroArenaHud.Slot) TestObjects.get(this.console, "attackSlot")).shown, "another's unit");
	}

	@Test
	void deadTheButtonIsGoneAndTheHeroIsSelected() {
		final CUnit unit = carrier(0);
		shown(unit);
		final RenderUnit hero = shown(this.hero);
		frame();
		tap();
		unit.kill(game());
		frame();
		assertFalse(button().shown);
		this.ui.selectedUnits = new ArrayList<>();
		this.ui.selectedUnit = null;
		for (int i = 0; i < 60; i++) {
			this.ui.selectLostArenaHero(0.1f);
		}
		assertEquals(List.of(hero), this.ui.selectedUnits);
	}

	@Test
	void controlTakenBackTheHeroIsSelected() {
		final CUnit theirs = carrier(ALLY);
		share(true);
		shown(theirs);
		final RenderUnit hero = shown(this.hero);
		frame();
		tap();
		this.ui.selectLostArenaHero(0.1f);
		share(false);
		frame();
		assertFalse(button().shown);
		for (int i = 0; i < 60; i++) {
			this.ui.selectLostArenaHero(0.1f);
		}
		assertEquals(List.of(hero), this.ui.selectedUnits);
	}
}
