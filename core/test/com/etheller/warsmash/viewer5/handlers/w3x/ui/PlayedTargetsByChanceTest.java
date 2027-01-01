package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderItem;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/**
 * Commands are aimed by mouse and finger at units that walk, fly or are unseen, at trees, a gate and items that lie or
 * are carried, which die, go, hide or change while the button or the finger is down. An order only goes to what the
 * player saw, and nobody goes on after what is gone.
 */
class PlayedTargetsByChanceTest {
	private static final int SEEDS = 300;
	private static final int ACTS = 120;
	private static final int LEFT = 1;
	private static final int RIGHT = 2;
	private static final int PATIENCE = 200;

	@TempDir
	Path saves;

	private final Set<String> reached = new TreeSet<>();

	private final class Play {
		private final PlayedCard card;
		private final MeleeUI ui;
		private final Random random;
		private final CSimulation game;
		private final List<RenderWidget> things = new ArrayList<>();
		private final List<String> done = new ArrayList<>();
		private final List<String> wrong = new ArrayList<>();
		private final Map<CUnit, Integer> afterNothing = new HashMap<>();
		private boolean changed;

		private Play(final PlayedCard card, final int seed) {
			this.card = card;
			this.ui = card.ui;
			this.random = new Random(seed);
			this.game = card.world.game();
			card.stage.viewer.things.clear();
			TestObjects.set(card.stage.viewer.worldScene.camera, "rect",
					new Rectangle(0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight()));
			TestObjects.set(card.stage.viewer.worldScene, "covered", new Rectangle());
			TestObjects.set(this.ui.minimapPanel, "pingScene", card.stage.viewer.worldScene);
			TestObjects.set(card.stage.viewer, "destructableToRenderPeer", new HashMap<>());
			TestObjects.set(card.stage.viewer, "itemToRenderPeer", new HashMap<>());
			card.grid();
			final List<RenderUnit> own = new ArrayList<>();
			for (final String type : new String[] { "Xh02", "xw04", "xs02", "xf04", "xt01" }) {
				own.add(card.seen(type, 0, 600 + (own.size() * 150), 700));
			}
			this.things.addAll(own);
			PlayedTouchTest.ready(card, own.get(0));
			this.things.add(card.seen("xa01", 0, 700, 850));
			this.things.add(card.seen("xa01", 1, 900, 850));
			this.things.add(card.seen("xf04", 1, 1100, 850));
			this.things.add(card.seen("xb03", 1, 1300, 850));
			this.things.add(card.seen("xb03", 0, 1500, 700));
			for (int i = 0; i < 3; i++) {
				add(this.game.createDestructable(War3ID.fromString("xt01"), 1400 + (i * 90), 550, 0, 1, 0));
			}
			add(this.game.createDestructable(War3ID.fromString("xd01"), 1100, 550, 0, 1, 0));
			lie("xi02", 700, 550);
			lie("xi03", 850, 550);
			TestObjects.set(this.ui, "unitOrderListener", Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[] { CPlayerUnitOrderListener.class }, (proxy, method, arguments) -> {
						if (method.getName().equals("issueTargetOrder")) {
							given((int) arguments[0], (int) arguments[2], (int) arguments[3]);
						}
						else if (method.getName().startsWith("issue")) {
							PlayedTargetsByChanceTest.this.reached.add(method.getName());
						}
						return method.invoke(card.orders, arguments);
					}));
			this.ui.input.selectUnits(new ArrayList<>(own.subList(0, 1)));
			step(1);
		}

		@SuppressWarnings("unchecked")
		private void add(final CDestructable destructable) {
			final RenderDestructable shown = TestObjects.allocate(RenderDestructable.class);
			TestObjects.set(shown, "simulationDestructable", destructable);
			((Map<Object, Object>) TestObjects.get(this.card.stage.viewer, "destructableToRenderPeer")).put(destructable, shown);
			this.things.add(shown);
		}

