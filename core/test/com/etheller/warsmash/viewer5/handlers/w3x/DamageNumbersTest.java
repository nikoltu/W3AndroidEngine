package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GameOptions;

class DamageNumbersTest {
	private static final int ME = 2;
	private static final int FOE = 5;

	private final CUnit unit = TestObjects.allocate(CUnit.class);
	private final RenderUnit peer = TestObjects.allocate(RenderUnit.class);
	private final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
	private final War3MapRenderController controller = TestObjects.allocate(War3MapRenderController.class);
	private DamageNumbers numbers;
	private Object optionsBefore;

	@BeforeEach
	void setUp() {
		final GameOptions options = TestObjects.allocate(GameOptions.class);
		this.optionsBefore = TestObjects.get(options, "current");
		TestObjects.set(options, "values", new HashMap<>(Map.of("damageNumbers", 1)));
		TestObjects.set(options, "current", options);
		this.numbers = new DamageNumbers();
		TestObjects.set(this.viewer, "damageNumbers", this.numbers);
		TestObjects.set(this.viewer, "localPlayerIndex", ME);
		TestObjects.set(this.viewer, "unitToRenderPeer", new HashMap<>(Map.of(this.unit, this.peer)));
		TestObjects.set(this.controller, "viewer", this.viewer);
		TestObjects.set(this.peer, "location", new float[] { 1, 2, 3 });
		TestObjects.set(this.peer, "shownToLocalPlayer", true);
	}

	@AfterEach
	void tearDown() {
		TestObjects.set(TestObjects.allocate(GameOptions.class), "current", this.optionsBefore);
	}

	/** The numbers there are to see, in the order they were made. */
	private List<DamageNumbers.Number> drawn() {
		final List<DamageNumbers.Number> drawn = new ArrayList<>();
		for (int i = 0; i < DamageNumbers.MOST; i++) {
			if (this.numbers.get(i).isDrawn()) {
				drawn.add(this.numbers.get(i));
			}
		}
		return drawn;
	}

	private List<String> texts() {
		return drawn().stream().map(number -> number.getText().toString()).collect(Collectors.toList());
	}

	@Test
	void onlyTheHitsOfAndOnOwnUnitsAreShown() {
		this.controller.unitHurt(this.unit, FOE, -1, 10, false);
		this.controller.unitHurt(this.unit, -1, FOE, 10, false);
		assertEquals(List.of(), texts());
		this.controller.unitHurt(this.unit, FOE, ME, 24.6f, false);
		assertEquals(List.of("25"), texts());
		assertFalse(drawn().get(0).isTaken());
		this.controller.unitHurt(this.unit, ME, FOE, 7, false);
		assertEquals(List.of("25", "7"), texts());
		assertTrue(drawn().get(1).isTaken());
	}

	@Test
	void theHitsOfAStepOnOneUnitAreOneNumber() {
		final RenderUnit other = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(other, "location", new float[] { 4, 5, 6 });
		TestObjects.set(other, "shownToLocalPlayer", true);
		for (int i = 0; i < 50; i++) {
			this.controller.unitHurt(this.unit, -1, ME, 10.4f, false);
			this.numbers.add(0.4f, false, other);
		}
		assertEquals(List.of("520", "20"), texts());
		assertEquals(1, drawn().get(0).getX());
		assertEquals(4, drawn().get(1).getX());
		this.numbers.update(0.016f);
		this.controller.unitHurt(this.unit, -1, ME, 10, false);
		assertEquals(List.of("520", "20", "10"), texts(), "the next step has a number of its own");
	}

	@Test
	void aHitTakesNoMemory() {
		final com.sun.management.ThreadMXBean memory = (com.sun.management.ThreadMXBean) ManagementFactory
				.getThreadMXBean();
		final long thread = Thread.currentThread().getId();
		long least = Long.MAX_VALUE;
		for (int round = 0; round < 20; round++) {
			final long before = memory.getThreadAllocatedBytes(thread);
			for (int i = 0; i < 1000; i++) {
				this.controller.unitHurt(this.unit, -1, ME, 137.5f, false);
				this.controller.unitHurt(this.unit, ME, -1, 1234567, false);
				if ((i % 3) == 0) {
					this.numbers.update(0.016f);
				}
			}
			least = Math.min(least, memory.getThreadAllocatedBytes(thread) - before);
		}
		assertTrue(least < 1000, least + " bytes for 2000 hits");
	}

