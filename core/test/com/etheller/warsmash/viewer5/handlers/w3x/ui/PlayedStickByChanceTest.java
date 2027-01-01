package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.SteadyClock;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;

/**
 * The stick of the Hero Arena scheme held for a while and let go, between walls and in a crowd, while two other fingers
 * hold the camera, with the orders coming to the game at once or turns later: only the hero walks, he walks all the
 * time he has room, and he stands when the stick is let go.
 */
class PlayedStickByChanceTest {
	private static final int SEEDS = 60;
	private static final int FRAME_MS = 16;

	@TempDir
	Path saves;

	private int orders;
	private int mostInASecond;

	private final class Play implements AutoCloseable {
		private final PlayedCard card;
		private final Random random;
		private final int delay;
		private final ArrayDeque<Object[]> underway = new ArrayDeque<>();
		private final List<RenderUnit> units = new ArrayList<>();
		private final List<Integer> given = new ArrayList<>();
		private final List<String> wrong = new ArrayList<>();
		private int step;
		private long millis;
		private long orderedAt;
		private CUnit hero;

		private Play(final int seed, final int delay) throws IOException {
			this.random = new Random(seed);
			this.delay = delay;
			this.card = new PlayedCard(PlayedStickByChanceTest.this.saves, TouchLayout.HERO_ARENA);
			this.card.stage.viewer.things.clear();
			TestObjects.set(this.card.stage.viewer.worldScene.camera, "rect",
					new Rectangle(0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight()));
			TestObjects.set(this.card.stage.viewer.worldScene, "covered", new Rectangle());
			TestObjects.set(this.card.stage.viewer, "units", this.units);
			TestObjects.set(this.card.ui.minimapPanel, "pingScene", this.card.stage.viewer.worldScene);
			this.card.world.game().getPlayer(0).setAlliance(1, CAllianceType.PASSIVE, true);
			this.card.world.game().getPlayer(1).setAlliance(0, CAllianceType.PASSIVE, true);
			this.hero = add("Xh02", 0, 700, 700).getSimulationUnit();
			PlayedTouchTest.watchOrders(this.card, (CPlayerUnitOrderListener) Proxy.newProxyInstance(
					getClass().getClassLoader(), new Class<?>[] { CPlayerUnitOrderListener.class },
					(proxy, method, arguments) -> {
						ordered(method, arguments);
						return null;
					}));
			choose(this.units.get(0));
			go(2);
		}

		private RenderUnit add(final String type, final int player, final float x, final float y) {
			final RenderUnit unit = this.card.seen(type, player, x, y);
			this.units.add(unit);
			return unit;
		}

		private void choose(final RenderUnit unit) {
			this.card.ui.input.selectUnits(new ArrayList<>(List.of(unit)));
			this.hero = unit.getSimulationUnit();
		}

		private void ordered(final Method method, final Object[] arguments) {
			if (!method.getName().startsWith("issue")) {
				return;
			}
			if ((int) arguments[2] == OrderIds.move) {
				this.given.add(this.step);
				this.orderedAt = this.millis;
			}
			if (!arguments[0].equals(this.hero.getHandleId()) && ((int) arguments[2] == OrderIds.move)) {
				this.wrong.add("another than the hero walks");
			}
			this.underway.add(new Object[] { this.step + this.delay, method, arguments });
		}

		private void go(final int steps) {
			for (int i = 0; i < steps; i++) {
				this.step++;
				while (!this.underway.isEmpty() && ((int) this.underway.peek()[0] <= this.step)) {
					final Object[] order = this.underway.poll();
					try {
						((Method) order[1]).invoke(this.card.world.orders(), (Object[]) order[2]);
					}
					catch (final IllegalAccessException | InvocationTargetException exc) {
						throw new AssertionError(exc);
					}
				}
				this.card.world.steps(1);
				this.card.ui.runSimulationCalls();
				this.card.ui.commands.frames().inputsChanged();
				for (final RenderUnit unit : this.units) {
					final CUnit there = unit.getSimulationUnit();
					this.card.stage.viewer.things.put(unit, new Vector2(there.getX(), there.getY()));
				}
				for (int frame = 0; frame < 3; frame++) {
					this.millis += FRAME_MS;
					age();
					this.card.stage.fingers.pass(FRAME_MS);
				}
			}
		}

		/** The stick reads the clock of the device, which does not go at the pace of these steps. */
		private void age() {
			final Object stick = TestObjects.get(this.card.ui, "stick");
			if (stick != null) {
				TestObjects.set(stick, "lastMs", SteadyClock.millis() - (this.millis - this.orderedAt));
			}
		}

		private float[] stick() {
			return this.card.stage.fingers.middle(this.card.stage.fingers.windows.hud.part("arena stick").at);
		}

		private float[] lean(final double way) {
			final float[] middle = stick();
			return new float[] { middle[0] + (float) (100 * Math.cos(way)), middle[1] + (float) (100 * Math.sin(way)) };
		}

		@Override
		public void close() {
			this.card.close();
		}
	}

	private static String at(final CUnit unit) {
		return unit.getX() + " " + unit.getY();
	}

