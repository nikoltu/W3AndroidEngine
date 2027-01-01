package com.etheller.warsmash.movie;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.etheller.warsmash.parsers.fdf.BoxFont;

/** The letters of a movie's captions are drawn before the first caption, and not by the thread that shows the movie. */
class MovieCaptionFontTest extends MovieStage {
	private static final int SIZE = 20;

	private File font(final String name, final char... letters) throws IOException {
		final int[][] metrics = new int[letters.length][];
		Arrays.fill(metrics, new int[] { 80, 300, 460 });
		final Path file = this.folder.resolve(name);
		Files.write(file, new BoxFont(letters, metrics).bytes());
		return file.toFile();
	}

	private File captions(final String text) throws IOException {
		final Path file = this.folder.resolve("movie.srt");
		Files.write(file, ("1\n00:00:00,100 --> 00:00:09,000\n" + text + "\n").getBytes(StandardCharsets.UTF_8));
		return file.toFile();
	}

	@Test
	void theLettersNeedNoGraphicsContext() throws IOException {
		final List<File> fonts = Arrays.asList(font("latin.ttf", ' ', 'a'), font("both.ttf", ' ', 'a', '\u4e00'));
		final CaptionFont letters = CaptionFont.of(fonts, MovieCaptions.read(captions("a \u4e00")), SIZE);
		assertEquals(0, this.glCalls.get());

		final BitmapFont font = letters.toBitmapFont();
		assertNotNull(font.getData().getGlyph('\u4e00'));
		assertTrue(font.getData().getGlyph('a').width > 0);
		assertEquals(1, font.getRegions().size);
		font.dispose();
	}

	@Test
	void theFontIsChosenAsTheMovieStartsAndOnAnotherThread() throws Exception {
		final File font = font("latin.ttf", ' ', 'a');
		final CompletableFuture<Thread> chooser = new CompletableFuture<>();
		final GdxMoviePlayer player = new GdxMoviePlayer(new MovieDecoders() {
			@Override
			public VideoDecoder openVideo(final String codec, final int width, final int height) {
				return new VideoDecoder() {
					@Override
					public void send(final ByteBuffer data, final long frame) {
					}

					@Override
					public int receive(final MoviePicture into) {
						return NOT_YET;
					}

					@Override
					public void close() {
					}
				};
			}

			@Override
			public SoundDecoder openSound(final File file) {
				return null;
			}
		});
		player.play(Collections.singletonList(new Movie("movie", movie(), null, captions("aa"), () -> {
			chooser.complete(Thread.currentThread());
			return Collections.singletonList(font);
		})), () -> {
		});
		try {
			player.render();
			// no picture was decoded, so no caption has been asked for yet
			assertNotSame(Thread.currentThread(), chooser.get(10, TimeUnit.SECONDS));
		}
		finally {
			player.dispose();
		}
	}
}
