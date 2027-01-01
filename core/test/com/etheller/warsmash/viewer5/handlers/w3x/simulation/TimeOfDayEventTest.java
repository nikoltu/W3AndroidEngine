package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.LongMap;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.scope.trigger.RemovableTriggerEvent;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.interpreter.ast.scope.trigger.TriggerBooleanExpression;
import com.etheller.interpreter.ast.scope.variableevent.CLimitOp;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfigPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.state.CGameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/** When the triggers on the time of day run; a day lasts 480 s, an hour 20 s. */
class TimeOfDayEventTest {
	/** The clock is a float that adds up the steps, so it drifts from the exact time: about 0.1 s in 1000 s. */
	private static final double TOLERANCE = 0.003;
	private static final double DRIFT = 1e-4;

	/** A script timer: it expires at its exact time, which may lie inside a step. */
	private static final class ExactTimer extends CTimer {
		private final Runnable callback;

		private ExactTimer(final Runnable callback) {
			this.callback = callback;
		}

		@Override
		protected boolean isExactTiming() {
			return true;
		}

		@Override
		public void onFire(final CSimulation simulation) {
			this.callback.run();
		}
	}

	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private final GlobalScope scope = new JassProgram().getGlobalScope();
	private final List<Double> firedAt = new ArrayList<>();
	private final List<Float> readThere = new ArrayList<>();
	private Runnable whenFired = () -> {
	};

	TimeOfDayEventTest() {
		TestObjects.set(this.game, "unitSlots", new CUnitSlots());
		for (final String list : new String[] { "units", "newUnits", "removedUnits", "removedDestructables",
				"projectiles", "newProjectiles", "unitInRangeEvents", "addedTimers", "addedOnTickTriggers",
				"removedOnTickTriggers", "postUpdateCallbacks", "runningPostUpdateCallbacks", "scriptTextTags",
				"timeOfDayVariableEvents", "gameStateVariableEvents" }) {
			TestObjects.set(this.game, list, new ArrayList<>());
		}
		TestObjects.set(this.game, "onTickTriggers", new LinkedList<>());
		for (final String map : new String[] { "handleIdToUnit", "handleIdToAbility", "startTypeLastIndices",
				"queuedRequirementUpdates" }) {
			TestObjects.set(this.game, map, new HashMap<>());
		}
		TestObjects.set(this.game, "sharedVisions", new LongMap<>());
		TestObjects.set(this.game, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		TestObjects.set(this.game, "timerQueue", new CTimerQueue());
		TestObjects.set(this.game, "timerFiringExactTime", Double.NaN);
		TestObjects.set(this.game, "timeOfDayScale", 1f);
		TestObjects.set(this.game, "handleIdAllocator", new HandleIdAllocator());
		TestObjects.set(this.game, "terrainDeformations", new CTerrainDeformations());
		TestObjects.set(this.game, "worldCollision", new CWorldCollision(new Rectangle(0, 0, 1024, 1024), 32));
		TestObjects.set(this.game, "pathfindingProcessors", new CPathfindingProcessor[0]);
		TestObjects.set(this.game, "computerCasting", new CComputerCasting());
		TestObjects.set(this.game, "harmfulAreas", new CHarmfulAreas());
		TestObjects.set(this.game, "globalScope", this.scope);
		TestObjects.set(this.game, "simulationRenderController",
				Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { SimulationRenderController.class },
						(proxy, method, args) -> null));
		final CGameplayConstants constants = TestObjects.allocate(CGameplayConstants.class);
		TestObjects.set(constants, "gameDayLength", 480f);
		TestObjects.set(constants, "gameDayHours", 24f);
		TestObjects.set(constants, "dawnTimeGameHours", 6f);
		TestObjects.set(constants, "duskTimeGameHours", 18f);
		TestObjects.set(this.game, "gameplayConstants", constants);
		TestObjects.set(this.game, "players",
				new ArrayList<>(List.of(new CPlayer(null, new float[2], new War3MapConfigPlayer(0, 1), null))));
	}