	@Test
	void nothingIsShownOverAUnitOutOfSightOrWithTheOptionOff() {
		TestObjects.set(this.peer, "shownToLocalPlayer", false);
		this.controller.unitHurt(this.unit, FOE, ME, 10, false);
		TestObjects.set(this.peer, "shownToLocalPlayer", true);
		GameOptions.get().setDamageNumbers(false);
		this.controller.unitHurt(this.unit, FOE, ME, 10, false);
		assertEquals(0, this.numbers.getAlive());
		GameOptions.get().setDamageNumbers(true);
		this.controller.unitHurt(this.unit, FOE, ME, 10, false);
		assertEquals(List.of("10"), texts());
		TestObjects.set(this.peer, "shownToLocalPlayer", false);
		assertEquals(List.of(), texts(), "the unit has gone into the fog");
		TestObjects.set(this.peer, "shownToLocalPlayer", true);
		assertEquals(List.of("10"), texts());
	}

	@Test
	void withMoreHitsThanNumbersTheOldestMakesRoom() {
		for (int i = 1; i <= (DamageNumbers.MOST + 5); i++) {
			this.numbers.add(i, false, this.peer);
			this.numbers.update(0.001f);
		}
		assertEquals(DamageNumbers.MOST, this.numbers.getAlive());
		final List<String> texts = texts();
		assertFalse(texts.contains("5"));
		assertTrue(texts.contains("6"));
		assertTrue(texts.contains(Integer.toString(DamageNumbers.MOST + 5)));
	}

	@Test
	void aNumberRisesFadesAndIsGone() {
		this.numbers.add(0.4f, false, this.peer);
		assertEquals(List.of(), texts());
		this.numbers.update(0.01f);
		assertEquals(0, this.numbers.getAlive());
		this.numbers.add(12, false, this.peer);
		final DamageNumbers.Number number = drawn().get(0);
		this.numbers.update(0.5f);
		final float risen = number.getRise();
		assertTrue(risen > 0);
		assertEquals(1, number.getAlpha());
		this.numbers.update(0.3f);
		assertTrue(number.getRise() > risen);
		assertEquals(0.5f, number.getAlpha(), 1e-4f);
		this.numbers.update(0.3f);
		assertFalse(number.isDrawn());
		assertEquals(0, this.numbers.getAlive());
		this.numbers.update(0.3f);
		assertEquals(0, this.numbers.getAlive());
		this.numbers.add(12, false, this.peer);
		this.numbers.clear();
		assertEquals(0, this.numbers.getAlive());
		assertEquals(List.of(), texts());
	}

	@Test
	void healsOfOwnUnitsAreGreenSumsOfWhatComesStepByStep() {
		this.controller.unitHealed(this.unit, FOE, 50);
		assertEquals(List.of(), texts());
		for (int i = 0; i < 6; i++) {
			this.controller.unitHealed(this.unit, ME, 0.3f);
			this.numbers.update(0.05f);
		}
		assertEquals(List.of("+2"), texts());
		assertEquals(DamageNumbers.Kind.HEALED, drawn().get(0).getKind());
		this.controller.unitHurt(this.unit, ME, FOE, 4, false);
		assertEquals(2, drawn().size(), "a hit is no heal");
		this.numbers.update(0.5f);
		this.controller.unitHealed(this.unit, ME, 80);
		assertTrue(texts().contains("+80"));
	}

	@Test
	void aSumWithACriticalHitIsACriticalOne() {
		this.controller.unitHurt(this.unit, FOE, ME, 10, false);
		assertFalse(drawn().get(0).isCritical());
		this.controller.unitHurt(this.unit, FOE, ME, 30, true);
		this.controller.unitHurt(this.unit, FOE, ME, 5, false);
		assertEquals(List.of("45"), texts());
		assertTrue(drawn().get(0).isCritical());
	}

