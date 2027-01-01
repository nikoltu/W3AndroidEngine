package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.input.touch.PointerEvent;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.input.touch.VirtualModifiers;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;

/**
 * Fingers, a pen, a mouse and the keys that go with them used in turn and at once in one game. Afterwards nothing is
 * held, and each of them does what it does in a game in which nothing was touched before.
 */
class DevicesInTurnTest {
	private static final int GAMES = 60;
	private static final int ACTS = 40;
	private static final int PEN = 7;
	private static final int SPOTS = 4;

	@TempDir
	Path saves;

	private final class Game implements AutoCloseable {
		private final PlayedCard card;
		private final GameFingers fingers;
		private final Random random;
		private final List<RenderUnit> units = new ArrayList<>();
		private final Map<Integer, float[]> down = new HashMap<>();
		private final List<String> orders = new ArrayList<>();
		private final List<String> story = new ArrayList<>();
		private final float[] button;
		private int buttons;

		private Game(final TouchLayout layout, final int seed) throws IOException {
			this.card = new PlayedCard(DevicesInTurnTest.this.saves, layout);
			this.fingers = this.card.stage.fingers;
			this.random = new Random(seed);
			this.card.stage.viewer.things.clear();
			this.units.add(this.card.seen("xf04", 0, 700, 700));
			this.units.add(this.card.seen("xf04", 0, 900, 700));
			this.units.add(this.card.seen("xf04", 2, 1100, 700));
			PlayedTouchTest.watchOrders(this.card, (CPlayerUnitOrderListener) Proxy.newProxyInstance(
					getClass().getClassLoader(), new Class<?>[] { CPlayerUnitOrderListener.class },
					(proxy, method, arguments) -> {
						if (method.getName().startsWith("issue")) {
							this.orders.add(method.getName() + Arrays.deepToString(arguments));
						}
						return method.getReturnType() == boolean.class ? (Object) false : null;
					}));
			this.card.grid();
			TestObjects.set(this.card.stage.viewer.worldScene.camera, "rect",
					new Rectangle(0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight()));
			TestObjects.set(this.card.stage.viewer.worldScene, "covered", new Rectangle());
			clean();
			this.button = layout == TouchLayout.HERO_ARENA
					? this.fingers.middle(this.fingers.windows.hud.part("arena minimap").at)
					: this.card.at(this.card.button(OrderIds.stop));
		}

		private void frame() {
			if (this.card.ui.arenaHud != null) {
				this.card.frame();
			}
			this.card.ui.commands.frames().inputsChanged();
			this.card.draw();
		}

		private float[] spot(final int spot) {
			return spot < this.units.size()
					? this.card.pixel(this.units.get(spot).getSimulationUnit().getX(), this.units.get(spot).getSimulationUnit().getY())
					: this.card.pixel(900, 500);
		}

		private float[] place() {
			if (this.random.nextInt(4) == 0) {
				return this.button;
			}
			final float[] at = spot(this.random.nextInt(SPOTS));
			return new float[] { at[0] + this.random.nextInt(9), at[1] + this.random.nextInt(9) };
		}

		private void hold(final int id) {
			this.fingers.tool = id == PEN ? PointerEvent.Tool.STYLUS : PointerEvent.Tool.FINGER;
		}

		private void pointer(final int id) {
			hold(id);
			final float[] held = this.down.get(id);
			final float[] at = place();
			if (held == null) {
				this.down.put(id, at);
				this.fingers.down(id, at);
				this.story.add("down " + id);
			}
			else if (this.random.nextInt(3) == 0) {
				this.down.put(id, at);
				this.fingers.move(id, at);
				this.story.add("move " + id);
			}
			else {
				this.fingers.up(id, this.down.remove(id));
				this.story.add("up " + id);
			}
		}

		private void mouse(final int with) {
			this.buttons = with;
			this.fingers.mouse(place(), with);
			this.story.add("mouse " + with);
		}

		private void play() {
			for (int i = 0; i < ACTS; i++) {
				final int act = this.random.nextInt(9);
				if (act < 3) {
					pointer(this.random.nextInt(2));
				}
				else if (act == 3) {
					pointer(PEN);
				}
				else if (act < 6) {
					mouse(this.buttons != 0 ? 0 : this.random.nextInt(3));
				}
				else if (act == 6) {
					this.card.shift = this.random.nextBoolean();
					this.card.control = this.random.nextBoolean();
					this.story.add("shift " + this.card.shift + " control " + this.card.control);
				}
				else if ((act == 7) && (this.card.ui.activeCommand == null)) {
					this.card.ui.input.selectUnits(new ArrayList<>(List.of(this.units.get(0))));
					frame();
					this.card.press(this.card.button(OrderIds.patrol));
					this.story.add("aim");
				}
				else {
					this.fingers.pass(this.random.nextInt(900));
					this.story.add("time");
				}
				frame();
			}
			for (final int id : new ArrayList<>(this.down.keySet())) {
				hold(id);
				this.fingers.up(id, this.down.remove(id));
			}
			if (this.buttons != 0) {
				mouse(0);
			}
			this.fingers.pass(1500);
		}

