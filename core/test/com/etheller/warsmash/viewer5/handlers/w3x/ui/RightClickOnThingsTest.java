package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.Vector2;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.AudioContext;
import com.etheller.warsmash.viewer5.CanvasProvider;
import com.etheller.warsmash.viewer5.WorldScene;
import com.etheller.warsmash.viewer5.handlers.w3x.UnitSound;
import com.etheller.warsmash.viewer5.handlers.w3x.UnitSoundset;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderItem;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.save.PickupWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityDisableType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.CAutocastAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.AbstractCAbilityRepair;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.MeleeUIAbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandErrorListener;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.sound.KeyedSounds;

/**
 * A right click of the mouse on a thing of the world, with one unit or several selected, through to what they do; and
 * the buttons of their command card.
 */
class RightClickOnThingsTest {
	@TempDir
	Path saves;

	private static final class Hand implements AutoCloseable {
		private final PickupWorld world = new PickupWorld();
		private final GameFingers fingers;
		private final InterfaceStage.Viewer viewer;
		private final float[] at = { 1200, 420 };
		private final Map<Object, Object> units = new HashMap<>();
		private final Map<Object, Object> items = new HashMap<>();

		Hand(final Path saves) throws IOException {
			final HudStage hud = new HudStage(2400, 1080, 100, HudStage.Data.values()[0], false, 3, WindowFrames.all(0.4f));
			this.fingers = new GameFingers(new GameWindows(hud, 24, saves), TouchLayout.CLASSIC);
			this.viewer = (InterfaceStage.Viewer) hud.stage.viewer;
			this.viewer.simulation = this.world.game();
			this.viewer.worldScene = TestObjects.allocate(WorldScene.class);
			TestObjects.set(this.viewer, "canvas", Proxy.newProxyInstance(CanvasProvider.class.getClassLoader(),
					new Class<?>[] { CanvasProvider.class }, (proxy, method, arguments) -> method.getName().equals("getHeight")
							? (Object) (float) Gdx.graphics.getHeight()
							: null));
			TestObjects.set(this.viewer, "unitToRenderPeer", this.units);
			TestObjects.set(this.viewer, "destructableToRenderPeer", new HashMap<>());
			TestObjects.set(this.viewer, "itemToRenderPeer", this.items);
			final MeleeUI ui = this.fingers.ui;
			TestObjects.set(ui, "localPlayer", this.world.game().getPlayer(0));
			TestObjects.set(ui, "unitView", new UnitFrameView(this.viewer));
			TestObjects.set(ui, "unitOrderListener", this.world.orders());
			ui.selectedUnits = new ArrayList<>();
			ui.meleeUIAbilityActivationReceiver = new MeleeUIAbilityActivationReceiver(0, null) {
				@Override
				public void onClick(final CommandErrorListener listener, final AudioContext audio, final RenderUnit unit,
						final String error) {
					Hand.this.world.messages.add(error);
				}
			};
			final UnitSound silent = new UnitSound(null, 0, 0, 0, 0, 0, 0, false);
			TestObjects.set(this.viewer, "uiSounds", new KeyedSounds(null, null) {
				@Override
				public UnitSound getSound(final String key) {
					return silent;
				}
			});
		}

		private RenderUnit shown(final CUnit unit) {
			final RenderUnit shown = TestObjects.allocate(RenderUnit.class);
			TestObjects.set(shown, "simulationUnit", unit);
			this.units.put(unit, shown);
			return shown;
		}

		/** The next one of the selection. */
		CUnit selected(final String type, final float x, final float y) {
			final CUnit unit = this.world.unit(type, 0, x, y);
			final RenderUnit shown = shown(unit);
			shown.soundset = TestObjects.allocate(UnitSoundset.class);
			for (final String sound : new String[] { "yes", "yesAttack", "what", "pissed" }) {
				TestObjects.set(shown.soundset, sound, new UnitSound(null, 0, 0, 0, 0, 0, 0, false));
			}
			shown.lastUnitResponseEndTimeMillis = Long.MAX_VALUE;
			this.fingers.ui.selectedUnits.add(shown);
			this.fingers.ui.selectedUnit = this.fingers.ui.selectedUnits.get(0);
			return unit;
		}

		CItem clickOnItem() {
			final CItem item = this.world.item("xi01", 1200, 1000);
			final RenderItem lying = TestObjects.allocate(RenderItem.class);
			TestObjects.set(lying, "simulationItem", item);
			this.items.put(item, lying);
			this.viewer.things.put(lying, new Vector2(this.at[0], Gdx.graphics.getHeight() - this.at[1]));
			click();
			return item;
		}

		void clickOn(final CUnit unit) {
			this.viewer.things.put(shown(unit), new Vector2(this.at[0], Gdx.graphics.getHeight() - this.at[1]));
			click();
		}

		private void click() {
			this.fingers.mouse(this.at, 0);
			this.fingers.mouse(this.at, 2);
			this.fingers.mouse(this.at, 0);
		}

		@Override
		public void close() {
			this.fingers.close();
		}
	}

	private static <T extends CAbility> T ability(final CUnit unit, final Class<T> type) {
		return unit.getFirstAbilityOfType(type);
	}

