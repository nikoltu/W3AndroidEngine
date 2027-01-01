package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TimeZone;
import java.util.TreeMap;
import java.util.TreeSet;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A made-up year of 3000 games of every kind for three profiles, against a count of the games made here from the rules
 * alone: on a journey, over both changes of the clock, with days without a game and a clock set back.
 */
class ProfileYearTest {
	private static final int GAMES = 3000;
	private static final String[] NAMES = { "Anna", "Bernd", "Chloe" };
	private static final ZoneId HOME = ZoneId.of("Europe/Berlin");
	private static final String[] RESULTS = { "victory", "victory", "victory", "victory", "defeat", "defeat", "quit",
			"tie" };
	/** The missions of {@link CampaignKeysTest#catalog}: the map, the campaign's number, its section and the place in it. */
	private static final Object[][] MISSIONS = { { "Prologue01", 0, "Tutorial", 1 }, { "Prologue02", 0, "Tutorial", 2 },
			{ "Human01", 1, "Human", 1 }, { "Human02", 1, "Human", 2 }, { "Human02Interlude", 1, "Human", 3 },
			{ "Human03", 1, "Human", 4 }, { "Orc01", 2, "Orc", 1 } };
	private static final String[] DIFFICULTIES = { "easy", "normal", "hard" };
	private static final double[] DIFFICULTY_FACTOR = { 0.6, 1, 1.5 };

	@TempDir
	File temp;
	private final TimeZone zoneBefore = TimeZone.getDefault();
	private GameCatalog.Campaigns campaigns;
	private final AchievementDefs defs = AchievementDefs.classic();
	private final Map<String, List<Played>> played = new LinkedHashMap<>();
	private Device device;

	/** A game as it was given to the profile, with the day on the player's calendar. */
	private static final class Played {
		GameResult result;
		LocalDate day;
		int lobbyRace;
		String mission = "";
		/** Another game of the log stands for it. */
		boolean replaced;

		boolean won() {
			return "victory".equals(this.result.result);
		}

		boolean campaign() {
			return LaunchRequest.SOURCE_CAMPAIGN.equals(this.result.source);
		}

		boolean lan() {
			return LaunchRequest.SOURCE_LAN.equals(this.result.source);
		}

		boolean customMap() {
			return GameResult.KIND_CUSTOM.equals(this.result.kind);
		}
	}

	private static final class Device {
		final File root;
		final ProfileStorageTest.MemoryStore engine = new ProfileStorageTest.MemoryStore();
		final ProfileStorageTest.MemoryStore launcher = new ProfileStorageTest.MemoryStore();
		Profiles profiles;

		Device(final File root) {
			this.root = root;
			root.mkdirs();
			start();
		}

		void start() {
			this.profiles = new Profiles(this.engine, this.launcher, new File(this.root, "Save"));
		}

		PlayerBackup backup() {
			return new PlayerBackup(this.root, this.profiles, new File(this.root.getParentFile(), this.root.getName() + ".ini"),
					"android");
		}
	}

	@BeforeEach
	void campaigns() throws IOException {
		this.campaigns = new GameCatalog.Campaigns(CampaignKeysTest.catalog(new File(this.temp, "data")), null,
				Collections.emptySet(), Collections.emptyMap());
		this.device = new Device(new File(this.temp, "player"));
	}

	@AfterEach
	void zone() {
		TimeZone.setDefault(this.zoneBefore);
	}

	// ---- the year ----

