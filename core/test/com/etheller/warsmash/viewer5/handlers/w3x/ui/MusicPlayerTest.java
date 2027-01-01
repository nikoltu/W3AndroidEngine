package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.audio.Music;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.CSoundMixer;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.SessionResources;
import com.etheller.warsmash.viewer5.gl.AudioExtension;
import com.etheller.warsmash.viewer5.gl.Extensions;
import com.etheller.warsmash.viewer5.gl.LateMusic;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedInterfaceState;

/** What the music natives of a map leave playing, with tracks that note what is done to them. */
class MusicPlayerTest {
	private static final class Track {
		private String path;
		private boolean playing;
		private float position;
		private float volume;
		private boolean opening;
		private Runnable ended;
	}

	private final List<Track> tracks = new ArrayList<>();
	private final MusicPlayer player = newPlayer();
	private AudioExtension audioBefore;

	private MusicPlayer newPlayer() {
		return new MusicPlayerLibGDX((DataSource) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { DataSource.class },
				(proxy, method, arguments) -> method.getName().equals("has") ? (Object) true : null),
				new DataTable(null));
	}

	@BeforeEach
	void connect() {
		// Another test may have applied the options of a player.
		CSoundMixer.setOptionScales(1, 1, 1, 1, 1);
		this.audioBefore = Extensions.audio;
		Extensions.audio = (AudioExtension) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { AudioExtension.class }, (proxy, method, arguments) -> music(((FileHandle) arguments[0]).path()));
	}

	@AfterEach
	void disconnect() {
		Extensions.audio = this.audioBefore;
	}

	private Music music(final String path) {
		final Track track = new Track();
		track.path = path;
		this.tracks.add(track);
		return (Music) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { LateMusic.class },
				(proxy, method, arguments) -> {
					switch (method.getName()) {
					case "isOpening":
						return track.opening;
					case "play":
						track.playing = true;
						return null;
					case "stop":
						track.position = 0;
						track.playing = false;
						return null;
					case "pause":
					case "dispose":
						track.playing = false;
						return null;
					case "setPosition":
						track.position = (Float) arguments[0];
						return null;
					case "setVolume":
						track.volume = (Float) arguments[0];
						return null;
					case "getPosition":
						return track.position;
					case "isPlaying":
						return track.playing;
					case "setOnCompletionListener":
						track.ended = () -> ((Music.OnCompletionListener) arguments[0]).onCompletion((Music) proxy);
						return null;
					case "equals":
						return proxy == arguments[0];
					default:
						throw new UnsupportedOperationException(method.getName());
					}
				});
	}

	private Track last() {
		return this.tracks.get(this.tracks.size() - 1);
	}

	@Test
	void aTrackThatIsOverIsNotKeptForTheRestOfTheGame() {
		final SessionResources.Scope game = SessionResources.begin();
		try {
			for (int i = 0; i < 40; i++) {
				this.player.playMusicEx("track" + i + ".mp3", false, 0, 0, -1);
				this.player.update();
			}
			assertEquals(40, this.tracks.size());
			assertEquals(1, ((List<?>) TestObjects.get(game, "resources")).size());
			assertTrue(last().playing);
		}
		finally {
			game.dispose();
		}
		assertFalse(last().playing);
	}

	@Test
	void resumedMusicGoesOnWhereItWasStopped() {
		this.player.playMusicEx("a.mp3;b.mp3", false, 0, 30000, -1);
		this.player.update();
		this.player.stopMusic();
		this.player.update();
		assertFalse(last().playing);
		this.player.resumeMusic();
		this.player.update();
		assertEquals(1, this.tracks.size());
		assertTrue(last().playing);
		assertEquals(30, last().position);
	}

	@Test
	void theNextTrackStartsAsSoonAsOneIsOver() {
		this.player.playMusicEx("a.mp3;b.mp3", false, 0, 0, -1);
		this.player.update();
		TestObjects.set(this.player, "nextStartNanos", System.nanoTime());
		final Track first = last();
		first.playing = false;
		this.player.update();
		assertEquals(1, this.tracks.size(), "a playing track is not asked every frame");
		first.ended.run();
		this.player.update();
		assertTrue(last().path.endsWith("b.mp3"), last().path);
		assertTrue(last().playing);
		// a late word of the track before changes nothing
		first.ended.run();
		this.player.update();
		assertEquals(2, this.tracks.size());
	}

	@Test
	void volumeStaysInItsRange() {
		this.player.setVolume(1000);
		this.player.playMusicEx("a.mp3", false, 0, 0, -1);
		assertEquals(1, last().volume);
		this.player.setVolume(-5);
		assertEquals(0, last().volume);
	}

	@Test
	void musicStartedWhileHeldWaitsForTheFocus() {
		this.player.playMusicEx("a.mp3", false, 0, 0, -1);
		this.player.setPausedByFocus(true);
		assertFalse(last().playing);
		this.player.playMusicEx("b.mp3", false, 0, 7000, -1);
		assertFalse(last().playing);
		this.player.setPausedByFocus(false);
		assertTrue(last().playing);
		assertEquals(7, last().position);
		assertEquals(2, this.tracks.size());
	}

	@Test
	void musicStoppedWhileHeldStaysStopped() {
		this.player.playMusicEx("a.mp3", false, 0, 0, -1);
		this.player.setPausedByFocus(true);
		this.player.stopMusic();
		this.player.setPausedByFocus(false);
		this.player.update();
		assertFalse(last().playing);
		this.player.setPausedByFocus(true);
		this.player.resumeMusic();
		assertFalse(last().playing);
		this.player.setPausedByFocus(false);
		assertTrue(last().playing);
	}

	private MusicPlayer loaded() {
		final MusicPlayer loaded = newPlayer();
		loaded.setDefaultMusic("map.mp3", false, 0);
		loaded.goOnFrom(this.player.getPlace());
		return loaded;
	}

	@Test
	void aLoadedGameGoesOnInTheSameTrack() {
		this.player.playMusicEx("a.mp3;b.mp3;c.mp3", false, 1, 0, -1);
		last().position = 71.5f;
		final MusicPlayer loaded = loaded();
		assertEquals(2, this.tracks.size());
		assertTrue(last().path.endsWith("b.mp3"), last().path);
		assertTrue(last().playing);
		assertEquals(71.5f, last().position);
		assertEquals(1, loaded.getPlace().index);
		assertFalse(loaded.getPlace().random);
	}

	@Test
	void aTrackStoppedByTheScriptIsResumedInALoadedGameWhereItWas() {
		this.player.playMusicEx("a.mp3;b.mp3", true, 0, 0, -1);
		final String path = last().path;
		last().position = 12;
		this.player.stopMusic();
		final MusicPlayer loaded = loaded();
		assertFalse(last().playing);
		loaded.update();
		assertFalse(last().playing);
		loaded.resumeMusic();
		assertTrue(last().playing);
		assertEquals(path, last().path);
		assertEquals(12, last().position);
		assertTrue(loaded.getPlace().random);
	}

	@Test
	void musicTheGameDoesNotRememberIsNotGoneOnWith() {
		assertNull(this.player.getPlace());
		this.player.playMusicOnce("a.mp3");
		assertNull(this.player.getPlace());
	}

	@Test
	void thematicMusicPlaysOnceAndTheMusicGoesOn() {
		this.player.playMusicEx("a.mp3", false, 0, 0, -1);
		last().position = 40;
		this.player.playThematicMusic("shout.mp3", 0);
		this.player.playThematicMusic("boss.mp3", 0);
		assertEquals(0, this.player.getPlace().index);
		this.player.update();
		assertTrue(last().path.endsWith("boss.mp3"), last().path);
		last().playing = false;
		// past the half second a playing track goes unasked
		TestObjects.set(this.player, "nextPlayingCheckNanos", System.nanoTime());
		this.player.update();
		assertTrue(last().path.endsWith("a.mp3"), last().path);
		assertTrue(last().playing);
		assertEquals(40, last().position);
		assertEquals(4, this.tracks.size());
	}

	@Test
	void theMusicGoesOnWhenTheDataLackTheThematicTrack() {
		final MusicPlayer player = new MusicPlayerLibGDX((DataSource) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { DataSource.class }, (proxy, method, arguments) -> method.getName().equals("has")
						? (Object) !((String) arguments[0]).contains("lacking") : null),
				new DataTable(null));
		player.playMusicEx("a.mp3", false, 0, 0, -1);
		last().position = 40;
		player.playThematicMusic("lacking.mp3", 0);
		player.update();
		assertTrue(last().path.endsWith("a.mp3"), last().path);
		assertTrue(last().playing);
		assertEquals(40, last().position);
	}

	/** A frame past the waits between two looks at a track and between two starts. */
	private void updateLater() {
		TestObjects.set(this.player, "nextPlayingCheckNanos", System.nanoTime());
		TestObjects.set(this.player, "nextStartNanos", System.nanoTime());
		this.player.update();
	}

	@Test
	void aListOfFilesThatCannotBeOpenedGoesQuiet() {
		this.player.playMusicEx("a.mp3;b.mp3", false, 0, 0, -1);
		for (int i = 0; i < 20; i++) {
			// asked while its file is being opened, then found not to be readable
			last().opening = true;
			updateLater();
			last().opening = false;
			last().playing = false;
			updateLater();
		}
		assertEquals(2, this.tracks.size());
	}

	@Test
	void anIndexOutsideTheListIsItsNearestTrack() {
		this.player.playMusicEx("a.mp3;b.mp3", false, -1, 0, -1);
		assertTrue(last().path.endsWith("a.mp3"), last().path);
		this.player.playMusicEx("a.mp3;b.mp3", false, 7, 0, -1);
		assertTrue(last().path.endsWith("b.mp3"), last().path);
	}

	@Test
	void aThematicTrackThatCannotBeOpenedGivesTheMusicBack() {
		this.player.playMusicEx("a.mp3", false, 0, 0, -1);
		last().position = 40;
		this.player.playThematicMusic("broken.mp3", 0);
		for (int i = 0; (i < 10) && last().path.endsWith("broken.mp3"); i++) {
			final Track broken = last();
			broken.opening = true;
			updateLater();
			broken.opening = false;
			broken.playing = false;
			updateLater();
		}
		assertTrue(last().path.endsWith("a.mp3"), last().path);
		assertTrue(last().playing);
		assertEquals(40, last().position);
	}

	@Test
	void endedThematicMusicGivesTheMusicBackAndNothingElseIsEnded() {
		this.player.playMusicEx("a.mp3", false, 0, 0, -1);
		this.player.endThematicMusic();
		assertEquals(1, this.tracks.size());
		this.player.playThematicMusic("boss.mp3", 0);
		this.player.endThematicMusic();
		assertTrue(last().path.endsWith("a.mp3"), last().path);
		assertTrue(last().playing);
		this.player.setDefaultMusic("map.mp3", false, 0);
		final MusicPlayer quiet = newPlayer();
		quiet.setDefaultMusic("map.mp3", false, 0);
		quiet.playThematicMusic("boss.mp3", 0);
		quiet.endThematicMusic();
		assertTrue(last().path.endsWith("map.mp3"), last().path);
	}

	@Test
	void theMusicAndTheThematicMusicAreMovedEachByItsOwnCall() {
		final MeleeUI ui = ui(this.player);
		this.player.playMusicEx("a.mp3", false, 0, 0, -1);
		ui.setThematicMusicPlayPosition(9000);
		assertEquals(0, last().position);
		ui.setMusicPlayPosition(20000);
		assertEquals(20, last().position);
		this.player.playThematicMusic("boss.mp3", 0);
		ui.setMusicPlayPosition(50000);
		assertEquals(0, last().position);
		ui.setThematicMusicPlayPosition(9000);
		assertEquals(9, last().position);
		this.player.endThematicMusic();
		assertTrue(last().path.endsWith("a.mp3"), last().path);
		assertEquals(50, last().position);
	}

	/** The music is as loud as it is this long after its start. */
	private float volumeAfter(final long millis) {
		TestObjects.set(this.player, "fadeInStartNanos", System.nanoTime() - (millis * 1_000_000L));
		this.player.update();
		return last().volume;
	}

	@Test
	void musicFadesInForAsLongAsTheScriptSays() {
		this.player.playMusicEx("a.mp3", false, 0, 0, 10000);
		assertEquals(0, last().volume, 0.01f);
		assertEquals(0.25f, volumeAfter(2500), 0.01f);
		this.player.setVolume(0);
		assertEquals(0, volumeAfter(5000));
		this.player.setVolume(127);
		assertEquals(0.5f, last().volume, 0.01f);
		assertEquals(1, volumeAfter(10000));
		// the same track again, whole or faded
		this.player.playMusicEx("a.mp3", false, 0, 0, 10000);
		assertEquals(0, last().volume, 0.01f);
		for (final int none : new int[] { 0, -1 }) {
			this.player.playMusicEx("a.mp3", false, 0, 0, none);
			assertEquals(1, last().volume);
		}
		assertEquals(1, this.tracks.size());
	}

	@Test
	void thematicMusicAndTheMusicAfterItAreHeardWhole() {
		this.player.playMusicEx("a.mp3", false, 0, 0, 10000);
		this.player.playThematicMusic("boss.mp3", 0);
		assertEquals(1, last().volume);
		this.player.endThematicMusic();
		assertEquals(1, last().volume);
	}

	/** A closed game's music is quiet however often its screen is still drawn. */
	@Test
	void stoppedMusicStartsNoOther() {
		this.player.setDefaultMusic("map.mp3", false, 0);
		this.player.playMusicEx("a.mp3;b.mp3", false, 0, 0, -1);
		this.player.stopMusic();
		for (int frame = 0; frame < 3; frame++) {
			this.player.update();
		}
		assertEquals(1, this.tracks.size());
		assertFalse(last().playing);
	}

	private MeleeUI ui(final MusicPlayer musicPlayer) {
		final MeleeUI ui = MadeInterface.ui();
		TestObjects.set(ui, "musicPlayer", musicPlayer);
		TestObjects.set(ui, "musicVolume", 127);
		return ui;
	}

	/** The game saved after the script's music calls and loaded into a new interface. */
	private MeleeUI loadedAfter(final Consumer<MeleeUI> calls) {
		final MeleeUI saved = ui(this.player);
		calls.accept(saved);
		final SavedInterfaceState state = new SavedInterfaceState();
		saved.captureMusic(state);
		this.tracks.clear();
		final MusicPlayer loadedPlayer = newPlayer();
		final MeleeUI loaded = ui(loadedPlayer);
		loaded.restoreMusic(state);
		loadedPlayer.update();
		return loaded;
	}

	@Test
	void aLoadedGameKeepsTheVolumeOfTheMusic() {
		loadedAfter(ui -> {
			ui.playMusic("a.mp3", false, 0);
			ui.setMusicVolume(0);
		});
		assertTrue(last().playing);
		assertEquals(0, last().volume);
	}

	@Test
	void theThematicMusicHasALoudnessOfItsOwn() {
		final MeleeUI loaded = loadedAfter(ui -> {
			ui.playMusic("a.mp3", false, 0);
			ui.setMusicVolume(0);
			ui.playThematicMusic("boss.mp3", 0);
			assertEquals(0, last().volume, "as loud as the other music until it is set");
			ui.setThematicMusicVolume(127);
			assertEquals(1, last().volume);
			ui.endThematicMusic();
			assertEquals(0, last().volume);
		});
		assertEquals(0, last().volume);
		loaded.playThematicMusic("boss.mp3", 0);
		assertEquals(1, last().volume);
		loaded.setThematicMusicVolume(-5);
		assertEquals(0, last().volume);
		loaded.setMusicVolume(127);
		assertEquals(0, last().volume);
	}

	@Test
	void musicStoppedBeforeTheSaveIsStillAfterItAndResumes() {
		final MeleeUI loaded = loadedAfter(ui -> {
			ui.setMapMusic("map.mp3", false, 0);
			ui.playMusic("a.mp3", false, 0);
			ui.stopMusic(false);
		});
		assertFalse(last().playing);
		loaded.resumeMusic();
		assertTrue(last().playing);
	}

	@Test
	void stoppedMapMusicIsStillAfterTheSaveToo() {
		final MeleeUI loaded = loadedAfter(ui -> {
			ui.setMapMusic("map.mp3", false, 0);
			ui.playMapMusic();
			ui.stopMusic(false);
		});
		assertFalse(last().playing);
		loaded.resumeMusic();
		assertTrue(last().playing);
	}

	@Test
	void resumedMusicPlaysOnAfterTheSave() {
		loadedAfter(ui -> {
			ui.setMapMusic("map.mp3", false, 0);
			ui.playMusic("a.mp3", false, 0);
			ui.stopMusic(false);
			ui.resumeMusic();
		});
		assertTrue(last().playing);
		assertTrue(last().path.endsWith("\\a.mp3"), last().path);
	}

	/** A script's stop before the first track is no stop: the map music starts all the same, loaded or not. */
	@Test
	void aStopBeforeAnyMusicSilencesNoLoadedGame() {
		loadedAfter(ui -> {
			ui.setMapMusic("map.mp3", false, 0);
			ui.stopMusic(false);
		});
		assertTrue(last().playing);
	}

	@Test
	void theMapMusicEndsAListForTheSaveAsWell() {
		loadedAfter(ui -> {
			ui.setMapMusic("map.mp3", false, 0);
			ui.playMusic("a.mp3", false, 0);
			ui.playMapMusic();
		});
		assertTrue(last().path.endsWith("\\map.mp3"), last().path);
	}
}
