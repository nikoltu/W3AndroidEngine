package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.lang.reflect.Proxy;
import java.nio.Buffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.glutils.GLVersion;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.datasources.LayeredDataSource;
import com.etheller.warsmash.testing.CountingDrawing;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.FogStyle;
import com.etheller.warsmash.viewer5.FogSettings;
import com.etheller.warsmash.viewer5.ModelInstance;
import com.etheller.warsmash.viewer5.RenderScaler;
import com.etheller.warsmash.viewer5.SceneDepth;
import com.etheller.warsmash.viewer5.TextureLoadQueue;
import com.etheller.warsmash.viewer5.handlers.mdx.Light;
import com.etheller.warsmash.viewer5.handlers.mdx.LightInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxHandler;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxNode;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxShaders;
import com.etheller.warsmash.viewer5.handlers.mdx.RibbonBand;
import com.etheller.warsmash.viewer5.handlers.mdx.pkb.PkbEffectsOfAllKinds;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.GroundTexture;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.Terrain;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GameOptions;
import com.hiveworkshop.rms.parsers.mdlx.MdlxLayer;
import com.hiveworkshop.rms.parsers.mdlx.MdlxMaterial;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxRibbonEmitter;

/**
 * The frame with every combination of what the player and a script can switch on and off during a game: water detail,
 * grass, ambient occlusion, depth of field, edge smoothing and the shadows of point lights. Whatever is on, the rest of
 * the world is drawn with the state it has without it. A fixed part of the combinations is played; the environment
 * variable BEHAVIOR_CASES=all plays them all.
 */
class WorldSwitchesTest extends WorldFrameRig {
	private static final int SWITCHES = 6;
	private static final int DETAIL = 1;
	private static final int GRASS = 2;
	private static final int OCCLUSION = 4;
	private static final int FOCUS = 8;
	private static final int EDGES = 16;
	private static final int POINT_SHADOWS = 32;
	private static final int UNITS_OF_A_PHONE = 16;
	private boolean lampsBefore;

	private final WorldFrameStateTest rig = new WorldFrameStateTest();
	private Screen screen;
	private int kinds;

	/** What a driver cannot do, the switches it then goes without, and what the one line in the log speaks of. */
	private static final class Weakness {
		private final int without;
		private final String told;
		/** In the source of the programs it refuses, or null. */
		private String program;
		private boolean onlyLinks;
		/** The class whose framebuffers are never complete, or null. */
		private String owner;
		/** The format that it cannot draw into, or 0. */
		private int format;
		private int units = UNITS_OF_A_PHONE;
		/** One for each feature it is without that the other switches do not tell of. */
		private int lines = 1;

		private Weakness(final int without, final String told) {
			this.without = without;
			this.told = told;
		}

		private static Weakness program(final int without, final String told, final String program,
				final boolean onlyLinks) {
			final Weakness weakness = new Weakness(without, told);
			weakness.program = program;
			weakness.onlyLinks = onlyLinks;
			return weakness;
		}

		private static Weakness target(final int without, final String told, final String owner) {
			final Weakness weakness = new Weakness(without, told);
			weakness.owner = owner;
			return weakness;
		}

		private static Weakness format(final int without, final String told, final int format) {
			final Weakness weakness = new Weakness(without, told);
			weakness.format = format;
			return weakness;
		}

		private static Weakness units(final int without, final String told, final int units) {
			final Weakness weakness = new Weakness(without, told);
			weakness.units = units;
			return weakness;
		}

		private Weakness inLines(final int count) {
			this.lines = count;
			return this;
		}

		@Override
		public String toString() {
			return this.told + (this.program != null ? " " + this.program + (this.onlyLinks ? " linked" : " compiled") : "")
					+ (this.owner != null ? " " + this.owner : "") + " " + this.format + " " + this.units;
		}
	}

	/** A driver that keeps the state a draw is made with and notes what GL forbids. */
	private static final class Screen extends CountingDrawing {
		private static final Pattern SAMPLER = Pattern
				.compile("uniform\\s+(?:(?:lowp|mediump|highp)\\s+)?([iu]?sampler\\w+)\\s+(\\w+)\\s*;");

		private static final Pattern OF_FEATURES = Pattern.compile("u_pointShadow\\d|u_waves|u_waterSky|u_mask|u_shadowMask");
		private static final Pattern WORLD = Pattern.compile("lightTexture|u_mvp|MVP|u_mask");

		private final Map<String, Boolean> ofWorld = new HashMap<>();
		private final Set<String> faults = new TreeSet<>();
		private final Map<String, Object> state = new TreeMap<>();
		private final Map<Integer, Set<Integer>> attached = new HashMap<>();
		private final Map<Integer, String> alive = new TreeMap<>();
		/** The bytes of each picture. */
		private final Map<Integer, Long> bytes = new HashMap<>();
		private int renderBuffer;
		private final Set<Integer> deleted = new HashSet<>();
		private final Map<String, String> names = new HashMap<>();
		private final Map<String, Integer> samplers = new HashMap<>();
		/** The uniforms of four numbers, by the program. */
		private final Map<String, String> fours = new HashMap<>();
		private float clearDepth = 1;
		/** The part of the picture and the depth of each clear of a depth. */
		private final List<String> depths = new ArrayList<>();
		private final Map<String, Map<String, Boolean>> words = new HashMap<>();
		private final Map<String, Map<String, String>> declared = new HashMap<>();
		private final Map<String, Integer> bound = new HashMap<>();
		/** What it cannot do, or null. */
		private Weakness weakness;
		private final Map<Integer, String> sources = new HashMap<>();
		private final Map<Integer, String> linked = new HashMap<>();
		private final Map<Integer, Integer> formats = new HashMap<>();
		private String stateText;
		private int unit;
		private int program;
		private int drawTarget;
		private int readTarget;
		/** The draws of the world itself, in order, and how many the features made besides. */
		private List<String> world = new ArrayList<>();
		private int features;
		private int grass;
		private final Map<Integer, Integer> clears = new HashMap<>();
		private final Map<Integer, Integer> drawsOn = new HashMap<>();
		private boolean pointShaded;
		private boolean waves;
		/** How often a see-through draw of the world was made on another target than the draw before it. */
		private int changesOfTarget;
		private boolean screenCleared;
		/** The targets whose depth is given up. */
		private final List<Integer> givenUp = new ArrayList<>();
		/** How often it went from the cleared screen to another target. */
		private int leftTheScreen;
		/** What each target draws on: its picture, or its depth where it has none. */
		private final Map<Integer, Integer> drawnInto = new HashMap<>();
		/** Of these, what was cleared as a whole. */
		private final Set<Integer> clean = new HashSet<>();
		private final Set<Integer> withPicture = new HashSet<>();
		private int lastTarget;
		/** The draws of soft particles that read the depth. */
		private int soft;
		private boolean trails;
		private final List<String> calls = new ArrayList<>();
		/** Who had each program linked. */
		private final List<String> links = new ArrayList<>();

		private boolean refuses(final String source) {
			return (this.weakness != null) && (this.weakness.program != null) && source.contains(this.weakness.program);
		}

		private int units() {
			return this.weakness == null ? UNITS_OF_A_PHONE : this.weakness.units;
		}

		@Override public void glShaderSource(final int a0, final String a1) { super.glShaderSource(a0, a1); this.sources.put(a0, a1); }
		@Override public void glAttachShader(final int a0, final int a1) { super.glAttachShader(a0, a1); this.linked.merge(a0, this.sources.get(a1), String::concat); }
		@Override public void glLinkProgram(final int a0) { super.glLinkProgram(a0); this.links.add(caller("gl", "WebGL", "WorldSwitchesTest")); }
		@Override public void glGetShaderiv(final int a0, final int a1, final IntBuffer a2) {
			super.glGetShaderiv(a0, a1, a2);
			if ((a1 == GL20.GL_COMPILE_STATUS) && refuses(this.sources.getOrDefault(a0, "")) && !this.weakness.onlyLinks) {
				a2.put(0, 0);
			}
		}
		@Override public void glGetProgramiv(final int a0, final int a1, final IntBuffer a2) {
			super.glGetProgramiv(a0, a1, a2);
			if ((a1 == GL20.GL_LINK_STATUS) && refuses(this.linked.getOrDefault(a0, ""))) {
				a2.put(0, 0);
			}
		}
		@Override public int glCheckFramebufferStatus(final int a0) {
			if (this.weakness != null) {
				for (final int texture : this.attached.getOrDefault(this.drawTarget, Collections.emptySet())) {
					if ((this.weakness.format != 0) && (this.formats.getOrDefault(texture, 0) == this.weakness.format)) {
						return GL20.GL_FRAMEBUFFER_UNSUPPORTED;
					}
				}
				if (this.weakness.owner != null) {
					for (final StackTraceElement line : new Throwable().getStackTrace()) {
						if (line.getClassName().endsWith("." + this.weakness.owner)) {
							return GL20.GL_FRAMEBUFFER_INCOMPLETE_ATTACHMENT;
						}
					}
				}
			}
			return super.glCheckFramebufferStatus(a0);
		}

