package com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound;

import com.etheller.warsmash.util.Angles;
import com.etheller.warsmash.viewer5.AudioContext;
import com.etheller.warsmash.viewer5.handlers.w3x.UnitSound;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;

/**
 * What scripts set on a sound before starting it, and how that becomes volume and position when it starts.
 */
final class CSoundParameters {
	private static final float MAX_VOLUME = 127f;
	private static final int PITCH = 1;
	private static final int PITCH_VARIANCE = 2;
	private static final int CHANNEL = 4;
	private static final int DISTANCES = 8;
	private static final int CUTOFF = 16;
	int volume = -1;
	float pitch = 1.0f;
	float pitchVariance = 0f;
	int channel = 0;
	boolean positioned;
	float x;
	float y;
	float z;
	/** The distance of a sound that was given none. */
	static final float NO_DISTANCE = 99999;

	float minDistance = NO_DISTANCE;
	float maxDistance = NO_DISTANCE;
	float distanceCutoff = NO_DISTANCE;
	float coneInside = 0;
	float coneOutside = 0;
	int coneOutsideVolume = 127;
	float coneX;
	float coneY;
	float coneZ;
	float velocityX;
	float velocityY;
	float velocityZ;
	// The position array rather than the unit: a script keeps the sound, and it must not keep a removed unit.
	float[] attachedLocation;
	String dialogueSpeakerNameKey = "";
	String dialogueTextKey = "";
	@SavedDefault("")
	String facialAnimationLabel = "";
	@SavedDefault("")
	String facialAnimationSetPath = "";
	// Which of the values a script gave: a sound made from a label has the label's own for the others.
	@SavedDefault("0")
	private int given;

	void givePitch(final float pitch) {
		this.pitch = pitch;
		this.given |= PITCH;
	}

	void givePitchVariance(final float variance) {
		this.pitchVariance = variance;
		this.given |= PITCH_VARIANCE;
	}

	void giveChannel(final int channel) {
		this.channel = channel;
		this.given |= CHANNEL;
	}

	void giveDistances(final float minDistance, final float maxDistance) {
		this.minDistance = minDistance;
		this.maxDistance = maxDistance;
		this.given |= DISTANCES;
	}

	void giveDistanceCutoff(final float cutoff) {
		this.distanceCutoff = cutoff;
		this.given |= CUTOFF;
	}

	private boolean isGiven(final int value) {
		return (this.given & value) != 0;
	}

	/** @return what the label is heard with after the script's changes, null when that is what the label says */
	UnitSound.Settings changed(final UnitSound label, final AudioContext audioContext) {
		if ((this.given == 0) && (this.volume < 0) && (coneScale(audioContext) == 1f)) {
			return null;
		}
		final UnitSound.Settings settings = label.getSettings();
		settings.volume = unmixedVolume(settings.volume, audioContext);
		if (isGiven(PITCH)) {
			settings.pitch = this.pitch;
		}
		if (isGiven(PITCH_VARIANCE)) {
			settings.pitchVariance = this.pitchVariance;
		}
		if (isGiven(CHANNEL)) {
			settings.channel = this.channel;
		}
		if (isGiven(CUTOFF)) {
			settings.distanceCutoff = this.distanceCutoff;
		}
		else if ((settings.distanceCutoff <= 0) || (isGiven(DISTANCES) && !label.hasOwnCutoff())) {
			settings.distanceCutoff = NO_DISTANCE;
		}
		if (isGiven(DISTANCES)) {
			settings.minDistance = this.minDistance;
			settings.distanceCutoff = Math.min(settings.distanceCutoff, this.maxDistance);
		}
		return settings;
	}

	/** The values a script set; the unit a sound is attached to is the render side's to find. */
	void copyFrom(final CSoundParameters other) {
		this.volume = other.volume;
		this.pitch = other.pitch;
		this.pitchVariance = other.pitchVariance;
		this.channel = other.channel;
		this.positioned = other.positioned;
		this.x = other.x;
		this.y = other.y;
		this.z = other.z;
		this.minDistance = other.minDistance;
		this.maxDistance = other.maxDistance;
		this.distanceCutoff = other.distanceCutoff;
		this.coneInside = other.coneInside;
		this.coneOutside = other.coneOutside;
		this.coneOutsideVolume = other.coneOutsideVolume;
		this.coneX = other.coneX;
		this.coneY = other.coneY;
		this.coneZ = other.coneZ;
		this.velocityX = other.velocityX;
		this.velocityY = other.velocityY;
		this.velocityZ = other.velocityZ;
		this.dialogueSpeakerNameKey = other.dialogueSpeakerNameKey;
		this.dialogueTextKey = other.dialogueTextKey;
		this.facialAnimationLabel = other.facialAnimationLabel;
		this.facialAnimationSetPath = other.facialAnimationSetPath;
		this.given = other.given;
	}

	void updatePositionFromUnit() {
		if (this.attachedLocation != null) {
			this.positioned = true;
			this.x = this.attachedLocation[0];
			this.y = this.attachedLocation[1];
			this.z = this.attachedLocation[2];
		}
	}

	float startPitch() {
		if (this.pitchVariance <= 0) {
			return this.pitch;
		}
		return (this.pitch - this.pitchVariance) + ((float) Math.random() * this.pitchVariance * 2);
	}

	/** The set volume, 1 being the full one and that of a sound that was given none. */
	float loudness() {
		return this.volume >= 0 ? this.volume / MAX_VOLUME : 1;
	}

	float scaledVolume(final float fallback, final AudioContext audioContext) {
		return unmixedVolume(fallback, audioContext) * CSoundMixer.audible().channelScale(this.channel);
	}

	float unmixedVolume(final float fallback, final AudioContext audioContext) {
		final float result = this.volume >= 0 ? this.volume / MAX_VOLUME : fallback;
		return result * coneScale(audioContext);
	}

	private float coneScale(final AudioContext audioContext) {
		final float length = (float) Math
				.sqrt((this.coneX * this.coneX) + (this.coneY * this.coneY) + (this.coneZ * this.coneZ));
		if (!this.positioned || (length == 0) || (this.coneOutside <= 0) || (audioContext == null)) {
			return 1f;
		}
		final float toListenerX = audioContext.listener.getX() - this.x;
		final float toListenerY = audioContext.listener.getY() - this.y;
		final float toListenerZ = audioContext.listener.getZ() - this.z;
		final float distance = (float) Math.sqrt(
				(toListenerX * toListenerX) + (toListenerY * toListenerY) + (toListenerZ * toListenerZ));
		if (distance == 0) {
			return 1f;
		}
		final float cosine = ((toListenerX * this.coneX) + (toListenerY * this.coneY) + (toListenerZ * this.coneZ))
				/ (distance * length);
		final float angle = (float) Angles.toDegrees(StrictMath.acos(Math.max(-1f, Math.min(1f, cosine)))) * 2;
		if (angle <= this.coneInside) {
			return 1f;
		}
		final float outsideScale = this.coneOutsideVolume / MAX_VOLUME;
		if (angle >= this.coneOutside) {
			return outsideScale;
		}
		final float blend = (angle - this.coneInside) / (this.coneOutside - this.coneInside);
		return 1f + ((outsideScale - 1f) * blend);
	}
}