	@Test
	void theNumbersMoveLikeTheTextsOfTheGame() {
		this.numbers.moveLike(new TextTagConfig(null, new float[] { 0, 0.03f, 0 }, 2, 1, 0.024f),
				new TextTagConfig(null, new float[] { 0.01f, 0.04f, 0 }, 5, 3, 0.024f));
		this.controller.unitHurt(this.unit, FOE, ME, 10, false);
		final DamageNumbers.Number ordinary = drawn().get(0);
		final RenderUnit other = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(other, "location", new float[3]);
		TestObjects.set(other, "shownToLocalPlayer", true);
		this.numbers.add(20, DamageNumbers.Kind.DEALT, true, other);
		final DamageNumbers.Number critical = drawn().get(1);
		final float side = critical.getSide();
		this.numbers.update(1.5f);
		assertEquals(0.045f, ordinary.getRise(), 1e-5f);
		assertEquals(0.5f, ordinary.getAlpha(), 1e-5f);
		assertEquals(0.06f, critical.getRise(), 1e-5f);
		assertEquals(0.015f, critical.getSide() - side, 1e-5f);
		assertEquals(1, critical.getAlpha());
		this.numbers.update(0.6f);
		assertFalse(ordinary.isDrawn());
		assertTrue(critical.isDrawn());
	}

	/** What a step brings in which 300 fighters hit each other, and the frames after it. */
	@Test
	void aFightOfThreeHundredTakesNoMemory() {
		final Map<CUnit, RenderUnit> peers = new HashMap<>();
		final CUnit[] units = new CUnit[300];
		for (int i = 0; i < units.length; i++) {
			units[i] = TestObjects.allocate(CUnit.class);
			TestObjects.set(units[i], "handleId", i);
			final RenderUnit unitPeer = TestObjects.allocate(RenderUnit.class);
			TestObjects.set(unitPeer, "location", new float[] { i, i, 0 });
			TestObjects.set(unitPeer, "shownToLocalPlayer", true);
			peers.put(units[i], unitPeer);
		}
		TestObjects.set(this.viewer, "unitToRenderPeer", peers);
		final com.sun.management.ThreadMXBean memory = (com.sun.management.ThreadMXBean) ManagementFactory
				.getThreadMXBean();
		final long thread = Thread.currentThread().getId();
		long least = Long.MAX_VALUE;
		for (int round = 0; round < 400; round++) {
			final long before = memory.getThreadAllocatedBytes(thread);
			for (int i = 0; i < units.length; i++) {
				this.controller.unitHurt(units[i], (i & 1) == 0 ? ME : FOE, (i & 1) == 0 ? FOE : ME, 10 + i, (i % 7) == 0);
			}
			for (int i = 0; i < 3; i++) {
				this.numbers.update(0.016f);
			}
			least = Math.min(least, memory.getThreadAllocatedBytes(thread) - before);
		}
		assertEquals(DamageNumbers.MOST, this.numbers.getAlive());
		assertTrue(least < 1000, least + " bytes for 300 hits");
	}

	private static RenderUnit standing(final float x, final float y) {
		final RenderUnit unit = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(unit, "location", new float[] { x, y, 0 });
		TestObjects.set(unit, "shownToLocalPlayer", true);
		return unit;
	}

	@Test
	void withMoreHitsThanNumbersTheGreatOnesAndThoseNearTheHeroStay() {
		this.numbers.heroAt(0, 0);
		this.numbers.add(300, false, standing(1800, 0));
		this.numbers.update(0.001f);
		this.numbers.add(25, false, standing(0, 0));
		for (int i = 0; i < (3 * DamageNumbers.MOST); i++) {
			this.numbers.update(0.001f);
			this.numbers.add(24, false, standing(30 + i, 0));
			this.numbers.add(40, false, standing(1800 + i, 0));
		}
		assertEquals(DamageNumbers.MOST, this.numbers.getAlive());
		final List<String> texts = texts();
		assertTrue(texts.contains("300"), texts::toString);
		assertTrue(texts.contains("25"), texts::toString);
		assertFalse(texts.contains("40"), texts::toString);
	}