	private void playTheYear() {
		final Random random = new Random(20260101);
		for (final String name : NAMES) {
			this.device.profiles.create(name, 1, false);
			this.played.put(name, new ArrayList<>());
		}
		ZonedDateTime now = ZonedDateTime.of(2026, 1, 5, 18, 0, 0, 0, HOME);
		int made = 0;
		int evening = 0;
		GameResult left = null;
		int leftRace = 0;
		while (made < GAMES) {
			if (--evening < 0) {
				// Days without a game, evenings of a few and days of more games than the limits give for.
				evening = random.nextInt(8) == 0 ? 20 + random.nextInt(25) : random.nextInt(12);
				now = now.plusDays(random.nextInt(6) == 0 ? 2 + random.nextInt(4) : 1).withHour(18 + random.nextInt(5));
			}
			final boolean travels = (now.getDayOfYear() > 190) && (now.getDayOfYear() < 230);
			now = now.withZoneSameInstant(travels ? ZoneId.of("Asia/Tokyo") : HOME).plusMinutes(15 + random.nextInt(50))
					.plusSeconds(random.nextInt(60));
			TimeZone.setDefault(TimeZone.getTimeZone(now.getZone()));
			// For two weeks the device's clock was six weeks behind.
			final boolean behind = (now.getDayOfYear() > 250) && (now.getDayOfYear() < 265);
			final ZonedDateTime clock = behind ? now.minusDays(42) : now;
			final boolean goesOn = (left != null) && (random.nextInt(3) > 0);
			final GameResult result = goesOn ? continued(left, random) : game(random, made);
			final int lobbyRace = goesOn ? leftRace : random.nextInt(5);
			result.profile = goesOn ? left.profile : NAMES[(random.nextInt(10) * 3) / 10 % NAMES.length];
			result.finished = clock.toInstant().toEpochMilli();
			left = !result.game.isEmpty() && (random.nextInt(4) == 0) ? result : null;
			leftRace = lobbyRace;
			log(result, lobbyRace, clock.toLocalDate());
			made++;
			if (random.nextInt(25) == 0) {
				notAGame(random, result.profile, result.finished + 1);
			}
			if (random.nextInt(40) == 0) {
				data(result.profile);
			}
		}
	}

	private void log(final GameResult result, final int lobbyRace, final LocalDate day) {
		final Played game = new Played();
		game.result = GameResult.fromJson(result.toJson());
		game.lobbyRace = lobbyRace;
		game.day = day;
		if (game.campaign()) {
			if (result.customCampaign != null) {
				game.mission = result.mapKey;
			}
			else {
				for (final Object[] mission : MISSIONS) {
					if (result.map.endsWith("\\" + mission[0] + ".w3x") || result.map.endsWith("\\" + mission[0] + ".w3m")) {
						game.mission = result.mapKey.substring(0, result.mapKey.indexOf(':')) + ":" + mission[2] + ":0"
								+ mission[3];
					}
				}
			}
		}
		this.played.get(result.profile).add(game);
		assertTrue(this.device.profiles.recordGame(GameResult.fromJson(result.toJson()), lobbyRace, this.campaigns.catalog));
	}

	/** What is no game of the history: one that did not start, a closed program, a replay watched. */
	private void notAGame(final Random random, final String profile, final long time) {
		final GameResult result = game(random, -1);
		result.source = LaunchRequest.SOURCE_CUSTOM;
		result.profile = profile;
		result.finished = time;
		switch (random.nextInt(4)) {
		case 0:
			result.result = "error";
			break;
		case 1:
			result.result = "crash";
			break;
		case 2:
			result.result = "exit";
			break;
		default:
			result.source = LaunchRequest.SOURCE_REPLAY;
			break;
		}
		this.device.profiles.recordGame(result, 1, this.campaigns.catalog);
	}

