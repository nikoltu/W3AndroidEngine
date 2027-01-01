package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.function.ConvertedConstant;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.parsers.fdf.frames.EditBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextAreaFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.ScreenlessGameUI;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.ScriptUiState;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;

/** GLUEEDITBOX, TIMERTEXT and CHATDISPLAY frames work for a map's script as an edit box, a text and a text area do. */
class CopiedFrameTypesTest {
	private static final String FDF = "Frame \"EDITBOX\" \"BoxTemplate\" { Width 0.2, Height 0.03, EditBorderSize 0.009,"
			+ " EditCursorColor 1.0 0.5 0.0 1.0, EditTextFrame \"BoxText\","
			+ " Frame \"TEXT\" \"BoxText\" { FrameFont \"MasterFont\", 0.013, \"\", } }\n"
			+ "Frame \"GLUEEDITBOX\" \"GlueBox\" INHERITS WITHCHILDREN \"BoxTemplate\" { }\n"
			+ "Frame \"TIMERTEXT\" \"Timer\" { Width 0.1, Height 0.02, FrameFont \"MasterFont\", 0.011, \"\","
			+ " FontJustificationH JUSTIFYRIGHT, }\n" + chat("Chat", "")
			+ chat("ChatWithBar", "ChatDisplayBackdrop \"Back\", ChatDisplayScrollBar \"Bar\", Frame \"FRAME\" \"Back\" { }"
					+ " Frame \"SCROLLBAR\" \"Bar\" { Width 0.01, SliderInitialValue 50, }")
			+ "Frame \"NOSUCHTYPE\" \"Unknown\" { }\n";

	private final JassProgram program = new JassProgram();
	private final ScriptUiState state = new ScriptUiState();
	private final ScreenlessGameUI screen;

	CopiedFrameTypesTest() {
		final Map<String, String> files = new HashMap<>();
		files.put("own.toc", "own.fdf\r\n");
		files.put("own.fdf", FDF);
		this.screen = new ScreenlessGameUI(files);
		this.program.getGlobalScope().registerHandleType("framehandle");
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(viewer, "simulation", TestObjects.allocate(CSimulation.class));
		TestObjects.set(viewer, "scriptUiState", this.state);
		TestObjects.set(viewer, "gameUI", this.screen.gameUI);
		FrameNatives.register(this.program, viewer, this.screen.viewport, null);
		call("BlzLoadTOCFile", "own.toc");
	}

	/** Room for two lines between its margins. */
	private static String chat(final String name, final String more) {
		return "Frame \"CHATDISPLAY\" \"" + name + "\" { Width 0.2, Height 0.05, FrameFont \"MasterFont\", 0.012, \"\","
				+ " ChatDisplayLineHeight 0.015, ChatDisplayBorderSize 0.008, " + more + " }\n";
	}

	private JassValue call(final String name, final Object... arguments) {
		final List<JassValue> values = new ArrayList<>();
		for (final Object argument : arguments) {
			values.add(argument instanceof Integer ? IntegerJassValue.of((Integer) argument)
					: argument instanceof Double ? RealJassValue.of((Double) argument)
							: argument instanceof String ? new StringJassValue((String) argument)
									: argument instanceof Boolean ? BooleanJassValue.of((Boolean) argument)
											: new HandleJassValue(null, argument));
		}
		return this.program.getJassNativeManager().getUndeclaredNative(name).call(values, this.program.getGlobalScope(),
				null);
	}

	private UIFrame make(final String name) {
		final UIFrame frame = (UIFrame) ((HandleJassValue) call("BlzCreateFrame", name, this.screen.gameUI, 0, 0))
				.getJavaValue();
		call("BlzFrameSetAbsPoint", frame, new ConvertedConstant("framepointtype", 0), 0.3, 0.3);
		this.state.flushFrames();
		return frame;
	}

	private String text(final UIFrame frame) {
		return call("BlzFrameGetText", frame).visit(StringJassValueVisitor.getInstance());
	}

