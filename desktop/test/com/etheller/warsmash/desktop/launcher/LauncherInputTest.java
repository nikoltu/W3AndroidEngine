package com.etheller.warsmash.desktop.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.etheller.warsmash.launcher.LauncherKeys;
import com.etheller.warsmash.testing.TestObjects;

/** The launcher's pages under the mouse, the wheel and the keys. */
class LauncherInputTest {
	@TempDir
	Path folder;
	private LauncherStage stage;
	private LauncherScreen screen;

	@BeforeEach
	void start() throws Exception {
		this.stage = new LauncherStage(this.folder);
		this.stage.gameData("Human", "Orc", "Undead");
		this.stage.maps(40, "Map");
		this.stage.replay("Game");
		this.stage.start(false);
		this.screen = this.stage.screen;
		this.screen.preferences.edit().putString(LauncherKeys.KEY_MAP_FOLDER, "Maps\\Custom")
				.putString(LauncherKeys.KEY_MAP, "Maps\\Custom\\m0.w3x").apply();
		this.stage.settle();
	}

	@AfterEach
	void stop() throws Exception {
		this.stage.close();
	}

	private float scrolled(final String list) {
		final Float at = ((Map<?, Float>) TestObjects.get(this.screen.gui, "scrolls")).get(list);
		return at == null ? 0 : at;
	}

	private float[] aMap() {
		for (int i = 0; i < this.stage.widgets().size(); i++) {
			final float[] place = this.stage.places().get(i);
			if (this.stage.widgets().get(i).toString().endsWith(".w3x") && (place[1] > 900)) {
				return new float[] { place[0] + (place[2] / 2), place[1] + (place[3] / 2) };
			}
		}
		throw new AssertionError(this.stage.widgets().toString());
	}

	private void drag(final float x, final float fromY, final float toY) {
		this.screen.touchDown(this.stage.pixel(x), this.stage.pixel(fromY), 0, Input.Buttons.LEFT);
		this.stage.frame();
		for (int i = 1; i <= 8; i++) {
			this.screen.touchDragged(this.stage.pixel(x), this.stage.pixel(fromY + (((toY - fromY) * i) / 8)), 0);
			this.stage.frame();
		}
		this.screen.touchUp(this.stage.pixel(x), this.stage.pixel(toY), 0, Input.Buttons.LEFT);
		this.stage.frame();
	}

	@Test
	void allImportedMapsAreDeletedOnceTheQuestionIsAnswered() throws Exception {
		final File other = this.stage.map("Maps/Mine/other.w3x", "Other", 2);
		final File imported = this.folder.resolve("content/Maps/Custom").toFile();
		TestObjects.call(this.screen, "askDeleteImported", new Class<?>[0]);
		this.stage.settle();
		assertEquals(LauncherScreen.Dialog.DELETE_IMPORTED, this.screen.dialog);
		this.stage.press("question0");
		this.stage.settle();
		assertEquals(40, imported.list().length);
		TestObjects.call(this.screen, "askDeleteImported", new Class<?>[0]);
		this.stage.settle();
		this.stage.press("question1");
		this.stage.settle();
		assertEquals(0, imported.list().length);
		assertTrue(other.isFile());
		assertEquals(LauncherScreen.Dialog.MESSAGE, this.screen.dialog);
	}

	/** A host that takes the connection and never answers. */
	@Test
	void escGivesUpAGameThatDoesNotAnswer() throws Exception {
		try (ServerSocket silent = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
			this.screen.showPage(LauncherScreen.Page.LAN);
			this.screen.lan.model.joinByIp("127.0.0.1:" + silent.getLocalPort());
			this.stage.frame();
			assertTrue(this.screen.lan.model.inSession());
			this.stage.key(Input.Keys.ESCAPE);
			assertFalse(this.screen.lan.model.inSession());
			assertEquals(LauncherScreen.Page.LAN, this.screen.page);
			this.stage.key(Input.Keys.ESCAPE);
			assertEquals(LauncherScreen.Page.HOME, this.screen.page);
		}
	}