		@SuppressWarnings("unchecked")
		private void lie(final String type, final float x, final float y) {
			final CItem item = this.card.world.item(type, x, y);
			final RenderItem shown = TestObjects.allocate(RenderItem.class);
			TestObjects.set(shown, "simulationItem", item);
			TestObjects.set(shown, "location", new float[] { x, y, 0 });
			((Map<Object, Object>) TestObjects.get(this.card.stage.viewer, "itemToRenderPeer")).put(item, shown);
			this.things.add(shown);
		}

		/** Whether the player sees it stand there. */
		private boolean seen(final CWidget widget) {
			if (widget instanceof CUnit) {
				final CUnit unit = (CUnit) widget;
				return !unit.isHidden() && !unit.isRemovedFromGame() && unit.isVisible(this.game, 0);
			}
			if (widget instanceof CItem) {
				final CItem item = (CItem) widget;
				return !item.isHidden() && !item.isDead() && (item.getContainedInventory() == null);
			}
			return !((CDestructable) widget).isRemovedFromGame();
		}

		private void given(final int handle, final int order, final int targetHandle) {
			final CWidget target = this.game.getWidget(targetHandle);
			final boolean carried = (target instanceof CItem) && (((CItem) target).getContainedInventory() != null);
			if (target != null) {
				PlayedTargetsByChanceTest.this.reached.add(target.getClass().getSimpleName() + (carried ? " carried" : ""));
			}
			if (!this.changed && !carried && ((target == null) || !seen(target))) {
				this.wrong.add("order " + order + " at " + (target == null ? "nothing" : (target.isDead() ? "dead " : "unseen ") + name(target)));
			}
		}

		private void step(final int steps) {
			for (int i = 0; i < steps; i++) {
				this.card.steps(1);
				this.changed = false;
				look();
				this.ui.infoPanel.updateBuildTimeIndicators();
				patience();
			}
		}

		/** What stands in the picture now, and where. */
		private void look() {
			final Map<RenderWidget, Vector2> shown = this.card.stage.viewer.things;
			shown.clear();
			for (final RenderWidget thing : this.things) {
				final CWidget widget = thing.getSimulationWidget();
				if (seen(widget)) {
					shown.put(thing, new Vector2(widget.getX(), widget.getY()));
				}
			}
		}

		private void patience() {
			for (final RenderWidget thing : this.things) {
				if (!(thing instanceof RenderUnit)) {
					continue;
				}
				final CUnit unit = (CUnit) thing.getSimulationWidget();
				boolean nothing = false;
				if (!unit.isDead() && !unit.isHidden() && (unit.getCurrentOrder() instanceof COrderTargetWidget)) {
					final CWidget target = (CWidget) unit.getCurrentOrder().getTarget(this.game);
					nothing = (target == null) || (target.isDead() && !(target instanceof CUnit))
							|| ((target instanceof CUnit) && ((CUnit) target).isHidden());
				}
				if (!nothing || strikes(unit)) {
					this.afterNothing.remove(unit);
				}
				else if (this.afterNothing.merge(unit, 1, Integer::sum) > PATIENCE) {
					this.wrong.add(unit.getTypeId() + " goes on with order " + unit.getCurrentOrderId() + " after nothing: " + unit.getCurrentBehavior() + " at " + unit.getX() + "," + unit.getY() + " " + unit.getCurrentOrder().getTarget(this.game) + " ability " + this.game.getAbility(unit.getCurrentOrder().getAbilityHandleId()));
				}
			}
		}

		/** Measured on 1.29: a unit that follows keeps that order while it fights what it found beside the way. */
		private boolean strikes(final CUnit unit) {
			if (!(unit.getCurrentBehavior() instanceof CBehaviorAttack)) {
				return false;
			}
			final Object enemy = ((CBehaviorAttack) unit.getCurrentBehavior()).getTarget();
			return (enemy instanceof CUnit) && !((CUnit) enemy).isDead() && !((CUnit) enemy).isHidden()
					&& !((CUnit) enemy).isRemovedFromGame();
		}