	private static GameResult game(final Random random, final int number) {
		final GameResult result = new GameResult();
		result.result = RESULTS[random.nextInt(RESULTS.length)];
		result.race = 1 + random.nextInt(4);
		played(result, random);
		result.cheat = random.nextInt(15) == 0;
		final int kind = random.nextInt(20);
		result.map = "Maps\\(4)Map " + random.nextInt(30) + ".w3x";
		result.mapKey = result.map.substring(5);
		result.mapName = "Map\t" + number;
		result.game = random.nextInt(10) == 0 ? "" : Integer.toHexString(number * 7919);
		if (kind < 10) {
			result.source = LaunchRequest.SOURCE_CUSTOM;
			result.kind = GameResult.KIND_MELEE;
			opponents(result, random, "easy", "normal", "insane");
		}
		else if (kind < 13) {
			result.source = LaunchRequest.SOURCE_LAN;
			result.kind = GameResult.KIND_LAN;
			result.game = "";
			result.chosenRace = random.nextInt(3) == 0 ? 0 : result.race;
			opponents(result, random, "", "", "", "", "insane");
			if (random.nextInt(6) == 0) {
				result.observer = true;
				result.result = "quit";
			}
		}
		else if (kind < 15) {
			result.source = LaunchRequest.SOURCE_CUSTOM;
			result.kind = GameResult.KIND_CUSTOM;
			opponents(result, random, "normal");
		}
		else if (kind < 19) {
			final Object[] mission = MISSIONS[random.nextInt(MISSIONS.length)];
			final boolean reforged = random.nextInt(4) > 0;
			result.source = LaunchRequest.SOURCE_CAMPAIGN;
			result.kind = GameResult.KIND_CAMPAIGN;
			result.campaign = (Integer) mission[1];
			result.map = "Campaign\\" + (reforged ? "Reforged" : "Classic") + "\\ROC\\" + mission[0]
					+ (reforged ? ".w3x" : ".w3m");
			result.mapKey = (reforged ? "reforged:campaign/reforged/roc/" : "classic:campaign/classic/roc/")
					+ ((String) mission[0]).toLowerCase(java.util.Locale.ROOT);
			result.difficulty = DIFFICULTIES[random.nextInt(3)];
		}
		else {
			result.source = LaunchRequest.SOURCE_CAMPAIGN;
			result.kind = GameResult.KIND_CAMPAIGN;
			result.campaign = com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog.CUSTOM_CAMPAIGN;
			result.customCampaign = "/maps/Mine.w3n";
			result.map = "Map" + random.nextInt(5) + ".w3x";
			result.mapKey = "custom:Mine.w3n:" + result.map;
			result.difficulty = DIFFICULTIES[random.nextInt(3)];
		}
		return result;
	}

	private static void opponents(final GameResult result, final Random random, final String... kinds) {
		for (int i = 0; i <= random.nextInt(4); i++) {
			final String kind = kinds[random.nextInt(kinds.length)];
			result.opponents.add(new GameResult.Opponent(kind.isEmpty() ? "human" : "ai", kind, 1 + random.nextInt(4), i + 1));
		}
	}

	/** The time, the score and the doing of a game: some are very short, in some the player was away. */
	private static void played(final GameResult result, final Random random) {
		result.seconds = random.nextInt(8) == 0 ? random.nextInt(200) : 180 + random.nextInt(3600);
		result.actions = random.nextInt(10) == 0 ? 0 : random.nextInt(8) == 0 ? 1 + (result.seconds / 20)
				: 100 + random.nextInt(4000);
		result.score = new GameResult.Score();
		result.score.totalScore = 500 + random.nextInt(9000);
	}

	/** The same game gone on with from a save, whatever had become of it. */
	private static GameResult continued(final GameResult left, final Random random) {
		final GameResult result = GameResult.fromJson(left.toJson());
		result.result = RESULTS[random.nextInt(RESULTS.length)];
		played(result, random);
		result.saveLoaded = true;
		result.cheat |= random.nextInt(10) == 0;
		if (!LaunchRequest.SOURCE_CAMPAIGN.equals(result.source)) {
			result.source = LaunchRequest.SOURCE_LOAD;
			result.chosenRace = 3;
		}
		return result;
	}

	// ---- the count of its own ----

	private static final class Count {
		long xp;
		final Map<Played, Long> xpOf = new java.util.IdentityHashMap<>();
		double weighted;
		final double[] series = new double[5];
		final int[] lan = new int[3];
		/** Points, best result of each difficulty, wins of each, wins without a raise of each, first score. */
		final Map<String, double[]> mastery = new TreeMap<>();
		final TreeSet<String> cheatedAt = new TreeSet<>();
		final TreeMap<Integer, Long> achievements = new TreeMap<>();
		/** Games, wins and ties by filter and then by race. */
		final Map<String, int[]> games = new TreeMap<>();
		int wins;
		int losses;
		long seconds;
	}

	private static int filterOf(final Played game) {
		return game.campaign() ? ProfileLogic.CAMPAIGN : game.lan() ? ProfileLogic.LAN
				: game.customMap() ? ProfileLogic.CUSTOM : ProfileLogic.MELEE;
	}

	private static int rank(final Played game) {
		final boolean counts = !game.result.cheat || (game.campaign() && game.won());
		return ((counts ? 10 : 0) + (2 * Arrays.asList("quit", "defeat", "tie", "victory").indexOf(game.result.result)))
				+ (game.result.cheat ? 0 : 1);
	}