	private String chosenMap() {
		return this.screen.preferences.getString(LauncherKeys.KEY_MAP, null);
	}

	private void maps() throws Exception {
		this.screen.showPage(LauncherScreen.Page.CUSTOM);
		this.stage.settle();
		this.stage.press("folderFOLDERo");
		this.stage.settle();
		this.stage.press("folderFOLDERo/custom");
		this.stage.settle();
		((Map<?, ?>) TestObjects.get(this.screen.gui, "scrolls")).clear();
		this.stage.frame();
	}

	/** The search is over with the launcher the game was started from. */
	@Test
	void aMapChosenFromASearchIsInViewWhenTheSearchIsOver() throws Exception {
		this.stage.map("Maps/Custom/Far/Away/needle.w3x", "Needle", 2);
		maps();
		final StringBuilder search = (StringBuilder) TestObjects.get(this.screen, "mapSearch");
		search.append("needle");
		this.stage.settle();
		Object found = null;
		for (final Object widget : this.stage.widgets()) {
			found = widget.toString().endsWith("needle.w3x") ? widget : found;
		}
		this.stage.press(found);
		this.stage.settle();
		assertTrue(chosenMap().endsWith("needle.w3x"), chosenMap());
		search.setLength(0);
		this.stage.settle();
		assertTrue(this.stage.isShown(found), this.stage.widgets().toString());
	}

	@Test
	void theFolderOneComesBackFromIsInView() throws Exception {
		for (int i = 10; i < 60; i++) {
			this.stage.map("Maps/Custom/Pack " + i + "/a.w3x", "Pack " + i, 2);
		}
		maps();
		TestObjects.call(this.screen.gui, "reveal", new Class<?>[] { Object.class, float.class, float.class, float.class },
				"maps", 4500f, 90f, 800f);
		this.stage.settle();
		final Object pack = "folderFOLDERo/custom/pack 50";
		assertTrue(inView(pack));
		this.stage.press(pack);
		this.stage.settle();
		this.stage.press("folderUPo/custom");
		this.stage.settle();
		assertTrue(inView(pack), this.scrolled("maps") + "");
	}

	@Test
	void theReplayFolderOneComesBackFromIsInView() throws Exception {
		for (int i = 10; i < 60; i++) {
			this.stage.replay("Pack " + i + "/a");
		}
		comesBackInView(LauncherScreen.Page.REPLAY, "replays");
	}

	@Test
	void theCampaignFolderOneComesBackFromIsInView() throws Exception {
		for (int i = 10; i < 60; i++) {
			this.stage.campaign("Campaigns/Pack " + i + "/a.w3n", "Pack " + i, "One.w3x");
		}
		comesBackInView(LauncherScreen.Page.CUSTOM_CAMPAIGNS, "customCampaigns");
	}

	@Test
	void aCampaignThatCannotBeReadHasARowThatStartsNothing() throws Exception {
		this.stage.campaign("Campaigns/Empty.w3n", "Empty one");
		this.stage.write("content/Campaigns/Torn.w3n", "torn");
		this.stage.campaign("Campaigns/Whole.w3n", "Whole", "One.w3x");
		TestObjects.call(this.screen, "readCatalog", new Class<?>[0]);
		this.stage.settle();
		this.screen.showPage(LauncherScreen.Page.CUSTOM_CAMPAIGNS);
		this.stage.settle();
		int rows = 0;
		int deletes = 0;
		for (final Object widget : this.stage.widgets()) {
			rows += widget.toString().startsWith("camp") && widget.toString().endsWith(".w3n") ? 1 : 0;
			deletes += widget.toString().startsWith("deletecamp") ? 1 : 0;
		}
		assertEquals(1, rows, this.stage.widgets().toString());
		assertEquals(3, deletes, this.stage.widgets().toString());
	}

