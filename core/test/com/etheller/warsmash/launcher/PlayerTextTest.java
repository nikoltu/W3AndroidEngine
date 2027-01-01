package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * What the launchers and the game's interface show a player comes from the tables of the languages (strings.xml,
 * SmashStrings.fdf) or the game's data, not from a string in the code.
 */
class PlayerTextTest {
	private static final String CORE = "src/com/etheller/warsmash/";
	private static final String[] SOURCES = { CORE + "launcher", CORE + "lan", CORE + "viewer5/handlers/w3x/ui",
		CORE + "WarsmashGdxMapScreen.java", CORE + "WarsmashGdxMenuScreen.java",
		"../android/src", "../desktop/src/com/etheller/warsmash/desktop/launcher" };

	/** Two words, or a word with the marks of a sentence. */
	private static final Pattern PROSE = Pattern
			.compile("\\p{L}{2,}[,:;)]? +\\(?\\p{L}{2,}|\\p{L}{3,}(\\.\\.\\.|…|!$)|^ ?\\(?\\p{Lu}\\p{Ll}{2,}\\)?[:.] ?$");
	/** The animations of the menus and the cursor, and the letters of a date. */
	private static final Pattern ANIMATION = Pattern.compile(" (Birth|Death|Stand)$|^Scroll |yyyy|H:mm");
	private static final Pattern WORD = Pattern.compile("(?<![%\\p{L}])\\p{L}{2,}");
	/** Calls that put what they are given on the screen: one word in them is a text already. */
	private static final Set<String> SHOWN = names("setText text fittedText label fitLabel drawText drawCentered "
			+ "textColored setTitle setHint setContentTitle setContentText showMessage showQuestion makeText showLine "
			+ "displayTimedText showGameMessage setTooltipText setContentDescription notice lines hint");
	/** Such a call with a string of its own, not one handed to another call inside it. */
	private static final Pattern SHOWING = Pattern.compile("\\b(" + String.join("|", SHOWN)
			+ ")\\([^();\"]*\"((?:[^\"\\\\\\n]|\\\\.)*)\"");
	/** Calls whose strings nobody reads on the screen: logs, errors of the program, names and searches. */
	private static final Set<String> SILENT = names("d i w e wtf v warn info error debug log trace println printf note "
			+ "smashString decoratedString relabel super getDecoratedString getFrameByName createFrame createFrameByType compile equals equalsIgnoreCase "
			+ "startsWith endsWith contains indexOf replaceAll split matches getProperty getField setField get put "
			+ "getSharedPreferences Thread File StringFrame TextureFrame SpriteFrame FrameDefinition phase begin mark "
			+ "SuppressWarnings setRequestProperty setProperty startSection beginSection");

	/** What a developer reads: reports, logs, counters, a tool without a screen; and what only the graphics driver does. */
	private static final Set<String> ENGLISH_FILES = names("ProblemReport CrashReport SessionLog AndroidSessionLog ExitLogs "
			+ "MemoryState ReportNotes MapIssue DataManifest NameListing LanHeadless LanDesyncReport LanStateDumps StateDumpDiff PerfIndicator MapFileException CampaignAnswers "
			+ "BackdropTransition");

