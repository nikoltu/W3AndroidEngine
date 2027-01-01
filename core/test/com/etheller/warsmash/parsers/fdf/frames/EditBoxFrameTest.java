package com.etheller.warsmash.parsers.fdf.frames;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.utils.Clipboard;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.InterfaceStage;

/** What is seen of the text in a box while it is written. */
class EditBoxFrameTest {
	private static final String LONG = String.join("", Collections.nCopies(20, "abcdefghij"));

	private final Input inputBefore = Gdx.input;
	private final InterfaceStage stage = new InterfaceStage(1600, 1200, 1);
	private final GlyphLayout layout = new GlyphLayout();
	private EditBoxFrame box;
	private StringFrame text;

	@BeforeEach
	void open() {
		Gdx.input = InterfaceStage.nothing(Input.class);
		this.box = new EditBoxFrame("Box", this.stage.root, 0, Color.WHITE);
		this.box.setWidth(400);
		this.box.setHeight(30);
		this.text = this.stage.root.createStringFrame("BoxText", this.box, Color.WHITE, TextJustify.LEFT,
				TextJustify.MIDDLE, 0.013f);
		this.text.setSetAllPoints(true);
		this.box.setEditTextFrame(this.text);
		this.box.positionBounds(this.stage.root, this.stage.viewport);
		this.box.setText("", this.stage.root, this.stage.viewport);
		TestObjects.set(this.box, "glyphLayout", this.layout);
	}

	@AfterEach
	void close() {
		Gdx.input = this.inputBefore;
		this.stage.close();
	}

	/** What a frame of the game shows, which has room in the box. */
	private String shown() {
		TestObjects.call(this.box, "showPart", new Class<?>[] { GlyphLayout.class }, this.layout);
		final String shown = this.text.getDisplayText();
		this.layout.setText(this.text.getFrameFont(), shown);
		assertTrue(this.layout.width <= 400, "too wide: " + shown);
		return shown;
	}

	private void type(final String typed) {
		for (final char c : typed.toCharArray()) {
			this.box.keyTyped(c);
			shown();
		}
	}

	/** Something that gives one answer and nothing else. */
	private static <T> T answering(final Class<T> type, final String asked, final Object answer) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
				(proxy, method, arguments) -> method.getName().equals(asked) ? answer : null));
	}

	private void paste(final String text) {
		final Application appBefore = Gdx.app;
		Gdx.input = answering(Input.class, "isKeyPressed", true);
		Gdx.app = answering(Application.class, "getClipboard",
				answering(Clipboard.class, "getContents", text));
		try {
			this.box.keyDown(Input.Keys.V);
		}
		finally {
			Gdx.app = appBefore;
		}
	}

	@Test
	void aPastedTextComesInAtOnceWithoutWhatTheBoxDoesNotTake() {
		final List<String> told = new ArrayList<>();
		this.box.setScriptOnChange(() -> told.add(this.box.getText()));
		this.box.onFocusGained();
		type("ab");
		this.box.keyDown(Input.Keys.LEFT);
		told.clear();
		paste("1\b\r\n2\t\u00003");
		assertEquals(List.of("a123b"), told);
		type("4");
		assertEquals("a1234b", this.box.getText());
		this.box.setMaxLength(10);
		paste(LONG.repeat(1000));
		assertEquals("a1234abcdb", this.box.getText());
		paste("x");
		assertEquals("a1234abcdb", this.box.getText());
		assertEquals(3, told.size());
	}

	@Test
	void theEndOfALongTextIsSeenWhileItIsWritten() {
		this.box.onFocusGained();
		type("abc");
		assertEquals("abc", shown());
		type(LONG);
		assertTrue(shown().endsWith("ghij") && (shown().length() > 5), shown());
		assertEquals("abc" + LONG, this.box.getText());
		final int room = shown().length();
		for (int i = 0; i < (LONG.length() + 3); i++) {
			this.box.keyDown(Input.Keys.LEFT);
			shown();
		}
		assertEquals(("abc" + LONG).substring(0, room), shown());
		type("X");
		assertTrue(shown().startsWith("Xabc"), shown());
		// left by the player, it is read from its beginning
		this.box.keyDown(Input.Keys.END);
		assertTrue(shown().endsWith("ghij"), shown());
		this.box.onFocusLost();
		assertTrue(shown().startsWith("Xabc"), shown());
	}

	@Test
	void lettersComeBackAsTheEndIsDeleted() {
		this.box.onFocusGained();
		type(LONG);
		final int room = shown().length();
		for (int i = 0; i < (LONG.length() - room); i++) {
			this.box.keyDown(Input.Keys.BACKSPACE);
			assertTrue(shown().length() >= (room - 1), shown());
		}
		assertEquals(this.box.getText(), shown());
	}

	@Test
	void aTapPutsTheCursorWhereTheTextIsSeen() {
		this.box.onFocusGained();
		type(LONG);
		final String shown = shown();
		this.layout.setText(this.text.getFrameFont(), shown.substring(0, 3));
		this.box.touchDown(this.text.getRenderBounds().x + this.layout.width + 1, this.box.getRenderBounds().y + 10, 0);
		this.box.keyTyped('X');
		final int from = LONG.length() - shown.length();
		assertEquals(LONG.substring(0, from + 3) + "X" + LONG.substring(from + 3), this.box.getText());
	}

	@Test
	void theKeysOfAKeyboardThatEditAnswer() {
		this.box.onFocusGained();
		type("abcd");
		this.box.keyDown(Input.Keys.HOME);
		this.box.keyDown(Input.Keys.FORWARD_DEL);
		assertEquals("bcd", this.box.getText());
		type("X");
		this.box.keyDown(Input.Keys.END);
		this.box.keyDown(Input.Keys.FORWARD_DEL);
		type("Y");
		assertEquals("XbcdY", this.box.getText());
	}
}