	private Count count(final List<Played> games) {
		final Count count = new Count();
		final Map<String, Played> standing = new HashMap<>();
		for (final Played game : games) {
			game.replaced = false;
			if (!game.result.game.isEmpty()) {
				final Played other = standing.get(game.result.game);
				if ((other == null) || (rank(game) > rank(other))) {
					standing.put(game.result.game, game);
					if (other != null) {
						other.replaced = true;
					}
				}
				else {
					game.replaced = true;
				}
			}
		}
		final List<Played> ordered = new ArrayList<>(games);
		ordered.sort((a, b) -> Long.compare(a.result.finished, b.result.finished));
		final Map<LocalDate, Integer> today = new HashMap<>();
		final Map<String, Integer> customWins = new HashMap<>();
		for (final Played game : ordered) {
			long xp = 0;
			if (!game.replaced) {
				xp = game.campaign() ? mission(game, count, customWins) : match(game, count, today);
				statistics(game, count);
				unlock(game.result.finished, count);
			}
			count.xp += xp;
			count.xpOf.put(game, xp);
		}
		return count;
	}

	private static int raceOf(final Played game) {
		return game.result.race;
	}

	private static void statistics(final Played game, final Count count) {
		if (game.result.observer || (game.result.cheat && !(game.campaign() && game.won()))) {
			return;
		}
		final boolean tie = "tie".equals(game.result.result);
		if (game.won()) {
			count.wins++;
		}
		else if (!tie) {
			count.losses++;
		}
		count.seconds += game.result.seconds;
		for (final int filter : new int[] { ProfileLogic.ALL, filterOf(game) }) {
			for (final String key : new String[] { "f" + filter, "f" + filter + "r" + raceOf(game) }) {
				final int[] sum = count.games.computeIfAbsent(key, none -> new int[3]);
				sum[0]++;
				sum[1] += game.won() ? 1 : 0;
				sum[2] += tie ? 1 : 0;
			}
		}
	}

	private static long match(final Played game, final Count count, final Map<LocalDate, Integer> today) {
		final GameResult result = game.result;
		if (result.cheat || result.observer) {
			return 0;
		}
		final int others = result.opponents.size();
		double strength = 0;
		double weight = 0;
		int people = 0;
		for (final GameResult.Opponent other : result.opponents) {
			final boolean human = "human".equals(other.controller);
			people += human ? 1 : 0;
			strength += human ? 1.25 : "easy".equals(other.difficulty) ? 0.5 : "insane".equals(other.difficulty) ? 1.5 : 1;
			weight += human || "insane".equals(other.difficulty) ? 1 : "easy".equals(other.difficulty) ? 0.25 : 0.5;
		}
		if (game.won()) {
			if (!game.customMap()) {
				count.weighted += weight / others;
				final int chosen = game.lan() || result.saveLoaded ? result.chosenRace : game.lobbyRace;
				count.series[chosen] += weight / others;
			}
			if (game.lan() && (people > 0)) {
				count.lan[0]++;
				count.lan[others == 1 ? 1 : 2]++;
			}
		}
		final double base = game.won() ? 100 : "tie".equals(result.result) ? 50 : "defeat".equals(result.result) ? 35 : 0;
		final boolean away = !result.saveLoaded && (result.actions > 0) && ((result.actions * 60.0) < (5.0 * result.seconds));
		if ((base == 0) || (result.seconds < 180) || away) {
			return 0;
		}
		final int before = today.merge(game.day, 1, Integer::sum) - 1;
		return Math.round(base * Math.max(0.25, Math.min(1.5, (result.seconds / 60.0) / 12.0))
				* ((strength / others) * Math.min(1.4, 1 + (0.1 * (others - 1)))) * (game.customMap() ? 0.75 : 1)
				* (before < 8 ? 1 : before < 16 ? 0.5 : 0.1));
	}

