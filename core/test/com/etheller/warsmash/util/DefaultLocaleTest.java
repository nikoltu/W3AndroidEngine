package com.etheller.warsmash.util;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.launcher.CampaignChoice;
import com.etheller.warsmash.launcher.GameResult;
import com.etheller.warsmash.launcher.LauncherLanguage;
import com.etheller.warsmash.launcher.LauncherNumbers;
import com.etheller.warsmash.launcher.LauncherStrings;
import com.etheller.warsmash.launcher.PlayerBackup;
import com.etheller.warsmash.viewer5.handlers.mdx.ReplaceableIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;

/**
 * File paths and data keys must not change with the phone's language: Arabic writes digits as Arabic-Indic ones,
 * Turkish lower-cases I to a dotless i.
 */
class DefaultLocaleTest {
	private Locale saved;

	@BeforeEach
	void remember() {
		this.saved = Locale.getDefault();
	}

	@AfterEach
	void restore() {
		Locale.setDefault(this.saved);
		LauncherLanguage.use(LauncherLanguage.ENGLISH);
	}

	private static void check() {
		assertEquals("00", ReplaceableIds.getIdString(0));
		assertEquals("12", ReplaceableIds.getIdString(12));
		final IniFile ini = new IniFile("[Info]\nIdentifier=1\n");
		assertNotNull(ini.getSection("INFO"));
		assertEquals("1", ini.getSection("INFO").get("identifier"));
	}

	@Test
	void arabicDigitsStayAscii() {
		Locale.setDefault(new Locale("ar", "EG"));
		check();
	}

	@Test
	void turkishCaseStaysAscii() {
		Locale.setDefault(new Locale("tr", "TR"));
		check();
	}

	private static final Locale[] TRAPS = { new Locale("ar", "EG"), new Locale("tr", "TR"), new Locale("hi", "IN") };

	/** What the player reads follows the launcher's language and what the files hold follows none. */
	@Test
	void textsAndFilesDoNotFollowTheSystem() throws IOException {
		final GameResult result = new GameResult();
		result.result = "victory";
		result.map = "Maps\\ISLAND.w3x";
		result.seconds = 3725;
		final String[] first = written(result);
		assertEquals("12,345 | 1.9 GB | 45 % | 1.75 | 1:02:05 | 01:02:05", first[0]);
		for (final Locale locale : TRAPS) {
			Locale.setDefault(locale);
			assertArrayEquals(first, written(result), locale.toString());
			LauncherLanguage.use("frFR");
			assertEquals("1,9 Go", LauncherStrings.size(1_900_000_000L));
			LauncherLanguage.use("ruRU");
			assertEquals("850 МБ", LauncherStrings.size(850_000_000L));
			LauncherLanguage.use(LauncherLanguage.ENGLISH);
		}
	}

	private static String[] written(final GameResult result) throws IOException {
		return new String[] { LauncherNumbers.whole(12345) + " | " + LauncherStrings.size(1_900_000_000L) + " | "
				+ LauncherNumbers.percent(45) + " | " + LauncherNumbers.wins(1.75) + " | " + result.playTime() + " | "
				+ CampaignChoice.elapsed(result.seconds), result.toJson(),
				GameResult.fromJson(result.toJson()).toJson(), PlayerBackup.fileName(LocalDate.of(2026, 3, 7)),
				CSaveStorage.safeName("ISLAND I") };
	}

	/** A letter's case, a number or a date without a language is the device's: only a fixed one is the same everywhere. */
	@Test
	void nothingIsFormattedInTheSystemsLanguage() throws IOException {
		final Pattern trap = Pattern.compile("\\.to(?:Lower|Upper)Case\\(\\)|String\\.format\\(\\s*(?!\\s|(?:java\\.util\\.)?Locale\\.|locale)"
				+ "|\\.printf\\(\\s*\"|new DecimalFormat\\(|DateTimeFormatter\\.ofPattern\\(\"[^\"]*\"\\)");
		final List<String> found = new ArrayList<>();
		for (final String root : new String[] { "src/com/etheller", "../android/src", "../desktop/src", "../shared/src",
				"../lua/src" }) {
			if (!new File(root).isDirectory()) {
				continue;
			}
			try (Stream<Path> files = Files.walk(new File(root).toPath())) {
				for (final Path file : files.filter(path -> path.toString().endsWith(".java"))
						.collect(Collectors.toList())) {
					final String source = new String(Files.readAllBytes(file), StandardCharsets.UTF_8)
							.replaceAll("(?m)//.*$", "");
					final Matcher matcher = trap.matcher(source);
					while (matcher.find()) {
						found.add(file.getFileName() + ": " + matcher.group());
					}
				}
			}
		}
		assertEquals(new ArrayList<>(), found);
	}
}