	private RemovableTriggerEvent on(final CLimitOp op, final double limit) {
		final Trigger trigger = new Trigger();
		trigger.addCondition(new TriggerBooleanExpression() {
			@Override
			public boolean evaluate(final GlobalScope globalScope, final TriggerExecutionScope triggerScope) {
				TimeOfDayEventTest.this.firedAt.add(CTimer.currentTime(TimeOfDayEventTest.this.game));
				TimeOfDayEventTest.this.readThere.add(TimeOfDayEventTest.this.game.getScriptTimeOfDay());
				TimeOfDayEventTest.this.whenFired.run();
				return false;
			}
		});
		return this.game.registerGameStateEvent(this.scope, trigger, CGameState.TIME_OF_DAY, op, limit);
	}

	private void at(final double time, final Runnable callback) {
		new ExactTimer(callback).startAt(this.game, time);
	}

	private void runUntil(final double seconds) {
		while (this.game.getGameTurnTick() < Math.round(seconds / 0.05)) {
			this.game.update();
		}
	}

	private void assertFired(final double... times) {
		assertEquals(times.length, this.firedAt.size(), "fired at " + this.firedAt);
		for (int i = 0; i < times.length; i++) {
			assertEquals(times[i], this.firedAt.get(i), TOLERANCE + (times[i] * DRIFT), "fired at " + this.firedAt);
		}
	}

	@Test
	void firesAtTheMomentTheLimitIsReached() {
		for (final CLimitOp op : new CLimitOp[] { CLimitOp.GREATER_THAN, CLimitOp.GREATER_THAN_OR_EQUAL,
				CLimitOp.EQUAL }) {
			final TimeOfDayEventTest test = new TimeOfDayEventTest();
			test.game.setGameTimeOfDay(8);
			test.on(op, 9);
			test.runUntil(470);
			test.assertFired(20);
			assertTrue(test.readThere.get(0) >= 9, "reads " + test.readThere);
		}
	}

	@Test
	void equalToATimeBetweenTwoStepsIsNotMissed() {
		this.game.setGameTimeOfDay(8);
		on(CLimitOp.EQUAL, 9.02);
		on(CLimitOp.EQUAL, 9.3333);
		runUntil(470);
		assertFired(20.4, 26.666);
	}

	@Test
	void aChangedScaleMovesTheMoment() {
		this.game.setGameTimeOfDay(8);
		on(CLimitOp.GREATER_THAN_OR_EQUAL, 9);
		at(10, () -> this.game.setTimeOfDayScale(2));
		runUntil(30);
		assertFired(15);
	}

	@Test
	void aScaleChangedInTheStepOfTheMomentMovesIt() {
		this.game.setGameTimeOfDay(8);
		on(CLimitOp.EQUAL, 9.002);
		at(20.01, () -> this.game.setTimeOfDayScale(0.5f));
		runUntil(40);
		assertFired(20.07);
	}

	@Test
	void aChangeAtTheVeryMomentNeitherLosesNorRepeatsIt() {
		for (final double time : new double[] { 19.9999, 20, 20.00005, 20.0001, 20.02, 20.05 }) {
			for (final float scale : new float[] { 0.01f, 0.5f, 3 }) {
				final TimeOfDayEventTest test = new TimeOfDayEventTest();
				test.game.setGameTimeOfDay(8);
				test.on(CLimitOp.EQUAL, 9);
				test.at(time, () -> test.game.setTimeOfDayScale(scale));
				test.whenFired = () -> test.game.setTimeOfDayScale(1);
				test.runUntil(60);
				assertEquals(1, test.firedAt.size(), "changed to " + scale + " at " + time + ": " + test.firedAt);
			}
		}
	}

	@Test
	void aStoppedClockHoldsTheMomentBack() {
		this.game.setGameTimeOfDay(8);
		on(CLimitOp.EQUAL, 9.002);
		at(20.02, () -> this.game.setTimeOfDaySuspended(true));
		at(25.01, () -> this.game.setTimeOfDaySuspended(false));
		runUntil(40);
		assertFired(25.03);
	}

	@Test
	void aConditionThatIsTrueAlreadyWaitsForTheNextCrossing() {
		this.game.setGameTimeOfDay(8);
		on(CLimitOp.GREATER_THAN_OR_EQUAL, 6);
		runUntil(960);
		assertFired(440, 920);
	}

