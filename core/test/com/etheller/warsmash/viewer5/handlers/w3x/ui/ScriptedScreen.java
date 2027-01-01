package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.parsers.jass.FrameNatives;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.ScriptUiState;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;

/** The screen of a running game with fingers on it, whose interface a map's script changes by its natives. */
final class ScriptedScreen implements AutoCloseable {
	static final String[] EVENTS = { "", "click", "enter", "leave", "up", "down", "wheel", "checked", "unchecked", "text",
			"item", "double", "sprite", "slider", "cancel", "accept", "typed" };

	final GameFingers fingers;
	final JassProgram program = new JassProgram();
	/** What the triggers of the script would hear, in its order. */
	final List<String> heard = new ArrayList<>();
	private final Map<Integer, String> names = new HashMap<>();

	ScriptedScreen(final GameFingers fingers) {
		this.fingers = fingers;
		for (final String type : new String[] { "framehandle", "originframetype", "framepointtype", "event", "trigger",
				"frameeventtype" }) {
			this.program.getGlobalScope().registerHandleType(type);
		}
		final War3MapViewer viewer = fingers.windows.hud.stage.viewer;
		TestObjects.set(viewer, "gameUI", fingers.ui.rootFrame);
		TestObjects.set(fingers.ui, "originFrames", new MeleeUIOriginFrames(fingers.ui));
		withPlaces(fingers.ui.rootFrame);
		try {
			final Method register = FrameNatives.class.getDeclaredMethod("register", JassProgram.class, War3MapViewer.class,
					Viewport.class, WarsmashUI.class);
			register.setAccessible(true);
			register.invoke(null, this.program, viewer, fingers.windows.hud.stage.viewport, fingers.ui);
		}
		catch (final InvocationTargetException exc) {
			throw new AssertionError(exc.getCause());
		}
		catch (final ReflectiveOperationException exc) {
			throw new AssertionError(exc);
		}
		TestObjects.set(fingers.ui, "unitOrderListener", Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { CPlayerUnitOrderListener.class }, (proxy, method, arguments) -> {
					if (method.getName().equals("frameEvent")) {
						final int event = (Integer) arguments[1];
						this.heard.add(this.names.get(arguments[0]) + " " + EVENTS[event]
								+ (((Float) arguments[2]) != 0 ? " " + arguments[2] : "")
								+ (String.valueOf(arguments[3]).isEmpty() ? "" : " " + arguments[3]));
					}
					return method.getReturnType() == boolean.class ? (Object) false
							: method.getReturnType() == int.class ? (Object) 0 : null;
				}));
	}

	/** The places and sizes a script may ask for and give. */
	private static void withPlaces(final UIFrame frame) {
		if ((frame instanceof AbstractRenderableFrame) && (TestObjects.get(frame, "framePointToAssignment") == null)) {
			TestObjects.set(frame, "framePointToAssignment", new EnumMap<>(FramePoint.class));
			TestObjects.set(frame, "renderScale", 1f);
		}
		if ((frame instanceof AbstractUIFrame) && (((AbstractUIFrame) frame).getChildFrames() != null)) {
			for (final UIFrame child : ((AbstractUIFrame) frame).getChildFrames()) {
				withPlaces(child);
			}
		}
	}

	static ScriptedScreen of(final int width, final int height, final int percent, final boolean arena,
			final String frames, final Path saves) throws IOException {
		final HudStage hud = new HudStage(width, height, percent, HudStage.Data.WIDE, arena, 3,
				frames + WindowFrames.all(0.4f));
		return new ScriptedScreen(new GameFingers(new GameWindows(hud, 2, saves),
				arena ? TouchLayout.HERO_ARENA
						: TouchLayout.SMART));
	}

	ScriptUiState state() {
		return this.fingers.windows.hud.stage.viewer.scriptUiState;
	}

	JassValue call(final String name, final Object... arguments) {
		final List<JassValue> values = new ArrayList<>();
		for (final Object argument : arguments) {
			if (argument instanceof Integer) {
				values.add(IntegerJassValue.of((Integer) argument));
			}
			else if (argument instanceof Double) {
				values.add(RealJassValue.of((Double) argument));
			}
			else if (argument instanceof Boolean) {
				values.add(BooleanJassValue.of((Boolean) argument));
			}
			else if (argument instanceof String) {
				values.add(new StringJassValue((String) argument));
			}
			else if (argument instanceof FramePoint) {
				values.add(constant("framepointtype", ((FramePoint) argument).ordinal()));
			}
			else {
				values.add(new HandleJassValue(null, argument));
			}
		}
		return this.program.getJassNativeManager().getUndeclaredNative(name).call(values, this.program.getGlobalScope(),
				null);
	}

	private JassValue constant(final String type, final int number) {
		return this.program.getJassNativeManager().convertedConstant(this.program.getGlobalScope().getHandleType(type),
				number);
	}

	UIFrame frame(final String name, final Object... arguments) {
		return (UIFrame) ((HandleJassValue) call(name, arguments)).getJavaValue();
	}

	UIFrame origin(final int type, final int index) {
		return (UIFrame) ((HandleJassValue) this.program.getJassNativeManager().getUndeclaredNative("BlzGetOriginFrame")
				.call(Arrays.asList(constant("originframetype", type), IntegerJassValue.of(index)),
						this.program.getGlobalScope(), null)).getJavaValue();
	}

	/** A trigger of the script listens for every event of the frame. */
	void listen(final UIFrame frame, final String name) {
		final Trigger trigger = new Trigger();
		for (int event = 1; event < EVENTS.length; event++) {
			this.program.getJassNativeManager().getUndeclaredNative("BlzTriggerRegisterFrameEvent").call(
					Arrays.asList(new HandleJassValue(null, trigger), new HandleJassValue(null, frame),
							constant("frameeventtype", event)),
					this.program.getGlobalScope(), null);
		}
		this.names.put(state().getFrameSaver().idOf(frame), name);
	}

	/** The step of the script is over. */
	void flush() {
		state().flushFrames();
	}

	float[] at(final UIFrame frame) {
		final int[] pixels = this.fingers.windows.pixels(frame);
		return new float[] { pixels[0], pixels[1] };
	}

	List<String> heard() {
		final List<String> all = new ArrayList<>(this.heard);
		this.heard.clear();
		return all;
	}

	@Override
	public void close() {
		this.fingers.close();
	}
}
