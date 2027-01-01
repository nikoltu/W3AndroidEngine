package com.etheller.warsmash.viewer5.handlers.mdx;

import java.util.ArrayList;

import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.etheller.warsmash.viewer5.HandlerResource;
import com.etheller.warsmash.viewer5.ModelViewer;
import com.etheller.warsmash.viewer5.handlers.AbstractMdxModelViewer;
import com.etheller.warsmash.viewer5.handlers.ModelHandler;
import com.etheller.warsmash.viewer5.handlers.ResourceHandlerConstructionParams;
import com.etheller.warsmash.viewer5.handlers.blp.BlpHandler;
import com.etheller.warsmash.viewer5.handlers.blp.DdsHandler;
import com.etheller.warsmash.viewer5.handlers.tga.TgaHandler;

public class MdxHandler extends ModelHandler {
	public final Shaders shaders = new Shaders();
	final SpareSkeletons spareSkeletons = new SpareSkeletons();
	/** The driver has no programs for many instances in one draw. */
	boolean instancedUnsupported;
	/** Set by the models as they load, and a map may bring some of its own to any graphics. */
	volatile boolean anyHdModel;

	public static enum ShaderEnvironmentType {
		MENU,
		GAME
	};

	public MdxHandler() {
		this.extensions = new ArrayList<>();
		this.extensions.add(new String[] { ".mdx", "arrayBuffer" });
		this.extensions.add(new String[] { ".mdl", "text" });
		this.load = true;
	}

	@Override
	public boolean load(final ModelViewer viewer) {
		viewer.addHandler(new BlpHandler());
		viewer.addHandler(new DdsHandler());
		viewer.addHandler(new TgaHandler());

		this.shaders.complex = viewer.webGL.createShaderProgram(MdxShaders.vsComplex(), MdxShaders.fsComplex);
		this.shaders.extended = viewer.webGL.createShaderProgram("#define EXTENDED_BONES\r\n" + MdxShaders.vsComplex(),
				MdxShaders.fsComplex);
		this.shaders.groundComplex = viewer.webGL.createShaderProgram(
				MdxShaders.GROUND_SHADED + MdxShaders.vsComplex(), MdxShaders.GROUND_SHADED + MdxShaders.fsComplex);
		this.shaders.complexShadowMap = viewer.webGL.createShaderProgram(MdxShaders.vsComplex(),
				MdxShaders.fsComplexShadowMap);
		this.shaders.extendedShadowMap = viewer.webGL.createShaderProgram(
				"#define EXTENDED_BONES\r\n" + MdxShaders.vsComplex(), MdxShaders.fsComplexShadowMap);
		this.shaders.particles = viewer.webGL.createShaderProgram(MdxShaders.vsParticles(), MdxShaders.fsParticles);
		// Shaders.simple = viewer.webGL.createShaderProgram(MdxShaders.vsSimple,
		// MdxShaders.fsSimple);
		final boolean hdMenu = (viewer instanceof AbstractMdxModelViewer)
				&& (((AbstractMdxModelViewer) viewer).shaderEnvironmentType == ShaderEnvironmentType.MENU);
		this.hdMenu = hdMenu;
		this.shaders.hd = viewer.webGL.createShaderProgram(MdxShaders.vsHd, MdxShaders.fsHd(hdMenu, false));
		this.shaders.groundHd = viewer.webGL.createShaderProgram(MdxShaders.vsHd, MdxShaders.fsHd(hdMenu, true));
		// TODO HD reforged

		// If a shader failed to compile, don't allow the handler to be registered, and
		// send an error instead.
		return this.shaders.complex.isCompiled() && this.shaders.extended.isCompiled()
				&& this.shaders.particles.isCompiled()
		/* && Shaders.simple.isCompiled() && Shaders.hd.isCompiled() */;
	}

	private boolean hdMenu;

	/** Whether a model with a part that is drawn by the HD programs was loaded. */
	public boolean hasHdModel() {
		return this.anyHdModel;
	}

	/**
	 * Compiles the programs of the models that take the dynamic shadow map while the map loads, which a phone's driver
	 * would otherwise do in the first frame that draws one.
	 *
	 * @param hd whether the HD program is wanted too
	 */
	public void prepareReceivingShaders(final com.etheller.warsmash.viewer5.gl.WebGL webGL, final boolean hd) {
		receivingShader(webGL, false, false, false);
		receivingShader(webGL, false, true, false);
		if (hd) {
			receivingShader(webGL, true, false, false);
			receivingShader(webGL, true, false, true);
		}
	}

