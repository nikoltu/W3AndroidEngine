package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * What the pages of the Android launcher have to do so that they stand while names are long, files come and go and a
 * finger presses beside a small button. The views run on a device only, so the pages' own code is read.
 */
class AndroidPageStandTest {
	private static final File PAGES = new File("../android/src/com/etheller/warsmash/android");

	private static String page(final String name) throws IOException {
		return new String(Files.readAllBytes(new File(PAGES, name + ".java").toPath()), StandardCharsets.UTF_8)
				.replace("\r\n", "\n");
	}

	/** A method from its head to the brace that closes it. */
	private static String method(final String page, final String head) throws IOException {
		final String source = page(page);
		final int at = source.indexOf(head);
		assertTrue(at >= 0, page + " has no " + head);
		return source.substring(at, source.indexOf("\n\t}\n", at));
	}

	/** A field cuts what it is given to its length: a cursor set behind the uncut text closes the launcher. */
	@Test
	void aFieldsCursorStandsInItsOwnText() throws Exception {
		final List<String> wrong = new ArrayList<>();
		for (final File file : PAGES.listFiles((dir, name) -> name.endsWith(".java"))) {
			for (final String line : page(file.getName().replace(".java", "")).split("\n")) {
				if (line.contains(".setSelection(") && !line.contains("setSelection(field.length())")) {
					wrong.add(file.getName() + ": " + line.trim());
				}
			}
		}
		assertEquals(new ArrayList<String>(), wrong);
		final String rename = method("ReplayPage", "void showRenameReplay(");
		final int filter = rename.indexOf("LengthFilter(NAME_LETTERS)");
		assertTrue((filter >= 0) && (filter < rename.indexOf("field.setText(entry.name)")),
				"a replay's name is cut to a player's");
	}

	/**
	 * A download or an import that ends while a map list stands must leave the list and its folders as they were drawn:
	 * without them the next tap on a map closed the launcher, and the LAN page listed nothing after the catalog was new.
	 */
	@Test
	void aMapListStaysUsableWhenTheMapFilesChange() throws Exception {
		for (final String page : new String[] { "CustomGamePage", "LanPage" }) {
			final String forget = method(page, "\tvoid forget()");
			assertFalse(forget.contains("= null"), page + " loses the list it shows");
			assertTrue(forget.contains("this.outdated = true;"), page);
			final String source = page(page);
			assertEquals(1, source.split("catalog\\.mapFolders\\(\\)", -1).length - 1,
					page + " takes the folders of another list than its own");
			assertTrue(method(page, "\tprivate void read(").contains("this.folders = this.activity.catalog.mapFolders();"));
		}
		assertTrue(method("CustomGamePage", "\tvoid forget()").contains("this.activity.lanPage.forget();"),
				"the LAN page does not learn of new maps");
		assertTrue(method("CustomGamePage", "\tvoid showCustom()").contains("|| this.outdated"));
		assertTrue(method("LanPage", "\tvoid showCreate()").contains("|| this.outdated"));
		assertTrue(method("LanPage", "\tvoid showChangeMapDialog()").contains("|| this.outdated"));
	}

	/** A search lists the maps of all folders; the list after it, or after the game, opens the chosen map's own. */
	@Test
	void aMapChosenFromASearchOpensItsFolder() throws Exception {
		final String list = method("LauncherViews", "\tint fillFolderList(");
		final int kept = list.indexOf("putString(key, MapFolders.idOf(line.map.path))");
		assertTrue((kept >= 0) && (kept < list.indexOf("chosenMaps.accept(line.map)")));
	}

	/** A slow card takes milliseconds for a file: thousands of maps deleted while the page waits look like a crash. */
	@Test
	void mapListsAskNothingOfTheDiskWhileTheyAreShown() throws Exception {
		assertFalse(method("CustomGamePage", "\tprivate View mapRow(").contains("importedMap("), "asked for every row");
		final String actions = page("CustomContentActions");
		for (final String work : new String[] { "importedMaps(", "deleteImportedMaps(" }) {
			for (int at = actions.indexOf("CustomContent." + work); at >= 0; at = actions.indexOf("CustomContent." + work, at + 1)) {
				assertTrue(actions.substring(0, at).endsWith("LauncherDisk.WORK.run(() -> "), work);
			}
		}
	}