	@Test
	void aWorkerWhoseRepairIsSwitchedOffWalksToTheDamagedBuilding() throws IOException {
		for (final boolean off : new boolean[] { false, true }) {
			try (Hand hand = new Hand(this.saves)) {
				final CUnit worker = hand.selected("xw01", 1000, 1000);
				final CUnit building = hand.world.unit("xb01", 0, 1500, 1000);
				building.setLife(hand.world.game(), 300);
				hand.world.game().getPlayer(0).setGold(500);
				hand.world.game().getPlayer(0).setLumber(500);
				final CAbility repair = ability(worker, AbstractCAbilityRepair.class);
				repair.setDisabled(off, CAbilityDisableType.PLAYER);
				hand.clickOn(building);
				assertEquals(off ? ability(worker, CAbilityMove.class).getHandleId() : repair.getHandleId(),
						worker.getCurrentOrder().getAbilityHandleId());
				hand.world.steps(60);
				assertTrue(worker.getX() > 1200, off + " " + worker.getX());
				assertEquals(List.of(), hand.world.messages);
			}
		}
	}

	/** Measured on 1.29: an ethereal unit takes no smart order on an enemy; the click is one on the ground there. */
	@Test
	void anEtherealFighterDoesNotStopWithoutAWordAtAClickOnAnEnemy() throws IOException {
		try (Hand hand = new Hand(this.saves)) {
			final CUnit fighter = hand.selected("Xf01", 1000, 1000);
			fighter.addStateModBuff(new StateModBuff(StateModBuffType.ETHEREAL, 1));
			fighter.computeUnitState(hand.world.game(), StateModBuffType.ETHEREAL);
			fighter.order(hand.world.game(), OrderIds.move, new AbilityPointTarget(1000, 1600));
			hand.clickOn(hand.world.unit("Xf01", 1, 1200, 1000));
			assertSame(fighter.getMoveBehavior(), fighter.getCurrentBehavior());
			assertEquals(List.of(), hand.world.messages);
		}
	}

	@Test
	void theRestOfAGroupWalksToTheItemOneOfThemPicksUp() throws IOException {
		try (Hand hand = new Hand(this.saves)) {
			final CUnit hero = hand.selected("Xh01", 1000, 1000);
			final CUnit full = hand.selected("Xh01", 1000, 1400);
			final CUnit fighter = hand.selected("Xf01", 1000, 1200);
			for (int i = 0; i < 6; i++) {
				full.getInventoryData().giveItem(hand.world.game(), full, hand.world.item("xi01", 1000, 1400), false);
			}
			final CItem item = hand.clickOnItem();
			hand.world.steps(150);
			assertSame(item, hero.getInventoryData().getItemInSlot(0));
			for (final CUnit other : new CUnit[] { full, fighter }) {
				assertTrue(other.distance(1200, 1000) < 150, other.getTypeId() + " " + other.getX() + "," + other.getY());
			}
			assertEquals(List.of(), hand.world.messages);
		}
	}

	@Test
	void theHeroAndNotAnImageOfItGoesForAnItem() throws IOException {
		try (Hand hand = new Hand(this.saves)) {
			final CUnit image = hand.selected("Xh01", 1100, 1000);
			image.makeIllusion(hand.world.game(), 1, 1, War3ID.fromString("BIil"));
			final CUnit hero = hand.selected("Xh01", 900, 1000);
			final CItem item = hand.clickOnItem();
			hand.world.steps(150);
			assertSame(item, hero.getInventoryData().getItemInSlot(0));
			assertEquals(List.of(), hand.world.messages);
		}
		try (Hand hand = new Hand(this.saves)) {
			for (int i = 0; i < 2; i++) {
				hand.selected("Xh01", 1000, 1000 + (200 * i)).makeIllusion(hand.world.game(), 1, 1, War3ID.fromString("BIil"));
			}
			hand.clickOnItem();
			assertEquals(List.of("Illusionscantpickup"), hand.world.messages);
		}
	}

	/** The card shows the switched button only with the next step, so a quick second click still means the first one. */
	@Test
	void aSecondRightClickOnAnAutocastButtonStartsNoAiming() throws IOException {
		try (Hand hand = new Hand(this.saves)) {
			final CUnit healer = hand.selected("xs01", 1000, 1000);
			final CAbility heal = healer.getAbilities().stream()
					.filter(ability -> War3ID.fromString("Ahea").equals(ability.getAlias())).findFirst().get();
			final CAutocastAbility autocast = (CAutocastAbility) heal;
			for (int i = 0; i < 2; i++) {
				hand.fingers.ui.commands.onClick(heal.getHandleId(), OrderIds.healon, true);
				assertTrue(autocast.isAutoCastOn());
				assertNull(hand.fingers.ui.activeCommand);
			}
		}
	}

	@Test
	void oneOfSeveralBuildingsTakesAResearchAndNoneComplains() throws IOException {
		try (Hand hand = new Hand(this.saves)) {
			final CPlayer player = hand.world.game().getPlayer(0);
			player.setGold(1000);
			player.setLumber(1000);
			CUnit first = null;
			for (int i = 0; i < 3; i++) {
				final CUnit building = hand.selected("xb02", 1000, 1000 + (300 * i));
				first = first == null ? building : first;
			}
			hand.fingers.ui.commands.onClick(ability(first, CAbilityQueue.class).getHandleId(),
					War3ID.fromString("Rx01").getValue(), false);
			assertEquals(950, player.getGold());
			assertEquals(List.of(), hand.world.messages);
			assertEquals(War3ID.fromString("Rx01"), first.getBuildQueue()[0]);
		}
	}
}
