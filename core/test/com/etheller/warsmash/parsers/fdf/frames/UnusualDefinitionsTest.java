package com.etheller.warsmash.parsers.fdf.frames;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.IOException;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.fdf.datamodel.ControlStyle;
import com.etheller.warsmash.testing.ScreenlessGameUI;

/** Frames of a map's own interface files whose definitions the game's files have nothing like. */
class UnusualDefinitionsTest {
	private static UIFrame made(final String name, final String fdf) throws IOException {
		final Map<String, String> files = new HashMap<>();
		files.put("own.toc", "own.fdf");
		files.put("own.fdf", fdf);
		final ScreenlessGameUI screen = new ScreenlessGameUI(files);
		screen.gameUI.loadTOCFile("own.toc");
		final UIFrame frame = screen.gameUI.createScriptFrame(name, screen.gameUI, 0, 0);
		assertNotNull(frame, fdf);
		screen.gameUI.positionBounds(screen.gameUI, screen.viewport);
		return frame;
	}

	private static String button(final String name, final String fields) {
		return "Frame \"SIMPLEBUTTON\" \"" + name + "\" { Width 0.1, Height 0.1, " + fields + " }\n";
	}

	@Test
	void aButtonThatIsAPartOfItselfIsMade() throws IOException {
		for (final String field : new String[] { "NormalTexture \"A\",", "PushedTexture \"A\",", "NormalText \"A\" \"text\",",
				"DisabledText \"A\" \"text\",",
				"NormalText \"A\" \"x\", HighlightText \"A\" \"x\", ButtonPushedTextOffset 0.1 0.1," }) {
			made("A", button("A", field));
		}
		made("A", button("A", "NormalTexture \"B\",") + button("B", "NormalTexture \"A\","));
	}

	private static String frame(final String type, final String fields) {
		return "Frame \"" + type + "\" \"A\" { Width 0.1, Height 0.1, " + fields + " }\n";
	}

	/** A script thread that made such a frame ended there, and with it what the map had still to set up. */
	@Test
	void aFlagThatDoesNotExistIsPassedOver() throws IOException {
		made("A", frame("TEXT", "FontFlags \"NOSUCH|FIXEDSIZE\","));
		made("A", frame("BACKDROP", "BackdropCornerFlags \"UL|XX\","));
		made("A", frame("HIGHLIGHT", "HighlightType \"NOSUCH\","));
		made("A", frame("GLUETEXTBUTTON", "ControlStyle \"AUTOTRACK | NOSUCH | HIGHLIGHTONMOUSEOVER\","));
		assertEquals(EnumSet.of(ControlStyle.AUTOTRACK, ControlStyle.HIGHLIGHTONMOUSEOVER),
				ControlStyle.parseControlStyle("AUTOTRACK | NOSUCH |HIGHLIGHTONMOUSEOVER|"));
	}

	@Test
	void whatADefinitionLeavesOutHasItsDefault() throws IOException {
		made("A", frame("SIMPLEFRAME", "String \"S\" { Text \"text\", }"));
		made("A", frame("TEXT", "FontShadowColor 0.0 0.0 0.0 1.0,"));
		made("A", frame("POPUPMENU", "PopupTitleFrame \"T\", PopupArrowFrame \"R\","
				+ " Frame \"TEXT\" \"T\" { } Frame \"BUTTON\" \"R\" { }"));
	}

	@Test
	void aPartWithoutANameIsNoneOfThoseAskedFor() throws IOException {
		for (final String type : new String[] { "BACKDROP", "BUTTON", "CHATDISPLAY", "CHECKBOX", "CONTROL", "DIALOG",
				"EDITBOX", "FRAME", "GLUEBUTTON", "GLUECHECKBOX", "GLUEEDITBOX", "GLUEPOPUPMENU", "GLUETEXTBUTTON",
				"HIGHLIGHT", "MENU", "POPUPMENU", "SCROLLBAR", "SIMPLEBUTTON", "SIMPLECHECKBOX", "SIMPLEFRAME",
				"SIMPLESTATUSBAR", "SLIDER", "SPRITE", "STATUSBAR", "TEXT", "TEXTAREA", "TEXTBUTTON", "TIMERTEXT" }) {
			made("A", frame(type, "ControlBackdrop \"B\", Texture { } String { } Layer { } Frame \"BACKDROP\" \"B\" { }"));
		}
	}

	@Test
	void aPartOfAnotherKindIsLeftOut() throws IOException {
		final String other = " Frame \"BACKDROP\" \"B\" { }";
		made("A", frame("SCROLLBAR",
				"ScrollBarIncButtonFrame \"B\", ScrollBarDecButtonFrame \"B\", SliderThumbButtonFrame \"B\"," + other));
		made("A", frame("SCROLLBAR", "ScrollBarDecButtonFrame \"B\"," + other));
		made("A", frame("EDITBOX", "EditTextFrame \"B\"," + other));
		made("A", frame("TEXTAREA", "TextAreaScrollBar \"B\"," + other));
		made("A", button("A", "NormalText \"B\" \"x\", HighlightText \"B\" \"x\", ButtonPushedTextOffset 0.1 0.1,")
				+ "Texture \"B\" { }\n");
	}
}