	@Test
	void aCampaignOfOneDifficultyShowsItInPlaceOfTheChoice() throws Exception {
		this.stage.campaignOf("Campaigns/a.w3n", "Own", "For |cffff0000masters|r", false, "One.w3x");
		this.stage.campaignOf("Campaigns/b.w3n", "Unnamed", "", false, "One.w3x");
		this.stage.campaignOf("Campaigns/c.w3n", "Free", "Any", true, "One.w3x");
		TestObjects.call(this.screen, "readCatalog", new Class<?>[0]);
		this.stage.settle();
		theDifficultyShown(LauncherScreen.Page.CUSTOM_CAMPAIGNS);
		this.stage.set("reforgedData", true);
		TestObjects.call(this.screen, "chooseSkin", new Class<?>[] { String.class },
				com.etheller.warsmash.launcher.SkinArt.REFORGED_SKIN);
		com.etheller.warsmash.testing.Waiting.until(() -> {
			this.stage.frame();
			return this.screen.art.reforged;
		});
		theDifficultyShown(LauncherScreen.Page.MISSIONS);
	}

	private void theDifficultyShown(final LauncherScreen.Page page) throws Exception {
		final String[] shown = { "For masters", "Normal", null };
		for (int i = 0; i < shown.length; i++) {
			this.screen.preferences.edit()
					.putInt(LauncherKeys.KEY_CAMPAIGN,
							com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog.CUSTOM_CAMPAIGN)
					.putString(LauncherKeys.KEY_CUSTOM_CAMPAIGN,
							this.stage.file("content/Campaigns/" + (char) ('a' + i) + ".w3n").getAbsolutePath()).apply();
			this.screen.showPage(page);
			this.stage.settle();
			assertEquals(shown[i] == null, this.stage.isShown("difficulty"));
			if (shown[i] != null) {
				final String wanted = shown[i];
				assertTrue(this.stage.written.stream().anyMatch(
						one -> one.text.replaceAll("\\[[^\\]]*\\]", "").equalsIgnoreCase(wanted)),
						wanted + " in " + this.stage.written);
			}
		}
	}

	/** A save of a campaign's hard game is loaded while new missions are set to be normal. */
	@Test
	void continueGoesOnWithTheDifficultyOfTheGameThatWasPlayed() throws Exception {
		final java.io.File file = this.stage.campaign("Campaigns/Whole.w3n", "Whole", "One.w3x", "Two.w3x");
		TestObjects.call(this.screen, "readCatalog", new Class<?>[0]);
		this.stage.settle();
		this.screen.preferences.edit().putString(LauncherKeys.KEY_DIFFICULTY, "normal").apply();
		withoutTheEngine();
		for (final String result : new String[] { "victory", "defeat" }) {
			returnFrom(file, result);
			this.stage.press("continue");
			this.stage.settle();
			final com.etheller.warsmash.launcher.LaunchRequest next = this.stage.started();
			assertEquals("victory".equals(result) ? "Two.w3x" : "One.w3x", next.mapFile);
			assertEquals("hard", next.difficulty);
		}
		assertEquals("normal", this.screen.preferences.getString(LauncherKeys.KEY_DIFFICULTY, ""));
	}

	/** The mission chosen last was one of another campaign than that of the save that was loaded. */
	@Test
	void theMissionChosenInOneCampaignIsNotTheOneOfAnother() throws Exception {
		final java.io.File file = this.stage.campaign("Campaigns/Whole.w3n", "Whole", "One.w3x", "Two.w3x");
		TestObjects.call(this.screen, "readCatalog", new Class<?>[0]);
		this.stage.settle();
		withoutTheEngine();
		this.screen.preferences.edit()
				.putInt(LauncherKeys.KEY_CAMPAIGN,
						com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog.CUSTOM_CAMPAIGN)
				.putString(LauncherKeys.KEY_CUSTOM_CAMPAIGN, "Other.w3n").putInt(LauncherKeys.KEY_MISSION, 1).apply();
		returnFrom(file, "defeat");
		assertFalse(this.screen.preferences.contains(LauncherKeys.KEY_MISSION));
		this.screen.preferences.edit().putInt(LauncherKeys.KEY_MISSION, 1).apply();
		returnFrom(file, "defeat");
		assertEquals(1, this.screen.preferences.getInt(LauncherKeys.KEY_MISSION, -1));
	}

