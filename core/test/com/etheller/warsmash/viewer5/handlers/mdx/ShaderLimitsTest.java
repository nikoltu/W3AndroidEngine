package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.glutils.GLVersion;
import com.etheller.warsmash.movie.MovieTexture;
import com.etheller.warsmash.parsers.fdf.frames.FadingSpriteBatch;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.Shaders;
import com.etheller.warsmash.viewer5.gl.WebGL;
import com.etheller.warsmash.viewer5.handlers.w3x.DynamicShadowManager;
import com.etheller.warsmash.viewer5.handlers.w3x.W3xShaders;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.TerrainShaders;

/** Every program as a phone gets it, against the least that OpenGL ES 3.0 asks of a graphics chip. */
class ShaderLimitsTest {
	private static final int VARYING_VECTORS = 15;
	private static final int FRAGMENT_UNIFORM_VECTORS = 224;
	private static final int VERTEX_UNIFORM_VECTORS = 256;
	private static final int ATTRIBUTES = 16;
	private static final int UNITS_PER_STAGE = 16;

	private Runnable restore;
	private final Map<Integer, Integer> kinds = new HashMap<>();
	private final Map<Integer, String> sources = new HashMap<>();
	/** The two sources of each program, by its name. */
	private final Map<String, String[]> programs = new LinkedHashMap<>();

	@BeforeEach
	void aPhone() {
		this.restore = new NoDrawing() {
			@Override
			public int glCreateShader(final int kind) {
				final int name = super.glCreateShader(kind);
				ShaderLimitsTest.this.kinds.put(name, kind);
				return name;
			}

			@Override
			public void glShaderSource(final int shader, final String source) {
				ShaderLimitsTest.this.sources.put(shader, source);
			}
		}.install();
		final Graphics graphics = Gdx.graphics;
		final GLVersion phone = new GLVersion(Application.ApplicationType.Android, "OpenGL ES 3.0", "", "");
		Gdx.graphics = (Graphics) java.lang.reflect.Proxy.newProxyInstance(Graphics.class.getClassLoader(),
				new Class<?>[] { Graphics.class },
				(proxy, method, args) -> method.getName().equals("getGLVersion") ? phone : method.invoke(graphics, args));
		collect();
	}

	@AfterEach
	void putBack() {
		this.restore.run();
	}

