package com.etheller.warsmash.android;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.media.AudioAttributes;
import android.media.MediaCodec;
import android.media.MediaCodecList;
import android.media.MediaFormat;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.etheller.warsmash.launcher.LauncherKeys;
import com.etheller.warsmash.launcher.LauncherText;
import com.etheller.warsmash.movie.AviReader;
import com.etheller.warsmash.movie.CaptionFonts;
import com.etheller.warsmash.movie.Movie;
import com.etheller.warsmash.movie.MovieCaptions;
import com.etheller.warsmash.util.TemporaryCopy;

/**
 * Plays the game's movies full screen, one after another: the picture (VP9, or the MPEG-4 of the old games) read out of
 * its AVI file into the device's decoder, the sound beside it, and the captions under the picture. A tap or Back skips
 * the movie playing; leaving the screen stops it, and coming back goes on from where it stopped. A call, another app's
 * sound or headphones pulled out hold it with its picture, and a tap then goes on.
 */
public final class MovieActivity extends Activity implements SurfaceHolder.Callback {
	private static final String TAG = "Warsmash";
	private static final String EXTRA_VIDEOS = "videos";
	private static final String EXTRA_AUDIOS = "audios";
	private static final String EXTRA_CAPTIONS = "captions";
	private static final String EXTRA_INTROS = "intros";
	private static final String STATE_NEXT = "next";
	private static final String STATE_MOVIE = "movie";
	private static final String STATE_MICROS = "micros";
	private static final String VP9 = MediaFormat.MIMETYPE_VIDEO_VP9;
	private static final String MPEG4 = MediaFormat.MIMETYPE_VIDEO_MPEG4;
	private static final int MAX_FRAME_BYTES = 2 << 20;
	/** How long the old video may give no picture before it counts as one the device cannot play. */
	private static final long NO_PICTURE_MILLIS = 5000;
	private static final long CAPTION_MILLIS = 100;
	/** A picture this far behind the sound is caught up with by passing frames over, looked for this often. */
	private static final long BEHIND_MICROS = 500_000;
	private static final long LOOK_AGAIN_MICROS = 1_000_000;

	/** Whether the device has a decoder for the old games' movies, at their size. */
	static boolean decodesOldVideo() {
		return new MediaCodecList(MediaCodecList.REGULAR_CODECS)
				.findDecoderForFormat(MediaFormat.createVideoFormat(MPEG4, 800, 368)) != null;
	}

	static Intent intent(final Context context, final List<Movie> movies) {
		final ArrayList<String> videos = new ArrayList<>();
		final ArrayList<String> audios = new ArrayList<>();
		final ArrayList<String> captions = new ArrayList<>();
		for (final Movie movie : movies) {
			videos.add(movie.getVideo().getAbsolutePath());
			audios.add(movie.getAudio() == null ? "" : movie.getAudio().getAbsolutePath());
			captions.add(movie.getCaptions() == null ? "" : movie.getCaptions().getAbsolutePath());
		}
		final Intent intent = new Intent(context, MovieActivity.class);
		intent.putStringArrayListExtra(EXTRA_VIDEOS, videos);
		intent.putStringArrayListExtra(EXTRA_AUDIOS, audios);
		intent.putStringArrayListExtra(EXTRA_CAPTIONS, captions);
		return intent;
	}

	/** The films the launcher opens with: any key skips one, and one that does not play is only told in the log. */
	static Intent intros(final Context context, final List<Movie> movies) {
		return intent(context, movies).putExtra(EXTRA_INTROS, true);
	}

	private List<String> videos;
	private List<String> audios;
	private List<String> captionFiles;
	private SurfaceView picture;
	private TextView captionView;
	private Surface surface;
	private int next;
	private Playback playing;
	private GameAudioFocus audioFocus;
	/** Held where it is for a call, another app or the headphones. */
	private boolean held;
	/** Where the movie stopped when the screen was left, to go on from there; -1 when none did. */
	private int resumeMovie = -1;
	private long resumeMicros;
	private float volume;
	private boolean subtitles;
	private boolean done;
	/** The message on the screen that a movie could not be played; the next one waits for it. */
	private AlertDialog notice;
	private int movieWidth;
	private int movieHeight;