	private void withoutTheEngine() {
		this.stage.set("game", new com.etheller.warsmash.WarsmashGdxMultiScreenGame() {
			@Override
			public void setScreen(final com.badlogic.gdx.Screen screen) {
			}
		});
	}

	/** A save loaded from the list was played to this end on hard. */
	private void returnFrom(final java.io.File file, final String result) throws Exception {
		final com.etheller.warsmash.launcher.LaunchRequest load = new com.etheller.warsmash.launcher.LaunchRequest();
		load.campaign = com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog.CUSTOM_CAMPAIGN;
		load.saveFile = "Save";
		this.stage.set("launched", load);
		final com.etheller.warsmash.launcher.GameResult returned = new com.etheller.warsmash.launcher.GameResult();
		returned.result = result;
		returned.campaign = load.campaign;
		returned.customCampaign = file.getAbsolutePath();
		returned.map = "One.w3x";
		returned.difficulty = "hard";
		returned.score = new com.etheller.warsmash.launcher.GameResult.Score();
		TestObjects.call(this.screen, "gameEnded",
					new Class<?>[] { com.etheller.warsmash.launcher.GameResult.class }, returned);
		this.stage.settle();
	}

	private void comesBackInView(final LauncherScreen.Page page, final String list) throws Exception {
		TestObjects.call(this.screen, "readCatalog", new Class<?>[0]);
		this.stage.settle();
		this.screen.showPage(page);
		this.screen.preferences.edit().putString(LauncherKeys.KEY_REPLAY_FOLDER, "")
				.putString(LauncherKeys.KEY_CAMPAIGN_FOLDER, "").apply();
		this.stage.settle();
		TestObjects.call(this.screen.gui, "reveal", new Class<?>[] { Object.class, float.class, float.class, float.class },
				list, 4500f, 90f, 800f);
		this.stage.settle();
		final List<Object> packs = new ArrayList<>();
		for (final Object widget : this.stage.widgets()) {
			if (widget.toString().startsWith("folderFOLDERpack") && inView(widget)) {
				packs.add(widget);
			}
		}
		final Object pack = packs.get(packs.size() / 2);
		this.stage.press(pack);
		this.stage.settle();
		this.stage.press("folderUP");
		this.stage.settle();
		assertTrue(inView(pack), this.scrolled(list) + "");
	}

	private boolean inView(final Object id) {
		final float[] place = this.stage.places().get(this.stage.widgets().indexOf(id));
		return (place[1] > 0) && ((place[1] + place[3]) < this.screen.board.height);
	}

	@Test
	void aListFollowsTheHandThatDragsItAndNoRowOfItIsChosen() throws Exception {
		maps();
		final String chosen = chosenMap();
		final float[] map = aMap();
		drag(map[0], map[1], map[1] - 400);
		assertEquals(400, scrolled("maps"), 60);
		assertEquals(chosen, chosenMap());
		drag(map[0], map[1], map[1] + 1000);
		assertEquals(0, scrolled("maps"));
	}

	@Test
	void aPressThatTremblesALittleStillChooses() throws Exception {
		maps();
		final String chosen = chosenMap();
		final float[] map = aMap();
		drag(map[0], map[1], map[1] + 6);
		assertEquals(0, scrolled("maps"));
		assertFalse(chosen.equals(chosenMap()));
	}

	@Test
	void theKnobOfTheScrollBarIsDragged() throws Exception {
		maps();
		final String chosen = chosenMap();
		final float[] map = aMap();
		float right = 0;
		for (int i = 0; i < this.stage.widgets().size(); i++) {
			final float[] place = this.stage.places().get(i);
			if (this.stage.widgets().get(i).equals("importMap")) {
				right = place[0] + place[2];
				map[1] = place[1] + 20;
			}
		}
		drag(right - 6, map[1], map[1] + 3000);
		assertTrue(scrolled("maps") > 2000, "at " + scrolled("maps"));
		assertEquals(chosen, chosenMap());
	}

