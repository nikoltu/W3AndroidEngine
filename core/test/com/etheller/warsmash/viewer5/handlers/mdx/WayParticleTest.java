package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.AllocatedBytes;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxParticleEmitter2;
import com.hiveworkshop.rms.parsers.mdlx.MdlxSequence;

class WayParticleTest {
	private static final int COUNT = 5000;
	private static final float LIFE = 2;
	private static final float FRAME = 1 / 60f;

	private static ParticleWays ways(final float[][] starts) {
		final float[][] ways = new float[64][17 * 3];
		for (int i = 0; i < ways.length; i++) {
			for (int j = 0; j < ways[i].length; j++) {
				ways[i][j] = i + ((j / 3) * (j % 3));
			}
		}
		return new ParticleWays(ways, new float[17 * 3], LIFE, true, starts, new float[] { 1 }, false);
	}

	/** One that already went on for more than a life, so that as many die as are born. */
	private static EffectPlayer player(final ParticleWays ways) {
		final MdlxModel model = new MdlxModel();
		final MdlxSequence stand = new MdlxSequence();
		stand.interval[1] = 100000;
		model.sequences.add(stand);
		final MdlxParticleEmitter2 emitter = new OrientedParticleEmitter(null, null, null, null, ways);
		emitter.emissionRate = COUNT / LIFE;
		emitter.lifeSpan = LIFE;
		emitter.speed = 10;
		emitter.rows = 1;
		emitter.columns = 1;
		model.particleEmitters2.add(emitter);
		final EffectPlayer player = new EffectPlayer(model);
		for (int i = 0; i < (3 * LIFE / FRAME); i++) {
			player.frame(FRAME, i);
		}
		return player;
	}

	@Test
	void aFrameOfThousandsAllocatesNothing() {
		final EffectPlayer player = player(ways(new float[][] { { 0, 0, 0, 9, 9, 9 } }));
		assertEquals(COUNT, player.drawn().size(), COUNT / 50f);
		assertEquals(0, AllocatedBytes.perRun(() -> player.frame(FRAME, 0)));
	}
}