		/** The first method of the game under a call that is of none of these classes. */
		private static String caller(final String... leftOut) {
			for (final StackTraceElement line : new Throwable().getStackTrace()) {
				final String name = line.getClassName().replaceAll(".*\\.", "").replaceAll("\\$.*", "");
				if (line.getClassName().startsWith("com.etheller") && !line.getClassName().contains("testing")
						&& !line.getMethodName().contains("lambda") && !line.getClassName().contains(".gl.")
						&& !Arrays.asList(leftOut).contains(name)) {
					return name + "." + line.getMethodName();
				}
			}
			return "";
		}

		private void fault(final String what) {
			final StringBuilder from = new StringBuilder(what);
			int lines = 0;
			for (final StackTraceElement line : new Throwable().getStackTrace()) {
				if (line.getClassName().startsWith("com.etheller") && !line.getClassName().contains("testing")
						&& !line.getClassName().contains("WorldSwitchesTest") && (lines++ < 3)) {
					from.append(" < ").append(line.getClassName().replaceAll(".*\\.", "")).append(':')
							.append(line.getLineNumber());
				}
			}
			this.faults.add(from.toString());
		}

		private void attach(final int attachment, final int name) {
			if ((attachment == GL20.GL_COLOR_ATTACHMENT0) || !this.withPicture.contains(this.drawTarget)) {
				this.drawnInto.put(this.drawTarget, name);
			}
			if (attachment == GL20.GL_COLOR_ATTACHMENT0) {
				this.withPicture.add(this.drawTarget);
			}
		}

		/** A phone's chip fetches the last content of a target for the first draw on it. */
		private void drawOver() {
			if ((this.drawTarget != 0) && !this.clean.contains(this.drawnInto.get(this.drawTarget))) {
				fault("draws over what was not cleared");
			}
		}

		private int make(final String kind, final int name) {
			this.alive.put(name, kind);
			this.calls.add("make " + kind);
			return name;
		}

		private void delete(final int name) {
			if (name != 0) {
				if (this.alive.remove(name) == null) {
					fault("deleted what is not there");
				}
				this.bytes.remove(name);
				this.deleted.add(name);
				this.calls.add("delete");
			}
		}

		private void use(final int name) {
			if (this.deleted.contains(name)) {
				fault("used after it was freed");
			}
		}

		private void size(final int name, final int format, final int width, final int height) {
			final int ofPixel = (format == GL30.GL_RGBA16F) ? 8 : format == GL30.GL_R8 ? 1
					: format == GL20.GL_DEPTH_COMPONENT16 ? 2 : 4;
			this.formats.put(name, format);
			this.bytes.merge(name, (long) width * height * ofPixel, Long::sum);
		}

		private long bytes() {
			return this.bytes.values().stream().mapToLong(Long::longValue).sum();
		}

		private Map<String, Integer> kinds() {
			final Map<String, Integer> kinds = new TreeMap<>();
			this.alive.values().forEach(kind -> kinds.merge(kind, 1, Integer::sum));
			return kinds;
		}

		private Map<String, String> samplersOf(final String source) {
			return this.declared.computeIfAbsent(source, key -> {
				final Map<String, String> found = new TreeMap<>();
				final Matcher matcher = SAMPLER.matcher(source);
				while (matcher.find()) {
					if (matcher.group(2).equals("u_sceneDepth")
							&& (!source.contains(MdxShaders.SOFT) || source.contains("#define CHIP_READS_DEPTH"))) {
						continue;
					}
					if (source.split("\\b" + matcher.group(2) + "\\b", -1).length > 2) {
						found.put(matcher.group(2), matcher.group(1));
					}
				}
				return found;
			});
		}

		/** The sources are long, and asked for with each draw. */
		private boolean has(final String source, final String word) {
			return this.words.computeIfAbsent(word, key -> new HashMap<>()).computeIfAbsent(source,
					key -> key.contains(word));
		}

		private static int targetOf(final String type) {
			return type.contains("Cube") ? GL20.GL_TEXTURE_CUBE_MAP
					: type.contains("Array") ? GL30.GL_TEXTURE_2D_ARRAY : GL20.GL_TEXTURE_2D;
		}

		@Override
		protected void drawn(final String call) {
			super.drawn(call);
			drawOver();
			this.drawsOn.merge(this.drawTarget, 1, Integer::sum);
			final String source = programSource();
			final Map<Integer, String> typeOfUnit = new HashMap<>();
			final Map<String, Integer> textures = new TreeMap<>();
			final Set<Integer> drawnOn = this.attached.getOrDefault(this.drawTarget, Collections.emptySet());
			for (final Map.Entry<String, String> sampler : samplersOf(source).entrySet()) {
				final int from = this.samplers.getOrDefault(this.program + " " + sampler.getKey(), 0);
				final String other = typeOfUnit.put(from, sampler.getValue());
				if ((other != null) && !other.equals(sampler.getValue())) {
					fault("two kinds of samplers on unit " + from + ": " + sampler.getKey());
				}
				final int texture = this.bound.getOrDefault(from + " " + targetOf(sampler.getValue()), 0);
				use(texture);
				if ((texture != 0) && drawnOn.contains(texture)) {
					fault("reads what it draws on by " + sampler.getKey());
				}
				if (!OF_FEATURES.matcher(sampler.getKey()).matches()) {
					textures.put(sampler.getKey(), texture);
				}
			}
			for (int i = 0; i < attributes(this.program).size(); i++) {
				use(bufferOfArray(i));
			}
			final boolean fades = has(source, MdxShaders.SOFT);
			if (has(source, "u_softness")) {
				if (this.lastTarget != this.drawTarget) {
					this.changesOfTarget++;
				}
				this.lastTarget = this.drawTarget;
			}
			if (fades) {
				this.soft++;
				textures.remove("u_sceneDepth");
				if (samplersOf(source).containsKey("u_sceneDepth") && (this.drawTarget == RenderScaler.currentTarget())) {
					// the program leaves out what is hidden, by the depths it fades by
					if (glIsEnabled(GL20.GL_DEPTH_TEST)) {
						fault("tests soft particles twice");
					}
					this.state.put("enabled " + GL20.GL_DEPTH_TEST, true);
					this.stateText = this.state.toString();
					this.state.put("enabled " + GL20.GL_DEPTH_TEST, false);
				}
			}
			if ((!fades && (this.drawTarget != RenderScaler.currentTarget())) || !this.ofWorld.computeIfAbsent(source,
					key -> !key.contains("a_corner") && WORLD.matcher(key).find())) {
				if (has(source, "a_corner")) {
					this.grass++;
				}
				else {
					this.features++;
				}
				return;
			}
			this.waves |= (this.bound.getOrDefault("8 " + GL20.GL_TEXTURE_2D, 0) != 0) && has(source, "u_waves");
			this.pointShaded |= has(source, "u_pointShadowAt");
			if (this.stateText == null) {
				this.stateText = this.state.toString();
			}
			this.world.add(call + " " + this.stateText + " " + textures);
			if (fades) {
				this.stateText = null;
			}
		}

		private void set(final String name, final Object value) {
			this.state.put(name, value);
			this.stateText = null;
			this.calls.add(name);
		}