	@Test
	void midnightTakesTheValueDown() {
		this.game.setGameTimeOfDay(23.9f);
		on(CLimitOp.LESS_THAN, 5);
		runUntil(400);
		assertFired(2);
	}

	@Test
	void aLimitRightAfterMidnightIsReachedInTheStepOfMidnight() {
		this.game.setGameTimeOfDay(23.9995f);
		on(CLimitOp.EQUAL, 0.0015);
		runUntil(400);
		assertFired(0.04);
	}

	@Test
	void notEqualNeverFires() {
		this.game.setGameTimeOfDay(8);
		on(CLimitOp.NOT_EQUAL, 8);
		on(CLimitOp.NOT_EQUAL, 9);
		at(3, () -> this.game.setGameTimeOfDay(9));
		runUntil(500);
		assertFired();
	}

	@Test
	void aClockSetPastTheLimitFiresBeforeTheNativeReturns() {
		this.game.setGameTimeOfDay(8);
		on(CLimitOp.GREATER_THAN_OR_EQUAL, 12);
		on(CLimitOp.EQUAL, 13);
		on(CLimitOp.EQUAL, 12);
		on(CLimitOp.LESS_THAN, 12);
		at(3.01, () -> {
			this.game.setGameTimeOfDay(13);
			assertFired(3.01, 3.01);
			this.game.setGameTimeOfDay(10);
			assertFired(3.01, 3.01, 3.01);
		});
		runUntil(5);
		assertFired(3.01, 3.01, 3.01);
	}

	@Test
	void aSetClockCountsFromItsNewTime() {
		this.game.setGameTimeOfDay(8);
		on(CLimitOp.EQUAL, 9);
		at(5.02, () -> this.game.setGameTimeOfDay(8.9f));
		at(6.03, () -> this.game.setGameTimeOfDay(8.999f));
		runUntil(30);
		assertFired(6.05);
	}

	@Test
	void aTriggerThatSetsTheClockBackToItsLimitRunsOnce() {
		this.game.setGameTimeOfDay(8);
		on(CLimitOp.EQUAL, 9);
		this.whenFired = () -> this.game.setGameTimeOfDay(9);
		runUntil(30);
		assertFired(20);
	}

	@Test
	void anEventRegisteredExactlyOnTheLimitFires() {
		this.game.setGameTimeOfDay(8);
		on(CLimitOp.GREATER_THAN_OR_EQUAL, 8);
		runUntil(30);
		assertFired(0);
	}

	@Test
	void aRemovedEventDoesNotFire() {
		this.game.setGameTimeOfDay(8);
		final RemovableTriggerEvent event = on(CLimitOp.EQUAL, 9.002);
		at(20.01, event::remove);
		runUntil(30);
		assertFired();
	}

	/** What an ability does at nightfall, counted. */
	private int[] nightfalls() {
		final int[] nights = new int[1];
		this.game.registerTimeOfDayEvent(new CSimulation.TimeOfDayEvent() {
			@Override
			public void fire() {
				nights[0]++;
			}

			@Override
			public boolean isMatching(final double timeOfDay) {
				return (timeOfDay < 6) || (timeOfDay >= 18);
			}
		});
		return nights;
	}

	@Test
	void aSecondEclipseGoesOnWithTheNightOfTheFirst() {
		this.game.setGameTimeOfDay(12);
		runUntil(1);
		final int[] nights = nightfalls();
		on(CLimitOp.LESS_THAN, 6);
		this.game.addFalseTimeOfDay(0, 0, 5);
		runUntil(3);
		assertEquals(1, nights[0]);
		assertEquals(1, this.firedAt.size());
		this.game.addFalseTimeOfDay(0, 0, 5);
		assertEquals(0, this.game.getGameTimeOfDay(), "it is not day again in between");
		assertTrue(this.game.isNight());
		runUntil(7);
		assertTrue(this.game.isNight());
		assertEquals(1, nights[0]);
		assertEquals(1, this.firedAt.size(), "fired at " + this.firedAt);
		runUntil(9);
		assertTrue(this.game.isDay());
	}