	/**
	 * The program of a model that takes the shadows of the dynamic shadow map, made when the map loads or else when
	 * the first one is drawn: the scenes that have no such map never compile it.
	 *
	 * @param ground whether the model is drawn as part of the ground (an HD model only)
	 */
	ShaderProgram receivingShader(final com.etheller.warsmash.viewer5.gl.WebGL webGL, final boolean hd,
			final boolean extended, final boolean ground) {
		if (hd && ground) {
			if (this.shaders.receiveGroundHd == null) {
				this.shaders.receiveGroundHd = webGL.createShaderProgram(MdxShaders.vsHd,
						MdxShaders.fsHd(this.hdMenu, true, true));
			}
			return this.shaders.receiveGroundHd;
		}
		if (hd) {
			if (this.shaders.receiveHd == null) {
				this.shaders.receiveHd = webGL.createShaderProgram(MdxShaders.vsHd,
						MdxShaders.fsHd(this.hdMenu, false, true));
			}
			return this.shaders.receiveHd;
		}
		if (extended) {
			if (this.shaders.receiveExtended == null) {
				this.shaders.receiveExtended = webGL.createShaderProgram(
						MdxShaders.RECEIVE_SHADOW + "#define EXTENDED_BONES\r\n" + MdxShaders.vsComplex(),
						MdxShaders.RECEIVE_SHADOW + MdxShaders.fsComplex);
			}
			return this.shaders.receiveExtended;
		}
		if (this.shaders.receiveComplex == null) {
			this.shaders.receiveComplex = webGL.createShaderProgram(MdxShaders.RECEIVE_SHADOW + MdxShaders.vsComplex(),
					MdxShaders.RECEIVE_SHADOW + MdxShaders.fsComplex);
		}
		return this.shaders.receiveComplex;
	}

	/**
	 * Compiles the programs that draw the solid parts of the models of a world, before its first frame.
	 *
	 * @param receive whether the models take the shadows of the dynamic shadow map; a frame with nothing in view that casts
	 *                one has no map and draws them without
	 */
	public void prepareInstancedShaders(final com.etheller.warsmash.viewer5.gl.WebGL webGL, final boolean hd,
			final boolean receive) {
		// A driver that cannot compile them draws the models one by one, as before.
		this.instancedUnsupported |= !webGL.compileOptional("The models drawn together", () -> {
			instancedShader(webGL, false, false, false, receive);
			instancedShader(webGL, false, true, false, receive);
			instancedShader(webGL, false, false, true, false);
			partShader(webGL, false, receive);
			partShader(webGL, true, receive);
			if (hd) {
				instancedShader(webGL, true, false, false, receive);
				instancedShader(webGL, true, false, true, receive);
			}
			if (receive) {
				instancedShader(webGL, false, false, false, false);
				instancedShader(webGL, false, true, false, false);
				partShader(webGL, false, false);
				partShader(webGL, true, false);
				if (hd) {
					instancedShader(webGL, true, false, false, false);
					instancedShader(webGL, true, false, true, false);
				}
			}
		});
	}

	/**
	 * The program that draws many instances at once and else does what {@link BatchGroup} draws one with.
	 *
	 * @param ground  whether the models are drawn as part of the ground
	 * @param receive whether they take the shadows of the dynamic shadow map
	 */
	ShaderProgram instancedShader(final com.etheller.warsmash.viewer5.gl.WebGL webGL, final boolean hd,
			final boolean extended, final boolean ground, final boolean receive) {
		final int index = (hd ? 1 : 0) | (extended && !hd ? 2 : 0) | (ground ? 4 : 0) | (receive ? 8 : 0);
		ShaderProgram shader = this.shaders.instanced[index];
		if (shader == null) {
			final String vertex;
			final String fragment;
			if (hd) {
				vertex = MdxShaders.vsHd;
				fragment = MdxShaders.fsHd(this.hdMenu, ground, receive);
			}
			else {
				final String kind = receive ? MdxShaders.RECEIVE_SHADOW : ground ? MdxShaders.GROUND_SHADED : "";
				vertex = kind + ((index & 2) != 0 ? "#define EXTENDED_BONES\r\n" : "") + MdxShaders.vsComplex();
				fragment = kind + MdxShaders.fsComplex;
			}
			shader = webGL.createShaderProgram(com.etheller.warsmash.viewer5.Shaders.instanced(vertex), fragment);
			this.shaders.instanced[index] = shader;
		}
		return shader;
	}