	private static long mission(final Played game, final Count count, final Map<String, Integer> customWins) {
		if (!game.won()) {
			return 0;
		}
		final int d = Arrays.asList(DIFFICULTIES).indexOf(game.result.difficulty);
		if (game.result.customCampaign != null) {
			return game.result.cheat || (customWins.merge(game.mission + d, 1, Integer::sum) > 3) ? 0
					: Math.round(60 * DIFFICULTY_FACTOR[d]);
		}
		final double[] state = count.mastery.computeIfAbsent(game.mission,
				none -> new double[] { 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, -1 });
		if (game.result.cheat) {
			count.cheatedAt.add(game.mission + " " + d);
			return 0;
		}
		final int score = game.result.score.totalScore;
		final double q = state[10] < 0 ? 1 : Math.min(1.5, score / state[10]);
		double gain;
		if (state[4 + d] == 0) {
			double highest = 0;
			for (int other = 0; other < 3; other++) {
				highest = state[4 + other] > 0 ? DIFFICULTY_FACTOR[other] : highest;
			}
			gain = (100 * DIFFICULTY_FACTOR[d] * q)
					+ ((highest > 0) && (DIFFICULTY_FACTOR[d] > highest) ? 50 * (DIFFICULTY_FACTOR[d] - highest) : 0);
			state[1 + d] = q;
		}
		else if ((q - state[1 + d]) >= Math.max(0.05, 0.05 * state[1 + d])) {
			gain = (150 * DIFFICULTY_FACTOR[d] * (q - state[1 + d])) + (20 * DIFFICULTY_FACTOR[d] * q);
			state[1 + d] = q;
			state[7 + d] = 0;
		}
		else {
			state[7 + d]++;
			gain = (20 * DIFFICULTY_FACTOR[d] * q) / Math.pow(2, state[7 + d]);
		}
		state[0] += gain * (game.result.saveLoaded ? 0.75 : 1);
		state[4 + d]++;
		state[10] = state[10] < 0 ? score : state[10];
		return state[4 + d] > 3 ? 0 : Math.round(60 * DIFFICULTY_FACTOR[d] * q);
	}

	/** The achievements the wins so far reach, at the time of this game. */
	private void unlock(final long time, final Count count) {
		for (final AchievementDefs.Def def : this.defs.all()) {
			boolean reached = false;
			switch (def.type) {
			case "melee":
				reached = (count.series[Arrays.asList("Random", "Human", "Orc", "Undead", "NightElf").indexOf(def.subtype)]
						+ 1e-9) >= def.requiredWins;
				break;
			case "igr":
				reached = count.lan[2] >= def.requiredWins;
				break;
			case "tournament":
				reached = count.lan[def.id <= 160 ? 1 : 0] >= def.requiredWins;
				break;
			case "chapter":
				reached = chapterWon(def, count, "reforged") || chapterWon(def, count, "classic");
				break;
			default:
				break;
			}
			if (reached) {
				count.achievements.putIfAbsent(def.id, time);
			}
		}
	}

	private static boolean chapterWon(final AchievementDefs.Def def, final Count count, final String edition) {
		int asked = 0;
		for (final Object[] mission : MISSIONS) {
			// The Orc campaign has two more missions, never played here.
			if (!mission[2].equals(def.subtype) || "Orc".equals(mission[2])) {
				continue;
			}
			asked++;
			final double[] state = count.mastery.get(edition + ":" + mission[2] + ":0" + mission[3]);
			if ((state == null) || ((def.difficulties.contains("hard") ? state[6] : state[4] + state[5] + state[6]) == 0)) {
				return false;
			}
		}
		// The Reforged prologue has a third mission, never played here.
		return (asked > 0) && !("Tutorial".equals(def.subtype) && "reforged".equals(edition));
	}

	// ---- the profile against the count ----

	private ProfileData data(final String name) {
		return ProfileData.load(this.device.profiles, name, this.campaigns, this.defs);
	}