	@Test
	void aSecondFalseTimeOfAnotherHourIsReachedOnce() {
		this.game.setGameTimeOfDay(12);
		runUntil(1);
		final int[] nights = nightfalls();
		on(CLimitOp.GREATER_THAN, 19);
		this.game.addFalseTimeOfDay(13, 0, 5);
		runUntil(3);
		this.game.addFalseTimeOfDay(20, 0, 5);
		runUntil(5);
		assertTrue(this.game.isNight());
		assertEquals(1, nights[0]);
		assertEquals(1, this.firedAt.size(), "fired at " + this.firedAt);
	}

	/** Also with the clock stopped, where no step takes the hours of another day off. */
	@Test
	void aClockSetToAnHourOfAnotherDayIsAtThatHour() {
		for (final boolean stopped : new boolean[] { false, true }) {
			this.game.setTimeOfDaySuspended(stopped);
			for (final float[] hours : new float[][] { { 24, 0 }, { 36, 12 }, { 25, 1 }, { -12, 12 }, { -3, 21 }, { 7, 7 } }) {
				this.game.setGameTimeOfDay(hours[0]);
				for (int i = 0; i < 3; i++) {
					final String when = hours[0] + ", step " + i + ", stopped " + stopped;
					assertEquals(hours[1], this.game.getGameTimeOfDay(), 0.02f, when);
					assertEquals((hours[1] >= 6) && (hours[1] < 18), this.game.isDay(), when);
					this.game.update();
				}
			}
		}
	}

	@Test
	void aClockSetToAnHourOfAnotherDayRunsTheTriggersOfThatHour() {
		this.game.setTimeOfDaySuspended(true);
		this.game.setGameTimeOfDay(12);
		on(CLimitOp.LESS_THAN, 6);
		this.game.setGameTimeOfDay(-2);
		assertEquals(0, this.firedAt.size(), "it is ten in the evening");
		on(CLimitOp.LESS_THAN, 20);
		this.game.setGameTimeOfDay(27);
		assertEquals(List.of(3f, 3f), this.readThere);
	}

	@Test
	void aClockThatRunsBackwardsGoesOnBeforeMidnight() {
		this.game.setTimeOfDayScale(-20);
		this.game.setGameTimeOfDay(1);
		on(CLimitOp.LESS_THAN, 23);
		on(CLimitOp.GREATER_THAN, 20);
		on(CLimitOp.LESS_THAN, 17);
		// An hour a second: midnight after one, 23:00 after two, 17:00 after eight.
		runUntil(0.5);
		assertEquals(0.5f, this.game.getScriptTimeOfDay(), 0.01f);
		runUntil(1.5);
		assertEquals(23.5f, this.game.getScriptTimeOfDay(), 0.01f);
		assertEquals(23.5f, this.game.getGameTimeOfDay(), 0.01f);
		runUntil(12);
		assertEquals(13, this.game.getGameTimeOfDay(), 0.02f);
		assertTrue(this.game.isDay());
		assertEquals(3, this.firedAt.size(), "fired at " + this.firedAt);
		assertEquals(1, this.firedAt.get(0), 0.06);
		assertEquals(2, this.firedAt.get(1), 0.06);
		assertEquals(8, this.firedAt.get(2), 0.06);
	}

	@Test
	void aTimerInTheStepOfABackwardMidnightReadsAnHourOfTheDay() {
		this.game.setTimeOfDayScale(-20);
		this.game.setGameTimeOfDay(1);
		final List<Float> read = new ArrayList<>();
		for (final double time : new double[] { 0.96, 0.98, 1.02, 1.04 }) {
			at(time, () -> read.add(this.game.getScriptTimeOfDay()));
		}
		at(1.045, () -> this.game.setTimeOfDayScale(-10));
		runUntil(1.1);
		assertEquals(0.04f, read.get(0), 0.005f);
		assertEquals(0.02f, read.get(1), 0.005f);
		assertEquals(23.98f, read.get(2), 0.005f);
		assertEquals(23.96f, read.get(3), 0.005f);
		assertEquals(23.9275f, this.game.getGameTimeOfDay(), 0.005f);
	}
}