		private RenderWidget thing() {
			return this.things.get(this.random.nextInt(this.things.size()));
		}

		private String press() {
			final List<CommandCardIcon> buttons = new ArrayList<>();
			for (final CommandCardIcon[][] card : new CommandCardIcon[][][] { this.ui.commandCard, this.ui.inventoryIcons }) {
				for (final CommandCardIcon[] row : card) {
					for (final CommandCardIcon icon : row) {
						if ((icon != null) && icon.isVisible() && icon.answers()) {
							buttons.add(icon);
						}
					}
				}
			}
			if (buttons.isEmpty()) {
				return "no button";
			}
			final CommandCardIcon button = buttons.get(this.random.nextInt(buttons.size()));
			this.card.press(button);
			return "press " + button.getOrderId();
		}

		private String lift() {
			final CommandCardIcon icon = this.ui.inventoryIcons[0][this.random.nextInt(2)];
			if (!icon.isVisible() || (this.ui.draggingItem != null)) {
				return "nothing";
			}
			icon.onClick(com.badlogic.gdx.Input.Buttons.RIGHT);
			return "lift";
		}

		/** The button or the finger goes down on the thing, which may be another one when it is let go. */
		private String point() {
			final GameFingers fingers = this.card.stage.fingers;
			final RenderWidget thing = thing();
			final CWidget at = thing.getSimulationWidget();
			final float[] place = this.card.pixel(at.getX(), at.getY());
			final String what = this.random.nextBoolean() ? befallNow(thing) : "";
			String how;
			this.card.shift = this.random.nextInt(5) == 0;
			if (this.random.nextInt(3) == 0) {
				fingers.down(0, place);
				if (this.random.nextInt(4) == 0) {
					fingers.pass(600);
				}
				between(what, thing);
				fingers.up(0, place);
				fingers.pass(400);
				how = "finger";
			}
			else {
				final int button = (this.ui.activeCommand != null) && (this.random.nextInt(6) > 0) ? LEFT
						: this.random.nextInt(4) == 0 ? LEFT : RIGHT;
				fingers.mouse(place, 0);
				fingers.mouse(place, button);
				between(what, thing);
				fingers.mouse(place, 0);
				fingers.mouseTaken();
				how = button == LEFT ? "left" : "right";
			}
			this.card.shift = false;
			PlayedTargetsByChanceTest.this.reached.add(how);
			return how + " on " + name(at) + " " + what;
		}

		private String name(final CWidget widget) {
			return widget instanceof CUnit ? ((CUnit) widget).getTypeId() + " of " + ((CUnit) widget).getPlayerIndex()
					: widget.getClass().getSimpleName();
		}

		private String befallNow(final RenderWidget thing) {
			return new String[] { "dies", "goes", "hides", "is unseen", "changes hands", "changes" }[this.random.nextInt(6)];
		}

		private void between(final String what, final RenderWidget thing) {
			if (!what.isEmpty()) {
				befall(what, thing);
				if (this.random.nextBoolean()) {
					step(1);
				}
			}
		}

		private void befall(final String what, final RenderWidget thing) {
			final CWidget widget = thing.getSimulationWidget();
			if (widget.isDead()) {
				return;
			}
			this.changed = true;
			PlayedTargetsByChanceTest.this.reached.add(widget.getClass().getSimpleName() + " " + what);
			final CUnit unit = widget instanceof CUnit ? (CUnit) widget : null;
			switch (what) {
			case "dies":
				widget.setLife(this.game, 0);
				break;
			case "goes":
				if (unit != null) {
					this.game.removeUnit(unit);
					this.ui.removedUnit(unit);
				}
				else if (widget instanceof CItem) {
					this.game.removeItem((CItem) widget);
				}
				else {
					this.game.removeDestructable((CDestructable) widget);
				}
				this.things.remove(thing);
				break;
			case "hides":
				if (unit != null) {
					unit.setHidden(!unit.isHidden());
				}
				else if (widget instanceof CItem) {
					((CItem) widget).setHidden(!((CItem) widget).isHidden());
				}
				break;
			case "is unseen":
				if (unit != null) {
					unit.addStateModBuff(new StateModBuff(StateModBuffType.INVISIBLE, 1));
					unit.computeUnitState(this.game, StateModBuffType.INVISIBLE);
				}
				break;
			case "changes hands":
				if (unit != null) {
					unit.changeOwner(this.game, 1 - unit.getPlayerIndex(), true);
				}
				break;
			default:
				if ((unit != null) && !unit.isBuilding() && !unit.isHero()) {
					unit.setTypeId(this.game, War3ID.fromString(this.random.nextBoolean() ? "xa01" : "xf04"), true);
				}
				break;
			}
		}

