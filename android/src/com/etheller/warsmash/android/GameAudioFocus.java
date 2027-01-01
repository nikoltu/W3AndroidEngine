package com.etheller.warsmash.android;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioAttributes;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;

import com.etheller.warsmash.viewer5.SoundFocus;
import com.etheller.warsmash.viewer5.SoundHold;

/**
 * Holds the system's audio focus while the game is in front, so that a call or another player's app silences the game
 * and music apps resume once it leaves. A short interruption that lets the game play quieter is left to the system,
 * which lowers the volume by itself. Asked for during a call, the focus comes when the call ends. Headphones pulled out
 * silence the game too, until there are some again, the player presses a volume key or comes back to the game.
 */
final class GameAudioFocus implements AudioManager.OnAudioFocusChangeListener {
	private final Context context;
	private final AudioManager manager;
	private final AudioFocusRequest request;
	private final SoundFocus focus;
	private final Handler handler = new Handler(Looper.getMainLooper());

	private final BroadcastReceiver unplugged = new BroadcastReceiver() {
		@Override
		public void onReceive(final Context context, final Intent intent) {
			if (!AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(intent.getAction())) {
				return;
			}
			GameAudioFocus.this.focus.unplugged();
		}
	};

	/** Watches for headphones while the game is silent for want of them. */
	private final AudioDeviceCallback devices = new AudioDeviceCallback() {
		@Override
		public void onAudioDevicesAdded(final AudioDeviceInfo[] added) {
			boolean headphones = false;
			for (final AudioDeviceInfo device : added) {
				headphones |= isHeadphones(device);
			}
			GameAudioFocus.this.focus.devicesAdded(headphones);
		}
	};

	GameAudioFocus(final Context context, final SoundHold.Listener silent) {
		this.context = context;
		this.focus = new SoundFocus(new Phone(), silent);
		this.manager = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
		this.request = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
				.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
						.setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build())
				.setAcceptsDelayedFocusGain(true)
				.setOnAudioFocusChangeListener(this, this.handler).build();
	}

	private static boolean isHeadphones(final AudioDeviceInfo device) {
		if (!device.isSink()) {
			return false;
		}
		switch (device.getType()) {
		case AudioDeviceInfo.TYPE_WIRED_HEADSET:
		case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:
		case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:
		case AudioDeviceInfo.TYPE_USB_DEVICE:
		case AudioDeviceInfo.TYPE_USB_HEADSET:
		case AudioDeviceInfo.TYPE_HEARING_AID:
		case AudioDeviceInfo.TYPE_BLE_HEADSET:
			return true;
		default:
			return false;
		}
	}

	private final class Phone implements SoundFocus.Phone {
		@Override
		public SoundFocus.Answer request() {
			switch (GameAudioFocus.this.manager.requestAudioFocus(GameAudioFocus.this.request)) {
			case AudioManager.AUDIOFOCUS_REQUEST_GRANTED:
				return SoundFocus.Answer.GRANTED;
			case AudioManager.AUDIOFOCUS_REQUEST_DELAYED:
				return SoundFocus.Answer.DELAYED;
			default:
				return SoundFocus.Answer.REFUSED;
			}
		}

		@Override
		public void abandon() {
			GameAudioFocus.this.manager.abandonAudioFocusRequest(GameAudioFocus.this.request);
		}

		@Override
		public void watchUnplugging(final boolean watch) {
			if (watch) {
				GameAudioFocus.this.context.registerReceiver(GameAudioFocus.this.unplugged,
						new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
			}
			else {
				GameAudioFocus.this.context.unregisterReceiver(GameAudioFocus.this.unplugged);
			}
		}

		@Override
		public void watchDevices(final boolean watch) {
			if (watch) {
				GameAudioFocus.this.manager.registerAudioDeviceCallback(GameAudioFocus.this.devices,
						GameAudioFocus.this.handler);
			}
			else {
				GameAudioFocus.this.manager.unregisterAudioDeviceCallback(GameAudioFocus.this.devices);
			}
		}
	}

	static boolean isVolumeKey(final KeyEvent event) {
		return (event.getKeyCode() == KeyEvent.KEYCODE_VOLUME_UP) || (event.getKeyCode() == KeyEvent.KEYCODE_VOLUME_DOWN);
	}

	/** The sound may go on wherever the system plays it. */
	void allowSpeaker() {
		this.focus.allowSpeaker();
	}

	/** Whether the game is silent because the headphones were pulled out. */
	boolean isUnplugged() {
		return this.focus.isUnplugged();
	}

	void acquire() {
		if (this.manager != null) {
			this.focus.acquire();
		}
	}

	void release() {
		this.focus.release();
	}

	/** @return whether another app took the focus and the game must stay silent */
	boolean isLost() {
		return this.focus.isLost();
	}

	/** See {@link SoundFocus#regain}. */
	boolean regain() {
		return this.focus.regain();
	}

	@Override
	public void onAudioFocusChange(final int change) {
		switch (change) {
		case AudioManager.AUDIOFOCUS_LOSS:
		case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT:
			this.focus.lost();
			break;
		case AudioManager.AUDIOFOCUS_GAIN:
			this.focus.gained();
			break;
		default:
			break;
		}
	}
}