	private void assertCounted(final String name, final List<Played> games) {
		final ProfileData data = data(name);
		final Count count = count(games);
		assertEquals(games.size(), data.games.size());
		for (int i = 0; i < games.size(); i++) {
			final GameResult result = games.get(i).result;
			final ProfileGame game = data.games.get(i);
			final String at = name + " " + i + " " + result.toJson();
			assertEquals(result.finished, game.time, at);
			assertEquals(result.result, game.result, at);
			assertEquals(result.mapName, game.mapName, at);
			assertEquals(games.get(i).replaced, game.continued, at);
			assertEquals(count.xpOf.get(games.get(i)).longValue(), game.xp, at);
		}
		assertEquals(count.xp, data.progress.xp);
		int level = 1;
		long left = count.xp;
		while ((level < 50) && (left >= (250 + (50 * level)))) {
			left -= 250 + (50 * level++);
		}
		assertEquals(level, data.progress.level.level);
		assertEquals(count.weighted, data.progress.weightedWinsTotal, 1e-6);
		assertEquals(count.weighted >= 1500 ? 5 : count.weighted >= 500 ? 4 : count.weighted >= 250 ? 3
				: count.weighted >= 25 ? 2 : 1, data.iconTier());
		assertArrayEquals(count.series, data.progress.seriesWins, 1e-6);
		assertEquals(count.mastery.keySet(), data.progress.missions.keySet());
		double points = 0;
		for (final Map.Entry<String, double[]> entry : count.mastery.entrySet()) {
			final CampaignMastery.Mission mission = data.progress.missions.get(entry.getKey());
			points += entry.getValue()[0];
			assertEquals(entry.getValue()[0], mission.points, 1e-6, entry.getKey());
			for (int d = 0; d < 3; d++) {
				assertEquals(entry.getValue()[1 + d], mission.best[d], 1e-9, entry.getKey());
				assertEquals((int) entry.getValue()[4 + d], mission.wins[d], entry.getKey());
				assertEquals(count.cheatedAt.contains(entry.getKey() + " " + d), mission.cheated[d] > 0, entry.getKey());
			}
		}
		// The campaigns' lists have 5 maps of the Tutorial, 8 of Human and 6 of Orc in both editions together.
		assertEquals(19, data.missionTotal);
		assertEquals(points / 1900, data.rating, 1e-9);
		final TreeSet<String> unlocked = new TreeSet<>();
		for (final Integer id : count.achievements.keySet()) {
			unlocked.add(String.valueOf(id));
		}
		assertEquals(unlocked, new TreeSet<>(data.progress.achievements.keySet()));
		assertEquals(count.wins, data.wins);
		assertEquals(count.losses, data.losses);
		assertEquals(count.seconds, data.seconds);
		for (int filter = ProfileLogic.ALL; filter <= ProfileLogic.CAMPAIGN; filter++) {
			assertArrayEquals(count.games.getOrDefault("f" + filter, new int[3]), data.counted(null, filter));
			for (int race = 0; race < 5; race++) {
				assertArrayEquals(count.games.getOrDefault("f" + filter + "r" + race, new int[3]), data.counted(race, filter));
			}
			long time = Long.MAX_VALUE;
			int listed = 0;
			for (final ProfileGame game : data.listed(filter)) {
				assertTrue(game.time <= time);
				time = game.time;
				listed++;
			}
			final int asked = filter;
			assertEquals(games.stream().filter(game -> (asked == ProfileLogic.ALL) || (filterOf(game) == asked)).count(), listed);
		}
	}

	private void assertAllCounted() {
		for (final Map.Entry<String, List<Played>> entry : this.played.entrySet()) {
			assertCounted(entry.getKey(), entry.getValue());
		}
	}

	@Test
	void aYearOfGamesIsCountedRightAndStaysSoWhateverIsDoneWithTheProfiles() throws IOException {
		playTheYear();
		for (final List<Played> games : this.played.values()) {
			assertTrue(games.size() > 500, "games of each: " + games.size());
		}
		assertAllCounted();
		for (final String name : NAMES) {
			// Worked out game by game or all at once it is the same.
			assertTrue(new File(this.device.profiles.folder(name), ProfileProgress.FILE).delete());
			new File(this.device.profiles.folder(name), ProfileProgress.FILE + com.etheller.warsmash.util.KeptFile.COPY).delete();
		}
		assertAllCounted();
		for (final Map.Entry<String, List<Played>> entry : this.played.entrySet()) {
			for (final Map.Entry<Integer, Long> reached : count(entry.getValue()).achievements.entrySet()) {
				assertEquals(reached.getValue().longValue(), data(entry.getKey()).progress.unlockTime(reached.getKey()),
						entry.getKey() + " " + reached.getKey());
			}
		}

		TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"));
		this.device.start();
		assertAllCounted();

		assertTrue(this.device.profiles.rename("Anna", "Anna B"));
		this.played.put("Anna B", this.played.remove("Anna"));
		assertAllCounted();
		this.device.start();
		assertAllCounted();

		final ByteArrayOutputStream kept = new ByteArrayOutputStream();
		this.device.backup().write(kept);
		final Device first = this.device;

		this.device.profiles.delete("Bernd");
		final List<Played> gone = this.played.remove("Bernd");
		assertAllCounted();
		this.device.profiles.create("Bernd", 1, false);
		assertCounted("Bernd", Collections.emptyList());

		this.device = new Device(new File(this.temp, "other"));
		this.device.backup().restore(() -> new ByteArrayInputStream(kept.toByteArray()));
		this.device.start();
		this.played.put("Bernd", gone);
		assertAllCounted();

		// The folder alone, copied to a device that knows none of the profiles.
		this.device = new Device(new File(this.temp, "third"));
		this.played.remove("Bernd");
		assertTrue(ProfileStorage.copyTree(new File(first.root, "Save"), new File(this.device.root, "Save"),
				new File(this.temp, "conflicts")).failed.isEmpty());
		assertAllCounted();
	}