		@Override public int glGetUniformLocation(final int a0, final String a1) {
			final int location = super.glGetUniformLocation(a0, a1);
			this.names.put(a0 + " " + location, a1);
			return location;
		}
		@Override public void glUniform1i(final int a0, final int a1) {
			super.glUniform1i(a0, a1);
			this.samplers.put(this.program + " " + this.names.get(this.program + " " + a0), a1);
		}
		@Override public void glUniform1f(final int a0, final float a1) {
			super.glUniform1f(a0, a1);
			this.trails |= (a1 == 1) && "u_emitter".equals(this.names.get(this.program + " " + a0));
		}
		@Override public void glUniform4f(final int a0, final float a1, final float a2, final float a3, final float a4) {
			super.glUniform4f(a0, a1, a2, a3, a4);
			this.fours.put(this.program + " " + this.names.get(this.program + " " + a0), a1 + " " + a2 + " " + a3 + " " + a4);
		}
		@Override public void glClearDepthf(final float a0) { this.clearDepth = a0; }
		@Override public void glTexImage2D(final int a0, final int a1, final int a2, final int a3, final int a4, final int a5, final int a6, final int a7, final Buffer a8) {
			final boolean face = (a0 != GL20.GL_TEXTURE_2D);
			size(this.bound.get(this.unit + " " + (face ? GL20.GL_TEXTURE_CUBE_MAP : a0)), a2, a3, a4);
		}
		@Override public void glGenerateMipmap(final int a0) { this.bytes.computeIfPresent(this.bound.get(this.unit + " " + a0), (key, before) -> (before * 4) / 3); }
		@Override public void glBindRenderbuffer(final int a0, final int a1) { this.renderBuffer = a1; }
		@Override public void glRenderbufferStorage(final int a0, final int a1, final int a2, final int a3) { size(this.renderBuffer, a1, a2, a3); }
		@Override public void glUseProgram(final int a0) { super.glUseProgram(a0); this.program = a0; this.calls.add("program"); }
		@Override public void glActiveTexture(final int a0) { super.glActiveTexture(a0); this.unit = a0 - GL20.GL_TEXTURE0; }
		@Override public void glBindTexture(final int a0, final int a1) {
			super.glBindTexture(a0, a1);
			use(a1);
			this.bound.put(this.unit + " " + a0, a1);
			this.calls.add("texture");
		}
		@Override public void glBindBuffer(final int a0, final int a1) { super.glBindBuffer(a0, a1); use(a1); this.calls.add("buffer"); }
		@Override public void glEnable(final int a0) { super.glEnable(a0); set("enabled " + a0, true); }
		@Override public void glDisable(final int a0) { super.glDisable(a0); set("enabled " + a0, false); }
		@Override public boolean glIsEnabled(final int a0) { return Boolean.TRUE.equals(this.state.get("enabled " + a0)); }
		@Override public void glBlendFunc(final int a0, final int a1) { super.glBlendFunc(a0, a1); set("blend", a0 + " " + a1); }
		@Override public void glBlendEquation(final int a0) { super.glBlendEquation(a0); set("equation", a0); }
		@Override public void glDepthMask(final boolean a0) { super.glDepthMask(a0); set("depth mask", a0); }
		@Override public void glDepthFunc(final int a0) { super.glDepthFunc(a0); set("depth", a0); }
		@Override public void glColorMask(final boolean a0, final boolean a1, final boolean a2, final boolean a3) { set("colour mask", a0 + " " + a1 + " " + a2 + " " + a3); }
		@Override public void glCullFace(final int a0) { set("cull", a0); }
		@Override public void glPolygonOffset(final float a0, final float a1) { set("offset", a0 + " " + a1); }
		@Override public void glViewport(final int a0, final int a1, final int a2, final int a3) { set("viewport", a0 + " " + a1 + " " + a2 + " " + a3); }
		@Override public void glScissor(final int a0, final int a1, final int a2, final int a3) { set("scissor", a0 + " " + a1 + " " + a2 + " " + a3); }
		@Override public void glFramebufferRenderbuffer(final int a0, final int a1, final int a2, final int a3) { attach(a1, a3); }
		@Override public void glClear(final int a0) { if ((a0 & GL20.GL_DEPTH_BUFFER_BIT) != 0) { this.depths.add(this.state.get("scissor") + ": " + this.clearDepth); } if (!glIsEnabled(GL20.GL_SCISSOR_TEST)) { this.clean.add(this.drawnInto.get(this.drawTarget)); } this.calls.add("clear"); this.clears.merge(this.drawTarget, 1, Integer::sum); this.screenCleared |= (this.drawTarget == 0); }
		@Override public void glInvalidateFramebuffer(final int a0, final int a1, final IntBuffer a2) {
			assertEquals(1, a2.remaining());
			assertEquals(GL20.GL_DEPTH_ATTACHMENT, a2.get(a2.position()));
			this.givenUp.add(this.drawTarget);
		}
		@Override public void glBindFramebuffer(final int a0, final int a1) {
			use(a1);
			this.calls.add("target");
			if (a0 != GL30.GL_READ_FRAMEBUFFER) {
				this.leftTheScreen += this.screenCleared && (a1 != 0) ? 1 : 0;
				this.drawTarget = a1;
			}
			if (a0 != GL30.GL_DRAW_FRAMEBUFFER) {
				this.readTarget = a1;
			}
		}
		@Override public void glFramebufferTexture2D(final int a0, final int a1, final int a2, final int a3, final int a4) {
			attach(a1, a3);
			this.attached.computeIfAbsent(this.drawTarget, key -> new HashSet<>()).add(a3);
		}
		@Override public void glBlitFramebuffer(final int a0, final int a1, final int a2, final int a3, final int a4, final int a5, final int a6, final int a7, final int a8, final int a9) {
			this.calls.add("blit");
			drawOver();
			if (this.readTarget == this.drawTarget) {
				fault("copies onto itself");
			}
			// the clip of the world would cut the copy off
			if (glIsEnabled(GL20.GL_SCISSOR_TEST)) {
				fault("copies within the clip");
			}
		}
		@Override public void glCopyTexImage2D(final int a0, final int a1, final int a2, final int a3, final int a4, final int a5, final int a6, final int a7) {
			this.calls.add("copy");
			size(this.bound.get(this.unit + " " + a0), a2, a5, a6);
		}
		@Override public void glCopyTexSubImage2D(final int a0, final int a1, final int a2, final int a3, final int a4, final int a5, final int a6, final int a7) { this.calls.add("copy"); }
		@Override public int glGenTexture() { return make("texture", super.glGenTexture()); }
		@Override public int glGenBuffer() { return make("buffer", super.glGenBuffer()); }
		@Override public int glGenFramebuffer() { return make("target", super.glGenFramebuffer()); }
		@Override public int glGenRenderbuffer() { return make("render buffer", super.glGenTexture()); }
		@Override public void glDeleteTexture(final int a0) {
			delete(a0);
			// GL takes it off the units of its context
			this.bound.values().removeIf(texture -> texture == a0);
		}
		@Override public void glDeleteBuffer(final int a0) { delete(a0); }
		@Override public void glDeleteFramebuffer(final int a0) {
			if ((a0 == this.drawTarget) || (a0 == this.readTarget)) {
				this.drawTarget = 0;
				this.readTarget = 0;
			}
			delete(a0);
		}
		@Override public void glDeleteRenderbuffer(final int a0) { delete(a0); }
		@Override public int glGetError() { return 0; }
		@Override public void glGetIntegerv(final int a0, final IntBuffer a1) {
			super.glGetIntegerv(a0, a1);
			if (a0 == GL20.GL_MAX_TEXTURE_IMAGE_UNITS) {
				a1.put(0, units());
			}
			else if (a0 == GL20.GL_MAX_COMBINED_TEXTURE_IMAGE_UNITS) {
				a1.put(0, units() * 2);
			}
			else if (a0 == GL20.GL_ACTIVE_TEXTURE) {
				a1.put(0, GL20.GL_TEXTURE0 + this.unit);
			}
			else if (a0 == 0x8CA6) {
				a1.put(0, this.drawTarget);
			}
			else if (a0 == 0x8CAA) {
				a1.put(0, this.readTarget);
			}
		}

		/** What the interface finds after the world; the depth mask, the unit and the viewport it sets itself. */
		private String left() {
			return this.state.toString().replaceAll("(depth mask|viewport)=[^,}]+", "") + " " + this.drawTarget + " " + this.readTarget + " " + vertexArrays();
		}

		private void forget() {
			this.world = new ArrayList<>();
			this.features = 0;
			this.grass = 0;
			this.soft = 0;
			this.changesOfTarget = 0;
			this.screenCleared = false;
			this.leftTheScreen = 0;
			this.pointShaded = false;
			this.waves = false;
			this.calls.clear();
			this.clears.clear();
			this.clean.clear();
			this.drawsOn.clear();
		}
	}

	@Override
	NoDrawing driver() {
		this.screen = new Screen();
		WorldFrameStateTest.counted = this.screen;
		this.rig.hd = true;
		return this.screen;
	}

	@Override
	Terrain ground() throws Exception {
		this.rig.map = this.map;
		return this.rig.ground();
	}

	@Override
	MdxModel build(final MdlxModel file) throws Exception {
		this.rig.map = this.map;
		if ((this.kinds++ % 5) == 1) {
			assertTrue(PkbEffectsOfAllKinds.add(file) >= 6);
			assertEquals(2, file.particleEmitters2.stream().filter(emitter -> emitter.softness == 20).count());
			assertEquals(2, file.particleEmitters2.stream().filter(emitter -> emitter.softness != 0).count());
			trail(file);
		}
		return this.rig.build(file);
	}

	private static void trail(final MdlxModel file) {
		final MdlxLayer layer = new MdlxLayer();
		layer.setFilterMode(MdlxLayer.FilterMode.BLEND);
		layer.setTextureId(0);
		final MdlxMaterial trace = new MdlxMaterial();
		trace.getLayers().add(layer);
		final MdlxRibbonEmitter trail = new MdlxRibbonEmitter();
		trail.setName("Trail");
		trail.setObjectId(file.getPivotPoints().size());
		trail.setHeightAbove(20);
		trail.setAlpha(1);
		trail.setLifeSpan(0.5f);
		trail.setEmissionRate(60);
		trail.setRows(1);
		trail.setColumns(1);
		trail.setMaterialId(file.getMaterials().size());
		file.getMaterials().add(trace);
		file.getRibbonEmitters().add(trail);
		file.getPivotPoints().add(new float[3]);
	}

	/** The kinds of Reforged effects, each with living particles, are among what is compared. */
	private void assertEffectsAreDrawn() {
		assertTrue(this.screen.trails);
		assertEquals(18, this.screen.world.stream().filter(draw -> draw.startsWith("glDrawArrays 4 0 24")).count(),
				"bands through five points");
		final Set<String> blends = new HashSet<>();
		for (final String draw : this.screen.world) {
			if (draw.startsWith("glDrawArraysInstanced")) {
				blends.add(draw.replaceAll(".*blend=([0-9 ]+).*", "$1"));
			}
		}
		assertTrue(blends.contains(GL20.GL_SRC_ALPHA + " " + GL20.GL_ONE), blends.toString());
		assertTrue(blends.contains(GL20.GL_SRC_ALPHA + " " + GL20.GL_ONE_MINUS_SRC_ALPHA), blends.toString());
	}

