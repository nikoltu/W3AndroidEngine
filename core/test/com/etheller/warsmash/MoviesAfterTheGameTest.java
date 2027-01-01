package com.etheller.warsmash;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.movie.Movie;
import com.etheller.warsmash.movie.Movies;
import com.etheller.warsmash.util.SessionResources;
import com.etheller.warsmash.viewer5.gl.AudioExtension;
import com.etheller.warsmash.viewer5.gl.Extensions;
import com.etheller.warsmash.viewer5.handlers.w3x.SharedSounds;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashBaseUI;

/** A mission whose script asked for a movie ends: the movie comes in place of the game, which is left after it. */
class MoviesAfterTheGameTest {
	private final List<String> told = new ArrayList<>();
	private final List<Consumer<Sound>> reading = new ArrayList<>();
	private final List<Runnable> posted = new ArrayList<>();
	private AudioExtension audio;
	private Application app;
	private SessionResources.Scope game;
	private Runnable movieOver;
	private final Movies.Player player = (movies, done) -> {
		this.told.add("movie");
		this.movieOver = done;
	};

	@BeforeEach
	void open() {
		this.audio = Extensions.audio;
		this.app = Gdx.app;
		this.game = SessionResources.begin();
		Extensions.audio = stub(AudioExtension.class, arguments -> {
			if ("newSound".equals(arguments[0])) {
				return sound(((FileHandle) arguments[1]).name());
			}
			if ("newSoundLater".equals(arguments[0])) {
				this.reading.add(consumer(arguments[2]));
				return true;
			}
			return null;
		});
		Gdx.app = stub(Application.class, arguments -> {
			if ("postRunnable".equals(arguments[0])) {
				this.posted.add((Runnable) arguments[1]);
			}
			return null;
		});
		Movies.setPlayer(this.player);
	}

	@AfterEach
	void close() {
		Movies.removePlayer(this.player);
		this.game.dispose();
		Extensions.audio = this.audio;
		Gdx.app = this.app;
	}

	@SuppressWarnings("unchecked")
	private static Consumer<Sound> consumer(final Object argument) {
		return (Consumer<Sound>) argument;
	}

	private interface Answer {
		/** @param call the name of the method and its arguments */
		Object to(Object[] call);
	}

	private static <T> T stub(final Class<T> type, final Answer answer) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
				(proxy, method, arguments) -> {
					if (method.getName().equals("equals")) {
						return proxy == arguments[0];
					}
					final int count = arguments == null ? 0 : arguments.length;
					final Object[] call = new Object[count + 1];
					call[0] = method.getName();
					if (count > 0) {
						System.arraycopy(arguments, 0, call, 1, count);
					}
					final Object result = answer.to(call);
					final Class<?> wanted = method.getReturnType();
					return result != null ? result : wanted == long.class ? (Object) 0L
							: wanted == int.class ? (Object) 0 : wanted == boolean.class ? (Object) false
									: wanted == float.class ? (Object) 0f : null;
				}));
	}

	private Sound sound(final String name) {
		return stub(Sound.class, call -> {
			this.told.add(name + " " + call[0]);
			return null;
		});
	}

	@Test
	void nothingOfTheGameIsHeardUnderTheMovie() {
		SharedSounds.file(new FileHandle("line.wav")).hold(new FileHandle("line.wav"));
		final SharedSounds.File late = SharedSounds.file(new FileHandle("late.wav"));
		final boolean[] begun = new boolean[1];
		late.makeLater(new FileHandle("late.wav"), () -> begun[0] = late.isMade());

		WarsmashGdxMapScreen.playMoviesAfterGame(stub(WarsmashBaseUI.class, call -> {
			this.told.add((String) call[0]);
			return null;
		}), List.of(new Movie("end", new File("end.avi"), null, null)), () -> this.told.add("left"));
		assertEquals(List.of("gameClosed", "line.wav stop", "movie"), this.told);

		// its file is there only now
		this.reading.get(0).accept(sound("late.wav"));
		assertEquals("late.wav dispose", this.told.get(3));
		assertTrue(!begun[0]);

		this.movieOver.run();
		assertEquals(4, this.told.size(), "the game is left in a frame of its own");
		this.posted.forEach(Runnable::run);
		assertEquals("left", this.told.get(4));
		this.game.dispose();
		assertEquals("line.wav dispose", this.told.get(5));
		assertEquals(6, this.told.size());
	}
}