	private String byChance(final int seed) throws IOException {
		try (Play play = new Play(seed, (seed % 3) * 3)) {
			final Random random = play.random;
			for (int i = 0; i < 6; i++) {
				play.add("xb02", 1, 500 + (random.nextInt(8) * 128), random.nextBoolean() ? 1000 : 400);
			}
			for (int i = 0; i < 12; i++) {
				play.add(i < 6 ? "xf04" : "xs02", i % 2, 600 + random.nextInt(500), 550 + random.nextInt(300));
			}
			final boolean camera = random.nextInt(3) == 0;
			play.go(2);
			float[] at = play.stick();
			final GameFingers fingers = play.card.stage.fingers;
			for (int hold = 0; hold < 5; hold++) {
				if (camera) {
					fingers.down(1, play.card.pixel(900, 950));
					fingers.down(2, play.card.pixel(1000, 950));
				}
				double way = random.nextDouble() * 2 * Math.PI;
				at = play.stick();
				fingers.down(0, at);
				final int turns = 1 + random.nextInt(4);
				final int before = play.given.size();
				for (int turn = 0; turn < turns; turn++) {
					final float[] to = play.lean(way);
					fingers.glide(0, at, to);
					at = to;
					if (camera) {
						fingers.glide(1, play.card.pixel(900, 950), play.card.pixel(850 + (turn * 20), 900));
					}
					play.go(random.nextInt(25));
					way += random.nextDouble() * 3;
				}
				this.orders += play.given.size() - before;
				fingers.up(0, at);
				if (camera) {
					fingers.up(1, play.card.pixel(850, 900));
					fingers.up(2, play.card.pixel(1000, 950));
				}
				final int lifted = play.given.size();
				play.go(play.delay + 2);
				final String stood = at(play.hero);
				play.go(10);
				if (!stood.equals(at(play.hero)) || (play.hero.getCurrentOrderId() != 0)) {
					return "walks on from " + stood + " to " + at(play.hero) + " order " + play.hero.getCurrentOrderId();
				}
				if (play.given.size() != lifted) {
					return "ordered after the stick was let go";
				}
				if (!play.wrong.isEmpty()) {
					return play.wrong.get(0);
				}
			}
			for (int i = 0; i < play.given.size(); i++) {
				int count = 0;
				while (((i + count) < play.given.size()) && ((play.given.get(i + count) - play.given.get(i)) < 20)) {
					count++;
				}
				this.mostInASecond = Math.max(this.mostInASecond, count);
			}
			return "";
		}
	}

	@Test
	void theHeroWalksWhileTheStickIsHeldAndStandsWhenItIsLetGo() throws IOException {
		final List<String> faults = new ArrayList<>();
		for (int seed = 0; seed < SEEDS; seed++) {
			final String fault = byChance(seed);
			if (!fault.isEmpty()) {
				faults.add(seed + ": " + fault);
			}
		}
		assertEquals("", String.join("\n", faults));
		assertTrue(this.mostInASecond <= 9, "orders in a second: " + this.mostInASecond);
		assertTrue(this.orders > 1500, "orders: " + this.orders);
	}

	/**
	 * The hero never stands between two orders of the stick. Each order costs him a part of a step, as the first tick of
	 * a new walk does: with these a hero on the stick comes nine tenths of the way of one sent there by a click.
	 */
	@Test
	void aHeroOnTheStickNeverStandsBetweenTwoOrders() throws IOException {
		for (final int delay : new int[] { 0, 3, 6, 10, 14 }) {
			try (Play play = new Play(1, delay)) {
				final float[] middle = play.stick();
				play.card.stage.fingers.down(0, middle);
				play.card.stage.fingers.glide(0, middle, play.lean(0));
				play.go(delay + 20);
				final float startX = play.hero.getX();
				final int startGiven = play.given.size();
				float least = Float.MAX_VALUE;
				float most = 0;
				for (int i = 0; i < 60; i++) {
					final float x = play.hero.getX();
					play.go(1);
					least = Math.min(least, play.hero.getX() - x);
					most = Math.max(most, play.hero.getX() - x);
				}
				final float way = (play.hero.getX() - startX) / (60 * most);
				assertTrue(least > (0.35f * most), "delay " + delay + ": a step of " + least + " beside " + most);
				assertTrue(way > 0.89f, "delay " + delay + ": only " + way + " of the way");
				final int orders = play.given.size() - startGiven;
				assertTrue((orders >= 8) && (orders <= 11), "orders in 2.9 seconds: " + orders);
			}
		}
	}

	/** Another hero chosen under the finger walks on with the stick, the first one stands. */
	@Test
	void theStickGoesOnWithTheHeroChosenMeanwhile() throws IOException {
		for (final int delay : new int[] { 0, 4 }) {
			try (Play play = new Play(1, delay)) {
				final CUnit first = play.hero;
				final RenderUnit second = play.add("Xh02", 0, 700, 900);
				play.go(2);
				final float[] middle = play.stick();
				play.card.stage.fingers.down(0, middle);
				play.card.stage.fingers.glide(0, middle, play.lean(0));
				play.go(delay + 5);
				assertEquals(OrderIds.move, first.getCurrentOrderId());
				play.choose(second);
				play.go(delay + 8);
				final String stood = at(first);
				play.go(8);
				assertEquals(stood, at(first));
				assertEquals(0, first.getCurrentOrderId());
				assertEquals(OrderIds.move, play.hero.getCurrentOrderId());
				assertEquals(List.of(), play.wrong);
				play.card.stage.fingers.up(0, play.lean(0));
				play.go(delay + 2);
				assertEquals(0, play.hero.getCurrentOrderId());
			}
		}
	}
}