	/** A class that only its own package sees. */
	private static Class<?> hidden(final String name) {
		try {
			return Class.forName("com.etheller.warsmash." + name);
		}
		catch (final ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private static String text(final Class<?> owner, final String field) {
		return (String) constant(owner, field);
	}

	private static Object constant(final Class<?> owner, final String field) {
		try {
			final Field found = owner.getDeclaredField(field);
			found.setAccessible(true);
			return found.get(null);
		}
		catch (final ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private static String made(final Class<?> owner, final String method, final Integer... steps) {
		try {
			final Method found = owner.getDeclaredMethod(method, steps.length == 0 ? new Class<?>[0] : new Class<?>[] { int.class });
			found.setAccessible(true);
			return (String) found.invoke(null, (Object[]) steps);
		}
		catch (final ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private void add(final WebGL webGL, final String name, final String vertex, final String fragment) {
		this.kinds.clear();
		webGL.createShaderProgram(vertex, fragment);
		final String[] made = new String[2];
		for (final Map.Entry<Integer, Integer> shader : this.kinds.entrySet()) {
			made[shader.getValue() == GL20.GL_VERTEX_SHADER ? 0 : 1] = this.sources.get(shader.getKey());
		}
		this.programs.put(name, made);
	}

	private void addPointShaded(final WebGL webGL, final String name, final String vertex, final String fragment,
			final int lights) {
		add(webGL, name, Shaders.pointShadedVertices(vertex, lights), Shaders.pointShadedPixels(fragment, lights));
	}

	private void collect() {
		final WebGL webGL = TestObjects.allocate(WebGL.class);
		webGL.gl = Gdx.gl;
		webGL.shaderPrograms = new HashMap<>();
		final String extended = "#define EXTENDED_BONES\r\n";
		add(webGL, "complex", MdxShaders.vsComplex(), MdxShaders.fsComplex);
		add(webGL, "extended", extended + MdxShaders.vsComplex(), MdxShaders.fsComplex);
		add(webGL, "ground complex", MdxShaders.GROUND_SHADED + MdxShaders.vsComplex(),
				MdxShaders.GROUND_SHADED + MdxShaders.fsComplex);
		add(webGL, "receive complex", MdxShaders.RECEIVE_SHADOW + MdxShaders.vsComplex(),
				MdxShaders.RECEIVE_SHADOW + MdxShaders.fsComplex);
		add(webGL, "receive extended", MdxShaders.RECEIVE_SHADOW + extended + MdxShaders.vsComplex(),
				MdxShaders.RECEIVE_SHADOW + MdxShaders.fsComplex);
		add(webGL, "shadow map", MdxShaders.vsComplex(), MdxShaders.fsComplexShadowMap);
		add(webGL, "particles", MdxShaders.vsParticles(), MdxShaders.fsParticles);
		add(webGL, "ribbon bands", RibbonBandDrawer.VERTEX, RibbonBandDrawer.FRAGMENT);
		add(webGL, "soft particles", MdxShaders.SOFT + MdxShaders.vsParticles(), MdxShaders.SOFT + MdxShaders.fsParticles);
		add(webGL, "soft particles by the chip", MdxShaders.SOFT + MdxShaders.vsParticles(),
				MdxShaders.CHIP_READS_DEPTH + MdxShaders.SOFT + MdxShaders.fsParticles);
		add(webGL, "lightning", MdxShaders.vsLightning, MdxShaders.fsLightning);
		add(webGL, "hd", MdxShaders.vsHd, MdxShaders.fsHd(false, false));
		add(webGL, "hd menu", MdxShaders.vsHd, MdxShaders.fsHd(true, false));
		add(webGL, "ground hd", MdxShaders.vsHd, MdxShaders.fsHd(false, true));
		add(webGL, "receive hd", MdxShaders.vsHd, MdxShaders.fsHd(false, false, true));
		add(webGL, "receive ground hd", MdxShaders.vsHd, MdxShaders.fsHd(false, true, true));
		for (final String kind : new String[] { "", MdxShaders.RECEIVE_SHADOW }) {
			add(webGL, "many " + kind + "complex", Shaders.instanced(kind + MdxShaders.vsComplex()), kind + MdxShaders.fsComplex);
			add(webGL, "many " + kind + "extended", Shaders.instanced(kind + extended + MdxShaders.vsComplex()),
					kind + MdxShaders.fsComplex);
			add(webGL, "looks " + kind + "complex", Shaders.manyLooks(kind + MdxShaders.vsComplex()), kind + MdxShaders.fsComplex);
			add(webGL, "looks " + kind + "extended", Shaders.manyLooks(kind + extended + MdxShaders.vsComplex()),
					kind + MdxShaders.fsComplex);
			add(webGL, "many " + kind + "hd", Shaders.instanced(MdxShaders.vsHd), MdxShaders.fsHd(false, false, !kind.isEmpty()));
			add(webGL, "many " + kind + "ground hd", Shaders.instanced(MdxShaders.vsHd),
					MdxShaders.fsHd(false, true, !kind.isEmpty()));
		}
		add(webGL, "many ground complex", Shaders.instanced(MdxShaders.GROUND_SHADED + MdxShaders.vsComplex()),
				MdxShaders.GROUND_SHADED + MdxShaders.fsComplex);
		for (final String field : new String[] { "MARCH_STEPS", "FLAT", "DEPTH" }) {
			final int steps = (int) constant(MdxShadowCaster.class, field);
			for (final String kind : new String[] { "vertexGroups", "vertexSkin", "vertexRigid" }) {
				add(webGL, "caster " + kind + " " + field, made(MdxShadowCaster.class, kind, steps), text(MdxShadowCaster.class, "FRAGMENT"));
			}
		}
		add(webGL, "ground", TerrainShaders.Terrain.vert(), TerrainShaders.Terrain.frag);
		add(webGL, "holed ground", TerrainShaders.Terrain.vert(), TerrainShaders.Terrain.fragWithHoles);
		add(webGL, "cliffs", TerrainShaders.Cliffs.vert(), TerrainShaders.Cliffs.frag);
		final Class<?> grass = hidden("viewer5.handlers.w3x.environment.GrassShaders");
		add(webGL, "grass", made(grass, "vert"), made(grass, "frag"));
		add(webGL, "water", TerrainShaders.Water.vert(), TerrainShaders.Water.frag);
		add(webGL, "plain water", TerrainShaders.Water.vert(false), TerrainShaders.Water.frag(false));
		// The ground has three textures left; more than that is only for a chip that has more of them.
		for (int lights = 1; lights <= 3; lights++) {
			final String room = " with " + lights + " point shadows";
			for (int kind = 0; kind < 4; kind++) {
				final String fragment = MdxShaders.fsHd(false, (kind & 1) != 0, (kind & 2) != 0, lights);
				add(webGL, "hd " + kind + room, MdxShaders.vsHd, fragment);
				add(webGL, "many hd " + kind + room, Shaders.instanced(MdxShaders.vsHd), fragment);
			}
			addPointShaded(webGL, "ground" + room, TerrainShaders.Terrain.vert(), TerrainShaders.Terrain.frag, lights);
			addPointShaded(webGL, "holed ground" + room, TerrainShaders.Terrain.vert(),
					TerrainShaders.Terrain.fragWithHoles, lights);
			addPointShaded(webGL, "cliffs" + room, TerrainShaders.Cliffs.vert(), TerrainShaders.Cliffs.frag, lights);
			addPointShaded(webGL, "water" + room, TerrainShaders.Water.vert(), TerrainShaders.Water.frag, lights);
		}
		add(webGL, "splats", W3xShaders.UberSplat.vert(), W3xShaders.UberSplat.frag);
		add(webGL, "shadow composite", text(DynamicShadowManager.class, "COMPOSITE_VERTEX"),
				text(DynamicShadowManager.class, "COMPOSITE_FRAGMENT"));
		final String screen = text(hidden("viewer5.HdrResolve"), "VERTEX");
		add(webGL, "glow", screen, text(hidden("viewer5.HdrResolve"), "EXTRACT_FRAGMENT"));
		add(webGL, "blur", screen, text(hidden("viewer5.HdrResolve"), "BLUR_FRAGMENT"));
		add(webGL, "resolve", screen, text(hidden("viewer5.HdrResolve"), "RESOLVE_HEAD") + text(hidden("viewer5.HdrResolve"), "RESOLVE_PLAIN")
				+ text(hidden("viewer5.HdrResolve"), "RESOLVE_TAIL"));
		add(webGL, "sharpened resolve", screen, text(hidden("viewer5.HdrResolve"), "RESOLVE_HEAD")
				+ text(hidden("viewer5.HdrResolve"), "RESOLVE_SHARPENED") + text(hidden("viewer5.HdrResolve"), "RESOLVE_TAIL"));
		add(webGL, "edge smoothing", text(hidden("viewer5.EdgeSmoothPass"), "VERTEX"),
				text(hidden("viewer5.EdgeSmoothPass"), "FRAGMENT"));
		add(webGL, "ambient occlusion", text(hidden("viewer5.AmbientOcclusionPass"), "VERTEX"),
				text(hidden("viewer5.AmbientOcclusionPass"), "OCCLUSION_FRAGMENT"));
		add(webGL, "ambient occlusion laid over", text(hidden("viewer5.AmbientOcclusionPass"), "VERTEX"),
				text(hidden("viewer5.AmbientOcclusionPass"), "APPLY_FRAGMENT"));
		add(webGL, "depth of field", text(hidden("viewer5.AmbientOcclusionPass"), "VERTEX"),
				text(hidden("viewer5.DepthOfFieldPass"), "FRAGMENT"));
		add(webGL, "sharpen", text(hidden("viewer5.SharpenPass"), "VERTEX"), text(hidden("viewer5.SharpenPass"), "FRAGMENT"));
		this.programs.put("gamma", new String[] { text(hidden("GammaOverlay"), "VERTEX"), text(hidden("GammaOverlay"), "FRAGMENT") });
		this.programs.put("movie", new String[] { text(MovieTexture.class, "VERTEX_SHADER"),
				text(MovieTexture.class, "FRAGMENT_SHADER") });
		this.programs.put("interface", new String[] { text(FadingSpriteBatch.class, "VERTEX_SHADER"),
				made(FadingSpriteBatch.class, "fragmentShader") });
	}

	/** The lines that are compiled: without comments and without what the conditions leave out. */
	private static String compiled(final String source) {
		final Set<String> defined = new HashSet<>();
		defined.add("GL_ES");
		defined.add("GL_FRAGMENT_PRECISION_HIGH");
		final Deque<boolean[]> open = new ArrayDeque<>();
		final StringBuilder out = new StringBuilder();
		boolean on = true;
		for (final String raw : source.replaceAll("//[^\n]*", "").split("\n")) {
			final String line = raw.trim();
			final String[] words = line.split("[\\s()]+");
			if (line.startsWith("#if")) {
				final boolean known = defined.contains(words[words.length - 1]);
				final boolean taken = line.startsWith("#ifndef") ? !known : known;
				open.push(new boolean[] { on, taken });
				on = on && taken;
			}
			else if (line.startsWith("#elif") || line.startsWith("#else")) {
				final boolean[] state = open.peek();
				final boolean taken = !state[1] && (line.startsWith("#else") || defined.contains(words[words.length - 1]));
				state[1] |= taken;
				on = state[0] && taken;
			}
			else if (line.startsWith("#endif")) {
				on = open.pop()[0];
			}
			else if (on) {
				if (line.startsWith("#define")) {
					defined.add(words[1]);
				}
				out.append(line).append('\n');
			}
		}
		return out.toString();
	}

	private static final Pattern DECLARED = Pattern.compile(
			"(?:^|;|\\n)\\s*(?:flat )?(attribute|uniform|varying|in|out) (?:(?:COORDS|LOWP|lowp|mediump|highp) )?(\\w+) (\\w+)(?:\\[(\\d+)\\])?(?=;)");

	/** The types of what is declared that way and used, by name. */
	private static Map<String, String> used(final String code, final String... kinds) {
		final Map<String, String> found = new TreeMap<>();
		final Matcher declared = DECLARED.matcher(code);
		while (declared.find()) {
			final String name = declared.group(3);
			if (Arrays.asList(kinds).contains(declared.group(1))
					&& (code.split("\\b" + name + "\\b", -1).length > 2)) {
				found.put(name, declared.group(2) + (declared.group(4) == null ? "" : "*" + declared.group(4)));
			}
		}
		return found;
	}

	private static int size(final String type) {
		return type.endsWith("4") ? 4 : type.endsWith("3") ? 3 : type.endsWith("2") ? 2 : 1;
	}

	/** The rows of four numbers that the types take, packed as the language's appendix packs them. */
	private static int vectors(final Iterable<String> types) {
		int rows = 0;
		int threes = 0;
		int twos = 0;
		int ones = 0;
		for (final String declared : types) {
			final String[] type = declared.split("\\*");
			final int count = type.length > 1 ? Integer.parseInt(type[1]) : 1;
			if (type[0].contains("ampler")) {
				continue;
			}
			final int size = size(type[0]);
			if (type[0].startsWith("mat")) {
				rows += size * count;
			}
			else if (size == 4) {
				rows += count;
			}
			else if (size == 3) {
				threes += count;
			}
			else if (size == 2) {
				twos += count;
			}
			else {
				ones += count;
			}
		}
		rows += threes + ((twos + 1) / 2);
		final int free = threes + ((twos % 2) * 2);
		return rows + (Math.max(0, ones - free + 3) / 4);
	}

	private static int samplers(final Map<String, String> uniforms) {
		int units = 0;
		for (final String type : uniforms.values()) {
			units += type.contains("ampler") ? 1 : 0;
		}
		return units;
	}

	@Test
	void nothingAsksForMoreThanTheLeastChipHas() {
		final List<String> over = new ArrayList<>();
		this.programs.forEach((name, sources) -> {
			final String vertex = compiled(sources[0]);
			final String fragment = compiled(sources[1]);
			final List<String> varyings = new ArrayList<>(used(fragment, "varying", "in").values());
			// the place of the pixel takes a row like any other varying
			if (fragment.contains("gl_FragCoord")) {
				varyings.add("vec4");
			}
			final Map<String, String> vertexUniforms = used(vertex, "uniform");
			final Map<String, String> fragmentUniforms = used(fragment, "uniform");
			final int[] counts = { vectors(varyings), vectors(vertexUniforms.values()),
					vectors(fragmentUniforms.values()), used(vertex, "attribute", "in").size(), samplers(vertexUniforms),
					samplers(fragmentUniforms) };
			final int[] limits = { VARYING_VECTORS, VERTEX_UNIFORM_VECTORS, FRAGMENT_UNIFORM_VECTORS, ATTRIBUTES,
					UNITS_PER_STAGE, UNITS_PER_STAGE };
			for (int i = 0; i < counts.length; i++) {
				if (counts[i] > limits[i]) {
					over.add(name + ": " + counts[i] + " of " + limits[i]);
				}
			}
		});
		assertEquals(new ArrayList<>(), over);
	}

	@Test
	void whatThePixelReadsTheVertexWrites() {
		this.programs.forEach((name, sources) -> {
			final String vertex = compiled(sources[0]);
			final Map<String, String> read = used(compiled(sources[1]), "varying", "in");
			// those take the pixel's own place
			assertEquals(name.startsWith("ambient occlusion") || name.equals("depth of field"), read.isEmpty(), name);
			for (final Map.Entry<String, String> varying : read.entrySet()) {
				assertEquals(varying.getValue(), used(vertex, "varying", "out").get(varying.getKey()),
						name + " " + varying.getKey());
				assertTrue(Pattern.compile("\\b" + varying.getKey() + "(\\.\\w+|\\[\\d\\])?\\s*=[^=]").matcher(vertex).find(),
						name + " writes " + varying.getKey());
			}
		});
	}

	/** Half floats have 2048 steps over a texture, too few for a picture as wide as the screen. */
	@Test
	void placesInTexturesAreReadWithFullPrecision() {
		final List<String> coarse = new ArrayList<>();
		this.programs.forEach((name, sources) -> {
			final String fragment = compiled(sources[1]);
			if (fragment.contains("precision mediump float") && !(fragment.contains("varying COORDS vec2 v_texCoords")
					&& sources[1].contains("#define COORDS highp"))) {
				coarse.add(name);
			}
		});
		assertEquals(new ArrayList<>(), coarse);
	}

	/** Without a precision of its own a sampler is lowp in OpenGL ES, too coarse for depths, heights and tile numbers. */
	@Test
	void samplersThatHoldMoreThanColoursAreReadWithFullPrecision() {
		final Pattern sampler = Pattern.compile("uniform ([iu]?sampler(?!2D )\\w+) ");
		final Set<String> coarse = new java.util.TreeSet<>();
		final Set<String> kinds = new HashSet<>();
		this.programs.forEach((name, sources) -> {
			for (final String source : sources) {
				final String code = compiled(source);
				final Matcher declared = sampler.matcher(code);
				while (declared.find()) {
					kinds.add(declared.group(1));
					if (!code.contains("precision highp " + declared.group(1) + ";")) {
						coarse.add(name + ": " + declared.group(1));
					}
				}
			}
		});
		assertTrue(kinds.contains("samplerCube"));
		assertEquals(Collections.emptySet(), coarse);
	}
}