	/** The lobby has the slots of the map shown now: a menu opened for another map must not write into them. */
	@Test
	void aSlotsMenuChoosesOnlyForItsOwnMap() throws Exception {
		final String row = method("CustomGamePage", "\tprivate View slotRow(");
		int choices = 0;
		for (int at = row.indexOf("choice -> "); at >= 0; at = row.indexOf("choice -> ", at + 1)) {
			assertTrue(row.substring(0, at).endsWith("whileShown(details, "), row.substring(at, row.indexOf('\n', at)));
			choices++;
		}
		assertEquals(4, choices);
	}

	@Test
	void theKeyboardGoesWithThePageItWasOpenedOn() throws Exception {
		final String open = method("LauncherActivity", "\tprivate void setPage(");
		assertTrue(open.contains("previous.findFocus()") && open.contains("this.dialogs.hideKeyboard(typed);"));
		assertTrue(method("MapsPage", "\tprivate void search(").contains("hideKeyboard("), "it covers what was found");
	}

	@Test
	void aGameThatWasNotCreatedCanBeTriedAgain() throws Exception {
		final String create = method("LanPage", "\tprivate void create()");
		assertEquals(create.split("showMessage\\(", -1).length, create.split("allowCreate\\(\\);", -1).length,
				"Create Game stays grey after a refusal");
	}

	/** The model lets go of the oldest lines, so the number it holds says nothing about new ones. */
	@Test
	void theLobbysChatCountsTheLinesThatAreGone() throws Exception {
		final String chat = method("LobbyPage", "\tprivate void fillChat(");
		assertTrue(chat.contains("gone + lines.size()"), "nothing new is shown once the chat is full");
	}

	@Test
	void theRedCrossOfARowHasAFingersRoom() throws Exception {
		assertTrue(method("LauncherViews", "\tLauncherKit.GlueButton rowDelete(").contains("fingerRoom(button)"));
		// At the right end of a row, in the corner of a frame and in the middle of a row.
		assertEquals(504, LauncherBoard.touchStart(540, 54, 96, 600));
		assertEquals(0, LauncherBoard.touchStart(8, 44, 96, 600));
		assertEquals(21, LauncherBoard.touchStart(42, 54, 96, 600));
	}

	/** The network lets go of a stalled download only after its time limit, which Cancel must not wait for. */
	@Test
	void cancelLeavesAStalledUpdateAtOnce() throws Exception {
		final String cancel = method("UpdatePrompt", "\tprivate void cancelDownload()");
		assertTrue(cancel.contains("state = State.OFFER;") && cancel.contains("render();"), cancel);
		assertTrue(method("UpdatePrompt", "\tprivate void download()").contains("if (mine != run) {"),
				"a cancelled download still says how it went");
	}

	@Test
	void anInstallScreenThatDoesNotOpenIsTold() throws Exception {
		final String result = method("UpdatePrompt", "\tprivate void onInstallResult(");
		final int start = result.indexOf("startActivity(confirm)");
		assertTrue(result.indexOf("catch (final RuntimeException e)", start) > start, "the launcher is closed");
	}

	/** A picture that fails is drawn with its fallback for good, so the preparation asks why it failed. */
	@Test
	void theArtIsNotCalledPreparedOnceTheDataIsGone() throws Exception {
		final String prepare = method("SkinCache", "\tvoid prepare(");
		assertEquals(3, prepare.split("ArtPreparation\\.check\\(", -1).length, prepare);
		assertTrue(prepare.lastIndexOf("ArtPreparation.check(") < prepare.indexOf("write(file(STAMP), this.key)"));
		assertTrue(method("PrepPage", "\tprivate void prepFailed(").contains("R.string.import_fail_space"));
	}

