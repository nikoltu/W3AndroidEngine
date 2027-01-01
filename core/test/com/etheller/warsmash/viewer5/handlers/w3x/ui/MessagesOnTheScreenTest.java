package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.utils.TimeUtils;
import com.etheller.warsmash.launcher.LauncherLanguage;
import com.etheller.warsmash.parsers.fdf.frames.SingleStringFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;

/** Which texts of the game the player finds on the screen. */
class MessagesOnTheScreenTest {
	@TempDir
	Path saves;
	private GameWindows windows;
	private MeleeUIMessages messages;

	@BeforeEach
	void open() throws IOException {
		this.windows = new GameWindows(
				new HudStage(1920, 1080, 100, HudStage.Data.WIDE, false, 3, WindowFrames.all(0.432f)), 2, this.saves);
		this.windows.messages();
		this.messages = this.windows.hud.stage.messages;
		this.messages.clearTextMessages();
	}

	@AfterEach
	void close() {
		this.windows.close();
	}

	private List<String> shown() {
		final List<String> shown = new ArrayList<>();
		for (final UIFrame frame : this.windows.hud.stage.root.getChildFrames()) {
			if ("SmashGameMessageFrame".equals(frame.getName())) {
				shown.add(((StringFrame) frame).getText());
			}
		}
		return shown;
	}

	/** Maps tell their rules in one text of many lines. */
	@Test
	void aTextOfMoreLinesThanFitIsShownAndTheOthersMakeRoom() {
		final String rules = String.join("|n", Collections.nCopies(20, "A rule of the map."));
		this.messages.displayTimedText(0, 0, 60, "before");
		this.messages.displayTimedText(0, 0, 60, rules);
		assertEquals(List.of(rules), shown());
	}

	/** The long text went away unread with the next one: its last lines stay above that as far as there is room. */
	@Test
	void theLastLinesOfALongTextStayAboveTheNextOne() {
		final StringBuilder rules = new StringBuilder();
		for (int i = 1; i <= 40; i++) {
			rules.append(i == 1 ? "" : "|n").append("|cffffcc00Rule ").append(i).append("|r");
		}
		this.messages.displayTimedText(0, 0, 60, rules.toString());
		final List<String> alone = lines(0);
		assertTrue((alone.size() > 16) && (alone.size() < 40), alone.toString());
		assertEquals("Rule 40", alone.get(alone.size() - 1));
		this.messages.displayTimedText(0, 0, 60, "after|nand after");
		assertEquals(List.of(rules.toString(), "after|nand after"), shown());
		assertEquals(alone.subList(2, alone.size()), lines(0));
		assertEquals(List.of("after", "and after"), lines(1));
		// two long ones: the later one first, and the room left over for the other one
		final String second = String.join("|n", Collections.nCopies(18, "A line of the story."));
		this.messages.displayTimedText(0, 0, 60, second);
		assertEquals(List.of(rules.toString(), second), shown());
		assertEquals(18, lines(1).size());
		assertEquals(alone.subList(18, alone.size()), lines(0));
		for (int i = 0; i < 16; i++) {
			this.messages.displayTimedText(0, 0, 60, "line " + i);
		}
		for (int i = 0; i < 16; i++) {
			this.messages.displayTimedText(0, 0, 60, "last " + i);
		}
		assertEquals("last 15", shown().get(shown().size() - 1));
		assertTrue(lines(0).size() <= (alone.size() - 16), lines(0).toString());
	}

	/** The lines that are drawn of one of the messages. */
	private List<String> lines(final int message) {
		int at = 0;
		for (final UIFrame frame : this.windows.hud.stage.root.getChildFrames()) {
			if ("SmashGameMessageFrame".equals(frame.getName()) && (at++ == message)) {
				final List<String> lines = new ArrayList<>();
				for (final SingleStringFrame line : (List<SingleStringFrame>) TestObjects.get(frame, "internalFrames")) {
					lines.add((String) TestObjects.get(line, "text"));
				}
				return lines;
			}
		}
		return List.of();
	}

	/** What a speaker says, in every language of the game; Chinese has no spaces to break a line at. */
	@Test
	void aSpokenLineIsWrappedWholeInEveryLanguage() {
		final Map<String, String> lines = new HashMap<>();
		lines.put("enUS", "The gate has fallen, and nobody is left who could hold the road to the harbour tonight.");
		lines.put("deDE", "Das Tor ist gefallen, und niemand ist mehr da, der die Straße zum Hafen halten könnte.");
		lines.put("esES", "La puerta ha caído y no queda nadie que pueda defender el camino del puerto esta noche.");
		lines.put("esMX", "La puerta cayó y ya no queda nadie que pueda defender el camino del puerto esta noche.");
		lines.put("frFR", "La porte est tombée, et il ne reste personne pour tenir la route du port cette nuit.");
		lines.put("itIT", "La porta è caduta e non resta nessuno che possa difendere la strada del porto stanotte.");
		lines.put("koKR", "성문이 무너졌고 오늘 밤 항구로 가는 길을 지킬 수 있는 사람은 아무도 남지 않았다.");
		lines.put("plPL", "Brama padła i nie został nikt, kto mógłby tej nocy utrzymać drogę prowadzącą do portu.");
		lines.put("ptBR", "O portão caiu, e não resta ninguém que possa defender a estrada do porto esta noite.");
		lines.put("ruRU", "Ворота пали, и не осталось никого, кто мог бы удержать этой ночью дорогу к гавани.");
		lines.put("zhCN", "城门已经陷落，今夜再也没有人能够守住通往港口的道路了。");
		lines.put("zhTW", "城門已經陷落，今夜再也沒有人能夠守住通往港口的道路了。");
		this.windows.hud.stage.useLettersOfManyWidths();
		for (final String language : LauncherLanguage.codes()) {
			final String line = String.join(" ", Collections.nCopies(4, lines.get(language)));
			this.messages.clearTextMessages();
			this.messages.displayTimedText(0, 0, 60, "|cffffcc00A speaker|r: " + line);
			final List<String> drawn = lines(0);
			assertTrue(drawn.size() > 1, language + " " + drawn);
			assertEquals(("A speaker: " + line).replace(" ", ""), String.join("", drawn).replace(" ", ""), language);
			final StringFrame frame = (StringFrame) this.windows.hud.stage.root.getChildFrames().stream()
					.filter(child -> "SmashGameMessageFrame".equals(child.getName())).findFirst().get();
			final float width = (Float) TestObjects.call(this.messages, "messageWidth", new Class<?>[0]);
			for (final String row : drawn) {
				assertTrue(new GlyphLayout(frame.getFrameFont(), row.trim()).width <= (width * 1.01f), language + " " + row);
			}
		}
	}

	/** A call or a look at another app took the texts away unread, though the game had stood still. */
	@Test
	void theTimeBehindAnotherAppIsNotTheirs() {
		this.messages.displayTimedText(0, 0, 10, "Defend the gate");
		this.messages.displayTimedText(0, 0, 0, "stays");
		final long back = TimeUtils.millis() + 600_000;
		this.messages.screenWasAway(600_000);
		this.messages.updateMessages(back + 9_000);
		assertEquals(List.of("Defend the gate", "stays"), shown());
		this.messages.updateMessages(back + 14_000);
		assertEquals(List.of("stays"), shown());
	}
}