		private String act() {
			final int chance = this.random.nextInt(100);
			if (chance < 35) {
				return point();
			}
			if (chance < 60) {
				return press();
			}
			if (chance < 65) {
				return lift();
			}
			if (chance < 73) {
				final List<RenderUnit> chosen = new ArrayList<>();
				for (int i = this.random.nextInt(3); i >= 0; i--) {
					final RenderWidget thing = thing();
					if ((thing instanceof RenderUnit) && !chosen.contains(thing) && !thing.getSimulationWidget().isDead()
							&& (((CUnit) thing.getSimulationWidget()).getPlayerIndex() == 0)
							&& !((CUnit) thing.getSimulationWidget()).isHidden()) {
						chosen.add((RenderUnit) thing);
					}
				}
				this.ui.input.selectUnits(chosen);
				return "select " + chosen.size();
			}
			if (chance < 92) {
				step(1 + this.random.nextInt(this.random.nextInt(8) == 0 ? 150 : 20));
				return "step";
			}
			final RenderWidget thing = thing();
			final String what = befallNow(thing);
			befall(what, thing);
			return name(thing.getSimulationWidget()) + " " + what;
		}

		private String run() {
			try {
				for (int i = 0; i < ACTS; i++) {
					this.done.add(act());
					if (!this.wrong.isEmpty()) {
						return this.wrong.get(0) + told();
					}
					if ((this.ui.activeCommand != null) && !this.ui.selectedUnits.contains(this.ui.activeCommandUnit)) {
						return "a command of a unit that is not selected" + told();
					}
				}
				this.card.stage.fingers.mouse(this.card.pixel(300, 900), 0);
				this.card.stage.fingers.pass(800);
				step(2);
				final List<String> left = PlayedTouchTest.left(this.card);
				return left.isEmpty() ? "" : left + told();
			}
			catch (final RuntimeException | AssertionError exc) {
				final StringBuilder at = new StringBuilder(exc.toString());
				for (int j = 0; (j < 9) && (j < exc.getStackTrace().length); j++) {
					at.append(" < ").append(exc.getStackTrace()[j].getFileName()).append(':')
							.append(exc.getStackTrace()[j].getLineNumber());
				}
				return at + told();
			}
		}

		private String told() {
			return " after " + this.done.subList(Math.max(0, this.done.size() - 12), this.done.size());
		}
	}

	@Test
	void anOrderGoesOnlyToWhatThePlayerSees() throws IOException {
		final List<String> faults = new ArrayList<>();
		for (int seed = 0; seed < SEEDS; seed++) {
			try (PlayedCard card = new PlayedCard(this.saves, (seed % 2) == 0 ? TouchLayout.CLASSIC : TouchLayout.SMART)) {
				final String fault = new Play(card, seed).run();
				if (!fault.isEmpty()) {
					faults.add(seed + ": " + fault);
				}
			}
		}
		System.out.println("REACHED " + this.reached);
		assertEquals("", String.join("\n", faults));
		assertTrue(this.reached.containsAll(List.of("CUnit", "CDestructable", "CItem", "finger", "left", "right",
				"issueDropItemAtPointOrder", "issueDropItemAtTargetOrder", "CUnit is unseen", "CDestructable goes",
				"CItem hides")), this.reached.toString());
	}
}