	/** The log as a launcher wrote it that knew only the first columns, every so many lines of it damaged. */
	private static String older(final List<String> rows, final int columns, final int every) {
		final StringBuilder text = new StringBuilder("#v" + Math.min(4, columns / 7) + "\n#columns\t"
				+ String.join("\t", Arrays.copyOf(MatchLog.COLUMNS, columns)) + "\n");
		for (int i = 0; i < rows.size(); i++) {
			final String row = String.join("\t", Arrays.copyOf(rows.get(i).split("\t", -1), columns));
			if ((i % every) != (every - 1)) {
				text.append(row).append('\n');
				continue;
			}
			switch ((i / every) % 4) {
			case 0:
				text.append(row, 0, row.length() / 2);
				break;
			case 1:
				text.append(row.replaceFirst("\t", "\u0000"));
				break;
			case 2:
				text.append('x').append(row);
				break;
			default:
				text.append("\uFFFD\uFFFD");
				break;
			}
			text.append('\n');
		}
		return text.toString();
	}

	@Test
	void aLogOfEveryOlderVersionIsReadWholeAndADamagedLineCostsThatGameOnly() throws IOException {
		playTheYear();
		final File written = new File(this.device.profiles.folder("Anna"), MatchLog.FILE);
		final List<String> rows = new ArrayList<>();
		for (final String line : new String(Files.readAllBytes(written.toPath()), StandardCharsets.UTF_8).split("\n")) {
			if (!line.startsWith("#")) {
				rows.add(line);
			}
		}
		final List<MatchLog.Match> games = this.device.profiles.matches("Anna");
		assertEquals(rows.size(), games.size());
		assertTrue(games.size() > 500);
		for (final int columns : new int[] { 15, 19, 21, 22, 27, 29, 30, 31 }) {
			for (final int every : new int[] { 20, Integer.MAX_VALUE }) {
				final String name = "Old" + columns + "x" + every;
				final File folder = new File(this.temp, name);
				assertTrue(folder.mkdirs());
				Files.write(new File(folder, MatchLog.FILE).toPath(),
						older(rows, columns, every).getBytes(StandardCharsets.UTF_8));
				final List<MatchLog.Match> whole = new ArrayList<>();
				for (int i = 0; i < games.size(); i++) {
					if ((i % every) != (every - 1)) {
						whole.add(games.get(i));
					}
				}
				final MatchLog log = new MatchLog(folder);
				assertSame(whole, log.read(), columns, name);
				// The next game writes the log in the columns of this version, with every game still in it.
				final MatchLog.Match next = new MatchLog.Match();
				next.time = 1_900_000_000_000L;
				next.result = "victory";
				assertTrue(log.append(next));
				whole.add(next);
				assertSame(whole, new MatchLog(folder).read(), columns, name);
			}
		}
	}

	private static void assertSame(final List<MatchLog.Match> expected, final List<MatchLog.Match> read, final int columns,
			final String at) {
		assertEquals(expected.size(), read.size(), at);
		for (int i = 0; i < read.size(); i++) {
			assertArrayEquals(Arrays.copyOf(MatchLog.format(expected.get(i)).split("\t", -1), columns),
					Arrays.copyOf(MatchLog.format(read.get(i)).split("\t", -1), columns), at + " " + i);
		}
	}
}
