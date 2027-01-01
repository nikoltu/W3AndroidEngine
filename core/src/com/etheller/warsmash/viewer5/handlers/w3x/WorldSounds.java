package com.etheller.warsmash.viewer5.handlers.w3x;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.viewer5.AudioContext;
import com.etheller.warsmash.viewer5.SoundLoops;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderDoodad;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.CSoundMixer;

/**
 * Sounds the building sites, the moving units and the doodads that the data gives a lasting sound. Only units of such
 * types are looked at each frame.
 */
public final class WorldSounds {
	/** A building seen this long without being built will not be built again. */
	private static final float NOT_A_SITE_SECONDS = 2f;
	/** What fell in more steps than these since the last frame fell in a game that was loaded or is run ahead. */
	private static final int MOST_STEPS_A_FRAME = 40;
	/** A script's destructable that is made dead has no life in the picture some steps after it is made. */
	private static final int MADE_DEAD_STEPS = 2;

	private final War3MapViewer viewer;
	private final WorldLoops loops = new WorldLoops();
	private final Map<RenderUnit, UnitEntry> units = new IdentityHashMap<>();
	private final List<UnitEntry> watched = new ArrayList<>();
	private final List<DoodadSource> doodads = new ArrayList<>();
	private final float[] ear = new float[3];
	private float sinceDoodads;
	/** The game step of the last frame; a game just loaded is not at the one after it. */
	private int shownTick = Integer.MIN_VALUE;

	WorldSounds(final War3MapViewer viewer) {
		this.viewer = viewer;
	}

	/** A unit was made or took another type. */
	public void unitChanged(final RenderUnit unit, final UnitLoopSounds sounds) {
		final UnitEntry old = this.units.get(unit);
		if ((old != null) && (old.sounds == sounds)) {
			return;
		}
		unitRemoved(unit);
		if (sounds == null) {
			return;
		}
		final UnitEntry entry = new UnitEntry(unit, sounds);
		if (sounds.movement != null) {
			entry.movement = new LabelSource(sounds.movement, sounds.fadeInRate, sounds.fadeOutRate);
			this.loops.add(entry.movement);
		}
		if (sounds.construction != null) {
			entry.construction = new LabelSource(sounds.construction, sounds.fadeInRate, sounds.fadeOutRate);
			this.loops.add(entry.construction);
		}
		this.units.put(unit, entry);
		this.watched.add(entry);
	}

	/** A script gave the unit's lasting sounds another rate to come in with. */
	public void setFadeIn(final RenderUnit unit, final int rate) {
		final UnitEntry entry = this.units.get(unit);
		if (entry == null) {
			return;
		}
		if (entry.movement != null) {
			entry.movement.setFadeIn(rate);
		}
		if (entry.construction != null) {
			entry.construction.setFadeIn(rate);
		}
	}

	/** A script gave the unit's lasting sounds another rate to go out with. */
	public void setFadeOut(final RenderUnit unit, final int rate) {
		final UnitEntry entry = this.units.get(unit);
		if (entry == null) {
			return;
		}
		if (entry.movement != null) {
			entry.movement.setFadeOut(rate);
		}
		if (entry.construction != null) {
			entry.construction.setFadeOut(rate);
		}
	}

	public void unitRemoved(final RenderUnit unit) {
		final UnitEntry entry = this.units.remove(unit);
		if (entry == null) {
			return;
		}
		this.watched.remove(entry);
		if (entry.movement != null) {
			this.loops.remove(entry.movement);
		}
		if (entry.construction != null) {
			this.loops.remove(entry.construction);
		}
	}

	public void addDoodad(final RenderDoodad doodad, final String soundLoop, final float x, final float y, final float z) {
		final String label = UnitLoopSounds.label(soundLoop);
		if (label == null) {
			return;
		}
		final DoodadSource source = new DoodadSource(doodad, label);
		source.x = x;
		source.y = y;
		source.z = z;
		this.doodads.add(source);
		this.loops.add(source);
		this.loops.want(source, doodad.isSoundSource());
	}

	/** The doodad is gone from the world, and its sound with it. */
	public void removeDoodad(final RenderDoodad doodad) {
		for (int i = this.doodads.size() - 1; i >= 0; i--) {
			if (this.doodads.get(i).doodad == doodad) {
				this.loops.remove(this.doodads.remove(i));
			}
		}
	}

	/**
	 * A destructable falls in the picture.
	 *
	 * @param madeTick the step its peer was made at
	 */
	public void destructableFell(final String deathSound, final int madeTick, final float x, final float y,
			final float z) {
		final String label = UnitLoopSounds.label(deathSound);
		final AudioContext context = this.viewer.worldScene.audioContext;
		if ((label == null) || (context == null) || (this.viewer.uiSounds == null) || this.viewer.gameEnded
				|| this.viewer.worldHidden || this.viewer.isFastForwarding()) {
			return;
		}
		final int tick = this.viewer.getPresentedTick();
		final long steps = (long) tick - this.shownTick;
		if ((steps < 0) || (steps > MOST_STEPS_A_FRAME) || ((tick - madeTick) <= MADE_DEAD_STEPS)
				|| !this.viewer.isSoundHeardAt(x, y)) {
			return;
		}
		this.viewer.uiSounds.getSound(label).play(context, x, y, z, false);
	}