		private void clean() {
			this.card.shift = false;
			this.card.control = false;
			// The wall clock hardly moves here, and two clicks would be one on all units of the kind.
			TestObjects.set(this.card.ui.input, "lastClickUnit", null);
			this.card.ui.activeCommand = null;
			this.card.ui.activeCommandUnit = null;
			this.card.ui.activeCommandOrderId = -1;
			this.card.ui.input.selectUnits(new ArrayList<>(List.of(this.units.get(0))));
			frame();
			this.fingers.answered();
			this.orders.clear();
		}

		/** One plain use of each, always from the same start. */
		private List<String> probe() {
			final List<String> done = new ArrayList<>();
			for (int spot = 0; spot < SPOTS; spot++) {
				for (final String device : new String[] { "finger", "mouse", "right button", "pen", "mouse with Shift" }) {
					clean();
					final float[] at = spot(spot);
					if (device.equals("finger") || device.equals("pen")) {
						final int id = device.equals("pen") ? PEN : 0;
						hold(id);
						this.fingers.down(id, at);
						this.fingers.up(id, at);
					}
					else {
						this.card.shift = device.endsWith("Shift");
						this.fingers.mouse(at, 0);
						this.fingers.mouse(at, device.startsWith("right") ? 2 : 1);
						this.fingers.mouse(at, 0);
					}
					// A finger counts for nothing for a moment after the pen was near.
					this.fingers.pass(2000);
					final List<Integer> chosen = new ArrayList<>();
					for (final RenderUnit unit : this.card.ui.selectedUnits) {
						chosen.add(this.units.indexOf(unit));
					}
					done.add(device + " " + spot + " chose " + chosen + " ordered " + this.orders);
				}
			}
			return done;
		}

		/** One whole use of one of them, which may give one order and no second one. */
		private String gesture() {
			clean();
			final boolean aims = this.random.nextInt(3) == 0;
			if (aims) {
				this.card.press(this.card.button(OrderIds.patrol));
				frame();
			}
			final float[] at = spot(this.random.nextInt(SPOTS));
			final int device = this.random.nextInt(4);
			final String story;
			if (device == 3) {
				final int with = 1 + this.random.nextInt(2);
				this.card.shift = this.random.nextInt(4) == 0;
				this.fingers.mouse(at, 0);
				this.fingers.mouse(at, with);
				frame();
				this.fingers.mouse(at, 0);
				story = "mouse " + with;
			}
			else {
				final int id = device == 2 ? PEN : 0;
				final int taps = 1 + this.random.nextInt(2);
				final int time = this.random.nextInt(3) == 0 ? 700 : 40;
				for (int i = 0; i < taps; i++) {
					hold(id);
					this.fingers.down(id, at);
					this.fingers.pass(time);
					frame();
					this.fingers.up(id, at);
					this.fingers.pass(50);
				}
				story = (device == 2 ? "pen " : "finger ") + taps + " of " + time;
			}
			this.fingers.pass(this.random.nextBoolean() ? 20 : 700);
			frame();
			return (aims ? "aimed " : "") + story;
		}

		@Override
		public void close() {
			this.card.close();
		}
	}

	@Test
	void afterAnyUseOfThemTogetherEachWorksAsInANewGame() throws IOException {
		final TreeSet<String> faults = new TreeSet<>();
		for (final TouchLayout layout : TouchLayout.values()) {
			final List<String> expected;
			try (Game game = new Game(layout, 0)) {
				expected = game.probe();
			}
			assertTrue(expected.toString().contains("issue") && expected.toString().contains("chose [0, 1]"),
					expected.toString());
			for (int seed = 0; seed < GAMES; seed++) {
				try (Game game = new Game(layout, seed)) {
					game.play();
					final String at = layout + " " + seed + " " + game.story + ": ";
					if (!game.fingers.atRest() || VirtualModifiers.isShiftDown()) {
						faults.add(at + "held");
						continue;
					}
					final List<String> found = game.probe();
					for (int i = 0; i < expected.size(); i++) {
						if (!expected.get(i).equals(found.get(i))) {
							faults.add(at + found.get(i) + " instead of " + expected.get(i));
							break;
						}
					}
				}
			}
		}
		assertEquals("", String.join("\n", faults));
	}

	/** In both schemes of the game, whichever of them was used just before. */
	@Test
	void noUseOfAnyOfThemGivesItsOrderTwice() throws IOException {
		final TreeSet<String> faults = new TreeSet<>();
		int ordered = 0;
		for (final TouchLayout layout : new TouchLayout[] { TouchLayout.CLASSIC, TouchLayout.DOUBLE_TAP }) {
			for (int seed = 0; seed < GAMES; seed++) {
				try (Game game = new Game(layout, seed)) {
					String before = "nothing";
					for (int i = 0; i < ACTS; i++) {
						final String story = game.gesture();
						final int most = story.startsWith("finger 2 of 700") || story.startsWith("pen 2 of 700")
								|| story.startsWith("aimed finger 2") || story.startsWith("aimed pen 2") ? 2 : 1;
						if (game.orders.size() > most) {
							faults.add(layout + " " + story + " after " + before + ": " + game.orders);
						}
						ordered += game.orders.size();
						if (!game.fingers.atRest()) {
							faults.add(layout + " " + story + " after " + before + ": held");
						}
						before = story;
					}
				}
			}
		}
		assertTrue(ordered > 500, "only " + ordered);
		assertEquals("", String.join("\n", faults));
	}
}
