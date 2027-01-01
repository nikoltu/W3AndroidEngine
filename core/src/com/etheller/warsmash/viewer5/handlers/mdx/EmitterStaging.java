package com.etheller.warsmash.viewer5.handlers.mdx;

import java.util.Arrays;

import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.viewer5.ModelViewer;
import com.etheller.warsmash.viewer5.SkeletalNode;
import com.etheller.warsmash.viewer5.gl.ClientBuffer;

/**
 * Collects the particles, ribbons and splats of all instances a scene is about to draw and uploads them in one piece:
 * in a battle hundreds of small fires had an upload each.
 */
public final class EmitterStaging {
	private MdxEmitter<?, ?, ?>[] emitters = new MdxEmitter<?, ?, ?>[64];
	private int count;
	private int total;
	private int bytes;

	/** Takes the emitters at these nodes, with what they have to draw now. */
	void add(final SkeletalNode[] nodes, final int[] emitterNodes) {
		for (final int node : emitterNodes) {
			final MdxEmitter<?, ?, ?> emitter = (MdxEmitter<?, ?, ?>) nodes[node].object;
			emitter.drawn = GeometryEmitterFuncs.drawCount(emitter);
			if (emitter.drawn > 0) {
				add(emitter);
			}
		}
	}

	/** Takes an emitter that draws something, after those taken before. */
	void add(final MdxEmitter<?, ?, ?> emitter) {
		emitter.firstDrawn = this.total;
		this.total += emitter.drawn;
		if (this.count == this.emitters.length) {
			this.emitters = Arrays.copyOf(this.emitters, this.count * 2);
		}
		this.emitters[this.count++] = emitter;
	}

	/** Uploads what was collected, from which the emitters are then drawn, and begins anew. */
	public void upload(final ModelViewer viewer) {
		if (this.count > 0) {
			stage(viewer, 0);
			send(viewer);
		}
	}

	/**
	 * Puts what was collected into the buffer of the viewer, and leaves room after it.
	 *
	 * @return the float of the buffer at which the room begins
	 */
	int stage(final ModelViewer viewer, final int floats) {
		final long stagingStart = PerfStats.microStart();
		final int particleFloats = this.total * GeometryEmitterFuncs.FLOATS_PER_OBJECT;
		this.bytes = (particleFloats + floats) * 4;
		final ClientBuffer buffer = viewer.buffer;
		// the particles are a few more or less in each frame, for which the buffer is not made anew
		buffer.reserve(Integer.highestOneBit(this.bytes) * 2);
		for (int i = 0; i < this.count; i++) {
			GeometryEmitterFuncs.stage(this.emitters[i], buffer);
		}
		PerfStats.micro(PerfStats.Micro.EMITTER_STAGING, stagingStart);
		return particleFloats;
	}

	/** Uploads what was put into the buffer, and begins anew. */
	void send(final ModelViewer viewer) {
		final long uploadStart = PerfStats.microStart();
		viewer.emitterStream.write(viewer.buffer.byteView, this.bytes, viewer.frame);
		PerfStats.micro(PerfStats.Micro.EMITTER_UPLOAD, uploadStart);
		PerfStats.count(PerfStats.Count.EMITTER_PARTICLES, this.total);
		Arrays.fill(this.emitters, 0, this.count, null);
		this.count = 0;
		this.total = 0;
	}
}