	private static final float WORLD_HEIGHT = 2300;
	private static final float SIZE = 0.016f / 0.6f;

	/** Puts the numbers where the camera of a game shows them, in heights of the screen. */
	private void placeAll() {
		for (int i = 0; i < DamageNumbers.MOST; i++) {
			final DamageNumbers.Number number = this.numbers.get(i);
			number.unplace();
			if (number.isDrawn()) {
				number.place((number.getX() / WORLD_HEIGHT) + (number.getSide() * 4 / 3),
						(number.getY() * 0.83f / WORLD_HEIGHT) + number.getRise(), SIZE);
			}
		}
	}

	private int placed() {
		int placed = 0;
		for (int i = 0; i < DamageNumbers.MOST; i++) {
			placed += this.numbers.get(i).isPlaced() ? 1 : 0;
		}
		return placed;
	}

	/** Two hundred stand in a block and each is hit once a second and a half. */
	@Test
	void inAFightOfTwoHundredNoNumberLiesOnAnotherAndEnoughAreSeen() {
		final java.util.Random random = new java.util.Random(4);
		final RenderUnit[] units = new RenderUnit[200];
		for (int i = 0; i < units.length; i++) {
			units[i] = standing((i % 20) * 70, (i / 20) * 70);
		}
		this.numbers.heroAt(700, 350);
		long seen = 0;
		long before = 0;
		for (int frame = 0; frame < 1200; frame++) {
			for (final RenderUnit unit : units) {
				if (random.nextInt(90) == 0) {
					this.numbers.add(8 + random.nextInt(40), random.nextBoolean(), unit);
				}
			}
			this.numbers.update(1 / 60f);
			placeAll();
			before += heaped();
			this.numbers.uncrowd();
			seen += placed();
			assertEquals(0, covering(), "frame " + frame);
		}
		assertTrue((before / 1200) >= 8, "no crowd at all");
		assertTrue((seen / 1200) >= 8, "only " + (seen / 1200f));
	}

	/** How many of those to be drawn lie on another one before the choice. */
	private int heaped() {
		int heaped = 0;
		for (int i = 0; i < DamageNumbers.MOST; i++) {
			final DamageNumbers.Number one = this.numbers.get(i);
			for (int j = 0; (j < DamageNumbers.MOST) && one.isDrawn(); j++) {
				final DamageNumbers.Number other = this.numbers.get(j);
				if ((i != j) && other.isDrawn() && (Math.abs(one.getPlaceY() - other.getPlaceY()) < SIZE)
						&& (Math.abs(one.getPlaceX() - other.getPlaceX()) < (SIZE * 1.1f))) {
					heaped++;
					break;
				}
			}
		}
		return heaped;
	}

	private int covering() {
		int covering = 0;
		for (int i = 0; i < DamageNumbers.MOST; i++) {
			final DamageNumbers.Number one = this.numbers.get(i);
			for (int j = i + 1; (j < DamageNumbers.MOST) && one.isPlaced() && (this.numbers.getAlive() > 8); j++) {
				final DamageNumbers.Number other = this.numbers.get(j);
				if (other.isPlaced() && (Math.abs(one.getPlaceY() - other.getPlaceY()) < (SIZE * 0.99f))
						&& (Math.abs(one.getPlaceX() - other.getPlaceX()) < (SIZE * 0.54f
								* (one.getText().length() + other.getText().length()) / 2))) {
					covering++;
				}
			}
		}
		return covering;
	}

	@Test
	void aFewNumbersAreAllDrawn() {
		for (int i = 0; i < 4; i++) {
			this.numbers.add(10 + i, false, standing(i, 0));
		}
		placeAll();
		this.numbers.uncrowd();
		assertEquals(4, placed());
	}
}