	@Test
	void thePageKeysScrollTheList() throws Exception {
		maps();
		this.stage.key(Input.Keys.PAGE_DOWN);
		this.stage.frame();
		final float one = scrolled("maps");
		assertTrue(one > 400, "at " + one);
		this.stage.key(Input.Keys.END);
		this.stage.frame();
		final float end = scrolled("maps");
		assertTrue(end > (2 * one), "at " + end);
		this.stage.key(Input.Keys.PAGE_UP);
		this.stage.frame();
		assertTrue(scrolled("maps") < end);
		this.stage.key(Input.Keys.HOME);
		this.stage.frame();
		assertEquals(0, scrolled("maps"));
	}

	@Test
	void theWheelScrollsAlsoAfterTheKeysWereUsed() throws Exception {
		maps();
		for (int i = 0; i < 9; i++) {
			this.stage.key(Input.Keys.TAB);
		}
		final float[] map = aMap();
		TestObjects.set(this.screen.gui, "mouseX", map[0]);
		TestObjects.set(this.screen.gui, "mouseY", map[1]);
		for (int i = 0; i < 10; i++) {
			this.screen.scrolled(0, 1);
			this.stage.frame();
		}
		this.stage.frame();
		assertTrue(scrolled("maps") > 800, "at " + scrolled("maps"));
	}

	@Test
	void aFineWheelScrollsAsFarAsItIsTurned() throws Exception {
		maps();
		final float[] map = aMap();
		this.screen.mouseMoved(this.stage.pixel(map[0]), this.stage.pixel(map[1]));
		for (int i = 0; i < 16; i++) {
			this.screen.scrolled(0, 0.125f);
			this.stage.frame();
		}
		this.stage.frame();
		final float parts = scrolled("maps");
		assertTrue(parts > 0, "at " + parts);
		this.screen.scrolled(0, 2);
		this.stage.frame();
		this.stage.frame();
		assertEquals(2 * parts, scrolled("maps"), 0.5f);
	}

	@Test
	void aPressBesideEverythingIsNotTakenForTheOneWhoseReleaseWasLost() throws Exception {
		maps();
		final String chosen = chosenMap();
		final float[] map = aMap();
		this.screen.touchDown(this.stage.pixel(map[0]), this.stage.pixel(map[1]), 0, Input.Buttons.LEFT);
		this.stage.frame();
		// The window lost the mouse here; the next press is on nothing.
		this.screen.touchDown(1, 1, 0, Input.Buttons.LEFT);
		this.stage.frame();
		this.screen.touchDragged(this.stage.pixel(map[0]), this.stage.pixel(map[1]), 0);
		this.screen.touchUp(this.stage.pixel(map[0]), this.stage.pixel(map[1]), 0, Input.Buttons.LEFT);
		this.stage.frame();
		assertEquals(chosen, chosenMap());
	}

	@Test
	void theEndOfALongTextIsSeenWhileItIsTyped() throws Exception {
		maps();
		this.stage.press("mapFilter");
		this.stage.type("a long name that does not fit into the field and a zebra");
		assertTrue(this.stage.written.stream()
				.anyMatch(one -> one.text.endsWith("zebra") && !one.cut && (one.right <= (one.clip[2] + 1))),
				this.stage.written.toString());
	}

	@Test
	void whatIsPastedIsWrittenAndEditsNothing() throws Exception {
		maps();
		this.stage.press("mapFilter");
		this.stage.type("old ");
		// what the field takes for backspace, delete, select all and cut
		Gdx.app.getClipboard().setContents("a\b\tb\u007f\u0001\u0018c\r\n" + "z".repeat(1000000));
		TestObjects.call(this.screen, "fieldKey", new Class<?>[] { int.class, boolean.class }, Input.Keys.V, true);
		this.stage.frame();
		final String text = TestObjects.get(this.screen, "mapSearch").toString();
		assertEquals("old a  b   c  z", text.substring(0, 15));
		assertEquals(60, text.length());
	}