	/** Texts that stay as they are. */
	private static final Set<String> ALLOWED = new HashSet<>(Arrays.asList(
			// the reason of a failed game, as the game itself writes it: the launcher reads it and says it in the player's language
			"LauncherScreen:  (not in the game data)",
			// Names: a key, products, the languages in their own words, sites.
			"ControlGroupBar: Shift", "HudLayoutEditor: Shift", "TouchLayoutView: Shift", "LanPage: LAN", "LobbyPage: LAN",
			"LauncherLanguage: Español (España)", "LauncherLanguage: Español (Latinoamérica)",
			"LauncherLanguage: Português (Brasil)", "GameDataFolders: Warcraft III", "MapSources: Hive Workshop",
			"MapDownloads: WC3-Android-launcher map browser (+https://github.com/nikoltu/W3AndroidEngine)",
			// What is written into files, reports and logs, and what is looked for in them.
			"AndroidLauncher:  (not in the game data)", "AndroidLauncher: game activity created",
			"AndroidLauncher: game paused", "AndroidLauncher: load end (peak pss ", "AndroidLauncher: load start",
			"DataFolderCheck: Build Key", "DataFolderCheck: Tags!", "DataFolderCheck: Version!",
			"GameArtSource: =MPQ\\nPath", "GameArtSource: Count=1\\nType00=CASC\\nPath00=\\\"",
			"GameCatalog: a Warcraft III replay", "GameImportService: Warsmash launcher ",
			"LauncherActivity: launcher created", "LauncherScreen: Game data import\\n",
			"LauncherScreen: Warsmash launcher ", "MapFiles:  (folder exists ",
			"MapFiles: ); on Android the shared storage needs All files access", "MapFiles: No map file ",
			"MeleeUIMessages: NOTEXTERN Unknown ('", "MeleeUIMessages: NOTEXTERN Unknown Level ",
			"OptionsPage: Warsmash bug report",
			"PrefsRepair: <?xml version='1.0' encoding='utf-8' standalone='yes' ?>\\n<map>\\n",
			"SkinArt: Forsaken Kingdom UI", "SkinArt: Reforged DE", "SkinArt: Reforged HD", "SkinArt: Reforged UI", "SkinArt: mission pictures",
			"SkinArt: tutorial loading screen", "WarsmashApplication: low memory",
			// Why a target was let go and what was built when, for the trace of the hero arena and the start.
			"MeleeUI: another hero", "MeleeUI: attack cannot target", "MeleeUI: hero dead", "MeleeUI: hero gone",
			"MeleeUI: first uses of the interface", "MeleeUI: interface bars and menus", "MeleeUI: interface console",
			"MeleeUI: interface cursor and replay panel", "MeleeUI: interface layout", "MeleeUI: interface minimap",
			"MeleeUI: interface panels and command card", "MeleeUI: interface portrait",
			"MeleeUI: interface skin and templates", "MeleeUI: invulnerable or allied", "MeleeUI: no attack",
			"MeleeUI: not visible", "MeleeUI: order on another target",
			"WarsmashGdxMapScreen: first selection read ahead", "WarsmashGdxMapScreen: game screen shown",
			"WarsmashGdxMapScreen: interface main slice", "WarsmashGdxMapScreen: lip sync",
			"WarsmashGdxMapScreen: map end", "WarsmashGdxMapScreen: map start",
			"WarsmashGdxMapScreen: update ui scene",
			// The menus of the game itself, which are still to be moved to the tables.
			"MenuBattleNet: Frozen Throne USA-1",
			"MenuMapStart: game screen set up", "MenuMapStart: map file, info, world edit data and strings read",
			"MenuMapStart: map loaded, game screen made", "MenuMapStart: result=REJECTED reason=",
			"MenuMapStart: start of the load", "MenuSkirmish: NOTEXTERN: default description string",
			"MenuSkirmish: NOTEXTERN: default name string"));

	private static Set<String> names(final String list) {
		return new HashSet<>(Arrays.asList(list.split(" ")));
	}

	/** The strings of a source file that read like a text for the player. */
	static List<String> textsIn(final String source) {
		final List<String> texts = new ArrayList<>();
		final Deque<String> calls = new ArrayDeque<>();
		String word = "";
		boolean wordEnded = false;
		boolean thrown = false;
		for (int i = 0; i < source.length(); i++) {
			final char c = source.charAt(i);
			if (source.startsWith("//", i)) {
				i = lineEnd(source, i);
			}
			else if (source.startsWith("/*", i)) {
				i = source.indexOf("*/", i) + 1;
			}
			else if (c == '\'') {
				i = source.charAt(i + 1) == '\\' ? source.indexOf('\'', i + 3) : i + 2;
			}
			else if (c == '"') {
				final int start = i + 1;
				for (i++; source.charAt(i) != '"'; i++) {
					if (source.charAt(i) == '\\') {
						i++;
					}
				}
				final String text = source.substring(start, i);
				if (!thrown && isText(text, calls)) {
					texts.add(text);
				}
			}
			else if (Character.isJavaIdentifierPart(c)) {
				word = wordEnded ? String.valueOf(c) : word + c;
				wordEnded = false;
				thrown |= word.equals("throw") && !Character.isJavaIdentifierPart(source.charAt(i + 1));
			}
			else {
				if (c == '(') {
					calls.push(word);
					word = "";
				}
				else if ((c == ')') && !calls.isEmpty()) {
					calls.pop();
				}
				else if (c == ';') {
					thrown = false;
				}
				if (!Character.isWhitespace(c)) {
					word = "";
				}
				wordEnded = true;
			}
		}
		return texts;
	}

	private static int lineEnd(final String source, final int from) {
		final int end = source.indexOf('\n', from);
		return end < 0 ? source.length() : end;
	}

