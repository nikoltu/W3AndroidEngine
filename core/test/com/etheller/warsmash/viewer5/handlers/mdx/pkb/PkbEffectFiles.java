package com.etheller.warsmash.viewer5.handlers.mdx.pkb;

import static com.etheller.warsmash.viewer5.handlers.mdx.pkb.PkbFileTest.field;
import static com.etheller.warsmash.viewer5.handlers.mdx.pkb.PkbProgramWriter.VOID;
import static com.etheller.warsmash.viewer5.handlers.mdx.pkb.PkbProgramWriter.register;

import java.nio.ByteBuffer;
import java.util.Arrays;

/** Effect files made for tests: one layer of particles that live 2 seconds, 10 a second. */
public final class PkbEffectFiles {
	public static final float LIFETIME = 2;
	public static final float RATE = 10;
	public static final int BURST = 4;

	private final PkbFileTest.Builder builder = new PkbFileTest.Builder();
	private int objectCount;

	private PkbEffectFiles() {
	}

	/** An effect that the engine's particles can show. */
	public static byte[] billboards(final String texture) {
		return new PkbEffectFiles().effect(PkbRenderer.BILLBOARD, texture);
	}

	/** An effect that they cannot show. */
	public static byte[] ribbons(final String texture) {
		return new PkbEffectFiles().effect(PkbRenderer.RIBBON, texture);
	}

	/** An effect of {@link #BURST} particles that another layer starts at once. */
	public static byte[] burst(final String texture) {
		return new PkbEffectFiles().burstEffect(texture);
	}

	private int object(final String className, final byte[]... fields) {
		this.builder.object(className, fields);
		return ++this.objectCount;
	}

	private byte[] text(final int id, final String text) {
		return field(id, this.builder.string(text));
	}

	private int program(final int identifier, final PkbProgramWriter writer, final byte[] externals,
			final byte[] calls) {
		final byte[] blob = writer.blob();
		final int words = (blob.length + 3) / 4;
		return object("CCompilerBlobCache", field(1, identifier), field(2, words, Arrays.copyOf(blob, words * 4)),
				externals, calls);
	}

	/** An effect of billboards in four layers and one more layer of a ribbon. */
	public static byte[] withRibbon(final String texture) {
		final PkbEffectFiles file = new PkbEffectFiles();
		final int born = file.inverseLifetime();
		final PkbProgramWriter emit = new PkbProgramWriter();
		emit.call("generate", PkbProgram.Call.NO_SLOT, register(PkbValue.INT3, 0), VOID, emit.floats(1),
				emit.floats(1 / RATE));
		final int emitting = file.program(4, emit, field(3, 0), field(4, 1,
				file.object("CCompilerBlobCacheFunctionDef", file.text(0, "generate"),
						field(1, PkbProgram.Call.NO_SLOT))));
		for (int i = 0; i < 5; i++) {
			final int renderer = file.renderer(i == 1 ? PkbRenderer.RIBBON : PkbRenderer.BILLBOARD, texture);
			file.object("CLayerCompileCache", field(8, 1, renderer), field(10, 2, born, emitting));
		}
		return file.bytes();
	}

	private byte[] burstEffect(final String texture) {
		final PkbProgramWriter start = new PkbProgramWriter();
		final int event = start.external("born", "event");
		final int started = register(PkbValue.INT3, 0);
		start.call("generate", PkbProgram.Call.NO_SLOT, started, start.floats(0), start.floats(BURST), start.floats(1))
				.call("initPayload", event, VOID, VOID, started).call("kick", event, VOID);
		final int external = object("CCompilerBlobCacheExternal", text(0, "born"), text(1, "event"));
		final Object[] calls = new Object[start.calls.size() + 1];
		calls[0] = start.calls.size();
		for (int i = 0; i < start.calls.size(); i++) {
			calls[i + 1] = object("CCompilerBlobCacheFunctionDef", text(0, start.calls.get(i).symbolName),
					field(1, start.calls.get(i).symbolSlot));
		}
		final int starting = program(0, start, field(3, 1, external), field(4, calls));

		final PkbProgramWriter still = new PkbProgramWriter();
		still.call("trigger", PkbProgram.Call.NO_SLOT, VOID, still.ints(0));
		final int trigger = object("CCompilerBlobCacheFunctionDef", text(0, "trigger"),
				field(1, PkbProgram.Call.NO_SLOT));
		final int none = program(4, still, field(3, 0), field(4, 1, trigger));

		final int parent = object("CLayerCompileCache", field(10, 2, starting, none));
		final int child = object("CLayerCompileCache", field(8, 1, renderer(PkbRenderer.BILLBOARD, texture)),
				field(10, 1, inverseLifetime()));
		final int parentSlot = object("CLayerGraphCompileCache_LayerSlot", field(0, parent), field(1, 0));
		final int childSlot = object("CLayerGraphCompileCache_LayerSlot", field(0, child), field(1, 1, 0));
		final int eventSlot = object("CLayerGraphCompileCache_EventSlot", text(0, "born"), field(1, 0));
		object("CLayerGraphCompileCache", field(2, 2, parentSlot, childSlot), field(3, 1, eventSlot));
		return bytes();
	}

	private byte[] effect(final int rendererClass, final String texture) {
		final int renderer = renderer(rendererClass, texture);
		final int born = inverseLifetime();

		final PkbProgramWriter emit = new PkbProgramWriter();
		emit.call("generate", PkbProgram.Call.NO_SLOT, register(PkbValue.INT3, 0), VOID, emit.floats(1),
				emit.floats(1 / RATE));
		final int generate = object("CCompilerBlobCacheFunctionDef", text(0, emit.calls.get(0).symbolName),
				field(1, emit.calls.get(0).symbolSlot));
		final int step = program(4, emit, field(3, 0), field(4, 1, generate));

		object("CLayerCompileCache", field(8, 1, renderer), field(10, 2, born, step));
		return bytes();
	}

	private int renderer(final int rendererClass, final String texture) {
		final String property = "CLayerCompileCacheRendererProperty";
		final int map = object(property, text(0, "Diffuse.DiffuseMap"), text(3, texture));
		final int blend = object(property, text(0, "Transparent.Type"), field(2, PkbRenderer.BLEND_ADD, 0, 0, 0));
		return object("CLayerCompileCacheRenderer", field(0, rendererClass), field(2, 2, map, blend));
	}

	private int inverseLifetime() {
		final PkbProgramWriter init = new PkbProgramWriter();
		init.store(init.floats(1 / LIFETIME), "self.invLife");
		final int inverseLife = object("CCompilerBlobCacheExternal", text(0, init.externals.get(0).name),
				text(1, init.externals.get(0).typeName));
		return program(0, init, field(3, 1, inverseLife), field(4, 0));
	}

	private byte[] bytes() {
		final ByteBuffer built = this.builder.build();
		final byte[] bytes = new byte[built.remaining()];
		built.get(bytes);
		return bytes;
	}
}
