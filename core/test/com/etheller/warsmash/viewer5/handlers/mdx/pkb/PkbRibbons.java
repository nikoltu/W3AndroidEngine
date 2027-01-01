package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import java.util.Collections;

/** Makes up what the ribbons of a layer are made of. */
public final class PkbRibbons {
	private PkbRibbons() {
	}

	/**
	 * Ribbons whose points are born at the node and rise by an amount over their life.
	 *
	 * @param rate     points a second, or for each unit of the way
	 * @param places   where in the model along the first axis they are born, at even steps in two seconds
	 */
	public static PkbStrands of(final float parentLife, final float rate, final boolean alongWay, final float rise,
			final boolean follow, final float... places) {
		final float[][] rows = new float[places.length][PkbStrands.VALUES];
		for (int i = 0; i < rows.length; i++) {
			rows[i][PkbStrands.PLACE] = places[i];
			rows[i][PkbStrands.WAY + 2] = rise;
			rows[i][PkbStrands.TEXTURE + 1] = 1;
		}
		return new PkbStrands(new PkbStrands(rows, 2, parentLife,
				Collections.singletonList(new PkbBurst(0, parentLife, rate)), alongWay, 0, follow), renderer());
	}

	/** One whose points start together, a unit apart along the first axis, each larger by its index than the look. */
	public static PkbStrands ofOneStart(final int points) {
		final float[][] rows = new float[points][PkbStrands.VALUES_OF_START];
		for (int i = 0; i < rows.length; i++) {
			rows[i][PkbStrands.PLACE] = i;
			rows[i][PkbStrands.SIZE] = i;
			rows[i][PkbStrands.BRIGHTNESS] = 1;
			rows[i][PkbStrands.ALPHA] = 1;
		}
		return new PkbStrands(new PkbStrands(rows, 0, 0, Collections.singletonList(new PkbBurst(0, 0, points)), false, 0,
				false), renderer());
	}

	private static PkbRenderer renderer() {
		final PkbFileTest.Builder builder = new PkbFileTest.Builder();
		builder.object("CLayerCompileCacheRendererProperty", PkbFileTest.field(0, builder.string("CustomTextureU")),
				PkbFileTest.field(2, -1, 0, 0, 0));
		builder.object("CLayerCompileCacheRenderer", PkbFileTest.field(0, PkbRenderer.RIBBON),
				PkbFileTest.field(2, 1, 1));
		return new PkbRenderer(PkbFile.read(builder.build()).byId(2));
	}
}