	@Override
	protected void onCreate(final Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		BackCallbacks.register(this, this::skip);
		getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
		this.audioFocus = new GameAudioFocus(this, this::hold);
		this.videos = list(EXTRA_VIDEOS);
		this.audios = list(EXTRA_AUDIOS);
		this.captionFiles = list(EXTRA_CAPTIONS);
		if (savedInstanceState != null) {
			// the system ended the app while it was away: the movies seen are not shown again
			this.next = savedInstanceState.getInt(STATE_NEXT);
			this.resumeMovie = savedInstanceState.getInt(STATE_MOVIE, -1);
			this.resumeMicros = savedInstanceState.getLong(STATE_MICROS);
		}
		final EngineSettings settings = new EngineSettings(this);
		this.volume = settings.flag("sound", true)
				? Math.max(0, Math.min(100, settings.number("soundVolume", 100))) / 100f
				: 0;
		this.subtitles = settings.flag("subtitles", true);
		final FrameLayout root = new FrameLayout(this);
		root.setBackgroundColor(Color.BLACK);
		this.picture = new SurfaceView(this);
		this.picture.getHolder().addCallback(this);
		root.addView(this.picture, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));
		this.captionView = new TextView(this);
		this.captionView.setTextColor(Color.WHITE);
		this.captionView.setGravity(Gravity.CENTER_HORIZONTAL);
		this.captionView.setShadowLayer(6, 0, 2, Color.BLACK);
		final FrameLayout.LayoutParams captionLayout = new FrameLayout.LayoutParams(
				ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
				Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
		root.addView(this.captionView, captionLayout);
		placeCaptions(getResources().getDisplayMetrics().heightPixels);
		root.setOnClickListener(v -> {
			if (!goOn()) {
				skip();
			}
		});
		root.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
			if (((right - left) != (oldRight - oldLeft)) || ((bottom - top) != (oldBottom - oldTop))) {
				// The window was folded, split or resized; its parts cannot be placed anew while it is laid out.
				view.post(() -> {
					placeCaptions(view.getHeight());
					fit(this.movieWidth, this.movieHeight);
				});
			}
		});
		setContentView(root);
		hideSystemBars();
		if (this.videos.isEmpty()) {
			finishPlaying();
		}
	}

	@Override
	protected void onSaveInstanceState(final Bundle outState) {
		super.onSaveInstanceState(outState);
		final Playback playback = this.playing;
		outState.putInt(STATE_NEXT, this.next);
		outState.putInt(STATE_MOVIE, playback == null ? this.resumeMovie : this.next - 1);
		outState.putLong(STATE_MICROS, playback == null ? this.resumeMicros : playback.positionMicros());
	}

	private List<String> list(final String extra) {
		final List<String> values = getIntent().getStringArrayListExtra(extra);
		return values != null ? values : new ArrayList<>();
	}

	private void hideSystemBars() {
		SystemBars.hide(getWindow().getDecorView());
	}

	@Override
	public void surfaceCreated(final SurfaceHolder holder) {
		this.surface = holder.getSurface();
		if ((this.playing == null) && !this.held) {
			playNext();
		}
	}

	@Override
	public void surfaceChanged(final SurfaceHolder holder, final int format, final int width, final int height) {
	}

	@Override
	public void surfaceDestroyed(final SurfaceHolder holder) {
		// The decoder must let go of the surface before it is gone, and goes on from there on the next one.
		keepPlace();
		this.surface = null;
	}

	@Override
	public boolean onKeyDown(final int keyCode, final KeyEvent event) {
		// The system's own keys (volume, Back) keep their meaning.
		if (getIntent().getBooleanExtra(EXTRA_INTROS, false) && !event.isSystem()) {
			if (event.getRepeatCount() == 0) {
				skip();
			}
			return true;
		}
		return super.onKeyDown(keyCode, event);
	}

	@Override
	public void onBackPressed() {
		skip();
	}

	@Override
	protected void onPause() {
		super.onPause();
		if (!isChangingConfigurations()) {
			this.audioFocus.release();
			this.held = false;
			keepPlace();
		}
	}

	/** Stops the movie, to go on from where it is. */
	private void keepPlace() {
		final Playback playback = this.playing;
		if (playback != null) {
			this.resumeMovie = this.next - 1;
			this.resumeMicros = playback.positionMicros();
			stopPlaying();
			// The decoder must let go of the surface before the movie starts on it again.
			playback.join();
		}
	}

	private void hold(final boolean silent) {
		if (silent) {
			if (this.playing != null) {
				keepPlace();
				this.held = true;
			}
		}
		else if (this.held) {
			this.held = false;
			playNext();
		}
	}

	/** @return whether a movie held went on */
	private boolean goOn() {
		if (!this.held) {
			return false;
		}
		this.audioFocus.allowSpeaker();
		if (this.held) {
			this.audioFocus.regain();
		}
		return !this.held;
	}

	@Override
	public boolean dispatchKeyEvent(final KeyEvent event) {
		if ((event.getAction() == KeyEvent.ACTION_DOWN) && GameAudioFocus.isVolumeKey(event)) {
			this.audioFocus.allowSpeaker();
		}
		return super.dispatchKeyEvent(event);
	}

	@Override
	protected void onResume() {
		super.onResume();
		hideSystemBars();
		// A movie started in a call plays beside it.
		this.audioFocus.acquire();
		// A surface kept while the screen was away is not created again.
		if ((this.surface != null) && (this.playing == null) && !this.held) {
			playNext();
		}
	}

	@Override
	protected void onDestroy() {
		this.held = false;
		this.audioFocus.release();
		stopPlaying();
		if (this.notice != null) {
			this.notice.setOnDismissListener(null);
			this.notice.dismiss();
		}
		super.onDestroy();
	}

	private void skip() {
		if (this.playing != null) {
			final Playback skipped = this.playing;
			Log.i(TAG, "Movie skipped: " + skipped.video.getName());
			stopPlaying();
			// The decoder must let go of the surface before the next movie's takes it, or that one could not be played.
			skipped.join();
			playNext();
		}
		else if (this.held) {
			this.held = false;
			this.resumeMovie = -1;
			playNext();
		}
	}

	private void stopPlaying() {
		final Playback playback = this.playing;
		this.playing = null;
		if (playback != null) {
			playback.cancel();
		}
		this.captionView.setText("");
	}

	private void playNext() {
		if (this.done || (this.notice != null)) {
			return;
		}
		// A movie to go on with comes before the end of the list: it was the one taken last.
		if ((this.resumeMovie < 0) && (this.next >= this.videos.size())) {
			finishPlaying();
			return;
		}
		if (this.surface == null) {
			return;
		}
		long startMicros = 0;
		if (this.resumeMovie >= 0) {
			this.next = this.resumeMovie;
			startMicros = this.resumeMicros;
			this.resumeMovie = -1;
		}
		final int index = this.next++;
		final File video = new File(this.videos.get(index));
		final AviReader reader;
		try {
			reader = new AviReader(video);
		}
		catch (final IOException e) {
			Log.w(TAG, "Unable to read the movie " + video, e);
			playNext();
			return;
		}
		this.movieWidth = reader.getWidth();
		this.movieHeight = reader.getHeight();
		fit(this.movieWidth, this.movieHeight);
		final String audio = this.audios.size() > index ? this.audios.get(index) : "";
		final String captions = this.captionFiles.size() > index ? this.captionFiles.get(index) : "";
		final MovieCaptions movieCaptions = MovieCaptions.read(captions.isEmpty() || !this.subtitles ? null : new File(captions));
		// The ideographs of Chinese, Japanese and Korean share code points; the text's locale picks the Japanese shapes.
		this.captionView.setTextLocale(CaptionFonts.isJapanese(movieCaptions.getTexts(), CaptionFonts.gameLanguage())
				? Locale.JAPAN : Locale.getDefault());
		this.playing = new Playback(video, reader, audio.isEmpty() ? null : new File(audio), movieCaptions,
				startMicros);
		this.playing.start();
	}

	private void placeCaptions(final int screenH) {
		this.captionView.setTextSize(TypedValue.COMPLEX_UNIT_PX, screenH / 24f);
		((FrameLayout.LayoutParams) this.captionView.getLayoutParams()).bottomMargin = screenH / 16;
		this.captionView.requestLayout();
	}

	/** The picture keeps its shape, as wide as the screen allows, with black above and below. */
	private void fit(final int width, final int height) {
		final View root = (View) this.picture.getParent();
		final int screenW = root.getWidth() > 0 ? root.getWidth() : getResources().getDisplayMetrics().widthPixels;
		final int screenH = root.getHeight() > 0 ? root.getHeight() : getResources().getDisplayMetrics().heightPixels;
		if ((width <= 0) || (height <= 0)) {
			return;
		}
		int w = screenW;
		int h = Math.round(((float) screenW * height) / width);
		if (h > screenH) {
			h = screenH;
			w = Math.round(((float) screenH * width) / height);
		}
		final FrameLayout.LayoutParams layout = (FrameLayout.LayoutParams) this.picture.getLayoutParams();
		if ((layout.width != w) || (layout.height != h)) {
			layout.width = w;
			layout.height = h;
			this.picture.setLayoutParams(layout);
		}
	}

	private void movieEnded(final Playback playback) {
		if (this.playing == playback) {
			this.playing = null;
			this.captionView.setText("");
			playNext();
		}
	}

	/** A movie of the old games gave no picture: it is left out, and the player is told the first time. */
	private void oldVideoFailed(final Playback playback) {
		if (this.playing != playback) {
			return;
		}
		if (getIntent().getBooleanExtra(EXTRA_INTROS, false)) {
			Log.w(TAG, "The intro film " + playback.video.getName() + " does not play here, skipped");
			movieEnded(playback);
			return;
		}
		final SharedPreferences preferences = getSharedPreferences(LauncherKeys.PREFERENCES, MODE_PRIVATE);
		if (preferences.getBoolean(LauncherKeys.KEY_OLD_MOVIES_TOLD, false) || isFinishing()) {
			movieEnded(playback);
			return;
		}
		preferences.edit().putBoolean(LauncherKeys.KEY_OLD_MOVIES_TOLD, true).apply();
		this.playing = null;
		this.captionView.setText("");
		this.notice = new AlertDialog.Builder(this).setTitle(LauncherText.inGame("movie_old_title"))
				.setMessage(LauncherText.inGame("movie_old_data")).setPositiveButton(android.R.string.ok, null).create();
		this.notice.setOnDismissListener(dialog -> {
			this.notice = null;
			hideSystemBars();
			playNext();
		});
		this.notice.show();
	}

	private void finishPlaying() {
		if (this.done) {
			return;
		}
		this.done = true;
		stopPlaying();
		setResult(RESULT_OK);
		finish();
		overridePendingTransition(0, 0);
	}

	/** One movie: the decoding thread, the sound and the captions on the screen's thread. */
	private final class Playback implements Runnable {
		private final File video;
		private final AviReader reader;
		private final File audio;
		private final MovieCaptions captions;
		/** The time in the movie to show first; the frames before it are decoded from a key frame, not shown. */
		private final long startMicros;
		private final Thread thread;
		private MediaPlayer sound;
		private volatile boolean cancelled;
		private volatile long startedAt = -1;
		/** Whether the decoder has given out any picture. */
		private boolean decoded;

		Playback(final File video, final AviReader reader, final File audio, final MovieCaptions captions,
				final long startMicros) {
			this.video = video;
			this.reader = reader;
			this.audio = audio;
			this.captions = captions;
			this.startMicros = startMicros;
			this.thread = new Thread(this, "Movie");
		}

		void start() {
			// The sound inside the movie itself is taken out first, on the movie's thread.
			if (!video().equals(this.audio)) {
				this.sound = prepareSound(this.audio);
			}
			this.thread.start();
			if (this.captions.size() > 0) {
				MovieActivity.this.captionView.postDelayed(this::showCaption, CAPTION_MILLIS);
			}
		}

		private File video() {
			return this.video;
		}

		/** The sound of an old movie, copied out of it into a file of its own that the player can open. */
		private MediaPlayer prepareOwnSound() {
			File copy = null;
			try {
				copy = TemporaryCopy.make(getCacheDir(), "movie", ".mp3");
				try (FileOutputStream out = new FileOutputStream(copy)) {
					if (this.reader.writeSound(out.getChannel()) == 0) {
						return null;
					}
				}
				return prepareSound(copy);
			}
			catch (final IOException | RuntimeException e) {
				Log.w(TAG, "The movie sound cannot play: " + this.video, e);
				return null;
			}
			finally {
				// The player keeps the file it has opened.
				if (copy != null) {
					copy.delete();
				}
			}
		}

		private MediaPlayer prepareSound(final File file) {
			if (file == null) {
				return null;
			}
			final MediaPlayer player = new MediaPlayer();
			try {
				player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
						.setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build());
				player.setDataSource(file.getAbsolutePath());
				player.setVolume(MovieActivity.this.volume, MovieActivity.this.volume);
				player.prepare();
				if (this.startMicros > 0) {
					player.seekTo((int) (this.startMicros / 1000));
				}
				return player;
			}
			catch (final IOException | RuntimeException e) {
				Log.w(TAG, "The movie sound cannot play: " + file, e);
				player.release();
				return null;
			}
		}

		private void showCaption() {
			if (this.cancelled || (MovieActivity.this.playing != this)) {
				return;
			}
			final long started = this.startedAt;
			final String text = started < 0 ? null : this.captions.at(SystemClock.elapsedRealtime() - started);
			final CharSequence shown = MovieActivity.this.captionView.getText();
			if (!(text == null ? "" : text).contentEquals(shown)) {
				MovieActivity.this.captionView.setText(text == null ? "" : text);
			}
			MovieActivity.this.captionView.postDelayed(this::showCaption, CAPTION_MILLIS);
		}

		/** The time in the movie on the screen now. */
		long positionMicros() {
			final long started = this.startedAt;
			return started < 0 ? this.startMicros : (SystemClock.elapsedRealtime() - started) * 1000;
		}

		void cancel() {
			this.cancelled = true;
			this.thread.interrupt();
		}

		void join() {
			try {
				this.thread.join(1000);
			}
			catch (final InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		}

		@Override
		public void run() {
			MediaCodec codec = null;
			try {
				codec = decoder();
				if (codec != null) {
					if (this.video.equals(this.audio)) {
						this.sound = prepareOwnSound();
					}
					decode(codec);
				}
			}
			catch (final IOException | RuntimeException e) {
				Log.w(TAG, "The movie stopped: " + this.video, e);
			}
			catch (final InterruptedException e) {
				// skipped
			}
			finally {
				final boolean unplayable = !this.decoded && this.reader.isMpeg4();
				if (codec != null) {
					try {
						codec.stop();
					}
					catch (final RuntimeException e) {
						Log.w(TAG, "Unable to stop the movie decoder", e);
					}
					codec.release();
				}
				try {
					this.reader.close();
				}
				catch (final IOException e) {
					Log.w(TAG, "Unable to close the movie", e);
				}
				final MediaPlayer player = this.sound;
				this.sound = null;
				if (player != null) {
					try {
						player.stop();
					}
					catch (final RuntimeException e) {
						Log.w(TAG, "Unable to stop the movie sound", e);
					}
					player.release();
				}
				if (!this.cancelled) {
					runOnUiThread(unplayable ? () -> oldVideoFailed(this) : () -> movieEnded(this));
				}
			}
		}

		private MediaCodec decoder() throws IOException {
			final boolean old = this.reader.isMpeg4();
			if (!old && !"VP90".equalsIgnoreCase(this.reader.getCodec())) {
				Log.w(TAG, "The movie " + this.video + " is " + this.reader.getCodec() + ", neither VP9 nor MPEG-4");
				return null;
			}
			final MediaFormat format = MediaFormat.createVideoFormat(old ? MPEG4 : VP9, this.reader.getWidth(),
					this.reader.getHeight());
			format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, MAX_FRAME_BYTES);
			final String name = new MediaCodecList(MediaCodecList.REGULAR_CODECS).findDecoderForFormat(format);
			if (name == null) {
				Log.w(TAG, "No " + this.reader.getCodec() + " decoder for " + this.reader.getWidth() + "x" + this.reader.getHeight());
				return null;
			}
			final Surface target = MovieActivity.this.surface;
			if ((target == null) || this.cancelled) {
				return null;
			}
			if (old) {
				final byte[] header = this.reader.videoHeader();
				if (header.length > 0) {
					format.setByteBuffer("csd-0", ByteBuffer.wrap(header));
				}
			}
			final MediaCodec codec = MediaCodec.createByCodecName(name);
			codec.configure(format, target, null, 0);
			codec.start();
			Log.i(TAG, "Movie " + this.video.getName() + " " + this.reader.getWidth() + "x" + this.reader.getHeight()
					+ " on " + name);
			return codec;
		}

		private void decode(final MediaCodec codec) throws IOException, InterruptedException {
			final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
			final long frameMicros = Math.max(1, this.reader.frameTimeMicros(1));
			if (this.startMicros > 0) {
				if (this.reader.isMpeg4()) {
					this.reader.seekMpeg4KeyFrame(this.startMicros / frameMicros);
				}
				else {
					this.reader.seekKeyFrame(this.startMicros / frameMicros, AviReader::isVp9KeyFrame);
				}
			}
			final long asked = SystemClock.elapsedRealtime();
			boolean inputDone = false;
			long dropped = 0;
			long lookAgainMicros = 0;
			while (!this.cancelled) {
				if (!inputDone) {
					final int in = codec.dequeueInputBuffer(5000);
					if (in >= 0) {
						final ByteBuffer buffer = codec.getInputBuffer(in);
						buffer.clear();
						final long frame = this.reader.readFrame(buffer);
						if (frame < 0) {
							codec.queueInputBuffer(in, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
							inputDone = true;
						}
						else {
							codec.queueInputBuffer(in, 0, buffer.position(), this.reader.frameTimeMicros(frame), 0);
							// Slower than the movie, the decoder goes on from the last key frame that is due.
							final long due = positionMicros();
							if ((this.startedAt >= 0) && (due >= lookAgainMicros)
									&& ((due - this.reader.frameTimeMicros(frame)) >= BEHIND_MICROS)) {
								lookAgainMicros = due + LOOK_AGAIN_MICROS;
								this.reader.skipToKeyFrame(due / frameMicros);
							}
						}
					}
				}
				final int out = codec.dequeueOutputBuffer(info, 5000);
				if (out < 0) {
					if (!this.decoded && this.reader.isMpeg4()
							&& ((SystemClock.elapsedRealtime() - asked) > NO_PICTURE_MILLIS)) {
						throw new IOException("The decoder gives no picture");
					}
					continue;
				}
				this.decoded |= info.size > 0;
				final boolean last = (info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
				if ((info.size <= 0) || (info.presentationTimeUs < this.startMicros)) {
					codec.releaseOutputBuffer(out, false);
				}
				else {
					if (this.startedAt < 0) {
						this.startedAt = SystemClock.elapsedRealtime() - (info.presentationTimeUs / 1000);
						if (this.sound != null) {
							this.sound.start();
						}
					}
					final long dueMillis = this.startedAt + (info.presentationTimeUs / 1000);
					final long wait = dueMillis - SystemClock.elapsedRealtime();
					if (wait > 0) {
						Thread.sleep(wait);
					}
					// A frame more than two frames late is not shown, so the picture catches up with the sound.
					final boolean late = -wait > ((2 * frameMicros) / 1000);
					if (late) {
						dropped++;
					}
					codec.releaseOutputBuffer(out, !late);
				}
				if (last) {
					break;
				}
			}
			if (dropped > 0) {
				Log.i(TAG, "Movie " + this.video.getName() + ": " + dropped + " late frames not shown");
			}
			// The picture is done; the sound may run on for a moment, but not without a picture that broke off.
			final MediaPlayer player = this.sound;
			while (!this.cancelled && (player != null) && !this.reader.isCutShort() && player.isPlaying()) {
				Thread.sleep(50);
			}
		}
	}
}