	@Test
	void aMenuOpenWhileTheWindowChangesDoesNoHarm() throws Exception {
		this.stage.size(1280, 720);
		this.screen.showPage(LauncherScreen.Page.OPTIONS);
		this.stage.settle();
		this.stage.press("droplauncherLanguage");
		assertTrue(this.screen.gui.menuOpen());
		for (int i = 0; i < 20; i++) {
			this.screen.keyDown(Input.Keys.DOWN);
		}
		this.stage.frame();
		this.stage.size(3840, 2160);
		this.stage.scale(75);
		this.stage.frame();
		assertFalse(this.screen.gui.menuOpen());
		this.stage.size(1280, 720);
		this.stage.frame();
	}

	@Test
	void theMenuOfASlotClosesWhenAnotherMapHasNoSuchSlot() throws Exception {
		this.screen.preferences.edit().putString(LauncherKeys.KEY_MAP, "Maps\\Custom\\m2.w3x").apply();
		maps();
		this.stage.press("type3");
		assertTrue(this.screen.gui.menuOpen());
		// The map's file was deleted meanwhile and the list shows another one.
		this.screen.preferences.edit().putString(LauncherKeys.KEY_MAP, "Maps\\Custom\\m0.w3x").apply();
		this.stage.settle();
		if (this.screen.gui.menuOpen()) {
			this.stage.key(Input.Keys.DOWN);
			this.stage.key(Input.Keys.ENTER);
		}
		assertFalse(this.screen.gui.menuOpen());
	}

	@Test
	void aMapThatFailedToArriveIsToldAfterTheDialogThatWasOpen() throws Exception {
		this.screen.showPage(LauncherScreen.Page.LAN);
		this.stage.settle();
		this.screen.dialog = LauncherScreen.Dialog.EXIT;
		TestObjects.set(this.screen.lan.model, "mapFailedTitle", "Map");
		TestObjects.set(this.screen.lan.model, "mapFailedText", "It broke off");
		this.stage.frame();
		this.stage.key(Input.Keys.ESCAPE);
		this.stage.frame();
		assertEquals(LauncherScreen.Dialog.LAN_NOTICE, this.screen.dialog);
	}

	/** The ring around what the keyboard is on, once lists have scrolled to it, is whole on the screen. */
	@Test
	void whatTheKeyboardIsOnIsSeenOnEveryPage() throws Exception {
		final Set<String> unseen = new TreeSet<>();
		for (final LauncherScreen.Page page : LauncherScreen.Page.values()) {
			this.screen.showPage(page);
			this.stage.settle();
			this.stage.key(Input.Keys.TAB);
			final int widgets = this.stage.widgets().size();
			for (int i = 0; i < (widgets + 80); i++) {
				// a list scrolls to its row from the next frame on
				this.stage.frame();
				final float[] ring = (float[]) TestObjects.get(this.screen.gui, "focusRing");
				final Object on = TestObjects.get(this.screen.gui, "keyFocus");
				if (ring == null) {
					unseen.add(page + " " + on + " has none");
				}
				else if ((ring[0] < -1) || (ring[1] < -1) || ((ring[0] + ring[2]) > (this.screen.board.width + 1))
						|| ((ring[1] + ring[3]) > (this.screen.board.height + 1))) {
					unseen.add(page + " " + on + " " + Arrays.toString(ring));
				}
				this.stage.key(Input.Keys.TAB);
			}
			this.screen.dialog = LauncherScreen.Dialog.NONE;
		}
		assertEquals(Set.of(), unseen);
	}