	private static boolean isText(final String text, final Deque<String> calls) {
		if (text.contains("\\\\") || ANIMATION.matcher(text).find()) {
			return false;
		}
		final String nearest = calls.stream().filter(call -> !call.isEmpty()).findFirst().orElse("");
		for (final String call : calls) {
			if (SILENT.contains(call) || call.endsWith("Exception") || call.endsWith("Error")) {
				return false;
			}
		}
		final String plain = text.replaceAll("\\\\[ntr\"\\\\]", " ").replaceAll("\\|[cC]\\p{XDigit}{8}|\\|[rRnN]", "");
		return PROSE.matcher(plain).find() || (SHOWN.contains(nearest) && WORD.matcher(plain).find());
	}

	/** The words of the strings in the calls that put them on the screen, in a source that is mostly not interface. */
	private static List<String> shownIn(final String source) {
		final List<String> texts = new ArrayList<>();
		final Matcher call = SHOWING.matcher(source);
		while (call.find()) {
			if (WORD.matcher(call.group(2)).find() && !call.group(2).contains("\\\\")) {
				texts.add(call.group(2));
			}
		}
		return texts;
	}

	@Test
	void aLiteralInACallThatShowsItIsFound() {
		assertEquals(Arrays.asList("Hello", " gold"), shownIn("log(\"no\"); ui.setText(label, \"Hello\");"
				+ "frame.setText(label, count + \" gold\"); setText(name(\"KEY\")); drawText(\"1 / 2\");"));
	}

	/** The simulation, the readers and the renderer have no words of their own for a label either. */
	@Test
	void noOtherPackageShowsAStringOfTheCode() throws IOException {
		final List<String> wrong = new ArrayList<>();
		int read = 0;
		for (final String root : new String[] { "src", "../shared/src", "../desktop/src", "../lua/src" }) {
			if (!new File(root).isDirectory()) {
				continue;
			}
			try (Stream<Path> files = Files.walk(new File(root).toPath())) {
				for (final Path file : files.filter(path -> path.toString().endsWith(".java"))
						.collect(Collectors.toList())) {
					final String path = file.toString().replace('\\', '/');
					// The model viewer of the developers has no translation; the reader of particles names its fields.
					if (path.contains("/desktop/editor/") || path.endsWith("/EventObjectEmitterObject.java")
							|| Arrays.stream(SOURCES).anyMatch(path::startsWith)) {
						continue;
					}
					read++;
					for (final String text : shownIn(new String(Files.readAllBytes(file), StandardCharsets.UTF_8))) {
						wrong.add(file.getFileName() + ": " + text);
					}
				}
			}
		}
		assertTrue(read > 1000, "read only " + read + " files");
		assertEquals(Collections.emptyList(), wrong);
	}

	@Test
	void aTextIsToldFromALogAndAName() {
		assertEquals(Arrays.asList("Waiting for players", "Close", "Level: "), textsIn("a.setText(\"Close\");"
				.replace("a.", "title = \"Waiting for players\"; // \"Not this one\"\n a.")
				+ "log.info(\"The map was read\"); throw new X(\"No such map\"); s = \"Level: \" + n;"
				+ "smashString(\"SMASH_X\", \"A default text\"); file(\"UI\\\\A folder\\\\a b.blp\"); c = '\"';"));
	}

	@Test
	void theLaunchersAndTheInterfaceShowNoTextOfTheCode() throws IOException {
		final Set<String> found = new TreeSet<>();
		for (final String folder : SOURCES) {
			try (Stream<Path> files = Files.walk(new File(folder).toPath())) {
				for (final Path file : files.filter(path -> path.toString().endsWith(".java"))
						.collect(Collectors.toList())) {
					final String type = file.getFileName().toString().replace(".java", "");
					if (ENGLISH_FILES.contains(type)) {
						continue;
					}
					for (final String text : textsIn(new String(Files.readAllBytes(file), StandardCharsets.UTF_8))) {
						found.add(type + ": " + text);
					}
				}
			}
		}
		final Set<String> texts = new TreeSet<>(found);
		texts.removeAll(ALLOWED);
		assertTrue(texts.isEmpty(), "in the code instead of the tables of the languages:\n" + String.join("\n", texts));
		final Set<String> gone = new TreeSet<>(ALLOWED);
		gone.removeAll(found);
		assertEquals(new TreeSet<>(), gone, "allowed, but not there any more");
	}
}