	/**
	 * Compiles the programs of the HD models that take the shadows of point lights, before a frame needs them.
	 *
	 * @param lights the depth cubes they have room for
	 */
	public void preparePointShadowShaders(final com.etheller.warsmash.viewer5.gl.WebGL webGL, final boolean receive,
			final int lights) {
		for (int kind = 0; kind < (this.instancedUnsupported ? 2 : 4); kind++) {
			pointShadowShader(webGL, (kind & 1) != 0, receive, (kind & 2) != 0, lights);
		}
	}

	/**
	 * The program of an HD model in a frame in which point lights cast shadows.
	 *
	 * @param ground  whether the models are drawn as part of the ground
	 * @param receive whether they take the shadows of the dynamic shadow map as well
	 * @param many    whether it draws many instances at once
	 * @param lights  the depth cubes it has room for, 1 to 4
	 */
	ShaderProgram pointShadowShader(final com.etheller.warsmash.viewer5.gl.WebGL webGL, final boolean ground,
			final boolean receive, final boolean many, final int lights) {
		final int index = (ground ? 1 : 0) | (receive ? 2 : 0) | (many ? 4 : 0) | ((lights - 1) << 3);
		ShaderProgram shader = this.shaders.pointShadows[index];
		if (shader == null) {
			shader = webGL.createShaderProgram(
					many ? com.etheller.warsmash.viewer5.Shaders.instanced(MdxShaders.vsHd) : MdxShaders.vsHd,
					MdxShaders.fsHd(this.hdMenu, ground, receive, lights));
			this.shaders.pointShadows[index] = shader;
		}
		return shader;
	}

	/** The program that draws a see-through part of many instances at once, each in its own colour. */
	ShaderProgram partShader(final com.etheller.warsmash.viewer5.gl.WebGL webGL, final boolean extended,
			final boolean receive) {
		final int index = (extended ? 1 : 0) | (receive ? 2 : 0);
		ShaderProgram shader = this.shaders.parts[index];
		if (shader == null) {
			final String kind = receive ? MdxShaders.RECEIVE_SHADOW : "";
			shader = webGL.createShaderProgram(com.etheller.warsmash.viewer5.Shaders.manyLooks(
					kind + (extended ? "#define EXTENDED_BONES\r\n" : "") + MdxShaders.vsComplex()),
					kind + MdxShaders.fsComplex);
			this.shaders.parts[index] = shader;
		}
		return shader;
	}

	@Override
	public HandlerResource<?> construct(final ResourceHandlerConstructionParams params) {
		return new MdxModel((MdxHandler) params.getHandler(), params.getViewer(), params.getExtension(),
				params.getPathSolver(), params.getFetchUrl());
	}

	public static final class Shaders {
		private Shaders() {

		}

		public ShaderProgram complex;
		/** {@link #complex} for a model drawn as part of the ground, see {@link GroundShading}. */
		public ShaderProgram groundComplex;
		public ShaderProgram complexShadowMap;
		public ShaderProgram extended;
		public ShaderProgram extendedShadowMap;
		public ShaderProgram simple;
		public ShaderProgram particles;
		public ShaderProgram hd;
		/** {@link #hd} for a model drawn as part of the ground, see {@link GroundShading}. */
		public ShaderProgram groundHd;
		/** The programs of the models that take the dynamic shadow map, see {@link MdxHandler#receivingShader}. */
		public ShaderProgram receiveComplex;
		public ShaderProgram receiveExtended;
		public ShaderProgram receiveHd;
		public ShaderProgram receiveGroundHd;
		/** By what {@link MdxHandler#instancedShader} is asked for. */
		final ShaderProgram[] instanced = new ShaderProgram[16];
		/** By what {@link MdxHandler#partShader} is asked for. */
		final ShaderProgram[] parts = new ShaderProgram[4];
		/** By what {@link MdxHandler#pointShadowShader} is asked for. */
		final ShaderProgram[] pointShadows = new ShaderProgram[32];
	}
}