	/**
	 * @param gameSeconds game time of the frame, none while paused
	 * @param realSeconds time of the frame
	 */
	void update(final float gameSeconds, final float realSeconds) {
		final AudioContext context = this.viewer.worldScene.audioContext;
		this.shownTick = this.viewer.getPresentedTick();
		if ((context == null) || (this.viewer.uiSounds == null) || this.viewer.gameEnded || this.viewer.worldHidden || this.viewer.isFastForwarding()) {
			this.loops.silence();
			return;
		}
		for (int i = this.watched.size() - 1; i >= 0; i--) {
			watch(this.watched.get(i), gameSeconds, realSeconds);
		}
		this.sinceDoodads += realSeconds;
		if (this.sinceDoodads >= 0.5f) {
			this.sinceDoodads = 0;
			// a script can hide a doodad, which quiets it, and a destructable can fall
			for (final DoodadSource source : this.doodads) {
				this.loops.want(source, source.doodad.isSoundSource());
			}
		}
		findEar();
		this.loops.update(realSeconds, this.ear[0], this.ear[1], this.ear[2]);
	}

	private void watch(final UnitEntry entry, final float gameSeconds, final float realSeconds) {
		final RenderUnit unit = entry.unit;
		if (entry.movement != null) {
			final boolean moving = entry.watch.moving(unit.getSoundX(), unit.getSoundY(), realSeconds);
			place(entry.movement, unit);
			this.loops.want(entry.movement, moving && unit.isSoundSource());
		}
		if (entry.construction != null) {
			final boolean site = unit.isSoundingSite();
			place(entry.construction, unit);
			this.loops.want(entry.construction, site);
			entry.finished = site ? 0 : entry.finished + gameSeconds;
			if ((entry.movement == null) && (entry.finished >= NOT_A_SITE_SECONDS)) {
				this.watched.remove(entry);
			}
		}
	}

	private static void place(final LabelSource source, final RenderUnit unit) {
		source.x = unit.getSoundX();
		source.y = unit.getSoundY();
		source.z = unit.location[2];
		source.follow[0] = source.x;
		source.follow[1] = source.y;
		source.follow[2] = source.z;
	}

	/** The point of the ground the camera looks at. The sounds' ranges are too short to be measured from the camera. */
	private void findEar() {
		final Vector3 eye = this.viewer.worldScene.camera.location;
		final Vector3 forward = this.viewer.worldScene.camera.directionY;
		float x = eye.x;
		float y = eye.y;
		float ground = this.viewer.terrain.getGroundHeight(x, y);
		for (int i = 0; (i < 2) && (forward.z < -0.1f); i++) {
			final float reach = Math.max(0, eye.z - ground) / -forward.z;
			x = eye.x + (forward.x * reach);
			y = eye.y + (forward.y * reach);
			ground = this.viewer.terrain.getGroundHeight(x, y);
		}
		this.ear[0] = x;
		this.ear[1] = y;
		this.ear[2] = ground;
	}

	/** Ends every sound, as when the map ends. */
	void release() {
		this.loops.silence();
	}

	private static final class UnitEntry {
		private final RenderUnit unit;
		private final UnitLoopSounds sounds;
		private final MovementWatch watch = new MovementWatch();
		private LabelSource movement;
		private LabelSource construction;
		private float finished;

		private UnitEntry(final RenderUnit unit, final UnitLoopSounds sounds) {
			this.unit = unit;
			this.sounds = sounds;
		}
	}

	private class LabelSource extends WorldLoops.Source {
		final float[] follow = new float[3];
		private final String label;
		private UnitSound sound;

		private LabelSource(final String label, final int fadeInRate, final int fadeOutRate) {
			super(fadeInRate, fadeOutRate);
			this.label = label;
		}

		/** Looked up late: doodads are placed before the sound tables are read. */
		private UnitSound sound() {
			if (this.sound == null) {
				this.sound = WorldSounds.this.viewer.uiSounds.getSound(this.label);
				this.sound.prefetch();
			}
			return this.sound;
		}

		@Override
		float range() {
			return sound().getDistanceCutoff();
		}

		@Override
		boolean audible() {
			// a label without files must not hold one of the few voices
			return (sound().getSoundCount() > 0) && (CSoundMixer.audible().channelScale(sound().getChannel()) > 0)
					&& WorldSounds.this.viewer.isSoundHeardAt(this.x, this.y);
		}

		@Override
		long start(final float gain) {
			this.follow[0] = this.x;
			this.follow[1] = this.y;
			this.follow[2] = this.z;
			return sound().playWorldLoop(WorldSounds.this.viewer.worldScene.audioContext, this.follow,
					WorldSounds.this.ear, gain);
		}

		@Override
		void gain(final long id, final float gain) {
			SoundLoops.setGain(id, gain);
		}

		@Override
		void stop(final long id) {
			sound().stop(id);
		}
	}

	private final class DoodadSource extends LabelSource {
		private final RenderDoodad doodad;

		private DoodadSource(final RenderDoodad doodad, final String label) {
			super(label, 0, 0);
			this.doodad = doodad;
		}
	}
}