	@Test
	void theTabKeyReachesEveryWidgetOfEveryPageAndEscapeLeadsHome() throws Exception {
		for (final LauncherScreen.Page page : LauncherScreen.Page.values()) {
			this.screen.showPage(page);
			this.stage.settle();
			final Set<Object> reached = new HashSet<>();
			this.stage.key(Input.Keys.TAB);
			final int widgets = this.stage.widgets().size();
			for (int i = 0; i < (widgets + 80); i++) {
				reached.add(TestObjects.get(this.screen.gui, "keyFocus"));
				this.stage.key(Input.Keys.TAB);
			}
			final Set<Object> missed = new HashSet<>(this.stage.widgets());
			missed.removeAll(reached);
			assertEquals(Set.of(), missed, page.toString());
			this.screen.mouseMoved(0, 0);
			for (int i = 0; (i < 4) && (this.screen.page != LauncherScreen.Page.HOME); i++) {
				this.stage.key(Input.Keys.ESCAPE);
			}
			assertEquals(LauncherScreen.Page.HOME, this.screen.page, page.toString());
			this.screen.dialog = LauncherScreen.Dialog.NONE;
		}
	}

	private Object keyOn() {
		return TestObjects.get(this.screen.gui, "keyFocus");
	}

	private void tabTo(final Object id) {
		for (int i = 0; (i < 400) && !id.equals(keyOn()); i++) {
			this.stage.key(Input.Keys.TAB);
		}
		assertEquals(id, keyOn());
		// The list scrolls to it.
		this.stage.frame();
		this.stage.frame();
	}

	/** Also back from a page, to the entry it was opened by. */
	@Test
	void theKeyboardIsBackWhereItWasOnceAWindowCloses() throws Exception {
		this.screen.showPage(LauncherScreen.Page.OPTIONS);
		this.stage.settle();
		for (int i = 0; i < 4; i++) {
			this.stage.key(Input.Keys.TAB);
		}
		final Object before = keyOn();
		this.screen.dialog = LauncherScreen.Dialog.EXIT;
		this.stage.frame();
		this.stage.key(Input.Keys.TAB);
		assertFalse(before.equals(keyOn()));
		this.stage.key(Input.Keys.ESCAPE);
		this.stage.frame();
		assertEquals(LauncherScreen.Dialog.NONE, this.screen.dialog);
		assertEquals(before, keyOn());
		assertTrue(TestObjects.get(this.screen.gui, "focusRing") != null);
	}

	/** The field of such a window takes the letters all the time, the ring may be on a button. */
	@Test
	void enterOnCancelDoesNotRename() throws Exception {
		this.stage.replay("Mine");
		this.screen.showPage(LauncherScreen.Page.REPLAY);
		this.stage.settle();
		final Object entry = this.stage.<java.util.List<?>>get("replayList").get(0);
		final String name = ((com.etheller.warsmash.launcher.GameCatalog.ReplayEntry) entry).name;
		TestObjects.call(this.screen, "openRenameReplay",
				new Class<?>[] { com.etheller.warsmash.launcher.GameCatalog.ReplayEntry.class }, entry);
		this.stage.frame();
		this.stage.type("2");
		tabTo("renameReplayCancel");
		this.stage.key(Input.Keys.ENTER);
		this.stage.settle();
		assertEquals(LauncherScreen.Dialog.NONE, this.screen.dialog);
		assertEquals(name, ((com.etheller.warsmash.launcher.GameCatalog.ReplayEntry) this.stage
				.<java.util.List<?>>get("replayList").get(0)).name);
	}

	@Test
	void theMenuKeyOpensTheMenuOfTheRowTheKeyboardIsOn() throws Exception {
		this.stage.replay("Mine");
		this.screen.showPage(LauncherScreen.Page.REPLAY);
		this.stage.settle();
		final Object row = this.stage.widgets().stream().filter(id -> id.toString().contains("Mine")).findFirst().get();
		tabTo(row);
		this.stage.key(Input.Keys.MENU);
		assertTrue(this.screen.gui.menuOpen());
		final float[] at = (float[]) TestObjects.get(this.screen.gui, "menuAt");
		// The mouse rests over the menu meanwhile.
		TestObjects.set(this.screen.gui, "mouseX", at[0] + 20);
		TestObjects.set(this.screen.gui, "mouseY", at[1] + 20);
		this.stage.key(Input.Keys.DOWN);
		this.stage.key(Input.Keys.DOWN);
		this.stage.key(Input.Keys.ENTER);
		assertEquals(LauncherScreen.Dialog.DELETE_REPLAY, this.screen.dialog);
	}
}
