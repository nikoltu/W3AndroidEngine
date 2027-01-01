package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import static com.etheller.warsmash.viewer5.handlers.mdx.pkb.PkbFileTest.field;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.etheller.warsmash.datasources.DataSource;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxParticleEmitterPopcorn;

/** Puts made-up effects into a model: in every way particles face, added and blended, soft, endless, and a ribbon. */
public final class PkbEffectsOfAllKinds {
	private PkbEffectsOfAllKinds() {
	}

	/** @return how many emitters the model got */
	public static int add(final MdlxModel model) {
		final List<PkbLayer> layers = new ArrayList<>();
		layers.add(layer(PkbRenderer.BILLBOARD, PkbRenderer.FACES_SCREEN, PkbRenderer.BLEND_ADD, 0));
		layers.add(layer(PkbRenderer.BILLBOARD, PkbRenderer.FACES_SCREEN, PkbRenderer.BLEND_BLEND, 20));
		layers.add(layer(PkbRenderer.BILLBOARD, PkbRenderer.AXIAL, PkbRenderer.BLEND_NO_ALPHA_ADD, 20));
		layers.add(layer(PkbRenderer.BILLBOARD, PkbRenderer.AXIAL_SPHEROID, PkbRenderer.BLEND_BLEND, 0));
		layers.add(layer(PkbRenderer.BILLBOARD, PkbRenderer.PLANE, PkbRenderer.BLEND_ALPHA_KEY, 0));
		layers.add(layer(PkbRenderer.RIBBON, PkbRenderer.FACES_SCREEN, PkbRenderer.BLEND_ADD, 0));
		final PkbLayer endless = layer(PkbRenderer.BILLBOARD, PkbRenderer.FACES_SCREEN, PkbRenderer.BLEND_ADD, 0);
		endless.lifetime = Float.POSITIVE_INFINITY;
		layers.add(endless);
		return PkbEmitters.add(model, popcorn(), known(PkbDrawn.of(layers)), everyFile());
	}

	private static MdlxParticleEmitterPopcorn popcorn() {
		final MdlxParticleEmitterPopcorn popcorn = new MdlxParticleEmitterPopcorn();
		popcorn.name = "effect";
		popcorn.objectId = -1;
		popcorn.parentId = 0;
		popcorn.emissionRate = 1;
		popcorn.speed = 1;
		popcorn.alpha = 1;
		return popcorn;
	}

	private static DataSource everyFile() {
		return (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(),
				new Class<?>[] { DataSource.class }, (proxy, method, args) -> {
					if (method.getName().equals("findFirst")) {
						return ((String[]) args[0])[0];
					}
					throw new UnsupportedOperationException(method.getName());
				});
	}

	/** How {@link #addOfAllTimes} has its particles come, in its order. */
	public enum Time {
		LOOP, ONE_SHOT, LATE_SHOT, RIBBON, TRAIL, STAYING
	}

	/**
	 * Puts a made-up effect with an emitter for each {@link Time} into a model: the shots are eight particles that live
	 * for half a second, at once and after three seconds, and three stay.
	 */
	public static void addOfAllTimes(final MdlxModel model) {
		final List<PkbLayer> layers = new ArrayList<>();
		for (final Time time : Time.values()) {
			final PkbLayer layer = layer(time == Time.RIBBON ? PkbRenderer.RIBBON : PkbRenderer.BILLBOARD,
					PkbRenderer.FACES_SCREEN, PkbRenderer.BLEND_ADD, 0);
			switch (time) {
			case ONE_SHOT:
			case LATE_SHOT:
				layer.lifetime = 0.5f;
				layer.setBirths(Collections.singletonList(new PkbBurst(time == Time.ONE_SHOT ? 0 : 3, 0, 8)), false);
				break;
			case RIBBON:
				layer.parent = layer(PkbRenderer.BILLBOARD, PkbRenderer.FACES_SCREEN, PkbRenderer.BLEND_ADD, 0);
				layer.parent.lifetime = Float.POSITIVE_INFINITY;
				layer.setParentBirths(Collections.singletonList(new PkbBurst(0, 0, 1)), false, false);
				layer.strands = new PkbStrands(new float[1][PkbStrands.VALUES], PkbStrandFinder.LONGEST,
						Float.POSITIVE_INFINITY, Collections.singletonList(new PkbBurst(0, Float.POSITIVE_INFINITY, 30)),
						false, 0, false);
				layer.hasTexturePlaces = true;
				break;
			case TRAIL:
				layer.setBirths(Collections.singletonList(new PkbBurst(0, Float.POSITIVE_INFINITY, 0.1f)), false);
				layer.bornAlongWay = true;
				break;
			case STAYING:
				layer.lifetime = Float.POSITIVE_INFINITY;
				layer.setBirths(Collections.singletonList(new PkbBurst(0, 0, 3)), false);
				break;
			default:
				break;
			}
			layers.add(layer);
		}
		if (PkbEmitters.add(model, popcorn(), known(PkbDrawn.of(layers)), everyFile()) != layers.size()) {
			throw new AssertionError("not each is drawn");
		}
	}

	/** As the next run has them, from what the first one wrote. */
	private static List<PkbDrawn> known(final List<PkbDrawn> drawn) {
		try {
			final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
			PkbDrawn.write(drawn, new DataOutputStream(bytes));
			return PkbDrawn.read(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
		}
		catch (final IOException e) {
			throw new AssertionError(e);
		}
	}

	private static PkbLayer layer(final int kind, final int mode, final int blend, final float softness) {
		final PkbFileTest.Builder builder = new PkbFileTest.Builder();
		final String property = "CLayerCompileCacheRendererProperty";
		builder.object(property, field(0, builder.string("Diffuse.DiffuseMap")), field(3, builder.string("a.dds")));
		builder.object(property, field(0, builder.string("Transparent.Type")), field(2, blend, 0, 0, 0));
		builder.object(property, field(0, builder.string("BillboardingMode")), field(2, mode, 0, 0, 0));
		builder.object(property, field(0, builder.string("SoftParticles.SoftnessDistance")),
				field(2, Float.floatToRawIntBits(softness), 0, 0, 0));
		builder.object("CLayerCompileCacheRenderer", field(0, kind), field(2, 4, 1, 2, 3, 4), field(4, mode));
		builder.object("CLayerCompileCache", field(8, 1, 5));
		final PkbLayer layer = new PkbLayer(PkbFile.read(builder.build()).byId(6));
		layer.lifetime = 2;
		layer.rate = 60;
		layer.velocity = new float[] { 0, 30, 40 };
		if ((kind == PkbRenderer.BILLBOARD) && (mode != PkbRenderer.FACES_SCREEN)) {
			for (int step = 0; step < 2; step++) {
				layer.axis0.sample("n1__Axis", PkbValue.ofFloats(0, 0, 30));
				layer.axis1.sample("n1__Axis", PkbValue.ofFloats(20, 0, 0));
			}
		}
		return layer;
	}
}