	/** A device without the picker or the settings screen would close the launcher. */
	@Test
	void theScreensOfAndroidThatADeviceCanLackAreAskedForWithCare() throws Exception {
		final List<String> bare = new ArrayList<>();
		for (final File file : PAGES.listFiles((dir, name) -> name.endsWith(".java"))) {
			final String name = file.getName().replace(".java", "");
			if (name.equals("SystemScreens")) {
				continue;
			}
			final String page = page(name);
			for (final String action : new String[] { "ACTION_OPEN_DOCUMENT", "ACTION_MANAGE_APP_ALL_FILES_ACCESS",
				"ACTION_APPLICATION_DETAILS_SETTINGS" }) {
				if (page.contains("Intent." + action) || page.contains("Settings." + action)) {
					if (!page.contains("SystemScreens.pick(") && !page.contains("ActivityNotFoundException")) {
						bare.add(name + ": " + action);
					}
				}
			}
		}
		assertTrue(bare.isEmpty(), "opened without a word for a device that lacks it: " + bare);
		assertTrue(!page("CustomContentActions").contains("this.activity.startActivity"));
		assertTrue(!page("DataFolderActivity").contains("startActivityForResult("));
	}

	/** Back from the browser the map search showed only the maps of the last page. */
	@Test
	void theMapSearchIsDrawnAgainWithAllItsPages() throws Exception {
		assertTrue(method("MapsPage", "\tprivate void showList()").contains("fillResults(this.found.results());"));
		assertTrue(method("MapsPage", "\tprivate void search(").contains("page = this.found.nextPage();"));
	}

	@Test
	void aMovieStartsOnceAndOnlyOverThePageItWasTappedOn() throws Exception {
		final String play = method("CampaignPage", "\tprivate void playMovies(");
		assertTrue(play.contains("if (this.askingMovies == generation) {"), play);
		assertTrue(play.contains("generation != this.activity.generation") && play.contains("!this.activity.resumed"),
				play);
	}

	/** Android often ends the app while its file picker or a permission screen is open, and makes the window anew. */
	@Test
	void aChoiceOfGameDataOutlivesTheWindow() throws Exception {
		final String create = method("DataFolderActivity", "\tprotected void onCreate(");
		final String save = method("DataFolderActivity", "\tprotected void onSaveInstanceState(");
		for (final String kept : new String[] { "asking", "storageDenied", "pendingTree", "pendingGameFile",
			"failedTree" }) {
			assertTrue(save.contains("this." + kept + ")"), kept + " is not kept");
			assertTrue(create.contains("this." + kept + " = savedInstanceState."), kept + " is not taken up again");
		}
		assertTrue(create.contains("direct = this.asking ||"), "the update window covers the answer");
	}

	/** The first start can take minutes on a slow device, which must not go to sleep over them. */
	@Test
	void thePreparationKeepsTheScreenOnUntilItEnds() throws Exception {
		assertTrue(method("PrepPage", "\tprivate void startPrep(").contains("setWorking(true);"));
		assertTrue(method("PrepPage", "\tprivate void prepFailed(").contains("setWorking(false);"));
		assertTrue(method("PrepPage", "\tprivate void prepared(").contains("setWorking(false);"));
		// The page is built again in the middle of the work.
		assertTrue(method("PrepPage", "\tprivate void buildPrep(").contains("setKeepScreenOn(this.prepWorking);"));
		assertTrue(method("PrepPage", "\tprivate void showStep(").contains("R.string.import_left"));
	}

	@Test
	void aBackupWithoutAPickerTellsWhatToDo() throws Exception {
		assertTrue(method("BackupActions", "\tprivate void choose(").contains("R.string.picker_missing_detail"));
	}

	/**
	 * Rename, Delete and Select of a profile are 32 dp on a phone: the row's own tap lies under them and takes whatever
	 * goes beside a button that has no cell of its own.
	 */
	@Test
	void theSmallButtonsHaveRoomForAFinger() throws IOException {
		final String actions = method("ProfilePage", "\tprivate void rowActions(");
		assertTrue(actions.contains("markTouch(size, h)"));
		for (final String button : new String[] { "select", "delete", "edit" }) {
			assertTrue(actions.contains("rowAction(row, " + button + ", x, cell, size, h);"), button);
		}
		assertTrue(actions.contains("fingerRoom(select);"));
		assertTrue(method("LauncherViews", "\tLauncherKit.GlueButton editButton(").contains("fingerRoom(button);"));
		assertTrue(method("LauncherViews", "\tLauncherKit.GlueButton rowDelete(").contains("fingerRoom(button);"));
	}
}