	@SuppressWarnings("unchecked")
	private static List<StringFrame> lines(final UIFrame area) {
		return (List<StringFrame>) TestObjects.get(area, "stringFrames");
	}

	private static List<String> shown(final UIFrame area) {
		final List<String> shown = new ArrayList<>();
		for (final StringFrame line : lines(area)) {
			shown.add(line.getText());
		}
		return shown;
	}

	private void add(final UIFrame area, final String... texts) {
		for (final String text : texts) {
			call("BlzFrameAddText", area, text);
		}
		this.state.flushFrames();
	}

	@Test
	void aGlueEditBoxIsTypedIntoAsAnEditBoxIs() {
		final EditBoxFrame box = (EditBoxFrame) make("GlueBox");
		final EditBoxFrame copied = (EditBoxFrame) make("BoxTemplate");
		assertEquals((Float) TestObjects.get(copied, "editBorderSize"), TestObjects.get(box, "editBorderSize"));
		assertEquals(TestObjects.get(copied, "editCursorColor"), TestObjects.get(box, "editCursorColor"));
		assertSame(copied.getEditTextFrame().getFrameFont(), box.getEditTextFrame().getFrameFont());
		assertTrue(box.isFocusable());

		call("BlzFrameSetText", box, "ab");
		this.state.flushFrames();
		assertEquals("ab", text(box));
		call("BlzFrameSetText", box, "");
		this.state.flushFrames();
		box.onFocusGained();
		box.keyTyped('h');
		box.keyTyped('i');
		assertEquals("hi", box.getText());

		call("BlzFrameSetEnable", box, false);
		this.state.flushFrames();
		assertFalse(box.isEnabled());
		assertFalse(box.isFocusable());
	}

	@Test
	void aTimerTextShowsTheTextOfTheScript() {
		final StringFrame timer = (StringFrame) make("Timer");
		// 0.011 of a screen 0.6 high and 1200 pixels high
		assertTrue(this.screen.nameOf(timer.getFrameFont()).endsWith("@22"), this.screen.nameOf(timer.getFrameFont()));
		assertEquals(TextJustify.RIGHT, TestObjects.get(timer, "justifyH"));
		call("BlzFrameSetText", timer, "01:30");
		this.state.flushFrames();
		assertEquals("01:30", timer.getText());
		assertEquals("01:30", text(timer));
	}

	@Test
	void aChatDisplayWithoutABarShowsTheNewestLines() {
		final TextAreaFrame chat = (TextAreaFrame) make("Chat");
		add(chat, "one");
		assertEquals(Arrays.asList("one", ""), shown(chat));
		add(chat, "two", "three");
		assertEquals("one|ntwo|nthree", text(chat));
		assertEquals(Arrays.asList("two", "three"), shown(chat));
		final StringFrame first = lines(chat).get(0);
		assertEquals(30f, first.getAssignedHeight(), 0.01f);
		assertEquals(chat.getRenderBounds().x + 16f, first.getRenderBounds().x, 0.01f);
		assertTrue(this.screen.nameOf(first.getFrameFont()).endsWith("@24"));
	}

	@Test
	void aChatDisplayWithABarGoesToTheNewestLine() {
		final TextAreaFrame chat = (TextAreaFrame) make("ChatWithBar");
		assertNotNull(chat.getControlBackdrop());
		assertNotNull(chat.getScrollBarFrame());
		add(chat, "one", "two", "three", "four", "five");
		assertEquals(Arrays.asList("four", "five"), shown(chat));
		chat.scrollLines(this.screen.gameUI, this.screen.viewport, -3);
		assertEquals(Arrays.asList("one", "two"), shown(chat));
		add(chat, "six");
		assertEquals(Arrays.asList("five", "six"), shown(chat));
	}

	@Test
	void anUnknownTypeIsNotMade() {
		assertNull(this.screen.gameUI.createScriptFrame("Unknown", this.screen.gameUI, 0, 0));
	}
}