	@BeforeEach
	void noteTheLamps() {
		this.lampsBefore = GameOptions.get().isPointShadows();
	}

	@AfterEach
	void allOff() {
		GameOptions.get().setShadowQuality(3);
		GameOptions.get().setPointShadows(this.lampsBefore);
		choose(0);
	}

	/** The options, with what the ground and the water then need made at once, as behind the loading screen. */
	private void choose(final int on) {
		chooseInPlay(on);
		this.map.prepareGroundDetail();
	}

	private void chooseInPlay(final int on) {
		final GameOptions options = GameOptions.get();
		options.setHdWaterDetail((on & DETAIL) != 0);
		options.setGroundGrass((on & GRASS) != 0);
		options.setAmbientOcclusion((on & OCCLUSION) != 0);
		options.setDepthOfField((on & FOCUS) != 0);
		options.setEdgeSmoothing((on & EDGES) != 0);
		this.map.scriptUiState.setCameraFocalDistance(1000);
		this.map.scriptUiState.setDepthOfFieldScale(500);
		this.map.scriptUiState.setMinShadowPointLights((on & POINT_SHADOWS) != 0 ? 4 : 0);
	}

	private void aLitWorld() {
		final LayeredDataSource data = TestObjects.allocate(LayeredDataSource.class);
		TestObjects.set(data, "graphics", GraphicsSet.REFORGED);
		TestObjects.set(this.map, "gameDataSource", data);
		final Terrain terrain = this.map.terrain;
		TestObjects.set(terrain, "groundTileIds",
				new ArrayList<>(Collections.singletonList(War3ID.fromString("Lgrs").getValue())));
		final GroundTexture grass = TestObjects.allocate(GroundTexture.class);
		TestObjects.set(terrain, "groundTextures", new ArrayList<>(Collections.singletonList(grass)));
		TestObjects.set(terrain, "shaderMapBoundsRectangle", new Rectangle(-4096, -4096, 8192, 8192));
		final int[] water = new int[16];
		TestObjects.set(terrain, "waterSettings", water);
		try {
			final java.lang.reflect.Constructor<?> waves = Class
					.forName(Terrain.class.getPackage().getName() + ".WaterDetail").getDeclaredConstructor();
			waves.setAccessible(true);
			TestObjects.set(terrain, "waterDetail", waves.newInstance());
		}
		catch (final ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
		this.map.setRenderScale(1f);
		this.map.setHdrWanted(false);
		frame();
		this.rig.paint();
		final DynamicShadowManager shadows = this.map.getDynamicShadowManager();
		shadows.setModelShadows(true);
		shadows.setReceiveShadows(true);
		int banded = 0;
		for (final ModelInstance instance : this.map.worldScene.instances) {
			((MdxComplexInstance) instance).groundShadow = true;
			if ((((MdxModel) instance.model).particleEmitters2.size() > 5) && (banded++ < 6)) {
				for (final RibbonBand.Blend blend : RibbonBand.Blend.values()) {
					final RibbonBand band = new RibbonBand(8, null, blend, false, false);
					for (int i = 0; i < 5; i++) {
						band.add(i * 20, i * i * 10, 100, 10, 1, 1, 1, 0.5f, i);
					}
					((MdxComplexInstance) instance).addBand(band);
				}
			}
		}
		final W3xSceneWorldLightManager lights = (W3xSceneWorldLightManager) this.map.worldScene.getLightManager();
		// the map's script asks for them in place of the player
		TestObjects.set(TestObjects.get(lights, "pointShadows"), "option", 0);
		for (int i = 0; i < 5; i++) {
			lights.lights.add(PointShadowManagerTest.lamp(i * 100));
		}
		for (int i = 0; i < 12; i++) {
			frame();
		}
	}

	/** What the loading screen does with the programs. */
	private void prepare(final boolean savedGame) {
		final LayeredDataSource data = TestObjects.allocate(LayeredDataSource.class);
		TestObjects.set(data, "graphics", GraphicsSet.REFORGED);
		TestObjects.set(this.map, "gameDataSource", data);
		final DynamicShadowManager shadows = this.map.getDynamicShadowManager();
		shadows.setModelShadows(true);
		shadows.setReceiveShadows(true);
		GameOptions.get().setReforgedParticles(true);
		if (savedGame) {
			TestObjects.set(this.map, "deferredTextureLoads", new TextureLoadQueue(null, 0, 0));
			while (!this.map.prepareSavedGameModelsNext()) {
			}
		}
		else {
			this.map.prepareFirstFrameNext();
		}
		this.map.prepareWorldPicture();
	}

	/** The uniform of each program that draws with this word in it. */
	private Set<String> given(final String word, final String uniform) {
		final Set<String> values = new TreeSet<>();
		int programs = 0;
		for (final Map.Entry<Integer, String> program : this.screen.linked.entrySet()) {
			if (Pattern.compile(word).matcher(program.getValue()).find()
					&& this.screen.fours.containsKey(program.getKey() + " " + uniform)) {
				programs++;
				values.add(this.screen.fours.get(program.getKey() + " " + uniform));
			}
		}
		assertTrue(programs > 0, word);
		return values;
	}

	@Test
	void theFogLiesBeforeShadowsAndDarkCorners() {
		aLitWorld();
		choose(OCCLUSION | POINT_SHADOWS);
		as(1);
		frame();
		final FogSettings fog = this.map.worldScene.fogSettings;
		fog.style = FogStyle.LINEAR;
		fog.start = 1000;
		fog.end = 3000;
		fog.maxOpacity = 0.75f;
		frame();
		for (final String laidOver : new String[] { "SAME_SURFACE", "u_heightOrigin[^$]*u_fogParams" }) {
			assertEquals(Collections.singleton("1.0 1000.0 3000.0 0.0"), given(laidOver, "u_fogParams"), laidOver);
			assertEquals(Collections.singleton("1.0 1.0 1.0 0.75"), given(laidOver, "u_fogColor"), laidOver);
		}
		for (int i = 0; i < 40; i++) {
			frame();
		}
		drawnShadows();
		assertEquals("0 0 0", drawnShadows());
		fog.end = 2000;
		assertEquals("1 0 0", drawnShadows(), "in the fog as it is now");
	}

	@Test
	void theSkyLeavesWhatTheConsoleCoversUndrawn() {
		aLitWorld();
		this.map.skyScene = this.map.addSimpleScene(this.map.worldScene.getLightManager());
		this.map.skyInstance = (MdxComplexInstance) this.map.worldScene.instances.get(0);
		this.map.worldScene.covered.set(100, 0, 400, 90);
		this.screen.depths.clear();
		MapViewerUpdate.renderSky(this.map);
		final List<String> depths = this.screen.depths;
		assertEquals(4, depths.size(), depths.toString());
		for (int i = 0; i < 4; i += 2) {
			assertTrue(depths.get(i).endsWith(": 1.0"), depths.toString());
			assertEquals("100 0 400 90: 0.0", depths.get(i + 1));
		}
	}

	@Test
	void noTargetIsFetchedOnlyToBeDrawnOver() {
		aLitWorld();
		for (final int on : new int[] { 0, OCCLUSION, FOCUS, POINT_SHADOWS, OCCLUSION | FOCUS | EDGES | POINT_SHADOWS }) {
			choose(on);
			for (int kind = 0; kind < 4; kind++) {
				as(kind);
				frame();
				this.screen.forget();
				this.screen.faults.clear();
				frame();
				assertEquals(Collections.emptySet(), new HashSet<>(this.screen.faults), "kind " + kind + " with " + named(on));
			}
		}
	}

	@Test
	void noFrameOfANewGameWaitsForAProgram() {
		assertNoFrameWaitsForAProgram(false);
	}

	@Test
	void noFrameOfASavedGameWaitsForAProgram() {
		assertNoFrameWaitsForAProgram(true);
	}

	/** Every combination starts without a program made before it. */
	@Test
	void noFrameWaitsForAProgramWhateverIsSwitchedOn() throws Exception {
		aLitWorld();
		int next = 0;
		for (final int every : combinations(new Random(1))) {
			// no build offers the grass yet
			final int on = GameOptions.availableGroundGrass() ? every : every & ~GRASS;
			for (int kind = all() ? 0 : next++ & 3, last = all() ? 3 : kind; kind <= last; kind++) {
				final String with = "kind " + kind + " with " + named(on);
				loseTheContext(null);
				forgetPreparedPrograms();
				this.map.setSharpen((on & 1) / 2f);
				as(kind);
				choose(on);
				prepare(false);
				this.screen.links.clear();
				draw();
				assertEquals(Collections.emptyList(), this.screen.links, with);
				// and those that are switched on in the game
				choose(~on & ~GRASS);
				this.map.graphicsOptionsChanged();
				this.screen.links.clear();
				draw();
				assertEquals(Collections.emptyList(), this.screen.links, "all but those, " + with);
			}
		}
	}

	private void forgetPreparedPrograms() {
		this.map.webGL.shaderPrograms.clear();
		final MdxHandler.Shaders shaders = ((MdxHandler) TestObjects.get(this.map, "mdxHandler")).shaders;
		for (final String kind : new String[] { "instanced", "parts", "pointShadows" }) {
			Arrays.fill((Object[]) TestObjects.get(shaders, kind), null);
		}
		shaders.receiveComplex = null;
		shaders.receiveExtended = null;
		shaders.receiveHd = null;
		shaders.receiveGroundHd = null;
	}

	/** The world is drawn smaller all at once then. */
	@Test
	void theFirstPictureOfAHotDeviceDoesNotWaitForAProgram() {
		GameOptions.get().setHeatRelief(true);
		try {
			for (final boolean hdr : new boolean[] { false, true }) {
				this.map.setSharpen(0.5f);
				this.map.setRenderScale(1f);
				this.map.setHdrWanted(hdr);
				prepare(false);
				aLitWorld();
				this.map.setHdrWanted(hdr);
				draw();
				this.screen.links.clear();
				this.map.setRenderScale(0.85f);
				draw();
				assertEquals(Collections.emptyList(), this.screen.links);
			}
		}
		finally {
			GameOptions.get().setHeatRelief(false);
		}
	}

	private void assertNoFrameWaitsForAProgram(final boolean savedGame) {
		prepare(savedGame);
		this.screen.links.clear();
		// first without a unit or a tree that casts a shadow in view, then with them
		aLitWorld();
		draw();
		assertEffectsAreDrawn();
		assertEquals(Collections.emptyList(), this.screen.links);
	}

	/** Leaving the picture and coming back for the depth cost more than all else of the particles. */
	@Test
	void softParticlesAreDrawnWithoutLeavingThePicture() {
		aLitWorld();
		for (final float scale : new float[] { 1, 0.5f }) {
			this.map.setRenderScale(scale);
			for (final int on : new int[] { OCCLUSION, FOCUS, OCCLUSION | FOCUS }) {
				choose(on);
				draw();
				draw();
				assertTrue(this.screen.soft > 100, named(on));
				assertEquals(0, this.screen.changesOfTarget, named(on));
				assertEquals(1, Collections.frequency(this.screen.calls, "copy"), named(on));
			}
		}
		assertEquals(Collections.emptySet(), this.screen.faults);
	}

	/** What leaves its depth between them is seen by those after it, by new copies or, if it goes on so, in the picture. */
	@Test
	void softParticlesFadeByWhatWasDrawnJustBeforeThem() {
		aLitWorld();
		choose(FOCUS);
		draw();
		final RenderScaler scaler = (RenderScaler) TestObjects.get(this.map, "renderScaler");
		final SceneDepth depth = (SceneDepth) TestObjects.get(scaler, "sceneDepth");
		final int kept = (int) TestObjects.get(scaler, "depthBuffer");
		final int picture = (int) TestObjects.get(scaler, "framebuffer");
		final int withoutDepth = (int) TestObjects.get(scaler, "colorFramebuffer");
		this.screen.glBindFramebuffer(GL20.GL_FRAMEBUFFER, picture);
		TestObjects.set(scaler, "active", true);
		scaler.sceneDepth(this.map.worldScene.camera);
		this.map.webGL.useShaderProgram(depth.getProgram());
		this.screen.forget();
		for (int i = 0; i < 6; i++) {
			for (int j = 0; j < 2; j++) {
				depth.read(this.screen, 0, 0, 0, 0, 20);
				final boolean copied = i < 4;
				assertEquals(copied ? picture : withoutDepth, this.screen.drawTarget);
				assertEquals(!copied, this.screen.bound.get("1 " + GL20.GL_TEXTURE_2D) == kept);
				assertEquals(Math.min(i + 1, 4), Collections.frequency(this.screen.calls, "copy"));
				depth.endReading(this.screen);
				assertEquals(picture, this.screen.drawTarget);
				assertTrue(this.screen.glIsEnabled(GL20.GL_DEPTH_TEST));
			}
			depth.depthDrawn();
		}
	}

	private List<String> draw() {
		this.screen.forget();
		this.map.frame++;
		this.map.render();
		return this.screen.world;
	}

	private static String different(final List<String> expected, final List<String> actual) {
		for (int i = 0; i < Math.min(expected.size(), actual.size()); i++) {
			if (!expected.get(i).equals(actual.get(i))) {
				return "draw " + i + "\n" + expected.get(i) + "\n" + actual.get(i);
			}
		}
		return expected.size() == actual.size() ? "" : expected.size() + " and " + actual.size();
	}

	/** The soft particles are drawn with the depth where that is kept, together and so not in the order of the others. */
	private String differentWith(final int on, final List<String> before) {
		final List<String> now = draw();
		final boolean fading = (on & (OCCLUSION | FOCUS)) != 0;
		assertEquals(fading, this.screen.soft > 0, named(on));
		if (!fading) {
			return different(before, now);
		}
		final List<String> expected = new ArrayList<>(before);
		final List<String> actual = new ArrayList<>(now);
		Collections.sort(expected);
		Collections.sort(actual);
		return different(expected, actual);
	}

	private static String named(final int on) {
		return Integer.toBinaryString(on | (1 << SWITCHES)).substring(1);
	}

	/** A phone's chip puts a target away when it goes to another one, and fetches it when it comes back. */
	@Test
	void theScreenIsDrawnInOneGo() {
		aLitWorld();
		for (final float scale : new float[] { 1, 0.75f }) {
			this.map.setRenderScale(scale);
			for (int on = 0; on < (1 << SWITCHES); on++) {
				choose(on);
				draw();
				assertTrue(this.screen.screenCleared, named(on));
				assertEquals(0, this.screen.leftTheScreen, named(on));
			}
		}
		assertEquals(Collections.emptySet(), this.screen.faults);
	}

	/** As of a map that was left in the middle of its picture, whose target then held the ground and the shadows of this one. */
	@Test
	void thePictureAnotherMapDidNotEndIsNotDrawnInto() {
		aLitWorld();
		choose(0);
		for (final float scale : new float[] { 1, 0.75f }) {
			assertTrue(new RenderScaler().begin(800, 600, 0.5f));
			this.map.setRenderScale(scale);
			this.screen.forget();
			draw();
			assertEquals(0, RenderScaler.currentTarget());
		}
		assertEquals(Collections.emptySet(), this.screen.faults);
	}

	/** What is behind what is known only while the world is drawn: a phone's chip need not write it to the memory. */
	@Test
	void aPhoneDoesNotKeepTheDepthOfTheWorld() {
		aLitWorld();
		final Graphics before = Gdx.graphics;
		try {
			for (final boolean phone : new boolean[] { false, true }) {
				Gdx.graphics = phone ? phone(before, true) : before;
				for (final float scale : new float[] { 1, 0.75f }) {
					this.map.setRenderScale(scale);
					for (final int on : new int[] { 0, OCCLUSION, FOCUS, (1 << SWITCHES) - 1 }) {
						choose(on);
						draw();
						this.screen.givenUp.clear();
						draw();
						final int world = (int) TestObjects.get(TestObjects.get(this.map, "renderScaler"), "framebuffer");
						assertEquals(phone && (world != 0) ? Collections.singletonList(world) : Collections.emptyList(),
								this.screen.givenUp, named(on) + " at " + scale);
						assertEquals((scale < 1) || ((on & (OCCLUSION | FOCUS)) != 0), world != 0);
					}
				}
			}
		}
		finally {
			Gdx.graphics = before;
		}
		assertEquals(Collections.emptySet(), this.screen.faults);
	}

	/** The targets of the mask on the ground, the map the models read and the cubes of the lamps. */
	private int[] shadowTargets() {
		final DynamicShadowManager shadows = this.map.getDynamicShadowManager();
		return new int[] { (int) TestObjects.get(shadows, "maskFramebuffer"),
				(int) TestObjects.get(shadows, "receiveFramebuffer"), (int) TestObjects
						.get(TestObjects.get(this.map.worldScene.getLightManager(), "pointShadows"), "framebuffer") };
	}

	private int clearedFaces() {
		draw();
		return this.screen.clears.getOrDefault(shadowTargets()[2], 0);
	}

	/** The pictures of shadows that are drawn in a frame: the mask, the map and the faces of the cubes. */
	private String drawnShadows() {
		draw();
		final int[] targets = shadowTargets();
		final StringBuilder drawn = new StringBuilder();
		for (final int target : targets) {
			final int clears = this.screen.clears.getOrDefault(target, 0);
			assertEquals(clears > 0, this.screen.drawsOn.getOrDefault(target, 0) > 0);
			drawn.append(clears).append(' ');
		}
		return drawn.toString().trim();
	}

	@Test
	void aPausedGameKeepsItsShadows() {
		aLitWorld();
		choose(POINT_SHADOWS);
		for (int i = 0; i < 40; i++) {
			frame();
		}
		this.map.setGamePaused(War3MapViewer.PauseSource.PLAYER, true);
		for (int i = 0; i < 3; i++) {
			this.map.update();
			draw();
		}
		for (int i = 0; i < 300; i++) {
			this.map.update();
			assertEquals("0 0 0", drawnShadows());
		}
		this.map.setGamePaused(War3MapViewer.PauseSource.PLAYER, false);
		// nothing has moved yet in the first one
		frame();
		for (int i = 0; i < 3; i++) {
			this.screen.forget();
			frame();
			final int[] targets = shadowTargets();
			assertEquals(1, this.screen.clears.get(targets[0]));
			assertEquals(1, this.screen.clears.get(targets[1]));
			assertTrue(this.screen.clears.get(targets[2]) > 0);
		}
	}

	@Test
	void shadowsAreKeptWhileNothingMoves() {
		aLitWorld();
		choose(POINT_SHADOWS);
		for (int i = 0; i < 40; i++) {
			frame();
		}
		final String all = drawnShadows();
		assertTrue(all.matches("1 1 [1-9]\\d*"), all);
		drawnShadows();
		for (int i = 0; i < 5; i++) {
			assertEquals("0 0 0", drawnShadows());
		}
		final List<ModelInstance> casters = new ArrayList<>(this.map.getDynamicShadowManager().getDrawnCasters());
		final MdxComplexInstance caster = (MdxComplexInstance) casters.get(casters.size() - 1);
		// a part of it fades away, on the first picture of which what else it looks like is taken down as well
		for (final float[] color : caster.geosetColors) {
			color[3] = 0;
		}
		assertTrue(drawnShadows().startsWith("1 1 "));
		assertEquals("0 0 0", drawnShadows());
		// the rig has no ground to change
		TestObjects.set(this.map.terrain, "heightsVersion", 1);
		assertEquals("1 0 0", drawnShadows());
		drawnShadows();
		assertEquals("0 0 0", drawnShadows());
		((MdxComplexInstance) casters.get(0)).updateBoneTexture();
		assertEquals("0 0 0", drawnShadows(), "posed as it was");
		this.map.getDynamicShadowManager().getSunDirection().x += 0.1f;
		assertEquals("1 1 0", drawnShadows());
		drawnShadows();
		assertEquals("0 0 0", drawnShadows());
		// the pictures are other ones
		choose(0);
		draw();
		choose(POINT_SHADOWS);
		final int faces = Integer.parseInt(drawnShadows().replace("0 0 ", ""));
		assertTrue((faces > Integer.parseInt(all.replace("1 1 ", ""))) && (faces <= 24), faces + " faces");
		this.map.worldScene.camera.viewport(new Rectangle(0, 0, 640, 480));
		assertTrue(drawnShadows().startsWith("1 "));
		assertEquals(Collections.emptySet(), this.screen.faults);
	}

	/** Above a lamp there is mostly nothing: that face of its cube stays as it was cleared until something comes there. */
	@Test
	void aFaceOfALampThatNothingStandsBeforeIsClearedOnce() {
		aLitWorld();
		choose(POINT_SHADOWS);
		// until units walk by the lamps
		for (int i = 0; i < 40; i++) {
			frame();
		}
		final int filled = clearedFaces();
		assertTrue((filled > 0) && (filled < 24), filled + " faces");
		final List<ModelInstance> instances = this.map.worldScene.instances;
		for (final ModelInstance instance : instances) {
			instance.worldLocation.z += 100000;
		}
		assertEquals(filled, clearedFaces(), "what stood there is taken off");
		assertEquals(0, clearedFaces());
		for (final ModelInstance instance : instances) {
			instance.worldLocation.z -= 100000;
		}
		assertEquals(filled, clearedFaces());
		assertEquals(Collections.emptySet(), this.screen.faults);
	}

	/** The draws of the features are those of each that is on, so that none is left out unseen. */
	private int featuresOf(final int on, final int before) {
		return before + ((on & OCCLUSION) != 0 ? 2 : 0) + ((on & FOCUS) != 0 ? 1 : 0)
				+ ((on & EDGES) != 0 ? 1 : 0);
	}

	private void as(final int kind) {
		this.map.setRenderScale((kind & 1) != 0 ? 0.5f : 1f);
		this.map.setHdrWanted((kind & 2) != 0);
	}

	private static boolean all() {
		return "all".equals(System.getenv("BEHAVIOR_CASES"));
	}

	/**
	 * Through all combinations one switch at a time, and by chance; else each switch alone and each one missing, and a few
	 * by chance.
	 */
	private static int[] combinations(final Random random) {
		final int every = 1 << SWITCHES;
		final int[] steps = new int[all() ? 3 * every : (2 * SWITCHES) + 13];
		for (int step = 0; step < steps.length; step++) {
			if (all() && (step < every)) {
				steps[step] = step ^ (step >> 1);
			}
			else if (!all() && (step < (2 * SWITCHES))) {
				steps[step] = (step & 1) == 0 ? 1 << (step >> 1) : (every - 1) ^ (1 << (step >> 1));
			}
			else {
				steps[step] = !all() && (step == (2 * SWITCHES)) ? every - 1 : random.nextInt(every);
			}
		}
		return steps;
	}

	/** What the grass and the water need is made a little in each frame, and the rest of the picture is drawn meanwhile. */
	@Test
	void grassAndWaterSwitchedOnInPlayComeBitByBit() {
		aLitWorld();
		as(0);
		choose(0);
		draw();
		final List<String> before = draw();
		chooseInPlay(DETAIL | GRASS);
		assertEquals("", different(before, draw()), "the first frame");
		assertEquals(0, this.screen.grass);
		int frames = 1;
		while (!this.screen.waves) {
			assertEquals("", different(before, draw()), "frame " + frames);
			assertTrue(frames++ < 60, "it takes a second at most");
		}
		assertTrue(frames > 5, "all in frame " + frames);
		assertTrue(this.screen.grass > 0);
		assertEquals(Collections.emptySet(), this.screen.faults);
	}

	/** At the full size, below it and with half floats. */
	@Test
	void theWorldIsDrawnTheSameWhateverIsSwitchedOn() {
		aLitWorld();
		for (int kind = 0; kind < 3; kind++) {
			as(kind);
			choose(0);
			draw();
			final List<String> before = draw();
			final List<String> calls = new ArrayList<>(this.screen.calls);
			final String left = this.screen.left();
			final int features = this.screen.features;
			final Map<String, Integer> alive = this.screen.kinds();
			assertTrue(before.size() > 100, before.size() + " draws");
			assertEffectsAreDrawn();
			for (final int on : combinations(new Random(kind))) {
				final String with = "kind " + kind + " with " + named(on);
				choose(on);
				for (int i = 0; i < 2; i++) {
					assertEquals("", differentWith(on, before), with);
					assertEquals(left, this.screen.left(), with);
					assertEquals(featuresOf(on, features), this.screen.features, with);
					assertEquals((on & GRASS) != 0, this.screen.grass > 0, with);
					assertEquals((on & POINT_SHADOWS) != 0, this.screen.pointShaded, with);
				}
				assertEquals(Collections.emptySet(), this.screen.faults, with);
			}
			choose(0);
			draw();
			draw();
			assertEquals(calls, this.screen.calls);
			assertEquals(alive, this.screen.kinds());
		}
	}

	@Test
	void theTargetsFollowTheSizeOfTheWindowWhateverIsSwitchedOn() {
		aLitWorld();
		for (int kind = 0; kind < 3; kind++) {
			as(kind);
			for (final int on : all()
					? new int[] { (1 << SWITCHES) - 1, OCCLUSION, FOCUS | EDGES, POINT_SHADOWS | GRASS }
					: new int[] { (1 << SWITCHES) - 1 }) {
				Map<String, Integer> alive = null;
				for (final int size : new int[] { 800, 1000, 1400, 800 }) {
					this.map.worldScene.camera.viewport(new Rectangle(0, 0, size, size - 200));
					choose(0);
					draw();
					final List<String> before = draw();
					choose(on);
					draw();
					final int next = size + 50;
					this.map.worldScene.camera.viewport(new Rectangle(0, 0, next, next - 200));
					draw();
					this.map.worldScene.camera.viewport(new Rectangle(0, 0, size, size - 200));
					assertEquals("", differentWith(on, before), "kind " + kind + " with " + named(on));
					if (alive != null) {
						assertEquals(alive, this.screen.kinds());
					}
					alive = this.screen.kinds();
				}
				assertEquals(Collections.emptySet(), this.screen.faults, "kind " + kind + " with " + named(on));
			}
		}
	}

	/** A phone does not go back and forth between two targets for the depth: it fades them where its chip reads it. */
	@Test
	void aPhoneFadesParticlesOnlyIfItsChipReadsTheDepth() {
		aLitWorld();
		final Graphics before = Gdx.graphics;
		try {
			for (final boolean reads : new boolean[] { false, true }) {
				TestObjects.set(this.map, "renderScaler", new RenderScaler());
				Gdx.graphics = phone(before, reads);
				List<String> plain = null;
				for (final int on : new int[] { 0, FOCUS, 0 }) {
					choose(on);
					draw();
					final List<String> world = new ArrayList<>(draw());
					assertEquals(reads, this.screen.soft > 0);
					Collections.sort(world);
					assertEquals("", plain == null ? "" : different(plain, world));
					plain = world;
					if (on == 0) {
						assertEquals(0, this.screen.changesOfTarget);
					}
				}
			}
		}
		finally {
			Gdx.graphics = before;
		}
		assertEquals(Collections.emptySet(), this.screen.faults);
	}

	/** With the measure of the graphics card's time on, which draws the see-through things in stretches. */
	@Test
	void theMeasuredWorldIsDrawnTheSame() {
		aLitWorld();
		for (final int on : new int[] { 0, OCCLUSION, FOCUS, (1 << SWITCHES) - 1 }) {
			choose(on);
			draw();
			final List<String> before = new ArrayList<>(draw());
			final String left = this.screen.left();
			assertEquals((on & (OCCLUSION | FOCUS)) != 0, this.screen.soft > 0, named(on));
			for (final int turns : new int[] { Integer.MAX_VALUE, 1 }) {
				this.map.measureGpu(new GpuTimeLog(this.map, null, line -> { }));
				TestObjects.set(this.map.gpuTimes, "mostTurns", turns);
				for (int i = 0; i < 2; i++) {
					assertEquals("", different(before, draw()), named(on));
					assertEquals(left, this.screen.left(), named(on));
				}
				this.map.gpuTimes = null;
			}
		}
		assertEquals(Collections.emptySet(), this.screen.faults);
	}

	private static Graphics phone(final Graphics as, final boolean reads) {
		final GLVersion version = new GLVersion(Application.ApplicationType.Android, "OpenGL ES 3.0", "", "");
		return (Graphics) Proxy.newProxyInstance(Graphics.class.getClassLoader(), new Class<?>[] { Graphics.class },
				(proxy, method, args) -> method.getName().equals("getGLVersion") ? version
						: method.getName().equals("supportsExtension")
								? reads && args[0].equals("GL_ARM_shader_framebuffer_fetch_depth_stencil")
								: method.invoke(as, args));
	}

	/** The kibibytes that all switches and the shadows keep together at the sizes and in the kinds of {@link #as}. */
	private static final int[][] KEPT_BY_ALL = { { 33970, 23395, 33970 }, { 54220, 30426, 54220 },
			{ 113924, 51157, 113924 } };

	@Test
	void whatIsSwitchedOffKeepsNoPicture() {
		aLitWorld();
		final DynamicShadowManager shadows = this.map.getDynamicShadowManager();
		final int all = (1 << SWITCHES) - 1;
		final int[][] sizes = { { 1280, 720 }, { 1920, 1080 }, { 2960, 1848 } };
		shadows.setModelShadows(false);
		final long own = bytesWith(0);
		for (int size = all() ? 0 : sizes.length - 1; size < sizes.length; size++) {
			this.map.worldScene.camera.viewport(new Rectangle(0, 0, sizes[size][0], sizes[size][1]));
			for (int kind = 0; kind < 3; kind++) {
				as(kind);
				shadows.setModelShadows(false);
				final long scene = bytesWith(0);
				for (int on = 1; on < all; on <<= 1) {
					bytesWith(on);
					assertEquals(scene, bytesWith(0), named(on));
				}
				if (kind != 2) {
					// the picture that is blurred and the one whose edges are smoothed are one
					final long copy = bytesOfScreen(sizes[size]) / (kind == 1 ? 4 : 1);
					assertEquals((bytesWith(FOCUS) + bytesWith(EDGES)) - scene - copy,
							bytesWith(FOCUS | EDGES));
				}
				bytesWith(0);
				shadows.setModelShadows(true);
				assertEquals(KEPT_BY_ALL[size][kind], (bytesWith(all) - scene) >> 10);
				final long received = this.screen.bytes();
				shadows.setReceiveShadows(false);
				assertTrue(bytesWith(all) < received);
				shadows.setReceiveShadows(true);
				shadows.setModelShadows(false);
				assertEquals(scene, bytesWith(0));
			}
			as(0);
			assertEquals(own, bytesWith(0), "the half floats and their glow");
		}
		assertEquals(Collections.emptySet(), this.screen.faults);
	}

	private long bytesWith(final int on) {
		choose(on);
		draw();
		// one picture is only shared once the other one was made
		draw();
		return this.screen.bytes();
	}

	private static long bytesOfScreen(final int[] size) {
		return 4L * size[0] * size[1];
	}

	/** One of the things a player changes in a running game, or the size of the window. */
	private void changeSomething(final Random random, final int[] now) {
		final GameOptions options = GameOptions.get();
		final int what = random.nextInt(10);
		if (what < 5) {
			now[0] ^= 1 << random.nextInt(SWITCHES);
		}
		else if (what < 8) {
			now[what - 4] = random.nextInt(what == 5 ? 4 : 3);
		}
		else {
			now[what - 4] ^= 1;
		}
		choose(now[0]);
		as(now[1]);
		options.setShadowQuality(new int[] { 0, 2, 3 }[now[2]]);
		this.map.setSharpen(now[3] / 2f);
		options.setPointShadows(now[4] != 0);
		final int size = now[5] != 0 ? 800 : 1000;
		this.map.worldScene.camera.viewport(new Rectangle(0, 0, size, size - 200));
		this.map.graphicsOptionsChanged();
	}

	/** However the options came to be what they are: the picture and what is kept for it are those of these options. */
	@Test
	void anyOrderOfAnyChangesLeavesThePictureOfTheOptions() throws Exception {
		for (int context = 0; context < 3; context++) {
			if (context == 0) {
				aLitWorld();
			}
			else {
				loseTheContext(null);
			}
			final Map<String, List<String>> pictures = new HashMap<>();
			final Map<String, String> kept = new HashMap<>();
			int programs = 0;
			int buffers = 0;
			final int steps = all() ? 400 : 40;
			Random random = null;
			int[] now = null;
			for (int step = 0; step < (3 * steps); step++) {
				if ((step % steps) == 0) {
					random = new Random(context);
					now = new int[] { 0, 0, 2, 0, 0, 0 };
					programs = this.screen.links.size();
				}
				changeSomething(random, now);
				final String options = context + " " + Arrays.toString(now);
				draw();
				draw();
				final List<String> picture = new ArrayList<>(draw());
				// one that was given back and made again has another name
				picture.replaceAll(call -> call.replaceAll("(u_receiveMap|u_pointShadow\\d)=(?!102\\b)\\d+", "$1"));
				final List<String> known = pictures.putIfAbsent(options, picture);
				assertEquals("", different(known == null ? picture : known, picture), options);
				final Map<String, Integer> kinds = this.screen.kinds();
				final int small = kinds.remove("buffer");
				final String keeps = kinds + " " + this.screen.bytes();
				assertEquals(kept.getOrDefault(options, keeps), keeps, options);
				kept.put(options, keeps);
				assertEquals(Collections.emptySet(), this.screen.faults, options);
				if (step >= steps) {
					assertEquals(programs, this.screen.links.size(), options);
				}
				if (step == ((2 * steps) - 1)) {
					buffers = small;
				}
			}
			assertEquals(buffers, this.screen.kinds().get("buffer"));
		}
	}

	@Test
	void theShadowsOnModelsAndOfLampsFollowTheOptionsAtOnce() {
		aLitWorld();
		final GameOptions options = GameOptions.get();
		for (int i = 0; i < 2; i++) {
			for (final int quality : new int[] { 3, 2 }) {
				for (final boolean lamps : new boolean[] { true, false }) {
					options.setShadowQuality(quality);
					options.setPointShadows(lamps);
					this.map.graphicsOptionsChanged();
					this.screen.links.clear();
					draw();
					draw();
					assertEquals(quality == 3, this.map.getDynamicShadowManager().isReceiving());
					assertEquals(lamps, this.screen.pointShaded);
					assertEquals(Collections.emptyList(), this.screen.links, quality + " " + lamps);
				}
			}
		}
		assertEquals(Collections.emptySet(), this.screen.faults);
	}

	/** What the rig names itself is not made by anyone. */
	private Set<String> faultsOfTheGame() {
		final Set<String> faults = new TreeSet<>(this.screen.faults);
		faults.removeIf(fault -> fault.startsWith("deleted what is not there") && fault.contains("Terrain"));
		return faults;
	}

	@Test
	void theEndOfTheGameLetsGoOfWhatWasSwitchedOn() throws Exception {
		Map<String, Integer> plain = null;
		for (final int on : new int[] { 0, (1 << SWITCHES) - 1, OCCLUSION | GRASS, FOCUS | DETAIL }) {
			aLitWorld();
			choose(on);
			draw();
			draw();
			TestObjects.set(this.map, "deferredTextureLoads", new TextureLoadQueue(null, 0, 0));
			this.map.dispose();
			if (plain == null) {
				plain = this.screen.kinds();
			}
			assertEquals(plain, this.screen.kinds(), named(on));
			assertEquals(Collections.emptySet(), faultsOfTheGame());
			restore();
			this.units.clear();
			this.missiles.clear();
			aFight();
		}
	}

	@Test
	void theContextThatComesIsNotTouchedByWhatWasSwitchedOnInTheOneBefore() {
		aLitWorld();
		choose((1 << SWITCHES) - 1);
		draw();
		final Screen now = new Screen();
		Gdx.gl = now;
		Gdx.gl20 = now;
		Gdx.gl30 = now;
		TestObjects.set(this.map, "deferredTextureLoads", new TextureLoadQueue(null, 0, 0));
		this.map.dispose();
		// libGDX takes its program out of use before it deletes it
		now.calls.removeIf(call -> call.equals("program"));
		assertEquals(Collections.emptyList(), now.calls);
		assertEquals(Collections.emptySet(), now.faults);
	}

	/** The game goes on in a new context, as after Android took the one it had. */
	private void loseTheContext(final Weakness next) throws Exception {
		final Screen gone = new Screen();
		Gdx.gl = gone;
		Gdx.gl20 = gone;
		Gdx.gl30 = gone;
		TestObjects.set(this.map, "deferredTextureLoads", new TextureLoadQueue(null, 0, 0));
		this.map.dispose();
		restore();
		this.units.clear();
		this.missiles.clear();
		aFight();
		// the rig has its own way to the programs that no map can do without
		((Map<?, ?>) TestObjects.get(this.map.webGL, "shaderPrograms")).clear();
		this.screen.weakness = next;
		// as the viewer's constructor leaves them
		this.screen.glEnable(GL20.GL_SCISSOR_TEST);
		this.screen.glColorMask(true, true, true, true);
		createWater();
		((MdxHandler) TestObjects.get(this.map, "mdxHandler")).prepareInstancedShaders(this.map.webGL, true, true);
		aLitWorld();
	}

	private static List<Weakness> weaknesses() {
		final List<Weakness> all = new ArrayList<>();
		all.add(Weakness.program(OCCLUSION, "ambient occlusion", "u_unproject", true));
		all.add(Weakness.program(DETAIL, "detail of the water", "u_waves", true));
		all.add(Weakness.program(POINT_SHADOWS, "point lights", "u_pointShadowAt", true));
		all.add(Weakness.program(OCCLUSION, "ambient occlusion", "u_unproject", false));
		all.add(Weakness.program(OCCLUSION, "ambient occlusion", "u_occlusion", false));
		all.add(Weakness.program(FOCUS, "depth of field", "u_maxRadius", false));
		all.add(Weakness.program(EDGES, "smoothing of edges", "float damp", false));
		all.add(Weakness.program(GRASS, "grass", "a_corner", false));
		all.add(Weakness.program(DETAIL, "detail of the water", "u_waves", false));
		all.add(Weakness.program(POINT_SHADOWS, "point lights", "u_pointShadowAt", false));
		all.add(Weakness.program(POINT_SHADOWS, "shadows of the units", "sampler2D u_mask;", false));
		all.add(Weakness.program(POINT_SHADOWS, "models|point lights", "v_height = 0.0;", false).inLines(2));
		all.add(Weakness.program(0, "models drawn together", "#define u_boneBase a_instance\r\n", false));
		all.add(Weakness.program(0, "soft particles", "#define SOFT", false));
		all.add(Weakness.program(0, "ribbons of Reforged effects", "u_leastAlpha", false));
		all.add(Weakness.program(0, "The glow", "u_threshold", false));
		all.add(Weakness.program(0, "The glow", "u_step", false));
		all.add(Weakness.program(0, "The half float picture", "u_exposure", false));
		all.add(Weakness.program(0, "sharpening of the picture", "sharpen(at(", false));
		all.add(Weakness.program(0, "sharpening of the half float picture", "sharpen(display(", false));
		all.add(Weakness.format(0, "half float world target", GL30.GL_RGBA16F));
		all.add(Weakness.target(0, "glow", "HdrResolve"));
		all.add(Weakness.target(POINT_SHADOWS, "mask of the unit shadows", "DynamicShadowManager"));
		all.add(Weakness.units(POINT_SHADOWS, "texture units for the shadows of the point lights", 13));
		all.add(Weakness.units(DETAIL | POINT_SHADOWS, "Too few texture units", 4).inLines(2));
		all.add(Weakness.format(OCCLUSION | FOCUS, "depth texture", GL30.GL_DEPTH_COMPONENT24));
		all.add(Weakness.target(OCCLUSION, "ambient occlusion", "AmbientOcclusionPass"));
		all.add(Weakness.target(FOCUS, "depth of field", "DepthOfFieldPass"));
		all.add(Weakness.target(POINT_SHADOWS, "point lights", "PointShadowManager"));
		all.add(Weakness.format(POINT_SHADOWS, "models|point lights", GL20.GL_DEPTH_COMPONENT16).inLines(2));
		return all;
	}

	private interface Play {
		void run() throws Exception;
	}

	private static List<String> toldIn(final Play play) throws Exception {
		final ByteArrayOutputStream log = new ByteArrayOutputStream();
		final PrintStream before = System.err;
		try (PrintStream stream = new PrintStream(log, true)) {
			System.setErr(stream);
			play.run();
		}
		finally {
			System.setErr(before);
		}
		final List<String> told = new ArrayList<>();
		for (final String line : log.toString().split("\\R")) {
			if (!line.isEmpty() && !line.startsWith("Attempting to load")) {
				told.add(line);
			}
		}
		return told;
	}

	private void playWithAll(final int without, final String with, final boolean soft) {
		final int on = ((1 << SWITCHES) - 1) & ~without;
		this.map.setSharpen(0.5f);
		as(0);
		choose(0);
		draw();
		draw();
		final int targets = this.screen.kinds().getOrDefault("target", 0);
		for (int round = 0; round < (all() ? 2 : 1); round++) {
			// those with half floats, or below the full size, are the ones that have something to refuse of their own
			for (int kind = all() ? 0 : 1; kind < 4; kind++) {
				as(kind);
				choose(0);
				draw();
				final List<String> before = draw();
				final int features = this.screen.features;
				assertTrue(before.size() > 100, with);
				choose((1 << SWITCHES) - 1);
				draw();
				for (int i = 0; i < (all() ? 2 : 1); i++) {
					assertEquals("", differentWith(soft ? on : on & ~(OCCLUSION | FOCUS), before), with);
				}
				assertEquals(featuresOf(on, features), this.screen.features, with);
				assertEquals((on & GRASS) != 0, this.screen.grass > 0, with);
				assertEquals((on & POINT_SHADOWS) != 0, this.screen.pointShaded, with);
				assertEquals((on & DETAIL) != 0, this.screen.waves, with);
			}
			as(0);
			choose(0);
			draw();
			draw();
			assertEquals(targets, this.screen.kinds().getOrDefault("target", 0), with);
		}
		assertEquals(Collections.emptySet(), this.screen.faults, with);
	}

	@Test
	void aWeakDriverGoesWithoutThatFeatureAlone() throws Exception {
		aLitWorld();
		playWithAll(0, "strong", true);
		final Set<String> played = new HashSet<>();
		for (final Weakness weak : weaknesses()) {
			if (!all() && (weak.onlyLinks || !played.add(weak.told))) {
				continue;
			}
			final List<String> told = toldIn(() -> {
				loseTheContext(weak);
				playWithAll(weak.without, weak.toString(),
						!weak.told.equals("soft particles") && !weak.told.equals("models drawn together"));
			});
			// what there is no room for is not offered at all
			if (weak.units == UNITS_OF_A_PHONE) {
				assertEquals(named(weak.without), named(refused()), weak + " is greyed out in the options");
			}
			final Set<String> features = new HashSet<>();
			for (final String line : told) {
				assertTrue(line.matches(".*(" + weak.told + ").*without.*"), weak + " " + line);
				features.add(line.replaceAll(" (cannot|is) .*", ""));
			}
			assertEquals(weak.lines, told.size(), weak + " " + told);
			assertEquals(weak.lines, features.size(), weak + " " + told);
		}
		assertEquals(Collections.emptyList(), toldIn(() -> {
			loseTheContext(null);
			playWithAll(0, "strong again", true);
		}));
	}

	private static int refused() {
		final GameOptions options = GameOptions.get();
		return (options.isRefused(GameOptions.Feature.EDGE_SMOOTHING) ? EDGES : 0)
				| (options.isRefused(GameOptions.Feature.WATER_DETAIL) ? DETAIL : 0)
				| (options.isRefused(GameOptions.Feature.GROUND_GRASS) ? GRASS : 0)
				| (options.isRefused(GameOptions.Feature.AMBIENT_OCCLUSION) ? OCCLUSION : 0)
				| (options.isRefused(GameOptions.Feature.DEPTH_OF_FIELD) ? FOCUS : 0)
				| (options.isRefused(GameOptions.Feature.POINT_SHADOWS) ? POINT_SHADOWS : 0);
	}

	private void createWater() throws Exception {
		TestObjects.set(this.map.terrain, "webGL", this.map.webGL);
		final java.lang.reflect.Method create = Terrain.class.getDeclaredMethod("createWaterShader");
		create.setAccessible(true);
		create.invoke(this.map.terrain);
	}
}
